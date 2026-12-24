---
name: publish-release
description: Use this skill when the user asks to publish a release, cut a version, ship an update, or asks about release notes / version numbers for JUWPHub.
---

# 发布新版本（JUWPHub）

基于 git log 生成更新日志，构建正式签名 APK，然后用 GitHub CLI 创建 Release。

**每次发版都必须走完 Step 1–7。日志在 Step 3 先贴给用户，贴完立刻继续构建（不等回复）；
创建 Release 前必须得到用户对最终日志的明确确认。**

## Step 1 · 前置检查（不通过就停下报告）

```powershell
# 工作区必须干净（未提交改动会被漏进日志）
git status --porcelain
# 必须与远端同步
git fetch origin && git status -sb
```

- 有未提交改动 → 停下，先让用户决定提交还是撤销。
- 有 PII / 凭证即将入库 → 停下（本仓库是**公开仓库**；`scripts/out/`、`scripts/_archive/`、
  `docs/`、`release.jks`、`keystore.properties` 必须已被 `.gitignore` 覆盖）。

## Step 2 · 确定版本号

`versionCode` / `versionName` 定义在 `app/build.gradle.kts` 的 `defaultConfig`：

- `versionName` 遵循语义化版本 `主.次.修订`；**tag 直接用 `versionName`，不带 `v` 前缀**。
- `versionCode` 为**单调递增整数**，每次发版 +1（应用商店与系统升级判定依据，绝不能回退）。
- 发版前先改这两个字段，提交为 `chore: 版本号 X.Y.Z`。
- 版本号怎么涨：新功能 → 次版本 +1；仅修 bug → 修订 +1；不兼容改动 → 主版本 +1。

```powershell
# 查看上一个 release tag
gh release list --limit 5
```

## Step 3 · 先输出更新日志（贴完立刻继续，不等回复）

```powershell
git log <上一个tag>..HEAD --oneline --no-merges
```

写作要求：

- 总结**用户能感知的变化**，不要罗列 commit。
- **短句平铺，不嵌套**（2026-10-20 用户口径）：一条一个变化，单条尽量不超过 25 字；
  不要写列表套列表，也不要把一条堆成三四个分句。同属一个功能的改动可以合并成一条，但必须保持短。
- **开发期修掉的 bug 不进日志**：某功能首次发布前、开发过程中修掉的自身 bug（用户从未遇到）
  不写进日志——日志只列用户能感知的变化。
- BUG 修复与 UI 调整尽量合并同类项，**总条目 4–8 条**。
- 不出现技术名词（不要说 Retrofit / Room / KSP / 迁移 / 重构 等），
  写"修复切换周次时课程块错位"而不是"修复 columnOf 下标越界"。
- 纯中文（1.0.0 起各版本均为纯中文），格式：

```markdown
更新内容：

- xxx
- xxx
```

**日志必须用回复正文完整贴出**（2026-12-24 用户口径：不要只塞进提问弹窗或选项说明里）。
贴出后**无需等待同意，立刻进入 Step 4 开始构建**，让用户审查日志与构建并行进行。

## Step 4 · 门禁：测试与构建全绿（与用户审查日志并行）

**测试不过就不要构建、更不要发版。**

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease --console=plain
```

- 汇总结果读 `app/build/test-results/testDebugUnitTest/*.xml`（看 `failures` / `errors` 属性），
  中文断言消息要按 UTF-8 读取，否则乱码。
- Gradle 成功时不打印用例数，别以为没跑。
- 构建期间用户可能对日志提出增删改：记下来合并成最终版，在 Step 7 前再贴一次确认；
  用户读过日志不等于同意发布，不能默认放行。

## Step 5 · 校验 APK（签名 + 版本）

```powershell
# 签名必须是我们自己的正式证书，不是 debug
$apksigner = (Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools\*\apksigner.bat" | Sort-Object FullName | Select-Object -Last 1).FullName
& $apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk
```

- 证书 DN 应为 `CN=Inonvation, OU=JUWP-Schedule, ...`（OU 是历史证书值，**不要随仓库改名改**；换证书会破坏覆盖安装）；
  SHA-256 指纹应为 `1b84b65210ed03da0f8761ec7b2d88ace8fe4bf498c2880aa331830f86c78a29`。
- 若显示 debug 证书或提示 `keystore.properties 缺失，release 回退 debug 签名`：
  **停止发版**，先找回 `release.jks` + `keystore.properties`（二者不入库，需用户离线备份）。

```powershell
# 版本号必须与 tag 一致
$aapt = (Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools\*\aapt2.exe" | Sort-Object FullName | Select-Object -Last 1).FullName
& $aapt dump badging app\build\outputs\apk\release\app-release.apk | Select-String "versionName"
```

**重命名 APK**（带上版本号，避免下载后分不清版本）：

```powershell
Copy-Item app\build\outputs\apk\release\app-release.apk "JUWPHub-<版本号>.apk"
```

> **文件名必须用纯 ASCII**（2026-09-18 实测）：GitHub 上传资产时会**静默剥离非 ASCII 字符**，
> 上传 `中文-0.1.0.apk` 会变成 `-0.1.0.apk`（即便 URL 已正确 percent-encode 也一样）。
> 用 `JUWPHub-0.1.0.apk`；资产名与显示名一致，仍是纯 ASCII。

> **改名过渡（2026-10-23）**：仓库从 `JUWP-Schedule` 改名 `JUWPHub` 后，首个 release 同时上传
> `JUWPHub-<版本号>.apk` 和 `JUWP-Schedule-<版本号>.apk`（同一 APK）。老版本若忽略清单的
> `apk` 字段、仍按旧模板拼链接，也能下载；至少保留一个版本再删旧名。

## Step 6 · 推送本地提交到远端

创建 Release 之前，本地提交必须先推送到远端；`gh release create` 创建的 tag 指向的提交必须在远端存在。

```powershell
git push origin main
```

若推送失败（连接被重置、`Failed to connect to 127.0.0.1 port <端口>` 等）：

- **禁止私自开关代理**：电脑有时连的是校园网，校园网禁止挂代理；开不开代理只由用户决定，
  **不许自己启动代理进程**。指向用户已经开着的代理不算违规。
- 直连失败后**先探测本机代理是否在工作**（只读探测，不改任何配置）：

  ```powershell
  Test-NetConnection -ComputerName 127.0.0.1 -Port 19191 -InformationLevel Quiet
  ```

  - `True`（用户已开着代理）→ 直接带代理重推，不用再问用户：
    `git -c http.proxy=http://127.0.0.1:19191 -c https.proxy=http://127.0.0.1:19191 push origin main`
  - `False`（代理没开）→ 直连再试 1 次（临时清掉代理配置，不改全局）：
    `git -c http.proxy= -c https.proxy= push origin main`；仍失败就停下告知用户，
    提醒**确认代理（端口 19191）已开启**，等用户确认后再带代理重推。
- **直连最多 2 次**（首试 + 查完端口后 1 次）：两次都失败且代理没开就停下，别再空转重试
  （2026-11-03 实测：直连两次耗 10 分钟仍不通，先探端口一步就能定路线）。
- `gh` 的网络走自身认证链路，不受 git `http.proxy` 配置影响，不要用 `gh` 代替 git 推送提交

推送成功后再进入 Step 7。

## Step 7 · 创建 Release（须先拿到用户对日志的明确确认）

**前置条件：用户已明确确认最终版更新日志**（回复"确认/可以发"，或直接给出改好的文案）。
Step 1–6 可以先做完；用户还没回复时停在这里等，不得自行创建 Release。
确认后的最终日志同时是 Release 正文、`latest.json` 的 `notes` 与 `docs-public/announce/feed.json`
里该版本的 `notes`，三处必须一字不差。

标签与标题都用版本号（不带 `v`，不带应用名），正文用中文日志 + 免责声明。
预发布在命令末尾加 `--prerelease`；它只是 GitHub 侧标记，**不改 `latest.json`**（见 Step 7.5）。

```powershell
gh release create <版本号> "JUWPHub-<版本号>.apk" `
  --title "<版本号>" `
  --notes "<中文更新日志>

---

非江西水利电力大学官方应用，学生自用学习项目。登录教务与调用第三方接口存在账号风险，使用后果自负。"
```

- 只上传 release APK，**不要**把 `app-debug.apk` 传上去。
- 创建后必须回读确认：

```powershell
# 资产名、大小、digest 三项都要核对
gh api repos/Inonvation/JUWPHub/releases/tags/<版本号> `
  --jq '.assets[] | "\(.name) | \(.size) | \(.digest)"'
```

- **用 `digest` 校验完整性**，不要依赖重新下载（本机代理对大文件会中途断流，
  下到一半的文件大小不符会误判成"上传坏了"）。digest 应等于本地
  `(Get-FileHash "JUWPHub-<版本号>.apk" -Algorithm SHA256).Hash.ToLower()` 加 `sha256:` 前缀。
- 上传前先确认 APK 不早于源码：`Get-ChildItem app\src -Recurse -Filter *.kt |
  Where-Object { $_.LastWriteTime -gt (Get-Item app\build\outputs\apk\release\app-release.apk).LastWriteTime }`
  —— 有输出就说明 APK 过期，必须重新 `assembleRelease`。

## Step 7.5 · 更新 App 内「检查更新」清单与公告版本日志

### 7.5.1 检查更新清单（docs-public/update/latest.json）

**只有正式发布才更新这份清单。** 预发布（`gh release create --prerelease`）不改
`latest.json`，保持上一正式版——App 不读 GitHub 的 prerelease 标记，清单一旦指向预发布，
所有客户端都会被提示升级。预发布转正式时，再按本节更新并提交。

App 的「检查更新」（DESIGN §3.3）**不请求 GitHub API**：版本、日志、下载链接全部来自
仓库镜像 `docs-public/update/latest.json`（App 端 `RepoMirror` 多源轮询：gh-proxy 加速 →
jsdelivr → raw 兜底）。发版时必须
同步更新，否则用户检查永远停在旧版本：

```json
{
  "version": "<新版本号>",
  "apk": "JUWPHub-<版本号>.apk",
  "sha256": "<Step 7 回读的 digest，去掉 sha256: 前缀、小写>",
  "notes": "<Step 3 贴出并经用户确认的最终更新日志原文>",
  "mirrorPrefix": "<mirrorPrefixes 的第一个，给只认单字段的旧版客户端>",
  "mirrorPrefixes": [
    "<国内镜像前缀 1，https 开头、带结尾 />",
    "<国内镜像前缀 2>",
    "<国内镜像前缀 3>"
  ]
}
```

- 字段含义与校验规则在 `domain/UpdateCheck.kt`（版本号三段数字、APK 名 ASCII 白名单、
  镜像前缀必须 https）。`version` 必须与 tag 一致——App 用它直接拼
  `releases/download/<version>/<apk>` 直链。
- `mirrorPrefixes` 是新版客户端读的镜像列表（按优先级）；点下载前并发探测每个前缀并测速，
  挑最快且有效的生效（并列时取靠前的），全挂提示改用 GitHub。`mirrorPrefix` 必须保留且等于列表第一个，
  只认单字段的旧版本靠它。留空 = App 只出「GitHub 下载」出口。
- 发版前逐个实测镜像：`curl.exe -sS -L -r 0-1 -o NUL -w "%{http_code} %{content_type}\n" "<前缀><GitHub 直链>"`
  应回 `206`/`200` 且类型为 APK 或 `application/octet-stream`；至少保留 3 个可用前缀。
  公共加速站可能整站下线（2026-12-17 `ghfast.top` DNS 失效），**清单可随时单独改、不用发版**。
- 提交随 Step 6 一起推（tag 指向的提交里必须带着新清单）。

### 7.5.2 公告中心的版本更新日志（docs-public/announce/feed.json）

App 公告中心（DESIGN §4.53）从 `docs-public/announce/feed.json` 读取公告与各版本更新日志。
**只有正式发版且最终日志已经过用户确认后**，才把这一版追加到 `releases` 数组最前（数组始终
按版本号从新到旧）；预发布不改 feed：

```json
{
  "version": "<新版本号>",
  "releasedAt": "<Asia/Shanghai 发版日期 yyyy-MM-dd>",
  "notes": "<Step 3 贴出并经用户确认的最终更新日志原文（Markdown）>"
}
```

- 只改 `schema` / `notices` / `releases` 三个顶层字段；不要动历史版本条目，不要改已发布公告
  `id` 或正文，公告更正另发新条目。`notes` 与 Release 正文、`latest.json.notes` 一字不差。
- **不要把草稿版本条目提前写进 feed 再构建 APK**：Gradle `syncAnnounceFeedAssets` 会把构建
  当时的 feed 复制为 APK 内的离线基线，客户端合并版本日志用 IGNORE（不覆盖不改已读），
  草稿一旦进包就改不回来。按现有顺序：Step 4 构建时 feed 里还只有旧版本；用户确认最终日志后
  才在 Step 7.5.2 追加正式条目并提交推送。新条目不在旧 APK 的 asset 里不影响使用——发版后
  客户端首次联网同步会把它作为未读版本日志补入，并触发一次「本次更新内容」弹窗。
- 提交并推送（与 `latest.json` 同一次发版提交），保证 tag 指向的提交带着新条目。
- 校验收尾（至少跑仓库数据单测）：

```powershell
.\gradlew.bat :app:testDebugUnitTest --offline --tests "edu.jxslu.schedule.domain.AnnouncementTest"
```

## Step 8 · 发布后

- 打 tag 用 `gh release create` 已自动完成；本地 tag 与远端一致即可。
- 提醒用户：debug 包与正式包现在是**两个独立应用**（`edu.jxslu.schedule.debug` / `edu.jxslu.schedule`），
  可共存但**数据不互通**——测试期用 debug 包的用户想在新装正式包里看到自己的课表，
  需先在 debug 包「我的 → 导出」课表 JSON，装正式包后导入。
- 若用户装的是**旧 debug 包**（2026-09-18 之前的构建，仍占 `edu.jxslu.schedule`、debug 签名）：
  正式包无法覆盖安装（签名不符），需先导出课表 JSON → 卸载 → 装正式包 → 导入。

## 硬性禁止

- 禁止跳过测试或带失败测试发版
- 禁止在更新日志贴给用户之前就开始构建 release 包（先贴日志，再构建，两者并行）
- 禁止在用户未确认更新日志前创建 Release
- 禁止上传 `release.jks` / `keystore.properties` / 任何含学号或 token 的文件
- 禁止用 debug 签名包对外分发（debug 与 release 签名不同，用户无法覆盖安装）
- 禁止复用或回退 `versionCode`
- 禁止用中文文件名上传资产（会被静默改名）
- 禁止私自开关代理（校园网禁止挂代理，**不许自己启动代理进程**）；直连失败先探测 19191 端口——
  代理在跑就直接带代理推，没开才直连重试 1 次，仍失败再告知用户等确认（细则见 Step 6）
- 禁止把 `F:\JUWP-schedule` 之外的本地路径写进日志或 Release 正文
