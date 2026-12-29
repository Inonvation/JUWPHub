package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.data.local.CampusNoticeDao
import edu.jxslu.schedule.data.local.CampusNoticeEntity
import edu.jxslu.schedule.data.net.AppHttp
import edu.jxslu.schedule.data.prefs.DisplayPrefsStore
import edu.jxslu.schedule.data.prefs.campusNoticeBaselineDone
import edu.jxslu.schedule.data.prefs.campusNoticeSources
import edu.jxslu.schedule.data.prefs.campusNoticeTodayReminder
import edu.jxslu.schedule.data.prefs.campusNoticeVisible
import edu.jxslu.schedule.data.prefs.campusNoticeBaselinedSources
import edu.jxslu.schedule.data.prefs.campusNoticeBodyVersion
import edu.jxslu.schedule.data.prefs.migrateCampusNoticeSources
import edu.jxslu.schedule.data.prefs.setCampusNoticeBodyVersion
import edu.jxslu.schedule.data.prefs.setCampusNoticeBaselinedSources
import edu.jxslu.schedule.data.prefs.setCampusNoticeBaselineDone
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
 * 校园通知的只读快照（DESIGN §4.53）。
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
 * 校园通知仓库（DESIGN §4.53）：抓学校官网栏目 → 落库 → 给页面和角标一份快照。
 *
 * - 只抓公开页面，免登录、无 cookie、无鉴权；每个来源只抓列表第一页（增量），
 *   同一文章 id 重复抓到走 IGNORE，不覆盖已抓到的正文、不改已读与提醒状态。
 * - 首次抓取基线：抓到之前先读 [DisplayPrefsStore.campusNoticeBaselineDone]，
 *   没建过基线就把这一批全部按已读写入，之后的新条目才是未读。
 * - 今日页提醒：只在基线之后、提醒开关开着、且本次确实有新条目时，把最新的新条目
 *   记一个 `promotedAt`；其它条目的 `promotedAt` 同时清掉，保证今日页只有一条。
 * - 前台节流 [refreshIfStale]：30 分钟内不重复请求；不做后台轮询。
 */
class CampusNoticeRepository(
    private val dao: CampusNoticeDao,
    private val prefs: DisplayPrefsStore,
    private val http: OkHttpClient = defaultHttp(),
    private val wallMillis: () -> Long = System::currentTimeMillis,
) {
    val snapshot: Flow<CampusNoticeSnapshot> = combine(
        dao.observeAll(),
        prefs.campusNoticeVisible,
        prefs.campusNoticeSources,
        prefs.campusNoticeTodayReminder,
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
        prefs.migrateCampusNoticeSources()
        if (!prefs.campusNoticeVisible.first()) return false
        val now = wallMillis()
        if (lastAttemptAt != 0L && now - lastAttemptAt < AUTO_REFRESH_INTERVAL_MILLIS) return false
        return refreshNow()
    }

    /** 抓取全部已勾选来源的列表第一页。任一来源成功即返回 true。 */
    suspend fun refreshNow(): Boolean = mutex.withLock {
        prefs.migrateCampusNoticeSources()
        ensureBodyParserVersion()
        if (!prefs.campusNoticeVisible.first()) return@withLock false
        val now = wallMillis()
        lastAttemptAt = now
        val sources = prefs.campusNoticeSources.first().mapNotNull(CampusNoticeRules::source)
        if (sources.isEmpty()) return@withLock false
        val baselineDone = prefs.campusNoticeBaselineDone()
        // 按来源记账的基线。**null = 这套逻辑第一次跑**：库里已有的通知一律标已读
        // （用户反馈「以前的通知不该亮角标」），并把库里出现过的来源记为已建基线。
        var baselined = prefs.campusNoticeBaselinedSources()
        if (baselined == null) {
            dao.markAllExistingRead(now)
            baselined = dao.distinctSourceIds().toSet()
            prefs.setCampusNoticeBaselinedSources(baselined)
        }
        val baselinedBefore = baselined
        val newlyBaselined = HashSet<String>()
        var anyOk = false
        val newKeys = ArrayList<String>()
        withContext(Dispatchers.IO) {
            for (source in sources) {
                val html = fetchText(source.listUrl) ?: continue
                val items = CampusNoticeRules.parseList(html, source.listUrl)
                if (items.isEmpty()) continue
                anyOk = true
                // 首次抓这个来源（或全局基线还没建）：这一批是历史存量，按已读写入。
                val firstForSource = !baselineDone || source.id !in baselinedBefore
                if (source.id !in baselinedBefore) newlyBaselined += source.id
                val rows = items.map { item ->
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
                        promotedAt = null,
                    )
                }
                val rowIds = dao.insert(rows)
                if (!firstForSource) {
                    rows.forEachIndexed { index, row ->
                        if (rowIds.getOrElse(index) { -1L } != -1L) newKeys += row.key
                    }
                }
            }
        }
        if (anyOk && !baselineDone) prefs.setCampusNoticeBaselineDone()
        if (anyOk && newlyBaselined.isNotEmpty()) {
            prefs.setCampusNoticeBaselinedSources(baselinedBefore + newlyBaselined)
        }
        if (anyOk && baselineDone) promoteIfNeeded(newKeys, now)
        anyOk
    }

    /** 首次打开详情才抓正文并缓存；已缓存直接返回。失败返回 null（页面给「在浏览器打开」）。 */
    suspend fun loadBody(key: String): String? {
        val row = dao.find(key) ?: return null
        // 学工处公示正文带姓名学号：只给标题 + 浏览器打开原页。
        if (!CampusNoticeRules.bodyAllowed(row.sourceId)) return null
        // 解析版本落后（改了 htmlToText）时，旧缓存正文不可信：清掉再重抓。
        ensureBodyParserVersion()
        val fresh = prefs.campusNoticeBodyVersion() == CampusNoticeRules.BODY_PARSER_VERSION
        if (fresh) dao.find(key)?.bodyText?.let { return it }
        val detail = withContext(Dispatchers.IO) { fetchDetail(row.url) } ?: return null
        dao.saveBody(key, detail.title ?: row.title, detail.bodyText, wallMillis())
        return detail.bodyText
    }

    /** 正文解析规则升级后清掉旧的缓存正文，并记下新版本；只做一次。 */
    private suspend fun ensureBodyParserVersion() {
        if (prefs.campusNoticeBodyVersion() == CampusNoticeRules.BODY_PARSER_VERSION) return
        dao.clearBodies()
        prefs.setCampusNoticeBodyVersion(CampusNoticeRules.BODY_PARSER_VERSION)
    }

    suspend fun markRead(key: String) {
        dao.markRead(key, wallMillis())
    }

    /** 按业务键取单条（详情页用；不走勾选来源过滤，取消勾选后仍能打开已跳转的这条）。 */
    suspend fun notice(key: String): CampusNotice? = dao.find(key)?.toDomain()

    /** 当前页签的「全部已读」：只清已勾选来源，未勾选的来源（列表里也不显示）不动。 */
    suspend fun markAllRead() {
        val ids = prefs.campusNoticeSources.first().toList()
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
        if (!prefs.campusNoticeTodayReminder.first()) return
        val newest = newKeys.mapNotNull { dao.find(it) }.maxByOrNull { it.publishedAt } ?: return
        dao.clearOtherPromoted(newest.key)
        dao.promote(newest.key, now)
    }

    private fun fetchText(url: String): String? = try {
        http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    } catch (e: Exception) {
        null
    }

    private fun fetchDetail(url: String): CampusNoticeRules.Detail? {
        if (!CampusNoticeRules.isOfficialUrl(url)) return null
        val html = fetchText(url) ?: return null
        return CampusNoticeRules.parseDetail(html)
    }

    private companion object {
        const val AUTO_REFRESH_INTERVAL_MILLIS = 30L * 60L * 1000L

        fun defaultHttp(): OkHttpClient = AppHttp.base.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
