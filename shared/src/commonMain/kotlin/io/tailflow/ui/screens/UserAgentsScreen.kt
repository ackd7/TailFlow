package io.tailflow.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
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
import io.tailflow.model.UserAgentCategory
import io.tailflow.model.UserAgentProfile
import io.tailflow.ui.theme.LocalTailFlowPalette
import io.tailflow.ui.theme.MochiBadge
import io.tailflow.ui.theme.MochiFilterChip
import io.tailflow.ui.theme.MochiGlassCard
import io.tailflow.ui.theme.MochiPillButton
import io.tailflow.ui.theme.mochiShape
import io.tailflow.viewmodel.TailFlowStore
import io.tailflow.viewmodel.TailFlowUiState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserAgentsScreen(
    state: TailFlowUiState,
    store: TailFlowStore,
    bottomPadding: PaddingValues = PaddingValues(bottom = 104.dp),
) {
    val palette = LocalTailFlowPalette.current
    var selectedCategory by remember { mutableStateOf<UserAgentCategory?>(null) }
    var editingProfile by remember { mutableStateOf<UserAgentProfile?>(null) }
    var showCreateModal by remember { mutableStateOf(false) }

    val filtered = state.userAgents.filter { ua ->
        selectedCategory == null || ua.category == selectedCategory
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
            item(key = "ua-header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "User-Agent 管理库",
                            color = palette.textPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "共 ${state.userAgents.size} 个预设与自定义 UA，可在下载时随时选用",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    MochiPillButton(
                        text = "+ 添加 UA",
                        primary = true,
                        onClick = { showCreateModal = true },
                    )
                }
            }

            item(key = "ua-categories") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MochiFilterChip(
                        text = "全部 (${state.userAgents.size})",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                    )
                    UserAgentCategory.entries.forEach { cat ->
                        val cnt = state.userAgents.count { it.category == cat }
                        MochiFilterChip(
                            text = "${cat.label} ($cnt)",
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                        )
                    }
                }
            }

            items(filtered, key = { it.id }) { ua ->
                UserAgentCard(
                    profile = ua,
                    onSetDefault = { store.setDefaultUserAgent(ua.id) },
                    onUseForDownload = { store.openNewDownloadWithUserAgent(ua.id) },
                    onCopy = { store.copyText(ua.value, "User-Agent") },
                    onEdit = { editingProfile = ua },
                    onDelete = { store.deleteUserAgent(ua.id) },
                )
            }
        }

        if (showCreateModal) {
            UserAgentEditorModal(
                initial = null,
                onDismiss = { showCreateModal = false },
                onSave = { name, value, cat, desc ->
                    store.addUserAgent(name, value, cat, desc)
                    showCreateModal = false
                },
            )
        }

        val toEdit = editingProfile
        if (toEdit != null) {
            UserAgentEditorModal(
                initial = toEdit,
                onDismiss = { editingProfile = null },
                onSave = { name, value, cat, desc ->
                    store.updateUserAgent(toEdit.id, name, value, cat, desc)
                    editingProfile = null
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserAgentCard(
    profile: UserAgentProfile,
    onSetDefault: () -> Unit,
    onUseForDownload: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    MochiGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        contentPadding = 16.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (profile.description.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = profile.description,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (profile.isDefault) {
                    MochiBadge(
                        text = "默认",
                        color = palette.success,
                        backgroundColor = palette.successContainer,
                        dotColor = palette.success,
                    )
                }
                MochiBadge(
                    text = profile.category.label,
                    color = palette.textSecondary,
                    backgroundColor = palette.surfaceElevated,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(mochiShape(12.dp))
                .background(palette.surfaceElevated)
                .border(0.75.dp, palette.borderSubtle, mochiShape(12.dp))
                .padding(10.dp),
        ) {
            Text(
                text = profile.value,
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MochiPillButton(
                text = "用此 UA 下载",
                primary = true,
                onClick = onUseForDownload,
            )
            if (!profile.isDefault) {
                MochiPillButton(
                    text = "设为默认",
                    primary = false,
                    onClick = onSetDefault,
                )
            }
            MochiPillButton(text = "复制", primary = false, onClick = onCopy)
            MochiPillButton(text = "编辑", primary = false, onClick = onEdit)
            if (!profile.isBuiltIn) {
                MochiPillButton(text = "删除", primary = false, danger = true, onClick = onDelete)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserAgentEditorModal(
    initial: UserAgentProfile?,
    onDismiss: () -> Unit,
    onSave: (name: String, value: String, category: UserAgentCategory, description: String) -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var value by remember { mutableStateOf(initial?.value.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: UserAgentCategory.CUSTOM) }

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
                .clickable(enabled = false) {},
            cornerRadius = 24.dp,
            contentPadding = 20.dp,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (initial == null) "新增 User-Agent" else "编辑 User-Agent",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "显示名称（如：定制浏览器 / 下载器）",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                TextField(
                    value = value,
                    onValueChange = { value = it },
                    label = "User-Agent 字符串",
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
                TextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "备注说明（可选）",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                Text(
                    text = "分类",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UserAgentCategory.entries.forEach { cat ->
                        MochiFilterChip(
                            text = cat.label,
                            selected = category == cat,
                            onClick = { category = cat },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    MochiPillButton(text = "取消", primary = false, onClick = onDismiss)
                    Spacer(Modifier.width(10.dp))
                    MochiPillButton(
                        text = "保存",
                        primary = true,
                        enabled = name.isNotBlank() && value.isNotBlank(),
                        onClick = { onSave(name, value, category, description) },
                    )
                }
            }
        }
    }
}
