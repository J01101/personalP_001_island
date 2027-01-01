package island.gdx;

import java.util.Arrays;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;

/**
 * 처음 화면의 그림과 움직임. 문 그림이 금을 따라 찢어지면 토끼굴 숲이 겹겹이 일어서고(여기가 메뉴), 토끼를 따라 굴로 뛰어들면 굴 속(수호자 고르기)이다.
 * 그림은 모두 평평한 겹이고, 겹마다 커지는 빠르기가 달라서 깊이가 생긴다. 좌표는 1026x2280 그림의 것 (Cut 참고). 움직이는 중에 누르면 끝으로 건너뛴다.
 */
class OpeningArt extends Group {
    private static final String SEEN = "island-opening.txt";
    /** 숲 장면 안의 시각(초): 버튼이 나오는 때, 토끼가 기다리는 때, 굴에 들어선 때, 낙하가 화면을 채우는 때 */
    private static final float MENU = 1.5f, WAIT = 5.35f, FALL = 8.36f, FULL = FALL + 0.54f;
    private static final float TEAR = 0.9f, TORN = 3.6f, FADE = 0.35f;
    /** 낙하가 끝나 천천히 떠 있는 때, 게임으로 바로 들어갈 때 낙하를 끊는 때 */
    private static final float DEEP = 3.5f, SHORT = 1.7f;
    private static final float GX = 545, GY = 1165;
    private enum Mode { DOOR, FOREST, DIVE, DEEP, SOLDIER, FADING }

    private final Theme theme; private final Sfx sfx; private final TextureRegion name;
    private final Cut cut = new Cut();
    private Texture door, doorMask, wood, near, hole; private final Texture[] shape = new Texture[3], blur = new Texture[3];
    private Cut.Sheet parts; private OpeningSoldier soldier;
    private final float[] tearLine, teeth;
    private Mode mode = Mode.DOOR;
    /** t = 숲 장면의 시각, tear = 문이 찢어지기 시작한 뒤, idle = 늘 흐르는 시계, grin = 웃음의 시각, poke = 토끼를 누른 뒤, m = 지금 모드에 들어선 뒤 */
    private float t, tear = -1, idle, grin, poke = 9, m; private boolean dived, intro; private float speed = 1;
    private Runnable then; private boolean toGame;
    /** 어두워지는 중이면 지난 시간, 아니면 -1. 다 어두워지면 병정 장면이거나 게임 */
    private float fade = -1;

    OpeningArt(Theme theme, Sfx sfx) {
        this.theme = theme; this.sfx = sfx; name = theme.image("title_name"); setTransform(false);
        tearLine = numbers("open_door.txt"); teeth = numbers("open_teeth.txt");
        door = Cut.texture("open_door.jpg", false); doorMask = Cut.texture("open_door_m.png", false);
        load();
        addListener(new InputListener() {
            @Override public boolean touchDown(InputEvent e, float x, float y, int pointer, int button) { return touch((x - ox()) / scale(), (oy() - y) / scale()); }
        });
    }
    private static float[] numbers(String f) {
        String[] s = Gdx.files.internal("images/" + f).readString("UTF-8").trim().split("[,\\s]+"); float[] r = new float[s.length];
        for (int i = 0; i < r.length; i++) r[i] = Float.parseFloat(s[i]); return r;
    }
    private void load() {
        if (wood != null) return;
        wood = Cut.texture("open_wood.jpg", false); near = Cut.texture("open_wood3.jpg", false); hole = Cut.texture("open_hole.jpg", true);
        hole.setWrap(Texture.TextureWrap.MirroredRepeat, Texture.TextureWrap.MirroredRepeat); parts = new Cut.Sheet("open_parts");
        for (int i = 0; i < 3; i++) { shape[i] = Cut.texture("open_m" + (i + 1) + ".png", false); blur[i] = Cut.texture("open_s" + (i + 1) + ".png", false); }
    }
    /** 게임을 하는 동안에는 큰 그림들을 내려놓는다 */
    void unload() {
        if (wood == null) return;
        wood.dispose(); near.dispose(); hole.dispose(); parts.dispose(); wood = null; mode = Mode.DEEP; fade = -1;
        for (int i = 0; i < 3; i++) { shape[i].dispose(); blur[i].dispose(); }
        dropDoor(); if (soldier != null) { soldier.dispose(); soldier = null; }
    }
    private void dropDoor() { if (door != null) { door.dispose(); doorMask.dispose(); door = null; } }
    void dispose() { unload(); cut.dispose(); }

    // ---------------------------------------------------------------- 흐름
    boolean atDoor() { return mode == Mode.DOOR; }
    /** 메뉴 버튼이 보일 정도 (0~1) */
    float menu() { return mode == Mode.FOREST ? Cut.ss(MENU, MENU + 0.35f, t) : 0; }
    /** 굴 속에 다 내려와 수호자를 고를 수 있는 때 */
    boolean deep() { return mode == Mode.DEEP; }
    /** 게임으로 들어가는 중 (아직 게임 화면을 보여 주기 전) */
    boolean diving() { return toGame && then != null && mode != Mode.FADING; }
    private void go(Mode x) { mode = x; m = 0; }
    private void done() { Runnable r = then; then = null; if (r != null) r.run(); }

    /** 숲(메뉴)으로. 문 앞이면 그대로 */
    void toForest() { load(); then = null; toGame = false; if (mode == Mode.DOOR) return; if (mode == Mode.FOREST) return; quiet(); go(Mode.FOREST); t = 0; grin = 0; say("open_unfold", 0.55f); }
    /** 토끼를 따라 굴로 뛰어든 뒤 r */
    void dive(Runnable r) { then = r; toGame = false; if (mode == Mode.DEEP) { done(); return; } jump(); }
    /** 게임으로 들어간다: 숲에서는 굴로 뛰어들고, 굴 속에서는 바로. 첫 게임이면 병정 장면을 먼저 보여 준다 */
    void enter(Runnable r) {
        then = r; toGame = true;
        if (mode == Mode.FOREST) { jump(); return; }
        intro = mode == Mode.DEEP && !LocalStore.exists(SEEN); fade = 0;
    }
    private void jump() { go(Mode.DIVE); dropDoor(); tear = TORN; t = Math.max(t, WAIT); if (grin < 5) grin = 5; speed = dived ? 1.7f : 1; dived = true; }
    private void say(String n, float v) { if (sfx != null) sfx.play(n, v); }
    private void quiet() { if (sfx != null) for (String n : new String[] { "open_tear", "open_unfold", "open_fall", "open_freeze", "open_soldier" }) sfx.stop(n); }
    /** 그림의 (x, y) 를 눌렀을 때 */
    private boolean touch(float x, float y) {
        if (mode == Mode.DOOR) { go(Mode.FOREST); t = -TEAR; tear = 0; grin = 0; say("open_tear", 0.9f); return true; }
        if (mode == Mode.FOREST) {
            if (t < MENU) { t = MENU; tear = TORN; dropDoor(); }
            else if (x < 480 && y > 1050 && y < 1800) poke = 0;
            else if (grin > 3 && Math.abs(x - 525) < 280 && y > 400 && y < 680) grin = 2.1f;   // 웃음을 누르면 사라졌다가 다시 번진다
            return true;
        }
        if (mode == Mode.DIVE) { if (fade < 0) t = FALL + 9; return true; }
        if (mode == Mode.SOLDIER && m > 0.3f && fade < 0) { m = Math.max(m, OpeningSoldier.LENGTH); return true; }
        return false;
    }

    private static boolean passed(float a, float b, float at) { return a < at && b >= at; }
    private static final float[][] STEPS = { { 5.6f, 0.35f }, { 6.15f, 0.24f }, { 6.6f, 0.18f }, { 7f, 0.13f }, { 7.42f, 0.16f } };
    @Override public void act(float dt) {
        super.act(dt); setBounds(0, 0, getStage().getWidth(), getStage().getHeight());
        dt = Math.min(dt, 0.05f); idle += dt; poke += dt; m += dt;
        if (fade >= 0 && (fade += dt) >= FADE) {   // 다 어두워졌다
            fade = -1; quiet();
            if (intro) { intro = false; LocalStore.write(SEEN, "1"); soldier = new OpeningSoldier(cut); go(Mode.SOLDIER); say("open_soldier", 0.9f); } else go(Mode.FADING);
            return;
        }
        if (mode == Mode.FADING) { if (m >= FADE) { unload(); done(); } return; }
        float was = t;
        if (mode == Mode.FOREST) {
            t = Math.min(t + dt, Math.max(t, WAIT)); grin = t < 2.3f ? 0 : Math.max(2.3f, grin + dt);
            if (tear >= 0 && tear < TORN && (tear += dt) >= TORN) dropDoor();
            if (passed(was, t, 0.2f) && tear >= 0) say("open_unfold", 0.55f);
        } else if (mode == Mode.DIVE) {
            t += dt * speed; grin += dt * speed;
            for (float[] s : STEPS) if (passed(was, t, s[0])) say("move", s[1]);
            if (passed(was, t, FALL - 0.4f)) say("open_fall", 0.9f);
            if (!toGame && passed(was, t, FALL + 1.45f)) say("open_freeze", 0.3f);
            if (fade < 0 && t >= FALL + (toGame ? SHORT : DEEP)) {
                if (t > FALL + 8) { quiet(); t = FALL + DEEP; }
                if (toGame) fade = 0; else { go(Mode.DEEP); done(); }
            }
        } else if (mode == Mode.DEEP) t += dt * Cut.mix(1, 0.22f, Cut.ss(0, 1.6f, m));
        else if (mode == Mode.SOLDIER && fade < 0 && m >= OpeningSoldier.LENGTH) fade = 0;
    }

    // ---------------------------------------------------------------- 놓을 자리
    /** 세로로 긴 그림이 화면을 채우게. 넓은 화면에서는 양옆을 비운다 */
    private float scale() { float s = getHeight() / Cut.H; return Math.min(Math.max(s, getWidth() / Cut.W), s * 1.26f); }
    private float ox() { return (getWidth() - Cut.W * scale()) / 2; }
    private float oy() { return getHeight() / 2 + Cut.H / 2 * scale(); }

    /** 점검용: 정해진 시각의 그림 (숲 시각 at, 병정이면 soldierAt) */
    void still(float tearAt, float at, float soldierAt) {
        then = null; fade = -1; idle = Math.max(0, at); poke = 9; tear = tearAt; grin = at; t = at; mode = soldierAt >= 0 ? Mode.SOLDIER : at < WAIT ? Mode.FOREST : Mode.DIVE; m = soldierAt;
        if (soldierAt >= 0 && soldier == null) soldier = new OpeningSoldier(cut);
    }

    @Override public void draw(Batch b, float pa) {
        float w = getWidth(), h = getHeight(), s = scale(), x = ox();
        if (mode == Mode.FADING) { shade(b, 1 - Cut.ss(0, FADE, m)); return; }
        shade(b, 1);
        cut.begin(b, x, oy(), s);
        if (mode == Mode.SOLDIER) soldier.draw(m);
        else {
            if (mode != Mode.DOOR) { if (t < FULL) forest(Math.max(0, t)); else { bx0 = -x / s; bx1 = Cut.W - bx0; fall(t - FALL, 0, 0, 1); bx0 = 0; bx1 = Cut.W; } }
            if (door != null && tear < TORN) doors(tear);
        }
        cut.end();
        if (mode == Mode.DOOR || mode == Mode.FOREST && tear >= 0 && tear < 0.35f) {
            float nw = 464, nh = nw * name.getRegionHeight() / name.getRegionWidth(); b.setColor(1, 1, 1, 1 - Cut.ss(0, 0.3f, tear)); b.draw(name, (w - nw) / 2, h - nh + Math.min(96, 1296 - h), nw, nh);
        }
        if (mode != Mode.SOLDIER) x *= 1 - Cut.ss(FULL, FULL + 0.7f, t); // 굴 속은 넓은 화면도 다 채운다
        if (x > 0) { b.setColor(Theme.BG); b.draw(theme.whiteRegion(), 0, 0, x, h); b.draw(theme.whiteRegion(), w - x, 0, x, h); }
        if (mode == Mode.SOLDIER) shade(b, 1 - Cut.ss(0, 0.3f, m));
        if (fade >= 0) shade(b, Cut.ss(0, FADE * 0.9f, fade));
        b.setColor(Color.WHITE);
        super.draw(b, pa);
    }
    private void shade(Batch b, float a) { if (a <= 0) return; b.setColor(30 / 255f, 20 / 255f, 34 / 255f, a); b.draw(theme.whiteRegion(), 0, 0, getWidth(), getHeight()); b.setColor(Color.WHITE); }
    private static final float WHITE = Cut.color(1, 1, 1, 1);
    private static float dark(float a) { return Cut.color(24 / 255f, 10 / 255f, 22 / 255f, a); }

    // ---------------------------------------------------------------- 문: 금을 따라 찢어진다
    private static final float[][] LEAVES = { { 226, 701, 97, 3.2f, 1.5f }, { 68, 792, 57, 4, 1.9f }, { 143, 1058, 63, 3.6f, 1.7f }, { 280, 1419, 57, 4, 2 }, { 100, 1518, 63, 3.4f, 1.6f }, { 80, 650, 51, 4, 2.3f }, { 348, 667, 46, 4, 2.1f }, { 228, 958, 57, 3, 1.8f }, { 211, 1151, 57, 3, 2.2f }, { 125, 1265, 68, 3.5f, 1.9f } };
    private static final float[] TIP_T = { 0, 0.16f, 0.42f, 0.6f, 0.84f, 1, 1.2f }, TIP_Y = { -60, 430, 450, 1000, 1030, 1750, 2600 };
    private static final float[] ACROSS = { -50, 0, 14, 30, 50, 75, 105, 145, 190, 235, 280, 325, 370, 415, 460, 510, 560, 610, 660, 720, 800, 1100 };
    private final float[] mesh = new float[60 * 24 * 5];
    private void doors(float at) {
        float q = Cut.step(Math.max(0, at), 12), tip = -60; int rows = tearLine.length, cols = ACROSS.length - 1;
        if (at > 0) { tip = TIP_Y[6]; for (int i = 0; i < 6; i++) if (q < TIP_T[i + 1]) { tip = Cut.mix(TIP_Y[i], TIP_Y[i + 1], (q - TIP_T[i]) / (TIP_T[i + 1] - TIP_T[i])); break; } }
        float go = Cut.io(1.25f, 2.5f, q), sway = 1 - Cut.ss(0, 0.5f, q), ti = Cut.step(idle, 12);
        if (at <= 0) { q = 0; }
        for (int sd = -1; sd <= 1; sd += 2) for (int pass = at > 0 ? 0 : 1; pass < 2; pass++) {
            float px = sd < 0 ? -250 : 1276; Cut.M mv = Cut.ONE.move(sd * 420 * go, 120 * go * go).turn(-sd * 30 * go, px, 2500); int i = 0;
            for (int r = 0; r < rows; r++) {
                float y = r == rows - 1 ? Cut.H : r * 40, age = Math.max(0, (tip - y) / 900), gap = Cut.pow(age, 1.25f) * 70, d = gap * (sd < 0 ? 0.5f : 0.55f) + 5 * Cut.clamp(age * 8), curl = Cut.clamp(gap / 90), cw = 90 * curl + 0.001f, rim = Cut.clamp(age * 6);
                for (float in : ACROSS) {
                    float u = tearLine[r] + sd * in, e = in; for (int k = 0; k < 3; k++) { float o = Cut.clamp(1 - e / cw); e = in + o * o * cw * 0.28f; }
                    float X = tearLine[r] + sd * (e + d), lit = 1 - 0.12f * curl * Cut.exp(-Cut.pow(Math.abs(e - cw * 1.5f) / (cw * 0.5f + 1), 2)), uu = u, vv = y;
                    if (sway > 0) for (int j = 0; j < LEAVES.length; j++) {
                        float[] l = LEAVES[j]; float dx = u - l[0], dy = y - l[1], rr = (dx * dx + dy * dy) / (l[2] * l[2]); if (rr > 6) continue;
                        float th = l[3] * 0.01745f * sway * (Cut.sin(ti * l[4] + j * 1.7f) + 0.4f * Cut.sin(ti * l[4] * 2.3f + j)) * Cut.exp(-rr / 0.9f); uu += dy * th; vv -= dx * th;
                    }
                    Cut.point(mesh, i++, mv.px(X, y), mv.py(X, y) + (pass == 0 ? 10 : 0), pass == 0 ? dark(0.6f * Math.min(1, at * 3)) : Cut.color(lit, lit, lit, rim), uu / Cut.W, vv / Cut.H);
                }
            }
            cut.layer(doorMask, pass == 0 ? 2 : 0, 1, 0.5f, sd > 0, pass == 0, 1, 1, 0, 0); if (pass == 1) cut.rim();
            cut.grid(door, mesh, cols, rows - 1);
        }
    }

    // ---------------------------------------------------------------- 숲
    /** 겹마다 (뒤에서 앞으로): 접힌 자리, 커지는 빠르기, 일어서는 때 */
    private static final float[][] LAYERS = { { 1420, 1, 0.36f }, { 1440, 1.05f, 0.52f }, { 1480, 1.13f, 0.68f }, { 1500, 1.26f, 0.84f }, { 0, 1.26f, 1 }, { 2290, 1.5f, 0.12f } };
    private static final float[] DEPTH = { 0, 0.62f, 0.62f, 0.62f, 0.55f, 0.25f };
    /** 가까이 갈 때 쓰는 확대 그림의 자리 (x, y, 너비, 높이) */
    private static final float NX = 325, NY = 690, NW = 440, NH = 950, CLOSE = 2.45f;
    private static Cut.M about(float z) { return new Cut.M(z, 0, GX - z * GX, 0, z, GY - z * GY); }
    /** 접힌 종이가 탁 서고, 살짝 넘쳤다가 멈춘다 */
    private static float up(float t, float at) { float u = (t - at) / 0.3f; return u <= 0 ? 0 : u < 1 ? 1 - (1 - u) * (1 - u) * (1 - u) : 1 + 0.045f * Cut.exp(-(u - 1) * 3.5f) * Cut.sin((u - 1) * 6); }

    private void forest(float t) {
        float zoom = 1.33f * Cut.pow(Cut.clamp((t - 5.9f) / 3), 2.2f), z = Cut.exp(zoom * 2.1f);
        for (int n = 0; n < 6; n++) {
            float[] l = LAYERS[n]; float h = up(t, l[2]); if (h <= 0) continue;
            Cut.M p = about(Cut.pow(z, l[1])).move(0, l[0]).scale(1, h).move(0, -l[0]); Texture sh = shape[n / 3], bl = blur[n / 3];
            if (n == 0) mouth(t, z, p);
            float d = n == 4 ? DEPTH[n] * (1 - Cut.ss(1.3f, 1.9f, t)) : DEPTH[n];
            boolean close = z > CLOSE && h == 1 && n != 4;
            if (d > 0) { cut.layer(bl, n % 3, 1, 0.5f, false, true, 1, 1, 0, 0); if (n == 5 && z > 1) ground(wood, z, 10 + 5 * n, dark(d), false); else sheet(wood, p, 10 + 5 * n, dark(d), false); }
            float sharp = Math.max(1, Math.min(6, Cut.pow(z, l[1]) * 0.6f)), lit = h < 1 ? 0.55f + 0.45f * h : 1;
            if (close) cut.layer(sh, n % 3, sharp, 0.5f, false, false, NW / Cut.W, NH / Cut.H, NX / Cut.W, NY / Cut.H); else cut.layer(sh, n % 3, sharp, 0.5f, false, false, 1, 1, 0, 0);
            Texture tx = close ? near : wood; if (n == 5 && z > 1) ground(tx, z, 0, WHITE, close); else sheet(tx, p, 0, Cut.color(lit, lit, lit, 1), close);
        }
        smile(z);
        rabbitAndCup(t, z, Cut.pow(z, 1.5f));
        // 맨 앞 덤불
        float h = up(t, 0.22f); if (h <= 0) return;
        Cut.M p = about(Cut.pow(z, 1.5f)).move(0, 2290).scale(1, h).move(0, -2290);
        cut.layer(blur[2], 1, 1, 0.5f, false, true, 1, 1, 0, 0); sheet(wood, p, 11, dark(0.35f), false); cut.layer(shape[2], 1, 1, 0.5f, false, false, 1, 1, 0, 0); sheet(wood, p, 0, WHITE, false);
    }
    private void sheet(Texture tx, Cut.M p, float dy, float c, boolean close) {
        float x0 = close ? NX : 0, y0 = close ? NY : 0, x1 = close ? NX + NW : Cut.W, y1 = close ? NY + NH : Cut.H;
        cut.quad(tx, p.px(x0, y0), p.py(x0, y0) + dy, p.px(x1, y0), p.py(x1, y0) + dy, p.px(x1, y1), p.py(x1, y1) + dy, p.px(x0, y1), p.py(x0, y1) + dy, c, 0, 0, 1, 1);
    }
    /** 땅은 멀수록 천천히, 가까울수록 빨리 커진다: 가로줄마다 배율이 달라서 길이 끊기지 않는다 */
    private void ground(Texture tx, float z, float dy, float c, boolean close) {
        float x0 = close ? NX : 0, x1 = close ? NX + NW : Cut.W, top = close ? NY : 0, tall = close ? NH : Cut.H, end = top + tall; int i = 0, rows = 0;
        for (float y = 1240; ; y = Math.min(end, y + 25)) {
            float s = Cut.pow(z, 1 + 0.5f * Cut.clamp((y - 1445) / 255)), Y = GY + (y - GY) * s + dy, v = (y - top) / tall;
            Cut.point(mesh, i++, GX + (x0 - GX) * s, Y, c, 0, v); Cut.point(mesh, i++, GX + (x1 - GX) * s, Y, c, 1, v);
            if (y >= end || Y > Cut.H + 60) break; rows++;
        }
        cut.grid(tx, mesh, 1, rows);
    }
    /** 맨 안쪽 겹에 난 구멍으로 보이는 굴. 구멍 둘레만 그리고, 나머지는 뒤이어 그리는 숲이 가린다 */
    private void mouth(float t, float z, Cut.M p) {
        float r = 100 * z, ft = t - FALL, s = Math.min(1, Math.max(0.06f, r * 1.13f / 490)), k = Cut.ss(430, 1000, r), cx = bendX(ft, 2 - turns(ft)), cy = bendY(ft, 2 - turns(ft));
        float x0 = Math.max(-20, p.px(405, 0)), x1 = Math.min(Cut.W + 20, p.px(685, 0)), y0 = Math.max(-20, p.py(0, 1040)), y1 = Math.min(Cut.H + 20, p.py(0, 1275));
        bx0 = x0; by0 = y0; bx1 = x1; by1 = y1;
        fall(ft, GX + (cx - GX) * k - s * cx, GY + (cy - GY) * k - s * cy, s);
        bx0 = 0; by0 = 0; bx1 = Cut.W; by1 = Cut.H;
        float v = 0.75f * (1 - Cut.ss(600, 1500, r)), dy = r * 0.1f; if (v <= 0) return;   // 구멍 가장자리가 안쪽에 드리우는 그늘
        cut.layer(blur[2], 0, 2, 0.75f, true, true, 1, 1, 0, 0);
        cut.quad(wood, p.px(405, 1040), p.py(405, 1040), p.px(685, 1040), p.py(685, 1040), p.px(685, 1275), p.py(685, 1275), p.px(405, 1275), p.py(405, 1275), dark(v), 405 / Cut.W, (1040 - dy / z) / Cut.H, 685 / Cut.W, (1275 - dy / z) / Cut.H);
    }

    // ---------------------------------------------------------------- 웃는 입
    private static final float TW = 972;
    /** 가는 미소로 나타나 천천히 번지다가 입꼬리가 찢어진다. 이 줄마다 위아래 이와 입속을 따로 늘린다 */
    private void smile(float zoom) {
        float t = grin; if (t < 2.45f) return;
        int n = teeth.length / 4; Cut.Spr sp = parts.get("_teeth");
        float g = Cut.clamp((t - 3.15f) / 2.1f); g = g * g * (3 - 2 * g) * 0.9f + 0.1f * Cut.clamp((t - 5.2f) / 1.6f);
        float open = Cut.pow(Cut.clamp((g - 0.22f) / 0.78f), 1.15f) * 1.18f, thick = 0.3f + 0.7f * Cut.ss(0, 0.45f, g), wide = 250 + 250 * g, curve = 0.5f + 0.95f * Cut.pow(g, 1.2f), s = wide / TW, low = 0, on = Cut.ss(2.45f, 2.95f, t), a = Cut.ss(2.45f, 2.85f, t);
        for (int i = 0; i < n; i++) low = Math.max(low, teeth[i]);
        float z = Cut.pow(zoom, 1.1f); Cut.M p = about(z).move(525, 548 + 3 * Cut.sin(idle * 1.6f) - 8 * g).turn(1.6f * Cut.sin(idle * 1.1f) - 2.5f * g, 0, 0);
        cut.use(parts);
        for (int i = 0; i < n; i++) {
            float x = Math.min(i * 18, TW - 1), u = Math.abs(x / TW - 0.5f) * 2, out = Math.max(0, u - 0.55f), y = (teeth[i] - low) * s * curve - 34 * g * out * out / 0.2f, px = (x / TW - 0.5f) * wide;
            float c = Cut.color(1, 1, 1, a * Cut.clamp((on * 1.5f - u) / 0.5f)), tu = Cut.mix(sp.u, sp.u2, x / TW);
            for (int k = 0; k < 4; k++) {
                if (k > 0) y += (teeth[k * n + i] - teeth[(k - 1) * n + i]) * s * (k == 2 ? open : thick);
                Cut.point(mesh, k * n + i, p.px(px, y), p.py(px, y), c, tu, Cut.mix(sp.v, sp.v2, teeth[k * n + i] / 370));
            }
        }
        cut.grid(parts.color, mesh, n - 1, 3);
    }

    // ---------------------------------------------------------------- 토끼와 찻잔
    private static final float[][] PATH = { { 260, 1786, 1, 1 }, { 540, 1532, 0.5f, 1 }, { 606, 1432, 0.33f, 1 }, { 508, 1345, 0.235f, -1 }, { 556, 1290, 0.165f, 1 }, { 548, 1150, 0.085f, 1 } };
    private static final float[] AIR = { 0.42f, 0.36f, 0.33f, 0.31f, 0.5f };
    private float hx, hy, hs, hf, stretch, tilt, earUp, pawUp, sx, sy;
    /** 길을 따라 뛴다. 굴에 들어갔으면 false */
    private boolean hop(float t) {
        int i = 0; while (i < 5 && t >= STEPS[i][0] + AIR[i]) i++;
        if (i == 5) return false;
        float[] a = PATH[i], b = PATH[i + 1]; float t0 = STEPS[i][0], d = AIR[i];
        if (t < t0) {
            float land = i > 0 ? Cut.exp(-(t - STEPS[i - 1][0] - AIR[i - 1]) * 16) : 0, pre = Cut.ss(t0 - 0.2f, t0 - 0.06f, t);
            hx = sx = a[0]; hy = sy = a[1]; hs = a[2]; hf = i > 0 && pre > 0.3f ? b[3] : a[3]; stretch = 1 - 0.2f * Math.min(1, 0.8f * land + pre); tilt = -5 * pre - 9 * land; earUp = 26 * pre + 8 * land; pawUp = -10 * pre + 20 * land; return true;
        }
        float u = (t - t0) / d; hs = a[2] * Cut.pow(b[2] / a[2], u); sx = hx = Cut.mix(a[0], b[0], u); sy = Cut.mix(a[1], b[1], u); hy = sy - (i == 0 ? 330 : i == 4 ? 520 : 360) * hs * 4 * u * (1 - u); hf = i > 0 ? b[3] : 1;
        stretch = 1 + 0.16f * Cut.sin(3.1416f * u); tilt = 10 - 34 * u - (i == 4 ? 70 * u : 0); earUp = 36 - 52 * u + (i == 4 ? 26 * Cut.sin(u * 9) : 0); pawUp = 66 - 34 * u + (i == 4 ? 30 * Cut.sin(u * 11) : 0); return true;
    }
    private float pdx, pdy, pShade;
    private void limb(String n, String shadow, Cut.M p) { cut.shadow(shadow, 0, 0, p, pdx, pdy, 0.42f); cut.part(n, p, pShade); }
    private void limb(String n, Cut.M p) { limb(n, n, p); }

    private void rabbitAndCup(float t, float z, float zf) {
        cut.use(parts); float c = idle, b1 = Cut.sin(c * 2.1f), life = c % 7;   // life: 가만히 있을 때 가끔 귀와 앞발을 움직인다
        float cup = t > 1.15f ? Cut.back(1.15f, 1.5f, t, 2) : 0;
        if (cup > 0) {
            float scare = Cut.bump(t, 4.3f, 0.6f) + Cut.bump(poke, 0.25f, 0.4f);
            if (t > 1.6f) steam(about(zf), t);
            pdx = 5; pdy = 11; pShade = 1; limb("cup", about(zf).turn(1.6f * Cut.sin(c * 23) * scare, 820, 1515, 1, Math.max(0.02f, cup)));
        }
        float rise = t > 1 ? Cut.back(1, 1.35f, t, 1.9f) : 0; if (rise <= 0) return;
        float fear = Math.max(Cut.ss(4.05f, 4.25f, t) * (1 - Cut.ss(5, 5.4f, t)), Cut.ss(0, 0.12f, poke) * (1 - Cut.ss(0.6f, 1, poke)));
        boolean move = t > STEPS[0][0] - 0.2f; hx = sx = 260; hy = sy = 1786; hs = hf = stretch = 1; tilt = earUp = pawUp = 0;
        if (move && !hop(t)) return;
        if (t > STEPS[0][0] + 0.29f && t < STEPS[4][0] + 0.1f) {   // 땅에 지는 그림자
            float w = Math.max(3, 125 * hs * (1 - 0.45f * Math.min(1, (sy - hy) / (330 * hs)))); Cut.Spr s = parts.get("~head");
            cut.alpha(0.5f); cut.part(s, 0, 0, about(z).move(sx - w * 1.4f, sy - w * 0.28f).scale(2.8f * w / s.w, 0.56f * w / s.h), 1); cut.alpha(1);
        }
        pShade = 1 - 0.25f * Cut.ss(6.1f, 7.8f, t); pdx = 5 * hs; pdy = 11 * hs;
        Cut.M r = about(z).move(hx, hy).scale(hf * hs, hs).turn(tilt, 0, -190).scale(1 / (float) Math.sqrt(stretch), stretch).move(-260, -1786).turn(0, 260, 1786, 1, Math.max(0.02f, rise) * (1 + 0.006f * b1 - 0.03f * fear));
        float look = 5 * Cut.ss(2.5f, 2.9f, t) * (1 - Cut.ss(4.05f, 4.25f, t)), head = move ? -tilt * 0.5f : 1.2f * b1 - 5 * Cut.bump(life, 1.8f, 0.6f) + look + 8 * fear;
        Cut.M hm = r.move(-6 * fear, -2 * b1 - 4 * fear).turn(head, 290, 1340);
        limb("tail", r.turn(5 * Cut.sin(c * 17) * (Cut.bump(life, 1.85f, 0.4f) + fear), 95, 1680));
        limb("paw2", r.turn(1.5f * b1 + 9 * fear * Cut.sin(c * 22) + pawUp * 0.8f - 7 * Cut.bump(life, 4.4f, 0.6f), 335, 1420));
        limb("body", r);
        limb("paw1", r.turn(1.3f * Cut.sin(c * 2.1f - 0.5f) + 13 * fear + 4 * fear * Cut.sin(c * 22 - 1) + pawUp - 9 * Cut.bump(life, 4.25f, 0.6f), 270, 1430));
        limb("ear1", hm.turn(1.5f * b1 - 9 * Cut.bump(life, 1.6f, 0.25f) + 5 * Cut.bump(life, 1.85f, 0.25f) + 16 * fear + 2 * fear * Cut.sin(c * 26) + earUp, 225, 1215));
        limb("ear2", hm.turn(1.2f * Cut.sin(c * 2.1f - 0.6f) + 9 * Cut.bump(life, 5.5f, 0.28f) - 5 * Cut.bump(life, 5.7f, 0.25f) + 20 * fear + 2 * fear * Cut.sin(c * 26 - 1) + earUp * 1.2f, 215, 1250));
        limb(!move && fear < 0.1f && (Math.abs(life - 2.6f) < 0.065f || Math.abs(life - 5.1f) < 0.065f) ? "_blink" : "head", "head", hm);
        limb("bow", r.turn(head * 0.5f + 1.6f * Cut.sin(c * 2.1f - 0.8f), 328, 1385));
    }
    private void steam(Cut.M p, float t) {
        Cut.Spr s = parts.get("_steam"); p = p.move(826, 1345 + 6 * Cut.sin(idle * 1.3f)).turn(3 * Cut.sin(idle * 0.9f), 0, 0, 0.25f, 0.25f).move(-s.w / 2, -s.h); float on = 0.5f * Cut.ss(1.6f, 2.4f, t) * (0.8f + 0.2f * Cut.sin(idle * 1.7f));
        for (int i = 0; i <= 16; i++) for (int k = 0; k < 2; k++) {
            float y = s.h * i / 16, x = s.w * k - 22 * Cut.sin(y / 120 + idle * 2.6f) * (1 - y / s.h);
            Cut.point(mesh, i * 2 + k, p.px(x, y), p.py(x, y), Cut.color(1, 1, 1, on * Cut.clamp(Cut.sin(3.1416f * i / 16) * 1.5f)), k == 0 ? s.u : s.u2, Cut.mix(s.v, s.v2, i / 16f));
        }
        cut.grid(parts.color, mesh, 1, 16);
    }

    // ---------------------------------------------------------------- 낙하
    private static final float HX = 522, HY = 1668;
    private static float depth(float t) { return t < 0 ? 0.25f + 0.35f * t + 3.7f / 3.5f * (Cut.exp(3.5f * t) - 1) : 0.25f + t * 0.55f + 1 - Cut.exp(-3.5f * t) + (t < 2.4f ? 0.16f * t * t : 0.16f * 5.76f + 0.77f * (t - 2.4f)); }
    private static float turns(float t) { float u = depth(t); return u - (float) Math.floor(u); }
    /** 굴이 휘어 있어서 깊이마다 가운데가 다르다 */
    private static float bendX(float t, float d) { float w = Math.min(1, d / 2.2f), v = t + d * 0.5f, k = Cut.ss(0, 0.5f, t), e = Cut.ss(0, 1.5f, t); return GX + (HX - GX) * e + k * w * (70 * Cut.sin(v * 1.5f) + 30 * Cut.sin(v * 2.7f)); }
    private static float bendY(float t, float d) { float w = Math.min(1, d / 2.2f), v = t + d * 0.5f, k = Cut.ss(0, 0.5f, t), e = Cut.ss(0, 1.5f, t); return GY + 200 * e + k * w * 60 * Cut.sin(v * 1.15f + 1); }
    private static final float GRAY = 1;
    private static float wave(float t) { return t <= GRAY ? 0 : 1500 * Cut.pow((t - GRAY) / 1.05f, 1.5f); }
    /** 함께 떨어지는 물건: 그림, 나오는 때, 걸리는 시간, 각도, 가운데에서 떨어진 정도, 크기, 도는 빠르기 */
    private static final float[][] THINGS = { { 10, -0.95f, 1.5f, 0, 420, 210, 70 }, { 3, -0.75f, 1.6f, 180, 400, 430, 40 }, { 6, -0.5f, 1.5f, 20, 450, 260, 80 }, { 2, -0.45f, 1.7f, 175, 400, 640, 45 }, { 11, -0.25f, 1.5f, 0, 430, 180, 90 }, { 4, -0.15f, 1.7f, 15, 380, 680, 38 },
            { 0, 0, 2, -10, 350, 980, 16 }, { 10, 0.3f, 1.5f, 210, 420, 240, 70 }, { 3, 0.5f, 1.6f, 90, 430, 420, 45 }, { 11, 0.7f, 1.5f, 290, 450, 190, 80 }, { 1, 0.75f, 1.9f, 110, 370, 860, 26 }, { 6, 1.15f, 1.5f, 90, 470, 230, 75 }, { 2, 1.35f, 1.7f, 275, 400, 600, 40 }, { 10, 1.55f, 1.5f, 150, 450, 170, 90 }, { 4, 1.75f, 1.7f, 200, 390, 640, 38 }, { 3, 2, 1.6f, 60, 420, 460, 42 } };
    private float bx0 = 0, by0 = 0, bx1 = Cut.W, by1 = Cut.H;
    private final float[][] order = new float[THINGS.length + 1][2];

    /** 떨어지기 시작한 뒤 t 초의 굴. 화면에서는 (vx, vy) 만큼 옮기고 vs 배로 */
    private void fall(float t, float vx, float vy, float vs) {
        float u = depth(t), fr = turns(t), rot = 2.6f * Cut.sin(t * 1.9f), wr = wave(t); int n0 = (int) Math.floor(u);
        for (int j = 2; j >= 0; j--) {
            float s = 1.32f * Cut.pow(2.2f, fr - j), cx = bendX(t, Math.max(0, j - fr)), cy = bendY(t, Math.max(0, j - fr)), a = rot * (1 + 0.25f * j) * 0.017453293f, k = Cut.cos(a) / s, q = Cut.sin(a) / s, fx = ((n0 + j) & 1) != 0 ? -1 : 1;
            cut.ring(vx, vy, vs, cx, cy, s, (n0 + j) * 1.9f, j < 2, bendX(t, 0.6f), bendY(t, 0.6f), wr);
            for (int i = 0; i < 4; i++) {
                float X = i == 1 || i == 2 ? bx1 : bx0, Y = i > 1 ? by1 : by0, x = (X - vx) / vs - cx, y = (Y - vy) / vs - cy;
                Cut.point(mesh, i == 2 ? 3 : i == 3 ? 2 : i, X, Y, WHITE, ((k * x - q * y) * fx + HX) / Cut.W, (q * x + k * y + HY) / Cut.H);
            }
            cut.grid(hole, mesh, 1, 1);
        }
        int n = 0;
        for (int i = 0; i < THINGS.length; i++) { float a = (t - THINGS[i][1]) / THINGS[i][2]; if (a > 0 && a <= 1.45f) { order[n][0] = Cut.exp(3.1f * (a - 1)); order[n++][1] = i; } }
        if (t >= -0.44f && t < 2.6f) { order[n][0] = 0.42f * Cut.exp(-1.2f * t); order[n++][1] = -1; }
        Arrays.sort(order, 0, n, (x, y) -> Float.compare(x[0], y[0]));
        cut.use(parts); Cut.M view = new Cut.M(vs, 0, vx, 0, vs, vy);
        for (int i = 0; i < n; i++) if (order[i][1] < 0) tumble(t, view); else thing(t, (int) order[i][1], order[i][0], view);
    }
    private void thing(float t, int i, float r, Cut.M view) {
        float[] p = THINGS[i]; float R = r * (p[5] * 0.5f + p[4]), a = (t - p[1]) / p[2], th = (190 * p[1] + p[3] + 50 * a - 20) * 0.017453293f, d = 2.2f * Math.max(0, 1 - r), x = bendX(t, d) + R * Cut.cos(th) * 0.8f, y = bendY(t, d) + R * Cut.sin(th) * 1.2f, m = p[5] * r * 0.75f;
        if (x < -m || x > Cut.W + m || y < -m || y > Cut.H + m) return;
        // 흑백 물결이 닿은 때
        float hit = -1; for (float v = GRAY; v <= t; v += 1 / 24f) if (wave(v) >= Cut.exp(3.1f * ((v - p[1]) / p[2] - 1)) * (p[5] * 0.5f + p[4])) { hit = v; break; }
        String n = "o" + (int) p[0]; Cut.Spr s = parts.get(n); float k = p[5] * r / Math.max(s.w, s.h), turn = p[0] == 0 ? 14 - p[6] * Cut.step(t - p[1], 8) : -(p[6] * Cut.step(t - p[1] + i * 0.0375f, 8) + i * 47);
        Cut.M at = view.move(x, y).turn(turn, 0, 0, k, k); pShade = 0.55f + 0.45f * Math.min(1, r * 3.2f);
        cut.shadow(n, -s.w / 2, -s.h / 2, at, 8 * r * view.a, Math.min(50, 26 * r) * view.a, 0.45f);
        if (hit >= 0) cut.gray(1, (t - hit) / 0.36f, s); cut.part(s, -s.w / 2, -s.h / 2, at, pShade); if (hit >= 0) cut.gray(0, 0, null);
    }
    /** 뛰어든 자리와 빠르기를 그대로 이어받아, 버둥거리며 머리부터 떨어지는 토끼 */
    private void tumble(float t, Cut.M view) {
        float v = t + 0.44f, K = 490 / 113f, h0 = 0.085f, a0 = -94, cx = bendX(Math.max(0, t), 1), cy = bendY(Math.max(0, t), 1);
        Cut.M end = Cut.ONE.turn(a0, 0, -190); float px = K * (548 - GX + h0 * end.px(0, -286)), py = K * (1150 - GY + h0 * end.py(0, -286)), vx = K * -8 / 0.5f, vy = K * (-140 + 4 * 520 * h0) / 0.5f, f = 0.2f * (1 - Cut.exp(-v / 0.2f));
        float s = v < 0.95f ? Cut.mix(h0 * K, 0.56f, Cut.ss(0, 0.95f, v)) : 0.56f * Cut.exp(-1.25f * (v - 0.95f)), k = s / 0.56f, w = Cut.ss(0, 1, v);
        float ox = cx + 13 + 230 * k * Cut.sin(Math.min(v, 0.95f) * 1.5f + Math.max(0, v - 0.95f) * 1.9f), oy = cy - 65 - 130 * k * Cut.ss(0, 0.9f, v) * Cut.cos(Math.max(0, v - 0.7f) * 1.7f);
        float x = Cut.mix(cx + px + vx * f, ox, w), y = Cut.mix(cy + py + vy * f, oy, w), turn = a0 - 254 * (1 - Cut.pow(1 - Math.min(v, 1.9f) / 1.9f, 1.56f)) + 10 * Cut.sin(Math.max(0, v - 1.5f) * 3), p = v * 13, on = Cut.ss(0, 0.12f, v), st = 1 + 0.1f * Cut.sin(p * 0.5f) * on;
        Cut.M r = view.move(x, y).turn(turn, 0, 0, s, s).scale(1 / (float) Math.sqrt(st), st).move(-260, -1500), hm = r.turn((-8 + 13 * Cut.sin(p * 0.5f - 0.8f)) * on + 47 * (1 - on), 290, 1340);
        pdx = 8 * s * view.a; pdy = 20 * s * view.a; pShade = 0.75f + 0.2f * Cut.ss(0, 0.7f, v);
        limb("tail", r.turn(22 * Cut.sin(p * 1.5f), 95, 1680)); limb("paw2", r.turn(38 + 46 * Cut.sin(p), 335, 1420)); limb("body", r); limb("paw1", r.turn(42 - 50 * Cut.sin(p + 0.5f), 270, 1430));
        limb("ear1", hm.turn(-14 + 30 * Cut.sin(p * 0.5f - 1.7f), 225, 1215)); limb("ear2", hm.turn(-6 + 34 * Cut.sin(p * 0.5f - 2.2f), 215, 1250)); limb("head", hm); limb("bow", r.turn(-4 + 20 * Cut.sin(p - 1), 328, 1385));
    }

    /** 뒤에 버튼이 있어도 그림 어디든 누를 수 있게 */
    @Override public Actor hit(float x, float y, boolean touchable) { Actor a = super.hit(x, y, touchable); return a != null ? a : x >= 0 && y >= 0 && x < getWidth() && y < getHeight() ? this : null; }
    /** 문 화면의 안내가 숨 쉬듯 밝아지게 */
    float breath() { return 0.88f + 0.12f * Cut.sin(idle * 2.6f); }
}
