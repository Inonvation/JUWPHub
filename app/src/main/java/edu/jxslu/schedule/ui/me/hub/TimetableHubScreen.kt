package edu.jxslu.schedule.ui.me.hub

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.DefaultData
import edu.jxslu.schedule.domain.Timetable
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.AppDatePicker as DatePicker
import edu.jxslu.schedule.ui.common.AppDatePickerDialog as DatePickerDialog
import edu.jxslu.schedule.ui.common.AppDropdownMenu as DropdownMenu
import edu.jxslu.schedule.ui.common.AppFilterChip as FilterChip
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.OneShotNoticeEffect
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingsScaffold
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.SettingsTag
import edu.jxslu.schedule.ui.common.WheelValueDialog
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.me.MeUiState
import edu.jxslu.schedule.ui.me.MeViewModel
import edu.jxslu.schedule.ui.me.OneShot
import edu.jxslu.schedule.ui.me.TimeSlotEditorCard
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.timetable.NameDialog
import edu.jxslu.schedule.ui.timetable.TimetableViewModel
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.BookMarked
import me.rerere.hugeicons.stroke.CalendarSync
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Delete02
import me.rerere.hugeicons.stroke.Edit02
import me.rerere.hugeicons.stroke.MoreVertical
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 设置 → 课表（DESIGN §3.3；2026-12-29 与「课表管理」合并为一页）。
 *
 * 一页回答三件事：哪张课表在用（hero + 我的课表）、每张课表怎么算周次（学期：开学日期 /
 * 总周数，chips 切换编辑目标）、当前课表怎么排作息（作息表）。
 *
 * 课表列表沿用设置行（`SettingItem`）：整行点击切到该课表，当前课表标「当前」，
 * 重命名 / 复制 / 默认 / 删除收进行尾「⋮」菜单。此前独立的课表管理页（卡片列表 +
 * 单独外壳）已删，`TIMETABLE_MANAGE` 路由仍指到本页，通知与小组件跳转不受影响。
 */
@Composable
fun TimetableHubScreen(
    onBack: () -> Unit,
    viewModel: MeViewModel = viewModel(
        factory = MeViewModel.Factory(Graph.repository(LocalContext.current)),
    ),
) {
    val context = LocalContext.current
    val manageViewModel: TimetableViewModel = viewModel(
        factory = TimetableViewModel.Factory(
            Graph.repository(context),
            context.applicationContext as Application,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val oneShot by viewModel.oneShot.collectAsStateWithLifecycle()
    val manage by manageViewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()

    var datePickerOpen by remember { mutableStateOf(false) }
    var weeksPickerOpen by remember { mutableStateOf(false) }
    var createOpen by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Timetable?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<Timetable?>(null) }

    OneShotNoticeEffect(
        notice = oneShot as? OneShot.Message,
        onConsumed = viewModel::consumeOneShot,
    ) { s ->
        snackbar.showNotice(s.text)
    }
    OneShotNoticeEffect(
        notice = manage.message,
        onConsumed = manageViewModel::consumeMessage,
    ) { s ->
        snackbar.showNotice(s)
    }

    // 编辑目标 = 学期区 chips 选中的课表（configTargetId）；无配置时展示默认值兜底
    val semester = state.configSemester
    val startDateText = semester?.startDate ?: DefaultData.defaultSemester.startDate
    val totalWeeks = semester?.totalWeeks ?: DefaultData.defaultSemester.totalWeeks

    SettingsScaffold(
        title = "课表",
        onBack = onBack,
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) {
        TimetableHero(state = state)

        SettingsSection(title = "我的课表") {
            manage.timetables.forEach { timetable ->
                TimetableRow(
                    timetable = timetable,
                    isCurrent = timetable.id == manage.currentId,
                    isDefault = timetable.id == manage.defaultSourceId,
                    courseCount = manage.counts[timetable.id] ?: 0,
                    canDelete = manage.timetables.size > 1,
                    onSwitch = { manageViewModel.select(timetable.id) },
                    onRename = {
                        renameText = timetable.name
                        renameTarget = timetable
                    },
                    onDuplicate = { manageViewModel.duplicate(timetable.id) },
                    onToggleDefault = {
                        manageViewModel.setDefaultSource(
                            if (timetable.id == manage.defaultSourceId) null else timetable.id,
                        )
                    },
                    onDelete = { deleteTarget = timetable },
                )
            }
            SettingItem(
                title = "新建课表",
                icon = HugeIcons.Add01,
                onClick = {
                    newName = ""
                    createOpen = true
                },
            )
            val progress = manage.archive
            SettingItem(
                title = "从教务导入全部学期",
                subtitle = when {
                    progress == null -> "按学期各建一张课表"
                    progress.total == 0 -> "正在读取学期清单…"
                    else -> "正在导入 ${progress.done}/${progress.total}：${progress.term}"
                },
                icon = HugeIcons.CalendarSync,
                showArrow = false,
                onClick = if (progress == null) manageViewModel::archiveAllTerms else null,
                trailing = {
                    TextButton(
                        enabled = progress == null,
                        onClick = {
                            haptics.tap()
                            manageViewModel.archiveAllTerms()
                        },
                    ) { Text(if (progress == null) "开始导入" else "导入中…") }
                },
            )
        }

        SettingsSection(title = "学期") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.timetables.forEach { timetable ->
                    FilterChip(
                        selected = timetable.id == state.configTargetId,
                        onClick = { viewModel.selectConfigTarget(timetable.id) },
                        label = {
                            Text(
                                if (timetable.id == state.currentTimetableId) {
                                    "${timetable.name} · 当前"
                                } else {
                                    timetable.name
                                },
                            )
                        },
                    )
                }
            }
            Text(
                when {
                    state.configSemester == null -> "该课表还没配过学期，选一次开学日期即自动创建"
                    // configWeek = 0：今天不在这张课表的学期内（未开学 / 已结束），不能印「第 0 周」
                    state.configWeek <= 0 -> "该课表不在学期内 · 共 ${state.configCourseCount} 门课"
                    else -> "该课表第 ${state.configWeek} 周 · 共 ${state.configCourseCount} 门课"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
            )
            SettingItem(
                title = "开学日期",
                subtitle = "第 1 周周一所在周为开学周",
                value = startDateText,
                onClick = { datePickerOpen = true },
            )
            SettingItem(
                title = "总周数",
                subtitle = "周次选择器与「第 N 周」的范围",
                value = "$totalWeeks 周",
                onClick = { weeksPickerOpen = true },
            )
        }

        // 作息表固定编辑当前课表：标题里点名（2026-10-07 收口）
        TimeSlotEditorCard(
            headerNote = "固定编辑当前课表「${state.timetableName.ifBlank { "—" }}」",
            slots = state.timeSlots,
            onSave = viewModel::saveTimeSlots,
            onReset = viewModel::resetTimeSlots,
        )
    }

    if (datePickerOpen) {
        // rememberDatePickerState 放在 if 块内：每次打开重建，初始选中跟随当前值，
        // 避免上一次取消的选择残留
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = runCatching {
                LocalDate.parse(startDateText).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrNull(),
        )
        DatePickerDialog(
            onDismissRequest = { datePickerOpen = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerOpen = false
                        val picked = dateState.selectedDateMillis?.let { millis ->
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        if (picked != null) {
                            // 选完即存：日期由控件保证合法，不再需要「保存」按钮收口
                            viewModel.saveSemester(
                                picked.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                totalWeeks,
                            )
                        }
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { datePickerOpen = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (weeksPickerOpen) {
        WheelValueDialog(
            title = "总周数",
            values = (1..30).map { "$it 周" },
            initialIndex = totalWeeks - 1,
            onConfirm = { index ->
                weeksPickerOpen = false
                viewModel.saveSemester(startDateText, index + 1)
            },
            onDismiss = { weeksPickerOpen = false },
        )
    }

    if (createOpen) {
        NameDialog(
            title = "新建课表",
            label = "课表名称",
            initial = newName,
            onValueChange = { newName = it },
            // 重名校验：建出两张「我的课表」后，切换与管理页都难分彼此
            error = manage.timetables
                .firstOrNull { it.name == newName.trim() }?.let { "已有同名课表「${it.name}」，换个名字" },
            onConfirm = {
                manageViewModel.create(newName)
                createOpen = false
            },
            onDismiss = { createOpen = false },
        )
    }

    renameTarget?.let { t ->
        NameDialog(
            title = "重命名课表",
            label = "课表名称",
            initial = renameText,
            onValueChange = { renameText = it },
            error = manage.timetables
                .firstOrNull { it.id != t.id && it.name == renameText.trim() }
                ?.let { "已有同名课表「${it.name}」，换个名字" },
            onConfirm = {
                manageViewModel.rename(t.id, renameText)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { t ->
        AppConfirmDialog(
            title = "删除课表「${t.name}」？",
            message = "将删除该课表的全部课程与设置（不可撤销）。\n" +
                "课程数：${manage.counts[t.id] ?: 0}",
            confirmLabel = "删除",
            onConfirm = {
                manageViewModel.delete(t.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
            danger = true,
        )
    }
}

/** 单张课表一行：整行点击切换，行尾「⋮」放重命名 / 复制 / 默认 / 删除。 */
@Composable
private fun TimetableRow(
    timetable: Timetable,
    isCurrent: Boolean,
    isDefault: Boolean,
    courseCount: Int,
    canDelete: Boolean,
    onSwitch: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleDefault: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    var menuOpen by remember { mutableStateOf(false) }
    SettingItem(
        title = timetable.name,
        titleTag = when {
            isCurrent -> "当前"
            isDefault -> "默认"
            else -> null
        },
        subtitle = buildString {
            timetable.term?.takeIf { it.isNotBlank() }?.let { append(it).append(" · ") }
            append("$courseCount 门课")
        },
        value = if (isCurrent) "使用中" else null,
        onClick = if (isCurrent) null else onSwitch,
        trailing = {
            Box {
                IconButton(
                    onClick = {
                        haptics.tap()
                        menuOpen = true
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    AppIcon(
                        HugeIcons.MoreVertical,
                        contentDescription = "更多操作",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp),
                        size = 18.dp,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("重命名") },
                        leadingIcon = { AppIcon(HugeIcons.Edit02, contentDescription = null, modifier = Modifier.size(18.dp), size = 18.dp) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("复制") },
                        leadingIcon = { AppIcon(HugeIcons.Copy01, contentDescription = null, modifier = Modifier.size(18.dp), size = 18.dp) },
                        onClick = {
                            menuOpen = false
                            onDuplicate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isDefault) "取消默认" else "设为默认") },
                        leadingIcon = {
                            AppIcon(HugeIcons.BookMarked, contentDescription = null, modifier = Modifier.size(18.dp), size = 18.dp)
                        },
                        onClick = {
                            menuOpen = false
                            onToggleDefault()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            AppIcon(
                                HugeIcons.Delete02,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                                size = 18.dp,
                            )
                        },
                        // 只有一张时禁用删除：Repository 也会拒绝，这里提前禁掉入口
                        enabled = canDelete,
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        },
    )
}

/**
 * 课表页的 hero 卡：当前课表名 + 学期起止 + 课程数。
 * 视觉 = 今日页焦点卡同语言（主色 8% 底 + 左缘 3dp 竖条 + 14dp 圆角），
 * 提示条消失后仍是「哪张课表在生效」的常驻确认位。
 */
@Composable
private fun TimetableHero(state: MeUiState) {
    val primary = MaterialTheme.colorScheme.primary
    val semester = state.configSemester
    val week = state.configWeek
    // 左缘 3dp 主色竖条 + 内容：外层 Row 装 [竖条, 内容列]，同今日页焦点卡的语言。
    // 竖条上下各缩进 12dp（焦点卡口径），IntrinsicSize.Min 让它跟内容列等高
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalAppleStyle.current) AppleStyle.CardShape else RoundedCornerShape(14.dp))
            .background(primary.copy(alpha = 0.08f))
            .height(IntrinsicSize.Min),
    ) {
        Box(
            modifier = Modifier
                .padding(vertical = 12.dp)
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(primary),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 14.dp, top = 13.dp, bottom = 13.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.timetableName.ifBlank { "默认课表" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                SettingsTag("当前课表")
            }
            Text(
                text = buildString {
                    if (semester != null) {
                        append(semester.startDate)
                        append(" 起 · 共 ${semester.totalWeeks} 周")
                    } else {
                        append("未配置学期 · 去课表设置填开学日期")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 3.dp),
            )
            Text(
                text = buildString {
                    append("${state.configCourseCount} 门课程")
                    if (week > 0) append(" · 第 $week 周")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
