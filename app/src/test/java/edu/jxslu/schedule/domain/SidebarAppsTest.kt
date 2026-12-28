package edu.jxslu.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧栏第三方应用的顺序与显示口径（设置 → 侧栏）：
 * - 默认全开、声明顺序；
 * - 关闭 → 落入隐藏区；重新开启 → 追加到可见区最底部；
 * - 落盘的脏数据（未知 id、重复、缺失）不能让某张卡消失或重复。
 */
class SidebarAppsTest {

    private val all = SidebarApp.entries

    @Test
    fun `缺省全开且按声明顺序`() {
        assertEquals(all, SidebarLayout.Default.visible)
        assertTrue(SidebarLayout.Default.hidden.isEmpty())
    }

    @Test
    fun `关闭后落入隐藏区并从可见区消失`() {
        val next = SidebarLayout.Default.hiding(SidebarApp.QZXY)
        assertEquals(all - SidebarApp.QZXY, next.visible)
        assertEquals(listOf(SidebarApp.QZXY), next.hidden)
    }

    @Test
    fun `重新开启追加到可见区最底部`() {
        val hidden = SidebarLayout.Default.hiding(SidebarApp.KQCX)
        val next = hidden.showing(SidebarApp.KQCX)
        assertEquals(all - SidebarApp.KQCX + SidebarApp.KQCX, next.visible)
        assertTrue(next.hidden.isEmpty())
        // 其余应用的相对顺序不变
        assertEquals(all - SidebarApp.KQCX, next.visible.dropLast(1))
    }

    @Test
    fun `重复关闭或开启不改变布局`() {
        val once = SidebarLayout.Default.hiding(SidebarApp.UJING)
        assertEquals(once, once.hiding(SidebarApp.UJING))
        val shown = once.showing(SidebarApp.UJING)
        assertEquals(shown, shown.showing(SidebarApp.UJING))
    }

    @Test
    fun `拖动排序把条目放到目标下标`() {
        val next = SidebarLayout.Default.moved(from = 0, to = 3)
        assertEquals(
            listOf(SidebarApp.PANG_GUAI, SidebarApp.QZXY, SidebarApp.UJING, SidebarApp.KQCX, SidebarApp.WENQU),
            next.visible,
        )
    }

    @Test
    fun `越界或原地不动的拖动原样返回`() {
        val layout = SidebarLayout.Default
        assertEquals(layout, layout.moved(1, 1))
        assertEquals(layout, layout.moved(-1, 2))
        assertEquals(layout, layout.moved(0, 99))
    }

    @Test
    fun `落盘后往返归一结果一致`() {
        val layout = SidebarLayout.Default
            .moved(4, 0)
            .hiding(SidebarApp.QZXY)
            .hiding(SidebarApp.UJING)
        val restored = SidebarLayout.normalize(layout.orderIds, layout.hiddenIds)
        assertEquals(layout, restored)
    }

    @Test
    fun `未知 id 与重复 id 被丢弃`() {
        val layout = SidebarLayout.normalize(
            orderIds = listOf("kqcx", "unknown", "kqcx", "ujing"),
            hiddenIds = setOf("ghost", "wenqu"),
        )
        assertEquals(listOf(SidebarApp.KQCX, SidebarApp.UJING), layout.visible.take(2))
        assertEquals(listOf(SidebarApp.WENQU), layout.hidden)
        // 没出现在任何一边的应用补到可见区末尾
        assertEquals(listOf(SidebarApp.PANG_GUAI, SidebarApp.QZXY), layout.visible.drop(2))
    }

    @Test
    fun `两边都有时以可见为准`() {
        val layout = SidebarLayout.normalize(
            orderIds = listOf("qzxy"),
            hiddenIds = setOf("qzxy"),
        )
        assertTrue(SidebarApp.QZXY in layout.visible)
        assertTrue(SidebarApp.QZXY !in layout.hidden)
    }

    @Test
    fun `全部隐藏时可见区为空且不漏掉任何一张卡`() {
        var layout = SidebarLayout.Default
        all.forEach { layout = layout.hiding(it) }
        assertTrue(layout.visible.isEmpty())
        assertEquals(all, layout.hidden)

        val restored = SidebarLayout.normalize(orderIds = emptyList(), hiddenIds = layout.hiddenIds)
        assertTrue(restored.visible.isEmpty())
        assertEquals(all, restored.hidden)
    }

    @Test
    fun `每个应用的 id 唯一且非空`() {
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach { assertTrue(it.id.isNotBlank() && it.label.isNotBlank()) }
    }
}
