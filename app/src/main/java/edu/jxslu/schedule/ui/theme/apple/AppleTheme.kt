package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.JuwTypography
import edu.jxslu.schedule.ui.theme.LocalSemanticColors
import edu.jxslu.schedule.ui.theme.SemanticColors

/**
 * 苹果风主题（2026-12-17，现由 JuwRoot 统一包住全部窗口）。
 *
 * 中性色为主：primary / secondary / tertiary 全部是石墨灰阶，正文、图标和按钮不再被染蓝；
 * 系统蓝只通过 [AppleStyle.accent] 留给底栏选中与高亮卡片，开关用 [AppleStyle.positive]。
 * 只在 [AppleTheme] 内为 true；全 App 其它页面仍走原有 Material3 规格。
 * 字号直接沿用默认 [JuwTypography]，不引入 Flutter 依赖。
 */
internal val LocalAppleStyle = staticCompositionLocalOf { false }

internal object AppleStyle {
    /** 苹果风卡片圆角：22dp，比原描边卡的 14dp 大一档。 */
    val CardShape = RoundedCornerShape(22.dp)

    /** iOS 系统蓝：只给选中态和高亮，不作为全局主色。 */
    fun accent(dark: Boolean): Color = appleColors(dark).tint

    /** iOS 开关的开启绿。 */
    fun positive(dark: Boolean): Color = appleColors(dark).switchOn
}

/** 苹果风的浅 / 深色方案；独立成函数，测试可以直接钉住“主色必须是中性色”。 */
internal fun appleColorScheme(dark: Boolean): ColorScheme = if (dark) AppleDark else AppleLight

@Composable
internal fun AppleTheme(
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colorScheme = appleColorScheme(dark)
    val colors = appleColors(dark)
    val materialTier = rememberAppleMaterialTier()
    MaterialTheme(
        colorScheme = colorScheme,
        // 字号与默认主题完全一致：此前 AppleTypography 把 title/body/label 普遍放大 1~3sp，
        // 全局启用后会让所有页面文字发胀，苹果风只保留配色、圆角与玻璃质感。
        typography = JuwTypography,
        shapes = AppleShapes,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalAppleStyle provides true,
            LocalAppleColors provides colors,
            LocalAppleMaterialTier provides materialTier,
            LocalSemanticColors provides if (dark) AppleDarkSemantic else AppleLightSemantic,
            content = content,
        )
    }
}

private val AppleLight = lightColorScheme(
    primary = Color(0xFF1C1C1E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5E5EA),
    onPrimaryContainer = Color(0xFF1C1C1E),
    secondary = Color(0xFF3A3A3C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E5EA),
    onSecondaryContainer = Color(0xFF1C1C1E),
    tertiary = Color(0xFF636366),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE5E5EA),
    onTertiaryContainer = Color(0xFF1C1C1E),
    error = Color(0xFFFF3B30),
    onError = Color.White,
    errorContainer = Color(0xFFFFE5E3),
    onErrorContainer = Color(0xFF8A1C17),
    background = Color(0xFFF2F2F7),
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Color(0xFF6C6C70),
    outline = Color(0xFFC7C7CC),
    outlineVariant = Color(0xFFD1D1D6),
    inverseSurface = Color(0xFF1C1C1E),
    inverseOnSurface = Color(0xFFF2F2F7),
    inversePrimary = Color(0xFFF2F2F7),
    surfaceDim = Color(0xFFE5E5EA),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFC),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFE5E5EA),
    surfaceContainerHighest = Color(0xFFD1D1D6),
)

private val AppleDark = darkColorScheme(
    primary = Color(0xFFF2F2F7),
    onPrimary = Color(0xFF1C1C1E),
    primaryContainer = Color(0xFF2C2C2E),
    onPrimaryContainer = Color(0xFFF2F2F7),
    secondary = Color(0xFFAEAEB2),
    onSecondary = Color(0xFF1C1C1E),
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color(0xFFF2F2F7),
    tertiary = Color(0xFF8E8E93),
    onTertiary = Color(0xFF1C1C1E),
    tertiaryContainer = Color(0xFF2C2C2E),
    onTertiaryContainer = Color(0xFFF2F2F7),
    error = Color(0xFFFF453A),
    onError = Color.White,
    errorContainer = Color(0xFF5A1A16),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFAEAEB2),
    outline = Color(0xFF48484A),
    outlineVariant = Color(0xFF38383A),
    inverseSurface = Color(0xFFF2F2F7),
    inverseOnSurface = Color(0xFF1C1C1E),
    inversePrimary = Color(0xFF1C1C1E),
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF2C2C2E),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
)

private val AppleLightSemantic = SemanticColors(
    success = Color(0xFF34C759),
    warning = Color(0xFFFF9500),
)

private val AppleDarkSemantic = SemanticColors(
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
)

private val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
