package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;

/** 그림으로 세는 줄 (혼란·얼룩). 찬 만큼 진하게, 남은 칸은 흐리게. 칸이 너무 많으면 그림 하나와 숫자로. */
class IconBar extends Widget {
    private final Theme theme; private final TextureRegion icon; private final int turn;
    private int value, max = 1; private float time;
    /** true 면 다음 칸이 깜빡인다 (혼란 카드 직전 같은 긴장 표시) */
    boolean glow;
    IconBar(Theme theme, String image, int turn) { this.theme = theme; icon = theme.image(image); this.turn = turn; }
    void set(int value, int max) { this.value = value; this.max = Math.max(1, max); }
    @Override public void act(float delta) { super.act(delta); time += delta; }
    @Override public float getPrefWidth() { return 100; }
    @Override public float getPrefHeight() { return 24; }
    @Override public void draw(Batch batch, float parentAlpha) {
        if (icon == null) return;
        float step = Math.min(23, getWidth() / max), cy = getY() + getHeight() / 2;
        if (step < 12) {
            batch.setColor(1, 1, 1, parentAlpha); batch.draw(icon, getX(), cy - 12, 24, 24);
            BitmapFont f = theme.smallBold; f.setColor(Theme.INK); f.draw(batch, value + "/" + max, getX() + 29, cy + f.getCapHeight() / 2); f.setColor(Color.WHITE);
            batch.setColor(Color.WHITE); return;
        }
        for (int i = 0; i < max; i++) {
            boolean on = i < value; float s = Math.min(24, step * 1.12f) - (i * 5 + 2) % 3 * 0.8f, k = glow && i >= value ? 0.5f + 0.5f * (float) Math.sin(time * 7) : 0;
            if (on) batch.setColor(1, 1, 1, parentAlpha); else batch.setColor(0.45f, 0.38f, 0.32f, (0.26f + 0.5f * k) * parentAlpha);
            batch.draw(icon, getX() + step * i + (step - s) / 2, cy - s / 2, s / 2, s / 2, s, s, 1, 1, (i * turn) % 60 - 30);
        }
        batch.setColor(Color.WHITE);
    }
}
