package island.gdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
 * 처음 화면의 그림과 움직임. 문 그림이 금을 따라 찢어지면 토끼굴 숲이 겹겹이 일어서고(여기가 메뉴), 토끼를 따라 굽은 길을 따라 들어가면 굴 속(수호자 고르기)이다.
 * 새 게임의 첫 판에만 짧은 이야기(굳어 가는 굴 → 카드 병정)가 나온다. 글은 data/opening.txt.
 * 그림은 모두 평평한 겹이고, 겹마다 커지는 빠르기가 달라서 깊이가 생긴다. 좌표는 1026x2280 그림의 것 (Cut 참고). 움직이는 중에 누르면 끝으로 건너뛴다.
 */
class OpeningArt extends Group {
    private static final String SEEN = "island-opening.txt";
    /** 숲 장면 안의 시각(초): 버튼이 나오는 때, 다 일어서서 기다리는 때 */
    private static final float MENU = 1.5f, WAIT = 5.35f;
    private static final float TEAR = 0.9f, TORN = 3.6f, FADE = 0.35f;
    /** 들어가기(초): 토끼가 굽은 길을 따라 오른쪽, 왼쪽, 오른쪽으로 세 번 뛰고 굴로 뛰어든다. 뛸 때마다 한 걸음 다가가고, 지나온 숲이 접힌다. 뛰는 때와 걸리는 시간, 그때까지 커진 배율의 로그 */
    private static final float[] HOP = { 0.05f, 0.52f, 0.95f, 1.38f }, AIR = { 0.38f, 0.35f, 0.35f, 0.52f }, NEAR = { 0, 0.45f, 0.95f, 1.5f, 2.8f };
    /** 굴이 화면을 채우는 때, 바닥의 책이 보이기 시작하는 때, 책에 내려앉는 때, 바로 게임으로 갈 때 어두워지기 시작하는 때 */
    private static final float FULL = 2.05f, BOOK = 2.85f, LAND = 4.5f, SHORT = 1.7f;
    /** 토끼가 뛰기 전에 웃는 입이 연기처럼 사라지는 시간 (이동안 m 은 0 보다 작다) */
    private static final float VANISH = 0.65f;
    /** 이야기: 굴 장면의 길이, 병정 장면의 길이 */
    private static final float FALLING = 5.2f, SOLDIER = OpeningSoldier.LENGTH + 1.9f;
    private static final float GX = 545, GY = 1165;
    private enum Mode { DOOR, FOREST, DIVE, DEEP, FALL, SOLDIER, FADING }

    private final Theme theme; private final Sfx sfx; private final TextureRegion name;
    private final Cut cut = new Cut();
    private Texture door, doorMask, wood, near, hole; private final Texture[] shape = new Texture[3], blur = new Texture[3];
    private Cut.Sheet parts; private OpeningSoldier soldier;
    private final float[] tearLine, teeth;
    private Mode mode = Mode.DOOR;
    /** t = 숲 장면의 시각, tear = 문이 찢어지기 시작한 뒤, idle = 늘 흐르는 시계, grin = 웃음의 시각, poke = 토끼를 누른 뒤, m = 지금 모드에 들어선 뒤 */
    private float t, tear = -1, idle, grin, poke = 9, m; private boolean fresh;
    private Runnable then; private boolean toGame;
    /** 어두워지는 중이면 지난 시간, 아니면 -1. 다 어두워지면 병정 장면이거나 게임 */
    private float fade = -1;

    OpeningArt(Theme theme, Sfx sfx) {
        this.theme = theme; this.sfx = sfx; name = theme.image("title_name"); setTransform(false);
        tearLine = numbers("open_door.txt"); teeth = numbers("open_teeth.txt"); script();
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
hole.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat); parts = new Cut.Sheet("open_parts");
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
    void dispose() { unload(); cut.dispose(); for (Texture t : figures.values()) t.dispose(); }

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
    /** 게임으로 들어간다: 숲에서는 굴로 뛰어들고, 굴 속에서는 바로. fresh = 새 판. 새 게임으로 수호자를 골라 시작하는 첫 판이면 이야기를 먼저 보여 준다 (메뉴의 배우기는 이야기 없이) */
    void enter(boolean fresh, Runnable r) { then = r; toGame = true; this.fresh = fresh && mode == Mode.DEEP && !LocalStore.exists(SEEN); if (mode == Mode.FOREST) jump(); else fade = 0; }
    private void jump() { go(Mode.DIVE); dropDoor(); tear = TORN; t = Math.max(t, WAIT); if (grin > 2.45f) m = -VANISH; }

    /** 이번에 이야기를 보여 줬는지: 첫 지역 안내에서 같은 장면 글을 뺀다 */
    static boolean told;
    /** 이야기의 글 (data/opening.txt): 장면 | 나오는 때 | 사라지는 때 | 글 */
    private static final List<String[]> LINES = new ArrayList<>();
    private static void script() {
        LINES.clear();
        for (String l : Gdx.files.internal("data/opening.txt").readString("UTF-8").split("\n")) { l = l.trim(); String[] p = l.split("\\s*\\|\\s*", 4); if (!l.startsWith("#") && p.length == 4) LINES.add(p); }
    }
    /** 지금 보일 글의 번호 (없으면 -1) */
    int line() {
        if (!story() || fade >= 0) return -1;
        for (int i = 0; i < LINES.size(); i++) { String[] l = LINES.get(i); if (l[0].equals(mode == Mode.FALL ? "굴" : "병정") && m >= Float.parseFloat(l[1]) && m < Float.parseFloat(l[2])) return i; }
        return -1;
    }
    static String text(int i) { return LINES.get(i)[3]; }
    /** 이야기만 다시 보여 준 뒤 r */
    void tell(Runnable r) { load(); then = r; toGame = true; fresh = false; fall(); }
    private void fall() { quiet(); fade = -1; go(Mode.FALL); say("open_fall", 0.8f); }
    boolean story() { return mode == Mode.FALL || mode == Mode.SOLDIER; }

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
        if (mode == Mode.DIVE) { if (!toGame) m = Math.max(m, LAND - 0.4f); return true; }
        if (story() && m > 0.3f) { if (fade < 0) fade = 0; return true; }   // 이야기는 한 장면씩 건너뛴다
        return false;
    }

    private static boolean passed(float a, float b, float at) { return a < at && b >= at; }
    @Override public void act(float dt) {
        super.act(dt); setBounds(0, 0, getStage().getWidth(), getStage().getHeight());
        dt = Math.min(dt, 0.05f); idle += dt; poke += dt; float last = m; m += dt;
        if (fade >= 0 && (fade += dt) >= FADE) {   // 다 어두워졌다
            fade = -1; quiet();
            if (mode == Mode.FALL) { soldier = new OpeningSoldier(cut); go(Mode.SOLDIER); say("open_soldier", 0.9f); }
            else if (fresh) { fresh = false; LocalStore.write(SEEN, "1"); told = true; fall(); }
            else go(Mode.FADING);
            return;
        }
        if (mode == Mode.FADING) { if (m >= FADE) { unload(); done(); } return; }
        float was = t;
        if (mode == Mode.FOREST) {
            t = Math.min(t + dt, Math.max(t, WAIT)); grin = t < 2.3f ? 0 : Math.max(2.3f, grin + dt);
            if (tear >= 0 && tear < TORN && (tear += dt) >= TORN) dropDoor();
            if (passed(was, t, 0.2f) && tear >= 0) say("open_unfold", 0.55f);
        } else if (mode == Mode.DIVE) {
            for (int i = 0; i < 4; i++) if (passed(last, m, HOP[i])) say("move", 0.3f + 0.05f * i);
            if (toGame) { if (fade < 0 && m >= SHORT) fade = 0; }
            else {
                if (passed(last, m, 1.75f)) say("open_fall", 0.6f);
                if (m >= LAND) { float x = m; go(Mode.DEEP); m = x; quiet(); say("open_unfold", 0.4f); done(); }   // 책 위에 수호자가 일어선다
            }
        } else if (mode == Mode.FALL) {
            if (passed(last, m, 3.1f)) say("open_freeze", 0.3f);
            if (fade < 0 && m >= FALLING) fade = 0;
        } else if (mode == Mode.SOLDIER && fade < 0 && m >= SOLDIER) fade = 0;
    }

    // ---------------------------------------------------------------- 놓을 자리
    /** 세로로 긴 그림이 화면을 채우게. 넓은 화면에서는 양옆을 비운다 */
    private float scale() { float s = getHeight() / Cut.H; return Math.min(Math.max(s, getWidth() / Cut.W), s * 1.26f); }
    private float ox() { return (getWidth() - Cut.W * scale()) / 2; }
    private float oy() { return getHeight() / 2 + Cut.H / 2 * scale(); }

    /** 점검용: 정해진 시각의 그림 (f 숲, d 뛰어들기, a 이야기의 굴, s 병정) */
    void still(char k, float at) {
        then = null; fade = -1; poke = 9; idle = at; tear = k == 'f' ? at + TEAR : TORN; t = grin = k == 'f' ? at : 9; m = at;
        mode = k == 'f' ? Mode.FOREST : k == 'd' ? Mode.DIVE : k == 'a' ? Mode.FALL : Mode.SOLDIER; if (k == 's' && soldier == null) soldier = new OpeningSoldier(cut);
    }

    @Override public void draw(Batch b, float pa) {
        float w = getWidth(), h = getHeight(), s = scale(), x = ox();
        if (mode == Mode.FADING) { shade(b, 1 - Cut.ss(0, FADE, m)); return; }
        shade(b, 1);
        cut.begin(b, x, oy(), s);
        if (mode == Mode.SOLDIER) soldier.draw(m);
        else {
            if (mode != Mode.DOOR) { if (mode == Mode.FOREST || mode == Mode.DIVE && m < FULL) forest(Math.max(0, t), mode == Mode.DIVE ? Math.max(0, m) : 0);
                else { side = x / s; if (mode == Mode.FALL) fall(m - 1.6f); else if (mode == Mode.DIVE) fall(m - FULL); else page(m); } }
            if (door != null && tear < TORN) doors(tear);
        }
        cut.end();
        if (mode == Mode.DOOR || mode == Mode.FOREST && tear >= 0 && tear < 0.35f) {
            float nw = 464, nh = nw * name.getRegionHeight() / name.getRegionWidth(); b.setColor(1, 1, 1, 1 - Cut.ss(0, 0.3f, tear)); b.draw(name, (w - nw) / 2, h - nh + Math.min(96, 1296 - h), nw, nh);
        }
        if (mode != Mode.SOLDIER) if (mode != Mode.DOOR && mode != Mode.FOREST) x *= 1 - Cut.ss(FULL - 0.3f, FULL + 0.3f, mode == Mode.FALL ? 9 : m); // 굴 속은 넓은 화면도 다 채운다
        if (x > 0) { b.setColor(Theme.BG); b.draw(theme.whiteRegion(), 0, 0, x, h); b.draw(theme.whiteRegion(), w - x, 0, x, h); }
        if (story()) shade(b, 1 - Cut.ss(0, 0.3f, m));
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
    /** 겹마다 (뒤에서 앞으로): 접힌 자리, 커지는 빠르기, 일어서는 때, 들어갈 때 접히는 때 */
    private static final float[][] LAYERS = { { 1420, 1, 0.36f, 9 }, { 1440, 1.05f, 0.52f, 9 }, { 1480, 1.13f, 0.68f, 0.64f }, { 1500, 1.26f, 0.84f, 0.1f }, { 0, 1.26f, 1, 0.06f }, { 2290, 1.5f, 0.12f, 1.6f } };
    /** 지나온 숲이 접힌다: 일어설 때와 거꾸로 밑동 쪽으로 누워 앞 덤불 뒤로 들어간다 (지붕은 위로) */
    private static float shut(float dive, float at) { float u = Cut.clamp((dive - at) / 0.5f); return 1 - u * u * (2.2f - 1.2f * u); }
    private static final float[] DEPTH = { 0, 0.62f, 0.62f, 0.62f, 0.55f, 0.25f };
    /** 가까이 갈 때 쓰는 확대 그림의 자리 (x, y, 너비, 높이) */
    private static final float NX = 325, NY = 690, NW = 440, NH = 950, CLOSE = 2.45f;
    private static Cut.M about(float z) { return new Cut.M(z, 0, GX - z * GX, 0, z, GY - z * GY); }
    /** 접힌 종이가 탁 서고, 살짝 넘쳤다가 멈춘다 */
    private static float up(float t, float at) { float u = (t - at) / 0.3f; return u <= 0 ? 0 : u < 1 ? 1 - (1 - u) * (1 - u) * (1 - u) : 1 + 0.045f * Cut.exp(-(u - 1) * 3.5f) * Cut.sin((u - 1) * 6); }

    /** dive = 뛰어든 뒤 지난 시간 */
    private void forest(float t, float dive) {
        float log = 0; for (int i = 0; i < 4; i++) { float u = Cut.clamp((dive - HOP[i] - 0.04f) / (i < 3 ? 0.42f : FULL - HOP[3] - 0.04f)); log += (NEAR[i + 1] - NEAR[i]) * (i < 3 ? u * u * (3 - 2 * u) : u * u); }
        float z = Cut.exp(log);
        for (int n = 0; n < 6; n++) {
            float[] l = LAYERS[n]; float f = shut(dive, l[3]), h = up(t, l[2]) * f; if (h <= 0) continue;
            Cut.M p = about(Cut.pow(z, l[1])).move(0, l[0] + 320 * Cut.pow(1 - f, 4)).scale(1, h).move(0, -l[0]); Texture sh = shape[n / 3], bl = blur[n / 3];
            if (n == 0) mouth(z, dive, p);
            float d = n == 4 ? DEPTH[n] * (1 - Cut.ss(1.3f, 1.9f, t)) : DEPTH[n];
            boolean close = z > CLOSE && h > 0.97f && n != 4;
            if (d > 0) { cut.layer(bl, n % 3, 1, 0.5f, false, true, 1, 1, 0, 0); if (n == 5 && z > 1) ground(wood, z, h, 10 + 5 * n, dark(d), false); else sheet(wood, p, 10 + 5 * n, dark(d), false); }
            float sharp = Math.max(1, Math.min(6, Cut.pow(z, l[1]) * 0.6f)), lit = Math.min(1, 0.5f + 0.5f * h);
            if (close) cut.layer(sh, n % 3, sharp, 0.5f, false, false, NW / Cut.W, NH / Cut.H, NX / Cut.W, NY / Cut.H); else cut.layer(sh, n % 3, sharp, 0.5f, false, false, 1, 1, 0, 0);
            Texture tx = close ? near : wood; if (n == 5 && z > 1) ground(tx, z, h, 0, WHITE, close); else sheet(tx, p, 0, Cut.color(lit, lit, lit, 1), close);
        }
        smile(z);
        rabbitAndCup(t, dive, z, Cut.pow(z, 1.5f)); if (dive >= JUMP) { cut.use(parts); tumble(dive - JUMP); }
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
    private void ground(Texture tx, float z, float h, float dy, float c, boolean close) {
        float x0 = close ? NX : 0, x1 = close ? NX + NW : Cut.W, top = close ? NY : 0, tall = close ? NH : Cut.H, end = top + tall; int i = 0, rows = 0;
        for (float y = 1240; ; y = Math.min(end, y + 25)) {
            float s = Cut.pow(z, 1 + 0.5f * Cut.clamp((y - 1445) / 255)), Y = Cut.H + 60 - (Cut.H + 60 - GY - (y - GY) * s) * h + dy, v = (y - top) / tall;
            Cut.point(mesh, i++, GX + (x0 - GX) * s, Y, c, 0, v); Cut.point(mesh, i++, GX + (x1 - GX) * s, Y, c, 1, v);
            if (y >= end || Y > Cut.H + 60) break; rows++;
        }
        cut.grid(tx, mesh, 1, rows);
    }
    /** 맨 안쪽 겹에 난 구멍으로 보이는 굴. 구멍 둘레만 그리고, 나머지는 뒤이어 그리는 숲이 가린다 */
    private void mouth(float z, float dive, Cut.M p) {
        float r = 100 * z; tube(GX, GY, Math.min(1, r * 1.13f / 490), 152 * z, sink(dive), 0, 1, 0); if (r * 1.13f >= 490) things(dive - FULL);
        float v = 0.75f * (1 - Cut.ss(600, 1500, r)), dy = r * 0.1f; if (v <= 0) return;   // 구멍 가장자리가 안쪽에 드리우는 그늘
        cut.layer(blur[2], 0, 2, 0.75f, true, true, 1, 1, 0, 0);
        cut.quad(wood, p.px(405, 1040), p.py(405, 1040), p.px(685, 1040), p.py(685, 1040), p.px(685, 1275), p.py(685, 1275), p.px(405, 1275), p.py(405, 1275), dark(v), 405 / Cut.W, (1040 - dy / z) / Cut.H, 685 / Cut.W, (1275 - dy / z) / Cut.H);
    }

    // ---------------------------------------------------------------- 웃는 입
    private static final float TW = 972;
    /** 가는 미소로 나타나 천천히 번지다가 입꼬리가 찢어진다. 이 줄마다 위아래 이와 입속을 따로 늘린다 */
    private void smile(float zoom) {
        float t = grin, gone = mode == Mode.DIVE ? Cut.clamp((m + VANISH) / (VANISH + 0.1f)) : 0; if (t < 2.45f || gone >= 1) return;
        int n = teeth.length / 4; Cut.Spr sp = parts.get("_teeth");
        float g = Cut.clamp((t - 3.15f) / 2.1f); g = g * g * (3 - 2 * g) * 0.9f + 0.1f * Cut.clamp((t - 5.2f) / 1.6f);
        float open = Cut.pow(Cut.clamp((g - 0.22f) / 0.78f), 1.15f) * 1.18f, thick = 0.3f + 0.7f * Cut.ss(0, 0.45f, g), wide = 250 + 250 * g, curve = 0.5f + 0.95f * Cut.pow(g, 1.2f), s = wide / TW, low = 0, on = Cut.ss(2.45f, 2.95f, t), a = Cut.ss(2.45f, 2.85f, t);
        for (int i = 0; i < n; i++) low = Math.max(low, teeth[i]);
        float z = Cut.pow(zoom, 1.1f); Cut.M p = about(z).move(525, 548 + 3 * Cut.sin(idle * 1.6f) - 8 * g).turn(1.6f * Cut.sin(idle * 1.1f) - 2.5f * g, 0, 0);
        cut.use(parts);
        // 사라질 때는 어긋난 그림 여러 장이 입꼬리부터 흩어져 올라간다
        for (int copy = 0; copy < (gone > 0 ? 5 : 1); copy++) {
            for (int i = 0; i < n; i++) {
                float x = Math.min(i * 18, TW - 1), u = Math.abs(x / TW - 0.5f) * 2, out = Math.max(0, u - 0.55f), y = (teeth[i] - low) * s * curve - 34 * g * out * out / 0.2f, px = (x / TW - 0.5f) * wide, f = Cut.clamp(gone * 1.7f - 0.7f * (1 - u)), f2 = f * f;
                float c = Cut.color(1, 1, 1, a * Cut.clamp((on * 1.5f - u) / 0.5f) * (gone > 0 ? 0.4f * Cut.pow(1 - f, 1.5f) : 1)), tu = Cut.mix(sp.u, sp.u2, x / TW);
                for (int k = 0; k <= 12; k++) {
                    int band = Math.min(2, k / 4); float w = (k - band * 4) / 4f, from = teeth[band * n + i], tall = (teeth[(band + 1) * n + i] - from), Y = y + (band > 0 ? (teeth[n + i] - teeth[i]) * s * thick : 0) + (band > 1 ? (teeth[2 * n + i] - teeth[n + i]) * s * open : 0) + tall * s * (band == 1 ? open : thick) * w, X = px;
                    if (f > 0) { X += 60 * f * Cut.sin(Y * 0.021f + i * 0.12f + copy * 1.9f + gone * 4); Y += f * 26 * Cut.sin(i * 0.33f + copy * 2.3f + gone * 3) - f2 * (70 + 34 * copy); }
                    Cut.point(mesh, k * n + i, p.px(X, Y), p.py(X, Y), c, tu, Cut.mix(sp.v, sp.v2, (from + tall * w) / 370));
                }
            }
            cut.grid(parts.color, mesh, n - 1, 12);
        }
    }

    // ---------------------------------------------------------------- 토끼와 찻잔
    private float hx, hy, hs, stretch, tilt, earUp, pawUp;
    /** 토끼가 딛는 자리 (x, y, 크기, 그쪽으로 뛸 때 보는 쪽): 처음 자리, 길이 굽는 세 곳, 굴 속 */
    private static final float[][] STEPS = { { 260, 1786, 1, 1 }, { 640, 1440, 0.43f, 1 }, { 478, 1338, 0.235f, -1 }, { 578, 1284, 0.125f, 1 }, { GX, GY, 0.01f, 1 } };
    /** 굴로 몸을 날리는 때. 여기부터는 숲이 아니라 화면을 기준으로 떨어진다 (tumble) */
    private static final float JUMP = HOP[3] + 0.06f;
    private float face;
    /** 굽은 길을 따라 좌우로 뛰다가 굴로 뛰어든다. 방향을 바꿀 때는 종이 인형처럼 휙 뒤집힌다. 다 들어갔으면 false */
    private boolean leap(float d) {
        int i = 0; while (i < 3 && d >= HOP[i + 1]) i++;
        boolean in = i == 3; float[] a = STEPS[i], b = STEPS[i + 1]; float u = (d - HOP[i] - 0.06f) / AIR[i], land = Cut.clamp((u - 1) * AIR[i] / 0.08f);
        if (in && u >= 1) return false;
        float pre = u < 0 ? Cut.clamp((d - HOP[i]) / 0.06f) : u >= 1 ? Cut.sin(3.1416f * land) : 0; face = Cut.mix(a[3], b[3], Cut.clamp((d - HOP[i]) / 0.13f)); if (Math.abs(face) < 0.15f) face = face < 0 ? -0.15f : 0.15f;
        u = Cut.clamp(u); float air = Cut.sin(3.1416f * u); hs = a[2] * Cut.pow(b[2] / a[2], in ? u * 0.9f + 0.1f * u * u : u); float w = in ? (a[2] - hs) / (a[2] - b[2]) : u;
        hx = Cut.mix(a[0], b[0], w); hy = Cut.mix(a[1], b[1], w) - (in ? 75 : 330 * (float) Math.sqrt(a[2] * b[2])) * air;
        stretch = 1 - 0.16f * pre + 0.15f * air; tilt = in ? 14 * air - 60 * u * u : -5 * pre + (10 - 30 * u) * air; earUp = 24 * pre - 24 * air; pawUp = 58 * air - 9 * pre; return true;
    }
    private float pdx, pdy, pShade;
    private void limb(String n, String shadow, Cut.M p) { cut.shadow(shadow, 0, 0, p, pdx, pdy, 0.42f); cut.part(n, p, pShade); }
    private void limb(String n, Cut.M p) { limb(n, n, p); }

    private void rabbitAndCup(float t, float dive, float z, float zf) {
        cut.use(parts); float c = idle, b1 = Cut.sin(c * 2.1f), life = c % 7;   // life: 가만히 있을 때 가끔 귀와 앞발을 움직인다
        float cup = t > 1.15f ? Cut.back(1.15f, 1.5f, t, 2) : 0;
        if (cup > 0) {
            float scare = Cut.bump(t, 4.3f, 0.6f) + Cut.bump(poke, 0.25f, 0.4f);
            if (t > 1.6f && dive <= 0) steam(about(zf), t);
            pdx = 5; pdy = 11; pShade = 1; limb("cup", about(zf).turn(1.6f * Cut.sin(c * 23) * scare, 820, 1515, 1, Math.max(0.02f, cup)));
        }
        float rise = t > 1 ? Cut.back(1, 1.35f, t, 1.9f) : 0; if (rise <= 0) return;
        float fear = Math.max(Cut.ss(4.05f, 4.25f, t) * (1 - Cut.ss(5, 5.4f, t)), Cut.ss(0, 0.12f, poke) * (1 - Cut.ss(0.6f, 1, poke)));
        boolean move = dive > 0; hx = 260; hy = 1786; hs = stretch = face = 1; tilt = earUp = pawUp = 0;
        if (dive >= JUMP) return; if (move) leap(dive);
        pShade = 1 - 0.45f * Cut.ss(1.55f, 1.9f, dive); pdx = 5 * hs; pdy = 11 * hs;
        Cut.M r = about(z).move(hx, hy).scale(face * hs, hs).turn(tilt, 0, -190).scale(1 / (float) Math.sqrt(stretch), stretch).move(-260, -1786).turn(0, 260, 1786, 1, Math.max(0.02f, rise) * (1 + 0.006f * b1 - 0.03f * fear));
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
    /** 굴의 깊이는 벽 그림을 로그로 밀어 만든다 (로그 2.2 만큼이 깊이 1). 메뉴에서는 멈춰 있고, 뛰어들 때만 내려간다 */
    private static final float LOG = 0.7885f;
    private static float sink(float dive) { float u = Math.max(0, dive - 1.35f); return 1.25f * (u < 0.65f ? u * u / 1.3f : u - 0.325f); }
    /** 떨어지는 동안 굴이 조금씩 휜다 (curve 만큼). d = 화면에서 얼마나 안쪽인지 */
    private float bendX(float t, float d) { float v = t + d * 0.5f; return GX + curve * Math.min(1, d / 2.2f) * (70 * Cut.sin(v * 1.5f) + 30 * Cut.sin(v * 2.7f)); }
    private float bendY(float t, float d) { float v = t + d * 0.5f; return GY + curve * Math.min(1, d / 2.2f) * 60 * Cut.sin(v * 1.15f + 1); }
    private float side, curve;
    private static final int ROUND = 40, DEEPS = 30;
    private final float[] wall = new float[(ROUND + 1) * (DEEPS + 1) * 5];
    /** 굴 벽: 가운데 (cx, cy), 배율 s, 반지름 max 까지. bend 가 0 이 아니면 그 시각만큼 휜다 */
    private void tube(float cx, float cy, float s, float max, float depth, float bend, float light, float wave) {
        float r0 = 5, step = (float) Math.log(max / s / r0) / DEEPS; cut.tube(cx, cy, wave);
        for (int i = 0; i <= DEEPS; i++) {
            float r = r0 * Cut.exp(step * i), d = Cut.clamp((float) Math.log(490 / r) / LOG / 2.2f) * 2.2f, x = bend == 0 ? cx : bendX(bend, d), y = bend == 0 ? cy : bendY(bend, d), v = ((float) Math.log(r) - LOG * depth) / 3.14159265f, l = light * (0.1f + 0.9f * Cut.clamp(r / 230)) * (i == 0 ? 0 : 1);
            for (int k = 0; k <= ROUND; k++) { float a = 6.2831853f * k / ROUND, w = l * (1 + 0.1f * Cut.sin(a)); Cut.point(wall, i * (ROUND + 1) + k, x + s * r * Cut.cos(a), y + s * r * Cut.sin(a), Cut.color(w, w, w, 1), (float) k / ROUND, v); }
        }
        float in = s * r0 * 1.1f, x = bend == 0 ? cx : bendX(bend, 2.2f), y = bend == 0 ? cy : bendY(bend, 2.2f), c = Cut.color(0, 0, 0, 1);
        cut.quad(hole, x - in, y - in, x + in, y - in, x + in, y + in, x - in, y + in, c, 0, 0, 1, 1);
        cut.grid(hole, wall, ROUND, DEEPS);
    }
    private static final float GRAY = 1;
    private static float wave(float t) { return t <= GRAY ? 0 : 1500 * Cut.pow((t - GRAY) / 1.05f, 1.5f); }
    /** 함께 떨어지는 물건: 그림, 나오는 때, 각도, 가운데에서 떨어진 정도, 크기, 도는 빠르기, 눈앞까지 오는 시간. 빠르기가 달라도 서로, 그리고 토끼와 겹치지 않는 각도를 골랐다 (이야기 / 토끼를 따라 들어갈 때) */
    private static final float[][] THINGS = { { 10, -0.95f, 220, 360, 210, 70, 1.60f }, { 3, -0.78f, 20, 360, 400, 40, 1.35f }, { 6, -0.70f, 120, 440, 260, 80, 1.80f }, { 2, -0.42f, 280, 360, 560, 45, 1.60f }, { 11, -0.30f, 180, 360, 180, 90, 2.00f }, { 4, -0.08f, 20, 360, 600, 38, 1.40f }, { 0, -0.05f, 100, 360, 760, 16, 2.10f }, { 10, 0.40f, 260, 360, 240, 70, 1.50f }, { 3, 0.60f, 0, 360, 400, 45, 1.35f }, { 11, 0.60f, 220, 360, 190, 80, 1.90f }, { 1, 0.90f, 60, 360, 720, 26, 1.80f }, { 6, 1.25f, 320, 360, 230, 75, 1.40f }, { 2, 1.25f, 120, 360, 560, 40, 1.70f }, { 10, 1.40f, 300, 360, 170, 90, 2.00f }, { 4, 1.70f, 200, 360, 600, 38, 1.45f }, { 3, 1.84f, 40, 360, 440, 42, 1.70f } };
    private static final float[][] DROPS = { { 10, -0.95f, 0, 620, 220, 70, 1.90f }, { 3, -0.62f, 260, 520, 360, 40, 1.35f }, { 6, -0.70f, 70, 420, 260, 80, 1.75f }, { 2, -0.35f, 170, 720, 480, 45, 1.40f }, { 11, -0.50f, 110, 420, 190, 90, 1.95f }, { 4, -0.10f, 270, 620, 500, 38, 1.25f }, { 0, -0.35f, 210, 520, 600, 16, 1.90f }, { 10, 0.10f, 10, 620, 220, 70, 1.45f }, { 1, -0.10f, 310, 720, 560, 26, 1.60f } };
    /** 떨어지는 굴. 이야기에서는 물건과 벽이 흑백으로 굳고, 토끼를 따라 들어갈 때는 토끼가 함께 떨어진다 */
    private void fall(float t) {
        boolean tale = mode == Mode.FALL; curve = tale ? 1 : Cut.ss(0, 0.8f, t);
        tube(GX, GY, 1, 2600, tale ? 1.15f * (t + 2) : sink(t + FULL), t + 9, 1, tale ? wave(t) : 0); float m = t + FULL;
        if (!tale && m > BOOK) { night(Cut.ss(BOOK, LAND - 0.3f, m)); place(m); book(); }
        things(t); if (!tale) { cut.use(parts); tumble(m - JUMP); }
    }
    private final float[][] order = new float[THINGS.length][2];
    private void things(float t) {
        float[][] list = mode == Mode.FALL ? THINGS : DROPS; cut.use(parts); int n = 0;
        for (int i = 0; i < list.length; i++) { float a = (t - list[i][1]) / list[i][6]; if (a > 0 && a <= 1.45f) { order[n][0] = Cut.exp(3.1f * (a - 1)); order[n++][1] = i; } }
        Arrays.sort(order, 0, n, (x, y) -> Float.compare(x[0], y[0]));
        for (int i = 0; i < n; i++) { int k = (int) order[i][1]; thing(t, k, list[k], order[i][0]); }
    }
    /** 길에서 굴로 몸을 날린 토끼가 버둥거리며 떨어지다가, 다가오는 책의 토끼 자리에 바로 서서 내려앉는다 */
    private void tumble(float v) {
        float end = LAND - JUMP, m = v + JUMP, w = Cut.ss(BOOK - JUMP + 0.2f, end - 0.1f, v), drop = Cut.clamp((v - end + 0.5f) / 0.5f), on = Cut.ss(0.05f, 0.25f, v) * (1 - Cut.ss(end - 0.45f, end - 0.05f, v)), p = v * 13;
        float s = Cut.mix(Cut.mix(Cut.mix(0.56f, 0.42f, Cut.ss(0, 0.45f, v)), 0.5f, Cut.ss(0.4f, 1.2f, v)), SIT * bw, w), u = Cut.clamp(v / 0.6f), t = m - FULL + 9;
        float ox = bendX(t, 1) + 70 * Cut.sin(v * 1.9f - 0.6f), oy = bendY(t, 1) - 25 - 50 * Cut.cos(Math.max(0, v - 0.7f) * 1.7f), x = Cut.mix(693, ox, Cut.ss(0, 0.9f, v)), y = Cut.mix(1538, oy, u * (2 - u));
        if (w > 0) { x = Cut.mix(x, bx + (900 / 1024f - 0.5f) * bw * bk, w); y = Cut.mix(y, by + (672 / 754f - 0.5f) * bh * bk - 286 * s - 300 * (1 - drop * drop), w); }   // 마지막에는 위에서 툭 떨어진다
        float q = Cut.clamp((v - 0.1f) / (end - 0.15f)), turn = 14 * Cut.bump(v, 0.12f, 0.25f) - 360 * (1 - Cut.pow(1 - q, 1.7f)), hit = Cut.bump(v, end + 0.05f, 0.14f), st = 1 + 0.12f * (1 - Cut.ss(0.05f, 0.25f, v)) * Cut.clamp(v / 0.05f) + 0.1f * Cut.sin(p * 0.5f) * on - 0.16f * hit;
        float side = 1 - 2 * Cut.ss(2.2f, 2.42f, v); if (Math.abs(side) < 0.12f) side = side < 0 ? -0.12f : 0.12f;
        Cut.M r = Cut.ONE.move(x, y).turn(turn, 0, 0, s, s).move(0, 286).scale(side / (float) Math.sqrt(st), st).move(-260, -1786), hm = r.turn((-8 + 13 * Cut.sin(p * 0.5f - 0.8f)) * on, 290, 1340);
        pdx = 8 * s; pdy = 20 * s; pShade = 1 - 0.12f * w;
        limb("tail", r.turn(22 * Cut.sin(p * 1.5f) * on, 95, 1680)); limb("paw2", r.turn((38 + 46 * Cut.sin(p)) * on, 335, 1420)); limb("body", r); limb("paw1", r.turn((42 - 50 * Cut.sin(p + 0.5f)) * on, 270, 1430));
        limb("ear1", hm.turn((-14 + 30 * Cut.sin(p * 0.5f - 1.7f)) * on, 225, 1215)); limb("ear2", hm.turn((-6 + 34 * Cut.sin(p * 0.5f - 2.2f)) * on, 215, 1250)); limb("head", hm); limb("bow", r.turn((-4 + 20 * Cut.sin(p - 1)) * on, 328, 1385));
    }
    /** 내려앉은 토끼의 크기: 책 그림에 그려진 토끼에 맞춘다 (책 너비에 대한 비율) */
    private static final float SIT = 0.00026f;
    /** 책의 배율, 가운데, 다 왔을 때의 너비와 높이 (그림 좌표) */
    private float bk, bx, by, bw, bh;
    /** 굴 바닥: 게임에서 땅을 올려놓는 그 책이 멀리서 보이기 시작해, 떨어지는 만큼 다가와 화면 아래에 놓인다. 수호자를 고르는 동안에는 움직이지 않는다 */
    private void place(float m) {
        TextureRegion r = theme.image("map_book"); float u = Cut.clamp((m - BOOK) / (LAND - BOOK)), first = Cut.exp(-3.3f), at, s = scale();
        bw = bookWidth(getWidth(), getHeight()) / s; bh = bw * r.getRegionHeight() / r.getRegionWidth() * 1.08f;
        bk = Cut.exp(3.3f * (u * (1.5f - 0.5f * u) - 1)); at = (bk - first) / (1 - first);
        bx = Cut.mix(bendX(m - FULL + 9, 2.2f), (getWidth() / 2 - ox()) / s, at); by = Cut.mix(bendY(m - FULL + 9, 2.2f), (oy() - FLOOR) / s - bh / 2, at); bk *= 1 - 0.015f * Cut.bump(m, LAND + 0.06f, 0.14f);
    }
    /** 책에 그려진 토끼는 덤불로 덮는다: 그 자리에 떨어진 토끼가 그대로 앉는다 */
    private void book() {
        Color o = MapView.BOOK; cut.plain(); float x = bx - bw * bk / 2, y = by - bh * bk / 2, k = bw * bk / 1024, h = bh * bk / 754, c = Cut.color(o.r, o.g, o.b, Cut.ss(0.037f, 0.06f, bk));
        plate(theme.image("map_book"), x, y, bw * bk, bh * bk, c); plate(theme.image("open_book_bush"), x + 800 * k, y + 490 * h, 190 * k, 210 * h, c);
    }
    private void plate(TextureRegion r, float x, float y, float w, float h, float c) { cut.quad(r.getTexture(), x, y, x + w, y, x + w, y + h, x, y + h, c, r.getU(), r.getV(), r.getU2(), r.getV2()); }
    private void night(float a) { Color c = Theme.SEA; cut.plain(); plate(theme.whiteRegion(), -side, 0, Cut.W + 2 * side, Cut.H, Cut.color(c.r, c.g, c.b, a)); }
    /** 수호자를 고르는 화면의 배경: 책과, 떨어져 앉은 토끼뿐이다 */
    private void page(float m) { m = Math.min(m, LAND + 1); night(1); place(m); book(); cut.use(parts); tumble(m - JUMP); }
    // ---------------------------------------------------------------- 수호자: 숲처럼 겹겹이 일어선다
    private final Map<String, Texture> figures = new HashMap<>();
    /** 겹의 모양은 guardian_<id>_m.png (빨강, 초록, 파랑, 나머지 = 뒤에서부터). (x, y) 는 왼쪽 아래, t = 펴지기 시작한 뒤, 접을 때는 음수 */
    void figure(Batch b, String id, float x, float y, float size, float t) {
        TextureRegion r = theme.image("guardian_" + id); if (r == null) return;
        Texture m = figures.get(id); if (m == null) figures.put(id, m = Cut.texture("guardian_" + id + "_m.png", false));
        cut.begin(b, x, y + size, size / 640);
        for (int n = 0; n < 4; n++) {
            float h = t < 0 ? 1 - Cut.pow(Cut.clamp(-t / FOLD), 2) : up(t, 0.14f * n); if (h <= 0.01f) continue;
            float lit = Math.min(1, 0.5f + 0.5f * h), top = 632 - 632 * h, low = 632 + 8 * h;
            for (int k = 0; k < 2; k++) {
                cut.layer(m, n, k == 0 ? 1.5f : 4, n == 3 ? 0.72f : 0.28f, n == 3, k == 0, 1, 1, 0, 0); float d = k == 0 ? 9 : 0;
                cut.quad(r.getTexture(), d * 0.6f, top + d, 640 + d * 0.6f, top + d, 640 + d * 0.6f, low + d, d * 0.6f, low + d, k == 0 ? dark(0.4f) : Cut.color(lit, lit, lit, 1), 0, 0, 1, 1);
            }
        }
        cut.end();
    }
    /** 먼저 서 있던 수호자가 접히는 시간 */
    static final float FOLD = 0.16f;
    /** 고르기 화면에서 책이 놓이는 높이(수호자 카드 바로 위)와 너비 */
    static final float FLOOR = 262;
    static float bookWidth(float w, float h) { return Math.min(w * 1.02f, (h - FLOOR) * 0.72f); }
    private void thing(float t, int i, float[] p, float r) {
        float R = r * (p[4] * 0.5f + p[3]), a = (t - p[1]) / p[6], th = (p[2] + 30 * a) * 0.017453293f, d = 2.2f * Math.max(0, 1 - r), x = bendX(t + 9, d) + R * Cut.cos(th) * 0.8f, y = bendY(t + 9, d) + R * Cut.sin(th) * 1.2f, m = p[4] * r * 0.75f;
        if (x < -m - side || x > Cut.W + m + side || y < -m || y > Cut.H + m) return;
        // 흑백 물결이 닿은 때
        float hit = -1; if (mode == Mode.FALL) for (float v = GRAY; v <= t; v += 1 / 24f) if (wave(v) >= Cut.exp(3.1f * ((v - p[1]) / p[6] - 1)) * (p[4] * 0.5f + p[3])) { hit = v; break; }
        String n = "o" + (int) p[0]; Cut.Spr s = parts.get(n); float k = p[4] * r / Math.max(s.w, s.h), turn = p[0] == 0 ? 14 - p[5] * Cut.step(t - p[1], 8) : -(p[5] * Cut.step(t - p[1] + i * 0.0375f, 8) + i * 47);
        Cut.M at = Cut.ONE.move(x, y).turn(turn, 0, 0, k, k); pShade = 0.55f + 0.45f * Math.min(1, r * 3.2f);
        cut.shadow(n, -s.w / 2, -s.h / 2, at, 8 * r, Math.min(50, 26 * r), 0.45f);
        if (hit >= 0) cut.gray(1, (t - hit) / 0.36f, s); cut.part(s, -s.w / 2, -s.h / 2, at, pShade); if (hit >= 0) cut.gray(0, 0, null);
    }
    /** 뒤에 버튼이 있어도 그림 어디든 누를 수 있게 */
    @Override public Actor hit(float x, float y, boolean touchable) { Actor a = super.hit(x, y, touchable); return a != null ? a : x >= 0 && y >= 0 && x < getWidth() && y < getHeight() ? this : null; }
    /** 문 화면의 안내가 숨 쉬듯 밝아지게 */
    float breath() { return 0.88f + 0.12f * Cut.sin(idle * 2.6f); }
}
