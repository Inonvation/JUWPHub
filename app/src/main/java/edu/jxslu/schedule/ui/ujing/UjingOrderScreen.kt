package edu.jxslu.schedule.ui.ujing
import edu.jxslu.schedule.ui.common.AppTopBar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import edu.jxslu.schedule.ui.common.AppButton as Button
import androidx.compose.material3.ExperimentalMaterial3Api
import edu.jxslu.schedule.ui.common.AppFilterChip as FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.ujing.UjingDraftStore
import edu.jxslu.schedule.data.ujing.UjingProgramData
import edu.jxslu.schedule.data.ujing.UjingScanResult
import edu.jxslu.schedule.data.ujing.UjingWashModel
import edu.jxslu.schedule.domain.UjingState
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.SettingsNote
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress

/**
 * U净 下单页（DESIGN §3.23，2026-10-02 起）：扫码成功后的独立窗口。
 *
 * 设备信息 → **档位单选**（AppCard 高亮态即选中态；烘干机为「烘干时长」，不出水温 / 投放）→
 * 水温 / 投放加购 chips → 贴底动作条（所选摘要 + 「下单」）→ 确认弹层（写操作二次确认）→
 * 交回选择并关窗：
 * 真正的下单与支付宝拉起仍由下层主页的 [UjingViewModel] 执行（写操作单点发起，
 * 窗口切换不换执行者），交接通道是 [UjingDraftStore]。
 *
 * 草稿是进程内状态（[UjingDraftStore] 故意不落盘）：进程被回收后重进本页拿不到草稿，
 * 给一句话引导返回，不渲染半屏空壳。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UjingOrderScreen(onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val draftStore = remember { Graph.ujingDraft(context) }
    val draft by draftStore.draft.collectAsStateWithLifecycle()
    // 苹果风：内容铺到顶栏下面，顶栏用 Glasmio 渐进模糊采样页面内容（见 AppleEdgePage）。
    val apple = LocalAppleStyle.current
    val orderScroll = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(orderScroll)
    AppleEdgePage(
        title = "确认下单",
        onBack = onBack,
        progress = { glassEdge.value },
    ) { padding ->
        val current = draft
        if (current == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "没有待下单的设备，请回上一页重新扫码。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onBack) { Text("返回") }
            }
            return@AppleEdgePage
        }
        OrderReadyContent(
            draft = current,
            draftStore = draftStore,
            onBack = onBack,
            // 苹果风：顶栏高度让给滚动内容（内容要从顶栏下滚过），底部净空仍留给贴底动作条。
            modifier = if (apple) {
                Modifier.padding(bottom = padding.calculateBottomPadding())
            } else {
                Modifier.padding(padding)
            },
            scrollState = orderScroll,
            topInset = if (apple) padding.calculateTopPadding() else 0.dp,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderReadyContent(
    draft: UjingDraftStore.Draft,
    draftStore: UjingDraftStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    topInset: Dp = 0.dp,
) {
    val scan = draft.scan
    val program = draft.program
    // 烘干机判定：type==2 为准，兜底 deviceTypeId / 机型名（UjingState.isDryer 单一来源）
    val dryer = UjingState.isDryer(program.type, program.deviceTypeId, program.deviceTypeName)
    // 可选档位：服务端动态下发（价格单位分、时长单位分钟），hide 的不展示
    val models = remember(program) { program.deviceWashModel.filterNot { it.hide } }
    val orderable = UjingState.scanBadge(scan.createOrderEnabled, scan.status, scan.reason) ==
        UjingState.ScanBadge.Free && scan.createOrderEnabled

    // ── 选择状态（窗口级，进程回收即丢——与草稿同一生命周期口径） ──
    // 默认档：服务端 isDefault 优先，其次第一条（官方 program.js 同口径）
    var selectedModelId by rememberSaveable {
        mutableIntStateOf(
            (models.firstOrNull { it.isDefault } ?: models.firstOrNull())?.workModelId ?: 0,
        )
    }
    // 水温默认常温（机型开放水温且非烘干机才给选项）；-1 = 本机无水温选项
    var temperatureId by rememberSaveable {
        mutableIntStateOf(
            if (program.isWashTemperatureEnable && !dryer) TEMPERATURE_DEFAULT_ID else -1,
        )
    }
    // 投放加购默认按机型强制投放声明（UjingState.addonDefaults 单一来源），可改；烘干机恒不勾
    val addonDefaults = remember(program) {
        UjingState.addonDefaults(dryer, program.isForceDetergent, program.isForceDisinfectant)
    }
    var addDetergent by rememberSaveable { mutableStateOf(addonDefaults.first) }
    var addDisinfectant by rememberSaveable { mutableStateOf(addonDefaults.second) }
    var confirmOpen by rememberSaveable { mutableStateOf(false) }

    val selected = models.firstOrNull { it.workModelId == selectedModelId }
    // 差价计价烘干机：时长选项全由服务端下发，不写死 10/20/30/40；一档一价机型为空
    val dryTimeOptions = remember(selected?.workModelId, selected?.additionDryTime) {
        UjingState.dryTimeOptions(selected?.additionDryTime?.options.orEmpty())
    }
    val needsDryTime = UjingState.needsDryTimeSelection(
        dryer,
        selected?.additionDryTime?.options.orEmpty(),
    )
    // 0 = 未选：官方也要求显式选时长，不默认 10 分钟
    var dryTimeMinutes by rememberSaveable { mutableIntStateOf(0) }
    // 换档位后原时长不在新选项里就清空，避免把上一档的时长带到下一档
    LaunchedEffect(selectedModelId, dryTimeOptions) {
        if (dryTimeMinutes !in dryTimeOptions) dryTimeMinutes = 0
    }

    // 单层结构：滚动内容占满剩余高度，动作条贴底（navigationBarsPadding 自理）
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(top = topInset)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DeviceCard(scan, program, dryer)
            SettingsSection(
                title = when {
                    dryer && needsDryTime -> "烘干模式"
                    dryer -> "烘干时长"
                    else -> "洗衣档位"
                },
                subtitle = when {
                    !orderable -> "设备使用中 · 仅可查看模式与价格"
                    dryer && needsDryTime -> "先选温度档位，再选烘干时长"
                    dryer -> "选择烘干时长，选好再下单"
                    else -> "点一下选中，选好再下单"
                },
            ) {
                if (models.isEmpty()) {
                    Text(
                        "该设备暂未返回可用模式",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        models.forEach { model ->
                            ModelCard(
                                model = model,
                                selected = model.workModelId == selectedModelId,
                                onSelect = { selectedModelId = model.workModelId },
                                enabled = orderable,
                                dryer = dryer,
                                hasAdditionDryTime = UjingState.needsDryTimeSelection(
                                    dryer,
                                    model.additionDryTime?.options.orEmpty(),
                                ),
                            )
                        }
                    }
                }
            }
            if (needsDryTime && selected != null) {
                val dryTimeTitle = selected.additionDryTime?.title
                    ?.takeIf { it.isNotBlank() } ?: "烘干时长"
                val per10 = UjingState.dryerPricePer10Fen(selected.basePrice, selected.time)
                SettingsSection(
                    title = dryTimeTitle,
                    subtitle = "每 10 分钟 ¥${UjingState.fen2yuan(per10)}",
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        dryTimeOptions.forEach { minutes ->
                            FilterChip(
                                selected = dryTimeMinutes == minutes,
                                onClick = { dryTimeMinutes = minutes },
                                enabled = orderable,
                                label = { Text("$minutes 分钟") },
                            )
                        }
                    }
                    if (orderable && dryTimeMinutes <= 0) {
                        Text(
                            "请选择烘干时长",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            PreferenceSection(
                program = program,
                dryer = dryer,
                temperatureId = temperatureId,
                onTemperature = { temperatureId = it },
                addDetergent = addDetergent,
                onDetergent = { addDetergent = !addDetergent },
                addDisinfectant = addDisinfectant,
                onDisinfectant = { addDisinfectant = !addDisinfectant },
            )
            Text(
                "下单后机器将为你保留 2 分钟，请在 2 分钟内完成支付；超时订单将自动取消。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
        OrderActionBar(
            selected = selected,
            dryer = dryer,
            dryTimeMinutes = dryTimeMinutes.takeIf { it > 0 },
            needsDryTime = needsDryTime,
            temperatureId = temperatureId,
            addDetergent = addDetergent,
            addDisinfectant = addDisinfectant,
            orderable = orderable,
            onOrder = { confirmOpen = true },
        )
    }

    if (confirmOpen && selected != null) {
        OrderConfirmDialog(
            program = program,
            model = selected,
            dryTimeMinutes = dryTimeMinutes.takeIf { it > 0 },
            temperatureId = temperatureId.takeIf { it > 0 },
            addDetergent = addDetergent,
            addDisinfectant = addDisinfectant,
            onConfirm = {
                confirmOpen = false
                draftStore.submit(
                    UjingDraftStore.OrderSelection(
                        model = selected,
                        dryTimeMinutes = dryTimeMinutes.takeIf { it > 0 },
                        temperatureId = temperatureId.takeIf { it > 0 },
                        addDetergent = addDetergent,
                        addDisinfectant = addDisinfectant,
                    ),
                )
                // 窗口滑出回主页；主页取走选择后立刻执行下单 + 拉起支付宝
                onBack()
            },
            onDismiss = { confirmOpen = false },
        )
    }
}

/** 水温默认档：常温（协议枚举 1，与 [UjingState.temperatureOptions] 同源）。 */
private const val TEMPERATURE_DEFAULT_ID = 1

/**
 * 设备信息卡：机型 + 状态徽标 + 机号 + 通信模块（点验时看「通信模块」行）。
 *
 * **平铺，不再套卡**（2026-11-16）：[SettingsSection] 本身就是一张 tonal 底的卡，里面再套
 * 一张描边 [AppCard] 是「卡里套卡」——同一块信息出现两层边界，读起来像两张卡叠着
 * （口径见 `.agents/rules/ui-common.md`「卡片里放列表用平铺行」）。
 */
@Composable
private fun DeviceCard(scan: UjingScanResult, program: UjingProgramData, dryer: Boolean) {
    SettingsSection(title = "设备", subtitle = program.storeName.ifBlank { null }) {
        Row(
            modifier = Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                program.deviceTypeName.ifBlank { if (dryer) "烘干机" else "洗衣机" },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ScanBadgePill(UjingState.scanBadge(scan.createOrderEnabled, scan.status, scan.reason))
        }
        program.deviceNo?.takeIf { it.isNotBlank() }?.let { deviceNo ->
            Text(
                "机号 $deviceNo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        // 通信模块是给点验看的（判蓝牙机型要不要做 BLE），对下单没有意义——降为分区注记
        SettingsNote("通信模块：${UjingState.moduleTypeLabel(scan.moduleType)}")
    }
}

/**
 * 档位展示名：烘干机按服务端形态区分——差价计价只显示温度模式名（高温烘 / 中温烘…），
 * 时长在下方另选；一档一价把时长并进标题。洗衣机沿用服务端模式名。
 */
private fun modelLabel(
    model: UjingWashModel,
    dryer: Boolean,
    hasAdditionDryTime: Boolean,
): String =
    if (dryer) {
        UjingState.dryerModelTitle(
            modelName = model.workModelName,
            modelTimeMinutes = model.time,
            isDryer = true,
            hasAdditionDryTime = hasAdditionDryTime,
        )
    } else {
        model.workModelName.ifBlank { "模式 ${model.workModelId}" }
    }

/**
 * 一档洗衣模式 / 烘干时长：`AppCard` 高亮态 = 选中态（描边、底色、触感都由 AppCard 统一给，
 * 且三处颜色走 180ms 过渡）。
 *
 * 行内结构（2026-10-16 重排）：**单选点 → 模式名 / 时长 → 价格**。价格从副行里提出来、
 * 右对齐成独立一列——选档时用户要横向比价，藏在副行小字里比不出来。
 */
@Composable
private fun ModelCard(
    model: UjingWashModel,
    selected: Boolean,
    onSelect: () -> Unit,
    /** 设备不可下单（使用中 / 故障）时整档置灰不可点——别让人选了却下不了单。 */
    enabled: Boolean = true,
    /** 烘干机：标题按服务端形态显示（温度模式名 / 模式名-时长）。 */
    dryer: Boolean = false,
    /** 差价计价烘干机：标题只留温度模式名，价格列补「/基础时长」。 */
    hasAdditionDryTime: Boolean = false,
) {
    AppCard(
        onClick = onSelect,
        onClickLabel = "选择${model.workModelName.ifBlank { "该模式" }}",
        enabled = enabled,
        highlighted = selected,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RadioDot(selected = selected, enabled = enabled)
            Column(Modifier.weight(1f)) {
                Text(
                    modelLabel(model, dryer, hasAdditionDryTime),
                    style = MaterialTheme.typography.bodyLarge,
                    color = when {
                        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                // 烘干机的时长已在标题里，副行不再重复
                if (model.time > 0 && !dryer) {
                    Text(
                        "${model.time} 分钟",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "¥${UjingState.fen2yuan(model.basePrice)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = when {
                        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                if (dryer && hasAdditionDryTime && model.time > 0) {
                    Text(
                        "/${model.time}分钟",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

/** 档位卡左端的单选点：选中 = 主色实心，未选中 = 一圈描边；两态之间走过渡。 */
@Composable
private fun RadioDot(selected: Boolean, enabled: Boolean) {
    val accent = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
    }
    val ring by animateColorAsState(
        targetValue = if (selected) accent else MaterialTheme.colorScheme.outline,
        animationSpec = Motion.state(),
        label = "radioRing",
    )
    val fill by animateColorAsState(
        targetValue = if (selected) accent else Color.Transparent,
        animationSpec = Motion.state(),
        label = "radioFill",
    )
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .border(width = 1.5.dp, color = ring, shape = CircleShape)
            .semantics { contentDescription = if (selected) "已选中" else "未选中" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(fill),
        )
    }
}

/** 水温 / 投放加购（仅按机型能力出现；烘干机整块不出——投放与水温都是洗衣概念）。 */
@Composable
private fun PreferenceSection(
    program: UjingProgramData,
    dryer: Boolean,
    temperatureId: Int,
    onTemperature: (Int) -> Unit,
    addDetergent: Boolean,
    onDetergent: () -> Unit,
    addDisinfectant: Boolean,
    onDisinfectant: () -> Unit,
) {
    val showTemperature = program.isWashTemperatureEnable && !dryer
    val showAddons = !dryer
    if (!showTemperature && !showAddons) return
    SettingsSection(title = "选项", subtitle = null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showTemperature) {
                ChipRow("水温") {
                    UjingState.temperatureOptions.forEach { (id, label) ->
                        FilterChip(
                            selected = temperatureId == id,
                            onClick = { onTemperature(id) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            if (showAddons) {
                ChipRow("投放") {
                    FilterChip(
                        selected = addDetergent,
                        onClick = onDetergent,
                        label = { Text("洗衣液") },
                    )
                    FilterChip(
                        selected = addDisinfectant,
                        onClick = onDisinfectant,
                        label = { Text("消毒液") },
                    )
                }
                Text(
                    "投放按标准档加购，费用以支付宝实付金额为准。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                )
            }
        }
    }
}

@Composable
private fun ChipRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        )
        content()
    }
}

/**
 * 贴底动作条：所选档位摘要 + 「下单」主按钮（不可下单 / 未选档时置灰并说明原因）。
 *
 * 顶部一条分割线把动作条与滚动内容分开（此前两段同底、滚动时看不出边界）；
 * 摘要换档时 crossfade——档位切换不是高频事件，不会一直闪。
 */
@Composable
private fun OrderActionBar(
    selected: UjingWashModel?,
    dryer: Boolean,
    dryTimeMinutes: Int?,
    needsDryTime: Boolean,
    temperatureId: Int,
    addDetergent: Boolean,
    addDisinfectant: Boolean,
    orderable: Boolean,
    onOrder: () -> Unit,
) {
    val estimatedPriceFen = if (selected != null && dryer && dryTimeMinutes != null) {
        UjingState.dryerPriceFen(selected.basePrice, selected.time, dryTimeMinutes)
    } else {
        selected?.basePrice ?: 0
    }
    val summary = OrderSummary(
        title = when {
            selected == null -> if (dryer) "未选择烘干模式" else "未选择洗衣档位"
            dryer -> buildString {
                append(
                    UjingState.dryerModelTitle(
                        modelName = selected.workModelName,
                        modelTimeMinutes = selected.time,
                        isDryer = true,
                        hasAdditionDryTime = needsDryTime,
                    ),
                )
                if (needsDryTime) {
                    append(" · ")
                    append(dryTimeMinutes?.let { "$it 分钟" } ?: "未选时长")
                }
            }
            else -> modelLabel(selected, dryer = false, hasAdditionDryTime = false)
        },
        detail = selected?.let {
            if (needsDryTime && dryTimeMinutes == null) {
                "请选择烘干时长"
            } else {
                buildString {
                    append("¥").append(UjingState.fen2yuan(estimatedPriceFen))
                    if (dryer && needsDryTime) {
                        append(" · 预估，以实付为准")
                    }
                    // 烘干机的时长已在标题里，副行不再重复
                    if (it.time > 0 && !dryer) {
                        append(" · ").append(it.time).append(" 分钟")
                    }
                    if (temperatureId > 0) {
                        append(" · ").append(UjingState.temperatureLabel(temperatureId))
                    }
                    if (addDetergent) append(" · 洗衣液")
                    if (addDisinfectant) append(" · 消毒液")
                }
            }
        },
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = summary,
                        transitionSpec = {
                            fadeIn(Motion.state()) togetherWith fadeOut(Motion.state())
                        },
                        label = "ujingOrderSummary",
                    ) { current ->
                        // 摘要限一行 + 省略（2026-11-16）：原来档位 / 时长 / 价格 / 水温 / 投放
                        // 五段全塞进来，窄屏折成两行会把动作条顶高、按钮跟着往下走。
                        // 完整明细本来就在上面的档位卡和确认弹层里，这里只留一眼能比的关键项。
                        Column {
                            Text(
                                current.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            current.detail?.let { detail ->
                                Text(
                                    detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = onOrder,
                    enabled = orderable && selected != null &&
                        (!needsDryTime || dryTimeMinutes != null),
                ) {
                    Text("下单")
                }
            }
            if (!orderable) {
                Text(
                    "该设备正在使用或暂不可下单，暂时下不了单。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                )
            } else if (selected != null && needsDryTime && dryTimeMinutes == null) {
                Text(
                    "请选择烘干时长后再下单。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                )
            }
        }
    }
}

/** 动作条摘要（[AnimatedContent] 的比对键：值变了才播 crossfade）。 */
private data class OrderSummary(val title: String, val detail: String?)

/** 扫码状态徽标（Free / InUse / Fault / Offline）。 */
@Composable
internal fun ScanBadgePill(badge: UjingState.ScanBadge) {
    val color = when (badge) {
        UjingState.ScanBadge.Free -> MaterialTheme.colorScheme.primary
        UjingState.ScanBadge.InUse -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        UjingState.ScanBadge.Fault, UjingState.ScanBadge.Offline -> MaterialTheme.colorScheme.error
    }
    Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(50)) {
        Text(
            badge.label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

/**
 * 下单确认弹层（写操作二次确认；对齐快趣开锁 / 电费充值的确认口径）。
 *
 * 骨架走 [AppConfirmDialog]（2026-11-06 合并）：窗口淡入、`heightIn(max)` + 纵向滚动、
 * 按钮配色三件事在公共件里各只有一处。本页只负责**正文**——设备 / 档位与预估 / 水温 /
 * 加购 / 2 分钟保留期，是一列 `spacedBy(6.dp)` 的文字，所以用 content 版；
 * 外层已经套好滚动，这里**不能**再套一层 `verticalScroll`（嵌套滚动会让长内容只滚一小段就停）。
 *
 * 确认键不染红（`danger = false`）：红色在这里读作「危险 / 删除」，而这一步是正常付款，
 * 与快趣开锁、电费充值同口径。
 */
@Composable
private fun OrderConfirmDialog(
    program: UjingProgramData,
    model: UjingWashModel,
    dryTimeMinutes: Int?,
    temperatureId: Int?,
    addDetergent: Boolean,
    addDisinfectant: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dryer = UjingState.isDryer(program.type, program.deviceTypeId, program.deviceTypeName)
    val hasAdditionDryTime = UjingState.needsDryTimeSelection(
        dryer,
        model.additionDryTime?.options.orEmpty(),
    )
    val effectiveDryMinutes = dryTimeMinutes ?: model.time
    val estimatedPriceFen = if (dryer && dryTimeMinutes != null) {
        UjingState.dryerPriceFen(model.basePrice, model.time, dryTimeMinutes)
    } else {
        model.basePrice
    }
    AppConfirmDialog(
        title = "确认下单",
        confirmLabel = "去支付",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        danger = false,
        dismissLabel = "再想想",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                buildString {
                    append(
                        program.deviceTypeName.ifBlank {
                            if (dryer) "烘干机" else "洗衣机"
                        },
                    )
                    program.deviceNo?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                buildString {
                    if (dryer) {
                        append(
                            UjingState.dryerModelTitle(
                                modelName = model.workModelName,
                                modelTimeMinutes = model.time,
                                isDryer = true,
                                hasAdditionDryTime = hasAdditionDryTime,
                            ),
                        )
                        // 差价计价：标题只有温度模式名，时长单独交代
                        if (hasAdditionDryTime && effectiveDryMinutes > 0) {
                            append(" · ").append(effectiveDryMinutes).append(" 分钟")
                        }
                    } else {
                        append(model.workModelName.ifBlank { "洗衣模式" })
                        if (model.time > 0) {
                            append(" · ").append(model.time).append(" 分钟")
                        }
                    }
                    append(" · ¥").append(UjingState.fen2yuan(estimatedPriceFen))
                    // 差价计价的金额按单价预估，最终以服务端/支付宝实付为准
                    if (dryer && dryTimeMinutes != null) {
                        append("（预估，以实付为准）")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            temperatureId?.let { id ->
                Text(
                    "水温：${UjingState.temperatureLabel(id)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (addDetergent || addDisinfectant) {
                val addons = listOfNotNull(
                    "洗衣液".takeIf { addDetergent },
                    "消毒液".takeIf { addDisinfectant },
                ).joinToString("、")
                Text(
                    "投放：$addons（加购费用以支付宝实付金额为准）",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "下单后机器将为你保留 2 分钟，请在 2 分钟内完成支付；超时订单将自动取消。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}
