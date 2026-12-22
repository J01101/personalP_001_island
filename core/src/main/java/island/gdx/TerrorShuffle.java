package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.Align;

/**
 * 카드 뽑기 연출: 뒷면 카드 더미가 섞이고, 한 장(또는 여러 장)이 뽑혀 올라온다.
 * face 가 있으면 뽑힌 카드가 뒤집혀 앞면 글자를 보여 준다 (공포 카드는 비밀이라 "?" 그대로).
 * 공포 카드, 이벤트 카드, 침략자 카드, 새 능력 후보, 황폐 카드에 쓴다.
 */
class TerrorShuffle extends Actor {
    static final float LENGTH = 2.2f;
    private final Theme theme;
    private final GlyphLayout gl = new GlyphLayout();
    private float t = -1;
    private int left, deal = 1;
    private float length = LENGTH;
    private Color color = Theme.FEAR;
    private String head = "", before = "", after = "", face;

    TerrorShuffle(Theme theme) { this.theme = theme; setTouchable(Touchable.disabled); }

    /** 공포 카드: left 뽑기 전 남은 장수, earned 뽑은 뒤 얻은 장수 */
    void start(int left, int earned) {
        start(Theme.FEAR, "혼란 카드 획득!", "남은 혼란 카드 " + Math.max(1, left) + "장 중 1장", earned + "장째 · 다음 앨리스의 차례에 뒤집혀 발동", null, left, 1, LENGTH);
    }
    /**
     * 일반 뽑기. color 카드 색, head 큰 제목, before/after 뽑기 전/후 한 줄, face 앞면 글자(null 이면 "?"),
     * left 더미 장수, deal 뽑는 장수(옆으로 펼침), length 길이(초)
     */
    void start(Color color, String head, String before, String after, String face, int left, int deal, float length) {
        this.color = color; this.head = head; this.before = before; this.after = after; this.face = face;
        this.left = Math.max(deal, Math.max(1, left)); this.deal = Math.max(1, deal);
        float shufLen = this.left <= 1 ? 0.3f : 1.0f;
        // 앞면이 있으면 뒤집힌 뒤 읽을 시간 (0.9초)까지 보장
        this.length = face != null ? Math.max(length, shufLen + 0.55f + 0.4f + 0.9f) : length;
        t = 0; toFront();
    }
    float length() { return length; }
    void stop() { t = -1; }
    boolean running() { return t >= 0; }

    @Override public void act(float delta) { super.act(delta); if (t >= 0) { t += delta; if (t > length) t = -1; } }

    @Override public void draw(Batch batch, float parentAlpha) {
        if (t < 0 || getParent() == null) return;
        TextureRegion w = theme.whiteRegion();
        float sw = getParent().getWidth(), sh = getParent().getHeight(); // FxPlayer = 화면 전체
        float fade = Math.min(1, t / 0.15f) * Math.min(1, (length - t) / 0.25f);
        Color old = batch.getColor().cpy();
        batch.setColor(0, 0, 0, 0.7f * fade); batch.draw(w, 0, 0, sw, sh);
        float cw = 92, ch = 130, cx = sw / 2, cy = sh * 0.55f;
        int n = Math.min(left, 7);
        boolean single = left <= 1; // 한 장뿐 (황폐 카드): 섞지 않고 바로 뒤집기
        float shufLen = single ? 0.3f : 1.0f;
        float shuffle = Math.min(1, t / shufLen);          // 0~1: 섞기
        float pick = Math.max(0, Math.min(1, (t - shufLen) / 0.5f)); // 0~1: 뽑기
        float flip = face == null ? 0 : Math.max(0, Math.min(1, (t - shufLen - 0.55f) / 0.4f)); // 0~1: 뒤집기
        int k = Math.min(deal, n);
        for (int i = 0; i < n; i++) {
            int fromTop = n - 1 - i; boolean picked = fromTop < k;
            float wave = !single && shuffle < 1 ? (float) Math.sin(t * 16 + i * 1.7f) * 46 * (1 - Math.abs(shuffle - 0.5f) * 2) : 0;
            float x = cx - cw / 2 + wave + (i - n / 2f) * 1.5f, y = cy - ch / 2 + i * 2.5f;
            float rot = !single && shuffle < 1 ? (float) Math.sin(t * 11 + i) * 9 * (1 - shuffle) : 0;
            float scale = 1;
            if (picked && pick > 0) { // 뽑힌 카드: 위로 떠오르며 (여러 장이면 옆으로 펼치며) 커짐
                float e = 1 - (1 - pick) * (1 - pick);
                float spread = k > 1 ? (fromTop - (k - 1) / 2f) * (cw * (k > 3 ? 0.82f : 1.05f)) : 0;
                y += e * 120; scale = 1 + (k > 1 ? 0.0f : 0.35f) * e; x = cx - cw / 2 + spread * e;
            }
            if (picked && flip > 0) { // 뒤집기: 가로로 접혔다가 앞면으로 펴짐
                float sx = Math.abs(1 - 2 * flip);
                if (flip < 0.5f) back(batch, w, x, y, cw, ch, rot, scale, fade, true, sx);
                else front(batch, w, x, y, cw, ch, scale, fade, sx);
            } else back(batch, w, x, y, cw, ch, rot, scale, fade, picked && pick > 0, 1);
        }
        // 글 (뒤에 어두운 띠)
        batch.setColor(Theme.POPUP.r, Theme.POPUP.g, Theme.POPUP.b, 0.97f * fade);
        batch.draw(w, 0, cy - ch / 2 - 78, sw, 74);
        batch.setColor(color.r, color.g, color.b, fade);
        batch.draw(w, 0, cy - ch / 2 - 6, sw, 2);
        BitmapFont f = theme.big;
        f.setColor(color.r + (1 - color.r) * 0.5f, color.g + (1 - color.g) * 0.5f, color.b + (1 - color.b) * 0.5f, fade);
        gl.setText(f, head); f.draw(batch, head, cx - gl.width / 2, cy - ch / 2 - 18);
        BitmapFont s = theme.small;
        String sub = pick > 0.5f ? after : before;
        s.setColor(1, 1, 1, fade);
        gl.setText(s, sub); s.draw(batch, sub, cx - gl.width / 2, cy - ch / 2 - 56);
        f.setColor(Color.WHITE); s.setColor(Color.WHITE);
        batch.setColor(old);
    }

    /** 카드 뒷면: 색 바탕 + 테두리 + 가운데 "?". sx = 가로 배율 (뒤집기용) */
    private void back(Batch batch, TextureRegion w, float x, float y, float cw, float ch, float rot, float scale, float a, boolean lit, float sx) {
        float ox = cw / 2, oy = ch / 2;
        boolean enemy = color == Theme.ENEMY;
        if (enemy) batch.setColor(lit ? 0.85f : 0.6f, lit ? 0.7f : 0.45f, lit ? 1 : 0.85f, a); // 앨리스 쪽: 보라 테두리
        else batch.setColor(lit ? 1 : 0.85f, lit ? 1 : 0.85f, lit ? 1 : 0.9f, a);
        batch.draw(w, x - 3, y - 3, ox + 3, oy + 3, cw + 6, ch + 6, scale * sx, scale, rot);
        batch.setColor(color.r * 0.55f, color.g * 0.45f, color.b * 0.7f, a);
        batch.draw(w, x, y, ox, oy, cw, ch, scale * sx, scale, rot);
        batch.setColor(color.r, color.g, color.b, a * 0.6f);
        batch.draw(w, x + 8, y + 8, ox - 8, oy - 8, cw - 16, ch - 16, scale * sx, scale, rot);
        if (Math.abs(rot) < 0.5f && sx > 0.6f) { // 똑바로 섰을 때만 글자
            BitmapFont f = theme.big;
            f.setColor(1, 1, 1, a);
            float fx = x + ox - ox * scale, fy = y + oy + f.getCapHeight() / 2;
            f.draw(batch, "?", fx, fy, cw * scale, Align.center, false);
        }
    }

    /** 카드 앞면: 밝은 바탕 + 카드 이름 (줄바꿈) */
    private void front(Batch batch, TextureRegion w, float x, float y, float cw, float ch, float scale, float a, float sx) {
        float ox = cw / 2, oy = ch / 2;
        batch.setColor(color.r, color.g, color.b, a);
        batch.draw(w, x - 3, y - 3, ox + 3, oy + 3, cw + 6, ch + 6, scale * sx, scale, 0);
        boolean enemy = color == Theme.ENEMY;
        if (enemy) batch.setColor(0.1f, 0.07f, 0.15f, a); else batch.setColor(0.95f, 0.93f, 0.88f, a); // 앨리스 쪽: 검은 앞면
        batch.draw(w, x, y, ox, oy, cw, ch, scale * sx, scale, 0);
        if (sx > 0.6f && face != null) {
            BitmapFont f = theme.small;
            if (enemy) f.setColor(0.92f, 0.86f, 1f, a); else f.setColor(0.1f, 0.1f, 0.12f, a);
            float width = cw * scale - 10, fx = x + ox - ox * scale + 5;
            gl.setText(f, face, f.getColor(), width, Align.center, true);
            f.draw(batch, gl, fx, y + oy + gl.height / 2);
            f.setColor(Color.WHITE);
        }
    }
}
