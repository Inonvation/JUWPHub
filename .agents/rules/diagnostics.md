# 诊断日志（诊断开关 · 记录范围 · 脱敏 · 导出）

作用域：改 `data/diag/`、`AppHttp` 的拦截器顺序、关于与更新页的诊断分区、给某个模块加日志埋点时读。
规格见 DESIGN §4.55；测试在 `app/src/test/java/edu/jxslu/schedule/data/diag/`。

## 开关

- 开关在「设置 → 关于与更新 → 诊断」，文案「记录诊断日志」，默认关。
- **只在开启的那一次运行内有效**：`DiagLog.setEnabled` 把 `enabled` 写进 SharedPreferences（`diag_log`），
  `DiagLog.install`（`JuwApplication.onCreate`）在下次进程启动时读到就把开关关掉并写一条 `diag_auto_disabled`。
  这是用户 2026-12-30 明确要的口径，别改成持久开关。
- 关闭后不删已有日志；清除日志是单独一行。「查看最近日志」读最近 200 行（`DiagLog.recentLines` → `DiagLogLineFormat.display`），开关关着也能看。
- 热路径（`DiagLog.event`、拦截器）只读一个 `@Volatile enabled`，关着时零写盘。

## 记录范围

- `http`：`DiagLogInterceptor` 挂 `AppHttp.base` **最前**（在 `VpnGuardInterceptor` 之前），派生 client 自动继承。
  别在业务模块另加日志拦截器；要加字段就改这一个拦截器。
- `web`：`DiagWebView.onPageStarted` 注入 XHR/fetch 钩子，`onConsole` 解析 `JUWPDIAG|…` 行。
  三个 WebView 已接：`JwImportScreen`、`XgFormScreen`、`TranscriptScreen`。新增 WebView 时在 `onPageStarted`、
  `onReceivedError`、`WebChromeClient.onConsoleMessage` 各调一次对应方法。
- `ble`：`QzxyGattLink` 的 `state` / `services` / `mtu` / `notify` / `write` / `timeout` / `error`。
- `map`：高德 SDK 内部请求拦不到，只记 `host_path` / `amap_prepare` / `amap_loaded` / `amap_create_failed`。
- `refresh`：`cold_start` / `foreground` / `manual_pull` / `widget` / `periodic`。
- `app`：`cold_start`、`diag_enabled` / `diag_disabled` / `diag_auto_disabled`、`crash`。

## 脱敏（红线）

- 任何新字段都要过 `DiagFormat`：键名敏感整段 `***`，`url` 按 URL 脱敏，`body` 按 JSON 递归脱敏，其余字符串过文本正则。
- 新增敏感键名加到 `DiagRedactor.SENSITIVE_KEYS`；别把密码、token、Cookie、学号、手机号、房间号、完整 MAC 写进字段名或值。
- 响应体只记截断（≤2048 字符）的文本类响应；`text/event-stream` 与二进制不读（`peekBody` 会等到流结束）。
- 日志只写 `filesDir/diag/`，不联网；导出由用户主动点。

## 存储与导出

- `DiagFileStore`：单文件 2MB 滚动、最多 5 个；`DiagLog.clear` 只删 `diag/`，不动 `crash/`。
- `DiagExporter.export` 打 zip 到 `cacheDir/diag_share/`，FileProvider 路径 `diag_share`（`res/xml/file_paths.xml`）。
- 「权限与存储」页不再有诊断导出入口，别加回去。

## 怎么验

- 单测：`DiagRedactorTest`、`DiagFormatTest`、`DiagFileStoreTest`（`--tests "edu.jxslu.schedule.data.diag.*"`）。
- 真机：开开关 → 点一遍快趣 / 趣智 / 教务 / 下拉刷新 → 导出 zip 看 `logs/*.jsonl` 的 `cat` 与脱敏。
- 下次冷启动后开关应回到关闭，日志里应有 `diag_auto_disabled`。
