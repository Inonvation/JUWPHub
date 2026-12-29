package edu.jxslu.schedule.ui.me

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.repo.ScheduleRepository
import edu.jxslu.schedule.domain.QuietWindow
import edu.jxslu.schedule.domain.QuietWindows
import edu.jxslu.schedule.domain.ReminderDefaults
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppOutlinedTextField as OutlinedTextField
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.AppSwitch
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.ImeAwareModalBottomSheet
import edu.jxslu.schedule.ui.common.OneShotNoticeEffect
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingsNote
import edu.jxslu.schedule.ui.common.SettingsScaffold
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.TimeWheelDialog
import edu.jxslu.schedule.ui.common.WheelValueDialog
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.reminder.ClassReminder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.AlarmClock
import me.rerere.hugeicons.stroke.BellRing
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Delete02
import me.rerere.hugeicons.stroke.Notification03
import me.rerere.hugeicons.stroke.NotificationSnooze02
import me.rerere.hugeicons.stroke.Task01

/**
 * 提醒子页（DESIGN §3.7 上课提醒 + §3.11 作业截止提醒 + 免扰时段）：
 * 2026-12-29 起「上课提醒」与「免扰时段」两页合并为「提醒」。
 *
 * 默认关：通知是打扰型能力。开启那一刻才请求 `POST_NOTIFICATIONS`（API 33+），
 * 拒绝不阻塞开关——功能在系统设置里授权后自动生效。
 * 调度重排放在本页对 (开关, 提前量) 的观察上；课表数据变化与冷启动由
 * JuwApplication 的数据收集器兜住，这里不重复。
 */
@Composable
fun ReminderSettingsScreen(
    onBack: () -> Unit,
    viewModel: ReminderSettingsViewModel = viewModel(
        factory = ReminderSettingsViewModel.Factory(Graph.repository(LocalContext.current)),
    ),
) {
    val context = LocalContext.current
    val repo = remember { Graph.repository(context) }
    val scope = rememberCoroutineScope()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val lead by viewModel.leadMinutes.collectAsStateWithLifecycle()
    val homeworkEnabled by viewModel.homeworkEnabled.collectAsStateWithLifecycle()
    val strongReminderVibration by viewModel.strongReminderVibration.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showLeadPicker by remember { mutableStateOf(false) }

    // 免扰时段（原 QuietHoursScreen，2026-12-29 并入本页）
    // 总开关走 VM 的首帧真值（2026-12-30）：它决定时段列表展开还是收起，用默认值作初值会让
    // 关过免扰的用户进页先看到列表闪一下再收起
    val quietEnabled by viewModel.quietEnabled.collectAsStateWithLifecycle()
    // null = DataStore 首帧未到（先渲染占位，避免「预置时段闪一下又消失」）
    val quietWindows by repo.quietHoursWindows.collectAsStateWithLifecycle(initialValue = null)
    var editingWindow by remember { mutableStateOf<QuietWindow?>(null) }
    var deletingWindow by remember { mutableStateOf<QuietWindow?>(null) }
    fun persistWindows(next: List<QuietWindow>) {
        scope.launch { repo.setQuietHoursWindows(next) }
    }

    OneShotNoticeEffect(
        notice = message,
        onConsumed = viewModel::consumeMessage,
    ) {
        snackbar.showNotice(it)
    }

    // 开关/提前量变化 → 立即重排（scheduleNext 内部已兜错；关闭时撤销已排闹钟）
    LaunchedEffect(enabled, lead) {
        ClassReminder.scheduleNext(context)
    }

    // 作业提醒开关变化 → 立即核对一次（enqueueCheck 先补发窗口内的、再重排闹钟；
    // 关到位后作业侧不再排闹钟）。首次进入也会跑一次——与 15 分钟周期核对等价、很廉价。
    LaunchedEffect(homeworkEnabled) {
        ClassReminder.enqueueCheck(context)
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) viewModel.onPermissionDenied()
    }

    // 两个提醒开关共用：开启那一刻请求 POST_NOTIFICATIONS（API 33+），拒绝不阻塞开关本身
    val requestNotifPermission = {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    SettingsScaffold(
        title = "提醒",
        onBack = onBack,
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) {
        // 通知权限并入「上课提醒」节（2026-10-07 收口）：单行节卡没必要单独立卡，
        // 语义上它是提醒能不能显示的前置条件
        SettingsSection(
            title = "上课提醒",
            subtitle = "按当前课表计算",
        ) {
            SettingSwitchRow(
                title = "开启上课提醒",
                subtitle = "按提前量提醒上课与考试",
                checked = enabled,
                onCheckedChange = { value ->
                    viewModel.setEnabled(value)
                    if (value) requestNotifPermission()
                },
                icon = HugeIcons.BellRing,
            )
            SettingItem(
                title = "提前量",
                subtitle = "提前多少分钟提醒",
                value = ReminderDefaults.leadLabel(lead),
                onClick = { showLeadPicker = true },
                icon = HugeIcons.AlarmClock,
            )
            // 提醒发出时直接震动，可穿透免打扰；原在「提醒与桌面」hub，2026-11-01 并回本页
            SettingSwitchRow(
                title = "通知强提醒",
                subtitle = "提醒时震动，可穿透免打扰",
                checked = strongReminderVibration,
                onCheckedChange = viewModel::setStrongReminderVibration,
                icon = HugeIcons.Notification03,
            )
            SettingsNote("通知与日历权限在「数据与权限 → 权限与存储」逐项申请")
        }

        // 作业截止提醒（DESIGN §3.11）：独立于上课提醒的开关，调度共用同一闹钟
        SettingsSection(
            title = "作业截止提醒",
            subtitle = "只提醒未完成、未过期的作业",
        ) {
            SettingSwitchRow(
                title = "开启作业截止提醒",
                subtitle = "截止前一天与当天 20:00 提醒",
                checked = homeworkEnabled,
                onCheckedChange = { value ->
                    viewModel.setHomeworkEnabled(value)
                    if (value) requestNotifPermission()
                },
                icon = HugeIcons.Task01,
            )
        }

        // 免扰时段（DESIGN §3.7，2026-10-07）：预置夜间休息 / 午休两个时段，可编辑、可停用、
        // 可删除、可再加。时段内的系统通知不立即发出，推迟到时段结束后补发
        // （队列与补发见 ui/reminder/QuietHoursGate）。
        SettingsSection(
            title = "免扰时段",
            subtitle = "应用内所有通知的免扰",
        ) {
            SettingSwitchRow(
                title = "开启免扰",
                checked = quietEnabled,
                onCheckedChange = { value -> scope.launch { repo.setQuietHoursEnabled(value) } },
                icon = HugeIcons.NotificationSnooze02,
            )
            // 总开关关着就收起时段列表与「添加时段」（2026-12-30）：留着的话，单个时段行上的
            // 开关还能点，会被误读成「单独开某个时段也生效」；配置不丢，重新打开即恢复。
            if (quietEnabled) {
                val windows = quietWindows
                if (windows == null) {
                    Text(
                        "正在读取…",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    windows.forEach { window ->
                        WindowRow(
                            window = window,
                            onToggle = { value ->
                                persistWindows(windows.map {
                                    if (it.id == window.id) it.copy(enabled = value) else it
                                })
                            },
                            onClick = { editingWindow = window },
                        )
                    }
                }
                SettingItem(
                    title = "添加时段",
                    icon = HugeIcons.Add01,
                    enabled = windows != null,
                    onClick = {
                        editingWindow = QuietWindow(id = "", label = "", startMinute = 9 * 60, endMinute = 12 * 60)
                    },
                )
                SettingsNote(
                    "上课、作业、单车、电费、问渠等通知都算在内，不只是上课提醒；" +
                        "时段内通知推迟到结束后补发，已过点的不补发，收件箱不受影响",
                )
            } else {
                SettingsNote(
                    "打开后按已保存的时段生效；上课、作业、单车、电费、问渠等通知都算在内，不只是上课提醒",
                )
            }
        }
    }

    if (showLeadPicker) {
        WheelValueDialog(
            title = "提前量",
            values = ReminderDefaults.LEAD_CHOICES.map { ReminderDefaults.leadLabel(it) },
            initialIndex = ReminderDefaults.LEAD_CHOICES.indexOf(lead).coerceAtLeast(0),
            onConfirm = { index ->
                showLeadPicker = false
                viewModel.setLeadMinutes(ReminderDefaults.LEAD_CHOICES[index])
            },
            onDismiss = { showLeadPicker = false },
        )
    }

    editingWindow?.let { current ->
        WindowEditSheet(
            initial = current,
            isNew = current.id.isEmpty(),
            onSave = { saved ->
                editingWindow = null
                val next = if (saved.id.isEmpty()) {
                    quietWindows.orEmpty() + saved.copy(id = QuietWindows.newId())
                } else {
                    quietWindows.orEmpty().map { if (it.id == saved.id) saved else it }
                }
                persistWindows(next)
            },
            onDismiss = { editingWindow = null },
            onDelete = if (current.id.isNotEmpty() && quietWindows.orEmpty().size > 1) {
                {
                    editingWindow = null
                    deletingWindow = current
                }
            } else {
                null
            },
        )
    }

    deletingWindow?.let { target ->
        AppConfirmDialog(
            title = "删除这个时段？",
            message = "「${target.label}」将从列表里移除；预置时段删除后也可重新添加。",
            confirmLabel = "删除",
            danger = true,
            onConfirm = {
                deletingWindow = null
                persistWindows(quietWindows.orEmpty().filterNot { it.id == target.id })
            },
            onDismiss = { deletingWindow = null },
        )
    }
}

class ReminderSettingsViewModel(
    private val repo: ScheduleRepository,
) : ViewModel() {

    /**
     * 首帧真值：**一次**阻塞读五个键（2026-11-06 审计 §3.7；2026-12-30 加免扰总开关）。
     *
     * 为什么必须阻塞读：DataStore 的第一份数据必然晚于 UI 首帧，五个开关若用默认值作
     * `stateIn` 初值，开过提醒的用户进页会先看到「关」再跳成「开」（2026-09-28 用户反馈）；
     * 免扰总开关还决定时段列表展开还是收起，初值错了会整段闪一下。
     *
     * 为什么只读一次：这五个键在**同一个** DataStore 文件里，拆成五条各读一次就是五个
     * 阻塞点、五次串行排队（第一次之后才是缓存命中，但每个 `runBlocking` 的代价照付）。
     * **不要拆回各自 `runBlocking`**（改之前就是这样），也**不要**换成默认值初值
     * （那正是上面那条反馈）。
     */
    private val initial: ReminderPrefs = runBlocking {
        ReminderPrefs(
            enabled = repo.reminderEnabled.first(),
            leadMinutes = repo.reminderLeadMinutes.first(),
            homeworkEnabled = repo.homeworkReminderEnabled.first(),
            strongVibration = repo.strongReminderVibration.first(),
            quietEnabled = repo.quietHoursEnabled.first(),
        )
    }

    val enabled: StateFlow<Boolean> = repo.reminderEnabled
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            initial.enabled,
        )

    val leadMinutes: StateFlow<Int> = repo.reminderLeadMinutes
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            initial.leadMinutes,
        )

    /** 作业截止提醒开关（DESIGN §3.11）。与上课提醒开关互相独立，默认关。 */
    val homeworkEnabled: StateFlow<Boolean> = repo.homeworkReminderEnabled
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            initial.homeworkEnabled,
        )

    /** 通知强提醒（2026-10-06）：提醒发出后额外直接震一次，可穿透免打扰。 */
    val strongReminderVibration: StateFlow<Boolean> = repo.strongReminderVibration
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            initial.strongVibration,
        )

    /** 免扰总开关（DESIGN §3.7）：决定本页免扰分区展开时段列表还是只留开关行。 */
    val quietEnabled: StateFlow<Boolean> = repo.quietHoursEnabled
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            initial.quietEnabled,
        )

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun consumeMessage() {
        _message.value = null
    }

    fun setEnabled(value: Boolean) {
        viewModelScope.launch { repo.setReminderEnabled(value) }
    }

    fun setHomeworkEnabled(value: Boolean) {
        viewModelScope.launch { repo.setHomeworkReminderEnabled(value) }
    }

    fun setStrongReminderVibration(value: Boolean) {
        viewModelScope.launch { repo.setStrongReminderVibration(value) }
    }

    fun setLeadMinutes(minutes: Int) {
        viewModelScope.launch { repo.setReminderLeadMinutes(minutes) }
    }

    fun onPermissionDenied() {
        _message.value = "未授予通知权限，提醒不会显示；可在系统设置里重新开启"
    }

    class Factory(private val repo: ScheduleRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ReminderSettingsViewModel(repo) as T
    }
}

/**
 * 提醒页五个开关的首帧快照：由 [ReminderSettingsViewModel.initial] **一次**阻塞读出来。
 * 只是给五个 `stateIn` 供初值，没有别的用处——别把它当成第二个状态源。
 */
private data class ReminderPrefs(
    val enabled: Boolean,
    val leadMinutes: Int,
    val homeworkEnabled: Boolean,
    val strongVibration: Boolean,
    val quietEnabled: Boolean,
)

/**
 * 一个免扰时段行：图标 + 名称 + 时间范围 + 行内启停开关；点行进编辑弹层（删除也在弹层里）。
 *
 * 2026-12-29 由嵌套 AppCard 改为设置行：卡片里的卡片在苹果风下拿不到行间分割线，
 * 与同区「开启免扰」「添加时段」两行也对不齐；现在三者同一套设置行网格。
 */
@Composable
private fun WindowRow(
    window: QuietWindow,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    SettingItem(
        title = window.label.ifBlank { "未命名时段" },
        subtitle = windowText(window),
        icon = HugeIcons.Clock01,
        onClick = onClick,
        showArrow = false,
        trailing = {
            AppSwitch(
                checked = window.enabled,
                onCheckedChange = onToggle,
            )
        },
    )
}

/** 「22:00 – 次日 07:00」样式的时间范围（跨零点自动带「次日」）。 */
private fun windowText(window: QuietWindow): String {
    val start = QuietWindows.clockText(window.startMinute)
    val end = QuietWindows.clockText(window.endMinute)
    val endText = if (window.endMinute <= window.startMinute) "次日 $end" else end
    return "$start – $endText"
}

/**
 * 添加 / 编辑时段：名称 + 起止两个滚轮时间选择（「时:分」双滚轮，滚着点确定取当下值）。
 *
 * 走 [ImeAwareModalBottomSheet] 的原因：含输入框，`AlertDialog` 内容槽没有滚动，键盘弹起后
 * 字段与保存按钮会被挤出可视区；两段退场时序与 `skipPartiallyExpanded` 已由该容器钉死。
 * 内容里**不要再加 `Modifier.imePadding()`**（M3 已给容器套过一层）。
 * 「保存 / 取消」走 `pendingDismiss`：先播退场再落状态，避免弹层瞬间被抽掉。
 */
@Composable
private fun WindowEditSheet(
    initial: QuietWindow,
    isNew: Boolean,
    onSave: (QuietWindow) -> Unit,
    onDismiss: () -> Unit,
    /** 非空 = 已有且不止一个时段，弹层底部显示「删除」（确认弹窗由调用方兜底）。 */
    onDelete: (() -> Unit)? = null,
) {
    var label by remember { mutableStateOf(initial.label) }
    var startMinute by remember { mutableStateOf(initial.startMinute) }
    var endMinute by remember { mutableStateOf(initial.endMinute) }
    // null = 未在选时间；"start" / "end" = 当前在编辑哪一端
    var picking by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // 内容请求的「带动画关闭」：非 null 时弹层先播退场，跑完再执行它
    var pendingDismiss by remember { mutableStateOf<(() -> Unit)?>(null) }

    ImeAwareModalBottomSheet(onDismiss = onDismiss, pendingDismiss = pendingDismiss) {
        // 弹窗窗口的 focus manager：必须在弹层内容里取（外面取到的是页面窗口那份）
        val focusManager = LocalFocusManager.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 小屏 + 大字号下三个字段 + 按钮会超过弹层可用高度，必须能滚
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (isNew) "添加时段" else "编辑时段",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("名称（如 夜间休息）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TimeRow(
                label = "开始",
                text = QuietWindows.clockText(startMinute),
                onClick = {
                    // 先收键盘再开滚轮：键盘会把居中的 dialog 顶起来
                    focusManager.clearFocus()
                    picking = "start"
                },
            )
            TimeRow(
                label = "结束",
                text = QuietWindows.clockText(endMinute),
                onClick = {
                    focusManager.clearFocus()
                    picking = "end"
                },
            )
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onDelete != null) {
                    TextButton(onClick = { pendingDismiss = { onDelete() } }) {
                        AppIcon(
                            HugeIcons.Delete02,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            size = 16.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("删除")
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { pendingDismiss = {} }) { Text("取消") }
                TextButton(
                    onClick = {
                        if (!QuietWindows.validate(startMinute, endMinute)) {
                            // 校验不过就**不关**弹层：错误行贴在两个时间行下方，用户改完再点保存
                            error = "开始与结束不能相同"
                            return@TextButton
                        }
                        pendingDismiss = {
                            onSave(
                                initial.copy(
                                    id = if (isNew) "" else initial.id,
                                    label = label.trim().ifBlank { "自定义时段" },
                                    startMinute = startMinute,
                                    endMinute = endMinute,
                                ),
                            )
                        }
                    },
                ) { Text("保存") }
            }
        }
    }

    picking?.let { which ->
        TimeWheelDialog(
            title = if (which == "start") "开始时间" else "结束时间",
            initial = QuietWindows.clockText(if (which == "start") startMinute else endMinute),
            onConfirm = { value ->
                val minute = QuietWindows.minutesFromClockText(value)
                if (which == "start") startMinute = minute else endMinute = minute
                error = null
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun TimeRow(label: String, text: String, onClick: () -> Unit) {
    SettingItem(
        title = label,
        subtitle = "点按选择时间",
        onClick = onClick,
        showArrow = false,
        value = text,
    )
}
