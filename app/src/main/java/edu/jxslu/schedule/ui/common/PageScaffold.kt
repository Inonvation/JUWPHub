package edu.jxslu.schedule.ui.common

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.Motion

/**
 * 二级页几何口径的唯一出处（2026-10-18 新增）。
 *
 * 为什么要有这个文件：审查发现 14 个二级页目录各自演化——顶栏标题 22sp/16sp 两套、
 * 卡片间距 8/10/12 三档、列表内边距两套、空态 5 套、首帧加载 5 种、提示宿主两套、
 * 弹窗动画 12 处错或缺。这些都不是"某个页面写错了"，而是**口径只活在文档和记忆里**，
 * 没人能保证下一个新页面照做。
 *
 * 所以把口径做成 API：新页面用 [PageScaffold] 就从结构上对了，不需要记住任何数值；
 * 要偏离只能显式传参，评审时一眼能看见。
 *
 * 与 `ui-common.md` 的分工：那份文件讲**为什么**（观感与已知的坑），本文件是它的
 * 可执行版本。改这里的数值等于改全 App 的二级页排版，改前先过一遍 DESIGN §3.2。
 */
object PageDefaults {
    /** 页面左右边距：全 App 二级页统一 16dp。 */
    val Horizontal = 16.dp

    /** 卡片列表的纵向间距：统一 10dp（原 8/12 两套并入）。 */
    val CardSpacing = 10.dp

    /**
     * 列表内容内边距。
     *
     * 顶 `vertical = 12.dp`：与 [edu.jxslu.schedule.ui.common.AppCardDefaults.Padding]
     * 的横向 14dp 组合后，首张卡的文字左缘落在 16 + 14 = 30dp，与今日页课程卡一致。
     */
    val ContentPadding = PaddingValues(horizontal = Horizontal, vertical = 12.dp)

    /**
     * 顶栏标题：16sp Medium。
     *
     * 全 App 二级页原为两套——`TopAppBar` 默认 `titleLarge`(22sp SemiBold) 与显式
     * `titleMedium`(16sp Medium) 各占一半。这里取后者：二级页标题是"当前位置"而非
     * 主窗口的"页面名"，16sp 与今日页/课表页的大标题（22sp）形成层级差，
     * 且长标题（「学业完成情况」「培养方案与课程设置」）在 360dp 屏上留得住右侧动作区。
     */
    val TitleStyle: TextStyle
        @Composable get() = MaterialTheme.typography.titleMedium
}

/**
 * 空态的声明式描述。
 *
 * 只给 [PageScaffold] 用：传 null = 不空（正常渲染 [PageScaffold] 的 content），
 * 传进来 = 渲染 [EmptyHint] 并跳过 content。**不要把空态写进 content**——
 * 那样 loading 与 empty 可能同时成立，又回到"先空态再跳数据"。
 */
data class PageEmpty(
    val title: String,
    val body: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

/**
 * 列表型二级页骨架：顶栏 + 提示宿主 + [LazyColumn]（统一边距与间距）+ 加载/空态。
 *
 * 四件事由骨架保证，调用方不需要再写：
 * 1. **提示宿主**是 [AppSnackbarHost]（不是裸 `SnackbarHost`——那会让浅色主题下出现
 *    近黑浮条、且没有语气图标）；
 * 2. **加载 > 空态 > 内容**的判定顺序，且 `loading` 与 `empty` 都在视口内居中
 *    （原来"学业/培养方案"首帧是一屏纯空白、"实习基地"是裸转圈）；
 * 3. 顶栏标题带 `Ellipsis`，长标题不会把右侧动作区挤没；
 * 4. **骨架 → 内容交叉淡入**（`Motion.reveal()`）。此前是硬切：一屏骨架"啪"地变成列表，
 *    读起来像页面闪了一下。只淡这一段——空态是硬切（理由见下方实现处的注释）。
 *
 * 用法：
 * ```
 * PageScaffold(
 *     title = "考试安排", onBack = onBack, snackbar = snackbar,
 *     refreshing = busy,
 *     onRefresh = { refresh() },
 *     loading = snapshot == null,
 *     loadingText = "正在读取考试安排",
 *     empty = if (rows.isEmpty()) PageEmpty("还没有考试安排", "…", "从教务更新", ::refresh) else null,
 * ) {
 *     items(rows) { ExamCard(it) }
 * }
 * ```
 *
 * [content] 只在 `loading == false && empty == null` 时执行，所以不用自己判空。
 *
 * 下拉刷新（2026-12-24 补齐列表型骨架）：传了 [onRefresh] 才包一层 [PullToRefreshBox]，
 * 未传的页面一个像素都不变。刷新指示器驻留统一走 [rememberRefreshHold]；空态 / 加载态
 * 额外套一层可滚动容器，否则没有可滚动子节点就接不住下拉手势。
 *
 * [overlay]：盖在列表之上、顶栏与提示宿主之下的覆盖层（悬浮搜索等）。参数是内容区
 * 需要额外避让的底部 insets——苹果风内容铺满整屏时是导航栏净空，默认主题已在
 * Scaffold padding 里让过位，给 0。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    loading: Boolean = false,
    loadingText: String = "正在读取…",
    empty: PageEmpty? = null,
    /** 下拉刷新状态；仅 [onRefresh] 非 null 时生效。 */
    refreshing: Boolean = false,
    /** 传了才启用下拉刷新（口径同 [PageScaffoldColumn]）。 */
    onRefresh: (() -> Unit)? = null,
    /**
     * 列表内边距。默认 [PageDefaults.ContentPadding]（16/12）。
     * 迁移老页面时传它原来的值，保证「只换骨架、不动排版」——观感要改是另一件事。
     */
    contentPadding: PaddingValues = PageDefaults.ContentPadding,
    /** 卡片间距，默认 [PageDefaults.CardSpacing]（10dp）。同上：迁移时先传原值。 */
    spacing: Dp = PageDefaults.CardSpacing,
    overlay: @Composable BoxScope.(PaddingValues) -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val collapsed by remember(state) {
        derivedStateOf {
            state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        }
    }
    // 苹果风（2026-12-28）：内容铺到顶栏下面，顶栏用 Glasmio 渐进模糊采样页面内容。
    val pageContent: @Composable (Boolean, PaddingValues) -> Unit = { refreshable, pad ->
        if (!loading && empty != null) {
            PageStaticSlot(refreshable = refreshable) {
                EmptyHint(
                    title = empty.title,
                    body = empty.body,
                    actionLabel = empty.actionLabel,
                    onAction = empty.onAction,
                )
            }
        } else {
            Crossfade(
                targetState = loading,
                modifier = Modifier.fillMaxSize(),
                animationSpec = Motion.reveal(),
                label = "pageLoading",
            ) { isLoading ->
                if (isLoading) {
                    PageStaticSlot(refreshable = refreshable) {
                        LoadingHint(loadingText, modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    LazyColumn(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = pad,
                        verticalArrangement = Arrangement.spacedBy(spacing),
                    ) {
                        content()
                    }
                }
            }
        }
    }
    val refreshableContent: @Composable (Modifier, PaddingValues, Dp, PaddingValues) -> Unit =
        { containerModifier, pad, indicatorTop, overlayInsets ->
            if (onRefresh == null) {
                Box(Modifier.fillMaxSize().then(containerModifier)) {
                    pageContent(false, pad)
                    overlay(overlayInsets)
                }
            } else {
                val refreshHold = rememberRefreshHold(busy = refreshing)
                val pullState = rememberPullToRefreshState()
                PullToRefreshBox(
                    isRefreshing = refreshHold.isRefreshing,
                    onRefresh = {
                        refreshHold.begin()
                        onRefresh()
                    },
                    modifier = Modifier.fillMaxSize().then(containerModifier),
                    state = pullState,
                    indicator = {
                        AppleRefreshIndicator(
                            state = pullState,
                            isRefreshing = refreshHold.isRefreshing,
                            topInset = indicatorTop,
                        )
                    },
                ) {
                    pageContent(true, pad)
                    overlay(overlayInsets)
                }
            }
        }
    if (LocalAppleStyle.current) {
        val edge = rememberAppleTopBarEdgeProgress(state)
        AppleScrollEdgeHost(
            title = title,
            onBack = onBack,
            actions = actions,
            progress = { edge.value },
            modifier = modifier,
            snackbar = snackbar,
            floatingActionButton = floatingActionButton,
        ) { inner ->
            refreshableContent(
                Modifier,
                PaddingValues(
                    start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                    top = contentPadding.calculateTopPadding() + inner.calculateTopPadding(),
                    end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
                    bottom = contentPadding.calculateBottomPadding(),
                ),
                inner.calculateTopPadding(),
                PaddingValues(bottom = inner.calculateBottomPadding()),
            )
        }
        return
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = title,
                onBack = onBack,
                actions = actions,
                titleStyle = PageDefaults.TitleStyle,
                scrolled = collapsed,
            )
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
        floatingActionButton = floatingActionButton,
    ) { padding ->
        refreshableContent(Modifier.padding(padding), contentPadding, 0.dp, PaddingValues(0.dp))
    }
}

/**
 * 加载 / 空态的静态槽。普通 Box 不可滚动，外面挂了 PullToRefreshBox 也接不住下拉；
 * 启用下拉时改为「至少一屏高的可滚动 Column」，居中仍按视口高度算。
 */
@Composable
private fun PageStaticSlot(
    refreshable: Boolean,
    content: @Composable () -> Unit,
) {
    if (!refreshable) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}

/**
 * 表单 / 设置型二级页骨架：与 [PageScaffold] 同标题、同边距、同提示宿主，
 * 但内容是可滚动的 [Column] 而不是列表。
 *
 * 用于设置类页面（一行行 [SettingItem] 堆起来、不需要 lazy）。列表用 [PageScaffold]。
 *
 * 下拉刷新（2026-11-05 新增，U净 首先用上）：传了 [onRefresh] 才包一层
 * [PullToRefreshBox]——不传的页面一个像素都不变。刷新指示器挂在内容容器顶边
 * （与胖乖 / 趣智 / 消费流水页同一口径），`isRefreshing` 由调用方的状态给。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffoldColumn(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalAppleStyle.current) {
        val scrollState = rememberScrollState()
        val edge = rememberAppleTopBarEdgeProgress(scrollState)
        AppleScrollEdgeHost(
            title = title,
            onBack = onBack,
            actions = actions,
            progress = { edge.value },
            modifier = modifier,
            snackbar = snackbar,
            floatingActionButton = floatingActionButton,
        ) { inner ->
            val column: @Composable (Modifier) -> Unit = { innerModifier ->
                Column(
                    modifier = innerModifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(top = inner.calculateTopPadding())
                        .padding(PageDefaults.ContentPadding),
                    verticalArrangement = Arrangement.spacedBy(PageDefaults.CardSpacing),
                    content = content,
                )
            }
            if (onRefresh == null) {
                column(Modifier)
            } else {
            val refreshHold = rememberRefreshHold(busy = refreshing)
            val pullState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = refreshHold.isRefreshing,
                onRefresh = {
                    refreshHold.begin()
                    onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
                state = pullState,
                indicator = {
                    AppleRefreshIndicator(
                        state = pullState,
                        isRefreshing = refreshHold.isRefreshing,
                        topInset = inner.calculateTopPadding(),
                    )
                },
            ) {
                column(Modifier)
            }
            }
        }
        return
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = title,
                onBack = onBack,
                actions = actions,
                titleStyle = PageDefaults.TitleStyle,
            )
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
        floatingActionButton = floatingActionButton,
    ) { padding ->
        val column: @Composable (Modifier) -> Unit = { inner ->
            Column(
                modifier = inner
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(PageDefaults.ContentPadding),
                verticalArrangement = Arrangement.spacedBy(PageDefaults.CardSpacing),
                content = content,
            )
        }
        if (onRefresh == null) {
            column(Modifier.padding(padding))
        } else {
            // 指示器驻留走 RefreshHold（2026-11-05）：调用方给的 [refreshing] 是各自的
            // loading 标志，直接接 M3 会漏出「点亮 → 收 → 再点亮」的抽搐（根因见 RefreshHoldGate）。
            val refreshHold = rememberRefreshHold(busy = refreshing)
            PullToRefreshBox(
                isRefreshing = refreshHold.isRefreshing,
                onRefresh = {
                    refreshHold.begin()
                    onRefresh()
                },
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                column(Modifier)
            }
        }
    }
}
