package edu.jxslu.schedule.ui.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.R
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.ui.common.LoadingHint
import edu.jxslu.schedule.ui.common.AppleScrollEdgeBlur
import edu.jxslu.schedule.ui.common.LocalBottomBarClearance
import edu.jxslu.schedule.ui.common.AppTopBar
import edu.jxslu.schedule.ui.common.SettingIconTone
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.rememberResumeTick
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiBrain01
import me.rerere.hugeicons.stroke.Link01
import me.rerere.hugeicons.stroke.Alert02
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.BellRing
import me.rerere.hugeicons.stroke.CalendarSetting01
import me.rerere.hugeicons.stroke.CalendarSync
import me.rerere.hugeicons.stroke.CalendarClock
import me.rerere.hugeicons.stroke.Database
import me.rerere.hugeicons.stroke.GridView
import me.rerere.hugeicons.stroke.Globe02
import me.rerere.hugeicons.stroke.InformationCircle
import me.rerere.hugeicons.stroke.Palette
import me.rerere.hugeicons.stroke.Shield01
import me.rerere.hugeicons.stroke.SidebarLeft01
import me.rerere.hugeicons.stroke.UserAccount

/**
 * 设置根页（DESIGN §3.3）：独立窗口里的入口页。
 *
 * 2026-11-01 重排为 7 节；2026-11-06 精简为 **6 节**：外观与功能 → 课表 → 提醒 →
 * 桌面与日历 → 数据与权限 → 关于（原「外观与交互」单行分区并进「功能」，见下方注释）。
 * 根页只做入口，不再有「功能 / 课表 / 提醒与桌面」这类中转 hub；每个入口最多一跳进到叶子页。
 * 支持开发归「关于」。
 *
 * 进页仍会做一次「班级为空就补抓」的 ProfileSync（闸门在 `ProfileSyncRules`，
 * 每天最多一次、失败静默）——左侧栏那行身份（姓名 / 班级）靠它填。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpen: (SubpageScreen) -> Unit,
    /** 从侧栏齿轮进来时给返回箭头（独立窗口，恒有）。 */
    onBack: (() -> Unit)? = null,
    viewModel: MeViewModel = viewModel(
        factory = MeViewModel.Factory(Graph.repository(LocalContext.current)),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 苹果风滚动边缘（2026-12-28）：内容铺到顶栏下面，顶栏用 Glasmio 渐进模糊采样页面内容。
    val apple = LocalAppleStyle.current
    val scrollState = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(scrollState)
    val pageBackdrop = rememberLayerBackdrop()
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barHeight = with(LocalDensity.current) { barHeightPx.toDp() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (apple) {
                Box(Modifier.fillMaxWidth().onSizeChanged { barHeightPx = it.height }) {
                    AppleScrollEdgeBlur(
                        backdrop = pageBackdrop,
                        progress = { glassEdge.value },
                        barHeight = barHeight,
                    )
                    AppTopBar(
                        title = stringResource(R.string.settings_title),
                        onBack = onBack,
                        windowInsets = WindowInsets.statusBars,
                        backIcon = HugeIcons.ArrowLeft01,
                        transparent = true,
                        backdrop = pageBackdrop,
                    )
                }
            } else {
                AppTopBar(
                    title = stringResource(R.string.settings_title),
                    onBack = onBack,
                    windowInsets = WindowInsets.statusBars,
                    backIcon = HugeIcons.ArrowLeft01,
                )
            }
        },
    ) { padding ->
        if (state.loading) {
            LoadingHint("正在读取设置", modifier = Modifier.fillMaxSize())
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (apple) {
                        Modifier
                            .layerBackdrop(pageBackdrop)
                            // 底色录进捕获层：返回钮采到页面底色 + 背后内容，不会发灰。
                            .background(MaterialTheme.colorScheme.background)
                            .scrollEdgeContentFade(
                                progress = { glassEdge.value },
                                headerHeight = barHeight,
                                headerTop = statusTop,
                                solidBackgroundColor = MaterialTheme.colorScheme.background,
                            )
                    } else {
                        Modifier.padding(padding)
                    },
                )
                .verticalScroll(scrollState)
                .then(if (apple) Modifier.padding(top = barHeight) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                // 悬浮底栏的净空加在滚动内容上（DESIGN §4.22），最后一项顶出胶囊。
                .padding(bottom = LocalBottomBarClearance.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val prefsStore = remember { Graph.displayPrefs(context) }
            val resumeTick = rememberResumeTick()
            val profileClass by remember {
                prefsStore.profileClass
            }.collectAsState(initial = "")
            val pendingChanges by remember { prefsStore.schedulePendingChanges }
                .collectAsStateWithLifecycle(initialValue = null)
            val pendingCount = remember(pendingChanges) { pendingChanges?.groupCount() ?: 0 }
            LaunchedEffect(resumeTick) {
                if (profileClass.isBlank()) {
                    runCatching { Graph.profileSync(context).syncOnce() }
                }
            }

            // 账号与登录原在侧栏头像下方，2026-12-29 移入设置根页首位（用户口径）
            SettingsSection(title = "账号") {
                SettingItem(
                    title = "账号与登录",
                    subtitle = "各平台账号状态 · 补登入口",
                    icon = HugeIcons.UserAccount,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.ACCOUNTS) },
                )
            }

            SettingsSection(title = "外观与功能") {
                SettingItem(
                    title = "外观与交互",
                    subtitle = "主题 · 字体 · 触感 · 导航",
                    icon = HugeIcons.Palette,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.APPEARANCE_SETTINGS) },
                )
                SettingItem(
                    title = "侧栏",
                    subtitle = "第三方应用顺序与显示",
                    icon = HugeIcons.SidebarLeft01,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.SIDEBAR_SETTINGS) },
                )
                SettingSwitchRow(
                    title = "VPN / 代理检测",
                    subtitle = "检测到 VPN 或代理时暂停联网",
                    checked = state.displayPrefs.vpnGuardEnabled,
                    onCheckedChange = viewModel::setVpnGuardEnabled,
                    // 图标不重复（2026-12-30）：Shield01 留给「权限与存储」，网络类用 Globe02
                    icon = HugeIcons.Globe02,
                    iconTone = SettingIconTone.Blue,
                )
            }

            SettingsSection(title = "课表") {
                val weekSuffix = if (state.currentWeek > 0) " · 第 ${state.currentWeek} 周" else ""
                SettingItem(
                    title = "课表",
                    subtitle = "当前：${state.timetableName.ifBlank { "—" }}$weekSuffix",
                    icon = HugeIcons.CalendarSetting01,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.TIMETABLE_HUB) },
                )
                SettingItem(
                    title = "调课",
                    subtitle = "把某天的课调到另一天",
                    icon = HugeIcons.CalendarSync,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.COURSE_TWEAK) },
                )
                SettingItem(
                    title = "变动检测",
                    titleTag = if (pendingCount > 0) "${pendingCount}处差异" else null,
                    subtitle = "自动比对教务课表",
                    icon = HugeIcons.Alert02,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.SCHEDULE_CHANGES) },
                )
                SettingItem(
                    title = "智能调课",
                    subtitle = "粘贴通知识别，也可 AI 读截图",
                    icon = HugeIcons.AiBrain01,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.AI_SCHEDULE) },
                )
            }

            SettingsSection(title = "提醒与桌面") {
                SettingItem(
                    title = "提醒",
                    subtitle = "上课 · 作业截止 · 免扰时段",
                    icon = HugeIcons.BellRing,
                    iconTone = SettingIconTone.Orange,
                    onClick = { onOpen(SubpageScreen.REMINDER_SETTINGS) },
                )
                SettingItem(
                    title = "桌面小组件",
                    subtitle = "课表 · 校园卡电费 · 开水卡",
                    icon = HugeIcons.GridView,
                    iconTone = SettingIconTone.Green,
                    onClick = { onOpen(SubpageScreen.WIDGET_SETTINGS) },
                )
                SettingItem(
                    title = "日历同步",
                    subtitle = "课表写入系统日历并带提醒",
                    // 图标不重复（2026-12-30）：「课表」用 CalendarSetting01，日历同步用 CalendarClock
                    icon = HugeIcons.CalendarClock,
                    iconTone = SettingIconTone.Green,
                    onClick = { onOpen(SubpageScreen.CALENDAR_SETTINGS) },
                )
            }

            SettingsSection(title = "数据与权限") {
                // 本机 MCP 置顶（2026-12-29 用户口径）
                SettingItem(
                    title = "本机 MCP",
                    subtitle = "允许本机客户端查询已授权的校园数据",
                    icon = HugeIcons.Link01,
                    iconTone = SettingIconTone.Blue,
                    onClick = { onOpen(SubpageScreen.MCP_SETTINGS) },
                )
                SettingItem(
                    title = "课表数据",
                    subtitle = "导入 · 导出 · 清空",
                    icon = HugeIcons.Database,
                    iconTone = SettingIconTone.Gray,
                    onClick = { onOpen(SubpageScreen.DATA_SETTINGS) },
                )
                SettingItem(
                    title = "权限与存储",
                    subtitle = "通知 · 日历 · 定位 · 缓存",
                    icon = HugeIcons.Shield01,
                    iconTone = SettingIconTone.Gray,
                    onClick = { onOpen(SubpageScreen.PERMISSIONS_STORAGE) },
                )
            }

            SettingsSection(title = "关于") {
                SettingItem(
                    title = "关于与更新",
                    subtitle = "v${BuildConfig.VERSION_NAME} · 更新 · 开源 · 声明",
                    icon = HugeIcons.InformationCircle,
                    iconTone = SettingIconTone.Gray,
                    onClick = { onOpen(SubpageScreen.ABOUT_UPDATE) },
                )
            }
        }
    }
}
