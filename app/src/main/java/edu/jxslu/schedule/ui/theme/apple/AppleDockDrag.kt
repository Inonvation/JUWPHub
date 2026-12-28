package edu.jxslu.schedule.ui.theme.apple

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 选中玻璃（透镜）的弹簧动画状态，移植自 Kyant0/AndroidLiquidGlass（Apache-2.0）的
 * `DampedDragAnimation`：
 * - 位置：`spring(1, 1000, .001)`，跟手时由 [updateValue] 连续改目标；
 * - 速度：`spring(0.5, 300, .01)`，驱动透镜的果冻形变；
 * - 按压缩放：X `spring(0.6, 250, .001)`、Y `spring(0.7, 250, .001)`；
 * - 按下进度：`spring(1, 1000, .001)`，驱动折射强度、高光、投影、内阴影与标签放大。
 *
 * [animateToValue] 用 [MutatorMutex] 串行化：先 press，再滑到目标，待位移接近目标后 release；
 * 位置动画和按压回落各自独立，不会因取消滑行而把落下一起取消。
 *
 * 指针手势不在这里：由 AppleTabBar 的整条底栏手势层在 Initial 阶段统一接管（见那边的 KDoc）。
 */
internal class AppleDockDragAnimation(
    private val animationScope: CoroutineScope,
    initialValue: Float,
    val valueRange: ClosedRange<Float>,
    val pressedScale: Float,
    val pressedScaleY: Float = pressedScale,
) {

    private val valueAnimationSpec = spring(1f, 1000f, 0.001f)
    private val velocityAnimationSpec = spring(0.5f, 300f, 0.01f)
    private val pressProgressAnimationSpec = spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec = spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec = spring(0.7f, 250f, 0.001f)

    private val valueAnimation = Animatable(initialValue, 0.001f)
    private val velocityAnimation = Animatable(0f, 5f)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(1f, 0.001f)
    private val scaleYAnimation = Animatable(1f, 0.001f)

    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()

    val value: Float get() = valueAnimation.value
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScaleY, scaleYAnimationSpec) }
        }
    }

    fun release() {
        animationScope.launch {
            withFrameNanos { }
            if (value != targetValue) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
                snapshotFlow { valueAnimation.value }
                    .filter { abs(it - valueAnimation.targetValue) < threshold }
                    .first()
            }
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(1f, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(1f, scaleYAnimationSpec) }
        }
    }

    /** 按住时改目标位置：跟手拖动直接给连续位置，点按给目标格。 */
    fun updateValue(value: Float) {
        val target = value.coerceIn(valueRange)
        animationScope.launch {
            valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() }
        }
    }

    /** 外部切页 / 无障碍点击：完整走一遍 press → 滑到目标 → release。 */
    fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val target = value.coerceIn(valueRange)
                launch {
                    // 滑行期间照常采样速度：程序化切换（通知 / 返回栈 / 无障碍）也带果冻形变，
                    // 到位后速度回落、形变收敛，与拖动松手同一套。
                    valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() }
                    velocityAnimation.animateTo(0f, velocityAnimationSpec)
                }
                release()
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(
            SystemClock.uptimeMillis(),
            Offset(value, 0f)
        )
        val targetVelocity =
            velocityTracker.calculateVelocity().x / (valueRange.endInclusive - valueRange.start)
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec) }
    }
}
