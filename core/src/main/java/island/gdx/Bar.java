package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;

/** 단순 막대 그래프 (공포 등). */
public class Bar extends Widget {
    private final TextureRegion white; private final Color fill;
    private float value, max = 1;
    public Bar(Theme theme, Color fill) { white = theme.whiteRegion(); this.fill = fill; }
    public void set(float value, float max) { this.value = value; this.max = Math.max(1, max); }
    @Override public float getPrefWidth() { return 140; }
    @Override public float getPrefHeight() { return 14; }
    @Override public void draw(Batch batch, float parentAlpha) {
        Color old = batch.getColor().cpy();
        batch.setColor(0, 0, 0, 0.5f * parentAlpha);
        batch.draw(white, getX(), getY(), getWidth(), getHeight());
        batch.setColor(fill.r, fill.g, fill.b, parentAlpha);
        batch.draw(white, getX() + 2, getY() + 2, (getWidth() - 4) * Math.min(1, value / max), getHeight() - 4);
        batch.setColor(old);
    }
}
