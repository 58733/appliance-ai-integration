# 架构说明

## 1. 架构风格与边界

本工程是**编排层（orchestration layer）**，不是单体应用。五个上游各司其职，通过定义良好的接缝组合：

```
┌─────────────────────────────────────────────────────────────────────┐
│  用户可见层（Android 主屏，不被抢占）                                  │
│  ┌───────────────────────────────────────────────────────────────┐  │
│  │ Fluxhub（iOS 26 Liquid Glass 聊天 UI）                          │  │
│  │   · 用户下发自然语言任务                                          │  │
│  │   · 内嵌「虚拟屏预览 + 接管」入口 → 调用 :integration 的 UI 控件     │  │
│  └───────────────┬───────────────────────────────────────────────┘  │
│                  │ 新增入口（本工程提供契约，Fluxhub 侧接线）             │
│  ┌───────────────▼───────────────────────────────────────────────┐  │
│  │ :integration（本工程自研胶水库）                                 │  │
│  │   TaskOrchestrator / DisplaySession / McpClient / Gateway /     │  │
│  │   CoordinateMapper / PrivilegeBackend / Glasmio UI 补齐          │  │
│  └───────┬───────────────────────────┬───────────────────────────┘  │
└──────────┼───────────────────────────┼──────────────────────────────┘
           │ JSON-RPC 2.0 over HTTP    │ 运行时组合（Intent / 悬浮窗）
           ▼                           ▼
┌──────────────────────────┐  ┌──────────────────────────────────────┐
│ stdio→HTTP 桥接网关        │  │ iDroid（独立普通 APK，真实未修改 iOS）   │
│  ↑ stdio                  │  │   · 运行在后台虚拟显示器上                │
│ dsh MCP server            │  │   · 图像：TCP panel link                 │
│ (mcp-server.mjs)          │  │   · 触控：HID events 回传 ikernel         │
│  ↓ HTTP /cmd              │  └──────────────────────────────────────┘
│ dsh daemon (vdisplayd)    │
│  ↓ VirtualDisplay         │
│ Android 后台虚拟屏          │  ← OpenCyvis 提供同类能力的参考实现/后端备选
└──────────────────────────┘
```

## 2. 模块职责

| 模块 | 来源 | 职责 | 集成方式 |
|---|---|---|---|
| Fluxhub | 上游（原样） | 用户唯一的聊天前端； iOS 26 Liquid Glass 界面；对话历史、模型配置 | git submodule + 无侵入 Init Script 注入依赖 |
| Glasmio | 上游（原样） | 补齐 iOS 27 风格控件：开关/滑块/菜单/Sheet/警报/列表行 | Maven 依赖（0.1.6），不拷源码 |
| OpenCyvis Phone | 上游（原样） | 虚拟显示器后台操作 + 旁观/接管的**参考实现**；Shizuku/ADB 权限后端备选 | 运行时组合 / 设计参考；不进 dex |
| dsh-go-second-screen | 上游（原样） | 后台虚拟屏 + MCP 工具 + 截图/OCR/输入注入 | MCP 配置 + stdio→HTTP 桥接 |
| iDroid | 上游（原样） | AI 专属"苹果手机"本体：普通 APK 内跑真实 iOS | 作为独立 APK 被投到虚拟屏 |
| `integration` | **本工程自研** | MCP 客户端、会话/接管状态机、输入映射、权限探测、苹果风 UI 补齐 | 被 Fluxhub 以 Gradle 依赖接入 |

## 3. 数据流向

**AI 驾驶路径：**
1. 用户在 Fluxhub 输入任务 → Fluxhub 的 LLM（自带，非 MCP）规划步骤。
2. Agent 调用 `:integration` 的 `TaskOrchestrator.tap/swipe/typeText`。
3. 编排器检查 `session.aiMayDrive`（用户接管时拒绝）。
4. 坐标经 `CoordinateMapper` 归一化→像素。
5. 经 `ScreenToolGateway.input()` → `McpClient.callTool("vdisplay_input", …, 幂等键)`。
6. HTTP JSON-RPC → 桥接网关 → stdio MCP server → daemon `/cmd` → 虚拟屏输入注入。
7. 观察经 `vdisplay_text`（OCR，0 图片 token）或 `vdisplay_shot`（截图）回传。

**用户接管路径：**
1. 用户点"我来操作" → `TaskOrchestrator.takeover()` → 会话进入 `USER_TAKEOVER`，AI 输入被硬阻断。
2. 用户切入虚拟屏画面（悬浮窗放大 / Activity），亲自操作 Android 虚拟屏上的 iDroid。
3. 用户点"交还 AI" → `handBack()` → 回到 `AI_DRIVING`，不重建会话、不丢失 iOS 状态。

## 4. 关键接缝与未验证点

- **接缝 A（MCP）：** stdio→HTTP 桥接需自行部署；本工程只定义契约，桥接网关实现列为 PLAN M2。
- **接缝 B（输入穿透）：** Android `input` 注入 → 虚拟屏 → iDroid View → ikernel HID → iOS。中间"虚拟屏 MotionEvent 是否转交 iOS"**未验证**（R-02）。
- **接缝 C（锁屏/密码）：** upstream iDroid 无锁屏；相关硬约束能力**blocked**（R-01）。
- **接缝 D（Fluxhub 接线）：** Fluxhub 无 MCP 客户端，聊天层到 `:integration` 的调用入口需新增代码；本工程提供 API 契约，但不改 Fluxhub 源码（D-02）。

## 5. 为什么不做成一个 APK

三个独立的 `application` 模块（Fluxhub、iDroid、OpenCyvis 都是完整 App）+ 一个 Go/Node 侧链路（dsh），无法在"不改源码、不拷源码"约束下合并成单一 APK。运行时组合是硬约束允许且唯一可行的方式（`CONTRACTS.md` D-02 展开）。
