#!/usr/bin/env bash
# 可复现构建：编译自研的 :integration 库（唯一能在无 arm64 真机环境下验证的部分）。
# 使用独立 GRADLE_USER_HOME 隔离宿主全局 init 脚本，避免污染用户配置。
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
TC="${TOOLCHAIN_DIR:-$REPO/.toolchain}"
GU="${GRADLE_USER_HOME_OVERRIDE:-$REPO/.gradle-home}"

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/java" ]; then
  echo "JAVA_HOME 未指向 JDK 21，请先设置（Fluxhub/Glasmio 均要求 JDK 21）" >&2
  exit 1
fi
if [ -z "${ANDROID_HOME:-}" ] || [ ! -d "$ANDROID_HOME/platforms/android-37.1" ]; then
  echo "ANDROID_HOME 缺少 platforms/android-37.1（Glasmio 0.1.6 AAR 要求），请先安装 Android SDK" >&2
  exit 1
fi

mkdir -p "$GU"
cd "$REPO"
./gradlew --gradle-user-home "$GU" :integration:assembleDebug "$@"
echo "OK: integration/build/outputs/aar/integration-debug.aar"
