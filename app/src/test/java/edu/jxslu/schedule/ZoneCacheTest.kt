package edu.jxslu.schedule

import edu.jxslu.schedule.domain.KvcxParkSpot
import edu.jxslu.schedule.domain.KvcxZones
import edu.jxslu.schedule.domain.ZoneCache
import edu.jxslu.schedule.domain.ZoneCacheEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 停车点 / 禁停区图层的缓存策略（DESIGN §3.9，2026-09-28；**2026-12-12 改成按校区的整库**）。
 *
 * 口径变了：旧版按"查询中心 + 50 米覆盖半径"存最近 15 个点（挪 100 米就换 5 个，等于白存）；
 * 现在一条 = **一个校区的整库**（接口 `rows=100` 一次拿全，本校实测 53 个点），命中只看校区名，
 * 与查询中心无关。这些用例钉住"按校区取、按校区替换、只留最近几个校区"。
 */
class ZoneCacheTest {

    /** 用还车点的 lat 当这条缓存的"身份标记"，方便断言拿到的是哪一条。 */
    private fun entry(campus: String, at: Long, tag: Double) = ZoneCacheEntry(
        campusName = campus,
        lat = 28.688,
        lng = 116.028,
        fetchedAt = at,
        zones = KvcxZones(
            parkSpots = listOf(KvcxParkSpot(lat = tag, lng = 116.028, outline = emptyList())),
            nogoZones = emptyList(),
        ),
    )

    private fun tagOf(entry: ZoneCacheEntry?): Double =
        entry?.zones?.parkSpots?.first()?.lat ?: -1.0

    @Test
    fun `按校区命中，与查询中心无关`() {
        val ours = entry("南昌工程学院", at = 1_000L, tag = 1.0)
        val other = entry("江西师大", at = 2_000L, tag = 2.0)

        // 整库覆盖整个校区：中心在哪都命中本校那条
        assertEquals(1.0, tagOf(ZoneCache.bestForCampus(listOf(ours, other), "南昌工程学院")), 0.0001)
        assertEquals(2.0, tagOf(ZoneCache.bestForCampus(listOf(ours, other), "江西师大")), 0.0001)
        // 没有这个校区的库 / 校区名为空 → 不命中（没键就没有缓存）
        assertNull(ZoneCache.bestForCampus(listOf(ours), "南昌航空大学"))
        assertNull(ZoneCache.bestForCampus(listOf(ours), ""))
        assertNull(ZoneCache.bestForCampus(emptyList(), "南昌工程学院"))
    }

    @Test
    fun `同校区有多条时取最新的一条`() {
        val older = entry("南昌工程学院", at = 1_000L, tag = 1.0)
        val newer = entry("南昌工程学院", at = 3_000L, tag = 3.0)
        assertEquals(
            3.0,
            tagOf(ZoneCache.bestForCampus(listOf(older, newer), "南昌工程学院")),
            0.0001,
        )
    }

    @Test
    fun `新鲜期按 TTL 判定边界`() {
        val e = entry("南昌工程学院", at = 1_000_000L, tag = 1.0)
        assertTrue(ZoneCache.isFresh(e, 1_000_000L))
        assertTrue(ZoneCache.isFresh(e, 1_000_000L + ZoneCache.TTL_MS - 1))
        // 恰好到点就不算新鲜：过期即重拉（仍会先摆旧库，见 fetchZones）
        assertFalse(ZoneCache.isFresh(e, 1_000_000L + ZoneCache.TTL_MS))
    }

    @Test
    fun `超过 30 分钟就后台核对一次，但仍先画旧库`() {
        val e = entry("南昌工程学院", at = 1_000_000L, tag = 1.0)
        assertFalse(ZoneCache.needsRefresh(e, 1_000_000L + ZoneCache.REFRESH_AFTER_MS - 1))
        assertTrue(ZoneCache.needsRefresh(e, 1_000_000L + ZoneCache.REFRESH_AFTER_MS))
        // 核对窗口远短于 TTL：这段时间里旧库照样算"新鲜"，能立刻画出来（先旧后新）
        assertTrue(ZoneCache.isFresh(e, 1_000_000L + ZoneCache.REFRESH_AFTER_MS))
    }

    @Test
    fun `写入替换同校区的旧库而不是越攒越多`() {
        val old = entry("南昌工程学院", at = 1_000L, tag = 1.0)
        val newer = entry("南昌工程学院", at = 2_000L, tag = 2.0)

        val result = ZoneCache.put(listOf(old), newer)

        assertEquals(1, result.size)
        assertEquals(2_000L, result[0].fetchedAt)
    }

    @Test
    fun `不同校区各留一条`() {
        val ours = entry("南昌工程学院", at = 1_000L, tag = 1.0)
        val other = entry("江西师大", at = 2_000L, tag = 2.0)

        assertEquals(2, ZoneCache.put(listOf(ours), other).size)
    }

    @Test
    fun `写入超过上限只留最新的若干条`() {
        var entries = emptyList<ZoneCacheEntry>()
        repeat(ZoneCache.MAX_SITES + 3) { index ->
            entries = ZoneCache.put(
                entries,
                entry(campus = "校区$index", at = 1_000L + index, tag = index.toDouble()),
            )
        }

        assertEquals(ZoneCache.MAX_SITES, entries.size)
        // 最旧的三条已被丢掉；最新的那条还在
        assertTrue(entries.none { it.fetchedAt <= 1_000L + 2 })
        assertTrue(entries.any { it.fetchedAt == 1_000L + ZoneCache.MAX_SITES + 2 })
    }
}
