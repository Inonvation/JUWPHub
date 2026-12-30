package edu.jxslu.schedule.ui.me

import edu.jxslu.schedule.domain.SidebarApp
import edu.jxslu.schedule.domain.SidebarLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧栏设置页的列表项顺序与开关后的视口锚定：
 * - 可见区 / 隐藏区共用 app.id 作 key，同一张卡跨区移动才能播位移动画；
 * - 被开关的卡片是视口首项时，视口不跟着它跨区（用户报的「卡片直接跳到隐藏的功能区域」）。
 */
class SidebarSettingsOrderTest {

    @Test
    fun `默认布局的条目顺序与 LazyColumn 一致`() {
        val keys = sidebarSettingsKeys(SidebarLayout.Default)
        assertEquals(
            listOf(
                KEY_HEADER_VISIBLE,
                SidebarApp.KQCX.id,
                SidebarApp.PANG_GUAI.id,
                SidebarApp.QZXY.id,
                SidebarApp.UJING.id,
                SidebarApp.WENQU.id,
                KEY_OTHER,
                KEY_SHORTCUTS,
                KEY_SHORTCUTS_RESET,
            ),
            keys,
        )
        assertEquals(7, sidebarSettingsShortcutsIndex(SidebarLayout.Default))
    }

    @Test
    fun `隐藏区用同一个 key 且空态文案占一项`() {
        val allHidden = SidebarLayout.Default
            .hiding(SidebarApp.KQCX)
            .hiding(SidebarApp.PANG_GUAI)
            .hiding(SidebarApp.QZXY)
            .hiding(SidebarApp.UJING)
            .hiding(SidebarApp.WENQU)
        val keys = sidebarSettingsKeys(allHidden)
        assertEquals(KEY_HEADER_VISIBLE, keys.first())
        assertTrue(KEY_EMPTY_VISIBLE in keys)
        assertTrue(KEY_HEADER_HIDDEN in keys)
        // 隐藏区卡片与可见区同一个 key（不是 hidden:xxx）
        assertTrue(SidebarApp.QZXY.id in keys)
        assertTrue("hidden:${SidebarApp.QZXY.id}" !in keys)
    }

    @Test
    fun `所有布局下 key 不重复`() {
        val layouts = buildList {
            var current = SidebarLayout.Default
            add(current)
            for (app in SidebarApp.entries) {
                current = current.hiding(app)
                add(current)
            }
            for (app in SidebarApp.entries) {
                current = current.showing(app)
                add(current)
            }
        }
        for (layout in layouts) {
            val keys = sidebarSettingsKeys(layout)
            assertEquals(keys.size, keys.distinct().size)
        }
    }

    @Test
    fun `锚点不是被移动的卡片时跟着锚点走`() {
        val before = SidebarLayout.Default
        val after = before.hiding(SidebarApp.QZXY)
        // 视口首项是「显示在侧栏」标题：开关后仍在第 0 项
        assertEquals(0, pinnedSidebarIndex(before, after, SidebarApp.QZXY, anchorIndex = 0))
        // 视口首项是隐藏区下方的「其他」：开关后下标变了，但仍要停在它上面
        val otherBefore = sidebarSettingsKeys(before).indexOf(KEY_OTHER)
        val otherAfter = sidebarSettingsKeys(after).indexOf(KEY_OTHER)
        assertEquals(otherAfter, pinnedSidebarIndex(before, after, SidebarApp.QZXY, anchorIndex = otherBefore))
    }

    @Test
    fun `锚点就是被关闭的卡片时由下一张可见卡片顶上`() {
        val before = SidebarLayout.Default
        val after = before.hiding(SidebarApp.QZXY)
        val anchorIndex = sidebarSettingsKeys(before).indexOf(SidebarApp.QZXY.id)
        val pinned = pinnedSidebarIndex(before, after, SidebarApp.QZXY, anchorIndex)
        // 不是 QZXY 在隐藏区的新位置（那样视口会跳到隐藏区）
        assertEquals(after.visible.indexOf(SidebarApp.UJING) + 1, pinned)
        assertEquals(SidebarApp.UJING.id, sidebarSettingsKeys(after)[pinned])
    }

    @Test
    fun `锚点就是被重新开启的卡片时由后面的项顶上`() {
        val before = SidebarLayout.Default.hiding(SidebarApp.QZXY)
        val after = before.showing(SidebarApp.QZXY)
        val anchorIndex = sidebarSettingsKeys(before).indexOf(SidebarApp.QZXY.id)
        val pinned = pinnedSidebarIndex(before, after, SidebarApp.QZXY, anchorIndex)
        // 原来紧跟它的「其他」顶上来，而不是跟着卡片跑到可见区末尾
        assertEquals(KEY_OTHER, sidebarSettingsKeys(after)[pinned])
    }

    @Test
    fun `隐藏区标题随最后一张卡消失时锚点顺延到下一项`() {
        val before = SidebarLayout.Default.hiding(SidebarApp.QZXY)
        val after = before.showing(SidebarApp.QZXY)
        val anchorIndex = sidebarSettingsKeys(before).indexOf(KEY_HEADER_HIDDEN)
        val pinned = pinnedSidebarIndex(before, after, SidebarApp.QZXY, anchorIndex)
        assertTrue(pinned in sidebarSettingsKeys(after).indices)
        assertEquals(SidebarApp.QZXY.id, sidebarSettingsKeys(after)[pinned])
    }
}
