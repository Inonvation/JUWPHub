package edu.jxslu.schedule

import edu.jxslu.schedule.domain.KvcxZones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 还车点 / 禁停区图层解析（DESIGN §3.9）。
 *
 * fixture 逐字段对齐解包产物里的消费代码（`service/area/index.js` 的
 * `loadNearbyAreaPolygons`）：`givecarList[]` 带 `lat/lng + scopeArray`，
 * `nogoZoneList[].scopeArray`，另有我们不画的 `servicesiteZoneList`。
 * `name`（还车点名）按 2026-09-30 实测的真实响应放在 item 顶层。
 */
class KvcxZonesTest {

    @Test
    fun `解析还车点与禁停区`() {
        val json = """
            {"resultCode":1,"errorCode":0,"result":{
              "servicesiteZoneList":[{"servicesiteId":7,"scopeArray":[{"lat":28.6,"lng":115.8}]}],
              "givecarList":[
                {"lat":28.681,"lng":115.851,"name":"东门","scopeArray":[{"lat":28.681,"lng":115.851},{"lat":28.682,"lng":115.852},{"lat":28.680,"lng":115.853}],"device":{"name":"东门"}},
                {"lat":"28.690","lng":"115.860","scopeArray":[]}
              ],
              "nogoZoneList":[{"scopeArray":[{"lat":28.7,"lng":115.9},{"lat":28.71,"lng":115.91},{"lat":28.70,"lng":115.92}]}]
            }}
        """.trimIndent()

        val zones = KvcxZones.parse(json)

        assertEquals(2, zones.parkSpots.size)
        assertEquals(28.681, zones.parkSpots[0].lat, 0.0001)
        assertEquals(3, zones.parkSpots[0].outline.size)
        // 数值给字符串也认（快趣字段类型不稳定，与 KqcxAuth 同一教训）
        assertEquals(28.690, zones.parkSpots[1].lat, 0.0001)
        assertTrue(zones.parkSpots[1].outline.isEmpty())
        // 点位名直接进列表标题；缺名字的那条回落到通用说法
        assertEquals("东门", zones.parkSpots[0].displayName)
        assertEquals("还车点", zones.parkSpots[1].displayName)
        assertEquals(1, zones.nogoZones.size)
        assertEquals(3, zones.nogoZones[0].size)
        // 服务区那层我们不画（已有手绘校园围栏），解析层直接忽略它，别当成还车点
        assertEquals(false, zones.isEmpty)
    }

    @Test
    fun `坏点与脏数据被丢掉而不是整层失败`() {
        val json = """
            {"resultCode":1,"errorCode":0,"result":{
              "givecarList":[
                {"lng":115.851},
                {"lat":28.681,"lng":"abc"},
                {"lat":28.682,"lng":115.852}
              ],
              "nogoZoneList":[
                {"scopeArray":[{"lat":1.0,"lng":2.0}]},
                {"scopeArray":[{"lat":1.0,"lng":2.0},{"lat":1.1,"lng":2.1},{"lat":1.0,"lng":2.2}]}
              ]
            }}
        """.trimIndent()

        val zones = KvcxZones.parse(json)

        // 只剩第三个车号；缺 lat / lng 非数的一律丢
        assertEquals(1, zones.parkSpots.size)
        // 不足三点的"禁停区"不是多边形（画不出来），丢掉
        assertEquals(1, zones.nogoZones.size)
    }

    @Test
    fun `只看本校只筛还车点不筛禁停区`() {        val json = """
            {"resultCode":1,"errorCode":0,"result":{
              "givecarList":[
                {"lat":28.68,"lng":115.85},
                {"lat":28.75,"lng":115.95}
              ],
              "nogoZoneList":[{"scopeArray":[{"lat":28.75,"lng":115.95},{"lat":28.76,"lng":115.96},{"lat":28.75,"lng":115.97}]}]
            }}
        """.trimIndent()
        val zones = KvcxZones.parse(json)

        // 围栏只认第一个点
        val filtered = zones.campusOnly { lat, _ -> lat < 28.7 }

        assertEquals(1, filtered.parkSpots.size)
        assertEquals(28.68, filtered.parkSpots[0].lat, 0.0001)
        // 禁停区是安全提示，不跟着筛掉
        assertEquals(1, filtered.nogoZones.size)
        // 原对象不被改动（纯函数）
        assertEquals(2, zones.parkSpots.size)
    }

    @Test
    fun `点位名缺字段或空串都回落到还车点`() {
        val json = """
            {"resultCode":1,"errorCode":0,"result":{
              "givecarList":[
                {"lat":28.680,"lng":115.850,"name":"  教学北大楼左侧  "},
                {"lat":28.681,"lng":115.851,"name":""},
                {"lat":28.682,"lng":115.852,"name":null},
                {"lat":28.683,"lng":115.853}
              ],
              "nogoZoneList":[]
            }}
        """.trimIndent()

        val zones = KvcxZones.parse(json)

        assertEquals(4, zones.parkSpots.size)
        // 首尾空白去掉：服务端偶尔带空格，直接进 Text 会顶出不齐的缩进
        assertEquals("教学北大楼左侧", zones.parkSpots[0].displayName)
        assertEquals("还车点", zones.parkSpots[1].displayName)
        assertEquals("还车点", zones.parkSpots[2].displayName)
        assertEquals("还车点", zones.parkSpots[3].displayName)
    }

    @Test
    fun `顶点过多的轮廓在解析层就被抽稀`() {
        // 运营方画的多边形顶点数没有上限；高德每次移图都要逐顶点重投影（见 PolygonSimplify），
        // 所以上限在解析层统一收口，两个渲染引擎都吃这一份
        val dense = (0 until 120).joinToString(",") { index ->
            val angle = 2 * Math.PI * index / 120
            val lat = 28.685 + 0.001 * kotlin.math.sin(angle)
            val lng = 116.025 + 0.001 * kotlin.math.cos(angle)
            """{"lat":$lat,"lng":$lng}"""
        }
        val json = """
            {"resultCode":1,"errorCode":0,"result":{
              "givecarList":[
                {"lat":28.685,"lng":116.025,"name":"东门","scopeArray":[$dense]}
              ],
              "nogoZoneList":[{"scopeArray":[$dense]}]
            }}
        """.trimIndent()

        val zones = KvcxZones.parse(json)

        assertEquals(1, zones.parkSpots.size)
        assertTrue(
            "还车点轮廓 ${zones.parkSpots[0].outline.size} 个顶点，没压到 16 以内",
            zones.parkSpots[0].outline.size <= 16,
        )
        assertTrue("抽稀后不足三点就画不出来", zones.parkSpots[0].outline.size >= 3)
        assertEquals(1, zones.nogoZones.size)
        assertTrue(
            "禁停区轮廓 ${zones.nogoZones[0].size} 个顶点，没压到 40 以内",
            zones.nogoZones[0].size <= 40,
        )
    }

    @Test
    fun `空结果与坏 JSON 都回空图层`() {
        assertTrue(KvcxZones.parse("""{"resultCode":1,"errorCode":0,"result":{"givecarList":[],"nogoZoneList":[]}}""").isEmpty)
        assertTrue(KvcxZones.parse("""{"resultCode":0,"errorCode":500,"resultMsg":"x"}""").isEmpty)
        assertTrue(KvcxZones.parse("not json").isEmpty)
        assertTrue(KvcxZones.EMPTY.isEmpty)
    }

    @Test
    fun `解析点位 id`() {
        val json = """
            {"resultCode":1,"errorCode":0,"result":{
              "givecarList":[
                {"lat":28.680,"lng":115.850,"id":3538},
                {"lat":28.681,"lng":115.851,"id":"3539"},
                {"lat":28.682,"lng":115.852}
              ],
              "nogoZoneList":[]
            }}
        """.trimIndent()

        val zones = KvcxZones.parse(json)

        // 数字与字符串都认（快趣字段类型不稳定）；缺字段按"没有 id"
        assertEquals(3538, zones.parkSpots[0].id)
        assertEquals(3539, zones.parkSpots[1].id)
        assertEquals(0, zones.parkSpots[2].id)
    }

    @Test
    fun `整库分页合并按点位 id 去重`() {
        val page1 = KvcxZones.parse(
            """
            {"resultCode":1,"errorCode":0,"result":{
              "givecarList":[
                {"lat":28.680,"lng":115.850,"id":1,"name":"东门"},
                {"lat":28.681,"lng":115.851,"id":2,"name":"北门"}
              ],
              "nogoZoneList":[{"scopeArray":[{"lat":1.0,"lng":2.0},{"lat":1.1,"lng":2.1},{"lat":1.0,"lng":2.2}]}]
            }}
            """.trimIndent(),
        )
        val page2 = KvcxZones.parse(
            """
            {"resultCode":1,"errorCode":0,"result":{
              "givecarList":[
                {"lat":28.681,"lng":115.851,"id":2,"name":"北门"},
                {"lat":28.682,"lng":115.852,"id":3,"name":"南门"}
              ],
              "nogoZoneList":[{"scopeArray":[{"lat":1.0,"lng":2.0},{"lat":1.1,"lng":2.1},{"lat":1.0,"lng":2.2}]}]
            }}
            """.trimIndent(),
        )

        val merged = page1.merge(page2)

        // 两页并起来：id 2 重复只留一份，禁停区同理
        assertEquals(3, merged.parkSpots.size)
        assertEquals(listOf(1, 2, 3), merged.parkSpots.map { it.id })
        assertEquals(1, merged.nogoZones.size)
        // 先到的那份优先（第一页的名字不被第二页覆盖）
        assertEquals("北门", merged.parkSpots[1].displayName)
        // 纯函数：原对象不变
        assertEquals(2, page1.parkSpots.size)
    }

    @Test
    fun `没有 id 的老点位按坐标去重`() {
        val a = KvcxZones.parse(
            """{"resultCode":1,"errorCode":0,"result":{"givecarList":[{"lat":28.68,"lng":115.85}],"nogoZoneList":[]}}""",
        )
        val b = KvcxZones.parse(
            """{"resultCode":1,"errorCode":0,"result":{"givecarList":[{"lat":28.68,"lng":115.85},{"lat":28.69,"lng":115.86}],"nogoZoneList":[]}}""",
        )

        assertEquals(2, a.merge(b).parkSpots.size)
    }
}
