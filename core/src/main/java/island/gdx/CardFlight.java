package island.gdx;

import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Touchable;

import island.engine.Snapshot;

/**
 * 카드를 쓰는 순간: 카드가 손에서 대상으로 작아지며 날아가 닿는다. 보여 주기만 하고 누르기를 막지 않는다.
 * 지도 연출은 카드가 닿을 때까지 기다렸다가 시작한다 (FxPlayer.play 의 wait).
 */
class CardFlight extends CardView {
    /** 날아갈 곳. 지도가 움직여도 따라가도록 매번 다시 묻는다 (화면 좌표) */
    interface Target { Vector2 at(); void hit(); }
    static final float LENGTH = 0.38f;
    private static final float END = 0.2f;
    private final float sx, sy; private final Target target;
    private float t;

    /** (x, y): 카드가 놓여 있던 왼쪽 아래 자리 */
    CardFlight(Theme theme, Snapshot.CardView card, float x, float y, float w, float h, Target target) {
        super(theme, card, w, h, true, false, null, null);
        this.target = target; sx = x + w / 2; sy = y + h / 2;
        setTouchable(Touchable.disabled); setTransform(true); setSize(w, h); setOrigin(w / 2, h / 2); setPosition(x, y);
    }
    float remaining() { return Math.max(0, LENGTH - t); }

    @Override public void act(float delta) {
        super.act(delta);
        t += delta; toFront();
        if (t >= LENGTH) { remove(); target.hit(); return; }
        float k = t / LENGTH, m = Interpolation.pow2In.apply(k); // 살짝 들렸다가 빨라지며 꽂힌다
        Vector2 to = target.at();
        setPosition(sx + (to.x - sx) * m - getWidth() / 2, sy + (to.y - sy) * m + 46 * (float) Math.sin(Math.PI * k) - getHeight() / 2);
        setScale(1 + (END - 1) * m);
        getColor().a = k < 0.8f ? 1 : 1 - (k - 0.8f) / 0.2f * 0.5f;
    }
}
