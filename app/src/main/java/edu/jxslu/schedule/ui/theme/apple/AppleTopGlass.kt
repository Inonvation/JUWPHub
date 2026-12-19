package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy

private const val AppleTopBarBlurStartDp = 6f
private const val AppleTopBarBlurEndDp = 16f

/** 顶部玻璃未滚动时只留很轻的底，滚动后收紧到 regular material。 */
private const val AppleTopBarTintStart = 0.20f
private const val AppleTopBarTintEnd = 0.84f

/**
 * 顶层页（今日 / 教务）共用玻璃顶栏（P3；课表页 2026-12-19 已按用户要求恢复原 WeekTopBar，
 * 不再使用本组件）。
 *
 * - 使用当前顶层页自己的 [LocalAppleBackdrop]（MainActivity 每页一份；底栏按当前路由采样同一份），
 *   组件内不新增捕获层；
 * - 内容在顶栏下方滚动；[scrolled] 为真后从“低存在感”过渡到更实的 regular 材质；
 * - 不画底部细分隔线，同时关掉 drawBackdrop 自带的默认边缘高光与投影
 *   （那两者会在顶栏下缘形成一条白线和一圈渐变暗影；2026-12-19 用户口径：顶栏不要分割线），
 *   也不做滚动后大标题收起成小标题；顶栏始终只承担背景材质变化；
 * - A/B 档走 drawBackdrop + vibrancy + blur，C 档或无捕获时退到不透明 grouped/磨砂底，
 *   不会出现只有 18%–78% 透明却没有模糊的玻璃；
 * - 颜色与进度在绘制/动效层读取，滚动期间不重组页面内容。
 */
@Composable
internal fun AppleGlassTopBar(
    scrolled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppleColors.current
    val tier = LocalAppleMaterialTier.current
    val backdrop = LocalAppleBackdrop.current
    val progress: State<Float> = animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (scrolled) AppleMotion.PressInMillis else AppleMotion.PressOutMillis,
        ),
        label = "appleTopBarGlass",
    )

    val glassModifier = if (tier != AppleMaterialTier.Opaque && backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                val p = progress.value
                vibrancy()
                blur(
                    (AppleTopBarBlurStartDp + (AppleTopBarBlurEndDp - AppleTopBarBlurStartDp) * p)
                        .dp.toPx(),
                )
            },
            // 默认 Shadow.Default 会在顶栏下缘投出一圈渐变暗影，看起来像分割线；顶栏不需要投影。
            // 默认 Highlight.Default 会沿玻璃边缘描 0.5dp 白色高光，在浅色底上就是一条白线。
            highlight = null,
            shadow = null,
            onDrawSurface = {
                val alpha = AppleTopBarTintStart +
                    (AppleTopBarTintEnd - AppleTopBarTintStart) * progress.value
                drawRect(colors.secondaryGroupedBackground.copy(alpha = alpha))
            },
        )
    } else {
        Modifier.drawBehind {
            drawRect(
                lerp(
                    colors.groupedBackground,
                    colors.glassFallback,
                    progress.value,
                ),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(glassModifier),
    ) {
        content()
    }
}
