package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;

import island.engine.Snapshot;

/**
 * 위기 표시: 패배가 가까우면 화면 가장자리가 붉게 맥박치고, 위쪽에 이유가 뜬다.
 * 입력은 막지 않는다. 단계 1 = 주의(옅게), 2 = 위기(진하게).
 */
class TensionOverlay extends Actor {
    private final Theme theme;
    private final GlyphLayout gl = new GlyphLayout();
    private int level; private String message = "";
    private float time;
    /** 위기 단계가 올라갔을 때 알림 (소리·진동) */
    interface Listener { void raised(int level); }
    Listener listener;

    TensionOverlay(Theme theme) { this.theme = theme; setTouchable(Touchable.disabled); }

    void update(Snapshot s) {
        int lv = 0; String msg = "";
        if (s != null && !s.over) {
            int players = Math.max(1, s.spirits.size());
            if (s.runRounds > 0) { // 회차 시험판: 얼룩 한도 = 회차 끝
                if (s.blightPool <= 2) { lv = s.blightPool == 0 ? 2 : 1; msg = (lv == 2 ? "위기! 얼룩 " : "주의: 얼룩 ") + (s.blightCap - s.blightPool) + "/" + s.blightCap + " (차고 더 생기면 회차 끝)"; }
            } else if (!s.blightFlipped) { } // 건강한 섬일 때는 위쪽 막대의 알림 줄로 충분
            else if (s.blightPool <= Math.max(2, players)) { lv = 2; msg = "위기! 얼룩 " + (s.blightCap - s.blightPool) + "/" + s.blightCap + " (차면 패배)"; }
            else if (s.blightPool <= players * 2 + 1) { lv = 1; msg = "주의: 얼룩 " + (s.blightCap - s.blightPool) + "/" + s.blightCap; }
            for (int i = 0; i < s.spirits.size(); i++) {
                int n = 0; for (Snapshot.LandView l : s.lands) n += l.presence[i];
                if (n <= 1 && lv < 2) { lv = 2; msg = "위기! " + s.spirits.get(i).name + " 꿈조각이 나라에 " + n + "개뿐 (모두 사라지면 패배)"; }
            }
        }
        if (lv > level && listener != null) listener.raised(lv);
        level = lv; message = msg;
    }
    void calm() { level = 0; message = ""; }

    @Override public void act(float delta) { super.act(delta); time += delta; }

    @Override public void draw(Batch batch, float parentAlpha) {
        if (level == 0) return;
        float pulse = 0.55f + 0.45f * (float) Math.sin(time * (level == 2 ? 5 : 2.5f));
        float maxA = (level == 2 ? 0.5f : 0.25f) * pulse;
        float W = getStage().getWidth(), H = getStage().getHeight(), band = level == 2 ? 46 : 30;
        int steps = 12;
        for (int i = 0; i < steps; i++) {
            float a = maxA * (1 - i / (float) steps), d = band * i / steps, t = band / steps;
            batch.setColor(Theme.RAVAGE.r, Theme.RAVAGE.g * 0.6f, Theme.RAVAGE.b * 0.6f, a);
            batch.draw(theme.whiteRegion(), d, 0, t, H);             // 왼쪽
            batch.draw(theme.whiteRegion(), W - d - t, 0, t, H);     // 오른쪽
            batch.draw(theme.whiteRegion(), 0, d, W, t);             // 아래
            batch.draw(theme.whiteRegion(), 0, H - d - t, W, t);     // 위
        }
        if (!message.isEmpty()) {
            BitmapFont f = theme.small;
            gl.setText(f, message);
            float w = gl.width + 20, h = gl.height + 12, x = (W - w) / 2, y = H - 186 - h;
            batch.setColor(0.35f, 0.05f, 0.05f, 0.85f);
            batch.draw(theme.whiteRegion(), x, y, w, h);
            batch.setColor(Theme.RAVAGE.r, Theme.RAVAGE.g, Theme.RAVAGE.b, 0.6f + 0.4f * pulse);
            batch.draw(theme.whiteRegion(), x, y, w, 2); batch.draw(theme.whiteRegion(), x, y + h - 2, w, 2);
            f.setColor(Color.WHITE);
            f.draw(batch, message, x + 10, y + h / 2 + gl.height / 2);
        }
        batch.setColor(Color.WHITE);
    }
}
