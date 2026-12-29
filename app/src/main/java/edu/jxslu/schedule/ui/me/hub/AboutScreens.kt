package edu.jxslu.schedule.ui.me.hub

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.R
import edu.jxslu.schedule.SubpageActivity
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.data.prefs.NoticeConsentRecord
import edu.jxslu.schedule.data.repo.AppCacheCleaner
import edu.jxslu.schedule.data.repo.CrashReporter
import edu.jxslu.schedule.data.repo.UpdateCheckResult
import edu.jxslu.schedule.domain.FirstRunNotice
import edu.jxslu.schedule.domain.FirstRunNotices
import edu.jxslu.schedule.domain.NoticeConsent
import edu.jxslu.schedule.domain.RechargeDisclaimer
import edu.jxslu.schedule.domain.UpdateManifest
import edu.jxslu.schedule.startActivityOutsideApp
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppPermissions
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.DisclaimerDialog
import edu.jxslu.schedule.ui.common.LicensesDialog
import edu.jxslu.schedule.ui.common.NoticeDialog
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.PermissionRow
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsScaffold
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.ebike.EbikeMapCache
import edu.jxslu.schedule.ui.me.WidgetCapabilities
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Agreement01
import me.rerere.hugeicons.stroke.Alert02
import me.rerere.hugeicons.stroke.BatteryCharging01
import me.rerere.hugeicons.stroke.Bug01
import me.rerere.hugeicons.stroke.CalendarSetting01
import me.rerere.hugeicons.stroke.Delete02
import me.rerere.hugeicons.stroke.Energy
import me.rerere.hugeicons.stroke.Github
import me.rerere.hugeicons.stroke.Image01
import me.rerere.hugeicons.stroke.InformationCircle
import me.rerere.hugeicons.stroke.MapsLocation02
import me.rerere.hugeicons.stroke.Megaphone01
import me.rerere.hugeicons.stroke.Notification01
import me.rerere.hugeicons.stroke.Refresh
import me.rerere.hugeicons.stroke.SoftwareLicense
import me.rerere.hugeicons.stroke.SystemUpdate01
import me.rerere.hugeicons.stroke.Heart
import edu.jxslu.schedule.ui.common.SettingIconTone

/** 公开仓库地址（GPL-3.0）；「开源仓库」点击后经系统浏览器打开。 */
private const val REPO_URL = "https://github.com/Inonvation/JUWPHub"

/**
 * 设置 → 关于 → 关于与更新：版本、手动 / 自动检查更新、开源仓库与许可。
 */
@Composable
fun AboutUpdateScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val repo = remember { Graph.repository(context) }
    // 可空初值 = 「还没读到」：**不要**在组合期 runBlocking 读 DataStore（2026-11-06 审计 §3.7）。
    // 也不给 Boolean 默认值当首帧——那会让开过自动检查的用户先看到开关是关的、再跳成开，
    // 正是当初加 runBlocking 要躲的那一下；现在改成「没读到就整行不渲染」，永不显示错值。
    val autoUpdateCheck by remember { repo.autoUpdateCheckEnabled }
        .collectAsStateWithLifecycle(initialValue = null)
    var showLicenses by remember { mutableStateOf(false) }
    var showDisclaimer by remember { mutableStateOf(false) }
    var showUserNotice by remember { mutableStateOf(false) }
    var showRechargeNotice by remember { mutableStateOf(false) }
    val prefs = remember { Graph.displayPrefs(context) }
    val userNoticeConsent by remember {
        prefs.noticeConsent(FirstRunNotice.UserNotice)
    }.collectAsStateWithLifecycle(initialValue = NoticeConsentRecord(version = 0, atMs = 0L))
    val userNoticeConfirmed =
        NoticeConsent.isConsented(userNoticeConsent.version, FirstRunNotices.VERSION)
    val showNotice: (String) -> Unit = { message ->
        scope.launch {
            snackbar.showNotice(AppNoticeVisuals(message, tone = NoticeTone.Warning))
        }
    }
    val updateCenter = remember { Graph.updateCenter(context) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateAvailable by remember { mutableStateOf<UpdateManifest?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    fun checkForUpdate() {
        if (updateChecking) return
        updateChecking = true
        updateAvailable = null
        scope.launch {
            val result = updateCenter.checkNow()
            updateChecking = false
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    updateAvailable = result.latest
                    showUpdateDialog = true
                }
                is UpdateCheckResult.UpToDate -> scope.launch {
                    snackbar.showNotice(
                        AppNoticeVisuals(
                            "当前 v${BuildConfig.VERSION_NAME} 已是最新版本",
                            tone = NoticeTone.Success,
                        ),
                    )
                }
                is UpdateCheckResult.Failed -> showNotice("检查失败：网络不可用或更新清单暂时无法访问，稍后再试")
            }
        }
    }

    SettingsScaffold(
        title = "关于与更新",
        onBack = onBack,
        windowInsets = WindowInsets.statusBars,
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) {
            AboutHeader()

            SettingsSection(title = "更新") {
                SettingItem(
                    title = "检查更新",
                    subtitle = when {
                        updateChecking -> "正在检查…"
                        updateAvailable != null ->
                            "发现新版本 v${updateAvailable!!.version}"
                        else -> "当前 v${BuildConfig.VERSION_NAME}"
                    },
                    icon = HugeIcons.Refresh,
                    enabled = !updateChecking,
                    onClick = {
                        if (updateAvailable != null) showUpdateDialog = true else checkForUpdate()
                    },
                )
                // 首帧未就绪（null）时这一行不渲染：宁可少一行一帧，也不让开关先显示错的
                // 状态再跳（见上方 autoUpdateCheck 的注释）。
                autoUpdateCheck?.let { checked ->
                    SettingSwitchRow(
                        title = "自动检查更新",
                        subtitle = "发现更新在今日页提示",
                        checked = checked,
                        onCheckedChange = { value ->
                            scope.launch { repo.setAutoUpdateCheckEnabled(value) }
                        },
                        icon = HugeIcons.SystemUpdate01,
                    )
                }
            }

            SettingsSection(title = "开源") {
                SettingItem(
                    title = "开源仓库",
                    subtitle = "github.com/Inonvation/JUWPHub",
                    icon = HugeIcons.Github,
                    onClick = { openUrl(context, REPO_URL)?.let(showNotice) },
                )
                SettingItem(
                    title = "开源许可",
                    subtitle = "GPL-3.0 · 第三方组件",
                    icon = HugeIcons.SoftwareLicense,
                    onClick = { showLicenses = true },
                )
            }

            SettingsSection(title = "条款与声明") {
                SettingItem(
                    title = "用户须知",
                    value = if (userNoticeConfirmed) "已确认" else "未确认",
                    icon = HugeIcons.Megaphone01,
                    onClick = { showUserNotice = true },
                )
                SettingItem(
                    title = "免责声明",
                    icon = HugeIcons.Agreement01,
                    onClick = { showDisclaimer = true },
                )
                SettingItem(
                    title = "充值风险提醒",
                    icon = HugeIcons.Alert02,
                    onClick = { showRechargeNotice = true },
                )
            }

            SettingsSection(title = "支持") {
                SettingItem(
                    title = "支持开发",
                    subtitle = "扫码赞赏作者",
                    icon = HugeIcons.Heart,
                    iconTone = SettingIconTone.Red,
                    onClick = { SubpageActivity.start(context, SubpageScreen.SUPPORT_DEV) },
                )
            }
    }

    if (showLicenses) {
        LicensesDialog(onDismiss = { showLicenses = false })
    }
    if (showUpdateDialog) {
        updateAvailable?.let { manifest ->
            UpdateDetailsSheet(
                manifest = manifest,
                onDismiss = { showUpdateDialog = false },
                onSnooze = {
                    updateCenter.snooze(manifest.version)
                    scope.launch {
                        snackbar.showNotice(
                            AppNoticeVisuals(
                                "已设为稍后更新，24 小时内不再自动提醒",
                                tone = NoticeTone.Success,
                            ),
                        )
                    }
                },
            )
        }
    }
    if (showDisclaimer) {
        DisclaimerDialog(onDismiss = { showDisclaimer = false })
    }
    if (showUserNotice) {
        NoticeDialog(
            title = FirstRunNotices.title(FirstRunNotice.UserNotice),
            intro = FirstRunNotices.intro(FirstRunNotice.UserNotice),
            items = FirstRunNotices.items(FirstRunNotice.UserNotice),
            onDismiss = {
                showUserNotice = false
                scope.launch {
                    prefs.markNoticeConsented(FirstRunNotice.UserNotice, FirstRunNotices.VERSION)
                }
            },
        )
    }
    if (showRechargeNotice) {
        NoticeDialog(
            title = "充值风险提醒",
            intro = "以下三条在每个充值入口都会再提醒一次；这里是随时可查的全文。",
            items = RechargeDisclaimer.ITEMS,
            onDismiss = { showRechargeNotice = false },
        )
    }
}

/**
 * 关于页顶部（GitHub 风格）：应用图标 + 应用名 + 版本号 + 一句身份说明。
 * 版本与检查更新状态不再单列一行，统一收在下方「更新」分区。
 */
@Composable
private fun AboutHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            // 前景位图是 108dp 画布、图形占中间 51dp：放大到 100dp 裁掉外圈留白，
            // 72dp 的圆角方框里才看得出图形（直接 72dp 缩进去图形只剩三分之一）。
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = "JUWPHub 图标",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(100.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "JUWPHub",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "江西水利电力大学校园服务 · 非官方",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
    }
}


/**
 * 设置 → 数据与权限 → 权限与存储（DESIGN §3.12 / §3.3，2026-11-01 合并）。
 *
 * 权限与存储合并为一页：权限部分沿用「进页只读检测、点了才申请」的口径，
 * 存储部分保留缓存清理与诊断日志。通知 / 日历 / 定位 / 相册都从这里申请，
 * 提醒页不再重复放「系统通知权限」行。
 */
@Composable
fun PermissionsStorageScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showNotice: (String) -> Unit = { message ->
        scope.launch {
            snackbar.showNotice(AppNoticeVisuals(message, tone = NoticeTone.Warning))
        }
    }

    // ---- 权限状态（自原权限设置页合并）----
    var batteryWhitelisted by remember {
        mutableStateOf(WidgetCapabilities.isIgnoringBatteryOptimizations(context))
    }
    var notifEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var calendarGranted by remember { mutableStateOf(AppPermissions.calendarGranted(context)) }
    var locationGranted by remember { mutableStateOf(AppPermissions.locationGranted(context)) }
    // 权限给全了不代表定位能用：系统「位置信息」总开关另算，两种失败要分开讲
    var locationServiceOn by remember { mutableStateOf(AppPermissions.locationServiceEnabled(context)) }
    var albumWriteGranted by remember { mutableStateOf(AppPermissions.albumWriteGranted(context)) }

    // 从系统设置 / 厂商管家页回来时重读徽标（小组件设置页同口径）
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryWhitelisted = WidgetCapabilities.isIgnoringBatteryOptimizations(context)
                notifEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                calendarGranted = AppPermissions.calendarGranted(context)
                locationGranted = AppPermissions.locationGranted(context)
                locationServiceOn = AppPermissions.locationServiceEnabled(context)
                albumWriteGranted = AppPermissions.albumWriteGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // 以实际系统状态为准重读（拒绝后徽标也要跟着变）
        notifEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        // 拒绝后不再原地重弹：系统第二次起会静默拒绝，直接带去系统通知设置页
        if (!granted) AppPermissions.jumpNotificationSettings(context)
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        calendarGranted = grants.values.all { it }
        if (!grants.values.all { it }) AppPermissions.jumpAppDetails(context)
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        // 精确给不给都算可用，粗略那一档也够定位到那一片
        locationGranted = grants.values.any { it }
        locationServiceOn = AppPermissions.locationServiceEnabled(context)
        if (!locationGranted) AppPermissions.jumpAppDetails(context)
    }

    val albumWriteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        albumWriteGranted = granted
        if (!granted) AppPermissions.jumpAppDetails(context)
    }

    val requestNotif = {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            AppPermissions.jumpNotificationSettings(context)
        }
    }

    // 申请前只挑缺的那几个：已经给过的权限再申请一次，系统会当拒绝处理（框都不弹）
    val requestCalendar = {
        val needed = AppPermissions.missing(context, AppPermissions.calendar)
        if (needed.isEmpty()) {
            AppPermissions.jumpAppDetails(context)
        } else {
            calendarPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    val requestLocation = {
        val needed = AppPermissions.missing(context, AppPermissions.location)
        if (needed.isEmpty()) {
            AppPermissions.jumpAppDetails(context)
        } else {
            locationPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    // ---- 存储与诊断（原 PermissionsStorageScreen）----
    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var showClearCache by remember { mutableStateOf(false) }
    var clearingCache by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        cacheBytes = AppCacheCleaner.measure(context)
    }

    var crashRefresh by remember { mutableStateOf(0) }
    val crashFiles = remember(crashRefresh) { CrashReporter.listFiles(context) }
    val crashFileCount = crashFiles.size
    fun runClearCache() {
        if (clearingCache) return
        clearingCache = true
        scope.launch {
            val result = AppCacheCleaner.clear(context)
            cacheBytes = AppCacheCleaner.measure(context)
            crashRefresh++
            clearingCache = false
            showClearCache = false
            scope.launch {
                snackbar.showNotice(
                    AppNoticeVisuals(
                        if (result.allOk) {
                            if (result.freedBytes > 0) {
                                "已清理缓存，释放 ${edu.jxslu.schedule.domain.SizeText.format(result.freedBytes)}"
                            } else {
                                "已清理缓存，当前没有可释放的空间"
                            }
                        } else {
                            "部分缓存没清干净，可稍后重试"
                        },
                        tone = if (result.allOk) NoticeTone.Success else NoticeTone.Warning,
                    ),
                )
            }
        }
    }

    var shareLatestCrash by remember { mutableStateOf(false) }
    LaunchedEffect(shareLatestCrash) {
        if (!shareLatestCrash) return@LaunchedEffect
        shareLatestCrash = false
        val files = CrashReporter.listFiles(context)
        if (files.isEmpty()) return@LaunchedEffect
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                files.first(),
            )
            context.startActivityOutsideApp(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "崩溃记录",
                ),
            )
        }.onFailure { showNotice("无法发起分享") }
    }

    SettingsScaffold(
        title = "权限与存储",
        onBack = onBack,
        windowInsets = pinnedStatusBars(),
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) {
            SettingsSection(title = "保持后台可用") {
                PermissionRow(
                    title = "忽略电池优化",
                    detail = "防止系统冻结后台刷新",
                    granted = batteryWhitelisted,
                    icon = HugeIcons.BatteryCharging01,
                    actionText = if (batteryWhitelisted) "查看" else "去开启",
                    onClick = { WidgetCapabilities.jumpBatteryOptimization(context) },
                )
                PermissionRow(
                    title = "允许自启动 / 锁后台",
                    detail = "被杀后可自动恢复",
                    granted = null,
                    icon = HugeIcons.Energy,
                    actionText = "去设置",
                    onClick = { WidgetCapabilities.jumpAutoStart(context) },
                )
            }
            SettingsSection(title = "通知") {
                PermissionRow(
                    title = "允许通知",
                    detail = if (notifEnabled) {
                        "已开启"
                    } else {
                        "未开启"
                    },
                    granted = notifEnabled,
                    icon = HugeIcons.Notification01,
                    actionText = if (notifEnabled) "去设置" else "去开启",
                    onClick = { requestNotif() },
                )
            }
            SettingsSection(title = "日历") {
                PermissionRow(
                    title = "日历读写",
                    detail = if (calendarGranted) {
                        "已开启"
                    } else {
                        "未开启"
                    },
                    granted = calendarGranted,
                    icon = HugeIcons.CalendarSetting01,
                    actionText = if (calendarGranted) "查看" else "去开启",
                    onClick = { requestCalendar() },
                )
            }
            SettingsSection(title = "定位") {
                PermissionRow(
                    title = "位置信息",
                    detail = when {
                        !locationGranted -> "未开启"
                        !locationServiceOn -> "系统位置信息总开关已关"
                        else -> "已开启"
                    },
                    granted = locationGranted && locationServiceOn,
                    icon = HugeIcons.MapsLocation02,
                    actionText = if (locationGranted) "查看" else "去开启",
                    // 只有权限真的缺了才申请；总开关关着时带用户去应用详情页没有意义
                    onClick = {
                        if (locationGranted) AppPermissions.jumpAppDetails(context) else requestLocation()
                    },
                )
            }
            // Android 10 起系统相册走 MediaStore，不需要权限；这一段只服务老系统的设备
            if (AppPermissions.albumWriteNeeded) {
                SettingsSection(title = "相册") {
                    PermissionRow(
                        title = "相册写入",
                        detail = if (albumWriteGranted) {
                            "已开启"
                        } else {
                            "未开启"
                        },
                        granted = albumWriteGranted,
                        icon = HugeIcons.Image01,
                        actionText = if (albumWriteGranted) "查看" else "去开启",
                        onClick = {
                            if (albumWriteGranted) {
                                AppPermissions.jumpAppDetails(context)
                            } else {
                                albumWriteLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }
                        },
                    )
                }
            }
            SettingsSection(title = "存储与诊断") {
                SettingItem(
                    title = "清理缓存",
                    subtitle = buildString {
                        append("网页缓存 · 地图瓦片 · 崩溃记录等")
                        cacheBytes?.let { append(" · 共 ").append(EbikeMapCache.sizeLabel(it)) }
                    },
                    icon = HugeIcons.Delete02,
                    onClick = { showClearCache = true },
                )
                SettingItem(
                    title = "导出诊断日志",
                    subtitle = crashFileCount.takeIf { it > 0 }?.let { "$it 份崩溃记录" }
                        ?: "没有崩溃记录",
                    icon = HugeIcons.Bug01,
                    showArrow = crashFileCount > 0,
                    onClick = { shareLatestCrash = crashFileCount > 0 },
                )
            }
    }

    if (showClearCache) {
        AppConfirmDialog(
            title = "清理缓存？",
            message = buildString {
                append("将删除网页缓存与登录状态、离线地图瓦片、崩溃记录、校历图片等临时数据")
                cacheBytes?.let { append("（共 ").append(EbikeMapCache.sizeLabel(it)).append("）") }
                append("。不影响课表成绩、笔记作业、账号密码等数据；下次打开教务网页需要重新登录。")
            },
            // 清理进行中主键变「清理中…」并连同取消键一起禁用。dismissEnabled = false 时
            // 公共件把点外部/返回键也一并挡掉，与原来 onDismissRequest 里的 if (!clearingCache) 等价
            confirmLabel = if (clearingCache) "清理中…" else "清理",
            confirmEnabled = !clearingCache,
            dismissEnabled = !clearingCache,
            danger = true,
            onConfirm = { runClearCache() },
            onDismiss = { showClearCache = false },
        )
    }
}
