# 公告与版本更新日志

作用域：改公告 feed、公告中心页面、冷启动弹窗、公告存储或发版日志写入时读。规格见 DESIGN §3.34 / §4.53。

## 唯一数据源与发布

- 数据源是 `docs-public/announce/feed.json`（`schema: 1`，只有 `notices` / `releases` 两个数组）。
  公告改文件提交 `main` 即发布，不用发版；版本日志随正式发版在
  `.agents/skills/publish-release/SKILL.md` Step 7.5.2 追加，`notes` 与 Release 正文、
  `latest.json.notes` 一字不差。**不要提前写草稿再构建**：构建时 `syncAnnounceFeedAssets`
  会把 feed 复制成 `assets/announce_feed.json` 离线基线，草稿进包后客户端 IGNORE 不覆盖。
  **feed 文件本身必须先推到 `main` 才能被 App 刷新到**：App 只从远端镜像取数，文件未发布时
  各镜像均 404，手动刷新会一直提示失败；本地 asset 只作版本日志离线基线，不参与刷新。
- 公告 `id` / 版本号不可复用、已发布内容不改；更正另发新公告。不要去改历史版本条目。
- 正文与 `notes` 都是 Markdown 原文，统一由 `ui/common/MarkdownView.kt` 渲染；原
  `UpdateDetailsSheet` 的更新说明也已换成 `MarkdownView`。不新增第二套 Markdown 渲染。
  标题、版本号是纯文本。Markdown 与按钮里的链接都过 `AnnouncementLinks.sanitize`：
  只放行 `https://github.com/Inonvation/JUWPHub` 及子路径；不要放宽成任意 https。
  点段按解码后的路径判（`%2e%2e` / `%2f` / 反斜杠都不能绕过），链接在公告卡片与日志正文都可点。
- App 不直连 GitHub API；取 feed 走 `RepoMirror.freshUrls`（排除 jsDelivr 长缓存源），
  并发对冲在 `MirrorHedgeFetcher`（检查更新与公告共用）。**不接厂商推送、不做后台轮询、
  不上传设备标识**。

## 不可删除与已读

- `AnnouncementDao` 故意没有 DELETE；页面没有删除 / 清空 / 保留期清理。远端 feed 删掉某条，
  只停止向新安装用户投递，已落库行永久保留。不要为了「省空间」加清理。
- 合并按主键 `OnConflictStrategy.IGNORE`：已有 `id` / `version` 不覆盖正文、不改 `readAt`。
- 打开公告页、切页签、展开内容都不标已读；只有弹窗「我知道了」与公告页「全部已读」写 `readAt`。
- 公告首次基线：第一次成功同步 feed 时，feed 里已有公告全部按已读插入，并在
  `announcement_meta` 写 `notices_baseline_done=1`。**不要改回 `noticeCount == 0` 判据**——
  feed 一开始没公告时，第一条真正的新公告会被误标已读、永不弹窗（`AnnouncementRepositoryTest` 钉住）。
- 版本日志基线：首次启动且 `announcement_releases` 为空时，`seedBundled` 把 asset 里的日志
  全按已读写入；已有历史时 asset 新增版本、或远端 feed 新出现的版本一律未读（远端更高版本
  不弹窗，只进更新日志页并计未读）。新安装 / 首次升级到带本功能版本不弹历史日志。若 asset
  缺失 / 损坏导致本地仍为空，首次成功的 `applyFeed` 也把 feed 内版本按已读基线写入，之后
  新增版本才未读——不能让离线基线故障把 37 个历史版本全变成未读。

## 冷启动弹窗（`AnnouncementCenter` + `AnnouncementPopupHost`）

- 只在主窗口（`JuwApp` 根层）挂宿主；二级页 / 引导窗口不挂，避免同一进程两个窗口重复弹。
- `MainActivity.onResume` 调 `onForeground()`；10 分钟节流，手动刷新绕过。首次前台检查等首轮
  拉取结束才组装队列，**每个进程只组装一次**；后续同一次运行里新拉到的公告只更新角标，
  留到下次冷启动再弹。防护解除且前台时补查；首次被 VPN 拦截时尚未消费「首次」标志。
- 队列：当前安装版本的未读日志排最前（`normalizeVersion` 去 `-debug`），随后未读公告按发布时间
  从旧到新。多条带 `1/N` 进度；标题公告用自身标题、日志用「本次更新内容」。
- 「我知道了」= 当前条已读并立即切下一条（`advancePopup` 先切 UI 防连点，写库在 `appScope`）；
  **返回 / 点弹窗外 ≠ 我知道了**：走 `dismissPopupsForSession()` 只清本次队列、不写已读，
  下次冷启动再弹。`AppInfoDialog` 为此加了可选 `onDismissRequest`。
- 全部已读同时清两张表和当前队列。

## 入口与页面

- 今日页右上角 `AnnouncementEntryButton`（`HugeIcons.Notification01`），苹果风大标题顶栏与
  默认 `TopAppBar` 都挂；未读总数 = 公告未读 + 版本日志未读，>99 显示 `99+`。
  点击走 `MainActivity` 的 `onOpenAnnouncements` → `SubpageScreen.ANNOUNCEMENTS`。
- `AnnouncementScreen` 用 `PageScaffold`；页签为公告 / 更新日志（带未读数），iOS 主题走
  `AppleSegmentedControl`，默认主题走 `FilterChip`。顶栏只保留「全部已读」，不放刷新图标；
  刷新统一走页面下拉（`PageScaffold` 的 `onRefresh`，内置 `rememberRefreshHold` 驻留）。
- **折叠**：公告默认展开、可折叠；全部版本日志默认折叠。卡片头整行 `appPressable` 切换，
  右侧 `HugeIcons.ArrowDown01` 旋转；折叠态显示 `plainExcerpt` 两行摘要，展开态才渲染完整
  Markdown 与按钮。动画统一 `ExpandableBody`（`Motion.reveal` / `Motion.state`），
  列表项 `animateItem(placementSpec = null)`，展开用 `scrollToReveal`；不要给高度变化的卡片
  开位移动画（会文字重叠）。展开状态用 `rememberSaveable` 记已折叠公告 id / 已展开版本号。
- 日志卡标「当前版本」/「新版本」和发布日期；公告卡与日志卡都用 `AppCard(contentPadding=0)`
  让卡片头内边距与展开区一致，展开区顶部走 `AppCardDivider`。
- **更新日志末尾免责声明只在公告展示层过滤**：`Announcement.stripReleaseDisclaimer` 裁掉
  最后一个以「非江西水利电力大学官方应用」开头的段落及前面的 `---` 分隔线；正文中间出现
  同样文字或普通分隔线不动。`parseFeed` 与 `AnnouncementReleaseEntity.toDomain` 都走它，
  因此新同步数据、旧本地库行、公告页与冷启动日志弹窗均不显示，源 feed 保留原文、不迁移库。
- 页面空库且网络失败给空态 + 刷新；已有本地数据先展示，下拉刷新失败保留旧内容并 Snackbar，
  成功提示「公告已是最新」。

## 验证

- 纯逻辑 / 真实 feed：`AnnouncementTest`（解析、排序、链接白名单、弹窗队列、37 个历史版本校验）。
- 仓库合并：`AnnouncementRepositoryTest`（首次基线 / 新公告未读 / 已读不回退 / IGNORE 保留正文 /
  升级新日志未读 / 弹窗队列 / 全部已读不删行）。
- 迁移链：`JuwMigrationChainTest`；v22 schema 已导出在 `app/schemas/…/22.json`。
- 改动后跑全量 `:app:testDebugUnitTest` 与 `:app:assembleDebug`（或发版时 assembleRelease）。
