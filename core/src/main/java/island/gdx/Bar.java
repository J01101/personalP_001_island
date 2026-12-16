package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;

/** 단순 막대 그래프 (공포 등). */
public class Bar extends Widget {
    private final TextureRegion white; private final Color fill;
    private float value, max = 1, time;
    /** true 면 막대가 밝게 깜빡인다 (공포 카드 직전 같은 긴장 표시) */
    public boolean glow;
    @Override public void act(float delta) { super.act(delta); time += delta; }
    public Bar(Theme theme, Color fill) { white = theme.whiteRegion(); this.fill = fill; }
    public void set(float value, float max) { this.value = value; this.max = Math.max(1, max); }
    @Override public float getPrefWidth() { return 140; }
    @Override public float getPrefHeight() { return 14; }
    @Override public void draw(Batch batch, float parentAlpha) {
        Color old = batch.getColor().cpy();
        float k = glow ? 0.5f + 0.5f * (float) Math.sin(time * 7) : 0;
        if (glow) { // 공포 카드 직전: 막대 둘레가 크게 빛나고 흰 테두리가 깜빡임
            batch.setColor(fill.r, fill.g, fill.b, (0.25f + 0.45f * k) * parentAlpha);
            batch.draw(white, getX() - 6, getY() - 6, getWidth() + 12, getHeight() + 12);
            batch.setColor(1, 1, 1, (0.4f + 0.6f * k) * parentAlpha);
            batch.draw(white, getX() - 2, getY() - 2, getWidth() + 4, getHeight() + 4);
        }
        batch.setColor(0.05f, 0.06f, 0.09f, parentAlpha);
        batch.draw(white, getX(), getY(), getWidth(), getHeight());
        batch.setColor(fill.r + (1 - fill.r) * k * 0.5f, fill.g + (1 - fill.g) * k * 0.5f, fill.b + (1 - fill.b) * k * 0.5f, parentAlpha);
        batch.draw(white, getX() + 2, getY() + 2, (getWidth() - 4) * Math.min(1, value / max), getHeight() - 4);
        // 칸 나눔 (공포 1 = 한 칸)
        int n = Math.round(max);
        if (n > 1 && n <= 20) {
            batch.setColor(0.05f, 0.06f, 0.09f, 0.9f * parentAlpha);
            for (int i = 1; i < n; i++) batch.draw(white, getX() + 2 + (getWidth() - 4) * i / n - 1, getY() + 2, 2, getHeight() - 4);
        }
        batch.setColor(old);
    }
}
