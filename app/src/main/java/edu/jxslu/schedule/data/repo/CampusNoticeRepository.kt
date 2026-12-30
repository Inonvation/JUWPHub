package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.data.local.CampusNoticeDao
import edu.jxslu.schedule.data.local.CampusNoticeEntity
import edu.jxslu.schedule.data.net.AppHttp
import edu.jxslu.schedule.data.prefs.CampusNoticePrefs
import edu.jxslu.schedule.domain.CampusNotice
import edu.jxslu.schedule.domain.CampusNoticeRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 校园通知的只读快照（DESIGN §4.53.1）。
 *
 * [notices] 已经按「勾选来源」过滤过，所以 [unreadCount] 天然只算已勾选来源；
 * 显示开关关着时直接按 0 算——否则角标会亮着但页签已经隐藏、用户清不掉。
 */
data class CampusNoticeSnapshot(
    val visible: Boolean,
    val sources: Set<String>,
    val reminderEnabled: Boolean,
    val notices: List<CampusNotice>,
) {
    val unreadCount: Int = if (!visible) 0 else notices.count { it.unread }

    /** 今日页要显示的那条（未读且被提醒过）；24 小时窗口由 UI 按当前时刻判。 */
    val promoted: CampusNotice? = notices.firstOrNull { it.promotedAt != null && it.unread }
}

/**
 * 校园通知仓库（DESIGN §4.53.1）：抓学校官网栏目 → 落库 → 给页面和角标一份快照。
 *
 * - 只抓公开页面，免登录、无 cookie、无鉴权；每个来源只抓列表第一页（增量），
 *   同一文章 id 重复抓到走 IGNORE，不覆盖已抓到的正文、不改已读与提醒状态。
 * - 首次抓取基线按来源记账：没建过基线的来源，第一批按已读写入（理由见 [CampusNoticePrefs]）。
 * - 今日页提醒：只在基线之后、提醒开关开着、且本次确实有新条目时，把最新的新条目记 `promotedAt`；
 *   其它条目的 `promotedAt` 同时清掉，保证今日页只有一条。
 * - 保留期：每来源最多 [MAX_PER_SOURCE] 条、发布日期超过 [MAX_AGE_MILLIS] 的直接删——
 *   第三方缓存，删掉可重抓；用户数据（已读状态）只随条目一起走。
 * - 前台节流 [refreshIfStale]：30 分钟内不重复请求；不做后台轮询。
 * - [fetchText] 可注入，JVM 单测用假实现；生产走 [defaultFetcher]（OkHttp，8s 连接 / 20s 读）。
 */
class CampusNoticeRepository(
    private val dao: CampusNoticeDao,
    private val prefs: CampusNoticePrefs,
    private val fetchText: (String) -> String? = defaultFetcher(),
    private val wallMillis: () -> Long = System::currentTimeMillis,
) {
    val snapshot: Flow<CampusNoticeSnapshot> = combine(
        dao.observeAll(),
        prefs.visible,
        prefs.sources,
        prefs.reminder,
    ) { rows, visible, sources, reminderEnabled ->
        CampusNoticeSnapshot(
            visible = visible,
            sources = sources,
            reminderEnabled = reminderEnabled,
            notices = rows.filter { it.sourceId in sources }.map { it.toDomain() },
        )
    }

    private val mutex = Mutex()

    @Volatile
    private var lastAttemptAt = 0L

    /** 前台节流刷新：关闭显示、没有勾选来源、或 30 分钟内刚试过 → 直接返回 false。 */
    suspend fun refreshIfStale(): Boolean {
        prefs.migrateSources()
        if (!prefs.visible.first()) return false
        val now = wallMillis()
        if (lastAttemptAt != 0L && now - lastAttemptAt < AUTO_REFRESH_INTERVAL_MILLIS) return false
        return refreshNow()
    }

    /** 抓取全部已勾选来源的列表第一页。任一来源成功即返回 true。 */
    suspend fun refreshNow(): Boolean = mutex.withLock {
        prefs.migrateSources()
        ensureBodyParserVersion()
        if (!prefs.visible.first()) return@withLock false
        val now = wallMillis()
        lastAttemptAt = now
        val sources = prefs.sources.first().mapNotNull(CampusNoticeRules::source)
        if (sources.isEmpty()) return@withLock false
        val baselineDone = prefs.baselineDone()
        // 按来源记账的基线。**null = 这套逻辑第一次跑**：库里已有的通知一律标已读
        // （用户反馈「以前的通知不该亮角标」），并把库里出现过的来源记为已建基线。
        var baselined = prefs.baselinedSources()
        if (baselined == null) {
            dao.markAllExistingRead(now)
            baselined = dao.distinctSourceIds().toSet()
            prefs.setBaselinedSources(baselined)
        }
        val baselinedBefore = baselined
        val newlyBaselined = HashSet<String>()
        var anyOk = false
        val newKeys = ArrayList<String>()
        // 保留期外的旧条目（列表页首屏常挂着几年前的置顶通知）不落库：它们每轮都会被当成
        // 「新通知」以未读插入、紧接着被 pruneBefore 删掉，角标因此先亮后灭（2026-12-30 用户报
        // 「每次启动今日页公告角标闪一下」）。过滤口径与 pruneBefore 一致：publishedAt < cutoff 才删。
        val cutoff = now - MAX_AGE_MILLIS
        withContext(Dispatchers.IO) {
            for (source in sources) {
                val html = fetchText(source.listUrl) ?: continue
                val items = CampusNoticeRules.parseList(html, source.listUrl)
                if (items.isEmpty()) continue
                anyOk = true
                // 首次抓这个来源（或全局基线还没建）：这一批是历史存量，按已读写入。
                val firstForSource = !baselineDone || source.id !in baselinedBefore
                if (source.id !in baselinedBefore) newlyBaselined += source.id
                val rows = items.filter { it.publishedAt >= cutoff }.map { item ->
                    CampusNoticeEntity(
                        key = "${source.id}|${item.articleId}",
                        sourceId = source.id,
                        articleId = item.articleId,
                        title = item.title,
                        url = item.url,
                        publishedAt = item.publishedAt,
                        fetchedAt = now,
                        readAt = if (firstForSource) now else null,
                        bodyText = null,
                        bodyFetchedAt = null,
                        attachments = null,
                        imageCount = null,
                        promotedAt = null,
                    )
                }
                val rowIds = dao.insert(rows)
                if (!firstForSource) {
                    rows.forEachIndexed { index, row ->
                        if (rowIds.getOrElse(index) { -1L } != -1L) newKeys += row.key
                    }
                }
                dao.pruneSource(source.id, MAX_PER_SOURCE)
            }
            if (anyOk) dao.pruneBefore(now - MAX_AGE_MILLIS)
        }
        if (anyOk && !baselineDone) prefs.setBaselineDone()
        if (anyOk && newlyBaselined.isNotEmpty()) {
            prefs.setBaselinedSources(baselinedBefore + newlyBaselined)
        }
        if (anyOk && baselineDone) promoteIfNeeded(newKeys, now)
        anyOk
    }

    /** 首次打开详情才抓正文并缓存；已缓存直接返回。失败返回 null（页面给「在浏览器打开」）。 */
    suspend fun loadBody(key: String): String? {
        val row = dao.find(key) ?: return null
        // 学工处公示正文带姓名学号：只给标题 + 浏览器打开原页。
        if (!CampusNoticeRules.bodyAllowed(row.sourceId)) return null
        // 解析版本落后（改了 htmlToText / 附件解析）时，旧缓存正文不可信：清掉再重抓。
        ensureBodyParserVersion()
        val fresh = prefs.bodyVersion() == CampusNoticeRules.BODY_PARSER_VERSION
        if (fresh) dao.find(key)?.bodyText?.let { return it }
        val detail = withContext(Dispatchers.IO) { fetchDetail(row.url) } ?: return null
        dao.saveBody(
            key = key,
            title = detail.title ?: row.title,
            bodyText = detail.bodyText,
            attachments = CampusNoticeRules.encodeAttachments(detail.attachments),
            imageCount = detail.imageCount,
            now = wallMillis(),
        )
        return detail.bodyText
    }

    /** 当前已缓存的正文 + 附件列表占用的字节数（按 UTF-8 计；「清除缓存」显示当前有多少）。 */
    suspend fun bodyCacheBytes(): Long = dao.rowsWithBody().sumOf { row ->
        row.bodyText?.toByteArray()?.size?.toLong().orZero() +
            row.attachments?.toByteArray()?.size?.toLong().orZero()
    }

    /**
     * 清掉已缓存的正文 / 附件 / 图片数，保留条目与已读状态；下次打开详情重新抓。
     * 返回清掉了多少字节（给「已清除 X」的提示用）。
     */
    suspend fun clearBodyCache(): Long {
        val freed = bodyCacheBytes()
        dao.clearBodies()
        prefs.setBodyVersion(CampusNoticeRules.BODY_PARSER_VERSION)
        return freed
    }

    private fun Long?.orZero(): Long = this ?: 0L

    /** 正文解析规则升级后清掉旧的缓存正文，并记下新版本；只做一次。 */
    private suspend fun ensureBodyParserVersion() {
        if (prefs.bodyVersion() == CampusNoticeRules.BODY_PARSER_VERSION) return
        dao.clearBodies()
        prefs.setBodyVersion(CampusNoticeRules.BODY_PARSER_VERSION)
    }

    suspend fun markRead(key: String) {
        dao.markRead(key, wallMillis())
    }

    /** 按业务键取单条（详情页用；不走勾选来源过滤，取消勾选后仍能打开已跳转的这条）。 */
    suspend fun notice(key: String): CampusNotice? = dao.find(key)?.toDomain()

    /** 当前页签的「全部已读」：只清已勾选来源，未勾选的来源（列表里也不显示）不动。 */
    suspend fun markAllRead() {
        val ids = prefs.sources.first().toList()
        if (ids.isEmpty()) return
        dao.markAllRead(ids, wallMillis())
    }

    /** 用户点掉今日页那条提醒：标已读（行随之消失），不删数据。 */
    suspend fun dismissReminder(key: String) {
        dao.markRead(key, wallMillis())
        dao.clearPromoted(key)
    }

    private suspend fun promoteIfNeeded(newKeys: List<String>, now: Long) {
        if (newKeys.isEmpty()) return
        if (!prefs.reminder.first()) return
        val newest = newKeys.mapNotNull { dao.find(it) }.maxByOrNull { it.publishedAt } ?: return
        dao.clearOtherPromoted(newest.key)
        dao.promote(newest.key, now)
    }

    private fun fetchDetail(url: String): CampusNoticeRules.Detail? {
        if (!CampusNoticeRules.isOfficialUrl(url)) return null
        val html = fetchText(url) ?: return null
        return CampusNoticeRules.parseDetail(html, url)
    }

    companion object {
        private const val AUTO_REFRESH_INTERVAL_MILLIS = 30L * 60L * 1000L

        /** 每来源保留条数上限（保留期清理，见 DESIGN §4.53.1）。 */
        const val MAX_PER_SOURCE = 200

        /** 保留天数（按发布日期算）。 */
        const val MAX_AGE_MILLIS = 90L * 24L * 60L * 60L * 1000L

        private fun defaultFetcher(): (String) -> String? {
            val client: OkHttpClient = AppHttp.base.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
            return { url ->
                try {
                    client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                        if (!resp.isSuccessful) null else resp.body?.string()
                    }
                } catch (e: Exception) {
                    null
                }
            }
        }
    }
}
