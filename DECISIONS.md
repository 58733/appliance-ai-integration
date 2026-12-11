# 关键决策（ADR）

每条决策包含：背景、决定、理由、失效条件、迁移路径。区分"给定事实"与"建议"。

## D-01：集成层做成独立 library，而非合并五个仓库

- **背景**：硬约束 1/3 禁止改源码、禁止拷贝合并成新仓库。
- **决定**：新建 `integration` 库，五个上游以 submodule + Maven + 运行时组合接入。
- **理由**：唯一同时满足两条硬约束的方式。Flowhub/iDroid/OpenCyvis 都是独立 `application` 模块，技术上无法在保持"不改源码"下编进同一 APK。
- **失效条件**：若用户放宽约束 1（允许改 Fluxhub 源码），可直接把集成代码写进 Fluxhub 模块，省掉 Init Script。
- **迁移路径**：把 `integration/` 的源码目录并入 Fluxhub `app/src/main`，删除 Init Script 即可。

## D-02：不替换 Fluxhub 内部控件调用点（与硬约束 4 的冲突）

- **背景**：任务书 §3.1 要求"用 Glasmio Composable 替换 Fluxhub 中不够像 iOS 的控件"，这与硬约束 1"不得修改 Fluxhub 任何源码"**直接矛盾**——替换调用点必然修改 .kt 文件。
- **决定**：默认取路径 (b)：Fluxhub 保持其原生 iOS 26 Liquid Glass（本就达标），集成层提供苹果风补齐控件，Glasmio 依赖由 Init Script 注入 classpath；**不**文本替换 Fluxhub 源码。
- **理由**：优先满足不可妥协的硬约束 1；且 Fluxhub 原生界面已是 iOS 风格，混搭风险低。
- **失效条件**：若用户书面确认允许改 Fluxhub 源码，则切换到路径 (a)：新增 source set 覆盖。
- **迁移路径**：`build-logic/fluxhub-bridge.init.gradle.kts` 已预留 `includeIntegrationBuild` 开关，可在不重写构建逻辑的前提下切换。
- **事实校正**：Fluxhub README 技术栈写的是 Material 3 + Kyant Backdrop，界面风格是 iOS 26 Liquid Glass；"iOS 26 风格属实、Material 设计系统在列"两者并存，不能据此断言它没有 Material 混搭，也不能断言它一定混搭——需真机截图确认。

## D-03：MCP 走 stdio→HTTP 桥接，不在 Android 内起 Node

- **背景**：dsh MCP server 是 `node .../mcp-server.mjs`（stdio）；Android 应用进程无法直接 fork Node。
- **决定**：`McpTransport` 抽象 + 默认 `HttpJsonRpcTransport`，桥接网关由部署侧提供。
- **理由**：解耦传输与协议；保留替换为其他传输的注入点。
- **失效条件**：若 dsh 上游未来提供原生 Android MCP 端点，可弃用桥接。
- **迁移路径**：实现新的 `McpTransport` 并替换注入，无需改客户端与网关层。

## D-04：不引入第三方 MCP SDK

- **背景**：需要 JSON-RPC 2.0 的最小子集。
- **决定**：自研 `McpModels` DTO（kotlinx.serialization）。
- **理由**：只用到 4 个方法，SDK 会带来体积和方法数负担；DTO 可独立演进。
- **失效条件**：若需 OAuth/采样/roots 等高级能力，SDK 更划算。
- **迁移路径**：以 DTO 为边界替换，上层 API 不变。

## D-05：会话把"控制权"与"会话存活"建模为正交

- **背景**：用户"随时切入、随时交还"要求不丢失 iOS 状态。
- **决定**：`SessionPhase` × `Controller` 两维度；接管不销毁虚拟屏。
- **理由**：若把接管建模为重建会话，会丢失 iDroid 内 iOS 运行态，违反需求。
- **失效条件**：若上游虚拟屏无法在用户接管期间保持（例如 focus 抢占导致 iOS 暂停），需重新评估。
- **迁移路径**：状态机集中定义，改迁移表即可。

## D-06：幂等键对应业务意图，而非 MCP 帧 id

- **背景**：需要"同一任务重试不重复操作 iOS"。
- **决定**：`idempotencyKey` 由业务生成；帧 id 仅做序号。
- **理由**：不同唯一键上的唯一约束无法识别同一业务意图（遵从业界通例）。
- **失效条件**：无。这是正确性要求。
- **迁移路径**：无。若需跨进程/重启幂等，按 CONTRACTS §6 持久化去重表。

## D-07：权限探测以"能否真正建屏"为准，不读系统属性猜测

- **背景**：`ADD_TRUSTED_DISPLAY` 等门槛在不同机型表现不一。
- **决定**：`GatewayProbeBackend` 实际调用 `vdisplay_start`/`status` 判定。
- **理由**：行为探测比属性推断可靠；与 OpenCyvis 的 `PrivilegeBackend` 思路一致。
- **失效条件**：若建屏有副作用（产生残留屏），需在探测后清理。
- **迁移路径**：增加 `probe` 后 `stopDisplay` 的清理调用。
