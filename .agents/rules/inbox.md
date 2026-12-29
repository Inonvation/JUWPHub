# 收件箱

作用域：改收件箱的数据层、投递挂点、今日页收件箱列表或收件箱页时读。规格见 DESIGN §3.24 / §4.38。

## 入口只有一处（2026-10-21 收口）

- **今日页收件箱列表**（`ui/today/InboxTodayCard`，2026-10-22 起**不包 `AppCard`**：直接铺在
  页面底色上，标题行 + 发丝线分隔的行；标题行**不摆行首图标**，分割线与列表同宽、左右对称）
  是唯一展示入口：常驻（今天没消息也渲染
  单行空态——**空态文案在标题行里**「收件箱 · 今天没有新消息」，2026-10-23 用户要求
  不在底部占独立行），只列**今天**的消息（按 `timeGroupOf` 的 TODAY 桶本地日期过滤），标题行
  「查看更多」进收件箱页（完整列表 + 一键已读 + 多选删除）。空态页（未开学 / 课表为空）
  贴底也挂——余额预警这类消息不依赖学期。
  **别把 `AppCard` 包回来**：用户口径「列表式，不包裹在气泡里」。
- **宿舍报修状态行**是列表内置顶行（消息行之上）：渲染 `DormRepairRules.cardRecord`
  （在途优先 / 3 天内完成），点行进 `DORM_REPAIR`。**在途状态不写 `inbox_messages`**、
  不进「今日 N 条」计数——收件箱只收「发生过的事实」，在途是随时刷新的当前态；渲染层
  直接消费 `DormRepairStore.snapshot`。别把办结消息（`DORM_REPAIR` kind）和在途状态行
  混为一谈：前者是事实留痕（同键去重），后者是状态展示（快照驱动）。
- 顶栏「+」整套（2026-10-22 删除）、「+」图标本体的未读红点、左侧栏「工具」段的行都已删，
  别再加回去；
  来源图标统一在 `ui/inbox/InboxKindIcon.kt` 的 `inboxKindIcon`（列表与页共用，勿另写）。

## 收件箱是旁路，不反向打断业务链

- 投递只发生在各业务链「数据已到手并完成对比」的结果点上（`ExamSync` 落快照后 /
  `ScoreSync` 写库后 / `ScheduleSync.check` 自动合并后 / `SelectionAlertReminder`
  发通知成功处 / `BalanceAlertReminder` 判定处 / `DormRepairSync` 对比出
  「上次未结束 → 这次结束」处 / `ScheduleTermImport` 归档完成与新学期已出处）。
  **收件箱链路自己不发任何网络请求**；
  `InboxRepository` 的每个写操作内部吞错只留日志——留痕失败不能让主链路跟着失败。
- **已读的来路**（2026-11-12 补齐）：点行（`markRead(id)`）/ 收件箱页「全部已读」/ 多选标已读 /
  调课处置完成（`markKindRead`）/ **打开消息落点页**（`markRouteRead(route)`，收口在
  `SubpageActivity.onCreate`）。最后一条兜的是通知：调课 / 考试 / 成绩 / 余额 / 轮次 / 问渠 /
  报修的通知点进来直接落二级页，页面上没有「点行」这个动作，此前看完返回今日页红点还在
  （用户报障）。同落点的多条一起清（它们指向同一个页面）。**别改成各目标页自己写
  `LaunchedEffect`**——十来个页面各写一遍，新通知迟早漏一处；也别只认通知来源
  （`SubpageRequest` 不带「从哪来」，通知跳板 / 小组件 / 页内入口最终都开同一个窗口）。
- 去重语义三条（`domain/InboxRules`，`InboxRulesTest` 钉住）：无键插入；未删重投刷新并
  **重新置未读**（状态型「已读后次日仍低 → 重新未读」靠它）；**已删重投只刷新不复活**。
  消息键见 `domain/InboxKeys`，调课与轮次的键必须与既有指纹/已发键**同源**，别另写一套。
- **学期归档 / 新学期**（2026-11-19）：
  - `SCHEDULE_ARCHIVE`，键 `schedule|archive|<最早term>|<最晚term>|<学期数>`——带范围是因为
    「删表后重新归档出不同范围」是新事实，同范围重复跑只刷新原消息；
  - `SCHEDULE_NEW_TERM`，键 `schedule|term|<term>`——一学期只留一条；
  - 两者 route 都是 `TIMETABLE_MANAGE`，打开课表管理页即由 `markRouteRead` 置已读。
- **宿舍报修办结**（§4.49）：`InboxKind.DORM_REPAIR`，key `repair|done|<formUserId>`，
  按**单条报修**去重；只有「上次同一条未结束 → 这次结束」才投递，首跑只建基线。
  完成时间超过 3 天的仍入箱（可回查）但不发通知；route = `DORM_REPAIR`，
  focusItemId = 记录 id。通知渠道 / id 见 `DormRepairReminder`。
- 保留策略：软删 30 天 / 已读 90 天 / 未删总量 200 条保最新，冷启动 purge 一次。
  `planPurge` 的总量上限**只数未删行**（与列表查询的 `deletedAt IS NULL` 同口径）——
  把软删行计入容量会误裁活消息（2026-10-06 单测抓过这个 bug）。
- 状态消解（余额回升 → 整条移除）只在「成功取到数据且不再偏低」的路径上调
  `clearState`；取数失败绝不误删（同「失败不落日期」纪律）。
- `ScoreSync` 的 changes **恒计算**（2026-10-06 与 `scoreAlertEnabled` 解耦，纯内存比对
  零成本）；通知层自己判开关（`ScoreAlertReminder.check` 里 `if (scoreOn)`），别把
  `alertOn` 判断加回 sync 里——那会连累收件箱丢出分事实。
- 范围边界：时刻型提醒（上课/作业/洗衣/免费时长）**不入箱**（过期即无用）；
  教务公告没有抓取链路，不收。接新来源时先回答「这条消息三个月后还有回查价值吗」。
- **账单类静默留痕**（2026-10-21；2026-10-22 扩展）：快趣骑行结算 / 胖乖开水 / 趣智用水 /
  U净 洗衣完成 / **一卡通充值到账（`YKT_RECHARGE`）/ 一卡通消费（`YKT_PAYMENT`）/
  电费充值扣款成功（`POWER_RECHARGE`）**七类
  `post(..., silent = true)`——插入即已读、静默重投（`refreshSilent`）保持已读，**不产生未读红点**；
  它们是可回查的流水，不是待办（红点只属于待办类）。**今日卡标题「今日 N 条」数今天全部消息**
  （2026-10-21 二次修正：只数待办类会出现「今日 1 条」却铺着 5 行的矛盾，数字必须和列表对得上）。
  **课表变动（`SCHEDULE_CHANGE`）自 2026-12-11 起也走静默**：差异已由检测链自动并进课表，
  它不再是「等你处理」的待办；消息保留、正文写已合并几处，只有冲突组才需要去处置页。
  **落点按事实走**（2026-12-30 用户报障）：自动合并成功（`ScheduleSync.check` 落了调课记录）
  → `route = AI_HISTORY` + `focusItemId = 记录 id`，点消息直达「调课记录」并自动展开那条的
  明细弹窗（`AiHistoryScreen(focusRecordId=)`，`SubpageActivity` 用 `toLongOrNull` 解析）；
  只剩冲突待确认（没落库记录、`recordId == null`）→ 仍落 `SCHEDULE_CHANGES` 处置页。
  别退回一律落处置页：自动合并后待处置缓存是空的，落过去只有空态，用户看不到改了什么。
  系统通知（`ScheduleAlertReminder`）同一口径，`focusItemId` 经免扰队列的
  `PendingLaunch.focusItemId` 原样重建，别漏。
  **旧消息（2026-12-30 前入箱、route 仍是处置页的）点开时现算**：`ui/inbox/InboxLanding.kt`
  的 `inboxLanding` 按去重键指纹（`schedule|<fingerprintOf(changes)>`）回查调课记录里
  `source = detect` 且 `changes` 指纹相同的记录，命中就直达 `AI_HISTORY` + 该记录 id；
  纯冲突轮 / 混合轮 / 记录已轮换掉都匹配不到，仍落处置页。收件箱页与今日页收件箱卡
  共用这一份，别各自写一套路由解析。指纹算法改了这条回查会静默失效（`InboxLandingTest` 钉住）。
  落点：快趣 → `KVCX`（本机骑行记录），胖乖 → `WATER`，趣智 → `QZXY`，
  U净 → `UJING_HISTORY`（历史账单），一卡通两笔与电费 → `CAMPUS_STATEMENT` / `POWER_BILL`。
  挂点：充值在 `CampusCardViewModel.markArrived`（三路到账判定收口，键 = `startedAt`）；
  **一卡通消费在 `YktTurnoverSyncer` 的新流水回调**（2026-10-23 收口，键 = 服务端订单号）——
  同步收尾把「库里此前有数据 & 本次新见到的支出」逐条回调 `postYktPaymentInbox`（唯一实现，
  `ui/campus/YktStatementInbox.kt`），三个调用方（流水页 / 付款码页 payWatch / 生活页到账核对）
  都已接上，**食堂 POS 直刷等非付款码消费随之覆盖**；守卫与过滤在
  `paymentInboxCandidates`（单测钉住：空库首同步不投——历史回灌不倾泻；只投支出——充值有
  `YKT_RECHARGE` 专门键，别重复入箱）。payWatch 命中处只发弹窗总线与振动，不再重复投递。
  **余额变化是第四个触发源**（2026-11-06，`YktBalanceChangeSync`）：任何一条成功取到
  正式卡余额的链路（`CampusCardViewModel.applySnapshot` / `PayCodeViewModel.loadBalanceSnapshot` /
  `BalanceAlertReminder.checkYkt` / `LifeWidgetSync.maybeFetchCampusBalance`）把余额交给它，
  与落盘的上次值（`ykt_last_balance_fen`）不同就补拉一页流水（`force = true`——余额变化
  本身就是「有新数据」的证据，不吃 10 分钟闸门），新支出随同一条回调入箱。首次观察只建
  基线不补拉；判定 `domain/YktBalanceChange`（单测钉住）。**别把这条判断塞进
  `YktRepository.cards`**：数据层取数不带副作用，挂点统一写在余额落点。
  电费在 `LifeViewModel` 查单 `status==1` 两处
  （`confirmPowerPaid` + `checkBankPaid`，都在 `isCurrentSession` 之前——弹层关了
  不吞「钱已扣」；键 = 平台订单号）。
- 今日页收件箱列表固定铺 **3 行**（`TODAY_PREVIEW_LIMIT`，2026-10-21 用户口径），
  **报修状态行占其中 1 行**（有报修时消息槽 = 2）；**超出部分不铺「还有 N 条」行**
  （2026-10-22 用户口径），看全量走标题行「查看更多」。
  选预览时**待办类优先占位**、账单补足（纯时间截断会让一串流水把带红点的消息挤出预览）。
- route 存 `SubpageScreen` 枚举名，页面按名安全解析、认不出就不跳；给消息带
  `focusItemId` 前先确认目标页真的消费它。

## 通知总开关只拦「发通知」，不拦核对与入箱（2026-10-06 修正）

- `ScoreAlertReminder.check` / `BalanceAlertReminder.check` 的入口**不许**用
  `areNotificationsEnabled()` 早退——那会把「通知全关」变成「连核对都不跑」，收件箱
  跟着失效，而这批用户恰恰最依赖收件箱。通知开关只拦 `post...` 那一个动作，
  `notificationsEnabled` 作为参数传进各 check 路径。
- 选课链的已发键在「通知真发出」**或**「通知被系统整体关闭」时都落：后者事实已进
  收件箱，重试没有意义；不落键则 `scheduleNext` 会把这个已过去的提醒点反复排成
  立即触发的闹钟，空转循环。只有「通知开着但发送异常」才留给下一轮（同作业提醒）。

## 时间分段

- 收件箱列表按「今天 / 昨天 / 本周 / 更早」分段（`InboxRules.timeGroupOf`，纯 JVM 可测，
  测试在 `InboxRulesTest`）。**判定只用本地时区日期**：本周 = 今天的 ISO 周一起算，
  昨天之前但不在本周的日期（如上周日）归「更早」——按「距今 N 天」分桶会让周日看
  「上周六（6 天前）」进本周，口径漂。页面层逐条与上一条比桶、换桶插头，不额外建
  数据结构；消息删除走整流刷新，分段头不需要位移动画。
- 今日页收件箱列表同用这只桶过滤「今天」：先转本地 `LocalDate` 再比，**不要**按
  「距今 24 小时」过滤——23:59 入箱的消息次日 0:01 看就不该再出现在今日卡上。
