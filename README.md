# RETRO II キーボード

Mode1 RETRO II（MD06P）のための日本語入力（IME）です。
純正の OpenWnn が動かない新しい Android（カスタム ROM など）でも、ガラケーらしく本体のキーで日本語を打てるようにします。

- 入力欄をタップすると、画面にキーボード（テンキーのフリック・トグル、または QWERTY のローマ字入力）が出ます
- 本体のキーで打ち始めると画面のキーボードは引っ込み、画面の下に細い帯（左に「あ/A/1」、右に変換の候補）だけが残ります
- かな漢字変換の辞書は、アプリの設定画面からダウンロードします（APK には入っていません）

## 必要なもの

- Android 12 以降
- 本体キーの III（あ/A/1）・IV（@記号）を使うには、[RETRO II 対応パック](https://github.com/nnnnnnn0090/retro2-support) v0.3 以降
  （入力中だけ、この 2 つのキーをアプリを開くのではなくキーボードに渡します）

RETRO II 以外の Android でも、画面のキーボードとして使えます。

## 入れ方

1. [Releases](https://github.com/nnnnnnn0090/retro2-ime/releases/latest) から `retro2-ime-*.apk` をダウンロードして入れます
2. 「RETRO II キーボード」アプリを開き、「キーボードを有効にする」から **RETRO II 日本語入力** をオンにします
3. 「使うキーボードを選ぶ」で、RETRO II 日本語入力を選びます
4. 「辞書」で辞書を選んで「ダウンロードして入れる」を押します

| 辞書 | 中身 | ダウンロード | 端末で使う容量 |
|---|---|---|---|
| 標準（おすすめ） | Mozc の辞書 ＋ Mozc UT 辞書（新しい言葉・作品名・人名・地名） | 約 40 MB | 約 125 MB |
| 小さい | Mozc の辞書だけ | 約 15 MB | 約 48 MB |

辞書を入れるまでは、ひらがな・カタカナだけで入力できます。

crDroid など、新しく入れたアプリのネットワークを最初は止めておく ROM では、辞書をダウンロードする前に
「アプリ情報」→ このアプリのネットワーク（Wi-Fi・モバイルデータ）の利用を許可してください
（ダウンロードが終わったら、また止めてもかまいません）。

## 本体キーの使い方

| キー | はたらき |
|---|---|
| 0〜9 | トグル入力（2 を 2 回で「き」）。英字モードでは abc…、数字モードでは数字 |
| ＊ | 濁点・半濁点・小文字の切り替え（英字は大文字・小文字） |
| ＃ | 句読点（、。？！・） |
| 通話 | トグルを 1 つ戻す（き → か） |
| III（あ/A/1） | 入力モードの切り替え（ひらがな → 英字 → 数字）。長押しで入力方法の選択 |
| IV（@記号） | 記号・顔文字・絵文字の一覧（十字キーで選んで OK。III でタブを切り替え） |
| ↓ | 候補を選び始める。←→（↑）で候補を移動 |
| OK | 確定 |
| クリア | 1 文字消す |

入力欄をタップすると、画面のキーボードに戻ります。

## 画面のキーボード

- テンキー: フリック入力とトグル入力。「゛゜小」キーで濁点・半濁点・小文字
- QWERTY: ローマ字入力（設定で切り替え。「あ→A」キーの長押しや、帯の「配列」でも切り替えられます）
- 帯の右端: 配列の切り替え・記号・設定・キーボードを閉じる

## プライバシー

- 入力した文字をどこかに送ることはありません
- インターネットにつなぐのは、設定画面で辞書をダウンロードするときだけです（GitHub のリリースから取得し、SHA-256 で中身を確かめます）
- 学習（確定した変換を覚えて次から先に出す）は端末の中だけに保存します。パスワードの欄や、学習しないよう指定された欄では覚えません。設定でオフにしたり、消したりできます

## ビルド

Android SDK（build-tools 36.0.0、platforms;android-36）と JDK 17 以降があれば、Gradle なしでビルドできます。

```bash
./build.sh
```

`dist/retro2-ime-<版>.apk` ができます。署名の鍵は `RETRO2_KEYSTORE`・`RETRO2_KS_PASS` で指定します（既定は開発用の鍵 `~/.android/debug.keystore`）。

### 辞書を作る

辞書のパッケージ（GitHub のリリース `dict-<版>` に置く zip）は次のように作ります。

```bash
MOZC_DATA=<mozc/src/data/dictionary_oss> UT_DATA=<UT のフォルダ> tools/release_dict.sh 20261217
```

- `MOZC_DATA`: [Mozc](https://github.com/google/mozc) の `src/data/dictionary_oss`（`dictionary*.txt`・`connection_single_column.txt`・`id.def`）
- `UT_DATA`: [Mozc UT 辞書](https://github.com/utuhiro78)の `mozcdic-ut-{jawiki,sudachidict,personal-names,place-names}.txt` と、
  ウィキペディアの記事名の一覧 `jawiki-index.txt.bz2`（`jawiki-latest-pages-articles-multistream-index.txt.bz2`）

`dist/dict/` に zip ができ、アプリの `DictPackages.java`（ダウンロード先と SHA-256）が書き換わります。
変換の具合は `tools/test/ConvTest.java` で Mac などの上でも試せます。

## ライセンス

- このアプリのプログラム: [Apache License 2.0](LICENSE)
- 辞書（別にダウンロードするもの）:
  - [Mozc](https://github.com/google/mozc) のオープンソース辞書: BSD 3-Clause（Google）、IPAdic のライセンス、沖縄辞書（パブリックドメイン）
  - [Mozc UT 辞書](https://github.com/utuhiro78)（標準の辞書だけ）: 日本語版ウィキペディアの記事名（CC BY-SA）、
    SudachiDict（Apache License 2.0）、人名（Apache License 2.0）、日本郵便の郵便番号データ
  - 標準の辞書のデータ全体は [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.ja) です
  - ライセンスの全文は、辞書の zip に入っている `README.txt`（アプリの設定画面の「辞書のライセンスを見る」）と
    [tools/notices](tools/notices) にあります
- 語のコストの付け方（`tools/merge_ut.py`）は [merge-ut-dictionaries](https://github.com/utuhiro78/merge-ut-dictionaries)（Apache License 2.0）と同じ方法です
