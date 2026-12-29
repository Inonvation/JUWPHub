package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sign

/** 苹果风底栏的一项；[labelRes] 与默认底栏共用同一个文案资源。 */
internal data class AppleTabItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

private val AppleDockCapsule: Shape = RoundedCornerShape(percent = 50)

/** 按下时可见标签行的额外放大（由 [AppleDockDragAnimation.pressProgress] 驱动）。 */
private val LocalAppleTabScale = staticCompositionLocalOf { { 1f } }

/**
 * 苹果风三 Tab 底栏：底层是 Kyant0/AndroidLiquidGlass 的 backdrop（Apache-2.0，源码在
 * `com.kyant.backdrop`），交互与参数对齐手机上的酷安 16.6.5。
 *
 * 画面分三层，缺一不可：
 * 1. **玻璃胶囊**（宽 = min(屏宽 − 2×54dp, 310dp)，高 56dp）：`drawBackdrop` 常驻
 *    vibrancy + blur(8dp) + lens(24dp, 24dp)，表面叠 40% 的 `#121212`（浅色 `#FAFAFA`）；
 *    内缩 4dp 放一排 48dp 高的图标+标签；
 * 2. **隐藏的强调色副本**：同一排图标文字染成 [AppleColors.tint]（随「主题配色」）并录进 `tabsBackdrop`，
 *    透镜折射时采样它——只有被透镜盖住的那部分图标 / 文字在透镜里是选中色且被放大 1.2×；
 * 3. **选中玻璃透镜**：48dp 高、宽 = 一格，圆角胶囊。它采样「页面捕获 + 上面的强调色副本」，
 *    按下进度从 0→1 时：折射 10dp / 弯折 14dp（带色散）、四周长到 1.393 倍、
 *    出现高光 / 投影 / 内阴影，并叠 3% 黑。
 *
 * 手势（[AppleDockDragAnimation]）：整条底栏最上层有一块透明手势层（Initial 阶段消费，
 * 页面层叠抽屉的横向 draggable 抢不走）：
 * - 按下任意一格：透镜立即浮起并滑到该格（点其它格也是按下的瞬间起飞，不等松手）；
 * - 按住期间（`lensPressed`）可见图标文字全部回到中性色：旧选中项不再在透镜外保持蓝色，
 *   选中色只在透镜遮住的部分透出；松手落定后 `currentIndex` 对应的整格重新亮成 accent；
 * - 按住横向拖动：透镜中心按触点绝对位置连续映射，位移 1000/1、速度 300/0.5，
 *   速度驱动两轴反向的果冻形变（最多约 ±20%）；整条底栏随拖动方向最多平移 4dp
 *   （[panelOffset]）；格点变化给一次 TextHandleMove 触感；松手吸附到最近格；
 * - 外部切页（返回栈、通知）仍走 [AppleDockDragAnimation.animateToValue] 的 press→滑行→release；
 *   无障碍 `selectable.onClick` 也走同一条路；
 * - 再点当前 tab（不换格的点按）：不换页，回调 [onReselect]——由调用方把当前页滚回顶部（iOS 习惯）；
 * - 按压时整条玻璃胶囊按 puff 弹簧放大（按下 / 松手两套弹簧，参数按底栏长度插值，同 Glasmio 底栏）；
 * - 透镜的按压缩放 X 250/0.6、Y 250/0.7：宽度 ×[AppleDockPressedScale]（78/56 ≈ 1.393），
 *   高度单独 ×[AppleDockPressedHeightScale]（1.46 → 70.08dp，2026-12-19 按用户「放大高度
 *   降低一点」从 1.56 收回），让三格宽气泡保持水滴比例，又不会浮得过高。
 *
 * 页面模糊靠 [backdrop]：调用方给内容根节点挂 `Modifier.layerBackdrop(backdrop)`，
 * 这里用同一个 `LayerBackdrop` 采样；不再用 Haze，也不再自己录 GraphicsLayer。
 */
@Composable
internal fun AppleTabBar(
    tabs: List<AppleTabItem>,
    currentRoute: String?,
    onSelect: (AppleTabItem) -> Unit,
    /** 再点当前 tab（点按、未换格）：不换页，由调用方做「当前页滚回顶部」。拖动后松手不算点按。 */
    onReselect: (AppleTabItem) -> Unit = {},
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val count = tabs.size
    if (count == 0) return

    val colorScheme = MaterialTheme.colorScheme
    val colors = LocalAppleColors.current
    val tier = LocalAppleMaterialTier.current
    val dark = colorScheme.background.luminance() < 0.5f
    val accent = colors.tint
    val neutral = colorScheme.onSurface
    // A/B 档沿用酷安同款 40% 容器色叠 backdrop；C 档必须有可读的不透明替代。
    val containerColor = if (tier == AppleMaterialTier.Opaque) colors.glassFallback else colors.glassTint

    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.let { if (it < 0) 0 else it }
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnReselect by rememberUpdatedState(onReselect)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // 当前「点亮」的格子：点按立即切换；拖动过程中由松手时的最近格决定。
    var currentIndex by remember { mutableIntStateOf(selectedIndex) }
    var lastHapticIndex by remember { mutableIntStateOf(selectedIndex) }

    // tabsBackdrop：给透镜折射用的强调色图标行副本。
    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(AppleDockBarHeightDp.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val paddingPx = with(density) { AppleDockBarPaddingDp.dp.toPx() }
        val contentHeightDp = AppleDockContentHeightDp.dp
        val tabWidth = appleDockTabWidth(
            constraints.maxWidth.toFloat(),
            count,
            insetPx = with(density) { AppleDockTabInsetDp.dp.toPx() },
        )

        // 按压「噗」：整条玻璃面按下 / 松手各一套弹簧（参数同 Glasmio 底栏，按底栏长度插值：
        // 短条更弹、长条更稳）。只驱动玻璃胶囊的按压缩放；透镜仍走 AppleDockDragAnimation 自己的弹簧。
        val barLengthDp = with(density) { constraints.maxWidth.toDp().value }
        val flexProgress = if (barLengthDp < 120f) 0f else ((barLengthDp - 44f) / 116f).coerceIn(0f, 1f)
        val puffPressSpec = remember(flexProgress) {
            val response = 0.262f + (0.314f - 0.262f) * flexProgress
            spring<Float>(0.625f, (4.0 * PI * PI / (response * response)).toFloat(), 0.001f)
        }
        val puffReleaseSpec = remember(flexProgress) {
            val response = 0.4f + (0.36f - 0.4f) * flexProgress
            spring<Float>(
                androidx.compose.ui.util.lerp(0.375f, 0.6f, flexProgress),
                (4.0 * PI * PI / (response * response)).toFloat(),
                0.001f,
            )
        }
        var barPressed by remember { mutableStateOf(false) }
        // 不在组合期读值：layerBlock 在绘制期读 .value，弹簧每帧不触发重组（与 pressProgress 同口径）。
        val barPuff = animateFloatAsState(
            targetValue = if (barPressed) 1f else 0f,
            animationSpec = if (barPressed) puffPressSpec else puffReleaseSpec,
            label = "appleDockPuff",
        )

        // 拖动时整条底栏向拖动方向轻移，范围 ±4dp，随后 elastic 回中。
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).coerceIn(-1f, 1f)
                with(density) {
                    AppleDockPanelShiftDp.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        // 拖动时跟手平移整条底栏：UNDISPATCHED 让 snapTo 在当前触摸事件里立即生效，
        // 不排队到下一轮调度，也不为每个移动事件保留多余的协程调度延迟。
        fun nudgePanel(deltaX: Float) {
            if (deltaX != 0f) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    offsetAnimation.snapTo(offsetAnimation.value + deltaX)
                }
            }
        }

        // 松手 / 点按后回中。静止时 offset 已是 0，不重复启动弹簧动画。
        fun settlePanel() {
            if (offsetAnimation.value != 0f) {
                scope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
            }
        }

        fun commitTarget(index: Int, isTap: Boolean = true) {
            val target = index.coerceIn(0, count - 1)
            if (currentIndex != target) currentIndex = target
            lastHapticIndex = target
            if (target != latestSelectedIndex) {
                latestOnSelect(tabs[target])
            } else if (isTap) {
                // 再点当前 tab：不换页，交给调用方（iOS 习惯：当前页滚回顶部）。
                latestOnReselect(tabs[target])
            }
        }

        val dragAnimation = remember(scope, count, tabWidth) {
            AppleDockDragAnimation(
                animationScope = scope,
                initialValue = currentIndex.toFloat(),
                valueRange = 0f..(count - 1).toFloat(),
                pressedScale = AppleDockPressedScale,
                pressedScaleY = AppleDockPressedHeightScale,
            )
        }

        // 外部切页（返回栈、通知、侧栏入口）：透镜滑到新格。自己点按/松手已经设过
        // currentIndex，这里因 currentIndex == selectedIndex 不会重复起动画。
        LaunchedEffect(selectedIndex) {
            if (currentIndex != selectedIndex) {
                currentIndex = selectedIndex
                dragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        val onTabClick: (Int) -> Unit = { index ->
            settlePanel()
            dragAnimation.animateToValue(index.toFloat())
            commitTarget(index)
        }

        // 透镜浮起期间可见图标文字回到中性色：只有被玻璃泡盖住的那部分通过透镜里的
        // 强调色副本呈 accent 色（酷安实测：按在数码上时首页仍是白色）。
        val lensPressed by remember(dragAnimation) {
            derivedStateOf { dragAnimation.pressProgress >= 0.2f }
        }

        val visibleContent: @Composable RowScope.() -> Unit = {
            tabs.forEachIndexed { index, tab ->
                AppleTabCell(
                    tab = tab,
                    active = index == currentIndex && !(tier == AppleMaterialTier.Full && lensPressed),
                    accent = accent,
                    neutral = neutral,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = index == currentIndex,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onTabClick(index) },
                        ),
                )
            }
        }

        // 隐藏副本一律用强调色画（旧版 Compose 的 graphicsLayer 没有 colorFilter，直接给子项上色）。
        val accentContent: @Composable RowScope.() -> Unit = {
            tabs.forEach { tab ->
                AppleTabCell(
                    tab = tab,
                    active = true,
                    accent = accent,
                    neutral = accent,
                    animated = false,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        // C 档：不录背景、不折射。不透明胶囊 + 实心选中托片，照常跟手滑动。
        val fallbackCapsule = if (tier == AppleMaterialTier.Opaque) {
            Modifier
                .shadow(elevation = 8.dp, shape = AppleDockCapsule, clip = false)
                .background(colors.glassFallback, AppleDockCapsule)
                .border(1.dp, colors.glassFallbackRim, AppleDockCapsule)
                .drawBehind {
                    val insetPx = AppleDockBarPaddingDp.dp.toPx()
                    val pillWidth = (size.width - insetPx * 2f) / count
                    val pillHeight = AppleDockContentHeightDp.dp.toPx()
                    drawRoundRect(
                        color = colors.pressedOverlay,
                        topLeft = Offset(insetPx + dragAnimation.value * pillWidth, insetPx),
                        size = Size(pillWidth, pillHeight),
                        cornerRadius = CornerRadius(pillHeight / 2f),
                    )
                }
        } else {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { AppleDockCapsule },
                effects = {
                    vibrancy()
                    blur(AppleDockBlurDp.dp.toPx())
                    // 透镜是 AGSL（API 33+）；B 档只有 RenderEffect 模糊，不画透镜。
                    if (tier == AppleMaterialTier.Full) {
                        lens(AppleDockBarLensDp.dp.toPx(), AppleDockBarLensDp.dp.toPx())
                    }
                },
                layerBlock = {
                    val progress = barPuff.value
                    val scale = androidx.compose.ui.util.lerp(1f, 1f + AppleDockPressedBarGrowDp.dp.toPx() / size.width, progress)
                    scaleX = scale
                    scaleY = scale
                },
                onDrawSurface = { drawRect(containerColor) },
            )
        }

        // ① 玻璃胶囊本体 + 可见图标文字。
        Row(
            modifier = Modifier
                .graphicsLayer { translationX = panelOffset }
                .then(fallbackCapsule)
                .height(AppleDockBarHeightDp.dp)
                .fillMaxWidth()
                .padding(AppleDockBarPaddingDp.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            content = visibleContent,
        )

        if (tier == AppleMaterialTier.Full) {
            // ② 隐藏的强调色副本：录进 tabsBackdrop，供透镜采样（放大 1.2×）。
            CompositionLocalProvider(
                LocalAppleTabScale provides { androidx.compose.ui.util.lerp(1f, AppleDockPressedContentScale, dragAnimation.pressProgress) }
            ) {
                Row(
                    modifier = Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { AppleDockCapsule },
                            effects = {
                                val progress = dragAnimation.pressProgress
                                vibrancy()
                                blur(AppleDockBlurDp.dp.toPx())
                                lens(
                                    AppleDockBarLensDp.dp.toPx() * progress,
                                    AppleDockBarLensDp.dp.toPx() * progress,
                                )
                            },
                            highlight = {
                                Highlight.Default.copy(alpha = dragAnimation.pressProgress)
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        .height(contentHeightDp)
                        .fillMaxWidth()
                        .padding(horizontal = AppleDockBarPaddingDp.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = accentContent,
                )
            }

            // ③ 选中玻璃透镜：最后画，压在图标文字之上。
            Box(
                modifier = Modifier
                    .padding(horizontal = AppleDockBarPaddingDp.dp)
                    .graphicsLayer {
                        translationX = dragAnimation.value * tabWidth + panelOffset
                    }
                    .drawBackdrop(
                        backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                        shape = { AppleDockCapsule },
                        effects = {
                            val progress = dragAnimation.pressProgress
                            lens(
                                AppleDockLensRefractHeightDp.dp.toPx() * progress,
                                AppleDockLensRefractAmountDp.dp.toPx() * progress,
                                chromaticAberration = true,
                            )
                        },
                        highlight = {
                            Highlight.Default.copy(alpha = dragAnimation.pressProgress)
                        },
                        shadow = {
                            Shadow(alpha = dragAnimation.pressProgress)
                        },
                        innerShadow = {
                            val progress = dragAnimation.pressProgress
                            InnerShadow(
                                radius = AppleDockLensInnerShadowDp.dp * progress,
                                alpha = progress,
                            )
                        },
                        layerBlock = {
                            scaleX = dragAnimation.scaleX
                            scaleY = dragAnimation.scaleY
                            scaleX *= appleDockJellyScaleX(dragAnimation.velocity)
                            scaleY *= appleDockJellyScaleY(dragAnimation.velocity)
                        },
                        onDrawSurface = {
                            val progress = dragAnimation.pressProgress
                            drawRect(
                                if (dark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f),
                                alpha = 1f - progress,
                            )
                            drawRect(Color.Black.copy(alpha = 0.03f * progress))
                        },
                    )
                    .height(contentHeightDp)
                    .fillMaxWidth(1f / count),
            )
        }

        // ④ 整条底栏的指针手势层（最上层，Initial 阶段消费）。
        //
        // 为什么不把 pointerInput 只挂在选中玻璃上：底栏外面是页面的层叠抽屉（横向 draggable），
        // 按住未选中的格子往右拖时，没有上层消费就会被抽屉抢去拉开侧栏（2026-12-18 真机实测）。
        // 这里整条底栏统一接管：按下哪一格透镜就浮起并滑到哪一格（点按另一格立即起飞），
        // 横向拖动时透镜中心按触点绝对位置连续映射、整条底栏跟手轻移 ±4dp。
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(dragAnimation, count, tabWidth, paddingPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        down.consume()
                        val downPosition = appleDockPositionAtX(
                            down.position.x, paddingPx, tabWidth, count
                        )
                        val downIndex = appleDockTargetIndex(downPosition, count)
                        lastHapticIndex = downIndex
                        dragAnimation.press()
                        dragAnimation.updateValue(downIndex.toFloat())
                        barPressed = true

                        var dragging = false
                        var pointerId = down.id
                        var lastX = down.position.x
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                change.consume()
                                if (change.changedToUpIgnoreConsumed()) {
                                    val otherDown = event.changes.firstOrNull { it.pressed }
                                    if (otherDown == null) break
                                    pointerId = otherDown.id
                                    lastX = otherDown.position.x
                                    continue
                                }
                                val x = change.position.x
                                if (!dragging && abs(x - down.position.x) > viewConfiguration.touchSlop) {
                                    dragging = true
                                }
                                if (dragging) {
                                    val position = appleDockPositionAtX(x, paddingPx, tabWidth, count)
                                    dragAnimation.updateValue(position)
                                    val nearest = appleDockTargetIndex(position, count)
                                    if (nearest != lastHapticIndex) {
                                        lastHapticIndex = nearest
                                        haptics.dragTick()
                                    }
                                    val deltaX = x - lastX
                                    nudgePanel(deltaX)
                                }
                                lastX = x
                            }
                        } finally {
                            // 抬手 / 手势被取消都要收回 puff，避免胶囊停在放大态。
                            barPressed = false
                        }

                        // 松手 / 取消都吸附到最近格；位置弹簧到整数目标后才落下（release 内部等待）。
                        val target = appleDockTargetIndex(dragAnimation.targetValue, count)
                        dragAnimation.updateValue(target.toFloat())
                        commitTarget(target, isTap = !dragging)
                        dragAnimation.release()
                        settlePanel()
                    }
                },
        )
    }
}

@Composable
private fun AppleTabCell(
    tab: AppleTabItem,
    active: Boolean,
    accent: Color,
    neutral: Color,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // 隐藏的强调色副本永远是一个颜色，不建 animateColorAsState（省 3 组动画状态与 LaunchedEffect）；
    // 可见行才需要选中 / 未选中的 160ms 颜色过渡。
    val tint = if (animated) {
        val animatedTint by animateColorAsState(
            targetValue = if (active) accent else neutral,
            animationSpec = tween(durationMillis = AppleMotion.PressOutMillis),
            label = "appleTabTint",
        )
        animatedTint
    } else {
        if (active) accent else neutral
    }
    val scale = LocalAppleTabScale.current
    Column(
        modifier = modifier.graphicsLayer {
            val s = scale()
            scaleX = s
            scaleY = s
        },
        verticalArrangement = Arrangement.spacedBy(AppleDockLabelGapDp.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(AppleDockIconSizeDp.dp),
        )
        Text(
            text = stringResource(tab.labelRes),
            color = tint,
            fontSize = AppleDockLabelSizeSp.sp,
            lineHeight = AppleDockLabelLineHeightSp.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
