package edu.jxslu.schedule.ui.theme.apple

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 苹果风底栏几何：对齐手机上的酷安 16.6.5（411dp 宽、2.625 px/dp），外边距按用户反馈收紧。
 * 玻璃胶囊 56dp 高、左右各 54dp、最大宽 310dp；内层 48dp；选中玻璃静置宽 = 一格、高 48dp；
 * 按下放大 78/56 ≈ 1.393 倍（≈ 66.9dp 高）；拖动速度做果冻形变。
 */
class AppleDockGeometryTest {

    @Test
    fun `底栏是 56dp 玻璃胶囊 内容高 48dp`() {
        assertEquals(56f, AppleDockBarHeightDp, 0.0001f)
        assertEquals(4f, AppleDockBarPaddingDp, 0.0001f)
        assertEquals(48f, AppleDockContentHeightDp, 0.0001f)
        assertEquals(8f, AppleDockBottomMarginDp, 0.0001f)
        assertEquals(54f, AppleDockOuterHorizontalPaddingDp, 0.0001f)
        assertEquals(310f, AppleDockMaxWidthDp, 0.0001f)
        assertEquals(8f, AppleDockTabInsetDp, 0.0001f)
        assertEquals(28f, AppleDockIconSizeDp, 0.0001f)
        assertEquals(10f, AppleDockLabelSizeSp, 0.0001f)
        assertEquals(12f, AppleDockLabelLineHeightSp, 0.0001f)
        assertEquals(2f, AppleDockLabelGapDp, 0.0001f)
    }

    @Test
    fun `按下放大系数与内容放大对齐酷安`() {
        assertEquals(78f / 56f, AppleDockPressedScale, 0.0001f)
        // 宽度仍按 78/56 ≈ 1.393 放大；高度单独按 1.46 放大：静置 48dp → 按下 70.08dp，
        // 比 56dp 胶囊上下各探出约 7.04dp；仍高于同倍 1.393 的 66.86dp，但比 1.56 的 74.88dp 低。
        assertEquals(1.46f, AppleDockPressedHeightScale, 0.0001f)
        val pressedHeight = AppleDockContentHeightDp * AppleDockPressedHeightScale
        assertEquals(70.08f, pressedHeight, 0.001f)
        assertEquals((pressedHeight - AppleDockBarHeightDp) / 2f, 7.04f, 0.001f)
        assertTrue(pressedHeight > AppleDockBarHeightDp)
        assertTrue(pressedHeight > AppleDockContentHeightDp * AppleDockPressedScale)
        assertEquals(1.2f, AppleDockPressedContentScale, 0.0001f)
        assertEquals(4f, AppleDockPanelShiftDp, 0.0001f)
        assertEquals(16f, AppleDockPressedBarGrowDp, 0.0001f)
        assertEquals(8f, AppleDockBlurDp, 0.0001f)
        assertEquals(24f, AppleDockBarLensDp, 0.0001f)
        assertEquals(10f, AppleDockLensRefractHeightDp, 0.0001f)
        assertEquals(14f, AppleDockLensRefractAmountDp, 0.0001f)
        assertEquals(8f, AppleDockLensInnerShadowDp, 0.0001f)
    }

    @Test
    fun `三格底栏按屏宽减两侧 54dp 再均分 选中玻璃宽等于一格`() {
        val density = 2.625f
        val screenPx = 1080f
        val barWidth = screenPx - 2f * AppleDockOuterHorizontalPaddingDp * density
        assertEquals(796.5f, barWidth, 0.01f)
        // 411.43dp 手机屏上宽 303.43dp，在 310dp 上限之内；大屏由 MainActivity 的 widthIn 封顶。
        assertEquals(303.43f, barWidth / density, 0.01f)
        assertTrue(barWidth / density <= AppleDockMaxWidthDp)

        val tabWidth = appleDockTabWidth(barWidth, 3, insetPx = 8f * density)
        assertEquals((barWidth - 8f * density) / 3f, tabWidth, 0.001f)
        assertEquals(258.5f, tabWidth, 0.01f)
        assertEquals(tabWidth, barWidth / 3f - 7f, 0.01f)

        val paddingPx = AppleDockBarPaddingDp * density
        val centers = (0..2).map { paddingPx + tabWidth * (it + 0.5f) }
        assertEquals(listOf(139.75f, 398.25f, 656.75f), centers)
        // 中间一格正对胶囊中心。
        assertEquals(barWidth / 2f, centers[1], 0.001f)

        // 选中玻璃 Box：左侧内缩 padding，宽 = 一格；首末格都完整落在胶囊内。
        val firstLeft = paddingPx
        val firstRight = firstLeft + tabWidth
        val lastLeft = paddingPx + 2f * tabWidth
        val lastRight = lastLeft + tabWidth
        assertTrue(firstLeft >= 0f && lastRight <= barWidth + 0.001f)
        assertEquals((firstLeft + firstRight) / 2f, centers[0], 0.001f)
        assertEquals((lastLeft + lastRight) / 2f, centers[2], 0.001f)
    }

    @Test
    fun `单格和空列表不会除零`() {
        assertTrue(appleDockTabWidth(20f, 0, insetPx = 21f) > 0f)
        assertTrue(appleDockTabWidth(0f, 3, insetPx = 21f) > 0f)
        assertEquals(0, appleDockTargetIndex(1.9f, 0))
        assertEquals(0, appleDockTargetIndex(1.9f, 1))
    }

    @Test
    fun `松手吸附到最近格并夹在首尾`() {
        assertEquals(0, appleDockTargetIndex(0f, 3))
        assertEquals(0, appleDockTargetIndex(0.49f, 3))
        assertEquals(1, appleDockTargetIndex(0.5f, 3))
        assertEquals(1, appleDockTargetIndex(1.49f, 3))
        assertEquals(2, appleDockTargetIndex(1.5f, 3))
        assertEquals(2, appleDockTargetIndex(2f, 3))
        assertEquals(0, appleDockTargetIndex(-0.3f, 3))
        assertEquals(2, appleDockTargetIndex(2.7f, 3))
    }

    @Test
    fun `触点绝对值映射到连续选中位置 格心为整数 中点归右格`() {
        val padding = 10.5f
        val tab = 290f
        // 三个格心 x = padding + tab*(i+0.5)。
        val centers = (0..2).map { padding + tab * (it + 0.5f) }
        centers.forEachIndexed { i, x ->
            assertEquals(i.toFloat(), appleDockPositionAtX(x, padding, tab, 3), 0.001f)
            assertEquals(i, appleDockTargetIndex(appleDockPositionAtX(x, padding, tab, 3), 3))
        }
        // 相邻格心中点 → x.5 → 四舍五入到右格。
        val mid = (centers[0] + centers[1]) / 2f
        assertEquals(0.5f, appleDockPositionAtX(mid, padding, tab, 3), 0.001f)
        assertEquals(1, appleDockTargetIndex(appleDockPositionAtX(mid, padding, tab, 3), 3))
        // 越界夹到首尾。
        assertEquals(0f, appleDockPositionAtX(-500f, padding, tab, 3), 0.001f)
        assertEquals(2f, appleDockPositionAtX(5000f, padding, tab, 3), 0.001f)
        assertEquals(0f, appleDockPositionAtX(100f, padding, tab, 1), 0.001f)
        assertEquals(0f, appleDockPositionAtX(100f, padding, 0f, 3), 0.001f)
    }

    @Test
    fun `速度拉宽压扁或收窄拉高 两轴反向且封顶`() {
        assertEquals(1f, appleDockJellyScaleX(0f), 0.0001f)
        assertEquals(1f, appleDockJellyScaleY(0f), 0.0001f)

        val fast = appleDockJellyScaleX(2f)
        val flat = appleDockJellyScaleY(2f)
        assertTrue(fast > 1f)
        assertTrue(flat < 1f)
        assertEquals(1f / 0.85f, fast, 0.0001f)
        assertEquals(0.95f, flat, 0.0001f)

        val slow = appleDockJellyScaleX(-2f)
        val tall = appleDockJellyScaleY(-2f)
        assertTrue(slow < 1f)
        assertTrue(tall > 1f)
        assertEquals(1f / 1.15f, slow, 0.0001f)
        assertEquals(1.05f, tall, 0.0001f)

        // 封顶：X 1/0.8 = 1.25×，Y 0.8；反向 X 1/1.2 ≈ 0.833×，Y 1.2。超出上限按上限算。
        assertEquals(1.25f, appleDockJellyScaleX(30f), 0.0001f)
        assertEquals(0.8f, appleDockJellyScaleY(30f), 0.0001f)
        assertEquals(1f / 1.2f, appleDockJellyScaleX(-30f), 0.0001f)
        assertEquals(1.2f, appleDockJellyScaleY(-30f), 0.0001f)
        assertEquals(1.25f, appleDockJellyScaleX(500f), 0.0001f)
        assertEquals(0.8f, appleDockJellyScaleY(500f), 0.0001f)
        assertEquals(1f / 1.2f, appleDockJellyScaleX(-500f), 0.0001f)
        assertEquals(1.2f, appleDockJellyScaleY(-500f), 0.0001f)
    }
}
