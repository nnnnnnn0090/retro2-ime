#!/usr/bin/env python3
"""Mozc UT 辞書（新しい語・作品名・人名・地名）を、Mozc の辞書と同じ形の 1 つのファイルにまとめる。

使い方: python3 -I merge_ut.py <mozc dictionary_oss のフォルダ> <UT のフォルダ> <出力ファイル>

UT のフォルダには次を置く（https://github.com/utuhiro78 の mozcdic-ut-* と、ウィキペディアの記事名の一覧）。
  mozcdic-ut-*.txt                 bzip2 を解いたもの
  jawiki-index.txt.bz2             https://dumps.wikimedia.org/jawiki/latest/
                                   jawiki-latest-pages-articles-multistream-index.txt.bz2

やっていることは merge-ut-dictionaries（https://github.com/utuhiro78/merge-ut-dictionaries、
Apache License 2.0）の merge_dictionaries.py と同じ:
  - 表記が 1 文字のもの、26 文字以上のものは捨てる。表記は NFKC で正規化する
  - Mozc の辞書にすでにある（読み, 表記）は捨てる
  - 品詞はすべて「名詞,一般」
  - 読みと合わないものを捨てる（この形はこのアプリで足したもの）:
    表記の中のかなが読みに順に出てこないもの（「Vtuberってめんどくせえ!」を「ぶいちゅーばー」で引くなど）、
    同じ読みの別の表記の後ろに何かを足しただけのもの（「VTuber」と同じ読みの「VTuber学」など）
  - コストは、ウィキペディアの記事名に多く出てくる語ほど小さく（7700〜9000 台）。
    英数字だけの語は、記事名に無ければ捨てる
"""
import bz2, glob, html, os, sys
from unicodedata import normalize


def norm(s):
    return normalize('NFKC', s).replace('~', '〜')


def hira(c):
    return chr(ord(c) - 0x60) if 'ァ' <= c <= 'ヶ' else c


def kana_fits(r, s):
    """表記の中のかな（カタカナはひらがなにして）が、読みの中に同じ順で出てくるか。"""
    i = 0
    for c in s:
        if 'ぁ' <= c <= 'ゖ' or 'ァ' <= c <= 'ヶ':
            h = hira(c)
            j = r.find(h, i)
            if j < 0:
                return False
            i = j + 1
    return True


def ok_len(s):
    return 2 <= len(s) <= 25


def jawiki_hits(path):
    skip = ('ファイル:', 'Wikipedia:', 'Template:', 'Portal:', 'Help:', 'Category:', 'プロジェクト:', '曖昧さ回避')
    titles = set()
    with bz2.open(path, 'rt', encoding='utf-8') as f:
        for line in f:
            t = line.rstrip('\n').split(':', 2)[2]
            t = html.unescape(t).split(' (')[-1]
            if not ok_len(t) or t.startswith(skip):
                continue
            titles.add(norm(t))
    idx = sorted(titles)
    hits = {}
    n = len(idx)
    for i, t in enumerate(idx):
        c = 1
        # この記事名で始まる記事名の数（30 で打ち切り）
        while c <= 30 and i + c < n and idx[i + c].startswith(t):
            c += 1
        hits[t] = c
    return hits


def main(mozc, ut, out):
    noun = None
    with open(os.path.join(mozc, 'id.def'), encoding='utf-8') as f:
        for line in f:
            i, feat = line.rstrip('\n').split(' ', 1)
            if feat.startswith('名詞,一般,'):
                noun = i
                break
    have = set()
    for path in glob.glob(os.path.join(mozc, 'dictionary*.txt')):
        with open(path, encoding='utf-8') as f:
            for line in f:
                p = line.rstrip('\n').split('\t')
                if len(p) >= 5:
                    have.add((p[0], norm(p[4])))
    print('jawiki の記事名を読んでいます', file=sys.stderr)
    hits = jawiki_hits(os.path.join(ut, 'jawiki-index.txt.bz2'))
    best = {}
    for path in sorted(glob.glob(os.path.join(ut, 'mozcdic-ut-*.txt'))):
        with open(path, encoding='utf-8') as f:
            for line in f:
                p = line.rstrip('\n').split('\t')
                if len(p) != 5:
                    continue
                r, _, _, cost, s = p
                s = norm(s)
                if not r or not ok_len(s) or (r, s) in have or not kana_fits(r, s):
                    continue
                h = min(hits.get(s, 0), 30)
                cost = int(cost)
                if s.isascii():
                    if h == 0:
                        continue
                    cost = 9000 + cost // 20
                elif h == 0:
                    cost = 9000 + cost // 20
                elif h == 1:
                    cost = 8000 + cost // 20
                else:
                    cost = 8000 - h * 10
                k = (r, s)
                if k not in best or cost < best[k]:
                    best[k] = cost
    # 同じ読みで、別の表記の後ろに何かを足しただけのものを捨てる
    surf = {}
    for r, s in have:
        surf.setdefault(r, []).append(s)
    for (r, s) in best:
        surf.setdefault(r, []).append(s)
    drop = set()
    for (r, s) in best:
        for t in surf.get(r, ()):
            if len(t) >= 2 and len(t) < len(s) and s.startswith(t):
                drop.add((r, s))
                break
    for k in drop:
        del best[k]
    with open(out, 'w', encoding='utf-8') as f:
        for (r, s), c in sorted(best.items()):
            f.write(f'{r}\t{noun}\t{noun}\t{c}\t{s}\n')
    print('UT の語', len(best), file=sys.stderr)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2], sys.argv[3])
