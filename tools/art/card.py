"""카드 삽화와 카드 틀 조각 만들기.
삽화:  python tools/art/card.py 묶음그림.png id1 id2 ...   (흰 띠로 나뉜 칸을 왼쪽 위부터 차례로 잘라 assets/images/card_<id>.jpg 로)
"""
import os, sys
import numpy as np
from PIL import Image
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'assets', 'images')

def runs(blank, least):
    out, s = [], None
    for i, b in enumerate(list(blank) + [True]):
        if not b and s is None: s = i
        if b and s is not None:
            if i - s > least: out.append((s, i))
            s = None
    return out

def cells(path):
    im = Image.open(path).convert('RGB'); a = np.asarray(im).min(2) > 212
    xs, ys = runs(a.mean(0) > .9, im.width // 10), runs(a.mean(1) > .9, im.height // 20)
    return [im.crop((x0 + 3, y0 + 3, x1 - 3, y1 - 3)) for y0, y1 in ys for x0, x1 in xs]

if __name__ == '__main__':
    cs, ids = cells(sys.argv[1]), sys.argv[2:]
    print(len(cs), '칸')
    for c, i in zip(cs, ids):
        if i != '-': c.resize((500, round(500 * c.height / c.width)), Image.LANCZOS).save(os.path.join(OUT, 'card_%s.jpg' % i), quality=86, optimize=True)
