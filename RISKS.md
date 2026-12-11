# 风险、未验证项与 Blocked 项

分类：
- **[已验证]** 有实际执行/源码证据。
- **[未验证]** 需真机或额外实验才能判定；不写成"不存在问题"。
- **[Blocked]** 上游明确不支持，当前无法交付。
- **[建议]** 缓解措施。

## R-01 iDroid 无锁屏与密码输入 [Blocked]

- 证据：README "there is no lock screen yet"；密码输入无支持说明。
- 影响：硬约束 7 的"滑动解锁、输入密码"无法达成。
- **[建议]** 把这两项从必验项降级为"上游 roadmap 项"，跟踪 iDroid release；在 UI 契约里标注不可用（`PreflightReport.idroidLockScreenAvailable=false`）。
- 失效条件：若 iDroid 后续版本加入锁屏，需重新验证并重开该能力。

## R-02 AI 输入穿透到 iOS [未验证]

- 事实：dsh 的 `vdisplay_input` 注入到 Android 虚拟屏；iDroid 触控经 HID 回传 ikernel。两者链路不同。
- 问题：虚拟屏上的 MotionEvent 是否会被 iDroid View 接收并转成 iOS 触控？无现成实现。
- **[建议]** 真机最小实验：在虚拟屏启动 iDroid → `vdisplay_shot` 看画面 → `vdisplay_input tap` 观察 iOS 是否响应。通过后再谈自动化。
- 影响：若不通过，整个"AI 操作真实 iOS"的核心目标需重新设计（可能需要 iDroid 侧适配，违反硬约束 1）。

## R-03 iDroid 显示区域 insets [未验证]

- 事实：iDroid 全屏显示含 dynamic island 裁切；虚拟屏截图坐标系可能含边距。
- 影响：坐标映射偏移，点击错位。
- **[建议]** `CoordinateMapper.insets` 默认 0；真机截图测量后注入实际值。

## R-04 swipe 参数结构 [未验证]

- 事实：`ScreenToolGateway.input(SWIPE)` 目前把终点写入 `text` 字段。
- 风险：上游可能要求显式起点/终点分离字段。
- **[建议]** 真机对照 `tool-spec.js` 的 `vdisplay_input` 参数结构修正；已在本文件与代码中标注。

## R-05 ADD_TRUSTED_DISPLAY 门槛 [已验证为硬门槛，本机未验证设备]

- 证据：dsh README 与 `scripts/device-preflight.sh` 命令。
- 影响：不满足则整条 dsh 路径不可用。
- **[建议]** 先跑 preflight；不满足则改用 OpenCyvis 的 Shizuku/ADB 后端（需重新适配 MCP 层，列为 PLAN M5）。

## R-06 Fluxhub 无 MCP 客户端 [已验证]

- 影响：需本工程提供执行面，且需在 Fluxhub 聊天层新增调用入口。
- **[建议]** 由使用者确认是否接受最小接线改动；否则聊天与执行面无法打通。

## R-07 建屏成功但状态更新崩溃 [未验证]

- 事实：MCP 调用与会话状态更新不在同一事务。
- 影响：进程崩溃后可能"屏已建、会话显示 IDLE"。
- **[建议]** 真机注入崩溃测试；必要时把会话状态持久化，并用 `vdisplay_status` 做启动对账。

## R-08 上游许可证合规 [已验证清单，需法务确认]

- Fluxhub GPL-3.0、iDroid GPL-3.0-or-later、Glasmio Apache-2.0、OpenCyvis Apache-2.0、dsh MIT + scrcpy-server.jar Apache-2.0。
- 影响：分发产物需同时披露各许可证；GPL 项目的商标条款（iDroid 名称/图标）需注意。
- **[建议]** 分发前做许可证矩阵审查。

## R-09 stdio→HTTP 桥接网关 [未实现]

- 事实：本工程定义了 HTTP 契约，但桥接网关实现不在交付范围。
- **[建议]** PLAN M2 实现；可用 Node 读 stdin/stdout 并转发到 HTTP，或反向代理到 daemon `/cmd`。

## R-10 web 包工具不可经该 MCP 调用 [已验证]

- 证据：`mcp-server.mjs` 的 ACTION_MAP 不含 web_*。
- **[建议]** 若需网页控制，另接 CDP 链路；不在本次范围。

## 已验证通过的项（对照）

- `:integration:assembleDebug` 编译成功（JDK 21 + SDK 37.1 + Gradle 9.4.1），产出 `integration-debug.aar`（198 KB）。
- 两个 Fluxhub clone 地址均可达、同 HEAD。
- Maven Central 上 Glasmio 0.1.4/0.1.5/0.1.6 均可解析；0.1.6 AAR HTTP 200。
- 令牌有效（登录 `58733`）。
