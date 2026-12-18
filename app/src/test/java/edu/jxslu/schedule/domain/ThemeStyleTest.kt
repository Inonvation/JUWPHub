package edu.jxslu.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题风格的固定口径：id 稳定可往返，未知值一律回落默认主题。
 * 默认值被改掉会让老用户升级后观感突变，这里钉死。
 */
class ThemeStyleTest {

    @Test
    fun `id 往返一致`() {
        ThemeStyle.entries.forEach { style ->
            assertEquals(style, ThemeStyle.fromId(style.id))
        }
    }

    @Test
    fun `未知值与空值回落默认主题`() {
        assertEquals(ThemeStyle.Default, ThemeStyle.fromId(null))
        assertEquals(ThemeStyle.Default, ThemeStyle.fromId(""))
        assertEquals(ThemeStyle.Default, ThemeStyle.fromId("garbage"))
        assertEquals(ThemeStyle.Default, ThemeStyle.fromId("APPLE"))
    }

    @Test
    fun `id 不重复且每个风格有中文名`() {
        val ids = ThemeStyle.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.matches(Regex("[a-z_]+")) })
        assertTrue(ThemeStyle.entries.all { it.label.isNotBlank() })
    }
}
