package edu.jxslu.schedule.ui.today

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
// M3 1.3.0 的下拉刷新不在 material3 根包，而在 pulltorefresh 子包
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.client.android.Intents
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.R
import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.DormRepairRecord
import edu.jxslu.schedule.domain.DormRepairRules
import edu.jxslu.schedule.domain.GuessPick
import edu.jxslu.schedule.domain.GuessTarget
import edu.jxslu.schedule.domain.QuickScanTarget
import edu.jxslu.schedule.domain.TodayState
import edu.jxslu.schedule.domain.capabilities
import edu.jxslu.schedule.domain.clockOf
import edu.jxslu.schedule.domain.dayLabel
import edu.jxslu.schedule.domain.quickScanTargetOf
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.common.washerScanIntent
import edu.jxslu.schedule.ui.ebike.EbikeFreeRideReminder
import edu.jxslu.schedule.ui.ebike.KvcxAction
import edu.jxslu.schedule.ui.ebike.KvcxRideState
import edu.jxslu.schedule.ui.ebike.kvcxConfirmDialog
import edu.jxslu.schedule.ui.qzxy.QzxyViewModel
import edu.jxslu.schedule.ui.qzxy.QzxyEvent
import edu.jxslu.schedule.ui.qzxy.QzxyFlowState
import edu.jxslu.schedule.ui.qzxy.QzxySettlement
import edu.jxslu.schedule.ui.ujing.UjingEntrySheet
import edu.jxslu.schedule.ui.reminder.UjingDoneReminder
import edu.jxslu.schedule.data.ujing.UjingOrderSnapshot
import edu.jxslu.schedule.domain.QzxyWatering
import edu.jxslu.schedule.ui.qzxy.QzxyEntrySheet
import edu.jxslu.schedule.ui.qzxy.QzxyUiState
import edu.jxslu.schedule.ui.qzxy.WateringReconcileEffect
import edu.jxslu.schedule.ui.common.AppPermissions
import edu.jxslu.schedule.domain.placeTeacherLine
import edu.jxslu.schedule.domain.remarkPreview
import edu.jxslu.schedule.domain.textbookTitlesLine
import edu.jxslu.schedule.domain.sectionRange
import edu.jxslu.schedule.domain.sectionShortLabel
import edu.jxslu.schedule.domain.TimeSlot
import edu.jxslu.schedule.domain.UnlockFlowState
import edu.jxslu.schedule.domain.UpdateManifest
import edu.jxslu.schedule.data.qiekj.QiekjWateringSession
import edu.jxslu.schedule.ui.common.ResumedTickerEffect
import edu.jxslu.schedule.ui.common.AppCardRow
import edu.jxslu.schedule.ui.common.AppCardDefaults
import edu.jxslu.schedule.ui.announcement.AnnouncementEntryButton
import edu.jxslu.schedule.ui.announcement.CampusNoticeTodayRow
import edu.jxslu.schedule.ui.common.AppHaptics
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.me.hub.UpdateDetailsSheet
import edu.jxslu.schedule.ui.common.LocalBottomBarClearance
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.CourseDetailSheet
import edu.jxslu.schedule.ui.common.CourseEditSheet
import edu.jxslu.schedule.ui.common.EmptyHint
import edu.jxslu.schedule.ui.common.LoadingHint
import edu.jxslu.schedule.ui.common.ManualRefresh
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.OneShotNoticeEffect
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import edu.jxslu.schedule.ui.common.SectionHeader
import edu.jxslu.schedule.ui.common.courseColor
import edu.jxslu.schedule.ui.common.postNotice
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberRefreshHold
import edu.jxslu.schedule.ui.water.WaterEntrySheet
import edu.jxslu.schedule.ui.water.WaterEvent
import edu.jxslu.schedule.ui.water.WaterUiState
import edu.jxslu.schedule.ui.water.WaterViewModel
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.AppleGlassTopBar
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import edu.jxslu.schedule.ui.theme.apple.LocalAppleBackdrop
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.CalendarOff
import me.rerere.hugeicons.stroke.CheckmarkCircle02
import me.rerere.hugeicons.stroke.Menu01
import edu.jxslu.schedule.domain.TodayTip
import edu.jxslu.schedule.domain.PendingHomework
import edu.jxslu.schedule.ui.homework.HomeworkTodayCard

/** U净 弹窗打开时对订单的节流窗口：10 秒内不重复请求（同原生活页口径）。 */
private const val UJING_ORDER_REFRESH_TTL_MILLIS = 10_000L

/**
 * 今日页快趣在案订单查询的节流窗口（2026-10-21）：切 Tab / 从二级页返回都会重建组合
 * 触发 ON_RESUME，60 秒内不重复打扰第三方接口；下拉刷新强制查。
 */
private const val KVCX_RIDE_QUERY_TTL_MILLIS = 60_000L

/**
 * 今日课表。
 *
 * 页面骨架：**顶部焦点卡（正在上课 / 下一节）+ 一列时间轴课程行 + 贴底固定区**。
 * - 焦点课只出现一次：焦点卡拿走第一门课，[TodayState.listCourses] 已把该课剔除，
 *   旧版「状态卡 + 列表首项」显示同一节课的问题不复存在。
 * - 「下一节」有 60 分钟准入窗口（[TodayState.next]）：更远的课不冒充「下一节」，
 *   页面直接从列表开始 + 一行「今天的课 XX:XX 开始」轻提示。
 * - 焦点卡与时间轴行同为**满宽卡片**（同外边距/内边距/圆角，缘对缘对齐）；
 *   区分靠底色（主色 vs 课程色）与焦点卡状态行/进度条。节次编号只在焦点卡出现。
 * - 已结束的课不显示（保持既有取舍）；今天没有待上课程时才轮到「明天」上桌。
 * - 点课程（焦点卡/课程行）弹**只读详情**（[CourseDetailSheet]，与课表页同口径），
 *   编辑/删除是详情里的二级动作——直跳编辑器易误触。
 *
 * 底部固定区（2026-10-20）：**整块 dock 已收进左侧栏**（取快递 / U净 /
 * 快趣出行 / 胖乖 / 趣智 / 问渠 / 笔记 / 作业 / 百宝箱 / 天气）。
 * 今日页只留课程与提示，课程区拿回全部高度；列表最后一项自己让开悬浮胶囊
 * （[LocalBottomBarClearance]）。旧的 dock 组件与 `todayDockExpanded` 偏好一并删除。
 *
 * 收件箱（2026-10-21 收口）：展示入口在页面列表的收件箱卡（[InboxTodayCard]，
 * 只列今天 + 「查看更多」进收件箱页）。顶栏快捷入口已删（2026-10-22）：扫一扫 / 付款码 /
 * 百宝箱都在左侧栏，顶栏不再挂「+」。
 * 宿舍报修状态（在途优先 / 3 天内完成）是卡内置顶行，原独立报修卡同轮删除。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onOpenJwImport: () -> Unit = {},
    /** 左侧栏入口（2026-10-20）：顶栏汉堡；开合与动画在壳层 */
    onOpenDrawer: () -> Unit = {},
    /** 「尚未开学」空态的 CTA：跳课表设置（学期起止） */
    onOpenTimetableSettings: () -> Unit = {},
    onOpenWater: () -> Unit = {},
    /** 趣智校园开热水页（DESIGN §4.30）：与胖乖生活并排的半行卡，独立窗口 */
    onOpenQzxy: () -> Unit = {},
    /** 「猜你想用」推荐问渠：进入问渠 · 志愿服务页（2026-11-17，DESIGN §3.33） */
    onOpenWenqu: () -> Unit = {},
    /** 「猜你想用」推荐出示付款码：打开校园卡付款码页（2026-12-17，DESIGN §3.33） */
    onOpenPayCode: () -> Unit = {},
    /** 趣智校园「诊断与调试」页：开水面板失败态「详情」的出口，带当前设备地址 */
    onOpenQzxyDebug: (String?) -> Unit = {},
    /** 快趣出行 · 骑行页（DESIGN §3.9，SubpageActivity 独立窗口；地图 + 抽屉三态） */
    onOpenEbike: () -> Unit = {},
    /** 扫到洗衣机机身码：原文交给 U净 页识别（DESIGN §3.23；江水生活 U净 弹窗的扫码按钮） */
    onOpenUjingScan: (String) -> Unit = {},
    /** 江水生活 U净 弹窗的「查看洗衣房空闲情况」：U净 · 洗衣房页 */
    onOpenUjing: () -> Unit = {},
    /** 今日页宿舍报修卡：原生进度页（DESIGN §4.49） */
    onOpenDormRepair: () -> Unit = {},
    /** 收件箱卡「查看更多」：打开收件箱页（DESIGN §3.24，2026-10-21 起唯一入口在卡片上） */
    onOpenInbox: () -> Unit = {},
    /** 今日页右上角公告入口：打开公告中心（DESIGN §3.34） */
    onOpenAnnouncements: () -> Unit = {},
    /** 顶栏天气提示那一行（DESIGN §3.29）：天气句点它进天气详情页 */
    onOpenWeather: () -> Unit = {},
    /** 顶栏课表提示（南北楼 / 实验课）：课表句点它进课表页（2026-10-20） */
    onOpenWeek: () -> Unit = {},
    /** 作业中心（今日页作业卡入口，DESIGN §3.11） */
    onOpenHomeworkTodo: () -> Unit = {},
    /** 某课程的笔记·课件（课程详情弹窗入口，DESIGN §3.11） */
    onOpenCourseNotes: (Course) -> Unit = {},
    /** 某课程的作业（课程详情弹窗入口，DESIGN §3.11） */
    onOpenCourseHomework: (Course) -> Unit = {},
    /** 与开水页共享的 Activity 作用域实例；开水卡的解锁进度与登录态两页一致 */
    waterViewModel: WaterViewModel? = null,
    /** 与趣智校园页共享的 Activity 作用域实例；今日页半行卡读它的登录态与余额 */
    qzxyViewModel: QzxyViewModel? = null,
    /** 再点当前 tab（底栏「今日」）的回顶计数：值变化时列表平滑滚回顶部。 */
    reselectTick: Int = 0,
    viewModel: TodayViewModel = viewModel(
        factory = TodayViewModel.Factory(
            Graph.repository(LocalContext.current),
            Graph.homeworkRepository(LocalContext.current),
                Graph.weatherRepository(LocalContext.current),
            // 「猜你想用」：有在案骑行时排除快趣（服务卡就在推荐卡上方，别把同一件事说两遍）。
            // 取不到控制器（地图 SDK 初始化失败等）时按「没有骑行」处理，推荐照常工作。
            // 这里不套 remember：默认参数在组合期求值，`remember` 里的 `LocalContext.current`
            // 属于非组合 lambda；Graph 是单例快路径，每次重组取一次的成本可以忽略。
            // 冷启动的落盘提示也算「有骑行」（`rideHint`，2026-11-18）：否则第一帧会先推一次
            // 快趣、订单回包到了再换卡，推荐卡在进页后自己跳一次。
            kvcxRideActive = LocalContext.current.let { ctx ->
                runCatching { Graph.kvcxRide(ctx) }
                    .getOrNull()
                    ?.let { controller ->
                        combine(
                            controller.state.map { it.ride != null }.distinctUntilChanged(),
                            controller.rideHint,
                        ) { riding, hint -> riding || hint }
                    }
                    ?: flowOf(false)
            },
            // 快趣使用方式 / 免费计时起点：VM 首帧同步读真值，见 TodayViewModel.ebikeFirstFrame。
            // 页面不再各自订阅 DataStore 冷流——那正是「切 Tab 时服务卡晚一帧、整列卡片跳一下」的来路。
            ebikePrefs = Graph.displayPrefs(LocalContext.current),
        ),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
        // 顶栏天气提示（DESIGN §3.29）：功能关着 / 取不到数据时是 null，顶栏不占位
        val weatherLine by viewModel.weatherLine.collectAsStateWithLifecycle()
    // 「猜你想用」（DESIGN §3.33/§4.51）：每 30 分钟槽推荐一次，饭点按时段边界重判；null = 当前不出卡
    val guessPick by viewModel.guessPick.collectAsStateWithLifecycle()
    // 开水面板（WaterEntrySheet）的实时状态：弹窗打开时逐帧跟随流程态，
    // 不能用打开瞬间的快照（Working 计时不会动）
    val waterEntryState by waterViewModel?.uiState
        ?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(WaterUiState()) }
    // 趣智校园面板同理：面板里的计时与流程态要逐帧跟随，不能读打开瞬间的快照
    val qzxyEntryState by qzxyViewModel?.uiState
        ?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(QzxyUiState()) }
    // 页面根作用域**只读派生的两个布尔**，不读整份 uiState（2026-11-18）：
    // 那两份状态里含着每秒自增的出水计时，根上读一次 = 出水期间整页每秒重组一遍，
    // 而根上真正要的只是「在刷新余额吗」「在用水吗」。派生布尔去重后，计时每秒都不惊动
    // 根作用域（`MainActivity` 里只订阅余额是同一套写法）。
    val waterRefreshing by remember(waterViewModel) {
        waterViewModel?.uiState
            ?.map { it.loadingBalance || it.loadingDevices }
            ?.distinctUntilChanged()
            ?: flowOf(false)
    }.collectAsStateWithLifecycle(initialValue = false)
    val qzxyWateringActive by remember(qzxyViewModel) {
        qzxyViewModel?.uiState
            ?.map { it.watering != null }
            ?.distinctUntilChanged()
            ?: flowOf(false)
    }.collectAsStateWithLifecycle(initialValue = false)
    // 侧栏那份 Activity 作用域 VM 关掉了 init 自动取数（从课表/教务启动时不白拉）；
    // 今日页才是开水/趣智卡片的实际展示位，进页补一次。已加载过则不再重复。
    LaunchedEffect(waterViewModel) {
        val vm = waterViewModel ?: return@LaunchedEffect
        if (!vm.uiState.value.balanceLoaded) vm.refreshBalance()
        // 判据用 devicesLoaded 而不是 devices.isEmpty()（2026-12-12，R3）：
        // 没绑定过设备的用户，空列表会被当成「还没拉过」，每切一次 Tab 回今日页就重打一次。
        if (!vm.uiState.value.devicesLoaded) vm.refreshDevices()
    }
    LaunchedEffect(qzxyViewModel) {
        val vm = qzxyViewModel ?: return@LaunchedEffect
        if (!vm.uiState.value.balanceLoaded) vm.refreshAccount()
    }
    val homework by viewModel.homeworkPending.collectAsStateWithLifecycle()
    // 课程卡的教材名（DESIGN §4.31，2026-10-07）：当前课表学期下「课程名 → 书名列表」，
    // 挂在课名右边（2026-10-08 收口，不再另起一行）；单独订阅不掺课表状态（与 homework
    // 同纪律）；空映射 = 无教材数据，卡片不占位
    val textbookTitles by viewModel.textbookTitles.collectAsStateWithLifecycle()
    // 趣智用水对账（DESIGN §3.18）：今日页可见（含开水面板打开）期间把本地记账与
    // 设备核对——自动关停后自动结算 / 记账切「待核对」。页面侧（SubpageActivity）
    // 有自己的同款驱动，repeatOnLifecycle(RESUMED) 保证同一时刻只有前台那个在跑
    qzxyViewModel?.let { vm ->
        WateringReconcileEffect(viewModel = vm, enabled = qzxyWateringActive)
    }
    // 免费时长计时的两个值直接读偏好仓库：`DisplayPrefs` 那层合并读模型不带它们，
    // 而快趣卡只是展示（与 RideScreen / RideViewModel 读同一个单例）
    val context = LocalContext.current
    // 胖乖「出水中」的跨窗口真相源（2026-10-21）：服务卡与侧栏高亮都读它——
    // 开水页（另一个 Activity 的 ViewModel）里开的阀，今日页也看得到。
    val qiekjWaterStore = remember(context) { Graph.qiekjWatering(context) }
    val qiekjWateringSession by qiekjWaterStore.watering.collectAsStateWithLifecycle()
    // 趣智登录态：卡片与开水面板都要，直接订阅仓库那条流（理由见 QzxyCard 里的注释）
    val qzxyRepo = remember(context) { Graph.qzxy(context) }
    val qzxyLoggedIn by qzxyRepo.loggedIn.collectAsStateWithLifecycle()
    // 免费计时起点 / 快趣使用方式：从 TodayViewModel 的 StateFlow 读（首帧真值 + 跨 Tab 缓存）。
    // 不再直接订阅 DataStore 冷流：新组合第一帧恒是 0 / 默认档，账号方式的骑行行与
    // 小程序方式的计时行都会晚一帧出现，下面的卡片被顶得一跳（2026-11-18 用户报
    // 「切 Tab 时今日页的作业 / 猜你想用 / 收件箱卡片重组跳动」）。
    val ebikeRideStartAt by viewModel.ebikeRideStartAt.collectAsStateWithLifecycle()
    val ebikeUseModeRaw by viewModel.ebikeUseMode.collectAsStateWithLifecycle()
    // 宿舍报修进度（DESIGN §4.49）：有在途记录优先，没有则显示 3 天内已完成的。
    // 2026-10-21 起渲染在收件箱卡内的报修状态行（原独立报修卡并入删除）
    val dormRepairSnapshot by remember(context) { Graph.dormRepairStore(context) }
        .snapshot
        .collectAsStateWithLifecycle()
    val dormRepair = DormRepairRules.cardRecord(
        snapshot = dormRepairSnapshot,
        now = System.currentTimeMillis(),
    )

    // ── 进行中服务卡（2026-10-21）：四个服务的真相源在这里收集，卡片本体 ActiveServiceCard ──
    // 快趣：控制器是 Graph 单例（与骑行页同一份状态）；只读 state 流，查询在
    // RESUMED 时静默打一拍 + 下拉刷新一拍，**不轮询**（与骑行页同口径）。
    val kvcxRide = remember(context) { runCatching { Graph.kvcxRide(context) }.getOrNull() }
    val kvcxRideState by kvcxRide?.state
        ?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<KvcxRideState?>(null) }
    val kvcxLoggedIn by kvcxRide?.loggedIn
        ?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(false) }
    // 冷启动位置提示（2026-11-18）：上一次进程有在案骑行时，服务卡条目从第一帧就留在顶部，
    // 不等第一次订单查询回包才归位（否则会从列表下方弹到顶部）。第一次成功查询落地后自动作废；
    // 只影响位置，不决定行内容。
    val kvcxRideHint by kvcxRide?.rideHint
        ?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(false) }
    // 使用方式原始值：能力闸判据（小程序方式不露骑行行、不查询），读真值不读合并流
    val kvcxInAppRide = remember(ebikeUseModeRaw) { ebikeUseModeRaw.capabilities().inAppRide }
    // U净 在案订单：落盘快照直接订阅；对表沿用 10s TTL 节流（RESUMED / 下拉时打一拍）
    val ujingRepo = remember(context) { Graph.ujing(context) }
    val ujingOrder by ujingRepo.orderState.collectAsStateWithLifecycle()
    var showWaterEntrySheet by remember { mutableStateOf(false) }
    // 趣智校园的余额面板（DESIGN §3.18）：与开水面板同形态，入口也是卡片右侧的余额
    var showQzxyEntrySheet by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Course?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var detailCourse by remember { mutableStateOf<Course?>(null) }
    // 更新卡的数据来自进程级 UpdateCenter；点开时把当时的清单交给弹层，避免
    // 「稍后更新」收起卡片时把正在退场的弹层内容一起抽空。
    val updateCenter = remember(context) { Graph.updateCenter(context) }
    val availableUpdate by updateCenter.available.collectAsStateWithLifecycle()
    // 公告未读数：进程级 AnnouncementCenter 的 Room 快照；null（首帧未到）按 0 显示角标。
    val announcementCenter = remember(context) { Graph.announcementCenter(context) }
    val announcementSnapshot by announcementCenter.snapshot.collectAsStateWithLifecycle()
    // 校园通知（2026-12-29）：未读同样计入铃铛角标；关闭「显示校园通知」时快照里已按 0 算。
    val campusNoticeRepo = remember(context) { Graph.campusNoticeRepository(context) }
    val campusNoticeSnapshot by campusNoticeRepo.snapshot.collectAsStateWithLifecycle(initialValue = null)
    val announcementUnread = (announcementSnapshot?.unreadCount ?: 0) +
        (campusNoticeSnapshot?.unreadCount ?: 0)
    // 刷新触发已挪到 MainActivity.onResume（冷启动与回前台都覆盖，30 分钟节流在仓库里），
    // 这里只读快照——原来挂在 LaunchedEffect(Unit) 上，后台回来不重跑、角标会停在旧数据。
    var updateDetailsManifest by remember { mutableStateOf<UpdateManifest?>(null) }
    val openUpdateDetails: () -> Unit = {
        availableUpdate?.let { updateDetailsManifest = it }
    }
    var pendingDelete by remember { mutableStateOf<Course?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val scope = rememberCoroutineScope()

    // 江水生活 U净 弹窗（2026-10-19 自生活页迁入）：打开弹窗时对一次服务端
    // （同生活页原口径，节流窗口内不重复请求）
    var showUjingSheet by remember { mutableStateOf(false) }

    // 「猜你想用」点击分发（2026-11-17，DESIGN §3.33）：胖乖 / 趣智 / U净 走现有入口弹窗，
    // 快趣 / 问渠 / 付款码 进二级页。弹层依赖的 ViewModel 缺失时退回整页——卡片不能点不动。
    val openGuess: (GuessPick) -> Unit = { pick ->
        when (pick.target) {
            GuessTarget.QIEKJ -> if (waterViewModel != null) {
                showWaterEntrySheet = true
            } else {
                onOpenWater()
            }

            GuessTarget.QZXY -> if (qzxyViewModel != null) {
                showQzxyEntrySheet = true
            } else {
                onOpenQzxy()
            }

            GuessTarget.UJING -> showUjingSheet = true
            GuessTarget.KVCX -> onOpenEbike()
            GuessTarget.WENQU -> onOpenWenqu()
            GuessTarget.PAY_CODE -> onOpenPayCode()
        }
    }
    // 节流时刻放 ViewModel 不放 remember（2026-12-12，R3）：切 Tab 会重建组合，
    // `remember` 归零 → 每次切回来都绕过节流打一次接口。
    val refreshUjingOrderIfStale: () -> Unit = {
        val id = ujingRepo.currentOrder()?.orderId
        val now = System.currentTimeMillis()
        if (id != null && ujingRepo.loggedIn.value &&
            now - viewModel.ujingOrderRefreshedAt > UJING_ORDER_REFRESH_TTL_MILLIS
        ) {
            viewModel.markUjingOrderRefreshed(now)
            scope.launch { runCatching { ujingRepo.refreshOrder(id) } }
        }
    }

    // 「还剩 X 分钟」要跟着时间走；RESUMED 才 tick——退后台/灭屏不再每 30 秒唤醒重组
    ResumedTickerEffect(intervalMillis = 30_000L) { viewModel.refreshTick() }

    // ── 进行中服务卡的快趣侧（2026-10-21）──
    // 进页 / 回页各静默查一拍在案订单（**不轮询**，与骑行页同口径；能力闸关着不查）。
    // 60 秒节流：今日页是高停留页，NavHost 切 Tab / 从二级页返回都会重建组合触发
    // ON_RESUME，不挡的话一次来回就打扰第三方接口一次（下拉刷新传 force 绕过）。
    // 触感实例：还车确认弹窗的「确认」是还车链路在今日页的动作点（按钮点击处已有 tap，
    // 分发器不重复发，见 dispatchKvcxAction 注释）。
    val serviceHaptics = rememberAppHaptics()
    // 节流时刻同样放 ViewModel（理由见 refreshUjingOrderIfStale 上方的注释）
    val queryKvcxQuietly: (Boolean) -> Unit = { force ->
        val now = System.currentTimeMillis()
        if (kvcxInAppRide && kvcxLoggedIn &&
            (force || now - viewModel.kvcxQueriedAt > KVCX_RIDE_QUERY_TTL_MILLIS)
        ) {
            viewModel.markKvcxQueried(now)
            kvcxRide?.query(quiet = true)
        }
    }
    // 进页 / 回页各静默查一拍（骑行页同款 LifecycleEventObserver 写法）
    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, kvcxInAppRide, kvcxLoggedIn) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                queryKvcxQuietly(false)
                refreshUjingOrderIfStale()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            queryKvcxQuietly(false)
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 单例事件流 → 今日页提示（控制器拿不到页面级提示宿主；单例化后事件都走流）
    LaunchedEffect(kvcxRide) {
        kvcxRide?.notices?.collect { event ->
            scope.postNotice(snackbar, event.text, event.tone)
        }
    }
    // 快趣动作分发：锁车免确认（与骑行页同闸）；还车走确认弹窗（danger）；其余免确认动作直发。
    // **不在这里触感**：按钮点击处（ActiveServiceCard 的 ActionChip）已经 tap 过，
    // 这里再 tap 一次就是用户报的「弹两次」——触感归交互点，分发器只管动作。
    var pendingKvcxAction by remember { mutableStateOf<KvcxAction?>(null) }
    val dispatchKvcxAction: (KvcxAction) -> Unit = { action ->
        when (action) {
            KvcxAction.LOCK -> kvcxRide?.tempLock()
            KvcxAction.RESUME, KvcxAction.RETRY_UNLOCK -> {
                // 骑行卡上的开锁 = 对在案订单重发解锁；两段式未开与临时锁后继续骑同一条路
                kvcxRide?.resumeRide()
            }
            KvcxAction.RETURN -> pendingKvcxAction = KvcxAction.RETURN
            else -> Unit
        }
    }
    pendingKvcxAction?.let { action ->
        val ride = kvcxRideState?.ride
        KvcxConfirmAlertDialog(
            action = action,
            carLabel = ride?.carNum?.let { "车 $it" } ?: "选中的车",
            onConfirm = {
                // 确认键是「还车」真正的动作点：触感在这里发（骑行的还车键同口径）
                serviceHaptics.tap()
                pendingKvcxAction = null
                kvcxRide?.returnBike()
            },
            onDismiss = { pendingKvcxAction = null },
        )
    }

    // 小程序免费计时行的「结束计时」确认（2026-10-21）：收计时会连带撤掉倒计时提醒与
    // 通知，误触代价是「骑行中不再提醒免费额度」——值得一次确认。
    var pendingEndFreeRide by remember { mutableStateOf(false) }
    if (pendingEndFreeRide) {
        // 纯文案两键 → 公共件。**不给 danger**：这里不删任何数据，代价只是本机不再提醒
        // 免费额度（还能重新开），红色确认键会把日常操作说成危险动作。
        AppConfirmDialog(
            title = "结束免费计时？",
            message = "只在你已经还车时使用。结束本机的免费时长计时，" +
                "同时撤掉倒计时提醒与通知栏倒计时。",
            confirmLabel = "结束计时",
            onConfirm = {
                serviceHaptics.tap()
                pendingEndFreeRide = false
                scope.launch {
                    runCatching { EbikeFreeRideReminder.endRide(context) }
                }
            },
            onDismiss = { pendingEndFreeRide = false },
        )
    }

    // 余额面板/开水页发起解锁与查询的结果事件得有人收——此前只有开水页收，
    // 今日页侧的超时/失效提示会全部静默丢弃（Channel 无人消费即无处可去）。
    // 今日页与开水二级页各持一份 WaterViewModel（两个 Activity，登录态/订单走仓库共享），
    // 所以两边各收自己那份的事件，不会重复消费。
    LaunchedEffect(waterViewModel) {
        waterViewModel?.events?.collect { event ->
            when (event) {
                // 事件流用 postNotice 单开协程发：收集协程不卡在「等这条提示收场」上，
                // 事件成串来时新的提示才能当场顶掉旧的（见 AppNotice.kt）
                is WaterEvent.Notice -> scope.postNotice(snackbar, event.text, event.tone)
            }
        }
    }
    // 趣智同理（2026-10-29）：服务卡上的「结束用水」是今日页的动作点，而结算成功 /
    // 被挡的原因只在这条事件流里（趣智页是另一个 Activity 的 ViewModel，收不到这里的）。
    // 没人收的话点了结束只有卡片自己变，失败原因连一句提示都没有。
    LaunchedEffect(qzxyViewModel) {
        qzxyViewModel?.events?.collect { event ->
            when (event) {
                is QzxyEvent.Notice -> scope.postNotice(snackbar, event.text, event.tone)
            }
        }
    }

    // 单条结果提示（钉桌面失败等）：与快捷方式拉起失败共用同一条 Snackbar 队列，
    // 后到的消息自动排队，不会互相顶掉
    val showNotice: (String, NoticeTone) -> Unit = { message, tone ->
        scope.launch { snackbar.showNotice(AppNoticeVisuals(message, tone = tone)) }
    }

    // 江水生活 U净 弹窗的扫码按钮：三档判据与侧栏扫一扫同一套（domain/QuickScan），
    // 洗衣机机身码原文交给 U净 页识别；车身码 / 别家码就地提示，不跳页。
    val quickHaptics = rememberAppHaptics()
    val ujingScanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val raw = result.data?.getStringExtra(Intents.Scan.RESULT)
        when (val target = quickScanTargetOf(raw)) {
            null -> Unit
            is QuickScanTarget.Washer -> {
                showUjingSheet = false
                quickHaptics.tap()
                onOpenUjingScan(target.raw)
            }
            is QuickScanTarget.Ebike -> showNotice("这是快趣车身码，不是洗衣机机身码", NoticeTone.Warning)
            is QuickScanTarget.Foreign -> showNotice(
                "这是${target.label}的码，不是洗衣机机身码",
                NoticeTone.Warning,
            )
        }
    }
    val startUjingScan: () -> Unit = {
        quickHaptics.tap()
        ujingScanLauncher.launch(washerScanIntent(context))
    }

    // 趣智校园开阀要连蓝牙，权限在今日页也要能就地补——缺权限时面板里点开始用水
    // 直接拉起系统授权，授完接着开阀，不把用户赶回趣智校园页
    val qzxyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.all { granted -> granted }) {
            qzxyViewModel?.openValveFromCard()
        } else {
            showNotice("缺少「附近的设备」权限，连不上热水器", NoticeTone.Warning)
        }
    }
    val startQzxyValve: () -> Unit = {
        val missing = AppPermissions.missingBluetoothScan(context)
        if (missing.isEmpty()) {
            qzxyViewModel?.openValveFromCard()
        } else {
            qzxyPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    // 撤销型反馈（DESIGN §3.3）：删除课程后给「撤销」
    val undoable by viewModel.undoable.collectAsStateWithLifecycle()
    OneShotNoticeEffect(
        notice = undoable,
        onConsumed = viewModel::consumeUndoable,
    ) { m ->
        val result = snackbar.showNotice(m.text, actionLabel = "撤销", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) m.undo()
    }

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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // 顶部 inset 由外层消费（防顶栏双倍空白）；底部导航栏 inset 已由外层底栏
        // 高度提供，内层 contentWindowInsets 归零防底部双倍空白。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (apple) {
                // 苹果风大标题顶栏：状态栏避让仍走钉住的 pinnedStatusBars()，
                // 菜单圆钮与标题同一行，日期 / 天气行与标题左缘对齐。
                // 大标题始终常显：滚动只改变玻璃材质，不淡出、不收成小标题（2026-12-19 用户口径）。
                val colors = LocalAppleColors.current
                AppleGlassTopBar(
                    progress = { glassEdge.value },
                    onHeightChanged = { glassBarHeight = it },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(pinnedStatusBars())
                            .padding(start = 12.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenDrawer,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.fillSecondary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppIcon(
                                        imageVector = HugeIcons.Menu01,
                                        contentDescription = "打开生活侧栏",
                                        tint = colors.labelPrimary,
                                        modifier = Modifier.size(18.dp),
                                        size = 18.dp,
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.tab_today),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 30.sp,
                                        lineHeight = 36.sp,
                                        letterSpacing = 0.sp,
                                    ),
                                    color = colors.labelPrimary,
                                )
                                Spacer(Modifier.height(2.dp))
                                TodayHeaderSubtitle(
                                    state = state,
                                    weatherLine = weatherLine,
                                    onOpenWeather = onOpenWeather,
                                    onOpenWeek = onOpenWeek,
                                    quickHaptics = quickHaptics,
                                )
                            }
                            AnnouncementEntryButton(
                                unreadCount = announcementUnread,
                                onClick = onOpenAnnouncements,
                                contentColor = colors.labelPrimary,
                                containerColor = colors.fillSecondary,
                            )
                        }
                    }
                }
            } else {
                TopAppBar(
                    windowInsets = pinnedStatusBars(),
                    navigationIcon = {
                        IconButton(onClick = onOpenDrawer) {
                            AppIcon(
                                imageVector = HugeIcons.Menu01,
                                contentDescription = "打开生活侧栏",
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(stringResource(R.string.tab_today))
                            TodayHeaderSubtitle(
                                state = state,
                                weatherLine = weatherLine,
                                onOpenWeather = onOpenWeather,
                                onOpenWeek = onOpenWeek,
                                quickHaptics = quickHaptics,
                                modifier = Modifier,
                            )
                        }
                    },
                    actions = {
                        AnnouncementEntryButton(
                            unreadCount = announcementUnread,
                            onClick = onOpenAnnouncements,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
            }
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        // 下拉刷新（2026-09-23）：并行刷新胖乖余额/设备 + 今日时间状态。
        // 包住三态内容：空态（假期）也要能刷胖乖余额。
        // （2026-09-24：一卡通余额自今日页移除，不再参与刷新聚合。）
        //
        // **指示器驻留**收进 ui/common/RefreshHold.kt（2026-11-05）：原来这里是手写的一份
        // 650ms 驻留（manualRefreshing），守卫读的是捕获值、计时器又被 waterRefreshing 的
        // 每次变化重启，仍会漏出一次「点亮 → 收 → 再点亮」——用户报的「下拉刷新抽搐回弹」。
        // 现在点亮只认 onRefresh、busy 只续命，见 RefreshHoldGate 的 KDoc。
        // busy 读的是**派生的布尔**（页面根上面那条 waterRefreshing），不是整份 uiState：
        // 这里在 Scaffold 内容 lambda 里，读整份状态会让整个内容区每秒重组一遍。
        val refreshHold = rememberRefreshHold(busy = waterRefreshing)
        val pullRefreshState = rememberPullToRefreshState()
        // 触感由 rememberAppHaptics 统一查开关（DisplayPrefs.hapticsEnabled），关掉时短路，
        // 调用点不用自己判断。onRefresh 只在拉过阈值松手时回调——它响就等于「下拉成功」，
        // 与消费流水页同一个语义（那里也是 tap）。
        val haptics = rememberAppHaptics()
        // 与消费流水页同口径：padding 收在刷新容器上，不再由三态内容各自让位。
        // Scaffold 的 content 从 (0,0) 铺满整屏、TopAppBar 压在它上面，容器不带 padding 时
        // 指示器整条滑入轨迹都在顶栏后面（`pullToRefreshIndicator` 里
        // translationY = fraction × threshold − 自身高度，拉满也只到阈值处，比顶栏矮），
        // 要拖过阈值一大截才露出半圈，读起来就是「拉了半天没反应」——2026-09-23 定位。
        val topInset = if (apple) padding.calculateTopPadding() else 0.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (apple) {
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
                )
                .pullToRefresh(
                    isRefreshing = refreshHold.isRefreshing,
                    state = pullRefreshState,
                    threshold = TodayPullRefreshThreshold,
                    onRefresh = {
                        refreshHold.begin()
                        haptics.tap()
                        edu.jxslu.schedule.data.diag.DiagLog.event("refresh", "manual_pull")
                        viewModel.refreshTick()
                        // 天气强制重取（2026-12-12，R3）：不 force 的话顶栏那句被 30 分钟
                        // TTL 挡住，下拉之后不会变。
                        viewModel.refreshWeather()
                        // 用户主动下拉 = 全 App 的「现在就要新数据」（2026-12-12，R3）：
                        // 侧栏那几张卡（一卡通余额 / 寝室电费 / U净空闲 / 胖乖 / 趣智 /
                        // 问渠工时）各自订阅这条时刻，比自己上次取数新就强制重拉，
                        // 不再被各自的 60 秒节流挡住。
                        ManualRefresh.request()
                        waterViewModel?.refreshBalance()
                        waterViewModel?.refreshDevices()
                        // 进行中服务（2026-10-21）：快趣在案订单静默一拍（下拉强制刷新，
                        // 绕过 60 秒节流）、U净 按节流对表，都不阻塞课表刷新
                        queryKvcxQuietly(true)
                        refreshUjingOrderIfStale()
                        // 宿舍报修进度（DESIGN §4.49）：下拉时顺带刷新，不阻塞课表刷新
                        scope.launch {
                            runCatching { Graph.dormRepairSync(context).refresh() }
                        }
                    },
                ),
        ) {
            when {
                state.loading -> TodayLoadingContent(
                    updateManifest = availableUpdate,
                    onOpenUpdate = openUpdateDetails,
                    topInset = topInset,
                )

                // 学期已配好、但今天已过最后一周：多半是切到了旧学期的课表。
                // 这里**不能**再报「尚未开学或未配置学期」——学期明明配好了，那句是假话
                // （2026-11-05 用户报障）。点名这张课表的学期范围，两条出路都写清：
                // 旧课表 → 去课表页换课表；日期填错 → 去课表设置改开学日期。
                state.afterTerm -> {
                    // afterTerm 蕴含 semester 非空；仍按可空写，避免正文里冒出 "null"。
                    // 两段分开拼：`if … else … + "…"` 的优先级只把后半截挂到 else 分支上。
                    val semester = state.semester
                    val range = if (semester != null) {
                        "这张课表按「${semester.startDate} 起 · 共 ${semester.totalWeeks} 周」算，" +
                            "今天已超出它的学期范围。"
                    } else {
                        "今天不在这张课表的学期范围内。"
                    }
                    val body = range +
                        "若是上学期的课表，去「课表」页顶部的课表名处切换到本学期；" +
                        "若这张就是本学期课表，请到「课表设置」改正开学日期。"
                    TodayEmptyContent(
                        title = "当前课表不在本学期",
                        body = body,
                        actionLabel = "去课表页",
                        onAction = onOpenWeek,
                        onOpenInbox = onOpenInbox,
                        onOpenRepair = onOpenDormRepair,
                        repair = dormRepair,
                        guessPick = guessPick,
                        onOpenGuess = openGuess,
                        updateManifest = availableUpdate,
                        onOpenUpdate = openUpdateDetails,
                        topInset = topInset,
                    )
                }

                !state.inTerm -> TodayEmptyContent(
                    "尚未开学或未配置学期",
                    "先在「课表设置」里填好开学日期与周数，也能手动加课。",
                    actionLabel = "去设置学期",
                    onAction = onOpenTimetableSettings,
                    onOpenInbox = onOpenInbox,
                    onOpenRepair = onOpenDormRepair,
                    repair = dormRepair,
                    guessPick = guessPick,
                    onOpenGuess = openGuess,
                    updateManifest = availableUpdate,
                    onOpenUpdate = openUpdateDetails,
                    topInset = topInset,
                )

                state.totalCourseCount == 0 -> TodayEmptyContent(
                    "课表为空",
                    "课表默认为空，请登录教务系统导入「学期理论课表」，也可手动加课。",
                    actionLabel = "从教务导入",
                    onAction = onOpenJwImport,
                    onOpenInbox = onOpenInbox,
                    onOpenRepair = onOpenDormRepair,
                    repair = dormRepair,
                    guessPick = guessPick,
                    onOpenGuess = openGuess,
                    updateManifest = availableUpdate,
                    onOpenUpdate = openUpdateDetails,
                    topInset = topInset,
                )

                else -> TodayContent(
                    state = state,
                    listState = listState,
                    topInset = topInset,
                    homework = homework,
                    textbookTitles = textbookTitles,
                    onOpenCourse = { detailCourse = it },
                    onOpenHomeworkTodo = onOpenHomeworkTodo,
                    onOpenInbox = onOpenInbox,
                    onOpenRepair = onOpenDormRepair,
                    repair = dormRepair,
                    guessPick = guessPick,
                    onOpenGuess = openGuess,
                    updateManifest = availableUpdate,
                    onOpenUpdate = openUpdateDetails,
                    kvcxRideState = kvcxRideState?.takeIf { kvcxInAppRide && kvcxLoggedIn },
                    // 卡片位置判据（2026-11-12）：**只认同步状态**（快趣单例的 state + 登录态）。
                    // `ebikeUseMode` 是 DataStore 冷流，新组合的第一帧恒是 `Default`（小程序方式，
                    // `inAppRide = false`），第二帧才发出真值；位置若跟着能力闸走，那一帧卡片先落在
                    // 作业卡之后，下一帧再挪到顶部，`animateItem` 就把它演成「从界面底部滑到顶部」
                    // （用户报的「切 Tab 时快趣卡从底部跳到顶部」）。
                    // 与 `DoneLingerGate` 同一纪律：位置判据必须同帧成立，见 ActiveServiceCard 的 KDoc。
                    kvcxRideActive = kvcxRideState?.ride != null && kvcxLoggedIn,
                    // 冷启动位置提示（2026-11-18）：上一次进程有在案骑行、本进程还没拿到成功
                    // 快照时，服务卡条目从第一帧就留在顶部（行内容仍等回包）。
                    // 小程序方式没有账号订单可等（也不会发起查询），提示在这里一并忽略。
                    kvcxRideHint = kvcxRideHint && kvcxInAppRide,
                    // 账号方式的免费窗口起点：快趣行倒计时 / 超时进度条（小程序方式走下面那一行）
                    kvcxFreeStartAt = ebikeRideStartAt.takeIf { kvcxInAppRide },
                    waterSession = qiekjWateringSession,
                    waterStopping = (waterEntryState.flow as? UnlockFlowState.Working)?.stopping == true,
                    waterCanStop = waterEntryState.flow is UnlockFlowState.Working,
                    qzxyWatering = qzxyEntryState.watering,
                    qzxyDeviceEnded = qzxyEntryState.wateringDeviceEnded,
                    // 结束用水的两段反馈（2026-10-29）：行切「正在结束…」+ 副行展示当前步骤
                    qzxyStopping = qzxyEntryState.flow is QzxyFlowState.Working,
                    qzxyStopStep = (qzxyEntryState.flow as? QzxyFlowState.Working)?.step,
                    // 关水后的完成态要报实扣金额（2026-11-06）：结算结果本来就在这份状态里
                    qzxySettlement = qzxyEntryState.lastSettlement,
                    ujingOrder = ujingOrder,
                    onKvcxAction = dispatchKvcxAction,
                    onWaterEnd = { waterViewModel?.endSession() },
                    onQzxyStop = { qzxyViewModel?.stopWater() },
                    onOpenUjing = onOpenUjing,
                    // 取衣提醒行尾「我已取走」：与 U净 页「知道了」同一语义——清快照 +
                    // 收摊（撤完成闹钟 / 撤已发通知 / 撤免扰队列挂起的那条）
                    onUjingDismiss = {
                        ujingRepo.dismissOrder()
                        UjingDoneReminder.revoke(context)
                    },
                    // 小程序方式的免费计时（DataStore 落盘）：账号方式不传（骑行信息更全的那行优先）
                    freeRideStartAt = ebikeRideStartAt.takeIf { !kvcxInAppRide },
                    onOpenEbike = onOpenEbike,
                    onOpenWater = onOpenWater,
                    onOpenQzxy = onOpenQzxy,
                    onEndFreeRide = { pendingEndFreeRide = true },
                )
            }
            PullToRefreshDefaults.Indicator(
                state = pullRefreshState,
                isRefreshing = refreshHold.isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topInset),
                maxDistance = TodayPullRefreshThreshold,
            )
        }
    }

    // 顶部更新卡点开：详情已随清单取回，直接展示；「稍后更新」走退场后再写延后。
    updateDetailsManifest?.let { manifest ->
        UpdateDetailsSheet(
            manifest = manifest,
            onDismiss = { updateDetailsManifest = null },
            onSnooze = { updateCenter.snooze(manifest.version) },
        )
    }

    // 只读详情（与课表页同口径）：编辑/删除是详情里的二级动作；
    // 2026-09-21 起弹窗内还有「笔记·课件 / 作业」两个入口（DESIGN §3.11）
    detailCourse?.let { course ->
        // 教材（DESIGN §4.31）：按当前课表学期 + 课程名查；无学期号的课表给空，不显示
        val detailRepo = remember(context) { Graph.repository(context) }
        val detailTextbooks by remember(course.name) {
            detailRepo.textbooksFor(course.name)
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
            onDelete = editing?.let { c ->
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
                viewModel.deleteCourse(c)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    // 开水卡：点余额的开水操作面板（2026-09-23，DESIGN §3.3）——
    // 余额/积分/开水按钮/流程态/结算明细，与开水页共享同一 WaterViewModel。
    // 状态在 [WaterEntrySheetHost] 里边收：面板里的计时每秒变，读在页面根上会把整页带走。
    if (showWaterEntrySheet && waterViewModel != null) {
        WaterEntrySheetHost(vm = waterViewModel, onDismiss = { showWaterEntrySheet = false })
    }

    // 趣智校园：点余额的开水面板（DESIGN §3.18）——余额/设备/用水状态/结算，
    // 与趣智校园页共享同一个 QzxyViewModel，面板里开的阀在页面上状态一致
    if (showQzxyEntrySheet && qzxyViewModel != null) {
        QzxyEntrySheetHost(
            vm = qzxyViewModel,
            loggedIn = qzxyLoggedIn,
            onStart = startQzxyValve,
            onOpenDiagnostics = onOpenQzxyDebug,
            onOpenPage = onOpenQzxy,
            onDismiss = { showQzxyEntrySheet = false },
        )
    }

    // 江水生活「取快递」弹窗在左侧栏（SideDrawer），今日页不再承载

    // 江水生活 U净 弹窗（2026-10-19 自生活页迁入）：在案订单状态 + 扫码 + 进页副行
    if (showUjingSheet) {
        UjingEntrySheet(
            onDismiss = { showUjingSheet = false },
            onScan = startUjingScan,
            onOpenPage = onOpenUjing,
        )
    }
}

/**
 * 今日页顶栏副标题：日期 + 天气 / 课表提示。默认主题与苹果风共用同一份内容；
 * 苹果风下日期改用系统灰、字号由外层 [edu.jxslu.schedule.ui.theme.apple.AppleTheme] 提供。
 */
@Composable
private fun TodayHeaderSubtitle(
    state: TodayState,
    weatherLine: TodayTip?,
    onOpenWeather: () -> Unit,
    onOpenWeek: () -> Unit,
    quickHaptics: AppHaptics,
    modifier: Modifier = Modifier,
) {
    val apple = LocalAppleStyle.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = buildString {
                // 日期用 M/d 短式（2026-10-20）：同一行还要放提示句，
                // 「10月20日」在 360dp 上会先被挤掉周次
                append("${state.date.monthValue}/${state.date.dayOfMonth}")
                append(" 周${dayLabel(state.day)}")
                if (state.week > 0) append(" · 第 ${state.week} 周")
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (apple) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            },
            // 日期**恒为内容宽、不参与让位**（2026-10-20 反转了 2026-10-12 的口径）：
            // 早先提示行先拿满整行、日期只分剩余宽度，结果是日期被压成「10月…」，
            // 而 24 字的提示自己仍然截断——两头都没救。日期是定位信息，
            // 提示是锦上添花；现在提示拿剩余宽度、超了省略，日期始终可读。
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // 天气 / 课表提示（DESIGN §3.29）：**接在次标题同一行的后面**，
        // emoji + 一句话（18:00 前讲今天、之后讲明天）。
        // 天气句点它进天气详情页，课表句进课表页（2026-10-20 按 kind 分流）。
        //
        // 2026-10-12 加动画：轮换时**交叉淡入淡出**（不硬切）；首次出现
        // （打开软件 / 数据刚到）额外加一点上浮，避免突然蹦出来。
        // 空态（功能关着 / 取不到数据）渲染零尺寸占位，不占位也不闪。
        AnimatedContent(
            targetState = weatherLine,
            transitionSpec = {
                if (initialState == null) {
                    // 入场：淡入 + 轻微上浮
                    (fadeIn(Motion.page()) +
                        slideInVertically(Motion.page()) { it / 3 }) togetherWith
                        fadeOut(Motion.state())
                } else {
                    // 轮换：交叉淡入淡出
                    fadeIn(Motion.page()) togetherWith fadeOut(Motion.page())
                }
            },
            contentAlignment = Alignment.CenterStart,
            // 只拿日期之外剩下的宽度（日期先量），超了省略
            modifier = Modifier.weight(1f),
            label = "todayWeatherTip",
        ) { line ->
            if (line == null) {
                // 首帧 / 无数据：零尺寸占位
                Box(Modifier)
            } else {
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            quickHaptics.tap()
                            when (line.kind) {
                                TodayTip.Kind.Weather -> onOpenWeather()
                                TodayTip.Kind.Schedule -> onOpenWeek()
                            }
                        }
                        .padding(start = 6.dp, top = 4.dp, bottom = 4.dp),
                )
            }
        }
    }
}

/**
 * 开水面板宿主（2026-11-18）：**状态在这里收**，不在今日页根上收。
 *
 * 为什么要单独一层：面板里的 `flow.elapsedSeconds` 每秒自增一次，而 `uiState` 是整份
 * `StateFlow`——在页面根作用域读它等于「面板开着的时候整页每秒重组一遍」。收在这一层后，
 * 每秒的失效范围只有面板自己。回调原地转发，语义与摊在调用处完全一致。
 */
@Composable
private fun WaterEntrySheetHost(vm: WaterViewModel, onDismiss: () -> Unit) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    WaterEntrySheet(
        state = state,
        onUnlock = { vm.unlock() },
        onDismissFlow = { vm.dismissFlow() },
        onToggleUsePoints = { vm.toggleUsePoints() },
        onEndSession = { vm.endSessionLocally() },
        onDismiss = onDismiss,
    )
}

/** 趣智开水面板宿主：理由同 [WaterEntrySheetHost]（那份状态里也有每秒走的水时与步骤）。 */
@Composable
private fun QzxyEntrySheetHost(
    vm: QzxyViewModel,
    loggedIn: Boolean,
    onStart: () -> Unit,
    onOpenDiagnostics: (String?) -> Unit,
    onOpenPage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    QzxyEntrySheet(
        state = state,
        loggedIn = loggedIn,
        onStart = onStart,
        onResend = { vm.resendOpenData() },
        onStop = { vm.stopWater() },
        onAbandon = { vm.abandonWatering() },
        onClearDeviceRecord = { vm.clearDeviceRecord() },
        onClearAndOpen = { vm.clearAndOpen() },
        onRetryOpen = { vm.retryOpenAfterFailure() },
        onClearFromRecovery = { vm.clearFromRecovery() },
        onDismissRecovery = { vm.dismissRecovery() },
        onDismissBluetoothOff = { vm.dismissBluetoothOffDialog() },
        onDismissSettlement = { vm.dismissSettlement() },
        onOpenDiagnostics = onOpenDiagnostics,
        onOpenPage = onOpenPage,
        onDismiss = onDismiss,
    )
}

/**
 * 今日页加载态外壳：`weight(1f)` 居中区（加载态没有贴底区）。
 * 空态自 2026-12-25 起改走 [TodayEmptyFlow]：空态提示不再垂直居中占满整屏、
 * 收件箱卡也不再被顶到屏幕底部。抽出统一壳是为了防再犯「Box 少 fillMaxWidth 贴左」的错。
 */
@Composable
private fun TodayCenteredShell(
    /** 顶部更新卡：有可更新版本时压在居中提示之上，空态 / 加载态也保持今日页第一项。 */
    topContent: (@Composable () -> Unit)? = null,
    topInset: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    // 顶部/底部的避让由外层刷新容器给（2026-09-23 起），这里不再吃 Scaffold 的 padding
    val clearance = LocalBottomBarClearance.current
    // 净空垫在整列底部，居中区高度少掉 clearance 这一段，居中内容的位置不变。
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topInset, bottom = clearance),
    ) {
        topContent?.invoke()
        // fillMaxWidth 必须带：Box 默认 wrap 内容、crossAxis 左对齐，
        // 少了它整个居中态贴左（旧版加载态左偏的根因）。
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/**
 * 今日页空态（未开学 / 课表为空 / 不在本学期）的流式外壳（2026-12-25）。
 *
 * 此前空态与加载态共用 [TodayCenteredShell]：空态提示被 `weight(1f)` 放在整屏正中，
 * 收件箱卡钉在悬浮底栏上方，中间留出一大片空白，像两段互不相干的内容。
 * 现在改成自然流：顶部可选更新卡 → 固定呼吸位 → 空态提示 → 推荐卡 → 收件箱卡，
 * 全部紧挨着排在标题下方；内容超过一屏时可滚动，底部照旧让出悬浮底栏净空
 * （`LocalBottomBarClearance`，不垫的话最后一行会被胶囊压住）。
 */
@Composable
private fun TodayEmptyFlow(
    topContent: (@Composable () -> Unit)? = null,
    topInset: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val clearance = LocalBottomBarClearance.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = topInset, bottom = clearance),
    ) {
        topContent?.invoke()
        content()
    }
}

/** 加载态：水滴呼吸居中（DESIGN §3.2），底部固定区照常在位（DESIGN §3.3「加载中不留白屏」）。 */
@Composable
private fun TodayLoadingContent(
    updateManifest: UpdateManifest?,
    onOpenUpdate: () -> Unit,
    topInset: Dp = 0.dp,
) {
    TodayCenteredShell(
        topContent = updateManifest?.let { manifest ->
            { UpdateTodayCard(version = manifest.version, onClick = onOpenUpdate) }
        },
        topInset = topInset,
    ) {
        LoadingHint("正在读取本机课表")
    }
}

/**
 * 空态（未开学 / 课表为空）：流式提示 + 紧跟其后的推荐 / 收件箱卡（2026-12-25 起不再贴底）。
 * 「猜你想用」与收件箱卡在空态也上桌——余额预警、取件码这些信息不依赖学期。
 */
@Composable
private fun TodayEmptyContent(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onOpenInbox: () -> Unit = {},
    /** 报修行点击：进原生报修详情页（收件箱卡内的报修行，2026-10-21）。 */
    onOpenRepair: () -> Unit = {},
    /** 报修当前该展示的那条（收件箱卡内置顶行）；null = 无可见记录。 */
    repair: DormRepairRecord? = null,
    /** 「猜你想用」推荐（DESIGN §3.33）；null = 当前时段不出卡。 */
    guessPick: GuessPick? = null,
    onOpenGuess: (GuessPick) -> Unit = {},
    updateManifest: UpdateManifest? = null,
    onOpenUpdate: () -> Unit = {},
    topInset: Dp = 0.dp,
) {
    TodayEmptyFlow(
        topContent = updateManifest?.let { manifest ->
            { UpdateTodayCard(version = manifest.version, onClick = onOpenUpdate) }
        },
        topInset = topInset,
    ) {
        // 固定呼吸位：空态提示落在标题下方偏上的位置，不再随屏幕高度漂到正中。
        Spacer(Modifier.height(40.dp))
        EmptyHint(title, body, actionLabel, onAction)
        Spacer(Modifier.height(8.dp))
        // 推荐卡的落点与正常内容一致：收件箱列表正上方；空态也挂，因为它只依赖时间 / 课程 / 订单。
        guessPick?.let { pick ->
            GuessYouWantCard(pick = pick, onClick = { onOpenGuess(pick) })
        }
        InboxTodayCard(
            repair = repair,
            onOpenInbox = onOpenInbox,
            onOpenRepair = onOpenRepair,
        )
        CampusNoticeTodayRow()
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TodayContent(
    state: TodayState,
    listState: LazyListState,
    topInset: Dp,
    homework: PendingHomework,
    textbookTitles: Map<String, List<String>>,
    /** 有可更新版本时的顶部橙色矮卡；始终排在今日页所有卡片之前。 */
    updateManifest: UpdateManifest? = null,
    onOpenUpdate: () -> Unit = {},
    onOpenCourse: (Course) -> Unit,
    onOpenHomeworkTodo: () -> Unit,
    onOpenInbox: () -> Unit = {},
    /** 报修行点击：进原生报修详情页（收件箱卡内的报修行，2026-10-21）。 */
    onOpenRepair: () -> Unit = {},
    /** 报修当前该展示的那条（收件箱卡内置顶行）；null = 无可见记录。 */
    repair: DormRepairRecord? = null,
    /** 「猜你想用」推荐（DESIGN §3.33）；null = 当前时段不出卡。 */
    guessPick: GuessPick? = null,
    onOpenGuess: (GuessPick) -> Unit = {},
    // ── 进行中服务卡（2026-10-21）：数据在 TodayScreen 收集，卡片按需渲染 ──
    /** 快趣骑行状态（能力闸 + 登录双闸已在调用侧滤过）；null = 行不出现。 */
    kvcxRideState: KvcxRideState? = null,
    /**
     * **有在案骑行**（位置判据，2026-11-12）：由调用侧用**同步**状态算好传进来
     * （快趣单例 `state.ride != null && loggedIn`）。别在这里拿 [kvcxRideState] 判——
     * 那份过了能力闸，而能力闸读的是 DataStore 冷流、新组合首帧恒为默认档，
     * 位置会晚一帧翻真（`animateItem` 就演成「从底部跳到顶部」）。缺省 false = 留在原位。
     */
    kvcxRideActive: Boolean = false,
    /**
     * 冷启动位置提示（2026-11-18）：上一次进程有在案骑行、本进程还没拿到成功快照。
     * 为真时条目从第一帧就留在顶部（与 [kvcxRideActive] 同一判据族；第一次成功查询
     * 落地后控制器自动翻假）。只影响位置，不决定行内容。
     */
    kvcxRideHint: Boolean = false,
    /** 账号方式的免费窗口起点（`ebikeRideStartAt`）：快趣行倒计时 / 超时进度条用。 */
    kvcxFreeStartAt: Long? = null,
    /**
     * 微信小程序方式的免费计时起点（`ebikeRideStartAt`；账号方式恒 null——
     * 骑行信息更全的 [kvcxRideState] 那行优先）。
     */
    freeRideStartAt: Long? = null,
    /** 胖乖「出水中」会话（落盘 store，跨窗口）；null = 行不出现。 */
    waterSession: QiekjWateringSession? = null,
    /** 本窗口开水流程是否正在「结束中」。 */
    waterStopping: Boolean = false,
    /** 本窗口能否直接结束开水（流程在另一窗口的 ViewModel 里跑时只能点行进页）。 */
    waterCanStop: Boolean = false,
    qzxyWatering: QzxyWatering?,
    qzxyDeviceEnded: Boolean,
    /** 趣智「结束用水」流程正在跑（行切「正在结束…」，2026-10-29）。 */
    qzxyStopping: Boolean = false,
    /** 结束中的当前步骤文案（`QzxyFlowState.Working.step`）。 */
    qzxyStopStep: String? = null,
    /** 趣智最近一次结算（完成态行报「实扣金额」用；记账起点对不上时不显示）。 */
    qzxySettlement: QzxySettlement? = null,
    ujingOrder: UjingOrderSnapshot?,
    onKvcxAction: (KvcxAction) -> Unit = {},
    onWaterEnd: () -> Unit = {},
    onQzxyStop: () -> Unit = {},
    /** 各状态行整行落点（2026-10-21 补齐：点行进对应页，行内按钮管动作）。 */
    onOpenEbike: () -> Unit = {},
    onOpenWater: () -> Unit = {},
    onOpenQzxy: () -> Unit = {},
    onOpenUjing: () -> Unit = {},
    /** U净 取衣提醒行尾「我已取走」：清掉已完成订单快照（调用侧同时撤完成闹钟）。 */
    onUjingDismiss: () -> Unit = {},
    /** 小程序免费计时行的「结束计时」意图（确认弹窗在 TodayScreen 层）。 */
    onEndFreeRide: () -> Unit = {},
) {
    val sectionColumnWidth = rememberSectionColumnWidth(state.timeline)
    // dock 收进侧栏后，列表最后一项要自己让开悬浮胶囊（2026-10-20）
    val clearance = LocalBottomBarClearance.current
    // 有在案骑行时把「进行中服务」卡提到课程区之前（2026-10-22 用户口径）：骑行是最需要
    // 一眼看到的状态，课程 / 作业多的时候原位置会落到首屏之外；没有在案订单时留在原位。
    //
    // 位置判据 = [kvcxRideActive]（同步），**不是** [kvcxRideState]（过能力闸，而能力闸读的是
    // DataStore 冷流、首帧恒为默认档）：拿闸后的状态判位置，新组合的第二帧才翻真值，
    // `animateItem` 会把卡片从列表下方滑到顶部（2026-11-12 用户报「切 Tab 时从底部跳到顶部」）。
    //
    // 还车成功后的 8 秒完成态（2026-10-29；时长 2026-10-31 改）也要留在这个位置：`ride`
    // 在成功那一刻就没了，只看 ride 的话卡片会带着「已还车」当场挪回列表中间。
    val kvcxDone = rememberDoneLinger(
        visible = kvcxRideState?.ride != null,
        ending = kvcxRideState?.busy == KvcxAction.RETURN,
    )
    // 完成态退场（160ms 淡出 + 收拢）期间卡片还在画：这时把条目挪回下方位置，`animateItem`
    // 会演成「一边淡出一边往下掉」。位置比完成态多留 200ms，换位发生在卡片已经不可见之后
    // （与入场「从下面窜上来」同一根因，2026-10-31）。
    var kvcxPinned by remember { mutableStateOf(false) }
    LaunchedEffect(kvcxDone) {
        if (kvcxDone) {
            kvcxPinned = true
        } else {
            delay(ServiceCardExitGraceMillis)
            kvcxPinned = false
        }
    }
    val rideInProgress = kvcxRideActive || kvcxDone || kvcxPinned || kvcxRideHint
    val activeServicesCard: @Composable (Modifier) -> Unit = { cardModifier ->
        ActiveServiceCard(
            kvcxState = kvcxRideState,
            kvcxFreeStartAt = kvcxFreeStartAt,
            freeRideStartAt = freeRideStartAt,
            waterSession = waterSession,
            waterStopping = waterStopping,
            waterCanStop = waterCanStop,
            qzxyWatering = qzxyWatering,
            qzxyDeviceEnded = qzxyDeviceEnded,
            qzxyStopping = qzxyStopping,
            qzxyStopStep = qzxyStopStep,
            qzxySettlement = qzxySettlement,
            kvcxDone = kvcxDone,
            ujingOrder = ujingOrder,
            kvcxOnUnlock = { onKvcxAction(KvcxAction.RESUME) },
            kvcxOnLock = { onKvcxAction(KvcxAction.LOCK) },
            kvcxOnReturn = { onKvcxAction(KvcxAction.RETURN) },
            waterOnEnd = onWaterEnd,
            qzxyOnStop = onQzxyStop,
            onOpenEbike = onOpenEbike,
            onOpenWater = onOpenWater,
            onOpenQzxy = onOpenQzxy,
            onOpenUjing = onOpenUjing,
            onUjingDismiss = onUjingDismiss,
            onEndFreeRide = onEndFreeRide,
            modifier = cardModifier,
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = topInset, bottom = 16.dp + clearance),
        ) {
            // 更新卡固定为今日页第一项：先于进行中服务卡与课程区，随列表滚动。
            updateManifest?.let { manifest ->
                item(key = "app-update") {
                    UpdateTodayCard(
                        version = manifest.version,
                        onClick = onOpenUpdate,
                    )
                }
            }
            // 在案骑行：服务卡置顶（见上面 rideInProgress 的说明）。无骑行时它在作业卡之后。
            if (rideInProgress) {
                item(key = "active-services") { activeServicesCard(Modifier.animateItem()) }
            }
            // 今日课程：一列到底。正在上的课**留在原位**、就地套焦点卡形态；最近一节已上完的
            // 课置灰保留（更早的不出现）——三态切换的动画在 TodayCourseCard 里。
            // 今天没课 / 不在学期 / 全部上完：一行状态卡（DoneBlock）。
            if (state.timeline.isNotEmpty() && !state.todayAllDone) {
                item(key = "courses-header") {
                    // 计数 = 列表里的卡片数（不是当天总节数）：已上完的会收起、正在上的会在位，
                    // 标题数字必须和下面看到的卡数对上（2026-10-13 用户反馈）
                    SectionHeader("今日课程", trailing = "${state.timeline.size} 节课")
                }
                items(state.timeline, key = { it.id }) { course ->
                    val isOngoing = state.ongoing?.id == course.id
                    TodayCourseCard(
                        course = course,
                        slots = state.slots,
                        textbookTitle = textbookTitles[course.name],
                        sectionColumnWidth = sectionColumnWidth,
                        ongoing = isOngoing,
                        isNext = state.ongoing == null && state.next?.id == course.id,
                        done = state.endedRecent?.id == course.id,
                        countdown = if (isOngoing) {
                            state.ongoingCountdown
                                ?: state.minutesToOngoingEnd?.let { "还有 $it 分钟下课" }
                        } else {
                            state.minutesToNext?.let { "还有 $it 分钟上课" }
                        },
                        progress = if (isOngoing) state.ongoingProgress else null,
                        onClick = { onOpenCourse(course) },
                        // 焦点态会在卡内展开状态行 / 进度条（280ms 高度动画）：位移动画必须关掉，
                        // 否则下面每张卡每帧都被判成「位置变了」并开始一段弹簧位移（文字叠文字、
                        // 落定后再滑下来——培养方案 / 学业卡同一根因，见 ui-common.md）。加 / 删课
                        // 的进出场仍由 animateItem 的淡入淡出交代。
                        modifier = Modifier.animateItem(placementSpec = null),
                    )
                }
            } else {
                item(key = "done") { DoneBlock(state) }
            }

            // 明天只在今天没有待上课程（上完 / 没课）时上桌，今天的信息优先
            if (state.tomorrowVisible) {
                item(key = "tomorrow") { TomorrowBlock(state, textbookTitles, onOpenCourse) }
            }

            // 作业卡（DESIGN §3.3/§3.11）：有未完成作业才占位，位置 = **滚动区最后一项**
            // （「今天还有 N 节」与「明天」块之后）、贴底固定区（快捷方式网格）之上——
            // 2026-09-21 用户拍板两次：放焦点卡之下会把当天课程整段下推；定在明天课表之下，
            // 作业是"顺带看一眼"的信息，不抢课表的位置。
            if (!homework.isEmpty) {
                item(key = "homework") {
                    HomeworkTodayCard(
                        pending = homework,
                        today = state.date,
                        onClick = onOpenHomeworkTodo,
                    )
                }
            }

            // 进行中服务卡（2026-10-21）：快趣骑行 / 胖乖开水 / 趣智洗澡 / U净 洗烘，
            // 谁在进行中谁占一行；全无则整卡不渲染（返回 false 的判据在卡内）。
            // 位置 = 作业卡与收件箱卡之间（没有在案骑行时）；有骑行时已在课程区之前渲染。
            if (!rideInProgress) {
                item(key = "active-services") { activeServicesCard(Modifier.animateItem()) }
            }

            // 「猜你想用」（DESIGN §3.33/§4.51）：收件箱列表**正上方**。
            // 空档 / 开关关 / 无候选时整个 item 不渲染，不留空隙；跨槽进出场走 animateItem。
            // 位移动画关掉（2026-11-18）：它上面的服务卡 / 课程卡高度会动画，位移会让推荐卡
            // 逐帧追弹簧（看起来像卡片自己重组）；进出场淡入淡出保留。
            guessPick?.let { pick ->
                item(key = "guess") {
                    GuessYouWantCard(
                        pick = pick,
                        onClick = { onOpenGuess(pick) },
                        modifier = Modifier.animateItem(placementSpec = null),
                    )
                }
            }

            // 收件箱卡（DESIGN §3.24，2026-10-21 收口）：收件箱的唯一展示入口。
            // 常驻（今天没消息也渲染单行空态）——「查看更多」要能到达更早的消息。
            // 报修状态行内置（在途优先 / 3 天内完成，原独立报修卡并入，同轮删除）。
            // 放在作业卡之后：与作业同属「顺带看一眼」，不抢课程区的位置。
            item(key = "inbox") {
                // 校园通知提醒行（2026-12-29）紧贴收件箱卡下方，由设置里的开关决定出不出现；
                // 和收件箱卡同处一个 item 用 Column 间距对齐，避免不显示时留下一条空档。
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InboxTodayCard(
                        repair = repair,
                        onOpenInbox = onOpenInbox,
                        onOpenRepair = onOpenRepair,
                    )
                    CampusNoticeTodayRow()
                }
            }
        }

        // 底部固定区（DESIGN §3.3）：恒贴底，不随上面的课表滚动
    }
}

/** 左列节次标签右侧的呼吸位（在实测最宽标签之外再加这一点，避免文字贴住竖分隔）。 */
private val SectionColumnTrailingGap = 8.dp

/**
 * 左列（节次 + 时间）宽度：按这一批课里**最宽的节次标签**实测取齐，再留一点呼吸位。
 *
 * 为什么不写死一个值：写死时短标签（如「3-4 节」）右侧会空出一大截，看着像排版坏了
 * （2026-10-13 真机反馈「节数右侧留有好大的空白」）。取齐最宽标签既保证各卡竖分隔对齐，
 * 又不留多余空白。实测走 `TextMeasurer`，跟随系统字体缩放。
 */
@Composable
private fun rememberSectionColumnWidth(courses: List<Course>): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
    return remember(courses, style, density) {
        val maxPx = courses.maxOfOrNull {
            measurer.measure(sectionShortLabel(it), style).size.width
        } ?: 0
        with(density) { maxPx.toDp() } + SectionColumnTrailingGap
    }
}

/**
 * 今日页统一课程卡（2026-10-13）：一列到底，三种形态**就地**切换。
 *
 * 默认主题：沿用 2026-10-13 的描边卡（课程色 16% 底 / 焦点主色 8% 底 + 左缘主色竖条）。
 * 苹果主题（[LocalAppleStyle] = true）：surface 白卡 + 22dp 圆角 + 轻阴影，左缘用课程色条保留课程身份。
 * - **未上**：surface 底 + 左缘课程色条 + 左列节次/时间 + 竖分隔 + 课名（+ 教材）/ 地点·教师（+ 备注）
 * - **正在上 / 下一节**：主色 12% 混 surface 底 + 左缘主色条 + 状态行（含倒计时）
 *   + 进度条（仅正在上）；左列节次/时间收起（宽度与透明度过渡）
 * - **已上完**：整卡置灰 + 右端「已下课」
 *
 * 形态切换全部走 animate*（底色 / 左缘竖条 / 左列宽度 / 展开区高度），焦点在课程间
 * 转移时不硬跳。点卡片弹只读详情（编辑/删除是详情里的二级动作，与课表页同口径）。
 */
@Composable
private fun TodayCourseCard(
    course: Course,
    slots: List<TimeSlot>,
    textbookTitle: List<String>?,
    /** 左列（节次 + 时间）宽度：由 [rememberSectionColumnWidth] 按当天最宽的节次标签实测取齐 */
    sectionColumnWidth: Dp,
    ongoing: Boolean,
    isNext: Boolean,
    done: Boolean,
    countdown: String?,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    val accent = courseColor(course.colorIndex)
    val focused = ongoing || isNext
    val haptics = rememberAppHaptics()
    val apple = LocalAppleStyle.current
    val cardSurface = MaterialTheme.colorScheme.surface
    val cardShape = if (apple) AppleStyle.CardShape else AppCardDefaults.Shape

    val background by animateColorAsState(
        targetValue = if (apple) {
            when {
                focused -> lerp(cardSurface, primary, 0.12f)
                done -> lerp(cardSurface, onSurface, 0.05f)
                else -> cardSurface
            }
        } else {
            when {
                focused -> primary.copy(alpha = 0.08f)
                done -> onSurface.copy(alpha = 0.04f)
                else -> accent.copy(alpha = 0.16f)
            }
        },
        animationSpec = Motion.page(),
        label = "todayCourseBg",
    )
    // 已上完：整卡内容淡出（底色另算）
    val faded by animateFloatAsState(
        targetValue = if (done) 0.55f else 1f,
        animationSpec = Motion.page(),
        label = "todayCourseFaded",
    )
    // 默认主题：焦点态才显示左缘主色竖条（透明度过渡）
    val barAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = Motion.page(),
        label = "todayCourseBarAlpha",
    )
    // 苹果主题：左缘色条始终显示，课程色标识课程，焦点态切主色，已上完淡出
    val barColor by animateColorAsState(
        targetValue = when {
            focused -> primary
            done -> onSurface.copy(alpha = 0.22f)
            else -> accent
        },
        animationSpec = Motion.page(),
        label = "todayCourseBar",
    )
    // 左列（节次 + 时间）：焦点态宽度收成 0、内容淡出。宽度按实测的最宽节次标签取齐，
    // 不写死——写死时「3-4 节」右侧会空出一大截（2026-10-13 真机反馈）
    //
    // **这条仍是布局动画**（`animateDpAsState` 逐帧改左列宽、每一帧都要重新测量这张卡）：
    // 2026-11-06 只把时长归并到 [Motion.page]，没有顺手换成 `graphicsLayer` 缩放——那会把
    // 「文字换行位置随宽度走」变成「整块被拉伸」，是观感重构，得单独排、单独验。
    val leftWidth by animateDpAsState(
        targetValue = if (focused) 0.dp else sectionColumnWidth,
        animationSpec = Motion.page(),
        label = "todayCourseLeftWidth",
    )
    val leftAlpha by animateFloatAsState(
        targetValue = if (focused) 0f else 1f,
        animationSpec = Motion.reveal(),
        label = "todayCourseLeftAlpha",
    )
    val textbook = textbookTitlesLine(textbookTitle.orEmpty())
    val meta = placeTeacherLine(course)
    val remark = remarkPreview(course.remark)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = if (apple) 5.dp else 4.dp)
            .clip(cardShape)
            .background(background)
            // 左缘竖条用绘制而不是子节点：无界高度下 fillMaxHeight 是 no-op，
            // 而 IntrinsicSize.Min 与 AnimatedVisibility 的固有尺寸测量不兼容，故画出来。
            .drawBehind {
                if (apple) {
                    val inset = 13.dp.toPx()
                    val barWidth = 4.dp.toPx()
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(0f, inset),
                        size = Size(barWidth, (size.height - inset * 2).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(barWidth / 2f),
                    )
                } else if (barAlpha > 0f) {
                    val inset = 11.dp.toPx()
                    drawRect(
                        color = primary.copy(alpha = barAlpha),
                        topLeft = Offset(0f, inset),
                        size = Size(3.dp.toPx(), (size.height - inset * 2).coerceAtLeast(0f)),
                    )
                }
            }
            .clickable(onClickLabel = "查看课程") {
                haptics.tap()
                onClick()
            }
            // 苹果风内缩 16/13dp；默认主题保持原 14/11dp。
            .padding(
                horizontal = if (apple) 16.dp else 14.dp,
                vertical = if (apple) 13.dp else 11.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左列：节次 + 起始时刻。焦点态宽度收成 0（外框裁剪，内容不压缩）
        Box(
            modifier = Modifier
                .width(leftWidth)
                .clipToBounds(),
        ) {
            Column(
                modifier = Modifier
                    .width(sectionColumnWidth)
                    .alpha(leftAlpha),
            ) {
                Text(
                    text = sectionShortLabel(course),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = clockOf(slots, course),
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface.copy(alpha = 0.5f),
                    maxLines = 1,
                )
            }
        }
        // 竖分隔：焦点态淡出并让位
        if (leftWidth > 0.dp) {
            Box(
                Modifier
                    .width(1.dp)
                    .height(38.dp)
                    .alpha(leftAlpha)
                    .background(onSurface.copy(alpha = 0.12f)),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .alpha(faded),
        ) {
            // 状态行（仅焦点态）：正在上课 / 下一节 + 倒计时
            AnimatedVisibility(
                visible = focused,
                enter = expandVertically(Motion.page()) + fadeIn(Motion.page()),
                exit = shrinkVertically(Motion.pageExit()) + fadeOut(Motion.state()),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = (if (ongoing) "正在上课" else "下一节") + " · " + sectionRange(course),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                    )
                    if (countdown != null) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = countdown,
                            style = MaterialTheme.typography.labelMedium,
                            color = primary,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                        )
                    }
                }
            }
            // 课名 + 教材名（DESIGN §4.31）：教材名挂在课名**右边**同一行，不再另起一行抬卡高。
            // 课名先量（优先保完整、最长两行），教材名吃余量、不够省略号
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = course.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = onSurface,
                )
                if (textbook != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = textbook,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            // meta 行（地点·教师）+ 备注预览（贴卡片右下角）；左列已单列时刻，这里不再重复时间段
            if (meta.isNotBlank() || remark != null) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = onSurface.copy(alpha = 0.68f),
                        )
                    }
                    if (remark != null) {
                        Text(
                            text = remark,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = onSurface.copy(alpha = 0.45f),
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp),
                        )
                    }
                }
            }
            // 进度条（仅正在上）
            AnimatedVisibility(
                visible = ongoing && progress != null,
                enter = expandVertically(Motion.page()) + fadeIn(Motion.page()),
                exit = shrinkVertically(Motion.pageExit()) + fadeOut(Motion.state()),
            ) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    ProgressBar(progress ?: 0f)
                }
            }
        }
        // 「已下课」标签（仅已上完）
        if (done) {
            Text(
                text = "已下课",
                style = MaterialTheme.typography.labelSmall,
                color = onSurface.copy(alpha = 0.4f),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(start = 8.dp),
            )
        }
    }
}

/** 自绘进度条：不引 M3 的 LinearProgressIndicator，免去两端圆角/端点圆点的版本差异。 */
@Composable
private fun ProgressBar(progress: Float) {
    val primary = MaterialTheme.colorScheme.primary
    val fraction = progress.coerceIn(0f, 1f)
    // 进度值每 30 秒 tick 才更新一次：直接换宽度会是一格一跳，走 Motion.page 平滑推进
    // （与进行中服务卡的进度条同一口径；低频数值不做 crossfade）。
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = Motion.page(),
        label = "todayCourseProgress",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(primary.copy(alpha = 0.18f)),
    ) {
        if (animated > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(primary),
            )
        }
    }
}

/**
 * 今天结束后的落点：上完课 / 本来就没课。
 *
 * 2026-09-22 由「居中两行裸文字」改卡片：居中块与下方课程卡的左缘互不相干，
 * 页面顶部看着像一句留言而不是一屏内容。现在与课程行同宽同左缘，图标交代语义。
 * 2026-10-20 收成单行：标题 + 右侧「共 N 节」，不再占两行高度。
 */
@Composable
private fun DoneBlock(state: TodayState) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    AppCardRow(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        AppIcon(
            imageVector = if (state.todayAllDone) {
                HugeIcons.CheckmarkCircle02
            } else {
                HugeIcons.CalendarOff
            },
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(22.dp),
            size = 22.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (state.todayAllDone) "今天的课都上完了" else "今天没有课",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (state.todayAllDone) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "共 ${state.todayTotal} 节",
                style = MaterialTheme.typography.labelMedium,
                color = onSurface.copy(alpha = 0.55f),
                maxLines = 1,
            )
        }
    }
}

/**
 * 明日预告。只在 [TodayState.tomorrowVisible]（今天已无待上课程）时渲染，
 * 用与今天相同的行组件，保证「明天也是课表」而不是另一套排版。
 */
@Composable
private fun TomorrowBlock(
    state: TodayState,
    textbookTitles: Map<String, List<String>>,
    onOpenCourse: (Course) -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val sectionColumnWidth = rememberSectionColumnWidth(state.tomorrowCourses)

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "明天 · 周${dayLabel(state.tomorrowDay)}",
            trailing = if (state.tomorrowCourses.isEmpty()) {
                "没有课"
            } else {
                "${state.tomorrowCourses.size} 节"
            },
        )
        if (state.tomorrowCourses.isEmpty()) {
            // 标题行已交代「没有课」，这里只补一句收尾，不再复述一遍
            Text(
                text = "可以放松一下",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            return@Column
        }
        // 课程行自带 vertical 4dp 外间距，这里不再叠一层。明天用与今天同一张卡
        // （非焦点、非已上完形态）：左列节次/时间 + 课名 + 地点·教师
        state.tomorrowCourses.forEach { course ->
            TodayCourseCard(
                course = course,
                slots = state.slots,
                textbookTitle = textbookTitles[course.name],
                sectionColumnWidth = sectionColumnWidth,
                ongoing = false,
                isNext = false,
                done = false,
                countdown = null,
                progress = null,
                onClick = { onOpenCourse(course) },
            )
        }
    }
}

// monthDayFmt 已收拢为 domain/TodayFormat.kt 的 MONTH_DAY_FORMAT（与调课页共用）
/**
 * 今日页下拉刷新阈值（2026-09-23）。M3 默认 `PullToRefreshDefaults.PositionalThreshold` 是 80dp，
 * 而 `PullToRefreshModifierNode` 里计入拖动的只有实际位移的一半
 * （`adjustedDistancePulled = distancePulled * DragMultiplier`，`DragMultiplier = 0.5f`），
 * 也就是真拖 160dp 才触发。今日页顶部可拖空间比消费流水页的列表短，收到 56dp（真拖 112dp）。
 * modifier 的 threshold 与 `PullToRefreshDefaults.Indicator` 的 threshold **必须同值**：
 * 前者决定松手触发点，后者决定图标滑出的落位，写岔了会出现「图标到位了却没刷新」。
 */
private val TodayPullRefreshThreshold = 56.dp

/**
 * 今日页进行中服务卡的还车确认弹窗：规格与文案的唯一出处仍是
 * `KvcxRideController.kvcxConfirmDialog`（`KvcxAction.RETURN` 档），这里只做排版。
 *
 * 排版走 [AppConfirmDialog]（`ui/common/ConfirmDialog.kt`）：窗口淡入、长文滚动、危险色
 * 三件事只该有一份实现，本文件不再自己拼 `AlertDialog`。
 *
 * 与骑行页那份（`ui/ebike/RideScreen.kt` 里的 `KvcxConfirmDialog`）的**唯一差异**：
 * 这里没有「以后开锁不再确认」勾选。那个勾选只对开锁有意义（`skipNextTime` 记的是
 * 「开锁免确认」），而今日页这张卡只会弹还车确认——**别为了「三处统一」把勾选搬过来**：
 * 还车是花钱那一刻，一次性跳过等于把这次确认永久关掉。
 */
@Composable
private fun KvcxConfirmAlertDialog(
    action: KvcxAction,
    carLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dialog = kvcxConfirmDialog(action, carLabel) ?: return
    AppConfirmDialog(
        title = dialog.title,
        confirmLabel = dialog.confirmLabel,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        // 还车是花钱那一刻：确认键用错误色，与骑行页同一口径
        danger = true,
    ) {
        // 正文是编号要点。滚动与最大高度已由 AppConfirmDialog 的正文槽套好，
        // 这里**不要再包一层 `verticalScroll`**（嵌套滚动会让长文只滚一小段就停）。
        dialog.points.forEachIndexed { index, point ->
            Row(modifier = Modifier.padding(bottom = 8.dp)) {
                Text(
                    text = "${index + 1}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.width(20.dp),
                )
                Text(text = point, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
