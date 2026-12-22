"""지도 말 아이콘(PNG)을 만든다. 디자인 작업 전 임시 그림.
python3 tools/gen_icons.py  ->  assets/images/piece_*.png, token_*.png, presence_0..2.png
같은 이름의 PNG 로 바꿔 끼우면 게임이 그 그림을 쓴다.
"""
import math, os
from PIL import Image, ImageDraw, ImageFilter

S = 256           # 그리는 크기 (4배로 그린 뒤 줄임)
OUT = 96
HERE = os.path.dirname(os.path.abspath(__file__))
DST = os.path.join(HERE, "..", "assets", "images")
DARK = (14, 17, 22, 255)


def save(name, fill, shape, edge=DARK, over=None):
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
    if over:
        over(ImageDraw.Draw(img))
    img.resize((OUT, OUT), Image.LANCZOS).save(os.path.join(DST, name + ".png"))


def poly(pts):
    return lambda d, f: d.polygon([(x * S, y * S) for x, y in pts], fill=f)


def numeral(d, n, cy, f=(255, 255, 255, 255)):
    """로마 숫자 Ⅰ Ⅱ Ⅲ (세로 막대 n개)"""
    w, gap, h = S * .075, S * .05, S * .15
    x = S * .5 - (n * w + (n - 1) * gap) / 2
    for _ in range(n):
        d.rectangle([x, S * cy - h, x + w, S * cy + h], fill=f)
        x += w + gap


def explorer(d, f):   # 침식Ⅰ: 둥근 말
    d.ellipse([S * .12, S * .12, S * .88, S * .88], fill=f)


def town(d, f):       # 침식Ⅱ: 집
    d.polygon([(S * .5, S * .08), (S * .90, S * .40), (S * .90, S * .90), (S * .10, S * .90), (S * .10, S * .40)], fill=f)


def fort(d, f):       # 침식Ⅲ: 성
    d.rectangle([S * .10, S * .30, S * .90, S * .90], fill=f)
    for x in (.10, .40, .70):
        d.rectangle([S * x, S * .10, S * (x + .20), S * .32], fill=f)


def native(d, f):     # 주민: 사람 말
    d.ellipse([S * .32, S * .10, S * .68, S * .46], fill=f)
    d.pieslice([S * .16, S * .46, S * .84, S * 1.34], 180, 360, fill=f)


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


# ---------------------------------------------------------------- 땅 배경 (육각형, 바깥은 투명)
def terrain(name, base, line, pattern):
    """육각형 땅: 바탕색 위에 한 가지 선 색으로 옅은 무늬"""
    k, w, h = 3, 333, 384                       # 그리는 배율, 결과 크기 (너비:높이 = √3:2)
    W, H = w * k, h * k
    img = Image.new("RGB", (W, H), base)
    pattern(ImageDraw.Draw(img), W, H, line)
    # 가장자리를 살짝 어둡게
    shade = Image.new("L", (W // 8, H // 8), 90)
    ImageDraw.Draw(shade).ellipse([W // 8 * .02, H // 8 * .02, W // 8 * .98, H // 8 * .98], fill=0)
    shade = shade.filter(ImageFilter.GaussianBlur(18)).resize((W, H))
    img.paste((12, 5, 7), (0, 0), shade)
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).polygon([(W / 2, 0), (W, H * .25), (W, H * .75), (W / 2, H), (0, H * .75), (0, H * .25)], fill=255)
    img.putalpha(mask)
    img.resize((w, h), Image.LANCZOS).save(os.path.join(DST, "terrain_" + name + ".png"))


def p_garden(d, W, H, c):    # 정원: 장미 소용돌이
    def rose(x, y, r):
        for i, q in enumerate((1, .66, .34)):
            d.arc([x - r * q, y - r * q, x + r * q, y + r * q], 40 + i * 120, 330 + i * 120, fill=c, width=9)
    for x, y, r in ((.17, .30, 58), (.84, .31, 62), (.13, .66, 60), (.87, .68, 56), (.50, .90, 70), (.34, .80, 44), (.67, .80, 42), (.50, .10, 48)):
        rose(W * x, H * y, r)


def p_board(d, W, H, c):     # 체스판: 기울어진 칸
    q = 125
    for i in range(-2, 12):
        for j in range(-2, 14):
            if (i + j) % 2 == 0:
                x, y = i * q, j * q * .62
                d.polygon([(x, y - q * .62), (x + q, y), (x, y + q * .62), (x - q, y)], fill=c) if j % 2 == 0 else None


def p_pool(d, W, H, c):      # 웅덩이: 물결 고리
    for x, y in ((.22, .22), (.80, .80), (.20, .86), (.88, .26)):
        for r in (60, 120, 180):
            d.ellipse([W * x - r, H * y - r * .55, W * x + r, H * y + r * .55], outline=c, width=9)


def p_mushroom(d, W, H, c):  # 버섯숲: 버섯
    def m(x, y, r):
        d.pieslice([x - r, y - r * .9, x + r, y + r * .9], 180, 360, fill=c)
        d.rounded_rectangle([x - r * .22, y - 4, x + r * .22, y + r * .85], radius=r * .15, fill=c)
    for x, y, r in ((.14, .42, 92), (.86, .44, 98), (.26, .76, 80), (.76, .78, 86), (.50, .88, 74), (.50, .13, 76)):
        m(W * x, H * y, r)


if __name__ == "__main__":
    os.makedirs(DST, exist_ok=True)
    # 침식은 보라 말 + 로마 숫자, 얼룩은 검은 톤 + 밝은 테두리
    FOE, FOE_EDGE = (91, 55, 150, 255), (201, 174, 245, 255)
    INK, EDGE = (34, 34, 38, 255), (236, 232, 222, 255)
    save("piece_explorer", FOE, explorer, FOE_EDGE, lambda d: numeral(d, 1, 0.5))
    save("piece_town", FOE, town, FOE_EDGE, lambda d: numeral(d, 2, 0.62))
    save("piece_fort", FOE, fort, FOE_EDGE, lambda d: numeral(d, 3, 0.62))
    save("piece_native", (240, 200, 70, 255), native)
    save("piece_blight", INK, blight, EDGE)
    for i, c in enumerate([(240, 72, 92, 255), (143, 227, 255, 255), (255, 201, 92, 255)]):
        save("presence_%d" % i, c, presence)
    save("token_beast", (190, 150, 110, 255), beast)
    save("token_wilds", (90, 190, 90, 255), wilds)
    save("token_disease", (170, 110, 220, 255), disease)
    save("token_strife", (255, 120, 60, 255), strife)
    save("token_defend", (90, 150, 220, 255), defend)
    save("act_reclaim", (120, 200, 255, 255), act_reclaim)
    save("act_card", (245, 225, 170, 255), act_card)
    save("act_energy", (255, 210, 70, 255), act_energy)
    terrain("grass", (102, 112, 58), (128, 138, 78), p_garden)
    terrain("hill", (138, 90, 63), (112, 70, 50), p_board)
    terrain("wetland", (42, 97, 114), (76, 134, 150), p_pool)
    terrain("forest", (43, 74, 51), (62, 98, 66), p_mushroom)
    print("ok")
