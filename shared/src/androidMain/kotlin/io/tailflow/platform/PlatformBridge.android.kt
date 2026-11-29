package io.tailflow.platform

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.tailflow.model.AppSettings
import io.tailflow.model.PlatformType
import io.tailflow.model.TailscaleDataSource
import io.tailflow.model.TailscalePeer
import io.tailflow.model.TailscaleStatus
import io.tailflow.tailscale.TailscaleControlApiClient
import io.tailflow.ui.theme.G2SquircleShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

object AndroidPlatformContext {
    @Volatile
    lateinit var appContext: Context
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun isInitialized(): Boolean = ::appContext.isInitialized
}

actual object PlatformBridge {
    actual val platformType: PlatformType = PlatformType.ANDROID

    actual val platformName: String
        get() = "Android ${Build.VERSION.RELEASE}"

    actual val defaultDownloadDir: String
        get() {
            val base = if (AndroidPlatformContext.isInitialized()) {
                AndroidPlatformContext.appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(AndroidPlatformContext.appContext.filesDir, "downloads")
            } else {
                File("/sdcard/Download/TailFlow")
            }
            val dir = File(base, "TailFlow")
            if (!dir.exists()) dir.mkdirs()
            return dir.absolutePath
        }

    actual val appDataDir: String
        get() {
            val dir = if (AndroidPlatformContext.isInitialized()) {
                File(AndroidPlatformContext.appContext.filesDir, "tailflow")
            } else {
                File("/data/local/tmp/tailflow")
            }
            if (!dir.exists()) dir.mkdirs()
            return dir.absolutePath
        }

    actual fun createTailscaleController(): TailscaleController = AndroidTailscaleController()

    actual fun copyToClipboard(text: String): Boolean {
        if (!AndroidPlatformContext.isInitialized()) return false
        return runCatching {
            val cm = AndroidPlatformContext.appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("TailFlow", text))
            true
        }.getOrDefault(false)
    }

    actual fun openFile(path: String): Boolean {
        if (!AndroidPlatformContext.isInitialized()) return false
        return runCatching {
            val ctx = AndroidPlatformContext.appContext
            val file = File(path)
            if (!file.exists()) return false
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    actual fun openFolder(path: String): Boolean {
        if (!AndroidPlatformContext.isInitialized()) return false
        return runCatching {
            val ctx = AndroidPlatformContext.appContext
            val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

// AGSL Liquid Glass subtle specular lens shader (Android 13+ / API 33+)
private const val MOCHI_LIQUID_GLASS_AGSL = """
    uniform shader content;
    uniform float2 resolution;
    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(resolution, float2(1.0, 1.0));
        float2 centered = uv - 0.5;
        float dist = length(centered);
        float2 offset = centered * (0.012 * smoothstep(0.25, 0.72, dist)) * resolution;
        half4 base = content.eval(fragCoord - offset);
        float rim = smoothstep(0.42, 0.50, max(abs(centered.x), abs(centered.y)));
        half3 highlight = half3(0.08 * rim);
        return half4(clamp(base.rgb + highlight, 0.0, 1.0), base.a);
    }
"""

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
            tint.copy(alpha = (tint.alpha * 1.06f).coerceAtMost(0.95f)),
            tint.copy(alpha = (tint.alpha * 0.84f).coerceAtLeast(0.55f)),
        ),
    )
    val specularRim = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.55f),
            borderColor.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.18f),
        ),
    )
    val shaderModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.composed {
            val shader = remember { RuntimeShader(MOCHI_LIQUID_GLASS_AGSL) }
            Modifier.graphicsLayer {
                shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
            }
        }
    } else {
        Modifier
    }
    return this
        .clip(shape)
        .then(shaderModifier)
        .background(glassFill, shape)
        .border(1.dp, specularRim, shape)
}

class AndroidTailscaleController : TailscaleController {

    private fun detectLocalTailscaleIps(): List<String> {
        val result = mutableListOf<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (iface in interfaces.asSequence()) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses.asSequence()) {
                    val host = addr.hostAddress?.substringBefore('%') ?: continue
                    if (addr is Inet4Address && isTailscaleCgnat(host)) {
                        result.add(host)
                    } else if (host.startsWith("fd7a:115c:a1e0:", ignoreCase = true)) {
                        result.add(host)
                    }
                }
            }
        }
        return result.distinct()
    }

    private fun isTailscaleCgnat(ipv4: String): Boolean {
        val parts = ipv4.split('.')
        if (parts.size != 4) return false
        val first = parts[0].toIntOrNull() ?: return false
        val second = parts[1].toIntOrNull() ?: return false
        return first == 100 && second in 64..127
    }

    private fun isVpnTransportActive(): Boolean {
        if (!AndroidPlatformContext.isInitialized()) return false
        return runCatching {
            val cm = AndroidPlatformContext.appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }.getOrDefault(false)
    }

    override suspend fun refreshStatus(settings: AppSettings): TailscaleStatus = withContext(Dispatchers.IO) {
        val localIps = detectLocalTailscaleIps()
        val vpnActive = isVpnTransportActive() || localIps.isNotEmpty()

        // If user configured Tailscale API Key, fetch full Tailnet devices & merge with local VPN state
        if (settings.tailscaleApiKey.isNotBlank()) {
            val apiResult = TailscaleControlApiClient.fetchDevices(
                apiKey = settings.tailscaleApiKey,
                tailnet = settings.tailscaleTailnet,
                localIps = localIps.toSet(),
                isVpnActive = vpnActive,
            )
            if (apiResult.isSuccess) {
                return@withContext apiResult.getOrThrow()
            }
        }

        val selfNode = if (localIps.isNotEmpty()) {
            TailscalePeer(
                id = "android-self",
                hostName = Build.MODEL.ifBlank { "Android Device" },
                os = "android",
                tailscaleIps = localIps,
                online = true,
            )
        } else {
            null
        }

        TailscaleStatus(
            backendState = if (vpnActive) "Running" else "Stopped",
            selfNode = selfNode,
            peers = emptyList(),
            isVpnActive = vpnActive,
            dataSource = if (vpnActive) TailscaleDataSource.ANDROID_VPN else TailscaleDataSource.NONE,
            lastUpdatedMs = System.currentTimeMillis(),
            errorMessage = if (settings.tailscaleApiKey.isBlank()) {
                if (vpnActive) {
                    "已检测到本机 Tailscale VPN 通道。在「设置」中填写 Tailscale API Key 可查看完整设备列表。"
                } else {
                    "未检测到活跃的 Tailscale VPN。可点击下方启动 Tailscale 客户端，或在「设置」中配置 API Key。"
                }
            } else {
                "Tailscale Control API 请求失败，请检查 API Key 与 Tailnet 配置。"
            },
        )
    }

    override suspend fun connect(settings: AppSettings): Result<String> = openTailscaleApp()

    override suspend fun disconnect(settings: AppSettings): Result<String> = openTailscaleApp()

    override suspend fun setExitNode(nodeIpOrId: String?, settings: AppSettings): Result<String> {
        return openTailscaleApp().map { "请在 Tailscale Android 客户端中确认 Exit Node 切换" }
    }

    override suspend fun pingPeer(ip: String, settings: AppSettings): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.nanoTime()
            val reachable = InetAddress.getByName(ip).isReachable(3000)
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            if (!reachable) throw IllegalStateException("节点无响应")
            elapsedMs
        }
    }

    override suspend fun openTailscaleApp(): Result<String> = withContext(Dispatchers.Main) {
        if (!AndroidPlatformContext.isInitialized()) {
            return@withContext Result.failure(IllegalStateException("Android 上下文未初始化"))
        }
        runCatching {
            val ctx = AndroidPlatformContext.appContext
            val launchIntent = ctx.packageManager.getLaunchIntentForPackage("com.tailscale.ipn")
                ?: throw IllegalStateException("未安装 Tailscale Android 客户端 (com.tailscale.ipn)")
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(launchIntent)
            "已打开 Tailscale 客户端"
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
