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
  默认 `TopAppBar` 都挂；未读总数 = 公告未读 + 版本日志未读 + 校园通知未读（只算已勾选来源；
  关掉「显示校园通知」时按 0 算），>99 显示 `99+`。
  点击走 `MainActivity` 的 `onOpenAnnouncements` → `SubpageScreen.ANNOUNCEMENTS`。
- `AnnouncementScreen` 用 `PageScaffold`；页签为软件公告 / 校园通知 / 更新公告（带未读数），
  iOS 主题走 `AppleSegmentedControl`，默认主题走横向滚动 `FilterChip`。关掉「显示校园通知」
  时校园通知页签整枚消失（`tabs` 动态两枚，当前页签不在列表里就退回软件公告）。
  顶栏右侧两枚图标：「全部已读」（`HugeIcons.CheckmarkCircle02`，**只清当前页签**）与
  「通知设置」（`HugeIcons.Settings02` → `SubpageScreen.ANNOUNCEMENT_SETTINGS`），不放刷新图标；
  刷新统一走页面下拉（`PageScaffold` 的 `onRefresh`，内置 `rememberRefreshHold` 驻留），
  **按当前页签分发**：公告 / 更新公告拉 feed，校园通知抓官网列表页。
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
  成功提示「已是最新」。

## 校园通知（2026-12-29，DESIGN §4.53.1）

- 来源常量在 `domain/CampusNoticeRules.SOURCES`（八个栏目，默认勾选前五个）；
  新增来源改这里 + 补一条 `CampusNoticeRulesTest` fixture。解析一律走
  `CampusNoticeRules.parseList` / `parseDetail`，不要在 UI 里写正则。
- 学工处公示只拉标题：`Source.bodyAllowed = false`，`loadBody` 直接返回 null，卡片显示
  「该来源公示含个人信息，请在浏览器中查看原文」。别给它加正文抓取。
- 正文渲染在 `ui/announcement/CampusNoticeBody.kt`：`CampusNoticeRules.bodyBlocks` 把纯文本切成
  段落 / 表格块（连续 ≥2 行的 `A | B | C` 算表格，列数按最宽行对齐、短行补空——「合计 | 70」
  这种两格尾行不能把整张表降级成段落；首格为空的 `| 合计 | 70` 也按三列还原），表格按列固定宽度 +
  横向滚动画；网格线用 `outline`（深色模式下 `onSurface` 低透明度几乎看不见）。文末连续 ≤3 行
  的「单位名 / 日期」摘成 `CampusNoticeBlock.Signature` 右对齐。不要改成 `MarkdownView`——它不支持表格。
- 来源扩充后，旧版落盘的「两来源默认集合」由 `migrateCampusNoticeSources()` 一次性扩成新默认
  （`campus_notice_sources_migrated` 标记）；用户自己勾过的集合不动。
- 来源勾选的「至少保留一个」在 UI 上靠**不渲染开关**实现（最后一个已勾选来源渲染成
  `SettingItem(value = "已锁定")`）。别用 `SettingSwitchRow(enabled = false)`：苹果风
  `AppSwitch` 对禁用项仍把 `GlasmioSwitch` 置为 enabled（`keepFullColorDisabled` 分支），
  手指一划就翻过去，看起来像关掉了。落盘集合为空时 `campusNoticeSources` 流按默认集合返回兜底。
- **已读口径与公告不同**：校园通知进详情页即标已读（列表型通知的心智）；公告仍是只有弹窗
  「我知道了」或「全部已读」才标已读。别把公告那套套过来。
- 列表只列卡片（`CampusNoticeCard`），点进 `SubpageScreen.CAMPUS_NOTICE_DETAIL`
  （`CampusNoticeDetailScreen`，focusItemId = 通知 key）看正文；别再把正文塞回列表展开。
- 正文首次打开详情才抓（`CampusNoticeRepository.loadBody`），缓存进 `campus_notices.bodyText`；
  已缓存直接读库。不渲染网络图片，图片引导去浏览器；外链只放行 `*.juwp.edu.cn`。
- 正文里的附件与图片数在 `parseDetail(html, articleUrl)` 里一起解析（附件 = 扩展名白名单
  或 `/__local/` 下的链接，只留学校域名；`imageCount` = 正文 `<img>` 去重计数），落库到
  `attachments`（每行 `名称\t地址`）/ `imageCount` 两列；详情页列出附件按钮与「含 N 张图片」提示。
- **仓库依赖 `CampusNoticePrefs` 接口**（生产实现 `DisplayCampusNoticePrefs` 包 DataStore），
  `fetchText` 可注入——`CampusNoticeRepositoryTest` 用内存假 DAO / 假偏好 / 假抓取跑基线、提醒、
  清理、缓存这些分支。别在仓库里直接 new OkHttpClient 或直接用 `DisplayPrefsStore`，那样单测就断了。
- **保留期**：`refreshNow` 末尾 `pruneSource(每来源 200 条)` + `pruneBefore(90 天)`（`CampusNoticeRepository.MAX_*`）。
  校园通知是第三方缓存，删掉可重抓；不要把清理扩到别的表。
  列表页首屏常挂着超过保留期的老通知（校历 / 上课时间表 / 招生简章等），**插入前先按同一个
  cutoff（`publishedAt >= now - MAX_AGE_MILLIS`）过滤掉**：不过滤就会每轮把它们当「新通知」以未读
  插入、紧接着被 `pruneBefore` 删掉，今日页角标先亮后灭（2026-12-30 用户报「每次启动公告角标闪一下」）。
- **刷新触发**：`MainActivity.onResume` 调 `refreshIfStale()`（30 分钟节流在仓库里，关闭显示 / 无来源直接返回）；
  切到校园通知页签也会调一次。别再把触发挂回 `TodayScreen` 的 `LaunchedEffect(Unit)`——后台回来不重跑。
- **清缓存**：通知设置页「清除校园通知缓存」与 App 设置里的「清理缓存」（`AppCacheCleaner.clearFileCaches`）
  都调 `CampusNoticeRepository.clearBodyCache()`——只清 `bodyText/attachments/imageCount`，**保留条目与已读状态**；
  整表删掉会让基线后的条目全部变回未读。`bodyCacheBytes()` 算当前占用（UTF-8 字节），`clearBodyCache()`
  返回清掉的字节数；`AppCacheCleaner.measure` 把这份占用算进去、`Result.freedBytes` 报释放了多少。
- 标题搜索走 `FloatingSearch`（右下角悬浮搜索钮 → 点开向左展开成搜索栏，自动聚焦）；
  收起 = 栏尾「收起」/ 返回键 / 键盘搜索键（清焦点、收键盘）；收起保留关键词（按钮小圆点提示），
  切走页签自动收起；滚动列表只收键盘。别再改回列表顶部的常驻搜索框（2026-12-30 真机两轮反馈：
  常驻框点开后点外面不收、键盘一直顶着）。
- **改了 `htmlToText` 必须把 `CampusNoticeRules.BODY_PARSER_VERSION` +1**：仓库看到偏好
  `campus_notice_body_version` 落后就清掉缓存正文、下次展开重抓。不加版本号 = 用户手机上还是旧排版。
- 首次抓取基线按来源记账：`campus_notice_baselined_sources` 里没有的来源第一次抓到 → 整批按已读；
  集合为 null 时先把库里存量全部标已读再记下来。新加来源不会把旧通知变成未读角标。
- 外链走 `openCampusNoticeLink`（只放行 `*.juwp.edu.cn`），**不要**复用 `openAnnouncementLink`
  （那条只认 GitHub 仓库地址，点了会报「链接无法打开」）。
- 今日页提醒：`promotedAt` 同时只记一条；`CampusNoticeTodayRow` 按 `now - promotedAt < 24h`
  决定显示，过期自然消失，不写 `inbox_messages`、不进冷启动弹窗队列。
- 关闭「显示校园通知」= 不抓取 + 不计未读 + 不提醒 + 页签隐藏；未读按 0 算必须在
  `CampusNoticeSnapshot.unreadCount` 里做，别只在 UI 层藏角标。

## 验证

- 纯逻辑 / 真实 feed：`AnnouncementTest`（解析、排序、链接白名单、弹窗队列、37 个历史版本校验）。
- 仓库合并：`AnnouncementRepositoryTest`（首次基线 / 新公告未读 / 已读不回退 / IGNORE 保留正文 /
  升级新日志未读 / 弹窗队列 / 全部已读不删行）。
- 校园通知解析：`CampusNoticeRulesTest`（两个来源的列表 / 详情 / 实体解码 / 外链放行）。
- 校园通知仓库：`CampusNoticeRepositoryTest`（首抓基线 / 新来源基线 / 存量标已读 / 提醒唯一 /
  解析版本清缓存 / 正文与附件缓存 / 只拉标题来源不抓正文 / 保留期 / 节流 / 全部已读只清勾选来源）。
- 迁移链：`JuwMigrationChainTest`；v24 schema 已导出在 `app/schemas/…/24.json`。
- 改动后跑全量 `:app:testDebugUnitTest` 与 `:app:assembleDebug`（或发版时 assembleRelease）。
