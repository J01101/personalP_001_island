"""지도 타일(맞물린 판 조각)의 부품 그림을 만든다 (assets/images/tile_*.png, 333x384).
tile_mask: 육각형 (흰색, 게임에서 색을 입힘) / tile_rim: 이웃과 함께 쓰는 색 테두리 / tile_line: 테두리의 어두운 윤곽과 안쪽 그늘 / tile_shadow: 책 위의 그림자
필요: numpy, pillow, scipy"""
import sys
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as blur
W, H, S, OUT = 333, 384, 3, sys.argv[1] if len(sys.argv) > 1 else 'assets/images/'
w, h = W * S, H * S
y, x = np.mgrid[0:h, 0:w] + .5
u, v = np.abs(x - w / 2) / (h / 2), (y - h / 2) / (h / 2)
d = np.maximum(u, u * .5 + np.abs(v) * 3 ** .5 / 2) - 3 ** .5 / 2       # 안쪽이 음수, 변까지의 거리 (반지름 = 1)
px = 2 / h
RIM = .088
step = lambda e: np.clip(.5 + e / px, 0, 1)
band = lambda lo, hi: step(d + hi) * step(-lo - d)                       # 변에서 lo..hi 만큼 안쪽
def save(name, rgb, al):
    o = np.zeros((h, w, 4), np.float32); o[..., :3] = rgb; o[..., 3] = np.clip(al, 0, 1) * 255
    Image.fromarray(o.round().clip(0, 255).astype(np.uint8)).convert('RGBa').resize((W, H), Image.LANCZOS).convert('RGBA').save(OUT + name + '.png')
save('tile_mask', 255, step(-d))
grain = blur(np.random.default_rng(3).normal(0, 1, (h, w)), 1.6); grain /= grain.std()
top = np.clip(-v, -1, 1)                                                # 위쪽 변이 조금 밝다
save('tile_rim', np.clip(232 + 16 * top + 5 * grain, 0, 255)[..., None], band(0, RIM))
inner = np.clip(-d - RIM, 0, None); shade = np.exp(-inner / .055) * step(-RIM - d) * (.62 + .3 * top)  # 그림이 테두리보다 안으로 들어가 보이게
line = np.maximum(band(0, .012), band(RIM - .004, RIM + .022))
save('tile_line', np.array([22, 12, 26]), np.maximum(line * .92, shade))
save('tile_shadow', np.array([30, 14, 20]), blur(step(-d - .13), 26) * .85)
