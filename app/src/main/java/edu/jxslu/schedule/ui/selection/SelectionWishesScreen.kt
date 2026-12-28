package edu.jxslu.schedule.ui.selection
import edu.jxslu.schedule.ui.common.AppTopBar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import edu.jxslu.schedule.ui.common.AppAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import edu.jxslu.schedule.ui.common.AppFilterChip as FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import edu.jxslu.schedule.ui.common.AppOutlinedTextField as OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.SubpageActivity
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.data.repo.SelectionClientException
import edu.jxslu.schedule.data.session.AutoSyncRules
import edu.jxslu.schedule.domain.SelectionRound
import edu.jxslu.schedule.domain.SelectionRounds
import edu.jxslu.schedule.domain.SelectionWish
import edu.jxslu.schedule.domain.SelectionWishes
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.AppleRefreshIndicator
import edu.jxslu.schedule.ui.common.DialogWindowFadeEffect
import edu.jxslu.schedule.ui.common.EmptyHint
import edu.jxslu.schedule.ui.common.FooterDisclaimer
import edu.jxslu.schedule.ui.common.LoadingHint
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberRefreshHold
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 预选清单（DESIGN §3.20，我的 → 学习 → 选课 → 预选清单）。
 *
 * **预购匹配口径（2026-10-08 v3）**：录好「想选的课」（课程名关键词必填、教师名可选、
 * 优先级）——进选课中心时按清单逐条匹配教务课程列表，**命中课程优先显示**；选课仍由用户
 * 逐次确认，App **没有任何自动提交路径**（自动抢课已下线，见 DESIGN §3.21 下线记录）。
 * 本页进页也顺带匹配一次，每条标「本轮已开 N 门」，可直接去选课中心。
 *
 * **防重复对照**（2026-10-01）：每条预选在「已选课程」（Room 选课日志）与「当前课表」
 * 里做一次本地匹配（同一套 [SelectionWishes.matches] 口径），命中就在卡上标出来——
 * 录清单最常见的错是这门课其实已经选过/课表里已有，不用等接口，纯本机数据就能拦一道。
 *
 * 只在本机保存（DataStore JSON，口径同快捷方式）。
 *
 * **删除预选的确认弹窗（2026-11-06）只换了骨架**（自建 `AlertDialog` → `AppConfirmDialog`）：
 * 本页紧挨着教务选课流程，弹窗这一层任何判定/文案变化都会被误读成「选课行为变了」，
 * 所以文案、`danger`、确认/取消的动作**逐字保留**，只让公共件接管淡入、滚动兜底与 48dp 按钮。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionWishesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Graph.displayPrefs(context) }
    val client = remember { Graph.selectionCenterClient(context) }
    val sync = remember { Graph.selectionSync(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // null = DataStore 首帧未到；非 null 空列表 = 确实没有条目
    val wishesState by prefs.selectionWishes.collectAsStateWithLifecycle(initialValue = null)
    val sorted = remember(wishesState) { SelectionWishes.sorted(wishesState.orEmpty()) }

    // 防重复对照的数据源：已选课程（null = Room 流首帧未到，先不标）与当前课表课程
    val selectionsState by remember { Graph.selectionRepository(context) }.observeAll()
        .collectAsStateWithLifecycle(initialValue = null)
    val timetableCourses by remember { Graph.repository(context) }.courses
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var editing by remember { mutableStateOf<SelectionWish?>(null) }
    var deleting by remember { mutableStateOf<SelectionWish?>(null) }

    // 「本轮已开」匹配（v3）：进页 / 清单变化 / 手动刷新时各跑一次，每条预选一次查询
    var round by remember { mutableStateOf<SelectionRound?>(null) }
    LaunchedEffect(Unit) {
        round = withContext(Dispatchers.IO) {
            SelectionRounds.pickTarget(sync.cachedRounds(), System.currentTimeMillis())
        }
    }
    var hitCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var hitsLoading by remember { mutableStateOf(false) }
    var hitsError by remember { mutableStateOf<String?>(null) }

    fun loadHits() {
        val target = round ?: return
        val list = wishesState.orEmpty()
        if (list.isEmpty() || hitsLoading) return
        hitsLoading = true
        hitsError = null
        scope.launch {
            val counts = mutableMapOf<String, Int>()
            try {
                list.forEachIndexed { index, wish ->
                    if (index > 0) delay(AutoSyncRules.interRequestDelayMs())
                    counts[wish.id] = client.fetchCourses(target.id, listOf(wish.nameKeyword))
                        .count { SelectionWishes.matches(wish, it.name, it.teacher) }
                }
                hitCounts = counts
            } catch (e: SelectionClientException) {
                hitsError = e.message ?: "本轮匹配失败"
                if (counts.isNotEmpty()) hitCounts = counts
            } catch (e: Exception) {
                hitsError = "本轮匹配失败：${e.message ?: "未知错误"}"
                if (counts.isNotEmpty()) hitCounts = counts
            }
            hitsLoading = false
        }
    }

    // key 里带清单内容：首帧到达 / 增删改后重新匹配；清单没变不重查
    val wishKey = wishesState.orEmpty()
        .joinToString("|") { "${it.id}:${it.nameKeyword}:${it.teacherKeyword}" }
    LaunchedEffect(round?.id, wishKey) { loadHits() }

    // 每条预选的防重复提示，组合层一次算好（清单 × 已选 × 课表，量级很小不值得流式）
    val dupHints = remember(wishesState, selectionsState, timetableCourses) {
        val selections = selectionsState.orEmpty()
        wishesState.orEmpty().associate { wish ->
            wish.id to buildList {
                selections.firstOrNull { SelectionWishes.matches(wish, it.name, it.teacher) }?.let {
                    add(DupLine("已选：" + it.name + if (it.term.isNotBlank()) "（${it.term}）" else "", true))
                }
                timetableCourses.firstOrNull { SelectionWishes.matches(wish, it.name, it.teacher) }?.let {
                    add(DupLine("课表已有：" + it.name, false))
                }
            }
        }
    }

    fun persist(next: List<SelectionWish>) {
        scope.launch { prefs.setSelectionWishes(next) }
    }

    /** 头部状态行后缀：匹配中 / 失败 / 命中条数（都拿不到时不写）。 */
    val matchSummary: String? = when {
        round == null -> null
        hitsLoading -> "本轮匹配中…"
        hitsError != null -> "本轮匹配失败，点右上角重试"
        else -> "本轮已开 ${hitCounts.count { it.value > 0 }} 条预选"
    }

    val apple = LocalAppleStyle.current
    val listState = rememberLazyListState()
    val glassEdge = rememberAppleTopBarEdgeProgress(listState)
    AppleEdgePage(
        title = "预选清单",
        onBack = onBack,
        progress = { glassEdge.value },
        titleStyle = MaterialTheme.typography.titleMedium,
        actions = {
            IconButton(onClick = { editing = SelectionWish() }) {
                Icon(Icons.Filled.Add, contentDescription = "添加")
            }
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        // 下拉刷新（2026-12-28）：与其余列表页同一套 PullToRefreshBox + RefreshHold。
        // 加载 / 空态也走可滚动 LazyColumn，否则没有子节点接不住下拉手势。
        val refreshHold = rememberRefreshHold(busy = hitsLoading)
        val haptics = rememberAppHaptics()
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshHold.isRefreshing,
            onRefresh = {
                refreshHold.begin()
                haptics.tap()
                loadHits()
            },
            state = pullState,
            indicator = {
                AppleRefreshIndicator(
                    state = pullState,
                    isRefreshing = refreshHold.isRefreshing,
                    topInset = if (apple) padding.calculateTopPadding() else 0.dp,
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding),
        ) {
            when {
                wishesState == null -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = if (apple) padding.calculateTopPadding() else 0.dp,
                        bottom = if (apple) padding.calculateBottomPadding() else 0.dp,
                    ),
                ) {
                    item {
                        Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                            LoadingHint("正在读取预选清单")
                        }
                    }
                }
                sorted.isEmpty() -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = if (apple) padding.calculateTopPadding() else 0.dp,
                        bottom = if (apple) padding.calculateBottomPadding() else 0.dp,
                    ),
                ) {
                    item {
                        Box(
                            modifier = Modifier.fillParentMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyHint(
                                title = "还没有预选课程",
                                body = "把想选的课录在这里：填课程名关键词（必填）与教师名（可选），再标一个优先级。" +
                                    "\n进选课中心时会按它匹配，命中的课程优先显示；选课仍由你逐次确认。",
                                actionLabel = "添加一条",
                                onAction = { editing = SelectionWish() },
                            )
                        }
                    }
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp + if (apple) padding.calculateTopPadding() else 0.dp,
                        bottom = 12.dp + if (apple) padding.calculateBottomPadding() else 0.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Text(
                            buildString {
                                append("共 ${sorted.size} 条 · 命中课程在选课中心优先显示（按优先级从高到低）")
                                matchSummary?.let { append(" · ").append(it) }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    items(sorted, key = { it.id }) { wish ->
                        WishCard(
                            wish = wish,
                            dup = dupHints[wish.id].orEmpty(),
                            hitCount = if (hitsError == null && !hitsLoading) hitCounts[wish.id] else null,
                            onOpenCenter = {
                                SubpageActivity.start(context, SubpageScreen.SELECTION_CENTER)
                            },
                            onClick = { editing = wish },
                            onDelete = { deleting = wish },
                            // 增删 / 改优先级都会重排：这一列是真正逐条变化的那种列表
                            modifier = Modifier.animateItem(),
                        )
                    }
                    item {
                        FooterDisclaimer(
                            body = "**清单只存本机**；进选课中心时按它匹配、命中课程优先显示；" +
                                "**选课 / 退课都由你逐次确认**，App 不会自动提交。",
                        )
                    }
                }
            }
        }
    }

    editing?.let { current ->
        WishEditDialog(
            initial = current,
            onSave = { saved ->
                editing = null
                val next = if (saved.id.isEmpty()) {
                    wishesState.orEmpty() + saved.copy(id = SelectionWishes.newId())
                } else {
                    wishesState.orEmpty().map { if (it.id == saved.id) saved else it }
                }
                persist(next)
            },
            onDismiss = { editing = null },
        )
    }

    deleting?.let { target ->
        // 骨架走 AppConfirmDialog（2026-11-06）。`danger = true` 只把确认键染成 error 色
        // （删除会丢掉用户填的关键词与优先级）；判定条件与文案一字未改。
        AppConfirmDialog(
            title = "删除这条预选？",
            message = "「${target.nameKeyword}」将从清单里移除。",
            confirmLabel = "删除",
            onConfirm = {
                deleting = null
                persist(wishesState.orEmpty().filterNot { it.id == target.id })
            },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}

/** 一条防重复提示。[fromSelections] = 来自已选课程（eyecatcher 用醒目色），否则来自课表。 */
private data class DupLine(val text: String, val fromSelections: Boolean)

@Composable
private fun WishCard(
    wish: SelectionWish,
    dup: List<DupLine>,
    /** 本轮匹配到的候选班级数；null = 还没结果（匹配中 / 失败 / 不在选课期）。 */
    hitCount: Int?,
    onOpenCenter: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                wish.nameKeyword,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "优先级 ${SelectionWishes.priorityLabel(wish.priority)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                )
            }
        }
        if (wish.teacherKeyword.isNotBlank()) {
            Text(
                "教师：${wish.teacherKeyword}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        dup.forEach { line ->
            Text(
                line.text,
                style = MaterialTheme.typography.bodySmall,
                color = if (line.fromSelections) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (wish.note.isNotBlank()) {
            Text(
                wish.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (hitCount != null) {
            Text(
                if (hitCount > 0) "本轮已开 $hitCount 门" else "本轮未匹配到开课",
                style = MaterialTheme.typography.bodySmall,
                color = if (hitCount > 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (hitCount != null && hitCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onOpenCenter,
                    modifier = Modifier.heightIn(min = 44.dp),
                ) { Text("去选课中心确认") }
            }
        }
    }
}

/**
 * 添加/编辑弹窗：课程名关键词（必填）、教师名（可选）、优先级三档、备注。
 *
 * **不迁公共件**（2026-11-06 复核）：正文是三个 `OutlinedTextField` + FilterChip 的表单，
 * 而 `AppConfirmDialog` 的正文槽会套 `verticalScroll`——输入框进滚动容器后，聚焦时键盘
 * 弹出与光标定位都不可靠。判定条件与文案逐字沿用原实现。
 */
@Composable
private fun WishEditDialog(
    initial: SelectionWish,
    onSave: (SelectionWish) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.nameKeyword) }
    var teacher by remember { mutableStateOf(initial.teacherKeyword) }
    var note by remember { mutableStateOf(initial.note) }
    var priority by remember { mutableIntStateOf(initial.priority) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isEmpty()) "添加预选课程" else "编辑预选课程") },
        text = {
            DialogWindowFadeEffect()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("课程名关键词（必填）") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("教师名关键词（可选）") },
                    singleLine = true,
                )
                Column {
                    Text(
                        "优先级",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectionWishes.PRIORITIES.sortedDescending().forEach { level ->
                            FilterChip(
                                selected = level == priority,
                                onClick = { priority = level },
                                label = { Text(SelectionWishes.priorityLabel(level)) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                )
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val candidate = initial.copy(
                        nameKeyword = name.trim(),
                        teacherKeyword = teacher.trim(),
                        note = note.trim(),
                        priority = priority,
                    )
                    val problem = SelectionWishes.validate(candidate)
                    if (problem != null) {
                        error = problem
                    } else {
                        onSave(candidate)
                    }
                },
                modifier = Modifier.heightIn(min = 44.dp),
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) { Text("取消") }
        },
    )
}
