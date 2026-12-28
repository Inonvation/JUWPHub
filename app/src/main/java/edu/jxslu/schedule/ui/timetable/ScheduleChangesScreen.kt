package edu.jxslu.schedule.ui.timetable

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.repo.AiApplyRecord
import edu.jxslu.schedule.data.repo.ScheduleSync
import edu.jxslu.schedule.domain.InboxKind
import edu.jxslu.schedule.domain.ScheduleAlertDefaults
import edu.jxslu.schedule.domain.ScheduleChangeRow
import edu.jxslu.schedule.domain.ScheduleDiff
import edu.jxslu.schedule.domain.scheduleApplySummary
import edu.jxslu.schedule.ui.common.AppButton as Button
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.AppTopBar
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.PageDefaults
import edu.jxslu.schedule.ui.common.ScheduleChangeGroupCard
import edu.jxslu.schedule.ui.common.SettingIconTone
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.WheelValueDialog
import edu.jxslu.schedule.ui.common.appleEdgeInnerPadding
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberRefreshHold
import edu.jxslu.schedule.ui.common.rememberResumeTick
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.reminder.ScoreAlertReminder
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import edu.jxslu.schedule.ui.theme.semanticColors
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.CalendarOff
import me.rerere.hugeicons.stroke.CalendarSync
import me.rerere.hugeicons.stroke.CheckmarkCircle02
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.History
import me.rerere.hugeicons.stroke.TimeSetting01

/**
 * 变动检测页（DESIGN §4.17，2026-10-04 重立；2026-12-11 改为自动合并）：
 * 教务课表与基线比对出的差异**已由 `ScheduleSync.check` 直接并进课表**，这里只处理
 * 自动并不了的那部分——与本机修改冲突（`ScheduleDiff.isConflicted`）的组，按组勾选
 * 合并或忽略。开关、检查间隔与「调课记录」入口也收在本页。
 *
 * 数据源是检查链落的「待处置缓存」（`SchedulePendingChanges`）：进页不重新抓教务，
 * 看到的就是本轮没并进去的差异；下拉刷新（空态也可点「立即检查一次」）才 force
 * 再查一次（结果更新缓存）。顶栏只留「调课记录」入口。
 *
 * 2026-12-24 界面改版（适配苹果风）：
 * - 开关与间隔合并成一个 `SettingsSection` 分组卡（iOS 式为灰底小标题 + 22dp 白卡 +
 *   行间 0.5dp 细线，默认主题仍是原来的卡片样式）；
 * - 空态改为状态卡：图标圆底 + 标题 + 说明 + 上次核对时间 + 主操作按钮，三态由
 *   `scheduleChangesStatus` 判定（关闭 / 没核对过 / 无待处理）；
 * - 苹果风顶栏的「调课记录」由纯图标改为文字动作（iOS 导航栏右栏按钮），默认主题保留图标；
 * - 下拉指示器在苹果风用系统蓝 + 卡片底，默认主题不变。
 *
 * 状态机：
 * - 合并所选：`ScheduleRepository.applyScheduleChanges` 事务内逐条应用（用户改过的
 *   条目指纹对不上就跳过，不硬套）→ 基线推进为应用后的实际课表 → 本次完整差异记
 *   「已阅」→ 清缓存。
 * - 忽略：写已阅指纹 → 清缓存。基线不动，同一次差异不再重复提醒；教务再出新差异
 *   指纹才会变。
 *
 * 每次**真正落库**的合并向 `AiApplyHistoryStore` 记一条留痕（2026-11-03）：顶栏「调课记录」
 * 进「调课记录」页，与 AI 调课的应用记录同列、按来源标注，点开能看本次的变动卡片
 * （2026-12-11）。这类记录**不可撤销**——合并推进了检测基线，只反向撤课表而不退基线
 * 会让 App 以为已与教务一致、差异从此不再提醒（取舍见 store 类注释）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleChangesScreen(
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { Graph.displayPrefs(context) }
    val repo = remember { Graph.repository(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    val apple = LocalAppleStyle.current
    val scrollState = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(scrollState)

    // null = 缓存首帧未到；非 null = 待处置差异（可能为空的 changes 无意义，缓存只在
    // 有差异时写入，读到空 changes 视同没有待处置）
    val pending by prefs.schedulePendingChanges.collectAsStateWithLifecycle(initialValue = null)

    // 差异归属校验（2026-11-19 改）：检测目标已从「当前课表」改成 term 最大的那张，
    // 缓存里的差异可能属于一张眼下不是当前课表的表——合并目标必须跟着缓存走，
    // 不能用「当前课表」近似。唯一挡的是「那张表已被用户删除」。
    val timetables by repo.timetables.collectAsStateWithLifecycle(initialValue = emptyList())
    val currentTimetableId by repo.currentTimetableId.collectAsStateWithLifecycle(initialValue = 0L)
    val alertOn by prefs.scheduleAlertEnabled.collectAsStateWithLifecycle(initialValue = true)
    val targetTimetableId = pending?.timetableId ?: currentTimetableId
    val targetExists = pending == null || timetables.any { it.id == targetTimetableId }
    val targetCoursesFlow = remember(targetTimetableId) { repo.observeCoursesFor(targetTimetableId) }
    val targetCourses by targetCoursesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    // 调课检查间隔独立设置（默认 24h：每次核对抓两张整页，低频起步）
    val scheduleIntervalHours by prefs.scheduleAlertIntervalHours
        .collectAsStateWithLifecycle(initialValue = ScheduleAlertDefaults.INTERVAL_DEFAULT)
    var showIntervalPicker by remember { mutableStateOf(false) }
    // 上次成功核对时刻（0 = 从没成功过）：进页 / 回前台 / 本页检查完成后重读。
    // 后台周期检查不通知本页，回到前台时由 resumeTick 补一次，不为了它新开常驻订阅。
    var lastCheckMillis by remember { mutableStateOf(0L) }
    val resumeTick = rememberResumeTick()
    LaunchedEffect(resumeTick) { lastCheckMillis = prefs.scheduleCheckMillis() }

    val changes = remember(pending) { pending?.toChanges().orEmpty() }
    val conflicts = remember(changes, targetCourses) {
        changes.map { ScheduleDiff.isConflicted(it, targetCourses) }
    }
    // 展示按「一次调课」分组：单周调课在教务课表里是两行（原行减一周 + 新行只含目标周），
    // 逐条展示会把一次调课报成两条。勾选仍落到组内每个条目，写库路径不变。
    val groups = remember(changes) { ScheduleDiff.group(changes) }
    val groupConflicts = remember(groups, conflicts) {
        groups.map { group -> group.indexes.any { conflicts[it] } }
    }
    val groupConflictTexts = remember(groups, conflicts) {
        groups.map { group ->
            // 调课组里只有新增占冲突（重复）时不能说「覆盖你的修改」
            val overwrite = group.indexes.any {
                changes[it].kind != ScheduleDiff.ChangeKind.ADDED && conflicts[it]
            }
            if (overwrite) "与你修改过的课冲突，采纳会覆盖你的修改"
            else "与你课表里已有的同一节课重复，合并时会跳过"
        }
    }
    // 默认勾选 = 全部非冲突的组；用户手动改动后以手动为准（pending 变了重置）
    var selected by remember(pending) { mutableStateOf<Set<Int>?>(null) }
    val effectiveSelection: Set<Int> = selected
        ?: groups.filterIndexed { index, _ -> !groupConflicts[index] }
            .flatMap { it.indexes }
            .toSet()
    val selectedGroups = groups.count { group -> group.indexes.all { it in effectiveSelection } }
    // 缓存只在有差异时写入；读到空 changes（防御）视同没有待处置
    val hasChanges = pending != null && changes.isNotEmpty()
    val status = scheduleChangesStatus(alertOn, lastCheckMillis)

    fun toggleGroup(group: ScheduleDiff.ChangeGroup, checked: Boolean) {
        selected = effectiveSelection.toMutableSet().apply {
            group.indexes.forEach { index -> if (checked) add(index) else remove(index) }
        }
    }

    var busy by remember { mutableStateOf(false) }
    var confirmingIgnore by remember { mutableStateOf(false) }
    // 下拉刷新驻留闸：只认用户下拉，busy 只续命，避免快失败抽搐
    val refreshHold = rememberRefreshHold(busy = busy)

    fun runCheck() {
        if (busy) return
        busy = true
        scope.launch {
            val result = runCatching { Graph.scheduleSync(context).check(force = true) }
            // 成功才会推进检查时刻（失败不落，口径在 ScheduleSync.check）；这里照实重读
            lastCheckMillis = prefs.scheduleCheckMillis()
            busy = false
            val message = when (val r = result.getOrNull()) {
                is ScheduleSync.CheckResult.Ok -> when {
                    r.changes.isNotEmpty() -> "已自动合并 ${ScheduleDiff.group(r.changes).size} 处课表变动" +
                        if (r.leftover > 0) "，另有 ${r.leftover} 处待确认" else ""
                    r.leftover > 0 -> "${r.leftover} 处变动与你改过的课冲突，待确认"
                    else -> "已检查：暂无新的课程变动"
                }
                is ScheduleSync.CheckResult.Failed -> r.reason
                // 本页永远是 force 检查（不吃开关 / 间隔闸门）：Skipped 只可能是
                // 没有「term 最大的课表」或它没有合法学期，提示要指向真正的下一步
                else -> "还没有可检查的课表，请先从教务导入带学期的课表"
            }
            snackbar.showNotice(message)
        }
    }

    fun mergeSelected() {
        if (busy || pending == null || !targetExists) return
        val snapshot = pending ?: return
        busy = true
        scope.launch {
            val accepted = effectiveSelection
            val report = runCatching {
                repo.applyScheduleChanges(changes, accepted, targetTimetableId)
            }.getOrNull()
            if (report == null) {
                busy = false
                snackbar.showNotice("合并失败，请稍后重试")
                return@launch
            }
            // 基线已在 apply 内推进；这里把「本次展示过的完整差异」记为已阅并清缓存——
            // 没勾的条目客观上仍未与教务对齐，下次检查会以剩余差异的形态重新报出
            prefs.setScheduleIgnoredFingerprint(snapshot.fingerprint)
            prefs.setSchedulePendingChanges(null)
            // 收件箱（DESIGN §4.38）：本轮差异已处置，那条「课程安排有变动」标已读
            Graph.inboxRepository(context).markKindRead(InboxKind.SCHEDULE_CHANGE)
            busy = false
            haptics.success()
            // 回执按「组」统计：一次调课落库是两行，但对用户仍是 1 处变动
            val acceptedGroups = groups.count { group -> group.indexes.all { it in accepted } }
            val appliedGroups = groups.count { group ->
                group.indexes.all { it in accepted && it in report.appliedIndexes }
            }
            val skippedGroups = acceptedGroups - appliedGroups
            // 留痕（DESIGN §4.17 / §4.39）：真正落库才记一条，零落库的一轮不留痕
            // （与 AI 调课「零落库不算应用」同口径）。不存反向存档行——这条链不可撤销，
            // 理由见 AiApplyHistoryStore 类注释；但存差异明细（2026-12-11），
            // 「调课记录」点开能看这次并了什么
            if (report.applied > 0) {
                // 留痕的「处」= **有落库的组**，不是「整组全部生效」：一组里一行被指纹挡掉
                // （用户只改过两行里的一行）时，这处变动客观上已经改了一半，记成 0 处是假账；
                // 回执文案仍按「整组生效」报，两处口径的差别就是下面这句 skipped 的含义
                val touchedGroups = groups.count { group ->
                    group.indexes.any { it in accepted && it in report.appliedIndexes }
                }
                Graph.aiApplyHistoryStore(context).append(
                    AiApplyRecord(
                        id = System.currentTimeMillis(),
                        source = AiApplyRecord.SOURCE_DETECT,
                        appliedCourses = report.applied,
                        appliedGroups = touchedGroups,
                        skipped = skippedGroups,
                        timetableId = snapshot.timetableId,
                        summary = scheduleApplySummary(report.entries, 0),
                        // 引擎字段只属于智能调课（文字识别 / AI）；教务合并写空串 = 不适用
                        engine = "",
                        changes = changes.filterIndexed { index, _ ->
                            index in accepted && index in report.appliedIndexes
                        }.map { ScheduleChangeRow.of(it) },
                    ),
                )
            }
            val detail = if (skippedGroups > 0) {
                "，$skippedGroups 处未完整应用（与你的修改冲突或已有同一节课）"
            } else {
                ""
            }
            snackbar.showNotice("已合并 $appliedGroups 处变动$detail")
        }
    }

    fun ignoreAll() {
        val snapshot = pending ?: return
        scope.launch {
            prefs.setScheduleIgnoredFingerprint(snapshot.fingerprint)
            prefs.setSchedulePendingChanges(null)
            Graph.inboxRepository(context).markKindRead(InboxKind.SCHEDULE_CHANGE)
            confirmingIgnore = false
            snackbar.showNotice("已忽略本轮差异；教务再变化时会重新提醒")
        }
    }

    AppleEdgePage(
        title = "变动检测",
        onBack = onBack,
        progress = { glassEdge.value },
        titleStyle = MaterialTheme.typography.titleMedium,
        actions = {
            // 苹果风导航栏右侧是文字按钮（tint 蓝），与空态文案里的「调课记录」对得上；
            // 默认主题保持时钟图标不动
            if (apple) {
                TextButton(
                    onClick = onOpenHistory,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                ) { Text("调课记录") }
            } else {
                IconButton(onClick = onOpenHistory) {
                    AppIcon(HugeIcons.History, contentDescription = "调课记录")
                }
            }
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        val pullState = rememberPullToRefreshState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding),
        ) {
            // 整页内容统一走一个可滚动容器，下拉刷新在空态、配置卡与差异列表上
            // 起点一致；底部合并 / 忽略动作区仍在滚动区外固定不动
            PullToRefreshBox(
                isRefreshing = refreshHold.isRefreshing,
                onRefresh = {
                    if (!busy) {
                        haptics.tap()
                        refreshHold.begin()
                        runCheck()
                    }
                },
                state = pullState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                indicator = {
                    if (apple) {
                        val colors = LocalAppleColors.current
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = refreshHold.isRefreshing,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = if (apple) padding.calculateTopPadding() else 0.dp),
                            containerColor = colors.raisedSurface,
                            color = colors.tint,
                        )
                    } else {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = refreshHold.isRefreshing,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = if (apple) padding.calculateTopPadding() else 0.dp),
                        )
                    }
                },
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val viewportHeightPx = constraints.maxHeight
                    // 顶卡高度随字体档位变：量出来才能让空态在剩余区域里照旧居中
                    var topCardsHeightPx by remember { mutableIntStateOf(0) }
                    val emptyMinHeight = with(LocalDensity.current) {
                        (viewportHeightPx - topCardsHeightPx).coerceAtLeast(0).toDp()
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .appleEdgeInnerPadding(apple, padding),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { topCardsHeightPx = it.height },
                        ) {
                            Spacer(Modifier.height(12.dp))
                            // 开关与间隔**空态也常显**：第一次进页要配置的就是这两行，
                            // 收在有差异的分支里等于永远配不上。走公共设置分组卡：
                            // 苹果风自动是 inset grouped（灰底小标题 + 白卡 + 行间细线），
                            // 默认主题仍是原来的卡片样式
                            SettingsSection(
                                title = "检测设置",
                                // 分组卡本身不带外边距（依赖页面容器给）；本页滚动容器
                                // 还要包住空态与差异列表，不能整列收边距，只给这张卡收
                                modifier = Modifier.padding(horizontal = PageDefaults.Horizontal),
                            ) {
                                SettingSwitchRow(
                                    title = "课表变动检测",
                                    subtitle = "按下方间隔自动比对，差异并入课表",
                                    checked = alertOn,
                                    onCheckedChange = { value ->
                                        scope.launch {
                                            prefs.setScheduleAlertEnabled(value)
                                            // 两个方向都重排周期任务：开 → 本开关立即生效（清检查时刻后当场评估
                                            // 一次）。注意周期任务**不再因全关而撤销**（2026-11-19：新学期探测恒开，
                                            // 任务常驻），所以这里只是让开关尽快生效，不涉及撤销。
                                            if (value) {
                                                prefs.setScheduleCheckMillis(0)
                                                lastCheckMillis = 0L
                                            }
                                            ScoreAlertReminder.ensurePeriodicWork(context)
                                            if (value) ScoreAlertReminder.enqueueCheck(context)
                                        }
                                    },
                                    icon = HugeIcons.CalendarSync,
                                    iconTone = SettingIconTone.Blue,
                                    enabled = !busy,
                                )
                                SettingItem(
                                    title = "自动检查间隔",
                                    subtitle = "下学期课表单独提醒，不占此间隔",
                                    value = ScheduleAlertDefaults.intervalLabel(scheduleIntervalHours),
                                    enabled = !busy,
                                    onClick = { showIntervalPicker = true },
                                    icon = HugeIcons.TimeSetting01,
                                    iconTone = SettingIconTone.Blue,
                                )
                            }
                        }
                        if (!hasChanges) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = emptyMinHeight)
                                    .padding(horizontal = PageDefaults.Horizontal, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                ChangesStatusCard(
                                    status = status,
                                    busy = busy,
                                    lastCheckMillis = lastCheckMillis,
                                    onCheck = ::runCheck,
                                )
                            }
                        } else {
                            Text(
                                buildString {
                                    append("教务课表与你的课表存在 ${groups.size} 处差异")
                                    groupConflicts.count { it }.takeIf { it > 0 }?.let {
                                        append("，其中 ${it} 处与你修改过的课相关")
                                    }
                                    append("。勾选要合并进课表的变动：")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageDefaults.Horizontal, vertical = 10.dp),
                            )
                            if (!targetExists) {
                                Text(
                                    "这批差异所属的课表已被删除，无法合并。请下拉刷新后重试。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = PageDefaults.Horizontal),
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(animationSpec = Motion.state())
                                    .padding(horizontal = PageDefaults.Horizontal),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                groups.forEachIndexed { index, group ->
                                    val checked = group.indexes.all { it in effectiveSelection }
                                    ScheduleChangeGroupCard(
                                        group = group,
                                        conflicted = groupConflicts[index],
                                        conflictText = groupConflictTexts[index],
                                        checked = checked,
                                        onCheckedChange = { value -> toggleGroup(group, value) },
                                        // 整卡可点切换勾选（与勾选框同一状态，勾选框自身不冒泡）
                                        onRowToggle = { toggleGroup(group, !checked) },
                                    )
                                }
                                Spacer(Modifier.padding(bottom = 8.dp))
                            }
                        }
                    }
                }
            }
            if (hasChanges) {
                if (apple) {
                    // iOS 式固定底栏上缘细线，把滚动内容与常驻动作区分开
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = PageDefaults.Horizontal),
                        thickness = 0.5.dp,
                        color = LocalAppleColors.current.separator,
                    )
                }
                // 固定动作区：heightIn 防大字体档位下按钮被裁字（选课页同款纪律）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageDefaults.Horizontal, vertical = 12.dp)
                        .padding(bottom = if (apple) padding.calculateBottomPadding() else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = ::mergeSelected,
                        enabled = !busy && targetExists && effectiveSelection.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                    ) {
                        Text("合并所选（$selectedGroups）", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(
                        onClick = { confirmingIgnore = true },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("忽略全部")
                    }
                }
            }
        }
    }

    if (showIntervalPicker) {
        WheelValueDialog(
            title = "自动检查间隔",
            values = ScheduleAlertDefaults.INTERVAL_CHOICES.map { ScheduleAlertDefaults.intervalLabel(it) },
            initialIndex = ScheduleAlertDefaults.intervalChoiceIndex(scheduleIntervalHours),
            onConfirm = { index ->
                showIntervalPicker = false
                scope.launch {
                    prefs.setScheduleAlertIntervalHours(ScheduleAlertDefaults.INTERVAL_CHOICES[index])
                    // 清检查时刻 + 周期任务重排（取四链最小档）+ 即时核对，收口在一个入口
                    ScoreAlertReminder.onSettingsChanged(context)
                }
            },
            onDismiss = { showIntervalPicker = false },
        )
    }

    if (confirmingIgnore) {
        // 纯文案两键 → 公共件。忽略后本轮不再提醒，差异本身还在，但这条动作不可撤回，
        // 故 danger = true（确认键用错误色，和「取消」区分开）。
        AppConfirmDialog(
            title = "忽略这些差异？",
            message = "忽略后本轮不再提醒；基线保持不变，教务课表与你课表的差异仍然存在，" +
                "教务再出新变化时会连同这些一起重新提醒。",
            confirmLabel = "忽略",
            onConfirm = ::ignoreAll,
            onDismiss = { confirmingIgnore = false },
            danger = true,
        )
    }
}

/**
 * 空态状态卡（2026-12-24，适配苹果风）：图标圆底 + 标题 + 说明 + 上次核对 + 主按钮。
 * 三态切换走淡入淡出（[Motion.state] / [Motion.exit]），不改变外部空态区域的居中几何。
 */
@Composable
private fun ChangesStatusCard(
    status: ChangesStatus,
    busy: Boolean,
    lastCheckMillis: Long,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val apple = LocalAppleStyle.current
    val appleColors = LocalAppleColors.current
    val secondary = if (apple) {
        appleColors.labelSecondary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    }
    val lastCheck = scheduleLastCheckLabel(lastCheckMillis)
    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
    ) {
        AnimatedContent(
            targetState = status,
            modifier = Modifier.fillMaxWidth(),
            transitionSpec = {
                fadeIn(animationSpec = Motion.state()) togetherWith fadeOut(animationSpec = Motion.exit())
            },
            label = "scheduleChangesStatus",
        ) { current ->
            val accent: Color = when (current) {
                ChangesStatus.Off -> if (apple) {
                    appleColors.gray
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                }
                ChangesStatus.NeverChecked -> if (apple) appleColors.tint else MaterialTheme.colorScheme.primary
                ChangesStatus.Clean -> MaterialTheme.semanticColors.success
            }
            val icon: ImageVector = when (current) {
                ChangesStatus.Off -> HugeIcons.CalendarOff
                ChangesStatus.NeverChecked -> HugeIcons.Clock01
                ChangesStatus.Clean -> HugeIcons.CheckmarkCircle02
            }
            val title = when (current) {
                ChangesStatus.Off -> "变动检测已关闭"
                ChangesStatus.NeverChecked -> "还没有核对过课表"
                ChangesStatus.Clean -> "当前没有待处理的课程变动"
            }
            val body = when (current) {
                ChangesStatus.Off ->
                    "打开上方开关后，每次核对都会与教务最新课表比对，差异自动并入课表；" +
                        "也可以随时下拉手动检查。"
                ChangesStatus.NeverChecked ->
                    "下拉页面或点下方按钮，立即与教务最新课表比对；差异会自动并入课表，" +
                        "改动明细记在「调课记录」里。"
                ChangesStatus.Clean ->
                    "每次核对都会与教务最新课表比对，差异自动并入课表；" +
                        "改动明细在右上角「调课记录」里。"
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(28.dp),
                        size = 28.dp,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (lastCheck != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = lastCheck,
                        style = MaterialTheme.typography.labelMedium,
                        color = secondary,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onCheck,
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (busy) "正在检查…" else "立即检查一次", maxLines = 1)
                }
            }
        }
    }
}

/**
 * 差异卡片已抽到 `ui/common`：普通差异 [edu.jxslu.schedule.ui.common.ScheduleChangeCard]
 * （2026-10-06），单周调课 [edu.jxslu.schedule.ui.common.ScheduleChangeGroupCard]（2026-10-21）。
 */
