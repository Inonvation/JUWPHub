package edu.jxslu.schedule.ui.life

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.power.PowerPayModels
import edu.jxslu.schedule.startActivityOutsideApp
import edu.jxslu.schedule.ui.common.AmountHeroText
import edu.jxslu.schedule.ui.common.handleWebViewRendererGone
import edu.jxslu.schedule.ui.common.launchWebViewExternal
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.Browser
import me.rerere.hugeicons.stroke.Refresh

/**
 * 支付收银台（**App 内嵌**，DESIGN §4.24「聚合收银台」）。
 *
 * 打开的是平台**现取的支付页**，形状变过两次（解析见 `PowerPayModels.bankCashierUrlFrom`）：
 * 2026-09-28 至 2026-11-05 是农行**手机版收银台**（`mobile.abchina.com/mpaynew/mpay/index?TOKEN=…`，
 * 由 `PowerRepository.bankCashier` 用微信 UA 向平台换来）；2026-11-06 起平台改走**学校自己的
 * 聚合收银台**（`yktpay.juwp.edu.cn/cashier/cashier`），页面标题是「聚合支付」，农行只是其中
 * 一个付款选项。本页只当容器，**不假设页面里有哪些字段**：卡号、手机号、短信验证码、支付密码
 * 全部只进对方页面。
 *
 * **身份边界（不许越）**：手机号、短信验证码、支付密码、卡号全部只进农行页面。
 * 本页**不注入任何脚本、不读任何输入、不落盘**——只有加载、缩放、重试、外链转发。
 * 想「把这些步骤画成本 App 的界面」= 自己复刻农行的支付接口、让这些凭证经手本 App，
 * 那是另一回事，不要在这条链路上做（口径见 DESIGN §4.24）。
 *
 * 用户可见的兜底：顶栏「用浏览器打开」（把同一个链接交给系统浏览器）、加载失败浮层
 * （重试 / 用浏览器打开）。
 *
 * **付完款的结果自己画，不再依赖商户那个 H5**（2026-12-14，用户连报三轮）：
 * - 平台付完把人送回商户域，落点**不稳定**：实测一次是 `http://charge.juwp.edu.cn/#/payResult`
 *   （明文 http，80 端口连不通），一次是 `https://charge.juwp.edu.cn/` → 自己跳 `#/home`
 *   （根本不到结果页）；而那条结果页**要商户登录态**（token 只在 `?token=` 那一跳注入），
 *   裸地址进去只会一直停在「支付中，请稍候」（真机日志：`personal_data` 报错）。
 * - 所以：**一落到商户域就停 WebView、改画 App 自己的结果面板**——金额 / 订单号 /
 *   「支付成功」全部取自平台订单接口（`getpayinfo` 的 `status`，与「检查到账」同一判据），
 *   点面板上的「完成」才关窗。**别再让它去加载商户网页**，那条路已经被实测证伪三次。
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PowerBankPayScreen(
    url: String,
    /** 下单成功的订单号：结果面板查单与展示用；拿不到就只报「未查到扣款」。 */
    orderId: String? = null,
    /** 本次充值金额（元，原样字符串）：结果面板的大字金额。 */
    amountYuan: String? = null,
    /** 支付流程结束（用户点了结果面板的「完成」）：由调用方关窗。 */
    onFinished: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    /** 已经回到商户域（付完款了）：停掉网页，改画 App 自己的结果面板。 */
    var returned by remember { mutableStateOf(false) }

    // 打开系统浏览器（顶栏入口与失败浮层共用一份）
    val openInBrowser: () -> Unit = {
        runCatching { context.startActivityOutsideApp(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        Unit
    }

    // 返回键：网页还能后退就先退网页，退不动才关窗口（与教务导入页同一手势口径）。
    // 结果面板出来之后不再接管——那时按返回就是关窗。
    BackHandler(enabled = !returned && webView?.canGoBack() == true) { webView?.goBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = pinnedStatusBars(),
                // 标题固定「电费支付」：页面自身选的支付方式不由 App 决定（2026-11-06 起
                // 农行缴电费专用 / 校园卡 / 电子帐户都在那一页里），标题再写「农行支付」会
                // 让选校园卡的人以为走错了。页面自身的 <title> 是主机名（老形状实测
                // `mobile.abchina.com/`）或「聚合支付」，拿来当标题只会让人以为进了浏览器。
                title = { Text("电费支付", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(HugeIcons.ArrowLeft01, contentDescription = "关闭")
                    }
                },
                actions = {
                    // 结果面板出来之后不再给「刷新 / 用浏览器打开」：那时支付流程已经结束，
                    // 再动网页只会把用户带回收银台
                    if (!returned) {
                        IconButton(onClick = { webView?.reload() }) {
                            Icon(HugeIcons.Refresh, contentDescription = "刷新")
                        }
                        // 兜底出口：同一个链接交给系统浏览器（已验证可用），页面在 WebView 里
                        // 出任何幺蛾子时用户都有一条确定能走的路
                        IconButton(onClick = openInBrowser) {
                            Icon(HugeIcons.Browser, contentDescription = "用浏览器打开")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!returned && progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        // 套一层 FrameLayout 作壳（Compose 重排时摘挂的是壳，WebView 本体不
                        // 被直接摘挂/重挂，与教务导入页同一处置）
                        FrameLayout(ctx).apply {
                            val wv = WebView(ctx).apply {
                                configureForBankPay()
                                // 收银台页选农行后会把支付参数交给原生桥（见 CashierBridge）
                                installCashierBridge()
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        // 回到商户域 = 支付流程结束了：不再加载商户网页
                                        // （落点不稳定、且结果页要商户登录态），直接转结果面板
                                        if (isMerchantReturn(target)) {
                                            returned = true
                                            return true
                                        }
                                        // 非 http(s)（农行掌银 scheme / intent:// / 微信 / 支付宝）
                                        // 交给系统：留在 WebView 里只会显示 ERR_UNKNOWN_URL_SCHEME。
                                        // 这里保持收银台原有口径（一切非 http(s) 都外发，含 blob/data），
                                        // 不复用学校窗口那条更保守的 shouldHandOffToSystem：
                                        // 银行页面的下载 / 跳转形态是实测过的，别顺手改。
                                        return if (target.startsWith("http://") ||
                                            target.startsWith("https://")
                                        ) {
                                            false
                                        } else {
                                            launchWebViewExternal(context, target)
                                        }
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                        progress = 0
                                        failed = false
                                        // 服务端 302 不一定走 shouldOverrideUrlLoading：这里也认一次，
                                        // 落到商户域就停加载、转结果面板（别让空白商户页顶在前面）
                                        if (isMerchantReturn(url.orEmpty())) {
                                            returned = true
                                            view?.stopLoading()
                                            return
                                        }
                                        Log.i(PAY_LOG, "start ${logUrlOf(url)}")
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        progress = 100
                                        Log.i(PAY_LOG, "finish ${logUrlOf(url)}")
                                        // 布局 reflow 兜底：页面在视口未稳定时完成布局会按错误宽度
                                        // 定格（2026-09-28 真机实测：首屏被裁掉左右两边，刷新一下就好，
                                        // 与教务导入页那条 MIUI/WebView 顽疾同源）。等布局稳定后强制
                                        // 重排一次——只 requestLayout/invalidate，**不注入脚本**。
                                        view?.post {
                                            view.requestLayout()
                                            view.invalidate()
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        Log.e(
                                            PAY_LOG,
                                            "error main=${request?.isForMainFrame} code=${error?.errorCode} " +
                                                "${error?.description} ${logUrlOf(request?.url?.toString())}",
                                        )
                                        // 只有主框架失败才算「打不开」：子资源（图片/统计脚本）
                                        // 失败不该把整页盖成错误浮层
                                        if (request?.isForMainFrame != true) return
                                        // 商户域的失败不算「支付页打不开」：那一跳已经被
                                        // `returned` 接管、改画结果面板了
                                        if (isMerchantReturn(request.url.toString())) return
                                        failed = true
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: android.webkit.WebResourceResponse?,
                                    ) {
                                        Log.e(
                                            PAY_LOG,
                                            "http ${errorResponse?.statusCode} " +
                                                logUrlOf(request?.url?.toString()),
                                        )
                                    }

                                    /** 渲染进程被系统回收 / 崩溃：不处理会带走整个 App。 */
                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?,
                                    ): Boolean = handleWebViewRendererGone(context, PAY_LOG, detail)
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }

                                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                        Log.i(
                                            PAY_LOG,
                                            "console ${message.messageLevel()} " +
                                                "${redactCashierSecrets(message.message())} " +
                                                "@${logUrlOf(message.sourceId())}:${message.lineNumber()}",
                                        )
                                        return true
                                    }
                                }
                                loadUrl(url)
                            }
                            addView(
                                wv,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                            webView = wv
                        }
                    },
                )
                if (failed) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Text(
                                "支付页没打开（网络或页面改版）",
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "可以重试，或改用系统浏览器打开——付款链接在本次下单里一直有效。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { failed = false; webView?.reload() },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("重试") }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = openInBrowser, modifier = Modifier.fillMaxWidth()) {
                                Text("用浏览器打开")
                            }
                        }
                    }
                }
                // 付完款的结果面板：盖在网页上，点「完成」才关窗
                if (returned) {
                    PowerPayResultPanel(
                        orderId = orderId,
                        amountYuan = amountYuan,
                        onFinish = onFinished,
                    )
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // 收银台页面 30 分钟会话、支付完即弃：退出就销毁，不给下一个窗口留残留
            webView?.stopLoading()
            webView?.destroy()
            webView = null
        }
    }
}

/**
 * 是不是回到了商户域（缴费平台）。**只认这个域**：收银台页面里连回商户的只有
 * 「返回商户」那一跳，认错会把用户从收银台里踢出去。
 *
 * 判到它就等于「支付流程结束」：停网页、转 App 自己的结果面板（见 [PowerPayResultPanel]）。
 */
internal fun isMerchantReturn(url: String): Boolean = hostOf(url) == MERCHANT_HOST

/** 商户域（缴费平台）。 */
private const val MERCHANT_HOST = "charge.juwp.edu.cn"

/**
 * 付完款的结果面板（App 自己画）。
 *
 * 为什么不用商户那个「支付结果」页：实测三轮都不成立——回跳是明文 http（80 端口不通）、
 * 结果页要商户登录态（裸地址进去只停在「支付中」）、带 token 的深链登录后又被 H5 跳回首页。
 * 这里改成读**平台订单接口**（`getpayinfo` 的 `status`，与弹层「检查到账」同一判据）：
 * 查到 `status=1` 才说「支付成功」，查不到就如实说「暂未查到扣款」。
 *
 * 面板上的「完成」是唯一的出口：点它才关窗（用户要求「看完结果再退出」）。
 */
@Composable
private fun PowerPayResultPanel(
    orderId: String?,
    amountYuan: String?,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    var checking by remember { mutableStateOf(true) }
    var paid by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    // 平台回调常有几十秒延迟：短时间内补查几轮，查不到就如实说没查到（不编成功）
    LaunchedEffect(orderId, attempt) {
        checking = true
        paid = false
        if (orderId.isNullOrBlank()) {
            checking = false
            return@LaunchedEffect
        }
        repeat(PAID_QUERY_ATTEMPTS) { index ->
            if (queryPowerOrderPaid(context, orderId)) {
                paid = true
                checking = false
                return@LaunchedEffect
            }
            if (index < PAID_QUERY_ATTEMPTS - 1) delay(PAID_QUERY_INTERVAL_MS)
        }
        checking = false
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            when {
                checking -> {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("正在确认支付结果…", style = MaterialTheme.typography.titleSmall)
                }

                paid -> {
                    Text("支付成功", style = MaterialTheme.typography.titleLarge)
                    amountYuan?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(8.dp))
                        AmountHeroText(
                            text = "¥$it",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "平台已确认扣款",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                    orderId?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "订单号 $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                }

                else -> {
                    Text("暂未查到扣款", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "平台回调可能有延迟——稍后可在「缴费账单」核对；没付款就离开不会扣款。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            // 「完成」任何时候都能点：查单慢、查不到都不该把用户扣在这一屏
            if (!checking && !paid) {
                OutlinedButton(
                    onClick = { attempt++ },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("重新查询") }
                Spacer(Modifier.height(8.dp))
            }
            Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("完成") }
        }
    }
}

/** 查单补查次数与间隔：平台回调常在几秒到几十秒之间到。 */
private const val PAID_QUERY_ATTEMPTS = 6
private const val PAID_QUERY_INTERVAL_MS = 1_500L

/**
 * 只读查一次「这笔单扣款了没有」（`getpayinfo` 的 `order.status == 1`）。
 *
 * 窗口没有 ViewModel，凭证与仓库都从 `Graph` 拿；任何失败都按「不知道」返回 false，
 * 不抛给界面——这一步只是确认，不该把用户卡住。
 */
private suspend fun queryPowerOrderPaid(context: Context, orderId: String): Boolean = try {
    val credentials = Graph.yktCredentialStore(context).read()
    if (credentials == null) {
        false
    } else {
        Graph.powerRepository(context)
            .orderState(credentials.username, credentials.password, orderId)
            ?.status == 1
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    false
}

/**
 * 取主机名（小写、去端口）。**用字符串解析而不是 `android.net.Uri`**：这两个判据是
 * 纯函数，JVM 单测（`PowerCashierUrlTest`）要能直接钉住 URL 形态，`Uri` 在单测里不可用。
 */
private fun hostOf(url: String): String {
    val u = url.trim()
    val schemeEnd = u.indexOf("://")
    if (schemeEnd < 0) return ""
    return u.substring(schemeEnd + 3)
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringBefore(':')
        .lowercase()
}

/**
 * 收银台页面的 WebView 配置。
 *
 * 与教务导入页（`configureForJw`）的三点不同，都是银行页面的要求：
 * 1. **UA 用普通移动 Chrome**：WebView 默认 UA 多带一个 `; wv` 标记，银行页面据此
 *    可能被判成「内嵌浏览器」而拒绝或走到别的分支；用户真机的浏览器就是这类移动 UA。
 * 2. **不禁用第三方 Cookie**：收银台与农行域之间靠它维持会话。
 * 3. **开缩放**：K 码支付表单（卡号 / 验证码 / 密码）在手机上是桌面式排版，
 *    双指放大是用户唯一的自救手段。
 */
@SuppressLint("SetJavaScriptEnabled")
private fun WebView.configureForBankPay() {
    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    setBackgroundColor(android.graphics.Color.WHITE)
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        loadsImagesAutomatically = true
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        textZoom = 100
        cacheMode = WebSettings.LOAD_NO_CACHE
        mediaPlaybackRequiresUserGesture = false
        // 收银台的 target=_blank（「返回商户」「帮助」）：留在本 WebView 里打开，
        // 别弹新窗口——新窗口没人接，会变成看不见的页
        setSupportMultipleWindows(false)
        userAgentString = BANK_UA
    }
    isVerticalScrollBarEnabled = true
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

/**
 * 深链页交给原生桥的名字。聚合收银台的 `pay()` 在 `respCode=6230` 时会调
 * `window.AndroidFunc.SynObject(jsonStr)`（见 `PowerPayModels.abcCashierUrlFromBridge` 的
 * KDoc）——没有这个对象时页面抛异常、`加载中` 永不消失，这就是「选农行一直卡加载」的真因。
 */
private const val CASHIER_BRIDGE_NAME = "AndroidFunc"

/**
 * 收银台页的原生桥（2026-11-06，只做一件事：把农行支付页打开）。
 *
 * **边界不变**：不读页面输入、不注入脚本、不落盘。桥收到的只有平台自己生成的
 * `jsonStr`（含农行 `abcTokenID`），解析出的 URL 交给**同一个 WebView** 打开；
 * 解析不出来就静默返回（页面会自己清掉「加载中」），绝不抛异常——
 * 抛异常会落进页面的 iOS 分支，反而把它的 promise 链打断。
 *
 * 注意：JS 桥方法跑在 WebView 的后台线程，`loadUrl` 必须 post 回主线程。
 */
internal class CashierBridge(private val webView: WebView) {

    @JavascriptInterface
    fun SynObject(payload: String?) = openAbc(payload)

    @JavascriptInterface
    fun SynJSNative(payload: String?) = openAbc(payload)

    private fun openAbc(payload: String?) {
        val target = PowerPayModels.abcCashierUrlFromBridge(payload) ?: run {
            Log.w(PAY_LOG, "bridge payload 无法解析（len=${payload?.length ?: 0}）")
            return
        }
        Log.i(PAY_LOG, "bridge → ${Uri.parse(target).host}")
        webView.post { runCatching { webView.loadUrl(target) } }
        Unit
    }
}

/** 装上桥（页面调用的是 `window.AndroidFunc.SynObject`）。 */
@SuppressLint("JavascriptInterface")
private fun WebView.installCashierBridge() {
    addJavascriptInterface(CashierBridge(this), CASHIER_BRIDGE_NAME)
}

/** 收银台页面用的移动 UA（与 `PowerClient` 里那份同类；`; wv` 必须没有）。 */
private const val BANK_UA =
    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/120.0.0.0 Mobile Safari/537.36"

/**
 * 排查日志标签（2026-11-06）：「选农行一直转圈」这类问题只能从页面侧取证——
 * 收银台自己的错误处理会把失败吞成「加载中」，网络面板里看不出所以然。
 * 只打 URL 的 path（query 里有 ticket / token，一律不落日志）。
 */
private const val PAY_LOG = "PowerPayWeb"

private fun logUrlOf(url: String?): String = url?.substringBefore('?') ?: "null"

/** 收银台会话参数（query 里就这几个是凭证）。 */
private val CASHIER_SECRET =
    Regex("""(?i)\b(token|ticket|payTicket|access_token|refresh_token)=([^&\s'"]+)""")

/**
 * 日志脱敏（2026-11-06）：页面控制台的报错十有八九是「某个请求失败了」外加一整条 URL，
 * 而收银台把会话放在 query 里（`ticket=` / `token=`）。凭证不进日志是硬规则，可内容
 * 是第三方页面自己吐的，只能在写日志前抹掉。
 */
internal fun redactCashierSecrets(text: String): String =
    CASHIER_SECRET.replace(text) { "${it.groupValues[1]}=***" }
