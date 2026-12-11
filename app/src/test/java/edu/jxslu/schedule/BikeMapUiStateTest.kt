package edu.jxslu.schedule

import edu.jxslu.schedule.domain.BikeCluster
import edu.jxslu.schedule.domain.BikeStatus
import edu.jxslu.schedule.domain.NearbyBike
import edu.jxslu.schedule.ui.ebike.BikeEmptyReason
import edu.jxslu.schedule.ui.ebike.BikeMapUiState
import edu.jxslu.schedule.ui.ebike.emptyReasonOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态判据（2026-12-11）。
 *
 * 背景：按车辆模式不建簇（`rebuildClusters` 直接跳过 O(n²)），`clusters` 恒为空。
 * 空态与失败提示如果只看 `clusters`，就会把"这一带有车"判成「附近没有车」——真机报过。
 * 判据收在 [BikeMapUiState.displayEmpty] 一处，这两个用例钉住它。
 */
class BikeMapUiStateTest {

    private fun bike(carNum: String) = NearbyBike(
        carNum = carNum,
        lat = 28.688,
        lng = 116.028,
        batteryPercent = 80.0,
        status = BikeStatus.Available,
        model = "电单车",
        siteName = "教学北大楼左侧",
        campusName = "南昌工程学院",
        distanceMeters = 12,
    )

    private fun cluster(bikes: List<NearbyBike>) = BikeCluster(
        key = "s:教学北大楼左侧",
        siteName = "教学北大楼左侧",
        lat = 28.688,
        lng = 116.028,
        bikes = bikes,
    )

    @Test
    fun `按车辆模式没有簇但有车时不算空`() {
        val state = BikeMapUiState(
            byBike = true,
            bikes = listOf(bike("100000001")),
            clusters = emptyList(),
        )
        assertFalse(state.displayEmpty)
    }

    @Test
    fun `按车辆模式真的没车才算空`() {
        val state = BikeMapUiState(byBike = true, bikes = emptyList(), clusters = emptyList())
        assertTrue(state.displayEmpty)
    }

    @Test
    fun `聚合模式看簇`() {
        val withCluster = BikeMapUiState(
            byBike = false,
            clusters = listOf(cluster(listOf(bike("100000001")))),
            bikes = listOf(bike("100000001")),
        )
        assertFalse(withCluster.displayEmpty)

        val empty = BikeMapUiState(byBike = false, clusters = emptyList(), bikes = emptyList())
        assertTrue(empty.displayEmpty)
    }

    @Test
    fun `空态原因按过滤链的先后顺序归因`() {
        // 有车显示出来就不解释
        assertEquals(
            BikeEmptyReason.None,
            emptyReasonOf(
                fetchedCount = 20,
                inRangeCount = 20,
                ourCampusCount = 20,
                usableCount = 20,
                shownCount = 20,
            ),
        )
        // 接口一辆都没回：与"回来了但被筛掉"必须分开说
        assertEquals(
            BikeEmptyReason.NoData,
            emptyReasonOf(0, 0, 0, 0, 0),
        )
        // 取回 20 辆、全在展示范围外（放大档视口裁过 / 缩小视图只留中心）
        assertEquals(
            BikeEmptyReason.Distance,
            emptyReasonOf(20, 0, 0, 0, 0),
        )
        // 20 辆全是马路对面师大的车（围栏 + 车队归属都没过）
        assertEquals(
            BikeEmptyReason.Campus,
            emptyReasonOf(20, 20, 0, 0, 0),
        )
        // 本校的 20 辆当前都不可用
        assertEquals(
            BikeEmptyReason.Available,
            emptyReasonOf(20, 20, 20, 0, 0),
        )
        // 都可用，但车型批次被关掉了
        assertEquals(
            BikeEmptyReason.Batch,
            emptyReasonOf(20, 20, 20, 20, 0),
        )
    }
}
