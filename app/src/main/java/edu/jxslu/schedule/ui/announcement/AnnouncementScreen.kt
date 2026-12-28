package edu.jxslu.schedule.ui.announcement

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.domain.Announcement
import edu.jxslu.schedule.domain.AnnouncementNotice
import edu.jxslu.schedule.domain.AnnouncementRelease
import edu.jxslu.schedule.domain.NoticeLevel
import edu.jxslu.schedule.domain.plainExcerpt
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppCardDivider
import edu.jxslu.schedule.ui.common.AppFilterChip as FilterChip
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppOutlinedButton as OutlinedButton
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.AppleSegmentedControl
import edu.jxslu.schedule.ui.common.MarkdownView
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.PageEmpty
import edu.jxslu.schedule.ui.common.PageScaffold
import edu.jxslu.schedule.ui.common.appPressable
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberRevealSpacePx
import edu.jxslu.schedule.ui.common.scrollToReveal
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01

private enum class AnnouncementTab(val label: String) {
    Notices("公告"),
    Releases("更新日志"),
}

/**
 * 公告中心（DESIGN §3.34 / §4.53）：公告 + 各版本更新日志两个页签。
 *
 * - 入口：今日页右上角铃铛；由 SubpageActivity 独立窗口承载。
 * - 公告卡片默认展开、支持折叠；版本更新日志全部默认折叠，点卡片头展开。
 * - 卡片头整行可点（48dp+ 命中区语义由 appPressable 提供）；折叠态显示两行纯文本摘要，
 *   展开态才渲染完整 Markdown 与操作按钮。展开走 Motion.reveal，收起走 Motion.state；
 *   列表项用 `animateItem(placementSpec = null)`，避免高度动画期间下方文字追位重叠。
 * - iOS 主题：页签换成单一灰底轨道的 `AppleSegmentedControl`，卡片由 `AppCard` 自动切
 *   grouped surface；默认主题仍用两枚 `FilterChip`。
 * - 「全部已读」一次清掉两个页签的全部未读，不弹确认、不删任何记录。
 * - 打开页面 / 切换页签 / 展开内容都不算已读；只有弹窗「我知道了」或「全部已读」改 readAt。
 * - 页面永远只读本地库（先显历史，再后台刷新）；手动刷新只走下拉，顶栏不设刷新图标。
 */
@Composable
fun AnnouncementScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val center = remember(context) { Graph.announcementCenter(context) }
    val snapshot by center.snapshot.collectAsStateWithLifecycle()
    val refreshing by center.refreshing.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    val currentVersion = remember { Announcement.normalizeVersion(BuildConfig.VERSION_NAME) }
    val listState = rememberLazyListState()
    val revealSpacePx = rememberRevealSpacePx()
    var tab by rememberSaveable { mutableStateOf(AnnouncementTab.Notices) }
    // 公告默认展开，记「已折叠」的 id；版本日志默认折叠，记「已展开」的版本号。
    var collapsedNotices by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var expandedReleases by rememberSaveable { mutableStateOf(ArrayList<String>()) }

    val notices = snapshot?.notices.orEmpty()
    val releases = snapshot?.releases.orEmpty()
    val unreadNotices = notices.count { it.readAt == null }
    val unreadReleases = releases.count { it.readAt == null }
    val unreadCount = snapshot?.unreadCount ?: 0

    val markAllRead: () -> Unit = {
        if (unreadCount > 0) {
            haptics.tap()
            scope.launch {
                center.markAllRead()
                snackbar.showNotice(AppNoticeVisuals("已全部标为已读", tone = NoticeTone.Success))
            }
        }
    }
    val refresh: () -> Unit = {
        haptics.tap()
        scope.launch {
            val ok = center.refreshNow()
            snackbar.showNotice(
                AppNoticeVisuals(
                    message = if (ok) "公告已是最新" else "刷新失败，请稍后重试",
                    tone = if (ok) NoticeTone.Success else NoticeTone.Warning,
                ),
            )
        }
    }
    val handleLink: (String) -> Unit = { url ->
        if (!openAnnouncementLink(context, url)) {
            scope.launch {
                snackbar.showNotice(
                    AppNoticeVisuals("链接无法打开", tone = NoticeTone.Warning),
                )
            }
        }
    }
    val toggleNotice: (AnnouncementNotice) -> Unit = { notice ->
        val collapsing = notice.id !in collapsedNotices
        val next = ArrayList(collapsedNotices)
        if (collapsing) next.add(notice.id) else next.remove(notice.id)
        collapsedNotices = next
        if (!collapsing) listState.scrollToReveal(notice.key, revealSpacePx, scope)
    }
    val toggleRelease: (AnnouncementRelease) -> Unit = { release ->
        val opening = release.version !in expandedReleases
        val next = ArrayList(expandedReleases)
        if (opening) next.add(release.version) else next.remove(release.version)
        expandedReleases = next
        if (opening) listState.scrollToReveal(release.key, revealSpacePx, scope)
    }
    val isEmpty = snapshot != null && notices.isEmpty() && releases.isEmpty()

    PageScaffold(
        title = "公告",
        onBack = onBack,
        snackbar = snackbar,
        state = listState,
        refreshing = refreshing,
        onRefresh = refresh,
        actions = {
            TextButton(
                onClick = markAllRead,
                enabled = snapshot != null && unreadCount > 0,
            ) { Text("全部已读") }
        },
        loading = snapshot == null,
        loadingText = "正在读取公告",
        empty = if (isEmpty) {
            PageEmpty(
                title = "还没有公告",
                body = "新公告和版本更新日志会出现在这里。",
                actionLabel = "刷新",
                onAction = refresh,
            )
        } else {
            null
        },
    ) {
        item(key = "announcement-tabs") {
            AnnouncementTabs(
                selected = tab,
                onSelect = {
                    haptics.tap()
                    tab = it
                },
                unreadNotices = unreadNotices,
                unreadReleases = unreadReleases,
            )
        }
        when (tab) {
            AnnouncementTab.Notices -> {
                if (notices.isEmpty()) {
                    item(key = "empty-notices") { TabEmpty("还没有公告", "发布新公告后会出现在这里。") }
                } else {
                    items(notices.size, key = { notices[it].key }) { index ->
                        val notice = notices[index]
                        NoticeCard(
                            modifier = Modifier.animateItem(placementSpec = null),
                            notice = notice,
                            expanded = notice.id !in collapsedNotices,
                            onToggle = { toggleNotice(notice) },
                            onLinkClick = handleLink,
                        )
                    }
                }
            }

            AnnouncementTab.Releases -> {
                if (releases.isEmpty()) {
                    item(key = "empty-releases") { TabEmpty("还没有更新日志", "发布新版本后会在这里留下更新记录。") }
                } else {
                    items(releases.size, key = { releases[it].key }) { index ->
                        val release = releases[index]
                        ReleaseCard(
                            modifier = Modifier.animateItem(placementSpec = null),
                            release = release,
                            currentVersion = currentVersion,
                            expanded = release.version in expandedReleases,
                            onToggle = { toggleRelease(release) },
                            onLinkClick = handleLink,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementTabs(
    selected: AnnouncementTab,
    onSelect: (AnnouncementTab) -> Unit,
    unreadNotices: Int,
    unreadReleases: Int,
) {
    if (LocalAppleStyle.current) {
        AppleSegmentedControl(
            options = listOf(
                tabLabel(AnnouncementTab.Notices.label, unreadNotices),
                tabLabel(AnnouncementTab.Releases.label, unreadReleases),
            ),
            selectedIndex = if (selected == AnnouncementTab.Notices) 0 else 1,
            onSelect = { index ->
                onSelect(if (index == 0) AnnouncementTab.Notices else AnnouncementTab.Releases)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            height = 48.dp,
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = selected == AnnouncementTab.Notices,
            onClick = { onSelect(AnnouncementTab.Notices) },
            label = { Text(tabLabel(AnnouncementTab.Notices.label, unreadNotices)) },
        )
        FilterChip(
            selected = selected == AnnouncementTab.Releases,
            onClick = { onSelect(AnnouncementTab.Releases) },
            label = { Text(tabLabel(AnnouncementTab.Releases.label, unreadReleases)) },
        )
    }
}

private fun tabLabel(label: String, unread: Int): String =
    if (unread > 0) "$label · $unread" else label

@Composable
private fun NoticeCard(
    modifier: Modifier = Modifier,
    notice: AnnouncementNotice,
    expanded: Boolean,
    onToggle: () -> Unit,
    onLinkClick: (String) -> Unit,
) {
    val preview = remember(notice.body) { plainExcerpt(notice.body, max = 96) }
    AppCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        ExpandableHeader(
            expanded = expanded,
            onClickLabel = if (expanded) "收起公告" else "展开公告",
            onToggle = onToggle,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                UnreadDot(visible = notice.readAt == null)
                if (notice.level == NoticeLevel.Important) ImportantBadge()
                Text(
                    text = Announcement.formatNoticeDate(notice.publishedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = notice.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!expanded && preview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ExpandableBody(visible = expanded) {
            MarkdownView(markdown = notice.body, onLinkClick = onLinkClick)
            notice.linkLabel?.let { label ->
                notice.linkUrl?.let { url ->
                    OutlinedButton(
                        onClick = { onLinkClick(url) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(label) }
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    modifier: Modifier = Modifier,
    release: AnnouncementRelease,
    currentVersion: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onLinkClick: (String) -> Unit,
) {
    val isCurrent = Announcement.compareVersions(release.version, currentVersion) == 0
    val isNewer = Announcement.compareVersions(release.version, currentVersion) > 0
    val preview = remember(release.notes) { plainExcerpt(release.notes, max = 96) }
    AppCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        ExpandableHeader(
            expanded = expanded,
            onClickLabel = if (expanded) "收起 v${release.version} 更新日志" else "展开 v${release.version} 更新日志",
            onToggle = onToggle,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                UnreadDot(visible = release.readAt == null)
                Text(
                    text = "v${release.version}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (isCurrent) VersionBadge("当前版本", MaterialTheme.colorScheme.primary)
                if (isNewer) VersionBadge("新版本", MaterialTheme.colorScheme.secondary)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = "发布日期：${Announcement.formatReleaseDate(release.releasedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!expanded && preview.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ExpandableBody(visible = expanded) {
            MarkdownView(markdown = release.notes, onLinkClick = onLinkClick)
        }
    }
}

/** 卡片头整行可点：左列内容 + 右侧旋转箭头。[appPressable] 在苹果风下无涟漪、按压覆盖。 */
@Composable
private fun ExpandableHeader(
    expanded: Boolean,
    onClickLabel: String,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appPressable(onClickLabel = onClickLabel, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            content()
        }
        Spacer(Modifier.width(8.dp))
        AppIcon(
            imageVector = HugeIcons.ArrowDown01,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f),
            modifier = Modifier
                .size(18.dp)
                .rotate(if (expanded) 180f else 0f),
        )
    }
}

/** 展开区：顶部分隔线 + 内边距 + 内容槽。可见性动画统一从这里走。 */
@Composable
private fun ExpandableBody(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(animationSpec = Motion.reveal()) + fadeIn(Motion.reveal()),
        exit = shrinkVertically(animationSpec = Motion.state()) + fadeOut(Motion.state()),
    ) {
        Column {
            AppCardDivider()
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun UnreadDot(visible: Boolean) {
    if (visible) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.error)
                .semantics { contentDescription = "未读" },
        )
    }
}

@Composable
private fun VersionBadge(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun TabEmpty(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
