# 任务书与上游事实逐条对照

分类：**[事实]** 已由仓库/源码/命令验证；**[假设]** 未经证实但合理；**[建议]** 行动方案；**[未验证]** 需真机或后续确认。本表不在正文里把建议伪装成事实。

## 一、环境与构建

| # | 任务书 | 核查 | 分类 |
|---|---|---|---|
| 1 | 检查环境是否支持构建原生 APK | 初始 JDK 20、无 SDK；已补装 JDK 21 + SDK 36；`:integration:compileDebugKotlin` **真实通过**。但架构 x86_64，无 arm64 真机 | [事实] |
| 2 | 令牌能否调用 | fine-grained PAT 登录为 `58733`（User），可列出 4 个自有仓库；创建仓库权限待推送时验证 | [事实] |

## 二、五个项目

| # | 任务书 | 核查 | 分类 |
|---|---|---|---|
| 3 | Fluxhub clone 地址二选一 | `henryz78/Fluxhub` 与 `HenryZ-0302/Fluxhub` 均可达，HEAD 同为 `ab3ccc6` | [事实] |
| 4 | Fluxhub 已内置 MCP 客户端 | 全仓 Kotlin 无 MCP；`ChatApiClient` 为 OpenAI 兼容 SSE；README 标题写"MCP 集成"但无代码支撑 | [事实] |
| 5 | Fluxhub 是纯 Kotlin + Compose、iOS 26 Liquid Glass | 属实；技术栈同时含 Material 3、Kyant Backdrop | [事实] |
| 6 | Glasmio 版本 0.1.4 | Maven Central 有 0.1.0–0.1.6；README 当前为 0.1.6；group `io.github.neoruaa.glasmio` | [事实] |
| 7 | glasmio-glass 自带 Backdrop、不需 Kyant Backdrop | README 属实 | [事实] |
| 8 | Glasmio 六个模块 | core/glass/ui/scaffold/preference/icons，属实 | [事实] |
| 9 | dsh 仓库 JMINN0/dsh-go-second-screen | 404；实际 `wj5403293/dsh-go-second-screen`（1 star）；JMINN0 名下是 ai-background-screen / android-adb-direct / awesome-dsh-plugin | [事实] |
| 10 | dsh 有 49 个 MCP 工具 | `tool-spec.js`：screen 35 + web 10 = 45 个定义；stdio server 的 ACTION_MAP 只桥接约 17 个 + screen_modes；隐藏 2 个流工具。49 无法复现 | [事实] |
| 11 | dsh 是成熟底座 | README 自述"实验性 v0.1.0，暂不推荐普通用户使用"；有 56 条 LIMITS | [事实] |
| 12 | dsh 需 ADD_TRUSTED_DISPLAY，Pixel/Android 15 部分不满足 | README 与命令均证实 | [事实] |
| 13 | OpenCyvis 免 Root、ADB/Shizuku 后端、后台虚拟屏、旁观接管、飞书/Telegram 远控 | README 全部证实；Apache 2.0；v2.0 | [事实] |
| 14 | iDroid 普通 APK 跑未修改 iOS、免 Root/刷机/模拟 | README 证实；arm64 + LSE atomics、Linux 5.13+、8GB RAM、50GB 存储；GPL-3.0-or-later | [事实] |
| 15 | iDroid 支持滑动解锁、输入密码 | README 明确 "there is no lock screen yet"；密码输入无支持说明 | [事实：与任务书冲突] |
| 16 | iDroid 支持主屏滑动、打开 App、边缘手势、控制中心 | 边缘手势 Home/Control Center 属实；但 KNOWN-ISSUES：Settings 冻结、部分 App 无网络、Android 导航手势干扰 iOS 手势(#87)；"打开 App"在早期提交说明为已知缺口 | [事实：部分支持，部分未验证] |
| 17 | iDroid 显示/输入可用标准 VirtualDisplay/Input 注入 | README：图像走 TCP panel link（`kernel/hostlink.h`），触控/按钮以 HID events 回传。**不是** Android View 输入链路 | [事实：与技术假设冲突] |
| 18 | 账号登录前后台同步 | OpenCyvis 虚拟屏与主屏同一用户空间/数据目录时通常共享登录态，但非其专门实现；需按 App 逐一验证 | [假设 + 未验证] |

## 三、硬约束内部矛盾

| # | 矛盾 | 处理 |
|---|---|---|
| 19 | 硬约束 1"不得修改任何源码" vs §3.1"在 Fluxhub build.gradle 加依赖、替换其控件" | 依赖注入可无侵入实现（Init Script）；控件替换必须改 .kt，默认不做，列为 D-02 决策点 |
| 20 | 硬约束 5"AI 界面必须是真实 iDroid" vs 硬约束 7"必须覆盖解锁/密码" | iDroid 无锁屏 → 两条无法同时满足；本项目选择忠于硬约束 5，把 7 的相关项标 blocked |
| 21 | 硬约束 2 只允许"标准 VirtualDisplay/Input 注入" vs iDroid 用 TCP+HID | 标准注入作用于 Android 层；能否穿透到 iOS 未验证。若不能穿透，硬约束 7 的深层交互无法达成 |

## 四、登录/账号同步的补充输入（任务书提及）

| # | 项目 | 核查 | 分类 |
|---|---|---|---|
| 22 | NeoAgent 连接账号 + 操作设备 | 任务书给出仓库 `NeoLabs-Systems/NeoAgent`，本轮未逐项核查其账号模型 | [未验证] |
| 23 | Open-AutoGLM 敏感操作确认/人工接管 | 任务书称其内置；本轮未核查其源码 | [未验证] |

> 以上两项作为"先看再决定"的输入保留，不作为本工程已实现能力。

## 五、结论

任务描述的愿景在**当前上游版本下不可完整交付**，主要阻塞：Fluxhub 无 MCP 客户端（需本工程补执行面）、iDroid 无锁屏/密码（硬约束 7 部分 blocked）、iDroid 输入通道不同链路（穿透未验证）、dsh MCP 工具数与传输与描述不符（需桥接）。本工程交付的是**诚实的集成骨架 + 可编译胶水库 + 完整契约**，并把每个阻塞点写成可验证项（`RISKS.md`）。
