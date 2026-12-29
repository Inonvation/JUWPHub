# U净（美的校园洗衣） · 规则

入口（三处）：① 今日页「江水生活」的「U净」图标（2026-10-19 自生活页迁入；弹窗含扫码与进页）、
② 左侧栏「扫一扫」（扫到机身码；原今日页顶栏「+ → 扫一扫」2026-10-22 已删）、
③ 我的 → 校园服务 → 「U净」。
页面路由 `SubpageScreen.UJING`。DESIGN §3.23（UI）/ §4.37（技术）。
**P1+P2 已交付（2026-10-01），同日体验补**：登录 / 空闲看板 / 扫码识别 / 套餐 / **下单 →
支付宝 SDK 支付 → 订单卡（倒计时 · 取消 · 云端启动）**；下单可选参数（水温 / 强制投放档 /
烘干 `dryTime`）、洗衣完成提醒（`ui/reminder/UjingDoneReminder`）、页面排版收口
（订单 > 扫码 > 看板 > 账号）。P3 蓝牙机型 BLE 透传启动待做（按学校机型 `moduleType`
实测决定；云端机型的启动已随 P2 交付），端点与 BLE 协议细节在 `docs/archive/plans/ujing-plan.md`（本地）。
**实测定论（2026-10-01）**：匿名 `scanWasherCode` 三种头组合均回 `401 "JWT token is missing"`
——只读也必须登录，**无免登路径**。

## 页面结构与交接（2026-10-16 重排，动 U净 页面前重读）

- 主页（UJING）排版（**2026-11-16 再改版**，与快趣账号页 / 趣智 / 胖乖同一骨架，
  骨架件在 `ui/common/AccountCards.kt`）：`PageScaffoldColumn("U净")` → 身份卡
  （`AccountHeroCard`：WashingMachine / 手机号掩码 /「已登录」/ 凭证口径；本页无充值，
  **不挂 action**）→ **在案订单**（**唯一一张 `StatusHeroCard`**：设备名 + 价格右对齐 /
  模式名副行 → 状态行 → 一枚 48dp 全宽主按钮）→ 三列指标（空闲洗衣机 / 空闲烘干机 /
  收藏洗衣房数，**全页唯一刷新口在本卡右上角**）→ 扫码卡（设备行 → 状态行 → 主按钮）
  → 记录（最近 3 笔账单平铺 + `AppCardDivider` +「查看全部」，**无记录时整块不占位**）
  → 收藏洗衣房看板（行尾删除 / 底部添加）→ 页尾退出（二次确认保留）+ `FooterDisclaimer`。
  **订单卡从「指标之后」上移到身份卡之后**：它是「此刻正在发生的事」，位置要固定；
  原来插在页面中段，每次下单都把下面的扫码主操作推下去一整张卡。
- **有在案订单时扫码降级为次操作**：叠单会被 `confirmPreparedOrder` 拦成「已有进行中的
  订单」，这时再摆一枚 48dp 主按钮就是「点了就报错」的假入口。改成 40dp 描边
  「扫另一台洗衣机」（`ScanSection(orderActive = …)`，高度差由 `AnimatedContent` 的
  size 过渡收平）。
- **动效口径（2026-11-16，用户要求「卡片高度变化要有流畅动画」）**：
  - 订单卡进场**等二级页滑出完**（`Motion.pageMillis`）再播，否则卡片在窗口后面展开、
    用户只看到页面突然变高；进页时已有订单不压延迟（`firstFrameDone` 判据），
    不然每次进页都空等 280ms。
  - 退场一律 `Motion.revealExit()`（accelerate）。原来写的是 `Motion.state()`
    （180ms + standard），收得「黏」——`Motion.kt` 的注释早就规定退场要 accelerate。
  - 洗涤中主按钮**槽位常驻**，放一枚禁用的「正在洗涤… / 正在烘干…」：原来这一档什么都不
    出，卡片当场矮一截、下面内容整体上跳。
  - 支付窗口提示、记录卡、页尾退出、扫码 CTA、「接着选」全部走
    `AnimatedVisibility` / `AnimatedContent`，高度用 expand/shrink 收放，别用裸 `if`。
  - 三列指标的数字走 `AnimatedContent`（`ui/common/AccountCards.kt` 的 `MetricCell`，
    **共享件**：快趣 / 趣智 / 水控 / U净 四页一起变，数值都不是每秒 tick 的倒计时）。
  - 扫码卡状态行（识别中 / 失败 / 引导）走 `AnimatedContent` 的 crossfade，不再 `when` 硬切。
- 看板行的空闲数放大走主色，取数口是 `UjingState.BoardLine.freeCountText`
  （`primaryText` 由它拼出，**别在 UI 里再拼一份「N/M」**）；三列指标的两个空闲数直接
  求和 `board[].line.free` / `board[].dryerLine.free`，别在 UI 里另算一套。
  首拉骨架的判据是 `boardRefreshing && board.isEmpty() && houses.isNotEmpty()`，
  不新增 ViewModel 状态。
- **下拉刷新**（2026-11-05）：`PageScaffoldColumn` 新增可选 `refreshing` / `onRefresh`
  （传了才包 `PullToRefreshBox`），U净 用 `refreshing = loggedIn && boardRefreshing`、
  `onRefresh = { haptics.tap(); viewModel.refreshAll() }`。`refreshAll()` = `refreshBoard()`
  + `refreshOrder(silent = true)`（没有在案订单时后者自己早退，不会白发请求）。
  指示器驻留由骨架内置（`rememberRefreshHold`，见 `.agents/rules/ui-common.md`），
  调用方**不要**再接一遍 hold。
  未登录不接下拉：没有可刷的数据，只会空转。看板卡右上角的刷新图标保留（它是"刷新看板"
  这一个动作，与整页下拉不冲突）。
- 扫码成功 → `UjingDraftStore.open`（Graph 单例，**进程内**）→ `openOrder` 事件 →
  `SubpageActivity.start(UJING_ORDER)`。下单页读草稿渲染：档位单选（AppCard 高亮即
  选中）+ 水温 / 投放 chips + 贴底动作条 + 确认弹层；「去支付」= `submit` 交回选择 +
  关窗（二级页标准右推入 / 滑出）。
- 下单页排版（2026-11-16）：**设备区平铺、不再卡里套卡**——`SettingsSection` 本身已是
  tonal 底的卡，里面再套一张描边 `AppCard` 就是两层边界（口径见 `ui-common.md`）；
  贴底动作条的摘要 **title / detail 各限一行 + 省略**，原来把档位 / 时长 / 价格 / 水温 /
  投放五段全塞进去，窄屏折两行会把动作条顶高、按钮跟着往下走（完整明细在档位卡和
  确认弹层里）。
- **写操作的执行点永远在主页 ViewModel**（下单 → 支付宝拉起 → 支付确认）：二级页是
  独立 Activity 窗口、下层窗口与它的 ViewModel 存活，这条才成立。别的入口要发起下单，
  走同一条「草稿 `submit` → 主页 `confirmPreparedOrder`」通道，**别在第二个 ViewModel
  里复制一份下单链**。
- 草稿**故意不落盘**：几秒内的一次性交接，进程回收即丢、重扫一次即可；跨进程必须
  存活的是订单号（`UjingOrderStore`），别把两者搞混。下单受理成功后 `close()`；
  用户中途返回不清草稿（主页「继续上次识别」接回），重扫覆盖。
- **第二个入口：侧栏「扫一扫」**（2026-10-02 起为今日页顶栏「+ → 扫一扫」，2026-10-22 顶栏
  快捷入口删除后入口在左侧栏；DESIGN §3.3 / §3.23）。扫到的
  原文**不在扫码侧发起识别**——那会复制一份「识别 → 开草稿 → 推下单页」的链，而写操作的
  执行点只有主页 ViewModel 一处。做法：原文走进程内一次性令牌 `UjingScanHandoff`
  （`SubpageStack.kt`），打开 `UJING` 窗口，`UjingScreen(scanRaw = …)` 进页调
  `onQrScanned(raw)`，后面与页内扫码完全同一条路。
  - 令牌而不是 `SubpageRequest` 字段：窗口链恢复重放请求时**不得**再扫一次。
  - `onQrScanned` 开头有**未登录拦截**（识别接口要 token，匿名回 401）：命中时只提示
    「识别洗衣机需要先登录 U净」，不发那条注定失败的请求，并**把原文留 10 分钟**
    （`UjingViewModel.pendingScan`）：`repo.loggedIn` 收集器在 false→true 时自动接着识别，
    用户不用回去重扫；超时作废，免得用户在别处登录也被推进一次识别。页内扫码入口
    本来只在登录后可见，这条拦截只作用于侧栏扫一扫进来的那一档。
  - 进页后「识别成功 → 跳下单页」是**同一秒内的第二次窗口启动**：`openSubpage` 的防连点
    （`LaunchGate`）必须按目标分槽，否则下单页导航会被静默吞掉、表现为「进了 U净 页但
    没识别」（2026-11-05 修，口径见 `nav-window.md`）。
- **扫码那一跳也留协议样本**（`UjingRepository.dumpScanWasher`，debug 专用）：`scanWasherCode`
  的**原文与响应**落 `filesDir/ujing_debug/scan_washer_<原文散列前 6 字节>.json`。
  原文只写在文件内容里、不进文件名；token 在请求头不落盘；落盘失败静默。这是「机身码到底长
  什么样」的唯一来源——样本到手后 `domain/QuickScan.kt` 的判据可以从「其余全给 U净」收敛成
  白名单（现在那条偏宽的取舍写在它的 KDoc 里）。
- 历史账单：**本 App 发起的订单留痕**（`UjingHistoryStore`，prefs JSON ≤50 笔，新的
  在前；upsert 同 orderId 去重，刷新更新原条目，取消标注 60 也算一笔）。服务端账单
  接口没有协议样本（端点表只有 `orders/running`），**别猜端点**，拿到官方抓包样本
  再评估换数据源。

## 协议与指纹

- 网关 `https://phoenix.ujing.online/api/v1`，壳 `{code, message, data}`，`code == 0` 成功；
  `401 / -99` = 会话过期（`UjingSessionExpiredException`）。
- **三组「客户端指纹」**（2026-10-22 修正）：取码/登录 `ZI`（2.4.3）；门店查询
  `stores/near`（含看板的 `keyword` 搜索）用 `ZA`（2.4.18，**不带 weex / UA**）；业务
  （扫码 / 套餐 / 订单）`BI`（2.4.2）+ `weex-version: 1.1.30`。
  **`devices/reserve` 已停止使用**：本校服务端对 ZA / BI 两组都回
  `code=1614「暂不支持预约，请扫码洗衣」`（2026-10-22 实测，不是 token 问题）。
  旧「洗衣房空闲」看板改从 `stores/near?keyword=<店名>` 的 `storeInfo[]` 取：
  `category 1` 洗衣机 / `2` 烘干机，`access` 空闲、`num` 总数。
  **没有客户端签名**（无需逆向任何加密函数）。服务端对 code 宽容（ZA/BA 亦可用）。
- 看板按**店名 keyword** 查，不要拉不带 keyword 的附近列表：后者只回最近的几十家，
  「13 栋」这类店会被截在 2km 列表外（实测 53 家只到 0.59km）。
- 服务端收紧校验时**先改 `UjingApiConfig`**（版本号 / UA / 头组合），改前重新抓包对齐。
- 注意平台把经度拼成 **`lont`**；`devices/scanWasherCode` 必须传**二维码原始内容**（勿预提取 uuid）。

## 红线（违反即打回）

1. **不绕过支付**：费用全走官方渠道（支付宝 SDK，orderInfo 服务端签发）；不代付、不伪造支付
   凭证、不做"免费洗衣"；不做批量 / 自动 / 抢单脚本（社区有，别学）；只操作使用者本人有
   使用权的设备。
2. **写操作零自动重试 + 二次确认**：下单 / 取消 / 启动都是写操作；超时后先查在案订单
   （`refreshOrder`），确认没有已创建的订单再让用户重试，绝不盲目重发；**已有在案订单
   不允许叠单**（主页 `confirmPreparedOrder` 先拦，下单页确认弹层是二次确认）。
3. **登录节制**：只在用户主动点「获取验证码」时发码（60 秒冷却，UI 与 ViewModel 双保险）；
   短时间高频登录会被服务端限制数十分钟（实测）。会话过期**绝不自动重登**——清 token 留手机号，
   由用户重新登录（`UjingRepository.markExpired`）。`markExpired()` 同时留一条「已过期」
   标记，下次进 U净页由 `SessionExpiredNotice` 提示（口径见 `login-session.md`；
   主动 `logout()` 清标记，不提示）。
4. **不后台轮询**：看板只在进页 / 手动刷新时拉取；订单轮询限"页面可见 + 15 秒"（`LaunchedEffect`
   随组合取消）；完成提醒用 `setAlarmClock`（洗涤中按剩余、已支付未运行按模式总时长兜底，
   兜底早响时 check 按新剩余重排），到点也只查**一次**订单详情，不是轮询。完成通知**一单只发
   一次**（2026-11-06 修）：`UjingState.shouldNotifyWashDone` 两道闸——只有核对首次看到转入 50
   （快照已是 50 的冷启动重看不发，否则每开一次 App 重弹）且订单仍在案（刷新期间已点
   「我已取走 / 知道了」不发）才发；确认取衣走 `UjingDoneReminder.revoke` 收摊（撤闹钟 +
   撤已发通知 + 撤免扰队列挂起条），免扰补发那条也一样被撤掉。
5. **凭证**：手机号 + token 只进 `secure_ujing`（EncryptedSharedPreferences，已排除两套备份规则）；
   token 绝不进 Logcat / 剪贴板；**网络层无日志拦截器**。
6. **启动前先查订单状态**：服务端对已运行订单返回 `{}` 静默拒绝（HTTP 200、无 `code` 字段）；
   `status ∈ {40,50}` 直接禁启动按钮；云端启动受理判定 `code==0` 或 `1703 + errorCode==0`
   （`UjingState.commandAccepted`）。订单号必须落盘（`UjingOrderStore`）——重启丢 orderId
   服务端就无从签发指令，社区实测教训。
7. **只借鉴协议事实，不复制代码**：参考项目里 NcepuJw 是 GPL-3.0、FlandreSY 是 AGPL-3.0——
   端点 / 参数 / 状态码是事实，实现必须自己写。
8. 扫描窗口的**原文模式**（`EbikeScanActivity.MODE_RAW`）是给本功能复用骑行扫码窗口的唯一入口，
   改动时保持骑行模式（不传 extra）行为不变。

## 支付通道（2026-10-29 核对官方 2.4.18）

- 官方客户端支持支付宝 + 微信（`channel=wechatPay`），微信走 `WXPayEntryActivity` +
  OpenSDK，appId `wx32b6b6e1d84c8dac` 绑定官方包名 `com.midea.vm.washer` + 官方签名。
- **本 App 不接微信支付**：第三方包名 / 签名与官方 appId 不匹配，微信客户端会拒绝；
  U净服务端也不会给我们的 appId 签发参数。不要复用 / 伪造官方 appId（红线）。
- 只保留支付宝。若后续要评估 H5 / 小程序兜底，先用**已完成订单**探测
  `payment/arguments?channel=wechatPay` 是否返回 `mweb_url` / 跳转串；
  未确认前不写代码，也不对未支付订单调用（可能锁支付参数）。

## 下单可选参数（2026-10-01 体验补，改前重读）

- **口径：「服务端声明需要才发」**。实测五基础字段（type / deviceTypeId / deviceId /
  deviceWashModelId / storeId）即可下单成功；可选项是给声明了开关的机型兜底。
- `washTemperatureId`：仅洗衣机业务（type != 2）且 `isWashTemperatureEnable` 时发；
  枚举**固定** 1=常温 / 2=30℃ / 3=40℃ / 4=60℃（`UjingState.temperatureOptions` 单一来源），
  UI 默认常温。
- `wp_detergentGearId` / `wp_disinfectantGearId`：**投放加购**（2026-10-02 起开放给用户，
  此前只有强制投放机型自动补）。非烘干机的扫码结果卡出「洗衣液 / 消毒液」chips，默认按
  `isForceDetergent` / `isForceDisinfectant` 勾好（`UjingState.addonDefaults` 单一来源），
  用户可改；勾了才发**标准档**（`UjingState.DETERGENT_STANDARD_GEAR` = 1 /
  `DISINFECTANT_STANDARD_GEAR` = 4）。**档位本身不可选**——其余档位的价格语义没有实样，
  造出来就是瞎报价；未声明投放的机型发档位可能被拒（下单报错，关掉再试）或被忽略，
  金额一律以支付宝实付为准（确认弹层已注明）。
- `dryTime`：仅烘干机，协议口径 = 分钟 / 10（`UjingState.dryTimeFor`）。差价计价取
  `additionDryTime.options` 所选分钟，一档一价取 `model.time`。
- `orders/{id}/detail` 固定带 `additional=price`（照抄官方抓包形态，取 `payPrice`）。
- 订单快照（`UjingOrderSnapshot`）的 `createdAt`（支付窗口基准）与 `durationSeconds`
  （进度条分母）**只在下单时写、刷新原样保留**；旧版本快照两列为 0，UI 各自退回静态提示。
- **协议样本采集（debug 专用）**：`UjingRepository` 的 `debugDumpDir`（Graph 只在
  `BuildConfig.DEBUG` 配 `filesDir/ujing_debug`）把 `program/info` 原始响应整包落盘，
  一台设备一份。投放声明的完整字段形态（是否还有「可选投放」之类开关）就是靠它补样本；
  `adb shell run-as edu.jxslu.schedule.debug cat files/ujing_debug/program_info_<id>.json`。
  响应体不含凭证，落盘失败静默；release 恒不落盘。

## 订单守卫与看板（2026-10-16 优化，改前重读）

- **终结态订单不挡新单**：`UjingViewModel.confirmPreparedOrder` 只在快照**未终结**时才可能拦。
  完成 / 取消 / 超时 / 失败的快照要留到用户点「知道了」（卡片要展示结果），但业务上它已不在案
  ——拿它拦新单就是「洗完再扫烘干机、先报上一单没完成」的 bug。快照还可能停在旧值「洗涤中」
  （轮询只在 U净 页可见时跑），所以有非终结快照时**先 `repo.refreshOrder` 对一次**：服务端说
  结束了就放行，仍进行中才拦；**刷新失败保守拦住**（写操作零自动重试），会话过期的提示由
  `handleFailure` 发、别再叠一条。
- **看板每行两条**：`UjingBoardRow` 的 `line`（洗衣机）与 `dryerLine`（烘干机），同由
  `UjingState.boardLine` / `dryerLine` 聚合（共用 `lineFor`）；UI 出「烘干机 空闲 N/M」。
- **看板数据源（2026-10-22 改）**：`UjingRepository.storeCounts(店名)` 逐店调
  `stores/near?keyword=<店名>`，从 `storeInfo[]` 按 category 1/2 拼洗衣机 / 烘干机组；
  **别再回到 `devices/reserve`**（1614）或**不带 keyword 的附近列表**（截断到最近几十家）。
  命中规则：店名 `trim` 后**精确 → 包含**；都不中返回空，**不回退列表第一条**——keyword
  搜索的首条可能是别的楼，张冠李戴比「暂无设备数据」更糟。
  单店失败只影响那一行；`UjingBoardRow.error` 会把失败原因显示出来，不再只写「获取失败」。
- **看板并发与取消**：多店并发上限 4（`BOARD_CONCURRENCY`，侧栏 `loadUjingFreeText` 同口径）；
  连点「刷新」取消上一轮（`boardGeneration` 只让最新一轮写回），同一轮的会话过期只提示一次。
  `runCatching` 会吞掉 `CancellationException`，并发块里必须手写 catch 并重新抛出。
- **侧栏 U净 状态**：`loadUjingFreeText` 与看板同源（逐店 `storeCounts` → `boardLine`
  只数洗衣机）；未登录 / 无收藏 / 全失败时不显示。节流时刻只在请求**正常走完**时落，
  侧栏收起取消的请求不算数（否则再展开 30 秒内不会补拉）。
- **今日页 U净 弹窗显示洗涤状态**（2026-10-19 自生活页迁入，`ui/ujing/UjingEntrySheet`）：
  弹窗只读 `Graph.ujing().orderState`；**订单对表在打开弹窗那一下做**（`TodayScreen` 的点击处，
  10 秒节流，见 `UJING_ORDER_REFRESH_TTL_MILLIS`——快照只在 U净 页轮询，不这样拿到的是下单时的
  旧状态）。非终结订单顶部出 `ui/ujing/UjingScreen.UjingOrderStatusLine`（设备名 + 状态 +
  洗涤中剩余时间，本地每秒换算）。
- **状态文案服务端优先**：`refreshOrder` 把 `detail.statusRemark` 存进快照
  （`UjingOrderSnapshot.statusRemark`，旧快照读成空串），展示统一走
  `UjingState.statusLabel(status, remark)`——服务端文案非空优先、本地表兜底。**别再直接
  `statusText(status)`**（订单卡与今日页弹窗两处都改了）。
- **今日页取衣提醒（2026-10-29 用户要求；2026-11-05 改视觉）**：订单完成（`status == "50"`）后，今日页
  「进行中服务」卡的 U净 行**不随行退场**——切「U净 · 衣物已洗完 / 衣物已烘干」+ 状态词
  「待取衣」（`warning` 色）+「记得去拿衣物 ·「设备」」，行尾「我已取走」调
  `UjingRepository.dismissOrder()` 并收摊提醒（`UjingDoneReminder.revoke`：撤完成闹钟 +
  撤通知栏已发那条 + 撤免扰队列挂起条，2026-11-06 由单撤闹钟升级）。
  **不整行置灰**（2026-11-05 用户反馈：灰卡片 + 灰按钮像衣服已经取走了）：正常文字权重 +
  `warning` 静态点 + 实心主色动作钮；圆点不呼吸（呼吸只属于进行中）。
  **只有这个动作（或 U净 页「知道了」）能收掉，不设时间上限**；取消 / 超时 / 启动失败
  （51/52/53/60）不留。快照新增 `dryer`（下单时 `UjingState.isDryer` 判定、刷新原样保留），
  标题与设备名兜底按机型分（烘干机不说「洗完」）。
- **进页对表走静默**：`loggedIn` 收集器里那次 `refreshOrder` 用 `silent = true`（进页补数据不该
  把订单卡按钮闪成加载圈）。

## 烘干机（2026-10-16 首版；2026-10-29 补差价计价，改前重读）

- **判定 `UjingState.isDryer(type, deviceTypeId, deviceTypeName)`**：`program.type == 2` 为准
  （协议事实），`deviceTypeId == 3` 与机型名含「烘干 / 干衣」兜底（与看板同一判据）。
  请求体的 `type` 字段照原样发；`dryTime` 是否带由 `isDryer` 决定（见下）。
- **两种计价形态**（官方 2.4.18 `assets/washer/program.js`）：
  - **差价计价**：`deviceWashModel[].additionDryTime` 存在，形如 `{title, options:[10,20,...]}`。
    四个初始档位是温度模式（`workModelName`，如高温烘 / 中温烘 / 低温烘 / 常温烘），
    时长在 `additionDryTime.options` 里另选——**服务端给几档渲染几档，禁止写死 10/20/30/40**。
    下单 `dryTime = 所选分钟 / 10`；价格 = 基础价 + 按每 10 分钟单价线性加价。
  - **一档一价**：没有 `additionDryTime`，每个档位自带 `time`；卡片标题 `名称-N分钟`，
    `dryTime = model.time / 10`。
- 下单页：有 `additionDryTime` 时档位区标题「烘干模式」+ 下方「烘干时长」chips；
  没有时标题「烘干时长」、档位卡标题带时长。**水温 / 投放整块不出**（都是洗衣概念），
  `addonDefaults(isDryer, …)` 恒不勾。
- 差价计价默认**不预选时长**（官方也要求显式选择），未选禁用下单；换档位后原时长不在新
  options 里就清空。`isDefault` 用于默认选中档（服务端数字 0/1，宽容解析），缺省回退第一条。
- 预估价只用于确认弹层 / 订单卡，**实付以服务端 `payPrice` / 支付宝为准**。
- `dryTime` 发送条件由调用方 `isDryer` 决定（官方 `submitOrder` 按 deviceTypeId 判），
  `UjingApi` 只按非空发；不再用 `type == 2` 卡死。

## 命名与文案

- 页面显示名「U净」（用户 2026-10-01 拍板，不用「洗衣房」）；模块与包名用 `ujing`。
- 图标 `HugeIcons.WashingMachine`（本地 JAR 查核，勿猜）。
- 看板文案口径在 `UjingState.BoardLine`（`空闲 N/M` / `暂无空闲` + `约等 X 分钟`），UI 不另拼。
- **页内提示带语气**（2026-11-16）：`UjingViewModel.events` 是 `Channel<NoticeFeedback>`，
  每个 `notify(...)` 自己指定 `NoticeTone`——成功（登录 / 验证码 / 下单 / 支付 / 启动 / 取消）
  走 Success，失败走 Error，要用户处理（未登录先扫、已有在案订单、取消支付）走 Warning，
  纯播报（退出登录、支付确认中）走 Info。**别在 `UjingScreen` 的收集处写死语气**：此前那里
  一律 `NoticeTone.Warning`，于是「启动成功」顶着警告三角出来，用户读成报错。
- 云端启动成功文案是「启动成功，请留意洗衣机是否开始运转」——受理判定只是「服务端接下指令」
  （`commandAccepted`），机器是否真转起来看随后 `refreshOrder` 的状态行，所以不断言已运转。
  别再写回「启动指令已受理」这种系统日志腔。
- 订单卡那枚**禁用主按钮**的文案跟着状态走：40 按快照 `dryer` 分「正在洗涤… / 正在烘干…」，
  21「正在启动…」、24「正在投放洗衣液…」、30「正在自洁…」，其余中间态兜底「订单处理中…」。
  它覆盖的是「已支付、没有可点动作」的全部状态，别一律写「正在洗涤」。

## 下一步（P3 动工前重读）

`docs/archive/plans/ujing-plan.md` §4.7（BLE 通道三坑：随机地址必须扫描连接、stopScan 后 delay(400ms)、
静默拒绝）与 §2.5 坑表。先实测学校机型 `moduleType`（扫码结果卡的「通信模块」行）：
1/5 = 纯蓝牙 → 必做 BLE；0/2/3/4/7 → 云端启动已随 P2 交付，无需 BLE。
遗留实测：JWT 有效期（登录后 base64 解 `exp`）。
