package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.data.local.AnnouncementDao
import edu.jxslu.schedule.data.local.AnnouncementMetaEntity
import edu.jxslu.schedule.data.local.AnnouncementNoticeEntity
import edu.jxslu.schedule.data.local.AnnouncementReleaseEntity
import edu.jxslu.schedule.domain.Announcement
import edu.jxslu.schedule.domain.AnnouncementFeed
import edu.jxslu.schedule.domain.AnnouncementPopup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 公告仓库的合并语义：首次基线、只增不改已读、升级日志未读、弹窗队列、全部已读不删行。
 * DAO 用内存假实现（JVM 单测不能起 Room），真实 SQL 由迁移链与导出 schema 约束。
 */
class AnnouncementRepositoryTest {

    private class FakeDao : AnnouncementDao {
        val notices = LinkedHashMap<String, AnnouncementNoticeEntity>()
        val releases = LinkedHashMap<String, AnnouncementReleaseEntity>()
        val meta = mutableMapOf<String, String>()

        override fun observeNotices(): Flow<List<AnnouncementNoticeEntity>> = flowOf(notices.values.toList())
        override fun observeReleases(): Flow<List<AnnouncementReleaseEntity>> = flowOf(releases.values.toList())

        override suspend fun unreadNotices(): List<AnnouncementNoticeEntity> =
            notices.values.filter { it.readAt == null }.sortedWith(compareBy({ it.publishedAt }, { it.id }))

        override suspend fun unreadRelease(version: String): AnnouncementReleaseEntity? =
            releases[version]?.takeIf { it.readAt == null }

        override suspend fun releaseVersions(): List<String> = releases.keys.toList()
        override suspend fun releaseCount(): Int = releases.size
        override suspend fun noticeCount(): Int = notices.size

        override suspend fun insertNotices(rows: List<AnnouncementNoticeEntity>) {
            rows.forEach { notices.putIfAbsent(it.id, it) }
        }

        override suspend fun insertReleases(rows: List<AnnouncementReleaseEntity>) {
            rows.forEach { releases.putIfAbsent(it.version, it) }
        }

        override suspend fun meta(key: String): String? = meta[key]

        override suspend fun insertMeta(row: AnnouncementMetaEntity) {
            meta.putIfAbsent(row.key, row.value)
        }

        override suspend fun markNoticeRead(id: String, readAt: Long) {
            notices.computeIfPresent(id) { _, old -> if (old.readAt == null) old.copy(readAt = readAt) else old }
        }

        override suspend fun markReleaseRead(version: String, readAt: Long) {
            releases.computeIfPresent(version) { _, old -> if (old.readAt == null) old.copy(readAt = readAt) else old }
        }

        override suspend fun markAllNoticesRead(readAt: Long) {
            notices.replaceAll { _, old -> if (old.readAt == null) old.copy(readAt = readAt) else old }
        }

        override suspend fun markAllReleasesRead(readAt: Long) {
            releases.replaceAll { _, old -> if (old.readAt == null) old.copy(readAt = readAt) else old }
        }
    }

    private class MutableClient(var feed: AnnouncementFeed?) : AnnouncementClient() {
        override suspend fun fetchFeed(): AnnouncementFeed? = feed
    }

    private fun releaseFeed(vararg versions: String): AnnouncementFeed =
        Announcement.parseFeed(jsonFeed(versions.toList()))!!

    private fun jsonFeed(
        versions: List<String>,
        notices: String = "[]",
    ): String {
        val releases = versions.joinToString(",") { v ->
            """{"version":"$v","releasedAt":"2026-12-24","notes":"notes $v"}"""
        }
        return """{"schema":1,"notices":$notices,"releases":[$releases]}"""
    }

    private fun noticeJson(
        id: String,
        publishedAt: String,
        title: String = "标题 $id",
    ): String = """{"id":"$id","title":"$title","body":"**正文** $id","publishedAt":"$publishedAt","level":"normal"}"""

    @Test
    fun `第一次种子全部已读 - 之后升级新增版本未读 - 旧版本已读不变`() = runBlocking {
        val dao = FakeDao()
        AnnouncementRepository(dao) { jsonFeed(listOf("3.7.0", "3.8.0")) }.seedBundled(1000L)
        assertEquals(1000L, dao.releases["3.7.0"]!!.readAt)
        assertEquals(1000L, dao.releases["3.8.0"]!!.readAt)
        assertTrue(dao.meta.isEmpty())

        AnnouncementRepository(dao) { jsonFeed(listOf("3.7.0", "3.8.0", "3.9.0")) }.seedBundled(2000L)
        assertEquals(1000L, dao.releases["3.8.0"]!!.readAt)
        assertNull("升级新增的 3.9.0 应未读，供本次更新内容弹窗", dao.releases["3.9.0"]!!.readAt)
    }

    @Test
    fun `离线基线缺失 - 首次远端 feed 历史日志按已读基线 - 之后新版本未读`() = runBlocking {
        val dao = FakeDao()
        val repo = AnnouncementRepository(dao) { null }
        repo.applyFeed(releaseFeed("3.7.0", "3.8.0"), 100L)
        assertEquals(100L, dao.releases["3.7.0"]!!.readAt)
        assertEquals(100L, dao.releases["3.8.0"]!!.readAt)

        repo.applyFeed(releaseFeed("3.7.0", "3.8.0", "3.9.0"), 200L)
        assertEquals(100L, dao.releases["3.8.0"]!!.readAt)
        assertNull("基线之后新出现的版本才未读", dao.releases["3.9.0"]!!.readAt)
    }

    @Test
    fun `首次远端同步已有公告标为已读基线 - 之后新公告未读 - 已有已读不重置`() = runBlocking {
        val dao = FakeDao()
        val repo = AnnouncementRepository(dao) { null }
        val first = Announcement.parseFeed(
            jsonFeed(listOf("3.8.0"), """[${noticeJson("old", "2026-12-01T08:00:00+08:00")}]"""),
        )!!
        repo.applyFeed(first, 100L)
        assertEquals(100L, dao.notices["old"]!!.readAt)
        assertNotNull(dao.meta["notices_baseline_done"])

        val second = Announcement.parseFeed(
            jsonFeed(
                listOf("3.8.0"),
                """[${noticeJson("old", "2026-12-01T08:00:00+08:00")},${noticeJson("new", "2026-12-24T10:00:00+08:00")}]""",
            ),
        )!!
        repo.applyFeed(second, 200L)
        assertEquals(100L, dao.notices["old"]!!.readAt)
        assertNull("基线之后的新公告应未读", dao.notices["new"]!!.readAt)

        // 用户点已读后，同一 feed 再次同步（IGNORE）不改变已读状态、也不改正文
        repo.markRead("notice:new", 300L)
        assertEquals(300L, dao.notices["new"]!!.readAt)
        val edited = Announcement.parseFeed(
            jsonFeed(
                listOf("3.8.0"),
                """[${noticeJson("new", "2026-12-24T10:00:00+08:00", title = "被改的标题")}]""",
            ),
        )!!
        repo.applyFeed(edited, 400L)
        assertEquals(300L, dao.notices["new"]!!.readAt)
        assertEquals("标题 new", dao.notices["new"]!!.title)
    }

    @Test
    fun `首次成功 feed 没有公告也要记基线 - 第一条真正的新公告才未读`() = runBlocking {
        val dao = FakeDao()
        val repo = AnnouncementRepository(dao) { null }
        repo.applyFeed(Announcement.parseFeed(jsonFeed(emptyList()))!!, 100L)
        assertNotNull(dao.meta["notices_baseline_done"])
        val later = Announcement.parseFeed(
            jsonFeed(emptyList(), """[${noticeJson("first", "2026-12-24T10:00:00+08:00")}]"""),
        )!!
        repo.applyFeed(later, 200L)
        assertNull(dao.notices["first"]!!.readAt)
    }

    @Test
    fun `远端出现比当前更新的版本日志未读 - 已有版本忽略 - 已读不回退`() = runBlocking {
        val dao = FakeDao()
        AnnouncementRepository(dao) { jsonFeed(listOf("3.8.0")) }.seedBundled(1000L)
        val repo = AnnouncementRepository(dao) { null }
        repo.applyFeed(releaseFeed("3.8.0", "3.9.0"), 2000L)
        assertEquals(1000L, dao.releases["3.8.0"]!!.readAt)
        assertNull(dao.releases["3.9.0"]!!.readAt)

        repo.markRead("release:3.9.0", 3000L)
        repo.applyFeed(releaseFeed("3.8.0", "3.9.0"), 4000L)
        assertEquals(3000L, dao.releases["3.9.0"]!!.readAt)
    }

    @Test
    fun `冷启动弹窗队列 - 当前版本未读日志在第一 - 未读公告按旧到新`() = runBlocking {
        val dao = FakeDao()
        dao.insertReleases(
            listOf(
                AnnouncementReleaseEntity("3.9.0", "2026-12-26", "本次更新", readAt = null),
                AnnouncementReleaseEntity("3.8.0", "2026-12-24", "旧日志", readAt = 10L),
                AnnouncementReleaseEntity("3.10.0", "2027-01-01", "更高版本", readAt = null),
            ),
        )
        dao.insertNotices(
            listOf(
                AnnouncementNoticeEntity("b", "标题 B", "正文", 2_000L, "normal", null, null, null),
                AnnouncementNoticeEntity("read", "标题 R", "正文", 1_500L, "normal", null, null, 10L),
                AnnouncementNoticeEntity("a", "标题 A", "正文", 1_000L, "important", null, null, null),
            ),
        )
        val repo = AnnouncementRepository(dao) { null }
        val queue = repo.pendingPopups("3.9.0-debug")
        assertEquals(3, queue.size)
        assertTrue(queue.first() is AnnouncementPopup.Release)
        assertEquals("release:3.9.0", queue.first().key)
        assertEquals(listOf("notice:a", "notice:b"), queue.drop(1).map { it.key })
    }

    @Test
    fun `单条已读与全部已读只写 readAt - 公告和日志都保留`() = runBlocking {
        val dao = FakeDao()
        val repo = AnnouncementRepository(dao) { null }
        repo.applyFeed(
            Announcement.parseFeed(
                jsonFeed(
                    listOf("3.8.0"),
                    """[${noticeJson("n1", "2026-12-01T08:00:00+08:00")},${noticeJson("n2", "2026-12-02T08:00:00+08:00")}]""",
                ),
            )!!,
            100L,
        )
        dao.insertReleases(listOf(AnnouncementReleaseEntity("3.9.0", "2026-12-26", "日志", readAt = null)))
        dao.markNoticeRead("n1", 100L)
        dao.insertNotices(
            listOf(
                AnnouncementNoticeEntity("n3", "标题 n3", "正文", 3_000L, "normal", null, null, null),
            ),
        )
        repo.markRead("notice:n3", 500L)
        assertEquals(500L, dao.notices["n3"]!!.readAt)
        assertNotNull(dao.notices["n3"])

        repo.markAllRead(600L)
        assertTrue(dao.notices.values.all { it.readAt != null })
        assertTrue(dao.releases.values.all { it.readAt != null })
        assertEquals(600L, dao.releases["3.9.0"]!!.readAt)
        assertEquals(3, dao.notices.size) // 3 条公告仍在
        assertEquals(2, dao.releases.size) // feed 的 3.8.0 与手插的 3.9.0 都还在
    }

    @Test
    fun `冷启动弹窗 - 当前版本日志在前 - 我知道了逐条确认 - 返回不标已读`() = runBlocking {
        val dao = FakeDao()
        dao.insertMeta(AnnouncementMetaEntity("notices_baseline_done", "1"))
        dao.insertNotices(
            listOf(
                AnnouncementNoticeEntity("old", "旧公告", "正文", 1_000L, "normal", null, null, null),
                AnnouncementNoticeEntity("new", "新公告", "正文", 2_000L, "important", null, null, null),
                AnnouncementNoticeEntity("read", "已读公告", "正文", 3_000L, "normal", null, null, 50L),
            ),
        )
        dao.insertReleases(
            listOf(
                AnnouncementReleaseEntity("3.9.0", "2026-12-26", "本次更新", readAt = null),
                AnnouncementReleaseEntity("3.10.0", "2027-01-01", "更高版本", readAt = null),
            ),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val center = AnnouncementCenter(
            scope = scope,
            repository = AnnouncementRepository(dao) { null },
            client = MutableClient(null),
            currentVersionName = "3.9.0-debug",
            wallMillis = { 5_000L },
            elapsedMillis = { 10_000L },
        )
        center.onForeground()
        val first = center.popupState.value!!
        assertEquals("release:3.9.0", first.current.key)
        assertEquals(1, first.index + 1)
        assertEquals(3, first.total) // 当前版本日志 + 两条未读公告；更高版本日志不弹

        // 返回 / 点外：关闭本次队列，第一条仍未读
        center.dismissPopupsForSession()
        assertNull(center.popupState.value)
        assertNull(dao.releases["3.9.0"]!!.readAt)

        // 新的一次冷启动（新 center 共享同一个库）：重新组装完整队列
        val center2 = AnnouncementCenter(
            scope = scope,
            repository = AnnouncementRepository(dao) { null },
            client = MutableClient(null),
            currentVersionName = "3.9.0-debug",
            wallMillis = { 6_000L },
            elapsedMillis = { 10_000L },
        )
        center2.onForeground()
        assertEquals(3, center2.popupState.value!!.total)
        assertEquals("release:3.9.0", center2.popupState.value!!.current.key)
        center2.acknowledgePopup("release:3.9.0")
        assertEquals(6_000L, dao.releases["3.9.0"]!!.readAt)
        assertEquals("notice:old", center2.popupState.value!!.current.key)
        assertEquals(2, center2.popupState.value!!.index + 1)
        assertEquals(3, center2.popupState.value!!.total)

        center2.acknowledgePopup("notice:old")
        assertEquals("notice:new", center2.popupState.value!!.current.key)
        center2.acknowledgePopup("notice:new")
        assertNull(center2.popupState.value)
        assertEquals(6_000L, dao.notices["old"]!!.readAt)
        assertEquals(6_000L, dao.notices["new"]!!.readAt)
        assertNull(dao.releases["3.10.0"]!!.readAt) // 更高版本未读保留，仍不弹
        scope.cancel()
    }

    @Test
    fun `同一次运行后续新公告只入库不弹窗 - 下次冷启动才弹`() = runBlocking {
        val dao = FakeDao()
        dao.insertMeta(AnnouncementMetaEntity("notices_baseline_done", "1"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val client = MutableClient(Announcement.parseFeed(jsonFeed(emptyList()))!!)
        var now = 10_000L
        val center = AnnouncementCenter(
            scope = scope,
            repository = AnnouncementRepository(dao) { null },
            client = client,
            currentVersionName = "3.8.0-debug",
            wallMillis = { now },
            elapsedMillis = { now },
        )
        center.onForeground()
        assertNull(center.popupState.value)

        // 同一次运行里，10 分钟后回前台拉到一条新公告：入库未读、角标会亮，但不弹窗
        client.feed = Announcement.parseFeed(
            jsonFeed(emptyList(), """[${noticeJson("late", "2026-12-25T10:00:00+08:00")}]"""),
        )!!
        now += 11 * 60 * 1000L
        center.onForeground()
        assertNull(dao.notices["late"]!!.readAt)
        assertNull("同一次运行不打断用户", center.popupState.value)
        scope.cancel()

        // 新进程 / 新 center 冷启动：未读公告进入弹窗队列
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val center2 = AnnouncementCenter(
            scope = scope2,
            repository = AnnouncementRepository(dao) { null },
            client = MutableClient(client.feed),
            currentVersionName = "3.8.0-debug",
            wallMillis = { now },
            elapsedMillis = { now },
        )
        center2.onForeground()
        assertEquals("notice:late", center2.popupState.value!!.current.key)
        scope2.cancel()
    }

    @Test
    fun `手动刷新成功更新本地但不弹窗 - 失败不影响本地与已读`() = runBlocking {
        val dao = FakeDao()
        dao.insertMeta(AnnouncementMetaEntity("notices_baseline_done", "1"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val client = MutableClient(Announcement.parseFeed(jsonFeed(emptyList()))!!)
        val center = AnnouncementCenter(
            scope = scope,
            repository = AnnouncementRepository(dao) { null },
            client = client,
            currentVersionName = "3.8.0-debug",
            wallMillis = { 7_000L },
            elapsedMillis = { 10_000L },
        )
        client.feed = Announcement.parseFeed(
            jsonFeed(emptyList(), """[${noticeJson("manual", "2026-12-25T10:00:00+08:00")}]"""),
        )!!
        assertTrue(center.refreshNow())
        assertNull(dao.notices["manual"]!!.readAt)
        assertNull("手动刷新不弹窗", center.popupState.value)

        client.feed = null
        assertTrue(!center.refreshNow())
        assertEquals("本地历史仍在", 1, dao.notices.size)
        scope.cancel()
    }

    @Test
    fun `旧库日志带免责声明 - 快照与弹窗读出时都过滤 - 原表内容不改`() = runBlocking {
        val footer = "非江西水利电力大学官方应用，学生自用学习项目。登录教务与调用第三方接口存在账号风险，使用后果自负。"
        val stored = "更新内容：\n\n- 新增功能\n\n---\n\n$footer"
        val dao = FakeDao()
        dao.insertReleases(
            listOf(AnnouncementReleaseEntity("3.8.0", "2026-12-24", stored, readAt = null)),
        )
        val repo = AnnouncementRepository(dao) { null }

        val release = repo.snapshot.first().releases.single()
        assertEquals("更新内容：\n\n- 新增功能", release.notes)
        assertFalse(release.notes.contains("非江西水利电力大学官方应用"))

        val popup = repo.pendingPopups("3.8.0-debug").single() as AnnouncementPopup.Release
        assertEquals("更新内容：\n\n- 新增功能", popup.release.notes)

        // 只在读出时过滤，不改已落库正文（只增不删、IGNORE 保留原文的约定不变）
        assertEquals(stored, dao.releases["3.8.0"]!!.notes)
    }
}
