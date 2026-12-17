package io.github.nnnnnnn0090.retro2.ime;

/** ダウンロードできる辞書。tools/release_dict.sh が書く（手で直さない）。 */
final class DictPackages {
    static final class Pkg {
        final String id, label, description, url, sha256;
        final long zipSize, installedSize;

        Pkg(String id, String label, String description, String url, long zipSize, long installedSize, String sha256) {
            this.id = id;
            this.label = label;
            this.description = description;
            this.url = url;
            this.zipSize = zipSize;
            this.installedSize = installedSize;
            this.sha256 = sha256;
        }
    }

    /** 辞書の版（GitHub のリリース dict-20261217）。 */
    static final String VERSION = "20261217";

    static final Pkg[] ALL = {
            new Pkg("standard-20261217", "標準（おすすめ）", "新しい言葉・作品名・人名・地名入り（Mozc の辞書 ＋ Mozc UT 辞書）",
                    "https://github.com/nnnnnnn0090/retro2-ime/releases/download/dict-20261217/retro2-ime-dict-standard-20261217.zip",
                    42188017L, 130835633L,
                    "bbca81fef2d9bde8e90fbf321551efc205eb7d96ec1c7df1c8aaaed90769ecff"),
            new Pkg("small-20261217", "小さい", "基本の言葉だけ（Mozc の辞書）。新しい言葉や作品名は少なめ",
                    "https://github.com/nnnnnnn0090/retro2-ime/releases/download/dict-20261217/retro2-ime-dict-small-20261217.zip",
                    16058190L, 49951708L,
                    "8ebad42972ea52ed7ab1d1efdcf98f5cab46c669b63642ce3fbe0702767700bb"),
    };

    private DictPackages() {}
}
