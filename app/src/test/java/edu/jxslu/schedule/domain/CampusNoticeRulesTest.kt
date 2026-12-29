package edu.jxslu.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * 校园通知解析规则（[CampusNoticeRules]）：列表 / 详情 / 实体解码 / 外链放行。
 * fixture 照 2026-12-29 实测页面结构（`jw.juwp.edu.cn` 与 `cxcy.juwp.edu.cn`，泛微 CMS）。
 */
class CampusNoticeRulesTest {

    private val jwList = """
        <ul>
        <li id="line_u7_0">
        <a href="../info/1040/10376.htm">江西水利电力大学2026-2027学年校历</a>[2026年06月23日]</li>
        <li id="line_u7_2">
        <a href="../info/1040/11106.htm">关于公布2026-2027学年外语水平考试安排的通知</a>[2026年12月29日]</li>
        <li id="line_u7_3">
        <a href="../info/1040/11066.htm">江西水利电力大学学生证补办流程</a>[2026年12月11日]</li>
        </ul>
    """.trimIndent()

    private val cxcyList = """
        <div class="lm_list">
        <UL>
        <li id="line_u10_0"><a href="../info/1104/3747.htm">数智化创新创业管理微专业2025年秋季招生简章</a><span>2025/06/04</span></li>
        <span id="section_u10_0" style="display:none;"></span>
        <li id="line_u10_1"><a href="../info/1104/5337.htm">关于举办江西水利电力大学2027年全国高校商业精英挑战赛品牌策划竞赛暨全球青年商业挑战赛品牌…</a><span>2026/11/26</span></li>
        </UL>
        </div>
    """.trimIndent()

    private val jwDetail = """
        <div class="cotit">关于公布2026-2027学年外语水平考试安排的通知</div>
        <div class="sjkk">发布时间：2026-12-29</div>
        <div id="vsb_content" class="zhinw89"><div class="v_news_content">
        <p><span>各教学单位、各班级：</span></p><p><span>&nbsp; &nbsp; 英语水平考试安排在</span><span>2027</span><span>年1月5日</span></p>
        </div></div>
        <div class="foot">版权所有</div>
    """.trimIndent()

    private val cxcyDetail = """
        <h1 class="c-title">关于举办我校第二十二届测量大赛的通知</h1>
        <div class="other-s">发布日期：2026-11-10&nbsp;&nbsp;作者：&nbsp;</div>
        <div id="vsb_content_6"><div class="nr-info art-body"><div class="v_news_content">
        <p class="vsbcontent_start">全体在校学生：</p><p>一、活动主题</p><p>精准测量，筑梦工程</p>
        </div></div></div>
    """.trimIndent()

    private fun millis(y: Int, m: Int, d: Int): Long =
        LocalDate.of(y, m, d).atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()

    @Test
    fun `jw list parses titles dates and absolute urls`() {
        val items = CampusNoticeRules.parseList(jwList, "https://jw.juwp.edu.cn/xxgk/tzgg.htm")
        assertEquals(3, items.size)
        assertEquals("1040/10376", items[0].articleId)
        assertEquals("https://jw.juwp.edu.cn/info/1040/10376.htm", items[0].url)
        assertEquals("江西水利电力大学2026-2027学年校历", items[0].title)
        assertEquals(millis(2026, 6, 23), items[0].publishedAt)
        assertEquals(millis(2026, 12, 29), items[1].publishedAt)
    }

    @Test
    fun `cxcy list parses slash dates and keeps truncated title`() {
        val items = CampusNoticeRules.parseList(cxcyList, "https://cxcy.juwp.edu.cn/index/tzgg.htm")
        assertEquals(2, items.size)
        assertEquals("1104/3747", items[0].articleId)
        assertEquals(millis(2025, 6, 4), items[0].publishedAt)
        assertEquals("https://cxcy.juwp.edu.cn/info/1104/5337.htm", items[1].url)
        assertEquals(millis(2026, 11, 26), items[1].publishedAt)
        // 列表页本身就被 CMS 截断，标题原样保留（详情页拿到全文时再更新）
        assertTrue(items[1].title.endsWith("品牌…"))
    }

    @Test
    fun `list ignores anchors without a date or non article links`() {
        val html = """
            <a href="../info/1040/11106.htm">没有日期的条目</a>
            <a href="tzgg.htm">通知公告</a>[2026年12月29日]
        """.trimIndent()
        assertTrue(CampusNoticeRules.parseList(html, "https://jw.juwp.edu.cn/xxgk/tzgg.htm").isEmpty())
    }

    @Test
    fun `detail parses title and body text with nested divs`() {
        val jw = CampusNoticeRules.parseDetail(jwDetail, "https://jw.juwp.edu.cn/info/1040/11106.htm")!!
        assertEquals("关于公布2026-2027学年外语水平考试安排的通知", jw.title)
        assertTrue(jw.bodyText.startsWith("各教学单位、各班级："))
        assertTrue(jw.bodyText.contains("英语水平考试安排在2027年1月5日"))
        assertFalse(jw.bodyText.contains("版权所有"))

        val cxcy = CampusNoticeRules.parseDetail(cxcyDetail, "https://cxcy.juwp.edu.cn/info/1104/5277.htm")!!
        assertEquals("关于举办我校第二十二届测量大赛的通知", cxcy.title)
        assertEquals("全体在校学生：\n一、活动主题\n精准测量，筑梦工程", cxcy.bodyText)
    }

    @Test
    fun `detail without body container returns null`() {
        assertNull(
            CampusNoticeRules.parseDetail(
                "<div class=\"other\"><p>正文</p></div>",
                "https://jw.juwp.edu.cn/info/1040/1.htm",
            ),
        )
    }

    @Test
    fun `html to text decodes entities and collapses blanks`() {
        val text = CampusNoticeRules.htmlToText(
            "<p>A&nbsp;&nbsp;B</p><p>&ldquo;引号&rdquo; &amp; &#39;x&#39; &amp;lt;</p><br><p> </p><p>末行</p>",
        )
        assertEquals("A B\n“引号” & 'x' &lt;\n末行", text)
    }

    @Test
    fun `article id comes from the info path only`() {
        assertEquals("1040/11106", CampusNoticeRules.articleIdOf("https://jw.juwp.edu.cn/info/1040/11106.htm"))
        assertNull(CampusNoticeRules.articleIdOf("https://jw.juwp.edu.cn/xxgk/tzgg.htm"))
    }

    @Test
    fun `only juwp hosts are allowed to open`() {
        assertTrue(CampusNoticeRules.isOfficialUrl("https://jw.juwp.edu.cn/info/1040/11106.htm"))
        assertTrue(CampusNoticeRules.isOfficialUrl("https://juwp.edu.cn/"))
        assertFalse(CampusNoticeRules.isOfficialUrl("https://juwp.edu.cn.evil.com/info/1040/1.htm"))
        assertFalse(CampusNoticeRules.isOfficialUrl("https://evil.com/?u=https://jw.juwp.edu.cn/"))
        assertFalse(CampusNoticeRules.isOfficialUrl("not a url"))
    }

    @Test
    fun `date formatting uses shanghai calendar day`() {
        assertEquals("2026-12-29", CampusNoticeRules.formatDate(millis(2026, 12, 29)))
    }

    @Test
    fun `person and zbb rows prefer full title attribute and dash or slash dates`() {
        val person = """
            <tr><td><a href="info/1269/5684.htm" class="c1164"
                title="追寻革命足迹 厚植家国情怀——人事处党支部组织青年人才开展红色主题党日活动"
                target="_blank">
                追寻革命足迹 厚植家国情怀——人事处党支部组织青年...
                </a>
                </td>
                <td valign="middle" align="right" class="timestyle1164" width="1%" nowrap>2026-12-18</td></tr>
        """.trimIndent()
        val p = CampusNoticeRules.parseList(person, "https://person.juwp.edu.cn/zpxx.htm")
        assertEquals(1, p.size)
        assertEquals("追寻革命足迹 厚植家国情怀——人事处党支部组织青年人才开展红色主题党日活动", p[0].title)
        assertEquals(millis(2026, 12, 18), p[0].publishedAt)
        assertEquals("https://person.juwp.edu.cn/info/1269/5684.htm", p[0].url)

        val zbb = """
            <tr><td><a class="c52959" href="info/1699/13411.htm" target="_blank"
                title="江西诚信伟业招标咨询有限公司关于江西水利电力大学2027年离退休老同志节日慰问品提货供应商采购项目遴选采购公告">江西诚信伟业招标咨询有限公司关于江西水利电力大学2027年离退休老同志节...</a>
                </td><td width="1%" nowrap><span class="timestyle52959">2026/12/21&nbsp;</span></td></tr>
        """.trimIndent()
        val z = CampusNoticeRules.parseList(zbb, "https://zbb.juwp.edu.cn/cggg.htm")
        assertEquals(1, z.size)
        assertTrue(z[0].title.endsWith("遴选采购公告"))
        assertEquals(millis(2026, 12, 21), z[0].publishedAt)
    }

    @Test
    fun `xsgzc yjs and finance list layouts parse`() {
        val xsgzc = """
            <a href="info/1102/34104.htm" target="_blank" title="关于2026年春季学期读书月活动拟表彰名单的公示">关于2026年春季学期读书月活动拟表彰名单的公示</a>
            <span class="time">2026-06-24</span>
        """.trimIndent()
        val x = CampusNoticeRules.parseList(xsgzc, "https://xsgzc.juwp.edu.cn/wsgs.htm")
        assertEquals(1, x.size)
        assertEquals("https://xsgzc.juwp.edu.cn/info/1102/34104.htm", x[0].url)
        assertEquals(millis(2026, 6, 24), x[0].publishedAt)

        val yjs = """
            <li><a href="../info/1104/11393.htm" title="2027届困难研究生求职补贴推荐名单公示">2027届困难研究生求职补贴推荐名单公示 </a><span>2026-11-02</span></li>
        """.trimIndent()
        val y = CampusNoticeRules.parseList(yjs, "https://yjs.juwp.edu.cn/index/tzgg.htm")
        assertEquals(1, y.size)
        assertEquals("2027届困难研究生求职补贴推荐名单公示", y[0].title)
        assertEquals(millis(2026, 11, 2), y[0].publishedAt)

        val finance = """
            <a href="info/1032/2292.htm" class="fl">江西水利电力大学2025年度单位决算</a>
            <span class="fr gray">2026-09-02</span>
        """.trimIndent()
        val f = CampusNoticeRules.parseList(finance, "https://finance.juwp.edu.cn/xxgk.htm")
        assertEquals(1, f.size)
        assertEquals(millis(2026, 9, 2), f[0].publishedAt)
    }

    @Test
    fun `table rows stay on one line joined with pipes`() {
        val html = """
            <p>监考任务分配如下：</p>
            <table><tbody>
            <tr><td>序号</td><td>教学单位</td><td>监考人数</td></tr>
            <tr><td>1</td><td><p>水利工程学院</p></td><td>7</td></tr>
            </tbody></table>
            <p>请各教学单位按时报送。</p>
        """.trimIndent()
        val text = CampusNoticeRules.htmlToText(html)
        assertEquals(
            "监考任务分配如下：\n序号 | 教学单位 | 监考人数\n1 | 水利工程学院 | 7\n请各教学单位按时报送。",
            text,
        )
    }

    @Test
    fun `sources are well formed and xsgzc body is title only`() {
        val ids = CampusNoticeRules.SOURCES.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(CampusNoticeRules.DEFAULT_SOURCE_IDS.isNotEmpty())
        assertTrue(CampusNoticeRules.DEFAULT_SOURCE_IDS.all { it in ids })
        assertFalse(CampusNoticeRules.bodyAllowed("xsgzc_wsgs"))
        assertTrue(CampusNoticeRules.bodyAllowed("jw_tzgg"))
        // 未知来源（已下线）按允许抓正文处理，不崩
        assertTrue(CampusNoticeRules.bodyAllowed("gone_source"))
    }

    @Test
    fun `consecutive tables with spans inside cells stay row per line`() {
        // 照 2026-12-29 实测的 jw.juwp.edu.cn/info/1040/11006.htm（两张表连排、单元格里带 span）
        val html = """
            <p><span>一、考试情况</span></p>
            <table border="1"><tbody>
            <tr><td><p><span>考试名称</span></p></td><td><p><span>时间</span></p></td><td><p><span>考场数</span></p></td></tr>
            <tr><td><span>2027年全国硕士研究生招生考试</span></td><td><span>2026年12月19-20日（共计一天半，上午二场、下午一场）</span></td><td><span>35个</span></td></tr>
            </tbody></table>
            <p><span>表1 监考任务分配表</span></p>
            <table border="1"><tbody>
            <tr><td>序号</td><td>教学单位</td><td>监考人数</td></tr>
            <tr><td>1</td><td>水利工程学院</td><td>7</td></tr>
            <tr><td>2</td><td>水土保持学院</td><td>5</td></tr>
            </tbody></table>
        """.trimIndent()
        assertEquals(
            "一、考试情况\n" +
                "考试名称 | 时间 | 考场数\n" +
                "2027年全国硕士研究生招生考试 | 2026年12月19-20日（共计一天半，上午二场、下午一场） | 35个\n" +
                "表1 监考任务分配表\n" +
                "序号 | 教学单位 | 监考人数\n" +
                "1 | 水利工程学院 | 7\n" +
                "2 | 水土保持学院 | 5",
            CampusNoticeRules.htmlToText(html),
        )
    }

    @Test
    fun `body blocks split pipe rows into tables and keep paragraphs`() {
        val text = "各教学单位：\n一、考试情况\n" +
            "考试名称 | 时间 | 考场数\n" +
            "2027年全国硕士研究生招生考试 | 2026年12月19-20日 | 35个\n" +
            "二、监考人数分配\n" +
            "序号 | 教学单位 | 监考人数\n" +
            "1 | 水利工程学院 | 7\n" +
            "2 | 水土保持学院 | 5"
        val blocks = CampusNoticeRules.bodyBlocks(text)
        assertEquals(4, blocks.size)
        assertEquals("各教学单位：\n一、考试情况", (blocks[0] as CampusNoticeBlock.Paragraph).text)
        val first = blocks[1] as CampusNoticeBlock.Table
        assertEquals(listOf("考试名称", "时间", "考场数"), first.rows[0])
        assertEquals(listOf("2027年全国硕士研究生招生考试", "2026年12月19-20日", "35个"), first.rows[1])
        assertEquals("二、监考人数分配", (blocks[2] as CampusNoticeBlock.Paragraph).text)
        val second = blocks[3] as CampusNoticeBlock.Table
        assertEquals(3, second.rows.size)
        assertEquals(listOf("2", "水土保持学院", "5"), second.rows[2])
    }

    @Test
    fun `single pipe line or ragged rows stay as paragraph`() {
        val single = CampusNoticeRules.bodyBlocks("只有一行 A | B")
        assertEquals(1, single.size)
        assertTrue(single[0] is CampusNoticeBlock.Paragraph)

        // 尾行只有两格（「合计 | 70」这种）不降级成段落，按最宽行补空格
        val ragged = CampusNoticeRules.bodyBlocks("序号 | 教学单位 | 监考人数\n1 | 水利工程学院 | 7\n合计 | 70")
        assertEquals(1, ragged.size)
        val table = ragged[0] as CampusNoticeBlock.Table
        assertEquals(3, table.rows.size)
        assertEquals(listOf("合计", "70", ""), table.rows[2])
    }

    @Test
    fun `row with empty first cell keeps its columns`() {
        val blocks = CampusNoticeRules.bodyBlocks("序号 | 教学单位 | 监考人数\n1 | 水利工程学院 | 7\n| 合计 | 70")
        val table = blocks.single() as CampusNoticeBlock.Table
        assertEquals(3, table.rows.size)
        assertEquals(listOf("", "合计", "70"), table.rows[2])
    }

    @Test
    fun `trailing signature lines become right aligned block`() {
        val blocks = CampusNoticeRules.bodyBlocks(
            "请各单位落实。\n附件：监考任务落实表\n教务处\n2026年11月30日",
        )
        assertEquals(2, blocks.size)
        assertEquals(
            "请各单位落实。\n附件：监考任务落实表",
            (blocks[0] as CampusNoticeBlock.Paragraph).text,
        )
        assertEquals(
            listOf("教务处", "2026年11月30日"),
            (blocks[1] as CampusNoticeBlock.Signature).lines,
        )
    }

    @Test
    fun `ordinary ending sentence is not treated as signature`() {
        val blocks = CampusNoticeRules.bodyBlocks("请各单位按时报送。\n特此通知。")
        assertEquals(1, blocks.size)
        assertTrue(blocks[0] is CampusNoticeBlock.Paragraph)
    }

    @Test
    fun `detail extracts attachments and image count from official urls only`() {
        val html = """
            <h1 class="c-title">关于××的通知</h1>
            <div class="v_news_content">
            <p>正文</p>
            <p><img src="/__local/1/2/a.jpg"><img src="/__local/3/4/b.png"><img src="/__local/1/2/a.jpg"></p>
            <p><a href="/__local/5/6/list.xlsx">附件：名单</a></p>
            <p><a href="/__local/7/8/form.pdf"></a></p>
            <p><a href="/info/1040/1.htm">相关通知</a></p>
            <p><a href="https://evil.com/x.xlsx">外部附件</a></p>
            </div>
        """.trimIndent()
        val detail = CampusNoticeRules.parseDetail(html, "https://jw.juwp.edu.cn/info/1040/11006.htm")!!
        assertEquals(2, detail.imageCount)
        assertEquals(2, detail.attachments.size)
        assertEquals("附件：名单", detail.attachments[0].name)
        assertEquals("https://jw.juwp.edu.cn/__local/5/6/list.xlsx", detail.attachments[0].url)
        // 空锚文本回退到文件名
        assertEquals("form.pdf", detail.attachments[1].name)
    }

    @Test
    fun `attachment encode and decode round trip`() {
        val list = listOf(
            CampusNoticeAttachment("附件\t一\n名单", "https://jw.juwp.edu.cn/__local/a.xlsx"),
            CampusNoticeAttachment("form.pdf", "https://jw.juwp.edu.cn/__local/form.pdf"),
        )
        val encoded = CampusNoticeRules.encodeAttachments(list)
        val decoded = CampusNoticeRules.decodeAttachments(encoded)
        assertEquals(2, decoded.size)
        assertEquals("附件 一 名单", decoded[0].name)
        assertEquals("https://jw.juwp.edu.cn/__local/a.xlsx", decoded[0].url)
        assertTrue(CampusNoticeRules.decodeAttachments(null).isEmpty())
        assertTrue(CampusNoticeRules.decodeAttachments("").isEmpty())
        // 坏行跳过
        assertEquals(1, CampusNoticeRules.decodeAttachments("no-tab-line\nform.pdf\thttps://x/y").size)
    }
}
