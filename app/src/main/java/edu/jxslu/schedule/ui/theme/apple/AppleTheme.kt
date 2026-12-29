package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import edu.jxslu.schedule.domain.ThemePalette
import edu.jxslu.schedule.ui.theme.JuwTypography
import edu.jxslu.schedule.ui.theme.LocalSemanticColors
import edu.jxslu.schedule.ui.theme.SemanticColors
import io.github.neoruaa.glasmio.core.GlasmioShapes
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.rememberSharedGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop

/**
 * 苹果风主题（2026-12-17，现由 JuwRoot 统一包住全部窗口）。
 *
 * 中性色为主：primary / secondary / tertiary 全部是石墨灰阶，正文、图标和按钮不再被染蓝；
 * 强调色只通过 [AppleColors.tint] 留给底栏选中、高亮卡片与主操作（随「主题配色」切换，
 * 见 [appleAccent]），开关用 [AppleStyle.positive]。
 * 只在 [AppleTheme] 内为 true；全 App 其它页面仍走原有 Material3 规格。
 * 字号直接沿用默认 [JuwTypography]，不引入 Flutter 依赖。
 */
internal val LocalAppleStyle = staticCompositionLocalOf { false }

internal object AppleStyle {
    /** 苹果风卡片圆角：22dp 连续圆角（Glasmio / capsule），比原描边卡的 14dp 大一档。 */
    val CardShape = ContinuousRoundedRectangle(22.dp)

    /** iOS 开关的开启绿。 */
    fun positive(dark: Boolean): Color = appleColors(dark).switchOn
}

/** 苹果风的浅 / 深色方案；独立成函数，测试可以直接钉住“主色必须是中性色”。 */
internal fun appleColorScheme(dark: Boolean): ColorScheme = if (dark) AppleDark else AppleLight

/** 苹果风玻璃在当前设备上的实际生效策略（API 31/32 强制降级，见 [appleGlassPolicy]）。 */
internal data class AppleGlassPolicy(
    val liquidGlassEnabled: Boolean,
    val reduceTransparency: Boolean,
)

/**
 * Glasmio 0.1.7 的 AGSL 折射/玻璃材质需要 Android 13+（API 33）。
 * 不支持时强制关闭 Liquid Glass、强制开启「降低透明度」，与 MeiloX 同口径。
 */
internal fun appleGlassPolicy(
    shaderEffectsSupported: Boolean,
    liquidGlassEnabled: Boolean,
    reduceTransparency: Boolean,
): AppleGlassPolicy = AppleGlassPolicy(
    liquidGlassEnabled = shaderEffectsSupported && liquidGlassEnabled,
    reduceTransparency = !shaderEffectsSupported || reduceTransparency,
)

@Composable
internal fun AppleTheme(
    enabled: Boolean = true,
    palette: ThemePalette = ThemePalette.SkyBlue,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colorScheme = appleColorScheme(dark)
    // 「主题配色」在苹果风下只换强调色（tint），底色与中性灰阶不随配色漂移。
    val colors = appleColors(dark, palette)
    val materialTier = rememberAppleMaterialTier()
    val glassColors = remember(dark, colors.tint) {
        defaultGlassColors(isDark = dark, accent = colors.tint)
    }
    val glassBackdrop = rememberCanvasBackdrop(glassColors.groupedBackground)
    // 2026-12-28：整窗页面内容捕获（与 MeiloX 同构）。弹窗 / 底部弹层 / 玻璃控件都在独立窗口里
    // 采样 LocalBlurBackdrop，只有纯色画布时弹窗背后是「平涂」而不是被模糊的页面内容；
    // 这里录一份本窗口内容并共享给它，弹窗、弹层、返回钮才真正透出背后的页面。
    val pageContentBackdrop = rememberLayerBackdrop()
    val sharedBlurBackdrop = rememberSharedGlassBackdrop(glassBackdrop, pageContentBackdrop)
    GlasmioTheme(
        isDark = dark,
        colorScheme = colorScheme,
        // 字号与默认主题完全一致：苹果风只保留配色、连续圆角与 Glasmio 玻璃质感。
        typography = JuwTypography,
        colors = glassColors,
        appearance = LocalGlassAppearance.current,
        dimensions = LocalGlassDimensions.current,
        shapes = AppleGlasmioShapes,
    ) {
        CompositionLocalProvider(
            LocalGlassBackdrop provides glassBackdrop,
            // GlasmioBottomSheet / 玻璃弹层的 backdrop 默认读 LocalBlurBackdrop（默认实现直接 error），
            // 这里给「画布底 + 本窗口页面内容」的共享 backdrop：跨窗口采样到真实页面内容。
            LocalBlurBackdrop provides sharedBlurBackdrop,
            LocalContentColor provides colorScheme.onBackground,
            // 苹果风不画 Material 涟漪（按压反馈由 appPressable 的底色 / 自带缩放承担）：
            // 这里关掉 M3 组件内部 ripple()（IconButton、DropdownMenuItem 等）的绘制，默认主题不受影响。
            LocalRippleConfiguration provides null,
            LocalAppleStyle provides true,
            LocalAppleColors provides colors,
            LocalAppleMaterialTier provides materialTier,
            LocalSemanticColors provides if (dark) AppleDarkSemantic else AppleLightSemantic,
        ) {
            // 页面内容层：录进 pageContentBackdrop，供独立窗口里的玻璃弹窗 / 弹层 / 返回钮采样。
            Box(Modifier.fillMaxSize().layerBackdrop(pageContentBackdrop)) {
                content()
            }
        }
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

private val AppleGlasmioShapes = GlasmioShapes(
    extraSmall = ContinuousRoundedRectangle(2.dp),
    small = ContinuousRoundedRectangle(4.dp),
    medium = ContinuousRoundedRectangle(8.dp),
    large = ContinuousRoundedRectangle(16.dp),
    extraLarge = ContinuousRoundedRectangle(32.dp),
)
