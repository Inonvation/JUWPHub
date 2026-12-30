package edu.jxslu.schedule.ui.ebike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import edu.jxslu.schedule.data.prefs.AMAP_CHOICE_AGREED
import edu.jxslu.schedule.domain.BikeCluster
import edu.jxslu.schedule.domain.GcjPoint
import edu.jxslu.schedule.domain.KvcxZones
import edu.jxslu.schedule.domain.NearbyBike
import kotlinx.coroutines.flow.StateFlow

/**
 * 视图中心与相机中心的最大允许偏差（米）：超过就当投影还没就绪。
 *
 * 两条渲染路径的视口测量都用它做一致性校验（2026-12-11）：投影未就绪时
 * `fromScreenLocation` / `fromPixels` 会给出与相机无关的默认坐标，量出来的半径落在
 * "看着合理"的区间里，很难发现。正常情况视图中心就是相机中心（误差厘米级），
 * 100 米只是"别把脏值当真"的宽松门槛。
 */
internal const val VIEWPORT_SANITY_METERS = 100.0

/**
 * 程序性相机动画的时长（毫秒）：按**这次要走多远**分档，不再固定 400 / 1000。
 *
 * 2026-12-12 用户报「缩放或移动地图体验生硬」：旧版照抄 osmdroid 的两档（带缩放 400ms、
 * 只平移 1000ms），点一辆 40 米外的车也要滑满 1 秒，像慢动作；2 公里外点「回到校区」
 * 又显得赶。现在按距离分三档，缩放变化再兜一个下限（每级 140ms，最多到远距档）。
 *
 * 两条渲染路径共用这一份口径（[AmapMapView] / [OsmMapView]）。
 * 曲线只有高德那条能自定义（`PathInterpolator`），osmdroid 的 `animateTo` 固定
 * `AccelerateDecelerateInterpolator`——它是回退路径，接受这点差异。
 */
internal fun cameraAnimDurationMs(distanceMeters: Double, zoomDelta: Float): Long {
    val byDistance = when {
        distanceMeters <= CAMERA_NEAR_METERS -> CAMERA_NEAR_MS
        distanceMeters <= CAMERA_FAR_METERS -> CAMERA_MID_MS
        else -> CAMERA_FAR_MS
    }
    val byZoom = (zoomDelta * CAMERA_ZOOM_STEP_MS).toLong().coerceAtMost(CAMERA_FAR_MS)
    return maxOf(byDistance, byZoom)
}

private const val CAMERA_NEAR_METERS = 150.0
private const val CAMERA_FAR_METERS = 600.0
private const val CAMERA_NEAR_MS = 260L
private const val CAMERA_MID_MS = 420L
private const val CAMERA_FAR_MS = 600L
private const val CAMERA_ZOOM_STEP_MS = 140f

/**
 * 地图底图的选择器（DESIGN §3.9 / §4.23，2026-11-17）。
 *
 * 两条渲染路径**同一份参数契约**，页面只跟这里打交道：
 * - 用户同意过、且 SDK 能初始化 → [AmapMapView]（高德官方矢量底图，楼栋与 POI 名称新、
 *   任意缩放清晰）；
 * - 其余情况 → [OsmMapView]（osmdroid + 高德栅格，**回退路径**）。
 *
 * 回退有两个触发点：
 * 1. `MapsInitializer.initialize` 返回 false（key 空 / 包名或 SHA1 对不上）；
 * 2. [AmapMapView] 在 [AmapMapView] 的超时窗口内没等到 `onMapLoaded`（key 被停用、
 *    高德服务不可达）。这一条才是 key 失效的主要表现——`initialize` 对失效 key 仍返回 true。
 *
 * 回退是**本进程内**的：下次冷启动会重新试一次官方 SDK，用户不必自己去设置里改。
 */
@Composable
internal fun BikeMapHost(
    amapChoice: String,
    clusters: List<BikeCluster>,
    selectedKey: String?,
    bikes: List<NearbyBike> = emptyList(),
    byBike: Boolean = false,
    selectedBikeCarNum: String? = null,
    onBikeTap: (String) -> Unit = {},
    /**
     * 蓝点的实时位置流（2026-12-11）：与 `userHeadingFlow` 同一套模式，由地图层自己收集。
     *
     * 为什么不传 `userLat/userLng`：连续定位每 2 秒一条读数，当参数传会让 `RideScreen`
     * 整页重组一次（列表里每张卡的 lambda 都换实例）。走流之后只有地图槽重组。
     */
    userDotFlow: StateFlow<UserDot?>,
    userHeadingFlow: StateFlow<Float?>,
    rideLat: Double?,
    rideLng: Double?,
    highlightLat: Double? = null,
    highlightLng: Double? = null,
    highlightLabel: String? = null,
    /** 校区围栏画不画：与「只看本校」开关同步（2026-11-18 用户要求）。 */
    showCampusFence: Boolean = true,
    colors: BikeMarkerColors,
    camera: CameraRequest?,
    onCenterSettled: (Double, Double, Double) -> Unit,
    /**
     * 相机中心**每一帧**的回报（2026-12-12）：只更新"下一次查询该查哪儿"，不安排查询。
     * 停手信号可能一次都不来，中心点必须永远跟手（见 [AmapMapView.onCenterMoved]）。
     */
    onCenterMoved: (Double, Double, Double) -> Unit = { _, _, _ -> },
    /**
     * 视口半对角线（米）的测量值：底图就绪时一次、之后每次相机停稳一次。
     * 与「停手」无关（程序性移动的停稳回调会被静默区吃掉），见 `BikeMapViewModel.onViewportMeasured`。
     */
    onViewportMeasured: (Double) -> Unit = {},
    zones: KvcxZones,
    onClusterTap: (String) -> Unit,
    /** 点地图空白处（没有命中任何标记）。2026-12-11：用来收起已展开的停车点卡。 */
    onBlankTap: () -> Unit = {},
    onRideTap: () -> Unit,
    onCameraApplied: (Long) -> Unit,
    onUserPan: () -> Unit = {},
    /** 本次会话里降级成了栅格底图；页面据此显示一行说明。 */
    onFallback: () -> Unit = {},
    /** 建图中心（GCJ-02）；null 回落到校区中心。见 [AmapMapView] 同名参数的说明。 */
    initialCenter: GcjPoint? = null,
    /** 建图缩放；null 用默认级别。 */
    initialZoom: Double? = null,
    /**
     * 高德版权标识的底边距（px），见 [AmapMapView.logoBottomMarginPx]。
     *
     * **给 lambda**（2026-12-11）：它读面板高度，那个值是拖动时的逐帧热值。组合期算成 Int
     * 传下来 = 每拖一帧重组一次地图槽；给 lambda 后由 `AmapMapView` 用 `snapshotFlow` 按值
     * 驱动 `setLogoBottomMargin`，拖动时零重组。
     */
    logoBottomMarginPx: () -> Int = { 0 },
    /**
     * 地图被底部面板 + 常驻块盖住的高度（px），两条渲染路径同一份口径。
     * 视口半对角线要扣掉这一段再算（2026-12-11），见 [AmapMapView.bottomInsetPx]。
     */
    bottomInsetPx: () -> Int = { 0 },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val fallbackCallback by rememberUpdatedState(onFallback)

    // 同意过才碰 SDK；agreePrivacy 幂等，重复调没有副作用。
    // 注意 prepare() 只说明「条件具备」，key 好不好用要等 AmapMapView 的 onMapLoaded。
    val sdkReady = remember(amapChoice) {
        if (amapChoice != AMAP_CHOICE_AGREED) {
            false
        } else {
            // 关掉再打开 = 用户手动重试：清掉上一次 initialize 的结论，重新走一遍
            AmapMaps.reset()
            AmapMaps.agreePrivacy(context)
            AmapMaps.prepare(context)
        }
    }
    // 降级标记跟着选择走：设置里重新打开开关要能再试一次官方 SDK
    var unavailable by remember(amapChoice) { mutableStateOf(false) }
    // 诊断日志（DESIGN §4.55）：记一次这次进地图走的是哪条底图路径。
    androidx.compose.runtime.LaunchedEffect(sdkReady, unavailable) {
        edu.jxslu.schedule.data.diag.DiagLog.event(
            "map",
            "host_path",
            mapOf("amap" to (sdkReady && !unavailable), "sdkReady" to sdkReady, "unavailable" to unavailable),
        )
    }

    if (sdkReady && !unavailable) {
        AmapMapView(
            clusters = clusters,
            selectedKey = selectedKey,
            bikes = bikes,
            byBike = byBike,
            selectedBikeCarNum = selectedBikeCarNum,
            onBikeTap = onBikeTap,
            userDotFlow = userDotFlow,
            userHeadingFlow = userHeadingFlow,
            rideLat = rideLat,
            rideLng = rideLng,
            highlightLat = highlightLat,
            highlightLng = highlightLng,
            highlightLabel = highlightLabel,
            showCampusFence = showCampusFence,
            colors = colors,
            camera = camera,
            onCenterSettled = onCenterSettled,
            onCenterMoved = onCenterMoved,
            onViewportMeasured = onViewportMeasured,
            zones = zones,
            onClusterTap = onClusterTap,
            onBlankTap = onBlankTap,
            onRideTap = onRideTap,
            onCameraApplied = onCameraApplied,
            onUserPan = onUserPan,
            onSdkUnavailable = {
                unavailable = true
                fallbackCallback()
            },
            initialCenter = initialCenter,
            initialZoom = initialZoom,
            logoBottomMarginPx = logoBottomMarginPx,
            bottomInsetPx = bottomInsetPx,
            modifier = modifier,
        )
    } else {
        OsmMapView(
            clusters = clusters,
            selectedKey = selectedKey,
            bikes = bikes,
            byBike = byBike,
            selectedBikeCarNum = selectedBikeCarNum,
            onBikeTap = onBikeTap,
            userDotFlow = userDotFlow,
            userHeadingFlow = userHeadingFlow,
            rideLat = rideLat,
            rideLng = rideLng,
            highlightLat = highlightLat,
            highlightLng = highlightLng,
            highlightLabel = highlightLabel,
            showCampusFence = showCampusFence,
            colors = colors,
            camera = camera,
            onCenterSettled = onCenterSettled,
            onCenterMoved = onCenterMoved,
            onViewportMeasured = onViewportMeasured,
            zones = zones,
            onClusterTap = onClusterTap,
            onBlankTap = onBlankTap,
            onRideTap = onRideTap,
            onCameraApplied = onCameraApplied,
            onUserPan = onUserPan,
            initialCenter = initialCenter,
            initialZoom = initialZoom,
            bottomInsetPx = bottomInsetPx,
            modifier = modifier,
        )
    }
}
