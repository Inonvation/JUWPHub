package edu.jxslu.schedule.ui.notes
import edu.jxslu.schedule.ui.common.AppTopBar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.Note
import edu.jxslu.schedule.domain.NoteCourseGroup
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.rememberRevealSpacePx
import edu.jxslu.schedule.ui.common.scrollToReveal
import edu.jxslu.schedule.ui.common.AppCardDivider
import edu.jxslu.schedule.ui.common.EmptyHint
import edu.jxslu.schedule.ui.common.ImageViewerDialog
import edu.jxslu.schedule.ui.common.LoadingHint
import edu.jxslu.schedule.ui.common.SectionHeader
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.common.courseTint
import edu.jxslu.schedule.ui.common.epochMonthDay
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowDown01

/**
 * 笔记·课件库（我的 → 学习 → 笔记·课件，DESIGN §3.11）：**按课程折叠分组**（2026-09-23 改）。
 *
 * 每门课程一张 [AppCard]：头行 = 课程色点 + 课程名 + 篇数，点行展开/收起该课程的笔记列表
 * （AnimatedVisibility：高度展开/收起 + 淡入淡出，250ms/200ms）。展开区条目是**详情块**
 * （2026-10-21，`NoteItemBlock`）：标题 + 更新时间 + 2 行摘要 + 图片缩略图，行间走卡内细线。
 * 头行右侧「＋」直接在该课程下新建；条目右侧铅笔直达编辑态。
 * 展开时按培养方案同款 scrollToReveal 补足下方空间。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteLibraryScreen(
    onBack: () -> Unit,
    onOpenNote: (courseName: String, id: Long, startEditing: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { Graph.noteRepository(context) }
    val scheduleRepo = remember { Graph.repository(context) }
    val groupsState by repo.observeGroups().collectAsStateWithLifecycle(initialValue = null)
    val allNotes by repo.observeAll().collectAsStateWithLifecycle(initialValue = null)
    val courses by scheduleRepo.courses.collectAsStateWithLifecycle(initialValue = emptyList())
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val listState = rememberLazyListState()
    val listScrolled by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val revealSpacePx = rememberRevealSpacePx()
    var viewer by remember { mutableStateOf<String?>(null) }

    val apple = LocalAppleStyle.current
    val glassEdge = rememberAppleTopBarEdgeProgress(listState)
    /** 展开时只补足下方缺的空间（与作业库同款）。 */
    AppleEdgePage(
        title = "笔记·课件",
        onBack = onBack,
        progress = { glassEdge.value },
    ) { padding ->
        val groups = groupsState
        val notes = allNotes
        when {
            groups == null || notes == null ->
                LoadingHint("正在读取笔记", Modifier.fillMaxSize().appleEdgeOuterPadding(apple, padding))

            groups.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().appleEdgeOuterPadding(apple, padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyHint(
                    title = "还没有笔记",
                    body = "在今日页或课表页点课程卡片，选「笔记·课件」就能记下第一篇。",
                )
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().appleEdgeOuterPadding(apple, padding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp + if (apple) padding.calculateTopPadding() else 0.dp,
                    bottom = 12.dp + if (apple) padding.calculateBottomPadding() else 0.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header") { SectionHeader("按课程（点课程名展开/收起）") }
                items(groups, key = { it.courseName }) { group ->
                    // 分组会随笔记增删出现/消失、按课程名插队：给淡入淡出，别的分组不会硬跳。
                    // **不播位移动画**（`placementSpec = null`，2026-11-12）：展开 / 收起是卡片自身
                    // 高度在变，位移动画会让下面各卡追着位移、文字叠字（口径见 `.agents/rules/ui-common.md`）。
                    NoteGroupCard(
                        modifier = Modifier.animateItem(placementSpec = null),
                        group = group,
                        allNotes = notes,
                        courses = courses,
                        expanded = expanded[group.courseName] == true,
                        onToggle = {
                            haptics.tap()
                            val opening = expanded[group.courseName] != true
                            expanded[group.courseName] = opening
                            if (opening) listState.scrollToReveal(group.courseName, revealSpacePx, scope)
                        },
                        onAdd = { onOpenNote(group.courseName, 0L, false) },
                        onOpenItem = { id -> onOpenNote(group.courseName, id, false) },
                        onEditItem = { id -> onOpenNote(group.courseName, id, true) },
                        onImageClick = { viewer = it },
                    )
                }
            }
        }
    }

    viewer?.let { fileName ->
        ImageViewerDialog(fileName = fileName, onDismiss = { viewer = null })
    }
}

@Composable
private fun NoteGroupCard(
    /** 列表项动画（`animateItem()`）由调用点给：卡片自己不知道在不在 LazyColumn 里。 */
    modifier: Modifier = Modifier,
    group: NoteCourseGroup,
    allNotes: List<Note>,
    courses: List<Course>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    onOpenItem: (Long) -> Unit,
    onEditItem: (Long) -> Unit,
    onImageClick: (String) -> Unit,
) {
    val courseNotes = remember(allNotes, group.courseName) {
        allNotes.filter { it.courseName == group.courseName }
    }
    val haptics = rememberAppHaptics()

    AppCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "展开或收起 ${group.courseName} 的笔记") { haptics.tap(); onToggle() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color = courseTint(courses, group.courseName), shape = CircleShape),
            )
            Spacer(Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.courseName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${group.count} 篇 · 最近 ${epochMonthDay(group.latestAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                )
            }
            // 48dp 而不是 32dp：分组头整行是可点的（展开/收起），按钮命中区太小会误触成展开
            IconButton(onClick = onAdd, modifier = Modifier.size(48.dp)) {
                AppIcon(
                    imageVector = HugeIcons.Add01,
                    contentDescription = "在 ${group.courseName} 新建笔记",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                    size = 18.dp,
                )
            }
            AppIcon(
                imageVector = HugeIcons.ArrowDown01,
                contentDescription = null,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(if (expanded) 180f else 0f),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = Motion.reveal()) + fadeIn(Motion.reveal()),
            exit = shrinkVertically(animationSpec = Motion.state()) + fadeOut(Motion.state()),
        ) {
            Column {
                AppCardDivider()
                courseNotes.forEachIndexed { index, note ->
                    if (index > 0) AppCardDivider()
                    NoteItemBlock(
                        note = note,
                        onClick = { onOpenItem(note.id) },
                        onEdit = { onEditItem(note.id) },
                        onImageClick = onImageClick,
                    )
                }
            }
        }
    }
}
