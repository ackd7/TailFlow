package io.tailflow.model

import kotlinx.serialization.Serializable

@Serializable
enum class PlatformType {
    ANDROID,
    WINDOWS,
    OTHER,
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

@Serializable
enum class ProxyMode(val label: String, val shortLabel: String) {
    DIRECT("直连网络", "直连"),
    TAILSCALE_SOCKS5("Tailscale SOCKS5 代理", "TS-SOCKS5"),
    TAILSCALE_HTTP("Tailscale HTTP 代理", "TS-HTTP"),
    CUSTOM_HTTP("自定义 HTTP 代理", "HTTP 代理"),
    CUSTOM_SOCKS5("自定义 SOCKS5 代理", "SOCKS5 代理"),
}

@Serializable
enum class UserAgentCategory(val label: String) {
    DESKTOP("桌面浏览器"),
    MOBILE("移动浏览器"),
    CLI("命令行工具"),
    CUSTOM("自定义"),
}

@Serializable
data class UserAgentProfile(
    val id: String,
    val name: String,
    val value: String,
    val category: UserAgentCategory = UserAgentCategory.CUSTOM,
    val description: String = "",
    val isDefault: Boolean = false,
    val isBuiltIn: Boolean = false,
)

@Serializable
enum class DownloadStatus(val label: String) {
    QUEUED("等待中"),
    DOWNLOADING("下载中"),
    PAUSED("已暂停"),
    COMPLETED("已完成"),
    FAILED("下载失败"),
    CANCELLED("已取消"),
}

@Serializable
data class DownloadTask(
    val id: String,
    val url: String,
    val fileName: String,
    val saveDir: String,
    val userAgentId: String,
    val userAgentName: String,
    val userAgentValue: String,
    val customHeaders: Map<String, String> = emptyMap(),
    val proxyMode: ProxyMode = ProxyMode.DIRECT,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val supportsResume: Boolean = false,
    val contentType: String = "",
    val errorMessage: String? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val progress: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val fullPath: String
        get() {
            val sep = if (saveDir.contains("\\")) "\\" else "/"
            val trimmed = saveDir.trimEnd('/', '\\')
            return "$trimmed$sep$fileName"
        }
}

@Serializable
data class TailscalePeer(
    val id: String,
    val hostName: String,
    val dnsName: String = "",
    val os: String = "",
    val tailscaleIps: List<String> = emptyList(),
    val online: Boolean = false,
    val exitNode: Boolean = false,
    val exitNodeOption: Boolean = false,
    val active: Boolean = false,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val relay: String = "",
    val latencyMs: Long? = null,
    val tags: List<String> = emptyList(),
) {
    val primaryIp: String
        get() = tailscaleIps.firstOrNull { !it.contains(":") } ?: tailscaleIps.firstOrNull().orEmpty()
}

@Serializable
enum class TailscaleDataSource(val label: String) {
    CLI("本地 Tailscale CLI"),
    CLOUD_API("Tailscale Control API"),
    ANDROID_VPN("Android VPN 接口"),
    NONE("未连接"),
}

@Serializable
data class TailscaleStatus(
    val backendState: String = "Unknown",
    val selfNode: TailscalePeer? = null,
    val peers: List<TailscalePeer> = emptyList(),
    val tailnetName: String = "",
    val magicDnsSuffix: String = "",
    val version: String = "",
    val currentExitNodeId: String? = null,
    val isVpnActive: Boolean = false,
    val dataSource: TailscaleDataSource = TailscaleDataSource.NONE,
    val lastUpdatedMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val isConnected: Boolean
        get() = backendState.equals("Running", ignoreCase = true) || isVpnActive

    val onlinePeerCount: Int
        get() = peers.count { it.online }

    val availableExitNodes: List<TailscalePeer>
        get() = peers.filter { it.exitNodeOption }
}

@Serializable
data class AppSettings(
    val defaultDownloadDir: String = "",
    val maxConcurrentDownloads: Int = 3,
    val defaultProxyMode: ProxyMode = ProxyMode.DIRECT,
    val tailscaleCliPath: String = "tailscale",
    val tailscaleControlUrl: String = "",
    val tailscaleApiKey: String = "",
    val tailscaleTailnet: String = "-",
    val tailscaleSocks5Port: Int = 1055,
    val tailscaleHttpPort: Int = 1055,
    val customProxyHost: String = "127.0.0.1",
    val customProxyPort: Int = 7890,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val enableLiquidGlass: Boolean = true,
    val enableG2Corners: Boolean = true,
)

@Serializable
data class PersistedAppState(
    val userAgents: List<UserAgentProfile> = BuiltInUserAgents.defaults(),
    val tasks: List<DownloadTask> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

object BuiltInUserAgents {
    fun defaults(): List<UserAgentProfile> = listOf(
        UserAgentProfile(
            id = "ua-chrome-win",
            name = "Chrome 134 (Windows)",
            value = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
            category = UserAgentCategory.DESKTOP,
            description = "标准 Windows 桌面端 Chrome 浏览器",
            isDefault = true,
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-chrome-android",
            name = "Chrome 134 (Android)",
            value = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36",
            category = UserAgentCategory.MOBILE,
            description = "Android 移动端 Chrome 浏览器",
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-safari-ios",
            name = "Safari 18 (iOS)",
            value = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Mobile/15E148 Safari/604.1",
            category = UserAgentCategory.MOBILE,
            description = "iPhone iOS 18 Safari 浏览器",
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-safari-mac",
            name = "Safari 18 (macOS)",
            value = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7_2) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15",
            category = UserAgentCategory.DESKTOP,
            description = "macOS 桌面端 Safari 浏览器",
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-firefox-win",
            name = "Firefox 136 (Windows)",
            value = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0",
            category = UserAgentCategory.DESKTOP,
            description = "Windows 桌面端 Firefox 浏览器",
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-edge-win",
            name = "Edge 134 (Windows)",
            value = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36 Edg/134.0.0.0",
            category = UserAgentCategory.DESKTOP,
            description = "Windows Microsoft Edge 浏览器",
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-curl",
            name = "curl 8.12",
            value = "curl/8.12.1",
            category = UserAgentCategory.CLI,
            description = "轻量命令行下载客户端",
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-aria2",
            name = "aria2 1.37",
            value = "aria2/1.37.0",
            category = UserAgentCategory.CLI,
            description = "aria2 多线程下载器标识",
            isBuiltIn = true,
        ),
        UserAgentProfile(
            id = "ua-netdisk",
            name = "Netdisk (Pan)",
            value = "netdisk;P2SP;3.0.10.22;netdisk;11.52.2;PC;PC-Windows;10.0.22631",
            category = UserAgentCategory.CUSTOM,
            description = "网盘直链常用客户端标识",
            isBuiltIn = true,
        ),
    )
}

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "未知大小"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${formatOneDecimal(kb)} KB"
        val mb = kb / 1024.0
        if (mb < 1024.0) return "${formatOneDecimal(mb)} MB"
        val gb = mb / 1024.0
        return "${formatTwoDecimals(gb)} GB"
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 B/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(downloaded: Long, total: Long, speed: Long): String {
        if (total <= 0L || speed <= 0L || downloaded >= total) return "--"
        val remainingSec = (total - downloaded) / speed
        return when {
            remainingSec < 60L -> "${remainingSec}秒"
            remainingSec < 3600L -> "${remainingSec / 60}分${remainingSec % 60}秒"
            else -> "${remainingSec / 3600}小时${(remainingSec % 3600) / 60}分"
        }
    }

    private fun formatOneDecimal(value: Double): String {
        val rounded = (value * 10.0).toLong() / 10.0
        return rounded.toString()
    }

    private fun formatTwoDecimals(value: Double): String {
        val rounded = (value * 100.0).toLong() / 100.0
        return rounded.toString()
    }
}
