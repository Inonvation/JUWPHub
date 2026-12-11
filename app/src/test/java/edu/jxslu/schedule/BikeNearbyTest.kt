package edu.jxslu.schedule

import edu.jxslu.schedule.domain.BikeBatch
import edu.jxslu.schedule.domain.BikeCluster
import edu.jxslu.schedule.domain.BikeNearby
import edu.jxslu.schedule.domain.BikeStatus
import edu.jxslu.schedule.domain.CarDetailResult
import edu.jxslu.schedule.domain.NearbyBike
import edu.jxslu.schedule.domain.NearbyParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

/**
 * 附近单车（DESIGN §4.23）：响应解析容错、聚簇口径、距离计算与排序、状态推导、距离文案。
 *
 * 样本取自 2026-09-23 对 `queryNearbyCar` 的实测响应（字段名与类型原样保留）。
 */
class BikeNearbyTest {

    private val centerLat = 28.688320
    private val centerLng = 116.028466

    private fun car(
        carNum: String = "100000652",
        lat: String = "28.6883209",
        lng: String = "116.0284657",
        battery: String = "92.8",
        lowBattery: String = "15.0",
        online: String = "1",
        status: String = "1",
        site: String = "教学北大楼左侧",
        campus: String = "南昌工程学院",
        model: String = "雅迪A8",
    ): String = """{"carNum":"$carNum","lat":$lat,"lng":$lng,"currentPercent":$battery,""" +
        """"lowBattery":$lowBattery,"onlineStatus":$online,"status":$status,""" +
        """"carTypeName":"$model","givecarName":"$site","servicesiteName":"$campus",""" +
        """"sn":"862965071723309","bluetoothKey":"","bluetoothName":"xlc-071723309"}"""

    private fun response(vararg cars: String, errorCode: String = "0"): String =
        """{"result":{"carList":[${cars.joinToString(",")}]},"resultCode":1,""" +
            """"errorCode":$errorCode,"time":1790142370916,"resultMsg":"请求成功"}"""

    private fun ok(raw: String): List<NearbyBike> {
        val parsed = BikeNearby.parse(raw, centerLat, centerLng)
        assertTrue("期望解析成功，实际 $parsed", parsed is NearbyParseResult.Ok)
        return (parsed as NearbyParseResult.Ok).bikes
    }

    /** 在基准纬度上往北挪 [meters] 米（1e-5° ≈ 1.11 米），聚簇阈值的用例用它摆距离。 */
    private fun north(meters: Double): String = (centerLat + meters / 111_320.0).toString()

    /** 造一簇 [count] 辆同点位的车（「大桩补全挑哪一处」的用例用）。 */
    private fun clusterOf(key: String, lat: String, count: Int): BikeCluster {
        val bikes = (0 until count).map { index ->
            NearbyBike(
                carNum = "10000%04d".format(index),
                lat = lat.toDouble(),
                lng = centerLng,
                batteryPercent = 90.0,
                status = BikeStatus.Available,
                model = "雅迪A8",
                siteName = "",
                campusName = "南昌工程学院",
                distanceMeters = 0,
            )
        }
        return BikeCluster(
            key = key,
            siteName = key,
            lat = lat.toDouble(),
            lng = centerLng,
            bikes = bikes,
        )
    }

    // ---- 解析：正常与容错 ----

    @Test
    fun `解析实测响应`() {
        val bikes = ok(response(car()))
        assertEquals(1, bikes.size)
        val bike = bikes.first()
        assertEquals("100000652", bike.carNum)
        assertEquals(28.6883209, bike.lat, 1e-9)
        assertEquals(116.0284657, bike.lng, 1e-9)
        assertEquals(92.8, bike.batteryPercent!!, 1e-9)
        assertEquals(BikeStatus.Available, bike.status)
        assertTrue(bike.available)
        assertEquals("教学北大楼左侧", bike.siteName)
        assertEquals("南昌工程学院", bike.campusName)
        assertEquals("雅迪A8", bike.model)
    }

    @Test
    fun `数字字段写成字符串也认`() {
        val bikes = ok(
            response(
                car(
                    lat = "\"28.6883209\"",
                    lng = "\"116.0284657\"",
                    battery = "\"92.8\"",
                    lowBattery = "\"15.0\"",
                    online = "\"1\"",
                    status = "\"1\"",
                ),
            ),
        )
        assertEquals(1, bikes.size)
        assertEquals(92.8, bikes.first().batteryPercent!!, 1e-9)
        assertEquals(BikeStatus.Available, bikes.first().status)
    }

    @Test
    fun `服务端错误码归服务端错误`() {
        assertEquals(
            NearbyParseResult.ServiceError,
            BikeNearby.parse(response(car(), errorCode = "500"), centerLat, centerLng),
        )
    }

    @Test
    fun `errorCode 缺失也归服务端错误`() {
        assertEquals(
            NearbyParseResult.ServiceError,
            BikeNearby.parse("""{"result":{"carList":[]}}""", centerLat, centerLng),
        )
    }

    @Test
    fun `非 JSON 与结构不符归解析失败`() {
        assertEquals(
            NearbyParseResult.Malformed,
            BikeNearby.parse("<html>not json</html>", centerLat, centerLng),
        )
        assertEquals(
            NearbyParseResult.Malformed,
            BikeNearby.parse("""{"errorCode":0}""", centerLat, centerLng),
        )
        // result 在但没有 carList：接口改了形状，别显示成「这一带没有车」
        assertEquals(
            NearbyParseResult.Malformed,
            BikeNearby.parse("""{"errorCode":0,"result":{}}""", centerLat, centerLng),
        )
    }

    @Test
    fun `carList 为 null 或空数组都是空列表`() {
        assertEquals(
            emptyList<NearbyBike>(),
            ok("""{"errorCode":0,"result":{"carList":null}}"""),
        )
        assertEquals(emptyList<NearbyBike>(), ok(response()))
    }

    @Test
    fun `单条坏数据只丢这一条`() {
        val bikes = ok(
            response(
                car(carNum = "100000652"),
                // 车号非数字 → 出不了码，丢
                car(carNum = "abc"),
                // 车号位数不够 → 丢
                car(carNum = "669"),
                // 纬度越界 → 丢
                car(carNum = "100000653", lat = "128.6"),
                // 坐标全 0（接口用来表示"没有定位"）→ 丢
                car(carNum = "100000654", lat = "0", lng = "0"),
                // lat 写成非数字 → 丢
                car(carNum = "100000655", lat = "\"n/a\""),
            ),
        )
        assertEquals(listOf("100000652"), bikes.map { it.carNum })
    }

    @Test
    fun `非对象条目直接跳过`() {
        val bikes = ok("""{"errorCode":0,"result":{"carList":[null,1,"x",${car()}]}}""")
        assertEquals(listOf("100000652"), bikes.map { it.carNum })
    }

    // ---- 状态推导 ----

    @Test
    fun `离线与停用优先于电量`() {
        val offline = ok(response(car(online = "0", battery = "5"))).first()
        assertEquals(BikeStatus.Offline, offline.status)

        val disabled = ok(response(car(online = "1", status = "0", battery = "5"))).first()
        assertEquals(BikeStatus.Disabled, disabled.status)
    }

    @Test
    fun `电量低于阈值算电量低`() {
        assertEquals(BikeStatus.LowBattery, ok(response(car(battery = "15.0"))).first().status)
        assertEquals(BikeStatus.LowBattery, ok(response(car(battery = "9.9"))).first().status)
        // 刚好高于阈值仍算可用
        assertEquals(BikeStatus.Available, ok(response(car(battery = "15.1"))).first().status)
    }

    @Test
    fun `缺电量字段不把车说成电量低`() {
        // 上游实现里 currentPercent 缺省是 -1，配 lowBattery=15 会判成「电量低」，
        // 那会让一辆正常车在地图上变灰。这里要求缺数据时不参与电量判定
        val raw = """{"errorCode":0,"result":{"carList":[
            {"carNum":"100000652","lat":28.6883209,"lng":116.0284657,
             "lowBattery":15.0,"onlineStatus":1,"status":1}
        ]}}"""
        val bike = ok(raw).first()
        assertEquals(BikeStatus.Available, bike.status)
        assertEquals(null, bike.batteryPercent)
        assertEquals("电量未知", bike.batteryText)
    }

    @Test
    fun `电量是哨兵值或越界时按未知处理`() {
        // 上游把"没有数据"写成 -1：照收会显示成「-1%」并判成电量低，比不知道更糟
        val sentinel = ok(response(car(battery = "-1"))).first()
        assertEquals(null, sentinel.batteryPercent)
        assertEquals(BikeStatus.Available, sentinel.status)
        assertEquals("电量未知", sentinel.batteryText)

        // 超过 100 同样不可信
        assertEquals(null, ok(response(car(battery = "120"))).first().batteryPercent)

        // 阈值自己越界时整条电量判定都不参与，不拿一个坏阈值去说车
        val badThreshold = ok(response(car(battery = "5", lowBattery = "-1"))).first()
        assertEquals(BikeStatus.Available, badThreshold.status)
    }

    // ---- 聚簇 ----

    @Test
    fun `同一停车点聚成一簇`() {
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = "28.6883209", lng = "116.0284657"),
                car(carNum = "100000345", lat = "28.6883210", lng = "116.0284658"),
                car(carNum = "100000023", lat = "28.6883215", lng = "116.0284660"),
            ),
        )
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(1, clusters.size)
        assertEquals("教学北大楼左侧", clusters.first().title)
        assertEquals(3, clusters.first().bikes.size)
        // 展示坐标取成员中位数（不是均值）：离群车不拉偏落点
        assertEquals(bikes.map { it.lat }.sorted()[1], clusters.first().lat, 1e-9)
    }

    @Test
    fun `不同停车点分开成簇，顺序按最近距离`() {
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = "28.6883209", lng = "116.0284657", site = "教学北大楼左侧"),
                car(carNum = "100000023", lat = "28.6863209", lng = "116.0264657", site = "学生公寓7栋"),
            ),
        )
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(2, clusters.size)
        // 入参已按距离排序，簇的顺序跟着走
        assertEquals("教学北大楼左侧", clusters[0].title)
        assertEquals("学生公寓7栋", clusters[1].title)
    }

    @Test
    fun `没有停车点名时按距离聚成一簇`() {
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = north(0.0), lng = "116.0284657", site = ""),
                // 相距约 5 米 → 同一处停车点
                car(carNum = "100000023", lat = north(5.0), lng = "116.0284699", site = ""),
                // 几百米外 → 另一处
                car(carNum = "100000345", lat = "28.6863000", lng = "116.0264000", site = ""),
            ),
        )
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(2, clusters.size)
        assertEquals(2, clusters[0].bikes.size)
        assertEquals("未标注停车点", clusters[0].title)
    }

    @Test
    fun `同一个停车点跨网格也不分裂`() {
        // 旧版按 4 位小数网格分组：一辆车的位置抖过格子边界就换一组，一个停车点能画出
        // 3~7 个数字（2026-10-29 用户报的「同一个停车点两个数字」）。现在按 15 米近邻聚，
        // 下面三辆彼此不到 4 米、但落在两个网格里的车必须是一簇
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = "28.6883410", lng = "116.0284650", site = ""),
                car(carNum = "100000023", lat = "28.6883590", lng = "116.0284650", site = ""),
                car(carNum = "100000345", lat = "28.6883750", lng = "116.0284650", site = ""),
            ),
        )
        assertEquals(1, BikeNearby.cluster(bikes).size)
    }

    @Test
    fun `名字不同但挨在一起的两堆车并成一簇`() {
        // 同一排车桩在运营方台账里常有「有名字 / 没名字」两拨、或两种写法：
        // 旧版各画一枚标记，现在 15 米内并成一簇，标题取成员里最多的那个名字
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = "28.6883200", lng = "116.0284650", site = "教学北大楼左侧"),
                car(carNum = "100000023", lat = "28.6883230", lng = "116.0284660", site = "教学北大楼左侧"),
                car(carNum = "100000345", lat = "28.6883260", lng = "116.0284640", site = "北大楼"),
                car(carNum = "100000456", lat = "28.6883290", lng = "116.0284670", site = ""),
            ),
        )
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(1, clusters.size)
        assertEquals("教学北大楼左侧", clusters.first().title)
        assertEquals(4, clusters.first().bikes.size)
    }

    @Test
    fun `隔着一条路的两个停车点不会合并`() {
        // 15 米阈值的依据：2026-09-27 实测两处停车点的最近间隔是 20.7 米
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = "28.6883200", lng = "116.0284650", site = "教学北大楼左侧"),
                car(carNum = "100000023", lat = north(25.0), lng = "116.0284650", site = "北大楼"),
            ),
        )
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(2, clusters.size)
        assertEquals("教学北大楼左侧", clusters[0].title)
        assertEquals("北大楼", clusters[1].title)
    }

    @Test
    fun `名字相同但位置飘出去的车不拉偏簇的落点`() {
        // 离线车的上报位置可能停在几十米外，但它仍属于同一个停车点（名字相同）：
        // 落点用中位数，不能被这一辆拉走（均值会偏出 20 米，标记就跑到马路上了）
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = "28.6883190", lng = "116.0284640"),
                car(carNum = "100000023", lat = "28.6883200", lng = "116.0284650"),
                car(carNum = "100000345", lat = "28.6883210", lng = "116.0284660"),
                car(carNum = "100000456", lat = north(80.0), lng = "116.0284650"),
            ),
        )
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(1, clusters.size)
        // 4 辆取中间两个的均值 = 紧挨着的那三辆的中位，离群那辆不参与
        assertEquals((28.6883200 + 28.6883210) / 2.0, clusters.first().lat, 1e-9)
        assertNotEquals(bikes.map { it.lat }.average(), clusters.first().lat)
    }

    @Test
    fun `未标注簇的键不会撞`() {
        // 环形停车点 + 圆心单独一辆：环上 8 辆彼此 9.2 米相连（< 10 米阈值）、离圆心 12 米，
        // 两组各自成簇；环的中位数恰好落回圆心 → 两个未标注簇的网格键相同。列表 key 重复
        // 会直接崩，撞键时必须补一个稳定后缀（成员里最小的车号）
        val ring = (0 until 8).map { index ->
            val bearing = Math.toRadians(index * 45.0)
            val dLat = 12.0 * Math.cos(bearing) / 111_320.0
            val dLng = 12.0 * Math.sin(bearing) /
                (111_320.0 * Math.cos(Math.toRadians(centerLat)))
            car(
                carNum = "10000065$index",
                lat = (centerLat + dLat).toString(),
                lng = (centerLng + dLng).toString(),
                site = "",
            )
        }
        val bikes = ok(response(car(carNum = "100000000", site = ""), *ring.toTypedArray()))
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(2, clusters.size)
        assertEquals(clusters.size, clusters.map { it.key }.toSet().size)
    }

    @Test
    fun `相隔十二米的两处无名车桩各自成簇`() {
        // 阈值 10 米（2026-10-29 由 15 收到 10，用户口径「有些挨得近的停车点也会被合并」）：
        // 12 米外的两处停车点不该再并成一枚
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = north(0.0), lng = "116.0284650", site = ""),
                car(carNum = "100000023", lat = north(12.0), lng = "116.0284650", site = ""),
            ),
        )
        assertEquals(2, BikeNearby.cluster(bikes).size)
    }

    @Test
    fun `合并两批车时同车号用主批次`() {
        // 环采样结果（主）与大桩补全结果（补）合并：同一辆车以主批次为准，补到的多出来
        val ring = ok(
            response(car(carNum = "100000652", battery = "50.0")),
        )
        val fill = ok(
            response(
                car(carNum = "100000652", battery = "92.8"),
                car(carNum = "100000023", lat = "28.6863209", lng = "116.0264657"),
            ),
        )
        val merged = BikeNearby.mergeBikes(ring, fill)
        assertEquals(2, merged.size)
        // 同一辆车以主批次为准（电量 50，不是补全那批的 92.8）
        assertEquals(50.0, merged.first { it.carNum == "100000652" }.batteryPercent!!, 1e-9)
        // 主批次没有的车由补全那批补上
        assertTrue(merged.any { it.carNum == "100000023" })
    }

    @Test
    fun `停车点名里的错别字被纠正`() {
        // 「济民楼」在运营方台账里有两种错法，都是 2026-09-23 实测拉到的原值
        assertEquals("济民楼", BikeNearby.correctSiteName("挤名楼"))
        assertEquals("济民楼", BikeNearby.correctSiteName("挤明楼"))
        // 不认识的名字原样返回，别自作主张改名
        assertEquals("教学北大楼左侧", BikeNearby.correctSiteName("教学北大楼左侧"))
        assertEquals("", BikeNearby.correctSiteName(""))
        // 纯数字是运营方的占位值（实测见过一个停车点叫 22222），当没写处理
        assertEquals("", BikeNearby.correctSiteName("22222"))
    }

    @Test
    fun `纯数字停车点名按未标注展示`() {
        val bikes = ok(
            response(car(carNum = "100000652", site = "22222")),
        )
        assertEquals("", bikes.first().siteName)
        assertEquals("未标注停车点", BikeNearby.cluster(bikes).first().title)
    }

    @Test
    fun `错别字在解析阶段就纠正，同一栋楼不会裂成两簇`() {
        val bikes = ok(
            response(
                car(carNum = "100000652", lat = "28.6883209", lng = "116.0284657", site = "挤名楼"),
                car(carNum = "100000023", lat = "28.6883210", lng = "116.0284658", site = "挤明楼"),
            ),
        )
        // 簇键取的是纠正后的名字，两种错法自然并成一组
        val clusters = BikeNearby.cluster(bikes)
        assertEquals(1, clusters.size)
        assertEquals("济民楼", clusters.first().title)
        assertEquals(2, clusters.first().bikes.size)
    }

    // ---- 距离与文案 ----

    @Test
    fun `采样半径按视口缩放并夹在上下限`() {
        // 视口还没量到（0 / 非有限）：按上限算，别在首帧只查中心
        assertEquals(
            BikeNearby.SAMPLE_RADIUS_METERS,
            BikeNearby.sampleRadiusMeters(0.0),
            1e-9,
        )
        assertEquals(
            BikeNearby.SAMPLE_RADIUS_METERS,
            BikeNearby.sampleRadiusMeters(Double.NaN),
            1e-9,
        )
        // 视口很大（缩得很小）：夹到上限，不再放大
        assertEquals(
            BikeNearby.SAMPLE_RADIUS_METERS,
            BikeNearby.sampleRadiusMeters(2000.0),
            1e-9,
        )
        // 放大到视口半对角线 400 米：0.8 倍 = 320（环要覆盖屏幕，见 SAMPLE_VIEWPORT_RATIO）
        assertEquals(320.0, BikeNearby.sampleRadiusMeters(400.0), 1e-9)
        // 视口再大就贴上限 350
        assertEquals(
            BikeNearby.SAMPLE_RADIUS_METERS,
            BikeNearby.sampleRadiusMeters(500.0),
            1e-9,
        )
        // 放到最大档：夹到下限 60
        assertEquals(
            BikeNearby.SAMPLE_RADIUS_MIN_METERS,
            BikeNearby.sampleRadiusMeters(70.0),
            1e-9,
        )
        // z17 默认视野（半对角线约 1 公里）算出来贴着上限
        assertEquals(BikeNearby.SAMPLE_RADIUS_METERS, BikeNearby.sampleRadiusMeters(1010.0), 1e-9)
        // 「按车辆」模式上限更小（250，2026-10-30 用户口径「范围少一点避免卡顿」）
        assertEquals(
            BikeNearby.BIKE_MODE_SAMPLE_RADIUS_METERS,
            BikeNearby.sampleRadiusMeters(1010.0, byBike = true),
            1e-9,
        )
        // 视口还没量到时，按车辆模式也回它自己的上限
        assertEquals(
            BikeNearby.BIKE_MODE_SAMPLE_RADIUS_METERS,
            BikeNearby.sampleRadiusMeters(0.0, byBike = true),
            1e-9,
        )
        // 放大到很小：两种模式共用下限 60
        assertEquals(
            BikeNearby.SAMPLE_RADIUS_MIN_METERS,
            BikeNearby.sampleRadiusMeters(70.0, byBike = true),
            1e-9,
        )
    }

    @Test
    fun `车号批次按投放批次划分`() {
        // 2026-12-11 用户口径：第三批 2 开头、第二批 1000006xx 起、其余第一批。
        // 这两批车型不同，列表要在车号行左上角标出来（批次筛选也按它）。
        assertEquals(BikeBatch.Third, BikeNearby.batchOf("200000001"))
        assertEquals(BikeBatch.Third, BikeNearby.batchOf("200000999"))

        // 边界：600 起算第二批，599 仍是第一批
        assertEquals(BikeBatch.Second, BikeNearby.batchOf("100000600"))
        assertEquals(BikeBatch.Second, BikeNearby.batchOf("100000652"))
        assertEquals(BikeBatch.First, BikeNearby.batchOf("100000599"))
        assertEquals(BikeBatch.First, BikeNearby.batchOf("100000001"))

        // 异常车号兜底第一批：不能崩，也不能被误标成新批次
        assertEquals(BikeBatch.First, BikeNearby.batchOf(""))
        assertEquals(BikeBatch.First, BikeNearby.batchOf("abc"))
        assertEquals(BikeBatch.First, BikeNearby.batchOf("10000065"))

        // 解析出来的车自带批次（默认参数，构造点不用逐处传）
        val bike = NearbyBike(
            carNum = "100000652",
            lat = 28.688,
            lng = 116.028,
            batteryPercent = 80.0,
            status = BikeStatus.Available,
            model = "电单车",
            siteName = "",
            campusName = "",
            distanceMeters = 10,
        )
        assertEquals(BikeBatch.Second, bike.batch)
    }

    @Test
    fun `放大后刷新范围不出屏且展示上限跟着视口收`() {
        // 2026-12-11：采样半径下限由 150 收到 60（用户口径「地图放大到一定后，窗口外的
        // 地方也会进入刷新」）。z20 的可见半对角线约 110 米，旧下限 150 比屏幕还大，
        // 4 个采样点全落在窗口外——刷的是看不见的车。
        // 比例同时由 0.45 改到 0.8：环要覆盖屏幕（否则屏幕边缘的车被中心页的 20 辆封顶挤掉，
        // 用户报「放大到某一处停车点后不显示车辆数」）。视口 100 米 → 环 80 米，仍在屏内。
        assertEquals(80.0, BikeNearby.sampleRadiusMeters(100.0), 1e-9)
        // 任何缩放级别下，环半径都不许超过视口半对角线（否则采样点在屏幕外）
        assertTrue(BikeNearby.sampleRadiusMeters(100.0) <= 100.0)
        assertTrue(BikeNearby.sampleRadiusMeters(133.0) <= 133.0)
        assertTrue(BikeNearby.sampleRadiusMeters(300.0) <= 300.0)

        // 展示上限跟着视口收：z17（半对角线约 1.2 公里）仍贴着 800 的档位上限
        assertEquals(
            BikeNearby.MAX_NEARBY_DISTANCE_METERS,
            BikeNearby.displayMaxDistanceMeters(
                byBike = false,
                zoomedOut = false,
                viewportHalfDiagonalMeters = 1200.0,
            ),
        )
        // 放大到 z19（半对角线约 300 米）：1.2 倍 = 360，不再允许 800 米外的车进列表
        assertEquals(
            360,
            BikeNearby.displayMaxDistanceMeters(
                byBike = false,
                zoomedOut = false,
                viewportHalfDiagonalMeters = 300.0,
            ),
        )
        // 「按车辆」取两者较小：min(500, 360)
        assertEquals(
            360,
            BikeNearby.displayMaxDistanceMeters(
                byBike = true,
                zoomedOut = false,
                viewportHalfDiagonalMeters = 300.0,
            ),
        )
        // 视口极小（z20，半对角线约 110 米）：展示上限只留眼前这一片，但不少于采样半径
        val tight = BikeNearby.displayMaxDistanceMeters(
            byBike = false,
            zoomedOut = false,
            viewportHalfDiagonalMeters = 110.0,
        )
        assertTrue(tight <= 140)
        assertTrue(tight >= BikeNearby.sampleRadiusMeters(110.0).toInt())

        // 视口还没量到（首帧）：退回档位上限，别把列表裁空
        assertEquals(
            BikeNearby.MAX_NEARBY_DISTANCE_METERS,
            BikeNearby.displayMaxDistanceMeters(
                byBike = false,
                zoomedOut = false,
                viewportHalfDiagonalMeters = 0.0,
            ),
        )
        // 缩小视图仍是最紧那一档（600），不受视口影响
        assertEquals(
            BikeNearby.ZOOMED_OUT_MAX_DISTANCE_METERS,
            BikeNearby.displayMaxDistanceMeters(
                byBike = false,
                zoomedOut = true,
                viewportHalfDiagonalMeters = 2000.0,
            ),
        )
    }

    @Test
    fun `跟随镜头离开上一片查询中心才重查`() {
        // 300 米（FOLLOW_REQUERY_METERS）：骑行几百米就换了一片车与还车点（2026-11-19 用户报
        // 「骑到较远的另一个地方，新位置的窗口不刷新停车点和车辆」）。
        // 阈值必须远大于 30 米的位移闸门，否则每两秒一条的定位读数会把它变成轮询。
        assertTrue(BikeNearby.FOLLOW_REQUERY_METERS > BikeNearby.MIN_REQUERY_SHIFT_METERS)
        val lat = BikeNearby.DEFAULT_CENTER_LAT
        val lng = BikeNearby.DEFAULT_CENTER_LNG
        // 站定抖动 / 一两条读数：不重查
        assertFalse(BikeNearby.followQueryDue(lat, lng, lat, lng))
        assertFalse(BikeNearby.followQueryDue(lat, lng, lat + 100 / 111_320.0, lng))
        // 跨过阈值：重查（南北、东西都要认）
        assertTrue(BikeNearby.followQueryDue(lat, lng, lat + 320 / 111_320.0, lng))
        assertTrue(
            BikeNearby.followQueryDue(
                lat,
                lng,
                lat,
                lng + 320 / (111_320.0 * cos(Math.toRadians(lat))),
            ),
        )
    }

    @Test
    fun `跟随回中距离按视口缩放`() {
        // 默认 z17 视野（半对角线约 1 公里）：贴着 60 米上限——旧固定 8 米等于每 6 秒推一次
        assertEquals(
            BikeNearby.FOLLOW_RECENTER_MAX_METERS,
            BikeNearby.followRecenterMeters(1000.0),
            1e-9,
        )
        // 没量到视口（0 / 负数 / NaN）：退回下限 8 米，别把镜头锁死
        assertEquals(
            BikeNearby.FOLLOW_RECENTER_MIN_METERS,
            BikeNearby.followRecenterMeters(0.0),
            1e-9,
        )
        assertEquals(
            BikeNearby.FOLLOW_RECENTER_MIN_METERS,
            BikeNearby.followRecenterMeters(Double.NaN),
            1e-9,
        )
        // 放大到只看一条路：跟着缩到下限
        assertEquals(
            BikeNearby.FOLLOW_RECENTER_MIN_METERS,
            BikeNearby.followRecenterMeters(10.0),
            1e-9,
        )
        // 中间档：上限与下限之间按 0.3 比例
        assertEquals(30.0, BikeNearby.followRecenterMeters(100.0), 1e-9)
    }

    @Test
    fun `缩到整座校区可见时按轻量范围查`() {
        // 16.5 是"整座校区都看得见"的判定线（2026-11-18 用户要求「整个校区都能被看到时
        // 不再刷新大范围车辆」）：更小只查中心一页
        assertTrue(BikeNearby.isZoomedOut(16.49))
        assertFalse(BikeNearby.isZoomedOut(16.5))
        assertFalse(BikeNearby.isZoomedOut(BikeNearby.DEFAULT_ZOOM))
        // 缩放还没量到（非有限）按正常范围查，别在首帧只查中心
        assertFalse(BikeNearby.isZoomedOut(Double.NaN))
        assertFalse(BikeNearby.isZoomedOut(Double.POSITIVE_INFINITY))
        // 展示上限三档：缩小视图最紧、「按车辆」次之、聚合最宽
        assertEquals(
            BikeNearby.ZOOMED_OUT_MAX_DISTANCE_METERS,
            BikeNearby.displayMaxDistanceMeters(byBike = false, zoomedOut = true),
        )
        assertEquals(
            BikeNearby.ZOOMED_OUT_MAX_DISTANCE_METERS,
            BikeNearby.displayMaxDistanceMeters(byBike = true, zoomedOut = true),
        )
        assertEquals(
            BikeNearby.BIKE_MODE_MAX_DISTANCE_METERS,
            BikeNearby.displayMaxDistanceMeters(byBike = true, zoomedOut = false),
        )
        assertEquals(
            BikeNearby.MAX_NEARBY_DISTANCE_METERS,
            BikeNearby.displayMaxDistanceMeters(byBike = false, zoomedOut = false),
        )
        // 缩小视图的展示上限必须小于聚合模式，否则"缩小"只是换个方式全量展示
        assertTrue(
            BikeNearby.ZOOMED_OUT_MAX_DISTANCE_METERS < BikeNearby.MAX_NEARBY_DISTANCE_METERS,
        )
    }

    @Test
    fun `采样点半径可以按视口给`() {
        val points = BikeNearby.samplePoints(centerLat, centerLng, ringCount = 4, radiusMeters = 200.0)
        assertEquals(5, points.size)
        points.drop(1).forEach { point ->
            assertEquals(
                200.0,
                BikeNearby.distanceMeters(centerLat, centerLng, point.lat, point.lng),
                2.0,
            )
        }
    }

    @Test
    fun `大桩补全只挑最近的一处被截断的停车点`() {
        val near = clusterOf("s:近", north(100.0), 25)
        val far = clusterOf("s:远", north(300.0), 22)
        val small = clusterOf("s:小", north(50.0), 6)
        // 两处都够大：取更近的那处（只补一处，两处都补是 8 个请求）
        assertEquals(
            "s:近",
            BikeNearby.nearestTruncatedSpot(
                clusters = listOf(far, small, near),
                lat = centerLat,
                lng = centerLng,
                minBikes = 20,
                maxDistanceMeters = 500.0,
            )?.key,
        )
        // 太远不补（用户看的不是那一处）
        assertNull(
            BikeNearby.nearestTruncatedSpot(
                clusters = listOf(far),
                lat = centerLat,
                lng = centerLng,
                minBikes = 20,
                maxDistanceMeters = 100.0,
            ),
        )
        // 没有达到封顶数的桩：不用补
        assertNull(
            BikeNearby.nearestTruncatedSpot(
                clusters = listOf(near, far, small),
                lat = centerLat,
                lng = centerLng,
                minBikes = 30,
                maxDistanceMeters = 500.0,
            ),
        )
    }

    @Test
    fun `采样点覆盖中心与一圈八方位`() {
        val points = BikeNearby.samplePoints(28.688320, 116.028466)
        assertEquals(9, points.size)
        // 第一个是中心，原样返回
        assertEquals(28.688320, points.first().lat, 1e-9)
        assertEquals(116.028466, points.first().lng, 1e-9)
        // 其余八个都落在采样半径上
        points.drop(1).forEach { point ->
            val distance = BikeNearby.distanceMeters(28.688320, 116.028466, point.lat, point.lng)
            assertEquals(BikeNearby.SAMPLE_RADIUS_METERS, distance, 2.0)
        }
        // 八个方位互不重合，且对面两点拉开整整一个直径
        assertEquals(8, points.drop(1).distinct().size)
        val opposite = BikeNearby.distanceMeters(
            points[1].lat, points[1].lng, points[5].lat, points[5].lng,
        )
        assertEquals(BikeNearby.SAMPLE_RADIUS_METERS * 2, opposite, 3.0)
    }

    @Test
    fun `采样点可以只要四个对角点`() {
        val points = BikeNearby.samplePoints(28.688320, 116.028466, ringCount = 4)
        assertEquals(5, points.size)
        assertEquals(28.688320, points.first().lat, 1e-9)
        // 四个对角点：每个都同时偏离中心的纬度与经度（正东西南北那四个会有一个不变）
        points.drop(1).forEach { point ->
            assertNotEquals(28.688320, point.lat, 1e-6)
            assertNotEquals(116.028466, point.lng, 1e-6)
            val distance = BikeNearby.distanceMeters(28.688320, 116.028466, point.lat, point.lng)
            assertEquals(BikeNearby.SAMPLE_RADIUS_METERS, distance, 2.0)
        }
        assertEquals(4, points.drop(1).distinct().size)
    }

    @Test
    fun `采样点数被夹在四到八之间`() {
        // 0 会退化成"只查中心"（z17 的视野比采样环还大，覆盖会明显掉），所以夹到 4
        assertEquals(5, BikeNearby.samplePoints(28.688320, 116.028466, ringCount = 0).size)
        assertEquals(5, BikeNearby.samplePoints(28.688320, 116.028466, ringCount = 3).size)
        assertEquals(9, BikeNearby.samplePoints(28.688320, 116.028466, ringCount = 16).size)
    }

    @Test
    fun `reanchor 换参照点后距离与顺序都跟着变`() {
        // 纬度 0.001 度约 111.2 米
        val raw = """{"errorCode":0,"result":{"carList":[
            {"carNum":"100000001","lat":28.6893209,"lng":116.0284657,
             "onlineStatus":1,"status":1,"givecarName":"A"},
            {"carNum":"100000002","lat":28.6863209,"lng":116.0284657,
             "onlineStatus":1,"status":1,"givecarName":"B"}
        ]}}"""
        val fromCenter = ok(raw)
        // 以校园中心（28.688320）为参照：A 约 111 米，B 约 222 米
        assertEquals(listOf("100000001", "100000002"), fromCenter.map { it.carNum })

        // 把参照点挪到南边，顺序该反过来，距离也按新参照点算
        val fromSouth = BikeNearby.reanchor(fromCenter, 28.6843209, 116.0284657)
        assertEquals(listOf("100000002", "100000001"), fromSouth.map { it.carNum })
        assertEquals(222.0, fromSouth.first().distanceMeters.toDouble(), 2.0)
    }

    @Test
    fun `电量低于档位才算偏低`() {
        assertTrue(ok(response(car(battery = "29.9"))).first().batteryLow)
        assertFalse(ok(response(car(battery = "30.0"))).first().batteryLow)
        assertFalse(ok(response(car(battery = "100"))).first().batteryLow)
    }

    @Test
    fun `电量低于20才算特殊标注档`() {
        assertTrue(ok(response(car(battery = "19.9"))).first().batteryLowBadge)
        assertFalse(ok(response(car(battery = "20.0"))).first().batteryLowBadge)
        // 30 档只管数字着色，不带图标标签
        val twentyFive = ok(response(car(battery = "25.0"))).first()
        assertTrue(twentyFive.batteryLow)
        assertFalse(twentyFive.batteryLowBadge)
        // 缺电量数据不标：缺数据不该变成警告（与 batteryLow 同一容错口径）
        val raw = """{"errorCode":0,"result":{"carList":[
            {"carNum":"100000652","lat":28.6883209,"lng":116.0284657,
             "onlineStatus":1,"status":1}
        ]}}"""
        val unknown = ok(raw).first()
        assertFalse(unknown.batteryLowBadge)
    }

    @Test
    fun `电量未知不算偏低`() {
        val raw = """{"errorCode":0,"result":{"carList":[
            {"carNum":"100000652","lat":28.6883209,"lng":116.0284657,
             "onlineStatus":1,"status":1}
        ]}}"""
        val bike = ok(raw).first()
        assertEquals(null, bike.batteryPercent)
        assertFalse("缺数据不该变成一个警告", bike.batteryLow)
    }

    @Test
    fun `haversine 距离`() {
        // 赤道上 1 度经度 ≈ 111.19 公里
        assertEquals(111195.0, BikeNearby.distanceMeters(0.0, 0.0, 0.0, 1.0), 2.0)
        assertEquals(0.0, BikeNearby.distanceMeters(centerLat, centerLng, centerLat, centerLng), 1e-6)
        // 同一停车点里的几米级位移也要算得出来，别被取整吃掉
        val near = BikeNearby.distanceMeters(28.6883209, 116.0284657, 28.6883300, 116.0284657)
        assertTrue("相邻车位的距离应该在 0~5 米内，实际 $near", near in 0.0..5.0)
    }

    @Test
    fun `按距离排序，同距离按车号`() {
        val bikes = ok(
            response(
                car(carNum = "100000900", lat = "28.6863209", lng = "116.0264657"),
                car(carNum = "100000200", lat = "28.6883209", lng = "116.0284657"),
                car(carNum = "100000100", lat = "28.6883209", lng = "116.0284657"),
            ),
        )
        assertEquals(listOf("100000100", "100000200", "100000900"), bikes.map { it.carNum })
    }

    @Test
    fun `距离文案`() {
        assertEquals("0 米", BikeNearby.formatDistance(0))
        assertEquals("240 米", BikeNearby.formatDistance(240))
        assertEquals("999 米", BikeNearby.formatDistance(999))
        assertEquals("1.0 公里", BikeNearby.formatDistance(1000))
        assertEquals("1.9 公里", BikeNearby.formatDistance(1908))
    }

    @Test
    fun `电量文案取整`() {
        val bike = ok(response(car(battery = "92.8"))).first()
        assertEquals("93%", bike.batteryText)
    }

    // ---- 校区过滤与围栏（DESIGN §3.9「只看本校」） ----

    @Test
    fun `校区名白名单按关键词匹配`() {
        // 2026-09-27 实测：本校车辆台账里是旧校名「南昌工程学院」
        assertTrue(BikeNearby.isOurCampus("南昌工程学院"))
        // 学校已更名「江西水利电力大学」，运营方将来更新台账也要认
        assertTrue(BikeNearby.isOurCampus("江西水利电力大学"))
        // 隔壁江西师大与快趣可能铺到的第三所学校都要挡掉
        assertFalse(BikeNearby.isOurCampus("江西师大"))
        assertFalse(BikeNearby.isOurCampus("江西外语外贸职业学院"))
        // 缺数据按本校算：不能因为台账没填就把一辆可能是本校的车藏掉
        assertTrue(BikeNearby.isOurCampus(""))
    }

    @Test
    fun `围栏覆盖本校停车点`() {
        // 取自 2026-09-27 探测的车队坐标四至与贴边停车点
        val oursInside = listOf(
            28.688320 to 116.028466, // 教学北大楼（默认中心）
            28.686400 to 116.024500, // 西大门
            28.685673 to 116.024845, // 南缘
            28.694637 to 116.031595, // 北缘（瑶湖西二路南侧停车带）
            28.687906 to 116.035264, // 东缘（三食堂一带）
            28.691195 to 116.026486, // 西北宿舍区（天祥大道贴边）
            28.693116 to 116.033746, // 东北
            // 东南角落：v4 南边曾在此偏北约 60 米、把校园南带漏在栏外（2026-09-27 真机反馈）
            28.684110 to 116.037800,
        )
        oursInside.forEach { (lat, lng) ->
            assertTrue("($lat, $lng) 应在围栏内", BikeNearby.inCampusFence(lat, lng))
        }
    }

    @Test
    fun `围栏覆盖全部实测车辆点位`() {
        // 2026-09-27 探测到的 131 个本校车队坐标（测试资源文件，头注释有说明）。
        // 上面那组代表点只防大偏移，这份全量清单才是围栏顶点真正的"验收线"：
        // 拟合顶点时就是按"131 点全在栏内"收的口，挑点改动后重跑本用例即可回归。
        val text = checkNotNull(javaClass.getResourceAsStream("/campus_fence_bikes_20260927.txt")) {
            "缺少测试资源 campus_fence_bikes_20260927.txt"
        }.bufferedReader().use { it.readText() }
        val points = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { line ->
                val parts = line.split(Regex("\\s+"))
                parts[0].toDouble() to parts[1].toDouble()
            }
            .toList()
        assertTrue("fixture 应含全部实测点位（≥100），当前 ${points.size}", points.size >= 100)
        val outside = points.filter { (lat, lng) -> !BikeNearby.inCampusFence(lat, lng) }
        assertTrue("实测点位应全部在栏内，栏外 ${outside.size} 个：$outside", outside.isEmpty())
    }

    @Test
    fun `围栏挡住师大与周边院校`() {
        val outsiders = listOf(
            28.684281 to 116.029508, // 师大北缘（两校车队坐标最近处）
            28.683300 to 116.033500, // 师大宿舍区（17栋一带）
            28.681465 to 116.024354, // 师大西侧
            28.690000 to 116.023000, // 江西工业职院（天祥大道西侧）
            28.682000 to 116.009000, // 远处（校外）
            // 东北角路口东北侧：v4 的东北角曾越过路口伸到这里（2026-09-27 真机反馈）
            28.693650 to 116.037700,
            // 西北角路口外（天祥大道×瑶湖西二路 西北象限）
            28.696200 to 116.027300,
        )
        outsiders.forEach { (lat, lng) ->
            assertFalse("($lat, $lng) 应在围栏外", BikeNearby.inCampusFence(lat, lng))
        }
    }

    @Test
    fun `只看本校要求车队与围栏双条件都过`() {
        // 本校的车停在校内：过
        assertTrue(BikeNearby.isOurCampusBike(28.68832, 116.028466, "南昌工程学院"))
        // 校区名没填但停在校内：围栏兜底放行
        assertTrue(BikeNearby.isOurCampusBike(28.68832, 116.028466, ""))
        // 台账挂了本校名但停在师大校园（挂错或骑走未回桩）：围栏拦下
        assertFalse(BikeNearby.isOurCampusBike(28.6833, 116.0335, "南昌工程学院"))
        // 师大的车就算坐标落进围栏也进不来：车队归属不过
        assertFalse(BikeNearby.isOurCampusBike(28.68832, 116.028466, "江西师大"))
        // 校区名缺失又停在栏外：两个条件都不过
        assertFalse(BikeNearby.isOurCampusBike(28.6843, 116.0295, ""))
    }

    @Test
    fun `解析层保留校区字段供过滤`() {
        val ours = ok(response(car(campus = "南昌工程学院"))).first()
        assertEquals("南昌工程学院", ours.campusName)
        val jxnu = ok(response(car(campus = "江西师大"))).first()
        assertEquals("江西师大", jxnu.campusName)
        assertFalse(BikeNearby.isOurCampus(jxnu.campusName))
    }

    // ---- 单车详情（queryOneCar，2026-09-30） ----

    /** 单车详情响应：`result` 直接是车辆对象（官方 `loadOneCar` 消费五字段同款）。 */
    private fun single(
        carJson: String,
        errorCode: String = "0",
    ): String = """{"result":$carJson,"resultCode":1,"errorCode":$errorCode,"resultMsg":"请求成功"}"""

    @Test
    fun `单车详情解析同构响应`() {
        val result = BikeNearby.parseCarDetail(single(car()), centerLat, centerLng)
        val bike = (result as CarDetailResult.Ok).bike
        assertEquals("100000652", bike.carNum)
        assertEquals(28.6883209, bike.lat, 1e-9)
        assertEquals(92.8, bike.batteryPercent!!, 1e-9)
        assertEquals(BikeStatus.Available, bike.status)
        // 距离按查询中心本地算：fixture 的车就停在中心
        assertTrue(bike.distanceMeters < 5)
    }

    @Test
    fun `单车详情缺在线启用字段不当成失联`() {
        // 详情接口的字段口径只确认过五个（carNum/lat/lng/deviceType/currentPercent）；
        // onlineStatus/status 缺了就当在线可用——用户是拿完整车号点名查这辆车，
        // 缺数据不该把它标成"失联"（与附近列表"坏了丢一条"的口径不同）
        val raw = """{"result":{"carNum":"100000652","lat":$centerLat,"lng":$centerLng,
            "currentPercent":"64"},"resultCode":1,"errorCode":0}"""
        val result = BikeNearby.parseCarDetail(raw, centerLat, centerLng)
        val bike = (result as CarDetailResult.Ok).bike
        assertEquals(BikeStatus.Available, bike.status)
        assertEquals(64.0, bike.batteryPercent!!, 1e-9)
    }

    @Test
    fun `单车详情明确离线与停用照旧生效`() {
        val offline = BikeNearby.parseCarDetail(single(car(online = "0")), centerLat, centerLng)
        assertEquals(BikeStatus.Offline, (offline as CarDetailResult.Ok).bike.status)
        val disabled = BikeNearby.parseCarDetail(single(car(status = "0")), centerLat, centerLng)
        assertEquals(BikeStatus.Disabled, (disabled as CarDetailResult.Ok).bike.status)
    }

    @Test
    fun `单车详情坏车号与非 JSON 按查不到处理`() {
        // 出不了码的车号：与附近列表同一道闸
        assertEquals(
            CarDetailResult.Malformed,
            BikeNearby.parseCarDetail(single(car(carNum = "abc")), centerLat, centerLng),
        )
        assertEquals(
            CarDetailResult.Malformed,
            BikeNearby.parseCarDetail("<html>", centerLat, centerLng),
        )
    }

    @Test
    fun `单车详情把服务端业务错误原文带出来`() {
        // 2026-10-11 实测：车已出租 / 正在维修 / 不存在都是 errorCode != 0 + 一句中文 resultMsg。
        // 这句要能到用户眼前（扫到别人正在骑的车，当场就该看见「车辆已出租」）
        val rented = BikeNearby.parseCarDetail(
            """{"resultCode":1,"errorCode":50006,"resultMsg":"车辆已出租","result":null}""",
            centerLat, centerLng,
        )
        assertEquals(CarDetailResult.Unavailable("车辆已出租"), rented)
        val repairing = BikeNearby.parseCarDetail(
            """{"resultCode":1,"errorCode":50007,"resultMsg":"车辆正在维修","result":null}""",
            centerLat, centerLng,
        )
        assertEquals(CarDetailResult.Unavailable("车辆正在维修"), repairing)
        // 服务端没给文案时给一句兜底，不把空串摆到卡上
        val blank = BikeNearby.parseCarDetail(
            """{"resultCode":1,"errorCode":50002,"result":null}""",
            centerLat, centerLng,
        )
        assertEquals(CarDetailResult.Unavailable("这辆车暂时不可用"), blank)
    }
}
