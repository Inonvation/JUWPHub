package edu.jxslu.schedule.ui.ebike

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Point
import android.util.Log
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.animation.PathInterpolator
import android.view.ViewConfiguration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.AMapGestureListener
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.Circle
import com.amap.api.maps.model.CircleOptions
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.Polygon
import com.amap.api.maps.model.PolygonOptions
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.domain.BikeCluster
import edu.jxslu.schedule.domain.BikeNearby
import edu.jxslu.schedule.domain.GcjPoint
import edu.jxslu.schedule.domain.KvcxZones
import edu.jxslu.schedule.domain.NearbyBike
import edu.jxslu.schedule.ui.theme.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * 高德地图层（DESIGN §3.9 / §4.23，2026-11-17）。
 *
 * 与 [OsmMapView] **同一份参数契约**，调用方（[BikeMapHost]）二选一，切换时不用改页面。
 * 差异只有两处：
 * - 坐标：高德底图就是 GCJ-02，应用内部也是 GCJ-02，**整条显示基准转换链都不需要**
 *   （osmdroid 那套 `MapDatum` / `Gcj02.toWgs84` 只在天地图 HD 下用过）。
 * - 停手判定：高德给 `onCameraChangeFinish`（相机真的停住才回调），比 osmdroid 那个
 *   120ms 轮询准，也不再需要 [SettleWatcher]；程序性移动仍由 [CameraSuppressor] 吃掉。
 *
 * 标记全部走 `Marker` + 离屏位图（见 [AmapMarkerBitmaps]），围栏 / 禁停区 / 还车点范围走
 * `Polygon`，定位精度圈走 `Circle`（半径单位是米，比 osmdroid 那边折像素更准）。
 */
@Composable
internal fun AmapMapView(
    clusters: List<BikeCluster>,
    selectedKey: String?,
    bikes: List<NearbyBike> = emptyList(),
    byBike: Boolean = false,
    selectedBikeCarNum: String? = null,
    onBikeTap: (String) -> Unit = {},
    /**
     * 蓝点的实时位置流（2026-12-11）：与 [userHeadingFlow] 同一套模式，由本层自己收集。
     * 连续定位每 2 秒一条，当参数传会让页面整页重组（见 `BikeMapHost.userDotFlow`）。
     */
    userDotFlow: StateFlow<UserDot?>,
    userHeadingFlow: StateFlow<Float?>,
    rideLat: Double?,
    rideLng: Double?,
    highlightLat: Double? = null,
    highlightLng: Double? = null,
    highlightLabel: String? = null,
    /** 校区围栏画不画（见 [MapOverlayInputs.showCampusFence]，2026-11-18）。 */
    showCampusFence: Boolean = true,
    colors: BikeMarkerColors,
    camera: CameraRequest?,
    onCenterSettled: (Double, Double, Double) -> Unit,
    /**
     * 相机中心**每一帧**的回报（2026-12-12）：只更新"下一次查询该查哪儿"，不安排查询。
     *
     * 为什么需要：`onCameraChangeFinish` 是唯一安排查询的信号，但它可能因为各种原因
     * 一次都不来（手势被 SDK 吞、`position.target` 为 null）。这时 ViewModel 里的
     * `pendingLat/Lng` 会停在上一处，「刷新」按钮、定位、跟随补查全都查错地方——
     * 屏幕上就是"拖过去了，一刷新还是上一片，或者干脆空白"。
     * 中心点永远跟手之后，即使停手信号丢了，下一次查询用的也是**地图现在看着的那一片**。
     *
     * 高频（拖动时 30~60Hz），所以只许写几个普通变量：不能进 Compose 状态、不能打日志。
     */
    onCenterMoved: (Double, Double, Double) -> Unit = { _, _, _ -> },
    /**
     * 视口半对角线（米）：底图就绪时一次、之后每次相机停稳一次（**先于静默区判断**）。
     * 它是几何量，与"这次停手是不是用户动作"无关——进页那次定位是程序性移动，回调必被
     * [CameraSuppressor] 吃掉，不先回报的话整段会话都按 0 算（见 `BikeMapViewModel.onViewportMeasured`）。
     */
    onViewportMeasured: (Double) -> Unit = {},
    zones: KvcxZones,
    onClusterTap: (String) -> Unit,
    /** 点地图空白处（没有命中标记）：页面用来收起已展开的停车点卡。 */
    onBlankTap: () -> Unit = {},
    onRideTap: () -> Unit,
    onCameraApplied: (Long) -> Unit,
    onUserPan: () -> Unit = {},
    /**
     * SDK 拿不到底图（key 校验失败 / 网络不通 / 服务不可用）时回调一次，调用方据此整层
     * 回退 osmdroid 栅格。**判据是「[SDK_LOAD_TIMEOUT_MS] 内地图没加载完」**：
     * `MapsInitializer.initialize` 返回 void、key 校验又在服务端异步做，问不出结论，
     * 唯一可靠的信号就是 `onMapLoaded` 一直不来。
     */
    onSdkUnavailable: () -> Unit = {},
    /**
     * 建图中心（GCJ-02），null 回落到校区中心。
     *
     * 为什么要它（2026-11-17 用户报「进页面不会自动到我位置」）：页面每次进入都会新建地图，
     * 而「移到用户位置」是一次性的 camera 请求——它可能在 `locate()` 返回之前就被消费，
     * 也可能因为地图还没就绪被吞掉。把**上次已知位置**直接当建图中心，第一帧就落在人身上，
     * 不再依赖那次请求。只在创建时读一次，之后的变化走 camera 请求。
     *
     * 2026-11-19 起这份中心由 `BikeMapViewModel.initialViewport` 统一给出，**首屏查询用的
     * 也是同一个中心**——镜头落哪儿就查哪儿，两者不再各读一份。
     */
    initialCenter: GcjPoint? = null,
    /** 建图时的缩放；null 用默认级别。与 [initialCenter] 同源（`initialViewport.zoom`）。 */
    initialZoom: Double? = null,
    /**
     * 高德版权标识的底边距（px）。0 = 用 SDK 默认（钉在地图左下角）。
     *
     * 为什么需要它：底部面板会盖住地图下沿，而 logo 默认就在左下角——服务协议 4.10.7
     * 不允许遮挡版权声明。页面按「面板高度 + 底部常驻块」算好这个值传进来，把 logo 顶到
     * 面板上沿之上（2026-11-18）。
     *
     * **lambda 而不是 Int**（2026-12-11）：面板高度是拖动时的逐帧热值，组合期读它会把
     * `RideScreen` 拖回「每拖一帧重组整页」。这里用 `snapshotFlow` 按值订阅，读到新值才
     * 调一次 `setLogoBottomMargin`，拖动期间一次重组都不要。
     */
    logoBottomMarginPx: () -> Int = { 0 },
    /**
     * 地图被底部面板 + 常驻块盖住的高度（px）。视口半对角线要**扣掉这一段**再算
     * （2026-12-11）：`visibleRegion` 量的是整个 MapView，盖住的下半屏也算进去了，
     * 采样半径一直偏大 30~40%——放大后就成了"刷窗口外的车"的一部分成因。
     *
     * **lambda 而不是 Int**：它读面板高度，那个值是拖动时的逐帧热值。组合期算成 Int
     * 传下来 = 每拖一帧重组一次地图槽（与 [logoBottomMarginPx] 同一条纪律）。
     * 只在底图就绪 / 相机停稳时读一次，拖动期间不消费。
     */
    bottomInsetPx: () -> Int = { 0 },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val userHeading by userHeadingFlow.collectAsStateWithLifecycle()
    // 蓝点走独立流（2026-12-11）：罗盘 10Hz、定位 0.5Hz，两者都只重组这一层
    val userDot by userDotFlow.collectAsStateWithLifecycle()

    val settleCallback by rememberUpdatedState(onCenterSettled)
    val moveCallback by rememberUpdatedState(onCenterMoved)
    val viewportCallback by rememberUpdatedState(onViewportMeasured)
    val clusterTapCallback by rememberUpdatedState(onClusterTap)
    val bikeTapCallback by rememberUpdatedState(onBikeTap)
    val rideTapCallback by rememberUpdatedState(onRideTap)
    val appliedCallback by rememberUpdatedState(onCameraApplied)
    val panCallback by rememberUpdatedState(onUserPan)

    val suppressor = remember { CameraSuppressor() }
    // 用户拖动时把正在跑的逐帧缓动停掉（见 animateCameraEased）
    val interrupted = remember { AtomicBoolean(false) }
    val bitmaps = remember(density) { AmapMarkerBitmaps(density) }
    // 可见区底边距：下面 `remember { MapView(...) }` 里挂的回调要读最新值，而那个块只在
    // 首次组合执行一次——用委托（每次访问都读 State 的当前值），别在块里捕获首帧的 Int。
    val bottomInset by rememberUpdatedState(bottomInsetPx)

    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    val drawn = remember { DrawnOverlayInputs() }
    // 每次「相机停稳」+1。P 图标的避让要看当前缩放（见 AmapLayers.refreshSpotBadges），
    // 而缩放变化不一定带来新数据，所以得由停手事件单独驱动一次重算。
    var settleTick by remember { mutableStateOf(0) }

    // 底图真的画出来了才认为 SDK 可用（key 校验在服务端做，initialize 的返回值靠不住）。
    // 声明在 mapView 之前：监听要在 onCreate 之后、组合期内就挂上（见下）。
    var mapLoaded by remember { mutableStateOf(false) }

    // 高德 SDK 的 so 加载失败**不会从 `MapsInitializer.initialize` 冒出来**：SDK 自己在
    // `AeUtil.loadLib` 里 catch 掉 `UnsatisfiedLinkError`、只返回 false（拆包确认），
    // 崩点落在建 `MapView` / `onCreate` 这一步。16 KB 页设备上就是这样（`libAMapSDK_MAP`
    // 是 4 KB 对齐，2026-12-12 实测），兜不住就是进地图页直接崩。所以构造与 onCreate
    // 一起兜住，兜住后走上层同一条回退：报 onSdkUnavailable，页面换 osmdroid 栅格。
    val unavailableCallback by rememberUpdatedState(onSdkUnavailable)

    val mapView = remember {
        // 仍然用 MapView（SurfaceView）而不是 TextureMapView（2026-11-17 两次实测）：
        // TextureMapView 参与 Compose 合成、可以整层淡入，但全屏相机动画会掉帧——
        // 用户直接反馈「定位/回校区的移动不如以前顺」。闪屏改用「盖一层不透明占位」
        // 解决（见下面 mapLoaded 那段），SurfaceView 的动画流畅度留住。
        runCatching {
            MapView(context).apply {
                onCreate(null)
                // **onCreate 之后立刻挂「底图就绪」监听**（2026-11-18 修误回退）：它原本挂在
                // 组合结束后的 DisposableEffect 里，而 onCreate 在组合期就同步跑完了。瓦片命中
                // 内存缓存时底图可能很快就画好，回调抢在监听挂上之前发出 → 永远等不到
                // → 超时后误判「SDK 不可用」整层回退栅格。onMapLoaded 由渲染线程投回主线程，
                // 不可能在 onCreate 调用栈内送达，所以挂在这里既无竞态、也不用碰 onCreate 之前
                // 的 `map`（那时它是否可用取决于 SDK 实现，不赌）。
                map.setOnMapLoadedListener {
                    // 3D 楼块（2026-11-19 用户要求补回）：官方要求在 `onMapLoaded` 里设，早调会被
                    // 首帧渲染重置回默认。2026-11-18 为压拖动开销关过一版，用户随即报「楼没了」——
                    // 校园尺度下用户靠楼体辨认方位（「图书馆后面那排车桩」），这一层留着；
                    // 拖动开销靠关掉其余装饰层（见 trimBasemapLayers）来省。
                    runCatching { map.showBuildings(true) }
                        .onFailure { Log.w(TAG_MAP, "开启 3D 楼块失败", it) }
                    mapLoaded = true
                    // 首帧就回报一次视口：用户如果一直不拖地图，就再没有别的时机量它
                    // （进页那次定位的停稳回调会被静默区吃掉，见 onCameraChangeFinish）
                    // **放到下一帧**（2026-12-11）：onMapLoaded 刚触发时投影可能还没就绪，当场量
                    // 会拿到与相机无关的默认坐标（见 viewportHalfDiagonalMeters 的一致性校验）
                    post { viewportCallback(viewportHalfDiagonalMeters(this@apply, bottomInset())) }
                }
                map.uiSettings.apply {
                    isZoomControlsEnabled = false
                    isCompassEnabled = false
                    isScaleControlsEnabled = false
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = false
                }
                map.mapType = AMap.MAP_TYPE_NORMAL
                map.setMaxZoomLevel(MAX_ZOOM)
                map.setMinZoomLevel(MIN_ZOOM)
                // 底图上每帧都要重算、而这张图用不到的图层先关掉（见 trimBasemapLayers）
                map.trimBasemapLayers()
                map.moveCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(
                            initialCenter?.lat ?: BikeNearby.DEFAULT_CENTER_LAT,
                            initialCenter?.lng ?: BikeNearby.DEFAULT_CENTER_LNG,
                        ),
                        (initialZoom ?: BikeNearby.DEFAULT_ZOOM).toFloat(),
                    ),
                )
                map.setOnCameraChangeListener(object : AMap.OnCameraChangeListener {
                    override fun onCameraChange(position: CameraPosition?) {
                        // 只喂"下一次查哪儿"，不安排查询（见 [onCenterMoved]）
                        val target = position?.target ?: return
                        moveCallback(target.latitude, target.longitude, position.zoom.toDouble())
                    }

                    override fun onCameraChangeFinish(position: CameraPosition?) {
                        val target = position?.target ?: return
                        // 视口尺寸先回报（2026-11-21）：几何量，与"这次回调吃不吃"无关
                        val halfDiagonal = viewportHalfDiagonalMeters(this@apply, bottomInset())
                        viewportCallback(halfDiagonal)
                        // 程序性动画期间**不重算** P 图标避让（2026-12-12）：逐帧 `moveCamera`
                        // 时这个回调每帧都会来，旧版每帧 `settleTick += 1` → 每帧把几十个标记的
                        // 屏幕距离全算一遍，正好压在相机动画那几帧上。动画结束后由 camera
                        // effect 补一次（见 `settleTick += 1` 那行）。
                        if (suppressor.shouldSwallow(target.latitude, target.longitude)) return
                        settleTick += 1
                        settleCallback(target.latitude, target.longitude, position.zoom.toDouble())
                    }
                })
                // 只读不拦：返回 false，地图自己的手势照常处理（监听器在下面挂）
            }
        }.onFailure {
            Log.w(TAG_MAP, "高德 MapView 创建失败，回退 osmdroid 栅格", it)
        }.getOrNull()
    }
    if (mapView == null) {
        LaunchedEffect(Unit) { unavailableCallback() }
        return
    }
    val aMap = remember(mapView) { mapView.map }
    // logo 位置随面板高度变，所以不能只在建图时设一次。
    // **走 snapshotFlow 而不是 LaunchedEffect(key)**（2026-12-11）：面板高度是拖动的逐帧热值，
    // 当 key 用会每帧重启一次副作用、还得在组合期读一次值（那就是整页重组）。
    // 这里按值订阅，值变了才调一次 `setLogoBottomMargin`，拖动期间零重组。
    val logoMarginProvider by rememberUpdatedState(logoBottomMarginPx)
    LaunchedEffect(aMap) {
        snapshotFlow { logoMarginProvider() }
            .distinctUntilChanged()
            .collect { px ->
                if (px > 0) runCatching { aMap.uiSettings.setLogoBottomMargin(px) }
            }
    }
    /**
     * 用户接管地图：停掉程序性相机动画 + 清掉 [CameraSuppressor] 的静默区（2026-11-19）。
     *
     * **只在手指按下和程序性动画期间调**（2026-12-12，用户报「缩放或移动地图生硬」）：
     * `onScroll` 每帧都会回调，旧版在它里面无条件调 `stopAnimation()`——高德的惯性滑动
     * （fling）也是内部动画，拖动中被逐帧停掉，松手就立刻定住，看着像"拖不动"。现在：
     * 手指按下（ACTION_DOWN / POINTER_DOWN）停一次；`onScroll` 只在 [cameraAnimating] 为
     * true（程序性动画还没退出）时补停一次，动画结束后绝不再停。
     *
     * **缩放也要走这一步**（2026-12-11，修用户报「视角停到某块区域老是刷新不出来，
     * 放大缩小都没有」）：双指缩放不触发 `onScroll`，而缩放的 `onCameraChangeFinish`
     * 可能被静默区吃掉，之后没有回调，这一片就再也不查。
     *
     * 与退出跟随分开：[onUserPan] 才是"用户要看别处"的意思，缩放不退出跟随。
     */
    val stopCameraAnimation: () -> Unit = remember {
        {
            interrupted.set(true)
            aMap.stopAnimation()
            suppressor.clear()
        }
    }
    // true = 程序性相机动画正在跑。`onScroll` 只在这段时间里补停一次（见 [stopCameraAnimation]）：
    // 动画结束后用户松手的惯性滑行（fling）也是 SDK 的内部动画，不能再停
    val cameraAnimating = remember { AtomicBoolean(false) }

    // 惯性缩放（2026-12-12，用户要求「高德地图官方那种体验感」）：SDK 的双指缩放松手即停，
    // 这里用 [ScaleGestureDetector] **只观察**手势、不接管 SDK 的缩放本身，在 `onScaleEnd`
    // 按最后一段的缩放速度补一段衰减动画。思路取自高德官方 `android-gesture-zoom` demo
    // （ScaleGestureDetector + `CameraUpdateFactory.zoomBy(delta, focus)`）与 Mapbox 的
    // `MapGestureDetector`（onScaleEnd 按速度算 zoomAddition，再跑一段 scaleAnimator）。
    val scope = rememberCoroutineScope()
    val inertiaJob = remember { AtomicReference<Job?>(null) }
    val scaleDetector = remember(context, aMap) {
        ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                private var windowStartSpan = 0f
                private var windowStartAt = 0L
                private var lastSpan = 0f
                private var lastAt = 0L
                private var lastFocusX = 0f
                private var lastFocusY = 0f

                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    // 新手势开始先收掉上一段惯性：留到 onScaleEnd 再 cancel 的话，旧协程的
                    // finally 会把 `suppressor.moving` 清掉，正好踩在新惯性的 beginMove 后面
                    inertiaJob.getAndSet(null)?.cancel()
                    windowStartSpan = detector.currentSpan
                    windowStartAt = detector.eventTime
                    lastSpan = windowStartSpan
                    lastAt = windowStartAt
                    lastFocusX = detector.focusX
                    lastFocusY = detector.focusY
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    // 速度只看**最后一段**（[ZOOM_INERTIA_WINDOW_MS]）的跨度变化：整段手势可能
                    // 先张后合、平均速度接近零，而松手前那一下才是用户想让它继续的方向
                    if (detector.eventTime - windowStartAt > ZOOM_INERTIA_WINDOW_MS) {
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
                    // 跨度翻倍 = 放大一级（`ZOOM_PER_LOG_SPAN` 把 ln(跨度比) 折成级别差）
                    val zoomPerMs = ln((lastSpan / windowStartSpan).toDouble()) *
                        ZOOM_PER_LOG_SPAN / durationMs
                    val total = (zoomPerMs * ZOOM_INERTIA_TAU_MS)
                        .coerceIn(-MAX_INERTIA_ZOOM.toDouble(), MAX_INERTIA_ZOOM.toDouble())
                        .toFloat()
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            TAG_MAP,
                            "惯性缩放: ${"%.4f".format(zoomPerMs)} 级/ms × " +
                                "${durationMs}ms → ${"%.2f".format(total)} 级",
                        )
                    }
                    if (abs(total) < MIN_INERTIA_ZOOM) return
                    val focus = Point(lastFocusX.roundToInt(), lastFocusY.roundToInt())
                    // 上一段惯性已在 onScaleBegin 收掉，这里直接换成新的
                    inertiaJob.set(
                        scope.launch {
                            suppressor.beginMove()
                            try {
                                animateZoomBy(aMap, total, focus, ZOOM_INERTIA_MS)
                            } finally {
                                suppressor.endMove()
                                settleTick += 1
                                aMap.cameraPosition?.let {
                                    settleCallback(
                                        it.target.latitude,
                                        it.target.longitude,
                                        it.zoom.toDouble(),
                                    )
                                }
                            }
                        },
                    )
                }
            },
        ).apply {
            // 双击拖动缩放（quick scale）与手写笔缩放都不做：本页的双击是 SDK 的放大一级
            isQuickScaleEnabled = false
            isStylusScaleEnabled = false
        }
    }

    val onGestureStart: () -> Unit = remember {
        {
            // 手指落下立刻收掉惯性，别和手指抢
            inertiaJob.getAndSet(null)?.cancel()
            stopCameraAnimation()
        }
    }
    val touchTracker = remember {
        MapTouchTracker(
            touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
            // 按下就停：程序性动画在跑时，手指一落地图就不该再被它拽着走
            onGestureStart = onGestureStart,
            // 单指真的拖出 slop：退出自动跟随（缩放不退出，同 2026-10-19 口径）
            onPan = panCallback,
        )
    }
    // 最近一次触摸的屏幕坐标。高德的 `OnMarkerClickListener` 只给 Marker、不给手指位置，
    // 而「P 被点中时该不该转给它旁边的聚合圈」必须按**真实手指位置**判（2026-11-18）：
    // 拿 P 自己的坐标当手指位置会偏出半个图标，把旁边的数字也一起算进去。
    val lastTouch = remember { FloatArray(2) }
    // **手势必须挂在 SDK 的触摸回调上，别用 `mapView.setOnTouchListener`**（2026-11-19 修
    // 「走两步镜头就被拽回去」）：高德 `MapView` 是 FrameLayout，图面是它构造函数里 `addView`
    // 进来的子 View（`MapFragmentDelegateImp.onCreateView` 的返回值）。拖动事件先被子 View
    // 消费，而 `ViewGroup` 只有在没有子 View 接手时才走自己的 `onTouchEvent`——父级的
    // OnTouchListener **一次都收不到**。于是 `MapTouchTracker` 从不触发、`onUserPan` 从不回调，
    // 跟随一直开着，人每走 8 米（`FOLLOW_RECENTER_METERS`）镜头就平移一次，拖图也甩不掉。
    // 同一份坐标还喂着「P 被点中时按真实手指位置重算命中」（见 [AmapLayers.clickTargetAt]），
    // 那条也一起失效过（`lastTouch` 恒为 0,0）。
    DisposableEffect(aMap) {
        aMap.setOnMapTouchListener { event ->
            // 只观察双指跨度，不消费事件：SDK 自己的缩放手势照常处理（见 scaleDetector）
            scaleDetector.onTouchEvent(event)
            touchTracker.onTouch(event)
            if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                event.actionMasked == MotionEvent.ACTION_UP
            ) {
                lastTouch[0] = event.x
                lastTouch[1] = event.y
            }
        }
        // 第二路信号，**不是冗余**：SDK 转发触摸事件时先 `removeMessages(14)` 再投递最新一条
        // （`AMapDelegateImp.onTouchEvent`），手势里的 `ACTION_DOWN` / `ACTION_MOVE` 会被后到的
        // 事件挤掉，`MapTouchTracker` 那种"从 DOWN 攒 slop"的判据就可能整段手势都判不出来。
        // `onScroll` 由 SDK 的手势引擎在**真的把地图拖动**之后回调，与触摸流的疏密无关。
        aMap.setAMapGestureListener(object : AMapGestureListener {
            override fun onScroll(dx: Float, dy: Float) {
                // 兜底：SDK 吞掉 ACTION_DOWN 时，程序性动画期间也要让手指接管；
                // 动画结束后（`cameraAnimating == false`）绝不在这里停——那会掐掉松手后的
                // 惯性滑行（见 [stopCameraAnimation]）
                if (cameraAnimating.get()) stopCameraAnimation()
                panCallback()
            }

            override fun onDoubleTap(x: Float, y: Float) = Unit
            override fun onSingleTap(x: Float, y: Float) = Unit
            override fun onFling(dx: Float, dy: Float) = Unit
            override fun onLongPress(x: Float, y: Float) = Unit
            override fun onDown(x: Float, y: Float) = Unit
            override fun onUp(x: Float, y: Float) = Unit
            override fun onMapStable() = Unit
        })
        onDispose {
            aMap.setOnMapTouchListener(null)
            aMap.setAMapGestureListener(null)
        }
    }
    val layers = remember(aMap, bitmaps, density) { AmapLayers(aMap, bitmaps, density) }
    // 相机停稳后重算 P 图标的避让（见 AmapLayers.refreshSpotBadges）
    LaunchedEffect(layers, settleTick) {
        if (settleTick > 0) layers.refreshSpotBadges()
    }

    // 「底图就绪」监听在 mapView 的 remember 里挂（见上），这里只负责走的时候摘掉。
    DisposableEffect(aMap) {
        onDispose { aMap.setOnMapLoadedListener(null) }
    }
    LaunchedEffect(aMap) {
        delay(SDK_LOAD_TIMEOUT_MS)
        if (!mapLoaded) unavailableCallback()
    }

    // 首帧之前盖一层不透明占位（2026-11-17 第二次修「进页面闪白/闪黑」）。
    //
    // MapView 是 SurfaceView，首帧之前那块是它自己的底色：高德这里偏白，主题深色下看着
    // 就是一记白闪；把地图整层调透明又变成「一记黑闪」（占位换成页面底色，一样是跳变）。
    // 现在改成：地图正常不透明，**上面盖一块和页面同色的占位**，底图真出来了再淡出——
    // 用户看到的是「地图区在加载」，不是「闪了一下」。
    val placeholderVisible by animateFloatAsState(
        targetValue = if (mapLoaded) 0f else 1f,
        animationSpec = Motion.state(),
        label = "amapPlaceholder",
    )

    // **这一层不自己移动镜头**（2026-11-19 删掉了「定位一回来就 moveCamera 到人身上」那段）。
    // 建图中心由 [initialCenter] 给定（与首屏查询中心同源，见 `BikeMapViewModel.initialViewport`），
    // 之后所有镜头移动都走 ViewModel 的 `camera` 请求——只有一处能动镜头，数据才跟得上。
    // 旧版这里是第二处：镜头到了人身上、查询中心还停在上一片，用户看到的就是「刚进页面
    // 没有停车点也没有车」（2026-11-19 报）。

    // 点标记：按 Marker 上挂的 payload 分派，不依赖任何绘制顺序
    DisposableEffect(aMap, layers) {
        aMap.setOnMarkerClickListener { marker ->
            val payload = marker.`object` as? MarkerPayload
            if (payload != null) {
                dispatchTap(payload, clusterTapCallback, bikeTapCallback, rideTapCallback)
                true
            } else {
                // 没有载荷的标记（还车点「P」/ 选中圈 / 高亮 chip）**不接点击**，与 osmdroid
                // 那条路径同口径——`BikeMarkerOverlay.onSingleTapConfirmed` 的注释写得很清楚：
                // 「P」常和聚合圈压在一起，接点击只会挡着选车（用户 2026-09-29 报过，2026-11-18
                // 又提了一次）。高德没有「这个 Marker 不参与命中」的开关，所以自己按**手指真实
                // 位置**重算一遍命中：只有图标真的盖住手指的那个可点标记才算命中。
                //
                // **别用宽松半径**（第一版用过 24dp）：P 与聚合圈通常只隔十几 dp，宽半径会把
                // "点了个 P"变成"打开了旁边的数字"，用户看到的就是「停车点还是能点」。
                val target = layers.clickTargetAt(lastTouch[0], lastTouch[1])
                if (target != null) {
                    dispatchTap(target, clusterTapCallback, bikeTapCallback, rideTapCallback)
                }
                // 一律消费：P 上的一下什么都不该发生，也别让 SDK 再走它自己的默认动作
                true
            }
        }
        onDispose { aMap.setOnMarkerClickListener(null) }
    }

    // 点地图空白处（2026-12-11 用户要求）：页面据此收起已展开的停车点卡。
    // 高德对「点了标记」不会再补一个 onMapClick，所以这里天然只接空白处；
    // 反过来，标记监听里那条「一律消费」也保证了点「P」不算空白。
    val blankTapCallback by rememberUpdatedState(onBlankTap)
    DisposableEffect(aMap) {
        aMap.setOnMapClickListener { blankTapCallback() }
        onDispose { aMap.setOnMapClickListener(null) }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { mapSize = it },
            update = {
            val inputs = MapOverlayInputs(
                colors = colors,
                clusters = clusters,
                selectedKey = selectedKey,
                userPoint = userDot?.let { GcjPoint(it.lat, it.lng) },
                userAccuracyMeters = userDot?.accuracyMeters ?: 0f,
                userHeading = userHeading,
                ridePoint = if (rideLat != null && rideLng != null) {
                    GcjPoint(rideLat, rideLng)
                } else {
                    null
                },
                highlightPoint = if (highlightLat != null && highlightLng != null) {
                    GcjPoint(highlightLat, highlightLng)
                } else {
                    null
                },
                highlightLabel = highlightLabel,
                zones = zones,
                bikes = bikes,
                byBike = byBike,
                selectedBikeCarNum = selectedBikeCarNum,
                showCampusFence = showCampusFence,
            )
            // 只比「静态图层」那一份：蓝点 / 精度 / 朝向不进这份比对（2026-11-17）。
            // 罗盘 10Hz 更新，把它们算进来会每 100ms 全量重建一次标记（几十个 remove + add），
            // 拖动与相机动画都会卡——蓝点由下面的 updateUser 单独增量更新。
            val static = inputs.copy(
                userPoint = null,
                userHeading = null,
                userAccuracyMeters = 0f,
            )
            if (mapLoaded) {
                if (drawn.value != static) {
                    layers.rebuild(inputs)
                    drawn.value = static
                }
                // 蓝点单独更新：罗盘 10Hz 跳动不该触发整层重建
                layers.updateUser(
                    inputs.userPoint,
                    inputs.userAccuracyMeters,
                    userHeading,
                    colors,
                )
            } else {
                // 底图还没画出第一帧：先不落标记（此刻 add 上去的标记也看不见），
                // 也不记「已画」——`mapLoaded` 翻转会让这一轮重组再跑一遍，那时一次画齐。
                // 蓝点同理：这段窗口里别把 `lastUserKey` 记成"已画"，否则底图出来后
                // 站定不动的用户要等下一条定位读数才有蓝点。
                drawn.value = null
            }
            },
        )

        // 中心浮标：钉在地图视图正中，随整幅平移一起走（与 osmdroid 版同一套几何）
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCenterPin(colors, density)
        }

        // 加载占位：盖在地图之上（SurfaceView 在窗口之下，不透明内容能盖住），底图出来才淡出。
        // 底色取**高德底图在校区尺度的主色**（#A4D5A9，从实机截图里采的），不是主题深色：
        // 深色底看着就是「黑屏加载中」，一秒钟后突然变亮，反而更刺眼；用底图自己的绿色打底，
        // 淡入时几乎看不出切换。深色主题下也一样——地图本身就是浅色的。
        if (placeholderVisible > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(placeholderVisible)
                    .background(ComposeColor(AMAP_PLACEHOLDER_COLOR)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "地图加载中…",
                    style = MaterialTheme.typography.labelMedium,
                    color = ComposeColor(0x8A4A5A4C),
                )
            }
        }
    }

    // 地图生命周期跟着**宿主窗口**走，不再只跟组合走（2026-11-18）。
    //
    // 原来只有 onResume/onPause/onDestroy 三个调用挂在 DisposableEffect 上：组合不销毁
    // 就不会 onPause，于是 App 切后台、被别的 Activity 盖住时，AMap 的渲染线程和瓦片请求
    // 照旧跑（真机上表现为后台继续掉电、发热）。现在监听宿主生命周期：进后台就 onPause，
    // 回前台再 onResume。组合销毁时（离开骑行页）仍然 onPause + onDestroy 彻底释放。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(mapView, lifecycleOwner) {
        mapView.onResume()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(camera?.nonce, mapSize, mapLoaded) {
        val request = camera ?: return@LaunchedEffect
        if (mapSize.width == 0 || mapSize.height == 0) return@LaunchedEffect
        // **底图还没画出来时不要动相机**（2026-11-17 用户报「进页不跟到我的位置」）：
        // 高德在首帧渲染时会把相机重置回创建那一刻的位置，早发的 moveCamera 会被直接吞掉，
        // 而请求已经被消费——表现就是进页面停在校园中心、不再跟到人。等 onMapLoaded 之后
        // 再来（mapLoaded 在 key 里，翻转时会重跑这个 effect）。
        if (!mapLoaded) return@LaunchedEffect
        val target = LatLng(request.lat, request.lng)
        val zoom = request.zoom
            ?.coerceIn(MIN_ZOOM.toDouble(), MAX_ZOOM.toDouble())
            ?.toFloat()
        suppressor.aim(request.lat, request.lng)
        // 逐帧 `moveCamera` 期间每一帧都可能补一次 `onCameraChangeFinish`：整段动画算"程序性
        // 在跑"，一律吞掉（精确到帧，见 CameraSuppressor.beginMove）。用 finally 兜住取消 /
        // 异常：标志位挂住会让之后所有停手都上报不了
        suppressor.beginMove()
        try {
            if (!request.animated) {
                aMap.moveCamera(
                    if (zoom != null) {
                        CameraUpdateFactory.newLatLngZoom(target, zoom)
                    } else {
                        CameraUpdateFactory.newLatLng(target)
                    },
                )
            } else {
                // 逐帧缓动（2026-11-17 起；2026-12-12 改时长与曲线）。
                // 高德自带的 animateCamera 只有线性插值，这里自己按帧推进。
                // 时长按距离分档、曲线起步快收尾缓（见 [animateCameraEased]）。
                val targetZoom = zoom ?: aMap.cameraPosition?.zoom ?: BikeNearby.DEFAULT_ZOOM.toFloat()
                interrupted.set(false)
                cameraAnimating.set(true)
                try {
                    animateCameraEased(aMap, target, targetZoom, interrupted)
                } finally {
                    // 动画结束 / 被手指打断：之后 `onScroll` 不再停动画，惯性滑行才能走完
                    cameraAnimating.set(false)
                }
            }
        } finally {
            suppressor.endMove()
        }
        appliedCallback(request.nonce)
        // 程序性移动结束后补一次 P 图标避让重算：动画期间 `onCameraChangeFinish` 每帧都会来，
        // 但那段被静默区吞掉了（见 onCameraChangeFinish），缩放变化没人处理
        settleTick += 1
    }
}

/**
 * 带缓动的相机动画：逐帧 `moveCamera`，位移与缩放共用同一个缓动进度。
 *
 * 为什么不用 SDK 自带的：`animateCamera(update, duration, cb)` 只有线性插值这一个档，
 * 长距离移动看着像「匀速平移」，用户直接反馈「死板」。
 *
 * 时长按**实际要走多远 + 缩放变化**分档（[cameraAnimDurationMs]），不再固定 1000 / 400
 * （2026-12-12）：点一辆 40 米外的车不该滑满一秒，2 公里外点「回到校区」也不该显得赶。
 *
 * 曲线用 `PathInterpolator(0.4, 0, 0.2, 1)`（= FastOutSlowIn）：起步快、收尾稳。
 * osmdroid 那条回退路径的 `animateTo` 只吃时长、插值固定 `AccelerateDecelerate`，
 * 两边曲线略有差异，主路径优先。
 *
 * 三个细节：
 * - 用 `withFrameMillis` 对齐屏幕帧，不自己 sleep，掉帧时不会追帧；
 * - 每帧算的是**绝对**插值（`start + (end-start)*e`），不是累加，不会漂移；
 * - [interrupted] 被用户拖动置位时立刻停手，别和手指抢。
 */
private suspend fun animateCameraEased(
    aMap: AMap,
    target: LatLng,
    targetZoom: Float,
    interrupted: AtomicBoolean,
) {
    val start = aMap.cameraPosition
    if (start == null) {
        aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(target, targetZoom))
        return
    }
    val startLat = start.target.latitude
    val startLng = start.target.longitude
    val startZoom = start.zoom
    val durationMs = cameraAnimDurationMs(
        distanceMeters = BikeNearby.distanceMeters(startLat, startLng, target.latitude, target.longitude),
        zoomDelta = abs(targetZoom - startZoom),
    )
    val interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    val begin = withFrameMillis { it }
    while (!interrupted.get()) {
        val now = withFrameMillis { it }
        val t = ((now - begin).toFloat() / durationMs).coerceIn(0f, 1f)
        val eased = interpolator.getInterpolation(t)
        aMap.moveCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(
                    startLat + (target.latitude - startLat) * eased,
                    startLng + (target.longitude - startLng) * eased,
                ),
                startZoom + (targetZoom - startZoom) * eased,
            ),
        )
        if (t >= 1f) break
    }
    // 收尾落到精确目标：浮点累加会留几厘米误差，最后一帧直接给定值
    if (!interrupted.get()) {
        aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(target, targetZoom))
    }
}

/**
 * 逐帧缩放：围绕屏幕焦点把缩放级别推进 `totalDelta` 级，收尾渐缓。
 *
 * 惯性缩放用（2026-12-12）。必须用 `CameraUpdateFactory.zoomBy(step, focus)` 而不是
 * `zoomTo`：前者以焦点为锚点，手指下面那块地图不会漂；后者以视图中心缩放，捏合时
 * 画面会往中心"拽"。
 */
private suspend fun animateZoomBy(
    aMap: AMap,
    totalDelta: Float,
    focus: Point,
    durationMs: Long,
) {
    var applied = 0f
    val begin = withFrameMillis { it }
    while (true) {
        val now = withFrameMillis { it }
        val t = ((now - begin).toFloat() / durationMs).coerceIn(0f, 1f)
        // 1 - (1-t)^2：起步最快、收尾渐缓，与松手后继续滑行的惯性一致
        val eased = 1f - (1f - t) * (1f - t)
        val target = totalDelta * eased
        val step = target - applied
        if (abs(step) > 1e-4f) {
            aMap.moveCamera(CameraUpdateFactory.zoomBy(step, focus))
            applied = target
        }
        if (t >= 1f) break
    }
}

/** 标记上挂的点击载荷。 */
private sealed interface MarkerPayload {
    data class Cluster(val key: String) : MarkerPayload
    data class Bike(val carNum: String) : MarkerPayload
    data object Ride : MarkerPayload
}

/** 把一次点击按载荷分派给页面（点击监听与「P 转给邻近目标」两条路共用）。 */
private fun dispatchTap(
    payload: MarkerPayload,
    onCluster: (String) -> Unit,
    onBike: (String) -> Unit,
    onRide: () -> Unit,
) {
    when (payload) {
        is MarkerPayload.Cluster -> onCluster(payload.key)
        is MarkerPayload.Bike -> onBike(payload.carNum)
        MarkerPayload.Ride -> onRide()
    }
}

/**
 * 关掉底图上**每帧都要重算、而这张图用不到**的图层（2026-11-18 用户报「拖动卡顿」）。
 *
 * 高德 3D 底图是矢量渲染：拖动时每帧都要重新走一遍几何装配与标注排版，图层越多越贵。
 * 这里关的都是纯装饰层，关掉不改变「哪条路、哪个地名、哪辆车」这些用户真要读的信息：
 * - 室内图：3D SDK 默认就关，显式写一次防上游改默认值；
 * - 路面方向箭头、施工路段：行车导航用的，我们只有校园内步行尺度；
 * - 导航类标注：同上；
 * - POI 触摸命中：我们只点自己的 Marker，不需要 SDK 再维护一份 POI 命中索引。
 *
 * **3D 楼块不在这里**（2026-11-19 用户要求保留楼体）：官方要求在 `onMapLoaded` 之后调，
 * 见 [AmapMapView] 里那个监听器；早调会被首帧重置。
 * 每项单独 `runCatching`：某个开关在别的 SDK 版本上没了，不该把其余几项一起带走。
 */
private fun AMap.trimBasemapLayers() {
    runCatching { showIndoorMap(false) }
        .onFailure { Log.w(TAG_MAP, "关闭室内图失败", it) }
    runCatching { setRoadArrowEnable(false) }
        .onFailure { Log.w(TAG_MAP, "关闭路面箭头失败", it) }
    runCatching { setConstructingRoadEnable(false) }
        .onFailure { Log.w(TAG_MAP, "关闭施工路段失败", it) }
    runCatching { setNaviLabelEnable(false, 0, 0) }
        .onFailure { Log.w(TAG_MAP, "关闭导航标注失败", it) }
    runCatching { setTouchPoiEnable(false) }
        .onFailure { Log.w(TAG_MAP, "关闭 POI 触摸命中失败", it) }
    runCatching { setRenderFps(AMAP_RENDER_FPS) }
        .onFailure { Log.w(TAG_MAP, "设置渲染帧率失败", it) }
}

/** 地图加载占位的底色：高德底图在校区尺度的主色（实机截图采样）。 */
private const val AMAP_PLACEHOLDER_COLOR = 0xFFA4D5A9

/** 日志 tag：与 [AmapMapView] 里其余几处保持一致。 */
private const val TAG_MAP = "BikeMapAmap"

/**
 * 底图渲染循环的目标帧率。
 *
 * **60 就是 SDK 默认值，写在这里只是把 A/B 开关摆到明面上**：设备拖动时如果稳定在
 * 40 帧上下、帧时间忽长忽短，把这里改成 45 或 30 往往观感更稳（稳定的 30 比抖动的 45
 * 看着顺），代价是整体更"慢"。没有真机对比之前不要凭感觉改。
 */
private const val AMAP_RENDER_FPS = 60

/** 高德相机允许的级别：官方矢量底图到 20 级，超过没有更多细节。 */
private const val MAX_ZOOM = 20f
private const val MIN_ZOOM = 3f

/**
 * 惯性缩放的参数（2026-12-12）。
 *
 * 速度 = 最后 [ZOOM_INERTIA_WINDOW_MS] 的「跨度对数 / 时长」；[ZOOM_INERTIA_TAU_MS]
 * 相当于手指离开后继续缩放的等效时长，[MAX_INERTIA_ZOOM] 是单次惯性最多再走多少级。
 * 上限取 Mapbox `MapGestureDetector` 的 `MAX_ABSOLUTE_SCALE_VELOCITY_CHANGE`（2.5 级）的一半。
 * 2026-12-12 调参记录：首版 120ms / 1.2 级 / 280ms → 用户「太弱」；260ms / 2.5 级 / 400ms
 * → 用户「太强」；现在取中间档 180ms / 1.8 级 / 340ms。
 */
private const val ZOOM_PER_LOG_SPAN = 1.4427 // 1 / ln(2)：两指跨度翻倍 = 1 级
private const val ZOOM_INERTIA_WINDOW_MS = 100L
private const val ZOOM_INERTIA_TAU_MS = 180.0
private const val MAX_INERTIA_ZOOM = 1.8f
private const val MIN_INERTIA_ZOOM = 0.05f
private const val ZOOM_INERTIA_MS = 340L

/**
 * 等底图首帧的上限：超过就认定 key / 服务不可用，整层回退栅格。
 *
 * 2026-11-19 从 10 秒收到 **5 秒**（用户口径：key 失效时盯着绿色占位太久）：`initialize`
 * 对失效 key 仍返回 true，唯一可靠信号就是 `onMapLoaded` 一直不来，等下去只是白等。
 * 代价是网络极慢时可能误降级（本次会话用栅格），下次冷启动会重新试官方 SDK。
 */
private const val SDK_LOAD_TIMEOUT_MS = 5_000L

/**
 * 图层的增删（2026-11-17；2026-11-18 由「全清 + 全画」改成按 key 复用）。
 *
 * 为什么不再整层重建：数据每次刷新都要 remove 掉几十上百个 Marker 再重新 add
 * （「按车辆」模式最多 150 个），高德那边每个都要新建对象、生成纹理，刷新时肉眼能看出顿一下。
 * 现在同一辆车 / 同一个停车点始终复用同一个 Marker，只改 position / icon / zIndex；
 * 只有「这批数据里不再出现的 key」才 remove。
 *
 * 多边形（围栏 / 禁停区 / 还车点范围）按 [PolygonsKey] 指纹整段跳过：这三层几乎不变，
 * 而聚合圈随每次拖动停手刷新，原来每刷一次都要 remove + add 一遍全部多边形（每个都要重新
 * 上传顶点）。要改这几层时记得把新输入加进指纹，否则画面不会动。
 *
 * 蓝点与精度圈**不进这层**，它们随罗盘 10Hz 更新，单独走 [updateUser]。
 */
private class AmapLayers(
    private val aMap: AMap,
    private val bitmaps: AmapMarkerBitmaps,
    private val density: Float,
) {

    private val polygons = mutableListOf<Polygon>()

    /** key → Marker。key 带类型前缀，见 [rebuild] 里的调用点。 */
    private val markers = LinkedHashMap<String, Marker>()

    /**
     * key → 上一次真正设上去的位图。**图标没换就别再 `setIcon`**（2026-11-18）：
     * 每次刷新都重设一遍，SDK 要重新绑一次纹理，而绝大多数标记的图标根本没变。
     */
    private val icons = HashMap<String, Bitmap>()

    /**
     * 上一次画上去的多边形输入（围栏 / 禁停区 / 还车点范围 + 六个颜色）。
     *
     * 为什么记它：聚合圈随每次拖动停手刷新，而这三层几乎不变。原来每次刷新都
     * `remove` + `add` 一遍全部多边形（每个都要重新上传顶点），是白花的时间。
     */
    private var polygonsKey: PolygonsKey? = null

    /**
     * 位图 → descriptor。`BitmapDescriptorFactory.fromBitmap` 每次都会新建一个对象，
     * 原来每个 Marker 每次重建都调一次；位图本身是缓存的，descriptor 也该跟着缓存。
     */
    private val descriptors = HashMap<Bitmap, BitmapDescriptor>()

    private var userMarker: Marker? = null
    private var accuracyCircle: Circle? = null

    /** 上一次写进蓝点图层的输入（见 [updateUser] 的短路）。 */
    private var lastUserKey: String? = null

    fun rebuild(inputs: MapOverlayInputs) {
        val colors = inputs.colors
        drawPolygons(inputs, colors)

        val live = HashSet<String>()

        /**
         * 按 key 落一个 Marker：已存在就改，不存在才建。
         *
         * [payload] 决定点击时走哪条路（见 `MarkerPayload`），变了才 `setObject`。
         * **每一项都先比再写**：值没变就不碰，SDK 才不会为一次刷新重排整个标记表。
         */
        fun marker(
            key: String,
            lat: Double,
            lng: Double,
            icon: Bitmap,
            zIndex: Float,
            payload: MarkerPayload? = null,
            anchorY: Float = 0.5f,
            /**
             * 删掉重建（2026-12-12）。
             *
             * 高德的绘制顺序跟"标记加入那一刻"绑：复用已有标记只改 `zIndex` 不会重排，
             * 于是"选中那辆"在刷新后会被这一轮新建的邻居盖回去（用户报「刷新后又顶到下层」）。
             * 每轮重建它一个，代价是一删一加，换来"永远最后加入"。
             */
            recreate: Boolean = false,
        ) {
            live += key
            if (recreate) {
                markers.remove(key)?.remove()
                icons.remove(key)
            }
            val position = LatLng(lat, lng)
            val existing = markers[key]
            if (existing == null) {
                val created = aMap.addMarker(
                    MarkerOptions()
                        .position(position)
                        .icon(descriptorFor(icon))
                        .anchor(0.5f, anchorY)
                        .zIndex(zIndex),
                )
                if (created != null) {
                    // 再显式设一次 zIndex：`MarkerOptions.zIndex` 在某些版本上不生效，
                    // 补一次没有成本（2026-11-18 用户报「P 图标遮住车辆数量图标」时的兜底）
                    created.zIndex = zIndex
                    created.setObject(payload)
                    markers[key] = created
                    icons[key] = icon
                }
            } else {
                if (existing.position != position) existing.position = position
                if (icons[key] !== icon) {
                    existing.setIcon(descriptorFor(icon))
                    icons[key] = icon
                }
                if (existing.zIndex != zIndex) existing.zIndex = zIndex
                if (existing.`object` != payload) existing.setObject(payload)
            }
        }

        inputs.zones.parkSpots.forEachIndexed { index, spot ->
            // 还车点没有稳定 id，用下标做 key：同一次查询里顺序固定，够用
            marker(
                key = "spot:$index",
                lat = spot.lat,
                lng = spot.lng,
                icon = bitmaps.spotBadge(colors),
                zIndex = Z_SPOT_BADGE,
            )
        }
        // 车辆：聚合圈 / 逐辆图标
        if (inputs.byBike) {
            val selected = inputs.selectedBikeCarNum
            inputs.bikes.forEach { bike ->
                // 选中那辆**不在这里画**：它要单独一层（见下），而 `marker()` 复用已有标记时
                // 只改 `zIndex` 属性——高德不会为已添加的标记重排绘制顺序，抬不上去。
                // 必须换一个 key 新建，层级在创建那一刻定死。
                if (bike.carNum == selected) return@forEach
                marker(
                    key = "bike:" + bike.carNum,
                    lat = bike.lat,
                    lng = bike.lng,
                    icon = bitmaps.bike(bike, colors),
                    zIndex = Z_BIKE,
                    payload = MarkerPayload.Bike(bike.carNum),
                )
            }
            // 选中那辆：图标 + 描边**在同一张位图里**、走 `Z_BIKE_SELECTED`（2026-12-12）。
            //
            // 为什么必须是**独立的位图**（[AmapMarkerBitmaps.bikeSelected] 而不是普通车标 +
            // 外圈）：高德按 `BitmapDescriptor` 分批绘制，而 `descriptorFor` 按位图缓存
            // ——所有可用车共用同一个描述符，同一批里的 zIndex 排不开（真机两轮验证：
            // 外圈能置顶、车标本体永远被邻居盖住）。换一张位图 = 换一个描述符 = 单独一批，
            // 层级才真的生效。
            inputs.bikes.firstOrNull { it.carNum == selected }?.let { bike ->
                marker(
                    key = "bikeSel:" + bike.carNum,
                    lat = bike.lat,
                    lng = bike.lng,
                    icon = bitmaps.bikeSelected(bike, colors),
                    zIndex = Z_BIKE_SELECTED,
                    payload = MarkerPayload.Bike(bike.carNum),
                    // 每轮重建：刷新后新建的邻居会把复用的旧标记压回去（见 recreate 的注释）
                    recreate = true,
                )
            }
        } else {
            inputs.clusters.forEach { cluster ->
                marker(
                    key = "cluster:" + cluster.key,
                    lat = cluster.lat,
                    lng = cluster.lng,
                    icon = bitmaps.cluster(cluster, cluster.key == inputs.selectedKey, colors),
                    zIndex = Z_BIKE,
                    payload = MarkerPayload.Cluster(cluster.key),
                )
            }
        }
        // 识别高亮：画在车标之上、我的车之下
        inputs.highlightPoint?.let { point ->
            marker(
                key = "hl",
                lat = point.lat,
                lng = point.lng,
                icon = bitmaps.highlight(inputs.highlightLabel, colors),
                zIndex = Z_HIGHLIGHT,
                anchorY = bitmaps.highlightAnchorY(inputs.highlightLabel),
            )
        }
        // 当前用车
        inputs.ridePoint?.let { point ->
            marker(
                key = "ride",
                lat = point.lat,
                lng = point.lng,
                icon = bitmaps.ride(colors),
                zIndex = Z_RIDE,
                payload = MarkerPayload.Ride,
            )
        }

        // 这批数据里不再出现的，才真的删掉
        markers.keys.filter { it !in live }.forEach { stale ->
            markers.remove(stale)?.remove()
            icons.remove(stale)
        }
        refreshSpotBadges()
    }

    /**
     * 围栏 / 禁停区 / 还车点范围三层多边形。**输入没变就整段跳过**（见 [polygonsKey]）。
     *
     * 顺序（也是 zIndex）：围栏在最底层（背景信息，盖住任何一辆车都是本末倒置），
     * 禁停区其次，还车点范围在车辆之下——与官方 zIndex 同序（服务区 < 禁停 < 还车点 < 车）。
     */
    private fun drawPolygons(inputs: MapOverlayInputs, colors: BikeMarkerColors) {
        val key = PolygonsKey(
            fence = inputs.showCampusFence && BikeNearby.CAMPUS_FENCE.size >= 3,
            nogo = inputs.zones.nogoZones,
            spots = inputs.zones.parkSpots.map { it.outline },
            fills = listOf(
                colors.fenceFill,
                colors.fenceStroke,
                colors.nogoFill,
                colors.nogoStroke,
                colors.spotFill,
                colors.spotStroke,
            ),
        )
        if (key == polygonsKey) return
        polygons.forEach { it.remove() }
        polygons.clear()

        // 「只看本校」关掉时不画（2026-11-18 用户要求：连校区描边一起隐藏）
        if (key.fence) {
            addPolygon(BikeNearby.CAMPUS_FENCE, colors.fenceFill, colors.fenceStroke, 2f, Z_FENCE)
        }
        inputs.zones.nogoZones.forEach { outline ->
            if (outline.size >= 3) {
                addPolygon(outline, colors.nogoFill, colors.nogoStroke, 1f, Z_NOGO)
            }
        }
        inputs.zones.parkSpots.forEach { spot ->
            if (spot.outline.size >= 3) {
                addPolygon(spot.outline, colors.spotFill, colors.spotStroke, 1.5f, Z_SPOT)
            }
        }
        polygonsKey = key
    }

    /**
     * 「P」还车点图标避让（2026-11-18 用户报「点击后 P 图标遮住车辆数量图标」）。
     *
     * 数字才是用户要找的东西，P 只是背景提示：P 与聚合圈 / 车标挤在一起时把 P 收起来。
     * 判据是**屏幕距离**（跟着缩放走），不是经纬度——同一对标记在 z16 和 z19 下的间距差十倍。
     *
     * 由 [rebuild] 与「相机停稳」两处驱动：数据没变但缩放变了，重叠关系也会变。
     * 顺带把被收起的 P 从命中测试里一起摘掉（`isVisible=false` 的 Marker 不会被点到）。
     */
    fun refreshSpotBadges() {
        if (markers.isEmpty()) return
        val projection = runCatching { aMap.projection }.getOrNull() ?: return
        val suppressPx = SPOT_BADGE_SUPPRESS_DP * density
        val occupied = ArrayList<Point>(markers.size)
        markers.forEach { (key, marker) ->
            if (key.startsWith(SPOT_KEY_PREFIX)) return@forEach
            // 只有「可点」的标记才值得让位：选中圈 / 高亮 chip 也是装饰
            if (marker.`object` !is MarkerPayload) return@forEach
            val point = runCatching { projection.toScreenLocation(marker.position) }.getOrNull()
                ?: return@forEach
            occupied += point
        }
        markers.forEach { (key, marker) ->
            if (!key.startsWith(SPOT_KEY_PREFIX)) return@forEach
            val point = runCatching { projection.toScreenLocation(marker.position) }.getOrNull()
                ?: return@forEach
            val covered = occupied.any {
                hypot((it.x - point.x).toFloat(), (it.y - point.y).toFloat()) <= suppressPx
            }
            if (marker.isVisible == covered) marker.isVisible = !covered
        }
    }

    /**
     * 蓝点 / 精度圈：只在位置、精度或朝向变化时动，不进整层重建。
     * 朝向用 `rotateAngle` 转整张位图——圆点与光晕旋转对称，肉眼只看到箭头在转。
     */
    fun updateUser(point: GcjPoint?, accuracyMeters: Float, heading: Float?, colors: BikeMarkerColors) {
        if (point == null) {
            if (userMarker != null || accuracyCircle != null) {
                userMarker?.remove()
                userMarker = null
                accuracyCircle?.remove()
                accuracyCircle = null
                lastUserKey = null
            }
            return
        }
        // 这层每次重组都会被调到（罗盘 10Hz）：值没变就什么都不做，别让高德每帧重排标记
        val key = "${point.lat},${point.lng},$accuracyMeters,${heading ?: -1f},${colors.userDot}"
        if (key == lastUserKey) return
        lastUserKey = key

        val latLng = LatLng(point.lat, point.lng)
        val marker = userMarker ?: aMap.addMarker(
            MarkerOptions()
                .position(latLng)
                .icon(descriptorFor(bitmaps.user(colors)))
                .anchor(0.5f, 0.5f)
                .zIndex(Z_USER),
        ).also { userMarker = it }
        marker.position = latLng
        // 罗盘方位角 0 = 正北、顺时针；位图里的箭头画成朝上（正北），所以直接转同一角度。
        // **别写成负号**：那会让箭头指反（2026-11-17 复核 `drawHeadingArrow` 的 `canvas.rotate` 口径）
        marker.rotateAngle = heading ?: 0f

        // 精度圈：半径就是米，不必像 osmdroid 那样投影两个点折算
        if (accuracyMeters > 0f) {
            val circle = accuracyCircle ?: aMap.addCircle(
                CircleOptions()
                    .center(latLng)
                    .radius(accuracyMeters.toDouble())
                    .fillColor(withAlpha(colors.userHalo, 0.45f))
                    .strokeColor(withAlpha(colors.userHalo, 1.1f))
                    .strokeWidth(1f)
                    .zIndex(Z_ACCURACY),
            ).also { accuracyCircle = it }
            circle.center = latLng
            circle.radius = accuracyMeters.toDouble()
        } else {
            accuracyCircle?.remove()
            accuracyCircle = null
        }
    }

    private fun descriptorFor(bitmap: Bitmap): BitmapDescriptor =
        descriptors.getOrPut(bitmap) { BitmapDescriptorFactory.fromBitmap(bitmap) }

    /**
     * 按**手指屏幕坐标**判命中了哪个「可点」标记（挂了 [MarkerPayload] 的那些：聚合圈 / 车 /
     * 我的车），只认**图标自己盖住手指**的情况。
     *
     * 用途见 `AmapMapView` 里的点击监听：高德**没有**「这个 Marker 不参与命中」的开关，而
     * 「P」还车点必须不接点击。P 被点中时用这个函数重算一遍——命中就转发（选中圈挡住自己
     * 车标那种情况靠它），没命中就什么都不做。
     *
     * 半径按各类图标自己的半径给（[hitRadiusDp]），**不要放大**：P 与聚合圈通常只隔十几 dp，
     * 半径一大，点 P 就会打开旁边的数字。
     */
    fun clickTargetAt(screenX: Float, screenY: Float): MarkerPayload? {
        val projection = runCatching { aMap.projection }.getOrNull() ?: return null
        var best: MarkerPayload? = null
        var bestDistance = Float.MAX_VALUE
        markers.values.forEach { marker ->
            val payload = marker.`object` as? MarkerPayload ?: return@forEach
            val point = runCatching { projection.toScreenLocation(marker.position) }.getOrNull()
                ?: return@forEach
            val distance = hypot((point.x - screenX), (point.y - screenY))
            if (distance <= hitRadiusPx(payload) && distance < bestDistance) {
                bestDistance = distance
                best = payload
            }
        }
        return best
    }

    /** 各类可点标记的命中半径（px）：取图标位图的一半，与 [AmapMarkerBitmaps] 的尺寸对齐。 */
    private fun hitRadiusPx(payload: MarkerPayload): Float = when (payload) {
        // 聚合圈：12dp 圆 + 2dp 描边
        is MarkerPayload.Cluster -> 15f * density
        // 车标：24dp 图标
        is MarkerPayload.Bike -> 12f * density
        // 当前用车：42dp 图标
        MarkerPayload.Ride -> 21f * density
    }

    private fun addPolygon(
        points: List<GcjPoint>,
        fillColor: Int,
        strokeColor: Int,
        strokeWidthDp: Float,
        zIndex: Float,
    ) {
        val options = PolygonOptions()
            .fillColor(fillColor)
            .strokeColor(strokeColor)
            .strokeWidth(strokeWidthDp)
            .zIndex(zIndex)
        points.forEach { options.add(LatLng(it.lat, it.lng)) }
        aMap.addPolygon(options)?.let { polygons.add(it) }
    }

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).roundToInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    /** 多边形那一层的输入指纹（见 [polygonsKey]）：任一项变了才重画。 */
    private data class PolygonsKey(
        val fence: Boolean,
        val nogo: List<List<GcjPoint>>,
        val spots: List<List<GcjPoint>>,
        val fills: List<Int>,
    )

    private companion object {
        /** 还车点图标的 key 前缀（见 [rebuild]）。 */
        const val SPOT_KEY_PREFIX = "spot:"

        /**
         * P 图标给数字让位的屏幕距离（dp）：聚合圈半径 15dp + P 半宽 8.5dp 再留一点余量。
         * **别放大**：放大到几十 dp 会让整片还车点的 P 都不见了。
         */
        const val SPOT_BADGE_SUPPRESS_DP = 24f

        const val Z_FENCE = 1f
        const val Z_NOGO = 2f
        const val Z_SPOT = 3f
        const val Z_SPOT_BADGE = 4f
        const val Z_BIKE = 5f

        /**
         * 选中那辆车（2026-12-12）：比普通车高一点、比「找车高亮」低。
         *
         * 同一处桩上十几辆车的坐标只差几米，全部同级时谁后画谁在上面——选中那辆会被
         * 邻居盖住（用户报「突出显示没在最顶层」）。它单独一层，**不需要**压过
         * [Z_HIGHLIGHT]（那是"找这辆车"的指示圈）与 [Z_RIDE]（我的车）。
         */
        const val Z_BIKE_SELECTED = 5.5f
        const val Z_HIGHLIGHT = 6f
        const val Z_RIDE = 7f
        const val Z_ACCURACY = 8f
        const val Z_USER = 9f
    }
}

/**
 * 视口半对角线（米）：取**没被底部面板盖住的那块可见区**现算，喂给采样半径与展示上限的缩放。
 *
 * 为什么不能直接用 `visibleRegion`（2026-12-11）：地图视图尺寸恒定（= 整个可用区），让位靠
 * `graphicsLayer` 整幅上移 `inset/2`（见 `RideScreen` 的注释）。于是视图内可见区是
 * `[0, inset/2]` 到 `[W, H − inset/2]` 这一块，而 `visibleRegion` 给的是整幅视图——
 * 底部面板盖掉的下半屏也被算进半径里，量出来偏大 30~40%。放大到 z20 时，这份虚高
 * 直接变成"采样点落在屏幕外"。
 *
 * 用投影把可见矩形右上角与视图中心都换回经纬度再算距离：矩形轴对齐（旋转手势已关），
 * 两个点就够。
 */
private fun viewportHalfDiagonalMeters(mapView: MapView, bottomInsetPx: Int): Double {
    val projection = runCatching { mapView.map.projection }.getOrNull() ?: return 0.0
    val width = mapView.width
    val height = mapView.height
    if (width <= 0 || height <= 0) return 0.0
    // 地图上移 inset/2：可见区上下各让 inset/2，中心仍在视图中心
    val halfInset = (bottomInsetPx.coerceAtLeast(0) / 2).coerceAtMost(height / 2 - 1)
    val center = runCatching {
        projection.fromScreenLocation(Point(width / 2, height / 2))
    }.getOrNull() ?: return 0.0
    val corner = runCatching {
        projection.fromScreenLocation(Point(width - 1, halfInset))
    }.getOrNull() ?: return 0.0
    // **投影未就绪时 `fromScreenLocation` 会给出与相机无关的默认值**（2026-12-11 模拟器实测：
    // 39.2,-123.1，而地图在南昌），量出来的半径落在"看着合理"的区间里，很难发现。
    // 视图中心在投影上必须就是相机中心（地图没有 padding），差出 100 米就当作没量到——
    // 调用方 `onViewportMeasured` 会忽略 0，等相机真停住那一次再量。
    val target = runCatching { mapView.map.cameraPosition?.target }.getOrNull() ?: return 0.0
    if (BikeNearby.distanceMeters(
            center.latitude,
            center.longitude,
            target.latitude,
            target.longitude,
        ) > VIEWPORT_SANITY_METERS
    ) {
        return 0.0
    }
    val meters = BikeNearby.distanceMeters(
        center.latitude,
        center.longitude,
        corner.latitude,
        corner.longitude,
    )
    if (BuildConfig.DEBUG) {
        Log.d(
            TAG_MAP,
            "viewport: ${width}x$height inset=$bottomInsetPx half=$halfInset " +
                "center=${center.latitude},${center.longitude} " +
                "corner=${corner.latitude},${corner.longitude} -> ${meters.toInt()}m",
        )
    }
    return meters
}

/**
 * 手指状态跟踪（高德版）：只读不拦。
 *
 * 高德没有 `onCameraChangeFinish` 之外的「用户是不是还在拖」信号，而单指拖动要用来退出
 * 自动跟随，所以仍然自己看 touch 事件；判据与 osmdroid 版一致（超过系统 slop 才算拖动，
 * 双指缩放不算）。
 */
private class MapTouchTracker(
    private val touchSlop: Float,
    /**
     * 手指按下（含第二根手指）：停掉程序性相机动画、清静默区。
     *
     * 单独一条回调（2026-12-12）：`onScroll` 每帧都会来，停动画只能做一次，
     * 否则会把松手后的惯性滑行一起掐掉（见 `AmapMapView.stopCameraAnimation`）。
     */
    private val onGestureStart: () -> Unit = {},
    private val onPan: () -> Unit,
) {
    private var downX = 0f
    private var downY = 0f
    private var panned = false

    fun onTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                panned = false
                downX = event.x
                downY = event.y
                onGestureStart()
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                panned = true
                onGestureStart()
            }

            MotionEvent.ACTION_MOVE -> {
                if (!panned && event.pointerCount == 1) {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (dx * dx + dy * dy > touchSlop * touchSlop) {
                        panned = true
                        onPan()
                    }
                }
            }
        }
    }
}

/** 中心浮标：黑色圆头 + 薄荷绿针心 + 一根细杆，尖端落在视图正中。 */
private fun DrawScope.drawCenterPin(colors: BikeMarkerColors, density: Float) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val headRadius = 9f * density
    val stemLength = 17f * density
    val headY = cy - stemLength - headRadius
    drawLine(
        color = androidx.compose.ui.graphics.Color(colors.centerMark),
        start = Offset(cx, cy),
        end = Offset(cx, headY + headRadius),
        strokeWidth = 0.8f * density,
    )
    drawCircle(
        color = androidx.compose.ui.graphics.Color(colors.centerMark),
        radius = headRadius,
        center = Offset(cx, headY),
    )
    drawCircle(
        color = androidx.compose.ui.graphics.Color(colors.centerGlyph),
        radius = 3f * density,
        center = Offset(cx, headY),
    )
}
