package edu.jxslu.schedule.ui.me.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.domain.StartPage
import edu.jxslu.schedule.domain.ThemeMode
import edu.jxslu.schedule.domain.ThemePalette
import edu.jxslu.schedule.domain.ThemeStyle
import edu.jxslu.schedule.effectiveThemeStyleBlocking
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.AppTopBar
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import edu.jxslu.schedule.ui.common.AppleScrollEdgeBlur
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import edu.jxslu.schedule.ui.common.ImeAwareModalBottomSheet
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.SettingChoiceRow
import edu.jxslu.schedule.ui.common.SettingIconTone
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.me.MeViewModel
import edu.jxslu.schedule.ui.theme.paletteSwatch
import io.github.neoruaa.glasmio.glass.render.isRuntimeShaderSupported
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Blur
import me.rerere.hugeicons.stroke.ColorPicker
import me.rerere.hugeicons.stroke.Home01
import me.rerere.hugeicons.stroke.Palette
import me.rerere.hugeicons.stroke.Star
import me.rerere.hugeicons.stroke.SwatchBook
import me.rerere.hugeicons.stroke.TextFont
import me.rerere.hugeicons.stroke.Vibrate

/**
 * 设置 → 应用 → 外观与交互（DESIGN §3.3）。
 *
 * 原「通用设置」的观感与布局、页面与导航两节；功能开关已上提到设置根页
 * （天气 / 快捷方式 / 百宝箱），本页只留外观与导航。主题读写仍走 [MeViewModel]，
 * 改完立即生效。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsScreen(
    onBack: () -> Unit,
    viewModel: MeViewModel = viewModel(
        factory = MeViewModel.Factory(Graph.repository(LocalContext.current)),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 主题风格重启生效：这里看的是当前进程真正生效的冻结值，不是刚选中待重启的落盘值。
    val appleStyle = effectiveThemeStyleBlocking() == ThemeStyle.Apple
    val shaderEffectsSupported = isRuntimeShaderSupported()
    // 「猜你想用」开关（DESIGN §4.51）：单独一条流，不掺进 displayPrefs 合并模型
    val guessEnabled by viewModel.guessYouWantEnabled.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showPaletteSheet by remember { mutableStateOf(false) }
    val showNotice: (String) -> Unit = { message ->
        scope.launch {
            snackbar.showNotice(AppNoticeVisuals(message, tone = NoticeTone.Info))
        }
    }

    val apple = LocalAppleStyle.current
    val scrollState = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(scrollState)
    val pageBackdrop = rememberLayerBackdrop()
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barHeight = with(LocalDensity.current) { barHeightPx.toDp() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Scaffold(
        topBar = {
            if (apple) {
                Box(Modifier.fillMaxWidth().onSizeChanged { barHeightPx = it.height }) {
                    AppleScrollEdgeBlur(
                        backdrop = pageBackdrop,
                        progress = { glassEdge.value },
                        barHeight = barHeight,
                    )
                    AppTopBar(
                        title = "外观与交互",
                        onBack = onBack,
                        transparent = true,
                        backdrop = pageBackdrop,
                    )
                }
            } else {
                AppTopBar(title = "外观与交互", onBack = onBack)
            }
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsSection(title = "主题与字体") {
                SettingChoiceRow(
                    title = "外观主题",
                    icon = HugeIcons.Palette,
                    iconTone = SettingIconTone.Blue,
                    options = ThemeMode.entries.map { it.label },
                    selectedIndex = ThemeMode.entries.indexOf(state.themeMode),
                    onSelect = { index ->
                        viewModel.setThemeMode(ThemeMode.entries[index])
                    },
                )
                SettingChoiceRow(
                    title = "主题风格",
                    titleTag = "重启生效",
                    subtitle = "苹果风配色与组件，重启应用后生效",
                    icon = HugeIcons.Blur,
                    iconTone = SettingIconTone.Purple,
                    options = ThemeStyle.entries.map { it.label },
                    selectedIndex = ThemeStyle.entries.indexOf(state.displayPrefs.themeStyle),
                    onSelect = { index ->
                        val next = ThemeStyle.entries[index]
                        if (next != state.displayPrefs.themeStyle) {
                            viewModel.setThemeStyle(next)
                            showNotice("已保存，重启应用后生效")
                        }
                    },
                )
                SettingItem(
                    title = "主题配色",
                    subtitle = when {
                        appleStyle -> "苹果风固定使用 iOS 系统色"
                        state.displayPrefs.dynamicColor -> "关闭动态取色后生效"
                        else -> "内置配色，选中即实时生效"
                    },
                    icon = HugeIcons.SwatchBook,
                    iconTone = SettingIconTone.Purple,
                    value = if (appleStyle) "系统色" else state.displayPrefs.themePalette.label,
                    enabled = !state.displayPrefs.dynamicColor && !appleStyle,
                    onClick = { showPaletteSheet = true },
                )
                SettingSwitchRow(
                    title = "触感反馈",
                    checked = state.displayPrefs.hapticsEnabled,
                    onCheckedChange = viewModel::setHapticsEnabled,
                    icon = HugeIcons.Vibrate,
                    iconTone = SettingIconTone.Orange,
                )
                SettingSwitchRow(
                    title = "动态取色",
                    subtitle = if (appleStyle) {
                        "苹果风下由 iOS 系统色接管"
                    } else {
                        "跟随壁纸配色（Material You）"
                    },
                    checked = state.displayPrefs.dynamicColor,
                    onCheckedChange = viewModel::setDynamicColor,
                    icon = HugeIcons.ColorPicker,
                    iconTone = SettingIconTone.Green,
                    enabled = !appleStyle,
                )
                SettingSwitchRow(
                    title = "固定字体大小",
                    subtitle = "不随系统字体缩放；关闭后跟随系统",
                    checked = state.displayPrefs.fontScaleLocked,
                    onCheckedChange = viewModel::setFontScaleLocked,
                    icon = HugeIcons.TextFont,
                    iconTone = SettingIconTone.Gray,
                )
            }

            if (appleStyle) {
                SettingsSection(title = "液态玻璃") {
                    SettingSwitchRow(
                        title = "Liquid Glass",
                        subtitle = if (!shaderEffectsSupported) {
                            "需要 Android 13 或更高版本"
                        } else {
                            "液态玻璃材质与折射效果"
                        },
                        checked = shaderEffectsSupported && state.displayPrefs.liquidGlassEnabled,
                        onCheckedChange = viewModel::setLiquidGlassEnabled,
                        icon = HugeIcons.Blur,
                        iconTone = SettingIconTone.Blue,
                        enabled = shaderEffectsSupported && !state.displayPrefs.reduceTransparency,
                    )
                    SettingSwitchRow(
                        title = "降低透明度",
                        subtitle = if (!shaderEffectsSupported) {
                            "Android 12 / 12L 上始终开启"
                        } else {
                            "关闭玻璃折射，提升文字可读性"
                        },
                        checked = !shaderEffectsSupported || state.displayPrefs.reduceTransparency,
                        onCheckedChange = viewModel::setReduceTransparency,
                        icon = HugeIcons.Blur,
                        iconTone = SettingIconTone.Gray,
                        enabled = shaderEffectsSupported,
                        dimWhenDisabled = false,
                    )
                }
            }

            SettingsSection(title = "导航与悬浮") {
                SettingSwitchRow(
                    title = "悬浮导航栏",
                    titleTag = if (appleStyle) null else "重启生效",
                    subtitle = if (appleStyle) {
                        "苹果风固定开启，底栏始终为悬浮玻璃"
                    } else {
                        "底栏半透明，背景图透到屏幕底部"
                    },
                    checked = appleStyle || state.displayPrefs.floatingNavBar,
                    onCheckedChange = { value ->
                        viewModel.setFloatingNavBar(value)
                        showNotice("已保存，重启应用后生效")
                    },
                    icon = HugeIcons.Blur,
                    iconTone = SettingIconTone.Blue,
                    enabled = !appleStyle,
                    dimWhenDisabled = false,
                )
                val startPages = StartPage.visiblePages()
                val effectiveStart = StartPage.effectivePage(state.displayPrefs.startPage)
                SettingChoiceRow(
                    title = "启动页",
                    titleTag = "重启生效",
                    subtitle = "打开应用时先显示这一页",
                    icon = HugeIcons.Home01,
                    iconTone = SettingIconTone.Green,
                    options = startPages.map { it.label },
                    selectedIndex = startPages.indexOf(effectiveStart),
                    onSelect = { index ->
                        viewModel.setStartPage(startPages[index])
                        showNotice("已保存，重启应用后生效")
                    },
                )
            }

            // 首页展示型推荐（DESIGN §3.33 / §4.51）：默认开，关 → 开清空习惯数据。
            // 放「外观与交互」是用户口径（2026-11-17），虽然它不是纯观感项，但同属今日页展示。
            SettingsSection(title = "今日页") {
        SettingSwitchRow(
            title = "猜你想用",
            subtitle = "收件箱上方按时段推荐",
                    checked = guessEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.setGuessYouWantEnabled(enabled)
                        if (enabled) showNotice("已清空使用习惯记录")
                    },
                    icon = HugeIcons.Star,
                    iconTone = SettingIconTone.Orange,
                )
            }
        }
    }

    if (showPaletteSheet) {
        ImeAwareModalBottomSheet(onDismiss = { showPaletteSheet = false }) {
            PalettePickerSheet(
                selected = state.displayPrefs.themePalette,
                onSelect = { palette ->
                    haptics.toggle()
                    viewModel.setThemePalette(palette)
                },
            )
        }
    }
}

/** 主题配色色卡弹层：选中只写偏好不关弹层，方便连续试色。 */
@Composable
private fun PalettePickerSheet(
    selected: ThemePalette,
    onSelect: (ThemePalette) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            "主题配色",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        ThemePalette.entries.forEach { palette ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(palette) }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    paletteSwatch(palette).forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    palette.label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                if (palette == selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "已选中",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
