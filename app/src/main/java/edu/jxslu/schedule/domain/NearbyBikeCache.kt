package edu.jxslu.schedule.domain

/**
 * 附近车辆结果的**内存短缓存**（2026-11-18；**2026-12-12 改成覆盖圈 + 先旧后新**）。
 *
 * 为什么加它：拖动地图每次停手都要查一遍附近车辆（一次刷新可能 1 个点、也可能 5~9 个点），
 * 而"拖开看一眼、又拖回来"是找车时最常见的动作——半分钟内回到同一片，服务端大概率还是那批
 * 车，再发一轮请求只是白等一个往返。命中就用上一批结果，**先出内容、后台再补**。
 *
 * 缓存的持有者是 `BikeMapViewModel`（页面会话内），不跨页面、不落盘。
 *
 * 与图层缓存（[ZoneCache]）的区别：
 * - 图层落盘、12 小时、整校区；车辆**只在内存**、**30 秒**——车随时被骑走，落盘或放久都会误导；
 * - 车辆缓存只在**拖动停手**那条路径上生效；「刷新」按钮、还车后的自动重查、开锁 / 锁车 /
 *   还车这些写动作都会清空它（见 `BikeMapViewModel.cancelQueriesForRideAction`），
 *   用户明确要最新数据时不能拿旧快照顶替。
 *
 * 纯判定都在这里（JVM 可测），编排在 `BikeMapViewModel`。
 */
data class NearbyBikeCacheEntry(
    /** 这次查询的中心（GCJ-02）。 */
    val lat: Double,
    val lng: Double,
    /** 落地时刻（epoch 毫秒）。 */
    val fetchedAt: Long,
    /** 这批结果（可能是空列表：空区域也值得缓存，避免反复查没人住的角落）。 */
    val bikes: List<NearbyBike>,
    /** 是不是缩小视图下的轻量结果（见 [BikeNearby.isZoomedOut]）；两种口径不能混用。 */
    val zoomedOut: Boolean,
    /**
     * 这批数据实际查过多大范围（米，= 当次采样环半径 [BikeNearby.sampleRadiusMeters]）。
     *
     * **命中判据就是它**（2026-12-12）：中心落在这个圈里，说明"这一片我刚查过"。
     * 旧口径是固定 50 米——放大到 z18 时环半径 155 米、查回来的车覆盖一屏半，
     * 缓存却只认 50 米，拖半屏就 miss、又发一轮 5 个请求。
     * 老条目没有这个字段，缺省 0 会被当成"不覆盖任何地方"（等于没有缓存），代价是重查一次。
     */
    val radiusMeters: Double = 0.0,
)

object NearbyBikeCache {

    /**
     * 新鲜期（毫秒）。
     *
     * 30 秒：够覆盖"拖开又拖回来"这种连续操作，又短到不会让用户拿半分钟前的车位去开锁。
     * 再长就会遇上"刚显示的车已经被骑走"，用户走到跟前才发现。
     */
    const val TTL_MS = 30_000L

    /**
     * 命中之后多久以内**不用再补查**（毫秒）。
     *
     * 15 秒：前一半时间直接吃缓存（连请求都不发），后一半"先出旧数据、同时后台补一次"——
     * 用户看到的永远是立刻有内容，数据又不会比 [TTL_MS] 更旧。
     */
    const val REFRESH_AFTER_MS = 15_000L

    /** 写入时替换同片区旧条目的半径（米）：与"几乎同一片视野"同量级，避免攒出一串重合条目。 */
    const val REPLACE_RADIUS_METERS = 100.0

    /**
     * 命中半径的**上限**（米）。
     *
     * 80 米：大约是一屏的十分之一到五分之一，拖这么一点不重查用户察觉不到；再大就会
     * "拖了两三百米，列表还是那批车"——用户 2026-12-12 报的「要移动好长一段距离才触发刷新」。
     * 旧口径固定 50 米虽然太紧（高倍放大时拖半屏就白发 5 个请求），但方向是对的。
     */
    const val MAX_HIT_RADIUS_METERS = 80.0

    /** 最多留几条（超了丢最旧的）：用户常去的几片能找回来就够。 */
    const val MAX_ENTRIES = 8

    /** [entry] 是否还在新鲜期内。[now] 为当前时刻（epoch 毫秒）。 */
    fun isFresh(entry: NearbyBikeCacheEntry, now: Long): Boolean =
        now - entry.fetchedAt in 0..TTL_MS

    /** 命中之后还要不要再补一次（[entry] 已经偏旧）。 */
    fun needsRefresh(entry: NearbyBikeCacheEntry, now: Long): Boolean =
        now - entry.fetchedAt >= REFRESH_AFTER_MS

    /**
     * 这条缓存能顶多远（米）：**当次查询半径的一半，且不超过 [MAX_HIT_RADIUS_METERS]**。
     *
     * 为什么不是整个查询半径：环半径 60~350 米是"这一圈我查过"，**不是**"这一屏都查过"——
     * 环上四个点各自只回最近 20 辆，两圈之间的空隙本来就没覆盖。拿整个半径当命中判据，
     * 放大档下拖一两百米都不会重查（用户 2026-12-12 报「视角移动好长一段才刷新」）。
     * 取一半是"新中心仍在旧环内侧"的近似，再压到 80 米，宽视野下也不会拖得太远。
     */
    fun hitRadiusMeters(entry: NearbyBikeCacheEntry): Double =
        (entry.radiusMeters * 0.5).coerceAtMost(MAX_HIT_RADIUS_METERS)

    /**
     * 覆盖 ([lat], [lng]) 的新鲜缓存里最新的一条；没有就返回 null。
     *
     * 覆盖判据 = 中心落在 [hitRadiusMeters] 内。
     * 半径 0（老条目 / 视口还没量到）视为不覆盖：宁可贵一次请求，也不拿没查过的地方顶替。
     *
     * [zoomedOut] 必须一致：缩小视图只查了中心一页（展示范围也小），拿它当正常视图的结果
     * 会少一大片车；反过来拿正常结果当缩小视图倒不算错，但地图上会突然多出一批圈，
     * 与"缩小视图不再大范围刷新"的口径不一致，所以两种口径各存各的。
     */
    fun bestCovering(
        entries: List<NearbyBikeCacheEntry>,
        lat: Double,
        lng: Double,
        now: Long,
        zoomedOut: Boolean,
    ): NearbyBikeCacheEntry? = entries
        .filter {
            it.zoomedOut == zoomedOut &&
                isFresh(it, now) &&
                hitRadiusMeters(it) > 0.0 &&
                BikeNearby.distanceMeters(it.lat, it.lng, lat, lng) <= hitRadiusMeters(it)
        }
        .maxByOrNull { it.fetchedAt }

    /**
     * 写入一条结果：过期条目与同一片区的旧条目都丢掉，再按时间取最新的 [MAX_ENTRIES] 条。
     */
    fun put(
        entries: List<NearbyBikeCacheEntry>,
        entry: NearbyBikeCacheEntry,
    ): List<NearbyBikeCacheEntry> {
        val kept = entries.filter {
            isFresh(it, entry.fetchedAt) &&
                BikeNearby.distanceMeters(it.lat, it.lng, entry.lat, entry.lng) >
                REPLACE_RADIUS_METERS
        }
        return (kept + entry)
            .sortedByDescending { it.fetchedAt }
            .take(MAX_ENTRIES)
    }
}
