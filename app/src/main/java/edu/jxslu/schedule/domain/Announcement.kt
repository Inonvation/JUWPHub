package edu.jxslu.schedule.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 公告与版本更新日志（DESIGN §3.34 / §4.53）。
 *
 * 数据源是公开仓库的 `docs-public/announce/feed.json`：公告由维护者提交 JSON 发布，
 * 版本日志随发版追加。两类内容都存 Markdown 原文，由现有 `MarkdownView` 渲染。
 *
 * 本文件只放纯 JVM 规则（解析、校验、排序、未读弹窗队列）；网络在
 * `data/repo/AnnouncementClient`，落盘与调度在 `AnnouncementRepository` /
 * `AnnouncementCenter`。
 */
enum class NoticeLevel { Normal, Important }

data class AnnouncementNotice(
    val id: String,
    val title: String,
    /** Markdown 原文。 */
    val body: String,
    /** 发布时间（epoch 毫秒）。 */
    val publishedAt: Long,
    val level: NoticeLevel,
    /** 可选按钮文案；与 [linkUrl] 同时存在或同时为 null。 */
    val linkLabel: String?,
    val linkUrl: String?,
    /** null = 未读；只增不清。 */
    val readAt: Long? = null,
) {
    val key: String get() = AnnouncementKeys.notice(id)
}

data class AnnouncementRelease(
    val version: String,
    /** `yyyy-MM-dd`（Asia/Shanghai）。 */
    val releasedAt: String,
    /** Markdown 原文。 */
    val notes: String,
    /** null = 未读；只增不清。 */
    val readAt: Long? = null,
) {
    val key: String get() = AnnouncementKeys.release(version)
}

object AnnouncementKeys {
    private const val NOTICE_PREFIX = "notice:"
    private const val RELEASE_PREFIX = "release:"

    fun notice(id: String): String = "$NOTICE_PREFIX$id"
    fun release(version: String): String = "$RELEASE_PREFIX$version"
}

data class AnnouncementFeed(
    /** 最新在前。 */
    val notices: List<AnnouncementNotice>,
    /** 版本号从新到旧。 */
    val releases: List<AnnouncementRelease>,
)

/**
 * 公告里所有可点链接的唯一白名单：只允许本项目 GitHub 仓库及其子路径（Release / 文件页）。
 * Markdown 正文里的链接与公告按钮链接都过这里；不合格就不响应 / 不展示。
 */
object AnnouncementLinks {
    private const val ALLOWED_PATH = "/Inonvation/JUWPHub"

    fun sanitize(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        if (!"github.com".equals(uri.host, ignoreCase = true)) return null
        if (uri.rawUserInfo != null) return null
        if (uri.port != -1 && uri.port != 443) return null
        // 先按解码后的路径判点段：`%2e%2e` / `%2f` 会被浏览器归一化成 `..` / `/`，
        // 只看 rawPath 会绕过「仅仓库及子路径」的白名单。反斜杠同样按路径分隔符处理。
        val decodedPath = uri.path ?: return null
        if (decodedPath.contains('\\')) return null
        if (decodedPath.split('/').any { it == "." || it == ".." }) return null
        val normalized = uri.normalize()
        val path = normalized.rawPath ?: return null
        if (path != ALLOWED_PATH && !path.startsWith("$ALLOWED_PATH/")) return null
        return normalized.toASCIIString()
    }
}

/** 冷启动逐条确认队列的条目：未读公告，以及当前安装版本的更新日志。 */
sealed interface AnnouncementPopup {
    val key: String

    data class Notice(val notice: AnnouncementNotice) : AnnouncementPopup {
        override val key: String get() = notice.key
    }

    data class Release(val release: AnnouncementRelease) : AnnouncementPopup {
        override val key: String get() = release.key
    }
}

object Announcement {
    /** 仓库内公告数据文件（多源完整地址由 [RepoMirror] 拼出）。 */
    const val FEED_PATH: String = "docs-public/announce/feed.json"

    /** 与检查更新同口径：公告讲究时效，不走有小时级缓存的 jsDelivr 源。 */
    val LIST_URLS: List<String> = RepoMirror.freshUrls(FEED_PATH)

    private const val MAX_FEED_CHARS = 2_000_000
    private const val MAX_NOTICE_BODY = 50_000
    private const val MAX_RELEASE_NOTES = 200_000
    private const val MAX_TITLE = 120
    private const val MAX_LINK_LABEL = 24

    private val NOTICE_ID = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$")
    private val VERSION = Regex("^\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}$")
    private val TRAILING_RELEASE_DISCLAIMER = Regex(
        """(?:\r?\n){2,}(?:-{3,}[ \t]*(?:\r?\n){2,})?非江西水利电力大学官方应用[^\r\n]*(?:(?:\r?\n)[^\r\n]*)*$""",
    )
    private val DATE_OUT = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)
    private val SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class FeedDto(
        val schema: Int = 0,
        val notices: List<NoticeDto> = emptyList(),
        val releases: List<ReleaseDto> = emptyList(),
    )

    @Serializable
    private data class NoticeDto(
        val id: String = "",
        val title: String = "",
        val body: String = "",
        val publishedAt: String = "",
        val level: String = "normal",
        val linkLabel: String = "",
        val linkUrl: String = "",
    )

    @Serializable
    private data class ReleaseDto(
        val version: String = "",
        val releasedAt: String = "",
        val notes: String = "",
    )

    /**
     * 解析并校验整份 feed。JSON 或 schema 不合法返回 null；单条脏数据丢弃（不影响其余条目）。
     * 重复公告 id / 重复版本号只保留第一条。未知字段忽略，便于以后加字段不炸旧客户端。
     */
    fun parseFeed(raw: String): AnnouncementFeed? {
        if (raw.length > MAX_FEED_CHARS) return null
        val dto = runCatching { json.decodeFromString<FeedDto>(raw) }.getOrNull() ?: return null
        if (dto.schema != 1) return null

        val noticeIds = mutableSetOf<String>()
        val notices = dto.notices.mapNotNull { n ->
            val id = n.id.trim()
            if (!NOTICE_ID.matches(id)) return@mapNotNull null
            val title = n.title.trim()
            if (title.isEmpty() || title.length > MAX_TITLE) return@mapNotNull null
            val body = n.body.trim()
            if (body.isEmpty() || body.length > MAX_NOTICE_BODY) return@mapNotNull null
            val publishedAt = runCatching {
                OffsetDateTime.parse(n.publishedAt.trim()).toInstant().toEpochMilli()
            }.getOrNull() ?: return@mapNotNull null
            val level = when (n.level.trim().lowercase(Locale.ROOT)) {
                "important" -> NoticeLevel.Important
                "normal", "" -> NoticeLevel.Normal
                else -> return@mapNotNull null
            }
            val label = n.linkLabel.trim().takeIf { it.isNotEmpty() && it.length <= MAX_LINK_LABEL }
            val url = if (label == null) null else AnnouncementLinks.sanitize(n.linkUrl)
            val safeLabel = if (url == null) null else label
            // 去重放在所有字段校验之后：前面一条脏数据不能占住 id、把后面合法条目挤掉。
            if (!noticeIds.add(id)) return@mapNotNull null
            AnnouncementNotice(
                id = id,
                title = title,
                body = body,
                publishedAt = publishedAt,
                level = level,
                linkLabel = safeLabel,
                linkUrl = if (safeLabel == null) null else url,
            )
        }

        val versions = mutableSetOf<String>()
        val releases = dto.releases.mapNotNull { r ->
            val version = r.version.trim()
            if (!VERSION.matches(version)) return@mapNotNull null
            val date = r.releasedAt.trim()
            val parsed = runCatching { LocalDate.parse(date) }.getOrNull() ?: return@mapNotNull null
            if (parsed.toString() != date) return@mapNotNull null
            val rawNotes = r.notes.trim()
            if (rawNotes.isEmpty() || rawNotes.length > MAX_RELEASE_NOTES) return@mapNotNull null
            val notes = stripReleaseDisclaimer(rawNotes)
            // 同上：版本号也只在整条通过校验后才登记，脏的首条不占用版本号。
            if (!versions.add(version)) return@mapNotNull null
            AnnouncementRelease(version = version, releasedAt = date, notes = notes)
        }
        return AnnouncementFeed(
            notices = noticesNewestFirst(notices),
            releases = releasesNewestFirst(releases),
        )
    }

    /** 解析构建时打进 APK 的离线基线（与远端文件同一 schema）。 */
    fun parseBundled(raw: String): AnnouncementFeed? = parseFeed(raw)

    /**
     * 公告中心的更新日志不展示发布者附在末尾的免责声明。
     *
     * 只裁掉最后一个以「非江西水利电力大学官方应用」开头的段落，连同它前面的 `---` 分隔线；
     * 正文中间出现同样文字、或尾段不是免责声明时原样返回。旧本地库行在
     * [edu.jxslu.schedule.data.local.AnnouncementReleaseEntity.toDomain] 读出时同样过滤，
     * 不需要迁移或重新同步。
     */
    fun stripReleaseDisclaimer(markdown: String): String {
        val text = markdown.trim()
        return TRAILING_RELEASE_DISCLAIMER.replace(text, "").trimEnd()
    }

    /** 去掉 debug 变体后缀，仅保留版本号本体（`3.8.0-debug` → `3.8.0`）。 */
    fun normalizeVersion(version: String): String = version.substringBefore('-').trim()

    /** 三段数字逐段比较；a 比 b 新返回正数。非规范版本视为最小。 */
    fun compareVersions(a: String, b: String): Int {
        val pa = versionParts(a) ?: return if (versionParts(b) == null) 0 else -1
        val pb = versionParts(b) ?: return 1
        for (i in 0 until 3) {
            val diff = pa[i].compareTo(pb[i])
            if (diff != 0) return diff
        }
        return 0
    }

    fun noticesNewestFirst(list: List<AnnouncementNotice>): List<AnnouncementNotice> =
        list.sortedWith(compareByDescending<AnnouncementNotice> { it.publishedAt }.thenByDescending { it.id })

    fun releasesNewestFirst(list: List<AnnouncementRelease>): List<AnnouncementRelease> =
        list.sortedWith { a, b -> -compareVersions(a.version, b.version) }

    /**
     * 冷启动弹窗队列：当前安装版本的未读更新日志排最前（升级后首次启动看「本次更新内容」），
     * 随后是未读公告，按发布时间从旧到新逐条确认。更高版本的日志不算本次更新，不弹窗。
     */
    fun buildPopupQueue(
        unreadNotices: List<AnnouncementNotice>,
        currentRelease: AnnouncementRelease?,
    ): List<AnnouncementPopup> = buildList {
        if (currentRelease != null && currentRelease.readAt == null) add(AnnouncementPopup.Release(currentRelease))
        unreadNotices
            .filter { it.readAt == null }
            .sortedWith(compareBy<AnnouncementNotice> { it.publishedAt }.thenBy { it.id })
            .forEach { add(AnnouncementPopup.Notice(it)) }
    }

    fun formatNoticeDate(epochMillis: Long): String =
        DATE_OUT.format(java.time.Instant.ofEpochMilli(epochMillis).atZone(SHANGHAI))

    fun formatReleaseDate(date: String): String =
        runCatching { DATE_OUT.format(LocalDate.parse(date)) }.getOrDefault(date)

    private fun versionParts(version: String): List<Int>? {
        val parts = version.split('.')
        if (parts.size != 3) return null
        return parts.map { it.toIntOrNull() ?: return null }
    }
}
