package island.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;

/**
 * 처음 화면의 그림과 움직임: 문을 누르면 열리며 책 표지로 다가가고, 표지가 넘어가면 책 속 터널이 보이고, 판을 시작하면 터널 끝의 빛으로 들어간다.
 * 책은 540x1200 크기로 그린 뒤 화면에 맞게 줄인다. 움직이는 중에 누르면 끝으로 건너뛴다.
 */
class TitleArt extends Group {
    static final float BW = 540, BH = 1200;
    private static final float OPEN_T = 1.6f, TURN_T = 1.1f, CLOSE_T = 0.5f, DIVE_T = 1.5f, FADE_T = 0.5f;
    // 문 그림(841x1870) 안의 자리: 문짝, 책 앞을 가리는 문틀 (tools/art/title.py 와 같은 값)
    private static final float DW = 841, DH = 1870, LX = 250, LY = 870, LW = 336, LH = 475, FX = 236, FY = 736, FW = 368, FH = 743, HX = 418, HY = 1107, HW = 326;
    // 터널 그림(841x1870) 속 빛의 자리와, 표지의 창에서 그 빛이 보일 자리 (왼쪽 위 기준)
    private static final float TX = 427, TY = 985, WX = 274, WY = 600;
    private enum Mode { DOOR, OPENING, COVER, TURNING, OPEN, CLOSING, DIVING, FADING }

    private final Theme theme;
    private final TextureRegion door, frame, leaf, tunnel, name, bush1, bush2, glow;
    /** 표지 위의 버튼을 담는 칸 (540x1200, 아래가 0) */
    final Group cover = new Group();
    /** 표지를 두른 띠: 책이 펼쳐지기 전에 옆으로 빠진다 */
    final Group strap = new Group();
    private Mode mode = Mode.DOOR;
    private float t, clock;
    private Runnable then;
    private FrameBuffer shot;

    TitleArt(Theme theme) {
        this.theme = theme;
        door = theme.image("title_door"); frame = theme.image("title_frame"); leaf = theme.image("title_leaf"); tunnel = theme.image("title_tunnel");
        name = theme.image("title_name"); bush1 = theme.image("title_bush1"); bush2 = theme.image("title_bush2"); glow = theme.image("title_glow");
        setTransform(false);
        cover.setSize(BW, BH); addActor(cover);
        addListener(new InputListener() {
            @Override public boolean touchDown(InputEvent e, float x, float y, int pointer, int button) {
                if (mode == Mode.DOOR) { if (Ui.clickSound != null) Ui.clickSound.run(); go(Mode.OPENING); return true; }
                if (moving()) { t = 99; return true; }
                return false;
            }
        });
    }

    boolean moving() { return mode == Mode.OPENING || mode == Mode.TURNING || mode == Mode.CLOSING || mode == Mode.DIVING; }
    boolean atDoor() { return mode == Mode.DOOR; }
    /** 책 속으로 들어가는 중 (아직 게임 화면을 보여 주기 전) */
    boolean diving() { return dive && then != null && (mode == Mode.TURNING || mode == Mode.DIVING); }
    private boolean dive;

    private void go(Mode m) { mode = m; t = 0; sync(); }
    /** 책 표지로. 펼쳐 있었으면 덮는다 */
    void toCover() { then = null; dive = false; if (mode == Mode.DOOR || mode == Mode.OPENING) return; go(mode == Mode.OPEN ? Mode.CLOSING : Mode.COVER); }
    /** 표지를 넘기고 나서 r */
    void open(Runnable r) { if (mode == Mode.OPEN) { r.run(); return; } then = r; dive = false; go(Mode.TURNING); }
    /** 책 속으로 들어간 뒤 r. 덮여 있으면 표지부터 넘긴다 */
    void enter(Runnable r) { then = r; dive = true; go(mode == Mode.OPEN ? Mode.DIVING : Mode.TURNING); }

    @Override public void act(float dt) {
        super.act(dt);
        setBounds(0, 0, getStage().getWidth(), getStage().getHeight());
        dt = Math.min(dt, 0.1f); t += dt; clock += dt;
        if (mode == Mode.OPENING && t >= OPEN_T) go(Mode.COVER);
        else if (mode == Mode.TURNING && t >= TURN_T) { if (dive) go(Mode.DIVING); else { Runnable r = then; then = null; go(Mode.OPEN); if (r != null) r.run(); } }
        else if (mode == Mode.CLOSING && t >= CLOSE_T) go(Mode.COVER);
        else if (mode == Mode.DIVING && t >= DIVE_T) go(Mode.FADING);
        else if (mode == Mode.FADING && t >= FADE_T) { Runnable r = then; then = null; if (r != null) r.run(); }
        sync();
        if ((mode == Mode.TURNING && t >= STRAP || mode == Mode.CLOSING) && !shotReady) snap();
    }

    private static final float STRAP = 0.22f;
    private boolean shotReady;
    /** 지금 순간에 맞게 표지를 놓는다 */
    private void sync() {
        strap.setX(mode == Mode.TURNING ? 300 * Math.min(1, t / STRAP) : 0);
        strap.getColor().a = mode == Mode.TURNING ? 1 - Math.min(1, t / STRAP) : mode == Mode.CLOSING ? 0 : 1;
        cover.setTouchable(mode == Mode.COVER ? Touchable.childrenOnly : Touchable.disabled);
        if (mode != Mode.TURNING && mode != Mode.CLOSING || mode == Mode.TURNING && t < STRAP) shotReady = false;
        cover.setVisible(mode == Mode.OPENING || mode == Mode.COVER || mode == Mode.TURNING && !shotReady);
        float s = fit(); place(getWidth() / 2, getHeight() / 2, s);
        if (mode == Mode.OPENING) { float z = zoom(); place(camX(z), camY(z), HW / BW * doorScale() * z); }
    }
    private float bx, by, bs; // 책의 왼쪽 아래와 배율
    private void place(float cx, float cy, float s) { bs = s; bx = cx - BW / 2 * s; by = cy - BH / 2 * s; cover.setPosition(bx, by); cover.setScale(s); }
    private float fit() { return Math.min(getWidth() / BW, getHeight() / BH); }

    // ---------------------------------------------------------------- 문
    private float doorScale() { float s = getHeight() / DH; return Math.min(Math.max(s, getWidth() / DW), s * 1.26f); }
    private static float part(float x, float a, float b) { return Interpolation.smooth.apply(MathUtils.clamp((x - a) / (b - a), 0, 1)); }
    private float near() { return mode == Mode.OPENING ? part(t, 0.4f, OPEN_T) : 0; }
    private float zoom() { return (float) Math.exp(Math.log(fit() / (HW / BW * doorScale())) * near()); }
    /** 문 한가운데가 화면에서 놓일 자리: 다가갈수록 화면 가운데로 */
    private float camX(float z) { float x = getWidth() / 2 + (HX - DW / 2) * doorScale(); return MathUtils.lerp(x, getWidth() / 2, near()); }
    private float camY(float z) { float y = getHeight() / 2 - (HY - DH / 2) * doorScale(); return MathUtils.lerp(y, getHeight() / 2, near()); }
    /** 문 그림 안의 조각을 카메라에 맞춰 */
    private void onDoor(Batch b, TextureRegion r, float x, float y, float w, float h) {
        float z = zoom(), s = doorScale() * z; b.draw(r, camX(z) + (x - HX) * s, camY(z) - (y + h - HY) * s, w * s, h * s);
    }
    /** 화면 자리로 적은 조각도 함께 다가온다 */
    private void inFront(Batch b, TextureRegion r, float x, float y, float w, float h, float more) {
        float z = 1 + (zoom() - 1) * more, x0 = getWidth() / 2 + (HX - DW / 2) * doorScale(), y0 = getHeight() / 2 - (HY - DH / 2) * doorScale();
        b.draw(r, camX(1) + (x - x0) * z, camY(1) + (y - y0) * z, w * z, h * z);
    }

    // ---------------------------------------------------------------- 그리기
    @Override public void draw(Batch b, float pa) {
        float w = getWidth(), h = getHeight();
        if (mode == Mode.FADING) { b.setColor(1, 1, 1, (1 - Interpolation.smooth.apply(Math.min(1, t / FADE_T))) * pa); b.draw(glow, 0, 0, w, h); b.setColor(Color.WHITE); return; }
        b.setColor(Theme.BG.r, Theme.BG.g, Theme.BG.b, pa); b.draw(theme.whiteRegion(), 0, 0, w, h);
        b.setColor(1, 1, 1, pa);
        boolean outside = mode == Mode.DOOR || mode == Mode.OPENING;
        if (outside) onDoor(b, door, 0, 0, DW, DH);
        if (mode != Mode.DOOR) { tunnel(b); super.draw(b, pa); b.setColor(1, 1, 1, pa); }
        if (mode == Mode.TURNING && shotReady) page(b, part(t, STRAP, TURN_T));
        if (mode == Mode.CLOSING && shotReady) page(b, 1 - part(t, 0, CLOSE_T));
        if (outside) {
            if (mode == Mode.OPENING) {
                b.setColor(1, 1, 1, pa * (1 - part(t, OPEN_T - 0.4f, OPEN_T))); onDoor(b, frame, FX, FY, FW, FH);
                float z = zoom(), s = doorScale() * z, a = part(t, 0, 0.75f), l = 1 - 0.45f * a; b.setColor(l, l, l, pa * (1 - part(t, OPEN_T - 0.6f, OPEN_T - 0.25f)));
                float x = camX(z) + (LX - HX) * s, y = camY(z) - (LY + LH - HY) * s;
                turn(b, leaf.getTexture(), 0, 1, x, y, LW * s, LH * s, 105 * a, 4.3f * LW * s, x + LW * s / 2);
                b.setColor(1, 1, 1, pa);
            }
            float nw = 464, nh = nw * name.getRegionHeight() / name.getRegionWidth(), low = 800f * bush2.getRegionHeight() / bush2.getRegionWidth();
            inFront(b, name, (w - nw) / 2, h - nh + Math.min(96, 1296 - h), nw, nh, 1.15f);
            for (float x = w / 2 - 330 - 800 * MathUtils.ceil(Math.max(0, w / 2 - 330) / 800); x < w; x += 800) inFront(b, bush2, x, 0, 800, low, 1.3f);
        }
        if (mode == Mode.DIVING) { b.setColor(1, 1, 1, pa * (float) Math.pow(MathUtils.clamp((t - 0.7f) / (DIVE_T - 0.8f), 0, 1), 1.5)); b.draw(glow, 0, 0, w, h); }
        b.setColor(Color.WHITE);
    }

    /** 책 속 터널. 덮여 있는 동안은 책 넓이만, 들어갈 때는 화면 가득 */
    private void tunnel(Batch b) {
        float w = getWidth(), h = getHeight(), f = fit(), k = bs / f;
        float full = mode == Mode.DIVING ? 1 : mode == Mode.OPEN ? 1 : mode == Mode.TURNING ? part(t, STRAP, TURN_T) : mode == Mode.CLOSING ? 1 - part(t, 0, CLOSE_T) : 0;
        float d = mode == Mode.DIVING ? Math.min(1, t / (DIVE_T - 0.1f)) : 0, q = (float) Math.exp(Math.log(8) * d * d);
        float lx = bx + WX * bs, ly = by + (BH - WY) * bs;
        // 덮여 있을 때는 창에 맞춘 크기, 펼치면서 화면을 덮을 만큼 커진다 (넓은 화면에서는 양옆을 비운다)
        float ox = (w - BW * f) / 2 + WX * f, oy = (h - BH * f) / 2 + (BH - WY) * f;
        float need = Math.max(Math.max(ox / TX, (w - ox) / (DW - TX)), Math.max((h - oy) / TY, oy / (DH - TY)));
        float s = MathUtils.lerp(f * 0.661f, Math.max(f * 0.661f, Math.min(need, f * 0.92f)), full) * k;
        float cx = MathUtils.lerp(lx, w / 2, d), cy = MathUtils.lerp(ly, h / 2, d);
        float x0 = MathUtils.lerp(bx, 0, full), x1 = MathUtils.lerp(bx + BW * bs, w, full), y0 = MathUtils.lerp(by, 0, full), y1 = MathUtils.lerp(by + BH * bs, h, full);
        clip(b, tunnel, cx - TX * s * q, cy - (DH - TY) * s * q, DW * s * q, DH * s * q, x0, y0, x1, y1);
        float n = 1 + (q - 1) * 1.7f, bw = 920 * f * k, bh = bw * bush1.getRegionHeight() / bush1.getRegionWidth();
        clip(b, bush1, cx - (bw / 2) * n, cy - (ly - by) * n, bw * n, bh * n, x0, y0, x1, y1);
    }
    /** 그림을 네모 안만 */
    private static void clip(Batch b, TextureRegion r, float x, float y, float w, float h, float x0, float y0, float x1, float y1) {
        float a = Math.max(x, x0), c = Math.min(x + w, x1), d = Math.max(y, y0), e = Math.min(y + h, y1);
        if (c > a && e > d) b.draw(r.getTexture(), a, d, c - a, e - d, (a - x) / w, 1 - (d - y) / h, (c - x) / w, 1 - (e - y) / h);
    }

    // ---------------------------------------------------------------- 넘기기
    /** 표지를 그림 한 장으로 찍어 둔다 (기울여 그리려고) */
    private void snap() {
        float k = Math.min(1.7f, bs * Gdx.graphics.getBackBufferHeight() / getHeight());
        int w = Math.round(BW * k), h = Math.round(BH * k);
        if (shot == null || shot.getWidth() != w || shot.getHeight() != h) {
            if (shot != null) shot.dispose();
            shot = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
            shot.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
        Batch b = getStage().getBatch(); Matrix4 old = b.getProjectionMatrix().cpy();
        cover.setPosition(0, 0); cover.setScale(1); cover.setVisible(true);
        shot.begin();
        Gdx.gl.glClearColor(0, 0, 0, 0); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        b.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, BW, BH)); b.begin();
        b.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
        cover.draw(b, 1);
        b.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA); b.end();
        shot.end(); b.setProjectionMatrix(old);
        shotReady = true; sync();
    }
    private void page(Batch b, float p) {
        if (p >= 1) return;
        float l = 1 - 0.5f * p; b.setColor(l, l, l, 1);
        turn(b, shot.getColorBufferTexture(), 1, 0, bx, by, BW * bs, BH * bs, 112 * p, 3.15f * BW * bs, bx + BW * bs / 2);
        b.setColor(Color.WHITE);
    }
    private final float[] vs = new float[20];
    /** 왼쪽 모서리를 축으로 앞쪽으로 넘긴 그림: 세로로 잘게 나눠 원근을 준다. top/low = 위와 아래의 v */
    private void turn(Batch b, Texture tex, float top, float low, float x, float y, float w, float h, float deg, float eye, float mid) {
        int n = 36; float cos = MathUtils.cosDeg(deg), sin = MathUtils.sinDeg(deg), cy = y + h / 2, c = b.getPackedColor(), px = 0, ph = 0;
        for (int i = 0; i <= n; i++) {
            float u = w * i / n, k = eye / (eye - u * sin), qx = mid + (x + u * cos - mid) * k, qh = h / 2 * k;
            if (i > 0) {
                float a = (i - 1f) / n, e = (float) i / n;
                put(0, px, cy - ph, c, a, low); put(5, px, cy + ph, c, a, top); put(10, qx, cy + qh, c, e, top); put(15, qx, cy - qh, c, e, low);
                b.draw(tex, vs, 0, 20);
            }
            px = qx; ph = qh;
        }
    }
    private void put(int i, float x, float y, float c, float u, float v) { vs[i] = x; vs[i + 1] = y; vs[i + 2] = c; vs[i + 3] = u; vs[i + 4] = v; }

    /** 뒤에 버튼이 있어도 그림 어디든 누를 수 있게 */
    @Override public Actor hit(float x, float y, boolean touchable) {
        Actor a = super.hit(x, y, touchable); return a != null ? a : x >= 0 && y >= 0 && x < getWidth() && y < getHeight() ? this : null;
    }
    void dispose() { if (shot != null) shot.dispose(); }
    /** 문 화면의 안내가 숨 쉬듯 밝아지게 */
    float breath() { return 0.72f + 0.28f * MathUtils.sin(clock * 2.6f); }
}
