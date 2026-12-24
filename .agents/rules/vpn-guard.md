# VPN / 代理前置拦截

作用域：改网络请求、启动链、WebView 入口、拦截弹窗时读。规格见 DESIGN §4.52。

## 唯一实现

- 检测与状态：`data/net/NetworkGuard.kt`（`GuardState` / `NetworkSnapshot`）
- 请求拦截：`data/net/VpnGuardInterceptor.kt`（挂在 `AppHttp.base`）
- UI：`ui/common/VpnBlockDialog.kt`（`VpnBlockHost` / `VpnBlockUi`）
- 判定纯逻辑：`data/net/NetworkSnapshot.kt`，单测 `NetworkSnapshotTest`
- 用户开关：`DisplayPrefsStore.vpnGuardEnabled`（键 `vpn_guard_enabled`，默认 `true`），
  设置根页「外观与功能」的 `SettingSwitchRow`；`JuwApplication` 在 `NetworkGuard.install`
  前同步读初值，并收集偏好流调 `NetworkGuard.setEnabled`

**不要**在页面里自己读 `ConnectivityManager` 判断 VPN；失败提示走 `JwVpnDetector`
（它已委托 `NetworkGuard`，只回答「是不是 VPN」）。

## 开关（DESIGN §4.52）

- 关闭后状态固定 `GuardState.Disabled`：不调用 `detect`、不读系统网络、拦截器放行、
  `awaitClear()` 立即返回、`JwVpnDetector` 返回未拦截。**不要只在弹窗层隐藏**。
- `GuardState.allowsTraffic`（`Clear || Disabled`）是「可放行 / 可补查」的唯一判据；
  更新中心、公告中心的补查都用它，别写回只认 `Clear`。
- `setEnabled` 与 `refreshSync` 同锁：关闭时不能被并发旧检测结果覆盖回 `Blocked`；
  重新打开立即复检，VPN 还开着马上回到 `Blocked`。
- **所有状态写入都走 `refreshSync`（含 `refreshNow` 的关闭态与 `isBlockedThrottled`）**，
  禁止在锁外写 `_state` / `Disabled`——重开开关时并发的 `ON_RESUME` 会把它覆盖回放行态。
- `NetworkGuard.install(..., enabled = 初值)` 不能省：默认开着的闸门若先装后读偏好，
  关掉开关的用户冷启动仍会被拦一帧。

## 改网络层时必须确认

1. 新增 OkHttp client 是否从 `AppHttp.base` 派生？直接从 `OkHttpClient.Builder()` 新建的
   client 不会继承闸门。
2. 新增 WebView 入口是否在 `JuwRoot` 的 content 里？在 content 里就自动受 `VpnBlockHost`
   保护，blocked 时根本不会创建。
3. 新增启动链上的网络任务是否加了 `NetworkGuard.awaitClear()`？**只加在独立协程里**；
   顺序执行的启动链（`JuwApplication` 那条 `delay(300ms)` 之后的长串）不要加——VPN 开着时
   会把后面的本地任务一起挂住。
4. 新增后台 Worker 不需要改：请求被拦截器挡住，下一次周期自动重跑，冷启动同步也会补。

## 检测口径别改坏

- 只看**本应用默认网络**的 `TRANSPORT_VPN`；不要改成 `getAllNetworks()` 里有 VPN 就拦——
  分应用代理不含本应用时会误伤，而那时流量本来就不走 VPN。
- **没有默认网络时一律放行**：没有请求能发出去；拦下来会让「飞行模式 + 残留全局代理」
  变成关不掉的弹窗（`Settings.Global` 里的代理项还在，点「已关闭，重启」也恢复不了）。
- `LinkProperties` 代理：API 30+ 用 `getHttpProxy()`，26–29 反射 `getProxyInfo()`
  （compileSdk 36 的 android.jar 已没有旧方法，直接写 `proxyInfo` 编译不过）。
- `Settings.Global.HTTP_PROXY` 的 `"null"` 字符串不是代理。
- 检测异常按 clear 处理（不是 blocked）：异常说明读不到，不是有 VPN。
- `VpnBlockedException` 必须继承 `InterruptedIOException`，别改回 `IOException`——
  OkHttp 的 `RetryAndFollowUpInterceptor` 会把普通 `IOException` 当成可恢复错误重试。

## 并发与节流

- `refreshSync()` 必须保持 `@Synchronized`：VPN 快速断开 / 重连时 `onLost`（Clear）与
  拦截器复检（Blocked）交错，不串行会让旧结果最后落盘、把状态写回 Clear。
- 请求前复检的 `lastCheckAt` 必须在**检测完成后**才记：先记会让并发的第二个请求看到
  「刚查过」直接放行，正好漏在 VPN 刚建立的那一下。
- 别给 `NetworkCallback` 加合并节流：`onCapabilitiesChanged` / `onLinkPropertiesChanged`
  在 VPN 建立时是必要信号，延迟 100ms 就是 100ms 的泄露窗口；回调本身只有 4 次轻量查询。

## 弹窗

- 不可取消：`onDismissRequest = {}`，返回键与点外部都不关。
- 两个出口语义不同，不套 `AppConfirmDialog`（它的 `dismissEnabled = false` 会把两个键一起禁用）。
- `DialogWindowFadeEffect()` 放 `text` 槽第一行。
- `VpnBlockUi.dismissed` 是进程级单例：多窗口只点一次「重启」。
- `VpnBlockUi` 的初始值直接读 `NetworkGuard.state.value`，**不要**改成靠 `LaunchedEffect`
  补——冷启动会先组合一遍业务树（WebView 已开始加载）再抽掉。
- `VpnBlockHost` 的显示判据必须是 `state is Blocked || (state !is Disabled && !dismissed)`，
  **不能只判 `dismissed`**：
   App 在后台时 `collectAsStateWithLifecycle` 停止收集，后台开 VPN 再回前台，`blocked` 与
  `dismissed` 同一次重组里才更新；先判 `dismissed` 会让业务树先组合一帧。
- `Disabled` 时立即组合业务树并复位 `dismissed`（不能等 LaunchedEffect 的第二拍）；
  之后重新打开检测且 VPN 还在，`setEnabled(true)` 立即回到 `Blocked` 再弹窗。
- 回前台补检在 `VpnBlockHost` 的 `LifecycleEventEffect(ON_RESUME)` 里，不在
  `MainActivity.onResume`——导入 / 设置 / 二级页窗口同样要覆盖。

## 真机点验清单

1. 无 VPN 冷启动 → 正常进主界面，无额外弹窗；
2. 开 Clash TUN → 冷启动 → 首帧只有弹窗，课表 / 网络请求都不发生；
3. 弹窗点「已关闭，重启」（VPN 还开着）→ 提示「仍检测到」；
4. 关 Clash → 点「已关闭，重启」→ 进主界面，启动同步继续；
5. 弹窗点「退出软件」→ 进程退出；
6. App 在前台 → 开 Clash → 立即弹窗，WebView 页面被销毁；
7. App 在后台 → 开 Clash → 回前台 → 弹窗；
8. Wi-Fi 手动代理 → 弹窗；
9. 分应用代理不含本应用 → 不弹窗；
10. 分应用代理含本应用 → 弹窗。
11. 设置 → 外观与功能 →「VPN / 代理检测」默认开启；
12. 关掉开关（先关 VPN 才进得去）→ 再开 VPN → 不弹窗、业务请求正常；重新打开开关 → 立即复检并弹窗。

**未验**：root + iptables 透明代理（检测不到，已知漏报）。
