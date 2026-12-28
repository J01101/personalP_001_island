"""투명 PNG 장식 -> 바닥의 크림색 띠를 자르고 부드러운 그림자를 붙인다. 사용: prop.py 원본 결과"""
import sys, numpy as np
from PIL import Image, ImageFilter
x = np.asarray(Image.open(sys.argv[1]).convert('RGBA')).copy(); m = x[..., 3] > 200; x[..., 3] = np.where(m, 255, 0)
ys = np.where(m.sum(1) > 20)[0]; xs = np.where(m.sum(0) > 20)[0]; hh = ys[-1] - ys[0]
t = Image.fromarray(x).crop((xs[0], ys[0], xs[-1] + 1, ys[-1] + 1 - round(hh * .045))).convert('RGBa'); k = 400 / t.width
t = t.resize((400, round(t.height * k)), Image.LANCZOS).convert('RGBA'); P = 28
o = Image.new('RGBA', (t.width + 2 * P, t.height + P), (40, 20, 24, 0)); a = Image.new('L', o.size); a.paste(t.getchannel('A').point(lambda q: q * 6 // 10), (P + 7, P + 7)); o.putalpha(a.filter(ImageFilter.GaussianBlur(9)))
o.alpha_composite(t, (P, P)); o.save(sys.argv[2])
