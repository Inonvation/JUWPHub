package edu.jxslu.schedule.ui.announcement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.domain.CampusNotice
import edu.jxslu.schedule.domain.CampusNoticeRules
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppOutlinedButton as OutlinedButton
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.PageScaffoldColumn
import edu.jxslu.schedule.ui.common.showNotice
import kotlinx.coroutines.launch

/**
 * 校园通知详情页（2026-12-29 改版：列表只放卡片，正文在这里看）。
 *
 * - 进来即标已读（列表型通知的心智，与软件公告不同）；今日页提醒行随之消失。
 * - 正文首次打开才抓（`CampusNoticeRepository.loadBody`），已缓存直接读库；学工处公示只给标题，
 *   这里提示去浏览器看原文。
 * - 正文按段落 + 表格渲染（[CampusNoticeBody]）；图片不在 App 内显示，底部固定「在浏览器中打开」。
 */
@Composable
fun CampusNoticeDetailScreen(key: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember(context) { Graph.campusNoticeRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var notice by remember { mutableStateOf<CampusNotice?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var loadingBody by remember { mutableStateOf(false) }
    var bodyFailed by remember { mutableStateOf(false) }

    LaunchedEffect(key) {
        val k = key
        if (k == null) {
            loaded = true
            return@LaunchedEffect
        }
        val first = repo.notice(k)
        notice = first
        loaded = true
        if (first == null) return@LaunchedEffect
        repo.markRead(k)
        if (CampusNoticeRules.bodyAllowed(first.sourceId) && first.bodyText == null) {
            loadingBody = true
            val body = repo.loadBody(k)
            loadingBody = false
            if (body == null) bodyFailed = true
            notice = repo.notice(k) ?: first
        }
    }

    val openInBrowser: (CampusNotice) -> Unit = { target ->
        if (!openCampusNoticeLink(context, target.url)) {
            scope.launch {
                snackbar.showNotice(AppNoticeVisuals("链接无法打开", tone = NoticeTone.Warning))
            }
        }
    }

    PageScaffoldColumn(
        title = "通知详情",
        onBack = onBack,
        snackbar = snackbar,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val current = notice
            when {
                !loaded -> Text(
                    text = "正在读取…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                current == null -> Text(
                    text = "这条通知已不在本地。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SourceBadge(current.sourceLabel)
                        Text(
                            text = CampusNoticeRules.formatDate(current.publishedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    )
                    when {
                        !CampusNoticeRules.bodyAllowed(current.sourceId) -> Text(
                            text = "该来源公示含个人信息，请在浏览器中查看原文。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        current.bodyText != null -> CampusNoticeBody(text = current.bodyText)

                        loadingBody -> Text(
                            text = "正在加载正文…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        else -> Text(
                            text = "正文加载失败，可在浏览器中查看原文。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (current.bodyText != null) {
                        if (current.imageCount > 0) {
                            Text(
                                text = "正文含 ${current.imageCount} 张图片，App 内不显示，可在浏览器中查看。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (current.attachments.isNotEmpty()) {
                            Text(
                                text = "附件（${current.attachments.size}）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            current.attachments.forEach { attachment ->
                                OutlinedButton(
                                    onClick = {
                                        if (!openCampusNoticeLink(context, attachment.url)) {
                                            scope.launch {
                                                snackbar.showNotice(
                                                    AppNoticeVisuals("链接无法打开", tone = NoticeTone.Warning),
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = attachment.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { openInBrowser(current) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("在浏览器中打开") }
                }
            }
        }
    }
}
