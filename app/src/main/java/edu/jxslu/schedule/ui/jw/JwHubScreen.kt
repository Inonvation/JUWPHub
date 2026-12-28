package edu.jxslu.schedule.ui.jw

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.jw.JwUrls
import edu.jxslu.schedule.data.repo.ExamSnapshotStore
import edu.jxslu.schedule.domain.CourseKind
import edu.jxslu.schedule.domain.ExamMapper.ExamEntry
import edu.jxslu.schedule.domain.ScheduleCalculator
import edu.jxslu.schedule.domain.ScoreCalculator
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.LocalBottomBarClearance
import edu.jxslu.schedule.ui.common.SectionHeader
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberResumeTick
import edu.jxslu.schedule.ui.jwvw.JwWebActionButton
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.AppleGlassTopBar
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import edu.jxslu.schedule.ui.theme.apple.LocalAppleBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import edu.jxslu.schedule.ui.theme.Motion
import com.kyant.backdrop.backdrops.layerBackdrop
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Analytics01
import me.rerere.hugeicons.stroke.Book01
import me.rerere.hugeicons.stroke.Calendar01
import me.rerere.hugeicons.stroke.CheckmarkCircle02
import me.rerere.hugeicons.stroke.ChevronRight
import me.rerere.hugeicons.stroke.File01
import me.rerere.hugeicons.stroke.Layers01
import me.rerere.hugeicons.stroke.Task01
import me.rerere.hugeicons.stroke.Toolbox

/**
 * 教务 Tab（2026-10-20 新 IA，2026-10-20 第三版；2026-10-21 课表入原生页）。
 *
 * 这一版只保留「总览 + 快捷入口 + 分组卡」：网页核对按钮不再堆在每一行，
 * 已经分别落到成绩、考试、教材、学业、培养方案、实习基地、选课、教学日历
 * 各自的页面顶栏。理论 / 实验课表也先落到本机课表的只读清单（网页核对在页顶栏）。
 * 学籍信息不在这里——按用户口径收进左侧栏的头像区（2026-10-21）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JwHubScreen(
    onOpenTheorySchedule: () -> Unit,
    onOpenLabSchedule: () -> Unit,
    onOpenScores: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenTextbooks: () -> Unit,
    onOpenScholar: () -> Unit,
    onOpenCurriculum: () -> Unit,
    onOpenSelection: () -> Unit,
    onOpenInternship: () -> Unit,
    onOpenTeachingCalendar: () -> Unit,
    onOpenTeachingEval: () -> Unit,
    onOpenLeaveHub: () -> Unit,
    onOpenRepair: () -> Unit,
    onOpenCalendar: () -> Unit,
    /** 再点当前 tab（底栏「教务」）的回顶计数：值变化时列表平滑滚回顶部。 */
    reselectTick: Int = 0,
) {
    val clearance = LocalBottomBarClearance.current
    val stats = rememberJwHubStats()
    val snackbar = remember { SnackbarHostState() }
    val quickEntries = listOf(
        QuickEntry("理论课表", stats.theoryShort, HugeIcons.Book01, onOpenTheorySchedule),
        QuickEntry("实验课表", stats.labShort, HugeIcons.Layers01, onOpenLabSchedule),
        QuickEntry("成绩查询", stats.scoresShort, HugeIcons.Analytics01, onOpenScores),
        QuickEntry("考试安排", stats.examsShort, HugeIcons.Calendar01, onOpenExams),
    )

    val sections = listOf(
        HubSection(
            title = "教务服务",
            entries = listOf(
                HubEntry("教材", "本学期教材清单", HugeIcons.Book01, onOpenTextbooks),
                HubEntry("选课", "记录 · 轮次", HugeIcons.Task01, onOpenSelection),
                HubEntry("教学日历", "第 1 周周一 · 每周起止", HugeIcons.Calendar01, onOpenTeachingCalendar),
            ),
        ),
        HubSection(
            title = "学业与规划",
            entries = listOf(
                HubEntry("学业完成情况", "培养方案达成度", HugeIcons.Analytics01, onOpenScholar),
                HubEntry("培养方案", "课程设置总表", HugeIcons.Book01, onOpenCurriculum),
                HubEntry("实习基地", "基地清单", HugeIcons.Layers01, onOpenInternship),
            ),
        ),
        HubSection(
            title = "学工与校历",
            entries = listOf(
                HubEntry("学生评教", "评完解锁成绩", HugeIcons.CheckmarkCircle02, onOpenTeachingEval),
                HubEntry("请假系统", "请假 · 销假 · 续假", HugeIcons.File01, onOpenLeaveHub),
                HubEntry("宿舍报修", "进度 · 审批", HugeIcons.Toolbox, onOpenRepair),
                HubEntry("校历", "学年校历", HugeIcons.Calendar01, onOpenCalendar),
            ),
        ),
    )

    val apple = LocalAppleStyle.current
    val appleBackdrop = LocalAppleBackdrop.current
    val listState = rememberLazyListState()
    // 再点当前 tab：不换页，列表滚回顶部（iOS 习惯）。已处理计数用普通 remember 并以当前计数初始化：
    // 切走再切回来、旋转或进程重建（reselectTick 归零）都不会把旧计数当成新点击又滚一次。
    var handledReselectTick by remember { mutableStateOf(reselectTick) }
    LaunchedEffect(reselectTick) {
        if (reselectTick != handledReselectTick) {
            handledReselectTick = reselectTick
            listState.animateScrollToItem(0)
        }
    }
    // 顶栏滚动边缘进度（0..1，连续）：绘制期读取，滚动时不重组。
    val glassEdge = rememberAppleTopBarEdgeProgress(listState)
    var glassBarHeight by remember { mutableStateOf(0.dp) }
    val topBarContent: @Composable () -> Unit = {
        TopAppBar(
            windowInsets = pinnedStatusBars(),
            colors = if (apple) {
                TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            } else {
                TopAppBarDefaults.topAppBarColors()
            },
            title = {
                Column {
                    Text(
                        text = "教务",
                        style = if (apple) {
                            MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 30.sp,
                                lineHeight = 36.sp,
                                letterSpacing = 0.sp,
                            )
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = if (apple) FontWeight.Bold else FontWeight.SemiBold,
                    )
                    Text(
                        text = stats.header,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                }
            },
            actions = {
                // 2026-11-08 用户口径：这一格去**校园门户**（工作台 / 服务 / 应用），
                // 不是强智教务主页。门户自己会跳统一认证，Browse 窗口的自动登录照旧接管。
                JwWebActionButton("校园门户", JwUrls.PORTAL, description = "打开学校智慧校园门户")
            },
        )
    }
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { AppSnackbarHost(snackbar) },
        topBar = {
            if (apple) {
                AppleGlassTopBar(
                    progress = { glassEdge.value },
                    onHeightChanged = { glassBarHeight = it },
                ) { topBarContent() }
            } else {
                topBarContent()
            }
        },
    ) { padding ->
        val topInset = if (apple) padding.calculateTopPadding() else 0.dp
        LazyColumn(
            modifier = if (apple) {
                Modifier
                    .then(if (appleBackdrop != null) Modifier.layerBackdrop(appleBackdrop) else Modifier)
                    .background(MaterialTheme.colorScheme.background)
                    .then(
                        if (glassBarHeight > 0.dp) {
                            Modifier.scrollEdgeContentFade(
                                progress = { glassEdge.value },
                                headerHeight = glassBarHeight,
                                headerTop = pinnedStatusBars().asPaddingValues().calculateTopPadding(),
                                solidBackgroundColor = MaterialTheme.colorScheme.background,
                            )
                        } else {
                            Modifier
                        },
                    )
            } else {
                Modifier.padding(padding)
            },
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInset + 4.dp,
                bottom = 20.dp + clearance,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "summary") {
                SummaryCard(stats)
            }

            item(key = "quick") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickEntries.forEach { entry ->
                        QuickTile(entry, Modifier.weight(1f))
                    }
                }
            }

            sections.forEach { section ->
                item(key = "header-${section.title}") {
                    SectionHeader(
                        title = section.title,
                        trailing = "${section.entries.size} 项",
                        horizontalPadding = 0.dp,
                        topPadding = 8.dp,
                        bottomPadding = 0.dp,
                    )
                }
                item(key = "card-${section.title}") {
                    AppCard(contentPadding = PaddingValues(0.dp)) {
                        section.entries.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 48.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                )
                            }
                            HubRow(entry)
                        }
                    }
                }
            }

            item(key = "footer") {
                Text(
                    text = "数据来自教务系统，非学校官方应用；有疑问以教务网页为准。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp, end = 4.dp),
                )
            }
        }
    }
}

private data class HubEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

private data class HubSection(
    val title: String,
    val entries: List<HubEntry>,
)

private data class QuickEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun SummaryCard(stats: JwHubStats) {
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "学业概览",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stats.scoreTerm,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Metric("成绩", stats.scores, Modifier.weight(1f))
            Metric("考试", stats.exams, Modifier.weight(1f))
        }
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )
        Row(Modifier.fillMaxWidth()) {
            Metric("教材", stats.textbooks, Modifier.weight(1f))
            Metric("课表", stats.schedule, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickTile(entry: QuickEntry, modifier: Modifier = Modifier) {
    AppCard(
        modifier = modifier.heightIn(min = 78.dp),
        onClick = entry.onClick,
        onClickLabel = entry.title,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    imageVector = entry.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                    size = 17.dp,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HubRow(entry: HubEntry) {
    val haptics = rememberAppHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = entry.title) {
                haptics.tap()
                entry.onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            imageVector = entry.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
            size = 22.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppIcon(
            imageVector = HugeIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
            modifier = Modifier.size(16.dp),
            size = 16.dp,
        )
    }
}

private data class JwHubStats(
    val header: String,
    val scoreTerm: String,
    val scores: String,
    val scoresShort: String,
    val exams: String,
    val examsShort: String,
    val textbooks: String,
    val schedule: String,
    val theoryShort: String,
    val labShort: String,
    /**
     * 考试快照是否已读回。false 时 [exams] / [examsShort] 是占位符「…」而不是
     * 「暂无考试」——快照是磁盘文件，异步读，读到之前不能下「没有考试」的结论
     * （2026-11-06 审计 2-B）。
     */
    val examLoaded: Boolean = true,
)

/**
 * 从现有仓库拼出首页数字，不新建数据层：
 * - 成绩取**最近有数据的学期**，不拿空的本学期充数；
 * - 考试读 `ExamSnapshotStore`（考试提醒链写的快照）；
 * - 教材取当前课表学期；
 * - 课表取当前周次与小节合计。
 */
/**
 * 教务页统计的**进程内上一份结果**（2026-12-12，R4）。
 *
 * 根因：四条 Room 流用 `collectAsStateWithLifecycle(initialValue = null/emptyList())`，
 * 切 Tab 回来时组合重建，首帧拿到的是初值（null / 空表），于是先画一帧
 * 「未配置学期 / 课表为空 / 暂无成绩」，下一帧才跳成真值——三个 Tab 里唯一可见的跳变。
 *
 * 修法不是给四条流各配一份初值缓存（那要再维护四份状态），而是缓存**算完的结果**：
 * 首帧若发现「四条流都还没吐值」且手里有上一份，就直接用它。Room 的流一两帧内就会
 * 补上真值，届时自动换成新的。
 *
 * `@Volatile`：只有主线程写，但可能被另一个窗口（教务导入页）的组合读。
 */
@Volatile
private var lastJwHubStats: JwHubStats? = null

@Composable
private fun rememberJwHubStats(): JwHubStats {
    val context = LocalContext.current
    val repo = remember(context) { Graph.repository(context) }
    val scoreRepo = remember(context) { Graph.scoreRepository(context) }
    val resumeTick = rememberResumeTick()

    val semester by repo.semester.collectAsStateWithLifecycle(initialValue = null)
    val courses by repo.courses.collectAsStateWithLifecycle(initialValue = emptyList())
    val scoresByTerm by scoreRepo.observeAllGroupedByTerm()
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    val textbookTitles by repo.textbookTitlesByCourse
        .collectAsStateWithLifecycle(initialValue = emptyMap())

    var term by remember { mutableStateOf<String?>(null) }
    /**
     * 考试快照（filesDir 里的 JSON）——**读盘必须离开主线程**（2026-11-06 审计 2-B）。
     *
     * 原实现是 `remember(resumeTick) { ExamSnapshotStore(context).load() }`：组合期同步读盘，
     * 而且 `resumeTick` 每变一次（每次回到本页）就再读一次。
     * 改成 LaunchedEffect + IO 之后首帧没有值，所以另配 [examSnapshotLoaded]：
     * 读到之前「考试」两处显示占位符「…」，**不显示**「暂无考试」——后者是结论，
     * 先显示再跳成「3 场」就是闪一下（这是不能为了干净引入的那种闪烁）。
     */
    var examSnapshot by remember { mutableStateOf<ExamSnapshotStore.Snapshot?>(null) }
    var examSnapshotLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(resumeTick) {
        term = runCatching { repo.currentTerm() }.getOrNull()
        examSnapshot = withContext(Dispatchers.IO) {
            runCatching { ExamSnapshotStore(context).load() }.getOrNull()
        }
        examSnapshotLoaded = true
    }

    val computed = remember(
        semester, courses, scoresByTerm, textbookTitles, term, examSnapshot, examSnapshotLoaded,
    ) {
        val today = LocalDate.now()
        val latestScoreTerm = scoresByTerm.entries
            .filter { it.value.isNotEmpty() }
            .maxByOrNull { it.key }
            ?.key
        val summary = latestScoreTerm?.let { t ->
            ScoreCalculator.summarize(t, scoresByTerm[t].orEmpty())
        }
        val scores = when {
            summary == null || summary.courseCount == 0 -> "暂无成绩"
            else -> buildString {
                append("${summary.courseCount} 门")
                summary.weightedAverage?.let { append(" · 加权 ${"%.1f".format(it)}") }
            }
        }
        val scoresShort = summary?.takeIf { it.courseCount > 0 }
            ?.let { "${it.courseCount} 门" }
            ?: "暂无"

        val examStat = examStatText(examSnapshot?.exams.orEmpty(), today, examSnapshotLoaded)

        val bookCount = textbookTitles.values.sumOf { it.size }
        val textbooks = if (bookCount == 0) "暂无教材" else "$bookCount 本"

        val week = semester?.let { cfg ->
            ScheduleCalculator.weekNumberOf(cfg, today).takeIf { it in 1..cfg.totalWeeks }
        }
        val sections = week
            ?.let { ScheduleCalculator.coursesInWeek(courses, it) }
            ?.sumOf { it.endSection - it.startSection + 1 }
            ?: 0
        val schedule = when {
            courses.isEmpty() -> "课表为空"
            week == null -> "共 ${courses.size} 门课"
            sections == 0 -> "第 $week 周无课"
            else -> "第 $week 周 · $sections 节"
        }
        val header = when {
            term.isNullOrBlank() -> "未配置学期"
            week == null -> term.orEmpty()
            else -> "第 $week 周 · $term"
        }

        JwHubStats(
            header = header,
            scoreTerm = latestScoreTerm ?: "最近学期",
            scores = scores,
            scoresShort = scoresShort,
            exams = examStat.summary,
            examsShort = examStat.short,
            textbooks = textbooks,
            schedule = schedule,
            // 快捷格副标题：理论 / 实验各自的课次数（不是「门」，一门课可能分多块）
            theoryShort = courses.count { it.kind == CourseKind.Theory }
                .takeIf { it > 0 }?.let { "$it 条" } ?: "暂无",
            labShort = courses.count { it.kind == CourseKind.Lab }
                .takeIf { it > 0 }?.let { "$it 条" } ?: "暂无",
            examLoaded = examSnapshotLoaded,
        )
    }

    // 四条流都还没吐值（= 刚切回来、组合重建的首帧）时，先用进程内上一份，
    // 避免先画一帧「未配置学期 / 课表为空」。Room 一两帧内就会补上真值。
    val nothingLoaded = semester == null && courses.isEmpty() && scoresByTerm.isEmpty() &&
        textbookTitles.isEmpty()
    val result = if (nothingLoaded) lastJwHubStats ?: computed else computed
    // 只在主线程写；SideEffect 保证写发生在组合成功提交之后，不会读到半成品
    SideEffect { lastJwHubStats = result }
    return result
}

/** 教务页「考试」两处文案：概览卡的「考试」指标 + 快捷格副标题。 */
internal data class ExamStatText(val summary: String, val short: String)

/**
 * 考试场次口径（2026-11-19）：**本学期总场次**，与考试页表头「共 N 场」同一份数
 * （[ExamSnapshotStore] 那份快照，两边同源）。
 *
 * 旧实现数的是「还没考的场次」：11-17 那场考完之后 9 场变 8 场，用户报成
 * 「教务已经 9 场，卡片还是 8 场，重启也没用」——数据其实是新的，口径在掉数。
 * 「最近」只取待考里最早的一场（含当天）；全都考完时保留总场次并标「均已结束」。
 */
internal fun examStatText(
    exams: List<ExamEntry>,
    today: LocalDate,
    loaded: Boolean,
): ExamStatText {
    // 快照是磁盘文件、异步读：读到之前不下「没有考试」的结论（届时会闪一下）
    if (!loaded) return ExamStatText("…", "…")
    val dated = exams.filter { it.date.isNotBlank() }
    if (dated.isEmpty()) return ExamStatText("暂无考试", "暂无")
    val todayText = today.toString()
    val next = dated.filter { it.date >= todayText }.minByOrNull { it.date }
    val summary = if (next != null) {
        "共 ${dated.size} 场 · 最近 ${next.date.drop(5)}"
    } else {
        "共 ${dated.size} 场 · 均已结束"
    }
    return ExamStatText(summary, "${dated.size} 场")
}
