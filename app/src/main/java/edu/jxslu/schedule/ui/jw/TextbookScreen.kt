package edu.jxslu.schedule.ui.jw

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.JwImportActivity
import edu.jxslu.schedule.data.jw.JwUrls
import edu.jxslu.schedule.data.repo.TextbookSync
import edu.jxslu.schedule.domain.Textbook
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.PageEmpty
import edu.jxslu.schedule.ui.common.PageScaffold
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.jwvw.JwWebActionButton
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 教务 → 教材（2026-10-20）。
 *
 * 数据已经在 Room 的 `textbooks` 表里，按当前课表学期整批展示；不再用网页占位。
 * 顶栏外链图标打开教务「学生教材确认」壳页，走统一的 [JwImportActivity] 浏览窗口。
 * 下拉刷新（2026-12-28）按当前课表学期重抓一次：每个学期的教材清单不同，
 * 导入课表时顺带抓的那一次可能因会话失效静默失败，也需要换学期后手动重取。
 */
@Composable
fun TextbookScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember(context) { Graph.repository(context) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    var term by remember { mutableStateOf<String?>(null) }
    var termLoaded by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val books by produceState<List<Textbook>?>(initialValue = null) {
        repo.textbooksForCurrentTerm.collect { value = it }
    }

    LaunchedEffect(Unit) {
        term = runCatching { repo.currentTerm() }.getOrNull()
        termLoaded = true
    }

    fun refresh() {
        if (refreshing) return
        haptics.tap()
        refreshing = true
        scope.launch {
            val current = runCatching { repo.currentTerm() }.getOrNull()
            term = current
            termLoaded = true
            val result = if (current.isNullOrBlank()) {
                TextbookSync.Result.Skipped
            } else {
                Graph.textbookSync(context).syncForTerm(current)
            }
            refreshing = false
            snackbar.showNotice(
                AppNoticeVisuals(
                    message = when (result) {
                        is TextbookSync.Result.Updated ->
                            if (result.books == 0) {
                                "${result.term} 还没有教材"
                            } else {
                                "已更新：${result.term} 共 ${result.books} 本教材"
                            }
                        is TextbookSync.Result.Failed -> "刷新失败：${result.reason}"
                        TextbookSync.Result.Skipped -> "当前课表还没有学期号，先导入课表"
                        TextbookSync.Result.InProgress -> "正在刷新教材，稍后再试"
                    },
                    tone = when (result) {
                        is TextbookSync.Result.Updated ->
                            if (result.books == 0) NoticeTone.Info else NoticeTone.Success
                        is TextbookSync.Result.Failed -> NoticeTone.Error
                        TextbookSync.Result.InProgress -> NoticeTone.Info
                        TextbookSync.Result.Skipped -> NoticeTone.Warning
                    },
                ),
            )
        }
    }

    val groups = remember(books) {
        books.orEmpty().groupBy { it.courseName }.toSortedMap()
    }
    val empty = books?.isEmpty() == true
    val noTerm = termLoaded && term.isNullOrBlank()

    PageScaffold(
        title = "教材",
        onBack = onBack,
        snackbar = snackbar,
        actions = { JwWebActionButton("教材", JwUrls.TEXTBOOK_QUERY) },
        refreshing = refreshing,
        onRefresh = { refresh() },
        loading = books == null,
        loadingText = "正在读取教材",
        empty = if (empty) {
            PageEmpty(
                title = "还没有教材数据",
                body = if (noTerm) {
                    "当前课表还没有学期号；导入课表后会自动抓取本学期教材。"
                } else {
                    "导入课表后会自动抓取本学期教材；下拉可重新读取本学期的教材清单，" +
                        "也可以先去教务网页核对。"
                },
                actionLabel = if (noTerm) "去导入课表" else "刷新教材",
                onAction = {
                    if (noTerm) {
                        JwImportActivity.start(context)
                    } else {
                        refresh()
                    }
                },
            )
        } else null,
    ) {
        if (!term.isNullOrBlank()) {
            item {
                Text(
                    text = "$term 学期",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                )
            }
        }
        items(groups.entries.toList(), key = { it.key }) { (course, list) ->
            // 切学期后整份清单会被替换，逐门卡平滑进出（key 是课程名，见上）
            AppCard(modifier = Modifier.animateItem(), contentPadding = PaddingValues(0.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = course,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${list.size} 本",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                }
                list.forEach { book ->
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )
                    BookRow(book)
                }
            }
        }
    }
}

@Composable
private fun BookRow(book: Textbook) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Text(
            text = book.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        val sub = listOf(book.author, book.press, book.edition, book.isbn)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        if (sub.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (book.price.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Row {
                Text(
                    text = "定价 ${book.price}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                )
            }
        }
    }
}
