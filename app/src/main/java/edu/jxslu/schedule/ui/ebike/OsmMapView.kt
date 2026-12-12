package edu.jxslu.schedule.ui.ebike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Point
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.domain.BikeCluster
import edu.jxslu.schedule.domain.BikeNearby
import edu.jxslu.schedule.domain.Gcj02
import edu.jxslu.schedule.domain.GcjPoint
import edu.jxslu.schedule.domain.KvcxZones
import edu.jxslu.schedule.domain.NearbyBike
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** 高德栅格真实瓦片最高级别：z19 起回空瓦片。 */
private const val AMAP_NATIVE_MAX_ZOOM = 18

/** 相机允许的最高级别：z19/z20 由 MapTileApproximater 用 z18 瓦片放大。 */
private const val AMAP_MAX_ZOOM = 20

/** 相机允许的最低级别（osmdroid 默认下限）。 */
private const val AMAP_MIN_ZOOM = 3.0

/**
 * 高德栅格瓦片（DESIGN §4.23）：512 像素档声明，详细路网底图（带注记）。
 * 坐标基准是 GCJ-02，与运营方给的车辆坐标同一基准，因此**不做任何转换**。
 *
 * **2026-11-17 起它是回退路径**：官方高德 SDK 拿不到底图时顶上（见 [BikeMapHost]）。
 * 天地图那套高清底图已整体删除——校区级楼栋名缺失、校名仍是旧的「南昌工程学院」，
 * 实测不如这张栅格。
 *
 * **style=9、真实瓦片最高 18 级，相机上限 20 级**（2026-11-13 从 style=7 / 19 换过来）：
 * style=7 在校区 z18 起是一整片绿地、z19 更空，放大后既没路名也没楼栋；style=9 在
 * z17/z18 保留绿地与楼栋轮廓，还带路名（三峡西路、柘林西路、机械电气楼），观感更接近
 * 高德矢量底图。高德栅格在 z19 起回空瓦片（实测 179 字节），所以**真实瓦片只到 18**；
 * 相机上限放到 20，z19/z20 由 osmdroid 自带的 `MapTileApproximater` 拿 z18 瓦片放大
 * （2 倍 / 4 倍，数字变焦，不请求 z19+ 空瓦片）。再往上 21/22 要放大 8/16 倍，绘制
 * 明显卡顿，所以停在 20。
 *
 * **不要加 `scl=2`**（2026-09-27 试过又撤）：带了它服务器回的是"无注记纯底图"——
 * 路网、绿地块全有，**地名一个都没有**，真机上用户第一眼就报"名称没了"。
 * 不带它回的是 256px 带注记图，按 512 声明渲染会被拉大 2 倍、略有发虚——这是当前
 * 的取舍：注记优先，发虚先接受。
 *
 * **源名从 `AmapRoadHD` 改为 `AmapRoadHD9`**：osmdroid 瓦片缓存按源名分键，沿用旧名
 * 会把 style=7 的旧瓦片继续喂给地图（z18 一片绿），换 style 必须同时换源名。
 *
 * **MapView 的缩放上限要单独设**：`setTileSource` 不会把 MapView 的 `maxZoomLevel`
 * 跟着换成新源的上限，只设瓦片源的最大级别地图仍能捏合到 20+。见 MapView 初始化处的
 * `setMaxZoomLevel`。
 *
 * 地址是高德的非公开栅格接口：不接官方 SDK、不申请 key。属于灰色用法，页面免责声明
 * 已写明；地址失效时地图白板，底部车辆列表照常可用（降级路径见 `RideScreen`）。
 */
private val AMAP_TILE_SOURCE: OnlineTileSourceBase = object : OnlineTileSourceBase(
    "AmapRoadHD9",
    /* aZoomMinLevel = */ 1,
    /* aZoomMaxLevel = */ AMAP_NATIVE_MAX_ZOOM,
    /* aTileSizePixels = */ 512,
    /* aImageFilenameEnding = */ "",
    arrayOf(
        "https://wprd01.is.autonavi.com/",
        "https://wprd02.is.autonavi.com/",
        "https://wprd03.is.autonavi.com/",
        "https://wprd04.is.autonavi.com/",
    ),
) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        baseUrl + "appmaptile?x=" + MapTileIndex.getX(pMapTileIndex) +
            "&y=" + MapTileIndex.getY(pMapTileIndex) +
            "&z=" + MapTileIndex.getZoom(pMapTileIndex) +
            "&lang=zh_cn&size=1&style=9"
}

/** osmdroid 自己的偏好文件（只有瓦片缓存路径这类项，与 App 的 DataStore 无关）。 */
private const val OSMDROID_PREFS = "osmdroid"

private var osmdroidConfigured = false

/**
 * 全局初始化（DESIGN §4.23 的四个坑）。进程内只做一次。
 *
 * 1. 缓存路径必须指到应用私有目录：默认值指向外部存储，Android 10 起那套缓存在
 *    不少机型上静默失效（瓦片每次重下）。
 * 2. 路径要在 `load()` **前后各设一次**：`load()` 会把当时的 basePath 写进偏好，
 *    也会把偏好里的旧值读回来覆盖内存值。夹着设两遍，无论偏好里是什么都落在私有目录。
 * 3. `userAgentValue` 不设成默认值时部分瓦片服务会回 403。
 * 4. 瓦片过期时间必须自己设：高德响应带 `Cache-Control: max-age=3600`，但 osmdroid
 *    6.1.18 不解析任何缓存头（拆包确认：expires / cache-control 字符串为 0），默认
 *    不过期——旧图不会随时间换新，只等缓存超容量被清。设 7 天覆盖一次，高德改了
 *    路网/校名之类，最迟一周内能跟上。
 * 5. 缓存**体积上限也要自己设**：`DefaultConfigurationProvider` 的默认值是上限
 *    600 MiB、回收目标 500 MiB（拆包确认，见 [TILE_CACHE_MAX_BYTES]），校园尺度
 *    用不到这么多，手机存储却被一直占着。缓存目录在 `cacheDir`，系统清理时机
 *    不可控，自己压到几十兆更实在。
 *
 * `internal` 而不是 private：`EbikeMapCache`（「地图缓存」卡的统计与清除）要在
 * 不打开地图的情况下也拿到同一份缓存目录，**别在别处另抄一份路径**。
 */
internal fun ensureOsmdroidConfiguration(context: Context) {
    if (osmdroidConfigured) return
    osmdroidConfigured = true
    val config = Configuration.getInstance()
    val base = File(context.cacheDir, "osmdroid")
    val tiles = File(base, "tiles")
    config.osmdroidBasePath = base
    config.osmdroidTileCache = tiles
    // 用平台 SharedPreferences 而不是 PreferenceManager：不想为一个可选项把
    // androidx.preference 拉进依赖表
    config.load(context, context.getSharedPreferences(OSMDROID_PREFS, Context.MODE_PRIVATE))
    config.osmdroidBasePath = base
    config.osmdroidTileCache = tiles
    config.userAgentValue = context.packageName
    // 瓦片下载线程：osmdroid 默认 2（`DefaultConfigurationProvider` 构造里 `bipush 2`，拆包确认），
    // 2026-09-27 抬到 4，2026-09-28 再抬到 8——把视图拖到没缓存过的地方时，一屏十几块瓦片
    // 是"地图看起来半天不出来"的主要来源（实测单块 ~0.15s，并行发一批就下完）；
    // 8 与 osmdroid 自己的文件系统线程默认值同档，对 CDN 也算客气。
    config.setTileDownloadThreads(8.toShort())
    config.expirationOverrideDuration = TILE_EXPIRATION_MS
    config.tileFileSystemCacheMaxBytes = TILE_CACHE_MAX_BYTES
    config.tileFileSystemCacheTrimBytes = TILE_CACHE_TRIM_BYTES
}

/** 瓦片过期时间：7 天（理由见 [ensureOsmdroidConfiguration] 第 4 条）。 */
private const val TILE_EXPIRATION_MS = 7L * 24 * 60 * 60 * 1000

/**
 * 瓦片缓存上限与回收目标（字节）。超过上限时 osmdroid 回收，收到目标以下。
 *
 * 60 / 50 MiB：单张瓦片几十 KB，几十兆够放几千张，校区周边来回逛也刷不满；
 * 上限与目标留 10 MiB 的差，避免刚回收完又立刻触发一次。
 */
private const val TILE_CACHE_MAX_BYTES = 60L * 1024 * 1024
private const val TILE_CACHE_TRIM_BYTES = 50L * 1024 * 1024

/**
 * 叠加层要画的那几样输入（2026-10-01）。
 *
 * **为什么要有这一份**：`AndroidView` 的 `update` 块**每次外层重组都会跑一遍**（update 的
 * lambda 每轮都是新实例，组合器跳不过去），而它的收尾是 `view.invalidate()` —— 一次整幅
 * 地图重绘（瓦片 + 校园围栏 + 车标 + 还车点）。也就是说，**页面上任何与地图无关的状态变化**
 * （开确认弹窗、按钮 busy、Snackbar、偏好变化…）都会顺带把地图重画一遍，正好撞在同一两帧上，
 * 表现就是"卡一下"（2026-10-01 用户报「点确认开锁后卡」时定位到这条）。
 *
 * 所以 update 里先比对这一份，**只有画的东西真的变了才 invalidate**；回调照旧每轮都写
 * （它们是闭包，换了不需要重画）。
 */
internal data class MapOverlayInputs(
    val colors: BikeMarkerColors,
    val clusters: List<BikeCluster>,
    val selectedKey: String?,
    /** 「按车辆」模式的车列表与选中车号（2026-10-29）：新绘制输入必须进这份比对（红线）。 */
    val bikes: List<NearbyBike> = emptyList(),
    val byBike: Boolean = false,
    val selectedBikeCarNum: String? = null,
    val userPoint: GcjPoint?,
    /** 用户位置的定位精度（米，半径）；0 = 不画精度圈。新绘制输入必须进这份比对（红线）。 */
    val userAccuracyMeters: Float,
    /** 蓝点的罗盘朝向（度，0–360）；null = 不画扇形。新绘制输入必须进这份比对（红线）。 */
    val userHeading: Float?,
    val ridePoint: GcjPoint?,
    val highlightPoint: GcjPoint?,
    val highlightLabel: String?,
    val zones: KvcxZones,
    /**
     * 校区围栏画不画（2026-11-18 用户要求）：跟「只看本校」开关同步——关掉筛选时地图上
     * 也不该留着一条自家校区的蓝色描边。新绘制输入必须进这份比对（红线），否则开关
     * 切了画面不动。
     */
    val showCampusFence: Boolean = true,
)

/**
 * `update` 块里记「上一次真正画上去的输入」。**别换成 `mutableStateOf`**：update 跑在应用的
 * apply 阶段，往里写状态会再触发一轮重组；这里只是记账，不进组合、不驱动任何东西。
 *
 * 生命周期与 [OsmMapView] 里的 `mapView` / `overlay` 一致（同一个 `remember` 作用域），
 * 所以地图视图被重建时这一份也一起重置，不会出现"新视图什么都没画"。
 */
internal class DrawnOverlayInputs(var value: MapOverlayInputs? = null)

/**
 * 附近单车地图（DESIGN §3.9）。
 *
 * osmdroid 是 View 体系的库，用 [AndroidView] 桥接；它的生命周期不认 Compose，
 * `onResume` / `onPause` / `onDetach` 要手动转发。
 *
 * 地图**不放在可滚动容器里**：拖动地图与滚动页面抢同一个竖直手势，套进 `Column` +
 * `verticalScroll` 只能靠拦截指针事件打补丁，那是把问题挪个地方。
 *
 * @param camera 待执行的镜头移动（定位 / 回到校区）；按 `nonce` 触发，连点同一个坐标也生效。
 * @param onCameraApplied 镜头移动执行完的回调；调用方据此把请求清掉，别让它被重放。
 * @param userDotFlow 蓝点的实时位置（GCJ-02，含定位精度）；null 不画。
 *   收成**独立的一条流**、由本组件自己收集（2026-12-11）：连续定位每 2 秒一条，当参数传
 *   会让整个 `RideScreen`（含底部车辆列表）每 2 秒重组一次。
 * @param userHeadingFlow 蓝点的罗盘朝向（度，0–360，来自 [BikeCompass]）；值为 null 不画朝向箭头。
 *   同样收成独立流（2026-10-13）：罗盘 ≤10Hz 的更新只重组这一层。
 * @param rideLat / rideLng 当前用车的车位置（GCJ-02，与瓦片同基准），画成「我的车」标记；null 不画。
 * @param onRideTap 点中「我的车」标记（把镜头移过去）。
 * @param zones 还车点 / 禁停区图层（只读；空 = 不画）。「P」**不接点击**（只作信息展示）。
 * @param showCampusFence 是否画校园围栏：跟「只看本校」开关走（2026-11-18 用户要求，
 *   关掉筛选时连校区描边一起隐藏）。
 */
@Composable
internal fun OsmMapView(
    clusters: List<BikeCluster>,
    selectedKey: String?,
    /** 「按车辆」模式要逐辆画的车；[byBike] = false 时不消费（2026-10-29）。 */
    bikes: List<NearbyBike> = emptyList(),
    /** 地图显示方式：true = 每辆车一枚图标，false = 停车点聚合圈。 */
    byBike: Boolean = false,
    /** 选中的车号（点地图 / 点列表行）：图标画加粗描边；null = 没选中。 */
    selectedBikeCarNum: String? = null,
    /** 点中某辆车图标（仅「按车辆」模式）。 */
    onBikeTap: (String) -> Unit = {},
    /**
     * 蓝点的实时位置流（2026-12-11）：与 [userHeadingFlow] 同一套模式，由本层自己收集。
     * 连续定位每 2 秒一条，当参数传会让页面整页重组（见 `BikeMapHost.userDotFlow`）。
     */
    userDotFlow: StateFlow<UserDot?>,
    /** 蓝点的罗盘朝向流（度，0–360，北 = 0 顺时针）；值为 null = 不画朝向箭头。 */
    userHeadingFlow: StateFlow<Float?>,
    rideLat: Double?,
    rideLng: Double?,
    /** 识别高亮车的坐标（GCJ-02）；null = 没有要高亮的车。 */
    highlightLat: Double? = null,
    highlightLng: Double? = null,
    /** 高亮标签（如「车 …669」）；null 不画标签。 */
    highlightLabel: String? = null,
    /** 校区围栏画不画（见 [MapOverlayInputs.showCampusFence]）。 */
    showCampusFence: Boolean = true,
    colors: BikeMarkerColors,
    camera: CameraRequest?,
    /**
     * 地图**停手**后回调一次（中心 + 缩放）：用户拖完/滑停才通知，
     * 滑行途中一次都不发。
     *
     * 判据在 [SettleWatcher]（手指松开 + 地图中心连续 120ms 没动；**不是**事件间隔，也不是
     * `scroller.isFinished`——那两条都真机否掉过，理由写在那个类的注释里），不在调用方：
     * View 层才知道地图是不是还在滑。程序性移动（定位 / 回到校区 / 点分组联动）的事件被
     * [CameraSuppressor] 吃掉，走不到这里，那些路径各自安排查询。
     */
    onCenterSettled: (Double, Double, Double) -> Unit,
    /**
     * 地图中心**每一次滚动 / 缩放事件**的回报（2026-12-12）：只更新"下一次查询该查哪儿"，
     * 不安排查询。理由与 [AmapMapView] 同名参数一致——停手信号可能一次都不来，
     * 中心点必须永远跟手，否则下一次「刷新」/ 定位会查上一片。
     */
    onCenterMoved: (Double, Double, Double) -> Unit = { _, _, _ -> },
    /**
     * 视口半对角线（米）：布局完成时一次、之后每次滚动 / 缩放事件一次（**先于静默区判断**）。
     * 用于按视口缩放采样半径（`BikeNearby.sampleRadiusMeters`）与跟随的回中距离
     * （`BikeNearby.followRecenterMeters`）。拿不到包围盒时回 0，调用方忽略。
     */
    onViewportMeasured: (Double) -> Unit = {},
    /**
     * 地图被底部面板 + 常驻块盖住的高度（px）。视口半对角线要**扣掉这一段**再算
     * （2026-12-11，与 [AmapMapView] 同一口径）：包围盒量的是整个 MapView，盖住的下半屏
     * 也算进去了，采样半径偏大 30~40%。lambda 而不是 Int，理由同 `logoBottomMarginPx`。
     */
    bottomInsetPx: () -> Int = { 0 },
    zones: KvcxZones,
    onClusterTap: (String) -> Unit,
    /** 点地图空白处（没有命中任何标记）：页面用来收起已展开的停车点卡（2026-12-11）。 */
    onBlankTap: () -> Unit = {},
    onRideTap: () -> Unit,
    onCameraApplied: (Long) -> Unit,
    /**
     * 用户**单指拖动**了地图（2026-10-19）：调用方据此退出「镜头跟着用户走」。
     *
     * 只在真正拖动时发一次（超过系统 touch slop、且不是双指缩放）；点地图 / 双指缩放手势
     * 不算——缩放时用户仍看着自己，跟随不该断。View 层先 `stopAnimation` 再回调：
     * 用户接管地图时，程序性跟随的缓动不能继续和手指抢。
     */
    onUserPan: () -> Unit = {},
    /** 建图中心（GCJ-02）；null 回落到校区中心。见 [AmapMapView] 同名参数的说明。 */
    initialCenter: GcjPoint? = null,
    /** 建图缩放；null 用默认级别。 */
    initialZoom: Double? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // 回调每次重组刷新：地图监听器只建一次，闭包捕获旧 lambda 会读到过期状态
    val settleCallback by rememberUpdatedState(onCenterSettled)
    val moveCallback by rememberUpdatedState(onCenterMoved)
    val viewportCallback by rememberUpdatedState(onViewportMeasured)
    // 可见区底边距：`remember { MapView(...) }` 里的监听器只建一次，靠委托每次读最新值
    val bottomInset by rememberUpdatedState(bottomInsetPx)
    val tapCallback by rememberUpdatedState(onClusterTap)
    val blankTapCallback by rememberUpdatedState(onBlankTap)
    val bikeTapCallback by rememberUpdatedState(onBikeTap)
    val rideTapCallback by rememberUpdatedState(onRideTap)
    val appliedCallback by rememberUpdatedState(onCameraApplied)
    val panCallback by rememberUpdatedState(onUserPan)

    // 程序性移动期间吃掉地图中心回调，见 CameraSuppressor。监听器只建一次，
    // 所以要用一个可变持有者，不能靠重组时新建的闭包
    val suppressor = remember { CameraSuppressor() }

    // 「停手」判定（见 SettleWatcher 的注释）：手指状态 + 轮询地图中心，滑行途中不发查询
    val touchTracker = remember {
        TouchTracker(
            touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
            onPan = {
                // 用户接管：静默区立刻作废，否则这次拖动的收尾回调会被程序性移动开的
                // 时间窗吃掉，拖完不重查（见 CameraSuppressor.clear）
                suppressor.clear()
                panCallback()
            },
            // 双指缩放：同样清静默区，但不退出跟随（2026-12-11）
            onPinch = { suppressor.clear() },
        )
    }
    val settleScope = rememberCoroutineScope()
    val settleWatcher = remember { SettleWatcher(settleScope) { touchTracker.down } }

    // 地图视图的实际尺寸。osmdroid 的 setCenter/animateTo 按当前尺寸算滚动量，
    // 尺寸还是 0 的时候算出来的落点是错的——入口那次定位正好撞上这个窗口
    var mapSize by remember { mutableStateOf(IntSize.Zero) }

    val overlay = remember {
        BikeMarkerOverlay(context.resources.displayMetrics.density).apply {
            // 围栏顶点是常量（BikeNearby.CAMPUS_FENCE，GCJ-02），与瓦片同基准。
            // 开关变化由下面的 update 比对驱动，这里只给首帧一个初值
            fence = if (showCampusFence) BikeNearby.CAMPUS_FENCE else emptyList()
        }
    }
    // 上一次真正画上去的叠加层输入（见 MapOverlayInputs / DrawnOverlayInputs 的注释）
    val drawn = remember { DrawnOverlayInputs() }
    val mapView = remember {
        ensureOsmdroidConfiguration(context)
        MapView(context).apply {
            setTileSource(AMAP_TILE_SOURCE)
            // 换源不会自动更新 MapView 的上限：相机 20（z19/20 由 MapTileApproximater 放大 z18）
            setMaxZoomLevel(AMAP_MAX_ZOOM.toDouble())
            // 512 像素瓦片按屏幕像素 1:1 画，别再按 dpi 缩放一遍
            setTilesScaledToDpi(false)
            setMultiTouchControls(true)
            setUseDataConnection(true)
            // 内置的 +/- 按钮在 512 瓦片下偏占地方；捏合缩放够用
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(initialZoom ?: BikeNearby.DEFAULT_ZOOM)
            controller.setCenter(
                GeoPoint(
                    initialCenter?.lat ?: BikeNearby.DEFAULT_CENTER_LAT,
                    initialCenter?.lng ?: BikeNearby.DEFAULT_CENTER_LNG,
                ),
            )
            addMapListener(
                object : MapListener {
                    override fun onScroll(event: ScrollEvent?): Boolean {
                        val center = mapCenter ?: return false
                        // 中心点先喂给"下一次查哪儿"（2026-12-12）：与"要不要查"无关，
                        // 停手信号丢了也不能让查询中心停在上一片
                        moveCallback(center.latitude, center.longitude, zoomLevelDouble)
                        // 视口尺寸先回报（2026-11-21）：几何量，与"这次回调吃不吃"无关。
                        // 拖动不改变视口，值也基本不变，贵不了一分——省得再判断一次
                        val halfDiagonal = viewportHalfDiagonalMeters(this@apply, bottomInset())
                        viewportCallback(halfDiagonal)
                        if (suppressor.shouldSwallow(center.latitude, center.longitude)) {
                            return false
                        }
                        // 每次事件只喂给停手判定；查询由它确认"真的停了"之后再发
                        settleWatcher.onEvent(this@apply) { lat, lng, zoom ->
                            settleCallback(lat, lng, zoom)
                        }
                        return false
                    }

                    override fun onZoom(event: ZoomEvent?): Boolean {
                        val center = mapCenter ?: return false
                        moveCallback(center.latitude, center.longitude, zoomLevelDouble)
                        val halfDiagonal = viewportHalfDiagonalMeters(this@apply, bottomInset())
                        viewportCallback(halfDiagonal)
                        if (suppressor.shouldSwallow(center.latitude, center.longitude)) {
                            return false
                        }
                        settleWatcher.onEvent(this@apply) { lat, lng, zoom ->
                            settleCallback(lat, lng, zoom)
                        }
                        return false
                    }
                },
            )
            overlays.add(overlay)
            // 只读的手指状态跟踪（不吃事件）：SettleWatcher 靠它区分「手指还按着」与「松手了」
            overlays.add(touchTracker)
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.onSizeChanged { size -> mapSize = size },
        update = { view ->
            // 只重画"画的东西真变了"的那一次（见 MapOverlayInputs 的注释）：页面上任何与地图
            // 无关的重组都会跑到这里，无脑 invalidate 就会把地图整幅重绘一遍
            // 蓝点 / 精度 / 朝向**不进这份输入**（2026-12-12）：它们由下面的
            // `LaunchedEffect` 直接写 `BikeMarkerOverlay`，不经过 Compose 状态。
            // 罗盘 10Hz 走 collectAsState 会让这里每 100ms 跑一遍（含 O(n) 的图层比对）。
            val inputs = MapOverlayInputs(
                colors = colors,
                clusters = clusters,
                selectedKey = selectedKey,
                userPoint = null,
                userAccuracyMeters = 0f,
                userHeading = null,
                ridePoint = if (rideLat != null && rideLng != null) {
                    GcjPoint(rideLat, rideLng)
                } else {
                    null
                },
                // 识别高亮（2026-09-29「车号识别联动」）：识别条定位过来的那辆车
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
            if (drawn.value != inputs) {
                overlay.colors = inputs.colors
                overlay.clusters = inputs.clusters
                overlay.selectedKey = inputs.selectedKey
                overlay.bikes = inputs.bikes
                overlay.byBike = inputs.byBike
                overlay.selectedBikeCarNum = inputs.selectedBikeCarNum
                overlay.ridePoint = inputs.ridePoint
                overlay.highlightPoint = inputs.highlightPoint
                overlay.highlightLabel = inputs.highlightLabel
                overlay.zones = inputs.zones
                overlay.fence = if (inputs.showCampusFence) {
                    BikeNearby.CAMPUS_FENCE
                } else {
                    emptyList()
                }
                drawn.value = inputs
                view.invalidate()
            }
            // 回调不进上面那份比对：它们只是闭包，每轮重组换新实例很正常，换了不需要重画地图
            overlay.onClusterTap = tapCallback
            overlay.onBlankTap = blankTapCallback
            overlay.onBikeTap = bikeTapCallback
            overlay.onRideTap = rideTapCallback
        },
    )

    // 蓝点 / 朝向直接写 overlay，不经过 Compose 状态（2026-12-12）：罗盘 10Hz、定位 0.5Hz，
    // 走 collectAsState 会让 `AndroidView.update` 每 100ms 跑一遍（含 O(n) 的图层比对）。
    LaunchedEffect(overlay, mapView, colors) {
        combine(userDotFlow, userHeadingFlow) { dot, heading -> dot to heading }
            .collect { (dot, heading) ->
                overlay.userPoint = dot?.let { GcjPoint(it.lat, it.lng) }
                overlay.userAccuracyMeters = dot?.accuracyMeters ?: 0f
                overlay.userHeading = heading
                overlay.colors = colors
                mapView.invalidate()
            }
    }

    // 惯性缩放（2026-12-12）：与高德路径共用 [BikeZoomInertia] 的速度口径，这里把增量
    // 落到 osmdroid 的「围绕屏幕焦点缩放」上（它没有 `zoomBy(delta, focus)` 这种 API）。
    val inertiaScope = rememberCoroutineScope()
    val inertiaJob = remember { AtomicReference<Job?>(null) }
    val inertia = remember(context) {
        BikeZoomInertia(
            context = context,
            onBegin = { inertiaJob.getAndSet(null)?.cancel() },
            onInertia = { delta, focusX, focusY ->
                inertiaJob.set(
                    inertiaScope.launch {
                        suppressor.beginMove()
                        try {
                            animateZoomByOsm(
                                mapView,
                                delta,
                                Point(focusX.roundToInt(), focusY.roundToInt()),
                                BikeZoomInertia.DURATION_MS,
                            )
                        } finally {
                            suppressor.endMove()
                            mapView.mapCenter?.let {
                                settleCallback(it.latitude, it.longitude, mapView.zoomLevelDouble)
                            }
                        }
                    },
                )
            },
        )
    }
    // 只读不拦：返回 false，osmdroid 自己的手势照常处理
    DisposableEffect(mapView, inertia) {
        mapView.setOnTouchListener { _, event ->
            inertia.onTouch(event)
            false
        }
        onDispose { mapView.setOnTouchListener(null) }
    }

    // 与 [AmapMapView] 同口径（2026-11-18）：地图生命周期跟**宿主窗口**走，不只跟组合走。
    // 否则 App 切后台时 osmdroid 的瓦片下载与重绘照旧跑（这条是回退路径，平时不可达，
    // 但 key 失效时它就是唯一的底图，后台掉电一样会发生）。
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
            mapView.onDetach()
        }
    }

    // 布局完成就回报一次视口（2026-11-21）：用户如果不拖地图，滚动 / 缩放事件一次都不会来，
    // 视口就永远量不到（跟随阈值退到 8 米下限、采样环按上限算）。包围盒未就绪时回 0，调用方忽略。
    LaunchedEffect(mapSize) {
        if (mapSize.width == 0 || mapSize.height == 0) return@LaunchedEffect
        viewportCallback(viewportHalfDiagonalMeters(mapView, bottomInset()))
    }

    LaunchedEffect(camera?.nonce, mapSize) {
        val request = camera ?: return@LaunchedEffect
        // 还没量到尺寸：这次先不执行，也**不消费请求**。等尺寸到位后 key 变化会再来一遍
        if (mapSize.width == 0 || mapSize.height == 0) return@LaunchedEffect
        // CameraRequest 的坐标就是应用内部的 GCJ-02，与瓦片同基准，不需要转换
        val targetPoint = GcjPoint(request.lat, request.lng)
        val target = GeoPoint(targetPoint.lat, targetPoint.lng)
        val maxZoom = AMAP_MAX_ZOOM.toDouble()
        val zoom = request.zoom?.coerceAtMost(maxZoom)
        suppressor.aim(targetPoint.lat, targetPoint.lng)
        // 时长按距离 + 缩放变化分档（2026-12-12，与高德路径同一份口径，见 cameraAnimDurationMs）：
        // 旧的固定 1000ms 只平移 / 400ms 带缩放，点近处的车像慢动作、远处又赶
        // `mapCenter` 是平台类型、可能在首帧为 null（onScroll 里同样判过），拿不到就按 0 米算
        val currentCenter = mapView.mapCenter
        val distanceMeters = if (currentCenter != null) {
            BikeNearby.distanceMeters(
                currentCenter.latitude,
                currentCenter.longitude,
                targetPoint.lat,
                targetPoint.lng,
            )
        } else {
            0.0
        }
        val currentZoom = mapView.zoomLevelDouble
        when {
            // 恢复上次视野：直接落位，不该从校园中心慢慢滑过去
            !request.animated -> {
                if (zoom != null) mapView.controller.setZoom(zoom)
                mapView.controller.setCenter(target)
            }
            // 定位 / 点分组联动：保持用户当前缩放，别把他调好的视野拉回默认级别
            zoom == null -> mapView.controller.animateTo(
                target,
                currentZoom,
                cameraAnimDurationMs(distanceMeters, 0f),
            )
            // 时长按距离分档；osmdroid 的 `animateTo` 插值固定 AccelerateDecelerate，
            // 高德那条自己按帧走 FastOutSlowIn，曲线差异只存在于回退路径
            else -> mapView.controller.animateTo(
                target,
                zoom,
                cameraAnimDurationMs(distanceMeters, abs(zoom - currentZoom).toFloat()),
            )
        }
        // 瞄准点**不清**：移动结束不等于事件结束，osmdroid 之后还会补一次滚动回调，
        // 由瞄准点的 30 米半径兜住。清早了照样会多触发一次重查
        appliedCallback(request.nonce)
    }
}

/**
 * 惯性缩放的栅格版（2026-12-12）：逐帧把缩放推进 `totalDelta` 级，围绕屏幕焦点。
 *
 * osmdroid 没有 `zoomBy(delta, focus)`：只能先 `setZoom`，再把中心挪到「焦点下的经纬度
 * 缩放后仍停在原屏幕位置」的地方。经纬度线性插值在校园尺度（z16~z20）足够准，
 * 纬度带来的经度比例差在几百米内可以忽略。
 */
private suspend fun animateZoomByOsm(
    mapView: MapView,
    totalDelta: Float,
    focus: Point,
    durationMs: Long,
) {
    var applied = 0f
    val begin = withFrameMillis { it }
    while (true) {
        val now = withFrameMillis { it }
        val t = ((now - begin).toFloat() / durationMs).coerceIn(0f, 1f)
        // 与高德路径同一条曲线：1 - (1-t)^2，起步最快、收尾渐缓
        val target = totalDelta * (1f - (1f - t) * (1f - t))
        val step = target - applied
        if (abs(step) > 1e-4f) {
            zoomAround(mapView, step, focus)
            applied = target
        }
        if (t >= 1f) break
    }
}

/** 围绕屏幕焦点缩放 `delta` 级（osmdroid 版）。 */
private fun zoomAround(mapView: MapView, delta: Float, focus: Point) {
    val oldZoom = mapView.zoomLevelDouble
    val newZoom = (oldZoom + delta).coerceIn(AMAP_MIN_ZOOM, AMAP_MAX_ZOOM.toDouble())
    if (newZoom == oldZoom) return
    val center = mapView.mapCenter ?: return
    // 焦点可能落在视图边缘外（多指时），夹回视图内再取经纬度
    val x = focus.x.coerceIn(0, (mapView.width - 1).coerceAtLeast(0))
    val y = focus.y.coerceIn(0, (mapView.height - 1).coerceAtLeast(0))
    val focusGeo = mapView.projection.fromPixels(x, y)
    // 焦点下的地物要在缩放后仍落在同一屏幕点：新中心 = 焦点 + (旧中心 − 焦点) / 比例
    val scale = 2.0.pow(newZoom - oldZoom)
    val newLat = focusGeo.latitude + (center.latitude - focusGeo.latitude) / scale
    val newLng = focusGeo.longitude + (center.longitude - focusGeo.longitude) / scale
    mapView.controller.setZoom(newZoom)
    mapView.controller.setCenter(GeoPoint(newLat, newLng))
}

/**
 * 程序性移动的「静默区」。
 *
 * 为什么需要：定位、回到校区、点分组联动都会让地图动，动了就一定触发滚动回调，
 * 回调又会走 ViewModel 的重查判定。点分组那条尤其不能重查：那批车已经取回来了，
 * 再问一次接口只会让用户刚展开的列表当场换一批内容。
 *
 * **只有一条规则：瞄准点 30 米半径**。程序性移动的收尾回调一定落在瞄准点上，
 * 它与 ViewModel 的重查阈值同半径——被吃掉的回调本来也触发不了重查，行为没有旁路。
 * 用户一旦拖出 30 米，瞄准点立刻作废，之后的回调照常上报。
 *
 * **时间窗已删（2026-12-12）**：旧版还有一个「程序性移动后 1.2 秒内一律吃掉」的时间窗，
 * 理由是"中间帧可能离瞄准点几百米"。但 `onCameraChangeFinish` 只在相机真停住时回调一次、
 * 落点就是瞄准点，中间帧走的是 `onCameraChange`（本来就不触发查询）——时间窗挡的是它自己
 * 想象出来的问题，代价却是**用户在 1.2 秒内拖完 / 捏完，收尾回调被无声吃掉，这一片再也不查**
 * （用户 2026-12-11 报的「视角停到某块区域老是刷新不出来、放大缩小都没有」，日志里连
 * 「停手」都不打）。用户动手就是最高优先级，别用时间窗跟它抢。
 */
internal class CameraSuppressor {
    private var lat: Double? = null
    private var lng: Double? = null

    /**
     * 程序性动画**正在逐帧推进**（高德那条路自己按帧 `moveCamera`，每一帧都可能补一次
     * `onCameraChangeFinish`）。这段时间里的回调一律是程序性的，与瞄准点无关。
     *
     * 用标志位而不是时间窗：动画是 `suspend` 循环，`beginMove` / `endMove` 卡在它的两头，
     * 边界精确到帧；时间窗要么盖不住（动画比窗长）、要么盖过头（把用户的手势一起吞了）。
     */
    private var moving = false

    /**
     * 程序性动画 / 惯性缩放是否正在逐帧推进（2026-12-12）。
     *
     * 高德路径据此在 `onCameraChangeFinish` 里直接返回：那段回调每帧都会来，
     * 视口投影与 P 避让不必逐帧算，动画结束后补一次就够。
     */
    val isMoving: Boolean get() = moving

    fun beginMove() {
        moving = true
    }

    fun endMove() {
        moving = false
    }

    fun aim(lat: Double, lng: Double) {
        this.lat = lat
        this.lng = lng
    }

    fun release() {
        lat = null
        lng = null
    }

    /** true = 这次回调要吃掉。 */
    fun shouldSwallow(lat: Double, lng: Double): Boolean {
        if (moving) return true
        val aimLat = this.lat ?: return false
        val aimLng = this.lng ?: return false
        if (BikeNearby.distanceMeters(aimLat, aimLng, lat, lng) < SUPPRESS_RADIUS_METERS) {
            return true
        }
        release()
        return false
    }

    /**
     * 用户接管地图：瞄准点立刻作废（2026-11-19）。
     *
     * 程序性移动（跟随 / 定位 / 回到校区）都会留一个瞄准点，用户紧接着拖到同一片并松手时，
     * 收尾回调会被当成程序性移动的收尾吃掉——不重查，屏幕上留着上一片的车。
     * 用户动手就是最高优先级：清掉瞄准点。
     */
    fun clear() {
        moving = false
        release()
    }

    private companion object {
        const val SUPPRESS_RADIUS_METERS = BikeNearby.MIN_REQUERY_SHIFT_METERS
    }
}

/**
 * 视口半对角线（米）：取**没被底部面板盖住的那块可见区**现算，喂给采样半径与展示上限的缩放。
 *
 * 2026-12-11 起扣掉 [bottomInsetPx]：地图视图尺寸恒定（= 整个可用区），让位靠整幅上移
 * `inset/2`（见 `RideScreen`），而 `boundingBox` 给的是整幅视图——底部面板盖掉的下半屏
 * 也算进半径里，量出来偏大 30~40%，放大后就是"采样点落在屏幕外"的成因之一。
 *
 * 投影拿不到（尺寸还没定 / 未就绪）时回 0，调用方按采样半径上限算。
 */
private fun viewportHalfDiagonalMeters(mapView: MapView, bottomInsetPx: Int): Double {
    val projection = runCatching { mapView.projection }.getOrNull() ?: return 0.0
    val width = mapView.width
    val height = mapView.height
    if (width <= 0 || height <= 0) return 0.0
    // 地图上移 inset/2：可见区上下各让 inset/2，中心仍在视图中心
    val halfInset = (bottomInsetPx.coerceAtLeast(0) / 2).coerceAtMost(height / 2 - 1)
    val center = runCatching { projection.fromPixels(width / 2, height / 2) }.getOrNull()
        ?: return 0.0
    val corner = runCatching { projection.fromPixels(width - 1, halfInset) }.getOrNull()
        ?: return 0.0
    // 投影未就绪时 `fromPixels` 会给出与相机无关的默认值：视图中心必须就是地图中心，
    // 差出 100 米就当作没量到（见 [VIEWPORT_SANITY_METERS]）
    val target = runCatching { mapView.mapCenter }.getOrNull() ?: return 0.0
    if (BikeNearby.distanceMeters(
            center.latitude,
            center.longitude,
            target.latitude,
            target.longitude,
        ) > VIEWPORT_SANITY_METERS
    ) {
        return 0.0
    }
    return BikeNearby.distanceMeters(
        center.latitude,
        center.longitude,
        corner.latitude,
        corner.longitude,
    )
}

/**
 * 「地图停手」判定（2026-09-29）：**手指松开了** + **地图中心连续 [SETTLE_QUIET_MS] 没动**。
 *
 * 两条判据都不是随手挑的，各自补掉一个真机踩到的坑：
 * 1. **只看事件间隔不行**：惯性滑动（fling）期间地图渲染很重（瓦片 + 几十个标记），帧率可能
 *    低到 5~10fps，事件间隔超过防抖阈值，于是滑行途中被误判成「停手」——实测一次 swipe
 *    连发 7 次查询（每次 1 中心 + 8 撒点 + 1 图层），既费流量、又让列表在地图还在滑的时候
 *    反复重排（观感就是「卡」）。所以这里**直接轮询 `mapView.mapCenter`**：滑行时中心一直在变，
 *    与事件流密不密无关。
 * 2. **`scroller.isFinished` 不能用**（同日实测）：拖完之后它**一直是 false**（日志里 44 轮
 *    都没变过），拿它当硬闸门会永远等下去——一个查询都发不出去。
 * 3. **手指还按着不算停手**：慢拖时中心可能连着几百毫秒只挪几米，只看「没动」会在拖的过程中
 *    反复发查询；[TouchTracker] 给出「手指在不在屏幕上」，按住期间一律等。
 *
 * 用法：每次未被 [CameraSuppressor] 吃掉的滚动/缩放事件调一次 [onEvent]（它会取消上一次等待）。
 */
private class SettleWatcher(
    private val scope: CoroutineScope,
    /** 手指是否还按在地图上（[TouchTracker]）。 */
    private val fingerDown: () -> Boolean,
) {

    private var job: Job? = null

    fun onEvent(mapView: MapView, onSettled: (Double, Double, Double) -> Unit) {
        job?.cancel()
        job = scope.launch {
            var last = mapView.mapCenter ?: return@launch
            var rounds = 0
            while (true) {
                delay(SETTLE_QUIET_MS)
                rounds += 1
                val now = mapView.mapCenter ?: return@launch
                val moved = BikeNearby.distanceMeters(
                    last.latitude,
                    last.longitude,
                    now.latitude,
                    now.longitude,
                )
                if (fingerDown() || moved >= SETTLE_MOVE_METERS) {
                    // 还按着 / 还在动（惯性滑动也算）：把基准挪到当前位置，再等一轮
                    last = now
                    continue
                }
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "fire rounds=$rounds center=${now.latitude},${now.longitude}")
                }
                onSettled(now.latitude, now.longitude, mapView.zoomLevelDouble)
                return@launch
            }
        }
    }

    private companion object {
        /** 轮询间隔，也是「停住」的判定窗口。 */
        const val SETTLE_QUIET_MS = 120L

        /** 一个轮询周期内中心挪动超过这个距离就算「还在动」（米）。 */
        const val SETTLE_MOVE_METERS = 5.0

        const val TAG = "BikeMapSettle"
    }
}

/**
 * 手指状态跟踪：`ACTION_DOWN` 到 `ACTION_UP`/`CANCEL` 之间算「按着」。
 *
 * 只读不拦（[onTouchEvent] 返回 false），地图照常处理手势；存在的唯一理由是
 * [SettleWatcher] 需要知道「用户是不是还在拖」，而 osmdroid 的滚动事件给不出这个信息。
 *
 * 2026-10-19 起顺带识别**单指拖动**（超过系统 touch slop）：一旦用户自己接管地图，
 * 先停掉程序性镜头动画、再回调 [onPan] 让 ViewModel 退出自动跟随。双指缩放不算拖动
 * ——缩放时用户仍以自己为中心，跟随不该断（`ACTION_POINTER_DOWN` 之后整段手势都不判拖动）。
 */
private class TouchTracker(
    private val touchSlop: Float,
    private val onPan: () -> Unit,
    /** 双指按下（缩放开始）：清静默区，但**不**退出跟随（同高德版，2026-12-11）。 */
    private val onPinch: () -> Unit = {},
) : Overlay() {

    var down = false
        private set

    private var downX = 0f
    private var downY = 0f
    private var panned = false

    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                down = true
                panned = false
                downX = event.x
                downY = event.y
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // 双指缩放 / 双指拖动不退出跟随（也不是单指拖动），但要清静默区：
                // 程序性移动开的 1.2 秒窗会把缩放后的 onZoom 一起吞掉（2026-12-11）
                panned = true
                onPinch()
            }

            MotionEvent.ACTION_MOVE -> {
                if (!panned && event.pointerCount == 1) {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (dx * dx + dy * dy > touchSlop * touchSlop) {
                        panned = true
                        // 用户接管：别让自动跟随的缓动继续和手指抢（tap 不算接管，不会到这里）
                        mapView.controller.stopAnimation(true)
                        onPan()
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> down = false
        }
        return false
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) = Unit
}
