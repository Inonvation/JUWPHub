package edu.jxslu.schedule.ui.timetable

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 变动检测页空态三态与「上次核对」脚注（2026-12-24）。
 */
class ScheduleChangesStatusTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `关闭优先于没查过和已查过`() {
        assertEquals(ChangesStatus.Off, scheduleChangesStatus(alertOn = false, lastCheckMillis = 0L))
        assertEquals(
            ChangesStatus.Off,
            scheduleChangesStatus(alertOn = false, lastCheckMillis = at(2026, 12, 24, 23, 0)),
        )
    }

    @Test
    fun `开着但没成功核对过是未核对`() {
        assertEquals(ChangesStatus.NeverChecked, scheduleChangesStatus(alertOn = true, lastCheckMillis = 0L))
        // 负数视为脏值，同没查过
        assertEquals(ChangesStatus.NeverChecked, scheduleChangesStatus(alertOn = true, lastCheckMillis = -1L))
    }

    @Test
    fun `开着且核对过是无待处理`() {
        assertEquals(
            ChangesStatus.Clean,
            scheduleChangesStatus(alertOn = true, lastCheckMillis = at(2026, 12, 24, 23, 0)),
        )
    }

    @Test
    fun `没有核对记录不显示脚注`() {
        assertNull(scheduleLastCheckLabel(0L, nowMillis = at(2026, 12, 24, 23, 30), zone = zone))
        assertNull(scheduleLastCheckLabel(-5L, nowMillis = at(2026, 12, 24, 23, 30), zone = zone))
    }

    @Test
    fun `今天昨天更早与跨年`() {
        val now = at(2026, 12, 24, 23, 30)
        assertEquals("上次核对：今天 08:05", scheduleLastCheckLabel(at(2026, 12, 24, 8, 5), now, zone))
        assertEquals("上次核对：昨天 23:27", scheduleLastCheckLabel(at(2026, 12, 23, 23, 27), now, zone))
        assertEquals("上次核对：12月20日 09:00", scheduleLastCheckLabel(at(2026, 12, 20, 9, 0), now, zone))
        assertEquals("上次核对：2025年12月31日 23:59", scheduleLastCheckLabel(at(2025, 12, 31, 23, 59), now, zone))
    }

    @Test
    fun `跨月的昨天也认得出`() {
        val now = at(2027, 1, 1, 0, 10)
        assertEquals("上次核对：昨天 23:50", scheduleLastCheckLabel(at(2026, 12, 31, 23, 50), now, zone))
    }
}
