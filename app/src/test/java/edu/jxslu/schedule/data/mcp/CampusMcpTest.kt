package edu.jxslu.schedule.data.mcp

import edu.jxslu.schedule.domain.*
import edu.jxslu.schedule.data.repo.ExamSnapshotStore.Snapshot
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CampusMcpTest {
    private val date = LocalDate.parse("2026-09-08")
    private val example = Course(1, "实验课样例", "教师样例", "测试教室", 1, 1, 2, setOf(1),
        isCustomTime = true, customStartTime = "09:15", customEndTime = "10:35",
        kind = CourseKind.Lab, remark = "私密备注")

    @Test fun scheduleHonorsFollowSuspensionAndExamPermission() {
        fun query(kind: OverrideKind) = campusSchedule(date, 1, SemesterConfig("2026-09-07"),
            listOf(example, example.copy(kind = CourseKind.Exam, name = "隐藏考试")),
            emptyList(), listOf(ScheduleOverride(fromDate = date.toString(), toDate = date.toString(),
                kind = kind, sourceWeek = 1, sourceWeekday = 1)))
        val result = query(OverrideKind.FOLLOW).toString()
        assertTrue(result.contains("实验课样例") && result.contains("09:15"))
        assertFalse(result.contains("隐藏考试") || result.contains("私密备注"))
        assertFalse(query(OverrideKind.SUSPENDED).toString().contains("实验课样例"))
        assertThrows(IllegalArgumentException::class.java) {
            campusSchedule(date, 8, null, emptyList(), emptyList(), emptyList())
        }
    }

    @Test fun scoresRespectTermAndLockedValues() {
        val score = ScoreRecord(term = "2026-2027-1", name = "例课", scoreStr = "优秀")
        val result = campusScores(listOf(score, score.copy(pendingReview = true, scoreStr = "锁定分数",
            gradePoint = 4.99), score.copy(term = "2025-2026-2", name = "旧课")), score.term).toString()
        assertTrue(result.contains("优秀"))
        assertFalse(result.contains("旧课") || result.contains("锁定分数") || result.contains("4.99"))
    }

    @Test fun examsAndProgressUseOnlyTheirOwnData() {
        val exam = ExamMapper.ExamEntry(name = "测试考试", date = "2026-10-12", seatNo = "A", room = "样例教室")
        assertTrue(campusExams(Snapshot("2026-2027-1", listOf(exam))).toString().contains("样例教室"))
        assertTrue("status" in campusExams(Snapshot()))
        val group = ScholarGroup("system", "通识", 1, requiredCredit = 30.0, earnedCredit = 12.5)
        val course = ScholarCourse("system", "通识", 1, name = "测试课程", credit = 2.5,
            status = ScholarCourseStatus.Ongoing.label, scoreText = "私密分数")
        val progress = campusProgress(listOf(group, group.copy(dimension = "nature")), listOf(course, course))
        assertEquals(30.0, progress.getValue("required").jsonPrimitive.double, 0.0)
        assertEquals(2.5, progress.getValue("ongoing").jsonPrimitive.double, 0.0)
        assertFalse(progress.toString().contains("私密分数"))
    }

    @Test fun errorsDoNotExposeDataOrAcceptInvalidArguments() = runBlocking {
        val rpc = CampusRpc({ CampusTool.entries.toSet() }) { _, _ -> error("内部报错样本") }
        suspend fun call(args: String) = rpc.handle(
            """{"jsonrpc":"2.0","id":"r","method":"tools/call","params":{"name":"get_schedule","arguments":$args}}"""
        )!!
        for (args in listOf("""{"date":"2026-02-31"}""", """{"days":"1"}""", """{"sql":"x"}""", "[]")) {
            assertTrue(call(args).contains("-32602"))
        }
        assertTrue(rpc.handle("{")!!.contains("-32700"))
        assertTrue(rpc.handle("invalid")!!.contains("-32700"))
        assertTrue(rpc.handle("[]")!!.contains("-32600"))
        val failed = call("{}")
        assertTrue(failed.contains("isError"))
        assertFalse(failed.contains("内部报错样本"))
    }

    @Test fun inFlightRevocationDiscardsResult() = runBlocking {
        var tools = setOf(CampusTool.Exams)
        val rpc = CampusRpc({ tools }) { _, _ ->
            tools = emptySet()
            buildJsonObject { put("secret", "私密") }
        }
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"get_exams"}}"""
        val reply = rpc.handle(request)!!
        assertTrue(reply.contains("-32602"))
        assertFalse(reply.contains("私密"))
    }

    @Test fun etaDiscoveryAuthCallsAndRevocation() = runBlocking {
        var token = "test-only"
        var enabled = setOf(CampusTool.Schedule)
        var calls = 0
        val records = mutableListOf<CampusCallRecord>()
        val rpc = CampusRpc({ enabled }) { _, _ ->
            calls++
            buildJsonObject { put("sample", "本地课表") }
        }
        val server = CampusServer({ token }, rpc, port = 0, record = { records += it })
        val port = server.bind()
        val job = launch(Dispatchers.IO) { server.serve() }
        val client = OkHttpClient()
        fun post(
            method: String, params: String = "{}", auth: String = "test-only",
            notify: Boolean = false, origin: String? = null, modern: Boolean = true,
            host: String = "127.0.0.1",
        ): Pair<Int, String> {
            val version = if (modern) "2026-07-28" else "2025-11-25"
            val arguments = Json.parseToJsonElement(params).jsonObject
            val decorated = buildJsonObject {
                arguments.forEach { (key, value) -> put(key, value) }
                if (modern) putJsonObject("_meta") {
                    put("io.modelcontextprotocol/protocolVersion", version)
                    putJsonObject("io.modelcontextprotocol/clientInfo") { put("name", "Eta"); put("version", "1") }
                    putJsonObject("io.modelcontextprotocol/clientCapabilities") {}
                }
            }
            val id = if (notify) "" else "\"id\":12,"
            val body = """{"jsonrpc":"2.0",$id"method":"$method","params":$decorated}"""
            val request = Request.Builder().url("http://$host:$port/mcp")
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json, text/event-stream")
                .header("Authorization", "Bearer $auth")
                .header("MCP-Protocol-Version", version)
                .header("Mcp-Method", method)
                .apply { arguments["name"]?.let { header("Mcp-Name", it.jsonPrimitive.content) } }
                .apply { if (origin != null) header("Origin", origin) }
                .build()
            return client.newCall(request).execute().use { it.code to it.body!!.string() }
        }
        try {
            assertEquals(403, post("tools/list", origin = "https://example.org").first)
            assertEquals(401, post("tools/list", auth = "wrong").first)
            assertEquals(listOf(Triple("认证", false, "令牌无效")), records.map { Triple(it.tool, it.ok, it.reason) })
            // 客户端把地址写成 localhost 也应放行；Host 校验仍只认回环。
            assertEquals(200, post("tools/list", host = "localhost").first)
            val list = Json.parseToJsonElement(post("tools/list").second).jsonObject
            assertEquals(12, list.getValue("id").jsonPrimitive.int)
            val catalog = list.getValue("result").jsonObject
            assertEquals("complete", catalog.getValue("resultType").jsonPrimitive.content)
            val tool = catalog.getValue("tools").jsonArray.single().jsonObject
            assertEquals("get_schedule", tool.getValue("name").jsonPrimitive.content)
            assertTrue(tool.getValue("annotations").jsonObject.getValue("readOnlyHint").jsonPrimitive.boolean)
            val args = """{"name":"get_schedule","arguments":{"date":"2026-09-08","days":2}}"""
            val reply = Json.parseToJsonElement(post("tools/call", args).second).jsonObject
            val content = reply.getValue("result").jsonObject.getValue("content").jsonArray.single().jsonObject
            assertTrue(content.getValue("text").jsonPrimitive.content.contains("本地课表"))
            val init = """{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"Eta","version":"1"}}"""
            assertTrue(post("initialize", init, modern = false).second.contains("2025-11-25"))
            assertEquals(202, post("notifications/initialized", notify = true, modern = false).first)
            assertTrue(post("tools/list", modern = false).second.contains("get_schedule"))
            assertTrue(post("tools/call", args, modern = false).second.contains("本地课表"))
            assertTrue(post("tools/call", """{"name":"get_schedule","arguments":{"days":50}}""").second.contains("-32602"))
            enabled = emptySet()
            assertTrue(post("tools/call", args).second.contains("-32602"))
            assertEquals(2, calls)
            token = "rotated"
            assertEquals(401, post("tools/list").first)
            assertTrue(post("unknown", auth = token).second.contains("-32601"))
        } finally {
            server.close()
            job.join()
        }
    }

    @Test fun recordsOnlyToolOutcomeAndNeverContent() = runBlocking {
        val records = mutableListOf<CampusCallRecord>()
        var enabled = setOf(CampusTool.Exams)
        var fail = true
        val rpc = CampusRpc(enabled = { enabled }, record = { records += it }) { _, _ ->
            if (fail) error("内部报错样本") else buildJsonObject { put("sample", "本地考试") }
        }
        fun request(name: String, args: String = "{}") =
            """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"$name","arguments":$args}}"""
        fun seen() = records.map { Triple(it.tool, it.ok, it.reason) }
        rpc.handle(request("get_exams"))
        rpc.handle(request("get_exams", """{"upcomingOnly":"x"}"""))
        rpc.handle(request("get_schedule"))
        rpc.handle(request("nope"))
        fail = false
        rpc.handle(request("get_exams"))
        enabled = emptySet()
        rpc.handle(request("get_exams"))
        rpc.handle("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")
        rpc.handle("""{"jsonrpc":"2.0","id":3,"method":"initialize","params":{}}""")
        assertEquals(
            listOf(
                Triple("get_exams", false, "读取失败"),
                Triple("get_exams", false, "参数错误"),
                Triple("get_schedule", false, "未授权"),
                Triple("未知工具", false, "未知工具"),
                Triple("get_exams", true, ""),
                Triple("get_exams", false, "未授权"),
                Triple("tools/list", true, ""),
                Triple("initialize", true, ""),
            ),
            seen(),
        )
        assertFalse(records.toString().contains("内部报错样本") || records.toString().contains("本地考试"))
    }
}
