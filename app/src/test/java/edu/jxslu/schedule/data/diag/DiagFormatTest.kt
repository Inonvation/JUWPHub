package edu.jxslu.schedule.data.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 诊断日志行格式与字段脱敏（DESIGN §4.55）。 */
class DiagFormatTest {

    @Test
    fun line_hasTimeCategoryEventAndFields() {
        val line = DiagFormat.line(1000L, "http", "response", mapOf("status" to 200, "ms" to 35L))
        assertTrue(line.contains("\"t\":1000"))
        assertTrue(line.contains("\"cat\":\"http\""))
        assertTrue(line.contains("\"ev\":\"response\""))
        assertTrue(line.contains("\"status\":200"))
    }

    @Test
    fun line_redactsUrlBodyAndSensitiveFields() {
        val line = DiagFormat.line(
            1L,
            "http",
            "response",
            mapOf(
                "url" to "https://x.cn/api?token=abc&id=1",
                "body" to "{\"phone\":\"13812345678\",\"msg\":\"ok\"}",
                "password" to "secret",
            ),
        )
        assertFalse(line.contains("token=abc"))
        assertFalse(line.contains("13812345678"))
        assertFalse(line.contains("secret"))
        assertTrue(line.contains("token=***"))
    }

    @Test
    fun line_skipsNullFields() {
        val line = DiagFormat.line(1L, "app", "x", mapOf("a" to null, "b" to "v"))
        assertFalse(line.contains("\"a\""))
        assertTrue(line.contains("\"b\":\"v\""))
    }
}
