"""지도 타일의 볼록한 느낌을 내는 부품 그림을 만든다 (assets/images/tile_*.png, 333x384).
tile_mask: 모서리가 둥근 육각형 (흰색, 게임에서 색을 입힘) / tile_rim: 테두리 / tile_gloss: 빛과 그늘 / tile_shadow: 책 위의 그림자
필요: numpy, pillow, scipy"""
import sys
import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt as edt, gaussian_filter as blur
W, H, S, OUT = 333, 384, 2, sys.argv[1] if len(sys.argv) > 1 else 'assets/images/'
w, h = W * S, H * S
y, x = np.mgrid[0:h, 0:w] + .5
u, v = (x - w / 2) / (h / 2), (y - h / 2) / (h / 2)          # 꼭짓점까지 = 1
def sdf(r, c):                                                 # 둥근 육각형: 안쪽이 음수
    q = r - c * 2 / 3 ** .5
    a = np.maximum(np.abs(u), np.abs(u) * .5 + np.abs(v) * 3 ** .5 / 2) - q * 3 ** .5 / 2
    m = a <= 0
    return edt(~m) / (h / 2) - edt(m) / (h / 2) - c
d = sdf(1, .14); px = 2 / h
a = np.clip(.5 - d / px, 0, 1)
def save(name, rgb, al):
    o = np.zeros((h, w, 4), np.float32); o[..., :3] = rgb; o[..., 3] = al * 255
    Image.fromarray(o.round().clip(0, 255).astype(np.uint8)).convert('RGBa').resize((W, H), Image.LANCZOS).convert('RGBA').save(OUT + name + '.png')
save('tile_mask', 255, a)
save('tile_rim', 255, a * np.clip((d + .085) / px + .5, 0, 1))
t = np.clip(-d / .17, 0, 1); z = np.sqrt(1 - (1 - t) ** 2) * .17          # 가장자리로 갈수록 둥글게 떨어지는 유약
z = blur(z, 3); gy, gx = np.gradient(z, px)
n = np.stack([-gx, -gy, np.ones_like(z)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True)
L = np.array([-.35, -.75, .62]); L /= np.linalg.norm(L); s = n @ L - L[2]
hv = L + [0, 0, 1]; hv /= np.linalg.norm(hv); spec = np.clip(n @ hv, 0, 1) ** 60
sheen = np.clip(1 - np.hypot(u + .12, (v + .95) * 1.15) / .95, 0, 1) ** 1.4 * .20     # 위쪽의 은은한 반사
light = np.clip(np.clip(s, 0, 1) * .75 + spec * .38 + sheen, 0, .85); dark = np.clip(-s, 0, 1) * .75
al = np.maximum(light, dark); save('tile_gloss', np.where(light >= dark, 255, 12)[..., None], blur(al, 1) * a)
sh = blur(np.clip(.5 - (sdf(.88, .14)) / px, 0, 1), 22); save('tile_shadow', 0, np.clip(sh, 0, 1))
m = np.asarray(Image.open(OUT + 'tile_mask.png'))[..., 3]
for k in ('forest', 'grass', 'wetland', 'hill'):              # 지형 그림도 같은 둥근 모서리로
    t = np.asarray(Image.open(OUT + 'terrain_' + k + '.png').convert('RGBA')).copy(); t[..., 3] = np.minimum(t[..., 3], m); Image.fromarray(t).save(OUT + 'terrain_' + k + '.png')
