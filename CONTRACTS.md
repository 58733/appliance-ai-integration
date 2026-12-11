# 接口与数据契约

本文件统一使用三类标注：**[已实现]** 代码已落地并编译通过；**[建议]** 设计约定，尚待对接；**[未验证]** 依赖上游/真机才能确认。不把建议写成已实现。

## 1. MCP 传输契约 [已实现]

- 方法：`initialize`、`notifications/initialized`、`tools/list`、`tools/call`（JSON-RPC 2.0）。
- 请求 `id`：单调递增整数，网关必须原样回显；不匹配视为畸形响应。
- 错误分层：
  - 传输失败（连接/5xx/429）→ 指数退避重试（默认 3 次，250ms 起）。
  - JSON-RPC `error` → `McpProtocolException.RpcError`，**不重试**（业务错误）。
  - 工具 `isError=true` → 原样返回 `McpToolResult`，**不重试**、不伪装成功。
- 握手：仅一次，并发调用合并（`initMutex`）。

## 2. 工具调用契约 [已实现]

`callTool(name, arguments, idempotencyKey)`：

| 维度 | 约定 |
|---|---|
| 字段 | `name` 工具名；`arguments` JSON 对象；`idempotencyKey` 业务意图键 |
| 状态 | 成功结果缓存；`isError` 结果不缓存 |
| 错误 | 同键不同载荷 → `IdempotencyConflict`，拒绝覆盖原业务效果 |
| 幂等 | 同键同载荷返回首次结果，不重复下发 |
| 权限 | 由上游 daemon 施加；本层不越权 |
| 生命周期 | 缓存上限 256 条，LRU 淘汰；`clearDedupe()` 可清空 |

## 3. 幂等契约（重点澄清）[已实现 + 建议]

**[已实现]** 同一业务意图重试只产生一次业务效果，通过 `idempotencyKey` + 载荷指纹实现。

**[澄清]** MCP 的帧 `id` 只是请求序号，**不是**业务幂等键。把不同工具调用塞进同一帧 id 不会、也不能保证业务幂等。

**[建议]** 幂等键生成规则：`{任务ID}:{动作}:{目标}`。例如 `t-42:launch:com.tiann.idroid`。不同动作必须用不同键。

**[建议]** 状态码是否完全相同属于另一个 API 约定：本层保证"业务效果唯一"，不承诺两次响应字节完全一致（例如首次返回 displayId=81、重放返回同一缓存对象则字节一致；但若未来改为服务端去重，可能返回 200/201 差异）。重复删除先 204 后 404 仍可保持幂等效果，不能据此判定非幂等。

## 4. 坐标契约 [已实现 + 未验证]

- 归一化坐标 `nx, ny ∈ [0,1]`，来自 OCR；与分辨率无关。
- 像素坐标 `(px, py)`，由 `CoordinateMapper.toPixels()` 产出；越界抛异常。
- `[未验证]` iDroid 显示区域 insets（刘海/边距）的实际数值：默认 0，需真机测量后注入。

## 5. 会话状态机契约 [已实现]

- 状态：`IDLE / STARTING / AI_DRIVING / USER_TAKEOVER / AWAITING_USER_INPUT / STOPPING / ERROR`。
- 控制权：`NONE / AI / USER`，与会话存活正交。
- 合法迁移集中在 `SessionTransitions`，非法迁移抛 `IllegalSessionTransition`。
- 关键不变量：
  - `USER_TAKEOVER` 时 `aiMayDrive=false`，任何 AI 输入调用抛异常。
  - `USER_TAKEOVER → AI_DRIVING` 必须显式 `handBack()`，不得自动。
  - `start()` 对已有会话幂等；`STOPPING → STARTING` 非法（须先归 IDLE）。

## 6. 数据设计

- **唯一性**：`idempotencyKey` 在去重表内唯一（内存级，进程重启后清空——**[建议]** 若需跨重启幂等，应把去重表持久化到本地存储，并以 `key + 载荷指纹` 建唯一索引）。
- **事务边界**：会话状态变更在 `DisplaySession.mutex` 临界区内完成；MCP 调用与状态更新**不在同一事务**——**[未验证]** 若建屏成功但状态更新前进程崩溃，会产生"屏已建但会话显示 IDLE"的不一致。需真机验证是否需要补偿逻辑。
- **生命周期**：虚拟屏随 daemon 进程消亡（上游设计），本层 `stop()` 显式销毁；不保证跨进程持久。
- **[事实]** 虚拟屏上的软键盘被上游隐藏（`display_ime_policy=hide`），以免抢主屏输入法。文本通过 `vdisplay_input{text}` 注入，不走 IME。

## 7. 权限契约

| 后端 | 获取方式 | 门槛 | 探测方法 |
|---|---|---|---|
| ADB | 无线调试配对 / dsh-go-plugin-adb | `com.android.shell` 具备 `ADD_TRUSTED_DISPLAY` | `GatewayProbeBackend.probe()` 实际建屏 |
| Shizuku | 用户一次性授权 | Shizuku 已运行 | OpenCyvis 标准模式同款流程 |
| Root | **不使用** | — | 硬约束禁止 |

**[事实]** `dumpsys package com.android.shell \| grep "ADD_TRUSTED_DISPLAY: granted=true"` 有输出才可用；部分 Pixel / Android 15 不满足。本工程脚本 `scripts/device-preflight.sh` 会真实执行该检查。

## 8. UI 契约 [已实现]

- 所有补齐控件来自 Glasmio 0.1.6：`GlasmioTheme`（含 typography/colors）、`GlasmioButton`、`GlasmioSwitch`、`GlasmioSlider`、`GlasmioListRow`、`GlasmioAlertDialog`、`GlasmioBottomSheet`。
- `GlasmioBackdropHost` 的 `sampledContent` 与 `overlayContent` 分离；玻璃控件只能放 `overlayContent`。
- `[事实]` glasmio-glass 自带 Backdrop 渲染，无需 Kyant Backdrop。
- **[未实现]** 对 Fluxhub 内部具体 Composable 的"替换"（改其 .kt 调用点）与"不改源码"冲突，见 D-02。本层提供可直接调用的苹果风控件，接线由使用者决策。
