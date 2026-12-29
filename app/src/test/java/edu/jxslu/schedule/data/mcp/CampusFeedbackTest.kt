package edu.jxslu.schedule.data.mcp

import edu.jxslu.schedule.data.repo.ExamSnapshotStore.Snapshot
import edu.jxslu.schedule.domain.ExamMapper.ExamEntry
import edu.jxslu.schedule.domain.ScoreRecord
import java.net.Socket
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.*
import org.junit.Test

class CampusFeedbackTest {
    private val term = "2026-2027-1"
    private val now = ZonedDateTime.parse("2026-10-12T10:00:00+08:00[Asia/Shanghai]")
    private val exam = ExamEntry(name = "例课", date = "2026-10-12", startTime = "10:00",
        endTime = "11:30", teacher = "示例老师", courseNo = "私有编号")

    @Test fun emptyCheckDoesNotPublishOrDestroyOlderBaseline() {
        val previous = Snapshot(term, listOf(exam))
        val next = previous.afterCheck("2026-2027-2", emptyList(), now.toInstant().toEpochMilli())
        assertEquals(previous.exams, next.exams)
        val empty = campusExams(next, now = now)
        assertEquals("2026-2027-2", empty["term"]!!.jsonPrimitive.content)
        assertEquals("2026-10-12", empty["lastCheckDate"]!!.jsonPrimitive.content)
        assertTrue(empty["exams"]!!.jsonArray.isEmpty())
        assertFalse(empty.toString().contains("例课"))
        assertTrue(campusExams(null).toString().contains("尚未同步"))
        assertTrue(campusExams(Snapshot(term)).toString().contains("暂无考试"))
    }

    @Test fun examsReportTimeAndWarnOnlyWithReason() {
        val future = exam.copy(date = "2026-10-13", seatNo = "A2")
        val past = exam.copy(startTime = "09:00", endTime = "10:00")
        val snapshot = Snapshot().afterCheck(term, listOf(future, exam, past), now.toInstant().toEpochMilli())
        val result = campusExams(snapshot, term, now)
        assertFalse("sourceNote" in result)
        assertFalse(result.toString().contains("私有编号"))
        assertEquals("Asia/Shanghai", result["timeZone"]!!.jsonPrimitive.content)
        val items = result["exams"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("finished", "ongoing", "upcoming"), items.map { it["status"]!!.jsonPrimitive.content })
        assertEquals("示例老师", items.first()["teacher"]!!.jsonPrimitive.content)
        assertFalse("seat" in items.first())
        assertEquals("A2", items.last()["seat"]!!.jsonPrimitive.content)
        assertTrue("sourceNote" in campusExams(snapshot, "2025-2026-2", now))
        assertTrue("sourceNote" in campusExams(snapshot, term, now.plusDays(8)))
        assertEquals(1, campusExams(snapshot, term, now, upcomingOnly = true)["exams"]!!.jsonArray.size)
    }

    @Test fun singleDigitExamHoursStillReportStatusAndSort() {
        // 教务时刻可能不给小时补零（8:30）；状态判定与排序都得按 08:30 算。
        val early = exam.copy(name = "早场", startTime = "8:30", endTime = "9:55")
        val late = exam.copy(name = "十点场", startTime = "10:00", endTime = "11:30")
        val snapshot = Snapshot().afterCheck(term, listOf(late, early), now.toInstant().toEpochMilli())
        val items = campusExams(snapshot, term, now)["exams"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("早场", "十点场"), items.map { it["name"]!!.jsonPrimitive.content })
        assertEquals(listOf("finished", "ongoing"), items.map { it["status"]!!.jsonPrimitive.content })
    }

    @Test fun scoreSummaryUsesAppRulesAndMissingTermsAreDistinct() {
        val row = ScoreRecord(term = term, name = "例课", score = 80.0, credit = 2.0, gradePoint = 3.0)
        val records = listOf(row, row.copy(category = "通识任选", gradePoint = 1.0),
            row.copy(pendingReview = true, gradePoint = 4.99))
        val result = campusScores(records, null)
        assertEquals(2, result["count"]!!.jsonPrimitive.int)
        assertEquals(4.0, result["totalCredits"]!!.jsonPrimitive.double, 0.0)
        assertEquals(3.0, result["weightedGPA"]!!.jsonPrimitive.double, 0.0)
        assertEquals(3, result["scores"]!!.jsonArray.size)
        val summary = campusScores(records, null, includeFreeElectives = true)
        assertEquals(2.0, summary["weightedGPA"]!!.jsonPrimitive.double, 0.0)
        assertEquals(3, summary["scores"]!!.jsonArray.size)
        val totals = campusScores(records, null, summaryOnly = true)
        assertFalse("scores" in totals)
        assertEquals(result - "scores", totals)
        assertFalse("availableTerms" in campusScores(emptyList(), null))
        assertEquals(JsonPrimitive(term), campusScores(records, "2024-2025-1")["availableTerms"]!!.jsonArray.single())
    }

    @Test fun hardLimitsApplyToNestedFreeTextWithoutHidingNormalFields() {
        val privateValues = listOf("示例用户", "TEST123", "虚构一班")
        val unsafe = privateValues + listOf("Bearer sample", "Cookie: abc", "x@example.org",
            "138 0000 0000", "学号：abc", "token=secret", "身份证号样例", "密码：示例", "令牌样例", "Token sample", "寝室地址")
        val result = protectCampusData(buildJsonObject {
            putJsonArray("rows") {
                (unsafe + "密码学").forEach { addJsonObject { put("name", it) } }
            }
        }, privateValues)
        for (value in unsafe) assertFalse(result.toString().contains(value))
        assertTrue(result.toString().contains("密码学"))
    }

    @Test fun argumentErrorsGuideCorrectionWithoutEcho() = runBlocking {
        val rpc = CampusRpc({ CampusTool.entries.toSet() }) { _, input ->
            buildJsonObject { put("ok", input.term == null) }
        }
        suspend fun call(tool: String, args: String) = rpc.handle(
            """{"jsonrpc":"2.0","method":"tools/call","id":1,"params":{"name":"$tool","arguments":$args}}"""
        )!!
        assertTrue(call("get_scores", """{"term":"  "}""").contains("true"))
        assertTrue(call("get_scores", """{"summaryOnly":"true"}""").contains("-32602"))
        assertTrue(call("get_schedule", """{"days":8}""").contains("1..7"))
        assertTrue(call("get_schedule", """{"date":"2026-02-31"}""").contains("YYYY-MM-DD"))
        assertTrue(call("get_scores", """{"term":"private"}""").contains("YYYY-YYYY"))
        assertFalse(call("get_scores", """{"term":"private"}""").contains("private"))
        assertTrue(call("get_exams", """{"upcomingOnly":"false"}""").contains("-32602"))
        assertTrue(call("get_scores", """{"keyword":"x"}""").contains("-32602"))
    }

    @Test fun occupiedPortSlowPeerAndParallelEtaCalls() = runBlocking {
        val arrived = AtomicInteger()
        val overlap = CompletableDeferred<Unit>()
        val rpc = CampusRpc({ CampusTool.entries.toSet() }) { tool, _ ->
            if (arrived.incrementAndGet() == 2) overlap.complete(Unit)
            withTimeout(5000) { overlap.await() }
            buildJsonObject { put("tool", tool.key) }
        }
        val busy = CampusServer({ "example" }, rpc, 0)
        val preferred = busy.bind()
        val server = CampusServer({ "example" }, rpc, preferred)
        val port = server.bind()
        assertNotEquals(preferred, port)
        val job = launch(Dispatchers.IO) { server.serve() }
        val client = OkHttpClient()
        val slow = Socket("127.0.0.1", port)
        fun post(body: String, auth: String = "example") = client.newCall(Request.Builder()
            .url("http://127.0.0.1:$port/mcp").header("Authorization", "Bearer $auth")
            .header("Accept", "application/json, text/event-stream")
            .post(body.toRequestBody("application/json".toMediaType())).build()).execute().use {
                it.code to it.body!!.string()
            }
        try {
            val get = Request.Builder().url(CampusServer.url(port)).get().build()
            client.newCall(get).execute().use {
                assertEquals(405, it.code)
                assertEquals("POST", it.header("Allow"))
                assertTrue(it.body!!.string().contains("POST"))
            }
            val auth = post("{}", "invalid")
            assertEquals(401, auth.first)
            assertTrue(auth.second.contains("Bearer"))
            val big = post("x".repeat(65537))
            assertEquals(413, big.first)
            assertTrue(big.second.contains("65536"))
            (1..40).map { id ->
                async(Dispatchers.IO) {
                    val tool = CampusTool.entries[id % 4].key
                    val reply = post("""{"jsonrpc":"2.0","id":$id,"method":"tools/call","params":{"name":"$tool"}}""")
                    assertEquals(200, reply.first)
                    assertTrue(reply.second.contains(tool))
                    val json = Json.parseToJsonElement(reply.second).jsonObject
                    assertEquals(id, json["id"]!!.jsonPrimitive.int)
                    assertEquals(JsonPrimitive(false), json["result"]!!.jsonObject["isError"])
                }
            }.awaitAll()
            assertEquals(40, arrived.get())
        } finally {
            server.close()
            busy.close()
            slow.close()
            job.join()
        }
    }
}
