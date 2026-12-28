package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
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
    subtitle: String? = null,
    snackbar: SnackbarHostState? = null,
    snackbarHost: (@Composable () -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable (PaddingValues) -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barHeight = with(LocalDensity.current) { barHeightPx.toDp() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val pageBackground = containerColor
    Scaffold(
        modifier = modifier,
        snackbarHost = {
            when {
                snackbarHost != null -> snackbarHost()
                snackbar != null -> AppSnackbarHost(snackbar)
            }
        },
        floatingActionButton = floatingActionButton,
        bottomBar = bottomBar,
        containerColor = pageBackground,
    ) { inner ->
        Box(Modifier.fillMaxSize().background(pageBackground)) {
            // 内容层：捕获给顶栏的渐进模糊，同时在顶栏下方渐隐。
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    // 底色要录进捕获层（GlasmioPageBody 同款）：返回钮采到的是页面底色 + 背后内容，
                    // 少了这行采到透明，玻璃圆钮会发灰。
                    .background(pageBackground)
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
                    subtitle = subtitle,
                    transparent = true,
                    backdrop = backdrop,
                )
            }
        }
    }
}

/**
 * 二级页统一壳（2026-12-28）：页面只写一份内容，苹果风 / 默认主题两种外壳由这里切。
 *
 * - 默认主题：原来的 `Scaffold` + [AppTopBar]，[content] 拿到的是 Scaffold 的 `padding`（顶栏整体下移），
 *   与迁移前逐像素一致。
 * - 苹果风：走 [AppleScrollEdgeHost] —— 内容铺满整屏，[content] 拿到的 `padding` 只有上下两条
 *   （top = 顶栏高度、bottom = 导航栏净空，左右为 0），页面要把它放进**滚动容器内部**：
 *   `verticalScroll` 之后 `.padding(padding)`，或列表 `contentPadding = 原值 + padding`。
 *   于是内容会从顶栏下面滚过，顶栏的渐进模糊与内容淡出才看得见。
 *
 * 调用方用 `val apple = LocalAppleStyle.current` 判断该把 padding 放在滚动容器外（默认主题）
 * 还是内（苹果风），见 [appleEdgeOuterPadding] / [appleEdgeInnerPadding]。
 */
@Composable
fun AppleEdgePage(
    title: String,
    onBack: (() -> Unit)?,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    titleStyle: TextStyle? = null,
    subtitle: String? = null,
    subtitleStyle: TextStyle? = null,
    subtitleColor: Color = Color.Unspecified,
    backIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    snackbarHost: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    if (!LocalAppleStyle.current) {
        Scaffold(
            modifier = modifier,
            containerColor = containerColor,
            contentWindowInsets = contentWindowInsets,
            topBar = {
                AppTopBar(
                    title = title,
                    onBack = onBack,
                    actions = actions,
                    windowInsets = windowInsets,
                    titleStyle = titleStyle,
                    subtitle = subtitle,
                    subtitleStyle = subtitleStyle,
                    subtitleColor = subtitleColor,
                    backIcon = backIcon,
                )
            },
            snackbarHost = snackbarHost,
            bottomBar = bottomBar,
            floatingActionButton = floatingActionButton,
            content = content,
        )
        return
    }
    AppleScrollEdgeHost(
        title = title,
        onBack = onBack,
        progress = progress,
        modifier = modifier,
        actions = actions,
        subtitle = subtitle,
        snackbarHost = snackbarHost,
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        containerColor = containerColor,
        content = content,
    )
}

/** 默认主题：Scaffold 的 padding 作用在滚动容器**外**（整块内容下移）。苹果风：不作用（内容铺到顶栏下）。 */
fun Modifier.appleEdgeOuterPadding(apple: Boolean, padding: PaddingValues): Modifier =
    then(if (apple) Modifier else Modifier.padding(padding))

/** 苹果风：把顶栏高度与底部净空放进滚动容器**内**。默认主题：不作用（已在外面让过位）。 */
fun Modifier.appleEdgeInnerPadding(apple: Boolean, padding: PaddingValues): Modifier =
    then(if (apple) Modifier.padding(padding) else Modifier)

/**
 * 下拉刷新指示器：苹果风下内容铺满整屏，指示器要单独让开顶栏（[topInset] = 顶栏高度），
 * 否则会落在透明顶栏与状态栏后面。默认主题传 0.dp，与 M3 默认指示器逐像素一致。
 */
@Composable
fun BoxScope.AppleRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    PullToRefreshDefaults.Indicator(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier
            .align(Alignment.TopCenter)
            .padding(top = topInset),
    )
}
