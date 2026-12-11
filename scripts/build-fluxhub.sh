#!/usr/bin/env bash
# 在【不修改 Fluxhub 源码】的前提下构建它，并注入 Glasmio 依赖。
# 前提：先执行 `git submodule update --init --recursive` 拉下 Fluxhub。
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
FLUXHUB="$REPO/upstream/fluxhub"
GU="${GRADLE_USER_HOME_OVERRIDE:-$REPO/.gradle-home}"

if [ ! -d "$FLUXHUB/app" ]; then
  echo "未找到 Fluxhub 源码。请先执行：git submodule update --init --recursive" >&2
  exit 1
fi
if [ -z "${JAVA_HOME:-}" ] || [ ! -d "${ANDROID_HOME:-/nonexistent}/platforms/android-36" ]; then
  echo "需要 JDK 21 与 Android SDK 36" >&2
  exit 1
fi

mkdir -p "$GU"
cd "$FLUXHUB"
./gradlew --gradle-user-home "$GU" \
  -I "$REPO/build-logic/fluxhub-bridge.init.gradle.kts" \
  -PincludeIntegrationBuild=true \
  -PintegrationDir="$REPO/integration" \
  assembleDebug "$@"

echo ""
echo "注意：本脚本只注入依赖；Fluxhub 界面仍为其原生 iOS 26 Liquid Glass。"
echo "MCP 执行面由 :integration 提供，需由聊天层新增入口调用（见 CONTRACTS.md）。"
