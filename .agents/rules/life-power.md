# 充值弹层 · 校园卡 · 电费 · 胖乖生活

作用域：改充值弹层、一卡通付款码与流水、寝室电费读写与充值、余额提醒、胖乖生活（开水 / 余额 / 订单）时读。规格见 DESIGN §3.13 / §4.19 / §4.24。

## 胖乖（P4）开水

- 参考 `F:\light-life-v3.0`；Base `https://userapi.qiekj.com/`
- 做：登录、开水、余额、订单、充值深链、每日签到；签到只作用于当前登录账号，由用户手动触发或开启「打开软件自动签到」，不绕过广告、验证码、付费与风控
- 实现在 `data/qiekj/` + `ui/water/`；Token 走 EncryptedSharedPreferences，禁止进日志
- **页面骨架（2026-11-05 改版，用户要求统一组件）**：`PageScaffoldColumn("胖乖生活")` →
  身份卡（`AccountHeroCard`：Wallet01 / 手机号掩码 / 「已登录」/「Token 仅存本机 · 不进云备份」/
  眼睛 / 「充值到胖乖账户」）→ 账户资产三列（`MetricsRow` + `MetricCell`：小票 / 积分 /
  本月用水）→ 开水卡（设备行 → 状态区 → 48dp 全宽主按钮）→ 用水记录 → 签到与偏好 →
  页尾退出 → 免责。公共件在 `ui/common/AccountCards.kt`，与快趣账号页 / 趣智页 / U净共用；
  别再往页面里塞私有身份卡或自拼三列。
  原「开水卡设置 · 点击方式」**整节删除**（用户要求）：开水页主按钮固定**单击**，
  与今日页余额面板同口径；`WaterUnlockButton.requireDoubleClick` 默认 `false`，
  `DisplayPrefs.waterRequireDoubleClick` 只为老备份兼容保留、UI 不再读写。
  签到从整卡降为「签到与偏好」里的一行（状态 + `TextButton`），自动签到开关紧随其后。
- **饮水机只能「切换」，不能「添加/绑定」（2026-11-05 核实）**：用户问「能不能扫码换饮水机」，
  结论是**不能**，依据：① `QiekjApi` 16 个端点里没有任何 device / bind / scan / qrcode 语义；
  ② 设备唯一来源是 `goods/latestUsed`（`categoryCode=5` + token，纯读，即官方账号的历史设备）；
  ③ 整条开水链路不需要「先绑定」——`QiekjRepository` 直接取 `device.effectiveGoodsId` 就开阀；
  ④ 参考工程 `F:\light-life-v3.0`（第三方 Kotlin 客户端，**不是小程序解包**）同样只有
  `goods/latestUsed`，全仓无扫码/绑定实现。客户端扫码能力不是瓶颈（`EbikeScanActivity.MODE_RAW`
  已有），缺的是端点；机身码格式在两个工程里都没有样本，也不该猜。
  因此 UI 口径：设备行写「**切换 ›**」（不写「更换」，那暗示了不存在的能力），设备弹层顶部
  固定一句来源说明「列表来自官方胖乖生活的历史设备：需要先在官方 App / 小程序扫码用过这台
  饮水机，它才会出现在这里；本应用不支持添加或绑定新设备」，空态指引「先用官方胖乖生活扫码
  开一次水，再回本页下拉刷新」。**别加「＋添加设备」「扫码绑定」入口**——没有端点可调，
  加了就是死按钮；也**别把这条入口整个删掉**：多机切换是真功能（`selectedDevice` 决定开哪台）。
- **每日签到（2026-10-23 用户授权）**：入口在胖乖页「每日签到」卡，用户点「签到一次」才发请求；
  也可在卡内打开「打开软件自动签到」（**默认关**）。只做签到 + 余额，不碰任务/领奖；
  不循环、不批量、不做后台定时。`QiekjRepository`
  单独建 `pointsApi`：`Version=1.123.0` + 官方 `&` 拼接（`QiekjSign.sign(..., pathSeparator="&")`），
  开水链路仍是 1.60.3 / 无分隔。调用顺序：`signin/todaySignIn` → 未签才 `signin/signInAcList`
  → `signin/doUserSignIn`；`doUserSignIn` 的 `code=33001` 是今天已签。自动签到每天首次
  回到前台触发一次，成功才写日期，失败下次打开还能重试（`QiekjAutoSignInRunner` /
  `QiekjAutoSignInRules`）。验证码、风控、付费都不绕过。
- **签到行的「已签到」来自服务端，不是本地状态（2026-11-07 修）**：进页 / 登录 / 下拉刷新
  各问一次 `signin/todaySignIn`（`QiekjRepository.isSignedInToday` → `WaterUiState.signInTodaySigned`），
  已签则副行「今天已签到」、按钮置灰「已签到」。**别退回只看 `signInResult`**：自动签到在主
  窗口 `onResume` 就跑完（`QiekjAutoSignInRunner`），签到页的 `runDailySignIn` 从没被点过，
  那个字段永远空——用户报的「开自动签到、签成功了，进账户页还显示『签到』」就是这么来的。
  判定失败保持 null（未知），按钮照常可点：真签过服务端回 33001，由签到动作自己报，别猜。
  手动签完一并置 `signInTodaySigned = true`（幂等已签也算签过）。
- **「账户资产」积分列显示折算金额（2026-11-07 用户要求）**：说明行写「约可抵扣 ¥Y」，取
  `BalanceData.pointsDeductText`（服务端 `integralAmount` 直给，别算比例，见「积分折算」条）；
  取不到 / 折算为 0 退回「可抵水费」，不显示「¥0.00」。三列窄，`MetricCell` 说明行是
  `maxLines=1` + 省略号，再加字先量宽度。
- **自动签到成功提示（2026-10-24）**：自动签到静默完成，用户感知不到——本次真签到成功
  （非「今天已签」幂等）在主窗口发一条**底部提示卡**（App 统一 Snackbar 通道，非系统通知
  ——用户当即改的口径），正文自带前缀：「胖乖签到成功：今日 +X 积分，当前 Y 积分」。
  「今天已签」与失败都不发（失败还会重试，不制造噪音）。文案唯一口径
  `domain/QiekjSignInNotice.text`（积分缺位降级，不猜数）。桥接：`onResume` 协程经
  `QiekjSignInNoticeBus`（进程内单例流，同 `PayCodeResultBus` 口径）→ 壳层
  `QiekjSignInNoticeHost` 取值即消费再 `postNotice` 到 `shellSnackbar`——组合内才有
  `shellSnackbar`，发布方只管发；触发时应用必在前台，免扰闸不适用。
  **+X 来自 `signin/todaySignIntegral`**：官方注解是 GET，但 2026-10-11 只读探针实测
  POST + 表单 token（1.60.3 / 无分隔）同样通过——挂 `api` 客户端（与 `user/balance` 同款），
  **不挂 pointsApi**；它是签到前问「可得多少」，只在未签时 best-effort 调一次，失败不挡签到。
  **Y 来自 `doUserSignIn` 的 `totalIntegral`**（官方 d8 dump 里无人读这个字段，字段名出处是
  探针脚本读原始 JSON，别拿官方 dump 当反证）。手动「签到一次」不发提示（结果就在卡里）。
- **「出水中」跨窗口口径**（2026-10-21；展示层 2026-11-06 修）：`Graph.qiekjWatering`（`QiekjWateringStore`，落盘
  SharedPreferences + StateFlow）。`WaterViewModel.unlock()` 流程首次进入 `Working` 时 `begin`
  （设备名 / 起水时刻），结算 `Success`、流程失败、165 秒超时收尾时 `clear`；5 分钟未清视为
  过期（进程死在流程中），store 读取时静默清除。**展示层另有一条更早的闸**：`isPastAutoClose`
  （= `AUTO_CLOSE_SECONDS` 165 秒，服务端自动关阀时刻）之后今日页服务卡与侧栏高亮都不再算
  「出水中」——流程不在本窗口时（页面被关 / 协程被取消 / VM 重建）没人清 store，只靠 5 分钟
  过期会让水停了卡片还挂着（2026-11-06 用户报障）。改展示判据时 `ActiveServiceCard` 与
  `MainActivity` 的 `ServiceActiveFlags` 一起改，别只动一处。今日页服务卡、侧栏高亮都订阅它——
  开水页与今日页各持一份 ViewModel，`UnlockFlowState.Working` 只在各自 VM 内，靠它同步。
- **登录态只有一份**（2026-09-27）：`QiekjRepository.loggedIn`（StateFlow，`saveToken` /
  `logout` 就地翻转）。今日页开水卡与开水页各持一份 `WaterViewModel`，**别在 VM 里另存布尔**：
  init 读它、`syncLoginState` 跟着它翻转（相等即跳过，否则本地登录路径会把余额/设备各刷两轮）。
  `saveToken` 只在**校验通过后**调：Token 登录先 `validateToken(token)` 再落盘，顺序倒了
  今日页卡片会先切已登录再跳回来。账户卡那格与「扩展服务」副标题订阅同一条流，别再改回
  组合期读一次 / ON_RESUME 重读 token。
  会话失效（401/403 /「请先登录」）走 `markExpired()` 而不是 `logout()`：前者留一条
  「已过期」标记，进开水页时由 `SessionExpiredNotice` 提示一次（口径见 `login-session.md`）。
- **退出要二次确认**（2026-09-27；2026-11-05 起入口在页尾）：胖乖生活页页尾的「退出登录」
  （error 色 TextButton）先弹 `AlertDialog`。确认后 token 与开水订单快照一起清，重新登录
  要再收一次短信——代价不对等，别改回一点就走。
- **充值是深链不是 REST**（2026-09-28）：QiekjApi 没有充值端点，余额行的「充值」走
  `ui/water/QiekjRecharge` 深链拉支付宝的胖乖生活小程序充值页（口径与实现细节同
  DESIGN §6「2026-09-28 胖乖生活充值入口与页内打磨」：分享短链剥埋点、page 值整体
  编码、`alipays` scheme queries 声明与趣智共用）。深链整串被 `QiekjRechargeTest`
  钉死，别改字符串；返回本页的 ON_RESUME 余额重拉挂在 `WaterScreen` 的
  `awaitingRecharge` 上，别挪进 VM。「核对小程序账号与本 App 登录手机号一致」是防充错账户
  的用户要求（2026-09-28）；2026-11-05 起这句不再挂在余额卡底部的小字里，改成点「充值」
  先弹 `AlertDialog`（去向 / 核对手机号 / 责任划分三句），点「去充值」才离开应用——别删。
  Token 登录**拿不到**手机号：已知接口面
  （QiekjApi 与参考工程逐端点对过）没有任何按 token 查用户的端点，响应里也无手机号
  字段，只能沿用短信登录记住的号码——别为它硬猜第三方接口。
- **刷新是整页下拉，不是按钮**（2026-09-28）：余额行的刷新图标已删，下拉刷新走
  `PullToRefreshBox` + `WaterViewModel.refresh()`（余额、设备两轮 join 完才收指示器；
  进页首载与各登录路径仍直调 refreshBalance / refreshDevices）。
  `WaterUiState.refreshing` 只归下拉刷新，别拿来当一般 loading 用。
- **登录手机号默认遮蔽**（2026-09-28）：余额行下显示 `accountPhone` = 仓库记住的
  登录手机号（短信登录落盘、Token 登录沿用旧值、没有就不显示），遮蔽复用 domain 的
  `QzxyPhoneMask`（名字带 Qzxy 但是通用工具），点眼睛才展开。它与登录输入框的
  `phone` 字段是两回事——那个值用户随时在改，别把两处合并。
- **复制 Token 的出口在顶栏**（2026-09-28）：已登录时顶栏 `Copy01` 图标 →
  `WaterViewModel.exportToken()`（= `QiekjRepository.readToken()`，只读、不走网络）
  进剪贴板，snackbar 按「账号通行证，只粘到本应用的『Token 登录』」口径提示
  （对齐趣智「复制会话串」）。这是 token 唯一的主动出 App 通道，别再加别的口。
- **设备状态样本靠 debug 落盘**（2026-10-05）：`goods/latestUsed`、`goods/normal/details`、
  `goods/normal/skus`、`goods/water/sync`、`goods/water/unlock`、`order/afterPay/creating`、
  `order/sync`、`order/detail`、`goods/endWater`、`order/list` 十个端点的
  **响应体原文**（`order/sync` 2026-12-16 补；`goods/endWater` 与 `order/list` 2026-10-14 补，为确认远程关阀与服务端账单字段的返回形态；
  `trade/check_device_status` 2026-10-16 已随「在线显示」整块删除、不再采样）
  在 debug 包落 `filesDir/qiekj_debug/`（`data/qiekj/QiekjDebugDumpInterceptor.kt`；
  每个端点只留最新 40 份，落盘前把 `token` / `phone` 字段替换成 `<redacted>`；
  `Graph.qiekj` 按 `BuildConfig.DEBUG` 传目录，release 一个字节都不写）。
  为什么不在仓库层落盘：`SyncData` / `DeviceItem` / `GoodsDetailsData` 只声明了少数字段，
  `QiekjJson` 又开了 `ignoreUnknownKeys`，服务端多给的字段在解码那步就没了，
  要确认响应里还有什么只能拿原文。（`SyncData.status` / `amount` 是解出来在用的字段，见下条。）
  取样本：`adb exec-out run-as edu.jxslu.schedule.debug sh -c 'cd files/qiekj_debug && tar -cf - .' > qiekj_dump.tar`。
  这三条纯逻辑（白名单 / 脱敏 / 裁剪）由 `QiekjDebugDumpTest` 钉住。
- **设备在线检测：整块删除**（2026-10-16 用户拍板）：`trade/check_device_status` 的 `health`
  实测**恒为 true**（2026-10-15 至 10-16 共 11 份真机样本，含用户不在寝室时段），官方 App
  也只拿它当**故障闸**（`health=false` 弹 `faultDesc`、`msgId` 非空才多一步 `deviceSync`，
  反编译出处见 `.re-tmp/` 的 d8 dump）——它判不了「通没通电、在不在线」。所以 App 侧
  **不再向用户展示任何在线/故障状态**（开水页设备行副行与今日页面板底部那行均已删），
  端点调用、`QiekjDeviceHealth`、`DeviceHealthData`、`QiekjApi.checkDeviceStatus` 与 debug
  落盘白名单里的它一并删除。**别再把它当在线判据加回来**；将来若要做故障提示，
  `faultDesc` 的官方用法（弹窗文案）在 d8 dump 里有据可查。
  - **旧三组实验的结论仍成立，别再照那三条路走**：
    ① `sync` 的 `status` / `workStatus` 是**服务端会话状态**，设备拔电后照样回
    `status=1 / workStatus=2`，而且会**黏住**（断电那笔会话 15 分钟后仍回 1/2，服务端不关它）
    ——下次开水若提示设备忙或失败，先怀疑这笔挂单；
    ② `latestUsed` 回的 `workStatus` 平时恒为 10（见过一次结束后回 20 的样本，语义未定，
    别拿它判状态）；`details` 的 `deviceErrorCode` / `deviceErrorMsg` 恒为 null，与设备死活无关；
    ③ 门店设备清单 `appointNew/near/newMachines` 在旧协议下回 `{"code":-1,"msg":null,"data":null}`
    （HTTP 200、业务码 -1），社区文档记新版 1.139.0 要求 `deviceId` 头与双签，这套 1.60.3 凑不齐。
  - 能判的**结束态**不变：`status==5` 且 `amount>0` 才算真的出过水。为实验加过的只读探测
    （`QiekjProbe` / `probeDeviceState`）已随收尾删除，别再照那个思路加回来。
- **sync 的 `data:null` 不是错误，也不是结算信号**（2026-10-09 首修；2026-12-16 真机修正）：
  `{"code":0,"msg":"成功","data":null}` 只是这一拍没有会话快照；2026-12-16 真机在饮水机
  **暂停**时连续两拍收到空 data，旧逻辑「见过出水后连续两次空数据即收尾」于是提前调用
  `afterPay/creating`，此时平台尚未结算，只返回四个字段全 null 的 AfterPay 壳，随后真正结算的
  账单反而丢掉，界面报「订单信息暂未返回 / 正在创建后付订单 / 未获取到 orderId」。
  现行 `noDataPollAction`（`data/qiekj/QiekjModels.kt`）：见过出水后空 data 再多也继续等，
  会话结束**只认显式 `status==5`**（`isSessionFinished`）；从未见到会话才在连续约 20 秒空数据后
  报「设备未启动或未响应」。轮询也不能用 `workStatus != 2` 提前跳出（设备断电时它黏在 2，
  离开 2 同样不等于结算）。真机修正后：暂停期间多次空 data 与 `status=1/workStatus=2` 交替，
  最终 `status=5 / workStatus=1 / amount=353` 才进入结算，`creating` 返回正式 `orderId/orderNo`
  且 `orderStatus=2`，`order/detail` 成功落本地快照。**别再退回 `requireData` 把空 data 当
  致命错误**（那是「未知错误 code -1」的来源），也别拿空 data 连击当会话结束。
  - **`sync` 不能当暂停信号（2026-12-30 真机复采）**：同机型再测一次「中途暂停 + 结算」，
    整段 27 拍 `sync` 全部落盘：预检 `status=6/workStatus=1`，出水 25 拍连续
    `status=1/workStatus=2/amount=null`，结束拍 `status=5/workStatus=1/amount=815`。
    暂停没产生 `data:null`，`status`/`workStatus` 也没变，响应体只有这四个字段。
    12-16 的空 data 属偶发、复现不出来。**别用 `sync` 推断暂停**：界面要做暂停态只能靠本地
    状态或设备侧信息；倒计时冻结/续走是纯展示改动，与结算判定无关。
- **设备状态显示已删**（2026-10-16 用户拍板，取代 2026-10-08「常驻说明」与 2026-10-14
  「状态感知一行」）：今日页开水面板（`ui/water/WaterEntrySheet.kt`）底部只在**未选设备**时
  报「未选择设备：请先到开水页选择饮水机」；开水页设备行的副行恢复「已选中 · 点右侧可换」
  （`WaterScreen.kt` 的 `DeviceRow`）。**别再给设备加「在线 / 离线 / 未报故障」这类文案**
  ——平台没有可用判据（见上条），写了就是过度承诺；失败引导由开水失败的诊断建议承担。
- **积分折算用服务端 `integralAmount`，别算比例**（2026-10-08 接入）：`user/balance` 回的
  `integralAmount`（元）就是「积分可抵的价格」（语义由社区饮水脚本 3ryng1um/qiekj 注释
  交叉确认；我们自己的 debug 落盘不含余额端点，没有样本），面板积分行显示
  「· 约可抵扣 ¥X」直接读 `BalanceData.pointsDeductText`（为 0 / 解析失败回 null，
  后缀隐藏）。**不要**写死 400:1 之类的兑换比例——官方可调且可能按场景不同。
  同轮「使用积分抵扣」副行加了用户要求的「确保积分充足」，别删。
  **口径（2026-10-08 用户订正）**：积分不足**不会拒绝开水**（照常可用、只是不抵扣
  积分）；`QiekjErrorDiagnosis` 里那条「积分余额不足」是从参考工程搬来的关键词分类，
  别拿它当「积分不足会失败」的依据。
- **「结束用水」按机型能力分流**（2026-10-05 起；2026-10-16 按真机样本重定）：出水满
  `WaterViewModel.END_SESSION_MIN_SECONDS`（5 秒）在开水页与今日页开水面板同时给出
  「结束用水」（共用 `ui/water/WaterFlowControls.kt`）。点下后 `endSession()` 置
  `Working.stopping`（按钮转「正在结束用水…」）→ `UnlockStopSignal` 置位 → 仓库下一轮按
  `goods/normal/details` 的 **`supportAppUserFinish`** 分流（`shouldRequestRemoteEnd`）：
  - **支持**（官方 App 只对这种机型显示「结束使用」按钮）：best-effort 调
    `goods/endWater { goodsId }`（`QiekjApi.endWater`，2026-10-14 反编译补出）。被拒不再
    抛错，退回设备端提示继续轮询；受理后等 `REMOTE_END_WAIT_MS`（20 秒）回报结束（`status==5`
    + `identify` 非空，`shouldSettleOnManualStop`），等不到才抛 `UnlockStoppedException`
    （「已请求结束用水，设备未回报结束，账单以平台为准」）。
  - **不支持**（`supportAppUserFinish=false`，本校部分直饮水机即此档）：**不发**
    `goods/endWater`——平台必回 `4072「结束失败，请在设备端操作结束」`（2026-10-16 18:20
    真机样本）。仓库改提示「该机型不支持 App 结束：请在设备上点击『结束』，等待设备回报」，
    并**继续轮询**等设备回报结束，照常建单读账单。
  - 两条路的收尾判定同一条：`shouldSettleOnManualStop`（`status==5` + `identify` 非空）
    照常建单读账单。
  - **旧 bug 别再犯**（2026-10-16 修）：被拒 / 不支持时曾经立即抛错收尾（「平台未受理，
    本次未确认用水」）——用户随后在机器上结束的账单 App 就不再读，等于丢单（丢的这笔可在
    「服务端账单」里找回）。现在只有「平台已受理但 20 秒没回报」一条路抛错走
    `finishWithoutSettlement`。
  - 文案（2026-10-16 用户订正）：设备侧结束是**点击**机器「结束」键（官方反编译文案是
    「长按『结束』结束使用设备」，不适用本机，用户实测点击即可）。副行「未停止时，请在
    设备上点击『结束』」/「等待结束回报；未停止时请在设备上点击『结束』」；不支持机型的工作
    状态副行常驻「设备工作中；如需结束，请在设备上点击『结束』」。
  - **面板层在软件里直接结束**（2026-11-06 用户口径）：今日页开水面板与侧栏「胖乖生活」弹窗
    （同一个 `WaterEntrySheet`）里的「结束用水」不再等设备回报——`WaterViewModel.endSessionLocally()`
    置 `UnlockStopSignal`（仓库仍 best-effort 远程关阀、继续轮询）、停计时与 165s 兜底、清
    `QiekjWateringStore`（今日页服务卡与侧栏高亮立刻撤）、flow 归 Idle，面板按
    `rememberSheetDismisser` 播完退场再收（`dismiss { onEndSession() }`）。理由：平台没有可靠的
    在线判据，误触开水时设备可能根本没出水，不能把用户扣在「正在结束用水…」上。**后台协程不
    取消**：设备真出水时迟到的结算照常建单落卡（账单照样显示），迟到的失败 / 未确认由
    `shouldReportFlowFailure` 静默（只刷余额）。下一次 `unlock()` 先 `cancelAndJoin` 上一轮观察
    ——别删，否则 Mutex 被占着会让弹层里的「开水」点了没反应。**开水页**与**今日页服务卡的
    「结束开水」仍是 `endSession()` 老口径**（置 stopping、等设备回报），两套别混用。
  165s 兜底话术不变（「设备未回报结束，实际用量以平台账单为准」——设备断电时 `workStatus`
  一直回 2，仓库走不到建单那步，说结算是假话）。
  `QiekjModelsTest` 的「会话结束判定只认 status5」「手动结束_read到账单才结算」「远程结束_
  不支持机型不发注定被拒的请求」钉住口径。
- **别在会话未结束时调 `afterPay/creating`，也别按候选单号翻 `order/list` 找回**（2026-12-16 真机）：
  提前调用时实测响应为
  `{"orderId":null,"orderNo":null,"orderStatus":null,"payType":null}`；平台随后真正结算生成的
  22 位正式单号与 `unlock.orderNo` / `sync.identify` 不同，`order/list` 按候选单号永远匹配不到。
  上一版据此加的「3 轮 × 3 页 order/list + 隔 1 秒重试 creating」兜底已整块删除，别再恢复；
  正确修法是上面的轮询门控。正常 `status==5` 后 `creating` 用 `sync.identify`（缺省
  `unlock.orderNo`）即返回正式 `orderId/orderNo/orderStatus/payType`（真机样本 `orderStatus=2`、
  `payType=null`，单号与 `identify` 相同）。**`order/sync` 不能漏**：`creating.orderStatus`
  不是 2/3 时用正式 `orderNo` + `payType`（缺省 15）调 `order/sync`，最多 4 次、
  `data.code=="0"` 算确认；漏调订单会一直挂「待支付」并挡住下一次开水。建单与读明细都包
  `diagnosed`，失败不再落到「失败步骤：未知」。纯逻辑由 `QiekjModelsTest` 的
  「orderSync_code字符串0与裸数字0都算成功」「订单已支付判据_只认2和3」
  「未获取到orderId_诊断给出订单信息暂未返回」「轮询无数据_见过出水后空数据再多也不提前结算」钉住。
- **服务端账单历史**（2026-10-14 接入；2026-12-16 真机验证）：开水页「历史订单」弹层分两段
  （沿用消费流水页的两段约定）——**本地快照**（最多 20 笔、含支付构成）+ **服务端账单**
  （`QiekjRepository.serverOrders()`，账号全部订单，进弹层按需拉一次；点单笔走
  `serverOrderDetail()` = `order/detail { orderId = ServerOrderItem.id }`）。列表行展示
  `createTime / machineName(shopName) / markPrice`（`markPrice` 是标价，不是「本次花费」；真实构成
  要点开看）。实测 `data = {total, items}`，`items` 每页 20 条按时间倒序；`id` 与 `orderNo` 都是
  22 位正式单号且相等，`orderStatus=2` 为已完成；`total` 实测回 1 而 `items` 有 20 条，**不能拿它
  当总数/页数**，翻页只按 `items.size == pageSize` 判断。
- 一卡通付款码（DESIGN §3.10/§4.19）：密码字段 = 安全键盘密文（字形 MD5 表一次替换）+ `$1$` + uuid；
  **未知字形/非双射/样板自检不过 = 立即报错不猜**；登录密码仅数字（键盘只映射 0-9）；
  token 只存内存不落盘；付款码不进日志/剪贴板/相册；凭证交互照 `TweakDetectScreen`（开启先真实验证、关闭即清除）
  调用链（11 步顺序不可乱）见 DESIGN §4.10

## 充值（一卡通 · 寝室电费）

> **2026-10-22：旧「生活」页与 `Routes.LIFE` 已删除。** 侧栏钱包「充值」→ 选择弹层
> （一卡通 / 电费）→ 壳层 `RechargeHost`（`ui/life/RechargeHost.kt`）直接弹对应充值弹层，
> 没有充值页面。下面关于钱包 hero 卡 / 校园服务 / 最近流水的段落是**历史规格**，只用于
> 回查，不要据此恢复页面；一卡通付款码 / 余额 / 充值弹层本身的口径仍然有效。

- **入口与宿主**：`SideDrawer` 的充值选择弹层选完 → `pendingRecharge` → `RechargeHost`
  弹 `RechargeSheet`（一卡通）或 `PowerRechargeSheet`（电费）；关掉弹层回当前 Tab。
  没有 `lifeTabEnabled` 开关，也没有底栏「生活」项。
- **样式（历史，2026-10-13 / 2026-10-19）**：钱包 hero 卡 → 校园服务四格 → 问渠整行卡 →
  最近流水。相关组件 `WalletHeroCard` / `CampusServicesCard` / `FeedSectionsCard` 已随
  页面删除；这些入口现在分别在侧栏、教务 Tab、流水二级页。
- **免责声明**：每个充值入口（侧栏选择后的两个弹层、我的 → 校园卡页「充值」）打开前
  都过 `RechargeDisclaimerDialog`；静默窗口在 DataStore
  首帧到达后才判（2026-10-22 修，此前初值 0 每次都弹）。
- **码不预取，且只有一处出码**：付款码页 `PayCodeScreen` 是唯一码位；扣款结果经
  `PayCodeResultBus` 交 `CampusPayResultDialogHost`（MainActivity 根层 + 校园卡设置页）。
- **付款成功后余额自动刷新**：宿主收到消费时 `CampusBalanceSync.refreshAfterPayment`
  进程级单次强拉；各页 `CampusCardViewModel` 订阅 `revision` 用 `force = false` 重建。
- **余额变化 → 补拉流水 → 收件箱跟上（2026-11-06）**：任何一条拿到正式卡余额的链路
  （`CampusCardViewModel.applySnapshot` / `PayCodeViewModel.loadBalanceSnapshot` /
  `BalanceAlertReminder.checkYkt` / `LifeWidgetSync.maybeFetchCampusBalance`）都调
  `YktBalanceChangeSync.onBalanceObserved`：与落盘的上次值（`ykt_last_balance_fen`）不同
  就补拉一页流水（`force = true`），新支出随同步回调入收件箱——食堂 POS 直刷之后不会再
  出现「必须先打开账单页，收件箱那条才出来」。首次观察只建基线；判定在
  `domain/YktBalanceChange`（单测钉住）。**别把这层判断塞进 `YktRepository.cards`**：
  数据层取数不带副作用，挂点统一写在展示链路的余额落点。
- **余额快照统一出口、连点去重与失败态**（2026-10-09）：`CampusCardViewModel` 的四类快照写入（进页与手动刷新 / 开启验证 / 到账判定 / 电子账户到账补刷）统一走 `applySnapshot()`——写 `_balance` 的同时顺手推桌面小组件（零额外请求；此前只有付款码页在推，充值到账 / 手动刷新要等 2 小时闸门才上小组件）。`CampusCardViewModel.refreshBalance` 与 `PayCodeViewModel.loadBalance` 有「取数中忽略重复触发」闸，连点不叠请求别删；付款码页余额行的「获取中 / 暂不可用」两态由 `PayCodeViewModel.balanceLoaded` 区分（失败转「余额暂不可用（点击重试）」，与设置页 2026-10-07 的口径对齐）。
- **进页取数三路并发、登录只登一次（2026-09-30）**：充值前要等两条链（电费读数：登录→
  详情→读表；一卡通余额：键盘→OAuth→queryCard→scene=recharge）。收口三处：`refreshPower` 里电费流水与读数
  **并行**；`fetchBalance` 里正式卡与电子账户两问**并行**；`YktRepository` / `PowerRepository`
  的登录互斥锁内**复用**等锁期间别路登好的 token（并发冷启动两平台各只真登一次；401 重登
  传 `staleToken` 只挡刚试废的那个）。**公开的 `login` / `loginForToken` 仍是强制真登录**：
  设置页「保存并开启」要验用户现输的密码，别给它加复用。改这三处前先读 DESIGN §3.13
  「三路并发、登录只登一次」。
- **取数失败的提示走 `NetworkHint`（2026-09-27）**：电费充值读表失败时，网络类异常
  （`PowerException.Network`）改说下一步做什么——开着 VPN/代理就关掉它，没开就换一条
  网络（关掉校园网 Wi-Fi 用手机流量）。弹层里空间窄用 `NetworkHint.briefOf`；
  账单页的提示块整行会折行，用 `of`（带原因）。
  凭证错、平台结构变化照旧报原文，别拿网络建议把真原因盖掉。
- **等数据的地方不许先渲染空态文案再跳**：骨架高度要跟成品一致，文字行高一律走
  `ui/common/TextMetrics.kt` 的 `lineHeightDp`（从样式换算，跟随系统字体缩放），
  不写死 dp。排队等数据的场景一律照这条来。
- **一处凭证**：电费登录 = 一卡通的学号 + 查询密码（`YktCredentialStore`，2026-09-23 实测
  两个平台同一密码）。一关了之：凭证清掉时电费卡同样显示「未开启凭证」。
- **读表参数缺一不可**：`feeitemid=181` / `type=IEC` / `level=3` / campus+building+room；
  少一个平台只回 `code=500「未知异常」`（HTTP 200），**业务码 401 也藏在 HTTP 200 里**，
  必须读 body 的 `code` 才能触发重登。
- **未设置寝室不是错误，是「待用户设置」的状态**（2026-10-08，DESIGN §4.24）：
  `singleFeeitem.sceneinfo` 为空 = 未确认寝室——**这是官方 H5 自己的判据**（`if (t.sceneinfo)`），
  仓库抛 `PowerException.RoomNotBound`；充值弹层 / 房间选择器转「未设置寝室，点此设置」
  （值「—」、旧读数房号 / 时刻一并隐藏、充值闸门改道选择器），出口直通选择器弹层。
  **别把它并进普通错误文案**；也别拿 `view:"choose"` 当判据（已绑定账号同样是 choose，
  它是页面模板类型），`bindStatus` 只作旁证。
- **寝室选择 / 绑定链路**（弹层宿主：侧栏充值 / 充值页的电费入口、「我的 → 校园卡」的「寝室电费房间」行，
  也是改绑入口）：`getThirdData type=select&level=N` 逐级取 校区/楼栋/房间（候选 >12 带本地
  搜索过滤、单选项自动推进）→ 房间选定后 `type=IEC` **读表预览**（**不落库**——预览的可能
  不是本人房间，`power_readings` 落库仍只有 `snapshot()` 一处）→ 二次确认弹窗 → 写一次。
  **写接口纪律（红线）**：`POST /charge/sceneBind/add`（**JSON body**：`feeitemid` + `sceneinfo`，
  拼串唯一口径 `PowerModels.sceneinfoOf`）只在用户点「确认绑定」后发一次、失败不重试
  （错误留在弹层，手动「重试 / 重新绑定」）；不进任何订单 / 支付链路；确认文案必须写清
  「会同步到缴费平台的『我的房间』」（upsert 语义，官方允许改绑——2026-10-08 同房间重绑
  实测 HTTP 200 / `code=200`）。判据还没有真实未绑定账号的样本：debug 包落盘
  `filesDir/power_debug/`（两套备份排除已含 `power_debug/`），首个真实案例到位时核对。
- **级联选择的深层残留是坑**（2026-10-08 复查轮修）：改选上游层级后更深层的旧选择必须清掉
  （`applySceneChoice`，`PowerSceneSelectionTest` 钉住）——残留会让「房间」层直接显示旧预览
  而不是候选列表。
- **电费充值已 App 内完成**（2026-09-24 实测收口；**2026-09-29 下单表单 8 字段**）：
  下单 = `POST /blade-pay/pay` `paystep=0`（`feeitemid=181 + tranamt + flag=choose +
  synAccessSource=h5 + abstracts + third_party`，签名 `PowerPaySign`，表单唯一口径
  `PowerOrderForm.of`）。**`third_party` 是命根子**（2026-09-29 事故）：= 读表响应
  `map.data` 原文 JSON（`PowerMeter.dataJson`），平台入账任务只认它找电表——缺了订单照样
  建、钱照样收、支付照样「成功」（`status=1`），但**永远不入账**（`order.flag` 第 2 位停在
  0；`1`=入账成功/`2`=失败，`PowerEntryState`），不报错不退钱，只能人工找管理员。三笔
  26 元就是这么卡死的。红线：下单前**强制新鲜读表**（缓存/种子快照没有 dataJson，
  `PowerReadingSource.RECHARGE`），读不到 dataJson 或房号**直接拒单**，绝不发缺字段表单。
  扣款与入账分开报告：`orderState`/`PowerOrderState`（status + entry 两字段），Accepted
  步区分「平台已记账 / 入账处理中 / 入账失败」，别再拿 `status=1` 当「到账」说满话；
  **平台记账 ≠ 电表读数已更新**（2026-11-06 用户订正：充值到账常见 1–3 小时延迟）——
  结果步一律不写「电量已入账 / 电费已到账」，只写「支付成功，已确认扣款」+ 到账要等
  1–3 小时、以剩余电量为准；
  **结果步要带金额**（2026-10-07）：`AcceptedStep` 顶部是 `AmountHeroText` 金额大字——
  「金额只在这之前那几步有、出结果的一步反而没有」是旧口径，别改回去；
  协议级验证脚本 `_archive/_probe_power_order_fix.py`（下单→验落库→删单）可随时重跑；
  **支付一律在平台聚合收银台网页里完成**（2026-11-06 用户拍板改版）：下单成功 →
  `paystep=2 + paytype=NEWPAYMENTPLATFORM` 取收银台链接 → 内嵌页打开 → 用户在页面里
  自己选支付方式（农行缴电费专用 / 校园卡 / 电子帐户）并付款。App **不再选渠道、不再
  收任何支付密码**（原 `PowerPayChallenge` / `PowerPayResult` / `payConfirm` / 6 位密码键盘
  整块删除）；弹层 `Step` 只剩 `Amount / BankPay / Accepted`。
  测试单用完就 `deleteOrder`（JSON body），别留未支付单——堆积会让新下单 500。
  **列未支付单的参数名是 `status`，不是 `paystatus`**（2026-12-14 实测订正，官方 H5
  `getOrderList` 同款）：`paystatus=0` 平台不认、回全量订单（同账号 612 笔 / 2.53 MB /
  3.4 秒），`status=0` 只回待支付（4.4 KB / 1.8 秒）。这条请求在「打开充值弹层」的清理与
  「重新打开支付页」的存在性判断两处都跑，下单前还要 join 清理那一路——发错键就是白等
  几秒外加白下几 MB，别照抄 `paystatus`。
  服务时间闸门等业务拒绝原样透传，不降级跳网页；深链 `#/pays?id=181`
  保留作兜底，无效路由会被前端打回首页，新增深链前先实测。
  一改就坏的钉子：**订单号只能用下单响应里那一个**（`paystep=2` 的 `orderid` 恒为 null，
  别拿 `passwordMap` 的键——那是 uuid，发出去服务端回「订单不存在，请重新预定」）。
- **支付入口只有一条：平台聚合收银台**（2026-11-06 拍板；此前的「电子账户 App 内 6 位密码」
  与「金额步两枚渠道 FilterChip」整块删除，`selectPowerChannel` / `PasswordStep` 已不存在）。
  `paytype=NEWPAYMENTPLATFORM` / `paytypeid=4` = **App 内嵌收银台页**
  （`PowerBankPayActivity` + `PowerBankPayScreen`）：付款只在对方页面里完成，本 App 不读、
  不存、不落盘；页面里能切 农行缴电费专用 / 校园卡 / 电子帐户 三种，**渠道归平台管**。
  **收银台形状变过两次，认不出就报「平台可能已改版」**：
  - **2026-09-28 ~ 2026-11-05**：农行手机版收银台（`mobile.abchina.com/mpaynew/mpay/index`，
    手机号 → 短信验证码 → 支付密码）。那一版平台按请求 UA 分三支——只有微信 UA 给手机版，
    桌面 UA 给 PC 版（手机上被裁、还要装安全控件），手机浏览器 UA 直接回空的 `code=6230`
    （`msg` 却写「处理成功」）——所以那一跳固定发 `PowerClient.MOBILE_CASHIER_UA`；
    手机版链接也不能自己拼（拿网页版那条的 TOKEN 去拼回 `90015 无可用的支付方式`）。
  - **2026-11-06 起**：平台把农行这条换成**学校自己的聚合收银台**
    `https://yktpay.juwp.edu.cn/cashier/cashier`（页面 `<title>` 是「聚合支付」），
    `data` 里只剩 `paymentcashierStr` / `qrFormUrl`，表单是 **GET + 三个 hidden input**
    （`redirectUrl` / `ticket` / `embed`）。**只取 `<form action>` 会丢会话、页面打不开**
    ——真实地址 = action + `?` + 这些字段（值按表单口径编码）；`bankCashierUrlFrom` 现在
    老形状（无字段，直接 GET action）与新形状都解析。当天实测三个 UA 返回同一份响应，
    UA 分支作废（`MOBILE_CASHIER_UA` 保留，别把它当解析依据）。
  三条不许动：
  ① **链接白名单是硬闸**（`PowerPayModels.bankCashierUrlFrom`）：只认 https +
  `*.abchina.com` / `*.juwp.edu.cn`——那段 HTML 由第三方平台转发，不许把任意 URL 交给内嵌页。
  平台再换域时先改这里，并保留「认不出 → null → 报平台已改版」的测试；
  ② **内嵌页只当容器**：不注入脚本、不读输入，只有加载/缩放/重试/外链转发（掌银、
  `intent://`）；别在这条链路上加任何输入框——想「把手机号/验证码/密码画成本 App 的表单」
  就是复刻支付接口、让凭证经手本 App，不做（2026-09-28 用户问过，口径在 DESIGN §4.24）；
  ③ **链接现取现用**：一次性会话（老形状的 TOKEN、新形状的 ticket），「重新打开」是重新
  `paystep=2` 取新的，别缓存复用。
  **付完款的结果由 App 自己画，别去加载商户那个「支付结果」页**（2026-12-14 用户要求
  「看完结果再退出」，同日实测三轮证伪）：
  - 落点**不稳定**：一次是 `http://charge.juwp.edu.cn/#/payResult`（**明文 http，校园网 80
    端口不通**，WebView 报 `net::ERR_CONNECTION_TIMED_OUT` 一片空白；浏览器能看是因为浏览器
    自己升级 https），一次是 `https://charge.juwp.edu.cn/` 自己跳 `#/home`（根本不到结果页）；
  - 那条结果页**要商户登录态**（H5 的 token 只在 `?token=` 那一跳注入）：裸地址进去页面能加载
    但接口全报错，一直停在「支付中，请稍候」；按同一深链口径补 token 后再进，H5 登录完又
    自己跳回首页。
  - 现在的口径：`isMerchantReturn`（只认 `charge.juwp.edu.cn` 主机）一命中就**停网页、盖
    App 自己的结果面板**（`PowerPayResultPanel`）：查 `getpayinfo` 的 `order.status`（与弹层
    「检查到账」同一判据，短时补查 6 轮 × 1.5 秒），`status=1` 才说「支付成功 + 金额 + 订单号」，
    查不到就如实说「暂未查到扣款」；**点面板的「完成」才关窗**。关窗后弹层照旧查单落到
    「已受理」步。单测 `PowerCashierUrlTest` 钉住「哪些主机算回到商户」。
  ④ **农行支付要过原生桥**（2026-11-06 实测，**别删**）：聚合收银台选「农行缴电费专用」
  确认支付后，页面并不自己跳转——它拿到 `respCode=6230` 就把 `jsonStr` 交给宿主 App：
  `window.AndroidFunc.SynObject(jsonStr)`（本页 UA 不含 `Synjones-E-Campus`，走 else 分支）。
  `jsonStr` 实测是
  `{"param":{"abcTokenID":"…","downloadUrl":"…","returnUrl":"…"},"primaryKey":"synjones.ecampus.pay.abc"}`，
  `abcTokenID` 就是农行 H5 收银台的 `TOKEN`（`https://mobile.abchina.com/mpaynew/mpay/index?TOKEN=…`
  ——「身份验证 / 商户 / 订单编号 / 订单金额 / 手机号 → 验证码」那一页）。
  所以 `PowerBankPayScreen` 注入了 `AndroidFunc`（`CashierBridge`）：解析 payload → 拼 URL →
  同一个 WebView 打开。**没有这个桥，页面会抛异常、`加载中` 永不消失**（页面自己的错误处理
  还会把 302/403 一起吞成「加载中」，排查时别只看网络）。三条纪律：
  ① 桥方法**绝不抛异常**（抛了会落进页面的 iOS 分支、打断它的 promise 链），解析不出来就静默返回；
  ② 只认 `primaryKey` 含 `abc` 的 payload 且必须带 `abcTokenID`，别的渠道不猜；
  ③ R8 必须 keep（`app/proguard-rules.pro` 里两条 `CashierBridge` 规则）——不 keep 只有 release
  包才复现「选农行一直卡加载」。
  排查手法：`POST https://yktpay.juwp.edu.cn/payment/orders/{transactionId}/gatewayPay`（带
  `token` 头与表单 `payTicket`/`payPrdCode=A33`）能拿到 6230 原文；注意 `/payment/orders/{tx}`
  是给带 `payAcctId` 的渠道用的，农行走的是 `/gatewayPay`。
  ⑤ **「一直转圈」先怀疑旧单页**（2026-11-06 真机验证）：收银台页面把「加载中」的
  `$toast.loading({duration:0})` 在错误分支里也关不掉（它判断 `302 !== t.status` 取错字段），
  所以只要那笔单已经不可付（被清理、已支付、过期），**点确认支付就永远转圈、也不会跳转**。
  App 每次打开充值弹层都会清掉未支付单（`已清理 N 笔未支付订单`），之前开着的支付页随之失效——
  用户再在旧页面上点「确认支付」就是这种表现。处置：返回 → 重新点「充值」下新单 → 新页面里付；
  别在同一个旧页面上反复点。真机验证（2026-11-06 18:23）：新单 + 新页面，选农行缴电费专用
  → 确认支付 → 桥生效，直接进「农银快e付」身份验证页（商户 江西水利电力大学 / 订单金额 /
  手机号 / 验证码 / 下一步）。
  ⑦ **重开支付页前先确认订单还活着**（2026-11-06 真机）：收银台链接对**已失效**的单
  照样能取到，但页面里查不到这笔单——只剩一个「聚合支付」标题、其余空白，再点只会转圈
  （页面自己的错误处理把失败吞成「加载中」）。所以 `LifeViewModel.reopenBankCashier()`
  先 `pendingOrderIds()` 查未支付列表：**单子不在就照原金额重下一单**，别拿死单去开页面。
  单子什么时候会没：打开充值弹层时的自动清理（`preparePowerRecharge`）、用户另一处操作、
  平台过期。排错时先看 `adb logcat -s PowerPayWeb`（页面控制台 / 主框架加载 / 桥命中）——
  这套日志自带脱敏（`redactCashierSecrets` 抹 `ticket=` / `token=`，URL 只打 path），
  往这条链路加日志时**不要绕过它直接打原始 URL**。
  ⑧ **平台慢响应不等于网络故障**（2026-11-06 实测）：`paystep=2` 生成收银台会话会慢到
  20s 以上（同一条请求 PC 端 1.5s，平台网关上限 60s），共享 OkHttp 的 20s 读超时会把
  它报成「网络不给力」。`PowerClient.create` 已单独放宽到读 45s / 写 30s / 总 60s；
  `openBankCashier` 失败时保留 `orderId`，金额步出现「重新打开支付页」——**同一单重试，
  不再下一单**。别把读超时调回 base 的 20s，也别删那个重试入口。
  等待步只有 `order.status=1` 才说「支付成功，已确认扣款」，没查到只说回调可能有延迟。

- **账单要能看出「充到哪」**（2026-09-28 用户问「已充值的账单能显示这个信息吗」）：
  ① 一卡通消费流水：Room **v15** 起 `ykt_turnovers` 有 `fromAccount`（卡号）与 `accType`
  （`###` 正式卡 / `000` 电子账户），**充值行**副标题与**详情**显示账户，文案唯一来源
  `YktModels.accountLabelOf`（认不出的类型返回 null——显示错账户比不显示更糟）；
  消费行不显示（一张卡一个值，只会挤掉商户名）。
  ② 电费缴费账单：详情有「支付方式」（`payid`：4 农行 / 59 电子账户），行副标题在房间
  缺位时由它顶位。**房间缺失不许推定**：平台 H5 的 `/sceneBind/add` 允许改绑房间——
  拿当前绑定房间去套历史记录会张冠李戴，宁缺勿错。空 `abstracts` 的旧归因（「平台偶尔
  不填、电子账户路径」）**是误诊**：2026-09-29 定位真相 = App 旧版下单缺
  `third_party`/`abstracts`，谁下的单谁空（App 单全空、官方单全有），修复见下节「下单」；
  历史那几笔补不了（平台落库，事后改不了）。
- **跳转前那句小字只有一份**（2026-11-06 用户要求）：电费 / 一卡通 / 胖乖 / 趣智四个
  确认弹窗都要带 `ui/common/RechargeRiskNote`（核对账户 + 官方渠道也挡不住上游接口变更）。
  改口径只改这个文件，别在各页抄第二份；入口那道整屏声明（`RechargeDisclaimerDialog`）
  不重复这两句。
- **充值免责声明先过一道**（2026-09-29 用户要求，DESIGN §4.24）：**每个充值入口**（侧栏充值选择、我的 → 校园卡页「充值」）打开弹层前都过
  `ui/common/RechargeDisclaimerDialog`，三条声明 + 「一周内不再提醒」。**首次（从未确认过）
  锁 5 秒**（按钮置灰、返回/遮罩无效、确认键倒数），确认（继续或取消）落
  `recharge_disclaimer_seen_at` 后任何一次弹出立即可关；勾选静默 7 天
  （`domain/RechargeDisclaimer` = 窗口与锁时长唯一口径，`RechargeDisclaimerTest` 钉住），
  电费与一卡通**共用同一份**。取消键文案是**「不同意并取消支付」**（2026-09-30 起）：
  明示不接受协议 = 本次充值作罢，宿主的 onDismiss 路径本来就不开充值弹层，别给它加放行。
  新加充值入口时必须过这道闸——别绕开。
- **充值的二次确认弹窗要加粗「充到哪」**（2026-09-28 用户要求：充错账户是钱的事）：
  电费弹层加粗**房间号**（一个房间一个电表，充错就是别人的；农行支付那条的等待步金额行
  也带房间号）；一卡通弹层加粗**目标账户**——正式卡给 6 位卡号、电子账户给账户名。
  卡号走 `data/ykt/YktModels.rechargeTargetCard`（第一张非挂失卡），与下单链路**同一份判断**：
  两处各写一份的话最坏是「弹窗写 A 卡、钱进 B 卡」，事后对账才发现。
  取不到标识（读数没回来 / 没有可充值的卡）就不显示数字，宁缺勿错。
- **余额提醒**（2026-09-24，DESIGN §3.13「余额提醒」）：设置项在「我的 → 校园卡」页
  （寝室电费 10–80 元 / 一卡通余额 10–50 元，步长 5）。口径单一来源 `domain/BalanceAlert.kt`：
  电费「元」= 剩余电量 × 单价（**唯一换算处**，电费充值弹层也走它，别再内联乘一次）、
  阈值是**严格小于**、档位表/夹取/文案都在这里。调度在 `ui/reminder/BalanceAlertReminder.kt`：
  检查间隔按设置档位（2026-10-07 起小时级：两链**各自独立**，默认 6h、档位
  3/6/8/10/12/24/48，`domain/BalanceAlert` 的间隔口径）+ 冷启动补查 + 设置变更后立即评估；
  周期任务 `balance_alert_periodic` 取两链最小档排（KEEP 保相位 / 变档 REPLACE，
  已排档位记 `balance_periodic_interval`），各路闸门是 `AutoSyncRules.shouldAttemptAt`
  （「上次**成功**检查时刻」epoch millis；**取数失败不落时刻**，间隔闸门保持开着）。
  「偏低期间只提醒一次」（`power/ykt_alert_notified` 标记）：通知发出或免扰拦截（补发兜底）
  即置位，回升随收件箱状态消解一并清除；改设置（开关/阈值/间隔）清标记重新评估。
  四条不许动：**失败不重试**（防撞风控）、一卡通只算**正式卡余额**（不含电子账户）、
  `balance_alert_periodic` / `BalanceAlertCheckWorker` 的名字（`KEEP` 下改名 = 周期兜底永久消失）、
  通知 id/tag 与落点（电费 1005 / 一卡通 1006；**2026-11-12 起点通知落电费账单页 / 校园卡设置页**——
  与收件箱消息的 route 同一页，走 `subpageLaunchIntent` + `NEW_TASK|CLEAR_TASK`；此前落今日页，
  改的原因是「余额通知点开就是要看余额 / 充值」+ 让「打开落点页 = 消息已读」清掉收件箱红点）。关凭证时两个开关一并回落（都靠那份凭证）。
  **PendingIntent requestCode（3005/3006）与通知 id 分离**：骑行提醒的通知 id 也是
  1005/1006，两边落点 intent 都指向 MainActivity 无 action，filterEquals 相同——
  requestCode 撞了会被 `FLAG_UPDATE_CURRENT` 改写落点（2026-09-24 修的真 bug）。
  **给通知加落点前先全局 grep 现有 requestCode**（上课 0、作业 1002/1003、
  骑行 2000/2005/2006、余额 3005/3006），撞了就是静默的点击错页。**2026-10-09 加事件入口**：付款码消费命中后由 `CampusBalanceSync` 把刚拉到的正式卡余额交给 `evaluateYktBalance` 当场评估一次（同样落「上次成功检查」；开关 / 免扰 / 只提醒一次口径不变）。
- 一卡通设置页的学号输入框**明文回填**已保存的学号（2026-09-24 用户拍板）；
  改回空框 = 不显示，会被用户当成「凭证丢了」，别当隐私优化删掉。
- **开启不再是一个 Switch**（2026-09-28 用户拍板，DESIGN §3.10）：填学号 + 查询密码后点
  「保存并开启」→ 先真实登录验证一次，成功才落库并置 `campusCardEnabled`；已开启后同一颗
  按钮变成「保存」（覆盖更新凭证），关闭走状态卡右侧的「关闭并清除」（二次确认后清凭证）。
  卡头只报状态、不带交互——别把 Switch 加回来。

## 电费流水的方向只看 tranamt 符号

- **电费流水的方向只看 `tranamt` 符号**（负 = 退款），金额存绝对值——`refund_flag` 在真实
  流水上**恒为 1**（2026-09-24 实测 11/11，含 50 元农行支付那几笔），拿它判退款会让整页充值
  显示成「退款」；平台 H5 自己也是 `tranamt > 0` 判充值（DESIGN §4.24「退款判据」）。
  用电量**没有平台接口**，靠本机读数表 `power_readings`（DB v11）差分：写入只有
  `PowerRepository.snapshot()` 一处、去重靠 `(epochMs, roomId)` 唯一索引，公式/均摊/跳过规则
  的唯一实现在 `domain/PowerUsage.kt`——别在 UI 或别处再算一遍，也别加后台轮询去采读数
  （第三方平台，记录密度就等于用户打开 App 的密度，DESIGN §3.13「用电统计」）。
- **充值不能直接加进用电量**（2026-11-06 用户报「充值那段用电量凭空多一截，充 10 元多 16 度」）：
  平台入账是**异步**的，付款那一刻读数往往还没涨，旧公式 `上次 + 充值度数 − 这次` 就把整笔
  充值算成了用量。现在按读数变化分两支（`PowerUsage.segments`）：**读数涨了**（有电进来）→
  用量 = 段内充值度数 − 涨幅；**读数没涨**（没看到入账）→ 用量 = 上次度数 − 这次度数，
  未入账的充值不进用量（这是下界，宁少不多）。退款仍按老公式扣回。别改回「无条件加回充值」。

## 消费流水页 / 缴费账单页（2026-09-26 重构）

- 统计图形**只有一份实现**：`ui/common/Charts.kt` 的 `AppBarChart`（柱状，柱子可点选中）与
  `AppRatioBar`（占比条）。三处调用 = 消费流水页「近 12 个月支出」、缴费账单页「近 12 个月充值」、
  用电统计「用电量（度）」。**别再各写一份自绘 Canvas**——此前三份的柱宽、透明度、轴标签都不一样。
- 月份导航同样共用：`ui/common/MonthPicker.kt` 的 `MonthNavRow` + `MonthPickerDialog`。
  窗口月份的唯一来源是 `StatementViewModel.windowMonths()`（流水页）与 `PowerBillUiState.monthKeys`
  （账单页）；UI 里别再按 `YearMonth.now()` 另算一份（两处各算一遍，跨月后弹窗会和柱子对不上）。
- 数值标签放在**标题行右侧**（`AppBarChart` 的 `selectedText`），不在柱顶：一屏 12 根柱、每格约
  24dp，柱顶浮标会被 Compose 裁成「¥2…」。改成柱顶前先量一下最小屏宽。
- 消费流水页的**类型筛选是本地过滤**当前月已加载的列表（`state.records`），不发请求、不改 DAO；
  整页只有一个 `LazyColumn`，汇总卡是它的第一个 item（别改回 `Column` 包列表，那样汇总卡会钉在顶部）。
- 缴费账单汇总口径 = **充值 / 净额 / 笔数**（净额 = 充值 − 退款），退款另起一行小注；
  别再把它并排成第三个指标。月份归属仍只看 `createdate`，**不要**改回 `feerange`。
- 账单与用电统计的明细行都可点：账单详情的「费用所属月」直接展示平台 `feerange` 原文
  （展示口径，与月份归属那条计算口径是两回事，别合并）。
