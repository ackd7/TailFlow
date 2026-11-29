package io.tailflow

import com.sun.net.httpserver.HttpServer
import io.tailflow.data.AppStateStorage
import io.tailflow.download.DownloadEngine
import io.tailflow.download.FileNameResolver
import io.tailflow.model.AppSettings
import io.tailflow.model.DownloadStatus
import io.tailflow.model.DownloadTask
import io.tailflow.model.PersistedAppState
import io.tailflow.model.ProxyMode
import io.tailflow.model.TailscaleDataSource
import io.tailflow.tailscale.TailscaleJsonParser
import io.tailflow.viewmodel.TailFlowStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TailFlowTests {

    @Test
    fun `file name resolver extracts RFC 5987 and sanitizes unsafe paths`() {
        val rfc = FileNameResolver.resolveFromContentDisposition(
            "attachment; filename=\"fallback.bin\"; filename*=UTF-8''%E6%B5%8B%E8%AF%95%E6%96%87%E4%BB%B6.zip",
        )
        assertEquals("测试文件.zip", rfc)

        val traversal = FileNameResolver.sanitize("../../etc/passwd")
        assertEquals("passwd", traversal)

        val invalidChars = FileNameResolver.sanitize("my:file*name?.tar.gz")
        assertEquals("my_file_name_.tar.gz", invalidChars)
    }

    @Test
    fun `tailscale cli status json parses self peers and exit nodes`() {
        val sample = """
            {
              "Version": "1.82.0-t1234",
              "BackendState": "Running",
              "MagicDNSSuffix": "tail12345.ts.net",
              "CurrentTailnet": { "Name": "my-tailnet" },
              "ExitNodeStatus": { "ID": "node-exit" },
              "Self": {
                "ID": "node-self",
                "HostName": "win-workstation",
                "DNSName": "win-workstation.tail12345.ts.net.",
                "OS": "windows",
                "TailscaleIPs": ["100.64.0.10", "fd7a:115c:a1e0::10"],
                "Online": true
              },
              "Peer": {
                "k1": {
                  "ID": "node-exit",
                  "HostName": "jp-vps",
                  "DNSName": "jp-vps.tail12345.ts.net.",
                  "OS": "linux",
                  "TailscaleIPs": ["100.64.0.2"],
                  "Online": true,
                  "ExitNode": true,
                  "ExitNodeOption": true,
                  "Relay": "tok",
                  "RxBytes": 1024,
                  "TxBytes": 2048
                },
                "k2": {
                  "ID": "node-phone",
                  "HostName": "pixel-9",
                  "OS": "android",
                  "TailscaleIPs": ["100.64.0.3"],
                  "Online": false
                }
              }
            }
        """.trimIndent()

        val status = TailscaleJsonParser.parseCliStatusJson(sample)
        assertEquals("Running", status.backendState)
        assertTrue(status.isConnected)
        assertEquals(TailscaleDataSource.CLI, status.dataSource)
        assertEquals("100.64.0.10", status.selfNode?.primaryIp)
        assertEquals(2, status.peers.size)
        assertEquals(1, status.onlinePeerCount)
        assertEquals(1, status.availableExitNodes.size)
        assertEquals("jp-vps", status.availableExitNodes.first().hostName)
    }

    @Test
    fun `download engine sends chosen User-Agent preserves it across redirects and supports resume`() {
        val tempDir = Files.createTempDirectory("tailflow-dl-test").toFile()
        val payload = ByteArray(128 * 1024) { (it % 251).toByte() }
        val observedUserAgents = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port

        server.createContext("/redirect") { ex ->
            observedUserAgents.add(ex.requestHeaders.getFirst("User-Agent").orEmpty())
            ex.responseHeaders.add("Location", "/file")
            ex.sendResponseHeaders(302, -1)
            ex.close()
        }
        server.createContext("/file") { ex ->
            observedUserAgents.add(ex.requestHeaders.getFirst("User-Agent").orEmpty())
            val range = ex.requestHeaders.getFirst("Range")
            ex.responseHeaders.add("Accept-Ranges", "bytes")
            if (range != null && range.startsWith("bytes=")) {
                val start = range.removePrefix("bytes=").substringBefore('-').toInt()
                val slice = payload.copyOfRange(start, payload.size)
                ex.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.use { it.write(payload) }
            }
        }
        server.start()

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val customUa = "TailFlowCustomUA/2.0 (Test-Agent)"
            val doneLatch = CountDownLatch(1)
            val finalTask = AtomicReference<DownloadTask>()

            // Pre-create partial file with first 32KB to verify Range resume
            val partial = File(tempDir, "sample.bin.part")
            partial.writeBytes(payload.copyOfRange(0, 32 * 1024))

            val engine = DownloadEngine(scope = scope) { updated ->
                if (updated.status == DownloadStatus.COMPLETED || updated.status == DownloadStatus.FAILED) {
                    finalTask.set(updated)
                    doneLatch.countDown()
                }
            }

            val task = DownloadTask(
                id = "t-1",
                url = "http://127.0.0.1:$port/redirect",
                fileName = "sample.bin",
                saveDir = tempDir.absolutePath,
                userAgentId = "ua-custom",
                userAgentName = "Custom Test UA",
                userAgentValue = customUa,
                proxyMode = ProxyMode.DIRECT,
            )

            engine.enqueue(task, AppSettings(defaultDownloadDir = tempDir.absolutePath))
            assertTrue(doneLatch.await(10, TimeUnit.SECONDS), "Download timed out")

            val result = finalTask.get()
            assertNotNull(result)
            assertEquals(DownloadStatus.COMPLETED, result.status, "Error: ${result.errorMessage}")
            assertTrue(result.supportsResume)
            assertEquals(payload.size.toLong(), result.downloadedBytes)

            val savedFile = File(result.fullPath)
            assertTrue(savedFile.exists())
            assertTrue(savedFile.readBytes().contentEquals(payload))

            // Both redirect hop and final file hop must have received the exact chosen User-Agent
            assertEquals(listOf(customUa, customUa), observedUserAgents)
        } finally {
            scope.cancel()
            server.stop(0)
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `state storage persists and recovers downloading tasks as paused`() {
        val tempDir = Files.createTempDirectory("tailflow-storage-test").toFile()
        try {
            val storage = AppStateStorage(tempDir)
            val state = PersistedAppState(
                tasks = listOf(
                    DownloadTask(
                        id = "t-recover",
                        url = "https://example.com/a.zip",
                        fileName = "a.zip",
                        saveDir = tempDir.absolutePath,
                        userAgentId = "ua-curl",
                        userAgentName = "curl",
                        userAgentValue = "curl/8.12.1",
                        status = DownloadStatus.DOWNLOADING,
                    ),
                ),
            )
            storage.save(state)
            val loaded = storage.load()
            assertEquals(1, loaded.tasks.size)
            assertEquals(DownloadStatus.PAUSED, loaded.tasks.first().status)
            assertTrue(loaded.userAgents.any { it.isDefault })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `custom headers parser parses multiline headers`() {
        val parsed = TailFlowStore.parseCustomHeaders(
            """
            Referer: https://example.com/page
            Cookie: a=1; b=2
            InvalidLineWithoutColon
            """.trimIndent(),
        )
        assertEquals(2, parsed.size)
        assertEquals("https://example.com/page", parsed["Referer"])
        assertEquals("a=1; b=2", parsed["Cookie"])
    }
}
