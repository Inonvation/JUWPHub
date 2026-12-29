# 共享单车 · 附近车辆地图

作用域：改快趣出行「附近单车地图」「地图底图（高德 SDK 主 · osmdroid 回退）」「停车点 / 围栏图层」时读。规格见 DESIGN §3.9 / §4.23。

> 2026-12-29 从 `ebike.md` 拆出（原两节原样迁移）。出码 / 使用方式 / 车号 / 扫一扫 / 免费时长提醒 / 自动还车见 `ebike.md`；账号登录与用车见 `ebike-account.md`。

## 附近单车地图

- 附近单车地图（DESIGN §3.9/§4.23）的坐标基准是 **GCJ-02**，与高德栅格瓦片同一基准：
  车辆坐标**直接画，不要转换**；唯一要转的是手机定位（WGS84 → GCJ-02），
  唯一实现在 `domain/Gcj02.kt`，漏转或多转一次都会偏出约 500 米。
  刷新只由用户动作驱动（进页 / 拖动停稳 / 点刷新 / 定位成功），**不要加后台轮询**
  ——那是第三方接口，不是自家的。**车辆列表**只留内存不落盘（车随时被骑走）；
  2026-11-18 起平移结果有 **30 秒内存缓存**（`domain/NearbyBikeCache`，最多 8 条）：
  "拖开又拖回"命中就先落地、不转圈，口径（缩小视图与否）要一致。**只有拖动停手**吃它；
  「刷新」按钮、还车后的补查、开锁 / 锁车 / 还车都会清空（`cancelQueriesForRideAction`），
  **别让显式刷新吃到旧快照**。
  **命中判据 = 当次查询半径的一半、且不超过 80 米**（2026-12-12，`NearbyBikeCache.hitRadiusMeters`）：
  旧版固定 50 米太紧（z18 查了 155 米一圈、拖半屏就 miss，白发 5 个请求）；但**也不能直接拿
  整个查询半径**——环上四个点各自只回最近 20 辆，圈与圈之间的空隙本来就没覆盖，拿 155~350 米
  当命中判据会让"拖一两百米都不重查"（用户 2026-12-12 报「视角要移动好长一段才刷新」）。
  半径 0（老条目 / 视口没量到）视为不覆盖——宁可贵一次请求。
  **先旧后新**：命中且条目已过 `REFRESH_AFTER_MS`（15 秒）就落地后立刻 `startQuery` 补一次，
  前一半时间只吃缓存不发请求；补查期间 `loading` 亮着，那是诚实的"正在更新"，不是空白。
  **别把 `startQuery` 换成 `scheduleQuery`**：后者会再过一遍位移闸门，刚落地就把中心记成
  "查过了"，补查会被自己挡掉。
  **停车点 / 禁停区图层**从 2026-09-28 起有落盘缓存（见「还车点 / 禁停区图层」节末），
  瓦片由 osmdroid 自缓存——两块的清除见同节的「地图缓存」条。
  **「停手」判据 = 手指松开 + 地图中心连续 120ms 没动**（`SettleWatcher`，2026-09-29）：
  ① **别看事件间隔**——惯性滑动时渲染重、帧率低到 5~10fps，事件间隔会超过任何防抖阈值，
  实测一次 swipe 连发 **7** 次查询（费流量 + 列表在地图还在滑时反复重排 = 卡）；改成
  **轮询 `mapView.mapCenter`**，滑行时中心一直在变、与事件密不密无关。
  ② **`scroller.isFinished` 不能用**——实测拖完之后它**一直是 false**（44 轮没变），
  拿它当闸门一个查询都发不出去（这条是踩过的坑，别照直觉改回去）。
  ③ **手指还按着不算停手**（慢拖时中心几百毫秒只挪几米），靠只读的 `TouchTracker` overlay
  看 `ACTION_DOWN/UP`；它 `onTouchEvent` 返回 false，不拦地图手势。
  ViewModel 侧只剩 30 米位移 / 缩放变化闸门，**别在那里再写一套停手判定**（两处判据会互相打架）。
  **80ms 合并窗口已删**（2026-12-11，用户报「松手后列表慢半拍」）：两条路径回调到
  `onMapSettled` 之前都已经确认相机停住，那 80ms 没有事件可合并；重复信号由 `movedEnough`
  挡（`viewModelScope` 是 `Main.immediate`，`query()` 开工时同步记下 `lastAttempt*`）。
  官方小程序是 drag-end 零延迟发，现在只剩 osmdroid 那 120ms 停手判据的差距。
  **静默区的时间窗已删（2026-12-12）**：旧版程序性移动后开 1.2 秒「一律吃掉」，用户在窗口内
  拖完 / 捏完，收尾回调被无声吞掉、这一片再也不查（用户报「视角停到某块区域老是刷新不出来，
  放大缩小都没有」，日志里连「停手」都不打）。现在只剩两条判据：`CameraSuppressor.beginMove/
  endMove`（高德逐帧 `moveCamera` 期间，边界精确到帧）+ **瞄准点 30 米半径**（收尾回调落在
  瞄准点上，本来也过不了重查闸门）。**别把时间窗加回来**。
  **中心点永远跟手**（同日）：`AmapMapView` / `OsmMapView` 把每次 `onCameraChange` / `onScroll`
  的中心回报给 `BikeMapViewModel.onCenterMoved`，它**只写 `pendingLat/Lng/Zoom`、不安排查询**。
  停手信号丢了也不能让下一次「刷新」/ 定位查上一片——那是「拖过去刷新不出来」的另一半成因。
  **别在 `onCenterMoved` 里读 `uiState` 或打日志**：拖动时 30~60Hz。
  瓦片下载线程 8（`OsmMapView` 里 `setTileDownloadThreads`；osmdroid 默认 2）：拖到没缓存过的
  地方时一屏十几块瓦片要一次下完，这是「地图半天不出来」的主要来源。
**刷新范围**（2026-09-29 用户口径「太多了有点卡」；**2026-10-29 按视口缩放**；
**2026-11-18 收小并加缩小视图闸**；**2026-12-11 下限跟视口、展示上限也跟视口**）：
正常查询的采样环半径 **60~350 米**（`BikeNearby.sampleRadiusMeters` =
`max(60, min(350, 视口半对角线 × 0.8))`）、展示上限 **按视口夹取的 ≤800 米**
（`BikeNearby.displayMaxDistanceMeters`，见下条），叠加层还有屏幕外剔除（48dp 余量）
——**别把这几个数随手放大**，那会同时加重列表与每帧绘制。
**环半径必须跟着视口走**（用户口径「地图放大了范围跟着视图比例同步缩小，避免视界之外的
位置也被刷新」）：放大到只看一条路时半径跟着缩，不再查几百米外；视口半对角线由 View
层在**底图就绪 + 每次相机停稳**时现算、走独立的 `onViewportMeasured` 回调带给 VM。
**下限 2026-12-11 由 150 收到 60**（用户报「放大到一定后，手机窗口外的地方也会进入刷新」）：
150 是绝对距离，z20 的可见半对角线只剩约 110 米，下限比屏幕还大，4 个采样点全落在窗口外。
60 米 = 屏幕边缘的六成，任何缩放下都不出屏，同时仍是簇半径（10 米）的 6 倍。
**别抬回 150**，那等于把「按视口缩放」在最大两档上关掉。
**展示上限也按视口夹**（同日）：`displayMaxDistanceMeters(byBike, zoomedOut, 视口) =
min(档位上限, max(视口 × 1.2, 采样半径 × 1.5))`——放大到 z20 时列表只留眼前这一片，
数量从 100+ 降到 20~40，这是卡顿的主因（列表长度 + 每帧圈数）。视口为 0（还没量到）时
退回档位上限，别把首屏列表裁空。
**视口值随查询落地、不读"当前视口"**（`BikeMapUiState.viewportHalfDiagonalMeters`，
`query()` 开工时记、`applyResult` 写）：筛选开关切换要重算 `rebuildClusters`，用同一份
口径列表范围才不会跳一截。`BikeMapUiState.viewportCapped` 是它的派生值，只给空态解释用。
**视口量的是"没被面板盖住的那块"**（2026-12-11）：地图视图尺寸恒定、让位靠整幅上移
`inset/2`，而 `visibleRegion` / `boundingBox` 给的是整幅视图——底部面板盖掉的下半屏也被
算进半径，量出来偏大 30~40%，放大后正是"采样点落在屏幕外"的成因之一。两条渲染路径
（`AmapMapView` / `OsmMapView`）都收 `bottomInsetPx`（lambda，读面板 + 常驻块高度），
可见区 = `[0, inset/2]` 到 `[W, H − inset/2]`，用投影取中心与右上角算距离。
**别改回"停手时顺带带过来"**（2026-11-21）：那条路只在回调没被静默区吃掉时才走得到，而
进页那次定位是程序性移动、回调必被吞——用户没亲手拖过地图之前视口一直是 0，采样环按上限
算、跟随阈值退到 8 米下限（见「蓝点实时更新 + 镜头跟随」）。
**缩小到整座校区可见（z < `BikeNearby.ZOOMED_OUT_QUERY_ZOOM` = 16.5）时不再大范围刷新**
（2026-11-18 用户要求）：`query` 直接走轻量分支——只查中心一页（1 个请求）、不撒点、不补大桩，
展示上限收到 `ZOOMED_OUT_MAX_DISTANCE_METERS`（600 米）。原来「z < 16.5 撒 8 个方位」那一档
已删（请求更多、还跑在缩得最开的视野上）。**缩放变化也要能重查**：`movedEnough` 除 30 米位移
外还看缩放——跨过 16.5 无条件查（放大回来必须补上大范围那批车），同一档里变化 ≥
`ZOOM_REQUERY_STEP`（0.75 级）才查。
**聚簇口径**（2026-10-29 重做，`BikeNearby.cluster`）：**同名必并 + 两点 ≤ `CLUSTER_RADIUS_METERS`
（10 米）也并**，落点取成员坐标**中位数**。旧版「有名字按名字、没名字按 4 位小数网格」会把
一个 30 辆的停车点切成 3~7 个格子——用户报的「同一个停车点两个数字 / 刷新后一隐一现」就是它，
**别退回网格分组**。**10 米是同日由 15 米收下来的**（用户口径「有些挨得近的停车点也会被
合并到一起」）：2026-09-27 实测 131 个点位在 10 米下仍得到 38 / 30 / 22 / 16 辆那几个大桩
（与 15 米逐组相同），再收到 8 米就会把 30 辆、22 辆的大桩切出零头（29+1 / 20+2）——
那又变成「同一个停车点两个数字」。未标注簇的 key 用落点网格，撞键时补 `#车号`
（列表 key 重复会崩）。**一次落地**（2026-10-29 用户口径「车辆数量一段一段递增刷新，不够稳定」）：
中心回来后**环与补全并行跑、合并完只 `applyResult` 一次**，中途不落列表——旧版「中心先落 →
环再落 → 补全再落」会让同一处停车点的数字 20 → 33 → 45 跳三下。加载期间 `loading` 一直为 true
（副标题就是「刷新中…」），`BikeMapUiState.completing` 这个中间态已删，**别加回来**。
两批结果的合并走 `BikeNearby.mergeBikes`（按车号去重、主批次优先）。
**地图显示方式**（2026-10-29 用户要求，prefs 键 `ebike_map_by_bike`，默认**按停车点**）：
`BikeMapUiState.byBike` 只切展示、**不重查接口**（与两个筛选开关同一口径）。
- **按停车点**（默认）：聚合圈 + 数字，列表是停车点卡（原有形态）。
- **按车辆**：地图逐辆画小车图标（`BikeMarkerOverlay.drawBikes`，图标 **24dp**）。图标
  **预渲染成位图**（`bikeIcon`，按颜色缓存）：一百多辆逐辆画圆 + 字形，拖动时每帧重画会顶不住，
  位图只剩一次 blit。点图标 = 选中这辆车（动作条换成车辆卡、主按钮变「开启」，与点列表行
  同一条路 `onPick`）；列表换成**平铺车辆列表**（`BikeMapUiState.bikes`：与簇同一套筛选、
  不吃 `MAX_CLUSTER_COUNT` 封顶，2026-12-11 起是 `LazyColumn`），选中那辆高亮并滚过去
  （`animateScrollToItem`，见上面「「按车辆」列表走 LazyColumn」那条）。两种列表之间走 `Crossfade`。
- **按车辆模式的范围与请求都更小**（2026-10-30 用户口径「刷新范围和请求少一点避免卡顿」）：
  采样环上限 `BIKE_MODE_SAMPLE_RADIUS_METERS` **250 米**（聚合模式 350）、展示上限
  `BIKE_MODE_MAX_DISTANCE_METERS` **500 米**（聚合模式 800；缩小视图两档都收 600）、环固定 **4** 点、
  **不跑大桩补全**（没有聚合圈、数字没人看）——一次刷新从 9 个请求降到 5 个。别把这几条
  合并回聚合模式的口径，那是给"一屏几十个聚合圈"用的。
  **这一档也不建簇**（2026-12-11）：地图逐辆画、列表吃 `bikes`，`clusters` 没人消费，
  `rebuildClusters` 里直接跳过 `BikeNearby.cluster` 的 O(n²)。配套改动别漏：`focusCar` /
  `tryResolvePendingFocusCar` / 高亮车查找都改成从 `bikes`（未封顶、两模式同源）找——
  还从 `clusters` 找会让扫车身码定位和高亮圈在这一档整片失效。
  **空态与失败提示必须按 `BikeMapUiState.displayEmpty` 判**（`byBike ? bikes : clusters`），
  别看 `clusters`：这一档簇恒为空，只看簇会把"有车"判成「附近没有车」——真机报过的回归
  （`BikeMapUiStateTest` 钉住）。同理车辆卡的"这辆车"与「我的车」坐标也从 `bikes` 找。
  **空态文案按 `BikeMapUiState.emptyReason` 说**（2026-12-12，`emptyReasonOf` 纯函数有单测）：
  旧版按两个开关的当前值猜（"可关掉「只看本校」或「只看可用」"），猜错就把用户引到错的开关上，
  也分不清"接口没回"和"回来了但被筛掉"。现在 `rebuildClusters` 逐道记数（范围 / 本校 / 可用 /
  车型），空态说**实际是哪一道吃光的**并附"N 辆"；`Campus` / `Available` / `Batch` 三档的主按钮
  指向「打开筛选」（`BikeEmptyReason.fixableByFilter`），其余仍指向「回到校区」。
  同时 debug 打一行漏斗 `筛选: 取回 N → 范围 → 本校 → 可用 → 车型（上限 / 视口 / 参照）`
  ——「刷新不出来」先看这一行：是没查、查了没回、还是查回来被筛掉，三种修法完全不同。
- 头行切换按钮在筛选左边（`RideMapModeButton`）：图标显示**当前模式**、按车辆时走主色；
  切换时给一句 Snackbar 说明主动作变成了什么。
- **车号批次与车型标注**（2026-12-11 用户口径）：学校分三批投放，**第二批 `1000006xx` 起、
  第三批 `2` 开头**，两批车型不同。规则在 `BikeNearby.batchOf`（纯函数，`BikeNearbyTest`
  钉住 599/600 边界与异常车号兜底），解析时算进 `NearbyBike.batch`（默认参数，构造点不用传）。
  - **列表**：车号行左上角画一个直角三角形（`RideBikeRow` 的 `drawWithContent`，直角边 =
    缩进宽度——聚合 42dp / 按车辆 14dp，所以不压车号、不改行高），第二批主色、第三批第三色。
    开关 `ebike_highlight_batch`（默认开，快趣设置 → 地图）。
  - **地图上不标**（用户明确要求）：两种显示方式都不加色环 / 角标，别顺手加回去。
  - **筛选**：筛选弹层加三批开关，`BikeMapUiState.batchFilter`（默认全选；**空集合 = 一批
    都不显示**，空态会提示，别把空集合当"全部"）。不落盘——这是"这一次想看哪批"的临时选择。
  - **`focusCar` 在按车辆模式设 `focusCarNum`**，列表据此 `animateScrollToItem` 滚到那一行
    （扫车身码进页 / 车辆卡定位都走它）；聚合模式仍走 `focusKey` 那套卡片滚动，两条互斥。
  - **点车要把镜头带过去**（2026-12-12 用户报「点面板的车辆，地图不会移动到对应车辆」）：
    列表行与地图车标都走 `BikeMapViewModel.selectBike(carNum)`，离镜头中心 ≥ 40 米
    （`SELECT_RECENTER_METERS`）才 `pushCamera`——已经在眼前就别再滑一下，点车标那一下
    一定在画面里，更不该跳。程序性移动的收尾回调被瞄准点吃掉，所以**不触发重查**。
    聚合模式那边点数字走 `onClusterTap`，一直是有镜头的，两边这才对齐。
  - **选中那辆必须在最顶层**（同日用户报「突出显示没在最顶层」）：同一处桩上十几辆车
    坐标只差几米，全部同级时谁后画谁在上，选中那辆会被邻居盖住。高德给它单独一层
    `Z_BIKE_SELECTED`（5.5，低于 `Z_HIGHLIGHT` / `Z_RIDE`），而且**必须用一张独立位图**
    （`AmapMarkerBitmaps.bikeSelected`，白晕 + 选中色描边 + 车标本体画在同一张里）+ 独立 key
    （`bikeSel:`），循环里 `skip` 掉它。三条都是必需的，真机两轮才定位到：
    ① 同一个 key 复用标记只改 `zIndex` 属性 —— 高德不会为已添加的标记重排顺序；
    ② 换成独立 key 仍不行 —— 高德按 `BitmapDescriptor` 分批绘制，而 `descriptorFor` 按位图
    缓存，**所有可用车共用同一个描述符**，同一批里 zIndex 排不开（现象就是"只有外圈能置顶，
    车标本体永远被邻居盖住"）；③ 换一张位图 = 换一个描述符 = 单独一批，层级才真生效。
    栅格路径 `drawBikes` 改成**两遍绘制**——先画所有普通车，最后单独画选中那辆（白晕 + 描边）。
    **别把描边放回循环里**。④ 它还得**每轮删掉重建**（`marker(recreate = true)`）：高德的绘制
    顺序跟"加入那一刻"绑，复用旧标记的话，刷新后这一轮新建的邻居会把它压回去（用户报
    「移动地图刷新后选中车又被顶到下层」）。
  - **取消选中的两条出口**（2026-12-12 用户要求）：再点一次同一行、点地图空白处。两者都清
    页面里的 `pickedCar`——它是选中态的唯一来源（地图高亮 `selectedBikeCarNum`、列表行高亮
    `selectedCarNum`、下方车辆卡 `rideBarKey` 都读它），清一个就全收。
- `bikes` 在 `rebuildClusters` 里与 `clusters` 同源落位；切到按车辆时 `expandedKey` 清空
  （没有卡片可展开），簇卡那套滚动记账在按车辆模式下不消费（`LaunchedEffect` 里有闸）。
- 骑行态让位给还车点时（`showSpots`）地图不画车、面板不摆头行，切换按钮自然不可达。
**大桩补全**（2026-10-29 用户口径 A，`BikeMapViewModel.fillBigSpot`）：接口硬上限就是 20 辆
（v1/v2 都试过，`page/pageSize/rows` 等参数全部无效），所以成员数 ≥ 20 的停车点一定被截断过，
数字靠撒点并集凑、地图中心一动就 28→33→35。做法：挑**离查询中心最近的一处**大桩
（`BikeNearby.nearestTruncatedSpot`，500 米内、只挑一处；**挑桩门槛取 10**——中心那一页只有
20 条，最近的大桩常占不满 20，按 20 挑会漏），以桩心补 **4 个 ±25 米**的偏移查询再合并
——2026-09-27 实测的 38 辆大桩从 20/38 变成 **38/38**，且查询锚在桩上、不随地图中心漂，
数字稳定。补全与环采样**并行发**（挑桩用中心结果，见上条「一次落地」）。结果按簇键缓存
**60 秒**（平移不重发；「刷新」按钮清缓存重拉）。**别改成补所有大桩**
（两处就是 8 个请求）也别删缓存（每次平移都重发 4 个）。
**刷新成本第二刀**（2026-10-01 用户口径「减少地图刷新卡顿」）四条，各有各的代价，
改之前先看清这条挡的是哪一层：

- **解析与聚簇必须留在 `Dispatchers.Default`**：`query` / `sampleAt` 里的 `BikeNearby.parse`
  与 `applyResult`（含 `rebuildClusters`）都包了 `withContext`。响应回来后的解析原本跑在
  主线程（`viewModelScope` 是 Main），一次刷新几份 payload 正好顶在拖动停手那一帧上。
  **别为了"看着干净"把 withContext 去掉**；往这几个函数里加新的重活（排序、过滤、字符串）
  时也留在同一个块里。
  **开关类改动的重算也走后台**（2026-12-11）：`setOnlyAvailable` / `setOnlyOurCampus` /
  `setByBike` 统一走 `rebuildClustersAsync()`（状态先翻、聚簇在 Default），别改回直接调
  `rebuildClusters()`——一百多辆车的 O(n²) 正好压在点击那一帧上，切「按车辆」时最明显。
- **采样点固定 4 个**（`RING_SAMPLE_POINTS`，`BikeNearby.samplePoints(lat, lng, ringCount)`）：
  校区尺度撒 **4** 个对角点，请求数 9 → 5。**2026-11-18 起不再有 8 点分支**：更小的缩放
  整档走缩小视图的轻量查询（只查中心，见「刷新范围」），那 8 个方位已经没有可达区间。
  **别把正常查询的点数改成 0**：z17 在纬度 28.7° 下的视野约 1.1×1.7 公里，比采样环还大，
  只查中心会让地图上只剩中心一小片有车。`samplePoints` 内部仍夹在 4~8（大桩补全也用这条，
  它传 4）。
- **列表与地图的簇封顶 `MAX_CLUSTER_COUNT`（24）**：超出部分在列表尾部给一行
  「还有 N 处更远」。**头部的车辆总数 `bikeCount` 走未封顶的那一份**——它是
  `BikeMapUiState` 里的**存储字段**（不再是 `clusters.sumOf{}` 的 getter），
  所以封顶不会把「附近 138 辆」裁成「95 辆」。改这个上限时两边一起看。
- **列表项有 `key(cluster.key)`**：撒点合并落地会换一批簇，有 key 才按节点移动而不是整列
  按位置重组。**别把它删了**（删了列表在第二次落地时会整体抖一下）。
- 每帧那边的两条：图层先过**经纬度包围盒**（`ZONE_CULL_PADDING_DEG`）再建路径
  （接口固定回 15 个还车点，视野里通常只有三五个）；投影复用同一个 `tmpGeo`，
  不要回到"每簇每帧 new 一个 GeoPoint"。
- **叠加层只在输入真变了才重画**（2026-10-01 用户报「点确认开锁后卡」时定位到这条）：
  `AndroidView` 的 `update` 块**每次外层重组都会跑**（update 的 lambda 每轮新实例，
  跳不过去），历史上它收尾无条件 `view.invalidate()` —— 于是页面上任何与地图无关的状态变化
  （开确认弹窗、按钮 busy、Snackbar、偏好变化）都会整幅重画地图，正好撞在写操作那两帧上。
  现在 update 里先比对 `MapOverlayInputs`（colors / clusters / selectedKey / 三个点 /
  highlightLabel / zones，全是数据类，比较是值比较），**相等就跳过赋值与 invalidate**；
  回调（`onClusterTap` / `onRideTap`）不进比对，每轮照写——它们是闭包，换了不需要重画。
  **别退回无条件 invalidate**；加新的绘制输入时记得一并进 `MapOverlayInputs`，
  漏进去就是"数据变了画面不动"的静默 bug。记账用的 `DrawnOverlayInputs` 是普通持有者，
  **别换成 `mutableStateOf`**（update 跑在 apply 阶段，写状态会再触发一轮重组）。
- **地图让位 = 恒定尺寸 + 整幅平移**（2026-10-11 起，2026-10-14 收口；用户报的
  「车辆卡弹出时地图突变」「拖面板时地图游」「车辆信息卡片进出时弹窗跳动」都是这一族）：
  地图视图**尺寸恒定**（= 整个可用区，`fillMaxSize`，**不带** `padding(bottom = panelHeight)`），
  让位靠 `graphicsLayer.translationY = -(panelHeight + liveBlockDp) / 2`——可见区 = 地图层
  减去被面板 + 底部块盖住的那段，把地图按这段的一半上移，视图中心就落回可见区中心
  （相机中心语义不变）。上半截平移到窗口外的部分由外层 `clipToBounds` 裁掉。
  **为什么尺寸必须恒定**：osmdroid 每次 resize 都重投影、把整幅内容平移 delta/2，视图尺寸
  跟着面板高度走的话，面板一变（拖动 / 夹取）地图就跳一次；平移只是图层变换，不重投影、
  不重绘瓦片。**别把 `padding(bottom = panelHeight)` 加回来**，也别改成逐帧 resize
  （那是 10-01 修掉的掉帧来源）。
  配套件别拆：① 页面结构是 `Box { 地图（恒定尺寸 + 平移）; 贴底的 Column（面板 + 常驻块，
  叠在地图之上）}`——不是 `Column` 里排；② 常驻块高度 `liveBlockDp` 由 `onGloballyPositioned`
  实测（含导航栏内边距），只喂地图平移与 Snackbar 抬升两处（读点各在自己的作用域里，
  每帧写不贵），**不再喂面板上限**；③ 面板上限走固定预留 `BOTTOM_RESERVE_DP`（见上），
  旧版的 `mapReserveDp` / `measuredBlockDp` / `blockAnimating` / `barBlockShrinks` /
  `barHeightTier` / `PANEL_MAX_RATIO` 整套已删，**别当漏项加回来**。
- 量法：debug 下 `BikeMapQuery` 打一行「落地」（中心 → 合并 → 补全三条数、环点数、半径、缩放；
  缩小视图打「缩小视图中心 N 条」、平移命中缓存打「缓存命中」）；
  `adb shell dumpsys gfxinfo <包名> framestats` 看拖动时段的掉帧。
  **展示上限 2026-10-29 收到 1000 米、2026-11-18 再收到 800 米**（用户口径「范围过大可能卡顿」
  与「适当减小到合适范围」）；缩小视图另有 600 米一档。**2026-12-11 起 800 只是"档位上限"**，
  实际值再被这批数据开工时的视口夹一道（见上面「刷新范围」），放大档会明显小于它。
  再压列表长度就动采样环半径（它已按视口缩放），别动簇封顶。

  定位只走平台 `LocationManager`（`ui/ebike/BikeLocator.kt`），不引 Play Services 融合定位。
  `LocationListener` 的四个回调都要写全：少写一个在 26~29 的设备上是 `AbstractMethodError`，
  编译期看不出来。
  **失败分档**（2026-11-21，`LocateResult.Failed.issue`）：权限 / 系统定位总开关 / 无定位服务 /
  等不到读数四档。前两档是用户自己能改的（`actionable`），界面给「去设置」——权限跳应用详情页、
  **总开关跳系统的位置信息页**（`AppPermissions.jumpLocationSettings`，那个开关不在应用详情页里）；
  **进页那条自动定位（`silent`）也只对这两档说一句**：定位关着时地图停在上次的位置、界面上
  一点说明都没有，用户会以为已经定位过。等不到读数不提，点「定位」时自然会看到原因。
  两条容易改坏的口径：**距离的参照点**（有定位按用户位置、否则按地图中心，而且 UI 必须
  把参照点写出来，别让「473 米」在拖动后悄悄换意思）；**镜头静默区**
  （`CameraSuppressor` 吃掉程序性移动 30 米内的中心回调，否则「点分组→移动地图」会马上
  触发一次重查，把用户刚展开的列表换掉）。改这两处前先看 DESIGN §3.9 的对应行。
  车号回传只有一条通道：地图页 `setResult(EXTRA_PICKED_CAR_NUM)`，**别改回进程级单例**
  （单例会被任何一个还活着的出码页实例抢走，用户眼前那页空手而归）。
  面板高度存在 `BikeMapViewModel.panelHeight`（VM 状态，不是页面局部 `remember`；2026-12-11 起
  从 `BikeMapUiState` 挪出来，读法见本文件「面板高度是逐帧热值」那条），拖动回调传增量。
  这两条的理由都写在 DESIGN §3.9 的表里。
  **刷新按钮的 loading 占位必须继续吃触摸**（2026-10-18 修「连点刷新会双击放大地图」）：
  `RideBikePanel` 头行在 `state.loading` 时把按钮换成转圈，那个 40dp 槽位要挂
  `pointerInput { detectTapGestures(...) }` 吞掉单/双击；否则第二下会穿到下面的 osmdroid
  地图，被当成双击缩放。`IconButtonSmall(enabled=false)` 同理也要吞触摸。
  两种形态外面套一层 `AnimatedContent` 交叉淡入（2026-10-19），外层固定 40dp——
  加载一次头行别闪。
  **写动作开始先取消地图查询**（`BikeMapViewModel.cancelQueriesForRideAction`）：开锁 / 锁车 /
  还车共用连接池，高峰期不要让还在飞的附近车辆/图层请求排在写请求前面。
  **取消 ≠ 查过了**（2026-11-19）：`cancelQueriesForRideAction` 掐掉在飞的查询后要同时把
  `lastAttempt*` 清空（闸门退回"没查过"）并置 `queryCancelledByAction`，动作结束（busy 非空
  → 空）时 `resumeQueryAfterAction` 补查一次。旧版只清 `loading`，闸门记着"这一片查过"——
  拖到新片区再开锁，屏幕上是上一片的车、30 米内微调全被吞；首查被取消时列表永远停在
  「正在查附近的车」。
  **用户接管地图要清静默区**（2026-11-19）：`CameraSuppressor.clear()` 在两条路径的
  `onPan` 回调里调——程序性移动开的 1.2 秒时间窗会把用户拖动的收尾回调一起吃掉，拖完不重查。
  蓝点实时更新 + 镜头跟随（2026-09-26 / **2026-10-19 加跟随** / **2026-11-19 数据跟上 + 回中按视口算**
  / **2026-12-11 坐标出 uiState**）：页面可见期间（`repeatOnLifecycle(STARTED)`）
  挂 `BikeLocator.updates` 连续定位流，走 `onUserLocationChanged`——挪蓝点与「距你」距离；
  **蓝点坐标只写 `userDot` 独立流、不写 `uiState`**（2026-12-11）：这条读数每 2 秒一条，
  挂在 `uiState` 上等于每 2 秒把整页（含列表里每张卡）重组一遍，步行 / 骑行时持续掉帧。
  页面里需要"用户在哪"的几处（定位按钮 active、距离参照）读 `uiState.userLat`，那是
  **最近一次一次性定位的落点**；要实时值时（`refreshNearUser` / 查询锚点 / 跟随回中）
  VM 内部读 `_userDot`。**人车距离（骑行开始 / 远程开锁后是否跟随）走 `rideNearUser` 布尔流**：
  它只在跨过 `RIDE_NEAR_USER_METERS`（100 米）时翻一次，页面不会因此重组；**别退回页面里
  拿 `state.userLat` 自己算**——那个值不实时，走到车边的转折判不出来（`LaunchedEffect` 的
  key 也不会再变）。
  **跟随态下蓝点离视口中心超过 `BikeNearby.followRecenterMeters(视口半对角线)` 才把镜头
  平移过去**（`pushCamera(animated = true)`）：`min(60 米上限, 半对角线 × 0.3)`、下限 8 米。
  **2026-11-19 由固定 8 米改成按视口算**（用户口径：步行时每 6 秒一次缓动、地图一直在追）：
  z17 默认视野算出来贴着 60 米——镜头运动少了七成，动的那一次有明确理由；放大到只看一条路
  时跟着收到 8~20 米。**下限别抬**（8 米是站定抖动的安全线），**上限别放回 100+**（蓝点离
  中心太远，用户以为地图没跟着）。**视口尺寸必须自己量到**（2026-11-21）：由 View 层在底图
  就绪 + 每次相机停稳时回报（`onViewportMeasured`），别只在「停手」时学——进页那次定位是
  程序性移动、停手回调被静默区吞掉，用户不拖图就永远是 0，整个会话退到 8 米下限。
  **缓存定位不算镜头锚点**（2026-11-19 修用户报「进页视角不在我的位置」）：进页那条一次性
  定位与连续定位流的开场读数都可能来自**缓存**（`source="session"`，五分钟内的上次定位），
  缓存点与实时读数能差三四十米——若拿缓存点当 `followCameraLat/Lng` 记账，回中阈值就把实时
  读数压在阈值内，镜头永远不再向蓝点收敛，蓝点带着精度圈停在偏离中心的位置（真机复现：
  冷启动后蓝点恒在中心针下方约 30 米）。口径：缓存读数只挪蓝点、镜头先落到缓存点
  （比停在旧视野强）；`followCameraLat/Lng` 保持 null，**第一条实时读数无条件收敛一次**，
  之后才进入「阈值内不动」的口径。`onLocated` / `onUserLocationChanged` 的 `fromCache`
  参数与 `LocateResult.source == "session"` 一一对应，别按坐标自己猜。
  **一次性定位自己收敛，别只等连续定位流**（2026-11-21 修用户报「进页卡在上一次的定位
  缓存位置，手动点定位按钮才过来」）：缓存读数落地后 `RideScreen.locate` 再取一条实时读数
  （`BikeLocator.currentLocation(acceptCached = false)`）把镜头与蓝点一起带过去；第二段
  静默、不占 `locating`。**只在两者差得超过这条读数自己的精度时才带**（`shouldRecenterFromCache`，
  下限 30 米，有单测）——第一条实时读数常常是先到的网络点，无条件收敛会把站定的人拽走。
  为什么不能只等流：流里的同一条读次要过 `DotGate`，缓存点是准的 GPS 点、楼里只剩网络点时
  精度差十倍以上 → 被判「明显更粗」整段拒掉，要等 30 秒逃生口（还得有两条连续粗读数）才
  放行，那段时间镜头与蓝点都冻在缓存点。手动点「定位」能立刻好正是因为它走这条不过
  `DotGate` 的一次性路径。**别把这一段删回只等流**。**换了片区域要重查**（2026-11-19 用户报
  「骑车从一个地方到较远的另一个地方，镜头跟过去了，新位置的窗口却没有停车点和车」）：
  `followCameraIfMoved` 里判 `BikeNearby.followQueryDue`——离开**上一次查询中心** ≥
  `FOLLOW_REQUERY_METERS`（300 米，`domain/BikeNearby` 有单测）时把 `pendingLat/Lng` 换成新
  位置并 `scheduleQuery(immediate = true, useCache = false)`，车辆与还车点一起刷新。三条别拆：
  ① 阈值不能取位移闸门那个 30 米（骑行每 2 秒一条读数就超过它，等于变成轮询）；② **`loading`
  期间不叠加**（一次刷新要 1~2 秒，骑得快时这段时间还会来读数，不设闸会反复取消上一笔、
  一次都落不了地）；③ `lastAttempt*` 为空时不在这里补查（首屏与 `onLocated` 各自会发）。
  近处走动仍只挪镜头——红线是「不轮询第三方接口」，不是「跟随期间绝不查」。
  **`pendingLat/Lng`（下一次查询的中心）跟着镜头走，300 米那道闸门只管"要不要现在发"**
  （2026-11-21）：旧版只在闸门放行时才写它，于是跟随骑出两百米后点「刷新」、或开锁 / 还车
  后的补查，查的还是上一片的中心——列表与地图差出一段（与「镜头与数据不同源」同族）。
  用户口径（2026-10-19）：从一个地方开锁骑到另一个地方，地图不能还停在开锁那一刻的位置。
  **骑行结束再补一次重查**（2026-11-09 用户报「还车后停在那个 8 秒结算卡时，当前位置周围
  没有停车点也没有车，非要拖一下地图或点定位」）：`BikeMapViewModel.refreshNearUser()`——
  ride 由非空变空（手动还车 / 自动还车 / 订单在别处结束）时把 `pendingLat/Lng` 拉回
  `state.userLat/Lng` 再 `scheduleQuery(immediate = true, force = true)`，车与还车点这才跟镜头
  对齐（最后几百米常常不到 300 米，跟随那条不会触发，这一下补齐）；**只在跟随态做**（跟随关着
  = 用户自己把图拖到了别处，那一片的视野与数据是配对的，拽回人身上地图反而整片空白），
  没有定位时什么都不做。触发点是 VM 里对 `kvcx.state` 的转折，**不是轮询**。
  打开跟随 = 进页自动定位 / 点「定位」/ **人就在车边时开始骑行**（`RideScreen` 的 phase
  effect 调 `startFollowing`）；关闭 = **用户单指拖动地图**（`TouchTracker` 过系统 touch slop；
  双指缩放不算、点地图不算）、点「回到校区」、点停车点 / 车辆定位 / 按车号找车——
  那些动作表达的是"我现在要看别处"。**远程开锁不打开跟随**（2026-10-19 用户报「点了地图上
  很远的车开锁，视角却回到我的位置」）：开锁时按 `rideBikePosition` 判人车距离，超过
  `RIDE_NEAR_USER_METERS`（100 米）就不跟随、并 `stopFollowing`，镜头留在车上；之后人走到
  车边（距离进入 100 米）才在 `rideCameraFollowArmed` 的 false → true 转折点重新打开。
  小程序方式只有计时、没有本机订单，无从判距离，照旧跟随。View 层先 `stopAnimation` 再回调 `onUserPan`，
  别让跟随的缓动和手指抢。**两枚浮动按钮在地图右下角、面板上沿之上**（2026-10-29 用户口径：
  上「回到校区」、下「定位到我的位置」；底距 = 面板高度 + 底部常驻块实测高度，面板拖动 /
  卡片进出时跟着面板上沿走，**别挪回右上角**）。定位那枚在跟随态走主色底（`MapCircleButton.active`），
  用户一眼知道镜头正跟着自己。挪点口径 `shouldMoveDot`（**明显更粗的
  读数一律不认** + 位移 ≥4 米 + 原地没动但精度显著提升）是防双源交替与站定抖动的，**别删**；
  请求节奏 2 秒一次，别改回 0（费电不讨好）。**「明显更粗不认」是 2026-10-13 修「定位乱跳」加的**
  （`DOT_COARSER_RATIO` 2.5）：网络点在楼群里能偏出几十上百米、位移远超 4 米，只靠位移闸门拦不住，
  蓝点会在准的 GPS 点与粗的网络点之间来回跳；两者都粗（只有网络可用）时这条不触发，照常跟随。
  **「更粗不认」有逃生口 `DotGate`**（2026-11-19 修「进楼后蓝点冻住」）：基准只在读数**被采纳**
  时前进，而人走进楼里、GPS 彻底没有之后，剩下的每条网络点都比旧基准粗 2.5 倍以上 → 全被拒
  → 蓝点永远停在进楼那一刻，跟随 / 精度圈 /「距你」一起停，直到重新拿到 ≤50 米的 GPS 读数。
  逃生口两条同时成立才放行：**连续两条粗读数彼此 ≤80 米 + 已经 30 秒没有任何读数被采纳**。
  缺第一条会把单条跳点放回来，缺第二条会让站定的人被网络点拽走（站定时 GPS 还在刷新基准，
  计时到不了门槛）。别把它简化成"超时就认"。
  **定位流不会因为定位服务关着就结束**（2026-11-19）：`BikeLocator.updates` 原来遇到
  「服务未开 / 没有 provider」发一条失败就 `return@flow`，而收集方跑在
  `repeatOnLifecycle(STARTED)` 里——从通知栏打开定位、Activity 只走 ON_PAUSE，流不会重启，
  整页停摆。现在原地轮询等它恢复（页面不可见时由生命周期取消）。**权限**是另一回事：
  系统设置里补授权限拿不到任何回调，只能靠页面 `ON_RESUME` 重读 `hasPermission` 并翻
  `locationGranted`（那个 state 同时是连续定位流的 key）——别删重读，否则授权后必须退页重进。
  **`onUserLocationChanged` 里不许再调 `rebuildClusters()`**（2026-10-13 删）：簇的距离用查询落地
  时定下的参照点（`anchorLat ?: fetchedLat`），与蓝点实时位置无关——重算结果逐字段相同，纯浪费
  （还在主线程、走动时每 2 秒一次）。停车点距离读的是 `state.userLat`，不经过簇，照常跟着蓝点走。
  **蓝点还画精度圈**（2026-10-13）：`LocateResult.Ok.accuracyMeters` 从 `BikeLocator` 透传到
  `BikeMapUiState.userAccuracyMeters`，`BikeMarkerOverlay.drawUserAccuracy` 按当前投影把米折成屏幕
  半径画淡圆（半径靠投影两个点现算，不引 osdroid 米/像素换算）；0 / 半径不大于圆点时不画。
  **中心针恒显**（2026-10-19 用户口径「移除重合时消失的特性，改成一直显示」）：它表示
  "查询中心"，与"我在哪"是两件事，蓝点落在中心时两枚都画。**别恢复
  `CENTER_PIN_HIDE_RADIUS_DP` 那条藏针逻辑**。
  **定位点 / 中心浮标走官方小程序样式**（2026-10-19，用户给了官方截图）：用户点 =
  **绿色实心圆**（`#55B837`，5dp）+ 1dp 白描边 + **11dp 淡绿平铺光晕**（`#63C46B` @30%），
  不再是主题色径向渐变；中心浮标 = **黑色圆头**（9dp）+ 中央薄荷绿点（3dp，`#63D099`）+
  0.8dp 黑色短杆（17dp），**没有白色水滴描边**；针尖仍落在视图中心。色值是官方截图取样，
  **不跟主题走**（地图瓦片始终浅色）。改尺寸 / 色值前先看 DESIGN §3.9「定位」「地图中心针」。
  蓝点朝向（2026-10-08 建链；**2026-10-19 二次改形态：实心小箭头**，用户对照官方截图）：
  同一段生命周期里并挂 `BikeCompass.heading`（`ui/ebike/BikeCompass.kt`）罗盘流，只走
  `onUserHeadingChanged`——只转蓝点本体上的箭头，同样不移镜头、不重查。
  形态沿革：**饼形锥（两层）→ 光晕外沿弧段（11→14dp 环弧，10-19 上午）→ 实心小三角
  （`drawHeadingArrow`，10-19 用户口径「参考官方小程序，是一个实心的小箭头」）**。箭头 =
  8dp 尖端 / 3.5dp 底边 / 3dp 半宽的实心三角（用 `userDot` 绿），底边压在圆点内部、由圆点的
  白描边盖住接缝，绘制顺序 光晕 → 箭头 → 圆点 + 白描边。**别改回饼形锥，也别改回环弧**
  ——两版都因为"在绿点圆底上染色 / 形状不像官方"被否。
  语义是**罗盘朝向**（手机顶边指北偏角，站定也显示），不是 GPS 行进方向。四条硬口径：
  ① 传感器读数**必须节流**（流内已做：低通 0.15 + 变化 >2° 且 ≥100ms 才发，≈≤10Hz）——
  heading 的终点是 `MapOverlayInputs` 值比对 + 一次整幅重绘，高频直通就是复刻 10-01 掉帧；
  ② `userHeading` **必须进 `MapOverlayInputs`**（新绘制输入进比对是红线）；
  ③ **朝向走独立流 `BikeMapViewModel.userHeading`，不进 `BikeMapUiState`**（2026-10-13）：
  `RideScreen` 整页读 `uiState`，朝向挂在状态对象上会让 ≤10Hz 的跳动每下都重组整页（含车辆列表）；
  现在由 `OsmMapView` 自己收（`userHeadingFlow`），重组范围收在地图层；
  ④ 屏幕旋转档取 `DisplayManager.getDisplay(Display.DEFAULT_DISPLAY)`——
  **别改成 `SensorManager.getDisplay`**（API 30 起，minSdk 26 直接 NoSuchMethodError）。
  remap 轴向映射按官方示例口径（ROTATION_0 → AXIS_X/AXIS_Y …），`remapAxes` 有单测钉住；
  设备无磁力计 → 空流，蓝点退回无方向圆点，调用方零降级分支。
  启动姿势与二级页恢复见 `nav-window.md`（`MainActivity` 是 `standard`，不是 `singleTask`）。
落状态**一次落地**（2026-10-29 改；旧版 2026-09-27 的「中心先落、撒点再落」已作废）：
中心回来后环采样与大桩补全并行跑，合并完只调一次 `BikeMapViewModel.applyResult`。旧口径
「先落中心那 20 辆、别等撒点」被用户否掉了——同一处停车点的数字会 20 → 33 → 45 一段段往上跳
（「一段一段递增刷新，不够稳定」）。代价是首屏多等一个环的往返（~0.45s），`loading` 一直为 true。
**别改回两拍落地**，也别把环改成与中心并行（稀疏区域会白发 4 个请求）。

- 瓦片源三处硬口径（`ui/ebike/OsmMapView.kt`）：① **URL 别加 `scl=2`**——2026-09-27 试过：
  它回的是"无注记纯底图"（路网齐全、地名全没），真机上用户第一眼就报"名称没了"、当天撤销。
  带注记的只有 256px 版（按 512 声明渲染、略发虚），当前取舍是**注记优先**；要又高清又有
  注记得换方案，栅格这条路没有。② `Configuration.expirationOverrideDuration` 必须自己设：
  osmdroid 6.1.18 不解析 `Cache-Control`（拆包确认），默认不过期、旧图永远不换新，现设 7 天。
  ③ `tileFileSystemCacheMaxBytes` / `tileFileSystemCacheTrimBytes` 也要自己设：osmdroid 默认
  上限 600 MiB、回收目标 500 MiB，现设 60 / 50 MiB。**别把这两行删了**——默认值下瓦片能
  把 `cacheDir` 占到半个 G，而系统清理时机不可控。

- 「只看本校」（2026-09-27）：默认开的持久开关（`ebike_map_only_our_campus`，与「只看可用」
  同一套 VM 口径：数据在手、只重算簇不重查接口）。筛选口径是**校区名白名单 + 校区围栏
  双条件**（`BikeNearby.isOurCampusBike`）——快趣同时服务隔壁江西师大，两校车队坐标最近处
  只隔约 150 米，都在 2 公里展示上限内。校区字段实测：本校全部是「南昌工程学院」
  （servicesiteId=72，学校更名后运营方台账仍是旧名），师大全部是「江西师大」；
  白名单关键词是「南昌工程学院」「水利电力」，**空名放行**（缺数据不下断言，与电量的
  容错同一口径）。**围栏顶点（`BikeNearby.CAMPUS_FENCE`）是 GCJ-02**，与车辆坐标同基准，
  点内判定与地图绘制都直接用，**不要再过 Gcj02**（转一次偏 500 米）。顶点 2026-09-27 按
  **运营方官方运营区域**确定（用户对照官方小程序逐边指认、当天又按真机反馈复核偏差）：
  西沿天祥大道、北沿瑶湖西二路、东沿瑶湖西大道、南沿**瑶湖西一路**；顶点取四条界路的
  **中心线**（高德 z17/z18 瓦片按路面色带逐列提取，25 点），四个角点即路口（西南=出环岛、
  东南=一路×大道、东北=二路×大道、西北=天祥×二路信号灯）。131 实测点全在栏内、师大与
  工业职院全在栏外（`BikeNearbyTest` 钉了代表点）。初版凭截图配准曾整体偏 30~70 米、
  南边还把"校园南缘路"当界路——**要改顶点就重新按路网中心线提取，别目测挪**（工具
  `tools/campus-fence/extract_fence.py`：重抓 z17 高清瓦片→提四条路中心线→解路口→对账
  现行围栏与 131 点 fixture，跑法见脚本头；fixture 在 `app/src/test/resources/`，
  `BikeNearbyTest` 全量回归）。瑶湖西二路
  东段与瑶湖西大道同时是师大活动区域的边界，两校围栏相邻不重叠。地图上围栏由
  `BikeMarkerOverlay` / 高德 `AmapLayers` 画在最底层（半透明填充 = **浅蓝 #64B5F6 alpha 0.30** +
  蓝描边 #3D8BEF，dash/空 7/4dp，仿官方包裹样式；**别用主题深青**——深青 0.32 / 提亮 30% 的青
  真机都嫌"深、压暗"，2026-09-27 定稿直接换浅蓝色系）。**2026-11-18 起开关也管画不画**：
  关掉「只看本校」时校区描边一起隐藏（用户口径「筛选没有选择只看本校时，地图的校区描边同步
  不显示」）——`showCampusFence` = `onlyOurCampus` 经 `BikeMapHost` 传到两条渲染路径，并进
  `MapOverlayInputs` 比对（漏了就是开关切了画面不动）。两档地图的围栏都要跟这个布尔量走，
  **别只在其中一条路径上加条件**。

- **还车点图层的校区上下文按"查询中心在不在围栏内"定**（2026-12-12）：`queryZoneList` 的
  还车点 / 禁停区是**按车号所属校区**出的，拿哪辆车当上下文就决定了画哪座校区的点。
  `zoneContextOf(bikes, lat, lng)` 的规则：只看本校**开着且查询中心在围栏内**时只认本校车，
  一辆都没有就回 null（调用方沿用 `lastZoneCar`）——**别再退回"最近的那辆"**：那一带的最近车
  可能是马路对面师大的，图层会被整层换成师大那批点、画在几公里外，本校这边一个「P」都不剩
  （用户 2026-12-11 报的「停车点都刷新不出来」）。人真骑到另一个校区（中心在栏外）时才跟着
  当地车号换，`applyZones` 那边本来就不对别校图层套本校围栏。
  `pendingZone` **有上下文才清**：旧版先清后判，首次进页落在没车的地方时这次图层请求永久丢失，
  这一片会一直没有还车点，直到某次查询碰巧回了至少一辆车。

- **图层整库拉取 + 按校区落盘**（2026-12-12 用户口径「加停车点缓存，让刷新更快更高效」）：
  `queryZoneList` 的 `rows` 是**分页大小**，不是固定 15——`rows=100` 一次就能把整个校区拿回来
  （实测本校 53 个点、56.5 KB；换任意查询点返回同一批 53 个、点位 `id` 一致；更大的校区由
  `KqcxSessionRepository.queryZones` 翻页补齐，上限 4 页）。**别再退回 15**：那等于地图上永远
  只有最近 15 个「P」，另外 38 个点从没画出来过，而且拖 100 米就换 5 个（P 会整批跳）。
  缓存口径随之从"查询中心 + 50 米覆盖"改成**一个校区一条整库**（`ZoneCacheEntry.campusName`
  是唯一命中键，最多 4 个校区）：进页读盘即画、拖到哪儿都命中。**命中不等于不发请求**：
  超过 `ZoneCache.REFRESH_AFTER_MS`（30 分钟）仍要后台核对一次，用户问过「停车点有变更缓存
  也会跟着变吧」——答案是"先画上、半小时内一定核对过"，「刷新」按钮 `force` 立刻重拉。
  核对失败按 `ZONE_RETRY_MS`（2 分钟）静默，否则每次停手都会重试一次。老缓存文件没有 `campus` 列，`ZoneCacheStore.load()` 会把它们丢掉（口径不同，
  留着会画出残缺的一批），代价只是升级后重拉一次。
  **`KvcxZones.merge`** 按点位 `id` 去重（没有 id 的老数据按坐标），禁停区按首个顶点去重。
  53 个点多于旧的 15 个，绘制靠既有的包围盒剔除（`ZONE_CULL_PADDING_DEG`），骑行态列表仍只取
  最近 `SPOT_LIST_LIMIT` 条——**别把这两个上限删了**，否则真机每帧要重投影 53 块多边形。

## 地图底图（高德 SDK 主 · osmdroid 回退，2026-11-17）

天地图那一档已整体删除（校区楼栋名缺失、校名仍是旧的「南昌工程学院」）。现在是两条渲染路径，
**同一份参数契约**，`ui/ebike/BikeMapHost.kt` 二选一，`RideScreen` 只跟 host 打交道。

- **主路径 = 高德官方 3D SDK**（`com.amap.api:3dmap`，`AmapMapView`）。矢量底图，校名与
  楼栋名都是新的，任意缩放清晰。设置弹层「地图」区的开关**默认开**（`amapChoice = agreed`）。
- **回退路径 = osmdroid + 高德栅格**（`OsmMapView`，`AmapRoadHD9` / style=9 / 相机 20）。
  回退判据两条：
  ① **5 秒内没等到 `onMapLoaded`**（`MapsInitializer.initialize` 返回 void，key 校验在服务端
  异步做，问不出来；2026-11-19 由 10 秒收到 5 秒——用户口径：key 失效时盯着绿色占位太久；
  代价是网络极慢时可能误降级，下次冷启动会重新试官方 SDK）。
  ② **`MapView` 构造 / `onCreate` 抛异常**（2026-12-12）：SDK 的 `AeUtil.loadLib` 自己 catch
  掉 `UnsatisfiedLinkError`、只返回 false，所以 so 加载失败**不会**从 `initialize` 冒出来，
  崩点在建视图那一步——16 KB 页设备上 `libAMapSDK_MAP` 是 4 KB 对齐，走的就是这条。
  `AmapMapView` 把构造与 `onCreate` 一起 `runCatching`，失败即报 `onSdkUnavailable`；
  `AmapMaps.prepare` 的返回值同步改成「`initialize` 抛了就是 false」。
  回退是进程内的，下次冷启动重试；地图角上
  显示「高德地图不可用，已用基础底图」。设置里把开关关掉再打开 = 手动重试。
- **标记是位图**：高德走 OpenGL，没有自定义 Canvas overlay 的口子，聚合圈 / 车标 / 蓝点 /
  高亮 chip / P 全在 `AmapMarkerBitmaps` 里离屏渲染，尺寸口径与 `BikeMarkerOverlay` 逐项
  对齐——**改视觉必须两边一起改**。围栏 / 禁停区 / 还车点范围走 `Polygon`（原来的虚线描边
  做不出来，现在是实线），精度圈走 `Circle`（半径单位就是米）。
- **闪屏**：`MapView` 是 SurfaceView，首帧之前那块是它自己的底色（偏白）。`TextureMapView`
  + alpha 淡入试过——动画掉帧，**已改回 `MapView`**；闪屏用「与页面同色的不透明占位 +
  `onMapLoaded` 后 180ms 淡出」盖住。
- **惯性缩放两条路径共用一份口径**（2026-12-12，用户要求「高德地图官方那种体验感」）：
  `ui/ebike/BikeZoomInertia.kt` 用 `ScaleGestureDetector` **只观察**（不接管 SDK 缩放、
  不关缩放手势），`onScaleEnd` 取最后 100ms 的跨度变化，`zoomInertiaDelta` 折成级别差
  （跨度翻倍 = 1 级，等效时长 180ms，封顶 1.8 级）。高德路径用 `animateZoomBy` +
  `CameraUpdateFactory.zoomBy(step, focus)`；栅格路径用 `animateZoomByOsm` + `zoomAround`
  （osmdroid 没有 `zoomBy(focus)`，按「焦点下的经纬度缩放后仍停在同一屏幕位置」反推新中心）。
  两条都 340ms、同一条缓动曲线。手指落下（`onGestureStart`）立刻 cancel。
  **2026-12-12 调参记录：首版 120ms / 1.2 级 / 280ms 用户「太弱」→ 260ms / 2.5 级 / 400ms
  用户「太强」→ 现在 180ms / 1.8 级 / 340ms**。别再往两头调。
  思路取自高德官方 `amap-demo/android-gesture-zoom`（ScaleGestureDetector + 焦点缩放）
  与 Mapbox `MapGestureDetector` 的 `onScaleEnd` 速度动画。
  **别改成 `zoomTo`**：那会以视图中心缩放，捏合时画面往中心拽。惯性期间
  `suppressor.beginMove()` 吞掉逐帧回调，结束后补一次 `settleCallback`。
  **栅格路径的 `setOnTouchListener` 必须返回 false**：只观察，osmdroid 自己的手势照常处理。
- **相机**（2026-12-12 改口径，取代 2026-11-18 的「照抄 osmdroid」）：
  **时长按距离 + 缩放变化分档**（`cameraAnimDurationMs`，两条渲染路径共用）：
  ≤150m 260ms、≤600m 420ms、更远 600ms；缩放每级再兜 140ms、封顶 600ms。
  曲线在高德路径是 `PathInterpolator(0.4, 0, 0.2, 1)`（FastOutSlowIn，起步快、收尾稳）；
  osmdroid 的 `animateTo` 只吃时长、插值固定 `AccelerateDecelerate`，回退路径接受这点差异。
  旧版固定「只平移 1000ms / 带缩放 400ms」，点一辆 40 米外的车也要滑满一秒，用户 2026-12-12
  报「缩放或移动地图体验生硬」。**别再退回固定两档**。
  **相机请求必须等 `onMapLoaded` 之后再执行**——高德首帧会重置相机，早发的会被吞掉
  （症状：进页面不跟到我的位置）。
- **进页的镜头与数据同源**（2026-11-19，修「刚进快趣出行有时看不到停车点和车」）：
  `BikeMapViewModel.initialViewport` 阻塞读一次（进程内 5 分钟内的定位 → 落盘的上次定位 →
  上次视野 → 校区中心），**建图中心（`initialCenter` / `initialZoom`）与首屏查询中心（
  `pendingLat/Lng/Zoom`）都用它**。`AmapMapView` 里**不许再自己 `moveCamera`**（旧版有个
  `centeredOnUser` effect：定位一回来就落镜头，而查询中心还停在上一片——镜头动了数据没动）；
  镜头只有两个入口：建图中心 + VM 的 `camera` 请求。同理，`onLocated` 的查询要过位移闸门
  （进页那次定位通常就落在 `initialViewport` 上，重复查只是多 5 个请求），
  而 `scheduleQuery` 的 `force` 只留给「刷新」「骑行结束补查」这类用户明确要最新的路径。
- **「P」还车点不接点击**（2026-09-29 用户口径，2026-11-18 在高德路径补齐，同日返工一次）：
  它常和聚合圈压在一起，接点击只会挡着选车。osmdroid 那边是命中测试直接跳过它
  （`BikeMarkerOverlay.onSingleTapConfirmed`）；高德**没有**「Marker 不参与命中」的开关，
  所以在 `setOnMarkerClickListener` 里对无载荷标记（P / 选中圈 / 高亮 chip）按**手指真实
  屏幕坐标**（`lastTouch`，高德的点击回调只给 Marker、不给坐标）重算一遍
  `AmapLayers.clickTargetAt`：只有图标真的盖住手指的可点标记才转发，其余一律消费掉什么都不做。
  **半径按各类图标自己的半径给**（聚合圈 15dp / 车标 12dp / 我的车 21dp）。第一版用的是
  24dp 宽松半径，结果「点 P」会打开十几 dp 外的数字，用户反馈「停车点还是能点」——别改回去。
  也**别退回 `else -> false`**：那会让选中圈挡住自己的车标，选中的车再也点不动。
- **P 图标给数字让位**（2026-11-18 用户报「点击后 P 图标遮住车辆数量图标」）：`AmapLayers.refreshSpotBadges`
  在**屏幕距离** 24dp 内发现可点标记（聚合圈 / 车标 / 我的车）就把 P 收起来（`isVisible=false`）。
  判据必须是屏幕距离，不是经纬度——同一对标记在 z16 与 z19 下的间距差十倍。重算时机两处：
  `rebuild()` 之后、以及**相机停稳**（`settleTick`）——缩放变了但数据没变时也要重算。
  **`settleTick` 只在用户手势停稳 / 程序性动画结束后各 +1 一次**（2026-12-12）：逐帧
  `moveCamera` 期间 `onCameraChangeFinish` 每帧都会来，旧版在它开头无条件 +1，等于整段
  相机动画里每帧都把几十个标记的屏幕距离全算一遍，正好压在动画那几帧上。现在
  `suppressor.isMoving` 为 true 时**直接 return**（连视口投影都不算），动画结束后由
  `camera` effect / 惯性协程的 finally 各补一次。别把这段删回"每帧都算"。
  被收起的 P 同时从命中测试里消失，与上面那条「P 不接点击」互补。
- **蓝点 / 朝向不进 Compose 状态**（2026-12-12）：`AmapMapView` / `OsmMapView` 都不再
  `collectAsState`，改用 `LaunchedEffect` + `combine(userDotFlow, userHeadingFlow)` 直接写
  图层（高德 `layers.updateUser`、栅格 `overlay.userPoint` + `invalidate`）。罗盘 10Hz
  走状态会让 `AndroidView.update` 每 100ms 跑一遍（含 O(n) 的图层比对），拖动时正好
  叠加在渲染上。`MapOverlayInputs` 里蓝点/朝向恒为 null / 0，**别加回去**。
- **停手判定**：高德的 `onCameraChangeFinish` 就是「相机真的停住」，比 osmdroid 那个 120ms
  轮询准，所以高德路径不用 `SettleWatcher`；程序性移动仍由 `CameraSuppressor` 吃掉，
  `aim` 存的就是 GCJ-02（两条路径同基准，没有显示基准转换了）。单指拖动仍自己看 touch
  （`MapTouchTracker`）用来退出自动跟随。
  **`onUserPan` 一次手势只报一次**（2026-12-12）：`onScroll` 每帧都会来，旧版每帧都调
  `onUserPanned`（写一次页面状态）。现在 `panReported` 在 `ACTION_DOWN` 重置、
  `onScroll` / `onPan` 里 CAS 只报一次。
- **停动画只在按下与程序性动画期间**（2026-12-12）：`onScroll` 每帧都会回调，旧版在它里面
  无条件调 `aMap.stopAnimation()`，把 SDK 的惯性滑动（fling）也逐帧掐掉，松手就定住。
  现在 `ACTION_DOWN` / `POINTER_DOWN` 停一次（`MapTouchTracker.onGestureStart`），`onScroll`
  只在 `cameraAnimating` 为 true（程序性动画还没退出）时补停一次，动画结束后绝不再停。
  **别把 `stopAnimation` 加回 `onScroll`**，也别退回"每次手势只停一次"的写法——那样
  SDK 吞掉 `ACTION_DOWN` 时手指按不住正在跑的动画。
- **高德的手势必须挂 `aMap.setOnMapTouchListener` / `setAMapGestureListener`，别挂
  `mapView.setOnTouchListener`**（2026-11-19 修用户报「走两步镜头就被拽回当前位置、拖图也
  甩不掉」）：高德 `MapView` 是 FrameLayout，图面是它构造函数里 `addView` 进来的子 View，
  拖动事件先被子 View 消费，父级的 `OnTouchListener` **一次都收不到**（`ViewGroup` 只在没有
  子 View 接手时才走自己的 `onTouchEvent`）。后果是 `MapTouchTracker` 从不触发 →
  `onUserPan` 从不回调 → 跟随一直开着，人每走 `FOLLOW_RECENTER_METERS`（8 米）镜头就平移一次；
  同一份坐标还喂着「P 被点中时按真实手指位置重算命中」，那条也一起失效（`lastTouch` 恒为 0,0）。
  另注意 SDK 转发触摸时先 `removeMessages(14)` 再投递最新一条（`AMapDelegateImp.onTouchEvent`），
  `ACTION_DOWN` / `MOVE` 会被后到的事件挤掉，所以还要一路 `AMapGestureListener.onScroll`
  （SDK 的手势引擎真的把地图拖动了才回调，纯 MotionEvent 路径，程序性相机动画不会触发），
  两条都通到 `onUserTakeOver`。**捏合缩放可能也走 `onScroll`**：那一下同样算"用户自己在看图"，
  退出跟随是对的，别为此再加指针数判据。
- **拖动帧率**（2026-11-18 用户报「高德下拖地图还是卡卡的」）：矢量底图每帧要重算几何 +
  排文字，比栅格贵是固有的，只能把每帧的量压下去。已做的五处，动到任一处先读对应注释：
  1. `AmapMaps.prepare` 关地形 / 等高线（进程级，必须早于 `initialize`）；
  2. `AmapMapView.trimBasemapLayers()` 关室内图 / 路面箭头 / 施工路段 / 导航标注 / POI 触摸命中；
  3. **3D 楼块保留**（2026-11-19 用户要求补回「建筑物的显示」）：`showBuildings(true)` 在
     `onMapLoaded` 里设（官方要求，早调会被首帧重置）。2026-11-18 为压拖动开销关过一版，
     用户随即报「楼没了」——校园尺度下楼体是辨认方位的凭据，**别再关**；要省拖动开销动其余几条。
  4. 还车点 / 禁停区轮廓在 `KvcxZones.capped()` 里抽稀到 16 / 40 个顶点（见 `PolygonSimplify`，
     解析与缓存读回都走它）；
  5. 地图整幅平移的 `translationY` 取整像素（SurfaceView 落在半像素上合成要重采样）。
  6. **图层重建只动变了的**（2026-11-18 二轮）：多边形按 `PolygonsKey` 指纹跳过整段重画
     （聚合圈每次拖动停手都刷新，而围栏 / 禁停区 / 还车点范围几乎不变）；标记的
     position / icon / zIndex / object 逐项比过再写，图标没换就不 `setIcon`（省一次纹理重绑）。
  7. **底图首帧之前不落标记**（2026-11-19）：`AndroidView.update` 里 `mapLoaded` 为 false 时
     直接跳过 `rebuild` / `updateUser` 并把 `drawn.value` 清空，`onMapLoaded` 翻转后的那一轮
     重组一次画齐——否则 `drawn` 会把"已画"记在一个还没出图的图层上。
  **剩下的卡顿是矢量底图本身的每帧开销**（几何装配 + 文字排版 + 标注避让），不是我们的图层。
  还能往下压的三条，都有代价：自定义地图样式砍 POI 标注（最大头，要在高德后台生成样式
  并与 key 绑定）、把地图视图高度缩到可见区（省约 25% 像素，但要动面板与地图的布局契约，
  风险中等）、视口过滤车标（见下）。
  **渲染帧率是动态两档**（2026-12-12，用户要求「跑满 120 帧」+「性能不变的前提下省电」）：
  交互 / 镜头动画 / 惯性期间 `AMAP_RENDER_FPS_ACTIVE`（120），停稳 `IDLE_FPS_DELAY_MS`
  （800ms）后降到 `AMAP_RENDER_FPS_IDLE`（30）。静止时画面没有动画，30fps 与 120fps
  观感一致，渲染频率省四倍；手指按下（`onGestureStart`）、`onScroll`、`onCameraChange`、
  `camera` effect 都会立刻升回 120。**别把两档合成一档**，也别把 IDLE 降到 30 以下
  （SDK 下限未知）。`applyFps` 只在值真变时调 SDK，别每帧设。
  **视口过滤车标没做**：高德 GL 渲染器自己按视口裁剪覆盖物，做了只会多一轮"拖回去要补回来"
  的增删抖动。
- **缓存**：高德 SDK 的瓦片在 `getExternalFilesDir(null)/amap`，与 osmdroid 的 `cache.db`、
  停车点 JSON 一起在 `EbikeMapCache` 里统计与清除。
- **R8**：`proguard-rules.pro` 必须 keep `com.amap.api.**` / `com.autonavi.**`，否则 release
  地图空白、点击无响应（Java 层要经 JNI 回调）。改混淆规则后必须装 release 包冒烟到地图页。
- **点验**：进页面不再闪白；**第一屏就有车标与还车点**（不再需要拖一下才出来）；楼体可见；
  底图显示「江西水利电力大学」；车标 / 围栏 / 还车点 / 蓝点与底图
  对齐；捏合能到 20 级；骑到 300 米外时车与还车点跟着换一批；设置里关掉开关后重进是栅格底图。

