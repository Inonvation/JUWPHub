package edu.jxslu.schedule.ui.common

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「用户下拉刷新时刻」总线（`ManualRefresh.kt`，2026-12-12 刷新统一 R3）。
 *
 * 消费方（侧栏三卡、壳层余额、问渠工时）全靠这个时刻判断「用户那次下拉比我这轮取数新」，
 * 所以这里钉住**单调性**：`request()` 只能让时刻前进，不能回拨。
 *
 * 为什么不钉「没用过时是 0」：`ManualRefresh` 是进程级单例，没有 reset 接口，而单元测试
 * 共享同一个 JVM——断言初值会被测试执行顺序左右。真要测那条，得给它加 reset（为测试
 * 加生产接口，不值）。单调性才是调用方真正依赖的契约。
 */
class ManualRefreshTest {

    @Test
    fun `request 只让时刻前进，不回拨`() {
        val beforeCall = System.currentTimeMillis()
        ManualRefresh.request()
        val first = ManualRefresh.at.value
        assertTrue("第一次 request 后时刻应不早于调用前，实际 $first < $beforeCall", first >= beforeCall)

        ManualRefresh.request()
        val second = ManualRefresh.at.value
        assertTrue("第二次 request 不应把时刻往回拨：$second < $first", second >= first)
    }
}
