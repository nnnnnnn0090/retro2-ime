#!/bin/bash
# APK に入れる辞書（app/assets/ の dict.bin・conn.bin・pos.bin・README.txt）を作る。
#
#   MOZC_DATA=<Mozc の src/data/dictionary_oss> UT_DATA=<UT のフォルダ> tools/build_assets.sh
#
# MOZC_DATA: dictionary*.txt・connection_single_column.txt・id.def
# UT_DATA:   mozcdic-ut-*.txt と jawiki-index.txt.bz2（tools/merge_ut.py の説明を参照）
set -euo pipefail
cd "$(dirname "$0")/.."
: "${MOZC_DATA:?MOZC_DATA に Mozc の dictionary_oss フォルダを指定してください}"
: "${UT_DATA:?UT_DATA に UT 辞書のフォルダを指定してください}"
mkdir -p build app/assets
python3 -I tools/merge_ut.py "$MOZC_DATA" "$UT_DATA" build/ut.txt
python3 -I tools/build_dict.py "$MOZC_DATA" app/assets build/ut.txt
{
  cat tools/notices/header.txt
  echo "-------------------------------------------------------------------------------"
  echo "Mozc（https://github.com/google/mozc）の src/data/dictionary_oss"
  echo "-------------------------------------------------------------------------------"
  echo
  cat tools/notices/mozc-LICENSE.txt
  echo
  cat tools/notices/mozc-dictionary_oss-README.txt
  cat tools/notices/ut.txt
} > app/assets/README.txt
ls -la app/assets
