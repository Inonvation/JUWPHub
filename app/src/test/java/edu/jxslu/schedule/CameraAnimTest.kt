package edu.jxslu.schedule

import edu.jxslu.schedule.ui.ebike.cameraAnimDurationMs
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 程序性相机动画的时长分档（2026-12-12）。
 *
 * 用户口径「缩放或移动地图生硬」：点近处的车不该滑满一秒，远处也不该赶。
 * 这里钉住三档的边界与缩放兜底，以后调参时别把某一档漏掉。
 */
class CameraAnimTest {

    @Test
    fun `近距离移动用最短档`() {
        assertEquals(260L, cameraAnimDurationMs(40.0, 0f))
        assertEquals(260L, cameraAnimDurationMs(150.0, 0f))
    }

    @Test
    fun `中距离一档`() {
        assertEquals(420L, cameraAnimDurationMs(150.1, 0f))
        assertEquals(420L, cameraAnimDurationMs(600.0, 0f))
    }

    @Test
    fun `远距离一档`() {
        assertEquals(600L, cameraAnimDurationMs(600.1, 0f))
        assertEquals(600L, cameraAnimDurationMs(5_000.0, 0f))
    }

    @Test
    fun `缩放变化给时长兜底`() {
        // 40 米 + 3 级缩放：距离档 260、缩放档 420，取长的
        assertEquals(420L, cameraAnimDurationMs(40.0, 3f))
        // 缩放再大也封顶在远距档
        assertEquals(600L, cameraAnimDurationMs(40.0, 10f))
        // 缩小（负增量）不该把距离档拉短
        assertEquals(260L, cameraAnimDurationMs(40.0, -3f))
        assertEquals(600L, cameraAnimDurationMs(5_000.0, -3f))
    }
}
