# 苹果风 AI 聊天 + AI 专属 iOS 虚拟手机 + 实时旁观/接管 —— 集成工程

这是一个**集成编排工程**，不是五个上游项目的源码副本。它把 Fluxhub、Glasmio、OpenCyvis Phone、dsh-go-second-screen、iDroid 以「Gradle 依赖 + MCP 配置 + 运行时组合 + Android 标准 API + Shizuku/ADB 后端」五种合规方式拼装，且不修改、不拷贝、不重写任何一个上游仓库的源码。

## 一、先读事实核查结论（重要）

任务书里的多个前提，经对上游仓库的实际核查**并不成立**。在动手前必须知道，否则会把"计划"误当成"已实现"：

| 项 | 任务书说法 | 核查结果（含证据） |
|---|---|---|
| 本机能否构建 Android APK | 待确认 | **能编译**：已装 JDK 21 + SDK 36/37.1；`:integration:assembleDebug` 真实通过，产出 `integration-debug.aar`（198 KB）。但**无 arm64 真机**，无法运行 iDroid |
| Fluxhub 内置 MCP 客户端 | "已内置 MCP 客户端" | **无**。全仓 Kotlin 源码无任何 MCP 调用；`ChatApiClient` 是纯 OpenAI 兼容 SSE 客户端。README 标题提及 MCP，代码层未实现 |
| Fluxhub 克隆地址 | henryz78 与 HenryZ-0302 二选一 | 两个地址均可达，指向同一 commit `ab3ccc6` |
| dsh 仓库地址 | JMINN0/dsh-go-second-screen | 该地址 404；实际为 `wj5403293/dsh-go-second-screen` |
| MCP 工具数量 | 49 个（screen 39 + web 10） | 源码实际：`tool-spec.js` 定义 screen 35 + web 10；但 stdio MCP server 只桥接约 18 个，另隐藏 2 个流工具。详见 `config/mcp-servers.json` |
| MCP 传输 | 未指定 | dsh MCP server 是 **Node stdio**，Android 进程内无法直接起 Node；需 stdio→HTTP 桥接 |
| Glasmio 版本 | 0.1.4 | 0.1.0–0.1.6 均已发布；README 当前声明 **0.1.6**。glass 自带 Backdrop 渲染属实 |
| iDroid 锁屏/密码 | 要求 AI 滑动解锁、输入密码 | **README 明确写 "there is no lock screen yet"**。密码输入无支持说明。硬约束 7 的这两项在 upstream 尚未实现 |
| iDroid 显示/输入通道 | 假设可用标准 VirtualDisplay/Input 注入 | upstream 图像走 **TCP panel link**、触控走 **HID events**；与 Android Input 注入不在同一链路，能否穿透是最大未验证项 |

完整逐条分析见 [`GAP-ANALYSIS.md`](GAP-ANALYSIS.md)。

## 二、这个工程实际交付什么

- **可编译的自研胶水库** `integration/`（已通过 `:integration:compileDebugKotlin`）：
  - MCP JSON-RPC 2.0 客户端（握手、tools/list、tools/call、幂等去重、退避重试）
  - 后台屏工具类型化网关（按**实际**暴露的工具子集）
  - 虚拟屏会话状态机（AI 驾驶 / 用户接管 / 等待输入 / 交还，正交建模控制权与会话存活）
  - 坐标映射（归一化 → 像素，含 iDroid 显示区域 insets 扩展点）
  - 权限后端抽象（ADB / Shizuku，以"能否真正建屏"为探测依据）
  - 苹果风 UI 补齐控件（`GlasmioSwitch` / `GlasmioButton` / `GlasmioTheme`，零 Material 按钮混搭）
- **无侵入桥接机制** `build-logic/fluxhub-bridge.init.gradle.kts`：在改零行 Fluxhub 源码的前提下注入 Glasmio 依赖。
- **MCP 配置** `config/mcp-servers.json`、`config/` 契约。
- **前置检查与构建脚本** `scripts/`：真实执行 `dumpsys` 验证 `ADD_TRUSTED_DISPLAY` 等硬门槛。
- **五个上游的固定版本引用** `.gitmodules`（commit 由 CI/使用者 pin，不拷源码）。

## 三、明确不交付/未完成的部分（诚实边界）

1. **一个"打开就是 Fluxhub 界面、AI 直接驱动 MCP、能操作 iDroid 内 iOS"的成品 APK**。原因：Fluxhub 无 MCP 客户端代码；iDroid 的句柄不在 Android Input 链路；且 iDroid 当前无锁屏。这些是上游事实，不是本工程能靠集成补齐的。
2. **iDroid 内的滑动解锁 / 密码输入**。upstream 明确无锁屏；列为blocked，不能宣称实现。
3. **AI 输入穿透到 iOS 内部**。需真机验证 iDroid 是否把虚拟屏上的 MotionEvent 转交 ikernel，属 R-02 未验证项。
4. **web 包 10 个工具的 MCP 暴露**。它们不在 stdio server 内，走独立 CDP 链路，本工程不覆盖。

## 四、快速开始

```bash
# 1) 拉上游源码（固定 commit 由使用者/ CI pin）
git submodule update --init --recursive

# 2) 编译自研胶水库（唯一可离线验证部分）
#    需 JDK 21 + Android SDK platform 36 与 37.1（Glasmio 0.1.6 AAR 要求）
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
./scripts/build-integration.sh

# 3) 真机前置检查（需要已连接的 arm64 设备）
ADB_TARGET=127.0.0.1:5555 ./scripts/device-preflight.sh

# 4) 无侵入构建 Fluxhub（可选，验证依赖注入）
./scripts/build-fluxhub.sh
```

## 五、文档索引

| 文档 | 内容 |
|---|---|
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | 架构说明、模块职责、数据流向、集成位置 |
| [`CONTRACTS.md`](CONTRACTS.md) | 接口/数据契约：字段、状态、错误、幂等、权限、唯一性、事务边界、生命周期 |
| [`DECISIONS.md`](DECISIONS.md) | 关键决策与理由、失效条件、迁移路径 |
| [`GAP-ANALYSIS.md`](GAP-ANALYSIS.md) | 任务书与上游事实逐条对照 |
| [`RISKS.md`](RISKS.md) | 可验证风险、未验证项、blocked 项 |
| [`PLAN.md`](PLAN.md) | 实施顺序、里程碑、每步的验证方法 |
| [`UPSTREAMS.md`](UPSTREAMS.md) | 五个上游固定 commit、许可证、复现步骤 |

## 六、许可证与归属

本集成工程自身代码采用 **Apache-2.0**（见 LICENSE）。五个上游项目各自保留其原始许可证：Fluxhub GPL-3.0、Glasmio Apache-2.0、OpenCyvis Apache-2.0、dsh-go-second-screen MIT + 内含 scrcpy-server.jar 为 Apache-2.0、iDroid GPL-3.0-or-later。本工程通过依赖/运行时组合使用它们，不修改其源码，因此不构成衍生作品合并；但**分发产物时需同时满足各上游许可证的披露要求**。
