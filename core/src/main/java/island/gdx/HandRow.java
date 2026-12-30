package island.gdx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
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
 * 이번 턴에 낸 카드는 손패를 떠나 왼쪽에 작게 쌓인다. 누르면 원래 크기로 올라와 내기를 취소할 수 있다.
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
    interface Listener { void select(Item it); void zoom(Item it); void act(Item it); /** 끌어 올리는 동안 그 카드, 도로 놓으면 null */ void aim(Item it); }

    static final float CARD_W = 204;
    /** 끌기 판정: 이만큼 움직이면 훑기·들기 시작, DROP 만큼 올리면 내기 */
    private static final float SLOP = 14, DROP = 90, HOLD = 0.4f;
    /** 옆으로 간 거리의 이 비율보다 많이 올라가면 들기: 엄지는 비스듬히 움직인다 */
    private static final float LEAN = 0.6f;
    /** 올라온 카드 아래 동작 띠 높이 (카드가 이만큼 짧아진다) */
    private static final float FOOT = 31;
    private final Theme theme; private final Listener listener;
    private List<Item> items = new ArrayList<>();
    private final List<CardView> cards = new ArrayList<>();
    private int sel = -1;
    /** 카드 높이, 카드 바닥 위치 (엿보기는 바닥이 화면 아래로 내려간다) */
    private float cardH, base; private boolean peek;
    private static final float PEEK_H = 300;
    /** 버린 카드: 손패보다 이만큼 아래, 손패 간격의 이 비율로 좁게 */
    private static final float LOW = 30, NARROW = 0.55f;
    /** 낸 카드 더미: 카드 크기 비율, 더미가 차지하는 폭, 위에 쓰는 글 높이, 카드마다 보이는 윗부분 */
    private static final float PILE = 0.5f, PILE_W = CARD_W * PILE + 14, PILE_HEAD = 24, PILE_STEP = 62;
    private int piled; private final Label pileText;
    /** 카드마다 왼쪽 자리 */
    private float[] xs = {};
    /** 한 줄 부채꼴에서 카드마다 보이는 폭이 이보다 좁아지면 두 줄로 놓는다: 뒷줄은 윗부분(비용, 그림, 이름)이 앞줄 위로 보인다 */
    private static final float NARROW_STEP = 62, SMALL = 0.84f, BACK_SHOW = 118, FRONT_ART = 84;
    private boolean two;
    /** 뒷줄에 놓는 카드 수 (두 줄일 때) */
    private int back() { return (cards.size() - piled + 1) / 2; }
    private boolean behind(int i) { return two && i >= piled && i - piled < back(); }
    private final Table foot = new Table(); private final Label footText;
    /** 끌어 올리는 동안 카드 위에 뜨는 글: 지금 손을 떼면 어떻게 되는지 */
    private final Table cue = new Table(); private final Label cueText;
    private final Touch touch = new Touch();
    /** 카드 id -> 직전 자리 {x, y, 기울기, 크기}: 다시 그려도 그 자리에서 미끄러지게 */
    private final Map<String, float[]> last = new HashMap<>();

    HandRow(Theme theme, Listener l) {
        this.theme = theme; listener = l;
        setTouchable(Touchable.enabled);
        addListener(touch);
        foot.setBackground(theme.box(Paper.GREEN, Theme.HIGHLIGHT, 10, 2)); foot.setTouchable(Touchable.disabled);
        footText = Ui.label(theme, "", "small", Color.WHITE); foot.add(footText).expand().bottom().padBottom(3);
        cue.setTouchable(Touchable.disabled); cue.setVisible(false); cueText = Ui.label(theme, "", "smallBold", Color.WHITE); cue.add(cueText).pad(3, 14, 4, 14);
        pileText = Ui.label(theme, "", "tiny", Theme.TEXT_DIM); pileText.setTouchable(Touchable.disabled);
    }

    /** selId: 올릴 카드 id (null 이면 모두 부채꼴 안에) */
    void set(List<Item> items, String selId, float width, float height) { peek = false; cardH = height - FOOT; base = 0; fill(items, selId, width, height); }
    /** 보기만: 높이 height 만큼만 내민다 */
    void peek(List<Item> items, float width, float height) { peek = true; cardH = PEEK_H; base = height - PEEK_H; fill(items, null, width, height); }

    private void fill(List<Item> items, String selId, float width, float height) {
        last.clear();
        for (int i = 0; i < cards.size(); i++) { CardView c = cards.get(i); last.put(c.card.id, new float[]{c.getX(), c.getY(), c.getRotation(), c.getScaleX()}); }
        clearChildren(); cards.clear();
        this.items = items; setSize(width, height); sel = -1;
        piled = 0; if (!peek) while (piled < items.size() && items.get(piled).played) piled++; // 낸 카드는 늘 목록 앞쪽
        int fan = items.size() - piled;
        two = !peek && fan > 1 && (width - (piled > 0 ? PILE_W : 0) - CARD_W - 20) / (fan - 1) < NARROW_STEP;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i); boolean front = two && i >= piled + (fan + 1) / 2; // 앞줄은 아래쪽이 화면 밖이라 삽화를 낮게
            CardView c = new CardView(theme, it.card, CARD_W, cardH, false, false, peek ? it.mark : null, it.markColor, front ? FRONT_ART : Float.MAX_VALUE);
            c.setTransform(true); c.setSize(CARD_W, cardH); c.setOrigin(Align.center);
            c.setTouchable(Touchable.enabled); if (peek) c.covered(true);
            if (it.discard) c.gray(); else if (!it.usable && !it.played) c.shade(0.5f);
            if (!peek && it.usable && it.action != null) c.ready();
            if (!peek && it.mark != null) c.tag(it.mark, it.markColor);
            cards.add(c); addActor(c);
            if (it.card.id.equals(selId)) sel = i;
            float[] p = last.get(it.card.id);
            if (p != null) { c.setPosition(p[0], p[1]); c.setRotation(p[2]); c.setScale(p[3]); }
        }
        addActor(foot); cue.setVisible(false); addActor(cue);
        if (piled > 0) { pileText.setText("낸 카드 " + piled); pileText.pack(); pileText.setPosition((CARD_W * PILE - pileText.getWidth()) / 2, height - PILE_HEAD + 2); addActor(pileText); }
        arrange();
    }

    /** 낸 카드 더미에 작게 놓인 카드인가 (올린 카드는 원래 크기) */
    private boolean small(int i) { return i < piled && i != sel; }

    /** 자리 잡기. 카드 자리는 고른 카드와 상관없이 같고, 고른 카드만 똑바로 올라온다 */
    private void arrange() {
        int n = cards.size(); if (n == 0) return;
        if (two) { arrangeTwo(); return; }
        float left = piled > 0 ? PILE_W : 0, fw = getWidth() - left; int fan = n - piled; // 부채꼴은 더미 오른쪽
        float m = (fan - 1) / 2f, step = fan <= 1 ? 0 : Math.min(130, (fw - CARD_W - 20) / (fan - 1)), x0 = left + (fw - CARD_W - step * (fan - 1)) / 2;
        float turn = m <= 0 ? 0 : Math.min(4, 9 / m), sink = m <= 0 ? 0 : Math.min(6, 28 / (m * m));
        xs = new float[n];
        int live = 0; while (live < n && !items.get(live).discard) live++;
        if (peek && live < n) { // 손패는 왼쪽, 버린 카드는 오른쪽 끝에 좁게
            float s = Math.min(130, (getWidth() - CARD_W - 12) / (live + NARROW * (n - live - 1)));
            for (int i = 0; i < n; i++) xs[i] = i < live ? 6 + s * i : getWidth() - CARD_W - 6 - s * NARROW * (n - 1 - i);
        } else for (int i = 0; i < n; i++) xs[i] = i < piled ? 4 : x0 + step * (i - piled);
        float pileStep = piled <= 1 ? 0 : Math.min(PILE_STEP, (getHeight() - PILE_HEAD - cardH * PILE) / (piled - 1));
        for (int i = 0; i < n; i++) {
            CardView c = cards.get(i); boolean on = i == sel, old = peek && items.get(i).discard; float d = old ? 0 : peek && live < n ? i - (live - 1) / 2f : i - piled - m;
            boolean covered = sel >= piled && i > sel; // 고른 카드 오른쪽: 왼쪽이 가려지므로 비용을 오른쪽에
            c.setHighlight(on); c.costRight(covered); if (!peek) c.covered(i >= piled && (covered || i < n - 1));
            float x = xs[i], y = peek ? base - (on ? 0 : 6 + d * d * sink + (old ? LOW : 0)) : on ? FOOT : -d * d * sink, rot = on ? 0 : -d * turn, size = 1;
            if (small(i)) { // 가운데를 기준으로 줄어드니 그만큼 옮겨 놓는다
                size = PILE; rot = 0;
                x = -CARD_W * (1 - PILE) / 2; y = getHeight() - PILE_HEAD - pileStep * i - cardH * (1 + PILE) / 2;
            }
            glide(c, x, y, rot, size);
        }
        // 겹치는 차례: 왼쪽 카드들은 차례로, 오른쪽 카드들은 거꾸로, 고른 카드가 맨 앞. 낸 카드 더미는 늘 차례로
        int z = 0, s = sel < piled ? n : sel;
        for (int i = 0; i < s; i++) cards.get(i).setZIndex(z++);
        for (int i = n - 1; i > s; i--) cards.get(i).setZIndex(z++);
        showFoot();
    }

    /** 카드를 그 자리로 미끄러지게. 처음 나온 카드는 바로 놓는다 */
    private void glide(CardView c, float x, float y, float rot, float size) {
        c.clearActions();
        if (last.containsKey(c.card.id)) {
            float t = c.getScaleX() == size ? 0.12f : 0.24f; // 내거나 취소해서 더미를 오갈 때는 움직임이 보이게
            c.addAction(Actions.parallel(Actions.moveTo(x, y, t, Interpolation.fade), Actions.rotateTo(rot, t, Interpolation.fade), Actions.scaleTo(size, size, t, Interpolation.fade)));
        } else { c.setPosition(x, y); c.setRotation(rot); c.setScale(size); last.put(c.card.id, new float[4]); }
    }

    /** 카드가 많을 때: 조금 작게 두 줄로. 고른 카드는 원래 크기로 맨 앞에 */
    private void arrangeTwo() {
        int n = cards.size(), b = back(); float left = piled > 0 ? PILE_W : 0, fw = getWidth() - left, w = CARD_W * SMALL;
        xs = new float[n];
        for (int i = 0; i < n; i++) {
            if (i < piled) { xs[i] = 4; continue; }
            int k = behind(i) ? i - piled : i - piled - b, row = behind(i) ? b : n - piled - b;
            float step = row <= 1 ? 0 : Math.min(w + 4, (fw - w - 8) / (row - 1));
            xs[i] = left + (fw - w - step * (row - 1)) / 2 + step * k;
        }
        if (sel >= piled) xs[sel] = Math.max(left, Math.min(getWidth() - CARD_W, xs[sel] - (CARD_W - w) / 2));
        float mid = sel < piled ? Float.MAX_VALUE : xs[sel] + CARD_W / 2, pileStep = piled <= 1 ? 0 : Math.min(PILE_STEP, (getHeight() - PILE_HEAD - cardH * PILE) / (piled - 1));
        for (int i = 0; i < n; i++) {
            CardView c = cards.get(i); boolean on = i == sel;
            float size = on ? 1 : i < piled ? PILE : SMALL, x = on ? xs[i] : xs[i] - CARD_W * (1 - size) / 2, y;
            if (i < piled && !on) { x = -CARD_W * (1 - PILE) / 2; y = getHeight() - PILE_HEAD - pileStep * i - cardH * (1 + PILE) / 2; }
            else { float top = getHeight() - 8 - (behind(i) ? 0 : BACK_SHOW); y = on ? FOOT : top - cardH * (1 + SMALL) / 2; }
            c.setHighlight(on); c.costRight(!on && i >= piled && xs[i] + w / 2 > mid && xs[i] < mid + CARD_W / 2);
            c.covered(i >= piled && (behind(i) || (n - piled - b) * w > fw + 40));
            glide(c, x, y, 0, size);
        }
        int z = 0;
        for (int i = 0; i < piled; i++) cards.get(i).setZIndex(z++);
        for (int row = 0; row < 2; row++) { // 뒷줄, 앞줄 차례로. 줄 안에서는 고른 카드 쪽이 위로
            int from = row == 0 ? piled : piled + b, to = row == 0 ? piled + b : n;
            for (int i = from; i < to; i++) if (i != sel && xs[i] + w / 2 <= mid) cards.get(i).setZIndex(z++);
            for (int i = to - 1; i >= from; i--) if (i != sel && xs[i] + w / 2 > mid) cards.get(i).setZIndex(z++);
        }
        showFoot();
    }

    private void showFoot() {
        String act = sel < 0 ? null : items.get(sel).action;
        foot.setVisible(act != null);
        if (act != null) { footText.setText(act); foot.setBounds(xs[sel], 0, CARD_W, FOOT + 10); foot.toFront(); } // 띠 윗부분은 카드 뒤에 물린다
        if (sel >= 0) cards.get(sel).toFront();
    }

    private void showCue(int i, float dy) {
        String act = items.get(i).action; cue.setVisible(act != null); if (act == null) return;
        boolean go = dy >= DROP; String what = act.startsWith("쓰기") ? "쓰기" : act.endsWith("취소") ? "취소" : "내기";
        cueText.setText(go ? "놓으면 " + what : "더 올리면 " + what); cue.setBackground(theme.box(go ? Paper.GREEN : Theme.PANEL, Theme.HIGHLIGHT, 10, 2)); cue.pack();
        CardView c = cards.get(i); cue.setPosition(Math.max(0, Math.min(getWidth() - cue.getWidth(), xs[i] + (CARD_W - cue.getWidth()) / 2)), c.getY() + cardH + 14); cue.toFront();
    }

    /** 이 카드의 그림 (쓰는 연출이 날아오르기 시작할 자리를 찾을 때). 없으면 null */
    CardView view(String id) { for (CardView c : cards) if (c.card.id.equals(id)) return c; return null; }

    /** 카드에서 보이는 부분 (겹친 쪽은 빼고). 없으면 null */
    Rectangle spot(String id) {
        for (int i = 0; i < cards.size(); i++) if (cards.get(i).card.id.equals(id)) {
            Vector2 p = localToStageCoordinates(new Vector2(xs[i], 0));
            if (small(i)) return new Rectangle(p.x, p.y + getHeight() - PILE_HEAD - cardH * PILE, CARD_W * PILE, cardH * PILE);
            if (two && i != sel) { float top = p.y + getHeight() - 8 - (behind(i) ? 0 : BACK_SHOW), low = behind(i) ? top - BACK_SHOW : Math.max(4, top - cardH * SMALL); return new Rectangle(p.x, low, i + 1 < cards.size() && xs[i + 1] > xs[i] ? Math.min(CARD_W * SMALL, xs[i + 1] - xs[i]) : CARD_W * SMALL, top - low); }
            float w = i == sel || i == cards.size() - 1 ? CARD_W : Math.min(CARD_W, xs[i + 1] - xs[i]), low = Math.max(p.y, 4);
            return new Rectangle(p.x, low, w, p.y + (peek ? getHeight() : cardH + (i == sel ? FOOT : 0)) - low);
        }
        return null;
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
                if (!peek && dy > SLOP && dy > Math.abs(dx) * LEAN) { mode = 2; listener.aim(items.get(start)); cards.get(start).toFront(); cards.get(start).clearActions(); cards.get(start).setRotation(0); if (small(start)) { sel = start; arrange(); cards.get(start).clearActions(); cards.get(start).setPosition(xs[start], FOOT); cards.get(start).setScale(1); } }
                else if (Math.abs(dx) > SLOP && (peek || dy <= Math.abs(dx) * LEAN)) mode = 1;
            }
            if (mode == 1) {
                int n = cards.size(), i = 0;
                if (peek) { while (i < n - 1 && xs[i + 1] <= x) i++; } else if (start < piled) return; // 낸 카드 더미는 훑지 않는다
                else if (two) { // 누르기 시작한 줄 안에서만 훑는다
                    int b = back(), from = sy > getHeight() - 8 - BACK_SHOW ? piled : piled + b, to = from == piled ? piled + b : n;
                    float left = piled > 0 ? PILE_W : 0;
                    i = from + Math.max(0, Math.min(to - from - 1, (int) ((x - left) / (getWidth() - left) * (to - from))));
                } else { float left = piled > 0 ? PILE_W : 0; i = piled + Math.max(0, Math.min(n - piled - 1, (int) ((x - left) / (getWidth() - left) * (n - piled)))); }
                if (i != sel) { sel = i; arrange(); }
            } else if (mode == 2) {
                CardView c = cards.get(start);
                c.setY(FOOT + Math.max(0, dy)); c.setScale(dy >= DROP ? 1.06f : 1f); showCue(start, dy);
            }
        }
        @Override public void touchUp(InputEvent e, float x, float y, int p, int b) {
            held = -1; cue.setVisible(false);
            if (mode == 2 && e.isTouchFocusCancel()) listener.aim(null);
            if (mode == 3 || e.isTouchFocusCancel() || start >= items.size()) return;
            if (peek) { if (mode == 1) { sel = -1; arrange(); } else listener.zoom(items.get(start)); return; }
            if (mode == 1) { if (sel >= 0) listener.select(items.get(sel)); return; }
            if (mode == 2) {
                cards.get(start).setScale(1);
                if (dy >= DROP) listener.act(items.get(start)); else { listener.aim(null); arrange(); }
                return;
            }
            if (start == sel) { if (items.get(start).action != null) listener.act(items.get(start)); else listener.zoom(items.get(start)); }
            else listener.select(items.get(start));
        }
    }
}
