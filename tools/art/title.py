"""처음 화면 그림 자르기. 사용: python title.py 원본폴더 결과폴더
원본: 문-1.png(닫힌 문), 문-1-문짝없음.png(문틀 안이 검은 같은 그림), 터널-5.png, 띠-장미.png, 띠-버섯.png, 제목-영어.png
책 표지(title_cover, title_strap)는 title_cover.html 을 540x1200 창에서 배율 4/3 로 찍는다 (?p=cover, ?p=strap)."""
import sys, os
from PIL import Image, ImageDraw, ImageFilter
src, out = sys.argv[1:3]; op = lambda n: Image.open(os.path.join(src, n + '.png'))
def save(im, n, **k): im.save(os.path.join(out, 'title_' + n), **k); print(n, im.size)
closed, empty = op('문-1').convert('RGB'), op('문-1-문짝없음').convert('L')
# 문구멍: 검은 곳의 줄마다 왼쪽과 오른쪽 끝 (안에 남은 금 조각은 메운다)
hole = Image.new('L', closed.size, 0); d = ImageDraw.Draw(hole); px = empty.load(); cx, top, low = 420, 0, 0
for y in range(800, 1400):
    l = r = None
    for x in range(250, 590):
        if px[x, y] < 6: l = x if l is None else l; r = x
    if l is not None and r - l > 60: d.line((l, y, r, y), fill=255); top = top or y; low = y
hole = hole.filter(ImageFilter.GaussianBlur(1)); box = (250, top - 3, 586, low + 3); print('문 자리', box)
save(closed, 'door.jpg', quality=88)
part = (236, 736, 604, 1479); frame = closed.crop(part); frame.putalpha(hole.crop(part).point(lambda v: 255 - v)); save(frame, 'frame.png', optimize=True)  # 책 앞을 가리는 문틀
leaf = closed.convert('RGB'); leaf.putalpha(hole.filter(ImageFilter.MaxFilter(3))); save(leaf.crop(box), 'leaf.png', optimize=True)
save(op('터널-5').convert('RGB'), 'tunnel.jpg', quality=88)
for a, b in (('띠-장미', 'bush1'), ('띠-버섯', 'bush2'), ('제목-영어', 'name')):
    im = op(a).convert('RGBA'); al = im.getchannel('A').point(lambda v: 0 if v < 40 else v); im.putalpha(al)
    im = im.crop(al.point(lambda v: 255 if v > 200 else 0).getbbox()); w = 720 if b == 'name' else 1086
    save(im.resize((w, round(im.height * w / im.width)), Image.LANCZOS), b + '.png', optimize=True)
