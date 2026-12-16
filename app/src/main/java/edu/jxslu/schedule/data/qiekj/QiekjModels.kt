package edu.jxslu.schedule.data.qiekj

import edu.jxslu.schedule.domain.MoneyFormat
import edu.jxslu.schedule.domain.PromotionLine
import kotlinx.serialization.Serializable

/**
 * 胖乖接口统一响应包与线上 DTO（DESIGN §4.10）。
 * 端点、字段名与参考实现 light-life Models.kt 一致；可能返回非字符串形态的字段
 * 统一挂 [LenientStringSerializer]。业务异常模型（TokenExpired 等）也在这里。
 */

@Serializable
data class ApiEnvelope<T>(
    val code: Int? = null,
    val msg: String? = null,
    val message: String? = null,
    val data: T? = null,
) {
    fun requireData(): T {
        if (data != null) return data
        val rawMsg = message ?: msg ?: "接口未返回 data"
        if (TokenExpiredException.isTokenExpired(code, rawMsg)) {
            throw TokenExpiredException(rawMsg)
        }
        error(rawMsg)
    }

    fun throwIfFailed() {
        if (code != null && code != 0 && code != 200) {
            val errorMsg = message ?: msg ?: "请求失败"
            if (TokenExpiredException.isTokenExpired(code, errorMsg)) {
                throw TokenExpiredException(errorMsg)
            }
            error(errorMsg)
        }
    }
}

// ── 登录 ──

@Serializable
data class LoginData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val token: String? = null,
)

// ── 资产 ──

@Serializable
data class BalanceData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val tokenCoin: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val integral: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val integralAmount: String? = null,
) {
    /** tokenCoin 为「分」，展示转元；解析失败显示 "-"（对齐参考实现）。 */
    val ticketText: String
        get() = tokenCoin?.toDoubleOrNull()?.let { MoneyFormat.yuanText(it / 100.0) } ?: "-"

    val pointsText: String get() = integral ?: "-"

    /**
     * 积分折算的可抵金额（元）——**服务端 `integralAmount` 直给**，不在本地算比例。
     * 语义出处：社区饮水脚本（3ryng1um/qiekj）注释「integralAmount是积分可抵的价格」。
     * 舍入到分后为 0.00 / 解析失败回 null，调用方隐藏后缀（不显示「约可抵扣 ¥0.00」）。
     */
    val pointsDeductText: String?
        get() = integralAmount?.toDoubleOrNull()?.takeIf { it >= 0.005 }?.let { MoneyFormat.yuanText(it) }
}

// ── 每日签到（2026-10-23）──

@Serializable
data class TodaySignInData(
    @kotlinx.serialization.Serializable(LenientBooleanSerializer::class) val isSignIn: Boolean? = null,
)

@Serializable
data class SignInActivityData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val id: String? = null,
)

@Serializable
data class SignInResultData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val totalIntegral: String? = null,
)

/**
 * 一次「每日签到」运行的结果；失败由仓库抛异常，这里只留展示文本与最新余额。
 *
 * [freshSignIn] 区分「本次真的签到成功」与「服务端幂等结果（今天已签）」——
 * 自动签到的成功提醒只在前者为 true 时发。积分缺位（解析失败/接口没给）回 null，
 * 展示层降级，不猜数。
 */
data class QiekjDailySignInResult(
    val signInText: String,
    val freshSignIn: Boolean = false,
    /** 今日签到可得积分（`signin/todaySignIntegral`，签到前取）。 */
    val gainedIntegral: String? = null,
    /** 签到后累计积分（`doUserSignIn` 的 `totalIntegral`）。 */
    val totalIntegral: String? = null,
    val balance: BalanceData? = null,
)

// ── 设备 ──

@Serializable
data class DeviceItem(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val goodsId: String? = null,
    @kotlinx.serialization.Serializable(LenientStringNonNullSerializer::class) val goodsName: String = "",
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val id: String? = null,
) {
    /** 列表选择/解锁流程统一用 goodsId，旧字段 id 作回退（对齐参考实现）。 */
    val effectiveGoodsId: String? get() = goodsId ?: id
}

@Serializable
data class SkuData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val skuId: String? = null,
)

@Serializable
data class GoodsDetailsData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val imei: String? = null,
    /**
     * 机型能否在 App 内结束用水（`goods/normal/details`，2026-10-16 起读）。
     * false 的机型平台必然拒绝 `goods/endWater`——实样 4072「结束失败，请在设备端操作结束」，
     * 结束分支据此改走「在设备上点击『结束』」引导，见 [shouldRequestRemoteEnd]。
     */
    @kotlinx.serialization.Serializable(LenientBooleanSerializer::class) val supportAppUserFinish: Boolean? = null,
)

// ── 开水流程 ──

@Serializable
data class UnlockData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val msgId: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val orderNo: String? = null,
)

@Serializable
data class SyncData(
    val workStatus: Int? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val identify: String? = null,
    /**
     * 会话状态机（2026-10-05 起解出来备用，UI 尚未读）。社区文档记录的样本：
     * 出水中 `status=1`，结束时 `status=5`；语义未验证。
     */
    val status: Int? = null,
    /**
     * 设备侧使用量（2026-10-05 起解出来备用，UI 尚未读）。
     * 社区文档记录的判据：`amount > 0` 表示实际用过水，`== 0` 表示解锁了却没出水，
     * `null` 表示还在工作中。单位未知，形态可能不是纯数字，故按宽松字符串读。
     */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val amount: String? = null,
)

/** 会话结束态：设备回报结束（2026-10-05 实测；出水中为 1，未开始为 6）。 */
const val SESSION_FINISHED_STATUS = 5

/**
 * 会话是否已经由设备回报结束。断电等设备不回应的情形下 `status` 会一直停在 1
 * （2026-10-05 实测，服务端 15 分钟都没关），所以只能拿它判「设备说结束了」，
 * 不能反过来判「设备在线」。
 */
fun isSessionFinished(sync: SyncData?): Boolean = sync?.status == SESSION_FINISHED_STATUS

/**
 * 手动结束时的收尾判定（2026-10-05 用户拍板）：
 * 设备刚好回报了结束且带单号，就照常结算读账单；否则按「未确认用水」收尾，不建单。
 */
fun shouldSettleOnManualStop(sync: SyncData?): Boolean =
    isSessionFinished(sync) && !sync?.identify.isNullOrBlank()

/**
 * 面板上「结束用水」已在**软件层面**结束后，仓库迟到的失败结果还要不要报到界面
 * （2026-11-06 用户口径）。
 *
 * 平台没有可靠的在线判据（`trade/check_device_status` 已于 2026-10-16 删除），
 * 误触开水时设备可能根本没出水——面板的「结束用水」不能等设备回报，点下即结束本地
 * 这一轮（停计时、清「出水中」登记、收面板）。但后台轮询不取消：设备真的出水时，
 * 迟到的**结算成功**照常建单落卡（账单照样显示）；**失败 / 未确认必须静默**，
 * 别把「设备未回报」这类错误卡再弹回已经结束的人面前。
 */
fun shouldReportFlowFailure(endedLocally: Boolean): Boolean = !endedLocally

/**
 * 轮询里 sync 无 data 时的处置（2026-10-09 实测）。
 *
 * 设备侧点「结算」后平台关闭会话，`goods/water/sync` 会回
 * `{"code":0,"msg":"成功","data":null}`——HTTP 200、业务成功、无数据。**这不是错误**：
 * 旧代码把无 data 当致命错误（`requireData` 抛「接口未返回 data」，诊断拿不到错误码
 * 显示「未知错误（code: -1）」），账单读不到、订单快照丢。
 */
enum class NoDataPollAction {
    /** 继续轮询：会话记录可能还没建立（设备尚未被平台登记）。 */
    KeepWaiting,

    /** 见过出水 → 会话已由设备侧结束，跳出轮询去建单读账单。 */
    Settle,

    /** 从未见过会话且持续无数据 → 按设备未启动 / 离线报错。 */
    AbortOffline,
}

/** 见过出水后，连续几次「无 data」就按会话已结束收尾（两次确认，防单次抖动）。 */
const val QIEKJ_EMPTY_DATA_SETTLE_STREAK = 2

/** 从未见到会话时，连续几次「无 data」就报设备未响应（轮询间隔 1s，约 20 秒）。 */
const val QIEKJ_EMPTY_DATA_ABORT_STREAK = 20

/** [NoDataPollAction] 的判定规则（纯函数，单测钉住；调用方按它决定继续等 / 收尾 / 报错）。 */
fun noDataPollAction(everWorked: Boolean, emptyStreak: Int): NoDataPollAction = when {
    everWorked && emptyStreak >= QIEKJ_EMPTY_DATA_SETTLE_STREAK -> NoDataPollAction.Settle
    emptyStreak >= QIEKJ_EMPTY_DATA_ABORT_STREAK -> NoDataPollAction.AbortOffline
    else -> NoDataPollAction.KeepWaiting
}

@Serializable
data class AfterPayCreatingData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val orderId: String? = null,
    /**
     * 服务端正式订单号（形如 062026...）。`goods/water/sync` 的 `identify` 只是建单凭据，
     * 不是最终订单号——`order/sync` 要用这里返回的单号（2026-12 参考实现口径）。
     */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val orderNo: String? = null,
    /** 后付订单状态：2=使用中/已完成，3=已完成；其他值需要再调 `order/sync` 推进。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val orderStatus: String? = null,
    /** 后付渠道（15=支付宝免密）；缺失时调用方按 15 兜底。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val payType: String? = null,
)

/** `order/sync` 的 data：`code == "0"` 表示后付已确认完成。 */
@Serializable
data class OrderSyncData(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val code: String? = null,
)

@Serializable
data class OrderDetailData(
    val tradeOrderItem: List<TradeOrderItem> = emptyList(),
    val promotionList: List<PromotionItem> = emptyList(),
    /** 服务端**现金**实付（DESIGN §4.10 账单口径）；缺失时回退 tradeOrderItem.realPrice。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val payPrice: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val payTypeName: String? = null,
    /** 小票（tokenCoin 余额）抵扣金额（DESIGN §4.10，2026-09-21 修订）；与 promotionList type=4 同源。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val tokenCoinDiscount: String? = null,
    /** 订单状态（2=使用中/已完成，3=已完成；官方 H5 状态表）。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val orderStatus: String? = null,
)

@Serializable
data class TradeOrderItem(
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val originPrice: String? = null,
    /** 现金实付（与 payPrice 一致；小票/积分全额支付时为 "0.00"）。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val realPrice: String? = null,
)

@Serializable
data class PromotionItem(
    val promotionType: Int? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val discountAmount: String? = null,
)

// ── 服务端账单历史（order/list，2026-10-14 反编译补出） ──

/** 分页信封（`ItemsList<T>`）：order/list 等列表接口的外层。 */
@Serializable
data class ItemsList<T>(
    val items: List<T> = emptyList(),
    val total: Int? = null,
)

/**
 * 服务端账单条目（`order/list` 的 OrderItemBean 子集）。
 * 只声明要展示的字段——完整 34 字段里其余与本页无关，`ignoreUnknownKeys` 会丢掉。
 * 时间/金额都是服务端字符串原样（形态未验证），展示层再解释。
 */
@Serializable
data class ServerOrderItem(
    /** 服务端订单标识：`order/detail` 的 `orderId`、`order/hidden` 的入参都用它。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val id: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val orderNo: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val machineName: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val shopName: String? = null,
    /** 标价（原价）。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val markPrice: String? = null,
    /** 现金实付（服务端口径）。 */
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val payPrice: String? = null,
    @kotlinx.serialization.Serializable(LenientStringSerializer::class) val createTime: String? = null,
    val orderStatus: Int? = null,
)

/**
 * 从 `order/list` 里按候选单号找本单（2026-12 设备侧结算后 `afterPay/creating` 偶发缺 orderId 的恢复路径）。
 *
 * 候选按优先级传入（`creating` 返回的正式单号 → `sync.identify` → `unlock.orderNo`），
 * 空串与空 id 的条目不参与匹配——宁缺勿错，不能把别的订单账单套到本次开水上。
 */
fun findOrderByOrderNos(items: List<ServerOrderItem>, orderNos: List<String>): ServerOrderItem? {
    for (raw in orderNos) {
        val orderNo = raw.trim()
        if (orderNo.isEmpty()) continue
        val hit = items.firstOrNull { it.orderNo?.trim() == orderNo && !it.id.isNullOrBlank() }
        if (hit != null) return hit
    }
    return null
}

/** 后付订单是否已结清（官方状态表：2=使用中/已完成，3=已完成）。 */
fun isOrderPaid(orderStatus: String?): Boolean = orderStatus?.trim() in ORDER_PAID_STATUSES

/** `order/sync` 的 data.code 为字符串 "0"（或裸数字 0）才算支付确认成功。 */
fun isOrderSyncSucceeded(code: String?): Boolean = code?.trim() == "0"

private val ORDER_PAID_STATUSES = setOf("2", "3")

// ── 订单快照（本地存储模型，含领域优惠明细） ──

@Serializable
data class OrderHistoryItem(
    val orderNo: String,
    val orderId: String,
    val goodsName: String,
    val originPrice: String,
    /** 小票支付金额（promotionList type=4）。 */
    val ticketCost: String,
    val integralCost: String,
    val otherPromotions: List<PromotionLine> = emptyList(),
    val completedAt: Long,
    /** 服务端**现金**实付口径（2026-09-20 起）；旧快照无此字段，decode 为 null 后回退本地公式。 */
    val realPrice: String? = null,
    /** 支付方式名（如「支付宝-代扣」），旧快照为 null。 */
    val payTypeName: String? = null,
    /** 小票（tokenCoin 余额）抵扣金额（2026-09-21 起语义修正），旧快照为 null。 */
    val tokenCoinDiscount: String? = null,
)

// ── 异常 ──

class UnlockException(
    message: String,
    val diagnosis: edu.jxslu.schedule.domain.DiagnosisResult,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * 用户手动结束等待（2026-10-05 用户拍板）：设备没回报结束，按「未确认用水」收尾。
 * 与 [UnlockException] 分开：这不是故障，界面不套失败卡的诊断与建议。
 */
class UnlockStoppedException(message: String = "已结束等待") : Exception(message)

/**
 * 开水流程的手动结束开关：UI 点「结束用水」置位，仓库在轮询循环里看到就进入结束分支
 * （支持远程关阀的机型发 `goods/endWater`，其余提示到设备上结束；两条路都继续等设备回报）。
 * 每次 [QiekjRepository.unlockDevice] 新建一个，流程结束即作废。
 */
class UnlockStopSignal {
    private val flag = java.util.concurrent.atomic.AtomicBoolean(false)
    val isRequested: Boolean get() = flag.get()
    fun request() {
        flag.set(true)
    }
}

/**
 * 是否值得请求平台远程关阀（2026-10-16）：机型明确不支持 App 结束
 * （`supportAppUserFinish=false`）时不发注定被拒的 `goods/endWater`
 * （实样 4072「结束失败，请在设备端操作结束」）；字段缺失（旧形态）按「尝试」处理，
 * 被拒也有设备端引导兜底。
 */
fun shouldRequestRemoteEnd(appEndSupported: Boolean?): Boolean = appEndSupported != false

class TokenExpiredException(
    message: String = "登录已失效，请重新登录",
    cause: Throwable? = null,
) : Exception(message, cause) {
    companion object {
        /**
         * 根因：服务端过期判定不返回统一错误码，靠 401/403 加中文文案关键词识别
         * （对齐参考实现启发式，误判面可控：只影响重新登录引导）。
         */
        fun isTokenExpired(code: Int?, message: String?): Boolean {
            if (code == 401 || code == 403) return true
            val msg = message?.lowercase() ?: return false
            if (msg.contains("未登录") || msg.contains("未登陆")) return true
            if (msg.contains("请先登录") || msg.contains("请先登陆")) return true
            if (msg.contains("token") && (msg.contains("过期") || msg.contains("无效")
                        || msg.contains("expired") || msg.contains("invalid"))
            ) return true
            return false
        }
    }
}
