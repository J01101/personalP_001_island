package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.WidgetGroup;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * 손패를 부채꼴(바움쿠헨 모양)로 펼쳐 보여 준다.
 * 카드들은 화면 아래 먼 곳의 한 점을 중심으로 둥글게 놓이고, 누른 카드는 살짝 올라온다.
 */
public class FanHand extends WidgetGroup {
    public interface Listener { void cardTapped(CardView c); }

    private final List<CardView> cards = new ArrayList<>();
    private Listener listener;
    private CardView raised;
    /** 부채의 반지름 (클수록 완만한 곡선) */
    public float radius = 1100;

    public void setListener(Listener l) { listener = l; }

    public void setCards(List<CardView> list) {
        clearChildren(); cards.clear(); raised = null;
        for (final CardView c : list) {
            c.setTransform(true);
            c.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
            for (Actor ch : c.getChildren()) ch.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.disabled);
            c.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) { if (listener != null) listener.cardTapped(c); }
            });
            cards.add(c);
            addActor(c);
        }
        invalidate();
    }

    public void setRaised(CardView c) { raised = c; invalidate(); }

    public List<CardView> cards() { return cards; }

    /** 양끝 카드가 기울어져 내려가는 만큼 (아래가 가려지지 않게 그만큼 띄운다) */
    private float drop() { return Math.min(dropFor(cards.size()), dropFor(MAX_EVEN)); }
    /** 이 장 수까지는 높이를 미리 확보 (장 수가 바뀌어도 위 칸 크기가 흔들리지 않게) */
    private static final int MAX_EVEN = 6;
    private float dropFor(int n) {
        if (n < 2) return 0;
        float w = CardView.W, maxSpan = (getWidth() > 0 ? getWidth() : 540) - w - 8;
        float step = Math.min(w * 0.78f, maxSpan / (n - 1));
        double a = (n - 1) / 2f * step / radius;                     // 라디안
        return (float) (radius * (1 - Math.cos(a)) + (w / 2) * Math.sin(a));
    }
    @Override public float getPrefHeight() { return CardView.H + 22 + dropFor(MAX_EVEN); }

    @Override public void layout() {
        int n = cards.size();
        if (n == 0) return;
        float w = CardView.W, h = CardView.H;
        // 카드가 많을수록 넓게 펼치되 폭 안에 들어오게
        float maxSpan = getWidth() - w - 8;                          // 양 끝 카드 중심 사이 최대 거리
        float step = Math.min(w * 0.78f, n > 1 ? maxSpan / (n - 1) : 0);
        float angleStep = (float) Math.toDegrees(step / radius);
        float cx = getWidth() / 2, cy = -radius + h * 0.38f + 6 + drop();     // 부채의 중심 (화면 아래)
        for (int i = 0; i < n; i++) {
            CardView c = cards.get(i);
            float a = (i - (n - 1) / 2f) * angleStep;                // 도 단위, 가운데 0
            double rad = Math.toRadians(a);
            float lift = c == raised ? 22 : 0;
            float px = cx + (radius + lift) * (float) Math.sin(rad), py = cy + (radius + lift) * (float) Math.cos(rad);
            c.setSize(w, h);
            c.setOrigin(w / 2, h * 0.38f);
            c.setPosition(px - w / 2, py - h * 0.38f);
            c.setRotation(-a);
            if (c == raised) c.toFront();
        }
    }

    /** 가운데에 가까운 카드가 위에 오도록 그리기 순서 정리. */
    @Override public void childrenChanged() { super.childrenChanged(); }

    public List<CardView> getCards() { return cards; }

    @Override public Actor hit(float x, float y, boolean touchable) {
        // 겹친 카드는 위에 그려진 것(배열 뒤쪽)부터 맞춘다 - 기본 동작과 같음
        return super.hit(x, y, touchable);
    }
}
