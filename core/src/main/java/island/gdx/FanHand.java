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
    public interface Listener {
        void cardTapped(CardView c);
        /** 카드를 위로 끌어 올렸다 놓았을 때 (내기 시도). 낼 수 없으면 false. */
        boolean cardDropped(CardView c);
        /** 끄는 중 놓으면 낼 수 있는 높이인지 (화면 안내용) */
        void cardDragging(CardView c, boolean overPlayLine);
    }
    /** 이만큼 위로 끌어 올리면 놓을 때 카드를 낸다 */
    public static final float PLAY_LIFT = 110;
    private CardView dragged; private float dragX, dragY; private boolean dragMoved;
    /** 누르고 있기: 이만큼(초) 누르면 그 카드를 크게 펼쳐 보여 주고, 손을 떼면 돌아간다 */
    static final float PEEK_HOLD = 0.35f, PEEK_SCALE = 1.7f;
    private CardView pressed, peek; private float holdTime; private boolean peeked;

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
                @Override public void clicked(InputEvent e, float x, float y) { if (!dragMoved && !peeked && listener != null) listener.cardTapped(c); }
            });
            // 끌어서 내기: 위로 PLAY_LIFT 이상 올렸다 놓으면 낸다
            c.addListener(new com.badlogic.gdx.scenes.scene2d.InputListener() {
                float sx, sy;
                @Override public boolean touchDown(InputEvent e, float x, float y, int pointer, int button) {
                    sx = e.getStageX(); sy = e.getStageY(); dragged = null; dragMoved = false;
                    pressed = c; holdTime = 0; peeked = false; return true;
                }
                @Override public void touchDragged(InputEvent e, float x, float y, int pointer) {
                    float dx = e.getStageX() - sx, dy = e.getStageY() - sy;
                    if (!dragMoved && dx * dx + dy * dy < 14 * 14) return;
                    if (peek != null) return; // 크게 보는 중에는 끌지 않음
                    pressed = null;
                    dragMoved = true; dragged = c; dragX = dx; dragY = dy; c.toFront(); invalidate();
                    if (listener != null) listener.cardDragging(c, dy >= PLAY_LIFT);
                }
                @Override public void touchUp(InputEvent e, float x, float y, int pointer, int button) {
                    pressed = null;
                    if (peek != null) { peek = null; invalidate(); } // peeked 는 clicked 가 볼 때까지 유지
                    if (dragged == c) {
                        boolean play = dragY >= PLAY_LIFT;
                        dragged = null; dragX = dragY = 0; invalidate();
                        if (listener != null) { listener.cardDragging(c, false); if (play) listener.cardDropped(c); }
                    }
                }
            });
            cards.add(c);
            addActor(c);
        }
        invalidate();
    }

    public void setRaised(CardView c) { raised = c; invalidate(); }

    @Override public void act(float delta) {
        super.act(delta);
        if (pressed != null && peek == null && !dragMoved) {
            holdTime += delta;
            if (holdTime >= PEEK_HOLD) { peek = pressed; peeked = true; peek.toFront(); invalidate(); }
        }
    }

    public List<CardView> cards() { return cards; }

    /** 양끝 카드가 기울어져 내려가는 만큼 (아래가 가려지지 않게 그만큼 띄운다) */
    private float drop() { return Math.min(dropFor(cards.size()), dropFor(MAX_EVEN)); }
    /** 이 장 수까지는 높이를 미리 확보 (장 수가 바뀌어도 위 칸 크기가 흔들리지 않게) */
    private static final int MAX_EVEN = 6;
    private float dropFor(int n) {
        if (n < 2) return 0;
        float w = CardView.W, maxSpan = (getWidth() > 0 ? getWidth() : 540) - w - 8;
        float step = Math.min(w * (n <= 3 ? 1.04f : 0.78f), maxSpan / (n - 1));
        double a = (n - 1) / 2f * step / radius;                     // 라디안
        return (float) (radius * (1 - Math.cos(a)) + (w / 2) * Math.sin(a));
    }
    @Override public float getPrefHeight() { return CardView.H + 22 + dropFor(MAX_EVEN) - sink; }

    /** 내려 둔 만큼 (카드를 안 낼 때는 윗부분만 보이게 내려서 지도를 넓힌다) */
    private float sink;
    void setSink(float s) { if (s != sink) { sink = s; invalidateHierarchy(); } }

    @Override public void layout() {
        int n = cards.size();
        if (n == 0) return;
        float w = CardView.W, h = CardView.H;
        // 카드가 많을수록 넓게 펼치되 폭 안에 들어오게
        float maxSpan = getWidth() - w - 8;                          // 양 끝 카드 중심 사이 최대 거리
        float step = Math.min(w * (n <= 3 ? 1.04f : 0.78f), n > 1 ? maxSpan / (n - 1) : 0);
        float angleStep = (float) Math.toDegrees(step / radius);
        float cx = getWidth() / 2, cy = -radius + h * 0.38f + 6 + drop() - sink;     // 부채의 중심 (화면 아래)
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
            if (c == dragged) { c.moveBy(dragX, dragY); c.setRotation(-a * Math.max(0, 1 - dragY / PLAY_LIFT)); }
            if (c == raised) c.toFront();
            c.setScale(1);
            if (c == peek) { // 누르고 있는 카드: 똑바로 세워 크게, 화면 안쪽으로
                float pw = w * PEEK_SCALE, ph = h * PEEK_SCALE;
                float x = Math.max(pw / 2 - w / 2 + 4, Math.min(getWidth() - pw / 2 - w / 2 - 4, px - w / 2));
                c.setRotation(0); c.setScale(PEEK_SCALE);
                c.setPosition(x, cy + radius - h * 0.38f + ph * 0.5f - h * 0.2f);
                c.toFront();
            }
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
