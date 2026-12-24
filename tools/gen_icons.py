"""지도 말 아이콘(PNG)을 만든다. 디자인 작업 전 임시 그림.
python3 tools/gen_icons.py  ->  assets/images/piece_*.png, token_*.png, act_*.png, presence_0..2.png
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


def act_damage(d, f):   # 피해: 발톱 자국 세 줄
    for x in (.10, .36, .62):
        d.polygon([(S * (x + .22), S * .06), (S * (x + .30), S * .16), (S * (x + .12), S * .94), (S * (x + .02), S * .70)], fill=f)


def act_fear(d, f):     # 혼란: 소용돌이
    pts = []
    for i in range(0, 61):
        a = i / 60 * math.pi * 4.2
        r = .05 + .36 * i / 60
        pts.append((S * (.5 + r * math.cos(a)), S * (.5 + r * math.sin(a))))
    d.line(pts, fill=f, width=int(S * .11), joint="curve")
    for x, y in (pts[0], pts[-1]):
        d.ellipse([x - S * .055, y - S * .055, x + S * .055, y + S * .055], fill=f)


def act_push(d, f):     # 밀어내기: 벽에서 멀어지는 화살표
    d.rectangle([S * .08, S * .16, S * .20, S * .84], fill=f)
    d.rectangle([S * .28, S * .40, S * .62, S * .60], fill=f)
    d.polygon([(S * .58, S * .20), (S * .94, S * .50), (S * .58, S * .80)], fill=f)


def act_pull(d, f):     # 끌어오기: 벽으로 다가오는 화살표
    d.rectangle([S * .08, S * .16, S * .20, S * .84], fill=f)
    d.rectangle([S * .58, S * .40, S * .94, S * .60], fill=f)
    d.polygon([(S * .62, S * .20), (S * .26, S * .50), (S * .62, S * .80)], fill=f)


def act_down(d, f):     # 격하: 아래 화살표 두 개
    for y in (.08, .46):
        d.polygon([(S * .12, S * y), (S * .5, S * (y + .26)), (S * .88, S * y), (S * .88, S * (y + .20)), (S * .5, S * (y + .46)), (S * .12, S * (y + .20))], fill=f)


def act_fast(d, f):     # 빠르게: 오른쪽 화살표 두 개
    for x in (.08, .46):
        d.polygon([(S * x, S * .12), (S * (x + .26), S * .5), (S * x, S * .88), (S * (x + .20), S * .88), (S * (x + .46), S * .5), (S * (x + .20), S * .12)], fill=f)


def slash(d):           # 막기: 흰 빗금
    d.line([S * .12, S * .88, S * .88, S * .12], fill=(14, 17, 22, 255), width=int(S * .17))
    d.line([S * .14, S * .86, S * .86, S * .14], fill=(255, 255, 255, 255), width=int(S * .09))


def cross(d):           # 없애기: 흰 가위표
    for a, b in (((.18, .18), (.82, .82)), ((.18, .82), (.82, .18))):
        d.line([S * a[0], S * a[1], S * b[0], S * b[1]], fill=(14, 17, 22, 255), width=int(S * .17))
    for a, b in (((.20, .20), (.80, .80)), ((.20, .80), (.80, .20))):
        d.line([S * a[0], S * a[1], S * b[0], S * b[1]], fill=(255, 255, 255, 255), width=int(S * .09))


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
    img.paste((10, 7, 20), (0, 0), shade)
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


# ---------------------------------------------------------------- 카드 그림 (시나리오 그림이 나오기 전 임시)
def card_bg():
    """카드 그림칸 바탕: 가운데서 퍼지는 빛살 (회색. 게임이 빠름·느림 색을 입힌다)"""
    n = 1024
    img = Image.new("RGB", (n, n), (112, 112, 112))
    d = ImageDraw.Draw(img)
    for i in range(0, 32, 2):
        a, b = i * math.pi / 16, (i + 1) * math.pi / 16
        d.polygon([(n / 2, n / 2), (n / 2 + n * math.cos(a), n / 2 + n * math.sin(a)), (n / 2 + n * math.cos(b), n / 2 + n * math.sin(b))], fill=(168, 168, 168))
    img.resize((256, 256), Image.LANCZOS).save(os.path.join(DST, "card_art_bg.png"))


def m_heart(d, f):
    d.ellipse([S * .17, S * .30, S * .53, S * .66], fill=f)
    d.ellipse([S * .47, S * .30, S * .83, S * .66], fill=f)
    d.polygon([(S * .195, S * .56), (S * .805, S * .56), (S * .5, S * .93)], fill=f)


def m_spade(d, f):
    d.polygon([(S * .5, S * .08), (S * .80, S * .46), (S * .20, S * .46)], fill=f)
    d.ellipse([S * .15, S * .38, S * .52, S * .75], fill=f)
    d.ellipse([S * .48, S * .38, S * .85, S * .75], fill=f)
    d.polygon([(S * .5, S * .55), (S * .64, S * .93), (S * .36, S * .93)], fill=f)


def m_club(d, f):
    for x, y in ((.5, .28), (.30, .57), (.70, .57)):
        d.ellipse([S * (x - .19), S * (y - .19), S * (x + .19), S * (y + .19)], fill=f)
    d.polygon([(S * .5, S * .42), (S * .64, S * .93), (S * .36, S * .93)], fill=f)


def m_diamond(d, f):
    poly([(.5, .06), (.82, .5), (.5, .94), (.18, .5)])(d, f)


def over_crown(d):       # 하트 여왕: 왕관
    d.polygon([(S * x, S * y) for x, y in ((.30, .34), (.24, .08), (.39, .20), (.5, .04), (.61, .20), (.76, .08), (.70, .34))], fill=(208, 174, 118, 255), outline=(60, 36, 14, 255), width=4)


def over_eye(d):         # 재버워크: 세로 눈동자
    d.ellipse([S * .30, S * .44, S * .70, S * .68], fill=(255, 201, 92, 255))
    d.ellipse([S * .46, S * .44, S * .54, S * .68], fill=(30, 12, 24, 255))


def over_grin(d):        # 체셔 고양이: 웃는 입
    d.chord([S * .24, S * .38, S * .76, S * .74], 10, 170, fill=(245, 240, 230, 255))
    for x in (.36, .45, .55, .64):
        d.line([S * x, S * .56, S * x, S * .74], fill=(34, 60, 76, 255), width=5)


def over_smoke(d):       # 애벌레: 물담배 연기 고리
    for r in (.20, .12, .05):
        d.arc([S * (.5 - r), S * (.5 - r), S * (.5 + r), S * (.5 + r)], 30, 340, fill=(245, 240, 230, 255), width=9)


def el_fire(d, f):
    d.ellipse([S * .22, S * .40, S * .78, S * .94], fill=f)
    d.polygon([(S * .56, S * .04), (S * .77, S * .60), (S * .24, S * .60), (S * .30, S * .32), (S * .42, S * .42)], fill=f)


def el_time(d, f):       # 모래시계
    d.polygon([(S * .18, S * .08), (S * .82, S * .08), (S * .5, S * .52)], fill=f)
    d.polygon([(S * .18, S * .92), (S * .82, S * .92), (S * .5, S * .48)], fill=f)


def el_star(d, f):
    poly([(.5 + (.46 if i % 2 == 0 else .19) * math.sin(math.pi * i / 5), .52 - (.46 if i % 2 == 0 else .19) * math.cos(math.pi * i / 5)) for i in range(10)])(d, f)


def el_shadow(d, f):     # 초승달
    d.ellipse([S * .10, S * .10, S * .90, S * .90], fill=f)
    d.ellipse([S * .36, S * .02, S * 1.02, S * .72], fill=0)


def el_chess(d, f):
    for x, y in ((.08, .08), (.50, .50)):
        d.rectangle([S * x, S * y, S * (x + .42), S * (y + .42)], fill=f)


def el_mushroom(d, f):
    d.pieslice([S * .06, S * .10, S * .94, S * 1.0], 180, 360, fill=f)
    d.rounded_rectangle([S * .37, S * .54, S * .63, S * .94], radius=S * .06, fill=f)


def flat(name, fill, shape):
    """카드 종이 위에 놓는 작은 그림 (테두리 없음)"""
    mask = Image.new("L", (S, S), 0)
    shape(ImageDraw.Draw(mask), 255)
    img = Image.new("RGBA", (S, S), fill[:3] + (0,))
    img.putalpha(mask)
    img.resize((64, 64), Image.LANCZOS).save(os.path.join(DST, name + ".png"))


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
    for i, c in enumerate([(224, 104, 138, 255), (143, 227, 255, 255), (255, 201, 92, 255)]):
        save("presence_%d" % i, c, presence)
    save("token_beast", (190, 150, 110, 255), beast)
    save("token_wilds", (90, 190, 90, 255), wilds)
    save("token_disease", (240, 183, 207, 255), disease)
    save("token_strife", (255, 120, 60, 255), strife)
    save("token_defend", (90, 150, 220, 255), defend)
    save("act_reclaim", (120, 200, 255, 255), act_reclaim)
    save("act_card", (245, 225, 170, 255), act_card)
    save("act_energy", (255, 210, 70, 255), act_energy)
    # 카드 그림칸의 효과 그림
    save("act_damage", (255, 96, 84, 255), act_damage)
    save("act_fear", (190, 150, 250, 255), act_fear)
    save("act_push", (150, 220, 190, 255), act_push)
    save("act_pull", (150, 220, 190, 255), act_pull)
    save("act_down", (150, 200, 255, 255), act_down)
    save("act_fast", (255, 176, 96, 255), act_fast)
    save("act_remove", FOE, explorer, FOE_EDGE, cross)
    save("act_nobuild", (242, 163, 60, 255), town, DARK, slash)
    save("act_noattack", (216, 48, 63, 255), act_damage, DARK, slash)
    GOLD = (208, 174, 118, 255)
    card_bg()
    save("card_art_queen", (207, 70, 104, 255), m_heart, GOLD, over_crown)
    save("card_art_jabber", (92, 74, 150, 255), m_spade, GOLD, over_eye)
    save("card_art_cheshire", (52, 120, 150, 255), m_club, GOLD, over_grin)
    save("card_art_caterpillar", (92, 134, 62, 255), m_diamond, GOLD, over_smoke)
    save("card_art_power", (109, 73, 194, 255), m_diamond, GOLD, lambda d: d.polygon([(S * .5, S * .30), (S * .64, S * .5), (S * .5, S * .70), (S * .36, S * .5)], fill=GOLD))
    flat("el_fire", (190, 74, 40), el_fire)
    flat("el_tear", (47, 110, 147), disease)
    flat("el_chess", (122, 74, 46), el_chess)
    flat("el_time", (104, 84, 120), el_time)
    flat("el_star", (168, 122, 20), el_star)
    flat("el_shadow", (62, 48, 92), el_shadow)
    flat("el_mushroom", (79, 122, 62), el_mushroom)
    terrain("grass", (92, 106, 66), (120, 136, 88), p_garden)
    terrain("hill", (122, 90, 102), (96, 70, 84), p_board)
    terrain("wetland", (40, 91, 117), (76, 128, 154), p_pool)
    terrain("forest", (42, 74, 64), (62, 100, 86), p_mushroom)
    print("ok")
