#!/bin/bash
# 開発用: ビルドして実機に入れ、既定の入力方法にする。
set -euo pipefail
cd "$(dirname "$0")/.."
./build.sh >/dev/null
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
APK="$(ls -t dist/retro2-ime-*.apk | head -1)"
"$ADB" install -r "$APK" | tail -1
"$ADB" shell ime enable io.github.nnnnnnn0090.retro2.ime/.Ime >/dev/null
"$ADB" shell ime set io.github.nnnnnnn0090.retro2.ime/.Ime
