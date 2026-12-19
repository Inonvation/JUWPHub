package edu.jxslu.schedule.ui.theme.apple

import kotlin.math.roundToInt

/**
 * 苹果风底栏几何：对齐手机上「酷安」的 iOS 风底栏（其底层为 Kyant0 的 AndroidLiquidGlass /
 * backdrop，源码已按 Apache-2.0 移植到 `com.kyant.backdrop`）。
 *
 * 实测（酷安 16.6.5，411dp 宽屏）：玻璃胶囊 56dp 高、左右各让 21dp、几乎铺满屏宽；
 * 内层标签行缩进 4dp，内容高 48dp；选中玻璃静置 48dp 高、宽 = 一格；按下放大到
 * 78/56 ≈ 1.393 倍（≈ 66.9dp 高，上下各探出胶囊约 5.4dp）。
 */
internal const val AppleDockBarHeightDp = 56f
internal const val AppleDockBarPaddingDp = 4f
internal const val AppleDockContentHeightDp = AppleDockBarHeightDp - AppleDockBarPaddingDp * 2f
internal const val AppleDockBottomMarginDp = 8f
/**
 * 左右外边距：酷安实测 21dp 的三格宽胶囊偏长，按用户 2026-12-18 两次反馈依次收到 36dp、42dp，
 * 2026-12-19 按「长度减小一点」收到 48dp，再按「再稍微减小一点」收到 54dp（411dp 手机实际宽 303.4dp）。
 */
internal const val AppleDockOuterHorizontalPaddingDp = 54f
/** 底栏最大宽：411dp 手机上按 54dp 外边距得 303.4dp（略小于此值）；大屏 / 横屏封顶 310dp。 */
internal const val AppleDockMaxWidthDp = 310f
internal const val AppleDockTabInsetDp = 8f

internal const val AppleDockIconSizeDp = 28f
internal const val AppleDockLabelSizeSp = 10f
internal const val AppleDockLabelLineHeightSp = 12f
internal const val AppleDockLabelGapDp = 2f

/** 按下时选中玻璃的放大倍数，与 backdrop 示例 `pressedScale = 78f / 56f` 一致。 */
internal const val AppleDockPressedScale = 78f / 56f
/**
 * 按下时选中玻璃的纵向放大倍数。三格底栏每格比酷安的五格宽，若 X/Y 同倍放大，
 * 气泡会变成又宽又扁的胶囊；按用户 2026-12-18「水滴悬浮放大时高度适当调高、对照酷安」
 * 的要求，纵向曾放到 1.56（48dp → 74.9dp）；2026-12-19 用户反馈「悬浮拖动时放大的高度
 * 适当降低一点」，收到 1.46（48dp → 70.08dp，仍高于同倍 1.393 的 66.86dp），
 * 宽度仍用 [AppleDockPressedScale]。
 */
internal const val AppleDockPressedHeightScale = 1.46f
/** 按下时标签行内容（录制给透镜采样的那层）的放大倍数。 */
internal const val AppleDockPressedContentScale = 1.2f
/** 拖动时整条底栏随位移方向轻移的最大距离。 */
internal const val AppleDockPanelShiftDp = 4f
/** 按下时玻璃胶囊整体放大量（宽、高同比）。 */
internal const val AppleDockPressedBarGrowDp = 16f

/** 底栏玻璃常驻模糊半径；选中透镜的折射高度 / 弯折量（酷安实测口径，见组件）。 */
internal const val AppleDockBlurDp = 8f
internal const val AppleDockBarLensDp = 24f
internal const val AppleDockLensRefractHeightDp = 10f
internal const val AppleDockLensRefractAmountDp = 14f
internal const val AppleDockLensInnerShadowDp = 8f

/**
 * 一格宽：外层横向内缩 [insetPx]（= [AppleDockTabInsetDp] 的像素值）后均分。
 * 与 backdrop 示例 `tabWidth = (maxWidth - 8dp) / tabsCount` 同式。
 */
internal fun appleDockTabWidth(barWidthPx: Float, tabCount: Int, insetPx: Float): Float {
    val count = tabCount.coerceAtLeast(1)
    return ((barWidthPx - insetPx) / count).coerceAtLeast(1f)
}

/**
 * 触点横坐标 → 连续选中位置（0 = 首格中心，count-1 = 末格中心）。
 * 手指压在格心时正好是整数；两格中点时是 x.5，四舍五入落到右边一格。越界夹到首尾。
 */
internal fun appleDockPositionAtX(
    x: Float,
    paddingPx: Float,
    tabWidthPx: Float,
    tabCount: Int,
): Float {
    if (tabCount <= 1 || tabWidthPx <= 0f) return 0f
    return ((x - paddingPx) / tabWidthPx - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())
}

/** 松手时应落到的格子下标：选中位置四舍五入并夹到首尾。 */
internal fun appleDockTargetIndex(value: Float, tabCount: Int): Int =
    if (tabCount <= 0) 0 else value.roundToInt().coerceIn(0, tabCount - 1)

/**
 * 果冻形变：拖动速度（位置动画速度 / 10）拉宽压扁或收窄拉高。
 * 返回乘在按压缩放上的系数：X 与 Y 反向变化，X ∈ [0.833, 1.25]，Y ∈ [0.8, 1.2]。
 */
internal fun appleDockJellyScaleX(velocity: Float): Float {
    val v = velocity / 10f
    return 1f / (1f - (v * 0.75f).coerceIn(-0.2f, 0.2f))
}

internal fun appleDockJellyScaleY(velocity: Float): Float {
    val v = velocity / 10f
    return 1f - (v * 0.25f).coerceIn(-0.2f, 0.2f)
}
