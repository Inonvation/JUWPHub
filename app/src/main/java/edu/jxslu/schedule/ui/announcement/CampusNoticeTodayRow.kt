package edu.jxslu.schedule.ui.announcement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.SubpageActivity
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppIcon
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01

/** 今日页提醒的可见时长：从首次展示算 24 小时，不是自然日零点。 */
private const val REMINDER_VISIBLE_MILLIS = 24L * 60L * 60L * 1000L

/**
 * 今日页「校园通知」提醒行（2026-12-29，DESIGN §4.53）：放在收件箱卡正下方。
 *
 * - 只有设置里打开「显示校园通知」与「官网有新通知时在今日页提醒」才出现；
 * - 同时只显示一条（仓库保证 `promotedAt` 只有一个），满 24 小时自动隐藏——
 *   渲染时比较当前时刻，不需要后台任务；
 * - 点开 = 标已读并进公告页（行随之消失），点 × 同样标已读并收起。
 */
@Composable
fun CampusNoticeTodayRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember(context) { Graph.campusNoticeRepository(context) }
    val snapshot by repo.snapshot.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val snap = snapshot ?: return
    if (!snap.visible || !snap.reminderEnabled) return
    val notice = snap.promoted ?: return
    val promotedAt = notice.promotedAt ?: return
    if (System.currentTimeMillis() - promotedAt >= REMINDER_VISIBLE_MILLIS) return

    AppCard(
        // 页边距给在卡片外，与收件箱卡 / 猜你想用卡同一口径（16dp 横向、4dp 纵向）。
        modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        onClick = {
            scope.launch { repo.markRead(notice.key) }
            SubpageActivity.start(context, SubpageScreen.CAMPUS_NOTICE_DETAIL, focusItemId = notice.key)
        },
        onClickLabel = "查看校园通知",
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "校园通知",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "· ${notice.sourceLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = notice.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { scope.launch { repo.dismissReminder(notice.key) } }) {
                AppIcon(
                    imageVector = HugeIcons.Cancel01,
                    contentDescription = "关闭提醒",
                )
            }
        }
    }
}
