# 上游固定版本（可复现）

本工程不拷贝上游源码，只记录 commit 引用。下表 commit 于 2026-12-11 通过 `git ls-remote` 获取，用于 `git submodule update` 后 pin，保证构建可复现。

| 项目 | 仓库 | 固定 commit（HEAD @ 2026-12-11） | 许可证 | 本工程用途 |
|---|---|---|---|---|
| Fluxhub | `henryz78/Fluxhub`（别名 `HenryZ-0302/Fluxhub`，同 HEAD） | `ab3ccc6888a50de989cb2a405f91e262afdb8fa1` | GPL-3.0 | 聊天前端；Init Script 无侵入注入依赖 |
| Glasmio | `NEORUAA/Glasmio` | `8cd9a9416a3a57dad41dc43f5d4c4137d9006e13` | Apache-2.0 | 苹果风控件，Maven 0.1.6 |
| OpenCyvis Phone | `opencyvis/opencyvis-phone` | `3acd0a58086d6aea220c9ffb6bca0d2c04891d48` | Apache-2.0 | 虚拟屏/接管参考实现；Shizuku/ADB 后端备选 |
| dsh-go-second-screen | `wj5403293/dsh-go-second-screen` | `0acda2ed850a75fad8cfe3127056658f0e3785a3` | MIT + scrcpy-server.jar Apache-2.0 | 后台虚拟屏 + MCP 工具 |
| iDroid | `tiann/iDroid` | `6ef5cac2cb488968bec6d29b5960d33cda806d08` | GPL-3.0-or-later | AI 专属 iOS 本体（真实未修改 iOS） |

## 复现步骤

```bash
git submodule update --init --recursive
cd upstream/fluxhub && git checkout ab3ccc6888a50de989cb2a405f91e262afdb8fa1
# 其余上游按需 checkout 上表 commit
```

## 说明

- 这些 commit 只是"核查时的最新 HEAD"，不代表功能稳定。iDroid 仍是 Work in progress；dsh 仍是实验性 v0.1.0。
- Glasmio 以 Maven 0.1.6 依赖接入，submodule 仅作 API 查证参考，不参与构建。
- 上游许可证与商标约束见各仓库；分发前需做许可证矩阵审查（RISKS R-08）。
