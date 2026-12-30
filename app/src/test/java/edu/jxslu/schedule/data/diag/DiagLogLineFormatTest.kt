package edu.jxslu.schedule.data.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「查看最近日志」的行格式（DESIGN §4.55）：原始 JSON 行转成一句人话。 */
class DiagLogLineFormatTest {

    @Test
    fun httpLine_showsMethodUrlStatusAndCost() {
        val raw = "{\"t\":0,\"cat\":\"http\",\"ev\":\"response\",\"method\":\"GET\",\"url\":\"https://x.cn/api\",\"status\":200,\"ms\":35}"
        val line = DiagLogLineFormat.display(raw)
        assertTrue(line.contains("[http]"))
        assertTrue(line.contains("GET https://x.cn/api → 200 · 35ms"))
    }

    @Test
    fun httpFailed_showsError() {
        val raw = "{\"t\":0,\"cat\":\"http\",\"ev\":\"failed\",\"method\":\"GET\",\"url\":\"https://x.cn/api\",\"ms\":1200,\"error\":\"SocketTimeoutException\"}"
        val line = DiagLogLineFormat.display(raw)
        assertTrue(line.contains("失败 SocketTimeoutException"))
    }

    @Test
    fun webPageStart_showsOpenUrl() {
        val raw = "{\"t\":0,\"cat\":\"web\",\"ev\":\"page_start\",\"url\":\"https://jw.cn/xsMainV\"}"
        assertTrue(DiagLogLineFormat.display(raw).contains("打开 https://jw.cn/xsMainV"))
    }

    @Test
    fun bleNotify_usesSummary() {
        val raw = "{\"t\":0,\"cat\":\"ble\",\"ev\":\"notify\",\"hex\":\"aa\",\"summary\":\"功能码 01 成功\"}"
        assertTrue(DiagLogLineFormat.display(raw).contains("收到通知 功能码 01 成功"))
    }

    @Test
    fun nonJson_returnsRawText() {
        assertEquals("not json", DiagLogLineFormat.display("not json"))
    }
}
