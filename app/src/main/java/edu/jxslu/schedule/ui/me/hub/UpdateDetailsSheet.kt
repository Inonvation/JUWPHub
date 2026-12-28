package edu.jxslu.schedule.ui.me.hub

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppButton as Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import edu.jxslu.schedule.ui.common.AppModalBottomSheet as ModalBottomSheet
import edu.jxslu.schedule.ui.common.AppOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.rememberAppSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.data.repo.UpdateMirrorPicker
import edu.jxslu.schedule.domain.AnnouncementLinks
import edu.jxslu.schedule.domain.UpdateCheck
import edu.jxslu.schedule.domain.UpdateManifest
import edu.jxslu.schedule.startActivityOutsideApp
import edu.jxslu.schedule.ui.common.InlineNoticeRow
import edu.jxslu.schedule.ui.common.MarkdownView
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.rememberSheetDismisser
import edu.jxslu.schedule.ui.theme.semanticColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.SystemUpdate01

/** 打开站外链接（下载页 / 开源仓库）；失败返回提示文案，成功 null。同包内（关于页）共用。 */
internal fun openUrl(context: Context, url: String): String? = try {
    // 二级页窗口拉起外部应用统一走 startActivityOutsideApp：抑制右推入过渡，
    // 不然从浏览器回来时本页会凭空重放一次入场动画（devlog 4.26 的「页面跳动」）
    context.startActivityOutsideApp(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    null
} catch (_: ActivityNotFoundException) {
    "没有可打开链接的应用"
}

/**
 * 「发现新版本」详情底部弹层（DESIGN §3.3）。
 *
 * 自动检查不再弹窗；用户点今日页顶部橙色更新卡后打开这里。手动「检查更新」发现新版本
 * 也复用同一个弹层。清单在检查时已整份取回；点「国内镜像」时再并发探测清单里的多个前缀并测速，
 * 挑最快且有效的源交给浏览器（公共加速站会整站下线，各家速度也差很多，不能盲信第一个）。
 *
 * 更新日志可滚（长日志小屏不裁切）+ SHA-256 行（点按复制）+ 双通道下载 +
 * 「稍后更新」。下载都是 `ACTION_VIEW` 交给浏览器，App 不落 APK。
 *
 * @param onSnooze 点「稍后更新」：弹层退场后由调用方把同版本延后 24 小时
 *   （手动检查不读延后；自动更新卡在窗口内不再出现，更高版本立即重新提示）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateDetailsSheet(
    manifest: UpdateManifest,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val mirrorUrls = UpdateCheck.mirrorDownloadUrls(manifest)
    val scope = rememberCoroutineScope()
    val sheetState = rememberAppSheetState(skipPartiallyExpanded = true)
    val dismiss = rememberSheetDismisser(sheetState, onDismiss)
    // 复制反馈：每次点按重新计时（计数翻转触发重新延时），2 秒后自动收
    var copiedAt by remember { mutableStateOf(0) }
    var openFailure by remember { mutableStateOf<String?>(null) }
    var pickingMirror by remember { mutableStateOf(false) }
    LaunchedEffect(copiedAt) {
        if (copiedAt > 0) {
            delay(2000)
            copiedAt = 0
        }
    }

    fun openAndDismiss(url: String) {
        val failure = openUrl(context, url)
        if (failure == null) dismiss {} else openFailure = failure
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(
                    imageVector = HugeIcons.SystemUpdate01,
                    contentDescription = null,
                    tint = MaterialTheme.semanticColors.warning,
                    modifier = Modifier.size(24.dp),
                    size = 24.dp,
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    text = "发现新版本 v${manifest.version}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (manifest.notes.isNotBlank()) {
                // 更新日志统一按 Markdown 渲染（与公告中心、启动弹窗同一套 MarkdownView）。
                // 长日志在小屏可滚；正文里的链接同样只允许跳项目 GitHub 仓库白名单。
                MarkdownView(
                    markdown = manifest.notes,
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    onLinkClick = { url ->
                        val safe = AnnouncementLinks.sanitize(url)
                        openFailure = if (safe == null) {
                            "该链接不在允许范围内"
                        } else {
                            openUrl(context, safe)
                        }
                    },
                )
            }
            if (UpdateCheck.hasUsableDigest(manifest)) {
                Text(
                    "SHA-256：${manifest.sha256}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            clipboard.setText(AnnotatedString(manifest.sha256))
                            copiedAt++
                        }
                        .padding(vertical = 2.dp),
                )
                Text(
                    "点按复制 · 镜像下载为第三方通道，可核对此值确认安装包完整",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
            }
            if (copiedAt > 0) InlineNoticeRow(message = "已复制 SHA-256", tone = NoticeTone.Success)
            openFailure?.let { InlineNoticeRow(message = it, tone = NoticeTone.Warning) }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        when {
                            mirrorUrls.isEmpty() -> openAndDismiss(UpdateCheck.githubDownloadUrl(manifest))
                            !pickingMirror -> {
                                pickingMirror = true
                                openFailure = null
                                scope.launch {
                                    val picked = UpdateMirrorPicker.fastestAvailable(mirrorUrls)
                                    pickingMirror = false
                                    if (picked != null) {
                                        openAndDismiss(picked)
                                    } else {
                                        openFailure = "国内镜像暂时不可用，请用 GitHub 下载"
                                    }
                                }
                            }
                        }
                    },
                    enabled = !pickingMirror,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text(
                        when {
                            pickingMirror -> "正在测速…"
                            mirrorUrls.isNotEmpty() -> "通过国内镜像下载"
                            else -> "GitHub 下载"
                        },
                    )
                }
                if (mirrorUrls.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { openAndDismiss(UpdateCheck.githubDownloadUrl(manifest)) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("GitHub 下载")
                    }
                }
            }
            TextButton(
                onClick = { dismiss { onSnooze() } },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp),
            ) {
                Text("稍后更新")
            }
        }
    }
}
