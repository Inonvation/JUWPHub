# 共享单车 · 免费时长提醒 · 自动还车

作用域：改快趣出行出码（使用方式 / 车号 / 扫一扫）、免费时长提醒、自动还车时读（「精确倒计时」已删，见同节墓碑）。规格见 DESIGN §3.9 / §4.23 / §4.32。账号登录 / 用车 / 卡券 / 设置见 `ebike-account.md`；附近单车地图 / 地图底图 / 图层见 `ebike-map.md`。

## 使用方式：小程序 / 账号两档（2026-09-29）

- 一个显式设置把两套能力隔开：`domain/EbikeUseMode.kt`（纯 JVM 可测）+ DataStore 键
  `ebike_use_mode`（**默认 `MiniProgram`**）。**能力的唯一判据是 `EbikeUseMode.capabilities()`
  算出的 `EbikeCapabilities`**（同文件：`wechatScan` / `inAppRide` /
  `directUnlock`），页面只消费那几个布尔量，**不要在任何地方再写一份 `if`**
  （矩阵本身由 `EbikeUseModeTest` 钉住）。切换入口 = 出码页的「使用方式」卡（`UseModeSection`，
  摆在出码卡正下方）+ 快趣出行账号页顶部（**同一份组件**，两处都能切）。

  | 能力 | 小程序方式 | 账号登录方式 |
  |------|-----------|--------------|
  | 车号输入 / 生成二维码 / 保存到相册 | ✅ | ✅ |
  | 打开微信扫一扫（顺带起免费计时） | ✅ | ❌ |
  | 直接开锁 / 临时锁车 / 还车 | ❌ | ✅（需登录） |
  | 快趣账号页 / 本机骑行记录 | ❌ | ✅ |
  | 地图：附近车辆（含校园围栏） | ✅ | ✅ |
  | 地图：还车点 / 禁停区图层 | ✅（接口不需要凭证） | ✅ |
  | 地图：车行「开锁」与「当前用车」卡 | ❌ | ✅ |

- **默认小程序方式**：账号方式要凭证、有计费后果、还有支付分授权门槛，只能显式选择；
  认不出的存储值一律退回这一档（`EbikeUseMode.fromId`）。
- **一处收口**：出码页与地图页都写 `val ride = if (caps.inAppRide) kvcx.ride else null`——
  切换使用方式后内存里残留的快趣订单不该在另一档冒出来（还车结果卡同样按能力 gate）。
- **查询也要跟着停**：`EbikeViewModel.queryKvcxRideQuietly` / `BikeMapViewModel.queryRideQuietly` /
  `KvcxViewModel.refreshRide` 都先判能力，且**读 DataStore 原始流**（不读 UI 快照——
  快照首帧是默认档，冷启动会把账号方式误判成小程序方式，与 `autoSave` 那个坑同源）。
  小程序方式不查订单：没人看的查询不该打扰第三方接口。
- **首帧真值**：`EbikeViewModel.initialUseMode` / `BikeMapViewModel.useMode` 的初值
  **阻塞读一次**（同 `MeViewModel.initialPrefs` 的模式）。模式决定首帧露出哪一套按钮，
  初值给错会先按另一档画一帧再翻过来——那是看得见的闪。
- 「校园服务 → 快趣出行」入口按模式显隐（小程序方式不展示账号页，切回去入口自然回来）；
  账号页在小程序方式下把账号 / 骑行状态 / 骑行记录整片收起，只留切换开关与一句说明。
- 免责文案随模式换口径：小程序方式写明「只出码与计时，不代你开锁、不触碰计费与订单」。
- **一个页面，三种状态**（2026-09-29 合并出码页与地图页；**2026-09-30 二次重构**；
  **2026-10-01 收口**，用户口径「固定在弹窗底部、列表默认展开、面板可拖、变化别突变」）：
  **出码页与地图页合并成「骑行」页**（`ui/ebike/RideScreen.kt`，`SubpageScreen.RIDE`；
  旧 `EBIKE` / `EBIKE_MAP` 两个枚举名在 `SubpageStack.LEGACY_NAMES` 里映射到它——
  旧版本排下的通知 PendingIntent 升级后触发时不能落到「课表管理」）。
  **两档共用同一套结构**：「两档各有一套页面布局」这条口径**作废**，模式只决定主动作是什么。
  - 布局（2026-10-01）：**地图 → 可拖车辆面板 → 页面底部常驻块**三层。面板只装列表
    （`RideBikePanel`：把手 + 头行 + 列表）；**主动作与免责那行在面板之外的常驻块里**
    （`RideActionArea` + 一行 labelSmall）。动作区原来在面板的 `footer` 槽里，而面板高度是
    定值、动作区是变量：骑行态的仪表盘一长，最矮档位的把手 + 仪表盘 + 免责就超过面板高度，
    底部按钮被面板圆角裁掉（真机可复现）。**别把它塞回面板**——要新形态就往动作区里加，
    面板的高度只归列表。
  - 面板高度 = `BikeMapViewModel.panelHeight`（`DEFAULT_PANEL_HEIGHT_DP` **270dp** /
    `MIN` **240** / `MAX` 620；2026-12-11 起不在 `BikeMapUiState` 里，读法见 `ebike-map.md`
    「面板高度是逐帧热值」那条），**可拖**（把手 + 整条头行）、**默认就展开着**
    （用户 2026-09-30 口径：「附近车辆跟原来一样默认展开」）——别再退回"点一下才看得到列表"。
    上限 = `min(MAX_PANEL_HEIGHT_DP, 窗口高度 − BOTTOM_RESERVE_DP)`，**`BOTTOM_RESERVE_DP`
    是固定常数、不吃底部块实测高度**（2026-10-14 修用户报的「车辆信息卡片出现 / 消失时
    弹窗跳动」）：旧口径是 `窗口*0.72 − 块实测高度`（已删的 `PANEL_MAX_RATIO`），块高随
    车辆卡 / 骑行卡进出而变 → 上限跟着变 → `clampPanelHeight` 把面板夹小且**不还原** →
    面板顶边先随块升起再跳回去。**别把块实测高度加回上限**。`BOTTOM_RESERVE_DP` 的取值
    口径（最高档底部块 + 最小地图可见高度）写在 `RideScreen` 那段注释里；改它要重新量。
    **下限必须跟上限取小，不能反过来**（2026-11-19 修用户报的「横屏下按钮点不到」）：
    旧写法先把上限 `coerceAtLeast(MIN_PANEL_HEIGHT_DP)` 再夹，窗口比预留还矮时（横屏
    1080×2400 折算约 320dp 可用，320−400 < 0）上限被**抬回** 240 → 面板吃掉大半屏、
    底部常驻块只剩几十 dp，主动作按钮与地图浮钮一起被裁。现在 `panelCeil` 先夹到 ≥0、
    `panelFloor = min(MIN, panelCeil)`：装不下时面板先让路（可缩到 0），动作区永远优先。
    **塌缩要有出口**（2026-11-19）：面板 < 24dp 视为塌缩，动作区上方露一行
    「附近 N 辆 · 看列表」，点开面板顶到「窗口 − 44dp」、动作区暂时让位、底部给「收起列表」；
    窗口恢复正常（面板 ≥ 240dp）自动收起展开态。地图平移量与 logo 边距按
    `panelTargetHeight` 算（展开态是一次真实让位），**别退回只用 `panelHeight`**——
    那会让展开态的地图留出一段没人占的空档。
    导航栏内边距归常驻块吃，面板自己不再垫（旧版两处都垫）。
  - 三态由数据推导（`phase`），不另存可变状态：`Settled`（有还车结果）→ `Riding`
    （有订单或在案计时）→ `Finding`。「选中某辆车」「选中某停车点」**不在三态里**，
    它们是**动作区**的形态（`pickedCar` / `state.spotKey`）。
  - **动作区分两层，动画只作用在上层**（2026-09-30 用户口径「做成底部窗口升起的过渡动画，
    没有组件跳变」）：
    - **上区**（`RideActionUpper`）= 状态相关的额外内容（车辆卡的头行与详情、骑行指标、
      结算明细）。换状态时**直接竖直升起**（2026-10-08 用户口径「从右下角升起有点丑，
      直接上升就行」）：进 = 全高 `slideInVertically { it }` + 快速淡入（[BAR_FADE_IN_MS]）；
      出 = **原地淡出**（[BAR_FADE_OUT_MS] 120ms），不再向下沉——旧版进出两块反向滑动叠上
      容器长高（`SizeTransform` 240ms），合成的运动轨迹发斜、看着像"从右下角冒出来"。
      **别把退场改回滑动**；容器高度动画两个方向都是 `BAR_RISE_MS` 240。
      **车辆卡的 key 带车号**（`car:100000398`）：换一辆车时上区要重走一遍升起动画，
      不然只有文字原地换掉。车号**从 key 里取**（`carNumOf`），别读外层那个 `pickedCar`
      ——退场那一份读的是最新值，会跟着变成新车、两层画同一张卡。
    - **下区**（`RideActionButtons`）= 主动作，**常驻、不参与上面的动画**。找车态与车辆卡里
      它是同一枚按钮、同一个位置，所以换状态时看不见它跳；按钮内部的图标与文字用一层
      `AnimatedContent` 交叉淡入（`RideActionButton`：整行 46dp 胶囊，主次只差实心 / 描边；
      旧的 `RidePrimaryButton` 已并进它）。
    **加新形态时把内容分进这两层**，别把主动作塞回上区——塞回去就又开始跳了。
    **退场那一份会继续组合 120ms（`BAR_FADE_OUT_MS`，原地淡出）**，它读的是外层参数的**最新值**：还车时 `ride` 变 null、
    点「继续找车」时 `summary` 变 null、结束计时时 `timerActive` 变 false，退场路上那半秒
    就画不出东西（看着是"内容先没了、区域再收回去"）。所以 `RideActionArea` 里按 key
    留了一份 `RideUpperStash`（普通持有者、不驱动重组）：
    **当前档（key == barKey）逐轮记账「最近一次实时值」，退场那份只读**——悬置位/计时
    当前档一律实时值（重试成功、到点撤卡要立刻消解）。**别退回"入场快照"**——
    `remember(key)` 只记首帧，会让「已骑」回跳、悬置色复活（2026-10-08 复核修）；
    别的字段（更新时刻、筛选开关）照旧读实时值，冻住会把走时冻掉。
    面板内容在「车辆列表 ↔ 还车点」之间走 `Crossfade`，二维码面板与生成按钮的主次切换
    也各有一层淡入。**列表卡片换批走 `AnimatedCardList`**（2026-10-19 用户口径「卡片消失
    和出现要有动画」）：判据是**卡片身份集合**（簇键 / 还车点坐标 + 点位名），只是距离数字
    变不播过渡、原地更新；换一片区域或车没了/多出来才淡入淡出 + `SizeTransform` 高度过渡
    （`BAR_FADE_IN_MS` / `BAR_FALL_MS` / `BAR_RISE_MS`，与动作区同族）。**别退回
    `forEach` 直接摆卡**——那是整列硬切、卡片凭空出现/消失的来路。
    **动作区的 key 要把找车态的四种排版都分开**（`BAR_FINDING_PLAIN` / `_CODE` / `_LOGIN` /
    `_SCAN`）：出过码之后主动作会从「按车号生成乘车码」翻成「打开微信扫一扫」，只按 `phase`
    分就会在 `when` 里硬切。面板里的按钮**不要直接改 `showXxx = false`**——那会把弹层从组合里
    瞬间抽掉、退场来不及播；含输入框的走 `ImeAwareModalBottomSheet` 的 `pendingDismiss`，
    其余的走 `rememberSheetDismisser`（口径见 `ui-common.md`）。
  - **列表的参照点在查询落地时定一次**（`BikeMapUiState.anchorLat` / `anchorFromUser`，
    2026-09-30）：查询中心离用户 ≤ `USER_ANCHOR_RADIUS_METERS`（150 米）→ 用用户位置
    （标「距你」）；否则用查询中心（标「距中心」）。**距离数字与排序必须同源**，旧版数字
    按「距你」、排序按查询中心，拖远之后顺序和地图对不上。`onUserLocationChanged`
    **不许再重设参照点**——蓝点每动一下就把整张列表重排，用户站着不动也会看到顺序在变。
  - **一个停车点是一张卡**（`RideClusterCard`，2026-09-30 用户口径「好丑」）：头行 + 发丝线 +
    车辆行（`RideBikeRow`，缩进 42dp 对齐停车点名那一列）全在同一张 `AppCard` 里，
    `contentPadding = 0` 自己排。旧版"头一张卡、每辆车各一张卡"会摞出一屏描边圆角。
    **行点击的触感由行自己发**（`rememberAppHaptics().tap()`），页面回调里**不要**再调一次
    ——`AppCard` / `AppCardRow` 内部已经统一触发，双份就是两下震动。
  - **车号输入在「车号 / 生成乘车码」面板里**（`RideCarNumberSheet`，
    `ImeAwareModalBottomSheet`——含输入框就必须走它，见 `ui-common.md`）：
    输入、最近车号、码、用码动作在同一个容器里走完。最近车号**只留一个**，摆在输入框
    **内部右侧**（`RideCarField` 的 `lastRecent`，2026-09-30 用户口径）——它就是一个
    "再出一张"的快捷方式，不占一行、不列一排，`clearRecent()` 随之删除。
    **码区那一段两档共用一份**（未出码时是常占位空框 + 常显置灰的保存 / 去微信两枚按钮）：
    旧版按档复制了两份，小程序方式是"常占位 + 置灰"、账号方式是整块条件渲染，同一个位置
    两种长相。内容**可滚**（240dp 码区 + 输入框，小屏本来就放不下），别照抄充值弹层
    「内容固定不可滚」那条——那边的问题是滚到底滚不到位。
  - **点地图上的数字 = 展开列表里对应的那张停车点卡 + 把列表滚过去**
    （`BikeMapViewModel.onClusterTap`，与点列表里的分组头**同一个入口**）：标记同时高亮
    （`OsmMapView.selectedKey = expandedKey`）。**不要再为它另弹一份卡片**——
    2026-09-30 用户口径「点击地图上的车弹出的弹窗重复了」：停车点卡和列表说的是同一件事，
    同一批车只在一处出现。`spotKey` / `RideSpotBar` / `onSpotTap` 那一套已删除。
    **滚动要等目标卡的位置落定再启程**（`RidePanels.awaitSettledOffset`，2026-10-01 修
    用户报的「点了地图上单车的数字圆圈，列表有时候不会滚到对应地点卡片」）：展开目标卡的
    同时**上一张展开的卡正在收起**（190ms 高度动画），目标卡一路往上走，按当帧记下的位置
    直接滚就是滚过头——卡片落到视口上方，用户看到的是"列表滚了、要找的卡没了"。旧版
    LazyColumn 的 `animateScrollToItem` 内部会分趟逼近移动中的目标，换成手写偏移后没有那层
    保护。**别退回"读一次 `clusterOffsets` 就 `animateScrollTo`"**，也别改成写死 delay
    （没在动的时候白等）；等落定的**上限按时间封顶、不按帧数**——帧数与刷新率挂钩，同样
    20 帧在 60Hz 是 333ms、在 120Hz 只有 167ms，后者会赶在收起动画之前启程（真机 120Hz）。
  - **收起位移可以预测，别一律等落定**（2026-12-11，修「点了数字列表没动」的那 200ms）：
    上一张卡收起 = 把它**展开时多出来的高度**从下方所有卡上减掉；那个高度在
    `RideClusterCard` 里只在展开态量（`onExpandedHeight` → `expandedExtraPx`），收起动画
    中途不覆盖。于是 `clusterOffsets[目标] − 上一张的展开高度` 就是落定后的位置，直接滚、
    一次到位。**量不到 / 上一张在目标下方 / 它已不在这一批** 时退回
    `awaitSettledOffset`（那条路是对的，只是慢）。`previousExpandedKey` 的推进放在
    focus effect 里、并在 `focusKey == null`（收起 / 点空白）时清空——`dismissExpanded`
    因此**要**递增 `focusNonce`，否则记账会留着一张已经收起的卡。
  - **「按车辆」列表走 `LazyColumn`**（2026-12-11）：一百多行全量组合时首帧 / 换批 / 滚动都是
    O(车数)。选中 / 点地图上的车辆图标后滚到那一行改成 `animateScrollToItem(index)`，
    `bikeOffsets` 那套逐行 `onGloballyPositioned` 记账随之删除。**LazyColumn 不能塞进
    `verticalScroll`**（会被量成无限高），所以列表区外面套了一个 `Box(weight(1f))`、
    两种显示方式各自给滚动容器。
  - **点地图空白处 = 收起已展开的卡**（2026-12-11 用户要求）：原来只有「再点同一个数字」和
    「面板里再点一次卡片头」两个出口，手落在空白处时都不顺路。入口是地图层的
    `onBlankTap`（高德 `setOnMapClickListener`、osmdroid 在 `BikeMarkerOverlay.onSingleTapConfirmed`
    里所有「没命中」的返回路径），落到 `BikeMapViewModel.dismissExpanded()`：清
    `expandedKey` / `focusKey`，**也递增 `focusNonce`**（那是"把列表滚到这张卡"的触发器，
    收起再滚一次会让列表原地弹一下），车辆卡 / 骑行卡一概不动。高德那边点标记不会再补一个
    `onMapClick`，标记监听里那条「一律消费」也保证点「P」不算空白。
  - **面板高度是逐帧热值，只许在布局 / 绘制相位读**（2026-12-11，修用户报的「拖起来不跟手」）：
    它从 `BikeMapUiState` 挪到了 VM 自己的 `panelHeight: State<Float>`（与 `userHeading`
    同一条理由），四个读点各走各的相位——面板 `Modifier.layout { }`（`RidePanels.panelHeightOf`）、
    地图让位 `graphicsLayer { }`、浮钮与 Snackbar 底距 `Modifier.offset { }`、
    高德版权标识 `snapshotFlow`（`AmapMapView`）。**组合期读它（`val h = vm.panelHeight.value`
    或 `padding(bottom = ...)`）就等于把 `RideScreen` 变回每拖一帧重组整页**，别那么写。
    配套两条：`LaunchedEffect` 夹取面板高度只按 `panelFloor/panelCeil` 触发（别把高度当 key）；
    常驻块高度用 `onSizeChanged` 量（`onGloballyPositioned` 在位置变化时也回调，写组合期状态
    就是 Compose 的反写）。
  - **面板拖动热区 = 把手 + 整条头行**（2026-12-11）：只有 22dp 高的把手时手指稍偏就捏不住。
    手势收在 `RidePanels.panelDragGesture` 一份，把手与头行共用；头行里的按钮不受影响
    （竖直过 slop 才被拖动接走，没过 slop 仍是按钮的点击）。
  - **`BikeMapUiState` 标了 `@Immutable`**（2026-12-11）：字段里的集合都是 `applyResult` /
    `rebuildClusters` 里新建的、从不原地改，这条承诺成立才敢标。用处是让一次刷新
    （loading 翻转 + 结果落地）不把面板里每张卡都重跑一遍。**哪天要在状态里原地改集合，
    先把这个注解删掉**，否则 Compose 会跳过该重组的子树（表现是"数据变了画面不动"）。
  - **小程序方式：只有出过码才给「打开微信扫一扫」**（2026-09-30 用户口径
    「没有码跳转什么」）。没有码时主动作是「按车号生成乘车码」；码出来之后主动作换成
    「打开微信扫一扫」。**别再无条件摆一枚跳微信的按钮**——
    车就在旁边的话，用户自己开微信扫车身上的码即可，不需要经过这个按钮。
  - **「按车号」在面板头行**（`RideTextAction` + `HugeIcons.Keyboard`，带文字的一枚，
    2026-10-01）：地图上不再挂浮动图标（旧版是左下角一枚没文字的圆钮，压在面板上沿、
    跟拖动把手抢位置）。显隐由 `showCarNumberEntry` 决定：**账号方式常驻；小程序方式
    只在主动作不是它的时候出现**（没出码时主动作本身就是「按车号生成乘车码」，再摆一枚
    就是 2026-09-30 用户说的"重复的图标"）。动作区因此在找车态恒为一枚按钮、没有第二行，
    四种形态高度一致。
  - **车辆行右侧直接给生成乘车码 / 开启**（`RideBikeRow` 行尾那枚）：行的信息（车号 /
    状态 / 电量 / 距离）和车辆卡里那份差不多，没必要非得先点开卡片才能出码。账号方式已登录给
    「开启」（**两段式**，2026-10-21——创建订单、车保持已锁，解锁在骑行卡上点），其余给
    「生成乘车码」。行尾的 chevron 因此删了。
  - **车辆卡里的次级入口（账号方式的「生成乘车码」）是一枚右对齐的小按钮**，
    摆在主动作上方（`RideCarUpper`）：**别做成与主动作同宽的描边按钮**——2026-09-30
    用户口径「太占高度了」。也**别挪到主动作下方**（那会把主动作顶上去，"主动作常驻不动"
    就不成立了）。
  - **弹层的把手用 M3 默认那根**（`dragHandle` 不传）：2026-10-01 起与本页其余弹层、
    与全项目一致。旧版 `dragHandle = null` + 自己垫 12dp 顶距只在骑行页这么干，同页的
    设置弹层还留着把手——同一屏两种头部做法比那点高度显眼。要改就整项目一起改。
    弹层内容顶距交给把手自带的那一段，自己不再垫。
  - 账号方式：已登录主动作是**「扫车身码」**（内置相机）；未登录主动作只能是「登录快趣账号」。
    **「扫车身码」这个说法只属于账号方式**——那是 App 自己的相机，小程序方式没有内置相机。
  - 骑行态**按档分流**（2026-10-01）：
    - 判据只有一条（2026-10-01 第二次修订后**两档同规则**）：
      `showSpots = phase == Riding && state.zones.parkSpots.isNotEmpty()`。
      `parkSpots` 非空 → 地图改画还车点（附近车辆让位）、列表换成还车点（`RideSpotsContent`）；
      为空 → 地图与列表**一起留在车上**。图层接口不需要凭证，小程序方式也拉得到（见上节），
      所以**别再加 `caps.inAppRide` 这个条件**；也**别按 `phase` 一刀切**——那样这一带没有
      还车点数据时会给用户"空地图 + 一屏没有数据"（点完「打开微信扫一扫」回来就像走错页，
      旧版就是这么被报的）。
    - 动作区在骑行态是仪表盘；还车点列表在下面那块面板里。
  - **动作按钮一个规格**（`RideActionButton`）：整行 46dp 胶囊，实心 / 描边分主次；
    密集图标按钮 40dp（`IconButtonSmall`、`RideFilterButton`），弹层关闭 48dp
    （M3 默认，别再写 `Modifier.size(32.dp)` 压小）。旧版一屏里有 46 / 40 / 48 三种按钮高度，
    换状态就换字号，看着像没做完。
  - **Snackbar 抬到底部常驻块之上**（`AppSnackbarHost(snackbar, Modifier.padding(bottom = bottomBlockDp.dp))`）：
    它默认贴窗口最底，正好压住主动作——骑行态的提示一来就看不见「还车」。
  - 结算：**动作区里的结算卡**（`RideSettledBar`），不弹 AlertDialog——还完车常常要接着
    骑下一辆，弹窗把流程打断；卡上给「继续找车」这条出路，以及**「重新使用该车」**
    （2026-10-10，对刚还的车重发开锁；见「还车结果卡」一节）。**结算期间地图继续标注
    刚还的车**（2026-10-24；坐标随结算卡走、点「继续找车」退场，自动还车不保留）——
    口径与实现见 `ebike-account.md`「还车结果卡」节。
    **8 秒自动收尾（2026-10-31 用户要求）**：还车成功起算 8 秒，「继续找车」按钮上逐秒显示
    剩余秒数（`RidePanels.settleContinueSecondsLeft`；倒计时走独立的 `countdownSuffix`，
    **不进 `RideActionButton` 的 AnimatedContent**——高频数字 crossfade 会每秒闪一次）。
    到点自动走与手动「继续找车」同一条收尾（清 `returnSummary` + 刷新列表）。计时基准
    `KvcxRideState.returnSummaryAt` 在控制器里，**别放页面**：离开骑行页再回来不能重新计时，
    过了 8 秒进页也不该再渲染结算卡（`RideScreen` 的 `summaryExpired` 直接按 Finding 起步）。
    **这 8 秒只数看得见的时间**（2026-11-19）：切后台 / 熄屏那段由 `settlePausedMs` 补回截止
    时刻（单次上限 `SETTLE_PAUSE_CREDIT_MAX_MS` 1 分钟，离开太久就当过期），到点时若正退在
    后台还要等回前台才收——旧口径按墙上时间，用户看一眼微信回来卡片已经没了，金额都没看到。
    用户主动点「重新使用该车 / 去微信结清」后 `settleAutoCancelled` 取消自动收尾（失败要
    保留卡片原地重试、付款路径不能抽卡）。今日页完成行优先读实时 `returnSummary`，
    实时值被这里清掉后回退 `lastKvcxSummary`，副行不会突然变成「订单已结束」。
  - 术语统一：出码 → **生成乘车码**；直接开锁 / 临时锁车 / 解锁继续骑 → **开锁 / 锁车 / 解锁**；
    结束骑行 → **结束计时**；页面与今日页入口卡都叫**「骑行」**（今日页右侧「附近单车 ›」
    二级入口取消——地图就是那个页面的主体）。
- **切换入口是标题栏常驻 chip**（`RideModeChip` + `RideModeSheet`，2026-09-29 结构重构）：
  原来藏在设置弹层里——用户在一个看不见当前状态的地方做决定、切完整页变形；
  现在一眼看得见自己在哪一档、一次点击可换，切换后 Snackbar 说明主动作变成什么。
  **骑行中禁用**（chip 变灰 + 点它只给一句说明）：切换会让在案订单从界面消失，
  那是最容易让人以为「车丢了 / 钱没了」的一刻。
- 开锁前的支付分授权提示在出码卡里常驻一句（未命中 11035 时），命中后换成实打实的
  「去微信扫一扫」出路；`kvcxConfirmDialog` 的 UNLOCK 文案里同样写了这两句
  （`KvcxRideControllerTest` 钉住「微信支付分」「客服」两个关键词）。

## 快趣出行跳转已删（2026-09-30）

- 「打开官方快趣出行 App」按用户要求**整体删除**，别当漏项加回来：设置弹层的「其他」区与
  入口、`EbikeActions.openKvcoo` / `KVCOO_PACKAGE`、manifest `queries` 的 `com.kvcoo.go`
  包可见性声明都没了（声明当时是为 `getLaunchIntentForPackage` 的包可见性留的，入口没了
  它也没用了）。官方 App 不再是任何流程的必经步骤，要用的人自己去桌面打开；
  本页地图已承担「看车在哪」。快趣 API 域名 `api.kvcoogo.com` 与车身码链接
  `www.kvcoogo.com` 是另一回事，照旧。
- 更早删掉的（2026-09-23）：「助手通道」（改写系统 `Settings.Secure.assistant` + 反射
  `launchAssist` 直达未导出的首页）连同 `WRITE_SECURE_SETTINGS` / `KILL_BACKGROUND_PROCESSES`
  权限与未安装下载引导弹窗——理由同上。**别把助手通道当漏项加回来**。

> 附近单车地图与地图底图两节已拆到 `ebike-map.md`（2026-12-29）。

## 车号口径

- 车号口径（DESIGN §3.9）：输入框接受「1~3 位尾部」与「6~12 位完整车号」两种形态，
  唯一实现在 `EbikeQr.resolveCarNum`，`bikeUrl` 只认完整车号。地图选中的车走完整车号
  那条路（别的车队前缀是 `300000…`，靠尾部三位拼不出正确链接），
  **不要再按 `EbikeQr.TEMPLATE + 尾部` 拼 URL**。

## 内置相机扫一扫（2026-09-30 换自有取景窗口）

- 扫车身码的窗口从库自带的 `CaptureActivity` 换成自己的 **`EbikeScanActivity`**
  （`ui/ebike/EbikeScanActivity.kt`）：库窗口只有取景框 + 一行提示，没有开关手电筒、
  也没有「从相册选图」的入口，而这两件正是暗光 / 码已在相册里时的唯一出路。
  **相机那一套没重写**——预览仍是库的 `DecoratedBarcodeView`，开关机 / 权限 / 取景框 /
  解码节流仍归 `CaptureManager`，只换界面（Compose）。入口只在账号方式
  （`caps.cameraScan`，只此一处），调用点是 `RideScreen.scanBodyCode` 里的
  `ScanOptions.setCaptureActivity(...)`——**别把这行删了**，删了就退回库窗口。
- **结果与库窗口逐字段同形**（`CaptureManager.resultIntent` + `ScanContract` 不改）。
  相册那条路解出的车号**先在窗口里过一遍 `EbikeQr.parseScannedCarNum`**：从相册挑到
  无关截图是常态，那种情况留在取景页给一句「换一张试试」，别踢回骑行页报「未识别到
  有效车号」——那等于把用户刚打开的面板关掉。
- **回页面的判定分三档**（`RideScreen.scanLauncher`，2026-09-30）：`result.contents`
  **为空 = 取消**（取景页没扫到就被关掉，`ScanContract` 把 `RESULT_CANCELED` 映射成空
  结果）→ **不提示**；非空但 `parseScannedCarNum` 为 null（名片码 / 小程序码 / 别的链接）
  → 才报「未识别到有效车号」；其余照旧回填车号 + 车辆卡。**别把前两档并回一个
  `carNum == null`**——那正是「每次取消都挨一句报错」的来路（2026-09-30 修）。
  相机权限被拒 / 相机起不来这两条路走库自己的对话框，回来同样是空结果。
- **手电筒状态只有库一处**（`TorchListener` 回调 → `torchOn` 这枚 state，界面只读）：
  `setTorchOn/Off` 是同步回调，**别在页面里另存一份开关值**——去相册再回来时
  `CameraPreview` 会按自己记住的状态重新点亮补光灯，两处各记一份迟早对不上。
  设备没有补光灯（`FEATURE_CAMERA_FLASH`）时不摆这枚按钮。
- **相册解码先降采样**（`readSampledBitmap`：`inJustDecodeBounds` 探针 → `inSampleSize`
  取到长边 ≤ 2000 的最小 2 的幂）：12MP 照片整解是 48MB 的 int 数组，而二维码只要模块
  够清楚。解码的**纯逻辑在 `EbikeQr.decodeFromPixels`**（ARGB 像素 + 尺寸），Bitmap 那层
  留在 UI——所以 `EbikeQrTest` 能直接喂 `qrMatrix` 渲染出的像素做 round-trip。
  返回结果里的 `SourceData` 是 1×1 占位（`resultIntent` 只读 `Result` 的文本 / 格式 /
  字节），别把它当成"像素要回传"。
- **侧栏「扫一扫」是 `MODE_RAW` 原文模式的唯一外部调用点**（侧栏入口 2026-10-20 起；
  今日页顶栏那枚「+」2026-10-22 已删，别加回来）：
  它走 **`MODE_RAW` 原文模式**（本地不解析），去处由 `domain/QuickScan.kt` 的
  `quickScanTargetOf` 判——`EbikeQr.parseScannedCarNum` 过得去就带完整车号进
  `SubpageScreen.RIDE`（`focusItemId` 复用，进页即定位）；过不去的先看是不是认得准的
  别家码（就地提示），剩下的原文才交 U净。
  骑行页自己那枚入口的三档判定（取消不提示 / 不是车号才报错）**不受影响**，
  别把两条并成一条。

- **扫到车号后「确认可用就自动开锁」**（2026-10-15 用户要求；**确认闸保留**）：
  两条扫码入口——骑行页「扫车身码」（`focusCar(carNum, autoUnlock = true)`）与
  侧栏扫一扫带车号进页（`setPendingFocusCar(carNum, autoUnlock = true)`）——
  识别出车号后先回填车号，**确认这辆车可用后**才发一次 `BikeMapEvent.AutoUnlockReady`，
  页面收到事件才摆车辆卡并走**开锁的同一套闸**（`requestKvcxAction`：
  定位前置 + 二次确认），即「识别 → 确认 → 本机开锁」，不再要用户再点一次开锁。
  - **可用判据**：附近列表命中且 `NearbyBike.available`，或按车号点名查（`queryOneCar`）
    返回 `CarDetailResult.Ok` 且 available。**其余一律不自动开锁**——已出租 / 维修 / 离线 /
    查不到 / 网络失败 / **正在骑这辆**都只清目标、不发事件。**扫到已出租/不可用的车时
    不摆车辆卡**，页面留在原地给一句原因，用户可以直接再点扫一扫；不要逼人先关卡片。
    **宁可不自动开锁，也不误开**。
  - `autoUnlockCar` 只认**最近一次扫码**：`focusCar` 换了车就把旧目标作废（免得一个没结论的
    旧目标被后来的「定位」动作意外触发）；目标没有结论的几条路（session 不可用 / 已有查询
    在飞 / Malformed / 撞在骑车辆 / **带车号进页那条路首查失败**）都**显式清掉**，
    别留悬空目标。
  - **三条硬口径**：① 自动开锁走的是与「开锁」按钮**同一个** `requestKvcxAction`——不是另开
    一条免确认的路（用户关掉「开锁前确认」才直发）；② **能力判据仍是 `caps.directUnlock`**
    （账号方式 + 已登录 + 无在案订单）——今日页扫一扫在小程序方式下也会进本页，但**不触发**；
    ③ 页面侧的执行走一条 **keyed `LaunchedEffect`**（`autoUnlockRequest`）：事件收集跑在
    `LaunchedEffect(Unit)` 里、闭包停在首次组合（`prefs.unlockConfirm` 是 DataStore 默认值），
    **别把执行并回事件收集**，否则用户关掉的免确认设置会被忽略。
  - **带车号进页那条 effect 在 Activity 重建时会重跑**（转屏 / 改字号 / 深色切换 / 进程恢复），
    不设闸就会对同一次扫码再发一次 `AutoUnlockReady` = **重发一次开锁**（违反零自动重试）。
    所以 `LaunchedEffect(initialFocusCarNum)` 用 `rememberSaveable` 的 `autoUnlockArmed`
    只**首次**带 `autoUnlock = true`（重跑那次仍 `setPendingFocusCar` 定位 / 高亮，但不发开锁）。
    骑行页「扫车身码」不经这条 effect（ActivityResult 回调不重放），无需这道闸。

## 扫完即焚（2026-09-27 改口径）

- **出码页两个开关的「行为判定」读原始流，不读页面快照**（2026-09-27 修「开了自动保存
  却无效」）：`EbikeViewModel.generate` / `saveCurrent` 读 `prefs.ebikeAutoSave.first()` /
  `prefs.ebikeBurnAfterScan.first()`，**不要**读 `ebikePrefs`（`stateIn` 缓存快照，
  DataStore 首次发射前是构造时的默认值，冷启动首帧一定命中）。踩坑路径是「进页即出码」
  （今日页地图选车带 `carNum` 进页、进程被回收后恢复出码页）：`generate` 在首帧就跑到，
  快照那时还是默认值（`autoSave=false`、`dark=false`），自动保存被静默跳过（相册没图、
  也没有任何提示），深色主题还会出一张白底码。快照现在只用于界面展示与读失败兜底；
  同一个坑 `burnPending` 早就改过了，理由写在它里面的注释。

- 删除时机**跟计时段落走，不跟「回到 App」走**（用户拍板，修「保存后相册里没有图」的
  bug：旧版 ON_RESUME 无条件删，用户保存 → 切微信 → 中途回 App 一眼，码就被清了）。
  三个触发点：① `EbikeFreeRideReminder.check` 的免费结束分支 + 收干净分支（结束闹钟/
  周期兜底/进页核对，到点即删，不必等用户回 App）；② 手动结束骑行（`EbikeViewModel.onEndRide`
  → `burnPending(force = true)`）；③ 页面 ON_RESUME 的 `burnPending()` 只是兜底——
  **计时进行中必须不删**，无计时在案（没点「打开微信扫一扫」）才维持回 App 即删。
  码是开锁耗材，无计时段落兜着就不能留在相册；**别把 ③ 的计时判断或 check 收干净分支
  里的删除当冗余优化掉**，也别改回「ON_RESUME 无条件删」。
- `burnSavedCodes`（Reminder）与 VM 的 `burnPending` 可能并发：同一条 key 第二次删除返回
  false、记录更新是 DataStore 原子变换，靠幂等成立，**不要加跨对象锁**。
- 开关文案「骑完车自动删除」；提醒开关关着但计过时的场景没有闹钟/周期兜底，删除退化为
  下次回 App/进页，是有意行为。

## 免费时长提醒

- **小程序方式的计时起点 = 点「打开微信扫一扫」+ 5 秒缓冲**（2026-10-05 用户拍板，
  `EbikeFreeRide.SCAN_DELAY_MS`）：起点由 `EbikeViewModel.onWechatScanClicked` 算好
  传给 `startFreeRideNotice(startAtMillis)`——**别把参数改回函数内取当下**；账号方式
  开锁成功走默认参数，起点仍是真正开锁时刻。缓冲期内（now < 起点）倒计时**显示满格
  15:00 不走**（`remainingSeconds` 钳上限，`progressFraction` 的 elapsed 钳 0，
  `EbikeFreeRideTest` 钉住），免费结束与两个提醒点整体后移 5 秒。**倒计时是预估**：
  骑行页倒计时块（`RideCountdown` 的 `showEstimateNote`，判据 `caps.wechatScan`，
  经 `RideRidingUpper` 透传）进度线下常驻「倒计时为预估，实际以微信小程序显示为准」；
  账号方式起点是服务端确认的开锁时刻，**不写这句**。

- **免费是套餐卡权益，所有免费时长文案都带前提**（2026-10-07 用户要求写明）：
  前 15 分钟免费**以持有骑行套餐卡为前提**，文案不许让它看起来是无条件的。
  统一出处 `EbikeFreeRide.TICKET_NOTE`（「免费以骑行套餐卡为准」）+ 通知文案的
  「按套餐卡 15 分钟免费计」（`COUNTDOWN_TEXT` / `END_TEXT` / `leadText` 三处，
  `EbikeFreeRideTest` 钉住「套餐卡」字样）：① 通知正文（提醒本体）；② 倒计时块进度线下
  **常驻一句 `TICKET_NOTE`（两档都显示）**；③ 设置弹层「免费时长提醒」副标题追加
  「；免费以骑行套餐卡为准（前 N 分钟免费）」——数字用 `FREE_MINUTES` 拼，**别手抄 15**。

- **倒计时上「灵动岛」= 系统标准 Live Updates，不是小米私有焦点通知**（2026-10-16 用户要求）：
  倒计时通知在 **Android 16+** 上被系统提升为 Live Update——状态栏芯片
  （`EbikeFreeRide.countdownChipText`，「剩mm:ss」，每秒重发；**HyperOS 3 的芯片不显示
  chronometer**，没这条只显示通知标题）＋ 卡片头部由 `setWhen(免费结束时刻)` +
  `setUsesChronometer(true)` + `setChronometerCountDown(true)` 自己走 `mm:ss` ＋ 通知抽屉顶部
  常驻卡；**开启通知即默认生效，没有开关**。提升请求只要两件东西：manifest 声明普通权限
  `POST_PROMOTED_NOTIFICATIONS`（安装即授予），通知上 `.setRequestPromotedOngoing(true)`。
  芯片小图标用 `ic_stat_ebike`（实心自行车，2026-10-19；倒计时这一条专用）。**别用
  HugeIcons 的线性滑板车**（16dp 下糊成一团），**别用桌面图标**（小图标只取 alpha 通道，
  会压成白块）；两条到点提醒继续用 `ic_stat_bell`。
  **卡片带进度条**（`ProgressStyle`，填满 = 免费时长还剩满格、随免费时间流干；不设 segment /
  tracker 图标，走默认「按进度着色」，无 segment 时满刻度 100）。**它曾被当成「岛抖」的嫌疑犯
  撤掉过一次（2026-10-16 二轮），用户确认抖动在它之前就有、已按用户要求加回**——别再拿它当
  抖动的原因。**2026-10-19 用户先报「下拉状态栏时 JUWPHub 图标一闪一闪」，看了 5 秒版后
  又明确「我要看的就是倒计时」**：HyperOS 3 的芯片不显示 chronometer，岛上逐秒走只能靠
  每秒重发 `setShortCriticalText`；代价是 Live Update 卡片每收到一次更新会重绘头部的
  应用图标。最终口径：**芯片文案与进度条每秒重发**（`EbikeFreeRideService.TICK_MS =
  1_000L`），正文用静态 `COUNTDOWN_TEXT`，秒数优先、接受闪烁。**别再改成 5 秒一跳**；
  **也别把芯片文案去掉**（HyperOS 会退回显示通知标题，岛上就没有秒数了）。
  这条链上做过两处**无损**优化（2026-10-16 二轮，观感与行为不变）：① 落点 PendingIntent
  进程内缓存（`contentIntents` 按 requestCode / `cachedDelete` 按起点，每轮少两趟到
  ActivityManager 的 IPC；删除落点那份**必须是单个不可变持有者、一次原子读**——拆成两个
  `@Volatile` 字段会在换车时读到「新 intent + 旧起点」）；
  ② 服务只在芯片文案或进度刻度真变了时才 notify（扫一扫后那 5 秒缓冲期进度满格不动、原本白刷；
  灭屏回来必补一次，所以「点亮即准」照旧）。
  **被划掉就收手**（`setDeleteIntent` → `EbikeCountdownDismissReceiver` → `EbikeCountdownDismissal`
  记账 + 停常驻服务；`EbikeFreeRideService.start` 对同一轮起点直接返回 false，`check` 每轮都调它，
  那道闸是唯一拦点）——官方明写「别把用户划掉的 Live Update 再顶回去」，划掉 = **这一轮不要这条
  倒计时**（前台服务只为这条通知而活，没它就没存在理由）；提醒闹钟与 App 内倒计时块不受影响。
  记账是**进程内**的（与 `runningStartAt` 同性质）：换车换起点自然失效，进程被杀就丢——重启后
  不该继承上一轮的「别打扰我」。
  **别去碰 `miui.focus.param` / 小米超级岛**——那要小米平台白名单（企业认证 + 上架 + 逐场景审核 +
证书指纹），本仓库非官方、不分发，拿不到；参考实现是 RikkaHub（同机型同 ROM 已跑通），
  它用的就是这套标准 API。官方资格清单现在全满足：Standard/BigText/Call/Progress/Metric 样式之一 ·
  `ongoing` · 有 contentTitle · 无自定义 RemoteViews · 非 group summary · 不 colorized ·
  渠道非 `IMPORTANCE_MIN`——**别加 `setCustomContentView`、别把倒计时渠道降成 IMPORTANCE_MIN**，
那会当场取消资格。工具链代价：compileSdk 37.1 + AGP 9.4.1 + androidx.core 1.20（见 AGENTS 工程实况）。
  两条到点提醒**不做**提升（不是 ongoing）。

- **收尾顺序是不变量**（2026-11-03 修用户报的「还车成功后退后台灵动岛通知不消失、倒计时也不动」）：
  倒计时通知每秒被普通 `notify` 顶一次（同一 id），摘除走
  `stopForeground(STOP_FOREGROUND_REMOVE)`——两条都是异步投给 system_server，**执行顺序只由
  到达顺序决定**，而 tick 协程在 `Dispatchers.Default`、收尾在主线程 `onDestroy`。tick 的 notify
  排在摘除之后落地，就留下一条**没有任何人再刷新的 ongoing 通知**：芯片冻在最后一次的秒数
  （用户看到的「倒计时不动」）、ongoing 划不掉（「残留」），而且是永久的——没有服务再管它。
  三条口径，别拆：① **发与摘串行**（`EbikeCountdownPostGate`：每次 `updateCountdown` 在锁内
  完成，收尾先 `seal` 再摘）；② 收尾最后**显式 `cancelCountdown` 一次**（`removeNotification`；
  只 `stopForeground` 在错序、或 ROM 吞掉摘除时会留残）；③ `cancelAll`（无计时 / 已过期 /
  还车）也扫一次，冷启动与周期核对顺手清掉上一版留下的残通知。
  另：`check` 在动这一轮之前（重排闹钟 / 起服务）**复核一次持久化起点没变**——并发的
  `endRide`（还车成功那条链路，手动与自动还车都走它）可能已把起点清成 0，拿旧起点重排会让
  通知在还车后重新冒出来、闹钟还会顶掉新那一轮的排程。

- **计时也会被「订单在别处结束」收掉**（2026-11-03）：账号方式下查不到在案订单 = 这一轮结束，
  `KvcxRideController.applySnapshot` 会调副作用层的 `onOrderGoneExternally()` 按还车口径收尾
  （清计时 / 停常驻服务 / 撤闹钟 / 焚码）。判据是 `EbikeFreeRide.shouldEndTimerWhenOrderGone`
  （账号方式 + 计时在案 + 过了 60 秒建单落账宽限）——**小程序方式绝不能收**，那一档查不到
  订单是常态。完整口径（含宽限期为什么是 60 秒、别再各写一份 `withRideSnapshot`）见
  `ebike-account.md`「查不到订单 = 这一轮骑行结束了」。

- 免费时长提醒（DESIGN §3.9）：**走 App 通知 + 前台服务常驻倒计时，不写系统日历**
  （2026-09-24 用户拍板改回；2026-09-23 那次「改系统日历」已作废）。
  两个提醒点（提前量点、免费结束）由 `AlarmManager.setAlarmClock` **精确**触发：
  系统级闹钟，到点唤醒设备、不受 Doze/省电推迟、**不需要任何特殊权限**
  （与上课提醒同一手法，requestCode 4003 与上课的 4002 错开）。
  **通知栏常驻倒计时**由 `EbikeFreeRideService` 承载（`specialUse` 类型；
  `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE`）。**正文是静态说明**，走秒靠两处：
  卡片头部**用系统 chronometer**（`setWhen` + `setUsesChronometer` + `setChronometerCountDown`，
  2026-10-19 起），芯片与进度条由服务每秒重发一次（`countdownChipText` / `progressPercent`，
  每秒一次是系统允许的上限）。但**只在亮屏时刷**：灭屏一个 notify 都不发（协程阻塞等屏幕亮，
  点亮补刷一次）——这是省电的主要来源，别改回「不分屏幕状态一律每秒刷」。
  2026-09-24 在 Redmi K70 / 澎湃OS 实测的「面板静止时系统不重绘、数字不动」**只对芯片成立**
  （HyperOS 3 的芯片不显示 chronometer），所以芯片不能交给系统计时器、必须每秒重发；
  卡片头部用 chronometer 则是 2026-10-19 用户明确「我要看的就是倒计时」之后的口径。
  到点提醒**不要**改由服务里的协程 `delay` 负责——
  屏幕关闭后 CPU 挂起，会迟到几分钟；服务只管展示与保活。
  channel 用新 id（`ebike_free_ride_countdown` / `ebike_free_ride_alert_v2`），提醒那个
  **带震动**（双震 pattern）且 category 用 `EVENT`（对齐上课提醒）；**不要复用首版的
  `ebike_free_ride`**——已存在 channel 的 importance 与震动都改不动，且「删掉重建」也无效
  （delete 是异步的，紧接着 create 会被当成更新，实测震动没生效），只能换 id；
  通知 id 1000/1005/1006，与上课（1001/1004）、作业（1002/1003）错开。
- **震动要 `VIBRATE` 权限，横幅弹不弹不由我们定**（2026-09-30 用户报「通知了但只在通知栏
  看到，不弹出也没震动」）：manifest 此前一直**没声明 `VIBRATE`**——Android 8 起渠道上的
  `vibrationPattern` 靠它才生效，缺了系统静默丢弃，所以 `enableVibration(true)` 配了也白配
  （这是那一轮的真根因，已补）。另外 `ReminderVibration.vibrate`（2026-10-05 自
  `EbikeFreeRideNotifier.vibrateAlert` 抽成共享工具 `ui/reminder/ReminderVibration`，
  上课/作业截止提醒也用它；**2026-10-06 起收在通用设置「通知强提醒」开关后面**——
  直接震动能穿免打扰，属强打扰，默认关，`EbikeFreeRideReminder.check` 读
  `strongReminderVibration` 传入）在两条提醒里
  各发一次**直接震动**（`VibrationEffect`；API 31+ 走 `VibratorManager.defaultVibrator`，
  更低走 `Vibrator`）：渠道震动归系统通知设置管，用户把那条渠道的「震动」关掉后它就不震，
  直接震动不看那个开关。**横幅（heads-up）只能尽力**：App 侧只有「HIGH 渠道 + 不静音」
  这一条路，应用被后台限制、通知设置里「悬浮通知 / 横幅」被关，都会让提醒只落在通知栏
  ——所以设置弹层「提醒」区常驻一条「通知与悬浮」（`AppPermissions.jumpNotificationSettings`，
  跳应用通知设置页、失败兜底应用详情页），**别删**：那是用户唯一能改的地方。
  **常驻倒计时那条保持 LOW 无震动**——它每秒重发一次，做成横幅等于每秒弹一次。
  迟到窗口（用户拍板）：提前量那条只要免费时段没结束就补发，结束那条结束后
  5 分钟内仍发（`EbikeFreeRide.END_WINDOW_MS`）；去重键带计时起点，落
  `ebike_free_notified_keys`。`EbikeFreeRideCheckWorker` 的类名也别改
  （老版本排下的周期任务按类名实例化，`KEEP` 策略又不会重排，兜底会永久消失），
  但它的**周期任务只在计时期间排**（15 分钟 = WorkManager 最小周期，`cancelAll` 里撤）：
  别改回「冷启动无条件常排」——那会让没骑车的用户每 15 分钟被冷启动一次进程。
  系统日历那条链路（`data/calendar/EbikeCalendarEvents.kt`、`ebikeFreeEventId`、
  `水贝贝骑行提醒` 标记、日历权限申请）已整套删除，**别加回来**。

- **`produceState` 的 key 变了不会重算 `initialValue`**（2026-09-29 真机点验抓到）：
  今日页副行 `rideSubtitle` 用 `key3 = idle`（随使用方式变的常态文案）重启 producer，
  但 `initialValue` 只在**首次组合**生效——producer 重启后若直接 `return` 不写 `value`，
  State 就永远停在首帧那个字符串（现象：切换使用方式后副行仍显示「微信扫一扫开车」，
  且切页/回页都不刷新）。修法是在 `!counting` 分支里先 `value = idle` 再 return。
  **凡是用 `produceState` 承载「会随参数变的静态文案」的地方，重启分支必须显式赋 `value`。**
- 今日页快趣卡副行在计时中显示「免费剩余 mm:ss」（2026-09-27，`TodayScreen` 的
  `rideSubtitle`）：每秒自刷，到点、或起点被清成 0（结束骑行 / `check` 收干净）落回
  「微信扫一扫开车」。**判据与出码页计时条完全一致**（开关开 + `EbikeFreeRide.isActive`），
  **别改成「有起点就显示」**——同一个计时在两页说法不一样比不显示更糟。起点与开关从
  `Graph.displayPrefs` 直接读，不往 `DisplayPrefs` 合并读模型里加字段（那条 combine 已满员）。

## 自动还车（2026-10-10 用户要求）

- **账号登录方式专用 + 默认关**。用车满 15 分钟**前**自动发起还车，让订单在免费时段内
  结束；设置入口 = 快趣出行设置的「自动还车」区（开关 + 触发提前量 + 失败重试次数）。
  **触发点 = 开锁 + 15 分钟 − 提前量**（`EbikeAutoReturn.triggerAtMillis`），提前量
  10~60 秒、步长 5、默认 30——**不许卡在 15 分钟那一刻或之后**：晚于免费时段的还车会
  开始计费（用户 2026-10-10 明确）。提前量下限 10 秒就是这条口径的代码保证，别再放宽。
  **骑行页倒计时块下有一行触发时刻提示**（2026-11-19）：「HH:mm 自动还车（提前 N 秒）」，
  `rememberAutoReturnHint` 只在账号方式 + 开关开 + 计时在案时给，小程序方式没有这一档
  （`caps.wechatScan` 即小程序）。触发时刻与调度层同源（`triggerAtMillis`），**别在 UI 里
  另算一份**；开了开关却在界面上只字不提，到点系统替他还车时用户会很意外。
- **重试 = 上一次失败后 3 秒内**（`EbikeAutoReturn.RETRY_INTERVAL_MS`），次数 1~3、
  默认 2（`totalAttempts` = 重试次数 + 1）。**每次尝试结果都发通知**（用户口径）：
  成功一条；失败写清原因原文 + 第 i/N 次 + 是否还会重试。调度费（`dispatchMoneyCents`）
  与支付分授权（11035）**不重试**，直接通知收场（`isRetryable`）。
  **与「写操作零自动重试」的关系**：仓库层红线不变——重试是这条**用户显式开启**的
  自动功能自己的行为、次数由设置封顶；别据此给手动还车加任何重试。
- **还车坐标：用户定位优先、车辆坐标兜底**（2026-10-19 修订）：自动还车不再只用
  `Ride.lat/lng`。执行时读骑行页留下的最近用户定位（`EbikeUserLocation`，5 分钟、进程内，
  **不主动定位**）；先用它，缺了/过期才用车辆坐标；**车辆已锁**（`ride.locked == true`）
  时不用用户定位——人可能已经走开，车停在哪就用哪个坐标。遇到 50011（不在还车区域）**换另一个
  来源再试一次**（`preferUser` 翻转）——车辆上报滞后与用户定位漂移都可能造成「人在还车点
  却报 50011」。别把 `BikeLocator` 主动加回这条路（后台拿不到定位，也没必要）。
- **调度三层**（`ui/ebike/EbikeAutoReturnReminder.kt`）：精确闹钟（`setAlarmClock`，
  requestCode **4004**，与上课 4002 / 免费提醒 4003 错开）到点 → `EbikeAutoReturnAlarmReceiver`
  入队一次性 `EbikeAutoReturnWorker`（WorkManager 唯一名 `ebike_auto_return`，KEEP）→
  `runAutoReturn` 循环（`ui/ebike/EbikeAutoReturnRunner.kt`）。**别把执行挪进闹钟接收器**
  （网络 + 3 秒重试超出 `goAsync` 的时限），**也别改由前台服务的协程 delay 负责**
  （灭屏 CPU 挂起，和免费提醒同一条理由）。Worker 类名别改（WorkManager 按类名恢复任务）。
- **同一轮只跑一次**：`EbikeAutoReturn.doneKey(startAt)` 落 `ebike_auto_return_done_key`——
  成功、重试用尽、不该重试的失败都落键；换车（新起点）自然换键。补排入口四处，缺一处就是
  一条静默失效路径：进页 / 账号页 / 开锁各一次 `reconcile`（闹钟被 ROM 丢掉时补跑）
  ＋ **冷启动一次**（`JuwApplication` 启动协程，2026-11-19 补）＋ **重启 / 覆盖安装广播一次**
  （`ReminderBootReceiver`，与其它提醒同一处；`reconcile` 是 suspend，所以那一条走 `goAsync`）。
  以前只有页面那三处——骑到一半重启手机、或进程被回收后不再打开骑行页，这一轮再也不会还车，
  用户只会在账单上看到超时费。`reconcile(catchUp = false)`（设置变更）**不追补**触发点已过的
  这一轮——刚打开开关不该让 App 立刻还车；已排着的闹钟也不撤，到点按最新设置复核。
  `run` 的早退（开关关 / 非账号方式 / 没到点 / 过了迟到窗口 / 已执行过）**都不落键**：
  那是"这次不该跑"，不是"这轮跑完了"。
- **订单结束后要通知活着的页面**（2026-10-19）：Worker 拿不到页面的 `KvcxRideController`，
  只清 DataStore 会出现「自动还车后车辆卡片还在、只是没有时长条」。`EbikeRideSignal.notifyEnded()`
  是唯一交接点；RideScreen（`BikeMapViewModel`）与快趣账号页（`KvcxViewModel`）各收一次，
  清 `ride` 并补一条 Snackbar。手动还车也发一次空文案，清账号页那份状态。
- **执行窗 = 触发点 ~ 免费结束后 5 分钟**（`EbikeAutoReturn.isDue`，迟到窗口与免费提醒的
  `END_WINDOW_MS` 同口径）：闹钟晚到十几秒仍要还车，拖过窗口就不再追；窗口外由
  `reconcile` 清残留排程。
- **结算口径与手动还车共用** `performReturnBike`（`KvcxRideController.returnBike` 与
  `runAutoReturn` 都调它）：本地走时在订单结束那一刻截停、扣款确认轮询、结果卡字段
  **只允许一份**。成功 → 通知 + `AppKvcxSideEffects.recordRide` + `endRideAndBurn`
  （收计时 / 焚码 / 撤自动还车闹钟）；订单已不在 → 静默收尾（可能其他端还了）；
  未登录 → 通知并停。订单在案时**不给** App 内「结束计时」（`ride == null` 才露出），
  所以不存在"结束计时但订单还在、自动还车继续排"的组合。
- **与免费时长提醒两套独立开关**：自动还车开着、免费提醒关着也照排（反之亦然）——
  别把它的排程塞进 `EbikeFreeRideReminder.check` 的开关分支里。
- 通知：channel `ebike_auto_return`（HIGH + 震动；新 id 的理由同 `_v2` 踩坑）、
  通知 id **1014**、落点 requestCode **2007**（与免费提醒 2000/2005/2006、余额 3005/3006
  错开）；「通知强提醒」开着时补一次直接震动。同 id 覆盖——第 1 次失败会被第 2 次的
  结果顶掉，不堆一摞。
- 红线：`EbikeAutoReturnTest` 钉住时刻 / 吸附 / 文案 / 重试判定 / 循环时序；
  改这块先跑它和 `KvcxRideControllerTest`（开锁要排自动还车、未确认不排）。

## 精确倒计时（已删除，2026-09-30）

- 「精确倒计时」（微信通知校准，DESIGN §3.9 曾有）**已按用户要求整套删除**，别当漏项加回来：
  `ui/ebike/WechatRentListener.kt`（`NotificationListenerService`，要「通知使用权」）、
  `domain/WechatRentNotice.kt`、`EbikeFreeRideReminder.calibrateRideStart` / `endRideFromNotice`
  两个入口、prefs 两键（`ebike_precise_countdown_enabled` / `ebike_precise_calibrated_at`）、
  设置弹层的开关与授权提示、`EbikeCapabilities.wechatNoticeCalibration` 能力位、
  manifest 里的服务声明、`WechatRentNoticeTest`。
  免费时长提醒本身**不受影响**：计时起点固定为「点扫一扫」（小程序方式）与「开锁成功」
  （账号方式）两个口径，不再校准。
- **仍适用的口径**（原记在这一节，与服务有关，别丢）：常驻倒计时的起停判据是
  **起点是否变化**（`EbikeFreeRideService.start`）：起点变了就重新
  `onStartCommand` 重建 tick，起点没变才跳过。**别退回「服务在跑就跳过」**——上一轮没结束
  就换车时 tick 循环握着旧起点，倒计时不会重置（2026-09-24 用户报的 bug，当时是
  `running` 幂等标记惹的）。换车（`startRide`）还要顺手清掉上一轮挂在通知栏的提醒。
