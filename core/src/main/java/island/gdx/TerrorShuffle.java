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
 * 공포 카드를 얻을 때의 연출: 뒷면 카드 더미가 섞이고, 한 장이 뽑혀 올라온다.
 * 무슨 카드인지는 다음 침략자 단계에 뒤집힐 때까지 비밀 (뒷면 "?").
 */
class TerrorShuffle extends Actor {
    static final float LENGTH = 2.2f;
    private final Theme theme;
    private final GlyphLayout gl = new GlyphLayout();
    private float t = -1;
    private int left, earned;

    TerrorShuffle(Theme theme) { this.theme = theme; setTouchable(Touchable.disabled); }

    /** left: 뽑기 전 남은 장수, earned: 뽑은 뒤 얻은 장수 */
    void start(int left, int earned) { this.left = Math.max(1, left); this.earned = earned; t = 0; toFront(); }
    void stop() { t = -1; }
    boolean running() { return t >= 0; }

    @Override public void act(float delta) { super.act(delta); if (t >= 0) { t += delta; if (t > LENGTH) t = -1; } }

    @Override public void draw(Batch batch, float parentAlpha) {
        if (t < 0 || getParent() == null) return;
        TextureRegion w = theme.whiteRegion();
        float sw = getParent().getWidth(), sh = getParent().getHeight(); // FxPlayer = 화면 전체
        float fade = Math.min(1, t / 0.15f) * Math.min(1, (LENGTH - t) / 0.25f);
        Color old = batch.getColor().cpy();
        batch.setColor(0, 0, 0, 0.7f * fade); batch.draw(w, 0, 0, sw, sh);
        float cw = 92, ch = 130, cx = sw / 2, cy = sh * 0.55f;
        int n = Math.min(left, 7);
        float shuffle = Math.min(1, t / 1.0f);          // 0~1: 섞기
        float pick = Math.max(0, Math.min(1, (t - 1.0f) / 0.5f)); // 0~1: 한 장 뽑기
        // 더미 (섞이는 동안 좌우로 엇갈려 움직임)
        for (int i = 0; i < n; i++) {
            boolean top = i == n - 1;
            float wave = shuffle < 1 ? (float) Math.sin(t * 16 + i * 1.7f) * 46 * (1 - Math.abs(shuffle - 0.5f) * 2) : 0;
            float x = cx - cw / 2 + wave + (i - n / 2f) * 1.5f, y = cy - ch / 2 + i * 2.5f;
            float rot = shuffle < 1 ? (float) Math.sin(t * 11 + i) * 9 * (1 - shuffle) : 0;
            float scale = 1;
            if (top && pick > 0) { // 뽑힌 카드: 위로 떠오르며 커짐
                float e = 1 - (1 - pick) * (1 - pick);
                y += e * 120; scale = 1 + 0.35f * e; x = cx - cw / 2;
            }
            back(batch, w, x, y, cw, ch, rot, scale, fade, top && pick > 0);
        }
        // 글 (뒤에 어두운 띠)
        batch.setColor(0.07f, 0.08f, 0.12f, 0.95f * fade);
        batch.draw(w, 0, cy - ch / 2 - 78, sw, 74);
        batch.setColor(Theme.FEAR.r, Theme.FEAR.g, Theme.FEAR.b, fade);
        batch.draw(w, 0, cy - ch / 2 - 6, sw, 2);
        BitmapFont f = theme.big;
        String head = "공포 카드 획득!";
        f.setColor(Theme.FEAR.r + (1 - Theme.FEAR.r) * 0.5f, Theme.FEAR.g + (1 - Theme.FEAR.g) * 0.5f, Theme.FEAR.b + (1 - Theme.FEAR.b) * 0.5f, fade);
        gl.setText(f, head); f.draw(batch, head, cx - gl.width / 2, cy - ch / 2 - 18);
        BitmapFont s = theme.small;
        String sub = pick > 0.5f ? earned + "장째 · 다음 침략자 단계에 뒤집혀 발동" : "남은 공포 카드 " + left + "장 중 1장";
        s.setColor(1, 1, 1, fade);
        gl.setText(s, sub); s.draw(batch, sub, cx - gl.width / 2, cy - ch / 2 - 56);
        f.setColor(Color.WHITE); s.setColor(Color.WHITE);
        batch.setColor(old);
    }

    /** 카드 뒷면: 보라 바탕 + 테두리 + 가운데 "?" */
    private void back(Batch batch, TextureRegion w, float x, float y, float cw, float ch, float rot, float scale, float a, boolean lit) {
        float ox = cw / 2, oy = ch / 2;
        batch.setColor(lit ? 1 : 0.85f, lit ? 1 : 0.85f, lit ? 1 : 0.9f, a);
        batch.draw(w, x - 3, y - 3, ox + 3, oy + 3, cw + 6, ch + 6, scale, scale, rot);
        batch.setColor(Theme.FEAR.r * 0.55f, Theme.FEAR.g * 0.45f, Theme.FEAR.b * 0.7f, a);
        batch.draw(w, x, y, ox, oy, cw, ch, scale, scale, rot);
        batch.setColor(Theme.FEAR.r, Theme.FEAR.g, Theme.FEAR.b, a * 0.6f);
        batch.draw(w, x + 8, y + 8, ox - 8, oy - 8, cw - 16, ch - 16, scale, scale, rot);
        if (Math.abs(rot) < 0.5f) { // 똑바로 섰을 때만 글자
            BitmapFont f = theme.big;
            f.setColor(1, 1, 1, a);
            float fx = x + ox - ox * scale, fy = y + oy + f.getCapHeight() / 2;
            f.draw(batch, "?", fx, fy, cw * scale, Align.center, false);
        }
    }
}
