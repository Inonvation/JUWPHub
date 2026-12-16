package edu.jxslu.schedule.data.qiekj

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import edu.jxslu.schedule.data.net.AppHttp
import edu.jxslu.schedule.data.session.SessionExpiryStore
import edu.jxslu.schedule.data.session.SessionService
import edu.jxslu.schedule.domain.DiagnosisResult
import edu.jxslu.schedule.domain.PromotionLine
import edu.jxslu.schedule.domain.UnlockResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.io.File

class NotLoggedInException(message: String = "请先登录") : Exception(message)

/**
 * 胖乖生活仓库：登录态、余额、历史设备、开水全流程与每日签到（DESIGN §4.10）。
 *
 * 开水调用链的顺序以参考实现 light-life unlockDevice 为准（2026-12 按官方行为补 order/sync），**不可调整**：
 * latestUsed → skus → sync(预检，可失败) → details(imei / 机型能力) → 积分风控 → 开后付 →
 * 位置风控 → unlock → 轮询 sync(等 workStatus 离开 2) → afterPay/creating → order/sync →
 * order/detail → 写本地订单快照。前置步骤里风控/后付/位置任一失败都阻断；预检失败仅记录不阻断。
 * 设备侧结算后 afterPay/creating 偶发缺 orderId：按候选单号从 order/list 找回订单 id，
 * 不把已出水的这一笔当失败丢掉（2026-12）。
 * 轮询遇到 sync 无 data（设备侧结算关闭会话，2026-10-09 实测）按「会话已结束」收尾，
 * 不当致命错误，见 [noDataPollAction]。
 *
 * debug 包另挂 [QiekjDebugDumpInterceptor]，把只读查询与开水链路的响应体原文落到
 * `filesDir/qiekj_debug/`（2026-10-05，为确认设备状态字段而加）。
 */
class QiekjRepository(
    private val tokenStore: QiekjTokenStore,
    private val orderHistoryStore: QiekjOrderHistoryStore,
    /**
     * debug 专用样本目录（`filesDir/qiekj_debug`，见 [QiekjDebugDumpInterceptor]）。
     * release 传 null，一个字节都不落盘。
     */
    private val debugDumpDir: File? = null,
    /** 「登录状态已过期」留痕（见 [SessionExpiryStore]）：失效当场写、进页消费。 */
    private val expiry: SessionExpiryStore? = null,
) {
    private val api: QiekjApi
    /** 签到专用：Version=1.123.0 + 官方 `&` 拼接；与开水链路的 1.60.3 无分隔签名隔离。 */
    private val pointsApi: QiekjApi

    init {
        // BASIC 级日志只打请求行不打 header，token/sign 不会进 Logcat（DESIGN 5 隐私要求）
        val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        // 共享池派生：只叠自己的头部注入与日志拦截器
        val client = AppHttp.withInterceptors(
            QiekjHeaderInterceptor(tokenProvider = { tokenStore.readToken() }),
            logging,
            *listOfNotNull(debugDumpDir?.let { QiekjDebugDumpInterceptor(it) }).toTypedArray(),
        ).newBuilder().build()
        api = buildApi(client)
        val pointsClient = AppHttp.withInterceptors(
            QiekjHeaderInterceptor(
                tokenProvider = { tokenStore.readToken() },
                version = QiekjApiConfig.POINTS_VERSION,
                signPathSeparator = "&",
            ),
            logging,
            *listOfNotNull(debugDumpDir?.let { QiekjDebugDumpInterceptor(it) }).toTypedArray(),
        ).newBuilder().build()
        pointsApi = buildApi(pointsClient)
    }

    private fun buildApi(client: OkHttpClient): QiekjApi =
        Retrofit.Builder()
            .baseUrl(QiekjApiConfig.BASE_URL)
            .client(client)
            .addConverterFactory(QiekjJson.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(QiekjApi::class.java)

    // ── 登录态 ──

    /**
     * 登录态（进程级共享）：token 落盘/清除后就地翻转。
     *
     * 今日页开水卡与开水页（SubpageActivity 独立窗口）各持一份 `WaterViewModel`，
     * 两边共用的只有这个仓库单例。没有这条流，一边登录另一边要重启应用才对得上
     * （重建 ViewModel 时重读 token）。
     */
    private val _loggedIn = MutableStateFlow(tokenStore.readToken() != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    fun readPhone(): String? = tokenStore.readPhone()

    /** 只读口：已登录的 token，供「复制 Token」迁移到另一台设备用。不走网络、不打日志。 */
    fun readToken(): String? = tokenStore.readToken()?.takeIf { it.isNotBlank() }

    /** 落盘 token 并翻转登录态。只在**已确认 token 有效**时调用，见 [validateToken]。 */
    fun saveToken(token: String) {
        tokenStore.saveToken(token)
        expiry?.clear(SessionService.Qiekj)
        _loggedIn.value = true
    }

    fun savePhone(phone: String) = tokenStore.savePhone(phone)

    /** 退出：token、登录态与快照一并清（对齐参考实现；快照依赖登录态存在意义不大）。 */
    fun logout() {
        tokenStore.clear()
        orderHistoryStore.clearAll()
        expiry?.clear(SessionService.Qiekj)
        _loggedIn.value = false
    }

    /**
     * 服务端判定 token 失效（401/403 或「请先登录」）：清登录态并留一条「已过期」标记，
     * 供下次进页提示（2026-10-21）。与 [logout] 的区别只在标记——主动退出不该提示过期。
     */
    fun markExpired() {
        tokenStore.clear()
        orderHistoryStore.clearAll()
        expiry?.mark(SessionService.Qiekj)
        _loggedIn.value = false
    }

    private fun requireToken(): String =
        tokenStore.readToken()?.takeIf { it.isNotBlank() } ?: throw NotLoggedInException()

    /**
     * Token 粘贴登录的唯一校验方式：直接查余额，余额能查通即 token 有效。
     *
     * 传 [token] 而不是从存储读，是为了**先验后存**：一落盘 [loggedIn] 就翻转，
     * 今日页开水卡立刻切到已登录形态并开始拉余额/设备，验失败再回滚就是一次可见的闪跳。
     */
    suspend fun validateToken(token: String) {
        api.queryBalance(token).throwIfFailed()
    }

    // ── 登录 / 资产 / 设备 ──

    suspend fun sendCode(phone: String) {
        api.sendCode(phone = phone).throwIfFailed()
    }

    suspend fun login(phone: String, code: String): String {
        val token = api.login(phone = phone, verify = code).requireData().token
            ?: error("登录成功但未返回 token")
        saveToken(token)
        return token
    }

    suspend fun queryBalance(): BalanceData {
        val resp = api.queryBalance(requireToken())
        resp.throwIfFailed()
        return resp.requireData()
    }

    /**
     * 今天是否已签到（`signin/todaySignIn` 的只读判定，2026-11-07）。
     *
     * 签到页进页 / 登录 / 下拉刷新各问一次，用它把签到行摆成「已签到」：自动签到在主窗口
     * `onResume` 就跑完了，页面自己从没点过签到，光看本地状态永远是「签到」。
     * 判定失败照常抛（Token 失效由调用方统一处理），不在这里猜结论。
     */
    suspend fun isSignedInToday(): Boolean {
        val resp = pointsApi.todaySignIn(requireToken())
        resp.throwIfFailed()
        return resp.data.decodeObjectOrNull(TodaySignInData.serializer())?.isSignIn == true
    }

    /**
     * 每日签到（2026-10-23）：只做签到 + 余额，不碰任务/领奖。
     *
     * - `signin/todaySignIn` 先判今天是否已签；
     * - 未签才走 `signin/signInAcList` 取活动 id，再 `signin/doUserSignIn`；
     *   `code=33001` 是服务端幂等结果（今天已签），按成功处理；
     * - 未签时顺手 best-effort 问一次 `signin/todaySignIntegral`（今日可得积分），
     *   失败不阻断签到——它只服务「+X 积分」的提醒展示。
     *
     * 结果带 [QiekjDailySignInResult.freshSignIn]（本次真签到）与两个积分字段；
     * 「今天已签」的两条路 freshSignIn=false，自动签到的成功提醒只看它。
     *
     * 由用户手动触发，或由「打开软件自动签到」在当天首次前台时触发；
     * 不循环、不批量，验证码/风控不绕过。
     */
    suspend fun runDailySignIn(includeBalance: Boolean = true): QiekjDailySignInResult {
        val token = requireToken()

        val today = pointsApi.todaySignIn(token)
        today.throwIfFailed()
        val todayData = today.data.decodeObjectOrNull(TodaySignInData.serializer())

        var gained: String? = null
        var total: String? = null
        val freshSignIn: Boolean
        val signInText = if (todayData?.isSignIn == true) {
            freshSignIn = false
            "签到：今天已签过"
        } else {
            // 只服务展示，失败不挡签到
            gained = runCatching {
                val integral = pointsApi.todaySignIntegral(token)
                integral.throwIfFailed()
                integral.data.decodePrimitiveTextOrNull()
            }.getOrNull()
            val activity = pointsApi.signInActivities(token)
            activity.throwIfFailed()
            val activityData = activity.data.decodeObjectOrNull(SignInActivityData.serializer())
            val activityId = activityData?.id?.takeIf { it.isNotBlank() } ?: "600001"
            val result = pointsApi.doUserSignIn(token = token, activityId = activityId)
            when (result.code) {
                0, 200 -> {
                    freshSignIn = true
                    val resultData = result.data.decodeObjectOrNull(SignInResultData.serializer())
                    total = resultData?.totalIntegral?.takeIf { it.isNotBlank() }
                    "签到成功：activityId=$activityId，累计积分 ${total ?: "-"}"
                }
                33001 -> {
                    freshSignIn = false
                    "签到：服务端确认今天已签"
                }
                else -> {
                    result.throwIfFailed()
                    freshSignIn = false
                    "签到：未知状态"
                }
            }
        }

        val balance = if (!includeBalance) null else try {
            queryBalance()
        } catch (e: CancellationException) {
            throw e
        } catch (e: TokenExpiredException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        return QiekjDailySignInResult(
            signInText = signInText,
            freshSignIn = freshSignIn,
            gainedIntegral = gained,
            totalIntegral = total,
            balance = balance,
        )
    }

    suspend fun latestDevices(): List<DeviceItem> {
        val resp = api.getLatestUsed(token = requireToken())
        resp.throwIfFailed()
        return resp.data ?: emptyList()
    }

    fun orderHistory(): List<OrderHistoryItem> = orderHistoryStore.list()

    // ── 开水全流程 ──

    /**
     * 一键开水。挂在调用方协程上（页面级生命周期），轮询期间协程取消即停止观察，
     * 但服务端会继续按 165s 超时自动关阀结算，不会出现"关不上水"。
     *
     * [stopSignal] 是 UI 的「结束用水」（2026-10-05 起，2026-10-16 改）：
     * - 机型不支持 App 结束（`supportAppUserFinish=false`）：不发注定被拒的
     *   `goods/endWater`，提示「请在设备上点击『结束』」并**继续轮询**，
     *   等设备回报结束照常结算读账单；
     * - 支持（或字段缺失）：best-effort 请求远程关阀，被平台拒绝同样退回
     *   设备端提示继续等——2026-10-16 前这里直接抛错收尾，被拒即丢单，是当时的真 bug；
     * - 只有「平台已受理但 [REMOTE_END_WAIT_MS] 内设备没回报」才抛
     *   [UnlockStoppedException] 交给调用方按「未确认用水」收尾。
     */
    suspend fun unlockDevice(
        device: DeviceItem,
        usePoints: Boolean,
        stopSignal: UnlockStopSignal? = null,
        onStep: suspend (String) -> Unit,
    ): UnlockResult = withContext(Dispatchers.IO) {
        val token = requireToken()
        val goodsId = device.effectiveGoodsId ?: error("设备缺少 goodsId")

        onStep("正在获取 SKU")
        val skuId = api.goodsid2sku(goodsId = goodsId, token = token).requireData()
            .firstOrNull()?.skuId ?: error("未获取到 skuId")

        // 预检失败不阻断流程：设备忙/离线等情况在 unlock 或轮询阶段有更准确的报错
        onStep("正在检测设备状态")
        runCatching { api.syncWater(skuId = skuId, token = token) }

        onStep("正在读取设备信息")
        val details = api.getGoodsDetails(goodsId = goodsId, token = token).requireData()
        val imei = details.imei ?: error("未获取到 imei")
        // 机型能否在 App 内结束用水（2026-10-16）：false 的机型平台必然拒绝远程关阀，
        // 结束分支据此跳过 endWater、改走设备端引导
        val appEndSupported = details.supportAppUserFinish

        onStep("正在检查积分")
        api.checkUserIsRisk(token).throwIfFailed()

        onStep("正在开通后付")
        api.addUserAfterPayChannel(token = token).throwIfFailed()

        onStep("正在检查位置风控")
        api.isCheckLocation(imei = imei, token = token).throwIfFailed()

        onStep("正在启动出水")
        val promotions = if (usePoints) PROMOTIONS_WITH_POINTS else PROMOTIONS_WITHOUT_POINTS
        val unlock = api.unlockWater(skuId = skuId, promotions = promotions, token = token)
            .requireData()
        val orderNo = unlock.orderNo ?: error("未获取到订单号")
        onStep("设备已启动，等待使用结束")

        delay(2_000)

        // 轮询：workStatus==2 表示出水中；必须记录 everWorked，
        // 否则设备从未启动时会被误判为"用完了"（对齐参考实现）。
        //
        // 注意 workStatus 说的是「服务端会话开着」，设备断电时也一直回 2
        // （2026-10-05 实测，15 分钟不变）。会话真结束的标志是 status==5，
        // 见 isSessionFinished / shouldSettleOnManualStop。
        //
        // 无 data 的响应不是错误（2026-10-09 实测）：设备侧点「结算」后平台关闭会话，
        // sync 回 {code:0,msg:"成功",data:null}。处置见 [noDataPollAction]——
        // 见过出水就收尾走结算（用最后已知单号），从未见到才按设备未响应报错。
        var lastStatus: SyncData? = null
        var everWorked = false
        var attempts = 0
        var emptyStreak = 0
        // 手动结束（2026-10-16 改）：机型支持才请求远程关阀（goods/endWater），
        // 不支持或平台拒绝都退回「在设备上点击『结束』」引导并**继续轮询**等设备回报，
        // 照常结算读账单（旧实现被拒即抛错收尾，账单丢单，2026-10-16 用户实测报障）。
        // remoteEndAttempted 保证只发一次；remoteEndOk + remoteEndDeadline 只管
        // 「平台已受理」这条路的技术超时。
        var remoteEndAttempted = false
        var remoteEndOk = false
        var remoteEndDeadline = 0L
        var endWaitStep: String? = null
        val idleWorkingStep = if (shouldRequestRemoteEnd(appEndSupported)) {
            "设备工作中，正在等待完成"
        } else {
            "设备工作中；如需结束，请在设备上点击『结束』"
        }
        while (true) {
            val envelope = diagnosed(
                step = "设备状态轮询",
            ) {
                api.syncWater(skuId = skuId, token = token).also { it.throwIfFailed() }
            }
            attempts++
            val sync = envelope.data
            if (sync == null) {
                emptyStreak++
                when (noDataPollAction(everWorked, emptyStreak)) {
                    NoDataPollAction.Settle -> break
                    NoDataPollAction.AbortOffline ->
                        throw diagnosedOf(Exception("设备未启动或未响应，可能已离线"), "设备状态轮询")
                    NoDataPollAction.KeepWaiting -> Unit
                }
                if (attempts >= MAX_POLL_ATTEMPTS) {
                    throw diagnosedOf(Exception("设备使用超时（${MAX_POLL_ATTEMPTS} 秒）"), "设备状态轮询")
                }
                delay(1_000)
                continue
            }
            emptyStreak = 0
            lastStatus = sync
            if (sync.workStatus == 2) everWorked = true
            if (attempts >= MAX_POLL_ATTEMPTS) {
                throw diagnosedOf(Exception("设备使用超时（${MAX_POLL_ATTEMPTS} 秒）"), "设备状态轮询")
            }
            // 手动结束（2026-10-16）：机型支持才请求远程关阀；不支持 / 被拒都退回设备端引导。
            // 三条路都在下一轮继续轮询，设备回报结束态（shouldSettleOnManualStop）即跳出结算。
            if (stopSignal?.isRequested == true) {
                if (!remoteEndAttempted) {
                    remoteEndAttempted = true
                    if (shouldRequestRemoteEnd(appEndSupported)) {
                        onStep("正在结束用水，等待设备回报")
                        remoteEndOk = try {
                            api.endWater(goodsId = goodsId, token = token).throwIfFailed()
                            true
                        } catch (e: TokenExpiredException) {
                            throw e
                        } catch (e: Throwable) {
                            false
                        }
                        endWaitStep = if (remoteEndOk) {
                            remoteEndDeadline = System.currentTimeMillis() + REMOTE_END_WAIT_MS
                            "正在结束用水，等待设备回报"
                        } else {
                            "结束请求未被平台受理：请在设备上点击『结束』，等待设备回报"
                        }
                    } else {
                        endWaitStep = "该机型不支持 App 结束：请在设备上点击『结束』，等待设备回报"
                    }
                }
                if (shouldSettleOnManualStop(sync)) break
                if (remoteEndOk && System.currentTimeMillis() >= remoteEndDeadline) {
                    throw UnlockStoppedException("已请求结束用水，设备未回报结束，账单以平台为准")
                }
                // 平台未受理 / 机型不支持：不再中断等待（旧实现在这里抛错丢单），
                // 继续按 endWaitStep 提示并轮询，等设备侧结束或 165s 服务端兜底
            } else if (sync.workStatus != 2) {
                break
            }
            onStep(endWaitStep ?: idleWorkingStep)
            delay(1_000)
        }

        if (!everWorked) {
            throw diagnosedOf(Exception("设备未启动或未响应，可能已离线"), "设备状态轮询")
        }

        val createStep = "正在创建后付订单"
        onStep(createStep)
        val identifyOrderNo = lastStatus?.identify?.takeIf { it.isNotBlank() }
        val unlockOrderNo = orderNo.takeIf { it.isNotBlank() }
        val initialOrderNo = identifyOrderNo ?: unlockOrderNo
            ?: throw diagnosedOf(Exception("未获取到订单号"), createStep)
        var created = requestAfterPay(token = token, orderNo = initialOrderNo, step = createStep)
        var orderId = created.orderId
        var realOrderNo = created.orderNo ?: initialOrderNo
        var orderStatus = created.orderStatus
        var payType = created.payType ?: DEFAULT_AFTER_PAY_TYPE

        if (orderId == null) {
            // 设备侧已结算时平台可能已经建单，creating 会回 data 但不带 orderId（2026-12 用户报障）。
            // 水已经出了，不能把这一笔当失败丢掉：按候选单号到服务端账单里找回订单 id。
            for (round in 0 until ORDER_CREATE_ATTEMPTS) {
                onStep("正在查询服务端账单")
                val candidates = listOfNotNull(created.orderNo, identifyOrderNo, unlockOrderNo).distinct()
                val recovered = diagnosed(step = "正在查询服务端账单") {
                    recoverOrderFromServer(token, candidates)
                }
                val recoveredId = recovered?.id?.trim().orEmpty()
                if (recoveredId.isNotEmpty()) {
                    orderId = recoveredId
                    realOrderNo = recovered?.orderNo?.takeIf { it.isNotBlank() } ?: realOrderNo
                    orderStatus = null
                    break
                }
                if (round == ORDER_CREATE_ATTEMPTS - 1) break
                // 平台异步建单：隔一拍用同一 orderNo 再试一次 creating（同一会话幂等）
                delay(ORDER_CREATE_RETRY_MS)
                onStep(createStep)
                created = requestAfterPay(token = token, orderNo = initialOrderNo, step = createStep)
                if (created.orderId != null) {
                    orderId = created.orderId
                    realOrderNo = created.orderNo ?: realOrderNo
                    orderStatus = created.orderStatus
                    payType = created.payType ?: payType
                    break
                }
            }
            if (orderId == null) {
                val suffix = created.error?.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
                throw diagnosedOf(Exception("未获取到 orderId$suffix"), createStep)
            }
        }

        if (!isOrderPaid(orderStatus)) {
            onStep("正在完成支付")
            syncOrderPayment(token = token, orderNo = realOrderNo, payType = payType)
        }

        onStep("正在查询订单详情")
        val finalOrderId = orderId!!
        val detail = diagnosed(step = "正在查询订单详情") {
            val resp = api.orderDetail(orderId = finalOrderId, token = token)
            resp.throwIfFailed()
            resp.requireData()
        }
        val result = toUnlockResult(detail = detail, orderNo = realOrderNo, orderId = finalOrderId)
        orderHistoryStore.add(
            OrderHistoryItem(
                orderNo = result.orderNo,
                orderId = result.orderId,
                goodsName = device.goodsName.ifBlank { "未命名设备" },
                originPrice = result.originPrice,
                ticketCost = result.ticketCost,
                integralCost = result.integralCost,
                otherPromotions = result.otherPromotions,
                completedAt = result.completedAt,
                realPrice = result.realPrice,
                payTypeName = result.payTypeName,
                tokenCoinDiscount = result.tokenCoinDiscount,
            ),
        )
        result
    }

    /** `order/afterPay/creating` 一次调用及其业务错误；成功但缺 orderId 时由调用方走找回/重试。 */
    private data class AfterPayAttempt(
        val orderId: String?,
        val orderNo: String?,
        val orderStatus: String?,
        val payType: String?,
        val error: String?,
    )

    private suspend fun requestAfterPay(token: String, orderNo: String, step: String): AfterPayAttempt {
        val envelope = diagnosed(step = step) {
            api.createAfterPay(orderNo = orderNo, token = token)
        }
        var error: String? = null
        val ok = try {
            envelope.throwIfFailed()
            true
        } catch (e: TokenExpiredException) {
            throw e
        } catch (e: Throwable) {
            error = e.message
            false
        }
        val data = envelope.data
        return AfterPayAttempt(
            orderId = if (ok) data?.orderId?.takeIf { it.isNotBlank() } else null,
            orderNo = data?.orderNo?.takeIf { it.isNotBlank() },
            orderStatus = if (ok) data?.orderStatus else null,
            payType = data?.payType?.takeIf { it.isNotBlank() },
            error = error,
        )
    }

    /**
     * 后付确认（`order/sync`）：官方在 `afterPay/creating` 返回的 orderStatus 不是 2 时调用，
     * 由它把订单从「待支付」推到已完成；漏调会让订单一直挂在待支付并挡住下一次开水。
     * 失败不抛给主流程——账单以 `order/detail` 为准（短时用水时 sync 可能还没落定）。
     */
    private suspend fun syncOrderPayment(token: String, orderNo: String, payType: String) {
        for (attempt in 0 until ORDER_SYNC_ATTEMPTS) {
            val synced = try {
                val resp = api.orderSync(orderNo = orderNo, payType = payType, token = token)
                resp.throwIfFailed()
                isOrderSyncSucceeded(resp.data?.code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TokenExpiredException) {
                throw e
            } catch (_: Throwable) {
                false
            }
            if (synced) return
            if (attempt < ORDER_SYNC_ATTEMPTS - 1) delay(ORDER_SYNC_RETRY_MS)
        }
    }

    /**
     * 设备侧结算后 `order/afterPay/creating` 可能回 data 却缺 orderId：按候选单号翻
     * `order/list`（新的在前）找回服务端订单 id。只读、最多 [ORDER_LOOKUP_ATTEMPTS] 轮，
     * 给平台异步建单留几秒；找不到返回 null，由调用方按原失败路径报错。
     */
    private suspend fun recoverOrderFromServer(token: String, orderNos: List<String>): ServerOrderItem? {
        if (orderNos.isEmpty()) return null
        repeat(ORDER_LOOKUP_ATTEMPTS) { attempt ->
            for (page in 1..ORDER_LOOKUP_MAX_PAGES) {
                val resp = api.orderList(
                    page = page.toString(),
                    pageSize = ORDER_LOOKUP_PAGE_SIZE.toString(),
                    token = token,
                )
                resp.throwIfFailed()
                val items = resp.data?.items ?: emptyList()
                findOrderByOrderNos(items, orderNos)?.let { return it }
                if (items.size < ORDER_LOOKUP_PAGE_SIZE) break
            }
            if (attempt < ORDER_LOOKUP_ATTEMPTS - 1) delay(ORDER_LOOKUP_RETRY_MS)
        }
        return null
    }

    /**
     * 服务端账单历史（`order/list`，2026-10-14）：账号下的全部订单，分页。
     * 与本地快照（最多 20 笔、只记本机结算）互补；失败照常抛给上层。
     */
    suspend fun serverOrders(page: Int = 1, pageSize: Int = 20): List<ServerOrderItem> {
        val resp = api.orderList(page = page.toString(), pageSize = pageSize.toString(), token = requireToken())
        resp.throwIfFailed()
        return resp.data?.items ?: emptyList()
    }

    /**
     * 拉一条服务端账单的明细（`order/detail`）并转成界面用的 [UnlockResult]。
     * `orderId` 取 [ServerOrderItem.id]（服务端订单标识）；`orderNo` 原样回填展示用。
     */
    suspend fun serverOrderDetail(item: ServerOrderItem): UnlockResult {
        val orderId = item.id ?: error("账单缺少订单标识")
        val detail = api.orderDetail(orderId = orderId, token = requireToken()).requireData()
        return toUnlockResult(detail = detail, orderNo = item.orderNo ?: orderId, orderId = orderId)
    }

    /**
     * `order/detail` → 界面用的 [UnlockResult]（DESIGN §4.10 账单口径）。
     * 现金实付走服务端 `tradeOrderItem.realPrice` → `payPrice` → null（回退公式）；
     * 小票支付（promotionList type=4，回退 tokenCoinDiscount）不在这里合并——
     * 「本次花费 = 小票支付 + 现金实付」由 domain.calculateActualCost 统一计算。
     */
    private fun toUnlockResult(detail: OrderDetailData, orderNo: String, orderId: String): UnlockResult {
        val tradeItem = detail.tradeOrderItem.firstOrNull()
        val ticketCost = detail.promotionList.firstOrNull { it.promotionType == 4 }
            ?.discountAmount ?: "-"
        val integralCost = detail.promotionList.firstOrNull { it.promotionType == 8 }
            ?.discountAmount ?: "-"
        val otherPromotions = detail.promotionList
            .filter { it.promotionType != 4 && it.promotionType != 8 }
            .map { PromotionLine(promotionType = it.promotionType, discountAmount = it.discountAmount) }
        return UnlockResult(
            orderNo = orderNo,
            orderId = orderId,
            originPrice = tradeItem?.originPrice ?: "-",
            ticketCost = ticketCost,
            integralCost = integralCost,
            otherPromotions = otherPromotions,
            completedAt = System.currentTimeMillis(),
            realPrice = tradeItem?.realPrice ?: detail.payPrice,
            payTypeName = detail.payTypeName,
            tokenCoinDiscount = detail.tokenCoinDiscount,
        )
    }

    // ── 错误包装 ──

    private suspend fun <T> diagnosed(step: String, block: suspend () -> T): T =
        try {
            block()
        } catch (e: UnlockException) {
            throw e
        } catch (e: Throwable) {
            throw diagnose(e, step)
        }

    private fun diagnose(error: Throwable, step: String): Nothing {
        val code = if (error.message?.matches(Regex("HTTP \\d+.*")) == true) {
            error.message?.substringAfter("HTTP ")?.substringBefore(":")?.trim()?.toIntOrNull()
        } else null
        val diagnosis = QiekjErrorDiagnosis.diagnose(code, error.message, step)
        throw UnlockException(diagnosis.primaryReason, diagnosis, error)
    }

    private fun diagnosedOf(error: Exception, step: String): UnlockException {
        val diagnosis: DiagnosisResult = QiekjErrorDiagnosis.diagnose(null, error.message, step)
        return UnlockException(diagnosis.primaryReason, diagnosis, error)
    }

    private companion object {
        /** 轮询上限与参考实现一致：1s × 300 次；UI 层另有 165s 自动结算兜底。 */
        const val MAX_POLL_ATTEMPTS = 300

        /**
         * **平台已受理**远程关阀后，最多再等多久让设备回报结束态（`status==5` + 单号）。
         * 等不到就按「未确认用水」收尾——账单仍会由平台生成，只是这次读不到。
         * 机型不支持 / 平台拒绝的路不走这条超时（继续正常轮询等设备回报）。
         */
        const val REMOTE_END_WAIT_MS = 20_000L

        /** 开水链路只登记了支付宝免密（`method=15`）；`afterPay/creating` 未回 payType 时兜底。 */
        const val DEFAULT_AFTER_PAY_TYPE = "15"

        /** `order/sync` 推进后付状态的次数与间隔（对齐官方 PayStateAct 的短轮询）。 */
        const val ORDER_SYNC_ATTEMPTS = 4
        const val ORDER_SYNC_RETRY_MS = 900L

        /** 设备侧结算后建单缺 orderId：找回失败时用同一单号重试 creating 的总轮数（含首轮）与间隔。 */
        const val ORDER_CREATE_ATTEMPTS = 2
        const val ORDER_CREATE_RETRY_MS = 1_000L

        /** 设备侧结算后按单号找订单：最多 3 轮 × 每轮最多 3 页（20 条/页），轮间等 1 秒。 */
        const val ORDER_LOOKUP_ATTEMPTS = 3
        const val ORDER_LOOKUP_MAX_PAGES = 3
        const val ORDER_LOOKUP_PAGE_SIZE = 20
        const val ORDER_LOOKUP_RETRY_MS = 1_000L

        /**
         * promotions 两套常量取自 light-life unlockDevice，字段原样保留：
         * 带 "-6/-7/-8"（用积分）与不带 "-8"（不用积分）两档。
         */
        const val PROMOTIONS_WITH_POINTS =
            """[{"assetId":"0","oldPromotionId":"","orgId":"0","promotionId":"0","promotionType":"-6"},{"assetId":"0","oldPromotionId":"","orgId":"0","promotionId":"0","promotionType":"-7"},{"assetId":"0","oldPromotionId":"0","orgId":"0","promotionId":"0","promotionType":"8"}]"""
        const val PROMOTIONS_WITHOUT_POINTS =
            """[{"assetId":"0","oldPromotionId":"","orgId":"0","promotionId":"0","promotionType":"-6"},{"assetId":"0","oldPromotionId":"","orgId":"0","promotionId":"0","promotionType":"-7"}]"""
    }
}
