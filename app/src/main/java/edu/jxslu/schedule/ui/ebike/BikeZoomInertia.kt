package edu.jxslu.schedule.ui.ebike

import android.content.Context
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import kotlin.math.abs
import kotlin.math.ln

/**
 * 双指缩放的惯性检测（2026-12-12）。
 *
 * **只观察手势，不接管底图 SDK 自己的缩放**：两条渲染路径（高德矢量 / osmdroid 栅格）
 * 都保留原生缩放，这里只补「手指离开后继续滑一段」的惯性。`onScaleEnd` 取最后
 * [WINDOW_MS] 的跨度变化算速度，折成还要继续缩放多少级，交给调用方执行动画。
 *
 * 思路取自高德官方 `amap-demo/android-gesture-zoom`（ScaleGestureDetector + 焦点缩放）
 * 与 Mapbox `MapGestureDetector` 的 `onScaleEnd` 速度动画。参数调参记录见
 * [PER_LOG_SPAN] / [TAU_MS] / [MAX_ZOOM] 的注释。
 */
internal class BikeZoomInertia(
    context: Context,
    /** 新手势开始（双指按下）：调用方据此取消上一段惯性。 */
    private val onBegin: () -> Unit = {},
    /** 手势结束且速度够大：`delta` 是要继续的缩放级数（正=放大），焦点是屏幕坐标。 */
    private val onInertia: (delta: Float, focusX: Float, focusY: Float) -> Unit,
) {
    private val detector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private var windowStartSpan = 0f
            private var windowStartAt = 0L
            private var lastSpan = 0f
            private var lastAt = 0L
            private var lastFocusX = 0f
            private var lastFocusY = 0f

            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                // 新手势开始先收掉上一段惯性：留到 onScaleEnd 再取消的话，旧协程的收尾
                // 会把静默区清掉，正好踩在新惯性的 beginMove 后面
                onBegin()
                windowStartSpan = detector.currentSpan
                windowStartAt = detector.eventTime
                lastSpan = windowStartSpan
                lastAt = windowStartAt
                lastFocusX = detector.focusX
                lastFocusY = detector.focusY
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                // 速度只看**最后一段**（[WINDOW_MS]）的跨度变化：整段手势可能先张后合、
                // 平均速度接近零，而松手前那一下才是用户想让它继续的方向
                if (detector.eventTime - windowStartAt > WINDOW_MS) {
                    windowStartSpan = lastSpan
                    windowStartAt = lastAt
                }
                lastSpan = detector.currentSpan
                lastAt = detector.eventTime
                lastFocusX = detector.focusX
                lastFocusY = detector.focusY
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                val durationMs = (lastAt - windowStartAt).coerceAtLeast(1L)
                if (windowStartSpan <= 0f || lastSpan <= 0f) return
                val total = zoomInertiaDelta(
                    startSpan = windowStartSpan,
                    endSpan = lastSpan,
                    durationMs = durationMs,
                )
                if (abs(total) < MIN_ZOOM) return
                onInertia(total, lastFocusX, lastFocusY)
            }
        },
    ).apply {
        // 双击拖动缩放（quick scale）与手写笔缩放都不做：本页的双击归底图 SDK 管
        isQuickScaleEnabled = false
        isStylusScaleEnabled = false
    }

    fun onTouch(event: MotionEvent) {
        detector.onTouchEvent(event)
    }

    companion object {
        /** 惯性动画时长（毫秒）：两条渲染路径共用。 */
        const val DURATION_MS = 340L
    }
}

/**
 * 由两指跨度变化算「手指离开后还应继续缩放多少级」（正=放大）。
 *
 * 纯函数，`BikeZoomInertiaTest` 钉住方向与幅度：
 * 跨度翻倍 = 1 级（[PER_LOG_SPAN] = 1/ln2），乘 [TAU_MS] 的等效时长，封顶 [MAX_ZOOM]。
 */
internal fun zoomInertiaDelta(startSpan: Float, endSpan: Float, durationMs: Long): Float {
    if (startSpan <= 0f || endSpan <= 0f) return 0f
    val dt = durationMs.coerceAtLeast(1L)
    val zoomPerMs = ln((endSpan / startSpan).toDouble()) * PER_LOG_SPAN / dt
    return (zoomPerMs * TAU_MS)
        .coerceIn(-MAX_ZOOM.toDouble(), MAX_ZOOM.toDouble())
        .toFloat()
}

/** 1 / ln(2)：两指跨度翻倍 = 放大一级。 */
private const val PER_LOG_SPAN = 1.4427

/** 速度只看最后 100ms 的跨度变化。 */
private const val WINDOW_MS = 100L

/**
 * 等效时长：手指离开后继续缩放的「速度 × 时长」。
 *
 * 2026-12-12 调参记录：首版 120ms / 1.2 级 / 280ms 用户「太弱」→ 260ms / 2.5 级 / 400ms
 * 用户「太强」→ 现在 180ms / 1.8 级 / 340ms。别再往两头调。
 */
private const val TAU_MS = 180.0

/** 单次惯性最多再走多少级（Mapbox 上限 2.5 级的一半）。 */
private const val MAX_ZOOM = 1.8f

/** 低于这个增量就不启动惯性（避免站定时的微小抖动）。 */
private const val MIN_ZOOM = 0.05f
