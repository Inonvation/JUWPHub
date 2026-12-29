package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress

/**
 * 设置类二级页统一外壳（2026-12-29）：顶栏 + 16dp 页边距 + 12dp 分区间距 + 纵向滚动。
 *
 * 此前各页各写一份「AppleEdgePage + rememberScrollState + appleEdgeOuterPadding +
 * verticalScroll + appleEdgeInnerPadding + padding(16dp) + spacedBy(12dp)」，边距有 16/12 两套；
 * 侧栏页、外观页、考试设置、支持开发更是直接裸 `Scaffold` / `AppTopBar`，苹果风玻璃顶栏缺席。
 * 统一到这一处后，新设置页只写内容。
 */
@Composable
fun SettingsScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val apple = LocalAppleStyle.current
    val scrollState = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(scrollState)
    AppleEdgePage(
        title = title,
        onBack = onBack,
        progress = { glassEdge.value },
        modifier = modifier,
        actions = actions,
        windowInsets = windowInsets,
        snackbarHost = snackbarHost,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding)
                .verticalScroll(scrollState)
                .appleEdgeInnerPadding(apple, padding)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = { content() },
        )
    }
}

/**
 * [SettingsScaffold] 的懒加载版本：需要 LazyColumn 的设置页（如侧栏拖拽排序）用。
 * 苹果风下顶栏高度与底部净空折进 `contentPadding`，内容从玻璃顶栏下滚过。
 */
@Composable
fun SettingsLazyScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    snackbarHost: @Composable () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: LazyListScope.() -> Unit,
) {
    val apple = LocalAppleStyle.current
    val scrollState = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(scrollState)
    AppleEdgePage(
        title = title,
        onBack = onBack,
        progress = { glassEdge.value },
        modifier = modifier,
        actions = actions,
        windowInsets = windowInsets,
        snackbarHost = snackbarHost,
    ) { padding ->
        LazyColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding),
            contentPadding = if (apple) {
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 12.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                )
            } else {
                PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)
            },
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}
