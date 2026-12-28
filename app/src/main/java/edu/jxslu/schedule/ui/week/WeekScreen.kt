package edu.jxslu.schedule.ui.week

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.SubpageActivity
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.data.repo.ImportPreview
import edu.jxslu.schedule.data.repo.ImportResult
import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.ScheduleOverrides
import edu.jxslu.schedule.domain.TimetablePrefs
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.CourseDetailSheet
import edu.jxslu.schedule.ui.common.CourseEditSheet
import edu.jxslu.schedule.ui.common.ResumedTickerEffect
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppInfoDialog
import edu.jxslu.schedule.ui.common.GridCellStyle
import edu.jxslu.schedule.ui.common.ImportTargetDialogHost
import edu.jxslu.schedule.ui.common.importPreviewNote
import edu.jxslu.schedule.ui.common.importSuccessText
import edu.jxslu.schedule.ui.common.LoadingHint
import edu.jxslu.schedule.ui.common.LocalBottomBarClearance
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import edu.jxslu.schedule.ui.common.LocalBottomBarVisibleRequest
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.readTextFromUri
import edu.jxslu.schedule.ui.common.resolveImportTarget
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.AppPermissions
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.OneShotNoticeEffect
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.me.DisplaySettingsContent
import edu.jxslu.schedule.ui.me.MeViewModel
import edu.jxslu.schedule.ui.theme.Motion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.Import
import me.rerere.hugeicons.stroke.Refresh
import me.rerere.hugeicons.stroke.Share08
import android.util.Log
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// dayLabels / monthDayFmt 在 WeekGrid.kt（表头与顶栏共用）；fullDateFmt 仅顶栏用
private val fullDateFmt = DateTimeFormatter.ofPattern("yyyy/M/d")

// 顶栏高度保留本文件定义；时间轴栏宽 / 表头高度已用户可调（显示设置滑块），
// 默认值与滑块范围统一收敛到 TimetablePrefs companion（单一来源），几何唯一来源是
// buildGridLayout（WeekGridLayout.kt）产出的 GridLayout（railWidth / dayHeaderHeight 字段）。
// internal：导出为图片要按「课表页的网格可用高」反推板的行高，顶栏是那笔预算的一段
//（见 WeekGridLayout.shareBoardGridHeightDp）——单一来源，别在两处各写一个 56。
internal val TopBarHeight = 62.dp

/**
 * 周课表：小节 × 星期网格。
 * 默认周一至周日，可在「显示设置」里关掉周末；整页 HorizontalPager 横滑切周。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(
    onOpenJwImport: () -> Unit = {},
    onOpenTimetableManage: () -> Unit = {},
    /** 某课程的笔记·课件（课程详情弹窗入口，DESIGN §3.11） */
    onOpenCourseNotes: (Course) -> Unit = {},
    /** 某课程的作业（课程详情弹窗入口，DESIGN §3.11） */
    onOpenCourseHomework: (Course) -> Unit = {},
    /** 再点当前 tab（底栏「课表」）的回顶计数：值变化时网格滚回顶部。 */
    reselectTick: Int = 0,
    viewModel: WeekViewModel = viewModel(
        factory = WeekViewModel.Factory(Graph.repository(LocalContext.current)),
    ),
) {
    val context = LocalContext.current
    val apple = LocalAppleStyle.current
    val appleBackdrop = LocalAppleBackdrop.current
    val bottomClearance = LocalBottomBarClearance.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Course?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var detailCourse by remember { mutableStateOf<Course?>(null) }
    // 入口与弹层：周次区（顶栏日期块）→ 选周；课表名 → 切换课表；
    // 眼睛 → 页内**覆盖弹层**（DisplaySettingsContent）。
    // 根因：显示设置先前跳独立子页，课表显示被整页替换/挤压；现在面板只盖住下半屏，
    // 上方课表保持原样，样式改动在真实网格上即时生效（拾光的交互形态）。
    var pickerOpen by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    var switchOpen by remember { mutableStateOf(false) }
    var displaySheetOpen by remember { mutableStateOf(false) }
    var shareOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Course?>(null) }
    // 点「放假 / 补课」表头弹的覆盖详情（DESIGN §4.40）；(week, day)
    var overrideInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    // JSON 文件导入（弹层入口）：读文件 → preview → 目标课表选择弹窗 → importJson，
    // 结果走 Snackbar。目标选择与教务导入共用 ImportTargetDialogHost，语义两处一致。
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val repo = remember { Graph.repository(context) }
    var pendingJsonText by remember { mutableStateOf<String?>(null) }
    var jsonPreview by remember { mutableStateOf<ImportPreview.Ok?>(null) }

    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = readTextFromUri(context, uri)
            if (text.isNullOrBlank()) {
                snackbar.showNotice(
                    AppNoticeVisuals("读取文件失败", tone = NoticeTone.Error),
                )
                return@launch
            }
            when (val p = repo.previewImport(text)) {
                is ImportPreview.Error -> snackbar.showNotice(
                    AppNoticeVisuals(p.message, tone = NoticeTone.Error),
                )
                is ImportPreview.Ok -> {
                    pendingJsonText = text
                    jsonPreview = p
                }
            }
        }
    }

    suspend fun runJsonImport(text: String, merge: Boolean, targetId: Long) {
        // 写库异常必须在这里收住：`ImportResult.Failure` 只覆盖解析/校验阶段，
        // 事务抛异常（磁盘满 / SQLite 异常）会一路冒到协程作用域——进程崩，
        // 而数据其实已经整体回滚（2026-11-06 复核）。与 JwImportScreen 的成绩导入同口径。
        val r = try {
            repo.importJson(text, merge, targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            snackbar.showNotice(
                AppNoticeVisuals(
                    "写入失败：${e.message ?: "未知错误"}，未改动任何数据",
                    tone = NoticeTone.Error,
                ),
            )
            return
        }
        when (r) {
            is ImportResult.Success -> snackbar.showNotice(
                AppNoticeVisuals(
                    // 只报课程数会让用户以为「只动了课表」：备份文件还会整体替换成绩 / 教材 /
                    // 笔记 / 作业。文案与弹窗的 note 同源（ui/common/BackupImportText.kt）。
                    importSuccessText(r),
                    tone = NoticeTone.Success,
                ),
            )
            is ImportResult.Failure -> snackbar.showNotice(
                AppNoticeVisuals(r.message, tone = NoticeTone.Error),
            )
        }
    }

    // ---- 分享（DESIGN §4.12）----
    // CSV/JSON 走 SAF 另存为（与「我的 → 导出 JSON」同形态）；日历同步先运行时申请
    // READ/WRITE_CALENDAR，授予后续跑（授予回调里执行同步），拒绝则 Snackbar 提示。
    val fileDateTag = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) }
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) viewModel.exportCsv(context, uri) }
    val jsonExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) viewModel.exportJson(context, uri) }
    var pendingCalendarSync by remember { mutableStateOf(false) }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.all { it }) {
            pendingCalendarSync = true
        } else {
            // 拒绝也要有反馈：弹层已在发起申请时关闭（见 startCalendarSync），
            // 这里的提示才看得见——此前拒绝分支不关弹层，Snackbar 被分享弹层整个盖住
            scope.launch {
                snackbar.showNotice(
                    AppNoticeVisuals("未授予日历权限，无法同步", tone = NoticeTone.Warning),
                )
            }
            pendingCalendarSync = false
        }
    }

    // 权限授予后的续跑放 LaunchedEffect，避免在 launcher 回调里直接调 VM 引发重组竞态
    LaunchedEffect(pendingCalendarSync) {
        if (pendingCalendarSync) {
            pendingCalendarSync = false
            viewModel.syncToCalendar(context)
        }
    }

    fun startCalendarSync() {
        val needed = AppPermissions.missing(context, AppPermissions.calendar)
        // 先关分享弹层再进任何一条分支：弹层是独立窗口，盖在它下面的提醒一律不可见
        //（已授权分支此前就在这里关，拒绝分支漏了 → 提示被盖住）
        shareOpen = false
        if (needed.isEmpty()) {
            viewModel.syncToCalendar(context)
        } else {
            calendarPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    // VM 分享结果 → 提示卡（一次性，消费后置空）
    val shareMessage by viewModel.shareMessage.collectAsStateWithLifecycle()
    OneShotNoticeEffect(
        notice = shareMessage,
        onConsumed = viewModel::consumeShareMessage,
    ) {
        snackbar.showNotice(AppNoticeVisuals(it.text, tone = it.tone))
    }

    // 撤销型反馈（DESIGN §3.3）：删除课程等动作执行后给「撤销」，点了就回滚
    val undoableMessage by viewModel.undoableMessage.collectAsStateWithLifecycle()
    OneShotNoticeEffect(
        notice = undoableMessage,
        onConsumed = viewModel::consumeUndoableMessage,
    ) { m ->
        val result = snackbar.showNotice(m.text, actionLabel = "撤销", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) m.undo()
    }

    // 快速检测（DESIGN §4.17，2026-11-18）：理论 + 实验课表与考试安排一次核对。
    // 有调课差异时提示条挂「查看」→ 调课处置页；不自动跳页（检测是「查一下」，
    // 用户可能只是想确认没有变动）。
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    val quickCheckMessage by viewModel.quickCheckMessage.collectAsStateWithLifecycle()
    OneShotNoticeEffect(
        notice = quickCheckMessage,
        onConsumed = viewModel::consumeQuickCheckMessage,
    ) { m ->
        val result = snackbar.showNotice(
            AppNoticeVisuals(
                message = m.text,
                actionLabel = if (m.hasChanges) "查看" else null,
                tone = m.tone,
            ),
        )
        if (result == SnackbarResult.ActionPerformed) {
            SubpageActivity.start(context, SubpageScreen.SCHEDULE_CHANGES)
        }
    }

    val today = LocalDate.now()
    val todayDay = today.dayOfWeek.value
    val totalWeeks = maxOf(state.semester?.totalWeeks ?: 20, 1)
    val sectionCount = maxOf(11, state.slots.maxOfOrNull { it.number } ?: 11)
    val visibleDays = state.visibleDays
    val days = visibleDays.size
    val weeksWithCourses = remember(state.allCourses) {
        state.allCourses.flatMap { it.weeks }.toSet()
    }

    // Pager 初始页必须一次到位。
    // 根因：initialPage 只在首次创建时生效；若在 loading 期间以第 1 周创建 Pager，
    // 数据就绪后 scrollToPage 到本周，肉眼可见「先第一周、再跳本周」的闪跳。
    // 方案：VM 初始化（含初始周次解析）完成前不创建 Pager，创建时 initialPage
    // 直接取解析好的本周周次；加载期间顶栏与网格都不渲染，首帧即终态。
    val pagerState = if (!state.loading) {
        rememberPagerState(
            initialPage = (state.week - 1).coerceIn(0, (totalWeeks - 1).coerceAtLeast(0)),
        ) { totalWeeks }
    } else {
        null
    }

    // 顶栏周次必须**跟手**，不能等松手后 settledPage 才更新。
    // 根因：此前顶栏读 VM 的 `state.week`，而 VM 只被 `snapshotFlow { settledPage }` 驱动——
    // 滑动过程中 settledPage 恒为旧值，松手（含 fling 衰减小 1s）后才变，于是「第 N 周」滞后。
    // 方案：横滑进行中由 currentPage + currentPageOffsetFraction 就地推算出「离得最近的那一周」，
    // 手指划过一半就翻牌；停稳后再由 settledPage 回写 VM，两者取值一致时不会抖动。
    val displayWeek by remember(pagerState, totalWeeks) {
        derivedStateOf {
            val ps = pagerState ?: return@derivedStateOf state.week
            val nearest = ps.currentPage + if (ps.currentPageOffsetFraction > 0.5f) 1 else 0
            nearest.coerceIn(0, (totalWeeks - 1).coerceAtLeast(0)) + 1
        }
    }
    val weekScrollState = rememberScrollState()
    // 再点当前 tab：不换页，课表网格滚回顶部（iOS 习惯）。已处理计数用普通 remember 并以当前计数初始化：
    // 切走再切回来、旋转或进程重建（reselectTick 归零）都不会把旧计数当成新点击又滚一次。
    var handledReselectTick by remember { mutableStateOf(reselectTick) }
    LaunchedEffect(reselectTick) {
        if (reselectTick != handledReselectTick) {
            handledReselectTick = reselectTick
            weekScrollState.animateScrollTo(0)
        }
    }

    // VM → Pager（回到本周 / 外部改周）
    LaunchedEffect(pagerState, totalWeeks, state.week) {
        val ps = pagerState ?: return@LaunchedEffect
        val target = state.week.coerceIn(1, totalWeeks) - 1
        val pages = kotlin.math.abs(target - ps.settledPage)
        if (pages > 0) {
            // **一律逐周滑过去**，不瞬移（2026-11-06 用户口径：相隔几周也要看到「滑回来」）。
            // 时长按页距给（[weekSlideSpec]）：跨 12 周与跨 1 周不能同长——同长就是之前
            // 「远距瞬移」与「糊成一片的快进」两种坏结果。
            ps.animateScrollToPage(target, animationSpec = weekSlideSpec(pages))
        }
    }

    // Pager → VM（整页横滑切周）。用 settledPage 而非 currentPage：
    // 回写只在停稳后发生，避免手指划过中间页时把 VM 周次刷成中间值。
    LaunchedEffect(pagerState) {
        val ps = pagerState ?: return@LaunchedEffect
        snapshotFlow { ps.settledPage }
            .collectLatest { page ->
                val week = page + 1
                if (week != state.week) viewModel.setWeek(week)
            }
    }

    // 时刻线跟着时间走；RESUMED 才 tick（退后台/灭屏即停）。tick 只推 `WeekViewModel.now`，
    // **不重建 UiState**——唯一例外是跨零点：那时顺带推一次「今天」，「本周」标记与今日列换天。
    ResumedTickerEffect(intervalMillis = 30_000L) { viewModel.refreshNow() }

    // 背景图文件不在磁盘上（清过数据、恢复备份不完整、目录被系统清过）：
    // 偏好里还挂着名字的话，渲染每次都会解一遍空气。校验一次就清掉名字，降级成无背景。
    LaunchedEffect(state.bgImageName) {
        val name = state.bgImageName ?: return@LaunchedEffect
        if (!Graph.scheduleBackground(context).exists(name)) {
            Log.w("WeekScreen", "background file missing, clearing preference")
            viewModel.clearBackgroundImage()
        }
    }

    // ---- 网格字号换算（不依赖可用约束，提到 Scaffold 外）----
    // 换算口径收敛在 rememberGridTypeSpec（与「导出为图片」共用同一份，避免两处漂移）；
    // 上提到函数级是因为「表头高度」的动态下限 headerMinDp 要同时喂给两处：
    // 布局（渲染兜底防日期文字截断）与显示设置弹层（滑块 valueRange 从有效下限起步）。
    val typeSpec = rememberGridTypeSpec(state, days)
    val gridScale = typeSpec.gridScale
    val roomFontSp = typeSpec.roomFontSp
    val teacherFontSp = typeSpec.teacherFontSp
    val railFontSp = typeSpec.railFontSp
    val dateFontSp = typeSpec.dateFontSp
    val headerMinDp = typeSpec.headerMinDp

    // 「现在」由 ViewModel 的独立流（`WeekViewModel.now`）收成 `State`：**这一层只创建、不读取**。
    // 一旦在这里读 `nowState.value`，30 秒 tick 就会让整个 WeekScreen 重组，白拆一场；
    // 读取点只有 `WeekGrid.NowLine`，所以一次 tick 的代价 = 重画一条 1.5dp 的线。
    // 也不能改回 `state.now`（已从 `WeekUiState` 里移走）：那是把 tick 重新绑回整页状态。
    val nowState = produceState(initialValue = viewModel.now.value, key1 = viewModel.now) {
        viewModel.now.collect { value = it }
    }

    // 表头月份与格子样式都只在「显示设置 / 当前周」变化时才算：它们读的 `state` 会因课程、
    // 学期、偏好等任意数据变化而换新对象，而这些字段大多没动。`weekDate` 每次都要解析一遍
    // 开学日；`GridCellStyle` 是 `WeekPage` 的入参，每次 new 一个实例会让它的跳过判断失效。
    val monthLabel = remember(state.semester, displayWeek) {
        weekDate(state.semester, displayWeek, 1)?.let { "${it.monthValue}月" }
    }
    val cellStyle = remember(
        state.cellRadiusDp,
        state.cellOpacity,
        state.cellCenterH,
        state.cellCenterV,
        state.showTeacher,
        state.showCellBorder,
        roomFontSp,
        teacherFontSp,
        state.showAtSign,
    ) {
        GridCellStyle(
            cornerRadiusDp = state.cellRadiusDp,
            opacity = state.cellOpacity,
            centerHorizontal = state.cellCenterH,
            centerVertical = state.cellCenterV,
            showTeacher = state.showTeacher,
            showBorder = state.showCellBorder,
            roomFontSp = roomFontSp,
            teacherFontSp = teacherFontSp,
            showAtSign = state.showAtSign,
        )
    }

    val weekBar: @Composable () -> Unit = {
        WeekTopBar(
            week = displayWeek,
            today = today,
            timetableName = state.timetableName,
            checking = checking,
            onOpenPicker = { pickerOpen = true },
            onOpenDisplay = { displaySheetOpen = true },
            onOpenTimetables = { switchOpen = true },
            onOpenImport = { importOpen = true },
            onOpenShare = { shareOpen = true },
            onQuickCheck = { viewModel.quickCheck(context) },
        )
    }
    Box(Modifier.fillMaxSize()) {
        // 底栏玻璃的捕获源：录正文 + 课表背景。课表页顶栏仍走原 Scaffold topBar
        // （普通布局，不做 drawBackdrop，留在捕获层内不会自采样）。
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (apple) {
                        Modifier
                            .then(if (appleBackdrop != null) Modifier.layerBackdrop(appleBackdrop) else Modifier)
                            .background(MaterialTheme.colorScheme.background)
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (apple) {
                ScheduleBackgroundLayer(
                    fileName = state.bgImageName,
                    opacity = state.bgImageOpacity,
                    dim = state.bgImageDim,
                    blur = state.bgImageBlur,
                    scale = state.bgImageScale,
                    modifier = Modifier.fillMaxSize(),
                )
            }
    Scaffold(
        // 底色透明（DESIGN §4.22）：背景图由 JuwApp 铺在外层 Scaffold 之下（要盖到状态栏与底栏），
        // 本页的 Surface 若不透明就会把它整块盖住。不透明底只由外层 Scaffold 提供，不会露出窗口底。
        containerColor = Color.Transparent,
        // 底部导航栏 inset 已由外层底栏高度提供，内层不再消费（防底部双倍空白）；
        // 顶栏为自绘 56dp Row，本就不消费状态栏 inset，顶部由外层 padding 避让。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 加载中不渲染顶栏：否则会先显示默认的「第 1 周」，就绪后再跳成本周。
            // 苹果风也保持原来的 WeekTopBar，不套玻璃顶栏（2026-12-19 用户要求恢复）。
            if (!state.loading) weekBar()
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // 悬浮底栏的净空：网格按可用高度自适应，不扣掉这段最后几行会被胶囊压住。
                // 背景图不受影响——它在窗口层，照旧铺到屏幕底（§4.22）。
                // 苹果风的玻璃底栏必须透出下方内容：净空不再裁掉视口（那会把课程块直接挡在
                // 底栏上方），而是只从网格几何里扣掉；滚动容器仍铺到屏幕底，底部用 Spacer 留白。
                .then(
                    if (apple) {
                        Modifier
                    } else {
                        Modifier.padding(bottom = bottomClearance)
                    },
                ),
        ) {
            // 网格仍按「底栏上方可用高度」排版；苹果风只是不裁掉底栏后方的绘制区域。
            val gridMaxHeight = if (apple) {
                (maxHeight - bottomClearance).coerceAtLeast(0.dp)
            } else {
                maxHeight
            }
            // 网格几何只在「可用区 / 列数 / 用户尺寸档」变化时重算：`buildGridLayout` 每次要
            // 分配两个 11 元素的 ArrayList，而这一层会因任意 `state` 变化（改课、切课表、
            // 翻周、窗口尺寸）重组，几何多半没变。入参全是稳定值（Dp / Int / Float）。
            val layout = remember(
                gridMaxHeight,
                maxWidth,
                sectionCount,
                days,
                state.rowHeightScale,
                state.railWidthDp,
                state.dayHeaderHeightDp,
                headerMinDp,
            ) {
                buildGridLayout(
                    maxHeight = gridMaxHeight,
                    maxWidth = maxWidth,
                    sectionCount = sectionCount,
                    dayCount = days,
                    rowHeightScale = state.rowHeightScale,
                    railWidth = state.railWidthDp.dp,
                    // 表头高度用户值与「装得下两行日期文字」的下限取大：用户把表头拖小、
                    // 日期字号拉大时兜底防截断。只抬高渲染值，不改写存储值（滑块位置不动）。
                    // 下限同时是显示设置弹层里滑块的动态起点（见 headerMinDp），两端一致
                    dayHeaderHeight = maxOf(state.dayHeaderHeightDp.dp, headerMinDp.dp),
                )
            }
            val fitsOneScreen = layout.gridHeight + layout.dayHeaderHeight <= gridMaxHeight

            val body: @Composable () -> Unit = {
                val ps = pagerState
                if (ps == null) {
                    // 初始化未完成：网格不渲染，避免 Pager 以第 1 周先出一帧（根因见 pagerState 注释）。
                    // 但也不能纯白屏——给水滴呼吸加载态（此前先是空白，后改裸 spinner）
                    LoadingHint("正在准备课表", modifier = Modifier.fillMaxSize())
                } else {
                    Row(Modifier.fillMaxSize()) {
                        TimeRail(
                            layout = layout,
                            slots = state.slots,
                            monthLabel = monthLabel,
                            railFontSp = railFontSp,
                            dateFontSp = dateFontSp,
                        )
                        HorizontalPager(
                            state = ps,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalAlignment = Alignment.Top,
                        ) { pageIndex ->
                        val week = pageIndex + 1
                        WeekPage(
                            week = week,
                            layout = layout,
                            visibleDays = visibleDays,
                            allCourses = state.allCourses,
                            slots = state.slots,
                            semester = state.semester,
                            overrides = state.overrides,
                            isTodayWeek = week == state.todayWeek,
                            todayDay = todayDay,
                            now = nowState,
                            showNonCurrentWeek = state.showNonCurrentWeek,
                            cellStyle = cellStyle,
                            showNowLine = state.showNowLine,
                            showGridLines = state.showGridLines,
                            dateFontSp = dateFontSp,
                            tapBlankToAdd = state.tapBlankToAdd,
                            onOpenOverrideInfo = { w, d -> overrideInfo = w to d },
                            onAddEmpty = { day, section ->
                                editing = Course(
                                    id = 0,
                                    name = "",
                                    teacher = "",
                                    position = "",
                                    day = day,
                                    startSection = section,
                                    endSection = section,
                                    weeks = setOf(week),
                                )
                                editorOpen = true
                            },
                            onOpenCourse = { detailCourse = it },
                        )
                        }
                    }
                }
            }

            if (fitsOneScreen) {
                GridTypography(gridScale) { body() }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(weekScrollState),
                ) {
                    Box(Modifier.height(layout.dayHeaderHeight + layout.gridHeight)) {
                        GridTypography(gridScale) { body() }
                    }
                    // 苹果风空课表由下方悬浮层统一贴底显示（带底栏净空），不在这里再排一份，
                    // 否则网格排满一屏时提示会从胶囊下方露出一截被屏幕截断。
                    if (state.totalCourseCount == 0 && !apple) {
                        EmptyScheduleHint(
                            filter = state.courseFilter,
                            onOpenJwImport = onOpenJwImport,
                            tapBlankToAdd = state.tapBlankToAdd,
                        )
                    }
                    Spacer(Modifier.height(72.dp + if (apple) bottomClearance else 0.dp))
                }
            }

            if ((fitsOneScreen || apple) && state.totalCourseCount == 0 && !state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    EmptyScheduleHint(
                        filter = state.courseFilter,
                        onOpenJwImport = onOpenJwImport,
                        tapBlankToAdd = state.tapBlankToAdd,
                        // 苹果风页面铺到窗口底：空态提示必须让开悬浮玻璃胶囊，否则会被底栏压住。
                        modifier = Modifier.padding(bottom = 24.dp + if (apple) bottomClearance else 0.dp),
                    )
                }
            }

            // 「回到本周」悬浮按钮：非本周才出现，贴课表页右下角（与空态提示同层，故后者下移避让）。
            // 根因：顶栏右侧图标区已排满（眼睛 + 导入），且「回到本周」是低频的**纠偏**动作、
            // 不是常驻导航——放顶栏会与高频入口抢位置，也让顶栏在切周时左右跳动。
            // 放右下角后：位置固定不参与顶栏布局，拇指可达，底部再抬 24dp 避让外层底栏。
            // todayWeek == null（今天不在这张课表的学期内）= 没有「本周」可回，按钮不出现。
            val todayWeek = state.todayWeek
            val showBackToWeek = !state.loading && todayWeek != null && displayWeek != todayWeek
            if (showBackToWeek) {
                BackToCurrentWeekButton(
                    onClick = { viewModel.goToToday() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 24.dp + if (apple) bottomClearance else 0.dp),
                )
            }
        }
    }
        }
    }

    // 显示设置覆盖面板：不跳页、不挤压课表——真实网格在上层保持不变，
    // 面板盖住下半屏，改动即时生效。
    //
    // 根因（本需求的 bug）：此前用的是 ModalBottomSheet + confirmValueChange = { false }。
    // ModalBottomSheet 内部注册了 ConsumeSwipeWithinBottomSheetBoundsNestedScrollConnection，
    // 面板内容（DisplaySettingsContent）自己又是 verticalScroll——于是「在面板里上下滑」这件事
    // 会同时喂给两个滚动消费者：内层列表滚到顶/底之后剩余位移继续向上冒泡，
    // sheet 的 anchoredDraggable 认为用户在拖面板并触发 settleToDismiss，
    // 动画先行、confirmValueChange 的否决来不及拦住（它只否决状态落点，不否决动画），
    // 结果「手动划一下窗口就被自动关闭」。
    //
    // 方案：不再用 ModalBottomSheet，改成**自绘的固定锚定面板**——
    // 结构上不存在 sheet 的拖拽手势与 nestedScroll 连接，面板只有三种退出口：
    // 「完成」按钮 / 点遮罩 / 系统返回。滚动冲突从根上消失，而不是靠参数对冲。
    //
    // 面板打开期间还要把底栏收起来（LocalBottomBarVisibleRequest）：底栏画在页面内容之后，
    // 不收的话悬浮胶囊浮在面板上、盖住面板最下面一条，那一带的点击也归胶囊。
    // onDispose 复原，免得面板还没关就切走 Tab 时底栏一直藏着。
    val bottomBarVisibleRequest = LocalBottomBarVisibleRequest.current
    DisposableEffect(displaySheetOpen) {
        bottomBarVisibleRequest.value = !displaySheetOpen
        onDispose { bottomBarVisibleRequest.value = true }
    }
    if (displaySheetOpen) {
        DisplaySettingsOverlay(
            onDismiss = { displaySheetOpen = false },
            viewModel = viewModel(factory = MeViewModel.Factory(Graph.repository(context))),
            // 表头滑块的动态下限与布局兜底同源（dateFontSp 同一换算），两端不会各说各话
            headerMinDp = headerMinDp,
        )
    }

    if (pickerOpen) {
        WeekPickerSheet(
            currentWeek = state.week,
            todayWeek = state.todayWeek,
            totalWeeks = totalWeeks,
            weeksWithCourses = weeksWithCourses,
            // 动作里**不再自己置 `pickerOpen = false`**：弹层内部的 rememberSheetDismisser 会
            // 先播退场动画、再落 onDismiss（= 关面板），最后才跑这里给的动作。自己置 false 会
            // 把弹层从组合里瞬间抽掉，退场动画又变回硬切（2026-11-06）。
            onPickWeek = { week -> viewModel.setWeek(week) },
            onBackToCurrentWeek = { viewModel.goToToday() },
            timetableName = state.timetableName,
            onSwitchTimetable = { switchOpen = true },
            onDismiss = { pickerOpen = false },
        )
    }

    if (importOpen) {
        // 同 picker：退场由弹层内的 rememberSheetDismisser 负责，这里只给「关掉之后做什么」
        ImportEntrySheet(
            onManualAdd = {
                editing = null
                editorOpen = true
            },
            onJsonImport = {
                jsonLauncher.launch(
                    arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"),
                )
            },
            onJwImport = { onOpenJwImport() },
            onDismiss = {
                importOpen = false
            },
        )
    }

    if (shareOpen) {
        ShareEntrySheet(
            onSyncCalendar = { startCalendarSync() },
            onExportCsv = { csvLauncher.launch("JUWPHub课表_$fileDateTag.csv") },
            onExportJson = { jsonExportLauncher.launch("JUWPHub课表_$fileDateTag.json") },
            onShareImage = {
                // 退场动画播完、弹层状态已落之后才开二级页：弹层是独立窗口，盖在二级页之上会挡住它
                SubpageActivity.start(
                    context,
                    SubpageScreen.SCHEDULE_SHARE,
                    // focusItemId 复用为「进页时预览哪一周」（与 SHORTCUTS / RIDE 同纪律）
                    focusItemId = state.week.toString(),
                )
            },
            onDismiss = { shareOpen = false },
        )
    }

    jsonPreview?.let { preview ->
        ImportTargetDialogHost(
            courses = preview.courses,
            title = "导入 JSON 课表",
            term = preview.term,
            defaultMerge = false,
            repo = repo,
            // 备份文件里除了课表还可能带成绩 / 教材 / 笔记 / 作业 / 调休，导入会整体替换它们
            // （合并模式也会替换成绩这类全局归属的数据）。弹窗必须先说清，否则是静默覆盖。
            note = importPreviewNote(preview),
            onConfirm = { target, merge ->
                val text = pendingJsonText
                jsonPreview = null
                pendingJsonText = null
                if (text != null) {
                    scope.launch {
                        val targetId = resolveImportTarget(repo, target)
                        runJsonImport(text, merge, targetId)
                        // 导入到非当前课表后切过去，让用户立刻看到结果
                        repo.setCurrentTimetable(targetId)
                    }
                }
            },
            onDismiss = {
                jsonPreview = null
                pendingJsonText = null
            },
        )
    }

    if (switchOpen) {
        TimetableSwitchSheet(
            timetables = state.timetables,
            currentTimetableId = state.currentTimetableId,
            onSelect = { id -> viewModel.selectTimetable(id) },
            onOpenManage = { onOpenTimetableManage() },
            onDismiss = { switchOpen = false },
        )
    }

    detailCourse?.let { course ->
        // 教材（DESIGN §4.31）：按当前课表学期 + 课程名查；无学期号的课表给空，不显示
        val detailTextbooks by remember(course.name) {
            repo.textbooksFor(course.name)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        CourseDetailSheet(
            course = course,
            slots = state.slots,
            currentWeek = state.week,
            textbooks = detailTextbooks,
            onEdit = {
                detailCourse = null
                editing = course
                editorOpen = true
            },
            onDelete = {
                detailCourse = null
                pendingDelete = course
            },
            onOpenNotes = {
                detailCourse = null
                onOpenCourseNotes(course)
            },
            onOpenHomework = {
                detailCourse = null
                onOpenCourseHomework(course)
            },
            onDismiss = { detailCourse = null },
        )
    }

    if (editorOpen) {
        CourseEditSheet(
            course = editing,
            onDismiss = { editorOpen = false },
            onSave = { c ->
                viewModel.upsert(c)
                editorOpen = false
            },
            onDelete = editing?.takeIf { it.id > 0 }?.let { c ->
                {
                    pendingDelete = c
                    editorOpen = false
                }
            },
        )
    }

    pendingDelete?.let { c ->
        AppConfirmDialog(
            title = "删除课程",
            message = "确认删除「${c.name}」？",
            confirmLabel = "删除",
            danger = true,
            onConfirm = {
                viewModel.delete(c)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    // 点「放假 / 补课」表头 → 该日覆盖详情（原有安排 / 借了谁的课 / 日期 / 说明）
    overrideInfo?.let { (week, day) ->
        val detail = ScheduleOverrides.detail(
            week = week,
            day = day,
            overrides = state.overrides,
            courses = state.allCourses,
            semester = state.semester,
        )
        if (detail == null) {
            overrideInfo = null
        } else {
            OverrideInfoDialog(detail = detail, onDismiss = { overrideInfo = null })
        }
    }
}

/** 覆盖详情弹窗：日期 + 类型 + 原有安排 + 实际安排 + 说明（DESIGN §4.40）。 */
@Composable
private fun OverrideInfoDialog(detail: ScheduleOverrides.Detail, onDismiss: () -> Unit) {
    // 单键详情 → 公共件的 AppInfoDialog（不是 AppConfirmDialog：那会凭空多出一个
    // 什么也不做的「取消」）。滚动与最大高度已由公共件正文槽套好，这里只补段间距。
    AppInfoDialog(
        title = buildString {
            val date = detail.date
            if (date != null) {
                append(date.monthValue).append("月").append(date.dayOfMonth).append("日 ")
            }
            append("周").append(DAY_NAMES.getOrNull(detail.day - 1) ?: detail.day.toString())
            append(" · 第 ").append(detail.week).append(" 周")
        },
        onDismiss = onDismiss,
        dismissLabel = "知道了",
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (detail.suspended) "放假 · 教学活动暂停" else "补课 · 按别天的课表上课",
                style = MaterialTheme.typography.titleSmall,
                color = if (detail.suspended) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            detail.source?.let { source ->
                Text(
                    "照搬 第 ${source.week} 周" +
                        (DAY_NAMES.getOrNull(source.day - 1)?.let { "周$it" } ?: "") +
                        " 的教学安排",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            OverrideCourseGroup(
                label = "原有安排",
                courses = detail.originalCourses,
                emptyText = "这天本来没有课",
            )
            OverrideCourseGroup(
                label = "实际安排",
                courses = detail.effectiveCourses,
                emptyText = "这天不上课",
            )
            if (detail.note.isNotBlank()) {
                Text(
                    detail.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }
    }
}

@Composable
private fun OverrideCourseGroup(label: String, courses: List<Course>, emptyText: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        if (courses.isEmpty()) {
            Text(
                emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
        } else {
            courses.forEach { course ->
                Text(
                    buildString {
                        append("· ").append(course.name)
                        append("　第").append(course.startSection).append('-')
                        append(course.endSection).append("节")
                        if (course.position.isNotBlank()) append("　").append(course.position)
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private val DAY_NAMES = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 把网格区域的字号倍率收进可排版区间。
 * 只包住网格本身——顶栏、弹层、空态提示按全局的字体缩放渲染（「固定字体大小」
 * 锁定默认开，恒为 0.9×；关掉锁定则跟随系统，见 `domain/FontScalePolicy`）。
 *
 * `internal`（原 private）：导出为图片的预览板（`ScheduleShareDialog`）要用同一份，
 * 两处网格排版必须同源。
 */
@Composable
internal fun GridTypography(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, fontScale),
    ) {
        content()
    }
}

/**
 * 顶栏对齐 WakeUp：左侧大号日期 + 「第 N 周 周X」小字，右侧动作图标。
 * 左侧日期块 → 周次选择；眼睛图标 → 显示设置覆盖面板。
 *
 * 本轮调整（按需求）：
 * - 去掉右侧「+」：它与「导入」弹层里的「手动添加课程」是同一件事（都开编辑器），
 *   两个入口等于把同一动作的两种叫法摆在顶栏，去掉图标后仍可从导入弹层进入。
 * - 「回到本周」移出顶栏：它不是常驻导航，会随周次反复出现/消失把右侧图标挤来挤去；
 *   改为课表页右下角悬浮按钮（见 [BackToCurrentWeekButton]），顶栏布局因此恒定。
 *
 * 图标区现在四个（分享 / 显示设置 / 快速检测 / 导入），**不要再往里加**：
 * 360dp 宽的机器上日期块只剩约 146dp，「2026/11/18」在 titleLarge 下已经贴着边界
 * （2026-11-18 加快速检测时核过）；下一件想放顶栏的事先想别的落点。
 */
@Composable
private fun WeekTopBar(
    week: Int,
    today: LocalDate,
    timetableName: String,
    checking: Boolean,
    onOpenPicker: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenTimetables: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenShare: () -> Unit,
    onQuickCheck: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val haptics = rememberAppHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 顶部 inset 自取（DESIGN §4.22）：外层 Scaffold 归零后不再垫状态栏高度，
            // 自绘顶栏自己让位；垫在 height 之外，总高 = 状态栏 + 56dp，与改动前一致。
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(TopBarHeight)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    onClickLabel = "选择周次",
                    role = Role.Button,
                    onClick = { haptics.tap(); onOpenPicker() },
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = today.format(fullDateFmt),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = onSurface,
            )
            // 小字行放两个独立可点区：周次信息 → 周次选择器；课表名 ▾ → 切换课表。
            // 放同一行是空间取舍：顶栏横向放不下第四个常驻入口，而课表名与「第 N 周」
            // 同属"当前看的是哪张课表的哪一周"这一语义层。
            //
            // 命中区（2026-10-18）：原来课表名只有文字本身约 14.4dp 高，与"选周次"只隔 8dp，
            // 而两个弹层语义完全不同。现用 heightIn(32.dp) 撑开——顶栏总高 62dp 撑不下 48dp，
            // 32dp 是本布局能给的上限；真正的 48dp 入口在周次弹层里的「切换课表」行。
            Row(
                modifier = Modifier.heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "第 $week 周 ${dayLabels[today.dayOfWeek.value - 1]}",
                    style = MaterialTheme.typography.labelMedium,
                    color = onSurface.copy(alpha = 0.55f),
                )
                if (timetableName.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                onClickLabel = "切换课表",
                                role = Role.Button,
                                onClick = { haptics.tap(); onOpenTimetables() },
                            )
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "$timetableName ▾",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            // 长课表名原来硬切（maxLines 却没有 overflow）
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { haptics.tap(); onOpenShare() }) {
            AppIcon(
                HugeIcons.Share08,
                contentDescription = "分享课表",
                tint = onSurface.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp),
                size = 20.dp,
            )
        }
        IconButton(onClick = { haptics.tap(); onOpenDisplay() }) {
            AppIcon(
                HugeIcons.Eye,
                contentDescription = "显示设置",
                tint = onSurface.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp),
                size = 20.dp,
            )
        }
        // 快速检测（DESIGN §4.17，2026-11-18）：一次核对理论 / 实验课表与考试安排。
        // 排在「导入」左侧而不是最右：它与导入同属「从教务取数」，最右仍留给导入
        // （老用户的位置不变）。进行中换 20dp 转圈而不是置灰。
        if (checking) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            }
        } else {
            IconButton(onClick = { haptics.tap(); onQuickCheck() }) {
                AppIcon(
                    HugeIcons.Refresh,
                    contentDescription = "检测课表与考试变动",
                    tint = onSurface.copy(alpha = 0.75f),
                    modifier = Modifier.size(20.dp),
                    size = 20.dp,
                )
            }
        }
        IconButton(onClick = { haptics.tap(); onOpenImport() }) {
            AppIcon(
                HugeIcons.Import,
                contentDescription = "导入课表",
                tint = onSurface.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp),
                size = 20.dp,
            )
        }
    }
}
/**
 * 课表页右下角的「回到本周」悬浮按钮（非本周才显示）。
 *
 * 根因：这是纠偏动作、不是常驻入口——放顶栏会在切周时反复出现/消失，
 * 把右侧图标左右推挤（用户明确反馈过位置跳动）。移到右下角后：
 * - 不参与顶栏布局，顶栏恒定；
 * - 拇指可达（右手握持主区）；
 * - 用底色调 + 阴影与课表卡区分，压住空白格但不遮课程内容（避开最后一节与底栏）。
 */
@Composable
private fun BackToCurrentWeekButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberAppHaptics()
    Surface(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .clickable(
                onClickLabel = "回到本周",
                role = Role.Button,
            ) {
                haptics.tap()
                onClick()
            },
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppIcon(
                HugeIcons.ArrowDown01,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                size = 16.dp,
            )
            Text("回到本周", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** 跨周滑动每多一页加的时间（见 [weekSlideSpec]）。 */
private const val WeekSlidePerPageMillis = 28

/** 跨周滑动的时间上限：跨得多也不慢放（整学期 20 周 ≈ 620ms）。 */
private const val WeekSlideMaxMillis = 620

/**
 * 跨周滑动（回到本周 / 周次弹层选周 / 外部改周）的动画 spec。
 *
 * **例外：时长按页距算，不走四档固定时长**（归并表见 `ui/theme/Motion.kt` 文件头；
 * 例外口径见 `.agents/rules/ui-common.md` 的「跟随手势 / 距离的连续动画」一类）。
 * 相邻一周与跨十几周是两件不同的事：1 页给 [Motion.pageMillis] 是「滑一页」，
 * 12 页同样给 280ms 就成了糊成一片的快进，而给固定 600ms 又让 1 页显得拖沓。
 * 所以起步对齐 page 档、每多一页加 [WeekSlidePerPageMillis]、封顶 [WeekSlideMaxMillis]：
 *
 * | 页距 | 1 | 2 | 5 | 11 | 20 |
 * |------|---|---|---|----|----|
 * | 时长 | 280 | 308 | 392 | 560 | 620 |
 *
 * 曲线用全 App 默认的 [Motion.standard]（两头都缓）：中段飞快掠过、两端慢下来，
 * 落点不会「啪」地停住——这也是 `animateScrollToPage` 默认 spring 给不了的东西
 * （spring 的落地时间几乎与距离无关，页距一长就整段变成快进）。
 */
private fun weekSlideSpec(pages: Int): AnimationSpec<Float> = tween(
    durationMillis = (Motion.pageMillis + WeekSlidePerPageMillis * (pages - 1))
        .coerceAtMost(WeekSlideMaxMillis),
    easing = Motion.standard,
)
