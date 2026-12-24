package island.gdx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.WidgetGroup;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 부채꼴 손패. 고른 카드는 맨 앞에 똑바로 올라오고 나머지는 양옆에 겹친다.
 * 누르기 = 올리기, 올라온 카드를 다시 누르기 = 카드 아래 띠에 적힌 동작 (내기·쓰기·취소), 길게 누르기 = 크게 보기,
 * 옆으로 훑기 = 손가락이 닿은 카드가 올라옴, 위로 끌어 올렸다 놓기 = 바로 내기.
 * 엿보기(peek): 성장처럼 카드를 보기만 할 때. 같은 카드를 윗부분만 내밀고, 누르면 크게 보기, 훑으면 닿은 카드가 앞으로.
 */
class HandRow extends WidgetGroup {
    /** 줄에 놓을 카드 한 장 */
    static final class Item {
        final Snapshot.CardView card;
        /** 지금 낼 수 있음 / 이번 턴에 이미 냄 */
        boolean usable, played;
        /** 버린 카드: 엿보기에서 회색으로, 오른쪽 아래에 모아 둔다 */
        boolean discard;
        /** 올라온 뒤 다시 누르면 하는 일 (카드 아래 띠에 보임). null 이면 크게 보기 */
        String action;
        String mark; Color markColor = Theme.RAVAGE;
        Item(Snapshot.CardView c) { card = c; }
    }
    interface Listener { void select(Item it); void zoom(Item it); void act(Item it); }

    static final float CARD_W = 204;
    /** 끌기 판정: 이만큼 움직이면 훑기·들기 시작, DROP 만큼 올리면 내기 */
    private static final float SLOP = 14, DROP = 90, HOLD = 0.4f;
    /** 올라온 카드 아래 동작 띠 높이 (카드가 이만큼 짧아진다) */
    private static final float FOOT = 26;
    private final Theme theme; private final Listener listener;
    private List<Item> items = new ArrayList<>();
    private final List<CardView> cards = new ArrayList<>();
    private int sel = -1;
    /** 카드 높이, 카드 바닥 위치 (엿보기는 바닥이 화면 아래로 내려간다) */
    private float cardH, base; private boolean peek;
    private static final float PEEK_H = 300;
    /** 버린 카드: 손패보다 이만큼 아래, 손패 간격의 이 비율로 좁게 */
    private static final float LOW = 30, NARROW = 0.55f;
    /** 카드마다 왼쪽 자리 */
    private float[] xs = {};
    private final Table foot = new Table(); private final Label footText;
    private final Touch touch = new Touch();
    /** 카드 id -> 직전 자리 {x, y, 기울기}: 다시 그려도 그 자리에서 미끄러지게 */
    private final Map<String, float[]> last = new HashMap<>();

    HandRow(Theme theme, Listener l) {
        this.theme = theme; listener = l;
        setTouchable(Touchable.enabled);
        addListener(touch);
        foot.setBackground(theme.box(Theme.PRIMARY, Theme.HIGHLIGHT, 10, 2)); foot.setTouchable(Touchable.disabled);
        footText = Ui.label(theme, "", "small", Color.WHITE); foot.add(footText).expand().bottom().padBottom(3);
    }

    /** selId: 올릴 카드 id (null 이면 모두 부채꼴 안에) */
    void set(List<Item> items, String selId, float width, float height) { peek = false; cardH = height - FOOT; base = 0; fill(items, selId, width, height); }
    /** 보기만: 높이 height 만큼만 내민다 */
    void peek(List<Item> items, float width, float height) { peek = true; cardH = PEEK_H; base = height - PEEK_H; fill(items, null, width, height); }

    private void fill(List<Item> items, String selId, float width, float height) {
        last.clear();
        for (int i = 0; i < cards.size(); i++) { CardView c = cards.get(i); last.put(c.card.id, new float[]{c.getX(), c.getY(), c.getRotation()}); }
        clearChildren(); cards.clear();
        this.items = items; setSize(width, height); sel = -1;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            CardView c = new CardView(theme, it.card, CARD_W, cardH, false, false, peek ? it.mark : null, it.markColor, !peek ? cardH * 0.42f : height < 120 ? 0 : 52);
            c.setTransform(true); c.setSize(CARD_W, cardH); c.setOrigin(Align.center);
            c.setTouchable(Touchable.enabled); for (Actor ch : c.getChildren()) ch.setTouchable(Touchable.disabled);
            if (it.discard) c.gray(); else if (!it.usable) c.shade(it.played ? 0.25f : 0.5f);
            if (!peek && it.mark != null) c.tag(it.mark, it.markColor);
            cards.add(c); addActor(c);
            if (it.card.id.equals(selId)) sel = i;
            float[] p = last.get(it.card.id);
            if (p != null) { c.setPosition(p[0], p[1]); c.setRotation(p[2]); }
        }
        addActor(foot);
        arrange();
    }

    /** 자리 잡기. 카드 자리는 고른 카드와 상관없이 같고, 고른 카드만 똑바로 올라온다 */
    private void arrange() {
        int n = cards.size(); if (n == 0) return;
        float m = (n - 1) / 2f, step = n == 1 ? 0 : Math.min(130, (getWidth() - CARD_W - 20) / (n - 1)), x0 = (getWidth() - CARD_W - step * (n - 1)) / 2;
        float turn = m == 0 ? 0 : Math.min(4, 9 / m), sink = m == 0 ? 0 : Math.min(6, 28 / (m * m));
        xs = new float[n];
        int live = 0; while (live < n && !items.get(live).discard) live++;
        if (peek && live < n) { // 손패는 왼쪽, 버린 카드는 오른쪽 끝에 좁게
            float s = Math.min(130, (getWidth() - CARD_W - 12) / (live + NARROW * (n - live - 1)));
            for (int i = 0; i < n; i++) xs[i] = i < live ? 6 + s * i : getWidth() - CARD_W - 6 - s * NARROW * (n - 1 - i);
        } else for (int i = 0; i < n; i++) xs[i] = x0 + step * i;
        for (int i = 0; i < n; i++) {
            CardView c = cards.get(i); boolean on = i == sel, old = peek && items.get(i).discard; float d = old ? 0 : peek && live < n ? i - (live - 1) / 2f : i - m;
            boolean covered = sel >= 0 && i > sel; // 고른 카드 오른쪽: 왼쪽이 가려지므로 비용을 오른쪽에
            c.setHighlight(on); c.costRight(covered);
            float x = xs[i], y = peek ? base - (on ? 0 : 6 + d * d * sink + (old ? LOW : 0)) : on ? FOOT : -d * d * sink, rot = on ? 0 : -d * turn;
            c.clearActions();
            if (last.containsKey(c.card.id)) c.addAction(Actions.parallel(Actions.moveTo(x, y, 0.12f, Interpolation.fade), Actions.rotateTo(rot, 0.12f, Interpolation.fade)));
            else { c.setPosition(x, y); c.setRotation(rot); last.put(c.card.id, new float[3]); }
        }
        // 겹치는 차례: 왼쪽 카드들은 차례로, 오른쪽 카드들은 거꾸로, 고른 카드가 맨 앞
        int z = 0, s = sel < 0 ? n : sel;
        for (int i = 0; i < s; i++) cards.get(i).setZIndex(z++);
        for (int i = n - 1; i > s; i--) cards.get(i).setZIndex(z++);
        String act = sel < 0 ? null : items.get(sel).action;
        foot.setVisible(act != null);
        if (act != null) { footText.setText(act); foot.setBounds(x0 + step * sel, 0, CARD_W, FOOT + 10); foot.setZIndex(z++); } // 띠 윗부분은 카드 뒤에 물린다
        if (sel >= 0) cards.get(sel).setZIndex(z);
    }

    @Override public void act(float delta) { super.act(delta); touch.tick(delta); }

    private int at(float x, float y) {
        if (foot.isVisible() && x >= foot.getX() && x <= foot.getRight() && y >= 0 && y <= FOOT) return sel; // 동작 띠 = 올라온 카드
        Actor a = hit(x, y, true);
        while (a != null && a.getParent() != this) a = a.getParent();
        return a instanceof CardView ? cards.indexOf(a) : -1;
    }

    private final class Touch extends InputListener {
        private int start, mode; private float sx, sy, dy, held = -1; // mode: 0 누름, 1 훑기, 2 들기, 3 길게 눌러 크게 보기 (손을 떼도 아무 일 없음)
        void tick(float delta) {
            if (held < 0 || mode != 0 || start >= items.size()) return;
            if ((held += delta) >= HOLD) { mode = 3; held = -1; listener.zoom(items.get(start)); }
        }
        @Override public boolean touchDown(InputEvent e, float x, float y, int p, int b) {
            if (p != 0) return false;
            start = at(x, y); sx = x; sy = y; dy = 0; mode = 0; held = start >= 0 ? 0 : -1;
            return start >= 0;
        }
        @Override public void touchDragged(InputEvent e, float x, float y, int p) {
            float dx = x - sx; dy = y - sy;
            if (mode == 0) {
                if (!peek && dy > SLOP && dy > Math.abs(dx)) { mode = 2; cards.get(start).toFront(); cards.get(start).clearActions(); cards.get(start).setRotation(0); }
                else if (Math.abs(dx) > SLOP) mode = 1;
            }
            if (mode == 1) {
                int n = cards.size(), i = 0;
                if (peek) { while (i < n - 1 && xs[i + 1] <= x) i++; } else i = Math.max(0, Math.min(n - 1, (int) (x / getWidth() * n)));
                if (i != sel) { sel = i; arrange(); }
            } else if (mode == 2) {
                CardView c = cards.get(start);
                c.setY(FOOT + Math.max(0, dy)); c.setScale(dy >= DROP ? 1.06f : 1f);
            }
        }
        @Override public void touchUp(InputEvent e, float x, float y, int p, int b) {
            held = -1;
            if (mode == 3 || e.isTouchFocusCancel() || start >= items.size()) return;
            if (peek) { if (mode == 1) { sel = -1; arrange(); } else listener.zoom(items.get(start)); return; }
            if (mode == 1) { if (sel >= 0) listener.select(items.get(sel)); return; }
            if (mode == 2) {
                cards.get(start).setScale(1);
                if (dy >= DROP) listener.act(items.get(start)); else arrange();
                return;
            }
            if (start == sel) { if (items.get(start).action != null) listener.act(items.get(start)); else listener.zoom(items.get(start)); }
            else listener.select(items.get(start));
        }
    }
}
