package io.tailflow.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import io.tailflow.model.AppSettings
import io.tailflow.model.PlatformType
import io.tailflow.model.TailscaleStatus

interface TailscaleController {
    suspend fun refreshStatus(settings: AppSettings): TailscaleStatus
    suspend fun connect(settings: AppSettings): Result<String>
    suspend fun disconnect(settings: AppSettings): Result<String>
    suspend fun setExitNode(nodeIpOrId: String?, settings: AppSettings): Result<String>
    suspend fun pingPeer(ip: String, settings: AppSettings): Result<Long>
    suspend fun openTailscaleApp(): Result<String>
    suspend fun probeLocalProxy(host: String, port: Int): Boolean
}

expect object PlatformBridge {
    val platformType: PlatformType
    val platformName: String
    val defaultDownloadDir: String
    val appDataDir: String

    fun createTailscaleController(): TailscaleController
    fun copyToClipboard(text: String): Boolean
    fun openFile(path: String): Boolean
    fun openFolder(path: String): Boolean
}

expect fun Modifier.mochiLiquidGlass(
    tint: Color,
    borderColor: Color,
    cornerRadius: Dp,
    enabled: Boolean = true,
): Modifier
