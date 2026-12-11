package edu.jxslu.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsCodeCooldownTest {

    private val sentAt = 1_000_000L

    @Test
    fun `没发过时没有冷却`() {
        assertEquals(0, SmsCodeCooldown.remainingSeconds(0L, sentAt))
    }

    @Test
    fun `刚发出显示满格 60 秒`() {
        assertEquals(60, SmsCodeCooldown.remainingSeconds(sentAt, sentAt))
        // 0.2 秒后仍显示 60：向上取整，不提前跳 59
        assertEquals(60, SmsCodeCooldown.remainingSeconds(sentAt, sentAt + 200L))
    }

    @Test
    fun `窗口内逐秒递减`() {
        assertEquals(59, SmsCodeCooldown.remainingSeconds(sentAt, sentAt + 1_000L))
        assertEquals(30, SmsCodeCooldown.remainingSeconds(sentAt, sentAt + 30_000L))
        // 最后 0.8 秒仍显示 1，到点才归零
        assertEquals(1, SmsCodeCooldown.remainingSeconds(sentAt, sentAt + 59_200L))
    }

    @Test
    fun `到点与越过窗口都归零`() {
        assertEquals(0, SmsCodeCooldown.remainingSeconds(sentAt, sentAt + 60_000L))
        assertEquals(0, SmsCodeCooldown.remainingSeconds(sentAt, sentAt + 600_000L))
    }

    @Test
    fun `系统时间往回拨也不会超过窗口`() {
        // now 早于发送时刻：left 会大于 60 秒，夹住后仍显示满格
        assertEquals(60, SmsCodeCooldown.remainingSeconds(sentAt, sentAt - 300_000L))
    }
}
