package io.tailflow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.tailflow.model.FormatUtils
import io.tailflow.model.PlatformType
import io.tailflow.model.ProxyMode
import io.tailflow.model.TailscalePeer
import io.tailflow.platform.PlatformBridge
import io.tailflow.ui.theme.LocalTailFlowPalette
import io.tailflow.ui.theme.MochiBadge
import io.tailflow.ui.theme.MochiFilterChip
import io.tailflow.ui.theme.MochiGlassCard
import io.tailflow.ui.theme.MochiPillButton
import io.tailflow.ui.theme.MochiSectionTitle
import io.tailflow.ui.theme.mochiPressable
import io.tailflow.ui.theme.mochiShape
import io.tailflow.viewmodel.AppTab
import io.tailflow.viewmodel.TailFlowStore
import io.tailflow.viewmodel.TailFlowUiState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TailscaleScreen(
    state: TailFlowUiState,
    store: TailFlowStore,
    bottomPadding: PaddingValues = PaddingValues(bottom = 104.dp),
) {
    val palette = LocalTailFlowPalette.current
    val ts = state.tailscaleStatus
    val filteredPeers = ts.peers.filter { peer ->
        val q = state.peerSearchQuery.trim()
        q.isEmpty() ||
            peer.hostName.contains(q, ignoreCase = true) ||
            peer.dnsName.contains(q, ignoreCase = true) ||
            peer.os.contains(q, ignoreCase = true) ||
            peer.tailscaleIps.any { it.contains(q, ignoreCase = true) }
    }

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
        // Header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Tailscale 组网",
                        color = palette.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${PlatformBridge.platformName} · ${ts.dataSource.label}",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                    )
                }
                MochiPillButton(
                    text = if (state.isTailscaleBusy) "刷新中..." else "刷新状态",
                    primary = false,
                    enabled = !state.isTailscaleBusy,
                    onClick = { store.refreshTailscaleStatus() },
                )
            }
        }

        // Hero Connection Card
        item(key = "hero") {
            MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        MochiBadge(
                            text = if (ts.isConnected) "已连接 (${ts.backendState})" else "未连接 (${ts.backendState})",
                            color = if (ts.isConnected) palette.success else palette.warning,
                            backgroundColor = if (ts.isConnected) palette.successContainer else palette.warningContainer,
                            dotColor = if (ts.isConnected) palette.success else palette.warning,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = ts.selfNode?.hostName ?: "本机节点未就绪",
                            color = palette.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (ts.tailnetName.isNotBlank() || ts.magicDnsSuffix.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = listOf(ts.tailnetName, ts.magicDnsSuffix)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    if (ts.selfNode?.primaryIp?.isNotBlank() == true) {
                        val selfIp = ts.selfNode.primaryIp
                        Box(
                            modifier = Modifier
                                .mochiPressable { store.copyText(selfIp, "本机 Tailscale IP") }
                                .clip(mochiShape(14.dp))
                                .background(palette.primaryContainer)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = selfIp,
                                    color = palette.primary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "点击复制 IP",
                                    color = palette.primary.copy(alpha = 0.78f),
                                    fontSize = 10.sp,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Quick Stats Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(
                        label = "在线节点",
                        value = "${ts.onlinePeerCount} / ${ts.peers.size}",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Exit Node",
                        value = if (ts.currentExitNodeId.isNullOrBlank()) "未启用" else "已启用",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "版本",
                        value = ts.version.ifBlank { "--" }.substringBefore("-"),
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Primary Actions
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (PlatformBridge.platformType == PlatformType.ANDROID) {
                        MochiPillButton(
                            text = "打开 Tailscale 客户端",
                            primary = true,
                            onClick = { store.openTailscaleApp() },
                        )
                    } else {
                        if (ts.isConnected) {
                            MochiPillButton(
                                text = "断开 Tailscale",
                                primary = false,
                                danger = true,
                                enabled = !state.isTailscaleBusy,
                                onClick = { store.disconnectTailscale() },
                            )
                        } else {
                            MochiPillButton(
                                text = "连接 Tailscale",
                                primary = true,
                                enabled = !state.isTailscaleBusy,
                                onClick = { store.connectTailscale() },
                            )
                        }
                        MochiPillButton(
                            text = "打开桌面客户端",
                            primary = false,
                            onClick = { store.openTailscaleApp() },
                        )
                    }
                    MochiPillButton(
                        text = "配置 API / 代理",
                        primary = false,
                        onClick = { store.selectTab(AppTab.SETTINGS) },
                    )
                }

                if (!ts.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(mochiShape(12.dp))
                            .background(palette.warningContainer)
                            .padding(12.dp),
                    ) {
                        Text(
                            text = ts.errorMessage,
                            color = palette.warning,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        // Tailscale Proxy Integration Card (Bridges Tailscale <-> Downloader)
        item(key = "proxy-bridge") {
            MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                MochiSectionTitle(
                    title = "下载代理联动",
                    subtitle = "可将下载流量直接路由至 Tailscale 本地 SOCKS5 / HTTP 代理端口",
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MochiBadge(
                        text = "SOCKS5 :${state.settings.tailscaleSocks5Port} ${if (state.tailscaleSocks5Reachable) "可用" else "未监听"}",
                        color = if (state.tailscaleSocks5Reachable) palette.success else palette.textSecondary,
                        backgroundColor = if (state.tailscaleSocks5Reachable) palette.successContainer else palette.surfaceElevated,
                        dotColor = if (state.tailscaleSocks5Reachable) palette.success else palette.textTertiary,
                    )
                    MochiBadge(
                        text = "HTTP :${state.settings.tailscaleHttpPort} ${if (state.tailscaleHttpReachable) "可用" else "未监听"}",
                        color = if (state.tailscaleHttpReachable) palette.success else palette.textSecondary,
                        backgroundColor = if (state.tailscaleHttpReachable) palette.successContainer else palette.surfaceElevated,
                        dotColor = if (state.tailscaleHttpReachable) palette.success else palette.textTertiary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MochiFilterChip(
                        text = "默认直连",
                        selected = state.settings.defaultProxyMode == ProxyMode.DIRECT,
                        onClick = {
                            store.updateSettings { it.copy(defaultProxyMode = ProxyMode.DIRECT) }
                            store.showToast("下载默认代理已切换为：直连网络")
                        },
                    )
                    MochiFilterChip(
                        text = "默认走 TS-SOCKS5",
                        selected = state.settings.defaultProxyMode == ProxyMode.TAILSCALE_SOCKS5,
                        onClick = {
                            store.updateSettings { it.copy(defaultProxyMode = ProxyMode.TAILSCALE_SOCKS5) }
                            store.showToast("下载默认代理已切换为：Tailscale SOCKS5")
                        },
                    )
                    MochiFilterChip(
                        text = "默认走 TS-HTTP",
                        selected = state.settings.defaultProxyMode == ProxyMode.TAILSCALE_HTTP,
                        onClick = {
                            store.updateSettings { it.copy(defaultProxyMode = ProxyMode.TAILSCALE_HTTP) }
                            store.showToast("下载默认代理已切换为：Tailscale HTTP")
                        },
                    )
                }
            }
        }

        // Exit Nodes Section (if any exit node options exist)
        if (ts.availableExitNodes.isNotEmpty()) {
            item(key = "exit-nodes") {
                MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                    MochiSectionTitle(
                        title = "Exit Node 出口节点",
                        subtitle = "选择出口节点以接管全局出站流量",
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MochiFilterChip(
                            text = "关闭 Exit Node",
                            selected = ts.currentExitNodeId.isNullOrBlank(),
                            onClick = { store.setExitNode(null) },
                        )
                        ts.availableExitNodes.forEach { node ->
                            MochiFilterChip(
                                text = "${node.hostName} (${node.primaryIp})",
                                selected = node.exitNode || ts.currentExitNodeId == node.id,
                                onClick = { store.setExitNode(node.primaryIp.ifBlank { node.id }) },
                            )
                        }
                    }
                }
            }
        }

        // Peer List Header + Search
        item(key = "peers-header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MochiSectionTitle(
                    title = "Tailnet 节点 (${filteredPeers.size})",
                    subtitle = "点击 IP 复制地址，或点击 Ping 测试端到端延迟",
                )
                TextField(
                    value = state.peerSearchQuery,
                    onValueChange = { store.setPeerSearchQuery(it) },
                    label = "搜索主机名、IP 或系统...",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
        }

        if (filteredPeers.isEmpty()) {
            item(key = "peers-empty") {
                MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (ts.peers.isEmpty()) "暂无可显示的 Tailnet 节点" else "没有匹配「${state.peerSearchQuery}」的节点",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
        } else {
            items(filteredPeers, key = { it.id }) { peer ->
                PeerCard(
                    peer = peer,
                    isPinging = peer.id in state.pingingPeerIds,
                    onCopyIp = { store.copyText(peer.primaryIp, "节点 IP") },
                    onPing = { store.pingPeer(peer.id, peer.primaryIp) },
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalTailFlowPalette.current
    Column(
        modifier = modifier
            .clip(mochiShape(14.dp))
            .background(palette.surfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = palette.textTertiary,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeerCard(
    peer: TailscalePeer,
    isPinging: Boolean,
    onCopyIp: () -> Unit,
    onPing: () -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    MochiGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        contentPadding = 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (peer.online) palette.success else palette.textTertiary),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = peer.hostName,
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (peer.dnsName.isNotBlank()) {
                        Text(
                            text = peer.dnsName,
                            color = palette.textTertiary,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (peer.os.isNotBlank()) {
                MochiBadge(
                    text = peer.os.uppercase(),
                    color = palette.textSecondary,
                    backgroundColor = palette.surfaceElevated,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (peer.primaryIp.isNotBlank()) {
                MochiBadge(
                    text = peer.primaryIp,
                    color = palette.primary,
                    backgroundColor = palette.primaryContainer,
                    modifier = Modifier.mochiPressable(onClick = onCopyIp),
                )
            }
            if (peer.relay.isNotBlank()) {
                MochiBadge(
                    text = "DERP: ${peer.relay}",
                    color = palette.textSecondary,
                    backgroundColor = palette.surfaceElevated,
                )
            }
            if (peer.exitNode) {
                MochiBadge(
                    text = "当前 Exit Node",
                    color = palette.success,
                    backgroundColor = palette.successContainer,
                )
            } else if (peer.exitNodeOption) {
                MochiBadge(
                    text = "可作 Exit Node",
                    color = palette.warning,
                    backgroundColor = palette.warningContainer,
                )
            }
            if (peer.latencyMs != null) {
                MochiBadge(
                    text = "${peer.latencyMs} ms",
                    color = palette.success,
                    backgroundColor = palette.successContainer,
                )
            }
            if (peer.rxBytes > 0L || peer.txBytes > 0L) {
                MochiBadge(
                    text = "↓${FormatUtils.formatBytes(peer.rxBytes)} ↑${FormatUtils.formatBytes(peer.txBytes)}",
                    color = palette.textSecondary,
                    backgroundColor = palette.surfaceElevated,
                )
            }
        }

        if (peer.primaryIp.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MochiPillButton(
                    text = "复制 IP",
                    primary = false,
                    onClick = onCopyIp,
                )
                MochiPillButton(
                    text = if (isPinging) "Ping 中..." else "Ping 延迟",
                    primary = false,
                    enabled = !isPinging,
                    onClick = onPing,
                )
            }
        }
    }
}
