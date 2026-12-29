package edu.jxslu.schedule.ui.announcement

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.SubpageActivity
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.domain.Announcement
import edu.jxslu.schedule.domain.AnnouncementNotice
import edu.jxslu.schedule.domain.AnnouncementRelease
import edu.jxslu.schedule.domain.CampusNotice
import edu.jxslu.schedule.domain.CampusNoticeRules
import edu.jxslu.schedule.domain.NoticeLevel
import edu.jxslu.schedule.domain.plainExcerpt
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppCardDivider
import edu.jxslu.schedule.ui.common.AppFilterChip as FilterChip
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppOutlinedTextField
import edu.jxslu.schedule.ui.common.AppOutlinedButton as OutlinedButton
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
import me.rerere.hugeicons.stroke.CheckmarkCircle02
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Settings02

private enum class AnnouncementTab(val label: String) {
    Notices("软件公告"),
    Campus("校园通知"),
    Releases("更新公告"),
}

/**
 * 公告中心（DESIGN §3.34 / §4.53）：软件公告 + 校园通知 + 更新公告三个页签。
 *
 * - 入口：今日页右上角铃铛；由 SubpageActivity 独立窗口承载。顶栏右侧两枚图标：
 *   「全部已读」（只清当前页签）与「通知设置」（关掉校园通知页签、来源筛选、今日页提醒）。
 * - 软件公告默认展开、支持折叠；更新公告全部默认折叠；校园通知点开才抓正文。
 * - 「全部已读」只清当前页签的未读，不弹确认、不删任何记录。
 * - 打开页面 / 切换页签 / 展开内容都不算已读；软件公告只有弹窗「我知道了」或「全部已读」
 *   改 readAt，校园通知点开详情即标已读（列表型通知的心智）。
 * - 页面永远只读本地库（先显历史，再后台刷新）；手动刷新只走下拉，按当前页签分发。
 * - 校园通知页签只在设置里打开「显示校园通知」时出现；来源筛选只影响当前列表，
 *   不改抓取范围、不改未读数。
 */
@Composable
fun AnnouncementScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val center = remember(context) { Graph.announcementCenter(context) }
    val campusRepo = remember(context) { Graph.campusNoticeRepository(context) }
    val snapshot by center.snapshot.collectAsStateWithLifecycle()
    val refreshing by center.refreshing.collectAsStateWithLifecycle()
    val campusSnapshot by campusRepo.snapshot.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    val currentVersion = remember { Announcement.normalizeVersion(BuildConfig.VERSION_NAME) }
    val listState = rememberLazyListState()
    val revealSpacePx = rememberRevealSpacePx()
    val campusVisible = campusSnapshot?.visible ?: true
    val tabs = remember(campusVisible) {
        if (campusVisible) {
            listOf(AnnouncementTab.Notices, AnnouncementTab.Campus, AnnouncementTab.Releases)
        } else {
            listOf(AnnouncementTab.Notices, AnnouncementTab.Releases)
        }
    }
    var tab by rememberSaveable { mutableStateOf(AnnouncementTab.Notices) }
    val currentTab = if (tab in tabs) tab else AnnouncementTab.Notices
    // 软件公告默认展开，记「已折叠」的 id；更新公告默认折叠，记「已展开」的版本号。
    var collapsedNotices by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var expandedReleases by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    // 来源筛选：null = 全部。不持久化，每次进页面回到全部。
    var sourceFilter by rememberSaveable { mutableStateOf<String?>(null) }
    // 标题搜索 + 只看未读：同样不持久化，每次进页面清空。
    var campusQuery by rememberSaveable { mutableStateOf("") }
    var campusUnreadOnly by rememberSaveable { mutableStateOf(false) }
    // 搜索框焦点：点 ×、回车（键盘搜索键）、切页签、滚动列表、点来源 chip 都收起键盘并失焦。
    var searchFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var campusRefreshing by remember { mutableStateOf(false) }

    // 切换页签时收起搜索框焦点（离开校园通知页签再回来不应带着键盘）。
    LaunchedEffect(currentTab) { if (currentTab != AnnouncementTab.Campus) focusManager.clearFocus() }
    // 滚动列表即失焦收起键盘——搜索框在列表首项，往下翻就是在看结果了。
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    val notices = snapshot?.notices.orEmpty()
    val releases = snapshot?.releases.orEmpty()
    val campusNotices = campusSnapshot?.notices.orEmpty()
    val unreadNotices = notices.count { it.readAt == null }
    val unreadReleases = releases.count { it.readAt == null }
    val unreadCampus = campusSnapshot?.unreadCount ?: 0
    val unreadOf: (AnnouncementTab) -> Int = { target ->
        when (target) {
            AnnouncementTab.Notices -> unreadNotices
            AnnouncementTab.Campus -> unreadCampus
            AnnouncementTab.Releases -> unreadReleases
        }
    }

    // 切到校园通知页签时按需刷新（30 分钟节流，由仓库自己判）。
    LaunchedEffect(currentTab, campusVisible) {
        if (currentTab == AnnouncementTab.Campus && campusVisible) campusRepo.refreshIfStale()
    }

    val markAllRead: () -> Unit = {
        val currentUnread = unreadOf(currentTab)
        if (currentUnread > 0) {
            haptics.tap()
            scope.launch {
                when (currentTab) {
                    AnnouncementTab.Notices -> center.markNoticesRead()
                    AnnouncementTab.Campus -> campusRepo.markAllRead()
                    AnnouncementTab.Releases -> center.markReleasesRead()
                }
                snackbar.showNotice(AppNoticeVisuals("已全部标为已读", tone = NoticeTone.Success))
            }
        }
    }
    val refresh: () -> Unit = {
        haptics.tap()
        scope.launch {
            val ok = if (currentTab == AnnouncementTab.Campus) {
                campusRefreshing = true
                try {
                    campusRepo.refreshNow()
                } finally {
                    campusRefreshing = false
                }
            } else {
                center.refreshNow()
            }
            snackbar.showNotice(
                AppNoticeVisuals(
                    message = if (ok) "已是最新" else "刷新失败，请稍后重试",
                    tone = if (ok) NoticeTone.Success else NoticeTone.Warning,
                ),
            )
        }
    }
    val handleLink: (String) -> Unit = { url ->
        val opened = if (CampusNoticeRules.isOfficialUrl(url)) {
            openCampusNoticeLink(context, url)
        } else {
            openAnnouncementLink(context, url)
        }
        if (!opened) {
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
    // 校园通知只列卡片：点击进独立详情页（正文在那里读，进来即标已读）。
    val openCampusNotice: (CampusNotice) -> Unit = { notice ->
        haptics.tap()
        if (notice.unread) scope.launch { campusRepo.markRead(notice.key) }
        SubpageActivity.start(context, SubpageScreen.CAMPUS_NOTICE_DETAIL, focusItemId = notice.key)
    }
    val isEmpty = snapshot != null && notices.isEmpty() && releases.isEmpty() &&
        (!campusVisible || campusSnapshot?.notices.isNullOrEmpty())

    PageScaffold(
        title = "公告",
        onBack = onBack,
        snackbar = snackbar,
        state = listState,
        refreshing = refreshing || campusRefreshing,
        onRefresh = refresh,
        actions = {
            IconButton(
                onClick = markAllRead,
                enabled = unreadOf(currentTab) > 0,
            ) {
                AppIcon(
                    imageVector = HugeIcons.CheckmarkCircle02,
                    contentDescription = "全部已读",
                )
            }
            IconButton(onClick = onOpenSettings) {
                AppIcon(
                    imageVector = HugeIcons.Settings02,
                    contentDescription = "通知设置",
                )
            }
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
                tabs = tabs,
                selected = currentTab,
                onSelect = {
                    haptics.tap()
                    tab = it
                },
                unreadOf = unreadOf,
            )
        }
        when (currentTab) {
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

            AnnouncementTab.Campus -> {
                val selectedSources = CampusNoticeRules.SOURCES.filter { it.id in (campusSnapshot?.sources ?: emptySet()) }
                // 设置里取消勾选某个来源后，残留的筛选值要自动失效，否则列表会空成「该来源暂无通知」。
                val effectiveFilter = sourceFilter?.takeIf { id -> selectedSources.any { it.id == id } }
                if (selectedSources.size > 1) {
                    item(key = "campus-filter") {
                        SourceFilterRow(
                            sources = selectedSources.map { it.id to it.label },
                            selected = effectiveFilter,
                            onSelect = {
                                focusManager.clearFocus()
                                sourceFilter = it
                            },
                        )
                    }
                }
                val keyword = campusQuery.trim()
                val filtered = campusNotices.filter { notice ->
                    (effectiveFilter == null || notice.sourceId == effectiveFilter) &&
                        (!campusUnreadOnly || notice.unread) &&
                        (keyword.isEmpty() || notice.title.contains(keyword, ignoreCase = true))
                }
                item(key = "campus-search") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppOutlinedTextField(
                            value = campusQuery,
                            onValueChange = { campusQuery = it },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { searchFocused = it.isFocused },
                            singleLine = true,
                            placeholder = { Text("搜索标题") },
                            leadingIcon = {
                                AppIcon(
                                    imageVector = HugeIcons.Search01,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = if (campusQuery.isNotEmpty() || searchFocused) {
                                {
                                    IconButton(
                                        onClick = {
                                            campusQuery = ""
                                            focusManager.clearFocus()
                                        },
                                    ) {
                                        AppIcon(
                                            imageVector = HugeIcons.Cancel01,
                                            contentDescription = "清空并收起搜索",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        )
                        FilterChip(
                            selected = campusUnreadOnly,
                            onClick = {
                                focusManager.clearFocus()
                                campusUnreadOnly = !campusUnreadOnly
                            },
                            label = { Text("只看未读") },
                        )
                    }
                }
                item(key = "campus-hint") {
                    Text(
                        text = "来自学校各官网公开栏目，非本应用发布",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
                if (filtered.isEmpty()) {
                    item(key = "empty-campus") {
                        TabEmpty(
                            title = if (campusNotices.isEmpty()) "暂无通知" else "没有匹配的通知",
                            body = if (campusNotices.isEmpty()) "下拉刷新试试。" else "换个来源、关键词，或关掉「只看未读」。",
                        )
                    }
                } else {
                    items(filtered.size, key = { filtered[it].key }) { index ->
                        val notice = filtered[index]
                        CampusNoticeCard(
                            modifier = Modifier.animateItem(placementSpec = null),
                            notice = notice,
                            onClick = {
                                focusManager.clearFocus()
                                openCampusNotice(notice)
                            },
                        )
                    }
                }
            }

            AnnouncementTab.Releases -> {
                if (releases.isEmpty()) {
                    item(key = "empty-releases") { TabEmpty("还没有更新公告", "发布新版本后会在这里留下更新记录。") }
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
    tabs: List<AnnouncementTab>,
    selected: AnnouncementTab,
    onSelect: (AnnouncementTab) -> Unit,
    unreadOf: (AnnouncementTab) -> Int,
) {
    if (LocalAppleStyle.current) {
        AppleSegmentedControl(
            options = tabs.map { tabLabel(it.label, unreadOf(it)) },
            selectedIndex = tabs.indexOf(selected).coerceAtLeast(0),
            onSelect = { index -> tabs.getOrNull(index)?.let(onSelect) },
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
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { target ->
            FilterChip(
                selected = selected == target,
                onClick = { onSelect(target) },
                label = { Text(tabLabel(target.label, unreadOf(target))) },
            )
        }
    }
}

/** 来源筛选条：第一枚「全部」，后面是已勾选来源。只影响当前列表，不改抓取与未读。 */
@Composable
private fun SourceFilterRow(
    sources: List<Pair<String, String>>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text("全部") },
        )
        sources.forEach { (id, label) ->
            FilterChip(
                selected = selected == id,
                onClick = { onSelect(id) },
                label = { Text(label) },
            )
        }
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

/**
 * 校园通知卡片（2026-12-29 改版）：只列来源、日期、标题，点击进独立详情页看正文。
 * 不在列表里展开正文——正文较长、带表格，放在二级页才排得开。
 */
@Composable
private fun CampusNoticeCard(
    modifier: Modifier = Modifier,
    notice: CampusNotice,
    onClick: () -> Unit,
) {
    AppCard(
        modifier = modifier,
        onClick = onClick,
        onClickLabel = "查看通知",
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            UnreadDot(visible = notice.unread)
            SourceBadge(notice.sourceLabel)
            Text(
                text = CampusNoticeRules.formatDate(notice.publishedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = notice.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 来源标签（教务处 / 创新创业学院 …）。 */
@Composable
internal fun SourceBadge(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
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
            onClickLabel = if (expanded) "收起 v${release.version} 更新公告" else "展开 v${release.version} 更新公告",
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
