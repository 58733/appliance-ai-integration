# 实施顺序与里程碑

每个里程碑都带**验证方法**，不用"完成"字样代替证据。顺序遵循依赖：先验证硬门槛，再补执行面，最后谈 UI 接管。

## M0 环境与事实冻结 [已完成]

- 动作：核查五个上游、锁定 commit、搭建 JDK21 + SDK36/37.1。
- 验证：`./scripts/build-integration.sh` 编译通过；`GAP-ANALYSIS.md` 记录全部差异。
- 状态：`:integration:assembleDebug` BUILD SUCCESSFUL（2026-12-11），产出 `integration-debug.aar`。

## M1 真机硬门槛验证 [阻塞后续，最高优先]

- 动作：在 arm64 真机跑 `./scripts/device-preflight.sh`。
- 验证：
  - `ADD_TRUSTED_DISPLAY: granted=true` 有输出；
  - ABI=arm64-v8a、内核 ≥5.13（或 5.10+PAC）、内存 ≥8GB、空闲 ≥50GB；
  - 已安装 iDroid release APK。
- 通过标准：script 输出无 FAIL。
- 若不通过：停止，先换设备或改后端（R-05）。

## M2 MCP 桥接与工具打通 [未开始]

- 动作：实现 stdio→HTTP 桥接网关；联调 `initialize`/`tools/list`/`tools/call`。
- 验证：`listTools()` 返回的工具名与 `config/mcp-servers.json` 的 `exposedToolsVerified` 一致；`vdisplay_status` 能回包。
- 交付：桥接网关部署说明（当前工程只含契约，不含网关实现）。

## M3 输入穿透最小实验 [未开始，关键决策点]

- 动作：虚拟屏启动 iDroid → 截图 → 注入 tap → 观察 iOS 响应。
- 验证：`vdisplay_shot` 能看到真实 iOS 主屏；tap 后 iDroid 内图标有反馈。
- 通过标准：R-02 关闭。若失败：重新评估整体方案（可能需放宽硬约束 1 让 iDroid 侧适配）。

## M4 会话与接管契约落地 [代码已就绪，待接线]

- 动作：把 `TaskOrchestrator` / `DisplaySession` / `TakeoverBar` 接到 Fluxhub 的新入口。
- 验证：接管时 `aiMayDrive=false`，AI 注入被拒绝；交还后恢复；会话不重建。
- 前置：M3 通过；用户确认是否允许在 Fluxhub 增入口（R-06）。

## M5 后端替换（可选）[未开始]

- 动作：若 M1 的 ADD_TRUSTED_DISPLAY 不满足，改用 OpenCyvis Shizuku/ADB 后端。
- 验证：`GatewayProbeBackend` 换成对应实现后，`probe()` 能建屏。
- 注意：需重新对齐 MCP 工具语义（OpenCyvis 不是 MCP server）。

## M6 苹果风 UI 与接管体验 [部分就绪]

- 动作：用 Glasmio 补齐聊天界面的开关/滑块/Sheet/警报/列表行；悬浮窗实时流。
- 验证：真机截图比对 iOS 27 风格；无 Material 按钮混搭（`TakeoverBar` 已达标）。
- 前置：D-02 决策确认（是否改 Fluxhub UI 源码）。

## M7 锁屏/密码能力 [Blocked]

- 动作：跟踪 iDroid 上游是否加入锁屏；若加入，重开 R-01。
- 当前不可交付，不得在验收里列为已实现。

## 验收清单（可勾选的证据项）

- [x] 集成库编译通过（本机，2026-12-11）
- [ ] 真机 preflight 无 FAIL
- [ ] MCP `tools/list` 返回与契约一致
- [ ] iDroid 真实 iOS 画面出现在虚拟屏截图
- [ ] AI tap/swipe 在 iOS 内有可观察响应
- [ ] 用户接管期间 AI 注入被拒
- [ ] 交还后 iOS 状态未丢失
- [ ] 许可证矩阵审查通过

> 未勾选的项不计为完成；本文件不以"预计可"替代实测。
