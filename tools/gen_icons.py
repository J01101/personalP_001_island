"""지도 말 아이콘(PNG)을 만든다. 디자인 작업 전 임시 그림.
python3 tools/gen_icons.py  ->  assets/images/piece_*.png, token_*.png, presence_0..2.png
같은 이름의 PNG 로 바꿔 끼우면 게임이 그 그림을 쓴다.
"""
import math, os
from PIL import Image, ImageDraw, ImageFilter

S = 256           # 그리는 크기 (4배로 그린 뒤 줄임)
OUT = 64
HERE = os.path.dirname(os.path.abspath(__file__))
DST = os.path.join(HERE, "..", "assets", "images")
DARK = (14, 17, 22, 255)


def save(name, fill, shape, edge=DARK):
    mask = Image.new("L", (S, S), 0)
    shape(ImageDraw.Draw(mask), 255)
    outline = mask.filter(ImageFilter.MaxFilter(21))   # 어두운 테두리 (줄였을 때 약 2.5px)
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    img.paste(edge, (0, 0), outline)
    color = Image.new("RGBA", (S, S), fill)
    img.paste(color, (0, 0), mask)
    # 위쪽을 살짝 밝게 (입체감)
    hi = Image.new("L", (S, S), 0)
    ImageDraw.Draw(hi).rectangle([0, 0, S, S * 0.45], fill=46)
    hi = Image.composite(hi, Image.new("L", (S, S), 0), mask)
    img.paste((255, 255, 255, 255), (0, 0), hi)
    img.resize((OUT, OUT), Image.LANCZOS).save(os.path.join(DST, name + ".png"))


def poly(pts):
    return lambda d, f: d.polygon([(x * S, y * S) for x, y in pts], fill=f)


def explorer(d, f):   # 사람 (머리 + 몸통)
    d.ellipse([S * .36, S * .12, S * .64, S * .40], fill=f)
    d.polygon([(S * .5, S * .38), (S * .76, S * .88), (S * .24, S * .88)], fill=f)


def town(d, f):       # 집
    d.polygon([(S * .5, S * .14), (S * .88, S * .48), (S * .12, S * .48)], fill=f)
    d.rectangle([S * .22, S * .46, S * .78, S * .86], fill=f)


def fort(d, f):       # 성
    d.rectangle([S * .14, S * .34, S * .86, S * .88], fill=f)
    for x in (.14, .40, .66):
        d.rectangle([S * x, S * .16, S * (x + .20), S * .36], fill=f)


def native(d, f):     # 원주민: 둥근 천막
    d.pieslice([S * .12, S * .22, S * .88, S * 1.30], 180, 360, fill=f)
    d.rectangle([S * .12, S * .74, S * .88, S * .86], fill=f)


def blight(d, f):     # 황폐: 깨진 땅 (톱니 원)
    pts = []
    for i in range(16):
        a = math.pi * 2 * i / 16
        r = .40 if i % 2 == 0 else .26
        pts.append((.5 + r * math.cos(a), .5 + r * math.sin(a)))
    poly(pts)(d, f)


def presence(d, f):   # 정령 존재: 마름모
    poly([(.5, .08), (.90, .5), (.5, .92), (.10, .5)])(d, f)


def beast(d, f):      # 짐승: 발자국
    d.ellipse([S * .28, S * .46, S * .72, S * .86], fill=f)
    for cx, cy in ((.18, .40), (.38, .20), (.62, .20), (.82, .40)):
        d.ellipse([S * (cx - .10), S * (cy - .11), S * (cx + .10), S * (cy + .11)], fill=f)


def wilds(d, f):      # 덤불: 나무
    d.polygon([(S * .5, S * .08), (S * .86, S * .62), (S * .14, S * .62)], fill=f)
    d.rectangle([S * .42, S * .58, S * .58, S * .90], fill=f)


def disease(d, f):    # 열병: 물방울
    d.ellipse([S * .22, S * .38, S * .78, S * .90], fill=f)
    d.polygon([(S * .5, S * .08), (S * .76, S * .56), (S * .24, S * .56)], fill=f)


def strife(d, f):     # 분열: 번개
    poly([(.58, .06), (.22, .54), (.46, .54), (.36, .94), (.80, .40), (.54, .40), (.66, .06)])(d, f)


def defend(d, f):     # 방어: 방패
    d.polygon([(S * .14, S * .14), (S * .86, S * .14), (S * .86, S * .50), (S * .5, S * .92), (S * .14, S * .50)], fill=f)


def act_reclaim(d, f):  # 회수: 둥근 화살표
    d.arc([S * .16, S * .16, S * .84, S * .84], 40, 320, fill=f, width=int(S * .16))
    d.polygon([(S * .70, S * .02), (S * .98, S * .30), (S * .62, S * .40)], fill=f)


def act_card(d, f):     # 새 카드: 카드 두 장
    d.rounded_rectangle([S * .14, S * .18, S * .62, S * .86], radius=S * .06, fill=f)
    d.rounded_rectangle([S * .40, S * .10, S * .88, S * .78], radius=S * .06, fill=f)


def act_energy(d, f):   # 에너지: 해 (원 + 빛살)
    d.ellipse([S * .30, S * .30, S * .70, S * .70], fill=f)
    for k in range(8):
        a = k * math.pi / 4
        cx, cy = S * .5 + math.cos(a) * S * .36, S * .5 + math.sin(a) * S * .36
        d.ellipse([cx - S * .07, cy - S * .07, cx + S * .07, cy + S * .07], fill=f)


if __name__ == "__main__":
    os.makedirs(DST, exist_ok=True)
    # 침략자와 황폐는 같은 편: 검은 톤 + 밝은 테두리, 모양으로 구분
    INK, EDGE = (34, 34, 38, 255), (236, 232, 222, 255)
    save("piece_explorer", INK, explorer, EDGE)
    save("piece_town", INK, town, EDGE)
    save("piece_fort", INK, fort, EDGE)
    save("piece_native", (240, 200, 70, 255), native)
    save("piece_blight", INK, blight, EDGE)
    for i, c in enumerate([(255, 138, 61, 255), (143, 227, 255, 255), (185, 224, 122, 255)]):
        save("presence_%d" % i, c, presence)
    save("token_beast", (190, 150, 110, 255), beast)
    save("token_wilds", (90, 190, 90, 255), wilds)
    save("token_disease", (170, 110, 220, 255), disease)
    save("token_strife", (255, 120, 60, 255), strife)
    save("token_defend", (90, 150, 220, 255), defend)
    save("act_reclaim", (120, 200, 255, 255), act_reclaim)
    save("act_card", (245, 225, 170, 255), act_card)
    save("act_energy", (255, 210, 70, 255), act_energy)
    print("ok")
