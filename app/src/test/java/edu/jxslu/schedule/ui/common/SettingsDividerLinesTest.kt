package edu.jxslu.schedule.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置分区行间分割线的纯逻辑契约（2026-12-19 真机反馈）：
 * 只有相邻两个「设置行」之间才画线，说明 / 注释 / 占位等未标记内容永远不获得分割线。
 */
class SettingsDividerLinesTest {

    @Test
    fun `相邻设置行之间逐条画线并沿用上行缩进`() {
        val lines = settingsDividerLines(
            rowHeights = listOf(100, 100, 100),
            rowInsets = listOf(42, 42, 42),
            gapPx = 0,
        )

        assertEquals(
            listOf(
                SettingsDividerLine(y = 100, leadingInsetDp = 42),
                SettingsDividerLine(y = 200, leadingInsetDp = 42),
            ),
            lines,
        )
    }

    @Test
    fun `说明注释和占位不会得到分割线`() {
        val lines = settingsDividerLines(
            rowHeights = listOf(100, 40, 100, 20, 100),
            rowInsets = listOf(42, null, 0, null, 0),
            gapPx = 0,
        )

        assertTrue(lines.isEmpty())
    }

    @Test
    fun `行距存在时线落在两行正中`() {
        val lines = settingsDividerLines(
            rowHeights = listOf(80, 120),
            rowInsets = listOf(42, 0),
            gapPx = 16,
        )

        assertEquals(listOf(SettingsDividerLine(y = 88, leadingInsetDp = 42)), lines)
    }

    @Test
    fun `夹着说明的两组设置行只在组内各自画线`() {
        val lines = settingsDividerLines(
            rowHeights = listOf(100, 100, 40, 100, 100),
            rowInsets = listOf(42, 42, null, 0, 0),
            gapPx = 8,
        )

        assertEquals(
            listOf(
                SettingsDividerLine(y = 104, leadingInsetDp = 42),
                SettingsDividerLine(y = 368, leadingInsetDp = 0),
            ),
            lines,
        )
    }
}
