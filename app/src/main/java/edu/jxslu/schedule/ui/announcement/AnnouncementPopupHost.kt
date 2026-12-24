package edu.jxslu.schedule.ui.announcement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.domain.Announcement
import edu.jxslu.schedule.domain.AnnouncementPopup
import edu.jxslu.schedule.domain.NoticeLevel
import edu.jxslu.schedule.ui.common.AppInfoDialog
import edu.jxslu.schedule.ui.common.AppOutlinedButton as OutlinedButton
import edu.jxslu.schedule.ui.common.MarkdownView

/**
 * 冷启动公告弹窗宿主（挂在主界面根层，二级页窗口不挂）。
 *
 * 同一时刻只显示一条；多条时元信息行带 `1/3` 进度。
 * 「我知道了」= 标已读并切下一条；返回 / 点弹窗外 = 本次会话收起、不标已读，下次启动再弹。
 * 这里只消费 [edu.jxslu.schedule.data.repo.AnnouncementCenter.popupState]，不自己读库或发请求。
 */
@Composable
fun AnnouncementPopupHost() {
    val context = LocalContext.current
    val center = remember(context) { Graph.announcementCenter(context) }
    val state by center.popupState.collectAsStateWithLifecycle()
    val popup = state?.current ?: return

    val notice = (popup as? AnnouncementPopup.Notice)?.notice
    val release = (popup as? AnnouncementPopup.Release)?.release
    val title = notice?.title ?: "本次更新内容"
    val markdown = notice?.body ?: release?.notes.orEmpty()
    val baseMeta = when {
        notice != null -> Announcement.formatNoticeDate(notice.publishedAt)
        release != null -> "v${release.version} · ${Announcement.formatReleaseDate(release.releasedAt)}"
        else -> ""
    }
    val progress = state?.let { s -> if (s.total > 1) " · ${s.index + 1}/${s.total}" else "" }.orEmpty()

    // 每条一个组合身份：连续确认多条时，下一条不能沿用上一条的弹窗滚动位置。
    key(popup.key) {
        AppInfoDialog(
            title = title,
            onDismiss = { center.acknowledgePopup(popup.key) },
            dismissLabel = "我知道了",
            onDismissRequest = { center.dismissPopupsForSession() },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (notice != null && notice.level == NoticeLevel.Important) {
                    ImportantBadge()
                }
                Text(
                    text = baseMeta + progress,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            MarkdownView(
                markdown = markdown,
                onLinkClick = { url -> openAnnouncementLink(context, url) },
            )
            notice?.linkLabel?.let { label ->
                notice.linkUrl?.let { url ->
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { openAnnouncementLink(context, url) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(label) }
                }
            }
        }
    }
}

@Composable
internal fun ImportantBadge() {
    Text(
        text = "重要",
        color = MaterialTheme.colorScheme.onErrorContainer,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
