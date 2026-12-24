package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.theme.Motion
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01

/**
 * 苹果风顶栏的圆形液态玻璃返回钮（引导页顶栏也复用同一枚）。
 *
 * 材质与底栏同一套 Kyant backdrop `drawBackdrop`（2026-12-25 真机反馈后重做）：
 * - 不用 tint 描边。圆钮内先画一层 40dp 圆形基色（`fillSecondary`）并挂 `layerBackdrop` 自捕获，
 *   玻璃层作为兄弟节点采样它——与底栏「正文捕获、玻璃层采样」同构，只录这一枚圆钮，
 *   不在顶栏/列表子树里做整页捕获，也不会自采样递归；
 * - 玻璃层：`vibrancy + blur + 按压时 lens 折射`，`Highlight.Default` 亮边、轻投影、按压内阴影；
 *   表面叠 `glassSurface`（浅色偏白半透 / 深色很淡的白），按压时表面变清透让折射透出；
 * - 按下：缩到 0.92 弹簧回弹 + `haptics.tap()`，触控 44dp（iOS 最小 44pt），不走 Material 涟漪。
 */
@Composable
internal fun AppleCircleBackButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = HugeIcons.ArrowLeft01,
) {
    val colors = LocalAppleColors.current
    val haptics = rememberAppHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) AppleMotion.PressScaleIcon else 1f,
        animationSpec = spring(
            dampingRatio = AppleMotion.PressSpringDampingRatio,
            stiffness = AppleMotion.PressSpringStiffness,
        ),
        label = "appleBackScale",
    )
    // 按压进度驱动玻璃效果（0..1）：绘制期读取，不逐帧重组。
    val pressProgress = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        pressProgress.animateTo(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = spring(
                dampingRatio = AppleMotion.PressSpringDampingRatio,
                stiffness = AppleMotion.PressSpringStiffness,
            ),
        )
    }
    val glassBackdrop = rememberLayerBackdrop()
    Box(
        modifier = modifier
            .size(AppleChromeMetrics.BackTouchSizeDp.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.tap()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 1) 捕获层：只有圆形基色，没有子节点。
        Box(
            modifier = Modifier
                .size(AppleChromeMetrics.BackVisualSizeDp.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .layerBackdrop(glassBackdrop)
                .clip(CircleShape)
                .background(colors.fillSecondary),
        )
        // 2) 玻璃层：采样上面的圆底，与底栏同款 drawBackdrop 材质。
        Box(
            modifier = Modifier
                .size(AppleChromeMetrics.BackVisualSizeDp.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .drawBackdrop(
                    backdrop = glassBackdrop,
                    shape = { CircleShape },
                    effects = {
                        val p = pressProgress.value
                        vibrancy()
                        blur((1.5f + 2.5f * p).dp.toPx())
                        lens(
                            refractionHeight = 10f.dp.toPx() * p,
                            refractionAmount = 20f.dp.toPx() * p,
                            chromaticAberration = p > 0.05f,
                        )
                    },
                    highlight = {
                        Highlight.Default.copy(
                            width = 0.6f.dp,
                            blurRadius = 0.3f.dp,
                            alpha = 0.55f + 0.4f * pressProgress.value,
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 6.dp,
                            offset = DpOffset(0.dp, 2.dp),
                            color = Color.Black.copy(alpha = 0.10f),
                            alpha = 0.9f,
                        )
                    },
                    innerShadow = {
                        val p = pressProgress.value
                        InnerShadow(radius = 4.dp * p, alpha = 0.7f * p)
                    },
                    onDrawSurface = {
                        val p = pressProgress.value
                        drawRect(
                            colors.glassSurface.copy(
                                alpha = colors.glassSurface.alpha * (1f - 0.35f * p),
                            ),
                        )
                    },
                ),
        )
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * 苹果风二级页 / 设置页顶栏（2026-12-18 P1，2026-12-25 调整返回钮几何、按压反馈与液态玻璃）。
 *
 * 对齐 iOS 的 inline 导航：44dp（带副标题 52dp）+ 居中 17sp SemiBold 标题 +
 * tint 返回键；右侧动作使用符号并染 tint，仅在页面右缘保留两组动作的宽度。
 * 静态页仍用分组底色，避免还没接滚动边缘处理就先叠整屏捕获；玻璃滚动顶栏放 P3。
 *
 * 返回键：可视圆底 40dp、左缘距屏幕 16dp（与页面内容左边距、今日页菜单圆钮一致），
 * 触控 44dp；右侧动作 end padding 12dp，使 48dp 动作按钮中心与返回钮中心都在 36dp 处。
 * 按下有玻璃折射/高光 + 缩放 + 触感，不播 Material 涟漪。
 */
@Composable
internal fun ApplePageTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** 长列表滚动后出现 0.5dp 底部细线；静态设置页保持不传（false）。 */
    scrolled: Boolean = false,
    backContentDescription: String = "返回",
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalAppleColors.current
    val height = if (subtitle != null) 52.dp else AppleChromeMetrics.TopBarHeightDp.dp
    val dividerProgress by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(
            durationMillis = AppleChromeMetrics.DividerFadeMillis,
            easing = Motion.standard,
        ),
        label = "appleTopBarDivider",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.groupedBackground)
            .drawWithContent {
                drawContent()
                if (dividerProgress > 0f) {
                    val stroke = 0.5.dp.toPx()
                    drawLine(
                        color = colors.separator.copy(alpha = 0.55f * dividerProgress),
                        start = Offset(0f, size.height - stroke / 2f),
                        end = Offset(size.width, size.height - stroke / 2f),
                        strokeWidth = stroke,
                    )
                }
            }
            .windowInsetsPadding(pinnedStatusBars())
            .height(height),
    ) {
        // 标题层铺满整宽并对称让出左右动作区，避免左侧返回键把标题向右推。
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.sp,
                ),
                color = colors.labelPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        lineHeight = 15.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = colors.labelSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onBack != null) {
            AppleCircleBackButton(
                onClick = onBack,
                contentDescription = backContentDescription,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = AppleChromeMetrics.BackStartPaddingDp.dp),
            )
        }
        CompositionLocalProvider(LocalContentColor provides colors.tint) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = AppleChromeMetrics.ActionsEndPaddingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}
