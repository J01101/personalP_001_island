package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/** 라운드 진행 줄: 점을 선으로 이어 순서로 보이게 한다. 지난 점 = 금색, 지금 = 크게, 남은 점 = 빈 동그라미. (누르는 것이 아님) */
class StepLine extends Widget {
    static final float H = 54;
    private static final String[] NAMES = {"성장", "카드", "빠름", "앨리스", "느림"};
    private static final Color LATER = Color.valueOf("75639c"), DONE_TEXT = Color.valueOf("a99cc6");
    private final Theme theme; private final int now;
    private final Drawable done, cur, later;

    StepLine(Theme theme, int now) {
        this.theme = theme; this.now = now;
        done = theme.box(Theme.GOLD, null, 7);
        cur = theme.box(Theme.PRIMARY, Theme.HIGHLIGHT, 11, 3);
        later = theme.box(Theme.PANEL, LATER, 7, 3);
        setTouchable(Touchable.disabled);
    }

    @Override public void draw(Batch batch, float a) {
        int n = NAMES.length; float cell = getWidth() / n, cy = getY() + getHeight() - 16;
        for (int i = 0; i < n - 1; i++) { // 이은 선 + 가운데 화살촉
            float x = getX() + cell * (i + 0.5f); Color c = i < now ? Theme.GOLD : LATER;
            batch.setColor(c.r, c.g, c.b, a);
            batch.draw(theme.whiteRegion(), x, cy - 1, cell, 2);
            float ax = x + cell / 2 + 4;
            for (int s = -1; s <= 1; s += 2) batch.draw(theme.whiteRegion(), ax - 9, cy - 1, 9, 1, 9, 2.5f, 1, 1, 40 * s);
        }
        batch.setColor(1, 1, 1, a);
        for (int i = 0; i < n; i++) {
            float x = getX() + cell * (i + 0.5f), r = i == now ? 11 : 7;
            (i == now ? cur : i < now ? done : later).draw(batch, x - r, cy - r, r * 2, r * 2);
            BitmapFont f = i == now ? theme.normal : theme.small;
            f.setColor(i == now ? Theme.HIGHLIGHT : i < now ? DONE_TEXT : Theme.TEXT_DIM);
            f.draw(batch, NAMES[i], getX() + cell * i, getY() + 14 + f.getCapHeight() / 2, cell, Align.center, false);
            f.setColor(Color.WHITE);
        }
        batch.setColor(Color.WHITE);
    }
}
