package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop

/** 顶栏玻璃的最大模糊半径（Glasmio 渐进模糊的顶端强度，向下渐隐到 0）。 */
private const val AppleTopBarBlurDp = 10f

/** 模糊带在顶栏下沿再往下延伸的长度（与 GlasmioPageBody 的 34dp 同口径），让渐变有落点。 */
private const val AppleTopBarBlurTailDp = 34f

/** 顶栏模糊从 0 到 1 的滚动距离（GlasmioHeaderCollapseDefaults.EnterBreakpoint）。 */
private const val AppleTopBarEdgeDistanceDp = 56f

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
 * 顶栏滚动边缘进度：首项滚出后直接 1；否则按滚动距离在 0..1 之间连续变化。
 * 与 Glasmio 的 `scrollEdge` 同式（`firstVisibleItemIndex > 0 → 1`，否则 offset / distance）。
 */
internal fun appleTopBarEdgeProgress(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    distancePx: Float,
): Float = if (firstVisibleItemIndex > 0) {
    1f
} else {
    (firstVisibleItemScrollOffset / distancePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
}

/** 绘制期读取的滚动边缘进度（不进重组）。 */
@Composable
internal fun rememberAppleTopBarEdgeProgress(
    state: LazyListState,
    distance: Dp = AppleTopBarEdgeDistanceDp.dp,
): State<Float> {
    val distancePx = with(LocalDensity.current) { distance.toPx().coerceAtLeast(1f) }
    return remember(state, distancePx) {
        derivedStateOf {
            appleTopBarEdgeProgress(
                firstVisibleItemIndex = state.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
                distancePx = distancePx,
            )
        }
    }
}

/** [ScrollState]（设置页那种 `verticalScroll` 列）版的滚动边缘进度。 */
@Composable
internal fun rememberAppleTopBarEdgeProgress(
    state: ScrollState,
    distance: Dp = AppleTopBarEdgeDistanceDp.dp,
): State<Float> {
    val distancePx = with(LocalDensity.current) { distance.toPx().coerceAtLeast(1f) }
    return remember(state, distancePx) {
        derivedStateOf { (state.value / distancePx).coerceIn(0f, 1f) }
    }
}

/**
 * 顶层页（今日 / 教务）共用玻璃顶栏（P3；课表页 2026-12-19 已按用户要求恢复原 WeekTopBar）。
 *
 * 2026-12-28：改成 Glasmio 的滚动边缘材质（与 GlasmioPageBody / MeiloX 同构）：
 * - 顶栏本身**不画底色带**，只用 [progressiveBlurBackdrop]：顶端 10dp、向下渐隐，
 *   模糊带铺到顶栏下沿再往下延伸 34dp，渐变才有落点；
 * - [progress] 是连续的滚动边缘进度（0..1），由 `alpha` 回调在绘制期读取——滚动时不重组；
 * - 采样的是当前顶层页自己的 [LocalAppleBackdrop]（底栏共用同一份），组件内不新增捕获层；
 * - 页面内容需要自己滚到顶栏下面（调用方给内容加 `contentPadding` 而不是整体下移），
 *   并用 `Modifier.scrollEdgeContentFade` 让内容在顶栏下方淡出；
 * - C 档（省电 / 低内存）或无捕获时退到不透明 grouped/磨砂底。
 */
@Composable
internal fun AppleGlassTopBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    /** 顶栏实测高度（含状态栏），供调用方给内容做 `scrollEdgeContentFade`。 */
    onHeightChanged: ((Dp) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppleColors.current
    val tier = LocalAppleMaterialTier.current
    val pageBackdrop = LocalAppleBackdrop.current
    val glassBackdrop = remember(pageBackdrop) { pageBackdrop?.let(::AppleGlassBackdropAdapter) }
    val density = LocalDensity.current
    var barHeightPx by remember { mutableIntStateOf(0) }
    if (onHeightChanged != null && barHeightPx > 0) {
        SideEffect { onHeightChanged(with(density) { barHeightPx.toDp() }) }
    }

    if (tier != AppleMaterialTier.Opaque && glassBackdrop != null) {
        Box(modifier = modifier.fillMaxWidth()) {
            if (barHeightPx > 0) {
                Box(
                    Modifier
                        // 模糊带要盖到顶栏下沿之外 34dp，但**不能撑高顶栏**：按无界高测量、对外报 0 高，
                        // 只负责绘制（Box 默认不裁剪子节点）。
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(
                                Constraints(
                                    maxWidth = constraints.maxWidth,
                                    maxHeight = Constraints.Infinity,
                                ),
                            )
                            layout(placeable.width, 0) { placeable.place(0, 0) }
                        }
                        .fillMaxWidth()
                        .height(with(density) { barHeightPx.toDp() } + AppleTopBarBlurTailDp.dp)
                        .progressiveBlurBackdrop(
                            backdrop = glassBackdrop,
                            active = true,
                            alpha = progress,
                            maxRadius = AppleTopBarBlurDp.dp,
                        ),
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { barHeightPx = it.height },
            ) {
                content()
            }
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
                        progress().coerceIn(0f, 1f),
                    ),
                )
            },
    ) {
        content()
    }
}
