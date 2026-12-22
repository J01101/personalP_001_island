package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/** 앨리스의 다음 행동 칸 하나 (등장 / 강화 / 공격). 할 일이 없는 칸은 어둡게. */
class TrackBox extends Widget {
    private final Theme theme; private final Drawable on, off; private final Color fg; private String text;
    private boolean warn, active = true;
    TrackBox(Theme theme, String text, Color bg, Color fg) {
        this.theme = theme; this.text = text; this.fg = fg;
        on = theme.box(bg, null, 7);
        off = theme.box(new Color(bg.r * 0.28f + 0.03f, bg.g * 0.28f, bg.b * 0.28f, 1), null, 7);
    }
    void setText(String t) { text = t.replace(" 또는 ", "·"); }
    /** 글자를 경고색으로 */
    void setWarn(boolean w) { warn = w; }
    void setActive(boolean a) { active = a; }
    @Override public float getPrefHeight() { return 44; }
    @Override public float getPrefWidth() { return 100; }
    @Override public void draw(Batch batch, float parentAlpha) {
        batch.setColor(1, 1, 1, parentAlpha);
        (active ? on : off).draw(batch, getX(), getY(), getWidth(), getHeight());
        BitmapFont f = theme.small;
        f.setColor(warn ? Theme.HIGHLIGHT : active ? fg : Theme.TEXT_DIM);
        f.draw(batch, text, getX() + 4, getY() + getHeight() / 2 + f.getCapHeight() / 2, 0, text.length(), getWidth() - 8, Align.center, false, "..");
        f.setColor(Color.WHITE);
    }
}
