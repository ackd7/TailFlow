package io.tailflow.download

import io.tailflow.model.AppSettings
import io.tailflow.model.DownloadStatus
import io.tailflow.model.DownloadTask
import io.tailflow.model.ProxyMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

object FileNameResolver {
    private val illegalChars = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    fun resolveFromUrl(url: String): String {
        return runCatching {
            val path = URI(url).toURL().path.trimEnd('/')
            val rawName = path.substringAfterLast('/')
            val decoded = if (rawName.isNotBlank()) URLDecoder.decode(rawName, "UTF-8") else ""
            sanitize(decoded).ifBlank { "download_${System.currentTimeMillis()}.bin" }
        }.getOrElse {
            "download_${System.currentTimeMillis()}.bin"
        }
    }

    fun resolveFromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        // RFC 5987: filename*=UTF-8''example.zip
        val starMatch = Regex("filename\\*\\s*=\\s*(?:UTF-8''|utf-8'')?([^;]+)", RegexOption.IGNORE_CASE)
            .find(header)
        if (starMatch != null) {
            val raw = starMatch.groupValues[1].trim().trim('"')
            val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
            val clean = sanitize(decoded)
            if (clean.isNotBlank()) return clean
        }
        // Standard: filename="example.zip" or filename=example.zip
        val plainMatch = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
            .find(header)
        if (plainMatch != null) {
            val clean = sanitize(plainMatch.groupValues[1].trim())
            if (clean.isNotBlank()) return clean
        }
        return null
    }

    fun sanitize(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace(illegalChars, "_").trim().trim('.')
        return cleaned.take(180)
    }

    fun resolveUniqueFile(dir: File, desiredName: String): File {
        val safeName = sanitize(desiredName).ifBlank { "download.bin" }
        val candidate = File(dir, safeName)
        if (!candidate.exists()) return candidate
        val dotIdx = safeName.lastIndexOf('.')
        val stem = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
        val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ""
        var counter = 1
        while (counter < 10_000) {
            val next = File(dir, "$stem ($counter)$ext")
            if (!next.exists()) return next
            counter++
        }
        return File(dir, "${stem}_${System.currentTimeMillis()}$ext")
    }
}

class DownloadEngine(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val onTaskUpdated: (DownloadTask) -> Unit,
) {
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeConnections = ConcurrentHashMap<String, HttpURLConnection>()
    private val pausedByUser = ConcurrentHashMap.newKeySet<String>()
    private val cancelledByUser = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var maxConcurrent: Int = 3

    @Volatile
    private var semaphore = Semaphore(maxConcurrent)

    fun updateConcurrency(limit: Int) {
        val clamped = limit.coerceIn(1, 8)
        if (clamped != maxConcurrent) {
            maxConcurrent = clamped
            semaphore = Semaphore(clamped)
        }
    }

    fun enqueue(task: DownloadTask, settings: AppSettings) {
        pausedByUser.remove(task.id)
        cancelledByUser.remove(task.id)
        activeConnections.remove(task.id)?.disconnect()
        activeJobs.remove(task.id)?.cancel()

        val queued = task.copy(
            status = DownloadStatus.QUEUED,
            errorMessage = null,
            speedBytesPerSec = 0L,
            updatedAtMs = System.currentTimeMillis(),
        )
        onTaskUpdated(queued)

        val job = scope.launch {
            val currentSemaphore = semaphore
            currentSemaphore.withPermit {
                executeDownload(queued, settings)
            }
        }
        activeJobs[task.id] = job
        job.invokeOnCompletion {
            activeJobs.remove(task.id, job)
            activeConnections.remove(task.id)?.disconnect()
        }
    }

    fun pause(taskId: String) {
        pausedByUser.add(taskId)
        activeConnections.remove(taskId)?.disconnect()
        activeJobs.remove(taskId)?.cancel()
    }

    fun cancel(taskId: String) {
        cancelledByUser.add(taskId)
        activeConnections.remove(taskId)?.disconnect()
        activeJobs.remove(taskId)?.cancel()
    }

    fun cancelAll() {
        activeConnections.values.forEach { runCatching { it.disconnect() } }
        activeConnections.clear()
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }

    private suspend fun executeDownload(initialTask: DownloadTask, settings: AppSettings) {
        var task = initialTask
        val targetDir = File(task.saveDir.ifBlank { settings.defaultDownloadDir })
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }

        // Use task-ID-scoped partial file to avoid collisions between concurrent tasks
        val legacyPartial = File(targetDir, "${task.fileName}.part")
        val partialFile = File(targetDir, "${task.id}.part")
        if (!partialFile.exists() && legacyPartial.exists()) {
            legacyPartial.renameTo(partialFile)
        }
        val existingBytes = if (partialFile.exists()) partialFile.length() else 0L
        val proxy = buildProxy(task.proxyMode, settings)

        var conn: HttpURLConnection? = null
        try {
            task = task.copy(
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = existingBytes,
                errorMessage = null,
                updatedAtMs = System.currentTimeMillis(),
            )
            onTaskUpdated(task)

            conn = openWithRedirects(
                startUrl = task.url,
                userAgent = task.userAgentValue,
                customHeaders = task.customHeaders,
                rangeStart = existingBytes,
                proxy = proxy,
            )
            activeConnections[task.id] = conn

            val responseCode = conn.responseCode
            val isPartial = responseCode == HttpURLConnection.HTTP_PARTIAL
            if (responseCode != HttpURLConnection.HTTP_OK && !isPartial) {
                throw IllegalStateException("服务器返回 HTTP $responseCode ${conn.responseMessage.orEmpty()}".trim())
            }

            // Refine filename from Content-Disposition if this is a fresh download
            val cdName = FileNameResolver.resolveFromContentDisposition(conn.getHeaderField("Content-Disposition"))
            if (existingBytes == 0L && cdName != null && cdName != task.fileName) {
                val uniqueTarget = FileNameResolver.resolveUniqueFile(targetDir, cdName)
                task = task.copy(fileName = uniqueTarget.name)
            }

            val contentLengthHeader = conn.contentLengthLong
            val acceptRanges = conn.getHeaderField("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
            val supportsResume = isPartial || acceptRanges
            val totalBytes = when {
                isPartial && contentLengthHeader >= 0 -> existingBytes + contentLengthHeader
                !isPartial && contentLengthHeader >= 0 -> contentLengthHeader
                else -> -1L
            }

            val startOffset = if (isPartial) existingBytes else 0L
            if (!isPartial && partialFile.exists()) {
                partialFile.delete()
            }

            task = task.copy(
                downloadedBytes = startOffset,
                totalBytes = totalBytes,
                supportsResume = supportsResume,
                contentType = conn.contentType.orEmpty(),
                updatedAtMs = System.currentTimeMillis(),
            )
            onTaskUpdated(task)

            var downloaded = startOffset
            val buffer = ByteArray(64 * 1024)
            var lastEmitTime = System.currentTimeMillis()
            var bytesSinceLastEmit = 0L
            var smoothedSpeed = 0.0

            conn.inputStream.use { input ->
                RandomAccessFile(partialFile, "rw").use { raf ->
                    raf.seek(startOffset)
                    while (scope.isActive) {
                        if (pausedByUser.contains(task.id) || cancelledByUser.contains(task.id)) {
                            throw CancellationException("Stopped by user")
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        raf.write(buffer, 0, read)
                        downloaded += read
                        bytesSinceLastEmit += read

                        val now = System.currentTimeMillis()
                        val elapsed = now - lastEmitTime
                        if (elapsed >= 250L) {
                            val instantSpeed = (bytesSinceLastEmit * 1000.0) / elapsed.coerceAtLeast(1L)
                            smoothedSpeed = if (smoothedSpeed == 0.0) {
                                instantSpeed
                            } else {
                                smoothedSpeed * 0.65 + instantSpeed * 0.35
                            }
                            task = task.copy(
                                downloadedBytes = downloaded,
                                speedBytesPerSec = smoothedSpeed.toLong(),
                                updatedAtMs = now,
                            )
                            onTaskUpdated(task)
                            lastEmitTime = now
                            bytesSinceLastEmit = 0L
                        }
                    }
                }
            }

            val finalFile = FileNameResolver.resolveUniqueFile(targetDir, task.fileName)
            if (!partialFile.renameTo(finalFile)) {
                partialFile.copyTo(finalFile, overwrite = true)
                partialFile.delete()
            }

            onTaskUpdated(
                task.copy(
                    fileName = finalFile.name,
                    downloadedBytes = finalFile.length(),
                    totalBytes = finalFile.length(),
                    speedBytesPerSec = 0L,
                    status = DownloadStatus.COMPLETED,
                    errorMessage = null,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        } catch (ce: CancellationException) {
            val isCancelled = cancelledByUser.remove(task.id)
            pausedByUser.remove(task.id)
            if (isCancelled) {
                partialFile.delete()
            }
            onTaskUpdated(
                task.copy(
                    status = if (isCancelled) DownloadStatus.CANCELLED else DownloadStatus.PAUSED,
                    speedBytesPerSec = 0L,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        } catch (t: Throwable) {
            // If socket was closed due to user pause/cancel, treat as paused/cancelled rather than error
            if (pausedByUser.remove(task.id)) {
                onTaskUpdated(
                    task.copy(
                        status = DownloadStatus.PAUSED,
                        speedBytesPerSec = 0L,
                        updatedAtMs = System.currentTimeMillis(),
                    ),
                )
            } else if (cancelledByUser.remove(task.id)) {
                partialFile.delete()
                onTaskUpdated(
                    task.copy(
                        status = DownloadStatus.CANCELLED,
                        speedBytesPerSec = 0L,
                        updatedAtMs = System.currentTimeMillis(),
                    ),
                )
            } else {
                onTaskUpdated(
                    task.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = t.message ?: t::class.simpleName ?: "未知下载错误",
                        updatedAtMs = System.currentTimeMillis(),
                    ),
                )
            }
        } finally {
            activeConnections.remove(task.id)
            runCatching { conn?.disconnect() }
        }
    }

    private fun openWithRedirects(
        startUrl: String,
        userAgent: String,
        customHeaders: Map<String, String>,
        rangeStart: Long,
        proxy: Proxy,
        maxRedirects: Int = 8,
    ): HttpURLConnection {
        val initialUri = URI(startUrl)
        val initialHost = initialUri.host?.lowercase()
        var currentUri = initialUri
        var hops = 0
        while (hops <= maxRedirects) {
            val sameHost = currentUri.host?.lowercase() == initialHost
            val conn = (currentUri.toURL().openConnection(proxy) as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "*/*")
                if (rangeStart > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStart-")
                }
                customHeaders.forEach { (k, v) ->
                    val key = k.trim()
                    val isSensitive = key.equals("Authorization", ignoreCase = true) ||
                        key.equals("Cookie", ignoreCase = true)
                    if (key.isNotBlank() &&
                        !key.equals("User-Agent", ignoreCase = true) &&
                        (sameHost || !isSensitive)
                    ) {
                        setRequestProperty(key, v.trim())
                    }
                }
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("重定向响应 ($code) 缺少 Location 头")
                }
                currentUri = currentUri.resolve(location)
                hops++
                continue
            }
            return conn
        }
        throw IllegalStateException("重定向次数过多 (>$maxRedirects)")
    }

    companion object {
        fun buildProxy(mode: ProxyMode, settings: AppSettings): Proxy {
            return when (mode) {
                ProxyMode.DIRECT -> Proxy.NO_PROXY
                ProxyMode.TAILSCALE_SOCKS5 -> Proxy(
                    Proxy.Type.SOCKS,
                    InetSocketAddress("127.0.0.1", settings.tailscaleSocks5Port.coerceIn(1, 65535)),
                )
                ProxyMode.TAILSCALE_HTTP -> Proxy(
                    Proxy.Type.HTTP,
                    InetSocketAddress("127.0.0.1", settings.tailscaleHttpPort.coerceIn(1, 65535)),
                )
                ProxyMode.CUSTOM_HTTP -> Proxy(
                    Proxy.Type.HTTP,
                    InetSocketAddress(
                        settings.customProxyHost.ifBlank { "127.0.0.1" },
                        settings.customProxyPort.coerceIn(1, 65535),
                    ),
                )
                ProxyMode.CUSTOM_SOCKS5 -> Proxy(
                    Proxy.Type.SOCKS,
                    InetSocketAddress(
                        settings.customProxyHost.ifBlank { "127.0.0.1" },
                        settings.customProxyPort.coerceIn(1, 65535),
                    ),
                )
            }
        }
    }
}
