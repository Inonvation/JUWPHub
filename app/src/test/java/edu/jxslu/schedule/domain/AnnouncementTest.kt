package edu.jxslu.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 公告与版本日志纯逻辑：feed 解析、排序、链接白名单、冷启动弹窗队列。 */
class AnnouncementTest {

    private val validFeed = """
        {
          "schema": 1,
          "notices": [
            {
              "id": "old-notice",
              "title": "旧公告",
              "body": "正文 **Markdown**",
              "publishedAt": "2026-12-01T08:00:00+08:00",
              "level": "normal",
              "linkLabel": "查看仓库",
              "linkUrl": "https://github.com/Inonvation/JUWPHub"
            },
            {
              "id": "new-notice",
              "title": "新公告",
              "body": "- 一条\n- 两条",
              "publishedAt": "2026-12-24T10:00:00+08:00",
              "level": "important",
              "linkLabel": "",
              "linkUrl": ""
            }
          ],
          "releases": [
            {"version": "3.8.0", "releasedAt": "2026-12-24", "notes": "## 更新\n- 新功能"},
            {"version": "3.10.0", "releasedAt": "2026-12-30", "notes": "比 3.8.0 新"},
            {"version": "3.9.0", "releasedAt": "2026-12-26", "notes": "中间版本"},
            {"version": "0.1.0", "releasedAt": "2026-09-18", "notes": "最初版本"}
          ],
          "futureField": true
        }
    """.trimIndent()

    @Test
    fun `解析完整 feed - 公告最新在前且版本按数字从新到旧`() {
        val feed = Announcement.parseFeed(validFeed)!!
        assertEquals(listOf("new-notice", "old-notice"), feed.notices.map { it.id })
        assertEquals(listOf("3.10.0", "3.9.0", "3.8.0", "0.1.0"), feed.releases.map { it.version })
        val old = feed.notices.last()
        assertEquals(NoticeLevel.Normal, old.level)
        assertEquals("查看仓库", old.linkLabel)
        assertEquals("https://github.com/Inonvation/JUWPHub", old.linkUrl)
        assertEquals("正文 **Markdown**", old.body)
        val new = feed.notices.first()
        assertEquals(NoticeLevel.Important, new.level)
        assertNull(new.linkLabel)
        assertNull(new.linkUrl)
        assertEquals("## 更新\n- 新功能", feed.releases.first { it.version == "3.8.0" }.notes)
    }

    @Test
    fun `坏 json、错 schema 与超长文件整份拒绝`() {
        assertNull(Announcement.parseFeed("not json"))
        assertNull(Announcement.parseFeed("""{"schema":2,"notices":[],"releases":[]}"""))
        assertNull(Announcement.parseFeed("""{"notices":[],"releases":[]}"""))
        assertNull(Announcement.parseFeed("x".repeat(2_000_001)))
    }

    @Test
    fun `单条脏数据丢弃 - 重复 id 与版本只留第一条`() {
        val feed = Announcement.parseFeed(
            """
            {"schema":1,
             "notices":[
               {"id":"good","title":"标题","body":"正文","publishedAt":"2026-12-24T10:00:00+08:00","level":"normal"},
               {"id":"good","title":"重复 id 应丢弃","body":"正文","publishedAt":"2026-12-25T10:00:00+08:00","level":"normal"},
               {"id":"","title":"空 id","body":"正文","publishedAt":"2026-12-24T10:00:00+08:00","level":"normal"},
               {"id":"no-title","title":"  ","body":"正文","publishedAt":"2026-12-24T10:00:00+08:00","level":"normal"},
               {"id":"no-body","title":"无正文","body":"   ","publishedAt":"2026-12-24T10:00:00+08:00","level":"normal"},
               {"id":"bad-time","title":"时间无时区","body":"正文","publishedAt":"2026-12-24T10:00:00","level":"normal"},
               {"id":"bad-level","title":"未知级别","body":"正文","publishedAt":"2026-12-24T10:00:00+08:00","level":"fatal"},
               {"id":"bad-link","title":"错链接只丢链接","body":"正文","publishedAt":"2026-12-24T10:00:00+08:00","level":"normal","linkLabel":"点我","linkUrl":"https://evil.example/x"}
             ],
             "releases":[
               {"version":"3.8.0","releasedAt":"2026-12-24","notes":"第一条"},
               {"version":"3.8.0","releasedAt":"2026-12-25","notes":"重复应丢弃"},
               {"version":"v3.9.0","releasedAt":"2026-12-26","notes":"版本号不合规"},
               {"version":"3.9.1","releasedAt":"2026/12/26","notes":"日期不合规"},
               {"version":"3.9.2","releasedAt":"2026-12-26","notes":"  "}
             ]}
            """.trimIndent(),
        )!!
        assertEquals(listOf("good", "bad-link"), feed.notices.map { it.id })
        assertEquals("标题", feed.notices.first().title)
        assertNull(feed.notices.first { it.id == "bad-link" }.linkLabel)
        assertNull(feed.notices.first { it.id == "bad-link" }.linkUrl)
        assertEquals(listOf("3.8.0"), feed.releases.map { it.version })
        assertEquals("第一条", feed.releases.single().notes)
    }

    @Test
    fun `脏的首条不占用 id 或版本 - 后面的合法条目仍接收`() {
        val feed = Announcement.parseFeed(
            """
            {"schema":1,
             "notices":[
               {"id":"same","title":"","body":"正文","publishedAt":"2026-12-24T10:00:00+08:00","level":"normal"},
               {"id":"same","title":"有效标题","body":"正文","publishedAt":"2026-12-24T10:00:00+08:00","level":"normal"}
             ],
             "releases":[
               {"version":"3.8.0","releasedAt":"bad","notes":"坏日期"},
               {"version":"3.8.0","releasedAt":"2026-12-24","notes":"有效日志"}
             ]}
            """.trimIndent(),
        )!!
        assertEquals(1, feed.notices.size)
        assertEquals("有效标题", feed.notices.single().title)
        assertEquals(1, feed.releases.size)
        assertEquals("有效日志", feed.releases.single().notes)
    }

    @Test
    fun `链接白名单 - 只放行项目仓库及其子路径的 https`() {
        assertEquals(
            "https://github.com/Inonvation/JUWPHub/releases/tag/3.8.0",
            AnnouncementLinks.sanitize("https://github.com/Inonvation/JUWPHub/releases/tag/3.8.0"),
        )
        assertEquals(
            "https://github.com/Inonvation/JUWPHub",
            AnnouncementLinks.sanitize("  https://github.com/Inonvation/JUWPHub  "),
        )
        assertNull(AnnouncementLinks.sanitize(null))
        assertNull(AnnouncementLinks.sanitize(""))
        assertNull(AnnouncementLinks.sanitize("javascript:alert(1)"))
        assertNull(AnnouncementLinks.sanitize("http://github.com/Inonvation/JUWPHub"))
        assertNull(AnnouncementLinks.sanitize("https://evil.example/Inonvation/JUWPHub"))
        assertNull(AnnouncementLinks.sanitize("https://github.com.evil.example/Inonvation/JUWPHub"))
        assertNull(AnnouncementLinks.sanitize("https://user@github.com/Inonvation/JUWPHub"))
        assertNull(AnnouncementLinks.sanitize("https://github.com/other/repo"))
        assertNull(AnnouncementLinks.sanitize("https://github.com/Inonvation/JUWPHub/../other"))
        assertNull(
            "百分号编码点段按解码后路径判定",
            AnnouncementLinks.sanitize("https://github.com/Inonvation/JUWPHub/%2e%2e/%2e%2e/foo"),
        )
        assertNull(
            "编码斜杠也不能绕过点段检查",
            AnnouncementLinks.sanitize("https://github.com/Inonvation/JUWPHub/%2e%2e%2fother"),
        )
        assertNull(
            "反斜杠按路径分隔符处理",
            AnnouncementLinks.sanitize("https://github.com/Inonvation/JUWPHub/sub%5c..%5cother"),
        )
        assertNull(AnnouncementLinks.sanitize("https://github.com:8443/Inonvation/JUWPHub"))
    }

    @Test
    fun `版本比较按三段数字 - debug 后缀归一`() {
        assertTrue(Announcement.compareVersions("3.10.0", "3.9.0") > 0)
        assertTrue(Announcement.compareVersions("3.9.0", "3.10.0") < 0)
        assertEquals(0, Announcement.compareVersions("3.8.0", "3.8.0"))
        assertEquals("3.8.0", Announcement.normalizeVersion("3.8.0-debug"))
        assertEquals("3.8.0", Announcement.normalizeVersion("3.8.0"))
        assertTrue(Announcement.compareVersions("bad", "0.1.0") < 0)
    }

    @Test
    fun `更新日志末尾免责声明被过滤 - 正文与普通分隔线保留`() {
        val footer = "非江西水利电力大学官方应用，学生自用学习项目。登录教务与调用第三方接口存在账号风险，使用后果自负。"
        val body = "更新内容：\n\n- 新功能\n- 修复问题"

        assertEquals(body, Announcement.stripReleaseDisclaimer("$body\n\n---\n\n$footer"))
        assertEquals(body, Announcement.stripReleaseDisclaimer("$body\n\n---\n\n$footer\n\n"))
        assertEquals(body, Announcement.stripReleaseDisclaimer("$body\r\n\r\n---\r\n\r\n$footer"))
        assertEquals(body, Announcement.stripReleaseDisclaimer("$body\n\n$footer"))

        // 正文中间提到同样的文字、或普通分隔线后面不是免责声明时，一个字都不删
        val mention = "说明：本项目是非江西水利电力大学官方应用，仅用于学习。\n\n---\n\n后续正文"
        assertEquals(mention, Announcement.stripReleaseDisclaimer(mention))
        val normalDivider = "更新内容\n\n---\n\n其他说明"
        assertEquals(normalDivider, Announcement.stripReleaseDisclaimer(normalDivider))
        assertEquals(footer, Announcement.stripReleaseDisclaimer(footer))
    }

    @Test
    fun `冷启动队列 - 当前版本未读日志在前 - 未读公告旧到新 - 已读不弹`() {
        val notices = listOf(
            notice(id = "b", publishedAt = 2_000L, readAt = null),
            notice(id = "read", publishedAt = 1_500L, readAt = 100L),
            notice(id = "a", publishedAt = 1_000L, readAt = null),
        )
        val currentRelease = AnnouncementRelease("3.9.0", "2026-12-26", "本次更新", readAt = null)
        val queue = Announcement.buildPopupQueue(notices, currentRelease)
        assertEquals(3, queue.size)
        assertTrue(queue[0] is AnnouncementPopup.Release)
        assertEquals("release:3.9.0", queue[0].key)
        assertEquals(listOf("notice:a", "notice:b"), queue.drop(1).map { it.key })

        // 当前版本日志已读：只剩未读公告
        assertEquals(
            listOf("notice:a", "notice:b"),
            Announcement.buildPopupQueue(notices, currentRelease.copy(readAt = 50L)).map { it.key },
        )
        assertTrue(Announcement.buildPopupQueue(emptyList(), null).isEmpty())
    }

    @Test
    fun `日期展示固定东八区`() {
        // 2026-12-24T16:30:00Z = 东八区 12-25 00:30
        val epoch = java.time.Instant.parse("2026-12-24T16:30:00Z").toEpochMilli()
        assertEquals("2026年12月25日", Announcement.formatNoticeDate(epoch))
        assertEquals("2026年12月24日", Announcement.formatReleaseDate("2026-12-24"))
        assertEquals("not-a-date", Announcement.formatReleaseDate("not-a-date"))
    }

    private fun notice(id: String, publishedAt: Long, readAt: Long?): AnnouncementNotice =
        AnnouncementNotice(
            id = id,
            title = "标题 $id",
            body = "正文 $id",
            publishedAt = publishedAt,
            level = NoticeLevel.Normal,
            linkLabel = null,
            linkUrl = null,
            readAt = readAt,
        )

    @Test
    fun `仓库里的真实 feed 能被客户端完整解析`() {
        val file = listOf(
            java.io.File("../docs-public/announce/feed.json"),
            java.io.File("docs-public/announce/feed.json"),
        ).firstOrNull { it.exists() }
        assertNotNull("找不到 docs-public/announce/feed.json", file)
        val raw = file!!.readText()
        val feed = Announcement.parseFeed(raw)
        assertNotNull("正式 feed 未通过客户端校验", feed)
        assertTrue("至少应包含 0.1.0 到 3.8.0 共 37 个版本", feed!!.releases.size >= 37)
        assertTrue(feed.releases.any { it.version == "0.1.0" })
        assertTrue(feed.releases.any { it.version == "3.8.0" })
        assertTrue(feed.releases.all { it.notes.isNotBlank() })
        assertTrue(
            "公告中心不展示末尾免责声明",
            feed.releases.none { it.notes.contains("非江西水利电力大学官方应用") },
        )
        assertEquals(
            "更新内容：\n\n- 新增iOS主题风格样式，默认关闭，可在设置中开启。底栏支持液态玻璃样式。\n" +
                "- 修复国内镜像下载提示网址不存在的问题",
            feed.releases.first { it.version == "3.8.0" }.notes,
        )
        assertFalse(feed.releases.map { it.version }.let { it.size != it.toSet().size })
        // 解析层的排序结果必须是版本从新到旧
        assertEquals(
            feed.releases.sortedWith { a, b -> -Announcement.compareVersions(a.version, b.version) },
            feed.releases,
        )
    }
}
