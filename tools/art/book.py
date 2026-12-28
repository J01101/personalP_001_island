"""팝업북 원본 그림(투명 PNG, 1254x1254 정도) -> assets/images/map_book*.png (폭 1024)
사용: book.py 원본 결과. 땅이 먼저 보이게 뒤쪽 장식을 낮추고, 바깥 크림색 테두리와 전체 색을 가라앉힌다.
빈 책장 가운데(원본 y = 690)가 위에서 60% 자리에 온다 (MapView.PAGE). 필요: numpy, pillow, scipy, imagequant"""
import sys
import numpy as np, imagequant
from PIL import Image
from scipy.ndimage import distance_transform_edt as edt, uniform_filter as uf
CUT, TOP, MID, KEEP = 430, 130, 690, .85                # 장식과 책장의 경계, 장식 위쪽 끝, 빈 책장 가운데, 장식 높이 비율
x = np.asarray(Image.open(sys.argv[1]).convert('RGBA')).astype(np.float32); h, w = x.shape[:2]
solid = x[..., 3] > 200; ys = np.where(solid.sum(1) > 20)[0]; TOP = min(TOP, ys[0])
rgb = x[..., :3]; L = rgb.mean(-1); yy = np.mgrid[0:h, 0:w][0]
cream = np.clip((L - 150) / 35, 0, 1) * np.clip((rgb[..., 0] - rgb[..., 2] - 15) / 15, 0, 1)
rim = np.clip((30 - edt(solid)) / 8, 0, 1) * np.clip((500 - yy) / 40, 0, 1) * cream
rgb = rgb * (1 - rim[..., None] * (1 - np.array([.60, .56, .58])))
im = Image.fromarray(np.dstack([rgb, np.where(solid, 255, 0)]).clip(0, 255).astype(np.uint8), 'RGBA')
th = round((CUT - TOP) * KEEP); o = Image.new('RGBA', (w, th + h - CUT))
o.paste(im.crop((0, TOP, w, CUT)).convert('RGBa').resize((w, th), Image.LANCZOS).convert('RGBA'), (0, 0)); o.paste(im.crop((0, CUT, w, h)), (0, th))
a = np.asarray(o)[..., 3] > 200; ys = np.where(a.sum(1) > 20)[0]; xs = np.where(a.sum(0) > 20)[0]
o = o.crop((xs[0], ys[0], xs[-1] + 1, ys[-1] + 1)); c = MID - CUT + th - ys[0]; H = max(c / .6, (o.height - c) / .4)
p = Image.new('RGBA', (o.width, round(H))); p.paste(o, (0, round(H * .6 - c)))
p = p.convert('RGBa').resize((1024, round(1024 * p.height / p.width)), Image.LANCZOS).convert('RGBA'); A = p.getchannel('A')
b = Image.new('RGB', p.size, (150, 125, 95)); b.paste(p.convert('RGB'), (0, 0), A); b = np.asarray(b).astype(np.float32)
R = 3; m = np.stack([uf(b[..., k], R) for k in range(3)], -1); g = b.mean(-1); v = uf(g * g, R) - uf(g, R) ** 2; best = None   # 잔무늬를 면으로 묶는다
for dy in (-1, 1):
    for dx in (-1, 1):
        mm, vv = np.roll(m, (dy, dx), (0, 1)), np.roll(v, (dy, dx), (0, 1))
        if best is None: best, bv = mm.copy(), vv.copy()
        else: s = vv < bv; best[s] = mm[s]; bv[s] = vv[s]
g = (best @ np.array([.3, .59, .11]))[..., None]; b = 102 + (g + (best - g) * .8 - 128) * .68; b = b * .86 + np.array([70, 50, 72]) * .14
p = Image.fromarray(b.clip(0, 255).astype(np.uint8)).convert('RGBA'); p.putalpha(A)
imagequant.quantize_pil_image(p, dithering_level=.6, max_colors=256).save(sys.argv[2], optimize=True); print(sys.argv[2], p.size)
