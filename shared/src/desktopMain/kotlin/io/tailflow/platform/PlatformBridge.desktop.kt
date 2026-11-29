package io.tailflow.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.tailflow.model.AppSettings
import io.tailflow.model.PlatformType
import io.tailflow.model.TailscaleDataSource
import io.tailflow.model.TailscaleStatus
import io.tailflow.tailscale.TailscaleControlApiClient
import io.tailflow.tailscale.TailscaleJsonParser
import io.tailflow.ui.theme.G2SquircleShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

actual object PlatformBridge {
    actual val platformType: PlatformType
        get() {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            return if (os.contains("win")) PlatformType.WINDOWS else PlatformType.OTHER
        }

    actual val platformName: String
        get() = System.getProperty("os.name").orEmpty().ifBlank { "Desktop" }

    actual val defaultDownloadDir: String
        get() {
            val home = System.getProperty("user.home").orEmpty()
            val dir = File(home, "Downloads${File.separator}TailFlow")
            if (!dir.exists()) dir.mkdirs()
            return dir.absolutePath
        }

    actual val appDataDir: String
        get() {
            val appData = System.getenv("APPDATA")
            val base = if (!appData.isNullOrBlank()) {
                File(appData, "TailFlow")
            } else {
                File(System.getProperty("user.home"), ".tailflow")
            }
            if (!base.exists()) base.mkdirs()
            return base.absolutePath
        }

    actual fun createTailscaleController(): TailscaleController = DesktopTailscaleController()

    actual fun copyToClipboard(text: String): Boolean = runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        clipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)

    actual fun openFile(path: String): Boolean = runCatching {
        val file = File(path)
        if (!file.exists()) return false
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().open(file)
            true
        } else {
            false
        }
    }.getOrDefault(false)

    actual fun openFolder(path: String): Boolean = runCatching {
        val dir = File(path)
        if (!dir.exists()) return false
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if (os.contains("win")) {
            ProcessBuilder("explorer.exe", dir.absolutePath).start()
            true
        } else if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().open(dir)
            true
        } else {
            false
        }
    }.getOrDefault(false)
}

actual fun Modifier.mochiLiquidGlass(
    tint: Color,
    borderColor: Color,
    cornerRadius: Dp,
    enabled: Boolean,
): Modifier {
    val shape = G2SquircleShape(cornerRadius)
    if (!enabled) {
        return this
            .clip(shape)
            .background(tint.copy(alpha = 0.94f), shape)
            .border(0.75.dp, borderColor.copy(alpha = 0.35f), shape)
    }
    val glassFill = Brush.verticalGradient(
        colors = listOf(
            tint.copy(alpha = (tint.alpha * 1.08f).coerceAtMost(0.95f)),
            tint.copy(alpha = (tint.alpha * 0.86f).coerceAtLeast(0.55f)),
        ),
    )
    val specularRim = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.55f),
            borderColor.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.18f),
        ),
    )
    return this
        .clip(shape)
        .background(glassFill, shape)
        .border(1.dp, specularRim, shape)
}

class DesktopTailscaleController : TailscaleController {

    private fun resolveCliExecutable(settings: AppSettings): String {
        val configured = settings.tailscaleCliPath.trim()
        if (configured.isNotBlank() && configured != "tailscale") {
            return configured
        }
        val candidates = listOf(
            "tailscale",
            "C:\\Program Files\\Tailscale\\tailscale.exe",
            "C:\\Program Files (x86)\\Tailscale\\tailscale.exe",
        )
        return candidates.firstOrNull { candidate ->
            candidate == "tailscale" || File(candidate).exists()
        } ?: "tailscale"
    }

    private suspend fun runCli(
        settings: AppSettings,
        vararg args: String,
        timeoutSec: Long = 10L,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val exe = resolveCliExecutable(settings)
            val process = ProcessBuilder(listOf(exe) + args.toList())
                .redirectErrorStream(false)
                .start()
            try {
                withTimeout(timeoutSec * 1000L) {
                    coroutineScope {
                        val stdoutDeferred = async(Dispatchers.IO) {
                            process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        }
                        val stderrDeferred = async(Dispatchers.IO) {
                            process.errorStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        }
                        val exitCode = process.waitFor()
                        val stdout = stdoutDeferred.await()
                        val stderr = stderrDeferred.await()
                        if (exitCode != 0) {
                            val msg = stderr.trim().ifBlank { stdout.trim() }.ifBlank { "Exit code $exitCode" }
                            throw IllegalStateException(msg)
                        }
                        stdout
                    }
                }
            } finally {
                if (process.isAlive) {
                    process.destroyForcibly()
                }
            }
        }
    }

    override suspend fun refreshStatus(settings: AppSettings): TailscaleStatus {
        val cliResult = runCli(settings, "status", "--json", timeoutSec = 8L)
        if (cliResult.isSuccess) {
            return runCatching {
                TailscaleJsonParser.parseCliStatusJson(cliResult.getOrThrow())
            }.getOrElse { err ->
                TailscaleStatus(
                    backendState = "ParseError",
                    dataSource = TailscaleDataSource.CLI,
                    lastUpdatedMs = System.currentTimeMillis(),
                    errorMessage = "解析 Tailscale 状态失败: ${err.message}",
                )
            }
        }

        // Fallback to Tailscale Control API v2 if API key is configured
        if (settings.tailscaleApiKey.isNotBlank()) {
            val apiResult = TailscaleControlApiClient.fetchDevices(
                apiKey = settings.tailscaleApiKey,
                tailnet = settings.tailscaleTailnet,
            )
            if (apiResult.isSuccess) {
                return apiResult.getOrThrow()
            }
        }

        return TailscaleStatus(
            backendState = "Unavailable",
            dataSource = TailscaleDataSource.NONE,
            lastUpdatedMs = System.currentTimeMillis(),
            errorMessage = "未检测到本机 Tailscale CLI（${cliResult.exceptionOrNull()?.message ?: "未安装或未运行"}）。请安装 Tailscale 或在设置中配置 Tailscale API Key。",
        )
    }

    override suspend fun connect(settings: AppSettings): Result<String> {
        val args = mutableListOf("up")
        if (settings.tailscaleControlUrl.isNotBlank()) {
            args += "--login-server=${settings.tailscaleControlUrl.trim()}"
        }
        return runCli(settings, *args.toTypedArray(), timeoutSec = 20L).map {
            "Tailscale 已启动连接"
        }
    }

    override suspend fun disconnect(settings: AppSettings): Result<String> {
        return runCli(settings, "down", timeoutSec = 10L).map {
            "Tailscale 已断开"
        }
    }

    override suspend fun setExitNode(nodeIpOrId: String?, settings: AppSettings): Result<String> {
        val target = nodeIpOrId?.trim().orEmpty()
        return runCli(settings, "set", "--exit-node=$target", timeoutSec = 10L).map {
            if (target.isEmpty()) "已关闭 Exit Node" else "已切换 Exit Node 为 $target"
        }
    }

    override suspend fun pingPeer(ip: String, settings: AppSettings): Result<Long> = withContext(Dispatchers.IO) {
        val cliPing = runCli(settings, "ping", "-c", "1", "--timeout=4s", ip, timeoutSec = 6L)
        if (cliPing.isSuccess) {
            val out = cliPing.getOrThrow()
            val match = Regex("in\\s+([0-9]+(?:\\.[0-9]+)?)\\s*ms", RegexOption.IGNORE_CASE).find(out)
            if (match != null) {
                return@withContext Result.success(match.groupValues[1].toDouble().toLong().coerceAtLeast(1L))
            }
        }
        // Fallback: Java InetAddress reachability check
        runCatching {
            val start = System.nanoTime()
            val reachable = java.net.InetAddress.getByName(ip).isReachable(3000)
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            if (!reachable) throw IllegalStateException("节点无响应")
            elapsedMs
        }
    }

    override suspend fun openTailscaleApp(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val guiExe = File("C:\\Program Files\\Tailscale\\tailscale-ipn.exe")
            if (guiExe.exists()) {
                ProcessBuilder(guiExe.absolutePath).start()
                "已启动 Tailscale 客户端"
            } else {
                throw IllegalStateException("未找到 Tailscale 桌面客户端程序")
            }
        }
    }

    override suspend fun probeLocalProxy(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 350)
                true
            }
        }.getOrDefault(false)
    }
}
