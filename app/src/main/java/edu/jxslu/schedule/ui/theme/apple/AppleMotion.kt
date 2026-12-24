package edu.jxslu.schedule.ui.theme.apple

import kotlin.math.roundToInt

/**
 * 苹果风组件动效 token；默认主题仍只用 [edu.jxslu.schedule.ui.theme.Motion]。
 *
 * 参数来源（2026-12-25 调研，详见 `design/ios27-glass-theme-plan.md`）：
 * - 按压 90/160ms、开关弹簧 500/0.85 是 2026-12-18 首版真机调过的值，保留；
 * - 按压缩放与回弹参考 iOS 26 交互式玻璃「点击时缩放并回弹」的官方描述，
 *   以及 Kyant0/compose-hig 的按压弹簧写法；数值是本项目取定值，不是 Apple 公布值；
 * - 开关拖动「过半吸附」与分段「四舍五入吸附」对齐 compose-hig 的 Cupertino 控件。
 */
internal object AppleMotion {
    const val PressInMillis = 90
    const val PressOutMillis = 160

    /** 开关/分段选择：小过冲弹簧（response ≈ 0.28s）。 */
    const val ToggleStiffness = 500f
    const val ToggleDampingRatio = 0.85f

    /** 图标圆钮按压缩放（返回键等）。 */
    const val PressScaleIcon = 0.92f

    /** 胶囊按钮按压缩放（AppleButton / AppButton 等）。 */
    const val PressScaleButton = 0.97f

    /** 按压缩放弹簧：略带回弹，松手即复位（刚度 700、阻尼 0.7 ≈ response 0.24s）。 */
    const val PressSpringStiffness = 700f
    const val PressSpringDampingRatio = 0.7f

    /** 开关拖动：拇指按住时宽 30dp，轨道 60dp 两侧各留 2dp → 可用行程 26dp。 */
    const val SwitchPressedTravelDp = 26f

    /** 开关松手吸附阈值：行程过半即落到对侧。 */
    const val SwitchSnapFraction = 0.5f

    /** 开关拖动高速甩动判定（dp/s）：超过它按方向落位，不看当前位置。 */
    const val SwitchFlingVelocityDpPerSecond = 400f
}

/** 开关拖动：由起始比例 + 位移折算 0..1 行程比例，夹紧边界。 */
internal fun appleSwitchDragFraction(start: Float, dragPx: Float, travelPx: Float): Float =
    if (travelPx <= 0f) start else (start + dragPx / travelPx).coerceIn(0f, 1f)

/** 分段控件松手后的目标段：四舍五入并夹到 0..count-1。 */
internal fun appleSegmentedSnapTarget(fraction: Float, count: Int): Int =
    fraction.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))

/**
 * 苹果风顶栏几何（单位 dp）。
 *
 * 依据：iOS 26/27 的返回钮是 Ø44pt 圆钮、距屏幕左缘 16pt（第三方对真机的界面实测，
 * Apple 官方只规定 ≥44pt 命中区）。本项目顶栏高 44dp 不变，圆底取 40dp，
 * 让圆底左缘落在 16dp——与页面内容左边距、今日页菜单圆钮一致。
 */
internal object AppleChromeMetrics {
    const val TopBarHeightDp = 44f
    const val BackTouchSizeDp = 44f
    const val BackVisualSizeDp = 40f
    const val BackVisualInsetDp = 16f

    /** 返回键外框 start padding = 16 - (44 - 40) / 2 = 14dp，圆底左缘正好 16dp。 */
    const val BackStartPaddingDp = BackVisualInsetDp - (BackTouchSizeDp - BackVisualSizeDp) / 2f

    /** 右侧动作 end padding：48dp 动作按钮中心距右缘 36dp，与返回钮中心对齐。 */
    const val ActionsEndPaddingDp = 12f

    /** 滚动后底边细线的淡入/淡出时长。 */
    const val DividerFadeMillis = 160
}
