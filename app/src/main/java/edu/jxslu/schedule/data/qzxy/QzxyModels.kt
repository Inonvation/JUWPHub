package edu.jxslu.schedule.data.qzxy

import edu.jxslu.schedule.data.qiekj.LenientStringSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * 趣智校园接口的响应包、线上 DTO 与业务异常（DESIGN §4.30）。
 *
 * 脏数据容错直接复用胖乖那套 [LenientStringSerializer]（同一工程里第二个会返回
 * 「数字当字符串」的第三方接口）。`data` 统一留成 [JsonElement]，由仓库层二次解码，
 * 这样单条接口返回结构与失败结构不一致时也不会把整个 envelope 解崩。
 */

@Serializable
data class QzxyEnvelope(
    val success: Boolean = false,
    val errorCode: Int = -1,
    val errorMessage: String? = null,
    val message: String? = null,
    val data: JsonElement? = null,
) {
    /** 服务端错误文案，两个字段名都可能出现。 */
    val text: String? get() = message ?: errorMessage

    /** 失败即抛；会话失效抛 [QzxySessionExpiredException]，其余抛 [QzxyApiException]。 */
    fun requireSuccess() {
        if (success && errorCode == 0) return
        val message = text ?: "请求失败（$errorCode）"
        if (QzxySessionExpiredException.matches(errorCode, message)) {
            throw QzxySessionExpiredException(message)
        }
        throw QzxyApiException(message, errorCode)
    }

    /**
     * 蓝牙消费上报只认强成功：`success && errorCode == 0`。
     *
     * 旧资料把 206 / 209 也列为部分学校的历史成功码，但 2026-12-16 新上传接口探针实测
     * 206 的文案是「未找到订单」。结算涉及钱和唯一的重试凭证，不能凭错误码猜成功：
     * 非 0 一律按失败处理、保留设备记录。
     */
    fun isUploadSuccess(): Boolean = success && errorCode == 0
}

class QzxyApiException(
    message: String,
    /** 服务端业务码；本地构造的异常（解析失败、缺字段）用 [LOCAL_ERROR_CODE]，避免被当成服务端 -1。 */
    val errorCode: Int = LOCAL_ERROR_CODE,
    cause: Throwable? = null,
) : Exception(message, cause) {
    companion object {
        const val LOCAL_ERROR_CODE: Int = Int.MIN_VALUE
    }
}

/**
 * 把服务端错误码翻译成用户能照着做的中文提示。
 *
 * 原始 `errorMessage` 仍保留在 [QzxyApiException.message] 里供诊断；界面只显示这里的结果。
 * 码值含义来自 2026-12-16 的真机与第三方实测（见 DESIGN §4.30）。
 */
object QzxyErrorCopy {
    fun forCode(code: Int, raw: String? = null): String = when (code) {
        QzxyApiException.LOCAL_ERROR_CODE -> raw?.takeIf { it.isNotBlank() } ?: "操作失败，请重试"
        -1 -> "服务端要求更新版本，请先更新 JUWPHub；仍失败就复制诊断"
        8 -> "登录已失效，请重新登录"
        170 -> "签名校验未通过，请重新登录后再试；仍失败就复制诊断"
        204 -> "余额不足，或上一笔预扣还没结算。请充值或稍后再试"
        206 -> "没找到对应订单，设备记录已保留。请确认账号和设备后再试"
        226 -> "这次结算没有通过，设备记录已保留。靠近热水器再点一次「重试结算」"
        307 -> "设备上有进行中的订单。先结束上一笔用水，再重新开阀"
        311 -> "设备正在刷卡，暂时不能用。请换一台或稍后再试"
        519 -> "服务端找不到这台热水器。请重新选择设备；仍不行就复制诊断"
        531 -> "操作太频繁，请停几秒再试"
        else -> raw?.takeIf { it.isNotBlank() } ?: "服务端返回错误 $code"
    }

    fun forThrowable(error: Throwable): String = when (error) {
        is QzxyApiException -> forCode(error.errorCode, error.message)
        is java.net.SocketTimeoutException -> "网络超时，请检查网络后重试"
        is java.net.UnknownHostException, is java.net.ConnectException -> "连不上服务端，请检查网络后重试"
        else -> error.message?.takeIf { it.isNotBlank() } ?: "操作失败，请重试"
    }
}

/**
 * 登录态失效。判定沿用胖乖同款启发式（HTTP 401/403 + 文案关键词），
 * **但显式排除含「签名」的文案**：蓝牙接口签名不通过时的措辞也带「过期」，
 * 那不是会话问题，不能把用户踢去重新登录。
 */
class QzxySessionExpiredException(
    message: String = "登录已失效，请重新登录",
    cause: Throwable? = null,
) : Exception(message, cause) {
    companion object {
        fun matches(code: Int?, message: String?): Boolean {
            if (code == 401 || code == 403) return true
            val msg = message ?: return false
            if (msg.contains("签名")) return false
            if (msg.contains("未登录") || msg.contains("未登陆")) return true
            if (msg.contains("请先登录") || msg.contains("请先登陆")) return true
            if (msg.contains("登录") && (msg.contains("过期") || msg.contains("失效"))) return true
            if (msg.contains("loginCode") && msg.contains("失效")) return true
            return false
        }
    }
}

// ── 登录 / 账号 ──

/**
 * 登录响应。两个形态并存：顶层直接给 `projectId/accountId`（旧），
 * 或包一层 `userAccount`（新）。仓库层 [QzxySession.from] 统一收敛。
 */
@Serializable
data class QzxyLoginData(
    @Serializable(LenientStringSerializer::class) val loginCode: String? = null,
    @Serializable(LenientStringSerializer::class) val v3LoginCode: String? = null,
    @Serializable(LenientStringSerializer::class) val telephone: String? = null,
    @Serializable(LenientStringSerializer::class) val telPhone: String? = null,
    @Serializable(LenientStringSerializer::class) val userId: String? = null,
    @Serializable(LenientStringSerializer::class) val v3UserId: String? = null,
    @Serializable(LenientStringSerializer::class) val accountId: String? = null,
    @Serializable(LenientStringSerializer::class) val projectId: String? = null,
    @Serializable(LenientStringSerializer::class) val name: String? = null,
    val userAccount: QzxyLoginData? = null,
)

@Serializable
data class QzxyBalance(
    @Serializable(LenientStringSerializer::class) val money: String? = null,
    @Serializable(LenientStringSerializer::class) val accountRealMoney: String? = null,
    @Serializable(LenientStringSerializer::class) val accountGivenMoney: String? = null,
) {
    val text: String get() = money ?: accountRealMoney ?: "-"
}

@Serializable
data class QzxyProjectInfo(
    @Serializable(LenientStringSerializer::class) val projectId: String? = null,
    @Serializable(LenientStringSerializer::class) val projectName: String? = null,
    @Serializable(LenientStringSerializer::class) val projectDescription: String? = null,
)

// ── 设备 ──

/**
 * `device/info/mac` 的响应。字段名取自公开实测；
 * `onlineStatusId` 与 `communicationTypeId` 用来判断设备是不是联网型。
 */
@Serializable
data class QzxyDeviceInfo(
    @Serializable(LenientStringSerializer::class) val deviceId: String? = null,
    @Serializable(LenientStringSerializer::class) val deviceName: String? = null,
    @Serializable(LenientStringSerializer::class) val deviceDesc: String? = null,
    @Serializable(LenientStringSerializer::class) val snCode: String? = null,
    @Serializable(LenientStringSerializer::class) val macAddress: String? = null,
    @Serializable(LenientStringSerializer::class) val bigTypeId: String? = null,
    @Serializable(LenientStringSerializer::class) val smallTypeId: String? = null,
    @Serializable(LenientStringSerializer::class) val bigTypeName: String? = null,
    @Serializable(LenientStringSerializer::class) val onlineStatusId: String? = null,
    @Serializable(LenientStringSerializer::class) val communicationTypeId: String? = null,
    @Serializable(LenientStringSerializer::class) val isMigrated: String? = null,
    @Serializable(LenientStringSerializer::class) val buildingName: String? = null,
    @Serializable(LenientStringSerializer::class) val floorName: String? = null,
    @Serializable(LenientStringSerializer::class) val roomName: String? = null,
    @Serializable(LenientStringSerializer::class) val projectName: String? = null,
    @Serializable(LenientStringSerializer::class) val withholdMoney: String? = null,
)

// ── 订单 ──

/**
 * 蓝牙下单响应。真正的开阀数据是 [downData]（完整线上帧 ASCII 的 hex 编码，解码后原样写设备），
 * [randomNumber] 是服务端回签的随机数，[autoDisConTime] 是自动关停秒数。
 */
@Serializable
data class QzxyRateOrderData(
    @Serializable(LenientStringSerializer::class) val downData: String? = null,
    @Serializable(LenientStringSerializer::class) val randomNumber: String? = null,
    @Serializable(LenientStringSerializer::class) val autoDisConTime: String? = null,
    @Serializable(LenientStringSerializer::class) val preDeductMoney: String? = null,
    @Serializable(LenientStringSerializer::class) val preDeductMoneySend: String? = null,
    @Serializable(LenientStringSerializer::class) val orderNo: String? = null,
    @Serializable(LenientStringSerializer::class) val rate: String? = null,
    @Serializable(LenientStringSerializer::class) val chargeMethod: String? = null,
    @Serializable(LenientStringSerializer::class) val consumeDate: String? = null,
    @Serializable(LenientStringSerializer::class) val useCount: String? = null,
)

/** 消费数据上报的结算响应。`consumeMoney` 单位是**厘**，展示前除 1000。 */
@Serializable
data class QzxyConsumeResult(
    @Serializable(LenientStringSerializer::class) val consumeMoney: String? = null,
    @Serializable(LenientStringSerializer::class) val preDeductMoney: String? = null,
    @Serializable(LenientStringSerializer::class) val preDeductMoneyAfter: String? = null,
    @Serializable(LenientStringSerializer::class) val orderNo: String? = null,
    @Serializable(LenientStringSerializer::class) val deviceSnCode: String? = null,
    @Serializable(LenientStringSerializer::class) val consumeTime: String? = null,
    @Serializable(LenientStringSerializer::class) val clData: String? = null,
)

@Serializable
data class QzxyBillList(
    val consumeBillDTO: QzxyBill? = null,
)

@Serializable
data class QzxyBill(
    @Serializable(LenientStringSerializer::class) val orderNo: String? = null,
    @Serializable(LenientStringSerializer::class) val consumeDate: String? = null,
    @Serializable(LenientStringSerializer::class) val consumeMoney: String? = null,
    @Serializable(LenientStringSerializer::class) val description: String? = null,
    @Serializable(LenientStringSerializer::class) val deviceDescription: String? = null,
)
