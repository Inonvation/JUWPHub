package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.theme.Motion
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.GlasmioTopBar
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01

/**
 * 苹果风顶栏的圆形液态玻璃返回钮（引导页顶栏也复用同一枚）。
 *
 * 2026-12-28：改走 Glasmio 0.1.7 的 [GlasmioIconButton]（GlassSurface 圆钮，默认 44dp，
 * 与 Apple 的 Ø44pt 命中区一致）。材质分档交给 Glasmio（Liquid Glass / 降低透明度），
 * 不再自建 Kyant backdrop 捕获层；触感仍走 App 的「触感反馈」总开关。
 */
@Composable
internal fun AppleCircleBackButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = HugeIcons.ArrowLeft01,
) {
    val colors = LocalAppleColors.current
    val haptics = rememberAppHaptics()
    GlasmioIconButton(
        onClick = {
            haptics.tap()
            onClick()
        },
        modifier = modifier,
        size = AppleChromeMetrics.BackVisualSizeDp.dp,
    ) {
        AppIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.tint,
            modifier = Modifier.size(22.dp),
            size = 22.dp,
        )
    }
}

/**
 * 苹果风二级页 / 设置页顶栏。
 *
 * 2026-12-28：排版改走 Glasmio 的 [GlasmioTopBar]（54dp 高、左右 16dp 边距、居中标题、
 * 有副标题时换 15sp SemiBold + 12sp 副标题，导航槽与动作槽按实测宽度避让标题）。
 * 返回钮是 [AppleCircleBackButton]；右侧动作仍由调用方给，颜色统一成 `tint`。
 *
 * 背景仍是分组底色（静态页不做整屏捕获）；长列表滚动后底边 0.5dp 细线由本组件画。
 * 需要整页玻璃的滚动顶栏只有今日 / 教务两页（见 AppleTopGlass.kt）。
 */
@Composable
internal fun ApplePageTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** 长列表滚动后出现 0.5dp 底部细线；静态设置页保持不传（false）。 */
    scrolled: Boolean = false,
    backContentDescription: String = "返回",
    actions: @Composable RowScope.() -> Unit = {},
    /** 透明模式：顶栏自己不画底色（由 AppleScrollEdgeHost 的渐进模糊承担材质）。 */
    transparent: Boolean = false,
    /**
     * 返回钮玻璃采样用的页面捕获（捕获层必须把页面底色一起录进去，否则采到透明会发灰）。
     * 不传则退回主题的纯色画布 backdrop（只有磨砂高光，不透出背后内容）。
     */
    backdrop: Backdrop? = null,
) {
    val colors = LocalAppleColors.current
    val dividerProgress by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(
            durationMillis = AppleChromeMetrics.DividerFadeMillis,
            easing = Motion.standard,
        ),
        label = "appleTopBarDivider",
    )
    GlasmioTopBar(
        title = title,
        subtitle = subtitle,
        modifier = modifier
            .fillMaxWidth()
            .then(if (transparent) Modifier else Modifier.background(colors.groupedBackground))
            .drawWithContent {
                drawContent()
                if (!transparent && dividerProgress > 0f) {
                    val stroke = 0.5.dp.toPx()
                    drawLine(
                        color = colors.separator.copy(alpha = 0.55f * dividerProgress),
                        start = Offset(0f, size.height - stroke / 2f),
                        end = Offset(size.width, size.height - stroke / 2f),
                        strokeWidth = stroke,
                    )
                }
            }
            .windowInsetsPadding(pinnedStatusBars()),
        navigation = if (onBack != null) {
            {
                if (backdrop != null) {
                    CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                        AppleCircleBackButton(
                            onClick = onBack,
                            contentDescription = backContentDescription,
                        )
                    }
                } else {
                    AppleCircleBackButton(
                        onClick = onBack,
                        contentDescription = backContentDescription,
                    )
                }
            }
        } else {
            null
        },
        actions = {
            // GlasmioTopBar 会把 LocalContentColor 设成玻璃内容色；这里保持原苹果风的 tint 动作色。
            CompositionLocalProvider(LocalContentColor provides colors.tint) { actions() }
        },
    )
}
