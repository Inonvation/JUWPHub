package edu.jxslu.schedule.ui.theme.apple

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.kyant.backdrop.backdrops.LayerBackdrop
import edu.jxslu.schedule.domain.ThemePalette

/**
 * 苹果风的语义颜色。页面只取“角色”：
 * - 底色/卡片用 grouped 系；正文用 label 系；蓝色只给返回、链接、主操作和选中；
 * - switchOn、warning、destructive 是固定系统语气色，不跟主题强调色漂移。
 *
 * 色值以 iOS 动态系统色的常见取值为起点，真机亮度/对比度验收后收口。
 */
internal data class AppleColors(
    val groupedBackground: Color,
    val secondaryGroupedBackground: Color,
    val raisedSurface: Color,
    val fillPrimary: Color,
    val fillSecondary: Color,
    val labelPrimary: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val separator: Color,
    val tint: Color,
    val switchOn: Color,
    val warning: Color,
    val destructive: Color,
    val pressedOverlay: Color,
    /** 底栏 A/B 档叠在 backdrop 上的原 40% 容器色（沿用已验收底栏，不改观感）。 */
    val glassTint: Color,
    /** API 26–30 / 省电 / 低内存的 C 档：不透明磨砂替代，禁止再裸出 40% 透明底。 */
    val glassFallback: Color,
    val glassFallbackRim: Color,
    /**
     * 小尺寸液态玻璃控件（返回圆钮等）叠在 backdrop 上的表面色：
     * 浅色偏白半透、深色只叠一层很淡的白。按压时表面会再变清透，让折射与高光透出来。
     */
    val glassSurface: Color,
    val purple: Color,
    val gray: Color,
)

/**
 * 苹果风强调色：外观页「主题配色」在苹果风下只换这一项，底色 / 卡片 / 正文仍是 iOS 中性灰。
 *
 * 色值按 iOS 系统色口径微调：浅色在白底、深色在 `1C1C1E` 底上的文字对比度 ≥ 4.5
 * （晴空蓝沿用原系统蓝 4.02，保持既有观感）；白字实心按钮对比度 ≥ 3.0（与原系统蓝同档）。
 * 晴空蓝 = iOS 系统蓝，是苹果风默认配色，改色值时不能把默认观感一起改掉。
 */
internal fun appleAccent(palette: ThemePalette, dark: Boolean): Color = when (palette) {
    ThemePalette.SkyBlue -> if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    ThemePalette.Brand -> if (dark) Color(0xFF16A0A0) else Color(0xFF0F7C7C)
    ThemePalette.DuskPurple -> if (dark) Color(0xFFBF5AF2) else Color(0xFF7A3FB0)
    ThemePalette.Sakura -> if (dark) Color(0xFFFF375F) else Color(0xFFD6336C)
    ThemePalette.Sunset -> if (dark) Color(0xFFD97706) else Color(0xFFB85A00)
    ThemePalette.Forest -> if (dark) Color(0xFF28A745) else Color(0xFF1F7F37)
}

internal fun appleColors(dark: Boolean, palette: ThemePalette = ThemePalette.SkyBlue): AppleColors =
    (if (dark) AppleDarkColors else AppleLightColors).copy(tint = appleAccent(palette, dark))

private val AppleLightColors = AppleColors(
    groupedBackground = Color(0xFFF2F2F7),
    secondaryGroupedBackground = Color(0xFFFFFFFF),
    raisedSurface = Color(0xFFFFFFFF),
    fillPrimary = Color(0xFF787880).copy(alpha = 0.16f),
    fillSecondary = Color(0xFF787880).copy(alpha = 0.12f),
    labelPrimary = Color(0xFF000000),
    labelSecondary = Color(0xFF3C3C43).copy(alpha = 0.60f),
    labelTertiary = Color(0xFF3C3C43).copy(alpha = 0.30f),
    separator = Color(0xFF3C3C43).copy(alpha = 0.29f),
    tint = Color(0xFF007AFF),
    switchOn = Color(0xFF34C759),
    warning = Color(0xFFFF9500),
    destructive = Color(0xFFFF3B30),
    pressedOverlay = Color(0xFF000000).copy(alpha = 0.06f),
    glassTint = Color(0xFFFAFAFA).copy(alpha = 0.40f),
    glassFallback = Color(0xFFFAFAFA).copy(alpha = 0.96f),
    glassFallbackRim = Color(0xFF000000).copy(alpha = 0.08f),
    glassSurface = Color.White.copy(alpha = 0.66f),
    purple = Color(0xFFAF52DE),
    gray = Color(0xFF8E8E93),
)

private val AppleDarkColors = AppleColors(
    groupedBackground = Color(0xFF000000),
    secondaryGroupedBackground = Color(0xFF1C1C1E),
    raisedSurface = Color(0xFF2C2C2E),
    fillPrimary = Color(0xFF787880).copy(alpha = 0.32f),
    fillSecondary = Color(0xFF787880).copy(alpha = 0.24f),
    labelPrimary = Color(0xFFFFFFFF),
    labelSecondary = Color(0xFFEBEBF5).copy(alpha = 0.60f),
    labelTertiary = Color(0xFFEBEBF5).copy(alpha = 0.30f),
    separator = Color(0xFF545458).copy(alpha = 0.65f),
    tint = Color(0xFF0A84FF),
    switchOn = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
    destructive = Color(0xFFFF453A),
    pressedOverlay = Color(0xFFFFFFFF).copy(alpha = 0.08f),
    glassTint = Color(0xFF121212).copy(alpha = 0.40f),
    glassFallback = Color(0xFF1C1C1E).copy(alpha = 0.96f),
    glassFallbackRim = Color(0xFFFFFFFF).copy(alpha = 0.16f),
    glassSurface = Color.White.copy(alpha = 0.10f),
    purple = Color(0xFFBF5AF2),
    gray = Color(0xFF98989D),
)

/**
 * 玻璃的可用渲染档位。Kyant Backdrop 在 API <31 不应用 RenderEffect、<33 不应用 AGSL 透镜，
 * 所以 C 档必须由我们自己换成不透明磨砂底；不能继续用 40% 容器色冒充玻璃。
 */
internal enum class AppleMaterialTier {
    /** API 33+：backdrop 模糊/透镜/高光均可用的 A 档。 */
    Full,
    /** API 31–32：有 RenderEffect 模糊，但没有 AGSL 透镜/色散的 B 档。 */
    BlurOnly,
    /** API 26–30、省电或低内存：不录背景、不折射的 C 档。 */
    Opaque,
}

internal fun appleMaterialTier(
    sdkInt: Int,
    powerSave: Boolean,
    lowRam: Boolean,
): AppleMaterialTier = when {
    sdkInt < 31 || powerSave || lowRam -> AppleMaterialTier.Opaque
    sdkInt < 33 -> AppleMaterialTier.BlurOnly
    else -> AppleMaterialTier.Full
}

internal val LocalAppleColors = staticCompositionLocalOf { appleColors(dark = false) }

internal val LocalAppleMaterialTier = staticCompositionLocalOf { AppleMaterialTier.Full }

/**
 * 页面内容捕获（MainActivity 的唯一一份 layerBackdrop）。
 * 底栏与顶层玻璃顶栏共用它；C 档或未启用捕获时为 null。
 */
internal val LocalAppleBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/** 当前窗口的材质档位；省电开关变化会触发重算。 */
@Composable
internal fun rememberAppleMaterialTier(): AppleMaterialTier {
    val context = LocalContext.current.applicationContext
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }
    val activityManager = remember(context) {
        context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    }
    var powerSave by remember(powerManager) { mutableStateOf(powerManager.isPowerSaveMode) }
    DisposableEffect(context, powerManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                powerSave = powerManager.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return remember(powerSave, activityManager) {
        appleMaterialTier(
            sdkInt = Build.VERSION.SDK_INT,
            powerSave = powerSave,
            lowRam = activityManager.isLowRamDevice,
        )
    }
}
