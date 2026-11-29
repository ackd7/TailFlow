package io.tailflow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.tailflow.model.PlatformType
import io.tailflow.model.ProxyMode
import io.tailflow.model.ThemeMode
import io.tailflow.platform.PlatformBridge
import io.tailflow.ui.theme.LocalTailFlowPalette
import io.tailflow.ui.theme.MochiFilterChip
import io.tailflow.ui.theme.MochiGlassCard
import io.tailflow.ui.theme.MochiPillButton
import io.tailflow.ui.theme.MochiSectionTitle
import io.tailflow.viewmodel.TailFlowStore
import io.tailflow.viewmodel.TailFlowUiState
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: TailFlowUiState,
    store: TailFlowStore,
    bottomPadding: PaddingValues = PaddingValues(bottom = 104.dp),
) {
    val palette = LocalTailFlowPalette.current
    val settings = state.settings

    var cliPath by remember(settings.tailscaleCliPath) { mutableStateOf(settings.tailscaleCliPath) }
    var controlUrl by remember(settings.tailscaleControlUrl) { mutableStateOf(settings.tailscaleControlUrl) }
    var apiKey by remember(settings.tailscaleApiKey) { mutableStateOf(settings.tailscaleApiKey) }
    var tailnet by remember(settings.tailscaleTailnet) { mutableStateOf(settings.tailscaleTailnet) }
    var socksPort by remember(settings.tailscaleSocks5Port) { mutableStateOf(settings.tailscaleSocks5Port.toString()) }
    var httpPort by remember(settings.tailscaleHttpPort) { mutableStateOf(settings.tailscaleHttpPort.toString()) }
    var downloadDir by remember(settings.defaultDownloadDir) { mutableStateOf(settings.defaultDownloadDir) }
    var customProxyHost by remember(settings.customProxyHost) { mutableStateOf(settings.customProxyHost) }
    var customProxyPort by remember(settings.customProxyPort) { mutableStateOf(settings.customProxyPort.toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = bottomPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "set-header") {
            Column {
                Text(
                    text = "应用设置",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Tailscale 组网、下载代理与液态玻璃外观配置",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        // Appearance Card
        item(key = "set-appearance") {
            MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                MochiSectionTitle(
                    title = "外观与动效",
                    subtitle = "基于 Miuix + Mochi 风格（G2 连续圆角 / 液态玻璃）",
                )
                Spacer(Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        MochiFilterChip(
                            text = mode.label,
                            selected = settings.themeMode == mode,
                            onClick = { store.updateSettings { it.copy(themeMode = mode) } },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                SettingSwitchRow(
                    title = "液态玻璃材质 (Liquid Glass)",
                    subtitle = "卡片与浮动导航栏启用半透明高光材质（Android 13+ 启用 AGSL 着色器）",
                    checked = settings.enableLiquidGlass,
                    onCheckedChange = { checked ->
                        store.updateSettings { it.copy(enableLiquidGlass = checked) }
                    },
                )

                Spacer(Modifier.height(12.dp))

                SettingSwitchRow(
                    title = "G2 连续圆角 (Squircle)",
                    subtitle = "使用平滑连续曲率圆角替代传统几何圆角",
                    checked = settings.enableG2Corners,
                    onCheckedChange = { checked ->
                        store.updateSettings { it.copy(enableG2Corners = checked) }
                    },
                )
            }
        }

        // Tailscale Config Card
        item(key = "set-tailscale") {
            MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                MochiSectionTitle(
                    title = "Tailscale 配置",
                    subtitle = "Windows 默认调用本地 CLI；Android 与跨平台均可配置 Control API v2",
                )
                Spacer(Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (PlatformBridge.platformType != PlatformType.ANDROID) {
                        TextField(
                            value = cliPath,
                            onValueChange = { cliPath = it },
                            label = "Tailscale CLI 路径（默认 tailscale）",
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        TextField(
                            value = controlUrl,
                            onValueChange = { controlUrl = it },
                            label = "自定义 Control URL / Headscale（可选）",
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                    }
                    TextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = "Tailscale Control API Key（tskey-api-...，可选）",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    TextField(
                        value = tailnet,
                        onValueChange = { tailnet = it },
                        label = "Tailnet 名称（默认 - 表示当前账号默认 Tailnet）",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextField(
                            value = socksPort,
                            onValueChange = { socksPort = it.filter(Char::isDigit) },
                            label = "Tailscale SOCKS5 端口",
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        TextField(
                            value = httpPort,
                            onValueChange = { httpPort = it.filter(Char::isDigit) },
                            label = "Tailscale HTTP 端口",
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        MochiPillButton(
                            text = "保存并刷新 Tailscale",
                            primary = true,
                            onClick = {
                                store.updateSettings {
                                    it.copy(
                                        tailscaleCliPath = cliPath.trim().ifBlank { "tailscale" },
                                        tailscaleControlUrl = controlUrl.trim(),
                                        tailscaleApiKey = apiKey.trim(),
                                        tailscaleTailnet = tailnet.trim().ifBlank { "-" },
                                        tailscaleSocks5Port = socksPort.toIntOrNull()?.coerceIn(1, 65535) ?: 1055,
                                        tailscaleHttpPort = httpPort.toIntOrNull()?.coerceIn(1, 65535) ?: 1055,
                                    )
                                }
                                store.showToast("Tailscale 配置已保存")
                                store.refreshTailscaleStatus()
                            },
                        )
                    }
                }
            }
        }

        // Download & Proxy Config Card
        item(key = "set-download") {
            MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                MochiSectionTitle(
                    title = "下载与代理设置",
                    subtitle = "配置默认保存位置、并发任务数以及自定义代理地址",
                )
                Spacer(Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextField(
                        value = downloadDir,
                        onValueChange = { downloadDir = it },
                        label = "默认下载目录",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )

                    Text(
                        text = "最大同时下载任务数：${settings.maxConcurrentDownloads}",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1, 2, 3, 5, 8).forEach { count ->
                            MochiFilterChip(
                                text = "$count 个并发",
                                selected = settings.maxConcurrentDownloads == count,
                                onClick = { store.updateSettings { it.copy(maxConcurrentDownloads = count) } },
                            )
                        }
                    }

                    Text(
                        text = "默认下载代理模式",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProxyMode.entries.forEach { mode ->
                            MochiFilterChip(
                                text = mode.shortLabel,
                                selected = settings.defaultProxyMode == mode,
                                onClick = { store.updateSettings { it.copy(defaultProxyMode = mode) } },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextField(
                            value = customProxyHost,
                            onValueChange = { customProxyHost = it },
                            label = "自定义代理主机",
                            modifier = Modifier.weight(1.4f),
                            singleLine = true,
                        )
                        TextField(
                            value = customProxyPort,
                            onValueChange = { customProxyPort = it.filter(Char::isDigit) },
                            label = "端口",
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        MochiPillButton(
                            text = "保存下载设置",
                            primary = true,
                            onClick = {
                                store.updateSettings {
                                    it.copy(
                                        defaultDownloadDir = downloadDir.trim().ifBlank { PlatformBridge.defaultDownloadDir },
                                        customProxyHost = customProxyHost.trim().ifBlank { "127.0.0.1" },
                                        customProxyPort = customProxyPort.toIntOrNull()?.coerceIn(1, 65535) ?: 7890,
                                    )
                                }
                                store.showToast("下载设置已保存")
                            },
                        )
                    }
                }
            }
        }

        // About Card
        item(key = "set-about") {
            MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                MochiSectionTitle(
                    title = "关于 TailFlow",
                    subtitle = "v1.0.0 · Compose Multiplatform (Android & Windows)",
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "集成 Tailscale 组网状态管理与多 User-Agent 断点续传下载器。UI 设计融合 compose-miuix-ui/miuix 与 feice11/mochi-compose 的 G2 连续圆角、弹性动效和液态玻璃语言。",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
