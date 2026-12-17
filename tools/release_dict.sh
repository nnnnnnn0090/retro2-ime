#!/bin/bash
# 辞書のパッケージ（zip）を 2 つ作り、アプリの DictPackages.java を書き換える。
#
#   MOZC_DATA=<Mozc の src/data/dictionary_oss> UT_DATA=<UT のフォルダ> tools/release_dict.sh <版（例 20261217）>
#
# できたもの: dist/dict/retro2-ime-dict-{standard,small}-<版>.zip
# これを GitHub のリリース「dict-<版>」に置く（アプリはそこからダウンロードする）。
# UT_DATA の中身は tools/merge_ut.py の説明を参照。
set -euo pipefail
cd "$(dirname "$0")/.."
VER="${1:?版（例 20261217）を指定してください}"
: "${MOZC_DATA:?MOZC_DATA に Mozc の dictionary_oss フォルダを指定してください}"
: "${UT_DATA:?UT_DATA に UT 辞書のフォルダを指定してください}"
REPO="${REPO:-nnnnnnn0090/retro2-ime}"
OUT=build/dict
rm -rf "$OUT"; mkdir -p "$OUT"/{small,standard} dist/dict

notice() {
  cat tools/notices/header.txt
  echo "-------------------------------------------------------------------------------"
  echo "Mozc（https://github.com/google/mozc）の src/data/dictionary_oss"
  echo "-------------------------------------------------------------------------------"
  echo
  cat tools/notices/mozc-LICENSE.txt
  echo
  cat tools/notices/mozc-dictionary_oss-README.txt
}

echo "== 小さい辞書"
python3 -I tools/build_dict.py "$MOZC_DATA" "$OUT/small"
notice > "$OUT/small/README.txt"

echo "== 標準の辞書"
python3 -I tools/merge_ut.py "$MOZC_DATA" "$UT_DATA" "$OUT/ut.txt"
python3 -I tools/build_dict.py "$MOZC_DATA" "$OUT/standard" "$OUT/ut.txt"
{ notice; cat tools/notices/ut.txt; } > "$OUT/standard/README.txt"

for k in small standard; do
  z="dist/dict/retro2-ime-dict-$k-$VER.zip"
  rm -f "$z"
  (cd "$OUT/$k" && zip -q -X -9 "../../../$z" dict.bin conn.bin pos.bin README.txt)
done

python3 -I - "$VER" "$REPO" "$OUT" <<'EOF'
import hashlib, os, sys
ver, repo, out = sys.argv[1], sys.argv[2], sys.argv[3]
pkgs = [
    ('standard', '標準（おすすめ）', '新しい言葉・作品名・人名・地名入り（Mozc の辞書 ＋ Mozc UT 辞書）'),
    ('small', '小さい', '基本の言葉だけ（Mozc の辞書）。新しい言葉や作品名は少なめ'),
]
rows = []
for k, label, desc in pkgs:
    z = f'dist/dict/retro2-ime-dict-{k}-{ver}.zip'
    h = hashlib.sha256(open(z, 'rb').read()).hexdigest()
    size = os.path.getsize(z)
    inst = sum(os.path.getsize(os.path.join(out, k, f)) for f in os.listdir(os.path.join(out, k)))
    url = f'https://github.com/{repo}/releases/download/dict-{ver}/retro2-ime-dict-{k}-{ver}.zip'
    rows.append(f'            new Pkg("{k}-{ver}", "{label}", "{desc}",\n'
                f'                    "{url}",\n'
                f'                    {size}L, {inst}L,\n'
                f'                    "{h}"),')
    print(k, size, inst, h)
src = f'''package io.github.nnnnnnn0090.retro2.ime;

/** ダウンロードできる辞書。tools/release_dict.sh が書く（手で直さない）。 */
final class DictPackages {{
    static final class Pkg {{
        final String id, label, description, url, sha256;
        final long zipSize, installedSize;

        Pkg(String id, String label, String description, String url, long zipSize, long installedSize, String sha256) {{
            this.id = id;
            this.label = label;
            this.description = description;
            this.url = url;
            this.zipSize = zipSize;
            this.installedSize = installedSize;
            this.sha256 = sha256;
        }}
    }}

    /** 辞書の版（GitHub のリリース dict-{ver}）。 */
    static final String VERSION = "{ver}";

    static final Pkg[] ALL = {{
{chr(10).join(rows)}
    }};

    private DictPackages() {{}}
}}
'''
open('app/src/io/github/nnnnnnn0090/retro2/ime/DictPackages.java', 'w', encoding='utf-8').write(src)
EOF
ls -la dist/dict
