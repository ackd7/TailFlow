package io.tailflow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.tailflow.platform.mochiLiquidGlass
import io.tailflow.ui.screens.DownloadsScreen
import io.tailflow.ui.screens.SettingsScreen
import io.tailflow.ui.screens.TailscaleScreen
import io.tailflow.ui.screens.UserAgentsScreen
import io.tailflow.ui.theme.LocalTailFlowPalette
import io.tailflow.ui.theme.MochiMotion
import io.tailflow.ui.theme.TailFlowBackground
import io.tailflow.ui.theme.TailFlowTheme
import io.tailflow.ui.theme.mochiPressable
import io.tailflow.ui.theme.mochiShape
import io.tailflow.viewmodel.AppTab
import io.tailflow.viewmodel.TailFlowStore
import io.tailflow.viewmodel.TailFlowUiState
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text

@Composable
fun TailFlowApp(
    store: TailFlowStore = remember { TailFlowStore() },
) {
    val state by store.uiState.collectAsState()

    DisposableEffect(store) {
        onDispose { store.dispose() }
    }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2800L)
            store.clearToast()
        }
    }

    TailFlowTheme(
        themeMode = state.settings.themeMode,
        enableLiquidGlass = state.settings.enableLiquidGlass,
        enableG2Corners = state.settings.enableG2Corners,
    ) {
        TailFlowBackground(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 760.dp

                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        MochiLiquidSideRail(
                            state = state,
                            onSelectTab = { store.selectTab(it) },
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            TabContent(
                                state = state,
                                store = store,
                                bottomPadding = PaddingValues(bottom = 28.dp),
                            )
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        TabContent(
                            state = state,
                            store = store,
                            bottomPadding = PaddingValues(bottom = 104.dp),
                        )
                        MochiLiquidBottomBar(
                            state = state,
                            onSelectTab = { store.selectTab(it) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                        )
                    }
                }

                // Floating Liquid Glass Toast
                AnimatedVisibility(
                    visible = state.toastMessage != null,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp, start = 20.dp, end = 20.dp),
                ) {
                    val palette = LocalTailFlowPalette.current
                    Box(
                        modifier = Modifier
                            .shadow(10.dp, mochiShape(18.dp))
                            .mochiLiquidGlass(
                                tint = palette.surfaceGlass,
                                borderColor = palette.primary.copy(alpha = 0.45f),
                                cornerRadius = 18.dp,
                                enabled = palette.enableLiquidGlass,
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = state.toastMessage.orEmpty(),
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    state: TailFlowUiState,
    store: TailFlowStore,
    bottomPadding: PaddingValues,
) {
    AnimatedContent(
        targetState = state.selectedTab,
        transitionSpec = {
            fadeIn(animationSpec = MochiMotion.springSnappy()) togetherWith
                fadeOut(animationSpec = MochiMotion.springSnappy())
        },
        label = "tabTransition",
    ) { tab ->
        when (tab) {
            AppTab.TAILSCALE -> TailscaleScreen(state = state, store = store, bottomPadding = bottomPadding)
            AppTab.DOWNLOADS -> DownloadsScreen(state = state, store = store, bottomPadding = bottomPadding)
            AppTab.USER_AGENTS -> UserAgentsScreen(state = state, store = store, bottomPadding = bottomPadding)
            AppTab.SETTINGS -> SettingsScreen(state = state, store = store, bottomPadding = bottomPadding)
        }
    }
}

@Composable
private fun MochiLiquidBottomBar(
    state: TailFlowUiState,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalTailFlowPalette.current
    val barShape = mochiShape(28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (palette.isDark) 18.dp else 12.dp,
                shape = barShape,
                ambientColor = Color.Black.copy(alpha = 0.25f),
                spotColor = Color.Black.copy(alpha = 0.25f),
            )
            .mochiLiquidGlass(
                tint = palette.surfaceGlass,
                borderColor = palette.borderSubtle,
                cornerRadius = 28.dp,
                enabled = palette.enableLiquidGlass,
            )
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTab.entries.forEach { tab ->
            val selected = state.selectedTab == tab
            val pillBg by animateColorAsState(
                targetValue = if (selected) palette.primaryContainer else Color.Transparent,
                animationSpec = MochiMotion.springSnappy(),
                label = "bottomPillBg",
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) palette.primary else palette.textSecondary,
                animationSpec = MochiMotion.springSnappy(),
                label = "bottomText",
            )
            val badgeCount = if (tab == AppTab.DOWNLOADS) state.activeDownloadCount else 0

            Box(
                modifier = Modifier
                    .weight(1f)
                    .mochiPressable(scaleDown = 0.94f) { onSelectTab(tab) }
                    .clip(mochiShape(22.dp))
                    .background(pillBg)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (tab == AppTab.TAILSCALE) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.tailscaleStatus.isConnected) palette.success else palette.textTertiary,
                                ),
                        )
                    }
                    Text(
                        text = if (badgeCount > 0) "${tab.shortTitle} ($badgeCount)" else tab.shortTitle,
                        color = textColor,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MochiLiquidSideRail(
    state: TailFlowUiState,
    onSelectTab: (AppTab) -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    Column(
        modifier = Modifier
            .width(220.dp)
            .fillMaxHeight()
            .padding(start = 14.dp, top = 14.dp, bottom = 14.dp)
            .shadow(
                elevation = if (palette.isDark) 14.dp else 8.dp,
                shape = mochiShape(24.dp),
                ambientColor = Color.Black.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.16f),
            )
            .mochiLiquidGlass(
                tint = palette.surfaceGlass,
                borderColor = palette.borderSubtle,
                cornerRadius = 24.dp,
                enabled = palette.enableLiquidGlass,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(
                text = "TailFlow",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.tailscaleStatus.isConnected) palette.success else palette.warning,
                        ),
                )
                Text(
                    text = if (state.tailscaleStatus.isConnected) "Tailscale 在线" else "Tailscale 未连接",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        AppTab.entries.forEach { tab ->
            val selected = state.selectedTab == tab
            val bg by animateColorAsState(
                targetValue = if (selected) palette.primaryContainer else Color.Transparent,
                animationSpec = MochiMotion.springSnappy(),
                label = "railBg",
            )
            val fg by animateColorAsState(
                targetValue = if (selected) palette.primary else palette.textSecondary,
                animationSpec = MochiMotion.springSnappy(),
                label = "railFg",
            )
            val badgeCount = if (tab == AppTab.DOWNLOADS) state.activeDownloadCount else 0

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .mochiPressable(scaleDown = 0.96f) { onSelectTab(tab) }
                    .clip(mochiShape(16.dp))
                    .background(bg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = tab.title,
                    color = fg,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.primary)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = badgeCount.toString(),
                            color = palette.onPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // Default UA Quick Indicator
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(mochiShape(14.dp))
                .background(palette.surfaceElevated)
                .padding(10.dp),
        ) {
            Text(
                text = "当前默认 UA",
                color = palette.textTertiary,
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = state.defaultUserAgent.name,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
