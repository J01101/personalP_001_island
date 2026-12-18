package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.utils.Align;

/** 침략 트랙 칸 하나 (색 상자 + 글자). 매 프레임 직접 그린다. */
public class TrackBox extends Widget {
    private final Theme theme; private final Color bg; private String text;
    public TrackBox(Theme theme, String text, Color c) {
        this.theme = theme; this.text = text;
        bg = new Color(c.r * 0.45f, c.g * 0.45f, c.b * 0.45f, 1);
    }
    private boolean warn;
    public void setText(String t) { text = t; }
    /** 글자를 경고색(노랑)으로 */
    public void setWarn(boolean w) { warn = w; }
    @Override public float getPrefHeight() { return 28; }
    @Override public float getPrefWidth() { return 100; }
    @Override public void draw(Batch batch, float parentAlpha) {
        Color old = batch.getColor().cpy();
        batch.setColor(bg.r, bg.g, bg.b, parentAlpha);
        batch.draw(theme.whiteRegion(), getX(), getY(), getWidth(), getHeight());
        batch.setColor(old);
        BitmapFont f = theme.small;
        f.setColor(warn ? Theme.HIGHLIGHT : Theme.TEXT);
        f.draw(batch, text, getX() + 4, getY() + getHeight() / 2 + f.getCapHeight() / 2, 0, text.length(), getWidth() - 8, Align.center, false, "..");
        f.setColor(Color.WHITE);
    }
}
