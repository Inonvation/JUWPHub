package edu.jxslu.schedule.ui.eval
import edu.jxslu.schedule.ui.common.AppTopBar

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import edu.jxslu.schedule.ui.common.AppAlertDialog as AlertDialog
import edu.jxslu.schedule.ui.common.AppButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import edu.jxslu.schedule.ui.common.AppFilterChip as FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import edu.jxslu.schedule.ui.common.AppModalBottomSheet as ModalBottomSheet
import edu.jxslu.schedule.ui.common.AppOutlinedTextField as OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.JwImportActivity
import edu.jxslu.schedule.data.jw.EvalCourse
import edu.jxslu.schedule.data.jw.EvalDisplay
import edu.jxslu.schedule.data.jw.EvalForm
import edu.jxslu.schedule.data.jw.EvalLevel
import edu.jxslu.schedule.data.jw.EvalResult
import edu.jxslu.schedule.data.jw.EvalSubmission
import edu.jxslu.schedule.data.repo.EvalRepository
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.AppleRefreshIndicator
import edu.jxslu.schedule.ui.common.LabelValueRow
import edu.jxslu.schedule.ui.common.appleEdgeInnerPadding
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import edu.jxslu.schedule.ui.jwvw.JwImportMode
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ExternalLink

/**
 * 学生评教（DESIGN §4.44，2026-12-14 原生化；同日按用户口径重排）。
 *
 * 为什么不再用 WebView：评教平台是 980~1285 宽的桌面 SPA，手机视口装不下，
 * 「查看」「评价」按钮在 `el-table` 最后一列、被挤到屏幕外，用户点不进去。
 * 原生页把整条链路走完，**顶栏仍留网页入口**供核对。
 *
 * 三处体验口径（2026-12-14 用户提）：
 * ① **刷新走下**拉刷新，顶栏不放刷新按钮；
 * ② 网页入口图标与其它教务页统一（`HugeIcons.ExternalLink`，同 `JwWebActionButton`）；
 * ③ 打分用全宽底部弹层（`ModalBottomSheet`）+ 大格子，不再是窄弹窗里的竖排单选。
 *
 * **红线**：接口由 App 调，但答案是用户选的、提交是用户点的。表单默认选中最高档
 * （A+ 98 分），可改；「剩余全部评 A+」是用户显式点按钮 + 二次确认后才批量提交。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EvalScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Graph.evalRepository(context) }
    val scheduleRepo = remember { Graph.repository(context) }
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<EvalState>(EvalState.Loading) }
    var generation by remember { mutableStateOf(0) }
    /** 下拉刷新中（与首次加载分开：刷新时列表要留着，只有指示器转）。 */
    var refreshing by remember { mutableStateOf(false) }
    var formCourse by remember { mutableStateOf<EvalCourse?>(null) }
    /** 已评课程的只读详情弹层（2026-12-28：已评卡片可点开看评教结果）。 */
    var detailCourse by remember { mutableStateOf<EvalCourse?>(null) }
    var filter by remember { mutableStateOf(EvalFilter.Pending) }
    var bulkConfirm by remember { mutableStateOf(false) }
    /** 批量提交进行中：(已完成, 总数)；null = 没在跑。 */
    var bulkProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    /** 批量提交结束后没评上的课程名；非空才弹提示。 */
    var bulkFailed by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(generation) {
        // 首次进页走骨架（Loading）；下拉刷新只转指示器，列表原地保留
        if (state is EvalState.Ready) refreshing = true else state = EvalState.Loading
        val term = scheduleRepo.currentTerm()
        if (term == null) {
            refreshing = false
            state = EvalState.Error("还没有课表，先导入一次课表再来评教")
            return@LaunchedEffect
        }
        state = when (val r = repo.load(term)) {
            is EvalResult.Ok -> {
                val page = r.value
                if (page == null || page.courses.isEmpty()) EvalState.Empty
                else EvalState.Ready(page.courses)
            }
            is EvalResult.NeedLogin -> EvalState.Error(r.message)
            is EvalResult.Failed -> EvalState.Error(r.message)
        }
        refreshing = false
    }

    val ready = state as? EvalState.Ready
    val pending = ready?.courses?.filter { !it.submitted }.orEmpty()

    val apple = LocalAppleStyle.current
    val listState = rememberLazyListState()
    val glassEdge = rememberAppleTopBarEdgeProgress(listState)
    AppleEdgePage(
        title = "学生评教",
        onBack = onBack,
        progress = { glassEdge.value },
        titleStyle = MaterialTheme.typography.titleMedium,
        actions = {
            // 网页核对：与其它教务页同一枚图标（JwWebActionButton 用的 ExternalLink）。
            // 不能直接复用那个组件——它要求静态 URL，评教平台要先取 token 才能进。
            IconButton(onClick = {
                JwImportActivity.start(context, JwImportMode.TeachingEval)
            }) {
                Icon(HugeIcons.ExternalLink, contentDescription = "在教务网页核对")
            }
        },
        bottomBar = {
            val running = bulkProgress
            if (running != null) {
                BulkProgressBar(done = running.first, total = running.second)
            } else if (pending.isNotEmpty()) {
                BulkBar(pendingCount = pending.size, onClick = { bulkConfirm = true })
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().appleEdgeOuterPadding(apple, padding)) {
            when (val s = state) {
                is EvalState.Loading -> CenterHint(
                    "正在获取评教任务…",
                    Modifier.appleEdgeInnerPadding(apple, padding),
                )
                is EvalState.Empty -> CenterHint(
                    "本学期还没有评教任务。评教发布后会出现在这里。",
                    Modifier.appleEdgeInnerPadding(apple, padding),
                )
                is EvalState.Error -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .appleEdgeInnerPadding(apple, padding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { generation++ }) { Text("重试") }
                }
                is EvalState.Ready -> EvalBody(
                    courses = s.courses,
                    filter = filter,
                    onFilterChange = { filter = it },
                    // 批量提交在跑时不开单门弹层：两路写请求并发下去，用户看到的是
                    // 哪一门先回来就哪一门成功，分数对不上也没提示。
                    // 已评卡片不再灰死：点开是只读详情（不再走提交表单，服务端会拒重复提交）。
                    onPick = {
                        if (bulkProgress == null) {
                            if (it.submitted) detailCourse = it else formCourse = it
                        }
                    },
                    refreshing = refreshing,
                    onRefresh = { generation++ },
                    listState = listState,
                    padding = padding,
                )
            }
        }
    }

    formCourse?.let { course ->
        EvalFormSheet(
            course = course,
            repo = repo,
            onDismiss = { formCourse = null },
            onSubmitted = {
                formCourse = null
                generation++
            },
        )
    }

    detailCourse?.let { course ->
        EvalDetailSheet(course = course, repo = repo, onDismiss = { detailCourse = null })
    }

    if (bulkConfirm) {
        AlertDialog(
            onDismissRequest = { bulkConfirm = false },
            title = { Text("全部评最高分？") },
            text = {
                Text(
                    "将对剩余 ${pending.size} 门课逐门提交「A+ (98分)」，备注留空。" +
                        "提交后不能在本应用内修改，需要改请到网页核对里操作。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    bulkConfirm = false
                    bulkProgress = 0 to pending.size
                    scope.launch {
                        val failed = ArrayList<String>()
                        pending.forEachIndexed { i, course ->
                            bulkProgress = i to pending.size
                            // **每门课各取自己的表单**：zbid / mlid 随课而变，拿第一门的那份
                            // 套到所有课上，服务端不会报错，只会把答案记到别的指标上——
                            // 界面上一切正常，分数是错的。
                            val f = (repo.form(course) as? EvalResult.Ok)?.value
                            val level = f?.levels?.firstOrNull()
                            if (f == null || level == null) {
                                failed += course.courseName
                            } else if (repo.submit(EvalSubmission(course, f, level, "")) !is EvalResult.Ok) {
                                failed += course.courseName
                            }
                        }
                        bulkProgress = null
                        bulkFailed = failed
                        generation++
                    }
                }) { Text("全部提交") }
            },
            dismissButton = { TextButton(onClick = { bulkConfirm = false }) { Text("取消") } },
        )
    }

    if (bulkFailed.isNotEmpty()) {
        val failed = bulkFailed
        AlertDialog(
            onDismissRequest = { bulkFailed = emptyList() },
            title = { Text("有 ${failed.size} 门没评上") },
            text = {
                Text(
                    buildString {
                        append("评上的不会重复提交。下面这些可以逐门再点一次：\n\n")
                        append(failed.take(5).joinToString("、"))
                        if (failed.size > 5) append(" 等 ${failed.size} 门")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { bulkFailed = emptyList() }) { Text("知道了") }
            },
        )
    }
}

/** 进度 + 筛选 + 紧凑列表。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EvalBody(
    courses: List<EvalCourse>,
    filter: EvalFilter,
    onFilterChange: (EvalFilter) -> Unit,
    onPick: (EvalCourse) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    listState: LazyListState,
    padding: PaddingValues,
) {
    val apple = LocalAppleStyle.current
    val done = courses.count { it.submitted }
    val pending = courses.size - done
    val shown = when (filter) {
        EvalFilter.All -> courses
        EvalFilter.Pending -> courses.filter { !it.submitted }
        EvalFilter.Done -> courses.filter { it.submitted }
    }
    // 下拉刷新只包列表（2026-12-14）：包住整页时连 Loading/Error 都在手势区里，
    // 首屏还没数据就会转圈；只包 LazyColumn 时点击与下拉互不干扰（真机已验）。
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        indicator = {
            AppleRefreshIndicator(
                state = pullState,
                isRefreshing = refreshing,
                topInset = if (apple) padding.calculateTopPadding() else 0.dp,
            )
        },
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp + if (apple) padding.calculateTopPadding() else 0.dp,
                bottom = 12.dp + if (apple) padding.calculateBottomPadding() else 0.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { ProgressCard(done = done, total = courses.size) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filter == EvalFilter.All,
                        onClick = { onFilterChange(EvalFilter.All) },
                        label = { Text("全部 ${courses.size}") },
                    )
                    FilterChip(
                        selected = filter == EvalFilter.Pending,
                        onClick = { onFilterChange(EvalFilter.Pending) },
                        label = { Text("待评 $pending") },
                    )
                    FilterChip(
                        selected = filter == EvalFilter.Done,
                        onClick = { onFilterChange(EvalFilter.Done) },
                        label = { Text("已完成 $done") },
                    )
                }
            }
            if (shown.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (filter == EvalFilter.Pending) "都评完了" else "这一栏还没有课程",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                }
            }
            items(shown, key = { it.xspjid }) { course ->
                EvalRow(course = course, onPick = onPick)
            }
        }
    }
}

/** 进度卡：一条进度条 + 一句人话。 */
@Composable
private fun ProgressCard(done: Int, total: Int) {
    val ratio = if (total == 0) 0f else done.toFloat() / total
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$done / $total",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (done == total) "全部评完" else "还有 ${total - done} 门待评",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * 一门课一行：课程名 + 教师 · 结课 / 右侧状态。
 *
 * 已评行（2026-12-28 起）显示评教得分（列表接口 `zpf`），且可点击打开只读详情；
 * 之前已完成行是灰化不可点的（怕误触重复提交），现在点开的是 [EvalDetailSheet]。
 */
@Composable
private fun EvalRow(course: EvalCourse, onPick: (EvalCourse) -> Unit) {
    val scoreText = if (course.submitted) EvalDisplay.score(course.score) else null
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        // 已评卡片点开只读详情，不再进提交表单（2026-12-14 实测：服务端对重复提交
        // 直接回 HTTP 400，评错了只能走教务渠道）。
        onClick = { onPick(course) },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    course.courseName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (course.submitted) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${course.teacherName} · 结课 ${course.endDate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            if (course.submitted) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (scoreText != null) "$scoreText 分" else "已完成",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (scoreText != null) FontWeight.SemiBold else null,
                        color = MaterialTheme.colorScheme.onSurface.copy(
                            alpha = if (scoreText != null) 0.7f else 0.4f,
                        ),
                    )
                    if (scoreText != null) {
                        Text(
                            "已完成",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        )
                    }
                }
            } else {
                Text(
                    "去评教",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * 已评课程详情（只读，2026-12-28）。
 *
 * 卡片上只放得分；点开补齐其余信息：评价等级（`dfdj`）、指标题干（`zbmc`）、
 * 评教时间 / 用时（列表行自带）与学生备注（`result`）。详情走与评价表单同一个
 * 只读接口 `queryEvalTargetTreeForEval`（平台「查看」也是它），不触发任何写操作。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EvalDetailSheet(
    course: EvalCourse,
    repo: EvalRepository,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var form by remember { mutableStateOf<EvalForm?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(course.xspjid) {
        when (val r = repo.form(course)) {
            is EvalResult.Ok -> form = r.value
            is EvalResult.NeedLogin -> loadError = r.message
            is EvalResult.Failed -> loadError = r.message
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                course.courseName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${course.teacherName} · 结课 ${course.endDate}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )

            Spacer(Modifier.height(14.dp))
            val scoreText = EvalDisplay.score(course.score)
            val fullText = EvalDisplay.score(course.fullScore)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    scoreText ?: "—",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (fullText != null) "/ $fullText 分" else "分",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Text(
                "评教得分",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )

            Spacer(Modifier.height(10.dp))
            val f = form
            when {
                f != null -> {
                    f.selectedLevel?.let { LabelValueRow("评价等级", it) }
                    f.question.takeIf { it.isNotBlank() }?.let { LabelValueRow("评价指标", it) }
                    f.remark?.takeIf { it.isNotBlank() }?.let { LabelValueRow("我的备注", it) }
                }
                loadError != null -> LabelValueRow("评价等级", "读取失败")
                else -> LabelValueRow("评价等级", "读取中…")
            }
            EvalDisplay.time(course.evalTime)?.let { LabelValueRow("评教时间", it) }
            EvalDisplay.duration(course.durationSeconds)?.let { LabelValueRow("用时", it) }
            course.categoryName.takeIf { it.isNotBlank() }?.let { LabelValueRow("课程性质", it) }
            course.taskName.takeIf { it.isNotBlank() }?.let { LabelValueRow("评教任务", it) }
            course.lowScoreReason.takeIf { it.isNotBlank() }?.let { LabelValueRow("低分原因", it) }
            f?.note?.takeIf { it.isNotBlank() }?.let { LabelValueRow("说明", it) }
            loadError?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** 底部批量条：一句话说清会发生什么，按钮进二次确认。 */
@Composable
private fun BulkBar(pendingCount: Int, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Text("剩余 $pendingCount 门全部评 A+")
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "逐门提交最高分，点一下会先让你确认",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 批量提交进度条。
 *
 * 必须给进度：22 门课串行提交要几十秒，没有反馈时用户会以为卡死、反复点按钮，
 * 而每点一次都是一轮真实的写请求。
 */
@Composable
private fun BulkProgressBar(done: Int, total: Int) {
    val ratio = if (total == 0) 0f else done.toFloat() / total
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            "正在提交 $done / $total",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        Text(
            "提交中请不要离开这一页",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
    }
}

@Composable
private fun CenterHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        )
    }
}

/**
 * 打分弹层（2026-12-14 重做）：全宽底部弹层 + 三列大格子 + 当前选择大字。
 *
 * 换掉原来的 `AlertDialog`：那个宽度被系统压在 ~280dp，九个等级竖排要滚，
 * 备注框被挤出可视区，选中项也没有反馈。现在一屏放得下题干、九个格子、备注和提交。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EvalFormSheet(
    course: EvalCourse,
    repo: EvalRepository,
    onDismiss: () -> Unit,
    onSubmitted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var form by remember { mutableStateOf<EvalForm?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<EvalLevel?>(null) }
    var remark by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    /** 低于最高档时待确认的等级；非空即弹二次确认。 */
    var confirmLow by remember { mutableStateOf<EvalLevel?>(null) }

    /**
     * 真正发提交。**低于最高档的路径必须先过 [confirmLow]**——教务不接受覆盖提交
     * （重复提交回 HTTP 400），评低了改不回来，只能走教务渠道撤销。
     */
    fun submit(level: EvalLevel) {
        val f = form ?: return
        submitting = true
        submitError = null
        scope.launch {
            when (val r = repo.submit(EvalSubmission(course, f, level, remark.trim()))) {
                is EvalResult.Ok -> onSubmitted()
                is EvalResult.NeedLogin -> {
                    submitting = false
                    submitError = r.message
                }
                is EvalResult.Failed -> {
                    submitting = false
                    submitError = r.message
                }
            }
        }
    }

    LaunchedEffect(course.xspjid) {
        when (val r = repo.form(course)) {
            is EvalResult.Ok -> {
                form = r.value
                selected = r.value.levels.firstOrNull()
            }
            is EvalResult.NeedLogin -> loadError = r.message
            is EvalResult.Failed -> loadError = r.message
        }
    }

    ModalBottomSheet(onDismissRequest = { if (!submitting) onDismiss() }, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                course.courseName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${course.teacherName} · 结课 ${course.endDate}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )

            val f = form
            when {
                loadError != null -> {
                    Spacer(Modifier.height(20.dp))
                    Text(loadError!!, style = MaterialTheme.typography.bodyMedium)
                }
                f == null -> {
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在读取评价指标…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                else -> {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        f.question,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(12.dp))

                    // 当前选择：大字，一眼看出会给多少分
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            selected?.label?.substringBefore('(')?.trim() ?: "—",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            selected?.let { "${it.score} 分" } ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    // 三列大格子：一屏放得下九个等级
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        f.levels.chunked(3).forEach { rowLevels ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowLevels.forEach { level ->
                                    LevelCell(
                                        level = level,
                                        selected = selected?.label == level.label,
                                        onClick = { selected = level },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - rowLevels.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = remark,
                        onValueChange = { remark = it },
                        label = { Text("备注（可不填）") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    submitError?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Button(
                        enabled = selected != null && !submitting,
                        onClick = {
                            val level = selected ?: return@Button
                            // 评低了不可逆：先确认再交（2026-12-14 教训，见 AGENTS.md 铁律）。
                            // 取 max 而不是 first：默认选中依赖「降序」这个约定，护栏不该跟着它走。
                            val top = f.levels.maxOfOrNull { it.score } ?: level.score
                            if (level.score < top) confirmLow = level else submit(level)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (submitting) "提交中…" else "提交评教")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "默认最高分；评低了会先让你确认，提交后改不回来",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    // 低于最高档的二次确认（2026-12-14）。存在的唯一理由：教务不接受覆盖提交，
    // 评低了改不回来——用户点错一次就再没有第二次机会。
    confirmLow?.let { level ->
        AlertDialog(
            onDismissRequest = { confirmLow = null },
            title = { Text("评成 ${level.label}？") },
            text = {
                Text("确认要提交？提交后不可修改", style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLow = null
                    submit(level)
                }) { Text("仍然提交") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLow = null }) { Text("返回修改") }
            },
        )
    }
}

/**
 * 一个等级格子：选中时主色底 + 主色文字，未选中是描边。
 *
 * 用 `Surface` 而不是 `AppCard`——后者带卡片底色与描边动画，九宫格铺开会显得很重。
 */
@Composable
private fun LevelCell(
    level: EvalLevel,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (selected) null else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                level.label.substringBefore('(').trim(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                "${level.score} 分",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                },
            )
        }
    }
}

/** 页面状态。 */
private sealed interface EvalState {
    data object Loading : EvalState
    data object Empty : EvalState
    data class Error(val message: String) : EvalState
    data class Ready(val courses: List<EvalCourse>) : EvalState
}

/** 列表筛选。 */
private enum class EvalFilter { All, Pending, Done }
