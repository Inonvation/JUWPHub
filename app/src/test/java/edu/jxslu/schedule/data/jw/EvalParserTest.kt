package edu.jxslu.schedule.data.jw

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 评教解析与提交体契约（DESIGN §4.44，2026-12-14）。
 *
 * 钉的是**字段落位**与**提交体的键名/类型**——这两样错了，界面上看不出来，
 * 只有到教务那边才会表现成「提交被拒」或「评教没生效」。fixture 全部是脱敏值。
 */
class EvalParserTest {

    // ---- token ----

    @Test
    fun `从 getToken 应答里抠出 JWT`() {
        // 真实 JWT 是 180 字符上下；这里用等长的假三段串
        val jwt = "a".repeat(120) + "." + "b".repeat(40) + "." + "c".repeat(20)
        val url = "http://jiaowupj.juwp.edu.cn/api/auth/authentication/$jwt"
        assertEquals(jwt, EvalParser.extractToken(url))
    }

    /** 应答带查询串时必须先砍掉，否则截出的 token 多几个字符 → 平台一律 401。 */
    @Test
    fun `应答带查询串时仍能抠出干净的 JWT`() {
        val jwt = "a".repeat(120) + "." + "b".repeat(40) + "." + "c".repeat(20)
        assertEquals(
            jwt,
            EvalParser.extractToken("http://jiaowupj.juwp.edu.cn/api/auth/authentication/$jwt?xlgToken=1"),
        )
        assertEquals(
            jwt,
            EvalParser.extractToken("http://jiaowupj.juwp.edu.cn/api/auth/authentication/$jwt#/home"),
        )
    }

    @Test
    fun `不是三段式就当失败`() {
        // 整条 URL 不能当 token：塞进 Authorization 会 401，看起来像凭证问题
        assertNull(EvalParser.extractToken("http://jiaowupj.juwp.edu.cn/api/auth"))
        assertNull(EvalParser.extractToken("not-a-url"))
        assertNull(EvalParser.extractToken(""))
        assertNull(EvalParser.extractToken(null))
    }

    // ---- 课程列表 ----

    @Test
    fun `课程列表字段落位`() {
        val json = """
        {"rowCount":2,"items":[
          {"xspjid":"sp1","taskid":"tk1","pjsjid":"ps1","kcmc":"课程甲(001)",
           "jgxm":"教师甲(1)","xnxqid":"2026-2027-1","jkrq":"2026-12-09",
           "issubmit":"1","kkdwid":"00121"},
          {"xspjid":"sp2","taskid":"tk1","pjsjid":"ps2","kcmc":"课程乙(002)",
           "jgxm":"教师乙(2)","xnxqid":"2026-2027-1","jkrq":"2026-11-13",
           "issubmit":"0","kkdwid":"00121"}
        ]}
        """.trimIndent()
        val list = EvalParser.parseCourses(json)
        assertNotNull(list)
        list!!
        assertEquals(2, list.size)
        assertEquals("sp1", list[0].xspjid)
        assertEquals("课程甲(001)", list[0].courseName)
        assertEquals("2026-12-09", list[0].endDate)
        // issubmit 是「还需不需要提交」：1 = 待评，0 = 已评（2026-12-14 实测）
        assertFalse("issubmit=1 是待评", list[0].submitted)
        assertTrue("issubmit=0 是已评", list[1].submitted)
    }

    @Test
    fun `缺 xspjid 的行丢弃`() {
        val json = """{"items":[{"kcmc":"没有 id 的课"},{"xspjid":"ok","kcmc":"课"}]}"""
        val list = EvalParser.parseCourses(json)
        assertNotNull(list)
        list!!
        assertEquals(1, list.size)
        assertEquals("ok", list[0].xspjid)
    }

    /**
     * 应答不是 JSON 时**必须返回 null，不能退化成空列表**（2026-12-14 修）。
     *
     * 平台会话掉了或接口挂了会回 HTML 错误页，HTTP 照样 200。退化成空列表时界面显示
     * 「本学期还没有评教任务」——把故障说成没发布，用户不会去重登。
     */
    @Test
    fun `课程列表应答不是 JSON 时返回 null 而不是空列表`() {
        assertNull(EvalParser.parseCourses("<html><body>用户没有登录</body></html>"))
        assertNull(EvalParser.parseCourses(""))
        // 是 JSON 但没有 items：确实是空任务，返回空列表
        assertEquals(emptyList<EvalCourse>(), EvalParser.parseCourses("""{"rowCount":0}"""))
    }

    // ---- 表单 ----

    @Test
    fun `表单解析出题干与等级且按分数降序`() {
        val json = """
        {"zbkzf":100.0,"list":[{
          "zbid":"zb1","zbmc":"请对该门课程的授课教师进行总体评价（单选）",
          "libid":"lib1","ts1id":"ml1","systemname1":"期末总体评价",
          "leveljson":"[{\"level\":\"B    (85分)\",\"weight\":85},{\"level\":\"A+ (98分)\",\"weight\":98},{\"level\":\"C    (70分)\",\"weight\":70}]"
        }]}
        """.trimIndent()
        val f = EvalParser.parseForm(json)
        assertNotNull(f)
        assertEquals("zb1", f!!.zbid)
        assertEquals("lib1", f.libid)
        assertEquals("ml1", f.mlid)
        assertEquals("期末总体评价", f.mlmc)
        // 降序：默认选中第一项就是最高分（用户口径「给最高分」）
        assertEquals(listOf(98, 85, 70), f.levels.map { it.score })
        assertEquals("A+ (98分)", f.levels[0].label)
    }

    @Test
    fun `leveljson 坏掉时整张表单判失败`() {
        val json = """{"list":[{"zbid":"zb1","zbmc":"题","leveljson":"not-json"}]}"""
        assertNull(EvalParser.parseForm(json))
    }

    // ---- 任务 id ----

    @Test
    fun `任务 id 从汇总里宽松取`() {
        assertEquals("tk9", EvalParser.parseTaskIdFromSummary("""{"taskid":"tk9"}"""))
        assertEquals("tk8", EvalParser.parseTaskIdFromSummary("""{"items":[{"taskid":"tk8"}]}"""))
        assertEquals("tk7", EvalParser.parseTaskIdFromSummary("""{"items":[{"id":"tk7"}]}"""))
        assertNull(EvalParser.parseTaskIdFromSummary("""{"items":[]}"""))
    }

    // ---- 已评课程的分数字段（2026-12-28） ----

    @Test
    fun `已评课程解析得分与详情字段`() {
        val json = """
        {"items":[{
          "xspjid":"sp2","taskid":"tk1","pjsjid":"ps2","kcmc":"课程乙","jgxm":"教师乙",
          "xnxqid":"2026-2027-1","jkrq":"2026-11-13","issubmit":"0","kkdwid":"00121",
          "zpf":98.0,"score":100.0,"pjtime":1797249314000,"pjsc":191,"libid":"lib1",
          "jxapid":"jx1","jg0101id":"jg1","kcsxcode":"01","dtzblx":"2",
          "kcsxname":"理论课（含实践）","taskname":"2026-2027-1期末学生评教","dfyy":""
        }]}
        """.trimIndent()
        val list = EvalParser.parseCourses(json)
        assertNotNull(list)
        val c = list!![0]
        assertTrue(c.submitted)
        assertEquals(98.0, c.score!!, 0.0)
        assertEquals(100.0, c.fullScore!!, 0.0)
        assertEquals(1797249314000L, c.evalTime)
        assertEquals(191, c.durationSeconds)
        assertEquals("lib1", c.libid)
        assertEquals("jx1", c.jxapid)
        assertEquals("jg1", c.jg0101id)
        assertEquals("01", c.kcsxcode)
        assertEquals("2", c.dtzblx)
        assertEquals("理论课（含实践）", c.categoryName)
        assertEquals("2026-2027-1期末学生评教", c.taskName)
    }

    @Test
    fun `待评课程没有得分与时间`() {
        val json = """{"items":[{"xspjid":"sp1","kcmc":"课","issubmit":"1"}]}"""
        val c = EvalParser.parseCourses(json)!![0]
        assertFalse(c.submitted)
        assertNull(c.score)
        assertNull(c.fullScore)
        assertNull(c.evalTime)
        assertNull(c.durationSeconds)
    }

    // ---- 已评详情（同一个表单接口） ----

    @Test
    fun `已评表单解析已选等级与备注`() {
        val json = """
        {"zbkzf":100.0,"remark":"注：说明","list":[{
          "zbid":"zb1","zbmc":"题","libid":"lib1","ts1id":"ml1","systemname1":"期末总体评价",
          "dfdj":"A+ (98分)","fz":100.0,"result":"老师讲得好",
          "leveljson":"[{\"level\":\"A+ (98分)\",\"weight\":98}]"
        }]}
        """.trimIndent()
        val f = EvalParser.parseForm(json)
        assertNotNull(f)
        assertEquals("A+ (98分)", f!!.selectedLevel)
        assertEquals(100.0, f.fullScore!!, 0.0)
        assertEquals("老师讲得好", f.remark)
        assertEquals("注：说明", f.note)
    }

    @Test
    fun `待评表单没有已选等级与备注`() {
        val json = """
        {"list":[{"zbid":"zb1","zbmc":"题","libid":"lib1","ts1id":"ml1","systemname1":"期末总体评价",
          "leveljson":"[{\"level\":\"A+ (98分)\",\"weight\":98}]"}]}
        """.trimIndent()
        val f = EvalParser.parseForm(json)!!
        assertNull(f.selectedLevel)
        assertNull(f.remark)
        assertNull(f.note)
    }

    @Test
    fun `表单 URL 按 dtzblx 带扩展参数`() {
        val base = EvalCourse(
            xspjid = "sp1", taskid = "tk1", pjsjid = "ps1",
            courseName = "课程甲", teacherName = "教师甲", term = "2026-2027-1",
            endDate = "2026-12-09", submitted = false, kkdwid = "kk1",
            jxapid = "jx1", jg0101id = "jg1", kcsxcode = "01",
        )
        val url2 = EvalParser.formUrl(base.copy(dtzblx = "2"), "lib1")
        assertTrue(url2.contains("jxapid=jx1"))
        assertTrue(url2.contains("jg0101id=jg1"))
        assertTrue(url2.contains("kkdwid=&kclbcode="))
        val url1 = EvalParser.formUrl(base.copy(dtzblx = "1"), "lib1")
        assertTrue(url1.contains("jxapid=&jg0101id="))
        assertTrue(url1.contains("kkdwid=kk1&kclbcode=01"))
    }

    @Test
    fun `得分与用时的展示口径`() {
        assertEquals("98", EvalDisplay.score(98.0))
        assertEquals("98.5", EvalDisplay.score(98.5))
        assertNull(EvalDisplay.score(null))
        assertEquals("12 秒", EvalDisplay.duration(12))
        assertEquals("3 分 11 秒", EvalDisplay.duration(191))
        assertEquals("0 秒", EvalDisplay.duration(0))
        assertNull(EvalDisplay.duration(null))
        assertNull(EvalDisplay.time(null))
        assertTrue(
            EvalDisplay.time(1797249314000L)!!
                .matches(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""")),
        )
    }

    // ---- 提交体 ----

    @Test
    fun `提交体键名与类型符合抓包口径`() {
        val course = EvalCourse(
            xspjid = "sp1", taskid = "tk1", pjsjid = "ps1",
            courseName = "课程甲", teacherName = "教师甲", term = "2026-2027-1",
            endDate = "2026-12-09", submitted = false, kkdwid = "00121",
        )
        val form = EvalForm(
            zbid = "zb1", question = "题", libid = "lib1",
            mlid = "ml1", mlmc = "期末总体评价",
            levels = listOf(EvalLevel("A+ (98分)", 98)),
        )
        val body = EvalParser.submitBody(
            EvalSubmission(course, form, EvalLevel("A+ (98分)", 98), remark = "备注"),
            pjsc = 60,
        )
        val root = Json.parseToJsonElement(body).jsonObject
        val row = root["resultList"]!!.let { (it as kotlinx.serialization.json.JsonArray)[0] }.jsonObject
        // 课程的 xspjid 走 taskid / task.id；外层任务 id 走 rwid —— 这两条反了就是「提交无效」
        assertEquals("sp1", row["taskid"]!!.jsonPrimitive.content)
        assertEquals("tk1", row["rwid"]!!.jsonPrimitive.content)
        assertEquals("ps1", row["pjsjid"]!!.jsonPrimitive.content)
        assertEquals("zb1", row["zbid"]!!.jsonPrimitive.content)
        assertEquals("A+ (98分)", row["dfdj"]!!.jsonPrimitive.content)
        assertEquals("98", row["score"]!!.jsonPrimitive.content)
        assertEquals("备注", row["subjectContent"]!!.jsonPrimitive.content)
        // issubmit 是数字 0；task.issave 反而是字符串 "0"
        assertEquals("0", row["issubmit"]!!.jsonPrimitive.content)
        assertFalse("issubmit 必须是数字 0，不能写成字符串", row["issubmit"]!!.jsonPrimitive.isString)
        val task = root["task"]!!.jsonObject
        assertEquals("sp1", task["id"]!!.jsonPrimitive.content)
        assertEquals("98", task["zpf"]!!.jsonPrimitive.content)
        assertEquals("0", task["issave"]!!.jsonPrimitive.content)
        assertTrue("task.issave 反过来必须是字符串", task["issave"]!!.jsonPrimitive.isString)
        assertEquals("60", task["pjsc"]!!.jsonPrimitive.content)
    }

}
