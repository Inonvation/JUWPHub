package edu.jxslu.schedule.domain

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 学校官网某栏目的一条通知（抓取所得）。
 *
 * 与 [AnnouncementNotice]（应用自己的公告）是两套东西：校园通知是第三方页面，
 * 正文可能改版、条目可能被删，所以只在本地留缓存、不承诺永久存档。
 */
data class CampusNotice(
    /** `<来源 id>|<文章 id>`，跨来源唯一，也是 Room 主键。 */
    val key: String,
    val sourceId: String,
    /** 来源显示名（教务处 / 创新创业学院 …），由 [CampusNoticeRules.source] 反查。 */
    val sourceLabel: String,
    val title: String,
    val url: String,
    val publishedAt: Long,
    /** null = 未读。 */
    val readAt: Long?,
    /** 详情正文（纯文本）；null = 还没打开过详情。 */
    val bodyText: String?,
    /** 正文里的附件（名称 + 绝对地址）；空 = 没有或还没抓过详情。 */
    val attachments: List<CampusNoticeAttachment> = emptyList(),
    /** 正文里的图片数量（App 内不渲染，只提示去浏览器看）。 */
    val imageCount: Int = 0,
    /** 今日页提醒的展示时刻；null = 没提醒过。 */
    val promotedAt: Long?,
) {
    val unread: Boolean get() = readAt == null
}

/** 校园通知正文里的一个附件（`<a href="/__local/…xlsx">附件名</a>`）。 */
data class CampusNoticeAttachment(val name: String, val url: String)

/** 校园通知正文的渲染块：段落，或一张表（[Table.rows] 第一行按表头加粗）。 */
sealed interface CampusNoticeBlock {
    data class Paragraph(val text: String) : CampusNoticeBlock
    data class Table(val rows: List<List<String>>) : CampusNoticeBlock
    /** 文末落款（单位 + 日期），UI 右对齐。 */
    data class Signature(val lines: List<String>) : CampusNoticeBlock
}

/**
 * 校园通知的取数规则（2026-12-29）。
 *
 * 两个来源都是泛微 CMS 站群：列表页 `栏目.htm`，条目 `<a href="../info/<栏目>/<文章>.htm">标题</a>`
 * 紧跟日期（教务处是 `[2026年06月23日]`，创新创业学院是 `<span>2026/11/26</span>`）；
 * 详情页正文都在 `<div class="v_news_content">` 里，标题在 `h1.c-title` 或 `div.cotit`。
 * 实测免登录、公网可直取（与校历同站）。
 *
 * 本对象只放纯逻辑（拼地址、解析、格式化），网络在
 * [edu.jxslu.schedule.data.repo.CampusNoticeRepository]。纯 Kotlin，JVM 可测。
 */
object CampusNoticeRules {

    private val SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")

    /**
     * 正文纯文本的解析版本。改了 [htmlToText]（比如表格排版）就 +1：
     * 仓库看到本地版本落后会清掉已缓存的 `bodyText`，下次展开重新抓原文解析。
     * 不清的话，用户手机上还是旧解析结果，看起来像「改了没用」。
     */
    const val BODY_PARSER_VERSION = 4

    /**
     * 一个可抓取的来源栏目。
     *
     * [bodyAllowed] = false 的来源只拉标题与日期：学工处的公示正文带姓名、学号等个人信息，
     * 只给标题 + 浏览器打开原页（2026-12-29 定的口径，别在 UI 层再判一次）。
     */
    data class Source(
        val id: String,
        val label: String,
        val listUrl: String,
        val bodyAllowed: Boolean = true,
    )

    val SOURCES: List<Source> = listOf(
        Source("jw_tzgg", "教务处", "https://jw.juwp.edu.cn/xxgk/tzgg.htm"),
        Source("cxcy_tzgg", "创新创业学院", "https://cxcy.juwp.edu.cn/index/tzgg.htm"),
        Source("xsgzc_wsgs", "学工处", "https://xsgzc.juwp.edu.cn/wsgs.htm", bodyAllowed = false),
        Source("yjs_tzgg", "研究生院", "https://yjs.juwp.edu.cn/index/tzgg.htm"),
        Source("finance_xxgk", "计划财务处", "https://finance.juwp.edu.cn/xxgk.htm"),
        Source("person_zpxx", "人事处", "https://person.juwp.edu.cn/zpxx.htm"),
        Source("zbb_cggg", "招标采购·采购公告", "https://zbb.juwp.edu.cn/cggg.htm"),
        Source("zbb_cjgg", "招标采购·成交公告", "https://zbb.juwp.edu.cn/cjgg.htm"),
    )

    /** 首次开启时默认勾选的来源（人事处、招标采购两列默认不勾——量小但与学生关系不大）。 */
    val DEFAULT_SOURCE_IDS: Set<String> = setOf(
        "jw_tzgg",
        "cxcy_tzgg",
        "xsgzc_wsgs",
        "yjs_tzgg",
        "finance_xxgk",
    )

    fun source(id: String): Source? = SOURCES.firstOrNull { it.id == id }

    /** 该来源是否允许在 App 内抓正文（学工处公示只拉标题）。 */
    fun bodyAllowed(sourceId: String): Boolean = source(sourceId)?.bodyAllowed ?: true

    /** 列表页解析结果。 */
    data class ListItem(val articleId: String, val title: String, val url: String, val publishedAt: Long)

    /** 详情页解析结果；[title] 可能为 null（页面没有可识别的标题节点）。 */
    data class Detail(
        val title: String?,
        val bodyText: String,
        val attachments: List<CampusNoticeAttachment> = emptyList(),
        val imageCount: Int = 0,
    )

    // 列表条目：<a ...href="…/info/1040/10376.htm"...>标题</a>，日期紧跟在闭合标签之后。
    // 有的栏目（人事处、招标采购）把完整标题放在 title 属性里、锚文本被截成「…」，
    // 所以属性里的 title 更长时优先用它。
    private val ANCHOR_RE = Regex("""<a\s+([^>]*)>([\s\S]*?)</a>""")
    private val HREF_RE = Regex("""href\s*=\s*"([^"]*?info/\d+/\d+\.htm)"""", RegexOption.IGNORE_CASE)
    private val TITLE_ATTR_RE = Regex("""title\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val DATE_RE = Regex("""(\d{4})\s*[年/\-]\s*(\d{1,2})\s*[月/\-]\s*(\d{1,2})\s*日?""")
    private val ARTICLE_ID_RE = Regex("""/info/(\d+)/(\d+)\.htm""")

    private val TITLE_H1_RE = Regex("""<h1[^>]*class="c-title"[^>]*>([\s\S]*?)</h1>""")
    private val TITLE_DIV_RE = Regex("""<div[^>]*class="cotit"[^>]*>([\s\S]*?)</div>""")
    private val BODY_MARKER = """class="v_news_content""""

    private val SCRIPT_STYLE_RE = Regex("""(?is)<(script|style)\b[\s\S]*?</\1\s*>""")
    private val TABLE_RE = Regex("""(?is)<table\b[\s\S]*?</table>""")
    private val BR_RE = Regex("""(?i)<br\s*/?>""")
    private val BLOCK_END_RE = Regex("""(?i)</(p|div|tr|li|h1|h2|h3|table|ul|ol)\s*>""")
    private val CELL_END_RE = Regex("""(?i)</(td|th)\s*>""")
    private val ROW_END_RE = Regex("""(?i)</tr\s*>""")
    private val TAG_RE = Regex("""<[^>]+>""")
    private val MULTI_SPACE_RE = Regex("""[ \t]{2,}""")

    /** 解析列表页：按页面顺序返回条目（同一文章 id 只留第一条），日期解析失败的条目丢弃。 */
    fun parseList(html: String, pageUrl: String): List<ListItem> {
        val base = pageUrl.toHttpUrlOrNull() ?: return emptyList()
        val out = ArrayList<ListItem>()
        val seen = HashSet<String>()
        for (m in ANCHOR_RE.findAll(html)) {
            val attrs = m.groupValues[1]
            val href = HREF_RE.find(attrs)?.groupValues?.get(1) ?: continue
            val url = base.resolve(href)?.toString() ?: continue
            val articleId = articleIdOf(url) ?: continue
            val text = inlineText(m.groupValues[2])
            val attrTitle = TITLE_ATTR_RE.find(attrs)?.groupValues?.get(1)?.let(::inlineText).orEmpty()
            val title = if (attrTitle.length > text.length) attrTitle else text
            if (title.isEmpty()) continue
            val tailStart = m.range.last + 1
            if (tailStart >= html.length) continue
            // 日期必须紧跟在这一条之后：窗口截到下一条 `<li` / `<a ` 为止，
            // 否则缺日期的条目会误吃下一条的日期。
            val window = html.substring(tailStart, minOf(html.length, tailStart + 400))
            val cut = listOf(window.indexOf("<li", ignoreCase = true), window.indexOf("<a ", ignoreCase = true))
                .filter { it >= 0 }
                .minOrNull()
            val tail = if (cut != null) window.substring(0, cut) else window
            val dm = DATE_RE.find(tail) ?: continue
            val date = runCatching {
                LocalDate.of(dm.groupValues[1].toInt(), dm.groupValues[2].toInt(), dm.groupValues[3].toInt())
            }.getOrNull() ?: continue
            if (!seen.add(articleId)) continue
            out += ListItem(
                articleId = articleId,
                title = title,
                url = url,
                publishedAt = date.atStartOfDay(SHANGHAI).toInstant().toEpochMilli(),
            )
        }
        return out
    }

    /**
     * 解析详情页：标题（有则返回）+ 正文纯文本 + 附件列表 + 图片数。正文节点缺失或为空 → null。
     * 附件与图片的地址按 [articleUrl] 解析成绝对地址，只保留学校域名下的。
     */
    fun parseDetail(html: String, articleUrl: String): Detail? {
        val bodyHtml = divByClass(html, BODY_MARKER) ?: return null
        val text = htmlToText(bodyHtml)
        if (text.isEmpty()) return null
        val title = (TITLE_H1_RE.find(html) ?: TITLE_DIV_RE.find(html))
            ?.groupValues?.get(1)?.let(::inlineText)?.takeIf { it.isNotEmpty() }
        return Detail(
            title = title,
            bodyText = text,
            attachments = parseAttachments(bodyHtml, articleUrl),
            imageCount = parseImageCount(bodyHtml, articleUrl),
        )
    }

    private val IMG_SRC_RE = Regex("""(?i)<img[^>]+src\s*=\s*"([^"]+)"""")
    private val BODY_LINK_RE = Regex("""(?is)<a\s+[^>]*href\s*=\s*"([^"]+)"[^>]*>([\s\S]*?)</a>""")
    private val ATTACHMENT_EXTS = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "rar", "7z", "txt", "csv",
    )

    /** 正文里的附件链接：地址是文件扩展名白名单内的、或落在 CMS 附件目录 `__local` 下的。 */
    private fun parseAttachments(bodyHtml: String, articleUrl: String): List<CampusNoticeAttachment> {
        val base = articleUrl.toHttpUrlOrNull() ?: return emptyList()
        val out = ArrayList<CampusNoticeAttachment>()
        val seen = HashSet<String>()
        for (m in BODY_LINK_RE.findAll(bodyHtml)) {
            val url = base.resolve(m.groupValues[1])?.toString() ?: continue
            if (!isOfficialUrl(url)) continue
            if (!looksLikeAttachment(url)) continue
            if (!seen.add(url)) continue
            val text = inlineText(m.groupValues[2])
            val name = text.takeIf { it.isNotEmpty() }
                ?: url.substringAfterLast('/').substringBefore('?').ifEmpty { "附件" }
            out += CampusNoticeAttachment(name = name, url = url)
        }
        return out
    }

    private fun looksLikeAttachment(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        val ext = path.substringAfterLast('.', "")
        return ext in ATTACHMENT_EXTS || path.contains("/__local/")
    }

    private fun parseImageCount(bodyHtml: String, articleUrl: String): Int {
        val base = articleUrl.toHttpUrlOrNull() ?: return 0
        return IMG_SRC_RE.findAll(bodyHtml)
            .mapNotNull { base.resolve(it.groupValues[1])?.toString() }
            .filter { isOfficialUrl(it) }
            .distinct()
            .count()
    }

    /** 附件列表落库用：每行 `名称\t地址`（名称里的换行与制表符压成空格）。 */
    fun encodeAttachments(list: List<CampusNoticeAttachment>): String =
        list.joinToString("\n") { "${it.name.replace('\n', ' ').replace('\t', ' ')}\t${it.url}" }

    /** 读回附件列表；空串 / null → 空列表；格式不对的行跳过。 */
    fun decodeAttachments(text: String?): List<CampusNoticeAttachment> {
        if (text.isNullOrEmpty()) return emptyList()
        return text.split('\n').mapNotNull { line ->
            val idx = line.indexOf('\t')
            if (idx <= 0 || idx >= line.length - 1) return@mapNotNull null
            CampusNoticeAttachment(line.substring(0, idx), line.substring(idx + 1))
        }
    }

    /** 从文章 URL 取 `<栏目 id>/<文章 id>`，失败返回 null。 */
    fun articleIdOf(url: String): String? {
        val m = ARTICLE_ID_RE.find(url) ?: return null
        return "${m.groupValues[1]}/${m.groupValues[2]}"
    }

    /** 外链只放行学校域名（含子域）；用于「浏览器打开」与正文链接，不放到任意外站。 */
    fun isOfficialUrl(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: return false
        return host == "juwp.edu.cn" || host.endsWith(".juwp.edu.cn")
    }

    /** 列表日期：`2026-12-29`（Asia/Shanghai）。 */
    fun formatDate(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(SHANGHAI).toLocalDate().toString()

    /**
     * 把 [htmlToText] 产出的纯文本重新切成「段落 / 表格」块，给 UI 画真表格用。
     *
     * 约定：表格行是 `A | B | C`（[htmlToText] 拼的）。连续 ≥2 行、列数一致才算表格，
     * 否则仍按段落显示——普通正文里出现一个 `|` 不会被误判成表格。
     */
    fun bodyBlocks(text: String): List<CampusNoticeBlock> {
        val blocks = ArrayList<CampusNoticeBlock>()
        val paragraph = ArrayList<String>()
        val tableRows = ArrayList<List<String>>()
        fun flushParagraph() {
            if (paragraph.isNotEmpty()) {
                blocks += CampusNoticeBlock.Paragraph(paragraph.joinToString("\n"))
                paragraph.clear()
            }
        }
        fun flushTable() {
            // 列数按最宽的那行对齐、短行补空格：「合计 | 70」这种尾行只有两格，
            // 不能因为它把整张表降级成段落（真机截图里第二张表就是这么掉出去的）。
            if (tableRows.size >= 2 && tableRows.maxOf { it.size } >= 2) {
                val columns = tableRows.maxOf { it.size }
                blocks += CampusNoticeBlock.Table(
                    tableRows.map { row -> List(columns) { row.getOrElse(it) { "" } } },
                )
            } else if (tableRows.isNotEmpty()) {
                paragraph += tableRows.map { it.joinToString(" | ") }
                flushParagraph()
            }
            tableRows.clear()
        }
        for (raw in text.split('\n')) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            // 按 `|` 切再逐个 trim：首格为空的「| 合计 | 70」也能还原成三列。
            val cells = line.split('|').map { it.trim() }
            // 空单元格也算：表格里的「合计」行首格常是空的（`<td><br></td>`），
            // 不能因为它把整行当段落。
            if (cells.size >= 2) {
                flushParagraph()
                tableRows += cells
            } else {
                flushTable()
                paragraph += line
            }
        }
        flushTable()
        flushParagraph()
        return withTrailingSignature(blocks)
    }

    private val SIGNATURE_DATE_RE = Regex("""^\d{4}\s*年\s*\d{1,2}\s*月\s*\d{1,2}\s*日$|^\d{4}[-/]\d{1,2}[-/]\d{1,2}$""")
    private val SIGNATURE_ORG_RE = Regex(
        """^[\u4e00-\u9fa5A-Za-z0-9（）()·、\s]{1,24}(处|部|室|中心|学院|办公室|委员会|科|组|馆|站|会|大学|学校)$""",
    )

    /**
     * 文末落款（「教务处」「2026年11月30日」这类）从最后一段里摘出来，单独成
     * [CampusNoticeBlock.Signature] 右对齐显示。只认文末连续 ≤3 行、且每行要么是日期、
     * 要么是单位名；正文结尾若正好是普通句子（带句号）不会被误判。
     */
    private fun withTrailingSignature(blocks: List<CampusNoticeBlock>): List<CampusNoticeBlock> {
        val last = blocks.lastOrNull() as? CampusNoticeBlock.Paragraph ?: return blocks
        val lines = last.text.split('\n')
        val tail = ArrayList<String>()
        for (i in lines.indices.reversed()) {
            if (tail.size >= 3) break
            val line = lines[i]
            val isSign = SIGNATURE_DATE_RE.matches(line) || SIGNATURE_ORG_RE.matches(line)
            if (!isSign) break
            tail.add(0, line)
        }
        if (tail.isEmpty()) return blocks
        // 只有单位没有日期、且单位行不在最末（后面还有正文）的情况不算落款——这里已经在文末了。
        val rest = lines.dropLast(tail.size)
        val out = blocks.dropLast(1).toMutableList()
        if (rest.any { it.isNotBlank() }) out += CampusNoticeBlock.Paragraph(rest.joinToString("\n"))
        out += CampusNoticeBlock.Signature(tail)
        return out
    }

    /** 取 `<div class="...">` 的内容（按 div 深度配对，正文里嵌 div 也不会提前截断）。 */
    private fun divByClass(html: String, marker: String): String? {
        val idx = html.indexOf(marker)
        if (idx < 0) return null
        val tagStart = html.lastIndexOf("<div", idx)
        if (tagStart < 0) return null
        val openEnd = html.indexOf('>', idx)
        if (openEnd < 0) return null
        val contentStart = openEnd + 1
        val openRe = Regex("""(?i)<div\b""")
        val closeRe = Regex("""(?i)</div\s*>""")
        var depth = 1
        var pos = contentStart
        while (true) {
            val nextOpen = openRe.find(html, pos)?.range?.first ?: Int.MAX_VALUE
            val nextClose = closeRe.find(html, pos)?.range?.first ?: Int.MAX_VALUE
            if (nextClose == Int.MAX_VALUE) return null
            if (nextOpen < nextClose) {
                depth++
                pos = nextOpen + 4
            } else {
                depth--
                if (depth == 0) return html.substring(contentStart, nextClose)
                pos = nextClose + 6
            }
        }
    }

    /** 正文 HTML → 纯文本：块级标签换行、去标签、解实体、压空白与空行。 */
    fun htmlToText(html: String): String {
        var s = SCRIPT_STYLE_RE.replace(html, " ")
        // 表格先单独成行：一行表格拼成「A | B | C」，不要把每个单元格拆成一段。
        s = TABLE_RE.replace(s) { m -> tableToText(m.value) }
        s = BR_RE.replace(s, "\n")
        s = BLOCK_END_RE.replace(s, "\n")
        s = CELL_END_RE.replace(s, " ")
        s = TAG_RE.replace(s, "")
        s = decodeEntities(s)
        return s.split('\n')
            .map { line -> line.replace('\u00A0', ' ').trim().let { MULTI_SPACE_RE.replace(it, " ") } }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    /** 表格 → 每行 `A | B | C`（单元格内的段落 / 换行一律压成空格，不让行被拆散）。 */
    private fun tableToText(tableHtml: String): String {
        var t = SCRIPT_STYLE_RE.replace(tableHtml, " ")
        t = CELL_END_RE.replace(t, " | ")
        t = ROW_END_RE.replace(t, "\n")
        t = BR_RE.replace(t, " ")
        t = Regex("""(?i)</(p|div|li|h1|h2|h3)\s*>""").replace(t, " ")
        t = TAG_RE.replace(t, "")
        t = decodeEntities(t)
        val rows = t.split('\n')
            .map { row ->
                val cells = row.split('|')
                    .map { cell -> MULTI_SPACE_RE.replace(cell.replace('\u00A0', ' '), " ").trim() }
                    .dropLastWhile { it.isEmpty() }
                if (cells.all { it.isEmpty() }) "" else cells.joinToString(" | ")
            }
            .filter { it.isNotEmpty() }
        return if (rows.isEmpty()) " " else "\n" + rows.joinToString("\n") + "\n"
    }

    /** 行内文本（标题等）：去标签 + 解实体 + 压空白。 */
    private fun inlineText(html: String): String {
        val s = decodeEntities(TAG_RE.replace(html, ""))
        return s.replace('\u00A0', ' ').replace(Regex("""\s+"""), " ").trim()
    }

    /** 常见 HTML 实体解码；`&amp;` 放最后，避免 `&amp;lt;` 被解成 `<`。 */
    private fun decodeEntities(input: String): String {
        var s = input
        s = NUMERIC_ENTITY_RE.replace(s) { m ->
            val code = m.groupValues[1].takeIf { it.isNotEmpty() }?.toIntOrNull(16)
                ?: m.groupValues[2].toIntOrNull()
            code?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } ?: m.value
        }
        for ((entity, char) in NAMED_ENTITIES) s = s.replace(entity, char)
        return s
    }

    private val NUMERIC_ENTITY_RE = Regex("""&#(?:x([0-9a-fA-F]{1,6})|(\d{1,7}));""")

    private val NAMED_ENTITIES: List<Pair<String, String>> = listOf(
        "&nbsp;" to " ",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&#39;" to "'",
        "&apos;" to "'",
        "&ldquo;" to "“",
        "&rdquo;" to "”",
        "&lsquo;" to "‘",
        "&rsquo;" to "’",
        "&hellip;" to "…",
        "&mdash;" to "—",
        "&ndash;" to "–",
        "&middot;" to "·",
        "&amp;" to "&",
    )
}
