package edu.jxslu.schedule.data.qzxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-16 服务端收紧旧蓝牙接口后的官方 6.5.31 协议口径。
 *
 * 只读探针实测：旧路径 + android 全部回 `-1`；新路径 + android 6.5.31 + signParams1 新盐
 * 在合法 protocolType `10` 下对不存在设备回 `519 找不到设备`，说明已过版本/签名/硬件协议门。
 */
class QzxyApiConfigTest {

    @Test
    fun `rateOrder 走官方 Android 6点5点31 新链`() {
        assertEquals("android", QzxyApiConfig.PHONE_SYSTEM)
        assertEquals("6.5.31", QzxyApiConfig.VERSION)
    }

    @Test
    fun `已登录请求带 Config 头未登录不带`() {
        val headers = QzxyApiConfig.configHeaders("287")
        assertEquals("287", headers["Config-Project"])
        assertEquals(QzxyApiConfig.CONFIG_KEYS, headers["Config-Keys"])
        assertTrue(QzxyApiConfig.CONFIG_KEYS.contains("module_list"))
        assertTrue(QzxyApiConfig.configHeaders(null).isEmpty())
        assertTrue(QzxyApiConfig.configHeaders("").isEmpty())
    }

    @Test
    fun `Config 头取本次请求的 projectId 不依赖落盘会话`() {
        val get = okhttp3.Request.Builder()
            .url("https://v3-api.china-qzxy.cn/account/wallet?projectId=287")
            .build()
        assertEquals("287", qzxyProjectIdOf(get))

        val form = okhttp3.FormBody.Builder().add("projectId", "288").add("x", "1").build()
        val post = okhttp3.Request.Builder()
            .url("https://v3-api.china-qzxy.cn/order/bluetooth/app/upload/data")
            .post(form)
            .build()
        assertEquals("288", qzxyProjectIdOf(post))

        val login = okhttp3.Request.Builder()
            .url("https://v3-api.china-qzxy.cn/user/login")
            .post(okhttp3.FormBody.Builder().add("telephone", "x").build())
            .build()
        assertNull(qzxyProjectIdOf(login))
    }

    @Test
    fun `蓝牙开阀与上传走官方 6点5点31 新路径`() {
        val rate = QzxyApi::class.java.declaredMethods.first { it.name == "rateOrder" }
        val upload = QzxyApi::class.java.declaredMethods.first { it.name == "uploadConsume" }
        assertEquals(
            "order/bluetooth/app/downRate/rateOrder",
            rate.getAnnotation(retrofit2.http.POST::class.java)!!.value,
        )
        assertEquals(
            "order/bluetooth/app/upload/data",
            upload.getAnnotation(retrofit2.http.POST::class.java)!!.value,
        )
    }

    @Test
    fun `消费上报只认 success 且 errorCode 为零`() {
        assertTrue(QzxyEnvelope(success = true, errorCode = 0).isUploadSuccess())
        assertFalse(QzxyEnvelope(success = false, errorCode = 0).isUploadSuccess())
        assertFalse(QzxyEnvelope(success = true, errorCode = 206).isUploadSuccess())
        assertFalse(QzxyEnvelope(success = true, errorCode = 209).isUploadSuccess())
        // 206 的「未找到订单」说明订单没挂上，更不能当成功清记录。
        assertFalse(
            QzxyEnvelope(success = false, errorCode = 206, errorMessage = "未找到订单").isUploadSuccess(),
        )
        assertFalse(QzxyEnvelope(success = false, errorCode = 226).isUploadSuccess())
        assertFalse(QzxyEnvelope(success = false, errorCode = 8).isUploadSuccess())
    }

    @Test
    fun `常见服务端错误码翻译成可操作的中文提示`() {
        assertTrue(QzxyErrorCopy.forCode(-1, "系统版本错误").contains("更新版本"))
        assertTrue(QzxyErrorCopy.forCode(204, "金额不足").contains("余额不足"))
        assertTrue(QzxyErrorCopy.forCode(206, "未找到订单").contains("设备记录已保留"))
        assertTrue(QzxyErrorCopy.forCode(226, "加密校验失败").contains("记录已保留"))
        assertTrue(QzxyErrorCopy.forCode(226, "加密校验失败").contains("重试结算"))
        assertTrue(QzxyErrorCopy.forCode(307, "已有订单").contains("先结束上一笔"))
        assertTrue(QzxyErrorCopy.forCode(311, "刷卡中").contains("换一台"))
        assertTrue(QzxyErrorCopy.forCode(519, "找不到设备").contains("重新选择设备"))
        assertTrue(QzxyErrorCopy.forCode(531, "请不要连续点击").contains("停几秒"))
        // 未登记的错误码保留服务端原文，不吞诊断信息。
        assertEquals("服务端原始说明", QzxyErrorCopy.forCode(999, "服务端原始说明"))
    }

    @Test
    fun `异常对象优先按业务码翻译`() {
        val mapped = QzxyErrorCopy.forThrowable(QzxyApiException("系统版本错误", -1))
        assertTrue(mapped.contains("更新版本"))
        // 本地解析/缺字段异常不带服务端业务码，必须保留原始说明，不能被误报为版本问题。
        assertEquals(
            "缓存的 downData 无法解析",
            QzxyErrorCopy.forThrowable(QzxyApiException("缓存的 downData 无法解析")),
        )
        val timeout = QzxyErrorCopy.forThrowable(java.net.SocketTimeoutException("timeout"))
        assertTrue(timeout.contains("网络超时"))
    }
}
