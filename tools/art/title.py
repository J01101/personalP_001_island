"""처음 화면 그림 자르기. 사용: python title.py 원본폴더 결과폴더
원본: 띠-장미.png, 제목-영어.png"""
import sys, os
from PIL import Image
src, out = sys.argv[1:3]; op = lambda n: Image.open(os.path.join(src, n + '.png'))
def save(im, n, **k): im.save(os.path.join(out, 'title_' + n), **k); print(n, im.size)
for a, b in (('띠-장미', 'bush1'), ('제목-영어', 'name')):
    im = op(a).convert('RGBA'); al = im.getchannel('A').point(lambda v: 0 if v < 40 else v); im.putalpha(al)
    im = im.crop(al.point(lambda v: 255 if v > 200 else 0).getbbox()); w = 720 if b == 'name' else 1086
    save(im.resize((w, round(im.height * w / im.width)), Image.LANCZOS), b + '.png', optimize=True)
