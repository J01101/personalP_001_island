"""처음 화면 배경: 위아래가 단색인 세로 그림을 720x1600 으로. 사용: python title.py 원본.png 결과.png [배율] [그림 가운데 높이 0~1]"""
import sys
from PIL import Image, ImageFilter
src, out = sys.argv[1:3]; k = float(sys.argv[3]) if len(sys.argv) > 3 else 1; mid = float(sys.argv[4]) if len(sys.argv) > 4 else 0.49
W, H = 720, 1600
im = Image.open(src).convert('RGB'); w = round(W * k); im = im.resize((w, round(im.height * w / im.width)), Image.LANCZOS)
im = im.crop(((w - W) // 2, 0, (w - W) // 2 + W, im.height)); y = round(H * mid - im.height * 0.49)
page = Image.new('RGB', (W, H)); row = lambda r: im.crop((0, r, W, r + 8)).resize((1, 1), Image.BOX).resize((W, 1))
top, low = row(0).getpixel((0, 0)), row(im.height - 8).getpixel((0, 0))
page.paste(top, (0, 0, W, H // 2)); page.paste(low, (0, H // 2, W, H))
fade = Image.new('L', im.size, 255); px = fade.load()  # 이어 붙인 자리가 안 보이게 위아래 60줄을 섞는다
for r in range(60):
    for x in range(W): px[x, r] = px[x, im.height - 1 - r] = r * 255 // 60
page.paste(im, (0, y), fade); page.save(out, optimize=True)
