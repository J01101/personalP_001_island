"""찢어진 종이 덧그림(현실화)을 땅 타일 크기(333x384)로 맞춘다. 원본은 육각형의 양쪽 옆변이 그림의 맨 왼쪽과 맨 오른쪽에 닿는 투명 PNG.
사용: tear.py 원본 결과 [배율]   (배율: 양쪽 아래 모서리에 붙인 채 찢긴 자리를 키운다)
필요: numpy, pillow"""
import sys
import numpy as np
from PIL import Image
W, H = 333, 384
src, out, k = sys.argv[1], sys.argv[2], float(sys.argv[3]) if len(sys.argv) > 3 else 1
a = np.array(Image.open(src).convert('RGBA')); a[a[..., 3] < 40] = 0                    # 흩어진 점 지우기
solid = a[..., 3] > 200; xs = np.where(solid.any(0))[0]; x0, x1 = xs[0], xs[-1] + 1
corner = max(np.where(solid[:, x])[0][-1] for x in (x0 + 2, x1 - 3))                    # 옆변이 끝나는 높이 = 타일 높이의 3/4
im, z, mid = Image.fromarray(a).convert('RGBa'), W / (x1 - x0) * k, (x0 + x1) // 2
o = np.zeros((H, W, 4), np.uint8)
for box, left in ((x0, mid), True), ((mid, x1), False):
    half = im.crop((box[0], 0, box[1], im.height))
    half = half.resize((round(half.width * z), round(half.height * z)), Image.LANCZOS)
    c = Image.new('RGBa', (W, H)); c.paste(half, (0 if left else W - half.width, round(H * .75 - corner * z)))
    o = np.maximum(o, np.array(c.convert('RGBA')))
y, x = np.mgrid[0:H, 0:W] + .5
o[np.abs(y - H / 2) > H / 2 - np.abs(x - W / 2) * H / 2 / W] = 0                        # 육각형 밖
f, lum = o.astype(float), o[..., :3].mean(-1)                                             # 어두운 바닥을 밝은 콘크리트로 (금은 어둡게). 종이의 크림색은 그대로
paper = ((f[..., 0] - f[..., 2] > 22) & (lum > 110))[..., None]
low, high = np.array([44, 48, 56]), np.array([206, 211, 217])
f[..., :3] = np.where(paper, f[..., :3], low + (high - low) * np.clip((lum - 28) / 50, 0, 1)[..., None] ** 1.3)
Image.fromarray(f.clip(0, 255).astype(np.uint8)).save(out)
