package edu.jxslu.schedule.data.diag

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 诊断日志脱敏规则（DESIGN §4.55）：日志会导出给开发者，敏感值必须先打码。 */
class DiagRedactorTest {

    @Test
    fun redactText_masksPhoneStudentIdAndMac() {
        assertEquals("tel ***", DiagRedactor.redactText("tel 13812345678"))
        assertEquals("id ***", DiagRedactor.redactText("id 202212345678"))
        assertEquals("mac ***", DiagRedactor.redactText("mac AA:BB:CC:DD:EE:FF"))
    }

    @Test
    fun redactText_keepsOrdinaryText() {
        assertEquals("course 高等数学 page 3", DiagRedactor.redactText("course 高等数学 page 3"))
    }

    @Test
    fun sensitiveKey_matchesNamesAndSuffixes() {
        assertTrue(DiagRedactor.isSensitiveKey("password"))
        assertTrue(DiagRedactor.isSensitiveKey("access_token"))
        assertTrue(DiagRedactor.isSensitiveKey("refreshToken"))
        assertTrue(DiagRedactor.isSensitiveKey("xh"))
        assertFalse(DiagRedactor.isSensitiveKey("page"))
        assertFalse(DiagRedactor.isSensitiveKey("courseName"))
    }

    @Test
    fun redactUrl_masksSensitiveQueryAndKeepsRest() {
        val url = "https://jiaowu.juwp.edu.cn:81/jsxsd/xsks/xsksap_list?xnxqid=2026-2027-1&token=abc&sign=xyz".toHttpUrlOrNull()!!
        val redacted = DiagRedactor.redactUrl(url)
        assertEquals(
            "https://jiaowu.juwp.edu.cn:81/jsxsd/xsks/xsksap_list?xnxqid=2026-2027-1&token=***&sign=***",
            redacted,
        )
    }

    @Test
    fun redactUrlString_handlesRelativePath() {
        assertEquals("/jsxsd/xsks/list?xnxqid=1&key=***", DiagRedactor.redactUrlString("/jsxsd/xsks/list?xnxqid=1&key=abc"))
    }

    @Test
    fun redactJson_masksSensitiveKeysRecursively() {
        val raw = "{\"xh\":\"202212345678\",\"password\":\"p\",\"data\":{\"token\":\"t\",\"name\":\"张三\"},\"msg\":\"ok 13812345678\"}"
        val redacted = DiagRedactor.redactJson(raw)
        assertTrue(redacted.contains("\"xh\":\"***\""))
        assertTrue(redacted.contains("\"password\":\"***\""))
        assertTrue(redacted.contains("\"token\":\"***\""))
        assertTrue(redacted.contains("ok ***"))
        assertTrue(redacted.contains("张三"))
        assertFalse(redacted.contains("202212345678"))
        assertFalse(redacted.contains("13812345678"))
    }

    @Test
    fun redactJson_fallsBackToTextForHtml() {
        val html = "<html><body>13812345678</body></html>"
        assertEquals("<html><body>***</body></html>", DiagRedactor.redactJson(html))
    }
}
