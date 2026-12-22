package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;

/** 칸으로 나뉜 가는 막대 (혼란·얼룩). 1 = 한 칸. */
class Bar extends Widget {
    private final TextureRegion white; private Color fill;
    private float value, max = 1, time;
    /** true 면 막대가 밝게 깜빡인다 (혼란 카드 직전 같은 긴장 표시) */
    boolean glow;
    Bar(Theme theme, Color fill) { white = theme.whiteRegion(); this.fill = fill; }
    void set(float value, float max) { this.value = value; this.max = Math.max(1, max); }
    void setFill(Color c) { fill = c; }
    @Override public void act(float delta) { super.act(delta); time += delta; }
    @Override public float getPrefWidth() { return 140; }
    @Override public float getPrefHeight() { return 10; }
    @Override public void draw(Batch batch, float parentAlpha) {
        float k = glow ? 0.5f + 0.5f * (float) Math.sin(time * 7) : 0;
        int n = Math.max(1, Math.round(max)); float gap = n > 20 ? 1 : 3, w = (getWidth() - gap * (n - 1)) / n;
        for (int i = 0; i < n; i++) {
            boolean on = i < value;
            if (on) batch.setColor(fill.r + (1 - fill.r) * k * 0.6f, fill.g + (1 - fill.g) * k * 0.6f, fill.b + (1 - fill.b) * k * 0.6f, parentAlpha);
            else batch.setColor(0.25f + 0.25f * k, 0.145f + 0.15f * k, 0.165f + 0.3f * k, parentAlpha);
            batch.draw(white, getX() + i * (w + gap), getY(), w, getHeight());
        }
        batch.setColor(Color.WHITE);
    }
}
