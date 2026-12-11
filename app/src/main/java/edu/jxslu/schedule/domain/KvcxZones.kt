package edu.jxslu.schedule.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * 还车点（停车点）图层（DESIGN §3.9，2026-09-28）。
 *
 * 数据来自快趣的 `POST /v1.0.0/queryZoneList {lat, lng, carNum, page, rows}`——官方还车点页
 * `pages/epark/index` 就是拿它画「还车点 / 禁停区」的（从解包产物逐字对齐）：
 *
 * ```
 * result:
 *   givecarList[]:   { lat, lng, name, scopeArray: [{lat,lng}], device }
 *                                                                   ← 还车点（多边形 + 图标位 + 名称）
 *   nogoZoneList[]:  { scopeArray: [{lat,lng}] }                     ← 禁停区
 *   servicesiteZoneList[]: { servicesiteId, scopeArray }             ← 服务区大围栏（**不画**，见下）
 * ```
 *
 * `name` 是运营方给这个还车点起的名字（实测「教学北大楼左侧」「北大楼」「土建楼」），
 * 列表里直接当标题用（2026-09-30 用户口径：一排「还车点 · 距你 XX 米」看不出是哪儿）。
 * 少数点没有名字，回落到 [KvcxParkSpot.displayName] 的兜底文案。
 *
 * **服务区那层不画**：我们已有手绘的校园围栏（`BikeNearby.CAMPUS_FENCE`，用户对照官方逐边复核过），
 * 语义相同，再叠一层只会两片蓝糊在一起；校园围栏还兼着「只看本校」的过滤，不能拿它替。
 *
 * **轮廓顶点在进图层之前就压住**（[capped]，2026-11-18）：`scopeArray` 的顶点数没有上限，
 * 而地图层每次移图都要逐顶点重投影，几百个顶点的多边形会直接拖累拖动帧率。绘制层只管画，
 * 不必各管一套上限。
 *
 * 字段一律宽容取值（数值可能给字符串——与 `KqcxAuth` 同一教训）；解析失败回 [EMPTY]：
 * 图层是装饰，少画一层远好过报错打扰。
 */
data class KvcxZones(
    /** 还车点（停车点）：多边形范围 + 图标落点。 */
    val parkSpots: List<KvcxParkSpot>,
    /** 禁停区多边形。 */
    val nogoZones: List<List<GcjPoint>>,
) {
    /** 有没有东西可画（无图层时 UI 少走一遍绘制）。 */
    val isEmpty: Boolean get() = parkSpots.isEmpty() && nogoZones.isEmpty()

    /**
     * 「只看本校」对图层的作用（2026-09-28 用户口径）：**只留围栏内的还车点**——
     * 还车点没有车队归属字段（那是车辆才有的），只能按坐标判。
     *
     * **禁停区不筛**：它是安全提示，"这里不能停车"藏掉比画多余一块更糟；而且围栏与禁停区
     * 是两套多边形，做交并集才能判"要不要"——收益不值这个复杂度。
     */
    fun campusOnly(inFence: (lat: Double, lng: Double) -> Boolean): KvcxZones =
        copy(parkSpots = parkSpots.filter { inFence(it.lat, it.lng) })

    /**
     * 把另一页 / 另一批图层并进来（2026-12-12，整库拉取用）。
     *
     * 按**点位 id** 去重（没有 id 的老数据按坐标），禁停区按首个顶点去重。
     * 先到的那份优先：同一页里重复的点位保留第一条。
     */
    fun merge(other: KvcxZones): KvcxZones {
        val spots = LinkedHashMap<String, KvcxParkSpot>()
        (parkSpots + other.parkSpots).forEach { spot -> spots.putIfAbsent(spot.key, spot) }
        val nogo = LinkedHashMap<String, List<GcjPoint>>()
        (nogoZones + other.nogoZones).forEach { outline ->
            nogo.putIfAbsent(outline.firstOrNull()?.let { "${it.lat},${it.lng}" }.orEmpty(), outline)
        }
        return KvcxZones(parkSpots = spots.values.toList(), nogoZones = nogo.values.toList())
    }

    companion object {
        val EMPTY = KvcxZones(emptyList(), emptyList())

        /**
         * 解析 `queryZoneList` 的响应。**不抛异常**：网络层已经兜过，这里只处理结构；
         * 结构不符（服务端改字段 / 空 result）一律回 [EMPTY]，与「这一带没有还车点」表现一致。
         */
        fun parse(jsonText: String): KvcxZones {
            val result = runCatching {
                val root = Json.parseToJsonElement(jsonText).jsonObject
                root["result"]?.jsonObject
            }.getOrNull() ?: return EMPTY

            val spots = result.arr("givecarList").mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val lat = obj.doubleAt("lat") ?: return@mapNotNull null
                val lng = obj.doubleAt("lng") ?: return@mapNotNull null
                KvcxParkSpot(
                    lat = lat,
                    lng = lng,
                    outline = obj.outline(),
                    name = obj.stringAt("name"),
                    id = obj.intAt("id"),
                )
            }
            val nogo = result.arr("nogoZoneList").mapNotNull { item ->
                (item as? JsonObject)?.outline()?.takeIf { it.size >= 3 }
            }
            return KvcxZones(parkSpots = spots, nogoZones = nogo).capped()
        }
    }

    /**
     * 把轮廓顶点按上限重收一遍（见 [PolygonSimplify]）。
     *
     * 两个渲染引擎每帧都要重投影每个顶点，所以顶点数在**进图层之前**统一压住，绘制层不必各管一套。
     * 解析时收一次（[parse]），缓存读回时再收一次（`ZoneCacheStore`）——磁盘上可能留着旧版本
     * 写下的几百个顶点的老数据，它不会因为升级就自己变干净。
     */
    internal fun capped(): KvcxZones = copy(
        parkSpots = parkSpots.map { spot ->
            spot.copy(outline = PolygonSimplify.simplify(spot.outline, MAX_SPOT_OUTLINE_POINTS))
        },
        nogoZones = nogoZones
            .map { PolygonSimplify.simplify(it, MAX_NOGO_OUTLINE_POINTS) }
            .filter { it.size >= 3 },
    )
}

/**
 * 一个还车点：图标落在 [lat] / [lng]，[outline] 是它的范围（不足 3 点 = 只有落点没有范围）。
 *
 * [name] 是运营方起的点位名（「教学北大楼左侧」）；接口没给时是空串，展示一律走
 * [displayName]，别在页面里自己写 `ifBlank`（同一批点的说法要一致）。
 */
data class KvcxParkSpot(
    val lat: Double,
    val lng: Double,
    val outline: List<GcjPoint>,
    val name: String = "",
    /**
     * 运营方点位 id（2026-12-12）：整库拉取 / 分页合并时按它去重，[UNKNOWN_ID] = 接口没给。
     *
     * 有默认值是为了兼容老缓存文件（那时没存 id）：按坐标去重的那条路仍在（[key]）。
     */
    val id: Int = UNKNOWN_ID,
) {
    /** 列表里的标题：没有名字时退回通用说法，不留空行。 */
    val displayName: String get() = name.ifBlank { "还车点" }

    /** 去重键：有点位 id 用它，否则用坐标（坐标是双精度，字符串形式稳定）。 */
    internal val key: String
        get() = if (id > 0) "id:$id" else "$lat,$lng"

    companion object {
        const val UNKNOWN_ID = 0
    }
}

/**
 * 还车点轮廓的顶点上限：一个点位的范围就是一小块停车区，16 个顶点足够描出形状。
 * 上限的理由见 [PolygonSimplify]。
 */
private const val MAX_SPOT_OUTLINE_POINTS = 16

/**
 * 禁停区轮廓的顶点上限：可能是沿路的一条长条，形状比还车点复杂，给宽一点。
 */
private const val MAX_NOGO_OUTLINE_POINTS = 40

// ---------- 宽容取值（与 KqcxAuth 同口径，但这里只用得上 Double 与数组） ----------

private fun JsonObject.arr(key: String): List<Any?> =
    runCatching { this[key]?.jsonArray?.toList() }.getOrNull() ?: emptyList()

private fun JsonObject.doubleAt(key: String): Double? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()

/** 字符串字段（缺字段 / null 都回空串，调用方用 displayName 兜底）。 */
private fun JsonObject.stringAt(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

/** 整数字段（可能给成字符串或小数）；缺字段回 0。 */
private fun JsonObject.intAt(key: String): Int =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 0

/** 多边形顶点：`scopeArray: [{lat, lng}, …]`；缺字段 / 坏点直接丢那一项。 */
private fun JsonObject.outline(): List<GcjPoint> =
    arr("scopeArray").mapNotNull { point ->
        val obj = point as? JsonObject ?: return@mapNotNull null
        val lat = obj.doubleAt("lat") ?: return@mapNotNull null
        val lng = obj.doubleAt("lng") ?: return@mapNotNull null
        GcjPoint(lat, lng)
    }
