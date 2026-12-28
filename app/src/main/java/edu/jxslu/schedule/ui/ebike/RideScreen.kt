package edu.jxslu.schedule.ui.ebike
import edu.jxslu.schedule.ui.common.AppTopBar

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import edu.jxslu.schedule.ui.common.AppCheckbox as Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.SubpageActivity
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.domain.BikeNearby
import edu.jxslu.schedule.domain.EbikeFreeRide
import edu.jxslu.schedule.domain.EbikeQr
import edu.jxslu.schedule.domain.EbikeRemoteRide
import edu.jxslu.schedule.domain.EbikeRideCard
import edu.jxslu.schedule.domain.EbikeUseMode
import edu.jxslu.schedule.domain.GcjPoint
import edu.jxslu.schedule.domain.KqcxAuth
import edu.jxslu.schedule.domain.capabilities
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppHaptics
import edu.jxslu.schedule.ui.common.AppInfoDialog
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppPermissions
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import edu.jxslu.schedule.ui.common.postNotice
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.semanticColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ChevronDown
import me.rerere.hugeicons.stroke.Crosshair
import me.rerere.hugeicons.stroke.Lock
import me.rerere.hugeicons.stroke.MapsLocation02
import me.rerere.hugeicons.stroke.Settings01

/**
 * 快趣出行页的三种状态（DESIGN §3.9）。
 *
 * 三态是**同一个页面在变形**，不是三次跳转：地图始终在上面，底部动作条换内容。
 * 状态由数据推导，不另存一份可变状态（推导见 [RideScreen] 里的 `phase`）——
 * 多一份状态就多一个能和真值不一致的地方。
 *
 * 「选中某辆车」「选中某个停车点」不在三态里：它们只是**找车态的两种形态**
 * （动作条换成车辆卡 / 停车点卡），换的是内容不是页面。
 */
internal enum class RidePhase { Finding, Riding, Settled }

/**
 * 快趣出行页（DESIGN §3.9，唯一主页）。
 *
 * 结构（自下而上）：**页面底部常驻块**（动作区 [RideActionArea] + 免责那一行，高度由内容决定）
 * → **车辆面板** [RideBikePanel]（可拖高度、只装列表）→ 地图（吃掉剩下的空间，右上两枚浮钮）。
 * 两种使用方式共用同一套结构，模式只决定主动作是什么（`EbikeUseMode.capabilities()` 唯一判据）。
 *
 * **2026-10-01 收口**：动作区原来钉在面板的 footer 槽里，而面板是定高、动作区是变高——
 * 骑行态的仪表盘一长，最矮的档位就装不下（把手 + 仪表盘 + 免责超过面板高度），
 * 底部按钮被面板圆角裁掉。现在动作区在面板**之外**，面板的高度全部归列表。
 * 面板高度上限由「面板 + 常驻块」合计占窗口的比例算出：地图始终留三成。
 *
 * 找车态的动作区只有一枚主动作（内容随模式与"码是否已生成"翻面）+ 车辆卡；
 * 骑行 / 结算是仪表盘与结算卡。点地图上的数字 = 展开列表里对应那张停车点卡，
 * 点列表里的车 = 浮出车辆卡，两者都不另起浮层。
 *
 * 使用方式的切换入口是标题栏那枚常驻 chip（[RideModeChip]）——一个决定主动作是什么的开关，
 * 放在常驻位置才稳；**骑行中禁用**（切换会让在案订单从界面消失）。
 *
 * 用车动作全部走 [BikeMapViewModel.kvcx]（唯一一份编排，四道闸只有那一处）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideScreen(
    onBack: () -> Unit = {},
    /**
     * 带车号进页（侧栏「扫一扫」扫到车身码）：第一笔查询结果里找到就高亮并定位，
     * 并**在确认这辆车可用后自动走开锁的同一套闸**（见 `autoUnlockRequest`）。
     * 不轮询——找不到就等用户下一次动作。
     */
    initialFocusCarNum: String? = null,
    viewModel: BikeMapViewModel = viewModel(
        factory = BikeMapViewModel.Factory(
            Graph.kqcxBikeClient(LocalContext.current),
            Graph.displayPrefs(LocalContext.current),
        ),
    ),
    /** 出码与计时归它管（生成 / 保存 / 焚码 / 免费时长计时的口径都在那边）。 */
    ebikeViewModel: EbikeViewModel = viewModel(
        factory = EbikeViewModel.Factory(Graph.displayPrefs(LocalContext.current)),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by ebikeViewModel.ebikePrefs.collectAsStateWithLifecycle()
    val ebikeState by ebikeViewModel.uiState.collectAsStateWithLifecycle()
    val kvcxState by viewModel.kvcx.state.collectAsStateWithLifecycle()
    val kvcxLoggedIn by viewModel.kvcx.loggedIn.collectAsStateWithLifecycle()
    val useMode by viewModel.useMode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    /** 开锁前骑行卡提醒的「今日不再提醒」日期读在这里（行为判定读原始值，不读页面快照）。 */
    val cardPrefs = remember(context) { Graph.displayPrefs(context) }
    val scheme = MaterialTheme.colorScheme
    val semantic = MaterialTheme.semanticColors
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val density = LocalDensity.current.density

    // 能力矩阵（唯一判据）：本页能做什么只看这几个布尔量，页面里不另写 if
    val caps = useMode.capabilities(loggedIn = kvcxLoggedIn, hasRide = kvcxState.ride != null)
    // 一处收口：小程序方式下不认内存里残留的快趣订单
    val ride = if (caps.inAppRide) kvcxState.ride else null
    // 倒计时只看「有没有在案计时」，不被提醒开关藏住（DESIGN §3.9 红线）
    var timerExpired by remember(prefs.rideStartAt) { mutableStateOf(false) }
    val timerActive = !timerExpired &&
        EbikeFreeRide.isActive(prefs.rideStartAt, System.currentTimeMillis())
    val riding = ride != null || timerActive
    // 结算卡只属于账号方式（小程序方式没有本机还车这个动作）
    val rawSummary = if (caps.inAppRide) kvcxState.returnSummary else null
    /**
     * 结算卡 8 秒自动「继续找车」（2026-10-31 用户要求）：用户主动点过「重新使用该车 /
     * 去微信结清」后置 true，本次结果卡不再自动收尾——正在决策 / 正在付款，不该把卡片抽走。
     * 按 `returnSummaryAt` 重置：新的一单还车后重新计时。
     */
    var settleAutoCancelled by remember(kvcxState.returnSummaryAt) { mutableStateOf(false) }
    /**
     * 官方地图 SDK 本次会话不可用、已降级成栅格（2026-11-17）：只用于地图角上那行说明。
     * 按 `amapChoice` 重置——用户在设置里关掉再打开要能重新试一次，提示条也得跟着消失。
     */
    var mapFallback by remember(prefs.amapChoice) { mutableStateOf(false) }
    /**
     * 结算卡的 8 秒只数**看得见**的时间（2026-11-19）：切后台 / 熄屏那段不算。
     *
     * 旧口径是墙上时钟——刚还完车去看了眼微信，回来卡片已经被收走，金额都没看到。
     * 做法是把后台时长加回截止时刻（下游的卡片过期判定、倒计时标签、自动收尾全部按这一个
     * deadline 算，不改它们的口径）；单次最多补 [SETTLE_PAUSE_CREDIT_MAX_MS]，离开太久
     * 回来就当它已经过期，不会让一张旧结算卡无限期挂在屏幕上。
     */
    var settlePausedMs by remember(kvcxState.returnSummaryAt) { mutableStateOf(0L) }
    var settlePausedAt by remember(kvcxState.returnSummaryAt) { mutableStateOf(0L) }
    // 过期的结算卡不再渲染（离开页面很久再回来不闪一帧）；主动点过上面两个动作则保留
    val summaryExpired = rawSummary != null && kvcxState.returnSummaryAt > 0L &&
        System.currentTimeMillis() >=
        kvcxState.returnSummaryAt + SettleAutoContinueMillis + settlePausedMs
    val summary = rawSummary.takeUnless { !settleAutoCancelled && summaryExpired }
    // 倒计时截止时刻（0 = 不自动收尾）：从控制器里的结果卡出现时刻起算，跨页面重建不重来
    val settleDeadlineAt = if (summary != null && !settleAutoCancelled &&
        kvcxState.returnSummaryAt > 0L
    ) {
        kvcxState.returnSummaryAt + SettleAutoContinueMillis + settlePausedMs
    } else {
        0L
    }
    // 手里有没有一张能用的码：小程序方式的主动作在"有码"之后翻面
    val hasCode = ebikeState.generatedBikeId != null && ebikeState.generatedBitmap != null
    /**
     * 头行要不要摆「按车号」。
     *
     * 小程序方式没出码时，主动作本身就是「按车号生成乘车码」，再摆一枚是重复
     * （2026-09-30 用户口径「小程序方式不需要重复的图标」）；其余情况摆在这里，
     * 带文字，比旧版地图左下角那枚没有文字的圆形图标好认。
     */
    val showCarNumberEntry = !(caps.wechatScan && !hasCode)

    /** 选中车辆后动作区换成车辆卡（[RideActionArea] 的一种形态）；null = 不显示。 */
    var pickedCar by remember { mutableStateOf<String?>(null) }
    /**
     * 「继续找车」的收尾（手动按钮与 8 秒自动收尾共用，2026-10-31）：清结算卡、收起车辆卡，
     * 再刷新列表——列表还停在骑前那批快照，刚还的这辆车可能仍按「可用」挂在旧位置上。
     */
    val continueFinding: () -> Unit = {
        pickedCar = null
        viewModel.kvcx.dismissReturnSummary()
        viewModel.refresh()
    }
    // 结算卡 8 秒自动「继续找车」：倒计时基准在控制器里（`returnSummaryAt`），离开页面再
    // 回来不重新计时；到点走与手动按钮同一条收尾。用户主动点过「重新使用该车 / 去微信结清」
    // 就跳过（`settleAutoCancelled`），把卡片留给正在进行的动作 / 付款。
    // **只在页面可见时收尾**（2026-11-19）：后台把卡片收掉，用户回来就只剩「结算卡没了、
    // 金额也没看到」。`settlePausedMs` 进 key：从后台回来时按新的截止时刻重算。
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(kvcxState.returnSummaryAt, rawSummary != null, settlePausedMs) {
        val summaryAt = kvcxState.returnSummaryAt
        if (rawSummary == null || summaryAt <= 0L) return@LaunchedEffect
        val remain = summaryAt + SettleAutoContinueMillis + settlePausedMs -
            System.currentTimeMillis()
        if (remain > 0L) delay(remain)
        if (settleAutoCancelled) return@LaunchedEffect
        // 到点时若正退在后台（灭屏 / 切走），等回前台再收——后台收卡用户什么都没看到
        while (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            delay(500)
        }
        if (settleAutoCancelled) return@LaunchedEffect
        continueFinding()
    }
    /**
     * 想让哪辆车出码（车号）；车号面板里按它对齐二维码。
     *
     * 存"想要的车号"而不是一个布尔量：生成是异步的（zxing 渲染在位图线程），
     * 布尔量会在码还没出来时就铺一个空框；按车号对齐就只在真出好了才铺。
     */
    var qrRequest by remember { mutableStateOf<String?>(null) }
    var showCarNumberSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showEndTimerConfirm by remember { mutableStateOf(false) }
    /**
     * 待确认的写操作与它针对的车号（开锁用；其余动作不需要车号）。
     *
     * 故意用**裸 state 对象**（不在本函数体里 `by` 读它）：读的位置决定重组范围，读在这里
     * 就会让开关弹窗重组整页——见 [KvcxConfirmHost] 的注释。
     */
    val pendingAction = remember { mutableStateOf<Pair<KvcxAction, String?>?>(null) }
    /**
     * 待确认的「没有可用骑行卡」提醒（2026-10-22，**独立于上面的二次确认闸**）。
     *
     * 与 `pendingAction` 一样是裸 state 对象、读在 [UnlockCardGateHost] 里：读在本函数体
     * 会让开关弹窗重组整页（连带地图）。
     */
    val cardGate = remember { mutableStateOf<UnlockCardGate?>(null) }
    /**
     * 扫码识别出的车**确认可用**后的自动开锁请求（车号）：事件流写入、下面那条 keyed effect 执行。
     *
     * 走这一步而不是在事件收集里直接发：事件收集跑在 `LaunchedEffect(Unit)` 里，闭包是
     * **首次组合**那一份（`prefs.unlockConfirm` 停在 DataStore 默认值），用户关掉的
     * 「开锁前确认」会被忽略；keyed effect 每次重新起协程，拿的是最新闭包。
     */
    var autoUnlockRequest by remember { mutableStateOf<String?>(null) }
    /**
     * 本次进页是否已经为「带车号进页」发起过自动开锁（`rememberSaveable`：跨转屏 / 重建保留）。
     *
     * `LaunchedEffect(initialFocusCarNum)` 在 Activity 重建（转屏 / 改字号 / 深色切换 /
     * 进程恢复）时会**重跑**；不设这道闸，它会再解析一次可用性、再发一次 `AutoUnlockReady`
     * ——那等于对同一次扫码**重发一次开锁**（写操作零自动重试的红线）。骑行页自己那枚
     * 「扫车身码」不经过这个 effect（ActivityResult 回调不会因重建重放），无需这道闸。
     */
    var autoUnlockArmed by rememberSaveable { mutableStateOf(false) }
    /**
     * 远程用车提醒弹窗（2026-10-24，每 20 次一次、只提醒不阻断；口径见 [EbikeRemoteRide]）。
     * 两个触发源汇到同一枚状态：账号方式 = 控制器的提醒事件流（开启成功当场弹）；
     * 小程序方式 = ON_RESUME 消费 DataStore 的待提醒标记（跳微信时不打断，回 App 再弹）。
     * 文案里的计数一并保存（跨重建弹窗还开着时数字不能变成 0）。
     */
    var showRemoteRideNotice by rememberSaveable { mutableStateOf(false) }
    var remoteNoticeCount by rememberSaveable { mutableStateOf(0) }

    val phase = when {
        summary != null -> RidePhase.Settled
        riding -> RidePhase.Riding
        else -> RidePhase.Finding
    }
    /**
     * 在骑这辆车的坐标（GCJ-02）：优先订单快照里的实时坐标，其次开锁那一刻附近查询里的
     * 同一辆车。只用于判断"人是不是就在车边"（镜头是否跟随）；「我的车」标记始终画在
     * 这个坐标上，不跟用户走。
     */
    val rideBikePos = remember(ride, state.bikes, state.highlightedCar) {
        rideBikePosition(ride, state)
    }
    /**
     * 骑行开始时镜头是否已经跟随用户（2026-10-19 修订）。
     *
     * 只控制**镜头**；「我的车」标记始终画在车辆自己的坐标上（用户 2026-10-19 报
     * 「开锁时车标跳到我的位置、锁车后才回准确位置」）。开锁时人就在车边才打开跟随；
     * 远程开锁后走过去，也在这个 false→true 的转折点打开。新订单 / 还车后重新判定。
     *
     * 用 `rememberSaveable(ride?.carNum)` 而不是普通 `remember`：转屏 / 改字号 / 深色切换
     * 会重建 Activity，普通 `remember` 会把闩丢掉；重建时若订单坐标是开锁前的旧值，
     * 「人已经骑走」会被误判成「远程开锁」，镜头跟随会重新判定。按车号做输入，
     * 换车 / 还车后仍会自动重判。
     */
    var rideCameraFollowArmed by rememberSaveable(ride?.carNum) { mutableStateOf(false) }
    /**
     * 最近一次拿到的车辆坐标：骑行中列表换批（刷新 / 拖动停稳）后同一辆车可能不在新结果里，
     * 订单快照又可能缺 `lat/lng`——留一份最后已知坐标，车标不会凭空消失。
     */
    var lastRideBikePos by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(ride?.carNum) {
        // 换新车才作废上一辆的坐标；还车（carNum → null）保留——结算期间地图还要标注
        // 这辆车（2026-10-24 用户要求），点「继续找车」回到找车态时不再画（marker 按
        // phase 分流，见 rideMarkerPos），这份兜底就静默留着，下一辆开锁时作废
        if (ride?.carNum != null) lastRideBikePos = null
    }
    val rideBike = rideBikePos ?: lastRideBikePos
    LaunchedEffect(rideBike) {
        if (rideBike != null) lastRideBikePos = rideBike
    }
    /**
     * 人是否已经在车边（100 米内）：由 ViewModel 用**实时蓝点**算（2026-12-11）。
     *
     * 页面上的 `state.userLat` 只是最近一次一次性定位的落点，骑行中走到车边那个转折靠它
     * 判不出来；`rideNearUser` 只在跨过这个距离时翻一次，不会让页面每 2 秒重组。
     */
    val rideNearUser by viewModel.rideNearUser.collectAsStateWithLifecycle()
    LaunchedEffect(ride?.carNum, ride?.locked, rideNearUser) {
        if (rideCameraFollowArmed || ride?.locked != false) return@LaunchedEffect
        if (rideBike == null || !rideNearUser) return@LaunchedEffect
        rideCameraFollowArmed = true
        // 远程开锁后走到车边：从这里开始镜头跟着用户（phase 那一次按"人还不在车边"
        // 没打开跟随）。只在这个 false → true 的转折点触发，用户之后拖图仍能退出跟随。
        if (phase == RidePhase.Riding) viewModel.startFollowing()
    }
    /**
     * 列表与地图要不要换成还车点（2026-10-01 第二次修订）。
     *
     * 骑行态优先给还车点：那一刻用户要找的是"停哪儿"。**两档都适用**——图层接口不需要
     * 凭证（见 `KvcxSessionRepository.queryZones`），小程序方式也拉得到，不再按使用方式分。
     *
     * 判据里带 `parkSpots` 非空：这一带没有还车点数据、或图层还没回来时，地图与列表
     * **一起**留在车上（两者共用这一个布尔量），不至于出现"空地图 + 一屏没有数据"
     * ——用户点完「打开微信扫一扫」回来那样就像走错了页。
     */
    val showSpots = phase == RidePhase.Riding && state.zones.parkSpots.isNotEmpty()

    // 骑行中禁切模式，切完也不该留着上一档的临时状态（选中车 / 打开的出码面板）
    LaunchedEffect(useMode) {
        pickedCar = null
        qrRequest = null
        showCarNumberSheet = false
    }
    // 进入骑行态就收起找车态那些临时形态
    LaunchedEffect(phase) {
        if (phase != RidePhase.Finding) {
            pickedCar = null
            showCarNumberSheet = false
        }
        // 骑行开始的镜头口径（2026-10-19 修订）：**人就在车边才跟随**。从一个地方骑到
        // 另一个地方时镜头要跟着走；但在地图上远程开锁几百米外的车时，把镜头拽回人身上
        // 是错的（用户报「点了很远的车开锁，视角却回到我的位置」）。位置还没齐时不动跟随，
        // 等连续定位与车标判定各自到位。
        // 骑行中用户仍可单指拖图退出跟随；phase 不变，这条 effect 不会把视野反复拽回来。
        if (phase == RidePhase.Riding) {
            when {
                // 小程序方式只有计时、没有本机订单：无从判断"人车距离"，照旧跟随
                ride == null -> viewModel.startFollowing()
                // 实时判定（2026-12-11）：`state.userLat` 是一次性落点，判不了"人已经走到车边"
                rideNearUser -> viewModel.startFollowing()
                // 车在远处：远程开锁不把镜头拽回人身上（用户 2026-10-19 报过）
                rideBike != null -> viewModel.stopFollowing()
            }
        }
    }

    // ── 权限与动作 ──
    // 写操作要定位（快趣按位置校验）：未授权先申请，授权后用户再点一次
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        if (!BikeLocator.hasPermission(context)) {
            showNotice(scope, snackbar, "没有定位权限，快趣无法校验位置", NoticeTone.Warning)
        }
    }
    /**
     * 真正发开锁指令（四道闸都过完之后）：[KvcxAction.UNLOCK] 两段式建单、
     * [KvcxAction.DIRECT_UNLOCK] 完整开锁。其它动作到不了这里。
     */
    val performUnlockNow: (KvcxAction, String) -> Unit = { action, carNum ->
        when (action) {
            KvcxAction.UNLOCK -> viewModel.kvcx.unlock(carNum, sendUnlock = false)
            KvcxAction.DIRECT_UNLOCK -> viewModel.kvcx.unlock(carNum, sendUnlock = true)
            else -> Unit
        }
    }
    /**
     * 开锁前查一次骑行卡（[EbikeRideCard]）：要提醒就返回正文，否则 null。
     *
     * **今日不再提醒先挡在查询之前**；查询失败 / 超时（`rideCardCoupons` 返回 null）一律
     * 按"不确定"放行——读接口不该把用户挡在车外。有可用卡时 `warningText` 返回 null。
     */
    suspend fun unlockCardWarning(): String? {
        val now = System.currentTimeMillis()
        val muted = runCatching { cardPrefs.ebikeNoCardNoticeDate.first() }.getOrDefault("")
        if (muted.isNotEmpty() && muted == EbikeRideCard.dayKey(now)) return null
        val coupons = viewModel.kvcx.rideCardCoupons(now) ?: return null
        return EbikeRideCard.warningText(coupons, now)
    }
    /**
     * 卡券闸 + 真正开锁：**独立于二次确认闸**（2026-10-22 用户口径）。
     *
     * 调用点只有两处：用户关掉「开锁前确认」时的直发路径，以及既有确认弹窗点确认之后。
     * 卡券快照在进页时已预热（`warmRideCard`），这里通常直接读缓存、不增加等待；
     * 缓存过期时最多等 [RIDE_CARD_WAIT_MS]。没有可用卡时再弹一次「确认要开车吗」，
     * 确认后才真正建单。
     */
    val gateThenUnlock: (KvcxAction, String) -> Unit = { action, carNum ->
        scope.launch {
            val warning = unlockCardWarning()
            if (warning != null) {
                cardGate.value = UnlockCardGate(action, carNum, warning)
            } else {
                performUnlockNow(action, carNum)
            }
        }
    }
    val requestKvcxAction: (KvcxAction, String?) -> Unit = { action, carNum ->
        haptics.tap()
        when {
            !BikeLocator.hasPermission(context) -> {
                locationPermissionLauncher.launch(AppPermissions.location.toTypedArray())
                showNotice(scope, snackbar, "本机用车需要定位权限（快趣按位置校验）", NoticeTone.Warning)
            }
            // 临时锁车免二次确认：订单与计费继续、随时可再解锁
            action == KvcxAction.LOCK -> {
                viewModel.cancelQueriesForRideAction()
                viewModel.kvcx.tempLock()
            }
            action == KvcxAction.RESUME -> {
                viewModel.cancelQueriesForRideAction()
                viewModel.kvcx.resumeRide()
            }
            // 开锁 / 完整开锁：确认闸按用户偏好（两个入口同一口径，见 [kvcxNeedsConfirm]），
            // 出来之后再走独立的卡券闸（见 [gateThenUnlock]）
            action == KvcxAction.UNLOCK || action == KvcxAction.DIRECT_UNLOCK -> {
                carNum?.let { car ->
                    if (!kvcxNeedsConfirm(action, prefs.unlockConfirm)) {
                        // 用户在开锁弹窗勾过「不再提醒」（或关了设置里的开关）：直接发指令。
                        // 这是四道闸里唯一允许用户自己关的一道，定位前置照旧在前面挡着；
                        // 免确认的后果（按一下就开始计费）在勾选那一刻已经写明。
                        viewModel.cancelQueriesForRideAction()
                        gateThenUnlock(action, car)
                    } else {
                        pendingAction.value = action to car
                    }
                }
            }
            else -> pendingAction.value = action to carNum
        }
    }
    val withNotificationPermission = rememberNotificationPermissionGate()

    // 内置相机扫车身码（账号方式）：识别后**回填车号 + 换成车辆卡**，并让地图侧在**确认这辆车
    // 可用**后发一次 AutoUnlockReady——开锁仍走同一套闸（二次确认 / 定位前置，见 autoUnlockRequest）
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        val carNum = raw?.let(EbikeQr::parseScannedCarNum)
        when {
            // 内容为空 = **取消**：取景页没扫到就被关掉（返回键 / 手势返回）都落这里。
            // 取消不是失败——报一句「未识别到有效车号」等于每次放弃扫码都挨一次无端报错
            raw == null -> Unit
            // 扫到了、但内容不是车号（名片码 / 小程序码 / 别的链接）：这才是识别失败
            carNum == null ->
                showNotice(scope, snackbar, "未识别到有效车号，请对准车身上的二维码", NoticeTone.Warning)
            else -> {
                haptics.tap()
                ebikeViewModel.onCarInput(carNum)
                // 先不要弹车辆卡：等 focusCar 确认这辆车可用（AutoUnlockReady）再摆卡片。
                // 扫到已出租/维修的车时保持当前页，用户可以直接再点扫一扫，不用先关卡片。
                pickedCar = null
                viewModel.focusCar(carNum, autoUnlock = true)
            }
        }
    }
    val scanBodyCode: () -> Unit = {
        haptics.tap()
        scanLauncher.launch(
            ScanOptions().apply {
                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                setPrompt("对准车身上的二维码")
                setBeepEnabled(false)
                setOrientationLocked(true)
                // 自带的 CaptureActivity 只有取景框 + 提示，没有手电筒与相册入口（扫描窗口见它）
                setCaptureActivity(EbikeScanActivity::class.java)
            },
        )
    }
    // 「生成乘车码」：按输入框里的车号生成一张，好了铺进车号面板（DESIGN §3.9）
    val generateCode: () -> Unit = {
        haptics.tap()
        val car = EbikeQr.resolveCarNum(ebikeState.carInput)
        if (car == null) {
            ebikeViewModel.generate() // 走它自己的行内校验提示
        } else {
            qrRequest = car
            ebikeViewModel.generate()
        }
    }
    // 主动作「打开微信扫一扫」：不要求先出码，拉起微信 + 起免费计时（顺带补存已有的码）
    val wechatScanPlain: () -> Unit = {
        haptics.tap()
        withNotificationPermission {
            ebikeViewModel.onWechatScanClicked()
            openWechatScan(context) { message -> showNotice(scope, snackbar, message) }
        }
    }
    // 停车点卡 / 车辆卡上的「出码」：按这辆车出码并打开面板
    val generateForCar: (String) -> Unit = { carNum ->
        haptics.tap()
        ebikeViewModel.onCarInput(carNum)
        ebikeViewModel.onPickCarNum(carNum)
        qrRequest = EbikeQr.resolveCarNum(carNum)
        showCarNumberSheet = true
    }
    val openAccount: () -> Unit = {
        haptics.tap()
        SubpageActivity.start(context, SubpageScreen.KVCX)
    }
    /**
     * 打开「车号 / 出码」面板：面板头行那枚「按车号」与动作区里同名的那枚共用一个入口。
     * `qrRequest` 清掉 = 面板里不预置哪辆车的码（让用户自己输）。
     */
    val openCarNumberSheet: () -> Unit = {
        haptics.tap()
        qrRequest = null
        showCarNumberSheet = true
    }

    // ── 事件与生命周期 ──
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                // 事件流用 postNotice 单开协程发：收集协程不卡在「等这条提示收场」上，
                // 事件成串来时新的提示才能当场顶掉旧的（见 AppNotice.kt）
                is BikeMapEvent.Notice -> scope.postNotice(snackbar, event.text, event.tone)
                BikeMapEvent.Unlocked -> haptics.success()
                // 扫码确认可用：交给下面那条 keyed effect 走开锁的同一套闸（见 autoUnlockRequest）
                is BikeMapEvent.AutoUnlockReady -> {
                    // 只有确认可用的车才露车辆卡；不可用车不会走到这里。
                    pickedCar = event.carNum
                    autoUnlockRequest = event.carNum
                }
            }
        }
    }
    // 扫码自动开锁：确认可用后才到这一步；只有账号方式 + 已登录 + 无在案订单才发
    // （与「开锁」按钮同一判据 caps.directUnlock——今日页扫一扫在两档下都可能进本页）。
    // 走 DIRECT_UNLOCK 完整开锁（2026-10-21 用户口径：人已站在车边、扫的就是车身码，
    // 保持「扫完即开」；地图远程开锁才走两段式 UNLOCK——只建单、车保持已锁）
    LaunchedEffect(autoUnlockRequest) {
        val carNum = autoUnlockRequest ?: return@LaunchedEffect
        autoUnlockRequest = null
        if (caps.directUnlock) requestKvcxAction(KvcxAction.DIRECT_UNLOCK, carNum)
    }
    // 开锁前卡券检查的**预热**（2026-10-22）：账号方式、已登录且当前没有在案订单时，
    // 进页顺手查一次卡券（控制器内 10 分钟缓存），点「开启」时就不必再等一个往返。
    // 只读、由用户打开页面驱动，不轮询；小程序方式 / 骑行中不查。
    LaunchedEffect(caps.directUnlock) {
        if (caps.directUnlock) viewModel.kvcx.warmRideCard()
    }
    LaunchedEffect(Unit) {
        // 账号方式的远程用车提醒：控制器在两段式「开启」成功且计数达标时发一次（载荷 = 累计次数）
        viewModel.kvcx.remoteRideSignal.collect { count ->
            remoteNoticeCount = count
            showRemoteRideNotice = true
        }
    }
    LaunchedEffect(Unit) {
        ebikeViewModel.events.collect { event ->
            when (event) {
                is EbikeEvent.Notice -> scope.postNotice(snackbar, event.text, event.tone)
            }
        }
    }
    LaunchedEffect(Unit) {
        // 进页核对一次：计时中缺服务/闹钟就补上，过期状态就清干净（幂等）
        EbikeFreeRideReminder.check(context)
        viewModel.queryRideQuietly()
    }
    LaunchedEffect(initialFocusCarNum) {
        val carNum = initialFocusCarNum ?: return@LaunchedEffect
        if (carNum.isBlank()) return@LaunchedEffect
        // 与内置扫车身码同一口径：确认可用后才露车辆卡。
        pickedCar = null
        // 侧栏「扫一扫」扫到车身码进来：与骑行页「扫车身码」同一条路——
        // 确认这辆车可用后自动走开锁的同一套闸（见 autoUnlockRequest）。
        // 定位 / 高亮每次重建都照跑（一次性动作，重来无害）；**自动开锁只发一次**
        // （见 autoUnlockArmed——重建重跑时不再发，免得对同一次扫码重发一次开锁）
        val armAutoUnlock = !autoUnlockArmed
        autoUnlockArmed = true
        viewModel.setPendingFocusCar(carNum, autoUnlock = armAutoUnlock)
    }
    // 骑行状态在别处（微信 / 桌面）变了：回到本页时不能还是旧值；焚码兜底同口径。
    // `lifecycleOwner` 已在上面的结算卡计时处声明（那里要用 `currentStateFlow`）。
    /**
     * 定位授权态（下方连续定位流的 key）。
     *
     * 声明必须排在那个 ON_RESUME 观察者**之前**：用户从系统设置里补授权限回来时要把这里
     * 翻成 true（2026-11-19 修「设置里授权后蓝点不出现」），观察者得能读到它。
     */
    var locationGranted by remember { mutableStateOf(BikeLocator.hasPermission(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                // 结算卡的 8 秒只数看得见的时间：记下离开前台的时刻，回来看这一段有多长
                Lifecycle.Event.ON_PAUSE -> settlePausedAt = System.currentTimeMillis()

                Lifecycle.Event.ON_RESUME -> {
                    if (settlePausedAt > 0L) {
                        val gap = (System.currentTimeMillis() - settlePausedAt).coerceAtLeast(0L)
                        settlePausedAt = 0L
                        // 离开太久（> 1 分钟）不补：一张旧结算卡不该无限期挂着
                        if (gap <= SETTLE_PAUSE_CREDIT_MAX_MS) settlePausedMs += gap
                    }
                    ebikeViewModel.burnPending()
                    viewModel.queryRideQuietly()
                    // 授权只在两处会变：本页发起的系统权限框（见 locatePermissionLauncher）、
                    // 用户自己进系统设置改的。后者拿不到任何回调，只能回到前台时重读；
                    // 不重读的话 `locationGranted` 一直是 false，连续定位流永远不启动。
                    val granted = BikeLocator.hasPermission(context)
                    if (granted && !locationGranted) {
                        locationGranted = true
                        // 刚授权：顺手取一次定位，把镜头带过去（与点「定位」同一条路，静默）
                        locate(context, viewModel, scope, silent = true, onIssue = {})
                    } else if (!granted && locationGranted) {
                        locationGranted = false
                    }
                    // 小程序方式的远程用车提醒（2026-10-24）：跳微信那一下不打断，标记落盘，
                    // 回 App 在这里消费弹出（读了就清，一次性）。账号方式不走这条（当场已弹），
                    // 标记常态为 false，多查一次无副作用。
                    scope.launch {
                        val pending = runCatching { cardPrefs.ebikeRemoteRidePending.first() }
                            .getOrDefault(false)
                        if (pending) {
                            runCatching { cardPrefs.setEbikeRemoteRidePending(false) }
                            remoteNoticeCount = runCatching { cardPrefs.ebikeRemoteRideCount.first() }
                                .getOrDefault(0)
                            showRemoteRideNotice = true
                        }
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            ebikeViewModel.burnPending()
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 进页定位一次（已授权静默定；没问过且没被拒就申请一次）——与地图页同一套口径。
    // `ebikeLocationAsked` 落 DataStore：系统在用户拒绝两次后静默拒绝，不看这个标记的话
    // 每次进页面都会白申请一次、再弹一句「已拒绝」，那就成了骚扰。
    /**
     * 定位失败的提示。两档「用户自己能改」的失败（权限 / 系统定位总开关）给「去设置」，
     * 按档跳到对应的系统页——**定位总开关不在应用详情页里**（2026-11-21）；其余只报原因。
     */
    val notifyLocateIssue: suspend (LocateResult.Failed) -> Unit = { issue ->
        val outcome = snackbar.showNotice(
            AppNoticeVisuals(
                message = issue.message,
                actionLabel = if (issue.actionable) "去设置" else null,
                tone = NoticeTone.Warning,
            ),
        )
        if (outcome == SnackbarResult.ActionPerformed) {
            if (issue.issue == LocateResult.Issue.ServiceOff) {
                AppPermissions.jumpLocationSettings(context)
            } else {
                AppPermissions.jumpAppDetails(context)
            }
        }
    }
    val locatePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        // 进状态是为了让下面的连续定位流跟着重启：授权后不用等下次进页蓝点就活了
        locationGranted = result.values.any { it }
        if (locationGranted) {
            locate(context, viewModel, scope, silent = false, onIssue = notifyLocateIssue)
        } else {
            showNotice(scope, snackbar, DENIED_HINT, NoticeTone.Warning)
        }
    }
    val prefsStore = remember { Graph.displayPrefs(context) }
    /** 上次把位置落盘的时刻（节流用：定位每两秒来一次，不能每次都写 DataStore）。 */
    val lastLocationPersistAt = remember { longArrayOf(0L) }
    LaunchedEffect(Unit) {
        when {
            BikeLocator.hasPermission(context) ->
                locate(context, viewModel, scope, silent = true, onIssue = notifyLocateIssue)
            !prefsStore.ebikeLocationAsked.first() -> {
                prefsStore.setEbikeLocationAsked(true)
                locatePermissionLauncher.launch(AppPermissions.location.toTypedArray())
            }
            // 问过也被拒过：什么都不做，等用户点「定位」按钮
        }
    }
    // 蓝点实时更新：只挪蓝点与「距你」距离，不移镜头、不重查接口
    // 罗盘朝向（2026-10-08）挂同一段生命周期：只转蓝点上的朝向箭头，同样不移镜头、不重查。
    // 两条流都先发过 BikeCompass / BikeLocator 内部的过滤，到这里频率对地图重绘是安全的
    LaunchedEffect(lifecycleOwner, locationGranted) {
        if (!locationGranted) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                BikeLocator.updates(context).collect { result ->
                    if (result is LocateResult.Ok) {
                        viewModel.onUserLocationChanged(
                            result.lat,
                            result.lng,
                            result.accuracyMeters,
                            // 缓存那条开场读数不当镜头锚点：等实时读数做无条件收敛
                            // （2026-11-19 修「进页视角不在我的位置」）
                            fromCache = result.source == "session",
                        )
                        // 落盘「上次位置」给下次进页面用（60 秒一次足够，定位本身是 ~2 秒一跳）
                        val now = System.currentTimeMillis()
                        if (now - lastLocationPersistAt[0] >= LOCATION_PERSIST_INTERVAL_MS) {
                            lastLocationPersistAt[0] = now
                            scope.launch {
                                runCatching {
                                    prefsStore.setEbikeLastLocation(result.lat, result.lng, now)
                                }
                            }
                        }
                    }
                }
            }
            launch {
                BikeCompass.heading(context).collect { heading ->
                    viewModel.onUserHeadingChanged(heading)
                }
            }
        }
    }

    // 标记配色跟着主题走；只在主题色变化时重算
    val markerColors = remember(scheme.primary, semantic.warning, scheme.outline, scheme.onPrimary, scheme.onSurface) {
        BikeMarkerColors(
            available = scheme.primary.toArgb(),
            lowBattery = semantic.warning.toArgb(),
            unavailable = scheme.outline.toArgb(),
            label = scheme.onPrimary.toArgb(),
            selectedRing = scheme.onSurface.toArgb(),
            userDot = USER_DOT_GREEN.toArgb(),
            userHalo = USER_HALO_GREEN.toArgb(),
            centerMark = CENTER_PIN_BLACK.toArgb(),
            centerGlyph = CENTER_PIN_DOT.toArgb(),
            fenceStroke = Color(0xFF3D8BEF).copy(alpha = 0.85f).toArgb(),
            fenceFill = Color(0xFF64B5F6).copy(alpha = 0.30f).toArgb(),
            rideMarker = scheme.primary.toArgb(),
            rideHalo = scheme.primary.copy(alpha = 0.22f).toArgb(),
            rideGlyph = scheme.onPrimary.toArgb(),
            nogoStroke = Color(0xFF333333).copy(alpha = 0.45f).toArgb(),
            nogoFill = Color(0xFF333333).copy(alpha = 0.22f).toArgb(),
            spotStroke = Color(0xFFD7535D).copy(alpha = 0.9f).toArgb(),
            spotFill = Color(0xFFD7535D).copy(alpha = 0.26f).toArgb(),
            spotBadge = Color(0xFFD7535D).toArgb(),
            spotGlyph = Color(0xFFFFFFFF).toArgb(),
        )
    }
    // 「我的车」坐标口径（2026-10-19 用户修订）：始终画车辆自己的坐标；不再并到蓝点。
    // 旧版在「开锁时人就在车边」后把车标画到用户坐标，用户看到的是开锁瞬间车标跳到
    // 自己位置、锁车后才回准确位置。镜头跟随是另一件事（见上面的 phase effect）。
    /**
     * 地图车标坐标（GCJ-02），按 phase 分流（2026-10-24 用户要求「还车后地图仍标注车辆位置，
     * 点继续用车才回正常界面」）：骑行态 = 订单坐标（缺时兜底最后已知）；**还车结算态 =
     * 结算卡带的坐标**（`KvcxReturnSummary.bikeLat/Lng`，控制器单例、跨页面重建存活；缺失时
     * 兜底最后已知坐标）——点「继续找车」（summary 消失）或新一轮开启成功（ride 接管）才退场；
     * 找车态不画。
     */
    val rideMarkerPos = when {
        ride != null -> rideBike
        summary != null ->
            summary.bikeLat?.let { lat -> summary.bikeLng?.let { lng -> lat to lng } }
                ?: lastRideBikePos
        else -> null
    }
    val rideMarkerLat = rideMarkerPos?.first
    val rideMarkerLng = rideMarkerPos?.second
    /**
     * 页面底部常驻块（动作区 + 免责）的**实时**实测高度（含导航栏内边距）。
     *
     * 只服务两处，且两处的读点都挪到了布局 / 绘制相位（2026-12-11）：① 地图整幅平移的让位量
     * （`graphicsLayer`，图层变换、不 resize）；② Snackbar 与地图浮钮的底距（`offset {}`）。
     *
     * **别在组合期读它**（`padding(bottom = liveBlock.value.dp)` 这种写法）：块高在动作区换
     * 形态时每帧都变，组合期读 = 每帧重组整页 —— 那正是「开锁后骑行卡升起来时卡一下」的来路。
     *
     * **面板上限不再看它**（见 `panelCeil` 那段的注释）：块高随车辆卡 / 骑行卡进出而变，
     * 跟着它走会让面板高度跟着变——那正是「车辆卡片进出时弹窗跳动」的来路。
     */
    val liveBlock = remember { mutableStateOf(BLOCK_HEIGHT_FALLBACK_DP) }
    val barKey = rideBarKey(phase, caps, kvcxLoggedIn, pickedCar, hasCode)

    Scaffold(
        // 页面自己吃掉窗口底：动作条底色要一直铺到屏幕底边
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                title = "快趣出行",
                onBack = onBack,
                windowInsets = pinnedStatusBars(),
                backIcon = HugeIcons.ArrowLeft01,
                actions = {
                    RideModeChip(
                        mode = useMode,
                        locked = riding,
                        onClick = {
                            haptics.tap()
                            if (riding) {
                                showNotice(
                                    scope,
                                    snackbar,
                                    "骑行中不能切换使用方式，还车后再切",
                                    NoticeTone.Warning,
                                )
                            } else {
                                showModeSheet = true
                            }
                        },
                    )
                    IconButton(onClick = {
                        haptics.tap()
                        showSettings = true
                    }) {
                        AppIcon(
                            HugeIcons.Settings01,
                            contentDescription = "快趣出行设置",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        )
                    }
                },
            )
        },
        snackbarHost = {
            // 用**实时**高度：提示要落在常驻块此刻真实的上缘之上（换形态时跟着一起上移）。
            // 读点放在 offset 的 lambda 里（布局相位）：块高在换形态时逐帧变，组合期读就是每帧重组。
            AppSnackbarHost(
                snackbar,
                Modifier.offset {
                    IntOffset(0, -(liveBlock.value.dp.toPx()).roundToInt())
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // 面板高度是定值（用户可拖）：内容多少都不改变它，地图不被挤小。
            //
            // **上限只看窗口，不吃底部块实测高度**（2026-10-14 修用户报的「车辆信息卡片
            // 出现 / 消失时弹窗跳动」）：块高随车辆卡 / 骑行卡进出而变，旧口径
            // （`窗口*0.72 − 块实测高度`）会在卡片出现时把上限压小 → `clampPanelHeight`
            // 把面板夹小（且不会还原）→ 面板顶边先随块升起、再跳回去。
            // 现在预留一个**固定常数**（最高档底部块 + 最小地图可见高度），上限在窗口内恒定，
            // 卡片进出不再动面板；地图侧改整幅平移（见下），面板高度变化也不再 resize 地图。
            // **上限先算、下限再跟它取小**（2026-11-19 修「横屏 / 分屏 / 大字体下底部动作区
            // 被挤没」）：旧写法是 `.coerceAtLeast(MIN_PANEL_HEIGHT_DP)`，窗口比预留还矮时
            // 它把上限**抬回** 240dp（横屏 1080×2400 折算只有约 320dp 可用，320−400 < 0），
            // 于是面板吃 240、底部常驻块只剩几十 dp，主动作按钮与地图浮钮一起被裁掉。
            // 现在装不下时面板先让路（可以缩到 0），动作区永远优先——那才是用户下一步
            // 唯一要点的东西。
            val panelCeil = minOf(MAX_PANEL_HEIGHT_DP, maxHeight.value - BOTTOM_RESERVE_DP)
                .coerceAtLeast(0f)
            val panelFloor = minOf(MIN_PANEL_HEIGHT_DP, panelCeil)
            // **只按窗口变化收敛一次**（2026-12-11）：旧版把这个 effect 的 key 里也放了面板高度，
            // 于是拖动时每帧都重启一次副作用去夹取一遍自己的输入——白跑，而且夹取已经在
            // `resizePanelBy` 里做过了。这里只在窗口尺寸 / 上下限变化时收敛状态。
            LaunchedEffect(panelFloor, panelCeil) {
                viewModel.clampPanelHeight(panelFloor, panelCeil)
            }
            /**
             * 面板被压到 0 之后的出口（2026-11-19）。
             *
             * 短窗口（横屏 / 分屏 / 大字体）里面板让位给动作区，高度可以是 0——把手也跟着
             * 消失，用户就再也没有"看列表"的入口了。这里给两态：塌缩时在动作区上方露一行
             * 「附近 N 辆 · 看列表」，点开把面板顶到整块可用高度、动作区暂时让位，
             * 底部留一行「收起列表」。窗口恢复正常（面板能回到 240dp 以上）就自动收起，
             * 不带着一个"展开态"跨过转屏。
             */
            var listExpanded by remember { mutableStateOf(false) }
            // 面板高度是**拖动时的逐帧热值**：页面里一律经 [panelHeightProvider] 到布局 / 绘制
            // 相位再读（2026-12-11）。组合期读它 = 每拖一帧重组整页，那是不跟手的根。
            val panelCollapsed by remember(panelFloor, panelCeil) {
                derivedStateOf {
                    viewModel.panelHeight.value.coerceIn(panelFloor, panelCeil) < COLLAPSED_PANEL_DP
                }
            }
            LaunchedEffect(panelCollapsed) {
                if (!panelCollapsed) listExpanded = false
            }
            // 展开态 = 面板顶到窗口高减去「收起列表」那一行（44dp）。
            // 这个值恒 ≥ panelCeil（上限 = 窗口 − 400 < 窗口 − 44），展开只会比原来高。
            val expandedPanelHeight = maxHeight - LIST_CLOSE_ROW_DP.dp
            val panelHeightProvider: () -> Dp = remember(
                listExpanded,
                expandedPanelHeight,
                panelFloor,
                panelCeil,
            ) {
                {
                    if (listExpanded) {
                        expandedPanelHeight
                    } else {
                        viewModel.panelHeight.value.coerceIn(panelFloor, panelCeil).dp
                    }
                }
            }
    /**
     * 高德版权标识的底边距（px）：地图整体上移了 (面板 + 底部块) / 2，logo 跟着上移同样的量，
     * 再加 6dp 余量就能落在面板上沿之上（见 [AmapMapView.logoBottomMarginPx]）。
     * 按面板高度算：展开态是一次真实让位，logo 要跟着面板上沿走。
     *
     * **给的是 lambda**（2026-12-11）：它读面板高度，组合期算出 Int 再传下去等于每拖一帧
     * 重组一次地图槽；改成 `snapshotFlow` 在 AmapMapView 里按值驱动 `setLogoBottomMargin`。
     */
    val mapLogoBottomMarginPx: () -> Int = remember(panelHeightProvider) {
        { (((panelHeightProvider().value + liveBlock.value) / 2f + 6f) * density).toInt() }
    }

    /**
     * 地图被面板 + 底部常驻块盖住的高度（px），供视口测量扣掉那一段（2026-12-11）。
     *
     * 地图视图尺寸恒定、让位靠整幅上移 `这段/2`，所以视图内可见区是
     * `[这段/2, 视图高 − 这段/2]`——测量函数拿这个**全高**自己折半。
     * **给 lambda**：它读面板高度（拖动时的逐帧热值），组合期算成 Int 就是每拖一帧重组
     * 一次地图槽，与 [mapLogoBottomMarginPx] 同一条纪律。
     */
    val mapBottomInsetPx: () -> Int = remember(panelHeightProvider) {
        { (((panelHeightProvider().value + liveBlock.value) * density).roundToInt()) }
    }

            // 地图在上、面板与动作区在下。地图视图**尺寸恒定**（= 整个可用区），让位全靠
            // 整幅平移 + 裁切：可见区 = 地图层减去被面板 + 底部块盖住的那段，把地图按这段的
            // 一半向上平移，视图中心就落在「可见区中心」（相机语义与原先完全一致）。
            //
            // 为什么尺寸必须恒定（2026-10-11 起、2026-10-14 收口）：osmdroid 每次 resize 都会
            // 重投影、把整幅内容平移 delta/2——视图尺寸跟着面板高度走的话，面板一变（拖动 /
            // 夹取）地图就跳一次（用户报的「车辆卡弹出时地图突变」「拖面板时地图游」都是它）。
            // 平移只是图层变换：视图不变 → 不重投影、不重绘瓦片。
            // 上半截平移到窗口外的部分由外层 `clipToBounds` 裁掉（顶栏画在它上面）。
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds(),
                ) {
                    BikeMapHost(
                        // 底图选择（DESIGN §3.9，2026-11-17）：同意过高德才走官方 SDK，
                        // 否则 / SDK 不可用时走 osmdroid 栅格（见 BikeMapHost）
                        amapChoice = prefs.amapChoice,
                        // 账号方式的骑行态让位给还车点：那一刻用户要找的是"停哪儿"。
                        // 小程序方式没有还车点图层，让位只会剩一张空地图（见 showSpots）
                        clusters = if (showSpots) emptyList() else state.clusters,
                        // 高亮跟列表的展开态走：点标记与在列表里展开是同一件事的两个入口
                        selectedKey = state.expandedKey,
                        // 「按车辆」模式（2026-10-29）：逐辆画图标，点图标 = 选中这辆车
                        // （动作条换成车辆卡，与点列表行同一条路）
                        bikes = if (showSpots) emptyList() else state.bikes,
                        byBike = state.byBike && !showSpots,
                        selectedBikeCarNum = pickedCar,
                        onBikeTap = { carNum ->
                            haptics.tap()
                            ebikeViewModel.onCarInput(carNum)
                            pickedCar = carNum
                            // 与聚合模式点数字一致：把镜头对到它身上（离得近时不动）
                            viewModel.selectBike(carNum)
                        },
                        // 蓝点与朝向都走独立流（2026-12-11）：连续定位每 2 秒一条、罗盘 10Hz，
                        // 当参数传会让整页（含列表里每张卡）跟着重组，只重组地图这一层
                        userDotFlow = viewModel.userDot,
                        userHeadingFlow = viewModel.userHeading,
                        rideLat = rideMarkerLat,
                        rideLng = rideMarkerLng,
                        highlightLat = state.highlightedCar?.lat,
                        highlightLng = state.highlightedCar?.lng,
                        highlightLabel = state.highlightedCar?.carNum
                            ?.let { "车 " + EbikeQr.chipLabel(it) },
                        // 校区描边跟着「只看本校」走：关掉筛选时地图上也不留自家校区的蓝框
                        // （2026-11-18 用户要求）
                        showCampusFence = state.onlyOurCampus,
                        zones = state.zones,
                        colors = markerColors,
                        camera = state.camera,
                        onCenterSettled = viewModel::onMapSettled,
                        // 中心点每一帧都回报（2026-12-12）：停手信号丢了也不会让下一次查询
                        // 查上一片（见 BikeMapViewModel.onCenterMoved）
                        onCenterMoved = viewModel::onCenterMoved,
                        // 视口尺寸与「停手」分开回报（2026-11-21）：它是几何量，程序性移动的
                        // 停手回调被静默区吃掉，靠那条路会在用户拖图之前一直是 0
                        onViewportMeasured = viewModel::onViewportMeasured,
                        // 点地图上的数字 = 展开列表里对应的那张停车点卡，并把列表滚过去。
                        // **不再弹第二份卡片**——同一批车只在一处出现（2026-09-30 用户口径）
                        onClusterTap = { key ->
                            haptics.tap()
                            viewModel.onClusterTap(key)
                        },
                        // 点地图空白处 = 收起已展开的停车点卡（2026-12-11 用户要求）：
                        // 展开态原来只有两个出口（再点同一个数字 / 面板里再点一次卡片头），
                        // 手落在空白处时那两处都不顺路。
                        onBlankTap = {
                            viewModel.dismissExpanded()
                            // 点空白处同样取消选中的车（2026-12-12 用户要求）：地图高亮、
                            // 行高亮、下方车辆卡一起收起
                            pickedCar = null
                        },
                        onRideTap = {
                            haptics.tap()
                            rideMarkerLat?.let { lat ->
                                rideMarkerLng?.let { lng -> viewModel.onFocusPoint(lat, lng) }
                            }
                        },
                        onCameraApplied = viewModel::onCameraApplied,
                        // 用户单指拖图：退出自动跟随（点「定位」/ 开始骑行会重新打开）
                        onUserPan = viewModel::onUserPanned,
                        // 官方 SDK 拿不到底图：本次会话降级为栅格，并在地图上给一行说明
                        onFallback = { mapFallback = true },
                        // 建图中心与首屏查询中心同源（2026-11-19）：都由
                        // `BikeMapViewModel.initialViewport` 给定（进程内新鲜定位 → 落盘的上次
                        // 定位 → 上次视野 → 校区中心）。镜头落哪儿就查哪儿——旧版这里是页面
                        // 自己读一份、ViewModel 另读一份，人走动过之后两者会差出几百米，
                        // 屏幕上就是空的。
                        initialCenter = viewModel.initialViewport.let {
                            GcjPoint(it.lat, it.lng)
                        },
                        initialZoom = viewModel.initialViewport.zoom,
                        logoBottomMarginPx = mapLogoBottomMarginPx,
                        // 视口测量要扣掉被面板盖住的那一段（2026-12-11），见 mapBottomInsetPx
                        bottomInsetPx = mapBottomInsetPx,
                        // 面板高度与底部块高度一变，就把整幅地图按两者之和的一半向上平移
                        // （见上面那段的注释）：只动图层、不 resize 视图，地图内容不跳、瓦片不重绘。
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // 整幅上移「被面板 + 底部块盖住的那段」的一半：视图中心落回
                                // 可见区中心。视图尺寸恒定（见上面那段），只动图层、不 resize
                                // **取整到整像素**（2026-11-18 拖动卡顿）：面板高度是用户拖出来的
                                // 任意 dp，除以 2 之后几乎总是小数。高德的底图是 SurfaceView
                                // （独立图层，由 SurfaceFlinger 定位），半像素偏移会让它落不到
                                // 整像素上，合成时多一道重采样，拖动就跟着不跟手。
                                // 面板高度在这里现读（绘制相位）：拖动时不重组、只更新图层。
                                translationY = -(
                                    (panelHeightProvider().toPx() + liveBlock.value.dp.toPx()) / 2f
                                    ).roundToInt().toFloat()
                            },
                    )

                    // 降级提示（2026-11-17）：高德官方 SDK 拿不到底图时，本次会话用 osmdroid
                    // 栅格顶上。贴在地图可见区左上角，放在被整幅平移的地图之外——地图上移后
                    // 自身的 top 会被 clipToBounds 裁掉。
                    if (mapFallback) {
                        Text(
                            text = "高德地图不可用，已用基础底图",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .background(
                                    Color.Black.copy(alpha = 0.35f),
                                    RoundedCornerShape(4.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }

                    // 车号输入搬进「车号 / 出码」面板，地图上不再有第二个入口抢注意力。
                    // 定位 / 回到校区两枚浮动按钮在**地图右下角、面板上沿之上**（2026-10-29 用户口径：
                    // 定位到我的位置移到右下角、面板右上方；定位我的在下、定位到校区在上）。
                    // 底距 = 面板高度 + 底部常驻块实测高度：面板拖动、卡片进出（块高变化）时
                    // 按钮跟着面板上沿走，既不会被面板盖住，也不占右上角的地图内容。
                    // 两个高度都在 offset 的 lambda 里现读（布局相位）：拖动时这里不重组。
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset {
                                val covered = panelHeightProvider().toPx() +
                                    liveBlock.value.dp.toPx() + 12.dp.toPx()
                                IntOffset(0, -covered.roundToInt())
                            }
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MapCircleButton(
                            icon = HugeIcons.MapsLocation02,
                            label = "回到校区",
                            onClick = {
                                haptics.tap()
                                viewModel.onResetToCampus()
                            },
                        )
                        MapCircleButton(
                            icon = HugeIcons.Crosshair,
                            label = if (state.followUser && state.userLat != null) {
                                "跟随中，点此回到我的位置"
                            } else {
                                "定位到我的位置"
                            },
                            busy = state.locating,
                            // 跟随态给个状态色：用户一眼知道镜头正跟着自己走
                            active = state.followUser && state.userLat != null,
                            onClick = {
                                haptics.tap()
                                if (BikeLocator.hasPermission(context)) {
                                    locate(context, viewModel, scope, silent = false, onIssue = notifyLocateIssue)
                                } else {
                                    locatePermissionLauncher.launch(AppPermissions.location.toTypedArray())
                                }
                            },
                        )
                    }

                }

                // 面板 + 常驻块：贴底、叠在地图之上（换形态时它们就是"盖在图上"升起来的）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                ) {
                    // 底部车辆面板：默认就展开着（用户 2026-09-30 口径），高度可拖。
                    // 「按车号」在地图之外的头行里（见 showCarNumberEntry）：地图上不再挂
                    // 第二枚浮动图标，那一枚压在面板上沿、跟拖动把手抢位置
                    RideBikePanel(
                        state = state,
                        caps = caps,
                        showSpots = showSpots,
                        showCarNumberEntry = showCarNumberEntry,
                        spots = state.zones.parkSpots,
                        refLat = state.userLat ?: BikeNearby.DEFAULT_CENTER_LAT,
                        refLng = state.userLng ?: BikeNearby.DEFAULT_CENTER_LNG,
                        refFromUser = state.distanceFromUser,
                        // 高度给 lambda（2026-12-11）：面板自己在布局相位读，拖动时整页不重组
                        panelHeight = panelHeightProvider,
                        onResize = { dragPx ->
                            // 展开态是一次临时让位，不接把手拖动（高度由窗口决定）
                            if (!listExpanded) {
                                viewModel.resizePanelBy(
                                    deltaDp = -dragPx / density,
                                    minDp = panelFloor,
                                    maxDp = panelCeil,
                                )
                            }
                        },
                        onResizeFinished = viewModel::persistPanelHeight,
                        onClusterTap = { key ->
                            // 触感由 RideClusterCard 自己发（AppCard 口径：组件内部统一触发）
                            viewModel.onClusterTap(key)
                        },
                        onPick = { carNum ->
                            // 再点一次同一辆 = 取消选中（2026-12-12 用户要求）：地图高亮、
                            // 行高亮、下方车辆卡一起收起，动作条回到主动作
                            if (pickedCar == carNum) {
                                pickedCar = null
                            } else {
                                // 点列表里的车 = 动作条换成车辆卡；触感由 RideBikeRow 自己发
                                ebikeViewModel.onCarInput(carNum)
                                pickedCar = carNum
                                // 镜头跟过去（2026-12-12 用户报「点了车地图不动」）：
                                // 车已经在眼前时它自己会不动，见 selectBike 的注释
                                viewModel.selectBike(carNum)
                            }
                        },
                        onUnlock = { carNum -> requestKvcxAction(KvcxAction.UNLOCK, carNum) },
                        onResetToCampus = {
                            haptics.tap()
                            viewModel.onResetToCampus()
                        },
                        onRefresh = {
                            haptics.tap()
                            viewModel.refresh()
                        },
                        onOpenCarNumber = openCarNumberSheet,
                        onOpenFilter = {
                            haptics.tap()
                            showFilterSheet = true
                        },
                        // 行尾的「生成乘车码」直接进车号面板（账号方式那枚是「开锁」，走确认闸）
                        onGenerateForCar = generateForCar,
                        onSpotTap = { spot ->
                            // 触感由 AppCardRow 自己发
                            viewModel.onFocusPoint(spot.lat, spot.lng)
                        },
                        // 「按车辆」模式的平铺列表：选中的那辆高亮并滚过去
                        selectedCarNum = pickedCar,
                        // 显示方式切换（2026-10-29）：纯展示切换，不重查接口；给一句提示
                        // 说明主动作变成了什么（与切换使用方式那枚 chip 同一口径）
                        onToggleByBike = {
                            haptics.tap()
                            val next = !state.byBike
                            viewModel.setByBike(next)
                            showNotice(
                                scope,
                                snackbar,
                                if (next) {
                                    "已切换为按车辆显示，点地图上的车辆图标看详情"
                                } else {
                                    "已切换为按停车点显示"
                                },
                                NoticeTone.Info,
                            )
                        },
                    )

                    // 面板塌缩时的出口 + 展开态的收起条（见 panelCollapsed 那段注释）。
                    // 两者都只在短窗口出现：正常窗口下面板至少 240dp，列表本来就在。
                    if (listExpanded) {
                        TextButton(
                            onClick = {
                                haptics.tap()
                                listExpanded = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("收起列表")
                        }
                    } else if (panelCollapsed) {
                        TextButton(
                            onClick = {
                                haptics.tap()
                                listExpanded = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("附近 ${state.bikeCount} 辆 · 看列表")
                        }
                    }
                    if (!listExpanded) {
                    // 页面底部常驻块：主动作 + 免责那一行。它在面板**之外**——面板定高、
                    // 动作区变高，装在一起就是把按钮挤出去（骑行仪表盘就是装不下的那个）。
                    // 导航栏内边距归这一块吃，面板不再自己垫。
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(scheme.surface)
                        // **onSizeChanged 而不是 onGloballyPositioned**（2026-12-11）：后者在位
                        // 置变化时也会回调（面板拖动、卡片进出每帧都在改位置），而它写的是组合期
                        // 状态——layout 回调写组合期状态是 Compose 的反写，会连着重组成环。
                        // 尺寸没变时则一次都不回调。
                        .onSizeChanged { size ->
                            liveBlock.value = size.height / density
                        }
                            .navigationBarsPadding(),
                    ) {
                        RideActionArea(
                            caps = caps,
                            state = state,
                            ride = ride,
                            rideFetchedAt = kvcxState.fetchedAt,
                            busy = kvcxState.busy,
                            busyAt = kvcxState.busyAt,
                            unlockPending = kvcxState.unlockPending,
                            lockPending = kvcxState.lockPending,
                            unlockCooldownUntil = kvcxState.unlockCooldownUntil,
                            timerActive = timerActive,
                            timerStartAt = prefs.rideStartAt,
                            timerCanEnd = ride == null,
                            summary = summary,
                            settleDeadlineAt = settleDeadlineAt,
                            hasCode = hasCode,
                            onDismissPicked = { pickedCar = null },
                            onWechatScan = wechatScanPlain,
                            onScanBodyCode = scanBodyCode,
                            onOpenCarNumber = openCarNumberSheet,
                            onLogin = openAccount,
                            onUnlock = { carNum -> requestKvcxAction(KvcxAction.UNLOCK, carNum) },
                            onGenerateForCar = generateForCar,
                            // 车辆卡头行那枚定位：把镜头移到这辆车（车号面板里那枚的卡片版）
                            onFocusCar = { carNum -> viewModel.focusCar(carNum) },
                            onFocusRide = {
                                rideMarkerLat?.let { lat ->
                                    rideMarkerLng?.let { lng -> viewModel.onFocusPoint(lat, lng) }
                                }
                            },
                            onTempLock = { requestKvcxAction(KvcxAction.LOCK, null) },
                            onResume = { requestKvcxAction(KvcxAction.RESUME, null) },
                            onReturn = { requestKvcxAction(KvcxAction.RETURN, null) },
                            onRetryUnlock = { requestKvcxAction(KvcxAction.RETRY_UNLOCK, null) },
                            onRefreshRide = {
                                haptics.tap()
                                viewModel.refreshRide()
                            },
                            // 响铃寻车（2026-09-30）：控制器本地先挡「没有骑行」，这里只管触发
                            onRingFind = {
                                haptics.tap()
                                viewModel.kvcx.ringFindCar()
                            },
                            // 锁状态查询（2026-09-30）：点骑行卡上的状态胶囊现查一次
                            // （2026-10-08 由锁徽标升级；现查与刷新共用同一份悬置裁决）
                            onQueryLock = {
                                haptics.tap()
                                viewModel.kvcx.queryLockState()
                            },
                            onEndTimer = { showEndTimerConfirm = true },
                            onTimerExpired = { timerExpired = true },
                            onSettle = {
                                // 用户已经在付款路径上：取消 8 秒自动收尾，别把结算卡抽走
                                settleAutoCancelled = true
                                haptics.tap()
                                openWechatForSettle(context) { message ->
                                    showNotice(scope, snackbar, message, NoticeTone.Info)
                                }
                            },
                        onContinue = {
                            haptics.tap()
                            continueFinding()
                        },
                        // 结算卡上的「重新使用该车」（2026-10-10）：与其它开锁同一个入口——
                        // 定位权限、二次确认、零重试都走 requestKvcxAction 那套闸；
                        // 结算卡由控制器在开锁成功 / 未确认时清（失败保留，可原地重试）。
                        // 用户已开始决策，取消 8 秒自动收尾（否则开启中的「已等 Ns」会被抽走）
                        onReuseCar = { carNum ->
                            settleAutoCancelled = true
                            requestKvcxAction(KvcxAction.UNLOCK, carNum)
                        },
                        // 形态 key 由页面算（唯一出处 rideBarKey）：页面靠它冻结地图让位高度
                        barKey = barKey,
                        modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "车辆数据来自快趣接口，可能延迟或不准，以运营平台为准。",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurface.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp),
                        )
                    }
                    } // if (!listExpanded)
                }
            }
        }
    }

    if (showCarNumberSheet) {
        RideCarNumberSheet(
            caps = caps,
            carInput = ebikeState.carInput,
            inputError = ebikeState.inputError,
            // 最近生成的车号只留**一个**，摆在输入框内部右侧（2026-09-30 用户口径）
            lastRecent = prefs.recentIds.firstOrNull(),
            resolvedCarNum = EbikeQr.resolveCarNum(ebikeState.carInput),
            wantedCarNum = qrRequest,
            qrCarNum = ebikeState.generatedBikeId,
            qrBitmap = ebikeState.generatedBitmap,
            qrSaved = ebikeState.generatedSaved,
            onCarInput = ebikeViewModel::onCarInput,
            onPickRecent = {
                prefs.recentIds.firstOrNull()?.let { carNum ->
                    haptics.tap()
                    qrRequest = EbikeQr.resolveCarNum(carNum)
                    ebikeViewModel.onPickRecent(carNum)
                }
            },
            onScanBodyCode = if (caps.cameraScan) scanBodyCode else null,
            onLocateCar = {
                haptics.tap()
                EbikeQr.resolveCarNum(ebikeState.carInput)?.let(viewModel::focusCar)
                showCarNumberSheet = false
            },
            onGenerate = generateCode,
            onSave = {
                haptics.tap()
                ebikeViewModel.saveCurrent()
            },
            // 收面板与"关掉再去微信"都由弹层自己的退场序列负责（`RideCarNumberSheet` 里的
            // `pendingDismiss`），这里只管动作本身——在这里改状态会把弹层从组合里瞬间抽掉
            onWechatScan = wechatScanPlain,
            onUnlock = {
                EbikeQr.resolveCarNum(ebikeState.carInput)?.let { car ->
                    requestKvcxAction(KvcxAction.UNLOCK, car)
                }
            },
            onDismiss = { showCarNumberSheet = false },
        )
    }

    // 筛选弹层：两枚开关收进面板头行那枚图标（2026-09-30 用户口径）
    if (showFilterSheet) {
        RideFilterSheet(
            onlyOurCampus = state.onlyOurCampus,
            onlyAvailable = state.onlyAvailable,
            batchFilter = state.batchFilter,
            onToggleOnlyOurCampus = {
                haptics.tap()
                viewModel.setOnlyOurCampus(!state.onlyOurCampus)
            },
            onToggleOnlyAvailable = {
                haptics.tap()
                viewModel.setOnlyAvailable(!state.onlyAvailable)
            },
            onToggleBatch = { batch ->
                haptics.tap()
                viewModel.setBatchEnabled(batch, batch !in state.batchFilter)
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    // 使用方式切换（骑行中打不开，见 chip 的 onClick）
    if (showModeSheet) {
        RideModeSheet(
            mode = useMode,
            onSelect = { mode ->
                haptics.tap()
                scope.launch { Graph.displayPrefs(context).setEbikeUseMode(mode) }
                showModeSheet = false
                showNotice(
                    scope,
                    snackbar,
                    "已切换到${mode.label}：" + if (mode.isAccount) {
                        "主动作变为「扫车身码」"
                    } else {
                        "主动作变为「按车号生成乘车码 / 打开微信扫一扫」"
                    },
                    NoticeTone.Info,
                )
            },
            onDismiss = { showModeSheet = false },
        )
    }

    if (showSettings) {
        EbikeSettingsSheet(
            viewModel = ebikeViewModel,
            loggedIn = kvcxLoggedIn,
            onDismiss = { showSettings = false },
            onOpenKvcxAccount = openAccount,
            onNotice = { message, tone -> showNotice(scope, snackbar, message, tone) },
            // 地图「按车号标注新车型」：归 BikeMapViewModel（不在这份骑行偏好快照里）
            highlightBatch = state.highlightBatch,
            onHighlightBatchChange = viewModel::setHighlightBatch,
        )
    }

    // 结束计时（本地计时专用，与「还车」是两个动作）。
    // 排版走 ui/common 的 [AppConfirmDialog]：与用车确认同一套壳（窗口淡入、正文滚动兜底、
    // 危险色确认键），这里只是标题/正文/两个键的文案不同。
    if (showEndTimerConfirm) {
        AppConfirmDialog(
            title = "结束计时？",
            message = "结束后将清空免费时长计时，并撤掉通知栏上的倒计时与提醒。开车 / 还车仍在微信小程序里完成。",
            confirmLabel = "结束计时",
            onConfirm = {
                showEndTimerConfirm = false
                haptics.tap()
                ebikeViewModel.onEndRide()
            },
            onDismiss = { showEndTimerConfirm = false },
            // 清掉计时等于撤掉一条用户还在依赖的提醒：确认键用错误色，和「取消」区分开
            danger = true,
            dismissLabel = "继续骑行",
        )
    }


    // 本机用车确认（写操作二次确认；文案唯一出处 kvcxConfirmDialog）。
    // 状态读在 KvcxConfirmHost 里面（见那处注释），本函数体不读它。
    KvcxConfirmHost(
        pending = pendingAction,
        ride = ride,
        kvcx = viewModel.kvcx,
        onActionStart = viewModel::cancelQueriesForRideAction,
        // 开锁 / 完整开锁在确认之后还要过独立的卡券闸（见 gateThenUnlock）
        onUnlockConfirmed = gateThenUnlock,
        scope = scope,
        snackbar = snackbar,
        haptics = haptics,
        context = context,
    )

    // 开锁前的「没有可用骑行卡」提醒（独立于上面的确认闸，2026-10-22）：
    // 确认后把「今日不再提醒」落盘（只在勾选时写）并继续走原有开锁路径。
    UnlockCardGateHost(
        pending = cardGate,
        onConfirm = { skipToday ->
            cardGate.value?.let { gate ->
                cardGate.value = null
                haptics.tap()
                if (skipToday) {
                    scope.launch {
                        runCatching {
                            cardPrefs.setEbikeNoCardNoticeDate(
                                EbikeRideCard.dayKey(System.currentTimeMillis()),
                            )
                        }
                    }
                }
                performUnlockNow(gate.action, gate.carNum)
            }
        },
        onDismiss = { cardGate.value = null },
    )

    // 远程用车提醒（2026-10-24，每 20 次一次；只提醒不阻断，点「知道了」即关）。
    // 文案唯一出处 EbikeRemoteRide；触发源见 showRemoteRideNotice 的注释。
    //
    // 走 [AppInfoDialog] 而不是 [AppConfirmDialog]：这条是**通知**（只有一个「知道了」，
    // 没有可拒绝的动作），确认框会凭空多渲染一个什么也不做的「取消」。
    if (showRemoteRideNotice) {
        AppInfoDialog(
            title = EbikeRemoteRide.DIALOG_TITLE,
            onDismiss = { showRemoteRideNotice = false },
        ) {
            Text(
                text = EbikeRemoteRide.dialogText(remoteNoticeCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
/**
 * 用车确认弹窗的宿主：**「待确认动作」这个状态由它自己读**，页面函数体只负责写。
 *
 * 为什么这么切（2026-10-01 用户报「点确认开锁后卡一下」）：写操作那几帧本来就要做不少事
 * （关弹窗窗口、按钮切「开锁中…」、发请求），而状态若在 `RideScreen` 函数体里读，开关弹窗
 * 会**重组整页**——连页面下半部的地图一起，`AndroidView` 的 update 跟着跑一遍（历史上那里
 * 收尾无条件 `invalidate()`，一次整幅重绘）。把读收进这个小组件后，弹窗的开关只重组它自己
 * （地图那侧另有一道"画的东西没变就不重画"的判定，见 `MapOverlayInputs`）。
 */
@Composable
private fun KvcxConfirmHost(
    pending: MutableState<Pair<KvcxAction, String?>?>,
    ride: KqcxAuth.Ride?,
    kvcx: KvcxRideController,
    onActionStart: () -> Unit,
    /** 开锁 / 完整开锁确认之后的路（页面里是「卡券闸 → 真正发指令」的组合，见 gateThenUnlock）。 */
    onUnlockConfirmed: (KvcxAction, String) -> Unit,
    scope: CoroutineScope,
    snackbar: SnackbarHostState,
    haptics: AppHaptics,
    context: Context,
) {
    val pendingAction by pending
    val (action, carNum) = pendingAction ?: return
    val carLabel = carNum?.let { "车 $it" }
        ?: ride?.carNum?.let { "车 $it" }
        ?: "选中的车"
    val dialog = kvcxConfirmDialog(action, carLabel)
    if (dialog == null) {
        // 规格里没有这个动作（不该发生：调用方已经挡掉免确认的动作）
        pending.value = null
        return
    }
    // 勾选不记住：每次打开都从"没勾"开始——勾选是这一次的明确决定
    var skipNextTime by remember(action, carNum) { mutableStateOf(false) }
    // 排版走 ui/common 的 [AppConfirmDialog]：窗口淡入、正文最大 400dp + 纵向滚动、
    // 危险色确认键、取消键都在那一份里（2026-11-06 把本页四份各抄一遍的壳收口）。
    // 这里只写**正文**——用车确认的正文是**编号要点**（规格与文案唯一出处是
    // `KvcxRideController.kvcxConfirmDialog`）：计费、核对车号、支付分出路各是一条独立
    // 责任，糊成一段谁都不看。
    //
    // 为什么不保留一个 `KvcxConfirmDialog` 私有壳：它只有这一个调用点、只做参数搬运，
    // 留着等于再养一份「弹窗长什么样」的知识。
    AppConfirmDialog(
        title = dialog.title,
        confirmLabel = dialog.confirmLabel,
        onConfirm = {
            pending.value = null
            haptics.tap()
            onActionStart()
            if (dialog.allowSkip && skipNextTime) {
                scope.launch {
                    Graph.displayPrefs(context).setEbikeUnlockConfirm(false)
                    showNotice(
                        scope,
                        snackbar,
                        "以后开锁不再弹这个确认；在「快趣出行设置 → 开锁与还车」里可随时恢复",
                        NoticeTone.Info,
                    )
                }
            }
            when (action) {
                // 开锁 / 完整开锁确认后仍要过独立的卡券闸（没有可用卡时再提醒一次）
                KvcxAction.UNLOCK, KvcxAction.DIRECT_UNLOCK ->
                    carNum?.let { onUnlockConfirmed(action, it) }
                KvcxAction.RETRY_UNLOCK -> kvcx.retryUnlock()
                KvcxAction.RESUME -> kvcx.resumeRide()
                KvcxAction.LOCK -> kvcx.tempLock()
                KvcxAction.RETURN -> kvcx.returnBike()
                // 响铃寻车 / 锁状态查询不走二次确认闸，到不了这里
                KvcxAction.RING, KvcxAction.QUERY_LOCK -> Unit
            }
        },
        onDismiss = { pending.value = null },
        // 还车是花钱那一刻：确认键用错误色，与其它动作的主色区分开
        danger = action == KvcxAction.RETURN,
    ) {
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
        // 「不再确认」只对 allowSkip 的动作渲染（当前只有开锁）：勾上之后弹出一行说明——
        // 「免确认」意味着按一下就开始计费，这件事必须在用户做决定的那一刻讲清楚，
        // 而不是等他下次误触才发现。
        if (dialog.allowSkip) {
            Spacer(Modifier.height(4.dp))
            SkipCheckRow(
                label = "以后开锁不再确认",
                checked = skipNextTime,
                onCheckedChange = { skipNextTime = it },
            )
            // 说明行的显隐走 Motion 四档（进场 reveal 220 / 退场 state 180）：
            // AnimatedVisibility 的默认是 spring 参数，与同页其余过渡的曲线家族
            // 脱节；高度逐帧变化时弹窗窗口跟着走，节奏必须收得住
            AnimatedVisibility(
                visible = skipNextTime,
                enter = fadeIn(Motion.reveal()) +
                    expandVertically(Motion.reveal()),
                exit = fadeOut(Motion.state()) +
                    shrinkVertically(Motion.state()),
            ) {
                Text(
                    text = "关掉后点「开锁」就直接发指令并开始计费；" +
                        "要恢复去「快趣出行设置 → 开锁与还车」打开「开锁前确认」。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                )
            }
        }
    }
}

/** 待确认的「没有可用骑行卡」提醒：动作、车号与正文（口径在 [EbikeRideCard]）。 */
private data class UnlockCardGate(
    val action: KvcxAction,
    val carNum: String,
    val message: String,
)

/**
 * 「没有可用骑行卡」提醒的宿主（2026-10-22，用户要求）。
 *
 * **独立于开锁二次确认**：有可用卡时根本不出现；没有卡才在开锁前多一道确认。
 * 勾选「今日不再提醒」并在本弹窗点「继续开车」才落盘当天日期——**取消不记**
 * （用户没开车，下次仍该看到）；勾选状态不跨弹窗记忆（每次打开都从没勾开始，
 * 与开锁弹窗里的「以后开锁不再确认」同一口径）。
 *
 * 状态读取收在这里（与 [KvcxConfirmHost] 同理）：读在页面函数体里会让弹窗开关
 * 重组整页（连带地图与车辆列表）。
 */
@Composable
private fun UnlockCardGateHost(
    pending: MutableState<UnlockCardGate?>,
    onConfirm: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val gate by pending
    val current = gate ?: return
    // 勾选不记忆：每次打开都从"没勾"开始——勾选是这一次的明确决定
    var skipToday by remember(current) { mutableStateOf(false) }
    // 排版与上面的用车确认同一套（[AppConfirmDialog]：淡入 / 长文滚动兜底 / 取消键），
    // 差别只在正文——这里是单段说明 + 一个勾选框。
    AppConfirmDialog(
        title = "没有可用的骑行卡",
        confirmLabel = "继续开车",
        onConfirm = { onConfirm(skipToday) },
        onDismiss = onDismiss,
    ) {
        Text(text = current.message, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        SkipCheckRow(
            label = "今日不再提醒",
            checked = skipToday,
            onCheckedChange = { skipToday = it },
        )
    }
}

/**
 * 确认弹窗里的「整行可点」勾选行（两处共用：免确认 / 今日不再提醒）。
 *
 * 为什么整行可点而不是只有方框：勾选框本体只有 20dp 见方，点偏一点就没反应，
 * 而这一勾是「以后不再确认」这类**有后果**的授权，点不中的代价是用户以为自己勾上了。
 * 行高由 [Checkbox] 自带的最小交互尺寸撑到 48dp，所以整行既是命中区又是视觉基线，
 * 不需要再手动补 padding（补了反而会把行撑到 48dp 以上、和弹窗正文对不齐）。
 *
 * 不要再各写一份：间距、基线、点击语义这三样一漂，两处弹窗就会不一致。
 */
@Composable
private fun SkipCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

private const val DENIED_HINT = "已拒绝定位权限；可在系统设置里允许位置信息，或手动拖动地图找车"

/**
 * 开锁时「人就在车边」的判定半径（米）：只用于骑行开始的镜头跟随。
 *
 * 远程开锁（地图上点了几百米外的车）不该把视角拽到人身上；站在车边开锁时 GPS 误差
 * 通常几十米内，100 米足够宽容，又不会把"同一片校区但不在车边"算进来。「我的车」标记
 * 始终用车辆坐标，不受这个半径影响。
 */
/**
 * 「上次位置」落盘的节流间隔（2026-11-17）：定位每 ~2 秒来一次，每次都写 DataStore 没必要，
 * 60 秒一次足够——它只服务「下次进页面第一帧落在人身上」。
 */
private const val LOCATION_PERSIST_INTERVAL_MS = 60_000L

/**
 * 结算卡「离开前台」最多补回多少时间（毫秒，2026-11-19）。
 *
 * 8 秒停留只数看得见的时间：切后台 / 熄屏那段不该把卡片耗掉。但离开太久回来再弹一张旧
 * 结算卡也不行（金额早就该看过了），所以单次最多补一分钟——超过就按已过期处理。
 */
private const val SETTLE_PAUSE_CREDIT_MAX_MS = 60_000L

/**
 * 底部常驻块高度的**首帧兜底估值**（dp）：`liveBlock` 的首值，等第一次布局回调量到真值就替换。
 * 只影响首帧的地图平移量与 Snackbar 垫高，估偏一点点也看不见。
 */
private const val BLOCK_HEIGHT_FALLBACK_DP = 120f

/**
 * 面板算「塌缩」的阈值（dp，2026-11-19）：低于它说明窗口装不下面板 + 动作区，
 * 面板让位（可以缩到 0）。阈值单击一个 [derivedStateOf]，拖动跨过它才重组一次页面。
 */
private const val COLLAPSED_PANEL_DP = 24f

/**
 * 定位点与中心浮标的官方小程序色板（2026-10-19 对齐，值从官方截图取样）：
 * 绿色实心圆点 + 淡绿平铺光晕 + 黑色圆头浮标（针心薄荷绿）。
 *
 * **不跟主题走**：地图瓦片始终是浅色底图，官方这套绿/黑在浅底上对比稳定；
 * 旧版跟着 `scheme.primary` 走，换主题时定位点会变色，和官方观感也对不上。
 * 改色值前先看 DESIGN §3.9「定位」「地图中心针」两行。
 */
private val USER_DOT_GREEN = Color(0xFF55B837)
private val USER_HALO_GREEN = Color(0xFF63C46B).copy(alpha = 0.30f)
private val CENTER_PIN_BLACK = Color(0xFF1F1F1F)
private val CENTER_PIN_DOT = Color(0xFF63D099)

/**
 * 面板高度上限要从窗口高度里预留的空间（dp）：**固定常数**，不跟底部块实测高度走。
 *
 * 口径 = 最高档底部块（骑行仪表盘 + 倒计时 + 按钮 + 免责 + 导航栏内边距）+ 最小地图可见高度。
 * 为什么要固定：块高随车辆卡 / 骑行卡进出而变，跟着它走会让面板上限跟着变、把面板夹小
 * （且不还原）——面板顶边先随块升起再跳回去，就是「车辆信息卡片进出时弹窗跳动」的来路
 * （2026-10-14）。固定之后上限在窗口内恒定，卡片进出不再动面板。
 * 值在模拟器上按各档块高实测后定的（见 `.agents/rules/ebike.md`）；改它要重新量。
 */
private const val BOTTOM_RESERVE_DP = 400f

/**
 * 面板展开态时「收起列表」那一行的高度估算（dp，2026-11-19）：
 * 只用于把展开后的面板顶到"窗口高 − 这一行"的近似值，估偏几 dp 没有可见后果
 * （面板高度已经被 `panelCeil` 兜底，最多比理论值矮一点）。
 */
private const val LIST_CLOSE_ROW_DP = 44

/**
 * 在骑这辆车的坐标（GCJ-02）：优先用订单快照里的实时坐标（`queryUnderwayOrder` 拉到的
 * 车辆位置），快照还没补全时退回开锁那一刻附近查询里的同一辆车。
 *
 * 只用于判断"人是不是就在车边"与远程开锁时画车标；与地图瓦片同基准，**不要再过 Gcj02**。
 * 坐标缺失（订单刚建、附近结果也换了一批）时返回 null——宁可不画，也不画错位置。
 */
private fun rideBikePosition(ride: KqcxAuth.Ride?, state: BikeMapUiState): Pair<Double, Double>? {
    val lat = ride?.lat
    val lng = ride?.lng
    // 0,0 是服务端"没有坐标"的占位值（与写动作里的锚点判定同口径），不能当真
    if (lat != null && lng != null && !(lat == 0.0 && lng == 0.0)) return lat to lng
    val carNum = ride?.carNum ?: return null
    state.highlightedCar?.takeIf { it.carNum == carNum }?.let { return it.lat to it.lng }
    // 从 bikes 找（2026-12-11）：按车辆模式不建簇，从 clusters 找会让「我的车」标记丢失
    state.bikes.firstOrNull { it.carNum == carNum }?.let { return it.lat to it.lng }
    return null
}

/**
 * 取一次定位并把镜头移过去。[silent] = 失败不弹提示（进页自动定位那条路用）。
 * 全程置 `locating`：接口最长等 8 秒，不告诉用户"在做事"的话他只会连点按钮。
 *
 * `result.source == "session"` = 拿的是缓存位置：镜头先带过去，但不当成镜头锚点
 * （见 [BikeMapViewModel.onLocated] 的 [BikeMapViewModel] 侧注释）。
 *
 * **缓存读数之后还要再取一条实时读数**（2026-11-21 修用户报「进页卡在上一次的定位缓存
 * 位置，手动点定位才过来」）：旧版把这口气全交给连续定位流，而流里的同一条实时读数要过
 * [DotGate]——缓存点是准的 GPS 点、楼里只剩网络点时精度差十倍以上，被判成「明显更粗」
 * 整段拒掉，等逃生口要 30 秒且要有两条连续粗读数。手动点「定位」能立刻好，正是因为它走
 * 这条一次性定位（不过 [DotGate]）。所以一次性定位自己收敛：先把缓存点落位，
 * 再等一条实时读数把镜头（和蓝点）带过去——**只在这条读数与缓存点差得超过它自己的精度时**
 * 才动（[shouldRecenterFromCache]），否则站定的人会被一个粗网络点拽走。
 * 缓存点只在这几秒里当占位。
 *
 * 失败时：[silent] 那条（进页自动定位）只说一句**用户自己能改**的（定位没权限 / 总开关
 * 关着）——那种状态下地图会停在"上次的位置"，界面上一点说明都没有，用户会以为已经定位过；
 * 等不到读数（室内 / 信号差）不提，用户点「定位」时自然会看到原因。
 */
private fun locate(
    context: android.content.Context,
    viewModel: BikeMapViewModel,
    scope: kotlinx.coroutines.CoroutineScope,
    silent: Boolean,
    onIssue: suspend (LocateResult.Failed) -> Unit,
) {
    viewModel.setLocating(true)
    scope.launch {
        val first = try {
            BikeLocator.currentLocation(context)
        } finally {
            viewModel.setLocating(false)
        }
        when (first) {
            is LocateResult.Ok ->
                viewModel.onLocated(
                    first.lat,
                    first.lng,
                    first.accuracyMeters,
                    animated = !silent,
                    fromCache = first.source == "session",
                )
            is LocateResult.Failed -> {
                if (!silent || first.actionable) onIssue(first)
                return@launch
            }
        }
        val cached = first as? LocateResult.Ok
        if (cached == null || cached.source != "session") return@launch
        // 转圈已经在第一段收掉了：收敛这一段最多等 8 秒，静默进行，别让按钮一直转
        val live = BikeLocator.currentLocation(context, acceptCached = false)
        if (live !is LocateResult.Ok) return@launch
        if (!shouldRecenterFromCache(cached.lat, cached.lng, live.lat, live.lng, live.accuracyMeters)) {
            return@launch
        }
        viewModel.onLocated(
            live.lat,
            live.lng,
            live.accuracyMeters,
            animated = !silent,
            fromCache = false,
        )
    }
}

/**
 * 标题栏的使用方式 chip（DESIGN §3.9）：**常驻可见**，一眼知道自己在哪一档。
 *
 * 骑行中变灰并给锁定图标：切换会让在案订单从界面消失，是最容易让人以为"车丢了 / 钱没了"
 * 的一刻，所以那一刻不让切（点它只给一句说明）。
 *
 * 竖向内边距 8dp（约 36dp 高，旧版 6dp 只有 32dp）：它决定主动作是什么，是全页点击最
 * 频繁的那一枚之一；再往里垫会把胶囊撑得过粗，触摸区大小与观感的折中就在这里。
 */
@Composable
private fun RideModeChip(
    mode: EbikeUseMode,
    locked: Boolean,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (locked) {
                    scheme.onSurface.copy(alpha = 0.07f)
                } else {
                    scheme.primaryContainer
                },
            )
            .clickable { haptics.tap(); onClick() }
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (locked) {
            AppIcon(
                HugeIcons.Lock,
                contentDescription = null,
                tint = scheme.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.size(13.dp),
                size = 13.dp,
            )
        }
        Text(
            text = mode.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (locked) {
                scheme.onSurface.copy(alpha = 0.5f)
            } else {
                scheme.onPrimaryContainer
            },
        )
        AppIcon(
            HugeIcons.ChevronDown,
            contentDescription = null,
            tint = if (locked) {
                scheme.onSurface.copy(alpha = 0.4f)
            } else {
                scheme.onPrimaryContainer
            },
            modifier = Modifier.size(14.dp),
            size = 14.dp,
        )
    }
}
