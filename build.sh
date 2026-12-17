#!/bin/bash
# RETRO II キーボードをビルドして dist/ に APK を作る（辞書も入れる）。
# 辞書（app/assets/）が無いときは、先に tools/build_assets.sh で作る。
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/36.0.0"
ANDROID_JAR="$SDK/platforms/android-36/android.jar"
# 署名の鍵。既定は開発用の鍵（RETRO2_KEYSTORE・RETRO2_KS_PASS で変えられる）
KS="${RETRO2_KEYSTORE:-$HOME/.android/debug.keystore}"
KS_PASS="${RETRO2_KS_PASS:-android}"
OUT=build

if [ ! -f app/assets/dict.bin ]; then
  echo "app/assets/dict.bin がありません。先に tools/build_assets.sh で辞書を作ってください" >&2
  exit 1
fi

rm -rf "$OUT"; mkdir -p "$OUT"/{gen,classes,dex}
"$BT/aapt2" compile --dir app/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/res.apk" -I "$ANDROID_JAR" --manifest app/AndroidManifest.xml \
  --min-sdk-version 31 --target-sdk-version 36 -A app/assets -0 bin \
  --java "$OUT/gen" "$OUT/res.zip"
javac -nowarn --release 17 -cp "$ANDROID_JAR" -d "$OUT/classes" $(find app/src "$OUT/gen" -name '*.java')
"$BT/d8" --release --min-api 31 --lib "$ANDROID_JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/res.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -X "../unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
VER="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' app/AndroidManifest.xml)"
mkdir -p dist
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out "dist/retro2-ime-$VER.apk" "$OUT/aligned.apk"
rm -f dist/*.idsig
ls -la "dist/retro2-ime-$VER.apk"
