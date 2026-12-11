package edu.jxslu.schedule.domain

/**
 * 还车点 / 禁停区图层的**缓存策略**（DESIGN §3.9，2026-09-28；**2026-12-12 改成整校区库**）。
 *
 * 这里只放**纯判定**：一条缓存活多久、按什么找、新的结果怎么写回列表；读写落盘在
 * `data/kqcx/ZoneCacheStore`，编排在 `BikeMapViewModel`。
 *
 * **为什么不再按"查询中心"存**：接口的 `rows` 是分页大小，`rows=100` 一次就能把**整个校区**
 * 的还车点拿回来（2026-12-12 实测：本校 53 个点、56.5 KB、换任意查询点返回的都是同一批 53 个、
 * 点位 `id` 完全一致）。既然如此，缓存就不该再假装"某次查询的那 15 个"——
 * 旧口径覆盖半径只有 50 米（挪 100 米就换 5 个点，半径放大就会拿旧视野的点冒充新视野），
 * 于是每次拖动停手都要重新拉一次，而屏幕上永远只有最近的 15 个点，另外 38 个从没画出来过。
 *
 * 现在一条缓存 = **一个校区的整库**，键是校区名（车号上下文里就有，不必先发请求）：
 * 进页读盘即画、拖到哪儿都在、12 小时内一个请求都不发。
 */
data class ZoneCacheEntry(
    /** 校区名（`servicesiteName`，如「南昌工程学院」）。**这是唯一的命中键**。 */
    val campusName: String,
    /** 最近一次拉取时的查询中心（GCJ-02）。只作诊断，不参与命中判定。 */
    val lat: Double,
    val lng: Double,
    /** 拉到这批图层的时刻（epoch 毫秒）。 */
    val fetchedAt: Long,
    /** 该校区整库（**未过滤**：「只看本校」是展示口径，开关变化不重拉）。 */
    val zones: KvcxZones,
)

object ZoneCache {

    /**
     * 缓存新鲜期。期内命中整库就不发请求；过期仍会**先摆上旧图层**再刷新
     * （见 `BikeMapViewModel.fetchZones`），所以过期不等于空白。
     *
     * 12 小时：半天刷一次，运营方早晚调整了还车点最迟半天内跟上。图层是装饰性提示，
     * 最终仍以快趣判定为准（页面免责已写明），半天的新鲜度与它相称。
     */
    const val TTL_MS = 12L * 60 * 60 * 1000

    /**
     * 命中之后**多久以内不用再核对**（毫秒）。
     *
     * 30 分钟（2026-12-12 用户问「停车点有变更缓存也会跟着变吧」）：整库是快照，运营方加了
     * 或撤了点位，我们最多晚半小时跟上——命中仍**立刻画**（不等网络），只是顺手在后台拉一次，
     * 回来后原地换一层。比 TTL 短得多，是因为"画得快"和"数据新"可以同时要：
     * 先画旧的、再核对，用户既不用等，也不会看到半天前撤掉的点。
     */
    const val REFRESH_AFTER_MS = 30L * 60 * 1000

    /**
     * 最多留几个校区的库（超了丢最旧的）。
     *
     * 4 个：本校 + 隔壁师大 + 两个备用（运营方以后铺到第三所学校时不用改代码）。
     * 一个校区 53 个点 ≈ 56 KB，四份也就 200 KB 上下。
     */
    const val MAX_SITES = 4

    /** [entry] 是否还在新鲜期内。[now] 为当前时刻（epoch 毫秒）。 */
    fun isFresh(entry: ZoneCacheEntry, now: Long): Boolean =
        now - entry.fetchedAt < TTL_MS

    /** 命中之后还要不要再核对一次（[entry] 已经偏旧，见 [REFRESH_AFTER_MS]）。 */
    fun needsRefresh(entry: ZoneCacheEntry, now: Long): Boolean =
        now - entry.fetchedAt >= REFRESH_AFTER_MS

    /** 这个校区的整库；没有返回 null（校区名为空也回 null——没有键就没有命中）。 */
    fun bestForCampus(entries: List<ZoneCacheEntry>, campusName: String): ZoneCacheEntry? {
        if (campusName.isBlank()) return null
        return entries.filter { it.campusName == campusName }.maxByOrNull { it.fetchedAt }
    }

    /**
     * 写入一个校区的整库：同校区的旧条目被**替换**（整库是快照，不是增量），
     * 随后只保留最新的 [MAX_SITES] 个校区。
     */
    fun put(entries: List<ZoneCacheEntry>, entry: ZoneCacheEntry): List<ZoneCacheEntry> =
        (entries.filter { it.campusName != entry.campusName } + entry)
            .sortedByDescending { it.fetchedAt }
            .take(MAX_SITES)
}
