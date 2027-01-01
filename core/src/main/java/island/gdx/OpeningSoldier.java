package island.gdx;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Disposable;

/** 처음 한 번 보는 장면: 앨리스의 손가락이 닿자 카드 병정이 흑백으로 굳고, 접혀서 평범한 카드 한 장이 된다. 병정은 1초에 8칸씩 끊어 움직이고 손가락만 매끄럽다. */
class OpeningSoldier implements Disposable {
    static final float LENGTH = 8.5f;
    private static final float TOUCH = 2.75f;
    private final Cut c; private final Cut.Sheet sheet = new Cut.Sheet("open_soldier"); private final Texture garden = Cut.texture("open_garden.jpg", false);
    OpeningSoldier(Cut c) { this.c = c; }

    private static float panic(float t) { return Cut.ss(TOUCH + 0.05f, TOUCH + 0.35f, t); }
    /** to 에서 서서히 멈추는 시간 */
    private static float stop(float t, float to) { float k = 0.1f; return t > to - 1.5f ? to - k * (float) Math.log1p(Math.exp(Math.min(50, (to - t) / k))) : t; }
    /** 한 칸 넘길 때마다 손으로 놓은 듯 조금씩 어긋난다 */
    private static float jit(float t, int part, float a, float to) {
        if (t >= to) return 0;
        double v = Math.sin(Math.floor(t * 8 + 1e-4) * 127.1 + part * 31.7) * 43758.5; return a * (float) ((v - Math.floor(v)) * 2 - 1);
    }
    /** {시각, 값...} 을 부드럽게 잇는다 */
    private static final float[][] FINGER = { { 1.15f, 880, -160, -24, 120 }, { 1.75f, 700, 520, -15, 90 }, { 2.2f, 566, 800, -5, 40 }, { 2.45f, 560, 806, -4, 46 }, { 2.72f, 550, 938, 0, 0 }, { 2.95f, 550, 946, 1, -14 }, { 3.6f, 552, 944, 1.5f, -8 },
            { 5.1f, 550, 944, 0, 0 }, { 5.5f, 528, 1046, 1, -10 }, { 5.95f, 508, 1022, 2, -10 }, { 6.15f, 505, 1020, 2, 0 }, { 6.5f, 540, 860, -4, 50 }, { 6.95f, 760, 380, -16, 110 }, { 7.35f, 960, -170, -26, 130 } };
    private static float finger(float t, int k) {
        float[][] f = FINGER; int n = f.length;
        if (t <= f[0][0]) return f[0][k]; if (t >= f[n - 1][0]) return f[n - 1][k];
        int i = 0; while (f[i + 1][0] < t) i++;
        float h = f[i + 1][0] - f[i][0], u = (t - f[i][0]) / h, u2 = u * u, u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * f[i][k] + (u3 - 2 * u2 + u) * h * slope(i, k) + (3 * u2 - 2 * u3) * f[i + 1][k] + (u3 - u2) * h * slope(i + 1, k);
    }
    private static float slope(int j, int k) { return j == 0 || j == FINGER.length - 1 ? 0 : (FINGER[j + 1][k] - FINGER[j - 1][k]) / (FINGER[j + 1][0] - FINGER[j - 1][0]); }

    /** 접히는 중인 조각: 축 x 로 납작해진다. 다 접혔으면 null */
    private static Cut.M fold(float t, float at, float x) { float u = Cut.io(at, at + 0.42f, t); return u > 0.93f ? null : Cut.ONE.turn(0, x, 0, 1 - u, 1); }
    private static float dim(Cut.M f) { return 0.5f + 0.5f * f.a; }

    private final String[] names = new String[12]; private final Cut.M[] places = new Cut.M[12]; private final float[] shades = new float[12]; private int n;
    private void add(String s, Cut.M fold, Cut.M m) { if (fold == null) return; names[n] = s; places[n] = fold.x(m); shades[n++] = dim(fold); }

    void draw(float rt) {
        float t = Cut.step(rt, rt < 6.25f ? 8 : 12);
        // ---- 자세
        float q = stop(t, 4.2f), br = Cut.sin(q * 2.618f), press = Cut.ss(2.6f, 2.8f, t) * (1 - 0.5f * Cut.ss(2.9f, 3.2f, t)), pn = panic(q);
        Cut.M body = Cut.ONE.turn(pn * (1.6f * Cut.sin(q * 13) + 1.2f * Cut.sin(q * 7.3f)), 480, 1650, 1 + 0.012f * press, 1 - 0.022f * press + 0.004f * br);
        q = stop(t, 4.25f); pn = panic(q);
        float armL = (1 - Cut.back(TOUCH + 0.05f, TOUCH + 0.45f, q, 1.6f)) * 46 + 2 * Cut.sin(q * 2.6f) * (1 - pn) + pn * (-20 + 13 * Cut.sin(q * 15) + 6 * Cut.sin(q * 8.1f)) + jit(t, 1, 2.2f, 4.25f);
        float armR = 1.2f * Cut.sin(q * 2.6f - 0.3f) * (1 - pn) + pn * (4 * Cut.sin(q * 19) - 4) + jit(t, 2, 1, 4.25f);
        q = stop(t, 4.35f); pn = panic(q); float hand = (1 - pn) * (-14 + 3 * Cut.sin(q * 2.6f - 0.8f)) + pn * 16 * Cut.sin(q * 15 - 1.1f) + jit(t, 3, 3.5f, 4.35f);
        q = stop(t, 3.75f); pn = panic(q); float look = Cut.ss(0.5f, 0.8f, q) * (1 - Cut.ss(1.5f, 1.8f, q));
        float head = 1.3f * Cut.sin(q * 2.6f - 0.5f) - 4 * look + pn * (9 * Cut.back(TOUCH + 0.05f, TOUCH + 0.4f, q, 1.6f) + 3 * Cut.sin(q * 17)) + jit(t, 4, 1.3f, 3.75f), headY = -3 * br - 7 * pn + 9 * press * (1 - pn);
        float wink = Math.max(Cut.bump(t, 0.45f, 0.12f), Math.max(Cut.bump(t, 1.75f, 0.12f), Cut.bump(t, 2.2f, 0.12f)));
        float eye = Math.max(0.03f, 0.32f * (1 - wink) * (1 - pn) + pn) * (1 - Cut.ss(3.45f, 3.85f, t)), ex = -9 * look * (1 - pn) + 9 * pn, ey = (3 + 4 * look) * (1 - pn) - 9 * pn, es = 0.86f + 0.3f * pn;
        q = stop(t, 4.3f); pn = panic(q); float spear = 0.8f * Cut.sin(q * 2.6f - 0.6f) * (1 - pn) + pn * 3.5f * Cut.sin(q * 19 - 0.7f) + jit(t, 5, 1, 4.3f);
        float cq = stop(t, 4.5f), cp = panic(cq);
        q = stop(t, 4.7f); float legL = panic(q) * 4 * Cut.sin(q * 16) + jit(t, 6, 0.8f, 4.7f);
        q = stop(t, 4.65f); float legR = panic(q) * 2.2f * Cut.sin(q * 14 + 1) + jit(t, 7, 0.6f, 4.65f);
        float gray = t <= 2.85f ? -200 : t < 3.5f ? Cut.mix(0, 120, (t - 2.85f) / 0.65f) : t < 4.1f ? Cut.mix(120, 350, (t - 3.5f) / 0.6f) : t < 4.6f ? Cut.mix(350, 640, (t - 4.1f) / 0.5f) : t < 5.05f ? Cut.mix(640, 1000, (t - 4.6f) / 0.45f) : 3000;
        // ---- 놓기: 뒤에서 앞으로
        n = 0; Cut.M right = body.turn(armR, 660, 1160), left = body.turn(armL, 335, 1160), fl = fold(t, 5.0f, 350), fr = fold(t, 5.08f, 650), fh = fold(t, 5.14f, 505), fc = fold(t, 5.2f, 350);
        add("armR", fr, right);
        float drop = Math.max(0, t - 4.55f);
        if (drop < 1.1f) add("spear", Cut.ONE, Cut.ONE.move(150 * drop + 260 * drop * drop, 240 * drop * drop).turn(-95 * Math.min(1.1f, drop) * Math.min(1.1f, drop), 745, 1500).x(right.turn(spear, 800, 1170)));
        add("legL", fold(t, 5.3f, 360), Cut.ONE.turn(legL, 330, 1630)); add("legR", fold(t, 5.34f, 620), Cut.ONE.turn(legR, 700, 1660)); add("fing", fr, right);
        int back = n;
        add("armL", fl, left); add("hand", fl, left.turn(hand, 232, 1236));
        if (fh != null) fh = Cut.ONE.move(0, 170 * Cut.io(5, 5.5f, t)).x(fh);
        Cut.M hm = body.move(0, headY).turn(head, 470, 1120); add("head", fh, hm);
        float[] card = card(t, body);

        // ---- 그리기: 배경, 바닥 그림자, 병정
        c.plain(); c.quad(garden, 0, 0, Cut.W, 0, Cut.W, Cut.H, 0, Cut.H, color(1), 0, 0, 1, 1);
        c.use(sheet);
        float flat = Cut.ss(5, 5.9f, t), down = Cut.ss(6.7f, 7.1f, t), gw = Cut.mix(330, 215, flat), gx = 470 + 20 * flat, gy = 1655 - 45 * flat * (1 - down);
        Cut.Spr dot = sheet.get("~hand"); // 바닥에 닿은 그늘: 흐린 얼룩을 납작하게 눌러 쓴다
        c.alpha(0.4f * (1 - 0.7f * down)); c.part(dot, 0, 0, Cut.ONE.move(gx - gw * 1.15f, gy - 30).scale(gw * 2.3f / dot.w, 60 / dot.h), 1); c.alpha(1);
        for (int i = 0; i < n; i++) c.shadow(names[i], 0, 0, places[i], 6, 12, 0.3f);
        c.gray(2, gray, null);
        if (fc != null) cape(fc.x(body), dim(fc), cq, cp);
        for (int i = 0; i < back; i++) piece(i);
        for (int i = back; i < n; i++) {
            piece(i);
            if (names[i].equals("head") && eye > 0.03f) {
                Cut.Spr e = sheet.get("_eye" + Math.min(11, Math.round(eye * 11))); c.gray(0, 0, null);
                c.part(e, 0, 0, places[i].move(511.4f, 1029.4f).turn(5, 0, 0, 0.95f * es, 0.95f * es).move(ex - 93, ey - 66), shades[i]); c.gray(2, gray, null);
            }
        }
        // 몸통 카드: 굳은 자리부터 새 카드로 바뀐다
        float[] now = card;
        if (t < 5.3f) {
            float z = 1 - 0.25f * Cut.ss(4.95f, 5.3f, t), mx = (now[0] + now[2] + now[4] + now[6]) / 4, my = (now[1] + now[3] + now[5] + now[7]) / 4; float[] in = new float[8];
            for (int i = 0; i < 8; i += 2) { in[i] = mx + (now[i] - mx) * z; in[i + 1] = my + (now[i + 1] - my) * z; }
            Cut.Spr k = sheet.get("_body"); sheetQuad(k, k.ox, k.oy, k.w, k.h, mul(square(in), inverse(square(BODY))));
        }
        if (gray > -100) { Cut.Spr k = sheet.get("_card"); c.gray(gray < 1000 ? 3 : 0, gray, null); sheetQuad(k, 0, 0, 1, 1, square(now)); }
        c.gray(0, 0, null); flakes(t);
        // ---- 손가락
        float tx = finger(rt, 1), ty = finger(rt, 2), rot = finger(rt, 3), bend = finger(rt, 4);
        if (ty > -150) { Cut.M m = Cut.ONE.move(tx, ty).turn(-rot, 0, 0, 1 + 0.02f * press, 1 - 0.02f * press).move(-260, -1440); hand("~finger", m, bend, 10, 20); hand("finger", m, bend, 0, 0); }
    }
    /** 굳으며 떨어지는 종잇조각: x, y, 떨어지는 때, 옆으로 가는 빠르기, 크기, 흔들림, 도는 빠르기, 붉은색인지 */
    private static final float[] FLAKES = { 747, 1270, 4.29f, -41, 7.6f, 2.9f, 1.3f, 0, 491, 1108, 3.66f, -44, 3.4f, 4.4f, -0.7f, 1, 386, 1021, 3.63f, -12, 4.5f, 3.8f, 1.0f, 0, 607, 1075, 3.65f, -34, 4.6f, 0.9f, -4.0f, 0, 420, 977, 3.53f, -67, 4.0f, 4.2f, 3.4f, 1, 531, 973, 3.07f, 2, 6.2f, 5.9f, -2.9f, 0, 93, 1186, 4.33f, -70, 5.3f, 5.9f, -1.2f, 0, 390, 1320, 4.20f, -2, 3.1f, 0.5f, -4.7f, 1, 208, 1042, 4.08f, 44, 5.8f, 3.8f, 3.7f, 0, 124, 1122, 4.25f, -57, 4.8f, 0.2f, 0.6f, 0, 651, 987, 3.53f, -19, 4.2f, 4.8f, -1.8f, 0, 467, 1239, 4.02f, 62, 7.7f, 0.7f, 4.1f, 1, 704, 1048, 3.77f, 1, 7.8f, 2.2f, -5.9f, 0, 730, 1077, 3.89f, 49, 5.6f, 2.7f, 3.6f, 1, 443, 1155, 3.81f, 68, 7.0f, 0.3f, -3.7f, 1, 406, 1096, 3.71f, -20, 7.6f, 5.7f, -1.1f, 0, 563, 1004, 3.28f, 4, 6.3f, 5.4f, 5.6f, 0, 240, 1211, 4.15f, 28, 6.8f, 5.8f, -1.5f, 1, 607, 1046, 3.57f, -19, 7.1f, 0.4f, -0.6f, 0, 573, 991, 3.23f, -36, 3.4f, 4.8f, -4.0f, 1, 168, 1205, 4.24f, 13, 7.6f, 0.4f, 5.6f, 0, 651, 1302, 4.25f, 22, 7.9f, 0.6f, 1.0f, 1, 452, 1070, 3.59f, -66, 5.7f, 2.2f, 4.7f, 1, 527, 1256, 4.08f, 4, 7.8f, 4.7f, -0.0f, 1, 341, 1297, 4.19f, 36, 8.0f, 1.3f, -0.9f, 1, 591, 1120, 3.75f, -3, 5.7f, 1.6f, -4.4f, 1 };
    private void flakes(float t) {
        Cut.Spr k = sheet.get("_card"); float u = Cut.mix(k.u, k.u2, 0.5f), v = Cut.mix(k.v, k.v2, 0.2f); // 새 카드의 흰 자리를 물들여 쓴다
        for (int i = 0; i < FLAKES.length; i += 8) {
            float d = t - FLAKES[i + 2]; if (d <= 0 || d > 1.2f) continue;
            float x = FLAKES[i] + FLAKES[i + 3] * d + 14 * Cut.sin(FLAKES[i + 5] + d * 6), y = FLAKES[i + 1] - 60 * d + 330 * d * d, a = FLAKES[i + 5] + FLAKES[i + 6] * d, z = FLAKES[i + 4], h = z * (Math.abs(Cut.cos(a * 1.3f)) + 0.15f), m = Cut.ss(0, 0.5f, d), C = Cut.cos(a), S = Cut.sin(a);
            boolean red = FLAKES[i + 7] > 0; float w = Cut.color(Cut.mix(red ? 0.77f : 0.96f, 0.62f, m), Cut.mix(red ? 0.31f : 0.85f, 0.62f, m), Cut.mix(red ? 0.34f : 0.72f, 0.62f, m), 1);
            c.quad(sheet.color, x - C * z + S * 0.6f * h, y - S * z - C * 0.6f * h, x + C * z + S * 0.8f * h, y + S * z - C * 0.8f * h, x + C * 0.8f * z - S * 0.7f * h, y + S * 0.8f * z + C * 0.7f * h, x - C * 0.7f * z - S * 0.9f * h, y - S * 0.7f * z + C * 0.9f * h, w, u, v, u, v);
        }
    }
    private void piece(int i) { c.part(names[i], places[i], shades[i]); }
    private final float[] g = new float[17 * 17 * 5];
    /** 망토: 아래로 갈수록 크게 일렁인다 */
    private void cape(Cut.M m, float shade, float q, float pn) {
        Cut.Spr s = sheet.get("cape"); float amp = 5 + 13 * pn, w = color(shade);
        for (int r = 0; r <= 12; r++) for (int k = 0; k <= 8; k++) {
            float x = s.w * k / 8, y = s.h * r / 12, f = Cut.pow(y / s.h, 1.5f) * Cut.clamp((420 - x) / 250);
            float X = s.ox + x - f * amp * Cut.sin(q * 3.1f + pn * q * 6 + y / 70), Y = s.oy + y - f * amp * 0.4f * Cut.sin(q * 2.3f + x / 60);
            Cut.point(g, r * 9 + k, m.px(X, Y), m.py(X, Y), w, Cut.mix(s.u, s.u2, k / 8f), Cut.mix(s.v, s.v2, r / 12f));
        }
        c.grid(sheet.color, g, 8, 12);
    }
    /** 손가락: 끝에서 멀수록 휜다 */
    private void hand(String n, Cut.M m, float bend, float dx, float dy) {
        Cut.Spr s = sheet.get(n); float w = Cut.color(1, 1, 1, n.charAt(0) == '~' ? 0.45f : 1);
        for (int r = 0; r <= 16; r++) for (int k = 0; k <= 1; k++) {
            float y = s.oy + s.h * r / 16, v = Math.min(2, Math.max(0, (1440 - y) / 940)), x = s.ox + s.w * k - bend * v * v;
            Cut.point(g, r * 2 + k, m.px(x, y) + dx, m.py(x, y) + dy, w, k == 0 ? s.u : s.u2, Cut.mix(s.v, s.v2, r / 16f));
        }
        c.grid(sheet.color, g, 1, 16);
    }

    // ---------------------------------------------------------------- 카드: 네 모서리로 정하는 원근
    private static final float[] BODY = { 361.1f, 1105.4f, 644.5f, 1124.6f, 605.8f, 1552.9f, 343.4f, 1509.5f }; // 몸통 그림 안의 네 모서리
    private static float[] rect(float deg) {
        float[] q = { 280, 1020, 700, 1020, 700, 1608, 280, 1608 }; float r = deg * 0.017453293f, k = Cut.cos(r), s = Cut.sin(r);
        for (int i = 0; i < 8; i += 2) { float x = q[i] - 490, y = q[i + 1] - 1608; q[i] = 490 + x * k - y * s; q[i + 1] = 1608 + x * s + y * k; }
        return q;
    }
    private static final float[] DOWN = { 360, 1520, 716, 1530, 742, 1652, 300, 1640 };
    /** 카드의 네 모서리 (왼쪽 위부터 시계 방향): 몸통 → 똑바로 선 카드 → 뒤로 넘어져 바닥에 */
    private float[] card(float t, Cut.M b) {
        float m = Cut.io(5.3f, 5.95f, t); float[] q = new float[8], r = rect(0);
        for (int i = 0; i < 8; i += 2) { q[i] = Cut.mix(b.px(BODY[i], BODY[i + 1]), r[i], m); q[i + 1] = Cut.mix(b.py(BODY[i], BODY[i + 1]), r[i + 1], m); }
        if (t > 6.3f) {
            r = rect(1.3f * Cut.sin((t - 6.3f) * 9) * Cut.ss(6.3f, 6.45f, t)); float u = Cut.pow(Cut.clamp((t - 6.62f) / 0.5f), 2.2f);
            if (t > 7.12f) u = 1 - 0.07f * Math.abs(Cut.sin((t - 7.12f) * 9)) * Cut.exp(-(t - 7.12f) * 6);
            float lift = -26 * Cut.sin(Math.min(1, u) * 3.1416f);
            for (int i = 0; i < 8; i++) q[i] = r[i] * (1 - u) + DOWN[i] * u;
            q[1] += lift; q[3] += lift;
        }
        return q;
    }
    /** 0~1 네모를 네 모서리로 보내는 3x3 */
    private static float[] square(float[] q) {
        float dx1 = q[2] - q[4], dx2 = q[6] - q[4], sx = q[0] - q[2] + q[4] - q[6], dy1 = q[3] - q[5], dy2 = q[7] - q[5], sy = q[1] - q[3] + q[5] - q[7], d = dx1 * dy2 - dx2 * dy1;
        float g = (sx * dy2 - dx2 * sy) / d, h = (dx1 * sy - sx * dy1) / d;
        return new float[] { q[2] - q[0] + g * q[2], q[6] - q[0] + h * q[6], q[0], q[3] - q[1] + g * q[3], q[7] - q[1] + h * q[7], q[1], g, h, 1 };
    }
    private static float[] mul(float[] a, float[] b) { float[] r = new float[9]; for (int i = 0; i < 9; i++) r[i] = a[i / 3 * 3] * b[i % 3] + a[i / 3 * 3 + 1] * b[i % 3 + 3] + a[i / 3 * 3 + 2] * b[i % 3 + 6]; return r; }
    private static float[] inverse(float[] m) {
        return new float[] { m[4] * m[8] - m[5] * m[7], m[2] * m[7] - m[1] * m[8], m[1] * m[5] - m[2] * m[4], m[5] * m[6] - m[3] * m[8], m[0] * m[8] - m[2] * m[6], m[2] * m[3] - m[0] * m[5], m[3] * m[7] - m[4] * m[6], m[1] * m[6] - m[0] * m[7], m[0] * m[4] - m[1] * m[3] };
    }
    private void sheetQuad(Cut.Spr s, float ox, float oy, float w, float h, float[] m) {
        float one = color(1);
        for (int r = 0; r <= 10; r++) for (int k = 0; k <= 8; k++) {
            float x = ox + w * k / 8, y = oy + h * r / 10, z = m[6] * x + m[7] * y + m[8];
            Cut.point(g, r * 9 + k, (m[0] * x + m[1] * y + m[2]) / z, (m[3] * x + m[4] * y + m[5]) / z, one, Cut.mix(s.u, s.u2, k / 8f), Cut.mix(s.v, s.v2, r / 10f));
        }
        c.grid(sheet.color, g, 8, 10);
    }
    private static float color(float s) { return Cut.color(s, s, s, 1); }
    @Override public void dispose() { sheet.dispose(); garden.dispose(); }
}
