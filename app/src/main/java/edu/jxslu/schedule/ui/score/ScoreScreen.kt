package edu.jxslu.schedule.ui.score
import edu.jxslu.schedule.ui.common.AppTopBar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import edu.jxslu.schedule.ui.common.AppFilterChip as FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.SubpageActivity
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.TranscriptActivity
import edu.jxslu.schedule.data.jw.JwUrls
import edu.jxslu.schedule.data.repo.ScoreSync
import edu.jxslu.schedule.domain.ScoreCalculator
import edu.jxslu.schedule.domain.ScoreGroups
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppSegmentedControl
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.AppleRefreshIndicator
import edu.jxslu.schedule.domain.ScoreRecord
import edu.jxslu.schedule.domain.ScoreSortMode
import edu.jxslu.schedule.domain.TermSummary
import edu.jxslu.schedule.domain.YearGroup
import edu.jxslu.schedule.ui.common.EmptyHint
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppCardRow
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.LoadingHint
import edu.jxslu.schedule.ui.common.SectionHeader
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberRefreshHold
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.common.appleEdgeInnerPadding
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.jwvw.JwWebActionButton
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.BellRing
import me.rerere.hugeicons.stroke.FileDownload

/** 「全部」档的选中哨兵值：学期号/学年号不可能出现的字符串，避免与真实数据撞值。 */
private const val SCOPE_ALL = "\u0000all"

/**
 * 成绩查询（DESIGN §4.15）：按学期 / 按学年两种分组切换展示 + 汇总 + 课程卡列表，
 * 两种视图首位都有「全部」档（全量聚合：总加权平均 / 总绩点 / 总修得学分）。
 *
 * 数据全局归属学生、按学期整体替换；下拉刷新走 [ScoreSync] 的 OkHttp 自动同步链，
 * 抓全部学期、比对差异后直接更新本地库，不再需要进入教务 WebView 手动导入；
 * 顶栏仍保留「网页核对」作为查看教务原页面的入口。清空学期已迁到「成绩设置」的
 * 「数据」段（选择学期后二次确认）。
 * 评教未完成（pendingReview）的课程不显示分数也不进统计，单独呈现「待评教」标记，
 * 避免用户误以为成绩丢失。
 *
 * 「导出带章成绩单」（DESIGN §3.14）是另一个数据源：出的是教务处签章系统生成的正式单据，
 * 与本页的本地成绩库无关。2026-12-12 起入口挂在汇总卡右侧（[TranscriptAction]），
 * 不占列表位置；空态没有汇总卡，另给一张说明卡。
 *
 * 列表排序（DESIGN §4.15）：设置页三档——默认/成绩/绩点，只作用于学期分组内部；
 * 加权平均分与平均绩点不计任选课（通识任选、专业任选等），汇总卡展示计算公式并标注「仅供参考」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scoreRepo = remember { Graph.scoreRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var refreshing by remember { mutableStateOf(false) }
    // 下拉刷新驻留：只认用户触发，busy 只续命，避免快速失败时指示器抽搐（ui/common/RefreshHold.kt）
    val refreshHold = rememberRefreshHold(busy = refreshing)

    fun refresh() {
        if (refreshing) return
        refreshing = true
        refreshHold.begin()
        haptics.tap()
        scope.launch {
            val result = try {
                // force：手动刷新不吃提醒开关 / 间隔闸门；抓取、差异检测与按学期替换都在同步层完成
                Graph.scoreSync(context).sync(force = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ScoreSync.Result.Failed(e.message ?: "刷新失败")
            } finally {
                refreshing = false
            }
            val feedback = scoreRefreshFeedback(result)
            snackbar.showNotice(
                AppNoticeVisuals(
                    message = feedback.text,
                    tone = feedback.tone,
                ),
            )
        }
    }

    // null = Room 流首帧未到（未就绪），非 null 空列表 = 确实没有成绩。
    // 不区分的话，首帧会先渲染「还没有成绩」空态再跳真实数据（与今日页 ready
    // 门闸同根因的闪屏，今日页修在 ViewModel，这里数据流是冷流直订，收口在 UI 侧）
    val termsState by scoreRepo.observeTerms()
        .collectAsState(initial = null)
    val allByTermState by scoreRepo.observeAllGroupedByTerm()
        .collectAsState(initial = null)
    val ready = termsState != null && allByTermState != null
    val terms = termsState.orEmpty()
    val allByTerm = allByTermState.orEmpty()
    val yearGroups = remember(allByTerm) { ScoreGroups.group(allByTerm.keys.toList()) }

    // 分组模式/排序/任选课口径持久化在 DataStore（DESIGN §4.15）：重进页面不重置；
    // 学期内具体选中项页内记忆即可
    val prefsStore = remember { Graph.displayPrefs(context) }
    val includeFreeElectives by prefsStore.scoreIncludeFreeElectives.collectAsState(initial = false)
    val groupByYear by prefsStore.scoreGroupByYear.collectAsState(initial = false)
    val sortMode by prefsStore.scoreSortMode.collectAsState(initial = ScoreSortMode.Default)
    // 具体选中项只记在页内（rememberSaveable：转屏不丢，也不落 DataStore）；
    // 分组模式 / 排序 / 任选课口径才进 DataStore
    var selectedTerm by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedYear by rememberSaveable { mutableStateOf<String?>(null) }

    // 列表到位后的默认选择：最新有数据的学期/学年；用户切换后以用户为准。
    // **首帧数据未到（列表为空）时必须直接返回**：转屏后恢复出来的选中项要靠这两条
    // 效果校验，拿空列表去比会把恢复值当成「已失效」清掉，再落到默认项上
    // （2026-12-12 真机/模拟器实测：转屏后 大二 被重置回 大三）。
    LaunchedEffect(terms) {
        if (terms.isEmpty()) return@LaunchedEffect
        if (selectedTerm == null || (selectedTerm != SCOPE_ALL && selectedTerm !in terms)) {
            selectedTerm = terms.firstOrNull()
        }
    }
    LaunchedEffect(yearGroups) {
        if (yearGroups.isEmpty()) return@LaunchedEffect
        if (selectedYear != SCOPE_ALL && yearGroups.none { it.academicYear == selectedYear }) {
            selectedYear = yearGroups.firstOrNull()?.academicYear
        }
    }

    val selectedGroup = yearGroups.firstOrNull { it.academicYear == selectedYear }
    val summary: TermSummary? = when {
        groupByYear && selectedYear == SCOPE_ALL ->
            ScoreCalculator.summarize("全部", allByTerm.values.flatten(), includeFreeElectives)
        groupByYear -> selectedGroup?.let { group ->
            ScoreCalculator.summarize(
                group.academicYear,
                group.terms.flatMap { allByTerm[it].orEmpty() },
                includeFreeElectives,
            )
        }
        selectedTerm == SCOPE_ALL ->
            ScoreCalculator.summarize("全部", allByTerm.values.flatten(), includeFreeElectives)
        else -> allByTerm[selectedTerm]?.let {
            ScoreCalculator.summarize(selectedTerm.orEmpty(), it, includeFreeElectives)
        }
    }

    // 筛选卡收起态的摘要：一行说清「按哪种口径、正在看哪一段」，
    // 让「收起」不等于「藏起来」——不展开也知道当前筛选。
    val scopeSummary = if (groupByYear) {
        val label = if (selectedYear == SCOPE_ALL) {
            "全部"
        } else {
            yearGroups.firstOrNull { it.academicYear == selectedYear }?.displayLabel() ?: "全部"
        }
        "按学年 · $label"
    } else {
        val label = if (selectedTerm == SCOPE_ALL) "全部" else selectedTerm ?: "全部"
        "按学期 · $label"
    }
    val listState = rememberLazyListState()
    val listScrolled by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    val apple = LocalAppleStyle.current
    val glassEdge = rememberAppleTopBarEdgeProgress(listState)
    AppleEdgePage(
        title = "成绩查询",
        onBack = onBack,
        progress = { glassEdge.value },
        titleStyle = MaterialTheme.typography.titleMedium,
        actions = {
            JwWebActionButton(
                title = "成绩查询",
                url = JwUrls.SCORE_FRM,
                description = "在教务网页核对成绩",
            )
            IconButton(onClick = { SubpageActivity.start(context, SubpageScreen.SCORE_SETTINGS) }) {
                Icon(Icons.Filled.Settings, contentDescription = "成绩设置")
            }
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshHold.isRefreshing,
            onRefresh = { refresh() },
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding),
            state = pullState,
            indicator = {
                AppleRefreshIndicator(
                    state = pullState,
                    isRefreshing = refreshHold.isRefreshing,
                    topInset = if (apple) padding.calculateTopPadding() else 0.dp,
                )
            },
        ) {
            when {
                // 未就绪：水滴呼吸加载态，避免「还没有成绩」空态闪现
                !ready -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .appleEdgeInnerPadding(apple, padding),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LoadingHint("正在读取成绩")
                    }
                }
                terms.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .appleEdgeInnerPadding(apple, padding),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        EmptyHint(
                            title = "还没有成绩",
                            body = "下拉刷新或点下方按钮，从教务自动获取全部学期的成绩并更新。\n刷新只读教务数据，不会写入课表。",
                            actionLabel = "立即刷新",
                            onAction = { refresh() },
                        )
                        Spacer(Modifier.height(8.dp))
                        // 本地没导入过成绩，也照样能从教务处签章系统导出正式单据（两边数据源不同）
                        ExportTranscriptCard(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = { TranscriptActivity.start(context) },
                        )
                        Spacer(Modifier.height(10.dp))
                        // 提醒等出分是主场景之一：空态给一行入口卡（与导出卡同语言，
                        // 开关与间隔在「成绩设置」页承载——别在这再长出一个设置块）
                        AppCardRow(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = { SubpageActivity.start(context, SubpageScreen.SCORE_SETTINGS) },
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "出分提醒",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "新出成绩或复查改分时通知 · 在成绩设置里开启",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                            }
                            AppIcon(
                                HugeIcons.BellRing,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                else -> {
                    val rows: List<ScoreRow> = when {
                        // 「全部」档：按学期小节头平铺全量（两种分组模式同一口径）
                        (!groupByYear && selectedTerm == SCOPE_ALL) ||
                            (groupByYear && selectedYear == SCOPE_ALL) ->
                            allByTerm.entries.sortedByDescending { it.key }.flatMap { (term, list) ->
                                listOf(ScoreRow.Header(term, list.size)) +
                                    ScoreCalculator.sort(list, sortMode).map { ScoreRow.Record(it) }
                            }
                        // `distinct()`：分组头的 LazyColumn key 是 `t:<学期>`，学年分组里若出现
                        // 重复学期（服务端数据异常 / 学年映射重叠）会撞 key 直接抛异常
                        groupByYear -> selectedGroup?.terms?.distinct()?.flatMap { term ->
                            val list = allByTerm[term].orEmpty()
                            listOf(ScoreRow.Header(term, list.size)) +
                                ScoreCalculator.sort(list, sortMode).map { ScoreRow.Record(it) }
                        }.orEmpty()
                        else -> ScoreCalculator.sort(allByTerm[selectedTerm].orEmpty(), sortMode)
                            .map { ScoreRow.Record(it) }
                    }
                    val recordCount = rows.count { it is ScoreRow.Record }
                    // 换学期 / 换学年 / 换分组后回到顶部：列表已经换成另一份数据，停在原滚动位置
                    // 会让人以为「切了没反应」，或者直接落在新学期列表的中段
                    val scopeKey = if (groupByYear) {
                        "y:${selectedYear.orEmpty()}"
                    } else {
                        "t:${selectedTerm.orEmpty()}"
                    }
                    // 只在**切换**时回顶：`remember` 在转屏后重新初始化为当前 scope，
                    // 否则每次重组（含转屏）都会把恢复出来的滚动位置顶回第一行
                    var lastScope by remember { mutableStateOf(scopeKey) }
                    LaunchedEffect(scopeKey) {
                        if (scopeKey != lastScope) {
                            lastScope = scopeKey
                            if (listState.firstVisibleItemIndex > 0 ||
                                listState.firstVisibleItemScrollOffset > 0
                            ) {
                                listState.animateScrollToItem(0)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .appleEdgeInnerPadding(apple, padding),
                    ) {
                        // 筛选卡常驻在列表之外（不随列表滚走）：滚到中段也能换学期；
                        // 它自己展开/收起的高度动画也就不会把下面每一行都拖进
                        // `animateItem` 的位移动画（见 .agents/rules/ui-common.md「自身高度会动画的列表项」）
                        ScoreFilterCard(
                            groupByYear = groupByYear,
                            onGroupByYearChange = { scope.launch { prefsStore.setScoreGroupByYear(it) } },
                            scopeSummary = scopeSummary,
                            terms = terms,
                            selectedTerm = selectedTerm,
                            onSelectTerm = { selectedTerm = it },
                            yearGroups = yearGroups,
                            selectedYear = selectedYear,
                            onSelectYear = { selectedYear = it },
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        )
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item {
                                SummaryCard(
                                    summary,
                                    total = recordCount,
                                    includeFreeElectives = includeFreeElectives,
                                    onExportTranscript = { TranscriptActivity.start(context) },
                                )
                            }
                            item {
                                SectionHeader(
                                    title = "成绩明细",
                                    trailing = "$recordCount 门",
                                    horizontalPadding = 0.dp,
                                    topPadding = 6.dp,
                                    bottomPadding = 0.dp,
                                )
                            }
                            // key 用库里主键（`ScoreRecord.id` 是 Room 自增 PK，全表唯一），
                            // 所以不再有「同课号多行撞 key」的顾虑——那是当初不设 key 的原因，
                            // 现在键从数据库来，撞不上。有了 key 才能上 animateItem：
                            // 切学期 / 换排序时逐行滑走，而不是整屏硬跳（2026-11-06 批 4-5）。
                            items(
                                rows,
                                key = { row ->
                                    when (row) {
                                        is ScoreRow.Header -> "t:${row.term}"
                                        is ScoreRow.Record -> "s:${row.record.id}"
                                    }
                                },
                            ) { row ->
                                when (row) {
                                    is ScoreRow.Header ->
                                        TermSectionHeader(row.term, row.count, Modifier.animateItem())
                                    is ScoreRow.Record ->
                                        ScoreCard(row.record, Modifier.animateItem())
                                }
                            }
                            item {
                                Text(
                                    "数据按学期整体替换存储；下拉刷新会自动获取最新成绩。" +
                                        "清空学期在「成绩设置」里操作。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 列表行：按学年视图里学期小节头与成绩卡混排。 */
private sealed interface ScoreRow {
    data class Header(val term: String, val count: Int) : ScoreRow
    data class Record(val record: ScoreRecord) : ScoreRow
}

/**
 * 筛选卡：**默认收起**，收起态只有一行「按学期 · 2025-2026-2」摘要 + 展开箭头；
 * 点开才出现「按学期 / 按学年」分段按钮与学期 / 学年 chips，选完自动收起。
 *
 * 为什么收起（2026-12-12 用户口径）：展开态要占掉首屏一百来 dp，而筛选是一次性动作，
 * 选完空间应该还给汇总与成绩明细。收起不等于藏起来——摘要那一行就写着当前口径与范围。
 *
 * 为什么常驻在列表之外：列表里放高度会动画的项，`animateItem()` 的位移动画会对下面每一项
 * 都生效，展开过程中每行都被判成「位置变了」（见 `.agents/rules/ui-common.md`）。放在
 * 列表上方还顺带解决了「滚到中段想换学期得先滚回顶部」。
 */
@Composable
private fun ScoreFilterCard(
    groupByYear: Boolean,
    onGroupByYearChange: (Boolean) -> Unit,
    scopeSummary: String,
    terms: List<String>,
    selectedTerm: String?,
    onSelectTerm: (String) -> Unit,
    yearGroups: List<YearGroup>,
    selectedYear: String?,
    onSelectYear: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 只记在页内（rememberSaveable）：进页一律收起，转屏不丢
    var expanded by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberAppHaptics()
    AppCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (expanded) "收起筛选" else "展开筛选") {
                    haptics.tap()
                    expanded = !expanded
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = scopeSummary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val arrowAngle by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                // 展开慢一档、收起快一档，与下面 AnimatedVisibility 的两段配对
                animationSpec = if (expanded) Motion.reveal() else Motion.state(),
                label = "filterArrow",
            )
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.padding(start = 6.dp).rotate(arrowAngle),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(Motion.reveal(), expandFrom = Alignment.Top) +
                fadeIn(Motion.reveal()),
            exit = shrinkVertically(Motion.state(), shrinkTowards = Alignment.Top) +
                fadeOut(Motion.state()),
        ) {
            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                AppSegmentedControl(
                    options = listOf("按学期", "按学年"),
                    selectedIndex = if (groupByYear) 1 else 0,
                    onSelect = { index ->
                        val byYear = index == 1
                        if (byYear != groupByYear) {
                            haptics.toggle()
                            onGroupByYearChange(byYear)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                // 两种分组的 chips 同高（单行 chip），所以只做淡入淡出，不引 SizeTransform
                Crossfade(
                    targetState = groupByYear,
                    animationSpec = Motion.state(),
                    label = "filterChips",
                ) { byYear ->
                    if (byYear) {
                        YearChips(
                            groups = yearGroups,
                            selected = selectedYear,
                            onSelect = {
                                haptics.toggle()
                                onSelectYear(it)
                                expanded = false
                            },
                        )
                    } else {
                        TermChips(
                            terms = terms,
                            selected = selectedTerm,
                            onSelect = {
                                haptics.toggle()
                                onSelectTerm(it)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TermChips(
    terms: List<String>,
    selected: String?,
    onSelect: (String) -> Unit,
) {
    GroupChips(
        items = listOf("全部" to SCOPE_ALL) + terms.map { it to it },
        selected = selected,
        onSelect = onSelect,
    )
}

/** 学年 chip / 摘要里的显示名：「大三 2025-2026」；解析不出年级的只显示学年号。 */
private fun YearGroup.displayLabel(): String =
    gradeLabel?.let { "$it $academicYear" } ?: academicYear

@Composable
private fun YearChips(
    groups: List<YearGroup>,
    selected: String?,
    onSelect: (String) -> Unit,
) {
    GroupChips(
        items = listOf("全部" to SCOPE_ALL) + groups.map { it.displayLabel() to it.academicYear },
        selected = selected,
        onSelect = onSelect,
    )
}

@Composable
private fun GroupChips(
    items: List<Pair<String, String>>,
    selected: String?,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (label, value) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label) },
            )
        }
    }
}

/**
 * 汇总卡：左两个指标，右侧是「导出带章成绩单」入口（2026-12-12 用户口径：
 * 下载电子成绩单放在加权平均 / 平均绩点卡片的右侧）。
 *
 * 为什么放这儿：导出是页面级的独立出口（签章系统出正式单据，与本地成绩库无关），
 * 挂在汇总卡右侧既不与成绩卡混排，也不用翻到列表末尾；空态没有这张卡，另给一张说明卡。
 */
@Composable
private fun SummaryCard(
    summary: TermSummary?,
    total: Int,
    includeFreeElectives: Boolean,
    onExportTranscript: () -> Unit,
) {
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SummaryMetric(
                label = "加权平均",
                value = summary?.weightedAverage?.let(::trimNum) ?: "—",
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = "平均绩点",
                value = summary?.gpa?.let(::trimNum) ?: "—",
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                modifier = Modifier.height(36.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            )
            TranscriptAction(onClick = onExportTranscript)
        }
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )
        val note = buildString {
            append("共 $total 门")
            if (summary != null && summary.credits > 0.0) {
                append(" · 修得 ${trimNum(summary.credits)} 学分")
            }
            if (summary != null && summary.excludedCount > 0) {
                if (includeFreeElectives) {
                    append(" · 已计入 ${summary.excludedCount} 门任选课")
                } else {
                    append(" · 已不计 ${summary.excludedCount} 门任选课")
                }
            }
            if (summary != null && summary.lockedCount > 0) {
                append(" · ${summary.lockedCount} 门待评教暂不显示分数")
            }
            if (summary != null && summary.courseCount <= 0) append(" · 暂无有效分数")
        }
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
        )
        Spacer(Modifier.height(3.dp))
        // 公式已收进「成绩设置」；卡上只留一句口径去向，避免首屏被公式占满。
        Text(
            "仅供参考 · 统计口径在「成绩设置」里调整",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
        Spacer(Modifier.height(2.dp))
        // 换学期 / 学年时数值淡入淡出，而不是硬跳——这是「筛选生效了」最直接的反馈
        Crossfade(
            targetState = value,
            animationSpec = Motion.state(),
            label = "summaryMetric",
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** 学年内按学期分组的小节头：一门不落都看得出来源学期。 */
@Composable
private fun TermSectionHeader(term: String, count: Int, modifier: Modifier = Modifier) {
    Text(
        "$term · ${count}门",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 6.dp),
    )
}

@Composable
private fun ScoreCard(record: ScoreRecord, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = record.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val tags = buildList {
                    if (record.category.isNotBlank()) add(record.category)
                    if (record.examForm.isNotBlank()) add(record.examForm)
                    if (record.status.isNotBlank() && record.status != "正常考试") add(record.status)
                    if (record.credit > 0.0) add("${trimNum(record.credit)} 学分")
                }
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        tags.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (record.pendingReview) {
                    Box(
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.secondaryContainer,
                                RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            "待评教",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                } else {
                    Text(
                        text = record.scoreStr.ifBlank { "—" },
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (record.gradePoint != null) {
                        Text(
                            "绩点 ${trimNum(record.gradePoint)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 汇总卡右侧的「电子成绩单」入口：下载图标 + 一行小字标签。
 *
 * 只放一个图标会被读成「下载这两个数字」，所以标签写明是成绩单；整块可点，
 * 命中区约 60×50dp（图标 24 + 标签 + 上下内距）。
 */
@Composable
private fun TranscriptAction(onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    Column(
        modifier = Modifier
            .clickable(onClickLabel = "导出带章成绩单") {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(
            HugeIcons.FileDownload,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "电子成绩单",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/**
 * 「导出带章成绩单」说明卡（DESIGN §3.14），**只在空态出现**：数据态走汇总卡右侧的
 * [TranscriptAction]。
 *
 * 与「从教务导入」不同源：导入读的是强智成绩接口（本地按学期存），导出拿的是签章系统
 * 生成的正式 PDF。文案里把「教务处电子签章」写出来，因为这个入口的实际用途就是评优评先
 * 要交的那张单据；空态下本地一条成绩都没有，这张卡是唯一能解释该出口的地方。
 */
@Composable
private fun ExportTranscriptCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCardRow(modifier = modifier, onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(
                "导出带章成绩单",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "教务处电子签章 PDF · 可选学期 · 评优评先可用",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
        AppIcon(
            HugeIcons.FileDownload,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** 去掉无意义的尾部 0：3.0 → 3、84.50 → 84.5、84.0 → 84。 */
private fun trimNum(v: Double?): String {
    if (v == null) return "—"
    var s = "%.2f".format(v)
    s = s.trimEnd('0').trimEnd('.')
    return s.ifEmpty { "0" }
}
