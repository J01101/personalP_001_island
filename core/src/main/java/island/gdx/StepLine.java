package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.utils.Align;

/** 라운드 진행 줄: 지금 단계에 책갈피가 꽂혀 있다. 지난 단계 = 금색 글, 남은 단계 = 연보라 글. (누르는 것이 아님) */
class StepLine extends Widget {
    static final float H = 46;
    private static final String[] NAMES = {"성장", "카드", "빠름", "앨리스", "느림"};
    private static final Color LATER = Color.valueOf("b7a4c4"), DONE = Color.valueOf("d8b46f");
    private final Theme theme; private final int now;

    StepLine(Theme theme, int now) { this.theme = theme; this.now = now; setTouchable(Touchable.disabled); }

    @Override public void draw(Batch batch, float a) {
        int n = NAMES.length; float cell = getWidth() / n, mid = getY() + H / 2 + 1;
        batch.setColor(1, 1, 1, a);
        for (int i = 0; i < n; i++) {
            float x = getX() + cell * i; BitmapFont f = theme.headSmall;
            if (i == now) { float w = Math.min(cell - 4, 92); theme.paper.flag(batch, Paper.AMBER, x + (cell - w) / 2, getY(), w, H + 8); } // 표지 테두리에서 내려온 책갈피
            f.setColor(i == now ? Paper.CREAM : i < now ? DONE : LATER);
            f.draw(batch, NAMES[i], x, mid + (i == now ? 5 : 0) + f.getCapHeight() / 2, cell, Align.center, false);
            f.setColor(Color.WHITE);
        }
        batch.setColor(Color.WHITE);
    }
}
