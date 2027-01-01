package edu.jxslu.schedule

import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import edu.jxslu.schedule.data.prefs.DisplayPrefs
import edu.jxslu.schedule.data.repo.AppShellPrefs
import edu.jxslu.schedule.data.net.NetworkGuard
import edu.jxslu.schedule.data.qiekj.QiekjAutoSignInRunner
import edu.jxslu.schedule.ui.reminder.QiekjSignInNoticeBus
import edu.jxslu.schedule.ui.reminder.QiekjSignInNoticeHost
import edu.jxslu.schedule.ui.announcement.AnnouncementPopupHost
import edu.jxslu.schedule.data.prefs.OnboardingSyncOutcome
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.washerScanIntent
import edu.jxslu.schedule.ui.common.DialogWindowFadeEffect
import edu.jxslu.schedule.ui.common.VpnBlockHost
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.postNotice
import edu.jxslu.schedule.ui.common.rememberQuickScan
import edu.jxslu.schedule.ui.campus.CampusPayResultDialogHost
import edu.jxslu.schedule.ui.jw.JwHubScreen
import edu.jxslu.schedule.ui.jwvw.JwImportOutcomeEffect
import edu.jxslu.schedule.ui.jwvw.JwImportMode
import edu.jxslu.schedule.ui.jwvw.SCHEDULE_IMPORT_CAVEAT
import edu.jxslu.schedule.ui.reminder.DormRepairReminder
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.isRuntimeShaderSupported
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.LocalBottomBarClearance
import edu.jxslu.schedule.ui.common.LocalBottomBarVisibleRequest
import edu.jxslu.schedule.ui.common.ManualRefresh
import edu.jxslu.schedule.ui.common.StackedDrawerState
import edu.jxslu.schedule.ui.life.RechargeHost
import edu.jxslu.schedule.ui.life.RechargeKind
import edu.jxslu.schedule.domain.EbikeFreeRide
import edu.jxslu.schedule.domain.EbikeUseMode
import edu.jxslu.schedule.domain.QuickScanTarget
import edu.jxslu.schedule.domain.capabilities
import edu.jxslu.schedule.domain.quickScanTargetOf
import edu.jxslu.schedule.ui.common.AppPermissions
import edu.jxslu.schedule.ui.ebike.AmapMaps
import edu.jxslu.schedule.ui.life.ServiceActiveFlags
import edu.jxslu.schedule.ui.life.SideDrawerContent
import edu.jxslu.schedule.ui.qzxy.QzxyEntrySheet
import edu.jxslu.schedule.ui.ujing.UjingEntrySheet
import edu.jxslu.schedule.ui.water.WaterEntrySheet
import com.google.zxing.client.android.Intents
import edu.jxslu.schedule.ui.theme.JuwTheme
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleTabBar
import edu.jxslu.schedule.ui.theme.apple.AppleTabItem
import edu.jxslu.schedule.ui.theme.apple.AppleDockBarHeightDp
import edu.jxslu.schedule.ui.theme.apple.AppleDockBottomMarginDp
import edu.jxslu.schedule.ui.theme.apple.AppleDockMaxWidthDp
import edu.jxslu.schedule.ui.theme.apple.AppleDockOuterHorizontalPaddingDp
import edu.jxslu.schedule.ui.theme.apple.AppleFilledTabIcons
import edu.jxslu.schedule.ui.theme.apple.AppleMaterialTier
import edu.jxslu.schedule.ui.theme.apple.AppleTheme
import edu.jxslu.schedule.ui.theme.apple.appleGlassPolicy
import edu.jxslu.schedule.ui.theme.apple.LocalAppleMaterialTier
import edu.jxslu.schedule.ui.theme.apple.LocalAppleBackdrop
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.semanticColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import edu.jxslu.schedule.ui.today.TodayScreen
import edu.jxslu.schedule.ui.water.WaterViewModel
import edu.jxslu.schedule.ui.widget.TodayWidgetRefresh
import edu.jxslu.schedule.data.qzxy.QzxyBluetoothScanner
import edu.jxslu.schedule.ui.qzxy.QzxyViewModel
import edu.jxslu.schedule.ui.week.WeekScreen
import edu.jxslu.schedule.ui.week.ScheduleBackgroundLayer
import edu.jxslu.schedule.domain.BgScale
import edu.jxslu.schedule.domain.FontScalePolicy
import edu.jxslu.schedule.domain.StartPage
import edu.jxslu.schedule.domain.ThemeMode
import edu.jxslu.schedule.domain.ThemePalette
import edu.jxslu.schedule.domain.ThemeStyle
import edu.jxslu.schedule.domain.WenquRules
import me.rerere.hugeicons.stroke.Book01
import me.rerere.hugeicons.stroke.Calendar01
import me.rerere.hugeicons.stroke.School01
import me.rerere.hugeicons.HugeIcons

class MainActivity : ComponentActivity() {
    /**
     * 小组件网格区点击带来的目标 Tab（DESIGN §3.6）：`Intent` extra [EXTRA_ROUTE]。
     *
     * 用 `mutableStateOf` 承接：实例复用（`SINGLE_TOP`）时在 [onNewIntent] 里更新，
     * 组合读 State 后 `LaunchedEffect` 跳转并把值消费掉（置空），
     * 免得用户手动切走后又被弹回课表。
     *
     * **只在首次创建时读 Intent**：`savedInstanceState != null` 说明是转屏/重建，
     * 此时 Intent 还是上次那份，重读会把用户从当前 Tab 再拽回课表（而 extra 还在，
     * `onNewIntent` 那条消费路径没走过）。重建后的 Tab 由 NavController 自身恢复。
     */
    private val pendingRoute = mutableStateOf<String?>(null)

    /**
     * 待打开的二级页队列（DESIGN §3.1）。两条来源：
     * - 通知跳板（作业提醒 / 调课检测）带的定位参数，长度 1；
     * - 从桌面图标重新进前台时按 [SubpageStack] 记录的窗口链放回，可能多层。
     *
     * 与 [pendingRoute] 同形态：`mutableStateOf` + 组合里读 → `LaunchedEffect` 消费后置空，
     * 免得每次重组都把用户又推回那个二级页。
     */
    private val pendingSubpages = mutableStateOf<List<SubpageRequest>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 桌面图标点击（NEW_TASK|RESET_TASK_IF_NEEDED）实测会在栈顶**新压一个
        // MainActivity**，而下面那套窗口（含二级页）原样还在。这个多余实例不是
        // task 的根，说明栈下面就是我们自己：把它关掉、连 setContent 都别走，
        // 系统会把任务栈带到前台，露出用户离开时那一页——二级页不被销毁，
        // 状态、滚动位置、地图视野全都在（这才是「真正的窗口保活」）。
        //
        // 判据必须带 CATEGORY_LAUNCHER + ACTION_MAIN：小组件点击（SINGLE_TOP|CLEAR_TOP）
        // 与通知跳板（我们自己拼的显式 intent）都不带这两个，它们该正常起窗口。
        // 真机四种 launchMode 组合的对比记在 AndroidManifest 那条注释里。
        if (!isTaskRoot() &&
            intent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
            intent.action == Intent.ACTION_MAIN
        ) {
            finish()
            return
        }
        // 引导窗口还活着时，小组件 / 通知跳板 / 桌面快捷方式再把 MainActivity 叠上来，
        // 会在底下那层引导没退场的情况下浮出一个新的今日页；引导完成后一按返回就
        // 露出僵尸引导（2026-09-28 真机踩过）。此时直接退位，让底下的引导继续——
        // 引导期间小组件的跳转路由本来就无处可去（课表还没导入）。
        if (savedInstanceState == null && OnboardingActivity.liveInstances > 0) {
            finish()
            return
        }
        // 冷启动就带着二级页定位（通知跳板）：**记下来，等 setContent 之后同步启动**。
        // 不走 pendingSubpages 队列——那条走 JuwApp 里的 LaunchedEffect，要等首帧组合
        // 跑完才执行，用户先看到一帧今日页、再滑出二级页（2026-11-06 用户报「先跳首页
        // 再跳二级页」）。这里同步 startActivity，主窗口还没走到首帧就被盖住，等于直接进页。
        val coldStartSubpage = if (savedInstanceState == null) SubpageRequest.from(intent) else null
        // 小组件 / 快捷磁贴 / 登录失效通知走 EXTRA_ROUTE，落二级页的那几种与通知跳板是同一个
        // 毛病（先闪一帧今日页），这里一并同步启动；课表 Tab 那条仍交给 JuwApp 的 LaunchedEffect。
        val coldStartRoute = if (savedInstanceState == null) intent?.getStringExtra(EXTRA_ROUTE) else null
        val coldStartRouteScreen = subpageForRoute(coldStartRoute)
        if (savedInstanceState == null) {
            // task 与进程都是新的：窗口链只可能是「用户把 App 从最近任务划掉」留下的残影，
            // 留着会让下一次点图标凭空落进某个二级页。只在真是根实例时清——
            // 上面那条 finish 路径的实例不该动记录
            if (isTaskRoot()) SubpageStack.clear()
            // 二级页型 route 下面已同步启动，不能再留在状态里（否则 JuwApp 会再开一次）；
            // 课表 Tab / 旧生活页仍走状态
            pendingRoute.value = if (coldStartRouteScreen == null) coldStartRoute else null
            // 队列只留给热启动（onNewIntent）那条路径
            pendingSubpages.value = emptyList()
        }
        // 预报名仪表板重开（DESIGN §4.45，2026-10-21）：预报名/结果通知的落点带这个 extra，
        // 读到就请求弹面板（突破「用户关过不再自动弹」；没在跑时 reopen 是无害空操作）。
        if (intent?.getBooleanExtra(
                edu.jxslu.schedule.ui.wenqu.EXTRA_DASH_REOPEN, false,
            ) == true
        ) {
            edu.jxslu.schedule.ui.wenqu.WenquPreregDashboardHost.reopen()
        }
        enableEdgeToEdge()
        // 首次配置引导（DESIGN §3.16）：只服务新安装——老用户没有 onboarding_seen 键，
        // 不弹引导，只在「我的」页显示登录状态卡。读一次就定，不让它跟 Flow 变。
        // `displayDataStore` 的进程首读已由 JuwApplication 在安装 NetworkGuard 前完成
        // （读取 vpnGuardEnabled 开关）；这里顺带取显示偏好与首启标记，后面 `JuwRoot`
        // 的主题快照与悬浮栏直接吃 [startupSnapshotBlocking] 的缓存，不再各起一次 `runBlocking`。
        // 引导是不透明全屏窗口，主界面照常 setContent 也看不到底下，用户感知就是
        // 「打开就是引导」。
        val startedOnboarding = savedInstanceState == null && shouldShowOnboarding()
        if (startedOnboarding) {
            OnboardingActivity.start(this)
        }
        setContent {
            JuwRoot {
                JuwApp(pendingRoute = pendingRoute, pendingSubpages = pendingSubpages)
            }
        }
        // 同步启动二级页：setContent 只把组合排上队、还没到首帧，这里 startActivity
        // 之后主窗口不会被绘制，观感就是「点通知直接进目标页」。
        // 引导窗口刚起时不叠——那会儿课表还没导入，落点没有意义（与上面那条 finish 同一口径）。
        if (!startedOnboarding) {
            // VPN / 代理开着时先不叠二级页：把落点转存给 JuwApp 的 LaunchedEffect，
            // 用户关掉 VPN、点「已关闭，重启」后业务树恢复时再打开。
            val vpnBlocked = NetworkGuard.isBlocked()
            if (coldStartSubpage != null) {
                if (vpnBlocked) {
                    pendingSubpages.value = listOf(coldStartSubpage)
                } else {
                    openSubpage(this, coldStartSubpage)
                }
            } else if (coldStartRouteScreen != null) {
                if (vpnBlocked) {
                    // blocked 时不武装开水令牌：令牌是进程内单槽、没有 TTL，万一 pendingRoute
                    // 被后续通知覆盖，残留令牌会在用户手动进开水页时误开阀（会计费）
                    pendingRoute.value = coldStartRoute
                } else {
                    // 「去开水」胶囊（_start）在进页前武装一次性令牌，页面首帧消费后自动开水
                    if (coldStartRoute == ROUTE_WATER_START || coldStartRoute == ROUTE_QZXY_START) {
                        WaterAutoStart.arm(coldStartRouteScreen)
                    }
                    openSubpage(this, SubpageRequest(screen = coldStartRouteScreen))
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        edu.jxslu.schedule.data.diag.DiagLog.event("refresh", "foreground")
        // 更新检查在回前台时立即发起（IO 线程，不占首帧）；10 分钟内不重复请求，
        // 失败后的短退避与「稍后更新」都由 UpdateCenter 统一处理。
        Graph.updateCenter(this).onForeground()
        // 公告：冷启动 / 回前台拉取 feed 并（仅进程首次启动）组装未读弹窗队列；
        // 10 分钟节流、断网静默、离线先显本地历史，全部由 AnnouncementCenter 负责。
        Graph.announcementCenter(this).onForeground()
        // 桌面小组件（DESIGN §3.6）：回前台补一次刷新。此前只有冷启动（Application.onCreate）
        // 和写库才刷，进程活着时从桌面点进来再退出去，卡片上的倒计时/状态停在上次快照上。
        // refreshNow 内部先查有没有实例，没实例是廉价空跑；无网络、无新增唤醒。
        Graph.appScope.launch {
            TodayWidgetRefresh.refreshNow(applicationContext)
        }
        // 宿舍报修（DESIGN §4.49）：只在回到前台时核对（不做后台轮询）。
        // 30 分钟内不重复打接口，闸门在 DormRepairSync 里；用 applicationContext 不持有 Activity。
        Graph.appScope.launch {
            if (NetworkGuard.isBlocked()) return@launch
            DormRepairReminder.checkOnAppOpen(applicationContext)
        }
        // 校园通知（DESIGN §4.53.1）：回前台补一次抓取，角标才是新的；30 分钟节流在仓库里，
        // 显示开关关着 / 没有勾选来源内部直接返回。不做后台轮询。
        Graph.appScope.launch {
            if (NetworkGuard.isBlocked()) return@launch
            Graph.campusNoticeRepository(applicationContext).refreshIfStale()
        }
        // 胖乖每日签到（默认关）：开关开着时每天首次回到前台检查一次；
        // 已签到 / 未登录 / 开关关都内部跳过，失败不写日期，下次打开还能重试。
        // 本次真签到成功经 QiekjSignInNoticeBus 落到壳层底部提示卡（组合内才有
        // shellSnackbar，这里只管发）；已签与失败不发。
        Graph.appScope.launch {
            if (NetworkGuard.isBlocked()) return@launch
            QiekjAutoSignInRunner.runIfDue(
                prefs = Graph.displayPrefs(applicationContext),
                repo = Graph.qiekj(applicationContext),
                onFreshSignIn = QiekjSignInNoticeBus::publish,
            )
        }
    }

    override fun onStop() {
        super.onStop()
        Graph.updateCenter(this).onBackground()
        Graph.announcementCenter(this).onBackground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 预报名仪表板重开（DESIGN §4.45，2026-10-21）：通知落点带这个 extra 就请求弹面板
        // ——进程活着但用户关过面板时，自动弹的「回前台」路径不会触发，靠这里补。
        if (intent.getBooleanExtra(
                edu.jxslu.schedule.ui.wenqu.EXTRA_DASH_REOPEN, false,
            )
        ) {
            edu.jxslu.schedule.ui.wenqu.WenquPreregDashboardHost.reopen()
        }
        // 通知跳板：带二级页定位参数
        val subpage = SubpageRequest.from(intent)
        if (subpage != null) {
            pendingRoute.value = null
            pendingSubpages.value = listOf(subpage)
            return
        }
        val route = intent.getStringExtra(EXTRA_ROUTE)
        if (route != null) {
            pendingRoute.value = route
            return
        }
        // 没有业务 extra，且是桌面图标那类 LAUNCHER 入口：singleTask 的 clearTop 已经把
        // 栈上的二级页拆掉，这里按记录把窗口链放回去（DESIGN §3.1）。
        // 判据必须带 action/category：小组件整卡的 intent 同样没有 extra，
        // 但它的语义是「回今日页」，不该被恢复逻辑截走。
        val fromLauncher = intent.action == Intent.ACTION_MAIN &&
            intent.categories?.contains(Intent.CATEGORY_LAUNCHER) == true
        if (fromLauncher) {
            // 只在「记录在、窗口没了」时补：二级页还活着说明它只是被前置，什么都不用做
            // （pendingRestore 内部已经带这道门）。同步启动，不走组合里的 LaunchedEffect：
            // onNewIntent 发生在窗口被带到前台、首帧绘制之前，这里启动的二级页能与主界面同一批上屏
            val restore = SubpageStack.pendingRestore()
            if (NetworkGuard.isBlocked()) {
                // VPN / 代理开着时先转存：现在启动会在弹窗后面叠一层窗口，
                // 等用户关掉、点「已关闭，重启」后由 JuwApp 的 LaunchedEffect 打开
                pendingSubpages.value = restore
            } else {
                restore.forEach { openSubpage(this, it) }
            }
        }
    }
}

/** 小组件传来的目标 Tab 的 extra 键；只在「网格区点击」时带上（整卡点击不带，落今日页）。 */
internal const val EXTRA_ROUTE = "edu.jxslu.schedule.extra.ROUTE"

/** [EXTRA_ROUTE] 的取值：课表 Tab。 */
internal const val ROUTE_WEEK = "week"

/**
 * [EXTRA_ROUTE] 的取值：旧版「生活」Tab（2026-10-22 页面已删）。
 * 只留着兼容升级前已发出去的余额通知 PendingIntent；收到后统一落今日页。
 */
internal const val ROUTE_LIFE = "life"

/** [EXTRA_ROUTE] 的取值：我的 Tab（登录失效通知的落点，DESIGN §3.16）。 */
internal const val ROUTE_ME = "me"

/** [EXTRA_ROUTE] 的取值：生活小组件整卡 → 付款码页（DESIGN §3.6 二条目改版，2026-09-27）。 */
internal const val ROUTE_PAY_CODE = "pay_code"

/** [EXTRA_ROUTE] 的取值：生活小组件的电费副行 → 缴费账单·用电统计页。 */
internal const val ROUTE_POWER_BILL = "power_bill"

/** [EXTRA_ROUTE] 的取值：校园卡小组件未开凭证 → 校园卡设置页。 */
internal const val ROUTE_CAMPUS_CARD = "campus_card"

/** [EXTRA_ROUTE] 的取值：胖乖开水小组件整卡 → 开水页（DESIGN §3.6「开水两卡」，2026-09-28）。 */
internal const val ROUTE_WATER = "water"

/** [EXTRA_ROUTE] 的取值：趣智开水小组件整卡 → 趣智校园页（同上）。 */
internal const val ROUTE_QZXY = "qzxy"

/**
 * [EXTRA_ROUTE] 的取值：胖乖开水卡胶囊「去开水」→ 开水页并**自动开水**
 * （2026-09-28 用户拍板：只有胶囊直达，整卡其余位置只进页面）。
 * 与 [ROUTE_WATER] 的差别仅在武装 [WaterAutoStart] 令牌。
 */
internal const val ROUTE_WATER_START = "water_start"

/** [EXTRA_ROUTE] 的取值：趣智开水卡胶囊「去开水」→ 趣智页并自动开阀（同上）。 */
internal const val ROUTE_QZXY_START = "qzxy_start"

/**
 * [EXTRA_ROUTE] → 二级页（桌面小组件 / 快捷磁贴 / 登录失效通知的落点）。
 * null = 这条路由不是二级页（课表 Tab、旧生活页），交给 `JuwApp` 的 `LaunchedEffect` 处理。
 *
 * **单一出处**：`MainActivity.onCreate`（冷启动同步启动）与 `JuwApp`（热启动）共用这一份映射。
 * 别在两处各写一遍 `when`——加一条新落点时漏改一处，表现就是「冷启动进得去、热启动进不去」。
 */
internal fun subpageForRoute(route: String?): SubpageScreen? = when (route) {
    // 「我的」不再是 Tab（2026-10-20 收进侧栏）：登录失效通知原本落这一页，
    // 现在直接落「账号与登录」——它才是那类通知真正要人处理的地方
    ROUTE_ME -> SubpageScreen.ACCOUNTS
    ROUTE_PAY_CODE -> SubpageScreen.PAY_CODE
    ROUTE_POWER_BILL -> SubpageScreen.POWER_BILL
    ROUTE_WATER, ROUTE_WATER_START -> SubpageScreen.WATER
    ROUTE_QZXY, ROUTE_QZXY_START -> SubpageScreen.QZXY
    ROUTE_CAMPUS_CARD -> SubpageScreen.CAMPUS_CARD_SETTINGS
    else -> null
}

/**
 * 主题首帧快照（进程级，2026-09-28）。
 *
 * DataStore 第一份数据必然晚于任何窗口的首帧，而「外观与交互」这类二级页每次打开都是
 * 新建的独立窗口、都要过一次空窗期。没有快照时首帧只能按默认值渲染——用户会看到
 * 「先闪一下默认主题、再跳成自己选的配色」（2026-09-28 用户反馈）。动态取色开关与
 * 深浅模式同理，一并快照。做法与 [floatingNavBarEffective] 同源：首次同步读一份真值，
 * 此后每个窗口真值到达时回写刷新，后续窗口直接吃缓存、不再阻塞主线程。
 *
 * 与 [floatingNavBarEffective] 的区别：主题**不冻结**——它本就实时生效，快照只在
 * 首帧与真值之间垫一脚；用户改完配色，下一个窗口的首帧就用新值。
 *
 * 2026-10-09 起「固定字体大小」（字体缩放锁定）也吃这份快照：它与主题同属
 * 「首帧就得按真值渲染」的即时项，关掉开关的用户不该先看到一帧固定字号再跳。
 */
private data class ThemeSnapshot(
    val themeMode: ThemeMode,
    val dynamicColor: Boolean,
    val palette: ThemePalette,
    /** 字体缩放锁定（「固定字体大小」）：首帧也要用真值，否则关掉开关的窗口会先渲染一帧固定字号。 */
    val fontScaleLocked: Boolean,
    /** 主题风格（默认 / 苹果风）：所有 Activity 共用，首帧也要按真值包 [AppleTheme]。 */
    val themeStyle: ThemeStyle,
)

private var themeSnapshot: ThemeSnapshot? = null

/**
 * 主题风格「重启生效」（2026-12-25 真机反馈）：进程内只读一次启动时的持久值并冻结。
 * 外观页切换主题风格只落盘 + 提示，不触发 JuwRoot 换肤；所有窗口（主界面 / 设置 / 二级页）
 * 本次进程保持同一风格，下次冷启动才生效。与「启动页」同属重启生效项，但主题作用于全部
 * 窗口，所以冻结在进程级而不是窗口级。只读 [startupSnapshotBlocking]（进程首读的同一份）。
 */
private var effectiveThemeStyle: ThemeStyle? = null

internal fun effectiveThemeStyleBlocking(): ThemeStyle =
    effectiveThemeStyle ?: startupSnapshotBlocking().prefs.themeStyle.also { effectiveThemeStyle = it }

/**
 * 启动期一次性预载的显示偏好 + 首启标记（2026-10-02 立，2026-11-06 收口）。
 *
 * 2026-12-24 补：`displayDataStore` 的进程首读已前移到 `JuwApplication.onCreate`
 * （VPN / 代理检测开关必须在 `NetworkGuard.install` 的同步首检前读到）。这里的读取
 * 与后续主题快照、悬浮栏都命中同一 DataStore 实例的内存缓存；下面所述是首读前移之前的历史。
 *
 * 主线程上同步读 DataStore 的点位原本是**三处独立的 `runBlocking { ….first() }`**
 * （首启标记 / 主题快照 / 悬浮栏）。首次读盘是真磁盘 IO，而其中最要命的一处
 * （[shouldShowOnboarding]）发生在 `setContent` **之前**，等于把整个 `displayDataStore`
 * 文件的首读压在首帧前的主线程上。
 *
 * 现在把「显示偏好 + `onboarding_seen`」放进**同一个 `runBlocking`**——两个键同属一份
 * `displayDataStore`，一次读完。主题快照与悬浮栏都吃这份缓存
 * （前者每窗口回写垫首帧，后者本来就是「重启生效」的冻结语义）。
 *
 * shortcut: 真实收益是**少两次 `runBlocking` + 两次 Flow 收集**（µs 级），不是「少两次磁盘读」
 * ——旧版 `shouldShowOnboarding()` 那一读就已经是整份 DataStore 的冷读，后面两处本来吃缓存
 * （2026-11-06 交叉复核纠正了这条注释原来的说法）。
 *
 * **`onboarding_seen` 不进快照**（2026-11-06 收尾复核）：它是会变的键——用户走完引导当场写入，
 * 而快照是进程级常量。缓存它会让「新装 → 走完引导 → 返回键退出（进程未死）→ 再从桌面进入」
 * 重复走一遍引导：新实例 `savedInstanceState == null`，`isFreshInstall` 在全新安装上恒为
 * true，挡不住。现在 `shouldShowOnboarding()` 每次现读（此时 DataStore 已被本快照读热，
 * 不碰磁盘）。
 *
 * **启动页仍单独真读**（[resolveStartRouteBlocking]）：它的 KDoc 承诺「重开窗口就取
 * 当时的偏好」，进程级缓存会把这语义退化成「重启生效」。那是唯一剩下的主线程读，
 * 且此时 DataStore 已热在内存里、不碰磁盘——不值得为省它换掉一个已文档化的语义。
 */
private data class StartupSnapshot(
    val prefs: DisplayPrefs,
)

/** 进程级快照。**只在主线程访问**：三个调用点都在 `onCreate` / 首帧组合里，无需同步。 */
private var startupSnapshot: StartupSnapshot? = null

private fun startupSnapshotBlocking(): StartupSnapshot = startupSnapshot ?: runCatching {
    runBlocking {
        StartupSnapshot(Graph.repository(Graph.appContext).displayPrefs.first())
    }
}.getOrDefault(StartupSnapshot(DisplayPrefs()))
    .also { startupSnapshot = it }

private fun readThemeSnapshotBlocking(): ThemeSnapshot = startupSnapshotBlocking().prefs.let {
    ThemeSnapshot(it.themeMode, it.dynamicColor, it.themePalette, it.fontScaleLocked, it.themeStyle)
}

/**
 * 主题在根上解析：深浅色由显示偏好里的 [ThemeMode] 决定（默认跟随系统），
 * 强制浅/深时忽略系统设置。放在 setContent 最外层，全 App（含弹层）统一生效。
 * 主界面与教务导入 Activity 共用，保证两个窗口深浅色一致。
 */
@Composable
internal fun JuwRoot(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs by Graph.repository(context).displayPrefs
        .collectAsStateWithLifecycle(initialValue = null)
    // 真值到达前用进程快照兜首帧（不是默认值，见 ThemeSnapshot 的 KDoc）
    val snapshot = themeSnapshot ?: readThemeSnapshotBlocking().also { themeSnapshot = it }
    val themeMode = prefs?.themeMode ?: snapshot.themeMode
    val dynamicColor = prefs?.dynamicColor ?: snapshot.dynamicColor
    val palette = prefs?.themePalette ?: snapshot.palette
    val fontScaleLocked = prefs?.fontScaleLocked ?: snapshot.fontScaleLocked
    // 主题风格重启生效：不读实时 prefs.themeStyle，进程内冻结为启动时的值（见 effectiveThemeStyleBlocking）。
    val themeStyle = remember { effectiveThemeStyleBlocking() }
    // 真值到达（或用户改了）就回写快照，供下一个窗口的首帧直接用
    if (prefs != null) {
        themeSnapshot = ThemeSnapshot(themeMode, dynamicColor, palette, fontScaleLocked, themeStyle)
    }
    val darkTheme = when (themeMode) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        ThemeMode.System -> isSystemInDarkTheme()
    }
    // Glasmio 0.1.7：Android 13+（API 33）才支持 AGSL 折射/玻璃材质；
    // Android 12/12L 强制关闭 Liquid Glass 并开启「降低透明度」，与 MeiloX 同口径。
    val shaderEffectsSupported = isRuntimeShaderSupported()
    val glassPolicy = remember(
        shaderEffectsSupported,
        prefs?.liquidGlassEnabled,
        prefs?.reduceTransparency,
    ) {
        appleGlassPolicy(
            shaderEffectsSupported = shaderEffectsSupported,
            liquidGlassEnabled = prefs?.liquidGlassEnabled ?: true,
            reduceTransparency = prefs?.reduceTransparency ?: false,
        )
    }
    val glassAppearance = remember(glassPolicy) {
        GlassAppearance(
            liquidGlassEnabled = glassPolicy.liquidGlassEnabled,
            reduceTransparency = glassPolicy.reduceTransparency,
        )
    }
    var legacyGlassNoticeDismissed by rememberSaveable { mutableStateOf(false) }
    val showLegacyGlassNotice = themeStyle == ThemeStyle.Apple && !shaderEffectsSupported &&
        !legacyGlassNoticeDismissed && prefs?.legacyGlassNoticeShown != true
    val scope = rememberCoroutineScope()
    val dismissLegacyGlassNotice: () -> Unit = {
        legacyGlassNoticeDismissed = true
        scope.launch { Graph.repository(context).setLegacyGlassNoticeShown() }
    }
    // 动态取色默认关；关着时用内置配色里选中的那套（默认晴空蓝），开着才跟壁纸
    JuwTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        palette = palette,
    ) {
        // 苹果风从 JuwRoot 统一包住全部窗口（主界面 / 设置 / 二级页 / 独立 Activity），
        // 避免每个页面各自判断 themeStyle；默认主题直接透传，不改变原 Material3 树。
        CompositionLocalProvider(LocalGlassAppearance provides glassAppearance) {
            AppleTheme(enabled = themeStyle == ThemeStyle.Apple, palette = palette) {
                if (showLegacyGlassNotice) {
                    GlasmioAlertDialog(
                        onDismissRequest = dismissLegacyGlassNotice,
                        visible = true,
                        title = stringResource(R.string.apple_legacy_glass_notice_title),
                        message = stringResource(R.string.apple_legacy_glass_notice_message),
                        // AppleTheme 的 LocalBlurBackdrop：画布底 + 本窗口页面内容的共享捕获
                        backdrop = LocalBlurBackdrop.current,
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(android.R.string.ok),
                                onClick = dismissLegacyGlassNotice,
                            ),
                        ),
                    )
                }
                // 字体缩放锁定（「固定字体大小」，默认开）：全 App 唯一的字形缩放覆盖点。
                // 立即生效：开关一动，displayPrefs 发射，这里跟着重组
                ProvideFixedFontScale(locked = fontScaleLocked) {
                    // VPN / 代理拦截（2026-12-12）：blocked 时不组合业务树，WebView / 高德地图 /
                    // ViewModel 的初始化请求都不会发生；中途切 blocked 时已有的 WebView 随
                    // AndroidView 的 onRelease 销毁。正常（无 VPN）时零额外节点。
                    VpnBlockHost {
                        // 预报名仪表板（DESIGN §4.45，2026-10-21）：JuwRoot 是全 App 共用根，
                        // 主窗口与设置等独立窗口都会弹；与内容同级，弹层压在页面之上。
                        edu.jxslu.schedule.ui.wenqu.WenquPreregDashboardHost()
                        content()
                    }
                }
            }
        }
    }
}

/**
 * 字体缩放锁定（「固定字体大小」）：把 Compose 树的 `fontScale` 钉在
 * [FontScalePolicy.effectiveFontScale] 的结果上（固定 0.9×）。
 *
 * 只覆盖 `fontScale`——密度（dp/px）原样透传，图标、间距、命中区、自适应行高
 * 等一切按 dp 的几何都不受影响；`sp` 的换算从此与系统「字体大小」设置脱钩。
 * 弹层 / 底部弹层 / 下拉菜单是同一合成树的子组合，继承这层 `LocalDensity`，无需各自处理。
 *
 * 未锁定时与系统值恒等，不额外包一层 Provider（避免无谓的 Density 实例）。
 */
@Composable
private fun ProvideFixedFontScale(locked: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scale = FontScalePolicy.effectiveFontScale(locked, density.fontScale)
    if (scale == density.fontScale) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, scale),
        ) {
            content()
        }
    }
}

/**
 * 启动期冻结的底栏形态（悬浮导航栏开关，DESIGN §4.22）。
 *
 * 首帧前同步读 DataStore 一次并缓存为进程常量：悬浮/普通两套底栏的
 * Scaffold 几何完全不同，跟着 Flow 在启动中变会让用户先看到普通底栏
 * 再跳成悬浮（2026-09-24 用户反馈的割裂感）。因此形态**重启生效**：
 * 运行中切开关只写偏好，当前会话不再改 UI，「外观与交互」页会提示重启。
 */
private var floatingNavBarEffective: Boolean? = null

private fun resolveFloatingNavBarBlocking(): Boolean = startupSnapshotBlocking().prefs.floatingNavBar

/**
 * 解析启动页（设置 → 应用 → 外观与交互 → 启动页，DESIGN §3.3）。
 *
 * 调用点用 `remember {}` 把它按**窗口**读死一次（不是进程级 var）：`NavHost` 的
 * `startDestination` 跟着 Flow 中途变，Compose Navigation 会重建整张导航图
 * （`remember(route, startDestination, builder)` 的 key 变了），用户会被弹回起点；
 * 而挂 `remember` 的好处是重开窗口就取当时的偏好，进程还活着但窗口被重建的情况
 * （退回桌面再来、从最近任务划掉重进）也能立刻生效——比悬浮导航栏那个进程级
 * [floatingNavBarEffective] 更贴合「启动页」的语义。
 *
 * 终审修正（2026-10-02）：保持**每次真读**、不走 [startupSnapshotBlocking] 进程缓存——
 * 缓存会让「重开窗口生效」退化成「重启生效」。DataStore 首读后全走内存缓存，
 * 这里的成本只剩内存读（2026-11-06 起它是启动期**唯一**剩下的主线程读，见
 * [startupSnapshotBlocking]）。
 *
 * 旧版「生活 / 我的」启动页选择落回今日页：那两个 Tab 已删除（设置里也不显示），
 * 再落在没有入口的 Tab 上用户连怎么返回都找不到。判据与设置页选中态共用 [StartPage.effectivePage]。
 */
private fun resolveStartRouteBlocking(): String = runBlocking {
    val prefs = Graph.repository(Graph.appContext).displayPrefs.first()
    StartPage.effectivePage(prefs.startPage).route()
}

/**
 * 这次启动要不要弹首启引导（DESIGN §3.16）。
 *
 * 两个条件：`onboarding_seen` 还没写过（没走完过），且**不是覆盖升级**。
 * 前者只认 `onboarding_seen` 这一个键，不认「有没有课表」——导入过课表又清空过的
 * 用户不该被重新引导一遍。
 *
 * 值来自 [StartupSnapshot]（与显示偏好同一次 `runBlocking` 读出）。这里**不再**单独
 * 起一次 `runBlocking`：那一次原本排在 `setContent` 之前，会独自触发整个 DataStore
 * 文件的首读（见 [startupSnapshotBlocking] 的 KDoc）。
 *
 * **debug 包只看前一个条件**：开发与验收时反复覆盖安装，`isFreshInstall` 永远是 false，
 * 引导就再也弹不出来了，只能靠卸载重装——那是给自己找麻烦。release 才需要「老用户
 * 不打扰」这条保护，所以只在那里判安装时间。
 */
private fun shouldShowOnboarding(): Boolean {
    // 先把显示偏好读热（主题 / 悬浮栏要吃它），再读 onboarding_seen——后者**每次现读**：
    // 它在进程生命周期里会变（用户走完引导当场写入），缓存成进程级常量会让新装用户
    // 「返回键退出再进」重复走一遍引导（新实例 savedInstanceState == null，
    // 而 isFreshInstall 在全新安装上恒为 true，挡不住）。
    startupSnapshotBlocking()
    // 读不到就当作「已走过引导」：宁可不引导，也不要在老用户机器上凭空冒出一段引导
    // （与 isFreshInstall 读不到安装信息时返回 false 是同一条保守口径）。
    val seen = runCatching {
        runBlocking { Graph.displayPrefs(Graph.appContext).onboardingSeen.first() }
    }.getOrDefault(true)
    if (seen) return false
    if (BuildConfig.DEBUG) return true
    return isFreshInstall(Graph.appContext)
}

/**
 * 是不是「新安装」，而不是「覆盖升级」（DESIGN §3.16）。
 *
 * **只看 `onboarding_seen` 键不够**：老用户设备上这个键同样不存在（它是新加的），
 * 会被当成首次启动而弹引导——设计要求的是「老用户不打扰」。判据用安装时间：
 * 新装时 `lastUpdateTime` 与 `firstInstallTime` 几乎相同，覆盖安装则后者明显更晚。
 *
 * 用「有没有课表」判不行：导入过课表又清空的用户会被误判成新安装。读不到安装信息时
 * 保守返回 false——宁可不弹，也不要在老用户机器上凭空冒出一段引导。
 */
@Suppress("DEPRECATION")
private fun isFreshInstall(context: android.content.Context): Boolean = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    info.lastUpdateTime - info.firstInstallTime < FRESH_INSTALL_WINDOW_MS
}.getOrDefault(false)

/** 安装与更新的时间差小于这个值就算同一次安装（真机实测覆盖安装会差好几天，取一分钟足够）。 */
private const val FRESH_INSTALL_WINDOW_MS = 60_000L

/** [StartPage] → 导航路由。路由字符串仍只由 [Routes] 定义，这里不重复字面量。 */
private fun StartPage.route(): String = when (this) {
    StartPage.Today -> Routes.TODAY
    StartPage.Week -> Routes.WEEK
    StartPage.Jw -> Routes.JW
    // 生活 / 我的不再占 Tab：旧选择统一落回今日
    StartPage.Life, StartPage.Me -> Routes.TODAY
}

private data class BottomTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

/**
 * 底栏（DESIGN §4.22）。[floating] 决定用哪副形态：
 * - **false（默认）**：整宽 M3 NavigationBar；
 * - **true**：悬浮胶囊，两侧 56dp、离屏幕底 12dp、全圆角 + 阴影 + 半透明底。
 *
 * 主题风格为苹果风时（[LocalAppleStyle] = true），两副形态都改走 [AppleTabBar]；
 * 默认主题完全保持原实现，不受影响。
 */
@Composable
private fun AppBottomBar(
    floating: Boolean,
    tabs: List<BottomTab>,
    currentRoute: String?,
    onSelect: (BottomTab) -> Unit,
    appleBackdrop: Backdrop,
    /** 再点当前 tab（不换页）：由调用方做「当前页滚回顶部」。仅苹果风底栏会回调。 */
    onReselect: (BottomTab) -> Unit = {},
) {
    if (LocalAppleStyle.current) {
        val appleTabs = tabs.map { AppleTabItem(it.route, it.labelRes, it.selectedIcon) }
        val selectApple: (AppleTabItem) -> Unit = { tab ->
            tabs.firstOrNull { it.route == tab.route }?.let(onSelect)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppleDockOuterHorizontalPaddingDp.dp)
                .padding(bottom = AppleDockBottomMarginDp.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppleTabBar(
                tabs = appleTabs,
                currentRoute = currentRoute,
                onSelect = selectApple,
                onReselect = { tab -> tabs.firstOrNull { it.route == tab.route }?.let(onReselect) },
                backdrop = appleBackdrop,
                modifier = Modifier
                    .widthIn(max = AppleDockMaxWidthDp.dp)
                    .fillMaxWidth(),
            )
        }
        return
    }
    if (floating) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 先让开手势条，再留 12dp：胶囊离屏幕底的距离 = 手势条 + 12dp
                .navigationBarsPadding()
                .padding(horizontal = FloatingBarSideMargin)
                .padding(bottom = FloatingBarBottomMargin),
        ) {
            FloatingNavBarPill(tabs = tabs, currentRoute = currentRoute, onSelect = onSelect)
        }
        return
    }
    val colorScheme = MaterialTheme.colorScheme
    NavigationBar(
        containerColor = NavigationBarDefaults.containerColor,
        tonalElevation = NavigationBarDefaults.Elevation,
    ) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab) },
                icon = {
                    AppIcon(
                        imageVector = tab.icon,
                        contentDescription = stringResource(tab.labelRes),
                    )
                },
                label = { Text(stringResource(tab.labelRes)) },
            )
        }
    }
}

/**
 * 悬浮胶囊的左右外缩进：比内容边距大得多，胶囊才读得出「浮在页面上」。
 * 56dp 是照参考形态取的比例（约屏宽 14%），窄了像整宽底栏、宽了三格挤在一起。
 */
private val FloatingBarSideMargin = 56.dp

/** 悬浮胶囊与手势条的间距。 */
private val FloatingBarBottomMargin = 12.dp

/**
 * 侧栏展开时主页面的缩放比例（2026-10-20 用户参考的层级效果）。
 * 0.06 = 缩小到 94%：上下各露出约 3% 的后层，够读出"卡片浮在侧栏之上"，又不至于让字明显变小。
 */
private const val CardShrink = 0.06f

/** 主卡在抽屉完全展开时的圆角上限（2026-10-20 第二版定的 24dp，观感不要动）。 */
private val CardCornerRadius = 24.dp

/** 主卡在抽屉完全展开时的阴影上限（同上）。 */
private val CardShadowElevation = 12.dp

/**
 * 圆角的量化档数：0…[CardCornerSteps] 共 N+1 个 [RoundedCornerShape]，组合期建一次。
 *
 * 为什么量化而不是逐帧 `RoundedCornerShape(24.dp * eased)`：那个写法在
 * `graphicsLayer` 的绘制 lambda 里**每帧新建一个形状对象**。按 1dp 一档后，形状对象变成
 * 组合期建好的常量数组，绘制 lambda 里只剩一次下标 + 一次乘法，一帧少一次小对象分配；
 * 台阶 ≤1dp（280ms 里每档约 12ms），肉眼不可见。
 *
 * shortcut: 收益就到此为止——**别**指望「outline 取值次数下降」：`graphicsLayer` 的 shape
 * 本来就是逐帧读，一次 spring 落定约 20~25 帧，量化前后差别可以忽略（2026-11-06 交叉复核
 * 纠正了这条注释原来的说法）。真正可感的是**拖动期间**（`draggable` 每帧都在改 eased），
 * 若哪天这条路径不热了，退回逐帧 `RoundedCornerShape(24.dp * eased)` 两行也完全正确。
 *
 * **不要图省事把 shape 改成常量 `RoundedCornerShape(24.dp)`**：主卡是 `fillMaxSize()`，
 * 静止态（eased == 0）会裁掉屏幕四个角、露出后层的 `surfaceContainerLow`，
 * 观感就是屏幕上凭空多四个圆角缺口。
 */
private const val CardCornerSteps = 24

/** 侧栏展开时余额静默刷新的节流窗口：用户反复开关侧栏不会连发两轮请求。 */
private const val SIDE_BALANCE_REFRESH_TTL_MILLIS = 60_000L

/** 默认主题底栏图标基准尺寸；苹果风底栏在 AppleTabBar 内单独定尺寸，不读这里。 */
private val TabIconBaseSize = 22.dp

/**
 * 悬浮胶囊的高度（解析值）：行内上下 6dp×2 + 列内上下 6dp×2 + 图标 22dp + 间距 2dp +
 * 文字 labelMedium 行高 16dp。
 * 只在算页面底部净空时用（见 JuwApp），**不去测量组件**：测量要等首帧之后才拿得到，
 * 页面会先按「无净空」摆一次再往上跳。系统字体放大时文字高几 dp，净空少几 dp 无妨。
 */
private val FloatingPillHeight = 64.dp

/**
 * 普通（非悬浮）底栏的解析高度：M3 `NavigationBar` 的默认容器高 80dp。
 * 只用于算壳层提示卡让开底栏的高度，不参与布局测量。
 */
private val PlainBottomBarHeight = 80.dp

/**
 * 悬浮胶囊底栏（DESIGN §4.22，2026-09-22 按用户给的参考形态改；2026-11-06 换指示器）。
 *
 * 全圆角 + 轻阴影 + 半透明底；选中态：**一个**淡主色胶囊 + 图标微放大 +
 * 系统蓝图标/文字，未选中走系统灰。
 *
 * 底色用 `surfaceContainer` 而不是 `surface`：浅色主题下 `surface` 与页面底色几乎同色，
 * 胶囊会读成「一条普通白底栏」，浮不起来。
 *
 * 不用 M3 的 `NavigationBar`：它是按整宽 80dp 设计的，胶囊要的是另一套几何
 * （高度 64dp、外侧留白、圆角 50%）。
 *
 * ## 为什么指示器画在 `drawBehind` 里，而不是 `graphicsLayer { translationX }`
 *
 * 2026-11-06 之前是三格**各自** `animateColorAsState` 亮起——读起来是「三个格子分别点灯」，
 * 不是「一个指示器滑过去」。改成单一底块后，位移有两条路：
 *
 * - `graphicsLayer { translationX = … }`：需要一个**额外的** `Box` 当底块，而它的宽度
 *   得等于「胶囊宽 / 3」——胶囊高度是内容撑出来的，只能再套一层 `matchParentSize()` +
 *   `BoxWithConstraints` 才拿得到槽宽，等于多一个布局节点 + 一次子组合；
 * - `drawBehind`：在 `Row` 自己的绘制阶段按 `size.width / tabs.size` 画一个圆角矩形。
 *   零额外节点、零额外组合，动画值在 draw lambda 里读（**只失效绘制，不触发重组、
 *   不动布局**），与 `ui/common/Skeleton.kt` 的流光同一范式。
 *
 * 两条路都不改布局，但后者更省，所以选它。**不要**退回 `Modifier.offset`——那是每帧
 * 走布局阶段。
 */
@Composable
private fun FloatingNavBarPill(
    tabs: List<BottomTab>,
    currentRoute: String?,
    onSelect: (BottomTab) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    // 选中槽位。-1 = 这一帧还不知道在哪（`currentRoute` 为 null）。
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }
    val indicator = remember { Animatable(0f) }
    // 首帧 `currentRoute` 还是 null（Scaffold 先组合 bottomBar、后组合 NavHost），
    // 此时不能落位：否则拿到真路由时会看到指示器从「今日」滑到启动页。
    // 第一次拿到真槽位直接 snap，之后才走动画。
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect
        if (placed) {
            indicator.animateTo(selectedIndex.toFloat(), Motion.state())
        } else {
            indicator.snapTo(selectedIndex.toFloat())
            placed = true
        }
    }
    val indicatorColor = colorScheme.primary.copy(alpha = 0.12f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(percent = 50),
        color = colorScheme.surfaceContainer.copy(alpha = 0.82f),
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp)
                // 指示器画在子节点**之下**（drawBehind 先于内容绘制）；圆角取半个行高，
                // 与胶囊本身的 `percent = 50` 同形。
                .drawBehind {
                    if (tabs.isEmpty()) return@drawBehind
                    val slot = size.width / tabs.size
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(indicator.value * slot, 0f),
                        size = Size(slot, size.height),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                // 颜色与图标缩放仍是**每格各自**的：它们是"这一格是否选中"的状态交代，
                // 跟着指示器走反而会让未选中的格子读不出变化。
                val contentColor by animateColorAsState(
                    targetValue = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                    animationSpec = Motion.state(),
                    label = "navItemColor",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.18f else 1f,
                    animationSpec = Motion.state(),
                    label = "navItemIconScale",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(percent = 50))
                        // 用 selectable 而不是 clickable：TalkBack 要能读出「已选中的标签页」
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            // 触感**不在这里给**：外层 onSelect 已经调了一次，两处都调就是双击震动
                            onClick = { onSelect(tab) },
                        )
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIcon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier
                            .size(TabIconBaseSize)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor,
                    )
                }
            }
        }
    }
}

// ---- 转场动画 ----
// NavHost 现在只承载三个平级 tab：短促交叉淡入淡出，横向滑动感会误导层级。
// 设置类二级页已全部改为 SubpageActivity 独立窗口（底栏不可达），
// 它们的进出场动画是 Activity 级 overridePendingTransition（右侧推入/退出），不在这里。
//
// 时长统一走 `Motion.state()`（2026-11-06）：原先这里是 `TabFadeMillis = 180`，而课表页
// 背景层的淡入淡出引的是同一个常量、理由写着「两处必须同频」——这就是「一个值在两处
// 各自记一遍」的典型。归到 Motion 之后，"同频"由同一个 spec 工厂保证，不再靠注释提醒。
//
// 四个参数（enter/exit/popEnter/popExit）**不够**：navigation-compose 2.10 的 NavHost 自带
// 预测性返回，手势进度驱动的是另一对 `predictivePopEnterTransition` / `predictivePopExitTransition`，
// 不传时取库默认（进入 fadeIn(spring 1600)、退出 scaleOut(0.7)），按住返回就会把当前页缩成
// 0.7 的悬浮卡叠在上一页上。这两处调用点必须同时传，且与 popEnter/popExit 同一套。

private fun tabEnter(): EnterTransition = fadeIn(Motion.state())

private fun tabExit(): ExitTransition = fadeOut(Motion.state())

/**
 * 首启引导后台同步的结果弹窗（DESIGN §4.17 / §4.29，2026-10-04）：登录后课表、成绩、
 * 学业三项在后台静默同步，引导走完回到主界面时在这里一次性汇报。
 *
 * 每行 = 一个数据项：成功给「查看」入口（成绩 → 成绩页，学业 → 学业页，课表本身就是
 * 主界面不另给入口）；失败显示教务返回的原因 + 下一步出路。**「查看」只跳页不关闭**——
 * 弹窗保持挂起，用户看完回来可以接着看另一项；只有「知道了」（或点弹窗外部）才消费。
 */
@Composable
private fun OnboardingSyncResultDialog(
    outcome: OnboardingSyncOutcome,
    onConsume: () -> Unit,
    onOpenSubpage: (SubpageScreen) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onConsume,
        title = { Text("同步完成") },
        text = {
            // 必须放在弹窗内容槽里：写在 AlertDialog 外面时 LocalView 是页面窗口，
            // 动画挂到了页面上（等于没挂），弹窗仍是瞬间出现 / 抽掉。
            DialogWindowFadeEffect()
            Column {
                OnboardingSyncLine(
                    ok = outcome.scheduleOk,
                    shown = outcome.scheduleTried,
                    okText = if (outcome.scheduleTerms > 0) {
                        "已归档 ${outcome.scheduleTerms} 个学期课表" +
                            (if (outcome.scheduleCount > 0) "（共 ${outcome.scheduleCount} 门）" else "")
                    } else {
                        "课表已导入" + (if (outcome.scheduleCount > 0) "（${outcome.scheduleCount} 门）" else "")
                    },
                    failText = "课表未能自动导入",
                    failReason = outcome.scheduleFailReason,
                    failHint = "在课表页点「导入课表」手动导一遍即可",
                )
                OnboardingSyncLine(
                    ok = outcome.scoreOk,
                    shown = outcome.scoreTried,
                    okText = "成绩已导入" + (if (outcome.scoreCount > 0) "（${outcome.scoreCount} 条）" else ""),
                    failText = "成绩未能自动导入",
                    failReason = outcome.scoreFailReason,
                    failHint = "到「我的 → 学习 → 成绩查询」手动导入即可",
                    onView = { onOpenSubpage(SubpageScreen.SCORES) },
                )
                OnboardingSyncLine(
                    ok = outcome.scholarOk,
                    shown = outcome.scholarTried,
                    okText = "学业完成情况已更新" +
                        (if (outcome.scholarCount > 0) "（${outcome.scholarCount} 条课程）" else ""),
                    failText = "学业完成情况暂未同步",
                    failReason = outcome.scholarFailReason,
                    failHint = "下次进「学业完成情况」页会自动补抓",
                    onView = { onOpenSubpage(SubpageScreen.SCHOLAR) },
                )
                Spacer(Modifier.height(4.dp))
                // 课表那行报的是「已归档 N 个学期课表」，只说明这次解析写进了库：调课 / 停课
                // 这类导入之后才由教务录入的变动抓不到，用户要拿它去教室。说明与结果同屏出现
                // （2026-11-21 用户口径），文案与导入气泡共用一份（[SCHEDULE_IMPORT_CAVEAT]）。
                if (outcome.scheduleTried) {
                    Text(
                        text = "$SCHEDULE_IMPORT_CAVEAT。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    "完成于 " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(outcome.finishedAt)) +
                        " · 成功的项目后续也会随提醒自动更新",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConsume) { Text("知道了") }
        },
    )
}

/** 结果弹窗的一行：状态点 + 主文案（+ 失败原因与出路），成功时行尾可带「查看」。 */
@Composable
private fun OnboardingSyncLine(
    ok: Boolean,
    shown: Boolean,
    okText: String,
    failText: String,
    failReason: String?,
    failHint: String,
    onView: (() -> Unit)? = null,
) {
    if (!shown) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(
                    if (ok) MaterialTheme.semanticColors.success
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                ),
        )
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (ok) okText else failText,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!ok) {
                Text(
                    text = listOfNotNull(
                        failReason?.takeIf { it.isNotBlank() },
                        failHint,
                    ).joinToString("。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }
        if (ok && onView != null) {
            TextButton(onClick = onView) { Text("查看") }
        }
    }
}

@Composable
internal fun JuwApp(
    pendingRoute: MutableState<String?>? = null,
    pendingSubpages: MutableState<List<SubpageRequest>>? = null,
) {
    val context = LocalContext.current
    // 高德地图 SDK 预热（2026-11-18）：等到进共享单车页才第一次 initialize 的话，那一页要多等
    // 几百毫秒。这里在首帧之后先把它跑起来——**只在用户过完首启须知之后**，因为
    // updatePrivacyShow / updatePrivacyAgree 声明的是「已向用户展示隐私政策并取得同意」。
    LaunchedEffect(Unit) {
        if (BuildConfig.AMAP_KEY.isBlank()) return@LaunchedEffect
        val consented = runCatching { Graph.displayPrefs(context).onboardingSeen.first() }
            .getOrDefault(false)
        if (consented) {
            AmapMaps.agreePrivacy(context)
            AmapMaps.prepare(context)
        }
    }
    val navController = rememberNavController()
    val haptics = rememberAppHaptics()
    // 再点当前 tab 的「回到顶部」计数（按路由各一份）：底栏点按当前 tab 时 +1，对应页面观察后把列表滚回顶部。
    // 用 MutableIntState 而不是委托 var：写入不重组 JuwApp 体，只在对应页面的 composable 作用域里读。
    val todayReselectTick = remember { mutableIntStateOf(0) }
    val weekReselectTick = remember { mutableIntStateOf(0) }
    val jwReselectTick = remember { mutableIntStateOf(0) }

    // 层叠抽屉（2026-10-20）：主页面在前、侧栏在后。300dp 是页面完全打开时的位移，
    // 也是侧栏内容的宽度；拖拽 / 吸附 / 返回关闭都在 StackedDrawerState 里。
    val drawerScope = rememberCoroutineScope()
    val drawerDensity = LocalDensity.current
    val drawerMaxOffsetPx = with(drawerDensity) { 300.dp.toPx() }
    val drawerThresholdPx = with(drawerDensity) { 32.dp.toPx() }
    val drawerLockPx = with(drawerDensity) { 20.dp.toPx() }
    val drawer = remember {
        StackedDrawerState(
            scope = drawerScope,
            maxOffsetPx = drawerMaxOffsetPx,
            dragThresholdPx = drawerThresholdPx,
            directionLockPx = drawerLockPx,
            onSettled = { haptics.tap() },
        )
    }
    DrawerBackHandler(drawer)
    // 抽屉主卡的圆角与阴影（见 [CardCornerSteps] 的 KDoc）：形状在组合期一次建好，
    // 阴影只留一个「最大 px」——下面那个每帧都跑的绘制 lambda 里只剩乘法，
    // 不再逐帧 new RoundedCornerShape、也不再逐帧做 Dp→px 换算。
    val cardCornerShapes = remember {
        List(CardCornerSteps + 1) { i ->
            RoundedCornerShape(CardCornerRadius * (i.toFloat() / CardCornerSteps))
        }
    }
    val cardShadowMaxPx = with(drawerDensity) { CardShadowElevation.toPx() }
    // 从侧栏钱包发起充值：不再是「跳一个页面」，只落一个待办，壳层 RechargeHost
    // 直接弹对应充值弹层；弹层关掉就结束，不离开当前 Tab。
    var pendingRecharge by remember { mutableStateOf<RechargeKind?>(null) }

    // 小组件网格区点击 → 切到课表 Tab；旧版余额提醒通知（带 ROUTE_LIFE）→ 今日页
    // （2026-10-22 生活页删除，DESIGN §3.6 / §3.10）。
    // 跳转后消费掉 extra，否则每次重组/返回都会把用户弹回那个 Tab。
    //
    // 落二级页的那几种 route **冷启动时不走这里**：`MainActivity.onCreate` 已经同步启动过
    // （与通知跳板同一套，避免先闪一帧今日页）并把状态置空。这里剩下的是课表 Tab 那条
    // 与热启动（onNewIntent，进程活着时的补投）。
    val route = pendingRoute?.value
    LaunchedEffect(route) {
        if (route == ROUTE_WEEK || route == ROUTE_LIFE) {
            // 旧版余额通知 PendingIntent 里的 ROUTE_LIFE 还会在升级后触发一次；
            // 生活页已删除，统一落回今日页，别再找不存在的路由。
            val target = if (route == ROUTE_WEEK) Routes.WEEK else Routes.TODAY
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            pendingRoute.value = null
            return@LaunchedEffect
        }
        // 二级页型 route（小组件 / 磁贴 / 登录失效通知）：映射只有 subpageForRoute 一份
        val screen = subpageForRoute(route) ?: return@LaunchedEffect
        // 仍走「先消费再启动」，防重组把用户弹回去；主界面在底下保持今日页原样。
        // 「去开水」胶囊（_start）在进页前武装一次性令牌，页面首帧消费后自动开水；
        // 整卡其余位置不带令牌，只进页面
        // （这里用 `?.`：`route` 非空已经蕴含 `pendingRoute` 非空，但编译器推不过函数调用）
        pendingRoute?.value = null
        if (route == ROUTE_WATER_START || route == ROUTE_QZXY_START) {
            WaterAutoStart.arm(screen)
        }
        openSubpage(context, SubpageRequest(screen = screen))
    }

    // 待打开的二级页（通知跳板 / 从桌面图标回来恢复窗口链，DESIGN §3.1）。
    // 先置空再依次启动：置空会重启这个 effect，新一轮读到空队列直接返回。
    val subpageQueue = pendingSubpages?.value
    LaunchedEffect(subpageQueue) {
        if (subpageQueue.isNullOrEmpty()) return@LaunchedEffect
        pendingSubpages.value = emptyList()
        // 顺序即层次：先启动的在下面，最后一个在最上层
        subpageQueue.forEach { openSubpage(context, it) }
    }

    // 首启引导的后台同步结果（DESIGN §4.17 / §4.29）：引导结束后在主界面弹一次结果弹窗，
    // 成功的项带「查看」入口，失败的给手动导入的出路；看过即消费，绝不弹第二次。
    // 写入端（OnboardingScreen.startBgSync）在三项全部 settle 后一次性落盘，
    // 这里读到非空即终态；onboardingSeen 同时为 true 才弹——防「结果先落、引导还在走」。
    val outcomePrefs = remember { Graph.displayPrefs(context) }
    val syncOutcome by outcomePrefs.onboardingSyncOutcome.collectAsStateWithLifecycle(initialValue = null)
    val onboardingSeen by outcomePrefs.onboardingSeen.collectAsStateWithLifecycle(initialValue = false)
    val outcomeScope = rememberCoroutineScope()
    // 局部量接一次再判空：委托属性不吃智能转换
    val outcome = syncOutcome
    val showSyncOutcome = outcome != null && !outcome.consumed && onboardingSeen
    // 「查看」只跳页不消费（用户看完回来还要看别的）；连点用时间戳挡，防重复 startActivity
    var lastViewClickAt by remember { mutableStateOf(0L) }
    // 顺序不能换：`outcome != null` 放前面，后面才能智能转换（`showSyncOutcome` 里
    // 已经蕴含非空，写成 `showSyncOutcome && outcome != null` 编译器会报「条件恒真」）
    if (outcome != null && showSyncOutcome) {
        OnboardingSyncResultDialog(
            outcome = outcome,
            onConsume = {
                outcomeScope.launch { outcomePrefs.setOnboardingSyncOutcome(outcome.copy(consumed = true)) }
            },
            onOpenSubpage = { screen ->
                val now = System.currentTimeMillis()
                if (now - lastViewClickAt > 800) {
                    lastViewClickAt = now
                    openSubpage(context, SubpageRequest(screen = screen))
                }
            },
        )
    }

    // 「支付成功」弹窗（DESIGN §3.10）：付款码页检测到扣款会自行退出，结果经
    // PayCodeResultBus 落到这里（取值即消费）。挂在根层、所有 Tab 之上——
    // 今日页「+ → 付款码」与侧栏付款码两条出码路径共用这一个宿主
    // （此前只有生活页自己弹，从今日页出码付款后没人消费结果，弹窗会一直挂着、
    // 直到下次打开生活页才迟到弹出；2026-10-07 补齐）。校园卡设置页是独立窗口，
    // 那份宿主在那边的页面里。
    CampusPayResultDialogHost()

    // 「我的 → 显示设置」跨 Tab 触发已于 2026-09-20 删除（DESIGN §3.1）：
    // 显示设置唯一入口 = 课表页顶栏眼睛图标，「我的」侧属重复入口，
    // 对应的 Channel 链路（displaySettingsRequests → WeekScreen）一并移除。

    // 当前路由（Tab 判据）**不在这里读**：`currentBackStackEntryAsState()` 读的是 State，
    // 读在哪一层，哪一层就在切 tab 时重组——放在 `JuwApp` 体里会让整个壳层（含 28 参数的
    // `SideDrawerContent`）跟着重算一遍。两个消费点各自调 [currentRouteOrNull]，切 tab 只
    // 重组底栏与背景层两个小作用域。代价是多挂一个 OnDestinationChangedListener
    // （NavController 内部就是个回调列表，可忽略）。

    // 胖乖 ViewModel 挂 Activity 作用域：今日页快捷入口与开水页（独立窗口）各自持有，
    // 这里这份供今日页直接触发 unlock 时使用
    val waterViewModel: WaterViewModel = viewModel(
        viewModelStoreOwner = context as ComponentActivity,
        factory = WaterViewModel.Factory(
            Graph.qiekj(context),
            Graph.qiekjWatering(context),
            // 侧栏实例不在冷启动取数：展开侧栏 / 打开面板时由宿主显式刷新
            autoLoad = false,
        ),
    )

    // 趣智校园 ViewModel 挂 Activity 作用域（DESIGN §4.30）：侧栏趣智入口与趣智校园页
    // 各自持有实例，这份供侧栏入口显示登录态与余额。
    val qzxyViewModel: QzxyViewModel = viewModel(
        viewModelStoreOwner = context as ComponentActivity,
        factory = QzxyViewModel.Factory(
            Graph.qzxy(context),
            QzxyBluetoothScanner(context),
            Graph.qzxyLink(context),
            Graph.qzxyFlowLock,
            Graph.qzxyDevices(context),
            Graph.qzxyDebug(context),
            Graph.qzxyClear(context),
            Graph.qzxyWatering(context),
            // 侧栏实例不在冷启动取数：展开侧栏 / 打开面板时由宿主显式刷新
            autoLoad = false,
        ),
    )

    // ── 侧栏里的三个入口弹窗（2026-10-20）──
    // 用户口径：U净 / 胖乖生活 / 趣智校园点开的是**原来的弹窗**，不是整页。
    // 弹窗与趣智校园页共用同一份 ViewModel，面板里开的阀在页面上状态一致。
    // 侧栏只订阅余额这一片：全量 uiState 里含出水计时（每秒变），在壳层订阅会让
    // JuwApp / 侧栏 / NavHost 跟着每秒重组。面板打开时才在各自 Host 里收全量。
    val waterBalanceText by remember(waterViewModel) {
        waterViewModel.uiState
            .map { s -> s.balance?.takeIf { s.loggedIn }?.let { "¥${it.ticketText}" } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val qzxyBalanceText by remember(qzxyViewModel) {
        qzxyViewModel.uiState
            .map { s -> s.balance?.takeIf { s.loggedIn }?.let { "¥${it.text}" } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val qzxyLoggedIn by remember { Graph.qzxy(context).loggedIn }.collectAsStateWithLifecycle()
    var showWaterSheet by remember { mutableStateOf(false) }
    var showQzxySheet by remember { mutableStateOf(false) }
    var showUjingSheet by remember { mutableStateOf(false) }

    // U净 弹窗的扫码：洗衣机机身码原文交给 U净 页识别（同今日页口径），别家码不跳页
    val ujingScanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) {
            return@rememberLauncherForActivityResult
        }
        val target = quickScanTargetOf(result.data?.getStringExtra(Intents.Scan.RESULT))
        if (target is QuickScanTarget.Washer) {
            UjingScanHandoff.arm(target.raw)
            drawer.close()
            SubpageActivity.start(context, SubpageScreen.UJING)
        }
    }

    // 趣智开阀要连蓝牙：缺权限时就地拉起系统授权，授完接着开（同今日页口径）
    val qzxyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.all { granted -> granted }) {
            qzxyViewModel.openValveFromCard()
        }
    }
    val startQzxyValve: () -> Unit = {
        val missing = AppPermissions.missingBluetoothScan(context)
        if (missing.isEmpty()) qzxyViewModel.openValveFromCard()
        else qzxyPermissionLauncher.launch(missing.toTypedArray())
    }

    // 侧栏行右侧的余额：未登录 / 还没拉到就留空，不占位。
    // 侧栏展开时静默刷一轮（节流 60 秒）：行现在直接进页，余额平时只在这看一眼，
    // 进程存续期只靠初始化那一次会越放越旧。节流值放外侧：LaunchedEffect 重启
    // （drawer 翻转）时读的是上一轮的时刻。
    // 问渠工时（2026-10-21）：侧栏问渠行右侧的展示数。工时影子在会话里（登录 / 续期 /
    // 问渠页、「我的」页刷新都会写回），这里只订阅流；侧栏展开时的静默补刷走同一道闸
    // （TTL 30 分钟由仓库 hoursStale 判，过期才发请求）。
    val wenquRepo = remember { Graph.wenqu(context) }
    val wenquSession by wenquRepo.session.collectAsStateWithLifecycle()
    val wenquHoursText = wenquSession?.takeIf { it.hours > 0.0 }
        ?.let { "${WenquRules.formatHours(it.hours)} 工时" }
    var sideBalanceRefreshedAt by remember { mutableStateOf(0L) }
    // 今日页下拉刷新的时刻（2026-12-12，R3）：比侧栏这一轮取数新就强制重拉，
    // 绕过下面的 60 秒节流。下拉发生在今日页（此时侧栏是收起的），所以这里只记
    // 「用户要过新数据」这件事，等侧栏真的展开时再发请求——不在收起状态下白打接口。
    val manualRefreshAt by ManualRefresh.at.collectAsStateWithLifecycle()
    LaunchedEffect(drawer.isVisible, manualRefreshAt) {
        if (!drawer.isVisible) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val manual = manualRefreshAt > sideBalanceRefreshedAt
        if (!manual && now - sideBalanceRefreshedAt < SIDE_BALANCE_REFRESH_TTL_MILLIS) {
            return@LaunchedEffect
        }
        sideBalanceRefreshedAt = now
        // 两个 refresh 内部都自判登录态；未登录时是空跑。
        waterViewModel.refreshBalance()
        qzxyViewModel.refreshAccount()
        // 问渠工时：下拉过的那次强制重取，平时仍走仓库自己的 30 分钟闸门
        wenquRepo.refreshHoursIfStale(force = manual)
    }

    // ── 侧栏四行服务的「进行中」高亮（2026-10-21）──
    // 各真相源在壳层收一份投影：快趣 = Graph.kvcxRide 单例 state（账号在案订单）+ 免费计时
    // 落盘起点（小程序方式）；胖乖 = 落盘会话（跨窗口，与今日页服务卡同一口径）；趣智 =
    // wateringStore（落盘）；U净 = orderState（落盘快照）。
    // 只读流，零新增请求；判据与今日页 ActiveServiceCard 同源，两处展示不另立。
    val kvcxRideForDrawer = remember { Graph.kvcxRide(context) }
    val drawerRideState by kvcxRideForDrawer.state.collectAsStateWithLifecycle()
    val drawerFreeRideStartAt by remember { Graph.displayPrefs(context) }
        .ebikeRideStartAt
        .collectAsStateWithLifecycle(initialValue = 0L)
    val drawerUseMode by remember { Graph.displayPrefs(context) }
        .ebikeUseMode
        .collectAsStateWithLifecycle(initialValue = EbikeUseMode.Default)
    val drawerQiekjWatering by remember { Graph.qiekjWatering(context) }
        .watering
        .collectAsStateWithLifecycle()
    val drawerQzxyWatering by remember { Graph.qzxyWatering(context) }
        .watering
        .collectAsStateWithLifecycle()
    val drawerUjingOrder by remember { Graph.ujing(context) }
        .orderState
        .collectAsStateWithLifecycle()
    val serviceActiveFlags = ServiceActiveFlags(
        ride = (drawerRideState.ride != null && drawerUseMode.capabilities().inAppRide) ||
            (drawerFreeRideStartAt > 0 && EbikeFreeRide.isActive(drawerFreeRideStartAt, System.currentTimeMillis())),
        // 与今日页服务卡同一口径：过了服务端自动关阀时刻就不再算「出水中」（2026-11-06）
        water = drawerQiekjWatering?.isPastAutoClose(System.currentTimeMillis()) == false,
        qzxy = drawerQzxyWatering != null,
        ujing = drawerUjingOrder?.let { !it.isTerminal } == true,
    )

    // 悬浮导航栏（DESIGN §4.22）：底栏形态是全局项，这里单独订阅一次。
    // 不复用 JuwRoot 那份：它是为了定主题色，作用域在 setContent 最外层，拿不到这里。
    // 壳层只收 [AppShellPrefs] 切片（底栏开关 + 背景图五参数）：NavHost 挂在壳里，
    // 收整份 DisplayPrefs 的话，拖一根字号滑杆都会重组整个壳。
    val shellPrefs by remember { Graph.repository(context).appShellPrefs }
        .collectAsStateWithLifecycle(initialValue = null)
    // 风格由 JuwRoot 的 AppleTheme 统一提供，这里直接读 CompositionLocal，首帧就一致。
    val appleTheme = LocalAppleStyle.current
    // C 档（旧系统/省电/低内存）不录整页，避免把无模糊的半透明底栏当玻璃用。
    val appleGlassEnabled = LocalAppleMaterialTier.current != AppleMaterialTier.Opaque
    // 苹果风底栏 / 顶栏的玻璃背景源：每个顶层页各自持有一份 LayerBackdrop，只在「正文区」挂
    // Modifier.layerBackdrop(...)，顶栏在捕获层外绘制（避免自采样祖先层造成 RenderNode 递归）。
    // 不能三页共用一份：NavHost 的淡入淡出期间新旧两页会同时组合，LayerBackdrop 只有一组
    // graphicsLayer/layerCoordinates，会并发录制并在旧页 onDetach 时清空坐标，底栏失去模糊捕获。
    val appleBackdropToday = rememberLayerBackdrop()
    val appleBackdropWeek = rememberLayerBackdrop()
    val appleBackdropJw = rememberLayerBackdrop()
    val appleBackdrops = remember(appleBackdropToday, appleBackdropWeek, appleBackdropJw) {
        mapOf(
            Routes.TODAY to appleBackdropToday,
            Routes.WEEK to appleBackdropWeek,
            Routes.JW to appleBackdropJw,
        )
    }
    val appleGlassActive = appleTheme && appleGlassEnabled

    // 悬浮导航栏：默认主题仍只用启动期冻结的那份（见 floatingNavBarEffective 的 KDoc）；
    // 苹果风下固定按「开启」生效，但**不改写**落盘的 floatingNavBar，切回默认主题时保留原选择。
    val savedFloatingNavBar = floatingNavBarEffective ?: resolveFloatingNavBarBlocking()
        .also { floatingNavBarEffective = it }
    val floatingNavBar = appleTheme || savedFloatingNavBar

    // 启动页（DESIGN §3.3）：按窗口读死一次（见 resolveStartRouteBlocking 的 KDoc）——
    // NavHost 的 startDestination 中途变会把用户弹回起点，改完由设置页提示重启生效。
    val startRoute = remember { resolveStartRouteBlocking() }

    // 底栏三项：今日 · 课表 · 教务（生活/我的已收进侧栏，2026-10-20）
    val tabs = buildList {
        add(BottomTab(Routes.TODAY, R.string.tab_today, HugeIcons.Calendar01, AppleFilledTabIcons.Calendar))
        add(BottomTab(Routes.WEEK, R.string.tab_week, HugeIcons.Book01, AppleFilledTabIcons.Book))
        add(BottomTab(Routes.JW, R.string.tab_jw, HugeIcons.School01, AppleFilledTabIcons.School))
    }

    // 悬浮形态的底部净空 = 胶囊高 + 离底间距 + 手势条。**解析式算，不去测量**：
    // 测量要在首帧之后才拿得到高度，页面会先按「无净空」摆一次再往上跳。
    val navBarInsetDp = with(LocalDensity.current) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val bottomBarClearance = when {
        // 苹果风底栏是 56dp 悬浮玻璃胶囊 + 8dp 离底间距，页面内容铺到胶囊后方。
        appleTheme -> AppleDockBarHeightDp.dp + AppleDockBottomMarginDp.dp + navBarInsetDp
        floatingNavBar -> FloatingPillHeight + FloatingBarBottomMargin + navBarInsetDp
        else -> 0.dp
    }

    // 页面浮层（课表页的显示设置面板）可以请求收起底栏，见 LocalBottomBarVisibleRequest。
    val bottomBarVisibleRequest = remember { mutableStateOf(true) }
    val bottomBarVisible by bottomBarVisibleRequest

    // 外壳级提示通道：侧栏扫一扫「别家码」这类播报落在主窗口——页面各自的 Snackbar 在
    // NavHost 里，够不到壳层
    val shellSnackbar = remember { SnackbarHostState() }
    val shellScope = rememberCoroutineScope()
    // 侧栏扫一扫：复用与今日页同一条三档分流（车码 / 机身码 / 别家码）
    val startQuickScan = rememberQuickScan(
        onEbike = { carNum ->
            openSubpage(context, SubpageRequest(screen = SubpageScreen.RIDE, focusItemId = carNum))
        },
        onWasher = { raw ->
            UjingScanHandoff.arm(raw)
            openSubpage(context, SubpageRequest(screen = SubpageScreen.UJING))
        },
        onForeign = { label ->
            shellScope.postNotice(
                shellSnackbar,
                "这是${label}的码，不是快趣车身码或洗衣机机身码",
                NoticeTone.Warning,
            )
        },
    )
    // 壳层提示卡让开底栏：手势条 + 底栏高（悬浮胶囊按胶囊高算，普通底栏按 M3 默认高）
    val bottomReserveDp = navBarInsetDp + when {
        appleTheme -> AppleDockBarHeightDp.dp + AppleDockBottomMarginDp.dp
        floatingNavBar -> {
            FloatingPillHeight + FloatingBarBottomMargin
        }
        else -> PlainBottomBarHeight
    }

    // 侧栏里点普通入口**不收侧栏**（2026-10-21 用户口径，与设置同一个姿势）：
    // 二级页是独立窗口，直接盖在侧栏上；返回时侧栏还开着，用户接着点下一项。
    // 此前先 close() 再起窗口，收起动画与窗口推入叠在一起，观感很别扭。
    // 例外只有扫一扫：先收侧栏再出取景窗口。充值弹层直接盖在侧栏上，不收（2026-10-22 用户口径）。
    val openFromDrawer: (SubpageScreen, String?) -> Unit = { screen, focus ->
        openSubpage(context, SubpageRequest(screen = screen, focusItemId = focus))
    }

    // ── 层叠抽屉（2026-10-20 第二版）──
    // 层级：侧栏是**静态后层**，主页面是前层卡片——展开时卡片右移并微微缩小，
    // 上下露出后层。draggable + 20dp 方向锁 + 32dp 落定阈值 + 临界阻尼弹簧。
    Box(
        Modifier
            .fillMaxSize()
            // 后层底色 = 侧栏底色：卡片缩小后露出的上下留白与侧栏是同一层。
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        val cardDragState = rememberDraggableState { delta -> drawer.drag(delta) }
        val panelDragState = rememberDraggableState { delta -> drawer.drag(delta) }
        // 底层：侧栏**不动**，只是被上层卡片让开。整块底色与侧栏同色，
        // 卡片缩小后露出的上下留白读起来是「同一层」，而不是两套颜色。
        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(300.dp)
                .then(
                    if (drawer.isVisible) {
                        Modifier.draggable(
                            orientation = Orientation.Horizontal,
                            state = panelDragState,
                            onDragStarted = { drawer.beginDrag() },
                            onDragStopped = { v -> drawer.settle(v) },
                        )
                    } else {
                        Modifier
                    },
                ),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            // 侧栏内容延迟到第一次展开才组合（2026-12-12，性能 R2）：抽屉关着的时候
            // 这棵 300dp 子树照样参与首帧组合——它带 2 个 ViewModel（其中一个构造期
            // `runBlocking` 读偏好）与约 12 条流订阅，而用户可能整场都不用侧栏。
            //
            // 两个判据缺一不可：
            // - `derivedStateOf` 把「progress 每帧都在变」压成一次布尔翻转。直接写
            //   `drawer.progress > 0f` 会让拖动过程每帧重组整棵侧栏。
            // - `drawerEverOpened` 一旦为真就不再拆：拆了会丢侧栏的滚动位置与内部状态，
            //   第二次展开从顶上重新开始。首帧省下的只是「一次都没展开过」的那部分。
            var drawerEverOpened by remember { mutableStateOf(false) }
            val drawerContentVisible by remember(drawer) {
                derivedStateOf { drawer.progress > 0f || drawer.isVisible }
            }
            LaunchedEffect(drawerContentVisible) {
                if (drawerContentVisible) drawerEverOpened = true
            }
            if (drawerEverOpened) {
            SideDrawerContent(
                onOpenStudentInfo = { openFromDrawer(SubpageScreen.STUDENT_INFO, null) },
                onOpenPayCode = { openFromDrawer(SubpageScreen.PAY_CODE, null) },
                onOpenShortcuts = { itemId -> openFromDrawer(SubpageScreen.SHORTCUTS, itemId) },
                // 「江水生活」旁的「编辑」与取快递弹窗右上角的设置入口：都进侧栏设置页（2026-12-30）
                onOpenSidebarSettings = { openFromDrawer(SubpageScreen.SIDEBAR_SETTINGS, null) },
                onOpenCainiao = { openFromDrawer(SubpageScreen.TOOLBOX_CAINIAO, null) },
                // 三张卡（2026-10-21 用户口径）：行本体直接进二级页；右侧状态 / 余额才开弹窗。
                // 弹窗挂在外壳层（侧栏 300dp 宽会被裁），所以进页与开弹窗是两条回调
                onOpenUjing = { openFromDrawer(SubpageScreen.UJING, null) },
                onOpenUjingSheet = { showUjingSheet = true },
                onOpenRide = { openFromDrawer(SubpageScreen.RIDE, null) },
                onOpenWater = { openFromDrawer(SubpageScreen.WATER, null) },
                onOpenWaterSheet = { showWaterSheet = true },
                onOpenQzxy = { openFromDrawer(SubpageScreen.QZXY, null) },
                onOpenQzxySheet = { showQzxySheet = true },
                // 一卡通账号（2026-11-21）：「江水生活」首行，进校园卡设置页（DESIGN §3.10）。
                // 与充值宿主里的 onOpenCampusSettings 同一落点，那条是「去开启凭证」的场景出口。
                onOpenCampusAccount = { openFromDrawer(SubpageScreen.CAMPUS_CARD_SETTINGS, null) },
                waterBalance = waterBalanceText,
                qzxyBalance = qzxyBalanceText,
                wenquHours = wenquHoursText,
                serviceActive = serviceActiveFlags,
                // U净 空闲摘要的拉取闸：侧栏可见才发请求（与余额刷新同一口径）
                drawerVisible = drawer.isVisible,
                onOpenWenqu = { openFromDrawer(SubpageScreen.WENQU, null) },
                onOpenNotes = { openFromDrawer(SubpageScreen.NOTES, null) },
                onOpenHomework = { openFromDrawer(SubpageScreen.HOMEWORK, null) },
                onOpenToolbox = { openFromDrawer(SubpageScreen.TOOLBOX, null) },
                onOpenStatement = { openFromDrawer(SubpageScreen.CAMPUS_STATEMENT, null) },
                onOpenPowerBill = { openFromDrawer(SubpageScreen.POWER_BILL, null) },
                onOpenCampusRecharge = {
                    // 弹层直接盖在侧栏上，侧栏保持展开（2026-10-22 用户口径）：
                    // 关掉弹层后还在原处，不用重新滑开侧栏。
                    pendingRecharge = RechargeKind.Campus
                },
                onOpenPowerRecharge = {
                    pendingRecharge = RechargeKind.Power
                },
                onOpenSettings = {
                    SettingsActivity.start(context)
                },
                onScan = {
                    drawer.close()
                    startQuickScan()
                },
                // 侧栏的提示走壳层这一份（宿主挂在根层，不会被 300dp 的侧栏裁掉）
                snackbar = shellSnackbar,
            )
            } // if (drawerEverOpened)：块内整体缩进未调整，避免 48 行纯缩进 diff
        }
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = drawer.progress
                    val eased = FastOutSlowInEasing.transform(abs(p))
                    // 用户参考的层级：主页面**微微缩小**并右移，上下露出后层；
                    // 左缘始终贴在侧栏宽度上（缩放绕中心，补回一半的收缩量）。
                    val scale = 1f - CardShrink * eased
                    scaleX = scale
                    scaleY = scale
                    translationX = drawerMaxOffsetPx * p - (1f - scale) * size.width / 2f
                    // 圆角与阴影只在「动起来」时才有值：eased == 0 时形状是 0dp（按整屏
                    // 矩形绘制）、阴影 0，静止态没有裁角也没有离屏层。形状取组合期预建
                    // 好的量化档、阴影是「常量 px × eased」——这个 lambda 每帧都跑，
                    // 里面不再新建任何对象（见 [CardCornerSteps] 的 KDoc）。
                    shape = cardCornerShapes[
                        (eased * CardCornerSteps).roundToInt().coerceIn(0, CardCornerSteps)
                    ]
                    shadowElevation = cardShadowMaxPx * eased
                    clip = true
                }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = cardDragState,
                    onDragStarted = { drawer.beginDrag() },
                    onDragStopped = { v -> drawer.settle(v) },
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (drawer.isVisible) drawer.close()
                },
            color = MaterialTheme.colorScheme.background,
        ) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // 顶部 inset 归零（DESIGN §4.22）：垫了状态栏高度，课表页的背景图就铺不到状态栏。
        // 三个 Tab 的顶栏各自取 WindowInsets.statusBars；底部让位仍由 bottomBar 高度提供
        // （Scaffold 的内边距与 contentWindowInsets 无关），所以底栏避让不受影响。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // 悬浮胶囊浮在页面内容之上，显示设置面板（画在 NavHost 里）盖不住它：
            // 面板打开时把胶囊整个收起来，面板才能铺到屏幕底、那一带的点击才归面板。
            // 只对悬浮形态生效——非悬浮形态是整宽不透明底栏，面板本来就在它上方，
            // 收起来反而会让 NavHost 的 padding 变化、网格重排。
            AnimatedVisibility(
                visible = !floatingNavBar || bottomBarVisible,
                enter = fadeIn(Motion.state()),
                exit = fadeOut(Motion.state()),
            ) {
                AppBottomBar(
                    floating = floatingNavBar,
                    tabs = tabs,
                    // 每页独立 backdrop：底栏取当前路由那一份，转场时不会和新旧页面的录制打架。
                    appleBackdrop = appleBackdrops[navController.currentRouteOrNull()]
                        ?: appleBackdrops.getValue(Routes.TODAY),
                    // 在这里读而不是在 JuwApp 体里读：作用域收到底栏（见上方那条注释）
                    currentRoute = navController.currentRouteOrNull(),
                    onSelect = { tab ->
                        haptics.tap()
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onReselect = { tab ->
                        when (tab.route) {
                            Routes.TODAY -> todayReselectTick.intValue++
                            Routes.WEEK -> weekReselectTick.intValue++
                            Routes.JW -> jwReselectTick.intValue++
                        }
                    },
                )
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize(),
        ) {
            // 背景层（DESIGN §4.21/§4.22）：铺满整个窗口（状态栏 → 屏幕底），
            // 放在 NavHost 之前，因此它在所有页面内容之下、也在底栏之下。
            //
            // 放在这里而不是课表页内部的根因：Scaffold 的 Surface 会裁掉超出自身边界的绘制，
            // 图想「溢出」到底栏后面就会被切掉；外层 Scaffold 的内容区本身就是整个窗口，
            // 不需要任何溢出技巧。
            //
            // 只画课表 Tab：其余两页是不透明底，图本来也露不出来，但底栏在它们那儿是半透明的，
            // 不挡住就会从底栏透出来，与「背景只铺课表页」的约定冲突。
            //
            // 显隐必须与 NavHost 的转场**同频**（都用 `Motion.state()`）：写成
            // `if (route == Routes.WEEK)` 时，导航一发出目的地就变了，而课表页还要淡出
            // 180ms——用户看到的就是「图先没、页再走」。这里让两者一起淡出/淡入。
            //
            // 整块收进 [WeekBackgroundLayer] 而不是在这里写 `visible = …currentRouteOrNull()…`：
            // `AnimatedVisibility` 的实参在**谁的作用域里求值，谁就订阅路由变化**，
            // 写在 `JuwApp` 体里等于壳层每次切 tab 都重组（2026-11-06 交叉复核修正——
            // 上一版只把底栏那处收窄了，这处漏了）。
            // 苹果风的课表背景图在 WeekScreen 的正文捕获层内绘制（供底栏玻璃采样这一页自己的捕获）；
            // 默认主题仍由壳层统一铺，保持原实现。
            if (!appleTheme) {
                WeekBackgroundLayer(navController = navController, shellPrefs = shellPrefs)
            }
            CompositionLocalProvider(
                LocalBottomBarClearance provides bottomBarClearance,
                LocalBottomBarVisibleRequest provides bottomBarVisibleRequest,
            ) {
                NavHost(
                    navController = navController,
                    // 启动页（DESIGN §3.3）：默认今日，可在「我的 → 通用 → 启动页」改；
                    // 旧版生活 / 我的选择落点由 resolveStartRouteBlocking 兜回今日。
                    startDestination = startRoute,
                    // 悬浮形态：内容铺到窗口底，被胶囊压住一部分——留出底栏槽位的话，
                    // 内容会在胶囊上方被截断，看着仍是「一条白色底栏 + 一个胶囊」。
                    // 普通形态照旧吃 Scaffold 的 padding（不透明底栏必须让位）。
                    modifier = if (floatingNavBar || appleTheme) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.padding(padding)
                    },
                    enterTransition = { tabEnter() },
                    exitTransition = { tabExit() },
                    popEnterTransition = { tabEnter() },
                    popExitTransition = { tabExit() },
                    // 预测性返回（navigation-compose 2.10 起 NavHost 自己接手势进度）必须显式传：
                    // 不传时库的默认值是「进入 fadeIn(spring 1600) + 退出 scaleOut(0.7)」，
                    // 手势一滑就把教务页缩成 0.7 的悬浮卡叠在今日页上（2026-12-29 真机复现）。
                    // 传同一套交叉淡入淡出，手势进度驱动的结果与普通返回一致。
                    predictivePopEnterTransition = { tabEnter() },
                    predictivePopExitTransition = { tabExit() },
                ) {
                    composable(Routes.TODAY) {
                        CompositionLocalProvider(
                            LocalAppleBackdrop provides appleBackdrops.getValue(Routes.TODAY)
                                .takeIf { appleGlassActive },
                        ) {
                        TodayScreen(
                            reselectTick = todayReselectTick.intValue,
                            // 教务导入是独立 Activity：新窗口覆盖，底层课表布局不动
                            onOpenJwImport = {
                                JwImportActivity.start(context)
                            },
                            // 「尚未开学」空态 CTA：跳课表页（学期 / 作息，独立窗口）
                            onOpenTimetableSettings = {
                                SubpageActivity.start(context, SubpageScreen.TIMETABLE_HUB)
                            },
                            // 胖乖生活卡常显（未登录给未登录态，显示设置可关，DESIGN §3.3）；
                            // 登录态由 WaterViewModel 自带，外层不再按登录与否隐藏整卡
                            onOpenWater = { SubpageActivity.start(context, SubpageScreen.WATER) },
                            // 快趣出行（DESIGN §3.9）：今日页已不展示卡片；入口在左侧栏。
                            // 2026-09-29 结构重构后两档共用同一个页面（地图 + 抽屉三态），
                            // 不再按使用方式路由到两个页面，也不再需要「选车回传」那条通道
                            onOpenEbike = { SubpageActivity.start(context, SubpageScreen.RIDE) },
                            // 扫到洗衣机机身码：原文走一次性令牌（UjingScanHandoff）交给
                            // U净 页自己识别——「扫码 → 开草稿 → 跳下单页」只有那一条实现
                            onOpenUjingScan = { raw ->
                                UjingScanHandoff.arm(raw)
                                SubpageActivity.start(context, SubpageScreen.UJING)
                            },
                            // 江水生活 U净 弹窗（2026-10-19 自生活页迁入）：副行进洗衣房页
                            onOpenUjing = {
                                SubpageActivity.start(context, SubpageScreen.UJING)
                            },
                            // 宿舍报修进度（DESIGN §4.49）：今日页卡片进原生只读详情页
                            onOpenDormRepair = {
                                SubpageActivity.start(context, SubpageScreen.DORM_REPAIR)
                            },
                            // 付款码 / 百宝箱入口在左侧栏（2026-10-22：顶栏「+」已删）
                            // 收件箱（DESIGN §3.24，2026-10-21 收口）：今日页收件箱卡
                            // 「查看更多」的落点，独立窗口
                            onOpenInbox = {
                                SubpageActivity.start(context, SubpageScreen.INBOX)
                            },
                            // 今日页右上角公告：公告中心（公告 + 版本更新日志双页签）
                            onOpenAnnouncements = {
                                SubpageActivity.start(context, SubpageScreen.ANNOUNCEMENTS)
                            },
                            // 天气详情（DESIGN §3.29，2026-10-11）：顶栏天气句的落点
                            onOpenWeather = {
                                SubpageActivity.start(context, SubpageScreen.WEATHER)
                            },
                            // 课表句（南北楼 / 实验课）的落点：切到课表 Tab，
                            // 与底栏同一套导航参数（2026-10-20）
                            onOpenWeek = {
                                navController.navigate(Routes.WEEK) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            // 作业卡 → 作业中心；课程详情弹窗 → 该课程的笔记·课件 / 作业（DESIGN §3.11）
                            onOpenHomeworkTodo = {
                                SubpageActivity.start(context, SubpageScreen.HOMEWORK_TODO)
                            },
                            onOpenCourseNotes = { course ->
                                SubpageActivity.start(context, SubpageScreen.NOTES_COURSE, courseName = course.name)
                            },
                            onOpenCourseHomework = { course ->
                                SubpageActivity.start(context, SubpageScreen.HOMEWORK_COURSE, courseName = course.name)
                            },
                            waterViewModel = waterViewModel,
                            // 趣智校园卡（DESIGN §4.30）：与胖乖生活并排，默认开、可关
                            onOpenQzxy = { SubpageActivity.start(context, SubpageScreen.QZXY) },
                            // 「猜你想用」推荐问渠（DESIGN §3.33）：进问渠 · 志愿服务页
                            onOpenWenqu = { SubpageActivity.start(context, SubpageScreen.WENQU) },
                            // 「猜你想用」推荐出示付款码：直达校园卡付款码页（DESIGN §3.33）
                            onOpenPayCode = { SubpageActivity.start(context, SubpageScreen.PAY_CODE) },
                            // 开水面板失败态「详情」的出口（DESIGN §3.18）：
                            // 带当前设备地址过去，诊断页据此选中同一台
                            onOpenQzxyDebug = { address ->
                                SubpageActivity.start(
                                    context,
                                    SubpageScreen.QZXY_DEBUG,
                                    focusItemId = address,
                                )
                            },
                            qzxyViewModel = qzxyViewModel,
                            // 左侧栏：汉堡在今日页顶栏，切换开关（2026-10-20）
                            onOpenDrawer = {
                                // 用 isVisible 而不是 isOpen：展开动画途中再点一次要能收回，
                                // isOpen 要等动画播完才翻。
                                if (drawer.isVisible) drawer.close() else drawer.open()
                            },
                        )
                        }
                    }
                composable(Routes.WEEK) {
                        CompositionLocalProvider(
                            LocalAppleBackdrop provides appleBackdrops.getValue(Routes.WEEK)
                                .takeIf { appleGlassActive },
                        ) {
                        WeekScreen(
                            reselectTick = weekReselectTick.intValue,
                            onOpenJwImport = {
                                JwImportActivity.start(context)
                            },
                            // 切换弹层「管理课表」→ 独立窗口；
                            // 眼睛是页内覆盖弹层（不跳页，课表保持可见，见 WeekScreen）
                            onOpenTimetableManage = {
                                SubpageActivity.start(context, SubpageScreen.TIMETABLE_MANAGE)
                            },
                            // 课程详情弹窗的「笔记·课件 / 作业」（DESIGN §3.11）
                            onOpenCourseNotes = { course ->
                                SubpageActivity.start(context, SubpageScreen.NOTES_COURSE, courseName = course.name)
                            },
                            onOpenCourseHomework = { course ->
                                SubpageActivity.start(context, SubpageScreen.HOMEWORK_COURSE, courseName = course.name)
                            },
                        )
                        }
                    }
                    // 教务 Tab（2026-10-20）：入口汇总；每个入口落到原生二级页。
                    // 顶栏只留校园门户的网页图标（2026-11-08 起指向 portal）；网页核对按钮收在各业务页顶栏。
                    composable(Routes.JW) {
                        CompositionLocalProvider(
                            LocalAppleBackdrop provides appleBackdrops.getValue(Routes.JW)
                                .takeIf { appleGlassActive },
                        ) {
                        JwHubScreen(
                            reselectTick = jwReselectTick.intValue,
                            onOpenTheorySchedule = {
                                openSubpage(context, SubpageRequest(screen = SubpageScreen.THEORY_SCHEDULE))
                            },
                            onOpenLabSchedule = {
                                openSubpage(context, SubpageRequest(screen = SubpageScreen.LAB_SCHEDULE))
                            },
                            onOpenScores = { openSubpage(context, SubpageRequest(screen = SubpageScreen.SCORES)) },
                            onOpenExams = { openSubpage(context, SubpageRequest(screen = SubpageScreen.EXAMS)) },
                            onOpenTextbooks = { openSubpage(context, SubpageRequest(screen = SubpageScreen.TEXTBOOKS)) },
                            onOpenScholar = { openSubpage(context, SubpageRequest(screen = SubpageScreen.SCHOLAR)) },
                            onOpenCurriculum = { openSubpage(context, SubpageRequest(screen = SubpageScreen.CURRICULUM)) },
                            onOpenSelection = { openSubpage(context, SubpageRequest(screen = SubpageScreen.SELECTIONS)) },
                            onOpenInternship = {
                                openSubpage(context, SubpageRequest(screen = SubpageScreen.INTERNSHIP_BASES))
                            },
                            onOpenTeachingCalendar = {
                                openSubpage(context, SubpageRequest(screen = SubpageScreen.TEACHING_CALENDAR))
                            },
                            // 2026-12-14 起是原生页（DESIGN §4.44）：WebView 里那套评教平台的
                            // 操作按钮在 980~1285 宽的桌面表格最后一列，手机屏根本点不到
                            onOpenTeachingEval = {
                                openSubpage(context, SubpageRequest(screen = SubpageScreen.EVAL))
                            },
                            onOpenLeaveHub = {
                                openSubpage(context, SubpageRequest(screen = SubpageScreen.LEAVE_HUB))
                            },
                            onOpenRepair = { openSubpage(context, SubpageRequest(screen = SubpageScreen.DORM_REPAIR)) },
                            onOpenCalendar = {
                                openSubpage(context, SubpageRequest(screen = SubpageScreen.CAMPUS_CALENDAR))
                            },
                            )
                        }
                    }
                }
            }
            // 侧栏三个入口弹窗（2026-10-20）：与对应页面共用同一份 ViewModel。
            // 放在外壳层而不是侧栏里——侧栏是 300dp 宽的 Surface，弹层挂在它下面会跟着被裁。
            if (showWaterSheet) {
                WaterEntrySheetHost(
                    viewModel = waterViewModel,
                    onDismiss = { showWaterSheet = false },
                )
            }
            if (showQzxySheet) {
                QzxyEntrySheetHost(
                    viewModel = qzxyViewModel,
                    loggedIn = qzxyLoggedIn,
                    onStart = startQzxyValve,
                    onOpenDiagnostics = { address ->
                        drawer.close()
                        SubpageActivity.start(
                            context,
                            SubpageScreen.QZXY_DEBUG,
                            focusItemId = address,
                        )
                    },
                    onOpenPage = {
                        drawer.close()
                        SubpageActivity.start(context, SubpageScreen.QZXY)
                    },
                    onDismiss = { showQzxySheet = false },
                )
            }
            if (showUjingSheet) {
                UjingEntrySheet(
                    onDismiss = { showUjingSheet = false },
                    onScan = {
                        showUjingSheet = false
                        ujingScanLauncher.launch(washerScanIntent(context))
                    },
                    onOpenPage = {
                        showUjingSheet = false
                        drawer.close()
                        SubpageActivity.start(context, SubpageScreen.UJING)
                    },
                )
            }
            // 充值宿主（2026-10-22）：侧栏点「充值」直接在这里弹一卡通 / 电费弹层，
            // 不跳页面。宿主常驻，弹层/到账弹窗/银行回跳都归它管。
            RechargeHost(
                pending = pendingRecharge,
                onConsumed = { pendingRecharge = null },
                onOpenPayCode = { SubpageActivity.start(context, SubpageScreen.PAY_CODE) },
                onOpenCampusSettings = {
                    SubpageActivity.start(context, SubpageScreen.CAMPUS_CARD_SETTINGS)
                },
                snackbar = shellSnackbar,
                scope = shellScope,
            )
        }
    }
        }
        // 外壳级提示通道（侧栏扫一扫「别家码」、充值下单 / 支付失败、房间绑定结果）：
        // 挂在**根层**、画在卡片与侧栏之上——侧栏展开时主卡被推到屏幕右侧，卡内的
        // SnackbarHost 会跟着跑出可视区；充值弹层开在侧栏上时，失败提示必须看得见。
        // 贴底、让开底栏，位置与卡内时一致。
        AppSnackbarHost(
            shellSnackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomReserveDp),
        )
        // 胖乖自动签到成功（2026-10-24）：onResume 协程经 QiekjSignInNoticeBus 落到这里，
        // 走同一条 shellSnackbar 底部提示卡通道
        QiekjSignInNoticeHost(snackbar = shellSnackbar, scope = shellScope)
        // 教务导入结果挂在根层：主界面三个 Tab 切换不会重建这个消费点，
        // 不会因为离开某一页而把同一条气泡重复弹出（2026-12-28）
        JwImportOutcomeEffect(snackbar = shellSnackbar)
        // 冷启动未读公告弹窗：挂在主界面根层，压在主界面与侧栏之上；
        // 只在主窗口出现（二级页窗口不挂，避免同一弹窗在两个窗口各弹一次）。
        AnnouncementPopupHost()
    }
}

/**
 * 侧栏入口面板的宿主：全量 uiState 只在这里收集。
 *
 * 放在独立 composable 里而不是 JuwApp 的 if 块内——直接在外层读 State 会让整个壳层
 * 跟着面板里的秒表每秒重组；独立函数把重组范围收在面板子树内。
 */
@Composable
private fun WaterEntrySheetHost(
    viewModel: WaterViewModel,
    onDismiss: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        val current = viewModel.uiState.value
        if (!current.balanceLoaded) viewModel.refreshBalance()
        if (current.devices.isEmpty()) viewModel.refreshDevices()
    }
    WaterEntrySheet(
        state = state,
        onUnlock = { viewModel.unlock() },
        onDismissFlow = { viewModel.dismissFlow() },
        onToggleUsePoints = { viewModel.toggleUsePoints() },
        onEndSession = { viewModel.endSessionLocally() },
        onDismiss = onDismiss,
    )
}

@Composable
private fun QzxyEntrySheetHost(
    viewModel: QzxyViewModel,
    loggedIn: Boolean,
    onStart: () -> Unit,
    onOpenDiagnostics: (String?) -> Unit,
    onOpenPage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        if (!viewModel.uiState.value.balanceLoaded) viewModel.refreshAccount()
    }
    QzxyEntrySheet(
        state = state,
        loggedIn = loggedIn,
        onStart = onStart,
        onResend = { viewModel.resendOpenData() },
        onStop = { viewModel.stopWater() },
        onAbandon = { viewModel.abandonWatering() },
        onClearDeviceRecord = { viewModel.clearDeviceRecord() },
        onClearAndOpen = { viewModel.clearAndOpen() },
        onRetryOpen = { viewModel.retryOpenAfterFailure() },
        onClearFromRecovery = { viewModel.clearFromRecovery() },
        onDismissRecovery = { viewModel.dismissRecovery() },
        onDismissBluetoothOff = { viewModel.dismissBluetoothOffDialog() },
        onDismissSettlement = { viewModel.dismissSettlement() },
        onOpenDiagnostics = onOpenDiagnostics,
        onOpenPage = onOpenPage,
        onDismiss = onDismiss,
    )
}

@Composable
private fun DrawerBackHandler(drawer: StackedDrawerState) {
    // 只读布尔量：progress 是 Animatable 的逐帧状态，放进 enabled 会让这里每帧重组。
    BackHandler(enabled = drawer.isVisible) { drawer.close() }
}

/**
 * 课表页背景层（只在课表 Tab 显示，DESIGN §4.21/§4.22）。
 *
 * 单独成一个 Composable 的唯一理由是**作用域**：`currentRouteOrNull()` 读的是 State，
 * 读在哪一层、哪一层就在切 tab 时重组。写成 `JuwApp` 体里的
 * `AnimatedVisibility(visible = …)` 会让整个壳层（含 28 参数的 `SideDrawerContent`）
 * 跟着重算——2026-11-06 交叉复核发现上一版只收窄了底栏那处，这里漏了。
 */
@Composable
private fun WeekBackgroundLayer(
    navController: NavHostController,
    shellPrefs: AppShellPrefs?,
) {
    AnimatedVisibility(
        visible = navController.currentRouteOrNull() == Routes.WEEK,
        enter = fadeIn(Motion.state()),
        exit = fadeOut(Motion.state()),
        modifier = Modifier.fillMaxSize(),
    ) {
        ScheduleBackgroundLayer(
            fileName = shellPrefs?.bgImageName,
            opacity = shellPrefs?.bgImageOpacity ?: 1f,
            dim = shellPrefs?.bgImageDim ?: 0f,
            blur = shellPrefs?.bgImageBlur ?: 0f,
            scale = shellPrefs?.bgImageScale ?: BgScale.Fill,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * 当前路由（Tab 判据）。**只能在真正需要它的那个小作用域里调用**。
 *
 * 为什么不做成 `JuwApp` 里的一个 `val`（2026-11-06）：`currentBackStackEntryAsState()`
 * 返回的是 State，读在哪一层，哪一层就订阅它——读在 `JuwApp` 体里意味着每切一次 tab
 * 都让整个壳层重算（`tabs` 列表、底栏净空、以及 28 个参数的 `SideDrawerContent`）。
 * 两个消费点（底栏 / 背景层）各自调用，订阅就各自落在那两个小作用域上。
 *
 * 代价是多挂一个 `OnDestinationChangedListener`（NavController 内部是个回调列表，
 * 两次订阅的开销可忽略）；换来的是壳层在切 tab 时不参与重组。
 */
@Composable
private fun NavHostController.currentRouteOrNull(): String? =
    // 2.8.4 的 collectAsState(initial = null) 在新订阅首帧必回 null；底栏藏在
    // AnimatedVisibility 里，退场后重新进入就会先按 null 选回「今日」再动画到课表。
    // 同步读取 NavController 当前项兜底，首帧直接是真实路由。
    currentBackStackEntryAsState().value?.destination?.route
        ?: currentBackStackEntry?.destination?.route

object Routes {
    const val TODAY = "today"
    const val WEEK = "week"
    const val JW = "jw"
}
