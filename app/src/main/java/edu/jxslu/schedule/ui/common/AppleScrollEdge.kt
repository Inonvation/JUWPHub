package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade

/**
 * 顶栏背后的 Glasmio 渐进模糊带：顶端 10dp、向下渐隐，并向下延伸 34dp。
 * 只负责绘制，不参与布局（`layout` 报 0 高），不会把顶栏撑高。
 */
@Composable
fun AppleScrollEdgeBlur(
    backdrop: io.github.neoruaa.glasmio.glass.render.Backdrop,
    progress: () -> Float,
    barHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    if (barHeight <= 0.dp) return
    Box(
        modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(maxWidth = constraints.maxWidth, maxHeight = Constraints.Infinity),
                )
                layout(placeable.width, 0) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .height(barHeight + 34.dp)
            .progressiveBlurBackdrop(
                backdrop = backdrop,
                active = true,
                alpha = progress,
                maxRadius = 10.dp,
            ),
    )
}

/**
 * 苹果风「滚动边缘」页壳（2026-12-28，与 MeiloX / GlasmioPageBody 同构）。
 *
 * 二级页默认把内容放在顶栏下方，内容永远滚不到顶栏下面，所以没有可模糊的东西。
 * 这里改成：内容铺满整屏、[content] 用收到的 [PaddingValues] 作为**内容内边距**（不是整体下移），
 * 于是列表/滚动内容会从顶栏下方经过；顶栏自己不画底色，改用 Glasmio 的
 * `progressiveBlurBackdrop` 采样页面内容，内容再用 `scrollEdgeContentFade` 向页面底色渐隐。
 *
 * 只在苹果风分支调用；默认主题仍走原来的 `Scaffold` + `AppTopBar`。
 */
@Composable
fun AppleScrollEdgeHost(
    title: String,
    onBack: (() -> Unit)?,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    snackbar: SnackbarHostState? = null,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barHeight = with(LocalDensity.current) { barHeightPx.toDp() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val pageBackground = MaterialTheme.colorScheme.background
    Scaffold(
        modifier = modifier,
        snackbarHost = { if (snackbar != null) AppSnackbarHost(snackbar) },
        floatingActionButton = floatingActionButton,
        containerColor = pageBackground,
    ) { inner ->
        Box(Modifier.fillMaxSize().background(pageBackground)) {
            // 内容层：捕获给顶栏的渐进模糊，同时在顶栏下方渐隐。
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .scrollEdgeContentFade(
                        progress = progress,
                        headerHeight = barHeight,
                        headerTop = statusTop,
                        solidBackgroundColor = pageBackground,
                    ),
            ) {
                content(PaddingValues(top = barHeight, bottom = inner.calculateBottomPadding()))
            }
            // 顶栏层：先画渐进模糊带（向下延伸 34dp 但不参与布局），再画透明顶栏。
            Box(Modifier.fillMaxWidth().onSizeChanged { barHeightPx = it.height }) {
                AppleScrollEdgeBlur(backdrop = backdrop, progress = progress, barHeight = barHeight)
                AppTopBar(
                    title = title,
                    onBack = onBack,
                    actions = actions,
                    transparent = true,
                )
            }
        }
    }
}
