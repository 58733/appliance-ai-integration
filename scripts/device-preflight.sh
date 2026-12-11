#!/usr/bin/env bash
# 设备前置检查：在把整条集成链路接起来之前，逐项验证硬门槛。
# 只读检查，不修改设备配置。未通过的项如实输出 FAIL/UNKNOWN，不推断为"可用"。
set -u

ADB="${ADB:-adb}"
TARGET="${ADB_TARGET:-127.0.0.1:5555}"
IDROID_PKG="com.tiann.idroid"
pass=0; fail=0; unknown=0

hr() { echo "------------------------------------------------------------"; }
ok()   { echo "[PASS] $1"; pass=$((pass+1)); }
bad()  { echo "[FAIL] $1"; fail=$((fail+1)); }
unk()  { echo "[UNKNOWN] $1"; unknown=$((unknown+1)); }

hr; echo "Android 后台屏集成 · 设备前置检查"; hr

echo "0) adb 可用性"
if command -v "$ADB" >/dev/null 2>&1; then ok "adb 在 PATH"; else bad "未找到 adb：$ADB"; exit 1; fi

echo; echo "1) 设备连接"
if "$ADB" connect "$TARGET" >/dev/null 2>&1 && "$ADB" -s "$TARGET" shell echo ok 2>/dev/null | grep -q ok; then
  ok "已连接 $TARGET"
else
  bad "无法连接 $TARGET（启动 adb tcpip 或 dsh-go-plugin-adb 后重试）"
  exit 1
fi

echo; echo "2) ADD_TRUSTED_DISPLAY 硬门槛（dsh-go-second-screen 建屏必需）"
hd=$("$ADB" -s "$TARGET" shell dumpsys package com.android.shell 2>/dev/null | grep "ADD_TRUSTED_DISPLAY: granted=true" || true)
if [ -n "$hd" ]; then ok "com.android.shell 拥有 ADD_TRUSTED_DISPLAY"; else
  bad "缺少 ADD_TRUSTED_DISPLAY：部分 Pixel / Android 15 机型默认不满足，整条 dsh 路径不可用"
  echo "      参考：dsh-go-second-screen README『前置条件』；可改用 OpenCyvis 的 Shizuku/ADB 后端"
fi

echo; echo "3) 架构（iDroid 要求 arm64 + LSE atomics）"
abi=$("$ADB" -s "$TARGET" shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r')
case "$abi" in
  arm64-v8a) ok "ABI=$abi（arm64）";;
  *) bad "ABI=$abi（iDroid 需 arm64，x86 设备无法原生运行 iOS）";;
esac

echo; echo "4) 内核版本（iDroid 要求 Linux 5.13+ 或带 PAC backport 的 5.10）"
kv=$("$ADB" -s "$TARGET" shell uname -r 2>/dev/null | tr -d '\r')
maj=$(echo "$kv" | cut -d. -f1); min=$(echo "$kv" | cut -d. -f2)
if [ "$maj" -gt 5 ] || { [ "$maj" -eq 5 ] && [ "$min" -ge 13 ]; }; then ok "内核 $kv (>=5.13)"
elif [ "$maj" -eq 5 ] && [ "$min" -eq 10 ]; then unk "内核 $kv（5.10：需确认是否有 PAC key-control prctl backport）"
else bad "内核 $kv（过低，iDroid 官方指南会拒绝）"; fi

echo; echo "5) 内存（iDroid 要求 >=8GB）"
memkb=$("$ADB" -s "$TARGET" shell grep MemTotal /proc/meminfo 2>/dev/null | awk '{print $2}')
if [ -n "${memkb:-}" ]; then
  memgb=$((memkb / 1024 / 1024))
  if [ "$memgb" -ge 8 ]; then ok "内存约 ${memgb}GB"; else bad "内存约 ${memgb}GB（<8GB）"; fi
else unk "无法读取内存"; fi

echo; echo "6) 存储（iDroid 要求 >=50GB 空闲，用于下载固件）"
avail=$("$ADB" -s "$TARGET" shell df /data 2>/dev/null | awk 'NR==2{print $4}')
if [ -n "${avail:-}" ]; then
  availgb=$((avail / 1024 / 1024))
  if [ "$availgb" -ge 50 ]; then ok "空闲约 ${availgb}GB"; else bad "空闲约 ${availgb}GB（<50GB）"; fi
else unk "无法读取空闲存储"; fi

echo; echo "7) iDroid 是否已安装"
ipm=$("$ADB" -s "$TARGET" shell pm list packages 2>/dev/null | grep -iE "idroid|tiann" | head -5 || true)
if [ -n "$ipm" ]; then ok "检测到疑似 iDroid 包：$ipm（实际包名以仓库 release 为准）"; else unk "未检测到 iDroid 包（包名未知，需人工确认是否已安装 release APK）"; fi

echo; echo "8) iDroid 锁屏/密码能力（硬约束 7 的相关项）"
echo "[FACT] iDroid README: 'there is no lock screen yet' → 滑动解锁/输入密码在 upstream 尚未实现"
echo "[UNKNOWN] 主屏滑动、打开 App、边缘手势在当前 release 的可用性需真机验证；KNOWN-ISSUES 记录 Android 导航手势会干扰 iOS 手势(#87)"

hr
echo "汇总：PASS=$pass FAIL=$fail UNKNOWN=$unknown"
if [ "$fail" -gt 0 ]; then
  echo "结论：存在硬门槛未通过，整条链路【不可视为可用】。请先解决 FAIL 项。"
  exit 2
fi
echo "结论：无硬性 FAIL；UNKNOWN 项需在真机上继续验证后才能宣称可用。"
