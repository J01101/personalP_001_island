package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.utils.Align;

/**
 * 정령의 존재 트랙 한 줄 (에너지 트랙 또는 카드 트랙).
 * 공개된 칸은 밝게, 지금 적용되는 칸(마지막 공개 칸)은 흰 테두리,
 * 아직 존재로 덮인 칸은 어둡게 + 정령 색 점으로 그린다.
 */
public class TrackStrip extends Widget {
    public static final float H = 34, TITLE_W = 80;
    private final Theme theme; private final String title; private final Color color;
    private List<String> slots = new ArrayList<>();
    private int revealed; private Color presence = Color.WHITE;
    /** 존재를 가져올 트랙을 고를 때: 다음 칸이 깜빡이고 누를 수 있다 */
    private Runnable onPick, onInfo; private float time;

    public TrackStrip(Theme theme, String title, Color color) {
        this.theme = theme; this.title = title; this.color = color;
        addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent e, float x, float y) {
                if (x < TITLE_W && onInfo != null) onInfo.run(); // 이름 칸: 설명 보기
                else if (onPick != null) onPick.run();
            }
        });
    }

    public void setPick(Runnable r) { onPick = r; }
    /** 이름(에너지/카드 수)을 누르면 */
    public void setInfo(Runnable r) { onInfo = r; setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled); }
    @Override public void act(float delta) { super.act(delta); time += delta; }

    public void set(List<String> slots, int revealed, Color presence) { this.slots = slots; this.revealed = revealed; this.presence = presence; }

    @Override public float getPrefHeight() { return H; }
    @Override public float getPrefWidth() { return 300; }

    @Override public void draw(Batch batch, float parentAlpha) {
        if (slots.isEmpty()) return; // 게임 시작 전엔 그리지 않음
        Color old = batch.getColor().cpy();
        BitmapFont f = theme.normal;
        float x = getX(), y = getY(), h = getHeight();
        f.setColor(Theme.TEXT_DIM);
        f.draw(batch, title, x, y + h / 2 + f.getCapHeight() / 2, TITLE_W - 4, Align.left, false);
        int n = slots.size();
        if (n > 0) {
            float gap = 3, w = Math.min(80, (getWidth() - TITLE_W - gap * (n - 1)) / n);
            for (int i = 0; i < n; i++) {
                float sx = x + TITLE_W + i * (w + gap);
                boolean open = i <= revealed, now = i == revealed;
                if (onPick != null && i == revealed + 1) { // 고를 칸: 노랗게 깜빡임
                    float a = 0.55f + 0.45f * (float) Math.sin(time * 6);
                    batch.setColor(1f, 0.85f, 0.29f, a * parentAlpha);
                    batch.draw(theme.whiteRegion(), sx - 3, y - 3, w + 6, h + 6);
                }
                if (now) { batch.setColor(Color.WHITE); batch.draw(theme.whiteRegion(), sx - 2, y - 2, w + 4, h + 4); }
                if (!open) { batch.setColor(Theme.LINE); batch.draw(theme.whiteRegion(), sx - 1, y - 1, w + 2, h + 2); }
                Color c = open ? color : Theme.PANEL_LIGHT;
                batch.setColor(c.r, c.g, c.b, parentAlpha);
                batch.draw(theme.whiteRegion(), sx, y, w, h);
                if (!open) { // 덮고 있는 존재
                    batch.setColor(presence.r, presence.g, presence.b, parentAlpha);
                    batch.draw(theme.whiteRegion(), sx + 3, y + h / 2 - 3, 6, 6);
                }
                batch.setColor(old);
                BitmapFont sf = slots.get(i).length() >= 4 ? theme.small : f; // "4+시간" 처럼 긴 칸은 작은 글자
                sf.setColor(open ? Theme.INK : Theme.TEXT_DIM);
                sf.draw(batch, slots.get(i), sx + (open ? 0 : 6), y + h / 2 + sf.getCapHeight() / 2, w - (open ? 0 : 6), Align.center, false);
            }
        }
        batch.setColor(old);
        f.setColor(Color.WHITE); theme.small.setColor(Color.WHITE);
    }
}
