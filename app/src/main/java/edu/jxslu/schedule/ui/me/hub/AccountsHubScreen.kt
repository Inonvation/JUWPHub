package edu.jxslu.schedule.ui.me.hub

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.session.LoginGateRules
import edu.jxslu.schedule.data.session.LoginState
import edu.jxslu.schedule.data.session.LoginStateRules
import edu.jxslu.schedule.data.session.LoginTarget
import edu.jxslu.schedule.data.session.SessionService
import edu.jxslu.schedule.data.session.SessionStatus
import edu.jxslu.schedule.data.session.WebViewCookieBridge
import edu.jxslu.schedule.domain.capabilities
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppTopBar
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.StaggeredReveal
import edu.jxslu.schedule.ui.common.appleEdgeInnerPadding
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.common.emphasizedText
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberResumeTick
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import edu.jxslu.schedule.ui.theme.semanticColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiBrain01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.CreditCard
import me.rerere.hugeicons.stroke.Delete02
import me.rerere.hugeicons.stroke.Droplet
import me.rerere.hugeicons.stroke.GraduationCap
import me.rerere.hugeicons.stroke.HeartHandshake
import me.rerere.hugeicons.stroke.Shield01
import me.rerere.hugeicons.stroke.ShowerHead
import me.rerere.hugeicons.stroke.ScooterElectric
import me.rerere.hugeicons.stroke.WashingMachine

/**
 * 账号与登录（DESIGN §3.3，2026-10-20）。
 *
 * 「我的」页账号卡那一行的落点，也是全 App **登录态的唯一管理面**：一页三组
 * （学校账号 / 生活服务 / 可选），一行一个服务，行尾状态即动作。
 *
 * 三条口径：
 * 1. **不写「未登录」**：未开启的行显示「登录」胶囊——它同时是状态和动作；
 *    已失效才显示红色「重新登录」。
 * 2. **本页不做表单**：点行进该服务的原生页（教务账户 / 校园卡设置 / 开水 / 洗澡 /
 *    洗衣 / 快趣 / 问渠），登录表单仍归各页，避免八套表单在这里再写一遍。
 * 3. **状态与「我的」页同源**：全部走 [LoginStateRules.derive] 与各仓库的 `loggedIn` 流，
 *    不新增判定；「失效」只由仓库层的 credentialFailure 上报，不做后台探测。
 *
 * 快趣**始终列出**：账号登录方式下显示登录态；小程序方式下显示「无需登录」（中性胶囊），
 * 点行进骑行页切使用方式（DESIGN §3.9 / §4.32）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsHubScreen(
    onBack: () -> Unit,
    onOpenJw: () -> Unit,
    onOpenYkt: () -> Unit,
    onOpenQiekj: () -> Unit,
    onOpenQzxy: () -> Unit,
    onOpenUjing: () -> Unit,
    onOpenKvcx: () -> Unit,
    /** 快趣的小程序方式下没有账号可登：点行进骑行页切使用方式（DESIGN §3.9）。 */
    onOpenRide: () -> Unit,
    onOpenWenqu: () -> Unit,
    onOpenAiSettings: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberAppHaptics()
    val vault = remember { Graph.credentialVault(context) }
    val cas = remember { Graph.casSession(context) }
    // 从别的窗口（登录页 / 导入页 / 校园卡设置）回来时组合不重建，凭证快照要跟着 tick 重读
    val resumeTick = rememberResumeTick()
    // 本页自己清凭证后要立刻重读（resumeTick 只跟窗口切换走，不会因为清空而变）
    var localTick by remember { mutableIntStateOf(0) }
    val casUsername = remember(resumeTick, localTick) { vault.readCas()?.username }
    val yktUsername = remember(resumeTick, localTick) { vault.readYkt()?.username }
    // 升级用户可能没存凭证、但 WebView 里还有有效会话（与「我的」页同口径）
    val webSession = remember(resumeTick, localTick) { WebViewCookieBridge.hasAnyCookie() }
    val suspendedTargets by SessionStatus.suspended.collectAsStateWithLifecycle()

    val qiekjLoggedIn by remember { Graph.qiekj(context).loggedIn }
        .collectAsStateWithLifecycle()
    val qzxyLoggedIn by remember { Graph.qzxy(context).loggedIn }
        .collectAsStateWithLifecycle()
    val ujingLoggedIn by remember { Graph.ujing(context).loggedIn }
        .collectAsStateWithLifecycle()
    val kqcxLoggedIn by remember { Graph.kqcx(context).loggedIn }
        .collectAsStateWithLifecycle()
    val wenquSession by remember { Graph.wenqu(context).session }
        .collectAsStateWithLifecycle()
    val aiKey = remember(resumeTick, localTick) { Graph.aiCredentialStore(context).readApiKey() }

    // 快趣账号入口只属于「账号登录」使用方式；小程序方式下仍保留一行（否则用户会以为漏了），
    // 状态显示「无需登录」，点行进骑行页切使用方式。
    val prefs = remember(context) { Graph.displayPrefs(context) }
    // 可空初值 = 「还没读到」：**不要**在组合期 runBlocking 读 DataStore（2026-11-06 审计 §3.7）。
    // 也不拿 `EbikeUseMode.Default` 当首帧值——那会让「账号登录」用户先看到「无需登录」的
    // 胶囊再跳一次，正是当初加阻塞读要躲的那一下。没读到就让快趣那一行整行不渲染。
    // shortcut: 首帧这一帧里页头「已开启 N/7」会少算快趣一项；要连它也一起门闸得把整页
    // 首帧化（另排期），代价大于收益——一帧的数字差肉眼不可读，错值的胶囊会被看到。
    val useMode by prefs.ebikeUseMode.collectAsStateWithLifecycle(initialValue = null)
    val kvcxAccountMode = useMode?.capabilities()?.inAppRide == true

    // 第三方会话「已过期」标记（2026-10-21）：在功能页消费前，这里先显示「已失效」。
    // 与 resumeTick / localTick 挂钩：从功能页回来（标记已被消费）时重读。
    val expiry = remember { Graph.sessionExpiry(context) }
    val qiekjExpired = remember(resumeTick, localTick) { expiry.isExpired(SessionService.Qiekj) }
    val qzxyExpired = remember(resumeTick, localTick) { expiry.isExpired(SessionService.Qzxy) }
    val ujingExpired = remember(resumeTick, localTick) { expiry.isExpired(SessionService.Ujing) }
    val kqcxExpired = remember(resumeTick, localTick) { expiry.isExpired(SessionService.Kqcx) }
    val wenquExpired = remember(resumeTick, localTick) { expiry.isExpired(SessionService.Wenqu) }

    val jwState = LoginStateRules.derive(
        credentialExists = casUsername != null,
        webSessionExists = webSession,
        suspended = LoginTarget.Jw in suspendedTargets,
    )
    val yktState = LoginStateRules.derive(
        credentialExists = yktUsername != null,
        webSessionExists = false,
        suspended = LoginTarget.Ykt in suspendedTargets,
    )
    val qiekjState = LoginStateRules.derive(
        credentialExists = qiekjLoggedIn,
        webSessionExists = false,
        suspended = LoginTarget.Qiekj in suspendedTargets || qiekjExpired,
    )
    // 趣智 / U净 / 快趣 / 问渠没有「停用」上报（会话只存在本机，失效只能在页面里撞），
    // 「失效」来自各仓库写的过期标记（SessionExpiryStore）——进功能页消费后翻回未开启
    val qzxyState = LoginStateRules.derive(qzxyLoggedIn, false, qzxyExpired)
    val ujingState = LoginStateRules.derive(ujingLoggedIn, false, ujingExpired)
    // 小程序方式下快趣没有账号：固定按未开启算，不计入「已开启」，但行仍保留
    val kvcxState = if (kvcxAccountMode) {
        LoginStateRules.derive(kqcxLoggedIn, false, kqcxExpired)
    } else {
        LoginState.NotLoggedIn
    }
    val wenquState = LoginStateRules.derive(wenquSession?.isComplete == true, false, wenquExpired)

    val accountStates = buildList {
        add(jwState)
        add(yktState)
        add(qiekjState)
        add(qzxyState)
        add(ujingState)
        add(kvcxState)
        add(wenquState)
    }
    val enabledCount = accountStates.count { it == LoginState.LoggedIn }
    val totalCount = accountStates.size

    var confirmClear by remember { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }
    LaunchedEffect(cleared) {
        if (cleared) {
            delay(2_500)
            cleared = false
        }
    }

    /**
     * 清除全部凭证（2026-10-20 用户拍板）：只删本机凭证，不动平台账号本身。
     *
     * 教务走 `CasSession.logout`（连 OkHttp / WebView cookie 一起清），一卡通连 token
     * 一起清，五个第三方仓库各走自己的 logout；AI Key 与学籍缓存一并清。清完 `localTick++`
     * 让本页的凭证快照立刻重读（仓库流会自己翻成未登录）。
     */
    fun clearAll() {
        // 先收弹窗，避免连点。清理由进程级 appScope 跑完——用户中途返回也不留下
        // 「一半清了一半没清」的状态；UI 状态最后切回 Main 更新。
        confirmClear = false
        Graph.appScope.launch {
            try {
                cas.logout()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 教务退出失败不挡其余凭证：能清多少清多少
            }
            runCatching { vault.clearYkt() }
            runCatching { Graph.yktRepository(context).clearTokenCache() }
            runCatching { vault.writeGate(LoginTarget.Ykt, LoginGateRules.reset()) }
            runCatching { vault.writeGate(LoginTarget.Qiekj, LoginGateRules.reset()) }
            SessionStatus.clear(LoginTarget.Ykt)
            SessionStatus.clear(LoginTarget.Qiekj)
            runCatching { Graph.qiekj(context).logout() }
            runCatching { Graph.qzxy(context).logout() }
            runCatching { Graph.ujing(context).logout() }
            runCatching { Graph.kqcx(context).logout() }
            runCatching { Graph.wenqu(context).logout() }
            runCatching { Graph.aiCredentialStore(context).clear() }
            try {
                Graph.displayPrefs(context).clearProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 学籍缓存清不掉不影响凭证已经清掉的事实
            }
            withContext(Dispatchers.Main) {
                localTick++
                cleared = true
            }
        }
    }

    val apple = LocalAppleStyle.current
    val scrollState = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(scrollState)
    AppleEdgePage(
        title = "账号与登录",
        onBack = onBack,
        progress = { glassEdge.value },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding)
                .verticalScroll(scrollState)
                .appleEdgeInnerPadding(apple, padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StaggeredReveal(0) {
                SummaryCard(enabled = enabledCount, total = totalCount)
            }

            StaggeredReveal(1) {
                SettingsSection(
                    title = "学校账号",
                    subtitle = "统一身份认证 · 账号与数据都在学校服务器",
                ) {
                    AccountRow(
                        title = "教务",
                        subtitle = "课表 · 成绩 · 学工 · 成绩单",
                        icon = HugeIcons.GraduationCap,
                        state = jwState,
                        onClick = onOpenJw,
                    )
                    AccountRow(
                        title = "一卡通 · 电费",
                        subtitle = "余额 · 付款码 · 流水 · 寝室电费",
                        icon = HugeIcons.CreditCard,
                        state = yktState,
                        onClick = onOpenYkt,
                    )
                }
            }

            StaggeredReveal(2) {
                SettingsSection(
                    title = "生活服务",
                    subtitle = "第三方账号 · 凭证由各平台自己保管",
                ) {
                    AccountRow(
                        title = "胖乖生活",
                        subtitle = "开水房 · 余额 · 订单",
                        icon = HugeIcons.Droplet,
                        state = qiekjState,
                        onClick = onOpenQiekj,
                    )
                    AccountRow(
                        title = "趣智校园",
                        subtitle = "洗澡开热水 · 余额 · 账单",
                        icon = HugeIcons.ShowerHead,
                        state = qzxyState,
                        onClick = onOpenQzxy,
                    )
                    AccountRow(
                        title = "U净",
                        subtitle = "洗衣房空闲 · 扫码识别",
                        icon = HugeIcons.WashingMachine,
                        state = ujingState,
                        onClick = onOpenUjing,
                    )
                    // 使用方式还没读到（首帧）时整行不渲染，别先按默认方式画一个错的状态胶囊
                    if (useMode != null) {
                        AccountRow(
                            title = "快趣出行",
                            subtitle = if (kvcxAccountMode) {
                                "扫码用车 · 骑行记录"
                            } else {
                                "当前为小程序方式 · 点此切换"
                            },
                            icon = HugeIcons.ScooterElectric,
                            state = kvcxState,
                            labels = if (kvcxAccountMode) {
                                StatusLabels()
                            } else {
                                StatusLabels(login = "无需登录", loginMuted = true)
                            },
                            onClick = if (kvcxAccountMode) onOpenKvcx else onOpenRide,
                        )
                    }
                    AccountRow(
                        title = "问渠 · 志愿服务",
                        subtitle = "志愿工时 · 活动报名",
                        icon = HugeIcons.HeartHandshake,
                        state = wenquState,
                        onClick = onOpenWenqu,
                    )
                }
            }

            StaggeredReveal(3) {
                SettingsSection(
                    title = "可选",
                    subtitle = "不用也不影响其他功能",
                ) {
                    AccountRow(
                        title = "智能调课",
                        subtitle = "文字识别免配置 · AI 分析需 Key",
                        icon = HugeIcons.AiBrain01,
                        state = if (aiKey.isNullOrBlank()) LoginState.NotLoggedIn else LoginState.LoggedIn,
                        labels = StatusLabels(loggedIn = "已配置", login = "去配置"),
                        onClick = onOpenAiSettings,
                    )
                }
            }

            StaggeredReveal(4) {
                Column {
                    TrustNote()
                    TextButton(
                        onClick = {
                            haptics.tap()
                            confirmClear = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AppIcon(
                            HugeIcons.Delete02,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                            size = 16.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("清除全部凭证", color = MaterialTheme.colorScheme.error)
                    }
                    AnimatedVisibility(visible = cleared) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "已清除全部凭证",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.semanticColors.success,
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AppConfirmDialog(
            title = "清除全部凭证？",
            message = "将退出教务、一卡通、胖乖生活、趣智校园、U净、快趣出行、问渠，" +
                "并删除本机保存的密码、会话与 AI Key。此操作不可撤销；" +
                "各平台账号本身不受影响。",
            confirmLabel = "全部清除",
            danger = true,
            onConfirm = { clearAll() },
            onDismiss = { confirmClear = false },
        )
    }
}

/** 顶部总览：已开启数 + 进度条。数字随登录态平滑变化，进度条按页面档落位。 */
@Composable
private fun SummaryCard(enabled: Int, total: Int) {
    val target = if (total <= 0) 0f else enabled.toFloat() / total
    val progress = remember { Animatable(0f) }
    LaunchedEffect(target) {
        // 原 420ms：进页时从 0 填到 N/7，再随登录态变化重跑一次——一次可见变化，走页面档
        progress.animateTo(target, Motion.page())
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalAppleStyle.current) AppleStyle.CardShape else RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.07f))
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "已开启",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(4.dp))
            AnimatedContent(
                targetState = enabled,
                transitionSpec = {
                    fadeIn(Motion.state()) togetherWith fadeOut(Motion.exit())
                },
                label = "enabledCount",
            ) { count ->
                Text(
                    "$count",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                " / $total",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            "已登录的服务可以直接使用，其余点「登录」按需开启。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.value)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** 一行一个服务：图标 + 名称/说明 + 状态胶囊 + 箭头。点行进该服务的原生页。 */
@Composable
private fun AccountRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    state: LoginState,
    onClick: () -> Unit,
    labels: StatusLabels = StatusLabels(),
) {
    SettingItem(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onClick = onClick,
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(state = state, labels = labels)
                AppIcon(
                    HugeIcons.ArrowRight01,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp),
                    size = 18.dp,
                )
            }
        },
    )
}

/** 状态胶囊的文案：默认是「已登录 / 登录 / 重新登录」，AI 那类改叫「已配置 / 去配置」。 */
private data class StatusLabels(
    val loggedIn: String = "已登录",
    val login: String = "登录",
    val expired: String = "重新登录",
    /** 未开启时用中性样式（不是可点的「登录」动作），如快趣的小程序方式。 */
    val loginMuted: Boolean = false,
)

/**
 * 状态胶囊：已登录 = 绿点实底，未开启 = 主色描边，已失效 = 错误色描边。
 *
 * 文案切换走 [AnimatedContent]（登录成功回来时不会硬切），颜色走 180ms 过渡——
 * 与全 App 其它状态过渡同档。
 */
@Composable
private fun StatusPill(state: LoginState, labels: StatusLabels = StatusLabels()) {
    val success = MaterialTheme.semanticColors.success
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val (text, fg, bg, border) = when (state) {
        LoginState.LoggedIn -> Quad(labels.loggedIn, success, success.copy(alpha = 0.12f), Color.Transparent)
        LoginState.NotLoggedIn -> if (labels.loginMuted) {
            Quad(
                labels.login,
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                Color.Transparent,
                Color.Transparent,
            )
        } else {
            Quad(labels.login, primary, Color.Transparent, primary.copy(alpha = 0.42f))
        }
        LoginState.Expired -> Quad(labels.expired, error, error.copy(alpha = 0.08f), error.copy(alpha = 0.35f))
    }
    val fgColor by animateColorAsState(fg, Motion.state(), label = "pillFg")
    val bgColor by animateColorAsState(bg, Motion.state(), label = "pillBg")
    val borderColor by animateColorAsState(border, Motion.state(), label = "pillBorder")
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (state == LoginState.LoggedIn) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fgColor),
            )
        }
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                fadeIn(Motion.state()) togetherWith fadeOut(Motion.exit())
            },
            label = "pillText",
        ) { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1,
            )
        }
    }
}

/** 四元组（Compose 没有内置的 4 元组，只为胶囊那几项颜色）。 */
private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

/** 底部信任说明：整页唯一的「凭证怎么存」出口。 */
@Composable
private fun TrustNote() {
    val success = MaterialTheme.semanticColors.success
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(success.copy(alpha = 0.12f))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AppIcon(
            HugeIcons.Shield01,
            contentDescription = null,
            tint = success,
            modifier = Modifier.size(17.dp),
            size = 17.dp,
        )
        Spacer(Modifier.width(9.dp))
        Text(
            emphasizedText(
                "凭证**只存本机**（Keystore 加密，排除云备份）；登录时只发给对应平台官方接口，" +
                    "**不经过开发者服务器**。退出登录会同时清除密码与网页会话。",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
        )
    }
}
