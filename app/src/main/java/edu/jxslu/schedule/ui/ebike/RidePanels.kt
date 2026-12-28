package edu.jxslu.schedule.ui.ebike

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import edu.jxslu.schedule.ui.common.AppButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import edu.jxslu.schedule.ui.common.AppModalBottomSheet as ModalBottomSheet
import edu.jxslu.schedule.ui.common.AppOutlinedButton as OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.rememberAppSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.domain.BikeBatch
import edu.jxslu.schedule.domain.BikeCluster
import edu.jxslu.schedule.domain.BikeNearby
import edu.jxslu.schedule.domain.EbikeAutoReturn
import edu.jxslu.schedule.domain.EbikeCapabilities
import edu.jxslu.schedule.domain.EbikeFreeRide
import edu.jxslu.schedule.domain.EbikeQr
import edu.jxslu.schedule.domain.MoneyFormat
import edu.jxslu.schedule.domain.EbikeUseMode
import edu.jxslu.schedule.domain.KqcxAuth
import edu.jxslu.schedule.domain.KvcxParkSpot
import edu.jxslu.schedule.domain.NearbyBike
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppCardDefaults
import edu.jxslu.schedule.ui.common.AppCardDivider
import edu.jxslu.schedule.ui.common.AppCardRow
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.EmptyHint
import edu.jxslu.schedule.ui.common.ImeAwareModalBottomSheet
import edu.jxslu.schedule.ui.common.InlineNoticeRow
import edu.jxslu.schedule.ui.common.LoadingHint
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.rememberResumedNow
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsRows
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberSheetDismisser
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.semanticColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.BellRing
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.ChevronRight
import me.rerere.hugeicons.stroke.Filter
import me.rerere.hugeicons.stroke.Keyboard
import me.rerere.hugeicons.stroke.LockOpen
import me.rerere.hugeicons.stroke.MapPin
import me.rerere.hugeicons.stroke.MapsLocation02
import me.rerere.hugeicons.stroke.QrCode01
import me.rerere.hugeicons.stroke.QrCodeScan
import me.rerere.hugeicons.stroke.Refresh
import me.rerere.hugeicons.stroke.ScooterElectric
import me.rerere.hugeicons.stroke.UserAccount
import kotlin.math.roundToInt

/**
 * 快趣出行页的**底部动作区**与各面板（DESIGN §3.9；2026-09-30 结构重构，2026-10-01 收口）。
 *
 * 全页只有两块可动的：
 *
 * - **车辆面板**（[RideBikePanel]）：把手 + 头行 + 列表，高度由用户拖，**只装列表**；
 * - **底部动作区**（[RideActionArea]）：高度由内容决定、不可拖，钉在面板**之外**的页面底部，
 *   与「车辆数据来自快趣接口…」那行免责说明同住一个常驻块。
 *
 * 动作区原来塞在定高面板的 `footer` 槽里，骑行态的仪表盘一长，最矮的档位就装不下
 * （把手 + 仪表盘 + 免责已经超过面板高度），底部按钮被面板圆角裁掉。高度是定值、内容是变量，
 * 这个组合迟早出事——所以动作区搬到面板之外，面板的高度全部归列表。
 *
 * 车号输入在 [RideCarNumberSheet]（出码与按车号用车共用的唯一容器）；「选中车辆」「选中停车点」
 * 都只是动作区的一个形态，不另起浮层。
 */

/** 出码位的边长（240dp 居中，DESIGN §3.9）：旧版整宽方形会把用码按钮顶出首屏。 */
internal val QR_PANEL_SIZE = 240.dp

/** 「更新于」超过这个时长就把时间标出来，提示数据可能已经不准。 */
private const val STALE_AFTER_MS = 90_000L

/** 时间戳每 15 秒重算一次，够用来把「新鲜」翻成「可能过期」。 */
private const val CLOCK_TICK_MS = 15_000L

/** 骑行态列出的还车点条数：再往下看也没人看，列表越短越干净。 */
private const val SPOT_LIST_LIMIT = 6

/** 还车点标记的官方色相（DESIGN §3.9，与地图图层同一口径）。 */
private val SPOT_COLOR = Color(0xFFD7535D)

// ──────────────────────────── 悬浮动作区 ────────────────────────────

/**
 * 动作区当前形态的 key（DESIGN §3.9）。**唯一出处**，页面与动作区共用。
 *
 * key 必须把**找车态的四种排版**都分开（2026-09-30 用户反馈）：出过码之后主动作会从
 * 「按车号出码」翻成「打开微信扫一扫」，只按 phase 分的话它会在 `when` 里硬切、
 * 一点过渡都没有。车号也进 key：在车辆卡上换一辆车（点列表里另一行）时上区要重走一遍
 * 升起动画（2026-09-30 用户口径「切换车辆时也要有动画」）。
 *
 * **为什么提到页面一层**：key 一变，[RideActionArea] 里 `AnimatedContent` 的
 * `SizeTransform` 就会跑一段 240ms 的高度动画；页面要据此把地图的让位高度**冻结**
 * （否则动画每帧都 resize 一次地图、osmdroid 每帧整幅重绘——2026-10-01 用户报的
 * 「开锁后掉帧、然后骑行面板弹出来」就是这一段）。
 */
internal fun rideBarKey(
    phase: RidePhase,
    caps: EbikeCapabilities,
    loggedIn: Boolean,
    pickedCar: String?,
    hasCode: Boolean,
): String = when (phase) {
    RidePhase.Riding -> BAR_RIDING
    RidePhase.Settled -> BAR_SETTLED
    RidePhase.Finding -> when {
        pickedCar != null -> BAR_CAR + ":" + pickedCar
        caps.wechatScan && hasCode -> BAR_FINDING_CODE
        caps.wechatScan -> BAR_FINDING_PLAIN
        !loggedIn -> BAR_FINDING_LOGIN
        else -> BAR_FINDING_SCAN
    }
}

/**
 * 骑行卡的状态色调（2026-10-08 用户口径「状态色包裹车辆信息卡片」；2026-10-08 二轮收口）：
 * 整卡底色/描边与头行状态胶囊共用这一份判据。**四态齐全，没有"无态"这一档**。
 *
 * - [Pending]（开锁未确认 / 锁车确认中）：指令已发、上报未到，**不是失败**——
 *   警示色提示用户留意，直到刷新到确定态才消解；
 * - [Locked] / [Unlocked]：按在案订单的 `lockStatus`；
 * - [Unknown]：在案订单没带锁状态（老数据 / 字段缺失）。**它不是"没有状态"**——
 *   整卡与胶囊照常摆出来（底色取中性），胶囊写「锁状态未知」且可点现查。
 *
 * 二轮修的是**同一张卡在两态之间变形**：此前"判不出"返回 null，调用方据此去掉内边距与
 * 胶囊——于是「已锁」那张缩进 12dp、「锁状态未知」那张贴着屏幕边，文字与图标整体平移、
 * 「更新于 15:09」还被切掉半个字，看着像两个不同的组件（用户报「解锁状态和锁车状态信息
 * 卡片都不一致，有些地方还被挡住」）。现在**容器与内边距恒定**，只有颜色与胶囊文案变。
 */
internal enum class RidingCardTone { Unlocked, Locked, Pending, Unknown }

/**
 * [RidingCardTone] 的构造规则（与胶囊文案同一判据链，逐级短路）：
 * 开锁悬置最优先 → 已锁快照次之（锁定是权威结果，锁车悬置的残留瞬态让位）→
 * 锁车悬置 → 未锁快照 → 其余（锁状态缺失）归 [RidingCardTone.Unknown]。
 *
 * **全函数**（无 null 分支）：调用方不该再按"有没有态"分两套排版——那正是卡片变形的来路。
 */
internal fun ridingCardTone(
    locked: Boolean?,
    unlockPending: Boolean,
    lockPending: Boolean,
): RidingCardTone = when {
    unlockPending -> RidingCardTone.Pending
    locked == true -> RidingCardTone.Locked
    lockPending -> RidingCardTone.Pending
    locked == false -> RidingCardTone.Unlocked
    else -> RidingCardTone.Unknown
}

/**
 * 状态胶囊的文案（与 [ridingCardTone] 同一条判据链，逐级短路）。
 *
 * 现查中（[querying]）优先于一切：胶囊**原位**翻成「查询中…」，不跳位置、不换颜色
 * （它就是最近一次快照的说明，查完再落回真实态）。
 */
internal fun ridingStateChipText(
    querying: Boolean,
    locked: Boolean?,
    unlockPending: Boolean,
    lockPending: Boolean,
): String = when {
    querying -> "查询中…"
    unlockPending -> "开锁未确认"
    lockPending && locked != true -> "锁车确认中…"
    locked == true -> "已锁"
    locked == false -> "已解锁"
    else -> "锁状态未知"
}

/**
 * 页面底部的**常驻动作区**（2026-09-30 结构，2026-10-01 搬到面板之外）。
 *
 * 用户口径一直是「跟说明文字那样固定在弹窗底部」，所以它和免责那行同住页面底部的常驻块
 * （`RideScreen` 里面板之下），不随列表滚动，也不浮在地图上。
 *
 * 形态随状态换：找车（默认 / 车辆卡）、骑行、结算。切换走上区升起、下区常驻那套
 * （见 [RideActionUpper] / [RideActionButtons] 的分工）。**形态只由 [barKey] 决定**
 * （phase / 选中车都已经折进 key 里），本组件不再单独收这几个参数——2026-10-08 复查
 * 删掉了三个只透传不消费的死参数。
 */
@Composable
internal fun RideActionArea(
    caps: EbikeCapabilities,
    state: BikeMapUiState,
    ride: KqcxAuth.Ride?,
    rideFetchedAt: Long,
    busy: KvcxAction?,
    /** [busy] 的起始时刻（按钮「已等 N 秒」走秒的基准；0 = 无 busy）。 */
    busyAt: Long,
    /** 开锁指令已发未确认（2026-10-08）：胶囊显「开锁未确认」、整卡转警示态。 */
    unlockPending: Boolean,
    /** 锁车指令已发但未确认到（2026-10-08）：胶囊显「锁车确认中…」，不是失败。 */
    lockPending: Boolean,
    /**
     * 开锁成功后的动作冷却截止时刻（epoch ms；0 = 无）。
     * 冷却期骑行卡**三枚动作（开锁 / 解锁 / 锁车 / 还车）一起置灰**并逐秒显剩余秒
     * （2026-10-29 用户口径「都置灰」），见 [KvcxRideState.unlockCooldownUntil]。
     */
    unlockCooldownUntil: Long,
    timerActive: Boolean,
    timerStartAt: Long,
    timerCanEnd: Boolean,
    summary: KvcxReturnSummary?,
    /**
     * 结算卡自动「继续找车」的截止时刻（epoch ms；0 = 不自动收尾）。
     * 页面按 `KvcxRideState.returnSummaryAt + SettleAutoContinueMillis` 算好传进来；
     * 用户点了「重新使用该车 / 去微信结清」后传 0（取消倒计时）。
     */
    settleDeadlineAt: Long,
    /** 小程序方式下"码已经生成好了"：只有这时才给「打开微信扫一扫」。 */
    hasCode: Boolean,
    onDismissPicked: () -> Unit,
    onWechatScan: () -> Unit,
    onScanBodyCode: () -> Unit,
    onOpenCarNumber: () -> Unit,
    onLogin: () -> Unit,
    onUnlock: (String) -> Unit,
    onGenerateForCar: (String) -> Unit,
    /** 把镜头移到指定车号（车辆卡头行那枚定位）。 */
    onFocusCar: (String) -> Unit,
    onFocusRide: () -> Unit,
    onTempLock: () -> Unit,
    onResume: () -> Unit,
    onReturn: () -> Unit,
    onRetryUnlock: () -> Unit,
    onRefreshRide: () -> Unit,
    /** 响铃寻车（2026-09-30）：让在案订单的车鸣笛。 */
    onRingFind: () -> Unit,
    /** 锁状态查询（2026-09-30）：点骑行卡上的状态胶囊现查一次（2026-10-08 由锁徽标升级）。 */
    onQueryLock: () -> Unit,
    onEndTimer: () -> Unit,
    onTimerExpired: () -> Unit,
    onSettle: () -> Unit,
    onContinue: () -> Unit,
    /** 结算卡上的「重新使用该车」（2026-10-10）：对刚还的车号重发开锁（走 UNLOCK 的确认闸）。 */
    onReuseCar: (String) -> Unit,
    /** 当前形态的 key（唯一出处 [rideBarKey]）：它一变，上面的上区就升/沉一次。 */
    barKey: String,
    modifier: Modifier = Modifier,
) {
    // 动作条换内容时**走交叉淡入 + 高度过渡**：旧版是"啪"地换一块，
    // 眼睛每次都要重新找主动作落在哪，状态一多就显得毛躁。key 由 [rideBarKey] 给
    // （提到页面一层了：那一段高度动画每帧都会改页面布局，页面要据此冻结地图的高度）
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        // 上区：**状态相关的额外内容**（车辆卡的头行与详情、骑行指标、结算明细…）。
        // 换形态时**直接竖直升起**（2026-10-08 用户口径「从右下角升起有点丑，直接上升就行」）：
        // 进 = 全高上滑 + 快速淡入；出 = **原地淡出**、不再向下沉——旧版进出两块同时反向滑动
        // 叠上容器长高，合成的运动轨迹发斜、看着像"从角落冒出来"。容器高度仍走同一条缓动
        // （`SizeTransform`，页面靠它冻结地图让位高度），节奏不变。
        AnimatedContent(
            targetState = barKey,
            transitionSpec = {
                val enter = slideInVertically(
                    animationSpec = Motion.reveal(),
                ) { it } + fadeIn(animationSpec = Motion.reveal())
                val exit = fadeOut(animationSpec = Motion.exit())
                (enter togetherWith exit).using(
                    SizeTransform(clip = true) { _, _ ->
                        Motion.reveal()
                    },
                )
            },
            label = "rideActionUpper",
            // 底部对齐：升起来的那块贴着按钮，而不是贴着头顶
            contentAlignment = Alignment.BottomStart,
            modifier = Modifier.fillMaxWidth(),
        ) { key ->
            // 退场那份还会继续组合一小段（[Motion.tapMillis] 的原地淡出），而它读到的外层
            // 参数在切换那一刻已被清空（还车后 `ride` 变 null、点「继续找车」时 `summary`
            // 变 null、结束计时时 `timerActive` 变 false）——直接画就是"内容先没了、区域
            // 再收回去"。所以：**当前档逐轮记账「最近一次实时值」，退场那份只读**（普通持有者，
            // 不驱动重组）。别退回"入场快照"——`remember(key)`
            // 只记首帧，会让「已骑」回跳、悬置色复活（2026-10-08 复核修）。
            val isCurrent = key == barKey
            val stash = remember(key) { RideUpperStash() }
            if (isCurrent) {
                stash.ride = ride
                stash.summary = summary
                stash.timerActive = timerActive
                stash.timerStartAt = timerStartAt
                stash.unlockPending = unlockPending
                stash.lockPending = lockPending
            }
            RideActionUpper(
                key = key,
                caps = caps,
                state = state,
                // 当前档一律实时值（重试成功、到点撤卡要立刻消解；∪ 快照会冻住它们，
                // 2026-10-08 复核抓到「开锁未确认进骑行档后重试成功，胶囊不消」）；
                // 退场那份才读 stash（切换前最后一帧，淡出的 120ms 里不清、不闪）。
                ride = if (isCurrent) ride else stash.ride,
                rideFetchedAt = rideFetchedAt,
                busy = busy,
                unlockPending = if (isCurrent) unlockPending else stash.unlockPending,
                lockPending = if (isCurrent) lockPending else stash.lockPending,
                timerActive = if (isCurrent) timerActive else stash.timerActive,
                timerStartAt = if (isCurrent) timerStartAt else stash.timerStartAt,
                summary = if (isCurrent) summary else stash.summary,
                onDismissPicked = onDismissPicked,
                onGenerateForCar = onGenerateForCar,
                onFocusCar = onFocusCar,
                onRefreshRide = onRefreshRide,
                onRingFind = onRingFind,
                onQueryLock = onQueryLock,
                onFocusRide = onFocusRide,
                onTimerExpired = onTimerExpired,
            )
        }
        // 下区：**主动作**。它是常驻的一层，**不参与上面的动画**——找车态和车辆卡里
        // 它都是同一枚按钮、同一个位置，换状态时不该看见它跳（2026-09-30 用户口径）。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RideActionButtons(
                key = barKey,
                caps = caps,
                ride = ride,
                busy = busy,
                busyAt = busyAt,
                unlockPending = unlockPending,
                unlockCooldownUntil = unlockCooldownUntil,
                timerCanEnd = timerCanEnd,
                summary = summary,
                settleDeadlineAt = settleDeadlineAt,
                onWechatScan = onWechatScan,
                onScanBodyCode = onScanBodyCode,
                onOpenCarNumber = onOpenCarNumber,
                onLogin = onLogin,
                onUnlock = onUnlock,
                onGenerateForCar = onGenerateForCar,
                onTempLock = onTempLock,
                onResume = onResume,
                onReturn = onReturn,
                onRetryUnlock = onRetryUnlock,
                onEndTimer = onEndTimer,
                onSettle = onSettle,
                onContinue = onContinue,
                onReuseCar = onReuseCar,
            )
        }
    }
}

// 本文件**不自留动画时长**，全部走 `ui/theme/Motion.kt` 的四档
// （tapMillis 90 / stateMillis 180 / revealMillis 220 / pageMillis 280）。
//
// 原先这里养了五个自定值——BAR_RISE_MS=240、BAR_FALL_MS=190、BAR_FADE_IN_MS=200、
// BAR_FADE_OUT_MS=120、RIDING_TONE_MS=200：同一页里「升起」240 而「颜色」200，与其它页面的
// 150/180/250 又各说各话，用户感到的是整个 App 手感不统一，改口径也无处下手。2026-11-06 归并后：
// 升起 / 展开 / 淡入 = Motion.reveal()，收起 / 颜色 = Motion.state()，淡出 = Motion.tap()。
//
// 为什么上区的退场是「原地淡出」而不是向下沉（2026-10-08 用户口径「从右下角升起有点丑，
// 直接上升就行」）：进出两块反向滑动叠上容器同时长高，合成轨迹会发斜。这条不能改回升降。

/**
 * 结算卡自动「继续找车」的停留时长（2026-10-31 用户口径 8 秒，与今日页完成态同档）。
 *
 * 从还车成功那一刻起算（`KvcxRideState.returnSummaryAt`）：离开骑行页再回来不重新计时，
 * 过了 8 秒进页也不再弹一张过期的结算卡。用户主动点「重新使用该车 / 去微信结清」后
 * 由页面取消自动收尾（正在决策 / 正在付款，不该把卡片抽走）。
 */
internal const val SettleAutoContinueMillis = 8_000L

/**
 * 「继续找车」按钮上的剩余秒数（向上取整；0 = 已到点 / 没有截止时刻）。
 * 纯函数：单测在 `SettleAutoContinueTest`。
 */
internal fun settleContinueSecondsLeft(deadlineAt: Long, now: Long): Int {
    if (deadlineAt <= 0L) return 0
    val remain = deadlineAt - now
    return if (remain <= 0L) 0 else ((remain + 999L) / 1_000L).toInt()
}

private const val BAR_FINDING_PLAIN = "finding-plain"
private const val BAR_FINDING_CODE = "finding-code"
private const val BAR_FINDING_LOGIN = "finding-login"
private const val BAR_FINDING_SCAN = "finding-scan"
/**
 * 车辆卡的 key 前缀，后面接完整车号（`car:100000398`）。
 *
 * 带上车号和带上找车态的四种排版，都是为了**让 AnimatedContent 认出这是一次状态切换**：
 * 只按 phase 分的话，换车与「出过码之后主动作翻面」都会在 `when` 里硬切，一点过渡都没有。
 */
private const val BAR_CAR = "car"
private const val BAR_RIDING = "riding"
private const val BAR_SETTLED = "settled"

/** 开锁/还车等写动作的「长时间等待」阈值（秒）：超过在按钮上补一句出路。 */
private const val BUSY_LONG_WAIT_SECONDS = 20

/**
 * 退场动画期间要用的「最近一次实时值」持有者（在 [RideActionArea] 里按 key 记）。
 *
 * **不是入场快照**：当前档（key == barKey）逐轮把实时值记账进来，退场那份（还会继续
 * 组合 [Motion.tapMillis]，原地淡出）只读——切换那一刻外层参数已被清空，读到的就是最后
 * 一帧的真实状态。普通持有者，不驱动重组。
 */
private class RideUpperStash {
    var ride: KqcxAuth.Ride? = null
    var summary: KvcxReturnSummary? = null
    var timerActive: Boolean = false
    var timerStartAt: Long = 0L
    var unlockPending: Boolean = false
    var lockPending: Boolean = false
}

/** 车辆卡 key 里的车号（`car:100000398` → `100000398`）；不是车辆卡返回 null。 */
private fun carNumOf(key: String): String? {
    if (!key.startsWith(BAR_CAR)) return null
    return key.removePrefix(BAR_CAR).removePrefix(":").takeIf { it.isNotBlank() }
}

// ──────────────────────────── 动作区：上区 / 下区 ────────────────────────────

/**
 * **上区**：状态相关的额外内容，不含主动作。
 *
 * 换状态时它从下沿升起（见 [RideActionArea] 的 `AnimatedContent`）。找车态的四种排版
 * 都没有上区内容——那一档主动作自己就是全部。
 *
 * 车辆卡的车号**从 key 里取**，不从外层参数取：外层那份在换车那一刻已经是新车了，
 * 退场中的旧卡片会跟着变成新车，两层画同一张卡。
 */
@Composable
private fun RideActionUpper(
    key: String,
    caps: EbikeCapabilities,
    state: BikeMapUiState,
    ride: KqcxAuth.Ride?,
    rideFetchedAt: Long,
    busy: KvcxAction?,
    /** 开锁指令已发未确认（2026-10-08）：胶囊显「开锁未确认」、整卡转警示态。 */
    unlockPending: Boolean,
    /** 锁车确认中（2026-10-08）：状态胶囊据此显「锁车确认中…」。 */
    lockPending: Boolean,
    timerActive: Boolean,
    timerStartAt: Long,
    summary: KvcxReturnSummary?,
    onDismissPicked: () -> Unit,
    onGenerateForCar: (String) -> Unit,
    onFocusCar: (String) -> Unit,
    onRefreshRide: () -> Unit,
    onRingFind: () -> Unit,
    onQueryLock: () -> Unit,
    onFocusRide: () -> Unit,
    onTimerExpired: () -> Unit,
) {
    when {
        key == BAR_RIDING -> RideRidingUpper(
            ride = ride,
            rideFetchedAt = rideFetchedAt,
            busy = busy,
            unlockPending = unlockPending,
            lockPending = lockPending,
            timerActive = timerActive,
            timerStartAt = timerStartAt,
            showEstimateNote = caps.wechatScan,
            onRefresh = onRefreshRide,
            onRingFind = onRingFind,
            onQueryLock = onQueryLock,
            onLocateCar = onFocusRide,
            onTimerExpired = onTimerExpired,
        )

        key == BAR_SETTLED -> summary?.let { RideSettledUpper(summary = it) }

        else -> carNumOf(key)?.let { car ->
            RideCarUpper(
                carNum = car,
                // 单车详情（2026-09-30）：按车号从快趣查到的车不在簇列表里，但它就是
                // 高亮那辆——优先认它，列表里的车次之。
                // **从 bikes 找、不从 clusters**（2026-12-11）：按车辆模式不建簇，
                // 从簇里找会让车辆卡丢掉电量 / 距离 / 状态
                bike = state.highlightedCar?.takeIf { it.carNum == car }
                    ?: state.bikes.firstOrNull { it.carNum == car },
                // 服务端明确说这辆车不可用（已出租 / 维修 / 不存在）：卡上当场写出原因
                issue = state.carDetailIssue?.takeIf { it.carNum == car }?.message,
                // 正在点名查这辆车：这零点几秒里说"正在查询"，别摆那句"不在附近"
                querying = state.carDetailQuerying == car,
                caps = caps,
                distanceFromUser = state.distanceFromUser,
                onFocus = onFocusCar,
                onDismiss = onDismissPicked,
                onGenerate = onGenerateForCar,
            )
        }
    }
}

/**
 * **下区**：主动作。这一层**常驻、不参与上区那套升起动画**——找车态和车辆卡里
 * 它是同一枚按钮、同一个位置，换状态时不该看见它跳（2026-09-30 用户口径）。
 */
@Composable
private fun RideActionButtons(
    key: String,
    caps: EbikeCapabilities,
    ride: KqcxAuth.Ride?,
    busy: KvcxAction?,
    /** [busy] 起始时刻（「已等 N 秒」走秒基准；0 = 无）。 */
    busyAt: Long,
    unlockPending: Boolean,
    /** 开锁后的动作冷却截止时刻（epoch ms；0 = 无）：冷却期锁车 / 还车置灰（2026-10-09）。 */
    unlockCooldownUntil: Long,
    timerCanEnd: Boolean,
    summary: KvcxReturnSummary?,
    /** 结算卡自动「继续找车」的截止时刻（0 = 不自动收尾）；见 [RideActionArea] 同名参数。 */
    settleDeadlineAt: Long,
    onWechatScan: () -> Unit,
    onScanBodyCode: () -> Unit,
    onOpenCarNumber: () -> Unit,
    onLogin: () -> Unit,
    onUnlock: (String) -> Unit,
    onGenerateForCar: (String) -> Unit,
    onTempLock: () -> Unit,
    onResume: () -> Unit,
    onReturn: () -> Unit,
    onRetryUnlock: () -> Unit,
    onEndTimer: () -> Unit,
    onSettle: () -> Unit,
    onContinue: () -> Unit,
    /** 结算卡上的「重新使用该车」（2026-10-10）：对刚还的车号重发开锁。 */
    onReuseCar: (String) -> Unit,
) {
    val carNum = carNumOf(key)
    // busy 动作的「已等 N 秒」走秒（RESUMED 才走）：开锁/还车链路最坏可挂一两分钟，
    // 只写「开锁中…」用户分不清是卡死还是在等；超 [BUSY_LONG_WAIT_SECONDS] 补出路。
    // 无条件调用（组合期条件调用 Composable 会产生插槽结构变化）；busyAt=0 时循环停在
    // 初始值上不 tick，无副作用。
    val busyNow = rememberResumedNow(1_000L, key = busyAt).value
    val waitedText = if (busy != null && busyAt > 0L && busyNow > busyAt) {
        val seconds = ((busyNow - busyAt) / 1000).toInt().coerceAtLeast(0)
        when {
            seconds >= BUSY_LONG_WAIT_SECONDS -> "（已等 ${seconds}s，可刷新骑行状态或去小程序核对）"
            seconds > 0 -> "（已等 ${seconds}s）"
            else -> ""
        }
    } else {
        ""
    }
    // 开锁冷却（[KvcxRideState.unlockCooldownUntil]）：剩余秒数逐秒走时，按钮上直接
    // 显示「锁车 3s」倒计时（2026-10-10）；到点翻闸点亮按钮。无条件调用，
    // 见上面 busyNow 的纪律。
    val coolingSeconds = rememberUnlockCooldownSeconds(unlockCooldownUntil)
    // 结算卡自动「继续找车」的倒计时（2026-10-31）：只在结算态有截止时刻；
    // 每秒只重组这一块动作区，地图不跟着动
    val settleSeconds = rememberSettleSecondsLeft(settleDeadlineAt)
    when {
        key == BAR_FINDING_PLAIN ->
            RideActionButton("按车号生成乘车码", onOpenCarNumber, icon = HugeIcons.QrCode01)

        key == BAR_FINDING_CODE ->
            RideActionButton("打开微信扫一扫", onWechatScan, icon = HugeIcons.QrCodeScan)

        key == BAR_FINDING_LOGIN ->
            RideActionButton("登录快趣账号", onLogin, icon = HugeIcons.UserAccount)

        key == BAR_FINDING_SCAN ->
            RideActionButton("扫车身码", onScanBodyCode, icon = HugeIcons.QrCodeScan)

        carNum != null -> when {
            caps.directUnlock -> RideActionButton(
                // 两段式（2026-10-21 用户口径）：「开启」= 创建订单、车保持已锁，
                // 解锁在骑行卡上点；busy 文案随动作分流（扫码自动开锁那条是 DIRECT_UNLOCK，
                // 仍叫「开锁」）。等待期给过程反馈（2026-10-10）：定位 + 请求最长十几秒，
                // 按钮从确认那一刻就写「…中（已等 Ns）」并禁用。
                text = when (busy) {
                    KvcxAction.UNLOCK -> "开启中…" + waitedText
                    KvcxAction.DIRECT_UNLOCK -> "开锁中…" + waitedText
                    else -> "开启"
                },
                onClick = { onUnlock(carNum) },
                icon = HugeIcons.LockOpen,
                enabled = busy == null,
            )

            caps.wechatScan -> RideActionButton(
                text = "生成乘车码",
                onClick = { onGenerateForCar(carNum) },
                icon = HugeIcons.QrCode01,
            )

            else -> RideActionButton("登录后可开锁", onLogin, icon = HugeIcons.UserAccount)
        }

        // 骑行态三槽位**固定**（2026-10-08 用户口径「参考官方、按钮位置别变」）：
        // 左=开锁位（文案随状态：开锁 / 解锁 / 重试开锁）、中=锁车（全态常驻可点——
        // 已锁时再点=重发指令，防「系统误判已锁」后锁不上）、右=还车；左/右实心、
        // 中描边（2026-10-08 预览定稿的层级）。「已等 N 秒」只缀在**当前忙碌的那枚**
        // 按钮上（三枚都缀会把「列队等谁」说糊，还每秒跑三处交叉淡入——复核修）。
        key == BAR_RIDING -> if (ride != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    unlockPending -> RideActionButton(
                        text = if (busy == KvcxAction.RETRY_UNLOCK) "重试中…" + waitedText else "重试开锁",
                        onClick = onRetryUnlock,
                        enabled = busy == null,
                        modifier = Modifier.weight(1f),
                    )

                    ride.locked == true -> RideActionButton(
                        // 冷却期内三枚动作一起置灰（2026-10-29 用户口径「都置灰」）：这一枚
                        // 发的是真·解锁指令（物理写），和锁车 / 还车同一道闸——「重新使用该车」
                        // 建单后服务端还在落账，早点点下去没有结果（用户报「点了没反应」）
                        text = when {
                            busy == KvcxAction.RESUME -> "解锁中…" + waitedText
                            coolingSeconds > 0 -> "解锁 ${coolingSeconds}s"
                            else -> "解锁"
                        },
                        onClick = onResume,
                        enabled = busy == null && coolingSeconds == 0,
                        modifier = Modifier.weight(1f),
                    )

                    else -> RideActionButton(
                        // 已解锁也保留开锁入口：对在案订单重发解锁指令（不重建订单、免确认）——
                        // 「App 显示未锁、车实际还锁着」时要有出口。
                        // 冷却期同样置灰（2026-10-29 用户口径「都置灰」）：这枚也是物理写指令，
                        // 三枚一起挡，视觉上不要留一枚"看起来还能点"的
                        text = when {
                            busy == KvcxAction.RESUME -> "开锁中…" + waitedText
                            coolingSeconds > 0 -> "开锁 ${coolingSeconds}s"
                            else -> "开锁"
                        },
                        onClick = onResume,
                        enabled = busy == null && coolingSeconds == 0,
                        modifier = Modifier.weight(1f),
                    )
                }
                // 锁车 / 还车是物理写动作：开锁后的冷却期内（[KvcxRideState.unlockCooldownUntil]）
                // 置灰——车侧「已解锁」上报还没走完，紧接着发指令容易两头落空（2026-10-09）。
                // 冷却期按钮文案带剩余秒数（「锁车 3s」，2026-10-10）——只置灰不说话，
                // 用户不知道要等多久。左位开锁 / 解锁同样吃这道闸（2026-10-29 用户口径「都置灰」）
                RideActionButton(
                    text = when {
                        busy == KvcxAction.LOCK -> "锁车中…" + waitedText
                        coolingSeconds > 0 -> "锁车 ${coolingSeconds}s"
                        else -> "锁车"
                    },
                    onClick = onTempLock,
                    enabled = busy == null && coolingSeconds == 0,
                    modifier = Modifier.weight(1f),
                    filled = false,
                )
                RideActionButton(
                    text = when {
                        busy == KvcxAction.RETURN -> "还车中…" + waitedText
                        coolingSeconds > 0 -> "还车 ${coolingSeconds}s"
                        else -> "还车"
                    },
                    onClick = onReturn,
                    enabled = busy == null && coolingSeconds == 0,
                    modifier = Modifier.weight(1f),
                )
            }
        } else if (timerCanEnd) {
            // 右边那句是说明、不是动作：**它吃剩余宽度**（旧版左边按钮 + `Spacer(weight)` +
            // 右边不参与分配，窄屏 / 大字体下会被切掉尾巴）。单行放不下就换行，不省略号——
            // 「开车 / 还车在微信小程序里完成」被截成半句比多占一行更糟。
            // 文案按档分流（2026-11-03）：账号方式下这个形态只出现在「本机计时还在、订单查不到」
            // 的短暂窗口（刚建单落账中 / 断网 / 订单在别处刚结束），说「在微信小程序里完成」
            // 是错的——用户明明是在 App 里开的车。
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = onEndTimer) { Text("结束计时") }
                Text(
                    text = if (caps.wechatScan) {
                        "开车 / 还车在微信小程序里完成"
                    } else {
                        "订单状态待同步"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        key == BAR_SETTLED -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (summary?.needsSettle == true) {
                    RideActionButton(
                        text = "去微信结清",
                        onClick = onSettle,
                        modifier = Modifier.weight(1f),
                        filled = false,
                    )
                }
                RideActionButton(
                    text = "继续找车",
                    // 高频倒计时走独立的 suffix，不进 crossfade（ui-common 动效口径）
                    countdownSuffix = settleSeconds.takeIf { it > 0 }?.let { "${it}s" },
                    onClick = onContinue,
                    modifier = Modifier.weight(1f),
                )
            }
            // 「重新使用该车」（2026-10-10）：还车后原地重开这辆车（与其它开锁同一套闸）。
            // 单独一行、全宽——塞进上面那行会把文字挤成省略号；车号缺失（快照没拿到）
            // 时没有"该车"可重开，不摆。请求期间写「开启中…（已等 Ns）」并禁用：定位 + 建单
            // 最长十几秒，按钮纹丝不动时用户会以为没点上，再点一次被 busy 闸静默丢掉
            // （2026-10-29 用户报「点了没反应」）
            summary?.carNum?.let { car ->
                RideActionButton(
                    text = when (busy) {
                        KvcxAction.UNLOCK -> "开启中…" + waitedText
                        KvcxAction.DIRECT_UNLOCK -> "开锁中…" + waitedText
                        else -> "重新使用该车"
                    },
                    onClick = { onReuseCar(car) },
                    enabled = busy == null,
                    filled = false,
                )
            }
        }
    }
}

/**
 * 开锁后的「锁车 / 还车」冷却**剩余秒数**（2026-10-09 用户口径「开车后冷却三秒」；
 * 2026-10-10 加倒计时显示，逐秒走时——数字要看得见，旧的"不做中间帧"口径作废）。
 *
 * [until] = 冷却截止时刻（epoch ms；0 = 无冷却），返回剩余整秒（向上取整，见
 * [unlockCooldownSecondsLeft]；0 = 冷却结束）。到点即停、不空转；`until` 变化
 * （又开了一次锁）以新截止点重启。每秒重组的是动作行这一小块，可以接受。
 */
@Composable
private fun rememberUnlockCooldownSeconds(until: Long): Int {
    var seconds by remember(until) {
        mutableStateOf(unlockCooldownSecondsLeft(until, System.currentTimeMillis()))
    }
    LaunchedEffect(until) {
        while (true) {
            val now = System.currentTimeMillis()
            val remain = until - now
            seconds = unlockCooldownSecondsLeft(until, now)
            if (remain <= 0L) break
            delay(minOf(remain, 1_000L))
        }
    }
    return seconds
}

/**
 * 结算卡「继续找车」的剩余秒数（2026-10-31）：每秒一拍，到点停表。
 *
 * [deadlineAt] = 0 表示不自动收尾（没有结算卡 / 用户已主动点了别的动作），循环立即结束，
 * 不空转。数字只在动作区这一块重组，不会带着地图每秒重绘。
 */
@Composable
private fun rememberSettleSecondsLeft(deadlineAt: Long): Int {
    var seconds by remember(deadlineAt) {
        mutableStateOf(settleContinueSecondsLeft(deadlineAt, System.currentTimeMillis()))
    }
    LaunchedEffect(deadlineAt) {
        while (true) {
            val now = System.currentTimeMillis()
            seconds = settleContinueSecondsLeft(deadlineAt, now)
            if (deadlineAt <= 0L || now >= deadlineAt) break
            delay(minOf(deadlineAt - now, 1_000L))
        }
    }
    return seconds
}

/**
 * 动作区上区三种形态（车辆卡 / 骑行仪表盘 / 结算卡）**共用的卡片容器**。
 *
 * 2026-10-08 二轮统一：此前只有骑行卡套壳（且只在判得出锁状态时套），车辆卡与结算卡是
 * 裸文本块、骑行卡"判不出"时也是裸的——同一块位置三种长相，换状态就像换了个页面。
 * 现在三处共用这一个容器，规格与全项目唯一的 [AppCard] 同源（圆角、描边宽度、内边距都取
 * `AppCardDefaults`）：**要改规格就改那一处**，别在本文件另抄一份。
 *
 * [tone] = 状态色（骑行卡用，底色/描边随锁状态渐变，见 [RidingCardTone]）；
 * null = 无状态可报（车辆卡 / 结算卡 / 小程序计时卡）→ 中性底色。
 * **内边距与圆角与 [tone] 无关**：两态之间高度、缩进都不许变（这就是这张卡要修的事）。
 */
@Composable
private fun RideUpperCard(
    modifier: Modifier = Modifier,
    tone: RidingCardTone? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MaterialTheme.semanticColors
    val background by animateColorAsState(
        targetValue = when (tone) {
            RidingCardTone.Unlocked -> scheme.primary.copy(alpha = 0.07f)
            RidingCardTone.Locked -> scheme.onSurface.copy(alpha = 0.045f)
            RidingCardTone.Pending -> semantic.warning.copy(alpha = 0.08f)
            // 中性态（含"锁状态未知"与无状态）：比页面底深一档的淡底 + outlineVariant 描边，
            // 与 AppCard 同一套描边语言（它底取 surface、靠描边成形；这里是浮在地图边缘的
            // 一块常驻卡，淡底比纯描边更容易读成"一张卡"）
            else -> scheme.onSurface.copy(alpha = 0.03f)
        },
        animationSpec = Motion.state(),
        label = "rideUpperCardBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when (tone) {
            RidingCardTone.Unlocked -> scheme.primary.copy(alpha = 0.18f)
            RidingCardTone.Locked -> scheme.onSurface.copy(alpha = 0.08f)
            RidingCardTone.Pending -> semantic.warning.copy(alpha = 0.22f)
            else -> scheme.outlineVariant
        },
        animationSpec = Motion.state(),
        label = "rideUpperCardBorder",
    )
    val cardShape = if (LocalAppleStyle.current) AppleStyle.CardShape else AppCardDefaults.Shape
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(background)
            .border(1.dp, borderColor, cardShape)
            .padding(AppCardDefaults.Padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/**
 * 车辆卡的**上区**：车号 + 详情 +（账号方式）生成乘车码的次级入口。
 *
 * 版式（2026-10-01 打磨）：头行「车号 + 定位 + 收起」→ 站点与状态一行 → **居中**的次级入口。
 * 用户口径「生成乘车码按钮居中」：它原来右对齐、紧贴主动作那条边，看着像主动作的附属；
 * 居中之后它是一枚独立动作，主次关系反而更清楚。**别做成与主动作同宽**（2026-09-30 口径
 * 「整宽描边按钮太占高度」），也别挪到主动作下方（那会把主动作顶上去）。
 *
 * 详情那行与车辆行共用 [bikeInfoText]：同一辆车在列表和卡片里说法不同（尤其距离参照点）
 * 比少一行字更让人犯迷糊。
 */
@Composable
private fun RideCarUpper(
    carNum: String,
    bike: NearbyBike?,
    /**
     * 服务端明确说这辆车不可用时的原文（已出租 / 维修 / 不存在；2026-10-11）。
     * 非空时优先于"不在附近"那句：扫到一辆正被别人骑的车，卡上当场就该写「车辆已出租」。
     */
    issue: String?,
    /** 正在向快趣点名查这辆车：查询期间显「正在查询这辆车…」，别摆"不在附近"。 */
    querying: Boolean,
    caps: EbikeCapabilities,
    /** 距离的参照点是用户位置（true）还是地图中心（false），与列表同一口径。 */
    distanceFromUser: Boolean,
    /** 把镜头移到这辆车（卡片自己的定位动作；原来只有车号面板里那一枚）。 */
    onFocus: (String) -> Unit,
    onDismiss: () -> Unit,
    onGenerate: (String) -> Unit,
) {
    val detailColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    val warningColor = MaterialTheme.semanticColors.warning
    val bikeInfo = bike?.let { bikeInfoText(it, detailColor, distanceFromUser) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 10.dp, bottom = 2.dp),
    ) {
        RideUpperCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(
                    HugeIcons.ScooterElectric,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                    size = 20.dp,
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "车 $carNum",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (bike != null) {
                    IconButtonSmall(
                        icon = HugeIcons.MapsLocation02,
                        label = "在地图上定位这辆车",
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = { onFocus(carNum) },
                    )
                }
                IconButtonSmall(HugeIcons.Cancel01, "收起车辆卡", onClick = onDismiss)
            }
            Text(
                text = when {
                    bike != null && bikeInfo != null -> buildAnnotatedString {
                        append(bike.siteName.ifBlank { bike.campusName.ifBlank { "位置未知" } })
                        append(" · ")
                        append(bikeInfo)
                    }
                    // 服务端点名说过不可用：把那句原文摆出来（红色警示），别再说"不在附近"
                    issue != null -> AnnotatedString(issue)
                    querying -> AnnotatedString("正在查询这辆车…")
                    else -> AnnotatedString("这辆车不在附近这批结果里；用「按车号」输入车号后可以在地图上找它")
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (bike == null && issue != null) warningColor else detailColor,
            )
            // 账号方式：支付分免押的账号开不了锁，只能出码去微信扫，所以这一枚要留着。
            // **做小 + 居中**：整宽描边按钮太占高度，一枚居中的小文字按钮就够了。
            // 服务端说过不可用（已出租 / 维修）时不给这枚——给一辆骑不成的车出码没意义。
            if (caps.inAppRide && issue == null) {
                RideTextAction(
                    icon = HugeIcons.QrCode01,
                    text = "生成乘车码",
                    onClick = { onGenerate(carNum) },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

/** 骑行态的**上区**：状态色整卡（头行 + 倒计时 + 指标一行）。动作行在下区。 */
@Composable
private fun RideRidingUpper(
    ride: KqcxAuth.Ride?,
    rideFetchedAt: Long,
    busy: KvcxAction?,
    /** 开锁指令已发未确认（2026-10-08）：胶囊显「开锁未确认」、整卡转警示态。 */
    unlockPending: Boolean,
    /** 锁车指令已发但未确认到（2026-10-08）：胶囊显「锁车确认中…」，不是失败。 */
    lockPending: Boolean,
    timerActive: Boolean,
    timerStartAt: Long,
    /** 小程序方式（`caps.wechatScan`）：倒计时是预估的，进度线下写明以小程序为准。 */
    showEstimateNote: Boolean,
    onRefresh: () -> Unit,
    onRingFind: () -> Unit,
    onQueryLock: () -> Unit,
    onLocateCar: () -> Unit,
    onTimerExpired: () -> Unit,
) {
    // 状态色整卡（2026-10-08 用户口径「用状态颜色包裹车辆信息卡片」；同日二轮收口）：
    // 底与描边随锁状态渐变，**四态布局完全一致**——只换颜色与胶囊文案，高度恒定
    // （不触发地图让位那套）。判不出锁状态时走 [RidingCardTone.Unknown]：卡与胶囊照摆，
    // 不再退回"无壳 + 无胶囊"那套（那正是两态之间卡片变形、文字被切的原因）。
    val tone = ridingCardTone(
        locked = ride?.locked,
        unlockPending = unlockPending,
        lockPending = lockPending,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 10.dp)
            // 卡片与下区按钮之间留 10dp（按钮容器自带 8dp 上边距，这里补 2dp）
            .padding(bottom = 2.dp),
    ) {
        RideUpperCard(tone = tone) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(
                    HugeIcons.ScooterElectric,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                    size = 20.dp,
                )
                Spacer(Modifier.width(9.dp))
                // 车号 + 胶囊同住左侧那一段（`weight(1f)` 的盒子），右侧整块留给图标组：
                // 标题用 `weight(1f, fill = false)` 先量（够长就省略号），胶囊紧贴标题之后，
                // 图标**永远不会被长车号挤没**（旧版标题不参与分配、三个图标排在最后接剩余，
                // 车号一长就先丢图标）。
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = ride?.let { "车 ${it.carNum}" } ?: "骑行计时中",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 状态胶囊**可点**（2026-09-30 能力保留）：它显示的是最近一次拉取的
                    // 快照，点它 = 现查一次并把答案说出来（查询中在原地翻文案，不跳位置）。
                    // 只有"连订单都没有"（小程序计时态）才不摆——那时没有任何状态可报。
                    if (ride != null) {
                        Spacer(Modifier.width(8.dp))
                        RidingStateChip(
                            tone = tone,
                            text = ridingStateChipText(
                                querying = busy == KvcxAction.QUERY_LOCK,
                                locked = ride.locked,
                                unlockPending = unlockPending,
                                lockPending = lockPending,
                            ),
                            enabled = busy == null,
                            onClick = onQueryLock,
                        )
                    }
                }
                if (ride != null) {
                    IconButtonSmall(
                        icon = HugeIcons.MapsLocation02,
                        label = "在地图上定位到车",
                        enabled = busy == null,
                        onClick = onLocateCar,
                    )
                    IconButtonSmall(
                        // 响铃寻车（2026-09-30）：车在车堆里认不出时让车鸣笛。没有计费后果，
                        // 不用确认；与官方骑行页「响铃寻车」同一位置语义
                        icon = HugeIcons.BellRing,
                        label = "响铃寻车",
                        enabled = busy == null,
                        onClick = onRingFind,
                    )
                    IconButtonSmall(
                        icon = HugeIcons.Refresh,
                        label = "刷新骑行状态",
                        enabled = busy == null,
                        onClick = onRefresh,
                    )
                }
            }
            // 倒计时块按「有没有在案计时」**整块进出、不做动画**：它出现/消失会改变常驻块
            // 高度，页面据此把地图整幅平移（`liveBlock`，图层变换、不 resize、不重绘瓦片），
            // 所以这里不需要额外的冻结窗口。要给它加过渡也可以（地图会跟着平滑上移）。
            if (timerActive) {
                RideCountdown(
                    startAt = timerStartAt,
                    onExpired = onTimerExpired,
                    showEstimateNote = showEstimateNote,
                )
            }
            if (ride != null) {
                val elapsed = rememberRideElapsed(ride, rideFetchedAt)
                // 指标压成一行小字（2026-10-08）：原来三列「标签 + 值」把整卡顶得太高。
                // **左边那段吃剩余宽度、右端时刻只占自己的固有宽度**：旧版左边不参与分配、
                // 中间塞一根 `Spacer(weight)`，右端「更新于 15:09」在窄屏上被切掉半个字
                // （用户报「有些地方还被挡住」）。现在右边的时刻先量、永不裁，左边不够就省略号。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = buildString {
                            append("已骑 ${elapsed ?: "--"}")
                            ride.payMoneyCents?.takeIf { it > 0 }?.let { cents ->
                                append(" · 费用 ${MoneyFormat.fromFen(cents)}")
                            }
                            ride.batteryPercent?.takeIf { it in 1..100 }?.let { percent ->
                                append(" · 电量 $percent%")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            // 等宽数字：已骑每秒跳动不抖
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "更新于 ${clockText(rideFetchedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        maxLines = 1,
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    LabeledValue(label = "计时起点", value = clockText(timerStartAt))
                    LabeledValue(label = "免费时长", value = "15 分钟")
                }
            }
        }
        // 还车点列表在下面那块面板里，动作区不再补说明：两档现在都能拉图层
        // （2026-10-01 撤掉"小程序方式不拉"那道闸），空列表的说明在面板自己的空态里
    }
}

/**
 * 骑行卡头行的**状态胶囊**（[RidingCardTone] 四态配色的唯一出处；点它 = 现查锁状态）。
 *
 * 底色 / 文字 / 圆点都走 `animateColorAsState`（[Motion.stateMillis]，与整卡那层同一个节拍），
 * 文案走一层 `AnimatedContent` 交叉淡入：解锁 ↔ 已锁 ↔ 悬置之间切换时胶囊是**渐变**过去的
 * （此前颜色与文案都是硬切，正好与整卡那层渐变并排，一个渐变一个跳，反而更显眼）。
 */
@Composable
private fun RidingStateChip(
    tone: RidingCardTone,
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val scheme = MaterialTheme.colorScheme
    val semantic = MaterialTheme.semanticColors
    val background by animateColorAsState(
        targetValue = when (tone) {
            RidingCardTone.Unlocked -> scheme.primaryContainer
            RidingCardTone.Locked -> scheme.onSurface.copy(alpha = 0.07f)
            RidingCardTone.Pending -> semantic.warning.copy(alpha = 0.18f)
            RidingCardTone.Unknown -> scheme.onSurface.copy(alpha = 0.06f)
        },
        animationSpec = Motion.state(),
        label = "chipBg",
    )
    val foreground by animateColorAsState(
        targetValue = when (tone) {
            RidingCardTone.Unlocked -> scheme.onPrimaryContainer
            RidingCardTone.Locked -> scheme.onSurface.copy(alpha = 0.72f)
            RidingCardTone.Pending -> semantic.warning
            RidingCardTone.Unknown -> scheme.onSurface.copy(alpha = 0.6f)
        },
        animationSpec = Motion.state(),
        label = "chipFg",
    )
    val dot by animateColorAsState(
        targetValue = when (tone) {
            RidingCardTone.Unlocked -> scheme.primary
            RidingCardTone.Locked -> scheme.onSurface.copy(alpha = 0.45f)
            RidingCardTone.Pending -> semantic.warning
            RidingCardTone.Unknown -> scheme.onSurface.copy(alpha = 0.3f)
        },
        animationSpec = Motion.state(),
        label = "chipDot",
    )
    Row(
        modifier = Modifier
            // 命中区 40dp：胶囊的可见高度只有 ~27dp（竖向内边距 5dp），低于最小可点尺寸，
            // 而它是这张卡上唯一能"现查锁状态"的入口。头行旁边的 [IconButtonSmall] 本来就是
            // 40dp，所以撑到 40dp **不会**把这一行撑高（行高由 40dp 的图标按钮决定）。
            // 不用 minimumInteractiveComponentSize()：那会给整行加 48dp 的布局高度。
            //
            // **heightIn 与 clickable 必须留在外层、clip/background 放内层**：三者排在同一
            // 条链上时，被撑到 40dp 的是胶囊底色本身（~27dp → 40dp），可见胶囊变胖
            // （2026-11-06 交叉复核）。拆成两层后可见高度不变、命中区仍是 40dp。
            // 外层补同一个 `clip`：不补的话涟漪会被裁成 40dp 高的矩形，在胶囊上下各露
            // 约 6.5dp 的方角（2026-11-06 收尾复核）；clip 只影响绘制/涟漪，不改布局高度。
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(
                enabled = enabled,
                onClickLabel = "现查车辆锁状态",
                onClick = { haptics.tap(); onClick() },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(background)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Spacer(Modifier.width(6.dp))
            AnimatedContent(
                targetState = text,
                transitionSpec = {
                    fadeIn(animationSpec = Motion.reveal()) togetherWith
                        fadeOut(animationSpec = Motion.exit())
                },
                label = "chipText",
            ) { current ->
                Text(
                    text = current,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 结算态的**上区**：时长 / 费用 / 结算状态。两个出路在下区。容器与骑行卡同一份。 */
@Composable
private fun RideSettledUpper(summary: KvcxReturnSummary) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 10.dp, bottom = 2.dp),
    ) {
        RideUpperCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "已还车",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                summary.carNum?.let { car ->
                    Text(
                        text = "车 $car",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        maxLines = 1,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                summary.durationText?.let { LabeledValue(label = "本次骑行", value = it) }
                summary.feeText?.let { LabeledValue(label = "费用", value = it) }
            }
            Text(
                text = summary.settleText,
                style = MaterialTheme.typography.bodySmall,
                color = if (summary.settleWarning) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                },
            )
            Text(
                text = "金额与结算以快趣小程序为准。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
        }
    }
}

// ──────────────────────────── 车辆列表面板 ────────────────────────────

/**
 * 底部车辆面板（2026-09-30；2026-10-01 收口）：**可拖高度**的列表容器。
 *
 * 面板只装三样：拖动把手、头行（摘要 + 按车号 + 筛选 + 刷新）、列表。主动作条与免责那行
 * 在面板**之外**的页面底部常驻块里（`RideScreen`）——面板高度是定值、内容是变量，
 * 把动作条塞进来就是在赌它永远装得下（骑行态的仪表盘就是装不下的那个）。
 *
 * [showSpots] 由页面给：只有账号方式的骑行态才把列表换成还车点。小程序方式没有那一层
 * 图层，换成还车点只会得到一屏"没有数据"，不如让列表和地图上的车保持一致。
 *
 * 四态就地展示：还没查过（加载）/ 空（附「回到校区」出口）/ 失败（**保留上一次的列表**）/
 * 有数据。失败时不清空列表：拿用户刚看到的那批车配一条提示，比清成空白有用。
 */
/**
 * 空态的主按钮该指向哪（2026-12-12）：被筛选吃掉的指向「打开筛选」，其余指向「回到校区」。
 *
 * 空态文案说"关掉只看本校就能看到"时，出口必须是那个开关所在的弹层——指向「回到校区」
 * 等于把用户送到另一个方向。
 */
private fun BikeEmptyReason.fixableByFilter(): Boolean =
    this == BikeEmptyReason.Campus ||
        this == BikeEmptyReason.Available ||
        this == BikeEmptyReason.Batch

@Composable
internal fun RideBikePanel(
    state: BikeMapUiState,
    caps: EbikeCapabilities,
    showSpots: Boolean,
    /** 头行要不要摆「按车号」（主动作已经是它的时候不摆，见头行那处注释）。 */
    showCarNumberEntry: Boolean,
    spots: List<KvcxParkSpot>,
    refLat: Double,
    refLng: Double,
    refFromUser: Boolean,
    /** 面板高度：**给 lambda 而不是 Dp**（见 [panelHeightOf] 的注释）。 */
    panelHeight: () -> Dp,
    onResize: (Float) -> Unit,
    onResizeFinished: () -> Unit,
    onClusterTap: (String) -> Unit,
    onPick: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onGenerateForCar: (String) -> Unit,
    onResetToCampus: () -> Unit,
    onRefresh: () -> Unit,
    /** 头行那枚「按车号」：打开车号 / 出码面板。 */
    onOpenCarNumber: () -> Unit,
    onOpenFilter: () -> Unit,
    onSpotTap: (KvcxParkSpot) -> Unit,
    /** 当前选中的车号（车辆卡上那辆）：平铺列表里高亮它，并滚过去（2026-10-29）。 */
    selectedCarNum: String? = null,
    /** 头行那枚显示方式切换：按停车点 ↔ 按车辆。 */
    onToggleByBike: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val apple = LocalAppleStyle.current
    // 点地图标记 / 识别定位要滚到对应分组卡片：记录每张卡在滚动内容里的 y 偏移
    val clusterOffsets = remember { mutableMapOf<String, Int>() }
    // 每张卡**展开后多出来的高度**（px）：预测「上一张展开的卡正在收起、会把下面所有卡顶上去
    // 多少」。只在卡处于展开态时量（收起动画中途的值不覆盖），见 focus 那个 effect。
    val expandedExtraPx = remember { mutableMapOf<String, Int>() }
    // 这一帧之前展开的是哪张卡：预测收起位移用；收起 / 点空白时清空
    var previousExpandedKey by remember { mutableStateOf<String?>(null) }
    // 「按车辆」模式的平铺列表：点地图上的车辆图标后滚到这一行（2026-10-29；2026-12-11 起
    // 走 LazyColumn，滚动交给 `animateScrollToItem`，不再逐行记账）
    val bikeListState = rememberLazyListState()
    LaunchedEffect(state.byBike, selectedCarNum, showSpots) {
        if (!state.byBike || showSpots) return@LaunchedEffect
        val carNum = selectedCarNum ?: return@LaunchedEffect
        val index = state.bikes.indexOfFirst { it.carNum == carNum }
        if (index < 0) return@LaunchedEffect
        // `animateScrollToItem` 自己会分趟逼近移动中的目标（旧版手写偏移才需要
        // `awaitSettledOffset` 那套保护）：这里直接按行号滚，不留 300ms 的等待
        bikeListState.animateScrollToItem(index)
    }
    // 「按车号找车」（扫车身码 / 车辆卡定位）在按车辆模式没有停车点卡，`focusKey` 是 null；
    // 列表按这个车号滚过去（2026-12-11）。与上一条互不覆盖：点地图图标走 selectedCarNum，
    // 按车号找车走 focusCarNum——两条各自表达"用户要看这一辆"的不同入口。
    LaunchedEffect(state.focusCarNum, state.focusNonce, state.byBike) {
        if (!state.byBike) return@LaunchedEffect
        val carNum = state.focusCarNum ?: return@LaunchedEffect
        val index = state.bikes.indexOfFirst { it.carNum == carNum }
        if (index >= 0) bikeListState.animateScrollToItem(index)
    }
    LaunchedEffect(state.focusNonce) {
        val key = state.focusKey
        if (key == null) {
            // 收起（再点同一个数字 / 点地图空白处）：把「上一张展开的卡」的记账清掉，
            // 否则下一次展开会把一张已经收起的卡当成正在收起、预测出一个不存在的位移
            previousExpandedKey = null
            return@LaunchedEffect
        }
        // 面板里现在不是车辆列表（骑行态让位给还车点）：记账里留着的是**上一批车辆卡**的偏移，
        // 拿去滚还车点列表只会跳到不相干的位置。按车号定位那条路（`focusCar`）在骑行态也会
        // 设 focusKey，所以这道闸必须留着。
        // 「按车辆」模式没有停车点卡：那边由 `animateScrollToItem` 自己滚（见上面那个 effect）
        if (showSpots || state.byBike) {
            previousExpandedKey = state.expandedKey
            return@LaunchedEffect
        }
        // —— 滚到这张卡 ——
        // 目标卡的位置会因为「上一张展开的卡正在收起」（[Motion.stateMillis] 的高度动画）
        // 一路往上走。旧版只能等它落定再启程（[awaitSettledOffset]，最多 300ms），用户看到的
        // 是「点了数字，列表没动」。现在把那张卡**展开时多出来的高度**量下来、先减掉再滚：
        // 一次到位、不白等（2026-12-11）。量不到就退回等落定——那条路是对的，只是慢。
        val old = previousExpandedKey?.takeIf { it != key }
        // 立刻推进记账：动画期间再点一次，下一次要以这张为准
        previousExpandedKey = state.expandedKey
        val target = clusterOffsets[key] ?: run {
            val y = awaitSettledOffset(key, clusterOffsets) ?: return@LaunchedEffect
            scrollState.animateScrollTo((y - 8).coerceAtLeast(0))
            return@LaunchedEffect
        }
        // 上一张展开的卡必须在**目标卡上方**（在下方时目标卡的位置根本不动），而且还在这一批里
        //（换了一批车、它已经不在了，那个高度就不该再减）
        val shift = if (
            old != null &&
            state.clusters.any { it.key == old } &&
            (clusterOffsets[old] ?: Int.MAX_VALUE) < target
        ) {
            expandedExtraPx[old]
        } else {
            0
        }
        if (shift != null) {
            scrollState.animateScrollTo((target - shift - 8).coerceAtLeast(0))
        } else {
            val y = awaitSettledOffset(key, clusterOffsets) ?: return@LaunchedEffect
            scrollState.animateScrollTo((y - 8).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            // 高度在**测量相位**读（见 [panelHeightOf]）：拖动时只让布局失效，不重组
            .panelHeightOf(panelHeight)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            // 导航栏那份内边距归页面底部的常驻块（动作条 + 免责说明），面板飘在它上面
            .background(MaterialTheme.colorScheme.surface),
    ) {
        PanelDragHandle(onResize = onResize, onResizeFinished = onResizeFinished)
        // 面板内容在「车辆列表 ↔ 还车点」之间换时淡入淡出：高度是定值，内容别硬切
        Crossfade(
            targetState = showSpots,
            animationSpec = Motion.reveal(),
            label = "panelContent",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { spotsMode ->
            if (spotsMode) {
                RideSpotsContent(
                    spots = spots,
                    refLat = refLat,
                    refLng = refLng,
                    refFromUser = refFromUser,
                    onSpotTap = onSpotTap,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 头行整条也能拖面板（2026-12-11）：把手只有 22dp 高，手指稍偏就捏不住。
                    // 按钮不受影响——竖直方向过了 slop 才被这里接走，没过 slop 仍是按钮的点击。
                    .panelDragGesture(onResize, onResizeFinished),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            !state.queried -> "附近车辆"
                            // 两枚开关默认都开，这时只说「可用 N 辆」会漏掉"本校"这个前提
                            state.onlyAvailable && state.onlyOurCampus ->
                                "本校可用 ${state.bikeCount} 辆"
                            state.onlyAvailable -> "可用 ${state.bikeCount} 辆"
                            state.onlyOurCampus -> "本校 ${state.bikeCount} 辆"
                            else -> "附近 ${state.bikeCount} 辆"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = subtitleText(
                            state.queried,
                            state.loading,
                            state.updatedAtMillis,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                }
                // 「按车号」摆在头行、带文字（2026-10-01）：旧版是地图左下角一枚没有文字的
                // 圆形图标，压在面板上沿、跟拖动把手抢位置。两种使用方式里它都是同一枚，
                // 只是小程序方式没出码时主动作本身就是"按车号生成乘车码"，那时不重复摆。
                if (showCarNumberEntry) {
                    RideTextAction(
                        icon = HugeIcons.Keyboard,
                        text = "按车号",
                        onClick = onOpenCarNumber,
                    )
                }
                // 显示方式切换（2026-10-29）：按停车点 ↔ 按车辆。图标显示**当前模式**、
                // 按车辆时走主色；点一下切过去。摆在筛选左边——两者都是"怎么看这批车"
                RideMapModeButton(byBike = state.byBike, onClick = onToggleByBike)
                // 筛选收成一枚图标、摆在刷新左边（2026-09-30 用户口径）：两枚开关常驻会吃掉
                // 面板一大截高度，而列表本身才是这块面板的主角
                RideFilterButton(
                    filtered = !state.onlyAvailable || !state.onlyOurCampus,
                    onClick = onOpenFilter,
                )
                // 刷新按钮 ↔ 转圈交叉淡入（2026-10-19）：旧版是硬切，加载一次头行就闪一下。
                // 外层固定 40dp，两种形态同尺寸；loading 那份继续吞触摸（见里面那层 pointerInput）
                Box(modifier = Modifier.size(40.dp)) {
                    AnimatedContent(
                        targetState = state.loading,
                        transitionSpec = {
                            fadeIn(animationSpec = Motion.reveal()) togetherWith
                                fadeOut(animationSpec = Motion.exit())
                        },
                        label = "refreshSlot",
                        modifier = Modifier.fillMaxSize(),
                    ) { loading ->
                        if (loading) {
                            // 占位与右边那枚刷新按钮**同尺寸（40dp）**：旧版是 20dp 圈 + 12dp 横垫
                            // （44dp），一加载头行的标题列就左右挪 4dp——刷新一次跳一下
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    // 刷新后按钮换成转圈，这块必须继续吃掉点击：否则第二次点会落到
                                    // 下面的地图上，被 osmdroid 当成双击放大。
                                    .pointerInput(Unit) {
                                        detectTapGestures(onTap = {}, onDoubleTap = {})
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            IconButtonSmall(
                                icon = HugeIcons.Refresh,
                                label = "刷新附近车辆",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = onRefresh,
                            )
                        }
                    }
                }
            }
            // 失败提示留在列表上方：它要一直看得见，不被列表滚走。
            // 列表为空时不再重复一遍——下面那版空态已经把"这次没查到"说清楚了。
            // **判据用 displayEmpty**（2026-12-11）：按车辆模式没有簇，只看 clusters 会让
            // 这一条永远不出现
            state.failure?.takeIf { !state.displayEmpty }?.let { failure ->
                InlineNoticeRow(
                    message = BikeMapViewModel.failureText(failure),
                    tone = NoticeTone.Warning,
                )
            }

            // 列表区：两种显示方式共用一个**有界**容器（`weight(1f)`）。
            // **「按车辆」那份必须是 LazyColumn，而且不能塞进 verticalScroll**（2026-12-11）：
            // 一百多行全量组合，首帧 / 换批 / 滚动都是 O(车数)；LazyColumn 放进
            // verticalScroll 里则会被量成无限高，直接崩。所以滚动容器按模式各用各的。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when {
                    !state.queried -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        LoadingHint(
                            title = "正在查附近的车",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                        )
                    }

                    // 空态走公共的 EmptyHint：标题 + 正文 + 一个出口，与其它页的空态同一套观感。
                    // 「查失败」与「这一带真没车」分开说：失败时上面已经挂着一条网络提示，
                    // 底下再写一句「附近没有车」等于把"查询没成"说成"这里没车"（2026-10-01）。
                    // **判据走 displayEmpty**（2026-12-11）：按车辆模式不建簇，只看 clusters
                    // 会把它误判成「附近没有车」（真机报过的回归）
                    state.displayEmpty -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        EmptyHint(
                            title = if (state.failure != null) "这次没查到" else "附近没有车",
                            body = if (state.failure != null) {
                                // 走到这个分支说明列表本身就是空的（上一次的结果若还在，
                                // `failQuery` 不会清它，上面那条提示行会挂着）——别写「里是上一次的结果」
                                "查询没成功；点右上角刷新重试，或把地图拖到别处看看。"
                            } else {
                                // 文案按**实际被哪一道筛掉**说（2026-12-12，见 BikeEmptyReason）：
                                // 旧版按两个开关的当前值猜，"附近没有车"可能其实是接口没回、
                                // 也可能是 20 辆全被围栏筛掉，用户照着提示关开关也修不好
                                when (state.emptyReason) {
                                    BikeEmptyReason.Batch ->
                                        if (state.batchFilter.isEmpty()) {
                                            "三批车型都被筛掉了；在筛选里至少打开一批"
                                        } else {
                                            "这一带取到 ${state.fetchedCount} 辆车，" +
                                                "都被车型批次筛掉了；在筛选里打开对应批次"
                                        }
                                    BikeEmptyReason.Campus ->
                                        "这一带取到 ${state.fetchedCount} 辆车，都不在本校校区内；" +
                                            "关掉「只看本校」就能看到"
                                    BikeEmptyReason.Available ->
                                        "这一带取到 ${state.fetchedCount} 辆车，当前都不可用" +
                                            "（在骑 / 维修 / 离线）；关掉「只看可用」就能看到"
                                    // 展示范围被视口裁到屏幕内（2026-12-11）：空不是"这一带没车"，
                                    // 是"只显示眼前这一片"——先说清，别让人以为查挂了
                                    BikeEmptyReason.Distance ->
                                        if (state.viewportCapped) {
                                            "当前只显示视野附近的车辆；缩小地图看看这一带别处，" +
                                                "或把地图拖过去"
                                        } else {
                                            "视图缩得较小时只刷新中心附近的车辆；放大地图再看看，" +
                                                "或拖到别处试试"
                                        }
                                    // 还车点图层按校区出（2026-11-18）：人离校区太远、这一带又没有车时，
                                    // 拿不到任何校区当上下文，红框整片画不出来——说清楚，别让人以为坏了
                                    else ->
                                        "这一带暂时没有车，把地图拖到别处再看看。" +
                                            "还车点范围是按校区提供的，离校区太远时画不出来"
                                }
                            },
                            actionLabel = if (state.emptyReason.fixableByFilter()) {
                                "打开筛选"
                            } else {
                                "回到校区"
                            },
                            onAction = if (state.emptyReason.fixableByFilter()) {
                                onOpenFilter
                            } else {
                                onResetToCampus
                            },
                        )
                    }

                    // 两种列表之间走淡入淡出（与面板「车辆 ↔ 还车点」同一节拍）：
                    // 切显示方式时整列硬换会"啪"一下，看不出是同一批车换了种排法
                    else -> Crossfade(
                        targetState = state.byBike,
                        animationSpec = Motion.reveal(),
                        label = "mapModeList",
                    ) { byBike ->
                        if (byBike) {
                            // 「按车辆」模式（2026-10-29）：平铺的车辆列表，与地图的逐辆图标
                            // 同一粒度。点行 = 选中这辆车（动作条换成车辆卡）；
                            // **2026-12-11 起走 LazyColumn**：一百多行只组合可见的那几行，
                            // 选中 / 点标记后的滚动交给 `animateScrollToItem`（它自己会分趟
                            // 逼近移动中的目标，别再手写偏移记账）。
                            LazyColumn(
                                state = bikeListState,
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = if (apple) Arrangement.Top else Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(items = state.bikes, key = { _, bike -> bike.carNum }) { index, bike ->
                                    Column(Modifier.fillMaxWidth()) {
                                        RideBikeCard(
                                            bike = bike,
                                            selected = bike.carNum == selectedCarNum,
                                            distanceFromUser = state.distanceFromUser,
                                            caps = caps,
                                            onClick = { onPick(bike.carNum) },
                                            onUnlock = onUnlock,
                                            onGenerate = onGenerateForCar,
                                            highlightBatch = state.highlightBatch,
                                        )
                                        if (apple && index < state.bikes.lastIndex) {
                                            Box(Modifier.padding(vertical = 4.dp)) {
                                                RideListDivider(startInset = 26.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // 卡片按簇键做进出场淡入淡出（见 AnimatedCardList）：
                                // 旧版换一批结果时整列硬切，卡片凭空出现/消失
                                AnimatedCardList(
                                    items = state.clusters,
                                    itemKey = { it.key },
                                    spacing = 8.dp,
                                    label = "clusterCards",
                                    divider = if (apple) {
                                        { RideListDivider(startInset = 42.dp) }
                                    } else {
                                        null
                                    },
                                ) { cluster ->
                                    RideClusterCard(
                                        cluster = cluster,
                                        expanded = cluster.key == state.expandedKey,
                                        distanceFromUser = state.distanceFromUser,
                                        caps = caps,
                                        onClick = { onClusterTap(cluster.key) },
                                        onPick = onPick,
                                        onUnlock = onUnlock,
                                        onGenerateForCar = onGenerateForCar,
                                        highlightBatch = state.highlightBatch,
                                        // 展开后多出来的高度（预测收起位移用，见 focus 那个 effect）
                                        onExpandedHeight = { px -> expandedExtraPx[cluster.key] = px },
                                        modifier = Modifier.onGloballyPositioned { coords ->
                                            // 拖面板时整列每帧都会重排、这里每帧都会被回调：值没变就不写
                                            val y = coords.positionInParent().y.roundToInt()
                                            if (clusterOffsets[cluster.key] != y) {
                                                clusterOffsets[cluster.key] = y
                                            }
                                        },
                                    )
                                }
                                // 封顶之外还有更远的停车点：说清一句，别让用户以为这一带就这么多
                                if (state.clusterOverflow > 0) {
                                    Text(
                                        text = "还有 ${state.clusterOverflow} 处更远，把地图拖过去看",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
                }
            }
        }
    }
}

/** 目标卡位置"连续多少帧没动"才算落定（60Hz 上 ≈50ms；缓动尾巴每帧的位移已经不到 1px）。 */
private const val FOCUS_SETTLE_FRAMES = 3

/**
 * 等目标卡位置的**时间**上限（毫秒）：[Motion.stateMillis] 的多倍余量。
 *
 * 按时间封顶、**不按帧数**（2026-10-01 终审改）：帧数和刷新率挂钩，同样 20 帧在 60Hz 是
 * 333ms、在 120Hz 只有 167ms——后者会赶在收起动画（190ms）结束前启程，等于白等。真机
 * （Redmi K70）就是 120Hz。
 */
private const val FOCUS_SETTLE_MAX_MS = 300L

/**
 * 等 [key] 这张卡在滚动内容里的位置**落定**，返回落定后的 y 偏移；卡不在列表里时回 null。
 *
 * 位置由布局回调每帧写进 [offsets]（[RideBikePanel] 里的 `clusterOffsets`），这里逐帧读它
 * 当轮询：连续 [FOCUS_SETTLE_FRAMES] 帧没变 = 上一张卡的收起动画走完了。
 *
 * 为什么必须等：点地图上的数字会**同时**做两件事——展开目标卡、收起上一张展开的卡。
 * 后者的高度动画（[Motion.stateMillis]）会把目标卡一路上推，当帧记下的位置是最"低"的那一份；
 * 拿它直接滚就是滚过头（卡片落到视口上方，用户以为"没滚到对应卡片"）。等到落定再滚，
 * 一次到位、不回头，也不用为此写死一个动画时长。
 *
 * **别把"读一次记账就滚"改回来**，也别在这里改成 `delay(动画时长)`：前者是这条报障的成因，
 * 后者把延迟写死了——本来就没在动的时候（第一次点标记）白等一段。
 */
private suspend fun awaitSettledOffset(key: String, offsets: Map<String, Int>): Int? {
    var last: Int? = null
    var stable = 0
    var baseNanos = -1L
    var waitedMs = 0L
    while (waitedMs < FOCUS_SETTLE_MAX_MS) {
        withFrameNanos { frameNanos ->
            if (baseNanos < 0L) baseNanos = frameNanos
            waitedMs = (frameNanos - baseNanos) / 1_000_000L
        }
        val now = offsets[key]
        if (now == null) {
            // 还没布局（列表刚换了一批）：重置计时。"没有"不算稳定，等满时限就当作不在列表里
            last = null
            stable = 0
            continue
        }
        if (now == last) {
            stable += 1
            if (stable >= FOCUS_SETTLE_FRAMES) return now
        } else {
            last = now
            stable = 0
        }
    }
    return offsets[key]
}

/**
 * 面板里卡片列表的进出场动画（2026-10-19 用户口径「卡片消失和出现要有动画，不要突然
 * 出现消失」）。
 *
 * 触发判据是**卡片的身份集合**（[itemKey] 组成的列表），不是整份数据：拖动停稳后刷新
 * 回来的还是同一批停车点、只是距离数字变了，这时内容原地更新、不播过渡；换了一片区域
 * 或某处车没了/多出来才淡入淡出。
 *
 * 高度用 [SizeTransform] 收在同一节拍（[Motion.revealMillis]，与动作区同一套缓动）——直接抽走
 * 旧列表会让下方内容瞬移。新旧两份同时组合 200ms 左右，列表封顶 24 条，可以接受。
 */
@Composable
private fun <T> AnimatedCardList(
    items: List<T>,
    itemKey: (T) -> Any,
    spacing: Dp,
    label: String,
    divider: (@Composable () -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = items,
        contentKey = { list -> list.map(itemKey) },
        transitionSpec = {
            (fadeIn(animationSpec = Motion.reveal()) togetherWith
                fadeOut(animationSpec = Motion.exit())).using(
                SizeTransform(clip = false) { _, _ ->
                    Motion.reveal()
                },
            )
        },
        label = label,
        modifier = Modifier.fillMaxWidth(),
    ) { list ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = if (divider == null) Arrangement.spacedBy(spacing) else Arrangement.Top,
        ) {
            list.forEachIndexed { index, item ->
                key(itemKey(item)) { content(item) }
                if (divider != null && index < list.lastIndex) {
                    Box(Modifier.padding(vertical = spacing * 0.5f)) { divider() }
                }
            }
        }
    }
}

/**
 * 苹果风面板列表的行间发丝线。
 *
 * AppCard 的 surface 与底部面板底色相同（浅色都是 #FFFFFF、深色都是 #1C1C1E），
 * 卡片边界看不出来；只在苹果风补一条 iOS 列表分隔线，默认主题仍靠描边卡片分行。
 * [startInset] 对齐行首文字：停车点 / 还车点卡 42dp，按车辆卡 26dp。
 */
@Composable
private fun RideListDivider(startInset: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startInset)
            .height(0.5.dp)
            .background(LocalAppleColors.current.separator),
    )
}

/**
 * 地图显示方式切换（2026-10-29）：按停车点（聚合圈 + 数字）↔ 按车辆（逐辆图标）。
 *
 * 图标显示**当前模式**、按车辆时走主色——用户一眼知道自己现在看的是哪一种，点一下切过去。
 * 不做分段控件：头行已经有「按车号 / 筛选 / 刷新」，再塞两段会把标题挤成两行。
 */
@Composable
private fun RideMapModeButton(byBike: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        AppIcon(
            if (byBike) HugeIcons.ScooterElectric else HugeIcons.MapPin,
            contentDescription = if (byBike) {
                "当前按车辆显示，点此切换为按停车点"
            } else {
                "当前按停车点显示，点此切换为按车辆"
            },
            tint = if (byBike) scheme.primary else scheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.size(19.dp),
            size = 19.dp,
        )
    }
}

/**
 * 面板头行的筛选图标（2026-09-30）：两枚开关收进弹层，图标本身只占一个按钮位。
 *
 * 尺寸与头行其它控件一致（40dp）：它旁边就是「按车号」与刷新，三个按钮高低不齐最显眼。
 *
 * [filtered] = 有开关被关掉（偏离默认）。默认两枚都开，所以"被关掉"才是需要提示的状态：
 * 图标加一枚小点，用户一眼知道列表里混着平时会被筛掉的车。
 */
@Composable
private fun RideFilterButton(filtered: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
            AppIcon(
                HugeIcons.Filter,
                contentDescription = if (filtered) "筛选（有开关已关掉）" else "筛选",
                tint = if (filtered) scheme.primary else scheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.size(19.dp),
                size = 19.dp,
            )
        }
        if (filtered) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 9.dp, end = 9.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
            )
        }
    }
}

/**
 * 筛选弹层：两枚长期开关 + 三批车型的临时筛选，收进一个入口，面板头行只留摘要 + 按车号 + 筛选 + 刷新。
 *
 * 数据已在手上，改动只重算簇与图层、不重查接口（DESIGN §3.9）。
 * **车型筛选不落盘**（2026-12-11）：它是"这一次想看哪批"的临时选择，与另外两个长期偏好不同。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideFilterSheet(
    onlyOurCampus: Boolean,
    onlyAvailable: Boolean,
    batchFilter: Set<BikeBatch>,
    onToggleOnlyOurCampus: () -> Unit,
    onToggleOnlyAvailable: () -> Unit,
    onToggleBatch: (BikeBatch) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberAppSheetState(skipPartiallyExpanded = true)
    // 把手用 M3 默认那根（全项目一致）；顶距交给它自带的那一段，自己不再垫
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SettingsRows(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalSpacing = 8.dp,
        ) {
            Text(
                text = "筛选附近车辆",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            SettingSwitchRow(
                title = "只看本校",
                subtitle = "快趣同时服务隔壁江西师大，不筛会把师大校园的车也画进来；" +
                    "同时也筛还车点（禁停区不筛，那是安全提示）。关掉后地图上的校区描边也不显示",
                checked = onlyOurCampus,
                onCheckedChange = { onToggleOnlyOurCampus() },
            )
            SettingSwitchRow(
                title = "只看可用",
                subtitle = "过滤离线与电量低于运营方阈值的车",
                checked = onlyAvailable,
                onCheckedChange = { onToggleOnlyAvailable() },
            )
            // 车型批次（2026-12-11 用户口径）：三批各自开 / 关，默认全开。
            // 三批全关时列表为空、空态会提示至少打开一批——**别把空集合当"全部"**。
            Text(
                text = "车型批次",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 6.dp),
            )
            BikeBatch.entries.forEach { batch ->
                SettingSwitchRow(
                    title = batch.label,
                    subtitle = when (batch) {
                        BikeBatch.First -> "车号 1 开头、后三位小于 600"
                        BikeBatch.Second -> "车号 1000006xx 起（第二批投放）"
                        BikeBatch.Third -> "车号 2 开头（第三批投放）"
                    },
                    checked = batch in batchFilter,
                    onCheckedChange = { onToggleBatch(batch) },
                )
            }
            Text(
                text = "只看本校 / 只看可用会记住；车型筛选只对这一次生效。" +
                    "所有改动只重算列表与图层，不重新请求接口。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
        }
    }
}

/** 分组卡片：收起时一行，展开后在其下逐个列出该停车点的车。 */
@Composable
private fun RideClusterCard(
    cluster: BikeCluster,
    expanded: Boolean,
    distanceFromUser: Boolean,
    caps: EbikeCapabilities,
    onClick: () -> Unit,
    onPick: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onGenerateForCar: (String) -> Unit,
    /** 「按车号标注新车型」开关（2026-12-11），见 [RideBikeRow]。 */
    highlightBatch: Boolean = false,
    /** 展开后那段内容的高度（px）：面板拿它预测「上一张卡收起会把目标卡顶上去多少」。 */
    onExpandedHeight: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    // **一张卡**装下整个停车点：头行 + 展开后的车辆行，行与行之间用发丝线分。
    // 旧版是"头一张卡 + 每辆车各一张卡"，展开后一屏能摞出七八个描边圆角，
    // 从属关系全靠缩进暗示（用户 2026-09-30 反馈「好丑」）。
    AppCard(
        modifier = modifier.fillMaxWidth(),
        highlighted = expanded,
        contentPadding = PaddingValues(0.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (expanded) "收起该停车点" else "展开该停车点") {
                        haptics.tap()
                        onClick()
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    HugeIcons.ScooterElectric,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp),
                    size = 18.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cluster.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = clusterMetaText(cluster, distanceFromUser),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurface.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // 箭头转到朝下表示展开，转场比直接换图标顺眼。
                // 走 Motion.state()（与同页其余过渡同族）——默认是 spring，
                // 在"展开/收起走高度动画"旁边会显得比内容先到、节奏脱节
                val rotation by animateFloatAsState(
                    targetValue = if (expanded) 90f else 0f,
                    animationSpec = Motion.state(),
                    label = "clusterChevron",
                )
                AppIcon(
                    HugeIcons.ChevronRight,
                    contentDescription = null,
                    tint = scheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
            // 展开 / 收起走高度 + 淡入淡出（2026-10-01 用户口径「点击地点卡片展开收起时要有动画」）：
            // 旧版是 `if (expanded)` 直接增删，一屏里内容瞬移；展开用 [Motion.revealMillis]、
            // 收起用 [Motion.stateMillis]，与动作区那套窗口升降同一个手感
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    animationSpec = Motion.reveal(),
                    expandFrom = Alignment.Top,
                ) + fadeIn(animationSpec = Motion.reveal()),
                exit = shrinkVertically(
                    animationSpec = Motion.state(),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(animationSpec = Motion.exit()),
            ) {
                Column(
                    // 只在**展开态**量这段的高度（收起动画那几帧它是逐渐变小的，量了会记成半截）：
                    // 面板拿这个值预测「它收起时，下面的卡会被顶上去多少」（2026-12-11）。
                    modifier = if (expanded) {
                        Modifier.onGloballyPositioned { onExpandedHeight(it.size.height) }
                    } else {
                        Modifier
                    },
                ) {
                    cluster.bikes.forEach { bike ->
                        // 卡内分隔线的规格在 AppCardDivider 里（0.6 透明度），别在这写死一份
                        AppCardDivider(modifier = Modifier.padding(start = 14.dp))
                        RideBikeRow(
                            bike = bike,
                            distanceFromUser = distanceFromUser,
                            // 账号方式已登录才给「开锁」：那是写操作，有计费后果；其余给「生成乘车码」
                            canUnlock = caps.directUnlock,
                            onClick = { onPick(bike.carNum) },
                            onUnlock = { onUnlock(bike.carNum) },
                            onGenerate = { onGenerateForCar(bike.carNum) },
                            highlightBatch = highlightBatch,
                        )
                    }
                }
            }
        }
    }
}

/** 批次三角的直角边（dp）：要放下一个「二 / 三」字，车号行的缩进宽度必须 ≥ 它。 */
private val BATCH_TRIANGLE_DP = 24f

/** 三角上那个字的字号（sp）。 */
private const val BATCH_LABEL_SP = 10f

/**
 * 车辆行：**整行点击 = 选中这辆车**（动作条换成车辆卡），行尾直接给生成乘车码 / 开锁。
 *
 * 它不再是独立的描边卡（那是"卡片摞卡片"的来源）：行属于上面那张停车点卡，
 * 与相邻行之间用发丝线分，缩进对齐头行的文字。
 *
 * 行尾那枚动作是 2026-09-30 用户口径加上来的：行的信息（车号 / 状态 / 电量 / 距离）
 * 和车辆卡里那份差不多，那就没必要非得先点开卡片才能出码——**能力直接放在行上**。
 * 账号方式已登录给「开锁」，其余给「生成乘车码」（没登录也能生成一张去微信扫）。
 *
 * 术语按 DESIGN §3.9 收口：界面里不再出现"出码"这个说法。
 */
@Composable
private fun RideBikeRow(
    bike: NearbyBike,
    distanceFromUser: Boolean,
    canUnlock: Boolean,
    onClick: () -> Unit,
    onUnlock: () -> Unit,
    onGenerate: () -> Unit,
    /**
     * 「按车号标注新车型」（2026-12-11）：第二批 / 第三批的车号行左上角画一个三角。
     * 关掉设置开关时传 false，整层不画。
     */
    highlightBatch: Boolean = false,
    /**
     * 左内边距：在停车点卡里缩进到停车点名那一列（14 + 图标 18 + 间距 10，2026-09-30）；
     * 「按车辆」模式的平铺列表没有上一层标题，给 14 即可（2026-10-29）。
     */
    startPadding: Dp = 42.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    // 批次三角（2026-12-11 用户口径）：第二批 / 第三批各一个颜色 + 一个字，深浅模式都读主题色
    // 与对应的 on 色（保证对比）。第一批不画。
    val batchTint = if (highlightBatch) {
        when (bike.batch) {
            BikeBatch.First -> null
            BikeBatch.Second -> scheme.primary
            BikeBatch.Third -> scheme.tertiary
        }
    } else {
        null
    }
    val batchOnTint = when (bike.batch) {
        BikeBatch.Second -> scheme.onPrimary
        BikeBatch.Third -> scheme.onTertiary
        BikeBatch.First -> scheme.onSurface
    }
    val batchLabel = if (highlightBatch) {
        when (bike.batch) {
            BikeBatch.First -> null
            BikeBatch.Second -> "二"
            BikeBatch.Third -> "三"
        }
    } else {
        null
    }
    // 每行复用同一个 Path / Paint：滚动时每帧都会走 drawWithContent，别每帧 new
    val triangle = remember { Path() }
    val labelPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                // 左上角直角三角形（2026-12-11 用户口径）：**只占缩进区**，不压车号、不改行高。
                // 直角边固定 24dp（要放下一个「二 / 三」字）；缩进宽度必须 ≥ 它，
                // 按车辆模式的 26dp 就是为这个留的。
                if (batchTint != null && batchLabel != null) {
                    val size = BATCH_TRIANGLE_DP.dp.toPx()
                    triangle.reset()
                    triangle.moveTo(0f, 0f)
                    triangle.lineTo(size, 0f)
                    triangle.lineTo(0f, size)
                    triangle.close()
                    drawPath(path = triangle, color = batchTint)
                    drawIntoCanvas { canvas ->
                        labelPaint.color = batchOnTint.toArgb()
                        labelPaint.textSize = BATCH_LABEL_SP.sp.toPx()
                        // 三角的重心附近：直角边 24dp 时 (7.2dp, 10.6dp) 左右，字落在斜边内侧
                        canvas.nativeCanvas.drawText(
                            batchLabel,
                            size * 0.30f,
                            size * 0.44f,
                            labelPaint,
                        )
                    }
                }
            }
            .clickable(onClickLabel = "选中车 ${bike.carNum}") {
                haptics.tap()
                onClick()
            }
            .padding(start = startPadding, end = 14.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = bike.carNum,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                if (bike.batteryLowBadge) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "电量低",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.semanticColors.warning,
                    )
                }
            }
            Text(
                text = bikeInfoText(bike, scheme.onSurface.copy(alpha = 0.6f), distanceFromUser),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurface.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = if (canUnlock) onUnlock else onGenerate,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        ) {
            Text(
                // 两段式（2026-10-21）：远程开锁改叫「开启」——创建订单、车保持已锁，
                // 解锁在骑行卡上点
                text = if (canUnlock) "开启" else "生成乘车码",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * 「按车辆」模式的平铺卡片（2026-10-29）：一张卡一辆车。
 *
 * 行内容与停车点卡里的车辆行是同一个 [RideBikeRow]（车号 / 状态 / 电量 / 车型 / 距离 +
 * 行尾动作），只是没有上一层标题、左内边距收回到 14dp；选中的那辆整卡高亮，与停车点卡
 * 展开态同一套视觉。点行 = 选中这辆车（动作条换成车辆卡），与点地图上的车辆图标同一条路。
 */
@Composable
private fun RideBikeCard(
    bike: NearbyBike,
    selected: Boolean,
    distanceFromUser: Boolean,
    caps: EbikeCapabilities,
    onClick: () -> Unit,
    onUnlock: (String) -> Unit,
    onGenerate: (String) -> Unit,
    /** 「按车号标注新车型」开关（2026-12-11），见 [RideBikeRow]。 */
    highlightBatch: Boolean = false,
    modifier: Modifier = Modifier,
) {
    AppCard(
        modifier = modifier.fillMaxWidth(),
        highlighted = selected,
        contentPadding = PaddingValues(0.dp),
    ) {
        RideBikeRow(
            bike = bike,
            distanceFromUser = distanceFromUser,
            canUnlock = caps.directUnlock,
            onClick = onClick,
            onUnlock = { onUnlock(bike.carNum) },
            onGenerate = { onGenerate(bike.carNum) },
            highlightBatch = highlightBatch,
            // 26dp：给左上角那个 24dp 的批次三角留位（2026-12-11），车号不再从 14dp 起
            startPadding = 26.dp,
        )
    }
}

// ──────────────────────────── 车号 / 出码面板 ────────────────────────────
/**
 * 车号面板（2026-09-30；2026-10-01 收口）：**生成乘车码与按车号用车共用的唯一容器**。
 *
 * 输入、最近车号、码、用码动作都在一个面板里走完。
 *
 * 两档的差别只有"主动作是什么"：小程序方式是「生成乘车码」，账号方式是「开锁」。
 * **码区那一段是同一份**（含保存 / 去微信那两个用码按钮）——旧版把整段按档复制了一遍，
 * 结果同一个位置两档长得不一样：小程序方式是常占位的空框 + 常显置灰的按钮，
 * 账号方式是整块条件渲染，码出来时把下方内容顶一下。现在统一成前者。
 *
 * 含输入框，所以走 [ImeAwareModalBottomSheet]（键盘与退场时序只有那一份实现）；
 * 关面板统一走它的 `pendingDismiss`，退场动画跑完再落状态、再执行动作。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideCarNumberSheet(
    caps: EbikeCapabilities,
    carInput: String,
    inputError: String?,
    /** 最近生成过的那**一个**车号（完整车号）；null = 还没有过。 */
    lastRecent: String?,
    resolvedCarNum: String?,
    /** 想要哪辆车出码；与 [qrCarNum] 对齐且位图非空时才算"码已就绪"。 */
    wantedCarNum: String?,
    qrCarNum: String?,
    qrBitmap: Bitmap?,
    qrSaved: Boolean,
    onCarInput: (String) -> Unit,
    onPickRecent: () -> Unit,
    onScanBodyCode: (() -> Unit)?,
    onLocateCar: () -> Unit,
    onGenerate: () -> Unit,
    onSave: () -> Unit,
    onWechatScan: () -> Unit,
    onUnlock: () -> Unit,
    onDismiss: () -> Unit,
) {
    val mini = caps.wechatScan
    // 生成是异步的（zxing 渲染在位图线程）：按车号对齐，码真出来了才铺进框里
    val ready = wantedCarNum != null && qrCarNum == wantedCarNum && qrBitmap != null
    /** 手里这张码**就是当前输入这辆车的**——这时再摆一枚「生成乘车码」就是重复。 */
    val upToDate = ready && resolvedCarNum != null && resolvedCarNum == qrCarNum
    /**
     * 关面板 / 关掉再做一件事（去微信、开锁）都走这条请求：交给弹层先播退场动画、
     * 再落状态、最后执行动作（[ImeAwareModalBottomSheet] 的 `pendingDismiss`）。
     */
    var closeAfter by remember { mutableStateOf<(() -> Unit)?>(null) }
    val requestClose: (after: () -> Unit) -> Unit = { after ->
        // 只认第一次：退场那 300ms 里内容还点得动，重复触发会把「打开微信」跑两遍
        if (closeAfter == null) closeAfter = after
    }

    // 把手用 M3 默认那根：本页另外三个弹层与全项目其余弹层都是它，观感统一；
    // 内容顶距交给把手自带的那一段，自己不再垫。
    // 面板内容**可滚**：输入框在上、码区 240dp 在下，小屏上本来就不可能一屏放下
    // （键盘起来更不可能），不滚成了"用码按钮永远够不着"。这一处的取舍与充值弹层
    // 「内容固定不可滚」不同，那边的问题是滚到底滚不到位。
    ImeAwareModalBottomSheet(onDismiss = onDismiss, pendingDismiss = closeAfter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (mini) "按车号生成乘车码" else "按车号用车",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                // 尺寸不写死：M3 的 IconButton 自己保证 48dp 触摸区（旧版压到 32dp）
                IconButton(onClick = { requestClose {} }) {
                    AppIcon(
                        HugeIcons.Cancel01,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp),
                        size = 20.dp,
                    )
                }
            }
            Text(
                text = if (mini) {
                    "车身上的码看不清时，用这里生成一张，存进相册后在微信「扫一扫 → 相册」选图。"
                } else {
                    "输入完整车号或尾部 3 位，确认后创建订单（车辆保持锁定，解锁在骑行卡上点）。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )

            RideCarField(
                value = carInput,
                onValueChange = onCarInput,
                isError = inputError != null,
                canLocate = resolvedCarNum != null,
                onLocateCar = onLocateCar,
                onScanBodyCode = onScanBodyCode,
                lastRecent = lastRecent,
                onPickRecent = onPickRecent,
            )
            inputError?.let { InlineNoticeRow(message = it, tone = NoticeTone.Warning) }

            if (mini) {
                // 生成按钮：**当前这辆车的码已经出来了就不再摆**（2026-09-30 用户口径
                // 「弹窗里怎么还有个生成乘车码的按钮」）——面板标题就是「按车号出码」，
                // 里面再放一枚同名按钮是重复。改了车号它自己回来，不必留常驻位。
                AnimatedVisibility(
                    visible = !upToDate,
                    // 高度与淡入淡出都走 Motion.reveal()（同一份 spec）：默认 spring 与同处的
                    // fadeIn 不同拍，一块里两种缓动最显眼
                    enter = fadeIn(animationSpec = Motion.reveal()) +
                        expandVertically(
                            animationSpec = Motion.reveal(),
                            expandFrom = Alignment.Top,
                        ),
                    exit = fadeOut(animationSpec = Motion.exit()) +
                        shrinkVertically(
                            animationSpec = Motion.state(),
                            shrinkTowards = Alignment.Top,
                        ),
                ) {
                    RideActionButton(
                        text = "生成乘车码",
                        onClick = onGenerate,
                        icon = HugeIcons.QrCode01,
                        enabled = resolvedCarNum != null,
                    )
                }
            } else {
                RideActionButton(
                    // 两段式（2026-10-21）：按车号开的是「开启」——创建订单、车保持已锁，
                    // 解锁在骑行卡上点
                    text = if (resolvedCarNum != null) "开启 · 车 $resolvedCarNum" else "开启",
                    onClick = { requestClose { onUnlock() } },
                    icon = HugeIcons.LockOpen,
                    enabled = resolvedCarNum != null,
                )
                // 生成乘车码这条路**账号方式也要留着**：支付分免押的账号开不了锁，生成一张
                // 去微信扫是它唯一的出路，不能只藏在车辆卡里那枚小按钮上。
                // 同样地，**当前这辆车的码已经出来了就不摆**——面板里已经铺着那张码了。
                AnimatedVisibility(
                    visible = !upToDate,
                    // 对齐挂在 AnimatedVisibility 上（它才是 Column 的直接子节点）；
                    // 挂到里面的按钮上会落到 AnimatedVisibilityScope，位置就散了
                    modifier = Modifier.align(Alignment.End),
                    enter = fadeIn(animationSpec = Motion.reveal()),
                    exit = fadeOut(animationSpec = Motion.exit()),
                ) {
                    RideTextAction(
                        icon = HugeIcons.QrCode01,
                        text = "生成乘车码",
                        onClick = onGenerate,
                        enabled = resolvedCarNum != null,
                    )
                }
            }

            // ── 码区：两档共用同一份 ──
            // 未出码时是**常占位的空框**，两个用码按钮常显置灰（DESIGN §3.9：按钮行不做条件
            // 渲染，整行出现或消失会顶动下方内容）。
            AnimatedContent(
                targetState = ready,
                transitionSpec = {
                    fadeIn(animationSpec = Motion.reveal()) togetherWith
                        fadeOut(animationSpec = Motion.exit())
                },
                label = "qrPanel",
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) { isReady ->
                val bitmap = if (isReady) qrBitmap else null
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "乘车码 · $qrCarNum",
                        modifier = Modifier.size(QR_PANEL_SIZE),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(QR_PANEL_SIZE)
                            .clip(
                                if (LocalAppleStyle.current) {
                                    AppleStyle.CardShape
                                } else {
                                    RoundedCornerShape(14.dp)
                                },
                            )
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = if (LocalAppleStyle.current) {
                                    AppleStyle.CardShape
                                } else {
                                    RoundedCornerShape(14.dp)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppIcon(
                                HugeIcons.QrCode01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(28.dp),
                                size = 28.dp,
                            )
                            Text(
                                text = "还没有生成乘车码",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = ready,
                enter = fadeIn(animationSpec = Motion.reveal()),
                exit = fadeOut(animationSpec = Motion.exit()),
            ) {
                Text(
                    text = "车 $qrCarNum",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 用码按钮常显、等宽并排
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RideActionButton(
                    text = "保存到相册",
                    onClick = onSave,
                    enabled = ready,
                    modifier = Modifier.weight(1f),
                    filled = false,
                )
                RideActionButton(
                    text = "打开微信扫一扫",
                    onClick = { requestClose { onWechatScan() } },
                    enabled = ready,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = if (qrSaved) {
                    "已存入相册；在微信里点「扫一扫 → 相册」选这张图即可开车。"
                } else {
                    "点「打开微信扫一扫」会先存进相册，再从微信「相册」选图。"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
            if (!mini) {
                Text(
                    text = "「开启」创建订单后即按快趣规则计费（车辆保持锁定，解锁在骑行卡上点）。" +
                        "若账号为微信支付分免押，开锁时需跳微信完成授权（微信限制，App 无法代做）；" +
                        "联系快趣客服可关闭该授权。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
            }
        }
    }
}

/**
 * 车号输入行：车身号 +（账号方式）扫车身码 + 定位。
 *
 * 一条输入同时接受「1~3 位尾部」与「6~12 位完整车号」，口径全在 [EbikeQr.resolveCarNum]。
 * 前缀 `100000` 用 outline 灰：默认色读起来像"已经帮填好了"，置灰后一眼可辨是提示。
 */
@Composable
private fun RideCarField(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    canLocate: Boolean,
    onLocateCar: () -> Unit,
    onScanBodyCode: (() -> Unit)?,
    /** 最近生成过的那一个车号；null = 没有，不占位。 */
    lastRecent: String?,
    onPickRecent: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val apple = LocalAppleStyle.current
    val appleColors = LocalAppleColors.current
    val prefixText = EbikeQr.inputPrefix(value)
    val shape = RoundedCornerShape(12.dp)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(
                    1.dp,
                    when {
                        isError -> if (apple) appleColors.destructive else scheme.error
                        apple -> Color.Transparent
                        else -> scheme.outlineVariant
                    },
                    shape,
                )
                .background(if (apple) appleColors.fillSecondary else scheme.surface)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "车身号",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (apple) appleColors.labelSecondary else scheme.primary,
                    fontWeight = FontWeight.Medium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (prefixText.isNotEmpty()) {
                        Text(
                            text = prefixText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.outline,
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        BasicTextField(
                            value = value,
                            onValueChange = onValueChange,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = if (apple) appleColors.labelPrimary else scheme.onSurface,
                            ),
                            cursorBrush = SolidColor(if (apple) appleColors.tint else scheme.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (value.isEmpty()) {
                            Text(
                                text = "669",
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.outline,
                            )
                        }
                    }
                }
            }
            if (onScanBodyCode != null) {
                IconButtonSmall(
                    icon = HugeIcons.QrCodeScan,
                    label = "扫车身码",
                    tint = scheme.primary,
                    onClick = onScanBodyCode,
                )
            }
            if (canLocate) {
                IconButtonSmall(
                    icon = HugeIcons.MapsLocation02,
                    label = "在地图上定位这辆车",
                    tint = scheme.primary,
                    onClick = onLocateCar,
                )
            }
            // 最近生成的那一个车号收在**输入框内部右侧**（2026-09-30 用户口径）：
            // 它就是一个"再出一张"的快捷方式，不该单独占一行、更不该列一排。
            if (lastRecent != null) {
                RideRecentChip(
                    label = "上次 " + EbikeQr.chipLabel(lastRecent),
                    selected = EbikeQr.isCurrentInput(value, lastRecent),
                    onClick = onPickRecent,
                )
            }
        }
        // 说明只在空输入时占位：填了车号就不用再念一遍规则
        if (value.isEmpty()) {
            Text(
                text = EbikeQr.INPUT_HINT,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.outline,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
    }
}

/** 最近车号气泡：回填并直接出码（口径同旧版 chip）。 */
@Composable
private fun RideRecentChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    val scheme = MaterialTheme.colorScheme
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh)
            .clickable { haptics.tap(); onClick() }
            // 竖向内边距 8dp：气泡本身约 32dp 高，够点（旧版 5dp 只有 26dp）
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

// ──────────────────────────── 还车点（面板内容） ────────────────────────────

/**
 * 骑行态的面板内容：附近还车点按距离列最近的几个。
 *
 * 骑行中用户要找的是"停哪儿"，车辆列表在那一刻没有用（地图也改画还车点了）。
 * 每行以**运营方给的点位名**当标题（「教学北大楼左侧」），没有名字的才退回「还车点」——
 * 一排「还车点 · 距你 120 米」看不出是哪儿（2026-09-30 用户口径）。
 */
@Composable
private fun RideSpotsContent(
    spots: List<KvcxParkSpot>,
    refLat: Double,
    refLng: Double,
    refFromUser: Boolean,
    onSpotTap: (KvcxParkSpot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val apple = LocalAppleStyle.current
    val nearest = remember(spots, refLat, refLng) {
        spots
            .map { it to BikeNearby.distanceMeters(refLat, refLng, it.lat, it.lng).roundToInt() }
            .sortedBy { it.second }
            .take(SPOT_LIST_LIMIT)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            // 导航栏那份内边距归页面底部的常驻块，这里再垫一份就是双倍留白
            .padding(bottom = 16.dp),
        // 与车辆列表同一套行距（10dp）：两块内容在同一面板里换，节奏不该跟着换
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "附近还车点",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = if (refFromUser) {
                "按距你排序，点一条把镜头对准它。"
            } else {
                "按距校区中心排序（还没定位），点一条把镜头对准它。"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
        if (nearest.isEmpty()) {
            Text(
                text = "这一带没有还车点数据；可以点地图上的「回到校区」换一片看看。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
        } else {
            // 还车点批次变化也走同一套淡入淡出（身份 = 坐标 + 点位名，距离变了不算换卡）
            AnimatedCardList(
                items = nearest,
                itemKey = { (spot, _) -> Triple(spot.lat, spot.lng, spot.name) },
                spacing = 10.dp,
                label = "spotCards",
                divider = if (apple) {
                    { RideListDivider(startInset = 42.dp) }
                } else {
                    null
                },
            ) { (spot, meters) ->
                AppCardRow(
                    onClick = { onSpotTap(spot) },
                    onClickLabel = "把镜头对准${spot.displayName}",
                ) {
                    AppIcon(
                        HugeIcons.MapPin,
                        contentDescription = null,
                        tint = SPOT_COLOR,
                        modifier = Modifier.size(18.dp),
                        size = 18.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    // 两行：点位名（主）+ 距离（次）。与停车点卡的头行同一套排布
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = spot.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "距${if (refFromUser) "你" else "中心"} " +
                                BikeNearby.formatDistance(meters),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                    AppIcon(
                        HugeIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp),
                        size = 16.dp,
                    )
                }
            }
        }
    }
}

// ──────────────────────────── 小件 ────────────────────────────

/**
 * 面板顶上的拖动把手：捏住上下拖，改面板高度（地图跟着让位）。
 *
 * 用 [detectVerticalDragGestures] 而不是 `draggable`：这里只需要垂直方向，且要 1:1 跟手，
 * 不做吸附动画——拖动过程中任何动画都会让地图跟着抖。松手才落盘。
 */
@Composable
internal fun PanelDragHandle(onResize: (Float) -> Unit, onResizeFinished: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .panelDragGesture(onResize, onResizeFinished),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)),
        )
    }
}

/**
 * 面板的竖直拖动手势（把手与头行共用一份，2026-12-11）。
 *
 * 用 [detectVerticalDragGestures] 而不是 `draggable`：这里只需要垂直方向，且要 1:1 跟手，
 * 不做吸附动画——拖动过程中任何动画都会让地图跟着抖。松手才落盘。
 *
 * 回调走 `rememberUpdatedState` 再进 `pointerInput`：`pointerInput(Unit)` 的块只跑一次，
 * 闭包里捕获的会是首次组合那版的 lambda（它的上下限是首帧窗口高度算出来的）。
 *
 * 挂在头行上时不会抢按钮的点击：竖直位移过了触摸 slop 才被这里接走，没过 slop 的仍是
 * 子级 `clickable` 的点击。
 */
@Composable
private fun Modifier.panelDragGesture(
    onResize: (Float) -> Unit,
    onResizeFinished: () -> Unit,
): Modifier {
    val resize by rememberUpdatedState(onResize)
    val finished by rememberUpdatedState(onResizeFinished)
    return pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragEnd = { finished() },
            onVerticalDrag = { change, dragAmount ->
                change.consume()
                resize(dragAmount)
            },
        )
    }
}

/**
 * 面板高度走**测量相位**（2026-12-11）。
 *
 * 为什么不用 `Modifier.height(provider())`：那个值在组合期读，而 `RideScreen` 的读点会落进
 * 它自己的作用域（`BoxWithConstraints` 是 inline，不形成新作用域）——面板每拖一帧就等于
 * 整页重跑一次函数体：30 个参数的地图槽、全部停车点卡、每张卡的记账回调。120Hz 上一帧
 * 做不完，用户看到的就是「面板追不上手指」。
 *
 * 改在 measure 块里读，状态变了只让**测量**失效：不重组、不重跑卡片。子级照旧拿到一个
 * 定高约束（`minHeight == maxHeight`），内部 `weight(1f)` 的滚动区靠它拿到有限的可用高度。
 */
private fun Modifier.panelHeightOf(provider: () -> Dp): Modifier = layout { measurable, constraints ->
    val target = provider().roundToPx().coerceAtLeast(0)
    val height = if (constraints.hasBoundedHeight) {
        target.coerceAtMost(constraints.maxHeight)
    } else {
        target
    }
    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

/**
 * 快趣出行页的**动作按钮（唯一规格）**：整行、46dp 高、胶囊形，主次只差实心与描边。
 *
 * 旧版是三套并存：找车态用自定义的 46dp 胶囊、骑行与结算用 M3 默认的 40dp、码面板里
 * 那两个用码按钮写死 48dp。同一屏里主动作换个状态就换高度、换字号，看着像没做完。
 * 46dp 是从 52 收下来的（2026-09-30），仍在拇指舒适区内。
 *
 * 按钮本身**常驻不动**，只有图标与文字交叉淡入：换状态时不该看见按钮跳。
 */
@Composable
private fun RideActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    /** true = 实心（主动作）；false = 描边（次动作，或者与主动作并排的另一半）。 */
    filled: Boolean = true,
    /**
     * 高频倒计时后缀（如「8s」）：**不进 AnimatedContent 的 targetState**，每秒变化只更新
     * 这枚 Text，不触发整段文字的 crossfade（ui-common：高频数值不做 crossfade）。
     */
    countdownSuffix: String? = null,
) {
    val shape = RoundedCornerShape(23.dp)
    val size = modifier
        .fillMaxWidth()
        .height(46.dp)
    val label: @Composable () -> Unit = {
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                fadeIn(animationSpec = Motion.reveal()) togetherWith
                    fadeOut(animationSpec = Motion.exit())
            },
            label = "actionLabel",
        ) { current ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) {
                    AppIcon(icon, contentDescription = null, modifier = Modifier.size(19.dp), size = 19.dp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = current,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (countdownSuffix != null) {
                        Text(
                            text = countdownSuffix,
                            // 等宽数字：8s → 7s 时标签不左右抖
                            style = MaterialTheme.typography.titleMedium
                                .copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
        }
    }
    if (filled) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = size,
            shape = shape,
            content = { label() },
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = size,
            shape = shape,
            content = { label() },
        )
    }
}

/**
 * 卡内 / 面板里的**次级文字动作**（带图标，右对齐一枚）。
 *
 * 车辆卡的「生成乘车码」与车号面板里同一枚曾各写一份；现在只有这一处规格。
 * 高度交给 M3 默认的最小高度（40dp），不抢主动作的位置。
 */
@Composable
private fun RideTextAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
    ) {
        AppIcon(icon, contentDescription = null, modifier = Modifier.size(17.dp), size = 17.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 卡内「小标签 + 数值」一对（已骑 / 当前费用 / 还车结算）。 */
@Composable
private fun LabeledValue(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum", // 等宽数字：每秒跳动不抖
            ),
        )
    }
}

@Composable
private fun IconButtonSmall(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    // 40dp：面板头行的摘要两行正好是 40dp 高，控件跟它齐平最省地方（旧版 36dp 谁也贴不上）
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(40.dp)
            .then(
                if (enabled) {
                    Modifier
                } else {
                    // 禁用按钮默认不吃触摸：连点刷新/动作时第二下会穿到地图触发双击缩放。
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(onTap = {}, onDoubleTap = {})
                    }
                },
            ),
    ) {
        AppIcon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp), size = 18.dp)
    }
}

/**
 * 免费时长倒计时块（DESIGN §3.9）：大号倒计时 + 细进度线。
 *
 * 每秒自刷新（[produceState] 计时循环）；到点调 [onExpired] 让**父级**重组一次把卡撤掉
 * ——tick 只跑在这块里，整页不跟着每秒重组。
 *
 * [showEstimateNote] = 小程序方式（`caps.wechatScan`）：计时起点是「点扫一扫 + 5 秒缓冲」
 * 的预估时刻，App 感知不到真实开车，进度线下常驻一句「以小程序为准」（2026-10-05 用户要求）
 * ——账号方式的起点是服务端确认的开锁时刻，不需要这句。
 * 进度线下还常驻一句套餐前提（[EbikeFreeRide.TICKET_NOTE]，2026-10-07 用户要求）：
 * 前 15 分钟免费是骑行套餐卡的权益，两档都要看到。
 */
@Composable
private fun RideCountdown(
    startAt: Long,
    onExpired: () -> Unit,
    showEstimateNote: Boolean = false,
) {
    val now by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = startAt,
    ) {
        while (true) {
            val tick = System.currentTimeMillis()
            value = tick
            if (!EbikeFreeRide.isActive(startAt, tick)) {
                onExpired()
                break
            }
            delay(1_000L)
        }
    }
    val remaining = EbikeFreeRide.remainingSeconds(startAt, now)
    val progress = EbikeFreeRide.progressFraction(startAt, now)
    // 开了「自动还车」就把触发时刻写在倒计时下面（2026-11-19）：用户开了这个开关，
    // 界面上却一句提示都没有，到点系统替他点了还车时会很意外（尤其账单上跟着一条结算）。
    val autoReturnHint = rememberAutoReturnHint(startAt, wechatMode = showEstimateNote)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = EbikeFreeRide.formatRemaining(remaining),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum", // 等宽数字：每秒跳动不抖
                ),
            )
            Text(
                text = "  免费剩余",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        )
        autoReturnHint?.let { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (showEstimateNote) {
            Text(
                text = "倒计时为预估，实际以微信小程序显示为准",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
        }
        Text(
            text = EbikeFreeRide.TICKET_NOTE,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        )
    }
}

/**
 * 「14:27 自动还车（提前 30 秒）」这一行（2026-11-19）。
 *
 * 只在**账号方式 + 开关开着 + 计时在案**时给：小程序方式没有本机订单，「自动还车」这一档
 * 本来就不存在（`caps.wechatScan` 即小程序方式，见 [RideCountdown] 的 `showEstimateNote`）。
 * 触发时刻与调度层同源（[EbikeAutoReturn.triggerAtMillis]），别在 UI 里另算一份。
 * 开关 / 提前量读一次即可：这一行按计时起点定住，不需要每秒刷新，也不参与走秒。
 */
@Composable
private fun rememberAutoReturnHint(startAt: Long, wechatMode: Boolean): String? {
    if (wechatMode || startAt <= 0L) return null
    val context = LocalContext.current
    val prefs = remember { Graph.displayPrefs(context) }
    val clock = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val hint by produceState(initialValue = null as String?, key1 = startAt) {
        val enabled = runCatching { prefs.ebikeAutoReturnEnabled.first() }.getOrDefault(false)
        if (!enabled) {
            value = null
            return@produceState
        }
        val lead = runCatching { prefs.ebikeAutoReturnLeadSeconds.first() }
            .getOrDefault(EbikeAutoReturn.DEFAULT_LEAD_SECONDS)
        val triggerAt = EbikeAutoReturn.triggerAtMillis(startAt, lead)
        val at = Instant.ofEpochMilli(triggerAt).atZone(ZoneId.systemDefault()).format(clock)
        value = "$at 自动还车（提前 $lead 秒）"
    }
    return hint
}

/**
 * 地图右上角的圆形浮层按钮（定位 / 回到校区）。
 * [busy] 时把图标换成进度指示并停止响应点击：定位最长 8 秒，没有这个状态用户看不出来
 * 点没点上，只会接着点。
 *
 * [active] = 当前处于「跟随中」（定位按钮专用，2026-10-19）：底色 / 描边 / 图标走
 * `animateColorAsState` 渐变到主色系，一眼可辨镜头正跟着人走，而不是硬切一个亮色。
 */
@Composable
internal fun MapCircleButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    busy: Boolean = false,
    active: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val background by animateColorAsState(
        targetValue = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
        animationSpec = Motion.state(),
        label = "mapCircleBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) {
            scheme.primary.copy(alpha = 0.45f)
        } else {
            scheme.outlineVariant
        },
        animationSpec = Motion.state(),
        label = "mapCircleBorder",
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) {
            scheme.primary
        } else {
            scheme.onSurface.copy(alpha = 0.75f)
        },
        animationSpec = Motion.state(),
        label = "mapCircleTint",
    )
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = background,
        border = BorderStroke(1.dp, borderColor),
        enabled = !busy,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .padding(10.dp)
                .size(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AppIcon(
                    icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

// ──────────────────────────── 使用方式弹层 ────────────────────────────

/**
 * 使用方式切换弹层（DESIGN §3.9）：**骑行中打不开**（调用方拦住），
 * 因为切换会让在案订单从界面消失，是最容易让人以为"车丢了 / 钱没了"的一刻。
 *
 * 两张选项卡各写清后果：切过去之后能做什么、有什么代价。切换**不改变页面结构**，
 * 只改变主动作——这句话写在副标题里，用户才敢切。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideModeSheet(
    mode: EbikeUseMode,
    onSelect: (EbikeUseMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberAppSheetState(skipPartiallyExpanded = true)
    // 选中即关：**先播完退场动画再落状态**，顺带把切换提示留到关完之后再弹
    val dismiss = rememberSheetDismisser(sheetState, onDismiss)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "使用方式",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "两档互斥，随时可切。切换不改变页面结构，只改变主动作。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
            EbikeUseMode.entries.forEach { entry ->
                RideModeOption(
                    mode = entry,
                    selected = entry == mode,
                    onClick = { dismiss { onSelect(entry) } },
                )
            }
        }
    }
}

@Composable
private fun RideModeOption(mode: EbikeUseMode, selected: Boolean, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    val scheme = MaterialTheme.colorScheme
    val shape = if (LocalAppleStyle.current) AppleStyle.CardShape else RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) scheme.surfaceContainerHigh else scheme.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = shape,
            )
            .clickable { haptics.tap(); onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = mode.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Text(
                    text = "当前",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.primaryContainer)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
        Text(
            text = if (mode.isAccount) {
                "登录后在 App 内「开启」（创建订单，解锁在骑行卡上点）/ 锁车 / 还车，从开启起计费；非官方客户端，订单与善后以快趣为准。"
            } else {
                "只生成乘车码与计时，开车 / 还车都在微信小程序里完成；App 内不做任何写操作。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface.copy(alpha = 0.62f),
        )
    }
}

// ──────────────────────────── 文案与工具 ────────────────────────────

/** 分组行里的距离文案，**带上参照点**。 */
private fun clusterDistanceText(meters: Int, fromUser: Boolean): String =
    (if (fromUser) "距你 " else "距中心 ") + BikeNearby.formatDistance(meters)

/** 停车点那一行小字：几辆 · 距离 · 可用情况。 */
private fun clusterMetaText(cluster: BikeCluster, fromUser: Boolean): String = buildString {
    append(cluster.bikes.size).append(" 辆 · ")
    append(clusterDistanceText(cluster.nearestDistanceMeters, fromUser)).append(" · ")
    append(clusterStatusText(cluster))
}

/** 分组里有多少辆能骑，比逐个看状态省事。 */
private fun clusterStatusText(cluster: BikeCluster): String {
    val usable = cluster.bikes.count { it.available }
    return if (usable == cluster.bikes.size) "全部可用" else "$usable 辆可用"
}

/**
 * 摘要行下方那句状态：刷新中 / 更新于几点 / 还没拿到数据。
 *
 * **一次落地**（2026-10-29）：中心 + 撒点 + 大桩补全合并完才落列表，所以加载期间就是
 * 「刷新中…」，没有「中心已到、还在补全」那种中间态。超过 [STALE_AFTER_MS] 补一句提示。
 */
@Composable
private fun subtitleText(
    queried: Boolean,
    loading: Boolean,
    updatedAtMillis: Long,
): String {
    // 每 15 秒重算一次"现在"，把更新时间从新鲜翻成可能过期（RESUMED 才走，后台停）
    val now by rememberResumedNow(CLOCK_TICK_MS)
    val base = when {
        loading && queried -> "刷新中…"
        updatedAtMillis > 0 -> "更新于 ${clockText(updatedAtMillis)}"
        queried -> "尚未获取到数据"
        else -> "正在获取…"
    }
    val stale = updatedAtMillis > 0 && now - updatedAtMillis > STALE_AFTER_MS
    return if (stale) "$base · 数据可能已过期" else base
}

/** 车辆那行小字：状态 · 电量 · 车型 · 距离。电量低于档位就单独着色。 */
@Composable
private fun bikeInfoText(
    bike: NearbyBike,
    baseColor: Color,
    distanceFromUser: Boolean,
): AnnotatedString {
    val batteryColor = if (bike.batteryLow) {
        MaterialTheme.semanticColors.warning
    } else {
        baseColor
    }
    return buildAnnotatedString {
        append(bike.status.label)
        append(" · ")
        withStyle(SpanStyle(color = batteryColor)) { append(bike.batteryText) }
        if (bike.model.isNotBlank()) {
            append(" · ")
            append(bike.model)
        }
        append(" · ")
        append((if (distanceFromUser) "距你 " else "距中心 ") + BikeNearby.formatDistance(bike.distanceMeters))
    }
}
