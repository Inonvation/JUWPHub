package edu.jxslu.schedule.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppModalBottomSheet as ModalBottomSheet
import edu.jxslu.schedule.ui.common.AppRadioButton as RadioButton
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.common.rememberAppSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.domain.Timetable
import edu.jxslu.schedule.ui.common.rememberSheetDismisser
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.File02
import me.rerere.hugeicons.stroke.FileExport
import me.rerere.hugeicons.stroke.FileImport
import me.rerere.hugeicons.stroke.Import
import me.rerere.hugeicons.stroke.ImageDownload
import me.rerere.hugeicons.stroke.CalendarSync

/**
 * 周次选择器：只管「看哪一周」。
 *
 * 根因：此前周次网格和全部显示开关挤在同一个弹层里，顶栏胶囊与眼睛图标又指向同一个入口——
 * 用户想改一个显示选项也得从周次弹层里翻。现在拆开：胶囊（周次区）→ 本弹层；
 * 眼睛图标 → 课表页内覆盖面板（WeekScreen.DisplaySettingsOverlay，复用 DisplaySettingsContent）。
 * 显示设置只有一个形态、一个入口（眼睛图标；「我的」侧跨 Tab 触发 2026-09-20 已删）。
 *
 * **四个出口都走 [rememberSheetDismisser]**（2026-11-06）：选周、回到本周、切换课表以前各自
 * 先 `pickerOpen = false` 再做事，弹层是被从组合里瞬间抽掉的，退场动画根本来不及播——表现
 * 是「点一下，面板'啪'地没了」。现在先 `hide()` 播完退场，再落状态、再执行动作（顺序由
 * dismisser 保证）。调用方因此**不要再自己置 false**：那会让退场动画重新变成硬切。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekPickerSheet(
    currentWeek: Int,
    /**
     * 真实的「本周」周次（todayWeek）：与正在查看的 [currentWeek] 是两回事，徽标用它。
     * **null = 今天不在这张课表的学期内**（未开学 / 已结束 / 未配置），此时没有「本周」
     * 可回，入口整条不出现（2026-11-05：此前拿裸周次比较，学期外按钮永远挂着）。
     */
    todayWeek: Int?,
    totalWeeks: Int,
    weeksWithCourses: Set<Int>,
    /** 当前课表名；空白 = 不渲染切换入口。 */
    timetableName: String,
    onPickWeek: (Int) -> Unit,
    onBackToCurrentWeek: () -> Unit,
    onSwitchTimetable: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberAppSheetState(skipPartiallyExpanded = true)
    val dismiss = rememberSheetDismisser(sheetState, onDismiss)
    val haptics = rememberAppHaptics()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("选择周次", style = MaterialTheme.typography.titleLarge)
                // 学期外没有「本周」，这条入口不出现（见 todayWeek 参数说明）
                if (todayWeek != null) {
                    TextButton(onClick = { dismiss { onBackToCurrentWeek() } }) { Text("回到本周") }
                }
            }
            Spacer(Modifier.height(4.dp))
            WeekChipGrid(
                totalWeeks = totalWeeks,
                currentWeek = currentWeek,
                todayWeek = todayWeek,
                weeksWithCourses = weeksWithCourses,
                onPick = { week -> dismiss { onPickWeek(week) } },
            )
            // 顶栏那个「课表名 ▾」在 62dp 顶栏里只能给到 32dp 命中区（2026-10-18）。
            // 这里补一个真正的 48dp 入口，用户不必瞄准顶栏那半行字。
            if (timetableName.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "切换课表", onClick = { haptics.tap(); dismiss { onSwitchTimetable() } })
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "当前课表：$timetableName",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "切换 ›",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekChipGrid(
    totalWeeks: Int,
    currentWeek: Int,
    /** null = 今天不在这张课表的学期内：一格「本周」标记都不打。 */
    todayWeek: Int?,
    weeksWithCourses: Set<Int>,
    onPick: (Int) -> Unit,
) {
    // 5 列而不是 6：6 列在 360dp 屏上单格只有约 46.7dp 宽，两个方向都不到 48dp，
    // 20 周的网格里点错周是常态（2026-10-18）。5 列时单格约 57dp。
    val perRow = 5
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (1..totalWeeks.coerceAtLeast(1)).chunked(perRow).forEach { chunk ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chunk.forEach { week ->
                    WeekChip(
                        week = week,
                        selected = week == currentWeek,
                        isThisWeek = todayWeek != null && week == todayWeek,
                        hasCourse = week in weeksWithCourses,
                        onClick = { onPick(week) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(perRow - chunk.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WeekChip(
    week: Int,
    selected: Boolean,
    isThisWeek: Boolean,
    hasCourse: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberAppHaptics()
    val scheme = MaterialTheme.colorScheme
    val bg = when {
        selected -> scheme.primary
        hasCourse -> scheme.surfaceVariant
        else -> scheme.surface
    }
    val fg = when {
        selected -> scheme.onPrimary
        hasCourse -> scheme.onSurface
        else -> scheme.onSurface.copy(alpha = 0.35f)
    }
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            // 「本周」描边：翻走几周后打开面板也找得回今天在哪一周（选中态自绘 primary 底，
            // 不叠描边）
            .then(
                if (isThisWeek && !selected) {
                    Modifier.border(1.5.dp, scheme.primary, RoundedCornerShape(10.dp))
                } else {
                    Modifier
                },
            )
            .clickable(onClick = { haptics.tap(); onClick() }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = week.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
        )
        if (hasCourse && !selected) {
            Box(
                Modifier
                    .padding(top = 2.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(scheme.primary.copy(alpha = 0.6f)),
            )
        }
    }
}

/**
 * 课表页顶栏「导入」入口弹层：手动加课 / JSON 文件 / 教务导入 / 检测课表更新。
 *
 * 根因：此前三种导入散在三处（+ 图标只管加课、JSON 在「我的」页深处、教务导入靠空态提示），
 * 新用户拿到空课表找不到入口。收进一个弹层后，导入路径都在课表页顶栏一眼可见。
 *
 * 出口走 [rememberSheetDismisser]（与 [WeekPickerSheet] 同一口径）：先播退场再落状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportEntrySheet(
    onManualAdd: () -> Unit,
    onJsonImport: () -> Unit,
    onJwImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberAppSheetState(skipPartiallyExpanded = true)
    val dismiss = rememberSheetDismisser(sheetState, onDismiss)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "导入课表",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            ImportEntryRow(
                icon = { AppIcon(HugeIcons.Add01, contentDescription = null, modifier = Modifier.size(22.dp), size = 22.dp) },
                title = "手动添加课程",
                subtitle = "在网格空白处新增或编辑单门课程",
                onClick = { dismiss { onManualAdd() } },
            )
            ImportEntryRow(
                icon = { AppIcon(HugeIcons.FileImport, contentDescription = null, modifier = Modifier.size(22.dp), size = 22.dp) },
                title = "导入 JSON 文件",
                subtitle = "从导出的课表 JSON 恢复或合并",
                onClick = { dismiss { onJsonImport() } },
            )
            ImportEntryRow(
                icon = { AppIcon(HugeIcons.Import, contentDescription = null, modifier = Modifier.size(22.dp), size = 22.dp) },
                title = "从教务导入",
                subtitle = "登录教务系统，解析学期理论 / 实验课表",
                onClick = { dismiss { onJwImport() } },
            )
        }
    }
}

/**
 * 课表页顶栏「分享」入口弹层（DESIGN §4.12）：日历同步 / CSV / JSON / 导出为图片。
 *
 * 形态与 [ImportEntrySheet] 一致（标题 + 四行入口）；具体动作在 WeekScreen 接线。
 * 出口走 [rememberSheetDismisser]（与 [WeekPickerSheet] 同一口径）：先播退场再落状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareEntrySheet(
    onSyncCalendar: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onShareImage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberAppSheetState(skipPartiallyExpanded = true)
    val dismiss = rememberSheetDismisser(sheetState, onDismiss)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "分享课表",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            ImportEntryRow(
                icon = { AppIcon(HugeIcons.CalendarSync, contentDescription = null, modifier = Modifier.size(22.dp), size = 22.dp) },
                title = "一键同步到手机日历",
                subtitle = "写入系统日历并按设置提醒；重复同步自动去重",
                onClick = { dismiss { onSyncCalendar() } },
            )
            ImportEntryRow(
                icon = { AppIcon(HugeIcons.FileExport, contentDescription = null, modifier = Modifier.size(22.dp), size = 22.dp) },
                title = "导出为 CSV（日历格式）",
                subtitle = "Google 日历可直接导入的通用格式",
                onClick = { dismiss { onExportCsv() } },
            )
            ImportEntryRow(
                icon = { AppIcon(HugeIcons.File02, contentDescription = null, modifier = Modifier.size(22.dp), size = 22.dp) },
                title = "导出为 JSON",
                subtitle = "完整课表数据，可在其他设备导入 JUWPHub",
                onClick = { dismiss { onExportJson() } },
            )
            ImportEntryRow(
                icon = { AppIcon(HugeIcons.ImageDownload, contentDescription = null, modifier = Modifier.size(22.dp), size = 22.dp) },
                title = "导出为图片",
                subtitle = "生成一张只含本周课表的图，可保存到相册或直接分享",
                onClick = { dismiss { onShareImage() } },
            )
        }
    }
}

@Composable
private fun ImportEntryRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val haptics = rememberAppHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = { haptics.tap(); onClick() })
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 课表切换弹层（DESIGN §4.9）：顶栏课表名入口 → 单选切换 + 「管理课表」。
 *
 * 单选即切换：courses / 作息 / 学期 / 显示偏好全部随当前课表换流，
 * 点选项后立刻关弹层让用户看到结果，不做「选中再确认」的多余一步。
 * 出口走 [rememberSheetDismisser]（与 [WeekPickerSheet] 同一口径）：先播退场再落状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableSwitchSheet(
    timetables: List<Timetable>,
    currentTimetableId: Long,
    onSelect: (Long) -> Unit,
    onOpenManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberAppSheetState(skipPartiallyExpanded = true)
    val dismiss = rememberSheetDismisser(sheetState, onDismiss)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("切换课表", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            timetables.forEach { t ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { dismiss { onSelect(t.id) } }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = t.id == currentTimetableId,
                        onClick = { dismiss { onSelect(t.id) } },
                    )
                    Text(
                        t.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider()
            TextButton(onClick = { dismiss { onOpenManage() } }) { Text("管理课表…") }
        }
    }
}
