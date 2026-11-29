package io.tailflow.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.tailflow.model.DownloadStatus
import io.tailflow.model.DownloadTask
import io.tailflow.model.FormatUtils
import io.tailflow.model.ProxyMode
import io.tailflow.model.UserAgentProfile
import io.tailflow.ui.theme.LocalTailFlowPalette
import io.tailflow.ui.theme.MochiBadge
import io.tailflow.ui.theme.MochiFilterChip
import io.tailflow.ui.theme.MochiGlassCard
import io.tailflow.ui.theme.MochiMotion
import io.tailflow.ui.theme.MochiPillButton
import io.tailflow.ui.theme.mochiPressable
import io.tailflow.ui.theme.mochiShape
import io.tailflow.viewmodel.DownloadFilter
import io.tailflow.viewmodel.TailFlowStore
import io.tailflow.viewmodel.TailFlowUiState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadsScreen(
    state: TailFlowUiState,
    store: TailFlowStore,
    bottomPadding: PaddingValues = PaddingValues(bottom = 104.dp),
) {
    val palette = LocalTailFlowPalette.current
    var showNewDownloadDialog by remember { mutableStateOf(false) }
    var initialUaIdForDialog by remember { mutableStateOf<String?>(null) }
    var switchUaTask by remember { mutableStateOf<DownloadTask?>(null) }

    LaunchedEffect(state.prefillUserAgentIdForNewDownload) {
        val prefill = state.prefillUserAgentIdForNewDownload
        if (prefill != null) {
            initialUaIdForDialog = prefill
            showNewDownloadDialog = true
            store.clearPrefillUserAgent()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = bottomPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            item(key = "dl-header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "多 UA 下载中心",
                            color = palette.textPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (state.activeDownloadCount > 0) {
                                "${state.activeDownloadCount} 个活跃任务 · ${FormatUtils.formatSpeed(state.totalDownloadSpeed)}"
                            } else {
                                "支持每次下载自选 User-Agent 与 Tailscale 代理路由"
                            },
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    MochiPillButton(
                        text = "+ 新建下载",
                        primary = true,
                        onClick = {
                            initialUaIdForDialog = state.defaultUserAgent.id
                            showNewDownloadDialog = true
                        },
                    )
                }
            }

            // Filter Pills
            item(key = "dl-filters") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DownloadFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            DownloadFilter.ALL -> state.tasks.size
                            DownloadFilter.ACTIVE -> state.tasks.count {
                                it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                            }
                            DownloadFilter.COMPLETED -> state.tasks.count { it.status == DownloadStatus.COMPLETED }
                            DownloadFilter.STOPPED -> state.tasks.count {
                                it.status == DownloadStatus.PAUSED ||
                                    it.status == DownloadStatus.FAILED ||
                                    it.status == DownloadStatus.CANCELLED
                            }
                        }
                        MochiFilterChip(
                            text = "${filter.label} ($count)",
                            selected = state.downloadFilter == filter,
                            onClick = { store.setDownloadFilter(filter) },
                        )
                    }
                }
            }

            if (state.filteredTasks.isEmpty()) {
                item(key = "dl-empty") {
                    MochiGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "暂无下载任务",
                            color = palette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "点击右上角「+ 新建下载」，输入链接并选择任意 User-Agent（浏览器、curl、aria2、网盘或自定义 UA）即可开始下载。",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            } else {
                items(state.filteredTasks, key = { it.id }) { task ->
                    DownloadTaskCard(
                        task = task,
                        onPause = { store.pauseDownload(task.id) },
                        onResume = { store.resumeDownload(task.id) },
                        onSwitchUa = { switchUaTask = task },
                        onOpenFile = { store.openTaskFile(task) },
                        onOpenFolder = { store.openTaskFolder(task) },
                        onCopyUrl = { store.copyText(task.url, "下载链接") },
                        onDelete = { store.deleteDownload(task.id, deleteLocalFile = false) },
                    )
                }
            }
        }

        if (showNewDownloadDialog) {
            NewDownloadModal(
                userAgents = state.userAgents,
                initialUaId = initialUaIdForDialog ?: state.defaultUserAgent.id,
                defaultSaveDir = state.settings.defaultDownloadDir,
                defaultProxyMode = state.settings.defaultProxyMode,
                onDismiss = { showNewDownloadDialog = false },
                onConfirm = { url, fileName, saveDir, uaId, uaName, uaValue, proxyMode, headers ->
                    store.startNewDownload(
                        url = url,
                        customFileName = fileName,
                        saveDir = saveDir,
                        userAgentId = uaId,
                        userAgentName = uaName,
                        userAgentValue = uaValue,
                        proxyMode = proxyMode,
                        customHeadersRaw = headers,
                    )
                    showNewDownloadDialog = false
                },
            )
        }

        val taskForSwitch = switchUaTask
        if (taskForSwitch != null) {
            SwitchUserAgentModal(
                task = taskForSwitch,
                userAgents = state.userAgents,
                onDismiss = { switchUaTask = null },
                onSelect = { ua ->
                    store.retryDownloadWithUserAgent(taskForSwitch.id, ua)
                    switchUaTask = null
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSwitchUa: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenFolder: () -> Unit,
    onCopyUrl: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = task.progress,
        animationSpec = MochiMotion.springGentle(),
        label = "dlProgress",
    )

    val (statusColor, statusBg) = when (task.status) {
        DownloadStatus.DOWNLOADING -> palette.primary to palette.primaryContainer
        DownloadStatus.QUEUED -> palette.warning to palette.warningContainer
        DownloadStatus.COMPLETED -> palette.success to palette.successContainer
        DownloadStatus.PAUSED -> palette.textSecondary to palette.surfaceElevated
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> palette.danger to palette.dangerContainer
    }

    MochiGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        contentPadding = 16.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.fileName,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = task.url,
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            MochiBadge(
                text = task.status.label,
                color = statusColor,
                backgroundColor = statusBg,
                dotColor = statusColor,
            )
        }

        Spacer(Modifier.height(10.dp))

        // User-Agent + Proxy Badges
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MochiBadge(
                text = "UA: ${task.userAgentName}",
                color = palette.primary,
                backgroundColor = palette.primaryContainer,
            )
            MochiBadge(
                text = task.proxyMode.shortLabel,
                color = palette.textSecondary,
                backgroundColor = palette.surfaceElevated,
            )
            if (task.supportsResume) {
                MochiBadge(
                    text = "断点续传",
                    color = palette.success,
                    backgroundColor = palette.successContainer,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Progress Bar
        val trackShape = mochiShape(8.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(trackShape)
                .background(palette.surfaceElevated),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(trackShape)
                    .background(statusColor),
            )
        }

        Spacer(Modifier.height(8.dp))

        // Metrics Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sizeText = if (task.totalBytes > 0L) {
                "${FormatUtils.formatBytes(task.downloadedBytes)} / ${FormatUtils.formatBytes(task.totalBytes)}"
            } else {
                FormatUtils.formatBytes(task.downloadedBytes)
            }
            Text(
                text = sizeText,
                color = palette.textSecondary,
                fontSize = 12.sp,
            )

            val rightText = when (task.status) {
                DownloadStatus.DOWNLOADING -> {
                    val pct = (task.progress * 100).toInt()
                    val eta = FormatUtils.formatEta(task.downloadedBytes, task.totalBytes, task.speedBytesPerSec)
                    "$pct% · ${FormatUtils.formatSpeed(task.speedBytesPerSec)} · 剩余 $eta"
                }
                DownloadStatus.COMPLETED -> "100% 完成"
                else -> "${(task.progress * 100).toInt()}%"
            }
            Text(
                text = rightText,
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        if (!task.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(mochiShape(10.dp))
                    .background(palette.dangerContainer)
                    .padding(10.dp),
            ) {
                Text(
                    text = "错误：${task.errorMessage}",
                    color = palette.danger,
                    fontSize = 12.sp,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Action Buttons
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (task.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    MochiPillButton(text = "暂停", primary = false, onClick = onPause)
                }
                DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                    MochiPillButton(
                        text = if (task.status == DownloadStatus.PAUSED) "继续下载" else "重试",
                        primary = true,
                        onClick = onResume,
                    )
                    MochiPillButton(text = "切换 UA 重试", primary = false, onClick = onSwitchUa)
                }
                DownloadStatus.COMPLETED -> {
                    MochiPillButton(text = "打开文件", primary = true, onClick = onOpenFile)
                    MochiPillButton(text = "打开目录", primary = false, onClick = onOpenFolder)
                }
            }
            MochiPillButton(text = "复制链接", primary = false, onClick = onCopyUrl)
            MochiPillButton(text = "删除", primary = false, danger = true, onClick = onDelete)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewDownloadModal(
    userAgents: List<UserAgentProfile>,
    initialUaId: String,
    defaultSaveDir: String,
    defaultProxyMode: ProxyMode,
    onDismiss: () -> Unit,
    onConfirm: (
        url: String,
        fileName: String,
        saveDir: String,
        uaId: String,
        uaName: String,
        uaValue: String,
        proxyMode: ProxyMode,
        customHeaders: String,
    ) -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    var url by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var saveDir by remember { mutableStateOf(defaultSaveDir) }
    var selectedUaId by remember { mutableStateOf(initialUaId) }
    var useCustomOneOffUa by remember { mutableStateOf(false) }
    var customOneOffUa by remember { mutableStateOf("") }
    var selectedProxyMode by remember { mutableStateOf(defaultProxyMode) }
    var customHeaders by remember { mutableStateOf("") }

    val selectedProfile = userAgents.firstOrNull { it.id == selectedUaId } ?: userAgents.first()
    val effectiveUaName = if (useCustomOneOffUa) "临时自定义 UA" else selectedProfile.name
    val effectiveUaValue = if (useCustomOneOffUa) customOneOffUa.trim() else selectedProfile.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        MochiGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .clickable(enabled = false) {},
            cornerRadius = 24.dp,
            contentPadding = 20.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "新建下载任务",
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )

                TextField(
                    value = url,
                    onValueChange = { url = it },
                    label = "下载链接 (http:// 或 https://)",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = "文件名（留空自动识别）",
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    TextField(
                        value = saveDir,
                        onValueChange = { saveDir = it },
                        label = "保存目录",
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }

                // User-Agent Selection Section (Core Feature)
                Text(
                    text = "选择下载 User-Agent",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    userAgents.forEach { ua ->
                        MochiFilterChip(
                            text = if (ua.isDefault) "${ua.name} ★" else ua.name,
                            selected = !useCustomOneOffUa && selectedUaId == ua.id,
                            onClick = {
                                useCustomOneOffUa = false
                                selectedUaId = ua.id
                            },
                        )
                    }
                    MochiFilterChip(
                        text = "+ 临时自定义 UA",
                        selected = useCustomOneOffUa,
                        onClick = { useCustomOneOffUa = true },
                    )
                }

                if (useCustomOneOffUa) {
                    TextField(
                        value = customOneOffUa,
                        onValueChange = { customOneOffUa = it },
                        label = "输入本次下载使用的自定义 User-Agent",
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(mochiShape(12.dp))
                            .background(palette.surfaceElevated)
                            .border(0.75.dp, palette.borderSubtle, mochiShape(12.dp))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = selectedProfile.value,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }

                // Proxy Route Selection
                Text(
                    text = "网络代理路由",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProxyMode.entries.forEach { mode ->
                        MochiFilterChip(
                            text = mode.shortLabel,
                            selected = selectedProxyMode == mode,
                            onClick = { selectedProxyMode = mode },
                        )
                    }
                }

                TextField(
                    value = customHeaders,
                    onValueChange = { customHeaders = it },
                    label = "附加请求头（可选，每行 Key: Value，如 Referer: https://...）",
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    MochiPillButton(
                        text = "取消",
                        primary = false,
                        onClick = onDismiss,
                    )
                    Spacer(Modifier.width(10.dp))
                    MochiPillButton(
                        text = "开始下载",
                        primary = true,
                        enabled = url.isNotBlank() && effectiveUaValue.isNotBlank(),
                        onClick = {
                            onConfirm(
                                url,
                                fileName,
                                saveDir,
                                if (useCustomOneOffUa) "ua-oneoff" else selectedProfile.id,
                                effectiveUaName,
                                effectiveUaValue,
                                selectedProxyMode,
                                customHeaders,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchUserAgentModal(
    task: DownloadTask,
    userAgents: List<UserAgentProfile>,
    onDismiss: () -> Unit,
    onSelect: (UserAgentProfile) -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(onClick = onDismiss)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        MochiGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clickable(enabled = false) {},
            cornerRadius = 24.dp,
            contentPadding = 18.dp,
        ) {
            Text(
                text = "切换 User-Agent 并重试",
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "当前任务：${task.fileName}",
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                userAgents.forEach { ua ->
                    val isCurrent = ua.id == task.userAgentId
                    val itemShape = mochiShape(14.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .mochiPressable { onSelect(ua) }
                            .clip(itemShape)
                            .background(if (isCurrent) palette.primaryContainer else palette.surfaceElevated)
                            .border(
                                width = if (isCurrent) 1.dp else 0.75.dp,
                                color = if (isCurrent) palette.primary else palette.borderSubtle,
                                shape = itemShape,
                            )
                            .padding(12.dp),
                    ) {
                        Text(
                            text = if (isCurrent) "${ua.name}（当前）" else ua.name,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = ua.value,
                            color = palette.textTertiary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                MochiPillButton(text = "关闭", primary = false, onClick = onDismiss)
            }
        }
    }
}
