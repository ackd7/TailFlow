package io.tailflow.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.tailflow.model.ThemeMode
import io.tailflow.platform.mochiLiquidGlass
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.LocalSquircleEnabled
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class G2SquircleShape(
    private val cornerRadius: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val radiusPx = with(density) { cornerRadius.toPx() }
            .coerceAtMost(minOf(size.width, size.height) / 2f)
        val path = Path().apply {
            addSquircleRect(
                width = size.width,
                height = size.height,
                cornerRadius = radiusPx,
            )
        }
        return Outline.Generic(path)
    }
}

object MochiMotion {
    fun <T> springBouncy() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    fun <T> springSnappy() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium,
    )

    fun <T> springGentle() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow,
    )
}

@Immutable
data class TailFlowPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundAccent: Color,
    val surface: Color,
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val enableLiquidGlass: Boolean,
    val enableG2Corners: Boolean,
)

private val LightTailFlowPalette = TailFlowPalette(
    isDark = false,
    background = Color(0xFFF3F6FB),
    backgroundAccent = Color(0xFFE7EFFA),
    surface = Color(0xFFFFFFFF),
    surfaceGlass = Color(0xD6FFFFFF),
    surfaceElevated = Color(0xFFF7F9FC),
    borderSubtle = Color(0x22000000),
    primary = Color(0xFF2563EB),
    primaryContainer = Color(0x1F2563EB),
    onPrimary = Color(0xFFFFFFFF),
    success = Color(0xFF16A34A),
    successContainer = Color(0x1E16A34A),
    warning = Color(0xFFD97706),
    warningContainer = Color(0x1FD97706),
    danger = Color(0xFFDC2626),
    dangerContainer = Color(0x1FDC2626),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textTertiary = Color(0xFF94A3B8),
    enableLiquidGlass = true,
    enableG2Corners = true,
)

private val DarkTailFlowPalette = TailFlowPalette(
    isDark = true,
    background = Color(0xFF0B111E),
    backgroundAccent = Color(0xFF111A2E),
    surface = Color(0xFF151F32),
    surfaceGlass = Color(0xCC182338),
    surfaceElevated = Color(0xFF1D2940),
    borderSubtle = Color(0x2EFFFFFF),
    primary = Color(0xFF60A5FA),
    primaryContainer = Color(0x2B60A5FA),
    onPrimary = Color(0xFF071426),
    success = Color(0xFF4ADE80),
    successContainer = Color(0x264ADE80),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0x26FBBF24),
    danger = Color(0xFFF87171),
    dangerContainer = Color(0x26F87171),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textTertiary = Color(0xFF64748B),
    enableLiquidGlass = true,
    enableG2Corners = true,
)

val LocalTailFlowPalette = staticCompositionLocalOf { LightTailFlowPalette }

@Composable
fun TailFlowTheme(
    themeMode: ThemeMode,
    enableLiquidGlass: Boolean,
    enableG2Corners: Boolean,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = (if (darkTheme) DarkTailFlowPalette else LightTailFlowPalette).copy(
        enableLiquidGlass = enableLiquidGlass,
        enableG2Corners = enableG2Corners,
    )
    val miuixColors = if (darkTheme) darkColorScheme() else lightColorScheme()

    CompositionLocalProvider(
        LocalTailFlowPalette provides palette,
        LocalSquircleEnabled provides enableG2Corners,
    ) {
        MiuixTheme(colors = miuixColors) {
            content()
        }
    }
}

@Composable
fun mochiShape(radius: Dp = 20.dp): Shape {
    val palette = LocalTailFlowPalette.current
    return if (palette.enableG2Corners) {
        G2SquircleShape(radius)
    } else {
        RoundedCornerShape(radius)
    }
}

fun Modifier.mochiPressable(
    enabled: Boolean = true,
    scaleDown: Float = 0.965f,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleDown else 1f,
        animationSpec = MochiMotion.springSnappy(),
        label = "mochiPressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
}

@Composable
fun MochiGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    val shape = mochiShape(cornerRadius)
    Column(
        modifier = modifier
            .shadow(
                elevation = if (palette.isDark) 10.dp else 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.35f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.35f else 0.08f),
            )
            .mochiLiquidGlass(
                tint = palette.surfaceGlass,
                borderColor = palette.borderSubtle,
                cornerRadius = cornerRadius,
                enabled = palette.enableLiquidGlass,
            )
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun MochiBadge(
    text: String,
    color: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
) {
    val shape = mochiShape(10.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun MochiPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    danger: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = LocalTailFlowPalette.current
    val bgColor = when {
        !enabled -> palette.borderSubtle
        danger -> palette.danger
        primary -> palette.primary
        else -> palette.surfaceElevated
    }
    val contentColor = when {
        !enabled -> palette.textTertiary
        danger -> Color.White
        primary -> palette.onPrimary
        else -> palette.textPrimary
    }
    val shape = mochiShape(14.dp)
    Box(
        modifier = modifier
            .mochiPressable(enabled = enabled, onClick = onClick)
            .clip(shape)
            .background(bgColor)
            .then(
                if (!primary && !danger) {
                    Modifier.border(0.75.dp, palette.borderSubtle, shape)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun MochiFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalTailFlowPalette.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) palette.primary else palette.surfaceElevated,
        animationSpec = MochiMotion.springSnappy(),
        label = "chipBg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) palette.onPrimary else palette.textSecondary,
        animationSpec = MochiMotion.springSnappy(),
        label = "chipFg",
    )
    val shape = mochiShape(12.dp)
    Box(
        modifier = modifier
            .mochiPressable(onClick = onClick)
            .clip(shape)
            .background(bgColor)
            .border(
                width = 0.75.dp,
                color = if (selected) Color.Transparent else palette.borderSubtle,
                shape = shape,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fgColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun MochiSectionTitle(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalTailFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun TailFlowBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = LocalTailFlowPalette.current
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            palette.backgroundAccent,
            palette.background,
            palette.background,
        ),
    )
    Box(
        modifier = modifier.background(bgBrush),
    ) {
        content()
    }
}
