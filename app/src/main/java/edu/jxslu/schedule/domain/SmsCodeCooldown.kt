package edu.jxslu.schedule.domain

/**
 * 短信验证码重发冷却（60 秒）的唯一算术入口。
 *
 * 收口前胖乖开水页与趣智校园页各写一份：`elapsed < 60_000` 挡重复点，
 * `(60 - elapsed / 1000)` 拼提示，且只在**点按那一刻**判一次——按钮上看不到还剩几秒，
 * 用户只能靠一次提示知道自己在冷却里。窗口与取整口径收进这里，两个页面共用。
 *
 * 向上取整的理由与开锁冷却同口径（`KvcxRideController.unlockCooldownSecondsLeft`）：
 * 还剩 0.2 秒时显示 1 秒，数字宁可多显示一下，不提前跳 0 让用户以为能点了。
 */
object SmsCodeCooldown {

    /** 重发窗口：60 秒。 */
    const val COOLDOWN_MS: Long = 60_000L

    /**
     * 距下次可发送还剩几整秒。`0` = 可以发（从没发过 / 窗口已过）。
     *
     * 按**绝对时刻**算，不靠递减计数器：页面退后台、组合重建、切页面回来，
     * 只要 [sentAtMillis] 没变，第一拍就是真值。
     *
     * 结果上限钉在 [cooldownMillis]：系统时间往回拨（自动校时、用户改时间）时
     * `sentAtMillis - nowMillis` 会变大，不夹住就会变成「按钮灰着好几分钟」。
     */
    fun remainingSeconds(
        sentAtMillis: Long,
        nowMillis: Long,
        cooldownMillis: Long = COOLDOWN_MS,
    ): Int {
        if (sentAtMillis <= 0L) return 0
        val left = sentAtMillis + cooldownMillis - nowMillis
        if (left <= 0L) return 0
        return (((left.coerceAtMost(cooldownMillis)) + 999L) / 1000L).toInt()
    }
}
