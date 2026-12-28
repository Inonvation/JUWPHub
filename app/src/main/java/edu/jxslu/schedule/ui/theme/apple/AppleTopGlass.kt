package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop

/** 顶栏玻璃的最大模糊半径（Glasmio 渐进模糊的顶端强度，向下渐隐到 0）。 */
private const val AppleTopBarBlurDp = 16f

/** 顶部玻璃未滚动时只留很轻的底，滚动后收紧到 regular material。 */
private const val AppleTopBarTintStart = 0.20f
private const val AppleTopBarTintEnd = 0.84f

/**
 * 把底栏与顶栏共用的 Kyant 页面捕获包成 Glasmio 的 [Backdrop]。
 *
 * Glasmio 的玻璃材质只认自己的 Backdrop 接口；这里转发到同一份 Kyant `LayerBackdrop`，
 * 让 Glasmio 的渐进模糊直接采样它，**不新增第二层 `layerBackdrop`**（每屏捕获 ≤1 的红线）。
 * 底栏（`AppleTabBar`）仍直接用 Kyant 采样同一份捕获，两者看到的是同一张页面图。
 */
private class AppleGlassBackdropAdapter(
    private val delegate: com.kyant.backdrop.Backdrop,
) : Backdrop {
    override val isCoordinatesDependent: Boolean get() = delegate.isCoordinatesDependent

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(delegate) { drawBackdrop(density, coordinates, layerBlock) }
    }
}

/**
 * 顶层页（今日 / 教务）共用玻璃顶栏（P3；课表页 2026-12-19 已按用户要求恢复原 WeekTopBar，
 * 不再使用本组件）。
 *
 * 2026-12-28：材质从 Kyant `drawBackdrop` 换成 Glasmio 的 [progressiveBlurBackdrop]
 * （iOS 26 滚动边缘材质：顶端最实、向页面渐隐）。
 * - 采样的是当前顶层页自己的 [LocalAppleBackdrop]（MainActivity 每页一份；底栏按当前路由采样同一份），
 *   组件内不新增捕获层；
 * - 内容在顶栏下方滚动；[scrolled] 为真后模糊与底色从「低存在感」过渡到更实的 regular 材质；
 * - 不画底部细分隔线，也不做滚动后大标题收起成小标题（2026-12-19 用户口径：顶栏不要分割线）；
 * - C 档（省电 / 低内存）或无捕获时退到不透明 grouped/磨砂底，不会出现只有透明却没有模糊的玻璃；
 * - 进度在绘制期读取（`alpha` 回调与 `drawBehind`），滚动期间不重组页面内容。
 */
@Composable
internal fun AppleGlassTopBar(
    scrolled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppleColors.current
    val tier = LocalAppleMaterialTier.current
    val pageBackdrop = LocalAppleBackdrop.current
    val glassBackdrop = remember(pageBackdrop) { pageBackdrop?.let(::AppleGlassBackdropAdapter) }
    val progress: State<Float> = animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (scrolled) AppleMotion.PressInMillis else AppleMotion.PressOutMillis,
        ),
        label = "appleTopBarGlass",
    )

    if (tier != AppleMaterialTier.Opaque && glassBackdrop != null) {
        Box(modifier = modifier.fillMaxWidth()) {
            // ① Glasmio 渐进模糊：整块顶栏高度，顶端 16dp、向下渐隐；alpha 跟滚动进度。
            Box(
                Modifier
                    .matchParentSize()
                    .progressiveBlurBackdrop(
                        backdrop = glassBackdrop,
                        active = true,
                        alpha = { progress.value },
                        maxRadius = AppleTopBarBlurDp.dp,
                    ),
            )
            // ② 材质底色叠在模糊之上、内容之下（与 Kyant 时期 onDrawSurface 的叠法一致）。
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val alpha = AppleTopBarTintStart +
                            (AppleTopBarTintEnd - AppleTopBarTintStart) * progress.value
                        drawRect(colors.secondaryGroupedBackground.copy(alpha = alpha))
                    },
            )
            content()
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    lerp(
                        colors.groupedBackground,
                        colors.glassFallback,
                        progress.value,
                    ),
                )
            },
    ) {
        content()
    }
}
