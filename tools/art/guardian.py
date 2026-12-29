"""수호자 초상 다듬기. 사용: python guardian.py 원본폴더 결과폴더
배경이 투명한 정사각형 그림(재버워크, 체셔, 여왕, 애벌레 .png)의 희미한 잡티를 지우고 바닥을 맞춰 640x640 으로."""
import sys, os
from PIL import Image
src, out = sys.argv[1:3]
for name, id in (('재버워크', 'ember'), ('체셔', 'mist'), ('여왕', 'root'), ('애벌레', 'seed')):
    a = Image.open(os.path.join(src, name + '.png')).convert('RGBA')
    a.putalpha(a.getchannel('A').point(lambda v: 0 if v < 40 else v))
    a = a.crop(a.getchannel('A').point(lambda v: 255 * (v > 200)).getbbox()); k = 640 / max(a.size)
    a = a.resize((round(a.width * k), round(a.height * k)), Image.LANCZOS)
    b = Image.new('RGBA', (640, 640)); b.paste(a, ((640 - a.width) // 2, 640 - a.height))
    b.save(os.path.join(out, 'guardian_' + id + '.png'), optimize=True); print(name, a.size)
