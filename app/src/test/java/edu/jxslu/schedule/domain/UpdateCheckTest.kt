package edu.jxslu.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 检查更新纯逻辑（[UpdateCheck]）的钉子：清单解析 / 版本比对 / 双通道链接拼装。
 */
class UpdateCheckTest {

    // ---------- parseManifest ----------

    @Test
    fun `解析完整清单`() {
        val manifest = UpdateCheck.parseManifest(
            """
            {"version":"2.3.0","apk":"JUWPHub-2.3.0.apk",
             "sha256":"ABCD0123abcd0123abcd0123abcd0123abcd0123abcd0123abcd0123abcd0123",
             "notes":"更新内容：\n- 修复若干",
             "mirrorPrefix":"https://ghproxy.example/","extra":"忽略我"}
            """.trimIndent(),
        )!!
        assertEquals("2.3.0", manifest.version)
        assertEquals("JUWPHub-2.3.0.apk", manifest.apkName)
        // SHA-256 统一转小写
        assertEquals("abcd0123abcd0123abcd0123abcd0123abcd0123abcd0123abcd0123abcd0123", manifest.sha256)
        assertEquals("https://ghproxy.example/", manifest.mirrorPrefix)
        assertTrue(manifest.notes.startsWith("更新内容"))
    }

    @Test
    fun `apk 缺省时按发版口径补资产名`() {
        val manifest = UpdateCheck.parseManifest("""{"version":"2.3.0"}""")!!
        assertEquals("JUWPHub-2.3.0.apk", manifest.apkName)
    }

    @Test
    fun `脏清单返回null - 坏json_版本号不合规_超长响应`() {
        assertNull(UpdateCheck.parseManifest("not json at all"))
        assertNull(UpdateCheck.parseManifest("""{"version":"v2.3.0"}"""))
        assertNull(UpdateCheck.parseManifest("""{"version":"2.3"}"""))
        assertNull(UpdateCheck.parseManifest("""{"version":"2.3.0","apk":"../evil.apk"}"""))
        assertNull(UpdateCheck.parseManifest("""{"version":"2.3.0","apk":"a b.apk"}"""))
        assertNull(UpdateCheck.parseManifest("x".repeat(512 * 1024 + 1)))
    }

    // ---------- parseVersion / isNewer ----------

    @Test
    fun `版本解析去debug后缀`() {
        assertEquals(listOf(2, 2, 0), UpdateCheck.parseVersion("2.2.0"))
        assertEquals(listOf(2, 2, 0), UpdateCheck.parseVersion("2.2.0-debug"))
        assertNull(UpdateCheck.parseVersion("abc"))
    }

    @Test
    fun `逐段数字比较不是字符串比较`() {
        assertTrue(UpdateCheck.isNewer("2.10.0", "2.9.0"))
        assertFalse(UpdateCheck.isNewer("2.9.0", "2.10.0"))
        assertTrue(UpdateCheck.isNewer("3.0.0", "2.9.9"))
        assertTrue(UpdateCheck.isNewer("2.2.1", "2.2.0"))
    }

    @Test
    fun `相等或更低不算更新_两侧解析不了算不更新`() {
        assertFalse(UpdateCheck.isNewer("2.2.0", "2.2.0"))
        assertFalse(UpdateCheck.isNewer("2.1.0", "2.2.0"))
        // 当前版本是 debug 后缀照样比对
        assertFalse(UpdateCheck.isNewer("2.2.0", "2.2.0-debug"))
        assertTrue(UpdateCheck.isNewer("2.3.0", "2.2.0-debug"))
        // 任一侧脏版本：宁可漏报不误报
        assertFalse(UpdateCheck.isNewer("bad", "2.2.0"))
        assertFalse(UpdateCheck.isNewer("2.3.0", "bad"))
    }

    // ---------- 自动检查节流 / 失败退避 ----------

    @Test
    fun `首次自动检查立即执行_十分钟内不重复_到点恢复`() {
        val interval = UpdateCheck.AUTO_CHECK_INTERVAL_MILLIS
        assertTrue(UpdateCheck.shouldAutoCheck(nowElapsedMillis = 5_000L, lastAttemptElapsedMillis = 0L))
        assertFalse(UpdateCheck.shouldAutoCheck(nowElapsedMillis = 10_000L + interval - 1, lastAttemptElapsedMillis = 10_000L))
        assertTrue(UpdateCheck.shouldAutoCheck(nowElapsedMillis = 10_000L + interval, lastAttemptElapsedMillis = 10_000L))
        // 时钟回拨不能让自动检查无限停摆
        assertTrue(UpdateCheck.shouldAutoCheck(nowElapsedMillis = 9_000L, lastAttemptElapsedMillis = 10_000L))
    }

    @Test
    fun `连续失败按指数退避且封顶三十分钟`() {
        assertEquals(30_000L, UpdateCheck.retryDelayMillis(1))
        assertEquals(60_000L, UpdateCheck.retryDelayMillis(2))
        assertEquals(120_000L, UpdateCheck.retryDelayMillis(3))
        assertEquals(30L * 60L * 1000L, UpdateCheck.retryDelayMillis(20))
    }

    // ---------- 「稍后更新」限时延后 ----------

    @Test
    fun `稍后更新只压住同版本二十四小时`() {
        val now = 1_000_000L
        val until = UpdateCheck.snoozeUntil(now)
        assertEquals(now + 24L * 60L * 60L * 1000L, until)

        assertFalse(
            UpdateCheck.shouldShowUpdateCard("2.3.0", "2.2.0", "2.3.0", until, now + 1),
        )
        // 截止时刻一到立即恢复（半开窗口 [now, until)）
        assertTrue(
            UpdateCheck.shouldShowUpdateCard("2.3.0", "2.2.0", "2.3.0", until, until),
        )
    }

    @Test
    fun `延后期间出现更高版本立即提示_非新版本不显示`() {
        val now = 1_000_000L
        val until = UpdateCheck.snoozeUntil(now)
        assertTrue(
            UpdateCheck.shouldShowUpdateCard("2.4.0", "2.2.0", "2.3.0", until, now + 1),
        )
        assertTrue(
            UpdateCheck.shouldShowUpdateCard("2.3.0", "2.2.0", "", 0L, now),
        )
        assertFalse(
            UpdateCheck.shouldShowUpdateCard("2.2.0", "2.2.0", "", 0L, now),
        )
    }

    // ---------- 下载链接 ----------

    private val manifest = UpdateCheck.parseManifest(
        """{"version":"2.3.0","mirrorPrefix":"https://ghproxy.example/"}""",
    )!!
    private val noMirror = UpdateCheck.parseManifest("""{"version":"2.3.0"}""")!!

    @Test
    fun `GitHub直链由发版口径拼出`() {
        assertEquals(
            "https://github.com/Inonvation/JUWPHub/releases/download/2.3.0/JUWPHub-2.3.0.apk",
            UpdateCheck.githubDownloadUrl(manifest),
        )
    }

    @Test
    fun `镜像直链等于前缀加GitHub直链`() {
        assertEquals(
            "https://ghproxy.example/https://github.com/Inonvation/JUWPHub/releases/download/2.3.0/JUWPHub-2.3.0.apk",
            UpdateCheck.mirrorDownloadUrl(manifest),
        )
    }

    @Test
    fun `镜像前缀缺失或非https时镜像通道不可用`() {
        assertNull(UpdateCheck.mirrorDownloadUrl(noMirror))
        val httpPrefix = UpdateCheck.parseManifest(
            """{"version":"2.3.0","mirrorPrefix":"http://ghproxy.example/"}""",
        )!!
        assertNull(UpdateCheck.mirrorDownloadUrl(httpPrefix))
    }

    @Test
    fun `多镜像前缀按清单顺序拼出全部下载地址`() {
        val multi = UpdateCheck.parseManifest(
            """{"version":"2.3.0","mirrorPrefix":"https://a.example/",
                "mirrorPrefixes":["https://a.example/","https://b.example/","https://c.example"]}""",
        )!!
        assertEquals(
            listOf(
                "https://a.example/https://github.com/Inonvation/JUWPHub/releases/download/2.3.0/JUWPHub-2.3.0.apk",
                "https://b.example/https://github.com/Inonvation/JUWPHub/releases/download/2.3.0/JUWPHub-2.3.0.apk",
                "https://c.example/https://github.com/Inonvation/JUWPHub/releases/download/2.3.0/JUWPHub-2.3.0.apk",
            ),
            UpdateCheck.mirrorDownloadUrls(multi),
        )
        assertEquals(UpdateCheck.mirrorDownloadUrls(multi).first(), UpdateCheck.mirrorDownloadUrl(multi))
    }

    @Test
    fun `多镜像前缀过滤非https与重复项并补尾斜杠`() {
        val mixed = UpdateCheck.parseManifest(
            """{"version":"2.3.0","mirrorPrefixes":["http://bad.example/","https://b.example",
                "https://b.example/","https://c.example/"],"mirrorPrefix":"https://c.example/"}""",
        )!!
        val urls = UpdateCheck.mirrorDownloadUrls(mixed)
        assertEquals(2, urls.size)
        assertTrue(urls[0].startsWith("https://b.example/https://github.com/"))
        assertTrue(urls[1].startsWith("https://c.example/https://github.com/"))
    }

    @Test
    fun `只有旧单前缀字段时镜像通道仍可用`() {
        assertEquals(1, UpdateCheck.mirrorDownloadUrls(manifest).size)
    }

    // ---------- SHA-256 可用性 ----------

    @Test
    fun `64位十六进制才算可用digest`() {
        assertTrue(
            UpdateCheck.hasUsableDigest(
                UpdateCheck.parseManifest(
                    """{"version":"2.3.0","sha256":"${"a".repeat(64)}"}""",
                )!!,
            ),
        )
        assertFalse(UpdateCheck.hasUsableDigest(noMirror))
        assertFalse(
            UpdateCheck.hasUsableDigest(
                UpdateCheck.parseManifest("""{"version":"2.3.0","sha256":"abc"}""")!!,
            ),
        )
    }
}
