package edu.jxslu.schedule.ui.theme.apple

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 苹果风交互动效与顶栏几何的纯逻辑契约（2026-12-25）。
 * 只钉住可计算的取值：Glasmio 顶栏 54dp / 返回钮 Ø44 与左缘 16dp、右侧动作中心对齐、
 * 按压缩放方向、开关/分段拖动折算与吸附边界；实际观感仍由真机点验。
 */
class AppleMotionTest {

    @Test
    fun `返回钮圆底左缘落在 16dp 且触控不小于 44dp`() {
        assertEquals(44f, AppleChromeMetrics.BackTouchSizeDp, 0f)
        assertEquals(44f, AppleChromeMetrics.BackVisualSizeDp, 0f)
        assertEquals(54f, AppleChromeMetrics.TopBarHeightDp, 0f)
        val visualLeft = AppleChromeMetrics.BackStartPaddingDp +
            (AppleChromeMetrics.BackTouchSizeDp - AppleChromeMetrics.BackVisualSizeDp) / 2f
        assertEquals(16f, visualLeft, 0.001f)
        assertEquals(AppleChromeMetrics.BackVisualInsetDp, visualLeft, 0.001f)
        // 返回钮中心（16 + 22 = 38dp）与右侧 48dp 动作按钮中心（end 14 + 24 = 38dp）对齐。
        val backCenter = visualLeft + AppleChromeMetrics.BackVisualSizeDp / 2f
        assertEquals(backCenter, AppleChromeMetrics.ActionsEndPaddingDp + 24f, 0.001f)
    }

    @Test
    fun `按压缩放是轻微收缩且按下比抬起快`() {
        assertTrue(AppleMotion.PressScaleIcon in 0.9f..0.999f)
        assertTrue(AppleMotion.PressScaleButton in 0.9f..0.999f)
        assertTrue(AppleMotion.PressScaleIcon < AppleMotion.PressScaleButton)
        assertTrue(AppleMotion.PressInMillis < AppleMotion.PressOutMillis)
        assertTrue(AppleMotion.PressSpringDampingRatio in 0.1f..1f)
        assertTrue(AppleMotion.PressSpringStiffness > 0f)
    }

    @Test
    fun `开关拖动位移按行程折算并夹在 0 到 1`() {
        assertEquals(0.5f, appleSwitchDragFraction(0f, 13f, 26f), 0.0001f)
        assertEquals(1f, appleSwitchDragFraction(0.8f, 100f, 26f), 0.0001f)
        assertEquals(0f, appleSwitchDragFraction(0.2f, -100f, 26f), 0.0001f)
        // 行程为 0（布局异常）时保持起点，不做除零。
        assertEquals(0.3f, appleSwitchDragFraction(0.3f, 10f, 0f), 0.0001f)
        assertEquals(0.5f, AppleMotion.SwitchSnapFraction, 0f)
        assertEquals(26f, AppleMotion.SwitchPressedTravelDp, 0f)
    }

    @Test
    fun `分段控件松手四舍五入吸附并夹在首尾段`() {
        assertEquals(0, appleSegmentedSnapTarget(0.49f, 3))
        assertEquals(1, appleSegmentedSnapTarget(0.5f, 3))
        assertEquals(2, appleSegmentedSnapTarget(1.6f, 3))
        assertEquals(0, appleSegmentedSnapTarget(-0.4f, 3))
        assertEquals(2, appleSegmentedSnapTarget(5f, 3))
        assertEquals(0, appleSegmentedSnapTarget(0.8f, 1))
    }
}
