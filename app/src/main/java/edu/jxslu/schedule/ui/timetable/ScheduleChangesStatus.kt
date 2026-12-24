package edu.jxslu.schedule.ui.timetable

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 变动检测页空态的三档口径（2026-12-24）：
 * - [Off]：开关关闭；
 * - [NeverChecked]：开着但还没成功核对过（`scheduleCheckMillis` 为 0）；
 * - [Clean]：开着且至少成功核对过一次、当前没有待处置差异。
 *
 * 纯函数，`ScheduleChangesStatusTest` 钉住优先级：关闭优先于「没查过」。
 */
internal enum class ChangesStatus { Off, NeverChecked, Clean }

internal fun scheduleChangesStatus(alertOn: Boolean, lastCheckMillis: Long): ChangesStatus = when {
    !alertOn -> ChangesStatus.Off
    lastCheckMillis <= 0L -> ChangesStatus.NeverChecked
    else -> ChangesStatus.Clean
}

private val LAST_CHECK_TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/**
 * 「上次核对」脚注：0 = 从没成功核对过，返回 null（由空态标题自己说明）。
 * 今天 / 昨天给相对日，更早给日期，跨年带年份；时区显式传入以便单测固定。
 */
internal fun scheduleLastCheckLabel(
    millis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String? {
    if (millis <= 0L) return null
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val date = at.toLocalDate()
    val time = LAST_CHECK_TIME.format(at)
    return when {
        date == today -> "上次核对：今天 $time"
        date == today.minusDays(1) -> "上次核对：昨天 $time"
        date.year == today.year -> "上次核对：${date.monthValue}月${date.dayOfMonth}日 $time"
        else -> "上次核对：${date.year}年${date.monthValue}月${date.dayOfMonth}日 $time"
    }
}
