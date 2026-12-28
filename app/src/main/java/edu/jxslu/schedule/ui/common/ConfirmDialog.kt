package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import edu.jxslu.schedule.ui.common.AppAlertDialog as AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioAlertButton
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog

/**
 * 确认型弹窗的唯一实现（纯文案版）。
 *
 * 根因（为什么不各页自建）：确认弹窗有三条硬要求，每份自建实现都各漏一条——
 * ① 窗口淡入（[DialogWindowFadeEffect]）漏了就是「内容瞬间出现、窗再抽掉」的突变；
 * ② 长正文要 `heightIn(max)` + `verticalScroll`，漏了小屏/大字号档位下按钮被挤出可视区，
 *    用户只能返回键退出、以为操作没生效；
 * ③ 危险动作（删除、清空、退课）确认键要用 error 色，漏了「删除」和「取消」长得一模一样。
 *
 * 苹果风改走 Glasmio 的 iOS 弹窗材质（玻璃 + backdrop 模糊 + 48dp 胶囊按钮），见 [AppleConfirmDialog]；
 * 默认主题仍走 M3 AlertDialog。
 *
 * [danger] 只影响确认键颜色，不改文案——文案由调用方按动作写（「删除」「清空」「退课」），
 * 统一在这里生成会让「取消」和「确定」失去具体含义。
 */
@Composable
fun AppConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    dismissLabel: String = "取消",
    confirmEnabled: Boolean = true,
    dismissEnabled: Boolean = true,
    onTapOutside: (() -> Unit)? = null,
) {
    AppConfirmDialog(
        title = title,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        danger = danger,
        dismissLabel = dismissLabel,
        confirmEnabled = confirmEnabled,
        dismissEnabled = dismissEnabled,
        onTapOutside = onTapOutside,
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * 确认型弹窗（自定义正文版）：正文要列编号要点、带勾选框、嵌列表时用这个，
 * 不要为了一点版式再抄一份 `AlertDialog`——淡入、滚动兜底、危险色都在这儿。
 *
 * [content] 在弹窗正文槽内，外层已经套好纵向滚动与最大高度，内部不要再套一层
 * `verticalScroll`（嵌套滚动会让长内容只滚一小段就停）。
 *
 * [dismissEnabled] 给「进行中的写操作」用：导入/重试期间取消键要真的按不动，
 * 否则点下去没反应，用户会以为按钮坏了。禁用时 `onDismissRequest` 也一并挡掉——
 * 只挡按钮不挡返回键/点外部，等于没挡。
 */
@Composable
fun AppConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    dismissLabel: String = "取消",
    confirmEnabled: Boolean = true,
    dismissEnabled: Boolean = true,
    /**
     * 点遮罩 / 按返回键时的动作。不传 = 与 [onDismiss] 相同。
     *
     * 存在的理由：有些确认框里「关掉窗口」和「取消这件事」不是同一件事——校园卡到账确认
     * 点空白只该收窗（到账轮询继续跑），点「我没有付款」才停轮询并清落盘记录。共用一个
     * 出口会让其中一条语义被静默改掉。
     */
    onTapOutside: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalAppleStyle.current) {
        AppleConfirmDialog(
            title = title,
            confirmLabel = confirmLabel,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            modifier = modifier,
            danger = danger,
            dismissLabel = dismissLabel,
            confirmEnabled = confirmEnabled,
            dismissEnabled = dismissEnabled,
            onTapOutside = onTapOutside,
            content = content,
        )
        return
    }
    AlertDialog(
        modifier = modifier,
        onDismissRequest = {
            if (dismissEnabled) (onTapOutside ?: onDismiss).invoke()
        },
        title = { Text(title) },
        text = {
            // 弹窗过渡落在内容槽第一行（见 .agents/rules/ui-common.md）
            DialogWindowFadeEffect()
            Column(
                modifier = Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
        },
        confirmButton = {
            // 48dp 命中区：弹窗按钮默认 40dp，低于无障碍最小触控目标。
            // 强调色必须交给 TextButton 的 colors 而不是 Text(color = …)：后者会绕过
            // enabled=false 的降透明，禁用态（写入中 / 重试中）的确认键仍保持鲜亮，
            // 用户会当成按钮坏了。textButtonColors 的 disabledContentColor 默认就是
            // 同一个色降 38% 透明度，正好是我们要的。
            TextButton(
                enabled = confirmEnabled,
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                ),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                enabled = dismissEnabled,
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(dismissLabel) }
        },
    )
}

/**
 * 单按钮提示弹窗（「知道了」/「关闭」）。
 *
 * 为什么不用 [AppConfirmDialog]：它会渲染取消键，套在详情/错误提示上等于凭空多出一个
 * 什么也不做的按钮。开水页与开水入口弹层里原本各写了一份逐行相同的详情弹窗
 * （后者 KDoc 自己写着「与开水页同形态，那边私有，本地等价实现」），这里是唯一实现。
 */
@Composable
fun AppInfoDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String = "知道了",
    /**
     * 点返回 / 点弹窗外时的动作；不传 = 与 [onDismiss] 相同。
     * 公告弹窗用它区分「我知道了 = 已读」与「先关掉 = 未读，下次再弹」。
     */
    onDismissRequest: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalAppleStyle.current) {
        GlasmioAlertDialog(
            onDismissRequest = onDismissRequest ?: onDismiss,
            title = title,
            modifier = modifier,
            backdrop = LocalBlurBackdrop.current,
            buttons = emptyList(),
            content = {
                AppleAlertScrollBody(content)
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth()) {
                    AppleAlertAction(
                        label = dismissLabel,
                        onClick = onDismiss,
                        role = GlasmioAlertButtonRole.Default,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                // 窗口级淡出，理由见 AppleSlotAlertDialog
                DialogWindowFadeEffect()
            },
        )
        return
    }
    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismissRequest ?: onDismiss,
        title = { Text(title) },
        text = {
            // 弹窗过渡落在内容槽第一行（见 .agents/rules/ui-common.md）
            DialogWindowFadeEffect()
            Column(
                modifier = Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(dismissLabel)
            }
        },
    )
}

/**
 * 苹果风确认弹窗：Glasmio 的 iOS 弹窗材质。
 *
 * 按钮按 iOS 顺序排：取消在左（灰胶囊），确认在右（Default 蓝底白字 / Destructive 红字）。
 * 不用 `GlasmioAlertDialog(buttons = …)` 的现成按钮行，改在 content 里用同一个
 * [GlasmioAlertButton] 渲染，只为两处可见差异（见 [AppleAlertAction]）：禁用时文字一起变淡、
 * 长中文标签单行省略。`onDismissRequest` 与 M3 分支同一口径：dismissEnabled=false 时连返回键 /
 * 点遮罩一起挡掉。
 */
@Composable
private fun AppleConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    dismissLabel: String = "取消",
    confirmEnabled: Boolean = true,
    dismissEnabled: Boolean = true,
    onTapOutside: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlasmioAlertDialog(
        onDismissRequest = { if (dismissEnabled) (onTapOutside ?: onDismiss).invoke() },
        title = title,
        modifier = modifier,
        // AppleTheme 的 LocalBlurBackdrop：画布底 + 本窗口页面内容的共享捕获（弹窗背后是被模糊的页面）
        backdrop = LocalBlurBackdrop.current,
        buttons = emptyList(),
        content = {
            AppleAlertScrollBody(content)
            // AlertSurface 的标题区自带 24dp 下留白，正文与按钮之间补同档留白
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppleAlertAction(
                    label = dismissLabel,
                    onClick = onDismiss,
                    role = GlasmioAlertButtonRole.Cancel,
                    enabled = dismissEnabled,
                    modifier = Modifier.weight(1f),
                )
                AppleAlertAction(
                    label = confirmLabel,
                    onClick = onConfirm,
                    role = if (danger) GlasmioAlertButtonRole.Destructive else GlasmioAlertButtonRole.Default,
                    enabled = confirmEnabled,
                    modifier = Modifier.weight(1f),
                )
            }
            // 窗口级淡出兜底：Glasmio 自带的退场动画只在 visible=false 时播，宿主都是
            // if (show) 直接移除组合、等不到它；放在内容之后注册才能晚于 Glasmio 的
            // setWindowAnimations(0) 生效。
            DialogWindowFadeEffect()
        },
    )
}

/** 苹果风弹窗正文槽：与 M3 分支同一套 `heightIn(max = 400.dp)` + 纵向滚动兜底。 */
@Composable
private fun AppleAlertScrollBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .heightIn(max = 400.dp)
            .verticalScroll(rememberScrollState()),
        content = content,
    )
}

/**
 * Glasmio 的 iOS 弹窗按钮（48dp 胶囊；Default 蓝底白字，Cancel 灰胶囊，Destructive 灰胶囊红字）。
 *
 * 不用 `GlasmioAlertDialog(buttons = …)` 的默认按钮，是因为 Glasmio 的禁用态只把底色乘 0.45、
 * 文字仍是满色：「清理中…」「写入中…」这类禁用确认键看上去还能点。这里复用同一个
 * [GlasmioAlertButton]，禁用时把文字也降到 0.45 透明（与 [AppleButton] 的禁用口径一致），
 * 并限单行省略，避免长中文标签在 48dp 胶囊里折行被裁。
 */
@Composable
private fun AppleAlertAction(
    label: String,
    onClick: () -> Unit,
    role: GlasmioAlertButtonRole,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // 读到的就是 GlasmioAlertButton 自己用的那份颜色：AppleTheme 经 GlasmioTheme 提供的
    // defaultGlassColors（浅 / 深色随主题），AlertSurface 内还会再包一层 ProvideGlassMaterialContext。
    val colors = LocalGlassColors.current
    val color = when (role) {
        GlasmioAlertButtonRole.Default -> Color.White
        GlasmioAlertButtonRole.Cancel -> colors.content
        GlasmioAlertButtonRole.Destructive -> colors.destructive
    }
    GlasmioAlertButton(
        text = label,
        onClick = onClick,
        modifier = modifier,
        role = role,
        enabled = enabled,
    ) {
        Text(
            text = label,
            style = IosTypography.headline,
            color = if (enabled) color else color.copy(alpha = 0.45f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
