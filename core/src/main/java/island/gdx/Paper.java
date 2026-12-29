package island.gdx;

import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Disposable;

/**
 * 수제 팝업북의 부품. 두꺼우면 누르는 것, 얇으면 읽는 것.
 *   sheet  정보창: 손으로 자른 얇은 인쇄물 (변이 아주 조금 어긋남, 그림자는 거의 없음)
 *   page   뜨는 창: 책장 두 장. slip/note 는 그 위에 덧붙인 쪽지, ink 는 그 위 글자를 잉크색으로
 *   flag   전투 예고: 종이 책갈피 (인쇄된 테두리 한 줄 + 종이 단면)
 *   board  버튼: 여러 겹 붙인 두꺼운 판지 (누르면 내려앉음)
 *   cover  아래 조작부: 책 표지 안쪽 (천 테두리 + 옅은 카드 무늬 면지)
 */
final class Paper implements Disposable {
    static final Color SHEET = Color.valueOf("f1e4c6"), LILAC = Color.valueOf("cdbde6"), YELLOW = Color.valueOf("f3d27c"), RULE = Color.valueOf("cdb88899");
    /** 종이 위의 보조 글자 / 경고 글자 */
    static final Color SOFT = Color.valueOf("6f5b46"), ALARM = Color.valueOf("a3202c");
    static final Color TEAL = Color.valueOf("3f6470"), AMBER = Color.valueOf("bd7a2c"), RED = Color.valueOf("ad2f3c"), GREEN = Color.valueOf("3f7360"), CREAM = Color.valueOf("fff6df");
    private static final Color LIGHT = Color.valueOf("fffaf0"), SLIP = Color.valueOf("fbf3de"), BROWN = Color.valueOf("7a4e10"), UNDER = Color.valueOf("cdb78a"), PLY_A = Color.valueOf("d8bf8d"), PLY_B = Color.valueOf("b8935f"), GLUE = Color.valueOf("80603c"),
            GREY = Color.valueOf("978b9c"), GREY_PLY = Color.valueOf("7d7084"), CUT = Color.valueOf("c9b48a"), PRINT = Color.valueOf("f6e6bdcc"), GOLD = Color.valueOf("e9cf8f"),
            CLOTH = Color.valueOf("4a3154"), CLOTH_EDGE = Color.valueOf("8a6b92"), GROOVE = Color.valueOf("1c1226"), LINING = Color.valueOf("30213c"), SUIT = Color.valueOf("e9d6ff0e");
    private static final Color[] PAGES = { Color.valueOf("a48d60"), Color.valueOf("dccba2"), Color.valueOf("b9a273"), Color.valueOf("e6d7b2") };

    private final Theme theme; private final float scale;
    /** 가장자리 한 칸이 투명한 흰 그림: 비스듬한 변도 매끈하게 그린다 */
    private final Texture soft;
    private final Map<Integer, NinePatch> plates = new HashMap<>(); private final Map<Integer, Texture> plateTex = new HashMap<>();

    Paper(Theme theme, float scale) {
        this.theme = theme; this.scale = scale;
        Pixmap p = new Pixmap(4, 4, Pixmap.Format.RGBA8888); p.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) { p.setColor(1, 1, 1, x % 3 == 0 || y % 3 == 0 ? 0 : 1); p.drawPixel(x, y); }
        soft = new Texture(p); p.dispose();
        soft.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
    }

    // ---------------------------------------------------------------- 바탕 그리기
    private static final int LEFT = 1, RIGHT = 2, BOTTOM = 4, TOP = 8, ALL = 15;
    private final float[] v = new float[20], ps = new float[4], pt = new float[4], us = new float[4], ut = new float[4];
    /** 네 모서리(왼아래, 오른아래, 오른위, 왼위)로 만든 사각형. side = 매끈하게 다듬을 변 (맞붙는 변은 빼야 틈이 안 생긴다) */
    private void quad(Batch b, Color c, float alpha, int side, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        Color o = b.getColor(); float col = Color.toFloatBits(c.r * o.r, c.g * o.g, c.b * o.b, c.a * o.a * alpha), e = 0.5f / scale;
        axis(ps, us, e / Math.max(1, dist(x0, y0, x1, y1)), (side & LEFT) != 0, (side & RIGHT) != 0);
        axis(pt, ut, e / Math.max(1, dist(x0, y0, x3, y3)), (side & BOTTOM) != 0, (side & TOP) != 0);
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            if (ps[i] == ps[i + 1] || pt[j] == pt[j + 1]) continue;
            for (int k = 0; k < 4; k++) {
                int a = i + (k == 1 || k == 2 ? 1 : 0), d = j + (k >= 2 ? 1 : 0); float s = ps[a], t = pt[d];
                v[k * 5] = (x0 + (x1 - x0) * s) * (1 - t) + (x3 + (x2 - x3) * s) * t;
                v[k * 5 + 1] = (y0 + (y1 - y0) * s) * (1 - t) + (y3 + (y2 - y3) * s) * t;
                v[k * 5 + 2] = col; v[k * 5 + 3] = us[a]; v[k * 5 + 4] = ut[d];
            }
            b.draw(soft, v, 0, 20);
        }
    }
    private static void axis(float[] p, float[] u, float e, boolean from, boolean to) {
        p[0] = from ? -e : 0; p[1] = from ? e : 0; p[2] = to ? 1 - e : 1; p[3] = to ? 1 + e : 1;
        u[0] = 0.125f; u[1] = 0.375f; u[2] = 0.625f; u[3] = 0.875f;
    }
    private static float dist(float x0, float y0, float x1, float y1) { return (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)); }
    private void rect(Batch b, Color c, float alpha, float x, float y, float w, float h) { quad(b, c, alpha, ALL, x, y, x + w, y, x + w, y + h, x, y + h); }
    private void line(Batch b, Color c, float alpha, float x0, float y0, float x1, float y1, float w) {
        float d = Math.max(0.01f, dist(x0, y0, x1, y1)), nx = -(y1 - y0) / d * w / 2, ny = (x1 - x0) / d * w / 2;
        quad(b, c, alpha, ALL, x0 - nx, y0 - ny, x1 - nx, y1 - ny, x1 + nx, y1 + ny, x0 + nx, y0 + ny);
    }

    // ---------------------------------------------------------------- 정보창: 얇은 인쇄물
    /** 얇은 종이. seed 마다 모서리가 조금씩 다르게 어긋난다 */
    Drawable sheet(final Color c, int seed) {
        final float[] j = new float[8]; for (int i = 0; i < 8; i++) j[i] = ((seed * 31 + i * 17) * 7919 % 97) / 97f * 2.2f - 1.1f;
        return new BaseDrawable() {
            @Override public void draw(Batch b, float x, float y, float w, float h) {
                for (int i = 2; i >= 0; i--) {
                    float d = i == 2 ? 2.5f : i == 1 ? 1.2f : 0;
                    quad(b, i == 0 ? c : Color.BLACK, i == 0 ? 1 : 0.28f, ALL, x + j[0], y + j[1] - d, x + w + j[2], y + j[3] - d, x + w + j[4], y + h + j[5] - d, x + j[6], y + h + j[7] - d);
                }
                line(b, LIGHT, 0.7f, x + j[6] + 0.5f, y + h + j[7] - 0.7f, x + w + j[4] - 0.5f, y + h + j[5] - 0.7f, 1);
            }
        };
    }
    /** 창 하나: 같은 종이가 한 장 더 밑에 깔린 책장 */
    Drawable page(int seed) {
        final Drawable under = sheet(UNDER, seed + 5), top = sheet(SHEET, seed);
        return new BaseDrawable() {
            @Override public void draw(Batch b, float x, float y, float w, float h) {
                for (int i = 4; i > 0; i--) rect(b, Color.BLACK, 0.12f, x - i, y - 5 - i * 2, w + i * 2, h);
                under.draw(b, x + 2.5f, y - 4.5f, w, h); top.draw(b, x, y, w, h);
            }
        };
    }
    /** 창 안에 덧붙인 밝은 쪽지 / 눈에 띄어야 하는 노란 쪽지 */
    Drawable slip() { return sheet(SLIP, 2); }
    Drawable note() { return sheet(YELLOW, 4); }

    /** 종이 위에 놓은 글자들을 잉크색으로. 어두운 화면용 밝은 색은 같은 빛깔의 진한 색으로 바꾼다. 카드, 버튼, 색 꼬리표는 제 색을 가지므로 그대로 */
    void ink(com.badlogic.gdx.scenes.scene2d.Actor a) {
        if (a instanceof com.badlogic.gdx.scenes.scene2d.ui.Label) {
            com.badlogic.gdx.scenes.scene2d.ui.Label l = (com.badlogic.gdx.scenes.scene2d.ui.Label) a;
            com.badlogic.gdx.graphics.g2d.BitmapFont f = l.getStyle().font; Color own = l.getStyle().fontColor, c = l.getColor(); float alpha = c.a;
            l.setColor(ink(own == null || own.equals(Color.WHITE) || !(c.r > 0.99f && c.g > 0.99f && c.b > 0.99f) ? c : own)); l.getColor().a = alpha;
            com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle s = printed.get(f);
            if (s == null) printed.put(f, s = new com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle(f, Color.WHITE));
            l.setStyle(s); return;
        }
        if (a instanceof CardView || a instanceof com.badlogic.gdx.scenes.scene2d.ui.Button || OWN.equals(a.getUserObject()) || !(a instanceof com.badlogic.gdx.scenes.scene2d.Group)) return;
        for (com.badlogic.gdx.scenes.scene2d.Actor k : ((com.badlogic.gdx.scenes.scene2d.Group) a).getChildren()) ink(k);
    }
    /** 제 바탕색이 따로 있어 잉크색으로 바꾸지 않을 조각의 표시 (setUserObject) */
    static final String OWN = "own";
    private final Map<com.badlogic.gdx.graphics.g2d.BitmapFont, com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle> printed = new HashMap<>();
    static Color ink(Color c) {
        float hi = Math.max(c.r, Math.max(c.g, c.b)), lo = Math.min(c.r, Math.min(c.g, c.b));
        if (light(c) < 0.13f) return new Color(c);
        if (c.equals(Theme.TEXT) || c.r > 0.99f && lo > 0.99f) return new Color(Theme.INK);
        if (c.equals(Theme.HIGHLIGHT)) return new Color(BROWN);
        if (hi - lo < 0.18f * hi) return new Color(SOFT);
        float[] v = { c.r, c.g, c.b }; // 빛깔은 두고 옅은 색은 진하게
        for (int i = 0; i < 3; i++) v[i] = Math.max(0, hi - (hi - v[i]) * Math.max(1, 0.72f * hi / (hi - lo)));
        Color o = new Color(v[0], v[1], v[2], 1);
        while (light(o) > 0.12f) o.mul(0.95f, 0.95f, 0.95f, 1);
        return o;
    }
    private static float light(Color c) { return 0.2126f * (float) Math.pow(c.r, 2.2) + 0.7152f * (float) Math.pow(c.g, 2.2) + 0.0722f * (float) Math.pow(c.b, 2.2); }

    /** 인쇄된 가는 구분선 */
    Drawable rule() { return theme.tint(RULE); }

    // ---------------------------------------------------------------- 전투 예고: 종이 책갈피
    private static final float NOTCH = 13;
    private void tail(Batch b, Color c, float alpha, float x, float y, float w, float top, float dx, float dy) {
        float m = x + w / 2 + dx, l = x + dx, r = x + w + dx; y += dy; top += dy;
        quad(b, c, alpha, LEFT | BOTTOM | TOP, l, y, m, y + NOTCH, m, top, l, top);
        quad(b, c, alpha, RIGHT | BOTTOM | TOP, m, y + NOTCH, r, y + 1.2f, r, top, m, top);
    }
    /** 책갈피. y = 꼬리 끝, 위쪽 끝(y + h)은 다른 종이 밑에 끼운다 */
    void flag(Batch b, Color c, float x, float y, float w, float h) {
        float top = y + h;
        tail(b, Color.BLACK, 0.22f, x, y, w, top, 1, -8); tail(b, Color.BLACK, 0.25f, x, y, w, top, 1, -6);
        tail(b, CUT, 1, x, y, w, top, 1.5f, -4); tail(b, SHEET, 1, x, y, w, top, 0.8f, -2); tail(b, c, 1, x, y, w, top, 0, 0);
        float in = 5.5f, m = x + w / 2, low = y + in * 1.9f, mid = y + NOTCH + in * 1.15f;
        line(b, PRINT, 1, x + in, low, x + in, top, 1.6f); line(b, PRINT, 1, x + w - in, low + 1, x + w - in, top, 1.6f);
        line(b, PRINT, 1, x + in - 0.6f, low, m, mid, 1.6f); line(b, PRINT, 1, m, mid, x + w - in + 0.6f, low + 1, 1.6f);
    }

    // ---------------------------------------------------------------- 버튼: 겹겹이 붙인 판지
    /** 네 모서리를 안으로 둥글게 파낸 판 */
    private NinePatch plate(int radius) {
        NinePatch np = plates.get(radius); if (np != null) return np;
        int r = Math.max(2, Math.round(radius * scale)), n = 2 * r + 2;
        Pixmap p = new Pixmap(n, n, Pixmap.Format.RGBA8888); p.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            float dx = Math.min(x + 0.5f, n - x - 0.5f), dy = Math.min(y + 0.5f, n - y - 0.5f), a = (float) Math.sqrt(dx * dx + dy * dy) - r + 0.5f;
            p.setColor(1, 1, 1, Math.max(0, Math.min(1, a))); p.drawPixel(x, y);
        }
        Texture t = new Texture(p); p.dispose(); t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); plateTex.put(radius, t);
        np = new NinePatch(t, r, r, r, r); np.scale(1f / scale, 1f / scale); np.setPadding(0, 0, 0, 0);
        plates.put(radius, np); return np;
    }
    private void plate(Batch b, Color c, float alpha, int r, float x, float y, float w, float h) {
        float pc = b.getPackedColor(); Color o = b.getColor();
        b.setColor(c.r * o.r, c.g * o.g, c.b * o.b, c.a * o.a * alpha); plate(r).draw(b, x, y, w, h); b.setPackedColor(pc);
    }
    static final int THIN = 6, THICK = 12;
    /** 판지 버튼. depth = 옆면 두께, face 가 있으면 그 색 판을 한 장 더 올린다. down = 눌려 내려앉은 모습 */
    private Drawable board(final Color base, final Color face, final Color plyA, final Color plyB, final int depth, final int r, final boolean down) {
        BaseDrawable d = new BaseDrawable() {
            @Override public void draw(Batch b, float x, float y, float w, float h) {
                int side = down ? 2 : depth, ply = depth > THIN ? 4 : 3; float y0 = y + side, ph = h - depth;
                for (int i = 3; i > 0; i--) plate(b, Color.BLACK, 0.16f, r, x - i * 0.7f, y - i * (depth > THIN ? 1.8f : 1.2f), w + i * 1.4f, ph + 1);
                for (int k = side; k > 0; k--) plate(b, k % ply == 0 ? GLUE : (k / ply) % 2 == 0 ? plyA : plyB, 1, r, x + ((k / ply) % 2 == 0 ? 0.5f : -0.5f), y0 - k, w, ph);
                plate(b, LIGHT, 1, r, x, y0, w, ph); plate(b, base, 1, r, x + 0.8f, y0 + 0.4f, w - 1.6f, ph - 1.7f);
                if (face == null) return;
                plate(b, GLUE, 0.8f, r + 2, x + 5, y0 + 2.8f, w - 10, ph - 10); plate(b, face, 1, r + 2, x + 5, y0 + 5, w - 10, ph - 10);
                if (w > 250) for (int i = 0; i < 2; i++) { // 넓은 버튼에만 양옆 작은 마름모
                    float cx = i == 0 ? x + 34 : x + w - 34, cy = y0 + ph / 2; quad(b, GOLD, 1, ALL, cx, cy - 7, cx + 5, cy, cx, cy + 7, cx - 5, cy);
                }
            }
        };
        d.setBottomHeight(depth); return d;
    }
    /** 크림색 판지 */
    Drawable board() { return board(SHEET, null, PLY_A, PLY_B, THIN, 7, false); }
    /** 고른 판지 */
    Drawable boardOn() { return board(YELLOW, null, PLY_A, PLY_B, THIN, 7, false); }
    com.badlogic.gdx.scenes.scene2d.ui.TextButton.TextButtonStyle button(com.badlogic.gdx.graphics.g2d.BitmapFont f, Color base, Color face, int depth) {
        com.badlogic.gdx.scenes.scene2d.ui.TextButton.TextButtonStyle s = new com.badlogic.gdx.scenes.scene2d.ui.TextButton.TextButtonStyle();
        int r = depth > THIN ? 10 : 7;
        s.font = f; s.fontColor = face == null ? Theme.INK : CREAM; s.disabledFontColor = Color.valueOf("40324a");
        s.up = board(base, face, PLY_A, PLY_B, depth, r, false); s.down = board(base, face, PLY_A, PLY_B, depth, r, true);
        s.disabled = board(GREY, null, GREY_PLY, GREY_PLY, 3, r, false); s.pressedOffsetY = -(depth - 2);
        return s;
    }

    // ---------------------------------------------------------------- 아래 조작부: 책 표지 안쪽
    static final float FRAME = 12;
    Drawable cover() {
        return new BaseDrawable() {
            @Override public void draw(Batch b, float x, float y, float w, float h) {
                float top = y + h;
                for (int i = 0; i < 3; i++) rect(b, Color.BLACK, 0.18f, x, top + 9, w, 3 + i * 2);
                for (int i = 0; i < 4; i++) rect(b, PAGES[i], 1, x + 10 - i * 2 + i % 2 * 1.5f, top + 9 - i * 3, w - 20 + i * 4 - i % 2 * 3, 3.2f); // 책장 끝
                rect(b, CLOTH, 1, x, y, w, h); rect(b, CLOTH_EDGE, 1, x, top - 2, w, 2);
                rect(b, GROOVE, 1, x + 8, y, w - 16, h - FRAME + 1); rect(b, LINING, 1, x + 9.5f, y, w - 19, h - FRAME - 1.5f);
                line(b, GROOVE, 0.7f, x, top, x + 9, top - FRAME, 1.5f); line(b, GROOVE, 0.7f, x + w, top, x + w - 9, top - FRAME, 1.5f);
                for (int i = 0; i < 8; i++) rect(b, Color.BLACK, 0.3f * (1 - i / 8f), x + 9.5f, top - FRAME - 3.5f - i * 2, w - 19, 2);
                TextureRegion s = theme.image("card_suits"); if (s == null) return;
                Texture t = s.getTexture(); int c = t.getWidth() / 5; float pc = b.getPackedColor(); Color o = b.getColor();
                b.setColor(SUIT.r * o.r, SUIT.g * o.g, SUIT.b * o.b, SUIT.a * o.a);
                for (int r = 0; top - FRAME - 38 - r * 36 > y; r++) for (int i = 0; ; i++) {
                    float px = x + 14 + i * 42 + r % 2 * 21; if (px > x + w - 28) break;
                    b.draw(t, px, top - FRAME - 38 - r * 36, 17, 17, (r + i) % 4 * c, c, c, c, false, false);
                }
                b.setPackedColor(pc);
            }
        };
    }

    @Override public void dispose() { soft.dispose(); for (Texture t : plateTex.values()) t.dispose(); }
}
