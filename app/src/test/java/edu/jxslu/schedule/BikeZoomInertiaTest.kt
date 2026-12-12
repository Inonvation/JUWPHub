package edu.jxslu.schedule

import edu.jxslu.schedule.ui.ebike.zoomInertiaDelta
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 惯性缩放的速度折算（2026-12-12）。
 *
 * 两条底图路径共用这份口径：跨度翻倍 = 1 级，等效时长 180ms，单次封顶 1.8 级。
 * 用户调参记录（太弱 / 太强 / 中间档）见 `BikeZoomInertia` 的常量注释。
 */
class BikeZoomInertiaTest {

    @Test
    fun `跨度翻倍按一级算`() {
        // ln(2) × 1/ln2 × (180 / 100) = 1.8，正好落在上限
        assertEquals(1.8f, zoomInertiaDelta(100f, 200f, 100L), 0.001f)
    }

    @Test
    fun `反向捏合得到负增量`() {
        assertEquals(-1.8f, zoomInertiaDelta(200f, 100f, 100L), 0.001f)
    }

    @Test
    fun `慢速捏合只给很小的惯性`() {
        // 同样翻倍但用了 1 秒：只有 0.18 级
        assertEquals(0.18f, zoomInertiaDelta(100f, 200f, 1_000L), 0.005f)
    }

    @Test
    fun `跨度没变就没有惯性`() {
        assertEquals(0f, zoomInertiaDelta(150f, 150f, 100L), 0.0001f)
    }

    @Test
    fun `时长下限防止除零`() {
        // 时长为 0 时按 1ms 算，不能抛异常，也不能给出无穷大
        val delta = zoomInertiaDelta(100f, 200f, 0L)
        assertEquals(1.8f, delta, 0.001f)
    }

    @Test
    fun `跨度非法时不给惯性`() {
        assertEquals(0f, zoomInertiaDelta(0f, 200f, 100L), 0.0001f)
        assertEquals(0f, zoomInertiaDelta(100f, 0f, 100L), 0.0001f)
    }
}
