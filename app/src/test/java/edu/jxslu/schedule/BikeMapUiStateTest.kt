package edu.jxslu.schedule

import edu.jxslu.schedule.domain.BikeCluster
import edu.jxslu.schedule.domain.BikeStatus
import edu.jxslu.schedule.domain.NearbyBike
import edu.jxslu.schedule.ui.ebike.BikeMapUiState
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
}
