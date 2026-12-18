# 今日页 · 课表网格 · 作息表

作用域：改今日页结构、课表网格几何、课程时间口径、课程配色、作息表时读。规格见 DESIGN §3.3 / §3.5。

## 课程时间只有一条口径

- 课程时间**只有一条口径**：`ScheduleCalculator.courseStartMinutes` / `courseEndMinutes`（自定义时间课以 custom 字段为准）。
  排序、行内时刻、倒计时、进度条、`coursePhase`/`nextCourse`/`dayLastEndMinutes` 全部走它，不要再自己写 `isCustomTime` 分支。

## 今日页结构：单列列表 + 就地焦点卡（2026-10-13 改版）

- 课程区 = 区块标题「今日课程 · N 节课」+ 一列 `TodayCourseCard`（三种形态**就地**切换）：
  **未上** = 课程色 16% 底 + 左列节次/时间 + 竖分隔 + 课名 / 地点·教师；
  **正在上 / 下一节** = 现版焦点卡形态（主色 8% 底 + 左缘主色竖条 + 状态行 + 进度条，
  **不带左列节次/时间**），**留在列表原位**（不再单独置顶）；
  **已上完** = 整卡置灰 + 右端「已下课」，**只在「课间」露一次**——正在上的课一开始就收起
  （`endedRecent` 在 `ongoing != null` 时恒为 null）；当天最后一节上完走 `todayAllDone` 的
  「今天的课都上完了」提示，不渲染置灰卡。
- 标题计数 = **`timeline.size`**（列表卡片数，不是 `todayTotal`）——数字必须和看到的卡数对上。
- 左列宽度按当天最宽节次标签**实测取齐**（`rememberSectionColumnWidth`）：写死固定值会让短标签
  右侧空出一大截。
- 状态推导：`domain/TodayState` 的 `timeline`（= `endedRecent? + ongoing? + remaining`）与
  `endedRecent`。**`remaining` / `listCourses` / `focus` 语义不变**——桌面小组件（`ui/widget`）
  仍用后者，别改它们的含义。
- 形态切换全走 `animate*`（底色 / 左缘竖条 / 左列宽度收起 / 状态区高度伸缩），焦点转移不硬跳；
  左缘竖条用 `drawBehind` 画（`IntrinsicSize.Min` 与 `AnimatedVisibility` 的固有尺寸测量不兼容）。
- **远课轻提示（`NextStartHint`）已删**：不再有 60 分钟窗口的「下一节」提示。
- 改版前先读 DESIGN §3.3 的 2026-10-13 段。

## 更新卡（2026-12-18）

- 自动检查发现新版本只在今日页顶部出 `UpdateTodayCard`，不再自动弹窗。位置是顶栏下
  **第一项**：正常内容在 `TodayContent` 的 `LazyColumn` 首项，先于进行中服务卡与课程区；
  加载 / 空课表走 `TodayCenteredShell(topContent = …)`，同样在顶部。它随正常列表滚动，
  不做悬浮层。
- 卡片只做单行提示（约 48dp，`semanticColors.warning` 16% 橙底 + 更新图标 + 版本号 + 箭头），
  不放日志、校验值、下载按钮。点整卡开 `ui/me/hub/UpdateDetailsSheet`；清单在检查时已取回，
  点开不再联网。
- 「稍后更新」在详情底部，只压住**同版本 24 小时**；期间更高版本立即重新提示，到期恢复；
  手动检查不读延后。旧的永久忽略版本（`ignoredUpdateVersion` / `shouldAutoPrompt`）已删。
- 调度与状态只在 `data/repo/UpdateCenter`：回前台立即查、10 分钟内不重复；三个即时源
  并发对冲（900ms 启备用、整轮 6 秒封顶）；失败 30 秒起指数退避、最长 30 分钟。
  `UpdateCheck.LIST_URLS` 走 `RepoMirror.freshUrls`，排除 jsDelivr 小时级分支缓存。
  改检查节奏或源表时同时看 `.agents/rules/tests.md` 的 `UpdateCheckTest` / `RepoMirrorTest`。

## 学期外（今天不在这张课表的学期内，2026-11-05）

- 「本周」**只有一个来源**：`ScheduleCalculator.todayWeekOf(semester, date)`（学期内 1..totalWeeks，
  否则 null）。**不要**把 `weekNumberOf` 的裸结果当本周用——学期结束后它会一路涨到 30+，
  课表页「回到本周」永远点不掉、今日页顶栏显示「第 37 周」（2026-11-05 用户报障的根因）。
- 课表页：`WeekUiState.todayWeek == null` 时，右下角悬浮「回到本周」、周次弹层里的同名按钮、
  「本周」chip 徽标全部不出现；`goToToday()` 是空操作。教务侧 `JwScheduleListScreen` 同口径。
- 今日页：`TodayState.inTerm == false` 分三种文案——未配置学期 / 尚未开学（`afterTerm` 假）/
  「当前课表不在本学期」（`afterTerm` 真，多半是切到了旧学期课表，CTA 去课表页换课表）。
  `TodayState.week` 在学期外恒为 0，顶栏「第 N 周」随之消失；设置页 / 教务账号页的周次
  同样只认「0 = 不在学期内」或学期内周次，不能印裸周次。
- 空态 / 加载态的贴底收件箱卡吃 `LocalBottomBarClearance`：净空垫在 `TodayCenteredShell`
  整列底部，**别只垫居中区**——那样卡的最后一行会被悬浮胶囊压住（用户报的「界面被挤压」）。

## 进行中服务卡（2026-10-21，DESIGN §3.3）

- 位置：**没有在案骑行时在作业卡与收件箱列表之间**；**有在案骑行时提到课程区之前**
  （列表第一项，2026-10-22 用户口径：骑行是最需要一眼看到的状态）。
  **位置判据 = `kvcxRideActive`**（= 快趣单例 `state.ride != null && loggedIn`，**同步**）；
  冷启动到第一次成功快照之前，再并上落盘的 `kvcxRideHint`（见「切 Tab / 冷启动的首帧」）。
  别用过了能力闸的 `kvcxRideState`：能力闸读的 `ebikeUseMode` 是 DataStore 冷流，新组合
  （切 Tab / 二级页返回）的第一帧恒是默认档（小程序方式 → `inAppRide=false`），第二帧才发真值，
  位置会晚一帧翻真、`animateItem` 把卡片从列表下方滑到顶部（2026-11-12 用户报「切 Tab 时
  快趣卡从界面底部跳到顶部」）。与 `DoneLingerGate` 同一条纪律：位置判据必须同帧成立。
  key 始终是 `item(key = "active-services")`，两处条件渲染、不会同时出现；移动靠
  `Modifier.animateItem()` 过渡。本体 `ui/today/ActiveServiceCard.kt`。
  快趣骑行 / 胖乖开水 / 趣智洗澡 / U净 洗烘谁在进行中谁占一行（一张 AppCard 平铺 +
  `AppCardDivider` 分隔，行进出场 220/160ms），全无整卡不渲染。
- 各行真相源与刷新口径（**零新增常驻网络路径**）：
  - 快趣：`Graph.kvcxRide` 单例（2026-10-21 从 BikeMapViewModel 私有提升；骑行页 / 快趣账号页 /
    今日页服务卡共享同一份状态与事件）。今日页只读 `state` 流；查询 = 进页 / 回页（`ON_RESUME`）+
    下拉各静默一拍，**不轮询**；`ON_RESUME` 走 **60 秒节流**（切 Tab / 二级页返回都会重建组合，
    不挡会反复打扰第三方接口；下拉传 `force=true`）。能力闸 =
    `EbikeUseMode.capabilities().inAppRide`（小程序方式不查在案订单）。
    **小程序方式有 `freeRideStartAt` 行**（2026-10-21 补）：`ebikeRideStartAt` 落盘计时在
    `EbikeFreeRide.isActive` 窗口内时展示「免费时长」倒计时行——小程序方式查不了在案订单
    （无账号 token），但计时是本机动作；行尾「结束计时」给提前还车的出口（确认弹窗后调
    `EbikeFreeRideReminder.endRide`，连带撤提醒与通知）。两行能力闸互斥，不同时出现。
    行内「开锁⇄锁车」：`locked==true` 显「开锁」→ `resumeRide()`；未锁显「锁车」→ `tempLock()`
    （免确认，与骑行页同闸）；悬置（`unlockPending` / `lockPending`）显「确认中…」置灰；
    有动作在跑（`busy`）时整条动作区收成一枚「还车中… 12s」+ 转圈（见下面「结束动作的两段反馈」）；
    开锁 3 秒冷却内「开锁 / 锁车 / 还车」一起置灰并显剩余秒（2026-10-29 用户口径「都置灰」，
    与骑行页同口径）；
    已锁车的副行追加「已锁车（计费继续）」（临时锁车 ≠ 订单结束）。
    「还车」走今日页本地的 `KvcxConfirmAlertDialog`（文案唯一出处仍是 `kvcxConfirmDialog`）。
  - 胖乖：**`Graph.qiekjWatering` 落盘会话**（`QiekjWateringStore`，2026-10-21）——`unlock()` 流程
    首次进入 Working 时 `begin`，结算 / 失败 / 165 秒超时收尾 `clear`；5 分钟未清按过期静默清除。
    **展示层按服务端自动关阀时刻收行**（`isPastAutoClose`，165 秒，2026-11-06）：流程不在本窗口时
    没人清 store，只靠 5 分钟过期会让水停了卡片还挂着「出水中」；侧栏高亮同一判据。
    它是跨窗口的唯一真相源（今日页与开水页各持一份 `WaterViewModel`，`Working` 只在各自 VM 里，
    互相看不见）。「结束开水」只在流程跑在**本窗口** VM 时可用（`waterCanStop`），否则行只展示 +
    点行进开水页（跨窗口结束没有对应的 VM 可调）。行落点 = 开水页。
  - 趣智：`QzxyWateringStore.watering`（落盘）；对账沿用今日页已有 `WateringReconcileEffect`；
    超 1h / 设备确认结束转「待核对」，按钮切「结算核对」。
    **关水后的完成态报实扣金额**（2026-11-06 用户要求「关水后能看出消费金额」）：副行
    「实扣 ¥x.xx · 设备 · 用时 mm:ss」，金额取 `QzxyUiState.lastSettlement.consumeMoneyMilli`
    ——不新发请求、不查账单。**金额排最前**：副行是单行 + 省略号，服务端设备名可以长到
    「热水器-学生公寓-1号楼-3层-301」，放末尾必被截掉，而它就是这行新增的理由。
    **金额必须按记账起点对**（`QzxySettlement.startedAtMillis` ==
    `QzxyWatering.startedAtMillis`）：`lastSettlement` 不自动清，从趣智页结束的那次今日页
    这份 ViewModel 没跑过结算，直接读会把上一次的钱贴到这一行，宁缺勿错。
    文案唯一实现在 `QzxyWateringFormat.doneSubtitle`（金额缺失整段不写，不留「待结算」占位）。
  - U净：`UjingRepository.orderState`（落盘快照）；对表沿用 10s TTL 节流（进页 / 回页 / 下拉 /
    开弹窗四路同一道闸）；行纯展示点整行进 UJING 页（写操作只在 U净 主页）。
    **取衣提醒（2026-10-29 用户要求；2026-11-05 改视觉）**：`status == "50"` 的完成快照不再随行退场，行切
    「U净 · 衣物已洗完 / 衣物已烘干」+ 状态词「待取衣」（`semanticColors.warning`）+ 副行
    「记得去拿衣物 ·「设备」」，行尾实心主色「我已取走」清快照并收摊提醒（`UjingDoneReminder.revoke`：
    撤完成闹钟 + 撤通知栏已发那条 + 撤免扰队列挂起条，2026-11-06 由单撤闹钟升级）。
    **不要整行置灰**（2026-11-05 用户反馈：灰卡片 + 灰按钮像衣服已经取走了）——这行是
    「已结束、等用户处理」的待办，用正常文字权重 + `warning` 静态点（`ActiveRow.dotColor`，
    仍不呼吸：呼吸只属于进行中）表达注意力。**只有行尾这个动作（或 U净 页「知道了」）能收掉它，
    不设时间上限**；取消 / 超时 / 启动失败（51/52/53/60）不留提醒。快照带 `dryer`（下单时判定），
    文案与设备名兜底都按机型分。
- **订单完成入收件箱**（`InboxKind.KVCX_RIDE / WATER_SESSION / QZXY_SESSION / UJING_ORDER`）：
  挂点全在「数据到手并完成对比」处——快趣在 `postKvcxReturnInbox`（手动 + 自动还车共用，
  **别挪进 `performReturnBike`**：那条被 JVM 单测跑到）；胖乖在流程落 `Success` 处；趣智在
  `handleSettled`（清记账之前取 startedAt 做键）；U净 在 `refreshOrder` 的
  `UjingState.transitToWashDone` 过渡（旧非 50 → 新 50；取消 / 超时不投）。完成只入箱不发
  新通知（快趣自动还车 / U净洗衣完成已有现成通知）。
- 行首呼吸圆点 900ms（同 `WateringBadge` 手法）；计时 `tnum` 等宽 + 每秒（不做 crossfade）；
  行图标用侧栏同款品牌位图 24dp。
- **秒级走时按行隔离（2026-10-22）**：免费计时 / 开水各自在 `FreeRideSlot` / `WaterSlot` 里
  走表（`rememberLiveSecond`，到点停表并回调 `onExpired`），父级只保留
  `freeRideExpired` / `waterExpired` 两个闸。**别把 `now` 再提到 `ActiveServiceCard` 顶层**——
  那样开水 / 倒计时期间快趣行与按钮会跟着每秒重组。
- **快趣行的高亮、状态词与点击反馈（2026-10-22 用户要求；同日三次修订）**：
  `ride.locked == false`（**明确未锁车**）时点亮**整张 `ActiveServiceCard` 的边缘**
  （`AppCard.highlighted` + **`highlightedFill = false`**：只换主色 1.5dp 描边、不抬底色，
  180ms 过渡）；临时锁车 / 锁状态未知不点亮。**不要做成行内描边卡片 / 行内竖条**
  （用户报「卡片内嵌套一个高亮描边卡片」太丑，随后指定改为卡边高亮）——卡内再画一层就是
  气泡套气泡，行内保持与其它服务行同一轮廓。
  骑行中同时给标题后的 `status = "骑行中"`（主色 `labelSmall`）：**边框不唯一承担状态**，
  也进无障碍朗读；锁定 / 未知不显示状态词（已锁由副行「已锁车（计费继续）」交代）。
  点击不再用默认灰色涟漪（用户报「矩形的丑陋灰色背景边框」）：圆角 12dp 裁切 +
  `indication = null`，按下浅主色底 + 0.985 回缩（与侧栏行同族）。**别把默认 indication 加回来**。
  行内不需要为高亮让位的额外留白，快趣行与其它行左对齐。
- **结束动作的两段反馈（2026-10-29 用户报「点还车 / 结束用水没有任何反馈，成功后卡片直接消失」）**：
  - **动作中**：行尾动作钮换置灰的「还车中… 12s」/「结束中…」+ 12dp 转圈（`ActionChip(busy = true)`）；
    快趣的秒数取 `busyAt`（还车链路最坏挂一两分钟），趣智标题切「正在结束…」、副行直接展示
    `QzxyFlowState.Working.step`（停阀 → 等设备结算 → 上报）。**悬置态（`unlockPending` /
    `lockPending`）仍只写「确认中…」不加转圈**——它可能挂到下次刷新才消解，转圈转久了像卡死。
  - **成功后**：先亮 **8 秒**完成态（`KvcxDoneRow` / `QzxyDoneRow` / `WaterDoneRow`：静态点 +
    `semanticColors.success` 勾 + 结果摘要；2026-10-31 用户口径从 1.4 秒延长），再走常规 160ms 退场；
    **完成态整行可点**，落在对应服务页。判据是 `rememberDoneLinger` + `DoneLingerGate`：
    结束动作跑过（`busy == RETURN` / 趣智 `flow is Working` / 胖乖 `stopping`）且
    `EndActionGraceMillis`（6 秒）内行数据消失；**到期自然收尾不亮完成态**（165 秒自动关阀、
    后台自动还车 / 订单在别处结束）。
  - **完成态判据必须在组合期同步推进**（2026-10-31，用户报「还车后卡片从下方窜出来」）：
    不能用 `LaunchedEffect` 晚一帧——那一帧 `rideInProgress` 先翻假，`LazyColumn` 把
    `active-services` 条目从顶部挪到作业卡之后（`animateItem` 开始位移），下一帧完成态亮起
    再挪回顶部，观感就是「已还车」卡从下面窜上来。`DoneLingerGate.frame` 在组合里调用。
  - **换位还要等退场画完**：完成态结尾外层卡还有 160ms 淡出 + 收拢，这期间条目不能换位
    （否则 `animateItem` 演成一边淡出一边往下掉）。`TodayContent` 的 `kvcxPinned` 比完成态
    多留 `ServiceCardExitGraceMillis`（200ms），换位时卡片已不可见。
  - **完成态与进行中行必须共用一个 `AnimatedVisibility`**（内容 `if (visible) 进行中 else 完成`）：
    拆成两条会同时占两行高、卡体当场弹一下。开水那行原来用 `waterSession?.let { WaterSlot }`，
    会话一清 Slot 就卸载、退场没有载体——现在 Slot 常驻、`session` 可为 null（2026-10-29 改）。
  - **进行中 ⇄ 完成态的就地切换（2026-10-31 用户报「高度瞬间少 11dp」）**：两态内容走
    `AnimatedContent` + `SizeTransform(200ms)` 交叉淡入。完成态没有行底进度条，直接换内容
    会让卡片高度硬跳一截；高度动画由 `rowSwapSpec()` 收平。`contentAlignment = TopStart`，
    文字左缘与首行基线不动——**别改 Center**（两态高度不同，居中会让文字在过渡中上下滑）。
    退场（`active` / `done` 都假）用 `rememberLastRowMode` 沿用最后显示的形态：自然到期
    （开水 5 分钟 / 趣智 1 小时）、后台自动还车不在 160ms 收拢动画里闪「已结束 / 已还车」，
    完成态停留结束也不闪回「进行中」。退场那份读不到实时数据，用 `rememberLastValue` 兜。
  - **文字与进度条的动效细节（2026-10-31）**：标题与状态词字号不同，走 `Modifier.alignByBaseline()`
    锁首行基线（`CenterVertically` 会让小一号的状态词低约 2sp）；进度值走
    `animateFloatAsState(400ms)` 平滑推进（ui-common 高频数值口径），不做数字 crossfade。
  - 今日页要收趣智的 `QzxyEvent.Notice`（`qzxyViewModel.events`）：结算成功 / 被挡的原因只在
    这条流里，今日页是「结束用水」的动作点，不收就静默丢掉（与开水 `WaterEvent` 同一条写法）。
- **行底时长进度条（2026-10-22 用户要求）**：`ActiveRow(progress = …)` 在行内容之下画一条
  3dp 全宽 `LinearProgressIndicator`，`status` 旁的 `statusColor` / `progressError` 走 error 色。
  各行的窗口与文案：
  - **快趣（账号方式，骑行卡）**：起点 `kvcxFreeStartAt` = `ebikeRideStartAt`（订单创建 /
    开锁时刻，调用侧只在 `kvcxInAppRide` 时传）。免费窗口内 = `progressFraction`（满格递减），
    状态词 =「骑行中 · mm:ss」（`formatRemaining`）；过点（`!isActive`）切
    `overtimeProgressFraction`（**15 分钟一格**，满格后保持 1f）+ error 色，状态词换成
    「超时 X 分钟」（`overtimeMinutes` 向上取整）。**临时锁车照挂进度**：计费仍在继续，
    不能因为车锁了就藏掉超时。没有计时起点（≤0）则不画条、只留「骑行中」。
  - **快趣（小程序免费计时行）**：只画 `progressFraction` 倒计时条，到点整行照旧消失——
    **不显示超时**：本机没有在案订单，无法判断人是还在骑还是已经还车。
  - **胖乖开水**：`QiekjWateringSession.progressFraction`（165 秒自动关阀兜底，与开水页同口径）。
  - **趣智用水**：`elapsedMillis / QzxyWatering.EXPIRE_MILLIS`（1 小时记账窗口）；
    转「待核对」后不画。
  - **U净**：`1 - liveRemain / durationSeconds`（与 U净 页英雄卡同口径）；旧快照无时长不画。

### 切 Tab / 冷启动的首帧（2026-11-18）

服务卡的位置与内容都必须在**新组合的第一帧**成立。判据晚一帧，`AnimatedVisibility`
就会把行收起再展开（160 / 220ms），下面的作业 / 猜你想用 / 收件箱被顶得上下跳——
用户报的「切 Tab 时提醒卡片重组跳动」。

- **内容闸**：`ebikeUseMode` / `ebikeRideStartAt` **不在页面里订阅 DataStore 冷流**，
  一律走 `TodayViewModel.ebikeUseMode` / `ebikeRideStartAt`（VM 构造期同步读一次真值，
  跨 Tab 保留最后值）。账号方式的骑行行由 `kvcxInAppRide` 控：首帧若落回默认档
  （小程序方式），整卡会先收拢、下一帧再展开。
- **位置闸**：冷启动的 `state.ride` 要等第一次 query 回包。`KvcxRideController.rideHint`
  （`KvcxRideHintStore` 落盘，一枚布尔）在拿到第一次成功快照前把条目钉在顶部；成功快照 /
  开锁 / 还车 / 外部结束 / 退出登录都会让它失效。它**只参与位置**、不参与行内容——提示为真
  但没有骑行时整条零高度、不可见。
- **课程卡 / 猜你想用的 `animateItem` 关位移**（`placementSpec = null`，2026-11-18 反转
  11-12 的课程卡例外）：焦点态会在卡内展开状态行 / 进度条（280ms 高度动画），位移动画会让
  下面各项逐帧追弹簧、文字叠文字；推荐卡虽然自身高度不变，但它上方的服务卡 / 课程卡在变，
  同样不能追。加 / 删课与换槽的淡入淡出不受影响；服务卡条目**仍保留**位移
  （「有订单时提到顶部」是明确需求）。
- **课程卡行底进度条走 `animateFloatAsState(Motion.page())`**（2026-11-18）：进度每 30 秒
  tick 才更新，直接换宽度是一格一跳；与进行中服务卡同一口径（低频数值不做 crossfade）。

## 宿舍报修状态行（2026-10-19；2026-10-21 并入收件箱列表，DESIGN §4.49）

- 位置：**收件箱列表内置顶行**（`InboxTodayCard`，消息行之上；§3.24）；未开学 / 课表为空的
  空态也挂收件箱列表——不能只在有课时才出现。原独立报修卡已删，别加回来。
- 可见性由 `DormRepairRules.cardRecord` 决定：有在途优先（最新提交），没有在途才显示
  3 天内已完成且未被用户隐藏的；完成 3 天后自动不渲染（快照仍保留，收件箱可回查）。
- 行内只展示状态 / 宿舍 · 故障 / 当前节点或完成时间，**两行**：第一行「宿舍报修 · 状态 · 当前进度」
  （当前节点 / 完成时间 / 提交时间跟在状态后面同一行，状态词走语气色，与详情页英雄卡同色系），
  第二行「宿舍 · 故障」；姓名、学号等个人字段解析层已丢弃，**不要**为了「信息更全」把它们加回卡片。
- 数据源：`Graph.dormRepairStore(context).snapshot`（进程级单例）。自动检查在
  `MainActivity.onResume` → `DormRepairReminder.checkOnAppOpen`：30 分钟内不重复请求，
  自动 CAS 登录最多 12 小时一次；今日页下拉刷新顺带 `Graph.dormRepairSync(context).refresh()`，
  与课表刷新并行、不阻塞。
- 点整行进 `SubpageScreen.DORM_REPAIR` 原生详情页；「去学工报修页核对」才开 WebView。
- **在途状态不写 `inbox_messages`**（与办结消息区分）：收件箱只收「发生过的事实」，
  在途是随时刷新的当前态，渲染层直接消费快照（见 `.agents/rules/inbox.md`）。

## 顶栏「+」已删（2026-10-22）

- 顶栏右上角那枚 `Add01` + 下拉（扫一扫 / 付款码 / 百宝箱）**已整套删除**，别加回来：
  三个入口在左侧栏都有（扫一扫是独立按钮、付款码在右下角、百宝箱在「生活」段），
  顶栏再挂一枚就是重复入口。收件箱入口在页面上的收件箱列表（§3.24）。
- 扫一扫的三档判据仍唯一收在 `domain/QuickScan.kt`（侧栏「扫一扫」用
  `rememberQuickScan`）：车身码进 `RIDE`（`focusItemId` = 完整车号）→ 认得准的别家码
  就地提示不跳页 → 其余原文进 U净。取景窗口走 `EbikeScanActivity` 的 **`MODE_RAW`**。
  **别在页面里另写 `if (车号) … else …`**，也别让取景窗口自己解析（解析归本地判据 +
  U净 服务端，见 `.agents/rules/ujing.md`）。
- **别家码那张表只收认得准的**（`FOREIGN_CODES`）：多写一条错的，就是把真机身码判成别人的码，
  比漏拦严重（漏拦只是回到旧行为：跳 U净 后回「未识别到设备信息」）。命中用 `contains`
  而不是 `startsWith`，同一家的域名位置不止一处（`u.wechat.com` / `mp.weixin.qq.com`）。
- **解码格式限定二维码**：显式 Intent 里写 `Intents.Scan.FORMATS` 的**逗号分隔字符串**
  （`putExtra(Intents.Scan.FORMATS, BarcodeFormat.QR_CODE.name)`）。这条读取路径是
  `DecoratedBarcodeView.initializeFromIntent` → `DecodeFormatManager.parseDecodeFormats`，
  它只读 `StringExtra`；**别改成 `putStringArrayListExtra`**（那是老 `IntentIntegrator` 的形态，
  传了等于没设，解码器回到全格式）。
- 空结果 = 取消：静默处理，不弹提示（与骑行页同一口径，2026-09-30 的教训）。
- 送给 U净 的原文走进程内一次性令牌 `UjingScanHandoff`（`SubpageStack.kt`，与
  `WaterAutoStart` 同一纪律）：**不要**改用 `SubpageRequest` 的字段——窗口链恢复会把请求
  重放，等于用户没点又被推进下单页。

## 课表网格导出为图片（2026-10-09；尺寸口径 2026-10-10 改，DESIGN §4.12）

- 入口在课表页分享弹层第 4 行 → 二级页 `SubpageScreen.SCHEDULE_SHARE`（`ui/week/ScheduleShareScreen.kt`）。
  `focusItemId` 复用为「进页预览哪一周」；页内切周是**局部状态**，不动主页面当前周。
- 截图只有一处：`ShareBoard` 根节点上的 `rememberGraphicsLayer()` + `record {}` + `drawLayer`。
  **`drawWithContent` 必须挂在修饰符链最外层**——`record { drawContent() }` 只记录它内部的绘制，
  把 `clip`/`background`/背景图放在它之前，截出来的图底色就是透明的。
- 板 = 可选背景图 + 板头（课表名 / 第 N 周 / 日期范围）+ `TimeRail` + `WeekPage` + 可选脚注；
  **顶栏、底栏、悬浮按钮、Snackbar 一律不进图**。板不画非本周灰态与当前时刻线、空白格不可点
  （`tapBlankToAdd = false`）。
- 尺寸口径：**板 = 课表页的网格在同窗口下的样子**——板宽按**窗口宽**算、行高走与课表页同一份
  `buildGridLayout` 输入（网格可用高 = 窗口高 − 状态栏 − 顶栏 − 底部净空，
  `WeekGridLayout.shareBoardGridHeightDp`）、字号走同一份 `rememberGridTypeSpec`。
  **别退回「按预览区算」**：预览区比课表页的网格区窄（左右留白 + 板内边距）又矮（要装板头 / 选项 /
  按钮），字却是屏幕那一份，图里文字就相对格子偏大、长课名多截一行教室（2026-10-10 用户报障根因）。
  预览按可用区缩放，**缩放只走 `graphicsLayer`**（不改布局）→ 截图仍是板原始分辨率（整屏级，
  1101×2289 @ 1080 屏），别用会改布局的缩放（`size()`/`requiredSize` 组合错一处，预览与导出图就对不上）。
- 出口两条：保存到相册 = `ui/common/BitmapSave.kt`（MediaStore `Pictures/JUWPHub`；旧图留在 `Pictures/水贝贝`，不迁移，与单车出码共用）；
  分享 = `data/repo/ScheduleShareStore.kt`（`cacheDir/schedule_share/` + FileProvider 的
  `schedule_share` 根，只留最近 5 份）。
- **不要把这个页面做成弹层（Dialog）**：实测该 Compose 版本下 Dialog 窗口的内容约束比可视区高一个
  状态栏，底部按钮被挤出屏幕，`decorFitsSystemWindows` 开关无效。二级页的 Activity 窗口 insets
  是本项目已经跑通的形态。
- 网格排版参数走 `rememberGridTypeSpec`（`ui/week/GridTypeSpec.kt`）——页面与导出板**必须**同一份，
  两处各算一遍必然漂移。`GridTypography` 要包**整行**（`TimeRail` + `WeekPage`）：课表页就是这么包的，
  时间轴字号按课名倍率预除过，只包 `WeekPage` 会在「课名字号改过」时让时间轴差一个倍率。

## 可见星期序列

- 可见星期序列以 `ScheduleCalculator.visibleDays` 为唯一来源、`columnOf` 取列下标；
  不要用 `day - 1` 当列号（隐藏周六但显示周日时会错位）。

## 今日页底部固定区已删除（2026-10-20）

- `TodayBottomDock` 与它带的全部卡片（`DockQuickEntries` / `DockEntry` / `EbikeCard` /
  `WaterCard` / `QzxyCard` / `DockHandle`）**已整体删除**，连带 `todayDockExpanded` 偏好
  与 `lifeTabEnabled` 开关。入口全部在左侧栏（`.agents/rules/nav-window.md`「左侧栏」），
  **别按旧描述把 dock 加回来**。
- 今日页列表最后一项自己让开悬浮胶囊：`LocalBottomBarClearance` 加在 `LazyColumn` 的
  `contentPadding.bottom`；空态/加载态走 `TodayCenteredShell` 的底部 padding。
- **趣智校园卡右侧余额点开的是 `ui/qzxy/QzxyEntrySheet.kt`**（§3.18），现在从左侧栏
  「趣智校园」一行打开。**关它一律走 `rememberSheetDismisser` 的 `dismiss(after)`**
  （去登录 / 完成结算 / 失败详情里的「去诊断页」各出口），别退回 `onDismiss()` 直接置 false：
  弹层会从组合里瞬间抽掉，"啪"地消失。面板**没有**「打开趣智校园页」按钮之外的整卡入口
  （2026-10-04 删：整卡本体就是趣智页入口），也别再给面板状态区加 `heightIn` 下限——
  待机态内容约 72dp，垫下限会在主动作下方留一截空白（用户报过的「弹窗下方空白过多」根因）。
- 胖乖 / U净 的入口弹窗同理从侧栏打开（`WaterEntrySheet` / `UjingEntrySheet`），
  与今日页曾经的口径一致：取快递开 `ui/common/ShortcutSheet`。

## 猜你想用（2026-11-17，DESIGN §3.33 / §4.51）

- 位置：收件箱列表**正上方**。正常内容在 `TodayContent` 的 `item(key = "guess")`（`active-services`
  与 `inbox` 之间）；空态在 `TodayEmptyContent` 的 `bottomContent` 里、`InboxTodayCard` 之上。
  **不要**塞进收件箱卡内部，它推荐的是功能入口，不是一条消息。加载态不出卡；无候选整项不渲染。
- **习惯只认真实订单**：胖乖确认出水、快趣建单、趣智开阀、U净下单受理、问渠报名成功，
  各记一条 `GuessUsage`。打开页面 / 弹层**不记**（上一版设计已作废）；卡片自身也不会训练模型。
  「出示付款码」是纯时段入口，不记订单，打开付款码页也不写 `GuessUsage`。唯一写入口是
  `Graph.recordGuessOrder`，别在页面 / 导航处另写。
- 五个记录点别挪：`WaterViewModel` 的 `sessionRegistered` 块、`KvcxRideController.unlock` 的
  `Unlocked` / `Unconfirmed`（动作开始时无在案订单才算新单）、`QzxyViewModel` 的 `Outcome.Opened`、
  `UjingViewModel.createAndPay` 的 `createOrder` 成功之后、`WenquRepository.patchAfterApply`
  （`recordUsage = true`；平台回「已报名」的重复提交传 false）。
- 上课 / 下课信号**对 7 天生效**：周末有课同样推荐快趣（30 分钟内上课 / 20 分钟内下课，下课先判）。
  别在信号前加 `dayOfWeek <= 5` 的闸。
- **换教室不算下课**（2026-11-18）：默认作息 09:55 下课、10:15 上下一大节。信号两侧都有间隔闸
  `MIN_BREAK_FOR_RIDE_MINUTES = 30`：快下课看「与下一节的间隔」，快上课看 `minutesSinceLastEnd`
  与「人是否还在上一节里」。别为了简化去掉这两个闸——去掉就是 09:40 提示「还有 15 分钟下课，
  提前扫个车」，而下一节就在 20 分钟后的同一栋楼。
- 证据门槛**按功能分档**：胖乖 / 快趣 / 趣智 3 次，问渠 / U净 2 次（`evidenceGate`）。
  周末先验先按「历史下过单」过滤，一个都没用过才退回胖乖 → 快趣 → U净 的原顺序。
- 有在案骑行时把 `blocked = setOf(KVCX)` 传进 `decide`：服务卡就在推荐卡上方，别把同一件事
  说两遍。骑行状态必须进稳定器 key，否则开骑 / 还车时卡片不换。
- **出示付款码**只进平日时段表：11:50–12:20、17:20–17:50 两段从原快趣窗口切出（半开区间），
  周末仍走周末先验 / 习惯。卡片落点是 `SubpageScreen.PAY_CODE`（`TodayScreen.onOpenPayCode`），
  图标用 `HugeIcons.QrCodeScan`，不新增品牌位图。付款码没有订单钩子，命中时只有表的基础权重 10。
- 平日时段表、周末先验、周日中午 11:00–13:00 问渠、证据门槛 / 权重 / 上限全在
  `domain/GuessYouWant.kt` 的常量里；改口径只动那里，别在 UI 或 prefs 里写第二份。
- 抽样 key 由 `GuessRules.stabilizerTimeKey` 生成 `槽|时段起点`，完整 key =
  `日期|槽|时段起点|上课信号类型|是否骑行`；tick、订单落库、页面返回都不换卡，槽 / 时段起点 /
  信号类型 / 骑行状态变化或开关重置才重抽。**时段起点不能删**：饭点边界 11:50 / 12:20 /
  17:20 / 17:50 不在 30 分钟槽上，只带槽号会让旧卡跨边界缓存。开关关闭时 `reset()`；
  关 → 开由 store 清空习惯 JSON。
- 不按在案服务过滤、不按登录态隐藏、不做「换一个」；弹层 ViewModel 缺失时退回整页。
- 验证：`domain/GuessYouWantTest`（含饭点半开边界与稳定器时间键、7 天信号、周末、门槛、概率、稳定器）
  + `data/GuessUsageCodecTest`（坏数据只丢单条）+ `KvcxRideControllerTest`（建单只记一次）。

## 课程配色

- 课程配色不按课程名哈希取（12 桶内必然撞色），走 `ScheduleCalculator.colorIndexesBySortedName` / `nextColorIndex`。

## 作息表结构版本

- 作息表结构版本存在 DataStore（`DisplayPrefsStore.slotSchemaVersion`）；改作息要同时调 `DefaultData.SLOT_SCHEMA_VERSION` 并给迁移。
