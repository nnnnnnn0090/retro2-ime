#!/usr/bin/env python3
"""Mozc のオープンな辞書から、IME が読む dict.bin と conn.bin を作る。

使い方: python3 -I build_dict.py <mozc dictionary_oss のフォルダ> <出力フォルダ> [足す辞書ファイル（Mozc と同じ形）...]

dict.bin（リトルエンディアン）
  magic "R2D1", nReadings, nEntries, nReadChars, nSurfChars  (int32 x4)
  readOff[nReadings+1]  int32  読みの開始位置（readChars の中の文字数）
  entStart[nReadings+1] int32  その読みの最初の語の番号
  readChars[nReadChars] uint16 読み（UTF-16、文字コード順に並べたもの）
  entries[nEntries]     12 バイト: lid u16, rid u16, cost i16, sf u16, surfOff u32
                        sf の上位 2 ビット: 0=表記は surfChars[surfOff:+len], 1=読みと同じ, 2=読みのカタカナ
                        sf の下位 14 ビット: 表記の長さ
  surfChars[nSurfChars] uint16
  （読みごとの語は cost の小さい順）
conn.bin: magic "R2C1", n (int32), cost[n*n] int16  （前の語の rid * n + 次の語の lid）
"""
import sys, os, struct, glob
from array import array

def kata(s):
    return ''.join(chr(ord(c) + 0x60) if 'ぁ' <= c <= 'ゖ' else c for c in s)

def main(src, out, extra=()):
    d = {}
    n = 0
    for path in sorted(glob.glob(os.path.join(src, 'dictionary*.txt'))) + list(extra):
        with open(path, encoding='utf-8') as f:
            for line in f:
                p = line.rstrip('\n').split('\t')
                if len(p) != 5:
                    continue
                r, lid, rid, cost, s = p
                if not r or not s or len(s) >= 1 << 14:
                    continue
                if any(ord(c) > 0xffff for c in r + s):
                    continue
                d.setdefault(r, []).append((int(cost), int(lid), int(rid), s))
                n += 1
    readings = sorted(d)
    readOff = array('i'); entStart = array('i'); readChars = []
    ent = bytearray(); surf = []; surfIdx = {}; surfLen = 0
    pos = 0; e = 0
    for r in readings:
        readOff.append(pos); entStart.append(e)
        readChars.append(r); pos += len(r)
        seen = set()
        for cost, lid, rid, s in sorted(d[r]):
            key = (lid, rid, s)
            if key in seen:
                continue
            seen.add(key)
            if s == r:
                sf, off = (1 << 14) | len(s), 0
            elif s == kata(r):
                sf, off = (2 << 14) | len(s), 0
            else:
                off = surfIdx.get(s)
                if off is None:
                    off = surfLen; surfIdx[s] = off; surf.append(s); surfLen += len(s)
                sf = len(s)
            cost = max(-32768, min(32767, cost))
            ent += struct.pack('<HHhHI', lid, rid, cost, sf, off)
            e += 1
    readOff.append(pos); entStart.append(e)
    rc = ''.join(readChars).encode('utf-16-le')
    sc = ''.join(surf).encode('utf-16-le')
    with open(os.path.join(out, 'dict.bin'), 'wb') as f:
        f.write(b'R2D1' + struct.pack('<iiii', len(readings), e, len(rc) // 2, len(sc) // 2))
        f.write(readOff.tobytes()); f.write(entStart.tobytes())
        f.write(rc); f.write(ent); f.write(sc)
    with open(os.path.join(src, 'connection_single_column.txt')) as f:
        size = int(f.readline())
        vals = array('h', (max(-32768, min(32767, int(x))) for x in f))
    assert len(vals) == size * size, (len(vals), size)
    with open(os.path.join(out, 'conn.bin'), 'wb') as f:
        f.write(b'R2C1' + struct.pack('<i', size)); f.write(vals.tobytes())
    # pos.bin: 品詞 ID ごとに 1 バイト（ビットの意味は下を参照）。下位 2 ビット: 1=前の語にくっつく（助詞・助動詞・接尾・非自立）、2=次の語にくっつく（接頭詞）、0=自立
    cls = bytearray(size)
    with open(os.path.join(src, 'id.def'), encoding='utf-8') as f:
        for line in f:
            i, feat = line.split(' ', 1)
            a = feat.split(',')
            c = 0
            if a[0] in ('助詞', '助動詞') or a[1] in ('接尾', '非自立') or a[0] == '記号' and a[1] in ('句点', '読点', '括弧閉'):
                c = 1
            elif a[0] == '接頭詞' or a[0] == '記号' and a[1] == '括弧開':
                c = 2
            # 4: 予測に出さない（助詞などのくっつく語と、基本形以外の活用形）
            if c == 1 or (len(a) > 5 and a[5] not in ('*', '基本形')):
                c |= 4
            # 8: 人名・地名・組織名（予測や候補の並びで後ろに回す）
            if a[0] == '名詞' and a[1] == '固有名詞' and a[2] in ('人名', '地域', '組織'):
                c |= 8
            cls[int(i)] = c
    with open(os.path.join(out, 'pos.bin'), 'wb') as f:
        f.write(bytes(cls))
    print('readings', len(readings), 'entries', e, 'lines', n, 'surfchars', len(sc) // 2, 'conn', size)

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2], sys.argv[3:])
