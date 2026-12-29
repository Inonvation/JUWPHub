<p align="center">
  <img src="assets/icon.png" width="120" alt="JUWPHub 应用图标">
</p>

<h1 align="center">JUWPHub</h1>

<p align="center">
  江西水利电力大学校园生活 App —— 从教务一键导入课表，查询成绩与考试安排；顺手把学生每天要开的那些应用、网页和小程序收进一个应用里。免费、无广告、无内购。
</p>

<p align="center">
  <a href="https://github.com/Inonvation/JUWPHub/releases/latest"><img src="https://img.shields.io/github/v/release/Inonvation/JUWPHub" alt="Latest Release"></a>
  <a href="#-下载与安装"><img src="https://img.shields.io/badge/Android-12.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 12.0+"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-blue.svg" alt="License: GPLv3"></a>
</p>

<p align="center">
  <a href="screenshots/today.jpg"><img src="screenshots/today.jpg" width="32%" alt="今日页：正在上的课、作业与收件箱"></a>
  <a href="screenshots/week.jpg"><img src="screenshots/week.jpg" width="32%" alt="课表页：一周课程网格"></a>
  <a href="screenshots/drawer.jpg"><img src="screenshots/drawer.jpg" width="32%" alt="左侧栏：身份、校园卡余额、生活与江水生活入口"></a>
  <br>
  <sub>今日 · 课表 · 左侧栏 —— 截图数据为示例，非真实账号</sub>
</p>

> **非学校官方应用**，学生自用学习项目，详见文末[免责声明](#-免责声明)。

> [!IMPORTANT]
> **JUWPHub 永远免费开源。** 如果你是在任何地方「花钱买到」的，说明你被骗了，请立即退款。任何收费版本均为二次打包的诈骗版本，与本项目无关。

## ✨ 功能一览

- **课表** — 教务一键导入（理论课 / 实验课）、教材、调课检测、上课提醒、桌面小组件、日历同步
- **成绩 · 考试 · 学业** — 成绩与绩点、出分 / 考试提醒、培养方案、实习基地、盖章成绩单
- **问渠 · 志愿服务** — 志愿活动报名与取消、总工时与班级工时、新活动提醒、抢活动蹲点
- **一卡通** — 余额与充值、付款码、消费流水、寝室电费
- **胖乖生活** — 扫码取开水、余额、账单、充值
- **趣智校园** — 蓝牙开热水、余额、账单、充值
- **快趣出行** — 地图找车、扫码开锁、免费时长提醒
- **U净** — 扫码下单、支付宝支付、完成提醒
- **生活** — 取快递、图片水印 / 长图拼接 / 菜鸟批量查；天气在今日页顶栏
- **教务** — 校历、选课、教学日历、请假、宿舍报修、学生评教
- **其他** — 笔记与作业、收件箱、AI 调课、公告与版本日志、数据备份

## 📥 下载与安装

从 **[Releases](https://github.com/Inonvation/JUWPHub/releases/latest)** 下载最新正式包（`JUWPHub-<版本号>.apk`），Android 12 及以上可用，约 18 MB。

## 🔒 数据与隐私

- JUWPHub 不设独立账号。学校登录凭证由 Android Keystore 加密保护，并排除云备份。
- 开启本机 MCP 后，持有令牌的本机客户端可以读取已授权的数据。**经过敏感信息拦截后，客户端仍可能把课表、考试或成绩等明细发给模型服务商。**
- 保存凭证只为登录过期时自动续登，随时可在左侧栏「账号与登录」退出并清除。

## 本机 MCP

1. 在 JUWPHub 里导入课表或同步需要的数据。调试版和正式版的数据相互独立。
2. 打开「设置 → 数据与权限 → 本机 MCP」，检查查询权限，再打开「允许本机查询」。服务默认关闭，默认只勾选课表和考试。
3. 在**同一部手机**的 MCP 客户端添加 HTTP（Streamable HTTP）服务，粘贴设置页「复制服务地址」得到的地址。客户端要求认证时，让每个请求带请求头 `Authorization: Bearer <令牌>`：有 Bearer 令牌栏的直接填「复制令牌」得到的原值（不加 `Bearer `）；只有自定义请求头的，名称填 `Authorization`、值填 `Bearer <令牌>`（`Bearer` 后一个空格）。OAuth 设置留空，本服务不支持 OAuth。不要把令牌发进聊天。
4. 刷新工具。可以问「明天有哪些课，几点开始？」或「下一场考试在哪儿？」。工具只读手机缓存，需要更新时请回到 JUWPHub 同步。

默认地址为 `http://127.0.0.1:8767/mcp`。停止服务后可修改首选端口（1024 到 65535）。端口被占用时，系统会为本次运行分配可用端口。**以启动后显示的实际地址为准**，变化时请先更新客户端再连接。两个版本同时使用时建议设置不同的首选端口。电脑上的 `127.0.0.1` 指向电脑自身。

### 工具和披露范围

| 工具 | 可选参数 | 授权后客户端能收到什么 |
|---|---|---|
| `get_schedule` | `date`（YYYY-MM-DD）、`days`（1 到 7），默认今天一天 | 当前课表的日期、周次、停课状态、课名、类型、教师、教室、节次与起止时间，含实验和调休。合并到课表的考试仍需单独授权。 |
| `get_exams` | `upcomingOnly`，默认 `false` | 最近一次同步的学期、科目、日期、起止时间、状态、校区、考场及已知的授课教师和座位。按时间升序，默认含已结束场次。 |
| `get_scores` | `term`（如 `2025-2026-2`），省略或留空取最近有记录的学期。另有 `summaryOnly`，默认 `false` | 默认返回该学期全部课程的名称、学分、已有的属性与类别、成绩、绩点，以及学期汇总。待评教课程只显示基本信息和锁定提示。 |
| `get_academic_progress` | 无 | 按课程体系统计要求、已修、在修及剩余学分，以及各组名称、要求、已修和剩余学分。无数据时不估算。 |

- 结果注明本地来源、手机当天日期，已知时带检查日期或导入日期。时间按手机本地时间解释。考试的 `timeZone` 标明时区，状态有 `upcoming`、`ongoing`、`finished`、`unknown`。传 `{"upcomingOnly":true}` 只返回能确认尚未开始的场次，第一场就是下一场。教师指授课教师。未同步、同步后无考试、没有未开始的考试分别提示。
- 成绩 `score` 以字符串保留数字或等级。汇总包含未锁定门数 `count`、锁定门数 `lockedCount`、修得学分 `totalCredits`、加权均分 `weightedAverage`、加权绩点 `weightedGPA`。两项平均值沿用应用的任选课设置（`includeFreeElectives`），没有可计算的数据时为 `null`。仅问绩点时客户端可传 `{"summaryOnly":true}`，此时省略各科明细。指定学期无记录时列出可查学期。
- 查询不做课程关键词匹配。只问一门课也可能把整学期成绩交给客户端。**仅汇总是调用选项，不能限制已获成绩权限的客户端再次请求明细。**

### 隐私和连接故障

工具按固定字段输出，排除学生个人资料、账号凭证、备注、课程编号、原始快照与数据库记录。课名、地点等文本中命中已知学生姓名、学号、班级或常见敏感格式（手机号、邮箱、登录令牌等）时，该字段显示为 `[已隐藏]`。规则可能误判或漏判。**课名、教师、地点、座位、成绩等授权明细仍可能由客户端发送给模型服务商。**

更改权限后请在客户端刷新工具。重置令牌后需要重新填写。可在设置页或服务通知中停止查询。进程退出或重启手机后需要手动开启。退出教务账号会停止服务并撤销令牌。停止服务无法撤回已发出的数据。设置页「记录」只在内存保留本次运行最近 10 次请求的时刻、名称与成败（工具调用、刷新工具、握手、认证失败），不存参数和返回内容；停服务、重置令牌或退出登录后清空。

- 仅支持 `POST /mcp`，请求使用 `application/json` 和 `Content-Length`，正文上限 64 KiB（65536 字节）。每次请求后关闭连接（`Connection: close`）。
- 无法连接时先检查服务是否运行、地址是否更新。HTTP 401 请检查 Bearer 令牌，403 请检查 Host 和 Origin（地址里的主机写 `127.0.0.1` 或 `localhost`，不要带 Origin 头），405 请使用 POST，413 请缩小请求。JSON-RPC `-32602` 请根据错误消息检查工具权限或参数。客户端可能只展示通用失败提示。

## 🛠 开发

环境：JDK 21 · Android SDK 37.1 · Gradle Wrapper 9.6.0（随仓库配置，minSdk 31 / targetSdk 36）。
命令行跑 Gradle 前先把 `JAVA_HOME` 指向 JDK 21（Android Studio 自带的 JBR 即可；JDK 17 能编译，但单测会报 `UnsupportedClassVersionError`）。

```bash
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug   # 单测 + Debug 包
./gradlew.bat :app:assembleRelease                        # R8 + 签名
```

架构、教务解析、WebView 导入与换校适配见 **[DEVELOPER.md](DEVELOPER.md)**；爬虫脚本见 **[scripts/README.md](scripts/README.md)**。

## 🏫 换学校适配

> [!NOTE]
> 只适配江西水利电力大学，**暂无适配其他学校的计划**。想给自己学校做定制版可以 fork，按 [DEVELOPER.md](DEVELOPER.md) 的「换一所学校：适配指南」替换教务地址、页面结构与品牌信息即可。

## 🙏 参考与致谢

- [kqcx-bikemap](https://github.com/dlkz/kqcx-bikemap) — 快趣出行车辆部分接口
- [拾光课程表](https://github.com/XingHeYuZhuan/shiguangschedule) — 课表 JSON 互通格式
- [light-life](https://github.com/Inonvation/light-life) — 胖乖生活（开水）协议
- [linyu](https://github.com/yehu-imei/linyu) — 趣智校园部分接口
- [quzhi-lite](https://github.com/wzk-chi/quzhi-lite) — 趣智校园部分接口
- 等

## ⚠️ 免责声明

> [!WARNING]
> 本项目为学生自用学习项目，**非学校官方应用**，与江西水利电力大学无任何隶属或合作关系。
>
> - 登录教务、调用胖乖生活、趣智校园、快趣出行、U净与校园卡等接口，均**模拟正常客户端操作**；账号与接口存在变更风险，**使用后果自负**。
> - 校园卡付款码**等同现金**：**仅限本人使用**，勿截图或分享，泄露可能被盗刷；由此造成的损失**开发者不负责**。
> - **严禁**绕过付费、伪造官方身份、以 JUWPHub 名义售卖本软件及其脚本、攻击学校网站、爬取售卖敏感数据、逆向学校系统；积分任务仅限本人账号，平台规则与账号风险自担。
> - 项目**仅供学习交流**，请于下载后 **24 小时内删除**，**请勿用于任何商业用途**；因不正当使用造成的损失**开发者不负责**，**使用本应用造成的任何后果由使用者自行承担**。如有侵权，请联系删除。

问题、建议或想新增功能，欢迎提 [Issue](https://github.com/Inonvation/JUWPHub/issues)。

## 📄 License

Copyright (C) 2026 Inonvation。本项目以 [GPL-3.0](LICENSE) 发布。

你可以自由使用、修改、分发；分发修改版或衍生作品时，必须同样以 GPL-3.0 开放源码。

第三方组件声明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。仿 iOS 主题使用 Glasmio（Apache-2.0）与 Capsule（Apache-2.0），许可证文本在 `third_party/`。
