"""평범해진 땅 그림: 지형 그림 네 장(terrain_*.png)을 흰 공책에 연필로 그린 것처럼 바꿔 plain_*.png 로 저장한다.
지형 그림을 새로 바꾸면 다시 돌린다:  python3 tools/art/pencil.py"""
import os
import numpy as np
from PIL import Image, ImageFilter

IMG = os.path.join(os.path.dirname(__file__), "..", "..", "assets", "images")
rng = np.random.default_rng(3)

for k in ("hill", "wetland", "grass", "forest"):
    src = Image.open(os.path.join(IMG, f"terrain_{k}.png")).convert("RGBA")
    alpha = np.asarray(src)[..., 3]
    c = np.asarray(src.convert("RGB").filter(ImageFilter.MedianFilter(5)).filter(ImageFilter.GaussianBlur(0.9)), float)
    # 연필선: 색이 바뀌는 곳. 두 번 그은 것처럼 살짝 어긋난 선을 겹친다
    def lines(c):
        gy, gx = np.gradient(c, axis=(0, 1))
        return np.clip((np.sqrt((gy ** 2 + gx ** 2).sum(2)) - 5) / 22, 0, 1)
    h, w = alpha.shape
    y, x = np.mgrid[0:h, 0:w]
    def noise(n, amp):
        return np.asarray(Image.fromarray((rng.random((n, n)) * 255).astype("uint8")).resize((w, h), Image.BICUBIC), float) / 255 * amp
    e = lines(c)
    dy, dx = (noise(9, 5) - 1).astype(int), (noise(9, 5) - 1).astype(int)
    again = e[np.clip(y + dy, 0, h - 1), np.clip(x + dx, 0, w - 1)]
    edge = np.maximum(e, again * 0.5)
    # 빗금: 바탕이 아닌 것(꽃, 버섯, 말)의 어두운 곳에만. 바탕은 빈 종이로 둔다
    base = np.median(c[(alpha > 200) & (y < h * 0.45)], axis=0)
    thing = np.clip((np.sqrt(((c - base) ** 2).sum(2)) - 26) / 14, 0, 1)
    dark = np.clip((150 - c.mean(2)) / 90, 0, 1)
    hatch = (0.5 + 0.5 * np.cos((x + y + noise(12, 6)) * 2 * np.pi / 6)) ** 2
    pressed = 0.72 + noise(40, 0.28) + rng.random((h, w)) * 0.16 - 0.16  # 종이 결
    line = 1 - edge * 0.88 * pressed
    shade = 1 - thing * dark * hatch * 0.6 * pressed
    grain = 1 - rng.random((h, w)) * 0.02
    ink = np.clip(line * shade * grain, 0.08, 1)
    paper = np.array([250, 249, 245.0]); lead = np.array([58, 58, 64.0])
    rgb = lead + (paper - lead) * ink[..., None]
    # 공책 줄
    rule = (y % 32 < 1.6)[..., None]
    rgb = np.where(rule, rgb * np.array([0.86, 0.86, 0.87]), rgb)
    out = np.dstack([np.clip(rgb, 0, 255), alpha]).astype("uint8")
    Image.fromarray(out).quantize(64, method=Image.Quantize.FASTOCTREE).save(os.path.join(IMG, f"plain_{k}.png"), optimize=True)
