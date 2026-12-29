package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.utils.Align;

/** 앨리스의 다음 행동 책갈피 하나 (등장 / 강화 / 공격). 위쪽 끝은 목표 종이 밑에 끼워져 있다. 급한 것일수록 길고, 할 일이 없으면 짧고 어둡다. */
class TrackBox extends Widget {
    /** 목표 종이 밑으로 들어가는 길이 */
    static final float TUCK = 14;
    private final Theme theme; private final Color on, off; private final float drop; private final BitmapFont font;
    private final GlyphLayout gl = new GlyphLayout();
    private String name = "", text = ""; private String[] lands = {};
    private boolean warn, active = true;
    TrackBox(Theme theme, Color bg, float drop, BitmapFont font) {
        this.theme = theme; this.drop = drop; this.font = font; on = bg;
        off = new Color(bg.r * 0.35f + 0.08f, bg.g * 0.35f + 0.07f, bg.b * 0.35f + 0.09f, 1);
    }
    /** name = 작은 글, text = 큰 글 ("버섯숲 또는 체스판"이면 땅 그림도 같이) */
    void set(String name, String text) {
        this.name = name; this.text = text.replace(" 또는 ", "·");
        lands = this.text.split("·"); for (String l : lands) if ("other".equals(Theme.terrainKey(l))) { lands = new String[0]; break; }
    }
    /** 글자를 경고색으로 */
    void setWarn(boolean w) { warn = w; }
    void setActive(boolean a) { active = a; }
    @Override public float getPrefHeight() { return drop; }
    @Override public float getPrefWidth() { return 100; }
    @Override public void draw(Batch batch, float parentAlpha) {
        batch.setColor(1, 1, 1, parentAlpha);
        float h = active ? drop : Math.min(drop, 68), top = getTop(), y = top - h, w = getWidth(), cx = getX() + w / 2;
        theme.paper.flag(batch, active ? on : off, getX(), y, w, h + TUCK);
        float room = w - 18, pic = font.getCapHeight() + 9, gap = 4;
        BitmapFont f = active ? font : theme.headSmall; float pics = lands.length * (pic * 0.87f + gap);
        gl.setText(f, text); if (gl.width + pics > room) { f = theme.headSmall; gl.setText(f, text); }
        if (gl.width + pics > room) pics = 0; // 땅이 둘이고 글씨가 크면 그림은 뺀다
        float ty = y + 27 + f.getCapHeight() + (h - 62) * 0.12f, x = cx - (gl.width + pics) / 2;
        BitmapFont s = theme.tiny; s.setColor(warn ? Theme.HIGHLIGHT : Paper.CREAM); s.getColor().a = 0.92f * parentAlpha;
        s.draw(batch, name, getX(), Math.min(top - 4, ty + 9 + s.getCapHeight()), w, Align.center, false); s.setColor(Color.WHITE);
        if (pics > 0) for (String l : lands) {
            TextureRegion r = theme.image("terrain_" + Theme.terrainKey(l)); if (r == null) continue;
            batch.setColor(1, 1, 1, parentAlpha * (active ? 1 : 0.6f)); batch.draw(r, x, ty - f.getCapHeight() / 2 - pic / 2, pic * 0.87f, pic); x += pic * 0.87f + gap;
        }
        f.setColor(warn ? Theme.HIGHLIGHT : active ? Paper.CREAM : Theme.TEXT_DIM); f.getColor().a = parentAlpha;
        f.draw(batch, text, x, ty, 0, text.length(), Math.min(gl.width, room) + 1, Align.left, false, "..");
        f.setColor(Color.WHITE); batch.setColor(Color.WHITE);
    }
}
