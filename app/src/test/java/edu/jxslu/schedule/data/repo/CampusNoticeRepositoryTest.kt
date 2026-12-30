package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.data.local.CampusNoticeDao
import edu.jxslu.schedule.data.local.CampusNoticeEntity
import edu.jxslu.schedule.data.prefs.CampusNoticePrefs
import edu.jxslu.schedule.domain.CampusNoticeRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校园通知仓库的分支语义：按来源建基线、旧通知不计未读、提醒只留一条、解析版本清缓存、
 * 保留期清理、正文 / 附件缓存、全部已读只清勾选来源。DAO 用内存假实现（JVM 单测不能起 Room），
 * 网络用注入的 `fetchText` 假实现，偏好用 [FakePrefs]。
 */
class CampusNoticeRepositoryTest {

    private val jwUrl = "https://jw.juwp.edu.cn/xxgk/tzgg.htm"
    private val yjsUrl = "https://yjs.juwp.edu.cn/index/tzgg.htm"
    private val detailUrl = "https://jw.juwp.edu.cn/info/1040/11106.htm"

    private class FakeDao : CampusNoticeDao {
        val rows = LinkedHashMap<String, CampusNoticeEntity>()
        private val state = MutableStateFlow<List<CampusNoticeEntity>>(emptyList())
        var clearBodiesCalls = 0
        var markAllExistingReadCalls = 0

        private fun publish() {
            state.value = rows.values.toList()
        }

        private fun mapAll(f: (CampusNoticeEntity) -> CampusNoticeEntity) {
            rows.keys.toList().forEach { key -> rows[key] = f(rows.getValue(key)) }
            publish()
        }

        override fun observeAll(): Flow<List<CampusNoticeEntity>> = state

        override suspend fun find(key: String): CampusNoticeEntity? = rows[key]

        override suspend fun insert(rows: List<CampusNoticeEntity>): List<Long> = rows.map { row ->
            if (this.rows.containsKey(row.key)) {
                -1L
            } else {
                this.rows[row.key] = row
                1L
            }
        }.also { publish() }

        override suspend fun markRead(key: String, readAt: Long) {
            rows[key]?.let { if (it.readAt == null) rows[key] = it.copy(readAt = readAt) }
            publish()
        }

        override suspend fun markAllRead(sourceIds: List<String>, readAt: Long) {
            mapAll { row ->
                if (row.sourceId in sourceIds && row.readAt == null) row.copy(readAt = readAt) else row
            }
        }

        override suspend fun saveBody(
            key: String,
            title: String,
            bodyText: String,
            attachments: String,
            imageCount: Int,
            now: Long,
        ) {
            rows[key]?.let {
                rows[key] = it.copy(
                    title = title,
                    bodyText = bodyText,
                    attachments = attachments,
                    imageCount = imageCount,
                    bodyFetchedAt = now,
                )
            }
            publish()
        }

        override suspend fun clearOtherPromoted(key: String) {
            mapAll { row ->
                if (row.promotedAt != null && row.key != key) row.copy(promotedAt = null) else row
            }
        }

        override suspend fun promote(key: String, now: Long) {
            rows[key]?.let { rows[key] = it.copy(promotedAt = now) }
            publish()
        }

        override suspend fun clearPromoted(key: String) {
            rows[key]?.let { rows[key] = it.copy(promotedAt = null) }
            publish()
        }

        override suspend fun distinctSourceIds(): List<String> = rows.values.map { it.sourceId }.distinct()

        override suspend fun markAllExistingRead(now: Long) {
            markAllExistingReadCalls++
            mapAll { row -> if (row.readAt == null) row.copy(readAt = now) else row }
        }

        override suspend fun clearBodies() {
            clearBodiesCalls++
            mapAll { it.copy(bodyText = null, bodyFetchedAt = null, attachments = null, imageCount = null) }
        }

        override suspend fun pruneSource(sourceId: String, keep: Int) {
            val keepKeys = rows.values.filter { it.sourceId == sourceId }
                .sortedWith(compareByDescending<CampusNoticeEntity> { it.publishedAt }.thenByDescending { it.key })
                .take(keep)
                .map { it.key }
                .toSet()
            rows.keys.filter { rows.getValue(it).sourceId == sourceId && it !in keepKeys }.forEach { rows.remove(it) }
            publish()
        }

        override suspend fun pruneBefore(cutoff: Long) {
            rows.keys.filter { rows.getValue(it).publishedAt < cutoff }.forEach { rows.remove(it) }
            publish()
        }

        override suspend fun rowsWithBody(): List<CampusNoticeEntity> =
            rows.values.filter { it.bodyText != null }
    }

    private class FakePrefs : CampusNoticePrefs {
        override val visible = MutableStateFlow(true)
        override val sources = MutableStateFlow(CampusNoticeRules.DEFAULT_SOURCE_IDS)
        override val reminder = MutableStateFlow(false)
        var baselineDoneFlag = false
        var baselined: Set<String>? = null
        var bodyVersionValue = CampusNoticeRules.BODY_PARSER_VERSION
        var migrated = false

        override suspend fun migrateSources() {
            migrated = true
        }

        override suspend fun baselineDone(): Boolean = baselineDoneFlag
        override suspend fun setBaselineDone() {
            baselineDoneFlag = true
        }

        override suspend fun baselinedSources(): Set<String>? = baselined
        override suspend fun setBaselinedSources(ids: Set<String>) {
            baselined = ids
        }

        override suspend fun bodyVersion(): Int = bodyVersionValue
        override suspend fun setBodyVersion(version: Int) {
            bodyVersionValue = version
        }
    }

    private fun listHtml(vararg items: Pair<String, String>): String = items.joinToString("\n") { (id, title) ->
        """<li><a href="../info/1040/$id.htm">$title</a>[2026年12月29日]</li>"""
    }

    private fun row(
        key: String,
        sourceId: String = "jw_tzgg",
        articleId: String = key.substringAfter('|'),
        title: String = "标题",
        publishedAt: Long = NOW,
        readAt: Long? = null,
        bodyText: String? = null,
    ) = CampusNoticeEntity(
        key = key,
        sourceId = sourceId,
        articleId = articleId,
        title = title,
        url = "https://jw.juwp.edu.cn/info/$articleId.htm",
        publishedAt = publishedAt,
        fetchedAt = NOW,
        readAt = readAt,
        bodyText = bodyText,
        bodyFetchedAt = null,
        attachments = null,
        imageCount = null,
        promotedAt = null,
    )

    @Test
    fun `first refresh is baseline - everything read and source recorded`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        val pages = mapOf(jwUrl to listHtml("11106" to "通知A", "11066" to "通知B"))
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { pages[it] }, wallMillis = { NOW })

        assertTrue(repo.refreshNow())
        assertEquals(2, dao.rows.size)
        assertTrue(dao.rows.values.all { it.readAt == NOW })
        assertTrue(prefs.baselineDoneFlag)
        assertEquals(setOf("jw_tzgg"), prefs.baselined)
        assertEquals(CampusNoticeRules.BODY_PARSER_VERSION, prefs.bodyVersionValue)
        assertTrue(prefs.migrated)
    }

    @Test
    fun `new item after baseline is unread and reminder promotes the newest`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = setOf("jw_tzgg")
        prefs.reminder.value = true
        dao.rows["jw_tzgg|1040/11066"] = row("jw_tzgg|1040/11066", publishedAt = NOW - DAY, readAt = NOW - DAY)
        val pages = mapOf(jwUrl to listHtml("11106" to "通知A", "11066" to "通知B"))
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { pages[it] }, wallMillis = { NOW })

        assertTrue(repo.refreshNow())
        val fresh = dao.rows.getValue("jw_tzgg|1040/11106")
        assertNull(fresh.readAt)
        assertEquals(NOW, fresh.promotedAt)
        // 已存在的那条（IGNORE 不覆盖）不算新条目，不会被提醒
        assertNull(dao.rows.getValue("jw_tzgg|1040/11066").promotedAt)
    }

    @Test
    fun `first fetch of a newly added source is baseline - old items stay read`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = setOf("jw_tzgg")
        prefs.sources.value = setOf("jw_tzgg", "yjs_tzgg")
        val pages = mapOf(
            jwUrl to listHtml("11066" to "旧通知"),
            yjsUrl to listHtml("11393" to "研究生旧通知"),
        )
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { pages[it] }, wallMillis = { NOW })

        assertTrue(repo.refreshNow())
        val yjs = dao.rows.getValue("yjs_tzgg|1040/11393")
        assertEquals(NOW, yjs.readAt)
        assertEquals(setOf("jw_tzgg", "yjs_tzgg"), prefs.baselined)
    }

    @Test
    fun `legacy null baseline marks existing unread rows read once`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = null
        dao.rows["jw_tzgg|1040/11066"] = row("jw_tzgg|1040/11066", publishedAt = NOW - DAY)
        val pages = mapOf(jwUrl to listHtml("11066" to "旧通知"))
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { pages[it] }, wallMillis = { NOW })

        repo.refreshNow()
        assertEquals(1, dao.markAllExistingReadCalls)
        assertNotNull(dao.rows.getValue("jw_tzgg|1040/11066").readAt)
        assertEquals(setOf("jw_tzgg"), prefs.baselined)
    }

    @Test
    fun `parser version bump clears cached bodies and records the version`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = setOf("jw_tzgg")
        prefs.bodyVersionValue = 0
        dao.rows["jw_tzgg|1040/11066"] = row("jw_tzgg|1040/11066", bodyText = "旧正文")
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { null }, wallMillis = { NOW })

        repo.refreshNow()
        assertEquals(1, dao.clearBodiesCalls)
        assertNull(dao.rows.getValue("jw_tzgg|1040/11066").bodyText)
        assertEquals(CampusNoticeRules.BODY_PARSER_VERSION, prefs.bodyVersionValue)
    }

    @Test
    fun `loadBody caches text attachments and image count`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = setOf("jw_tzgg")
        dao.rows["jw_tzgg|1040/11106"] = row("jw_tzgg|1040/11106", title = "列表标题")
        val detailHtml = """
            <h1 class="c-title">完整标题</h1>
            <div class="v_news_content">
            <p>正文第一段</p>
            <p><img src="/__local/a.jpg"></p>
            <p><a href="/__local/list.xlsx">附件：名单</a></p>
            </div>
        """.trimIndent()
        var fetches = 0
        val repo = CampusNoticeRepository(
            dao,
            prefs,
            fetchText = { url ->
                fetches++
                if (url == detailUrl) detailHtml else null
            },
            wallMillis = { NOW },
        )

        assertTrue(repo.loadBody("jw_tzgg|1040/11106")!!.startsWith("正文第一段"))
        val saved = dao.rows.getValue("jw_tzgg|1040/11106")
        assertEquals("完整标题", saved.title)
        assertEquals(1, saved.imageCount)
        assertEquals(
            listOf("附件：名单" to "https://jw.juwp.edu.cn/__local/list.xlsx"),
            CampusNoticeRules.decodeAttachments(saved.attachments).map { it.name to it.url },
        )
        // 第二次读缓存，不再发请求
        repo.loadBody("jw_tzgg|1040/11106")
        assertEquals(1, fetches)
    }

    @Test
    fun `loadBody refuses sources marked title only`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        dao.rows["xsgzc_wsgs|1102/34104"] = row(
            "xsgzc_wsgs|1102/34104",
            sourceId = "xsgzc_wsgs",
            readAt = NOW,
        )
        var fetches = 0
        val repo = CampusNoticeRepository(
            dao,
            prefs,
            fetchText = { fetches++; "<div class=\"v_news_content\"><p>x</p></div>" },
            wallMillis = { NOW },
        )

        assertNull(repo.loadBody("xsgzc_wsgs|1102/34104"))
        assertEquals(0, fetches)
    }

    @Test
    fun `refresh prunes to per source cap and 90 day window`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = setOf("jw_tzgg")
        // 199 条历史 + 1 条 100 天前的（会被 90 天窗口删掉）
        for (i in 1..199) {
            val key = "jw_tzgg|1040/${10000 + i}"
            dao.rows[key] = row(key, publishedAt = NOW - i * DAY)
        }
        dao.rows["jw_tzgg|1040/1"] = row("jw_tzgg|1040/1", publishedAt = NOW - 100 * DAY)
        val pages = mapOf(jwUrl to listHtml("11106" to "新通知"))
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { pages[it] }, wallMillis = { NOW })

        repo.refreshNow()
        assertTrue(dao.rows.size <= CampusNoticeRepository.MAX_PER_SOURCE)
        assertTrue(dao.rows.values.none { it.publishedAt < NOW - CampusNoticeRepository.MAX_AGE_MILLIS })
        assertTrue(dao.rows.containsKey("jw_tzgg|1040/11106"))
    }

    @Test
    fun `refresh skips items outside retention window instead of inserting unread then pruning`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = setOf("jw_tzgg")
        prefs.reminder.value = true
        // 列表页首屏挂着的老通知（超过 90 天保留期）：不能当「新通知」以未读插入，
        // 否则会先亮角标、随即被 pruneBefore 删掉（2026-12-30 用户报的启动角标闪现）。
        val pages = mapOf(
            jwUrl to """
                <li><a href="../info/1040/11106.htm">新通知</a>[2026年12月29日]</li>
                <li><a href="../info/1040/8456.htm">老通知</a>[2026年01月29日]</li>
            """.trimIndent(),
        )
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { pages[it] }, wallMillis = { NOW })

        assertTrue(repo.refreshNow())
        assertTrue(dao.rows.containsKey("jw_tzgg|1040/11106"))
        assertFalse(dao.rows.containsKey("jw_tzgg|1040/8456"))
        // 只留下真正的新通知，未读恰好 1 条且被提醒；老通知从未进库
        assertEquals(1, dao.rows.values.count { it.readAt == null })
        assertEquals(NOW, dao.rows.getValue("jw_tzgg|1040/11106").promotedAt)
    }

    @Test
    fun `refreshIfStale throttles within thirty minutes`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.sources.value = setOf("jw_tzgg")
        var fetches = 0
        val pages = mapOf(jwUrl to listHtml("11106" to "通知A"))
        val repo = CampusNoticeRepository(
            dao,
            prefs,
            fetchText = { fetches++; pages[it] },
            wallMillis = { NOW },
        )

        assertTrue(repo.refreshIfStale())
        assertFalse(repo.refreshIfStale())
        assertEquals(1, fetches)
    }

    @Test
    fun `markAllRead only touches selected sources and dismiss hides the reminder`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        prefs.baselineDoneFlag = true
        prefs.baselined = setOf("jw_tzgg", "yjs_tzgg")
        prefs.sources.value = setOf("jw_tzgg")
        dao.rows["jw_tzgg|1040/11106"] = row("jw_tzgg|1040/11106", publishedAt = NOW - DAY)
        dao.rows["yjs_tzgg|1040/11393"] = row("yjs_tzgg|1040/11393", sourceId = "yjs_tzgg", publishedAt = NOW - DAY)
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { null }, wallMillis = { NOW })

        repo.markAllRead()
        assertNotNull(dao.rows.getValue("jw_tzgg|1040/11106").readAt)
        assertNull(dao.rows.getValue("yjs_tzgg|1040/11393").readAt)

        repo.dismissReminder("jw_tzgg|1040/11106")
        assertNull(dao.rows.getValue("jw_tzgg|1040/11106").promotedAt)
    }

    @Test
    fun `body cache bytes reports current size and clear returns freed bytes`() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        dao.rows["jw_tzgg|1040/11106"] = row("jw_tzgg|1040/11106", bodyText = "正文一").let {
            it.copy(attachments = "附件\thttps://jw.juwp.edu.cn/__local/a.xlsx")
        }
        dao.rows["jw_tzgg|1040/11066"] = row("jw_tzgg|1040/11066") // 没有正文缓存
        val repo = CampusNoticeRepository(dao, prefs, fetchText = { null }, wallMillis = { NOW })

        val before = repo.bodyCacheBytes()
        val expected = "正文一".toByteArray().size.toLong() +
            "附件\thttps://jw.juwp.edu.cn/__local/a.xlsx".toByteArray().size.toLong()
        assertEquals(expected, before)

        val freed = repo.clearBodyCache()
        assertEquals(before, freed)
        assertEquals(0L, repo.bodyCacheBytes())
        // 条目与已读状态保留，只有正文缓存被清
        assertNotNull(dao.rows["jw_tzgg|1040/11106"])
        assertNull(dao.rows.getValue("jw_tzgg|1040/11106").bodyText)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val DAY = 24L * 60L * 60L * 1000L
    }
}
