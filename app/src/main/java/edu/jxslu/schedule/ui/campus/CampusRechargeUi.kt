package edu.jxslu.schedule.ui.campus

import edu.jxslu.schedule.ui.common.AppButton
import edu.jxslu.schedule.ui.common.AppFilterChip
import edu.jxslu.schedule.ui.common.AppOutlinedButton
import edu.jxslu.schedule.ui.common.AppOutlinedTextField

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import edu.jxslu.schedule.ui.common.AppOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.domain.MoneyFormat
import edu.jxslu.schedule.domain.YktPayCode
import edu.jxslu.schedule.domain.YktPayment
import edu.jxslu.schedule.ui.common.AmountHeroText
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppInfoDialog
import edu.jxslu.schedule.ui.common.CodeBitmaps
import edu.jxslu.schedule.ui.common.GallerySaveResult
import edu.jxslu.schedule.ui.common.ImeAwareModalBottomSheet
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.RechargeRiskNote
import edu.jxslu.schedule.ui.common.saveBitmapToGallery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 校园卡充值/到账共享 UI（DESIGN §4.19「充值」、§3.10）。
 *
 * 设置页与生活页弹窗共用：[RechargeSheet]（金额弹层+二次确认）与
 * [CampusArrivalDialog]（到账成功弹窗）都是无状态组件，下单/到账逻辑在
 * [CampusCardViewModel]；付款码扣款结果由 [CampusPayResultDialogHost] 一处收尾
 * （MainActivity 根层 + 校园卡设置页两个挂点）。
 *
 * **弹层输入框的键盘遮挡与退场时序见 [ImeAwareModalBottomSheet]**（`skipPartiallyExpanded`
 * 与「先收键盘、键盘收完再滑走」两段退场都收在那份容器里）：内容固定不可滚
 * （2026-09-24 用户拍板），也不要在弹层里再垫键盘高度——M3 自己已经垫过，多垫反而把
 * 按钮顶到键盘下面（DESIGN §4.19「充值弹层的键盘」）。
 */

/** 充值金额弹层 + 二次确认。通过校验后 [onLaunch] 回调元金额（两位小数字符串）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RechargeSheet(
    balanceFen: Long?,
    /**
     * 电子账户余额（分）；null = 未知/不支持。非 null 时显示目标账户选择
     * （默认正式卡，DESIGN §3.10 账户口径）。
     */
    accountFen: Long? = null,
    /**
     * 会充到的那张正式卡的卡号（6 位）。
     *
     * 二次确认弹窗**加粗**展示它（2026-09-28 用户要求：充错账户是钱的事）。
     * 选取口径由调用方用 [`edu.jxslu.schedule.data.ykt.rechargeTargetCard`] 取，
     * 与下单链路同一份判断；取不到就不显示卡号（宁可不显示，也不显示一张可能不对的卡）。
     */
    cardAccount: String? = null,
    onDismiss: () -> Unit,
    /** [toElectricAccount] = true 表示充到电子账户（`yktcard` 走 accinfo type）。 */
    onLaunch: (yuan: String, toElectricAccount: Boolean) -> Unit,
    /**
     * 「他人扫码给我充值」入口（2026-12-11）。null = 不显示这一行（例如凭证未开启）。
     * 金额取本页填好的值：点下去由宿主按该金额下单、出收银台二维码。
     */
    onScanPay: ((yuan: String, toElectricAccount: Boolean) -> Unit)? = null,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var confirmStep by remember { mutableStateOf(false) }
    var toElectric by rememberSaveable { mutableStateOf(false) }

    val parsed = amount.toBigDecimalOrNull()
    val valid = parsed != null && parsed >= java.math.BigDecimal("0.01") &&
        parsed <= java.math.BigDecimal("500.00")

    // 键盘遮挡与退场时序都收在 ImeAwareModalBottomSheet 里（`skipPartiallyExpanded = true`；
    // 退场走「先收键盘、键盘收完再滑走」两段，理由与实测见 ui/common/SheetDismissIme.kt 注释）。
    ImeAwareModalBottomSheet(onDismiss = onDismiss) {
        // **内容固定、不可滚**（2026-09-24 用户拍板）：弹层就这一屏内容，滚动的意义只剩
        // 「键盘起来时把按钮滚出来」，而 M3 自己会把弹层底边与内容底垫到键盘上缘
        // （`Box(fillMaxSize().imePadding())` + `contentWindowInsets = safeDrawing.only(Bottom)`），
        // 再叠 `verticalScroll` 只会引入「首次点击时 maxValue 未更新、滚不到位」的时序坑；
        // 也不要自己垫键盘高度（多垫一份会把内容挤出可视区）。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("校园卡充值", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (accountFen == null) {
                balanceFen?.let {
                    Text(
                        "当前卡余额 ${MoneyFormat.fromFen(it)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
            } else {
                // 目标账户选择（DESIGN §3.10）：正式卡 = 食堂/门禁；电子账户 = 电费等线上缴费
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilterChip(
                        selected = !toElectric,
                        onClick = { toElectric = false },
                        label = {
                            Text(
                                balanceFen?.let { "正式卡 ${MoneyFormat.fromFen(it)}" } ?: "正式卡",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                    )
                    AppFilterChip(
                        selected = toElectric,
                        onClick = { toElectric = true },
                        label = {
                            Text(
                                "电子账户 ${MoneyFormat.fromFen(accountFen)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                    )
                }
            }
            AppOutlinedTextField(
                value = amount,
                onValueChange = { raw ->
                    // 两位小数内、一位小数点；空串放行
                    val cleaned = raw.filter { c -> c.isDigit() || c == '.' }
                    amount = if (cleaned.count { it == '.' } > 1) amount else {
                        val dot = cleaned.indexOf('.')
                        if (dot >= 0 && cleaned.length - dot - 1 > 2) amount else cleaned
                    }
                },
                label = { Text("充值金额（元）") },
                supportingText = {
                    Text(
                        when {
                            amount.isEmpty() ->
                                if (toElectric) {
                                    "0.01 – 500.00 元；电子账户用于电费等线上缴费"
                                } else {
                                    "0.01 – 500.00 元；将直接拉起微信支付"
                                }
                            !valid -> "金额需在 0.01 – 500.00 元之间"
                            else -> "确认后在微信内完成支付"
                        },
                    )
                },
                isError = amount.isNotEmpty() && !valid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("20", "30", "50", "100", "200").forEach { preset ->
                    AppOutlinedButton(
                        onClick = { amount = preset },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(0.dp),
                    ) { Text(preset) }
                }
            }
            // 「下一步」在右、「他人扫码充」在左（2026-12-11 用户要求的位置）。
            // 金额取本页填的那个，宿主据此下单，扫码方扫开就是这笔单的收银台。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onScanPay != null) {
                    OutlinedButton(
                        onClick = {
                            val yuanValue = amount
                            onDismiss()
                            onScanPay(yuanValue, toElectric)
                        },
                        enabled = valid,
                        modifier = Modifier.weight(1f),
                    ) { Text("他人扫码充") }
                }
                AppButton(
                    onClick = { confirmStep = true },
                    enabled = valid,
                    modifier = Modifier.weight(1f),
                ) { Text(if (toElectric) "立即支付" else "下一步") }
            }
        }
    }

    if (confirmStep) {
        AppConfirmDialog(
            title = "确认充值金额？",
            confirmLabel = if (toElectric) "立即支付" else "去支付",
            onConfirm = {
                confirmStep = false
                onLaunch(amount, toElectric)
            },
            onDismiss = { confirmStep = false },
            // 充值类不染红：红色留给「关闭并清除凭证 / 退出登录」那类不可撤销动作
            danger = false,
        ) {
            // 目标账户**加粗**（2026-09-28 用户要求）：充错账户是钱的事，二次确认这一屏
            // 必须让「充到哪」比「充多少」更显眼。正式卡给卡号，电子账户给账户名——
            // 卡号取不到（余额还没回来）就不显示数字，宁缺勿错。
            Text(
                buildAnnotatedString {
                    append("将为")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        if (toElectric) {
                            append("电子账户")
                        } else {
                            append("正式卡")
                            val account = cardAccount?.takeIf { it.isNotBlank() }
                            if (account != null) append("（卡号 $account）")
                        }
                    }
                    append(" 充值 ¥$amount。\n\n")
                    if (toElectric) {
                        append("电子账户用于电费等线上缴费。")
                    }
                    append("点击「${if (toElectric) "立即支付" else "去支付"}」会直接拉起微信（微信充值渠道），")
                    append("在微信内确认支付；未支付的订单会自动失效，不会扣款。")
                },
            )
            // 跳转前的风险小字：账户核对 + 上游接口变更（口径单一来源，见 RechargeRiskNote）
            RechargeRiskNote()
        }
    }
}

/**
 * 充值成功弹窗（到账状态机 Arrived 时显示）；[onOpenPayCode] 非空时「查看付款码」顺带跳付款码页。
 *
 * 两个键都收敛到 [onDismiss]（关窗），确认键多一步跳转——所以用 `AppConfirmDialog` 的
 * content 版：正文是金额大字 + 到账/余额两行次级信息，版式靠 `spacedBy(4.dp)`。
 */
@Composable
fun CampusArrivalDialog(
    arrived: CampusCardViewModel.ArrivalState.Arrived,
    onDismiss: () -> Unit,
    onOpenPayCode: (() -> Unit)? = null,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    AppConfirmDialog(
        title = "充值成功",
        confirmLabel = "查看付款码",
        onConfirm = {
            onDismiss()
            onOpenPayCode?.invoke()
        },
        onDismiss = onDismiss,
        // 到账提示不是危险动作：红色留给「退出登录 / 清凭证」那类
        danger = false,
        dismissLabel = "关闭",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AmountHeroText(MoneyFormat.fromFen(arrived.orderFen))
            Text(
                text = "已到账",
                style = MaterialTheme.typography.bodyMedium,
                color = onSurface.copy(alpha = 0.75f),
            )
            arrived.newBalanceFen?.let {
                Text(
                    text = "当前卡余额 ${MoneyFormat.fromFen(it)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurface.copy(alpha = 0.75f),
                )
            }
            Text(
                text = "本次交易已同步至「消费流水」。",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * 「正在确认到账」弹窗（DESIGN §4.19「充值」）：微信支付完成返回后、余额尚未更新时给出
 * 反馈——说明在自动检测（刚充完时最密，之后自动放慢，到账后立即提示），确认到账后会
 * 再弹成功弹窗；用户关闭**不影响**后台轮询。金额同样是大字主角（2026-10-07）。
 *
 * **两个出口不是同一件事**（这也是它用 content 版 `AppConfirmDialog` 而不是纯文案版的原因）：
 * 点遮罩 / 返回 = [onDismiss]（只收窗，轮询继续，钱真到了照样提示）；
 * 「我没有付款」= [onNotPaid]（停轮询 + 清掉 `clearPendingRecharge` 的落盘记录）。
 * 合并时靠公共件的 `onTapOutside` 把两者分开——接错一个，要么点一下空白就静默停掉到账监视，
 * 要么「我没有付款」退化成纯关窗、落盘记录不清，下次冷启动按旧订单恢复「正在确认」，
 * 等于给一笔没付的订单凭空续命。
 */
@Composable
fun CampusPendingConfirmDialog(
    orderFen: Long,
    onDismiss: () -> Unit,
    /** 用户声明「我没有付款」：清等待态与轮询（未支付订单 30 分钟自动失效）。 */
    onNotPaid: (() -> Unit)? = null,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    AppConfirmDialog(
        title = "正在确认充值结果",
        confirmLabel = "我已付款，等通知",
        onConfirm = onDismiss,
        // 两个出口语义不同，映射**不能反过来**（2026-11-06 与公共件作者对齐过）：
        // 取消键「我没有付款」= [onNotPaid]（停轮询 + 清落盘记录）；
        // 点遮罩 / 返回键 = [onDismiss]（只收窗，到账轮询继续跑，钱真到了照样提示）。
        onDismiss = onNotPaid ?: onDismiss,
        onTapOutside = onDismiss,
        danger = false,
        // 没有 onNotPaid 时（当前两个调用点都传了）退化成单键「关闭」，
        // 不能拿「我没有付款」去接一个做不到停轮询的动作
        dismissLabel = if (onNotPaid != null) "我没有付款" else "关闭",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AmountHeroText(MoneyFormat.fromFen(orderFen))
            Text(
                text = "已发起充值订单。若你已在微信完成支付，余额更新常有数分钟延迟，" +
                    "App 正在自动检测，确认到账后立即提示。",
                style = MaterialTheme.typography.bodyMedium,
                color = onSurface.copy(alpha = 0.75f),
            )
            Text(
                text = "如果你没有付款（在微信里取消或直接返回），点「我没有付款」，" +
                    "未支付订单 30 分钟后自动失效，不会扣款。",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.55f),
            )
        }
    }
}

/**
 * 「支付成功」弹窗（DESIGN §3.10）：付款码页检测到扣款后自动退出，由退出后的页面弹这一张，
 * 金额取流水里的扣款额，另附商户、时间、交易后余额。
 *
 * **金额是这张弹窗唯一的主角**（2026-10-07 用户要求）：大字单行「¥xx.xx」，商户 · 时间
 * 与卡余额退成次级小字，同步说明再低一档。依据是消费流水，所以文案不写「实时」「立即」
 * ——服务端落账有延迟，这笔消费的确切时间以流水为准（[payment] 的 timeText 就是服务端原文）。
 */
@Composable
fun CampusPaymentDialog(
    payment: YktPayment,
    onDismiss: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    // 商户 · 时间：时间缺失时兜底类型名（旧口径保留）；两者都没有就不占这一行
    val detail = listOfNotNull(
        payment.merchant?.takeIf { it.isNotBlank() },
        payment.timeText.ifBlank { payment.typeText }.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    // 单按钮提示（原本就只有「知道了」一个键）：走 AppInfoDialog 而不是 AppConfirmDialog，
    // 后者会渲染取消键——一个什么也不做、与「知道了」等价的按钮
    AppInfoDialog(
        title = "支付成功",
        onDismiss = onDismiss,
        dismissLabel = "知道了",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // 大字金额：与趣智/骑行页的大号数字同族（AmountHeroText 唯一口径）
            AmountHeroText(MoneyFormat.fromFen(payment.amountFen))
            if (detail.isNotEmpty()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurface.copy(alpha = 0.75f),
                )
            }
            payment.balanceAfterFen?.let {
                Text(
                    text = "卡余额 ${MoneyFormat.fromFen(it)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurface.copy(alpha = 0.75f),
                )
            }
            Text(
                text = "本次交易已同步至「消费流水」。",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * 「支付成功」弹窗宿主（2026-10-07）：付款码页检测到扣款后自动退出，由它收尾——
 * 订阅 [PayCodeResultBus]（取值即消费），弹 [CampusPaymentDialog]。
 *
 * 挂点两处，覆盖全部出码入口：
 * - `MainActivity` 根层（四个 Tab 之上）：今日页「+ → 付款码」与侧栏付款码两条路径
 *   共用这一个宿主——此前只有生活页自己弹，从今日页出码付款后没人消费结果，
 *   弹窗会一直挂着、直到下次打开生活页才迟到弹出；
 * - `CampusCardSettingsScreen`（独立 Activity，「我的 → 校园卡」出码）。
 */
@Composable
fun CampusPayResultDialogHost() {
    val payResult by PayCodeResultBus.result.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var paid by remember { mutableStateOf<YktPayment?>(null) }
    LaunchedEffect(payResult) {
        payResult?.let {
            paid = it
            PayCodeResultBus.consume()
            // 钱刚动过：后台强拉一次余额（生活页钱包卡 / 设置页 / 桌面小组件跟着更新），
            // 别让用户回到页面看到的还是扣款前的数字（2026-10-09，见 CampusBalanceSync）
            CampusBalanceSync.refreshAfterPayment(context)
        }
    }
    paid?.let { CampusPaymentDialog(payment = it, onDismiss = { paid = null }) }
}

/**
 * 「他人扫码给我充值」出码弹窗（2026-12-11 用户要求做成正式功能）。
 *
 * 码里是官方 H5 的深链＋本机会话：`…/campus-card/?name=cardRecharge&synjones-auth=<token>`。
 * 官方 H5 自己就这么内嵌（`frontConfig.campusCard + "?name=cardRecharge&synjones-auth=" + token`），
 * 页面 `created` 从 URL 取 `synjones-auth` 直接进 store——**所以扫开就是充值页，免登录**
 * （2026-12-11 真机实测：没有 App 会话的浏览器直接显示「正式卡 + 余额」）。扫码方只要输金额、
 * 用自己微信付款，钱进这张卡；金额没法预填，官方页只读 `rechargeType` 一个参数。
 *
 * **警告文案不许删**：同一个 token 能调 `codebarPayinfo` 取付款码，扫到这张码 = 能刷这张卡，
 * 不只是"能给我充值"。作废只能改查询密码（平台没有单 token 吊销接口）。
 */
@Composable
fun ScanPayQrDialog(
    link: String,
    /** 本单固定金额（元，展示用）。 */
    amountYuan: String,
    /** 充到的卡号（6 位；空 = 拿不到，不显示数字，宁缺勿错）。 */
    cardAccount: String,
    onDismiss: () -> Unit,
    onNotice: (String, NoticeTone) -> Unit,
) {
    val context = LocalContext.current
    // 恒出**黑码白底**（不跟随深色主题）：这张码要给另一台手机的微信扫，
    // 反色码在部分扫码器/相册识别上不稳（本机深色主题下实测只能反色解出）。
    val bitmap = remember(link) { CodeBitmaps.render(YktPayCode.qrMatrix(link), dark = false) }
    val scope = rememberCoroutineScope()
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    AppConfirmDialog(
        title = "让他人扫码充值",
        confirmLabel = "保存到相册",
        onConfirm = {
            scope.launch {
                val name = "ykt_sharepay_${System.currentTimeMillis()}.png"
                val result = withContext(Dispatchers.IO) {
                    runCatching { saveBitmapToGallery(context, bitmap, name) }.getOrNull()
                }
                when (result) {
                    is GallerySaveResult.Saved ->
                        onNotice("已存入相册：微信「扫一扫 → 相册」选这张图", NoticeTone.Success)
                    is GallerySaveResult.Failed -> onNotice(result.message, NoticeTone.Error)
                    null -> onNotice("保存失败（相册写入异常）", NoticeTone.Error)
                }
            }
        },
        onDismiss = onDismiss,
        danger = false,
        dismissLabel = "关闭",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            amountYuan.toBigDecimalOrNull()?.let {
                AmountHeroText("¥" + it.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())
            }
            // 充到哪张卡：与二次确认弹窗同一口径（充错账户是钱的事）；卡号拿不到就不显示数字
            Text(
                text = cardAccount.takeIf { it.isNotBlank() }?.let { "充到 正式卡（卡号 $it）" } ?: "充到 正式卡",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            // 二维码居中（2026-12-11 用户要求）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .background(
                            color = androidx.compose.ui.graphics.Color.White,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        )
                        .padding(8.dp),
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "他人扫码充值二维码",
                        modifier = Modifier.size(200.dp),
                    )
                }
            }
            Text(
                text = "对方扫码 → 官方收银台（金额已定）→ 立即付款，钱进这张卡；30 分钟内有效、一码一单。",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            Text(
                text = "可使用其他信任的微信账号扫码充值，请勿随意分享给他人，否则后果自负。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = "请先小额充值确认到账成功并且能支付再使用；接口可能变更，请以「水宝宝」充值为准，损失概不负责。",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
    }
}

/**
 * 出码弹窗宿主：订阅 [CampusCardViewModel.shareQrLink]，非 null 就弹。
 *
 * 两个出码入口（侧栏充值宿主、一卡通设置页）都挂这一个实现，别各写一份。
 */
@Composable
fun CampusScanPayHost(viewModel: CampusCardViewModel) {
    val link by viewModel.shareQrLink.collectAsStateWithLifecycle()
    val yuan by viewModel.shareQrYuan.collectAsStateWithLifecycle()
    val cardAccount by viewModel.shareQrCard.collectAsStateWithLifecycle()
    val loading by viewModel.shareQrLoading.collectAsStateWithLifecycle()
    val arrival by viewModel.arrivalState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 关掉码之后问一句「付了没」：不付的话要能把等待清掉，否则充值入口会灰 30 分钟
    var askPaidAfterClose by remember { mutableStateOf(false) }

    // 码还在屏幕上、本机已经检测到到账 → 自动收码，把「充值成功」弹窗让出来（2026-12-11 用户要求）
    LaunchedEffect(arrival) {
        if (arrival is CampusCardViewModel.ArrivalState.Arrived) viewModel.closeShareQr()
    }

    if (loading) {
        RechargeQrLoadingDialog(yuan)
    }

    link?.let { value ->
        if (value.isBlank()) {
            AppInfoDialog(
                title = "没能生成二维码",
                onDismiss = { viewModel.closeShareQr() },
                dismissLabel = "关闭",
            ) {
                Text(
                    "下单或取会话失败：确认凭证已开启、网络可用、当前在充值服务时间内，再重试。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            ScanPayQrDialog(
                link = value,
                amountYuan = yuan,
                cardAccount = cardAccount,
                onDismiss = {
                    viewModel.closeShareQr()
                    askPaidAfterClose = true
                },
                onNotice = { text, _ ->
                    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    if (askPaidAfterClose) {
        AppConfirmDialog(
            title = "对方付了吗？",
            confirmLabel = "已支付，继续等",
            onConfirm = { askPaidAfterClose = false },
            onDismiss = {
                askPaidAfterClose = false
                viewModel.cancelArrivalWatch()
            },
            // 只是停本机等待，不动钱
            danger = false,
            dismissLabel = "还没付",
        ) {
            Text(
                "「已经付了」会继续在本机等余额变化（最多 30 分钟）；" +
                    "「还没付」则停止等待、解锁充值入口，不涉及扣款，订单由平台自动失效。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * 出码等待层（2026-12-11 用户要求：出码别再看起来没反应）。
 *
 * 下单要两跳（`queryCard?scene=recharge` → `thirdOrder`），1–3 秒里屏幕上原本什么都没有。
 * 这里用不可关闭的小窗顶住，出码后由 [CampusScanPayHost] 换成二维码。
 */
@Composable
private fun RechargeQrLoadingDialog(amountYuan: String) {
    androidx.compose.ui.window.Dialog(onDismissRequest = {}, properties = androidx.compose.ui.window.DialogProperties(
        dismissOnBackPress = false,
        dismissOnClickOutside = false,
    )) {
        androidx.compose.material3.Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
                Text(
                    text = amountYuan.toBigDecimalOrNull()?.let { "正在下单并生成二维码（¥$amountYuan）…" }
                        ?: "正在下单并生成二维码…",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

