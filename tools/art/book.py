"""팝업북 그림(투명 PNG) -> assets/images/map_book*.png (폭 1024). 사용: book.py 원본 결과 [빈 책장 가운데의 y (원본 픽셀)]
빈 책장 가운데가 위에서 60% 자리에 오게 위나 아래에 여백을 붙인다 (MapView.PAGE)"""
import sys, numpy as np
from PIL import Image
x = np.asarray(Image.open(sys.argv[1]).convert('RGBA')).copy(); m = x[..., 3] > 200; x[..., 3] = np.where(m, 255, 0)
ys = np.where(m.sum(1) > 20)[0]; xs = np.where(m.sum(0) > 20)[0]; t = Image.fromarray(x).crop((xs[0], ys[0], xs[-1] + 1, ys[-1] + 1))
if len(sys.argv) > 3:
    c = float(sys.argv[3]) - ys[0]; h = max(c / .6, (t.height - c) / .4); o = Image.new('RGBA', (t.width, round(h))); o.paste(t, (0, round(h * .6 - c))); t = o
t.convert('RGBa').resize((1024, round(1024 * t.height / t.width)), Image.LANCZOS).convert('RGBA').save(sys.argv[2])
