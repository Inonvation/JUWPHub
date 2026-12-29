# JUWPHub · AI 编码提示词包

按阶段复制对应块到 Cursor / Claude Code / 本体 MiMo 等工具。

> **阶段状态**：P0–P5b 已完成，提示词归档到 `docs/archive/prompts-p0-p5b.md`（本地，不入库）；P6 打磨进行中（见 `design/05-meta.md` §6 里程碑）。
> 下方只列仍有效的 P6 与专题块；已完成的阶段不要照着重做。

**阅读纪律**：不要通读 `DESIGN.md`。先看 `AGENTS.md` 的「怎么用这份文件」路由表，
按任务去读 `.agents/rules/` 下的对应主题文件，再读 `DESIGN.md` 的相关章节。
历史实现记录在 `docs/devlog.md`（仅本地）。

通用粘贴头（每次新会话建议带上）：

```text
项目：JUWPHub（江西水利电力大学课表 App）
根目录：F:\JUWP-schedule
必读：AGENTS.md（含工程实况与任务路由表）→ 按路由表读 .agents/rules/ 的对应主题文件
      → DESIGN.md 只读与任务相关的章节
技术栈：Kotlin + Jetpack Compose + Material3，单模块 :app
硬约束：
1) 路线 D：全新 Compose，不 fork 拾光仓库
2) 不重造轮子：图标 HugeIcons；能用官方/主流库就不要自研
3) 课表 JSON 字段对齐拾光互通模型（见 DESIGN.md 4.3）
4) 胖乖 API 以本地 F:\light-life-v3.0 为准；只做每日签到，不绕过广告/验证码/付费
5) 改导航或课表领域模型：写代码 → 编译/装机 → 最后同步 DESIGN.md 对应章节
6) 改完代码要能说明如何在 Android Studio 跑起来
7) 配色默认晴空蓝；界面颜色只从 MaterialTheme.colorScheme 取，禁止写死品牌色/十六进制
```

---

## P6 · 打磨

```text
按 DESIGN 做发布前打磨：
1. 明暗主题与动态色
2. 空态/加载/错误三态统一组件
3. 课表网格无障碍 contentDescription
4. ProGuard：Retrofit/OkHttp/Moshi 或 kotlinx-serialization keep
5. 版本号、关于页、免责声明
6. 列出建议真机测试清单（小米/华为/OPPO 各一）
```

---

## 专题提示词：只写教务 JS 适配（可选支线）

若你其实更想走「官方拾光 + 私有适配」而不是路线 D，可用：

```text
按拾光 wiki「如何适配教务v2」，为江西水利电力大学写 cust.js：
- 使用 window.shiguangBridgePromise 完成弹窗、saveImportedCourses、saveCourseConfig
- 兼容 CourseJsonModel / TimeSlotJsonModel
- 参考 shiguang_warehouse 结构准备 adapters.yaml 字段
- 先在 shiguang_Tester 浏览器环境可测
```

---

## 提示词使用纪律

1. 一次只执行一个阶段，做完再进下一阶段。  
2. 改架构前先改 `DESIGN.md`，禁止只在对话里改方案。  
3. 出现“为了跑通”而注释掉报错、绕过校验、写死 token 的代码：直接打回。  
4. 新依赖必须说明为什么现有依赖不够。  
5. 大 diff 前先列文件清单和风险点。

---

## 常用话术（你自己可改）

- 「先读 DESIGN.md 再动手，只做 P2，不要提前写胖乖。」  
- 「图标用 hugeicons，先查名。」  
- 「这个接口调用顺序以 F:\light-life-v3.0 的 DeviceApi + AppRepository 为准。」  
- 「教务 URL 我还没给你，只做 ManualImporter。」  
- 「输出：改动文件列表、如何构建、如何验证、已知风险。」
