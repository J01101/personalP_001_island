package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 손패 한 줄: 고른 카드만 넓게 펼치고 나머지는 이름이 보이는 좁은 칸으로 둔다 (겹치지 않음).
 * 좁은 카드를 누르면 펼쳐지고, 펼친 카드를 다시 누르면 크게 본다. 위로 끌어 올렸다 놓으면 바로 낸다.
 */
class HandRow extends Table {
    /** 줄에 놓을 카드 한 장 */
    static final class Item {
        final Snapshot.CardView card;
        /** 지금 낼 수 있음 / 이번 턴에 이미 냄 */
        boolean usable, played;
        String mark; Color markColor = Theme.RAVAGE;
        Item(Snapshot.CardView c) { card = c; }
    }
    interface Listener { void select(Item it); void zoom(Item it); void drop(Item it); }

    private static final float GAP = 7, MIN_NARROW = 44, MAX_NARROW = 92, DROP = 90;
    private final Theme theme; private final Listener listener;

    HandRow(Theme theme, Listener l) { this.theme = theme; listener = l; }

    /** selId: 펼칠 카드 id (null 이면 모두 좁게) */
    void set(List<Item> items, String selId, float width, float height) {
        clearChildren();
        int n = items.size();
        if (n == 0) return;
        boolean open = false; for (Item it : items) if (it.card.id.equals(selId)) open = true;
        float openW = open ? (n <= 4 ? 232 : 216) : 0;
        int rest = open ? n - 1 : n;
        float nw = rest == 0 ? 0 : Math.min(MAX_NARROW, Math.max(MIN_NARROW, (width - openW - GAP * (n - 1)) / rest));
        Table row = new Table(); row.left();
        List<Actor> cards = new ArrayList<>(); Actor openActor = null;
        for (int i = 0; i < n; i++) {
            Item it = items.get(i); boolean o = it.card.id.equals(selId);
            Table c = o ? new CardView(theme, it.card, openW, height, true, false, it.mark, it.markColor) : narrow(it, nw, height);
            if (!it.usable && !it.played) c.getColor().a = o ? 0.8f : 0.55f;
            listen(c, it, o);
            row.add(c).width(o ? openW : nw).height(height).padRight(i < n - 1 ? GAP : 0);
            cards.add(c); if (o) openActor = c;
        }
        float total = openW + nw * rest + GAP * (n - 1);
        if (total > width + 1) { // 아주 많을 때만 옆으로 밀기
            ScrollPane sp = new ScrollPane(row, theme.skin); sp.setScrollingDisabled(false, true); sp.setFadeScrollBars(true);
            add(sp).width(width).height(height);
            validate();
            if (openActor != null) { sp.scrollTo(openActor.getX(), 0, openActor.getWidth(), 1, true, false); sp.updateVisualScroll(); }
        } else add(row).width(width).height(height);
    }

    private void listen(final Table c, final Item it, final boolean open) {
        c.setTouchable(Touchable.enabled);
        for (Actor ch : c.getChildren()) ch.setTouchable(Touchable.disabled);
        final boolean[] moved = {false};
        c.addListener(new InputListener() {
            float sy, dy;
            @Override public boolean touchDown(InputEvent e, float x, float y, int p, int b) { if (p != 0) return false; sy = e.getStageY(); dy = 0; moved[0] = false; return true; }
            @Override public void touchDragged(InputEvent e, float x, float y, int p) {
                dy = e.getStageY() - sy;
                if (!moved[0] && dy < 18) return;
                moved[0] = true; c.setTransform(true); c.setOrigin(Align.center);
                c.toFront(); c.setScale(dy >= DROP ? 1.06f : 1f);
                c.getParent().setZIndex(99);
                c.setY(Math.max(0, dy) );
            }
            @Override public void touchUp(InputEvent e, float x, float y, int p, int b) {
                if (!moved[0]) return;
                c.setScale(1); c.setY(0); c.setTransform(false);
                if (dy >= DROP) listener.drop(it);
            }
        });
        c.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) {
            if (moved[0]) return;
            if (open) listener.zoom(it); else listener.select(it);
        } });
    }

    /** 좁은 카드: 비용, 세로 이름, 짧은 효과 */
    private Table narrow(Item it, float w, float h) {
        Snapshot.CardView c = it.card;
        Table t = new Table(); t.top();
        t.setBackground(theme.box(it.played ? Theme.PAPER.cpy().lerp(Theme.GOOD, 0.35f) : Theme.PAPER, null, 10));
        int cs = w >= 60 ? 36 : 32;
        t.add(CardView.cost(theme, c, cs)).size(cs).padTop(10).row();
        Color sc = CardView.speedColor(c);
        String name = c.name.replaceFirst("^(재버워크|체셔|여왕|애벌레)의 (?=..)", "").replaceAll("[ !?,.:]", "");
        // 맨 아래: 냄 표시 > 꼬리표 > 짧은 효과
        String first = c.brief == null || c.brief.isEmpty() ? "" : c.brief.split("\n")[0];
        String foot = it.played ? "냄" : it.mark != null ? it.mark.replace(' ', '\n') : first;
        Color fc = it.played ? Color.valueOf("2c6b40") : it.mark != null ? it.markColor.cpy().lerp(Color.BLACK, 0.15f) : sc;
        float footH = 0; Label fl = null; Image fi = null;
        if (!foot.isEmpty()) {
            if (w >= 64 || foot.length() <= 2) {
                fl = Ui.label(theme, foot.replaceFirst(" ([-+]?\\d+)$", "\n$1"), "tiny", fc); fl.setWrap(true); fl.setAlignment(Align.center);
                footH = CardView.height(theme.tiny, fl.getText().toString(), w - 8);
            } else if (it.mark == null) {
                TextureRegion r = icon(first);
                String num = first.replaceAll("^\\D*?([-+]?\\d+)?\\D*$", "$1");
                if (r != null) { fi = new Image(r); footH = 26; }
                if (num.length() > 0) { fl = Ui.label(theme, num, "small", fc); fl.setAlignment(Align.center); footH += 24; }
            }
        }
        float room = h - 10 - cs - 6 - footH - 14;
        BitmapFontPick p = pick(name.length(), room);
        Table v = new Table();
        for (int i = 0; i < Math.min(p.max, name.length()); i++) {
            Label l = Ui.label(theme, i == p.max - 1 && name.length() > p.max ? "…" : name.substring(i, i + 1), p.style, Theme.INK); l.setAlignment(Align.center);
            v.add(l).height(p.line).row();
        }
        t.add(v).padTop(6).row();
        t.add().expandY().row();
        if (fi != null) t.add(fi).size(24).row();
        if (fl != null) t.add(fl).width(w - 8).row();
        t.padBottom(8);
        return t;
    }

    private static final class BitmapFontPick { String style; float line; int max; }
    private static BitmapFontPick pick(int len, float room) {
        BitmapFontPick p = new BitmapFontPick();
        String[] st = {"head", "small", "tiny"}; float[] ln = {25, 21, 17};
        for (int i = 0; i < 3; i++) { p.style = st[i]; p.line = ln[i]; p.max = Math.max(1, (int) (room / ln[i])); if (len <= p.max) break; }
        return p;
    }

    /** 짧은 효과 글에 맞는 그림 */
    private TextureRegion icon(String brief) {
        String n = brief.startsWith("방어") || brief.contains("막기") || brief.contains("보호") ? "token_defend" : brief.startsWith("얼룩") ? "piece_blight"
                : brief.startsWith("주민") ? "piece_native" : brief.contains("에너지") ? "act_energy" : brief.startsWith("병정") ? "token_beast"
                : brief.startsWith("미로") ? "token_wilds" : brief.startsWith("다과회") ? "token_disease" : brief.startsWith("말다툼") ? "token_strife"
                : brief.contains("카드") || brief.contains("회수") ? "act_card" : brief.contains("침식") || brief.contains("피해") || brief.contains("격하") ? "piece_explorer" : null;
        return n == null ? null : theme.image(n);
    }
}
