package island.gdx;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Snapshot;

/** 카드 고르기 창 (새 능력 획득 / 회수 / 잊기): 카드 그림을 나란히 보여 준다. */
class PickPanel extends Table {
    private final Theme theme; private final IslandApp app;
    private final Label prompt;
    private final Table cards = new Table(), mine = new Table();
    private final TextButton hint, skip;
    /** 받지 않기를 한 번 눌러 둠 (한 번 더 누르면 확정) */
    private boolean skipArmed; private GdxIo.Request req;
    private final HandRow hand;
    private final Label guide;
    private final Cell<ScrollPane> list;

    PickPanel(Theme theme, final IslandApp app) {
        this.theme = theme; this.app = app;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.6f)));
        setTouchable(Touchable.enabled);
        Table win = new Table();
        win.setBackground(theme.paper.cover());
        win.pad(Paper.FRAME + 8, 12, 6, 12);
        prompt = Ui.wrap(theme, "", "default", Theme.HIGHLIGHT);
        Table ask = new Table(); ask.setBackground(theme.paper.sheet(Paper.SHEET, 4)); ask.pad(7, 12, 7, 12);
        ask.add(prompt).width(Ui.VW - 68).left().row();
        guide = Ui.label(theme, "", "dim", null); ask.add(guide).left().padTop(2);
        theme.paper.ink(ask); win.add(ask).growX().row();
        ScrollPane sp = new ScrollPane(cards, theme.skin); sp.setScrollingDisabled(true, false); sp.setFadeScrollBars(false);
        list = win.add(sp).padTop(10); win.row();
        hint = Ui.button(theme, "추천 보기", new Runnable() { public void run() { app.showHint(); } });
        skip = Ui.button(theme, "", "skip", new Runnable() { public void run() {
            if (!skipArmed) { skipArmed = true; skipText(); return; }
            setVisible(false); app.answer(req, -1);
        } });
        Table low = new Table(); low.add(skip).width(170).height(54).left(); low.add().growX(); low.add(hint).width(170).height(54);
        win.add(low).growX().padTop(6).row();
        win.add(mine).growX().row();
        add(win).width(Ui.VW).expand().bottom(); // 엄지가 닿는 아래쪽에
        hand = new HandRow(theme, new HandRow.Listener() {
            @Override public void select(HandRow.Item it) { }
            @Override public void zoom(HandRow.Item it) { app.zoomCard(it.card); }
            @Override public void act(HandRow.Item it) { }
            @Override public void aim(HandRow.Item it) { }
        });
        setVisible(false);
    }

    /** 조작부 안쪽에 한 번 더 파인 칸 */
    private static final Color TRAY = new Color(0, 0, 0, 0.28f);
    /** 지금 고를 카드 묶음의 바탕 (노란 테두리가 비치지 않게 불투명) */
    private static final Color PICK = Color.valueOf("2a1d42");
    private final List<Table> frames = new ArrayList<>();
    /** 추천 카드에 노란 테두리. 받지 않기가 추천이면 그 버튼에 */
    void recommend(int idx) {
        if (idx == -1) skip.setStyle(theme.skin.get("recommended", TextButton.TextButtonStyle.class));
        if (idx < 0 || idx >= frames.size()) return;
        frames.get(idx).setBackground(theme.box(Theme.HIGHLIGHT, null, 15));
    }

    void setHints(int left) { hint.setText("추천 보기 (" + left + "번)"); hint.setDisabled(left <= 0); }

    private void skipText() { skip.setText(req.ask.skipLabel + (skipArmed ? " 확정" : "")); }

    void show(final GdxIo.Request r) {
        req = r; skipArmed = false;
        skip.setVisible(r.ask.skipLabel != null); skip.setStyle(theme.skin.get("skip", TextButton.TextButtonStyle.class));
        if (r.ask.skipLabel != null) skipText();
        // 새 카드를 고를 때는 지금 가진 카드도 같이 (잊기·회수는 후보가 곧 내 카드라 필요 없음)
        mine.clear();
        Snapshot.SpiritView sv = r.snap == null || r.snap.current < 0 || r.snap.current >= r.snap.spirits.size() ? null : r.snap.spirits.get(r.snap.current);
        boolean own = false;
        if (sv != null) for (Snapshot.CardView c : r.ask.cards) {
            for (Snapshot.CardView x : sv.hand) own |= x.id.equals(c.id);
            for (Snapshot.CardView x : sv.discard) own |= x.id.equals(c.id);
        }
        boolean tall = getHeight() > 1080;
        boolean swap = sv != null && r.ask.prompt.contains("시작 카드 바꾸기");
        guide.setText(swap && !own ? "받으면 아래 내 카드 중 1장을 빼요. 안 바꿔도 돼요." : "카드를 누르면 크게 보고 골라요.");
        List<HandRow.Item> have = own || swap ? new ArrayList<HandRow.Item>() : ActionPanel.peekItems(sv);
        if (!have.isEmpty()) {
            float ph = tall ? 150 : 96;
            hand.peek(have, Ui.VW - 44, ph);
            Table clip = new Table(); clip.setClip(true); clip.add(hand).size(Ui.VW - 44, ph); // 내민 부분만 보이게
            mine.add(clip).size(Ui.VW - 44, ph).padTop(8);
        }
        prompt.setText(r.ask.prompt.replaceAll(":\\s*$", ""));
        cards.clear(); frames.clear();
        if (swap) { swap(r, sv, own); setVisible(true); toFront(); return; }
        if (r.ask.cards.size() > 3 && r.ask.cards.get(0).was != null) { branches(r); setVisible(true); toFront(); return; }
        // 2열로 크게. 여섯 장이 넘으면 3열
        int n = r.ask.cards.size(), perRow = n > 6 ? 3 : Math.min(2, n);
        float w = (Ui.VW - 44) / perRow - 10, h;
        if (perRow == 1) w = 260;
        // 손패와 같은 비율로 길게. 네 장까지는 넘기지 않고 다 보이게 줄인다
        float room = Math.max(Ui.VH * 0.72f, getHeight() - 206 - (have.isEmpty() ? 0 : tall ? 158 : 104)); int rows = (n + perRow - 1) / perRow;
        list.maxHeight(room);
        h = Math.max(n > 6 ? 200 : 244, Math.min(w * CardView.TALL, room / Math.min(rows, 2) - 12));
        for (int i = 0; i < n; i++) {
            final int idx = i; final Snapshot.CardView card = r.ask.cards.get(i);
            if (card.was != null) { // 지금 카드 → 바뀐 카드를 한 줄에 하나씩
                Table f = new Table(); f.setBackground(theme.box(TRAY, null, 12)); f.pad(8); f.setTouchable(Touchable.enabled);
                f.add(new CardChange(theme, card.was, card, Ui.VW - 76, 222, false));
                f.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.openPickCard(r, idx); } });
                cards.add(f).width(Ui.VW - 56).padBottom(8).row(); frames.add(f);
                continue;
            }
            CardView cv = new CardView(theme, card, w, h, false, false, null, null);
            cv.setTouchable(Touchable.enabled);
            cv.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.openPickCard(r, idx); } });
            Table f = new Table(); f.add(cv).size(w, h).pad(5);
            cards.add(f); frames.add(f);
            if ((i + 1) % perRow == 0) cards.row();
        }
        setVisible(true);
        toFront();
    }

    /**
     * 시작 카드 바꾸기: 두 단계 모두 위에 받을 카드, 아래에 지금 내 카드를 다 펼쳐 무엇과 바꾸는지 보이게.
     * 견주는 화면이라 두 묶음의 카드는 높이와 글 크기를 같게, 폭도 비슷하게 두고, 묶음은 제목과 테두리로 가른다.
     */
    private void swap(final GdxIo.Request r, Snapshot.SpiritView sv, boolean dropping) {
        List<Snapshot.CardView> top = new ArrayList<>(), low = new ArrayList<>();
        if (dropping) { low.addAll(r.ask.cards); for (Snapshot.CardView c : sv.hand) { boolean in = false; for (Snapshot.CardView x : r.ask.cards) in |= x.id.equals(c.id); if (!in) top.add(c); } }
        else { top.addAll(r.ask.cards); low.addAll(sv.hand); }
        float all = Ui.VW - 44, room = Math.max(Ui.VH * 0.72f, getHeight() - 206);
        int per = low.size() > 4 ? 3 : 2, wide = Math.max(per, Math.min(3, top.size())), rows = (top.size() + 2) / 3 + (low.size() + per - 1) / per;
        float w = (all - 12) / wide - 8, lw = Math.min((all - 12) / per - 8, w * 1.2f), h = Math.max(216, Math.min(w * 1.8f, (room - 88) / Math.min(rows, 3) - 8));
        list.maxHeight(room);
        group("받을 카드", dropping ? "" : "하나를 고르세요", top, 3, w, h, dropping ? null : r).padBottom(8).row();
        group("지금 내 카드", dropping ? "뺄 카드를 누르세요" : "", low, per, lw, h, dropping ? r : null).row();
    }
    /** 제목이 붙은 카드 묶음. pick 이 있으면 고를 카드 */
    private Cell<Table> group(String title, String todo, List<Snapshot.CardView> cs, int per, float w, float h, GdxIo.Request pick) {
        Table g = new Table(), head = new Table(); g.setBackground(pick == null ? theme.box(TRAY, null, 12) : theme.box(PICK, Theme.HIGHLIGHT, 12, 2)); g.pad(2, 6, 4, 6);
        head.add(Ui.label(theme, title, "defaultBold", pick == null ? Theme.TEXT_DIM : Theme.HIGHLIGHT)).padRight(10);
        head.add(Ui.label(theme, todo, "smallBold", null)).expandX().left();
        g.add(head).growX().padLeft(4).row();
        grid(cs, per, w, h, 4, pick, g);
        return cards.add(g).width(Ui.VW - 44);
    }
    /** 시작할 때 대표 카드의 갈래 고르기: 카드마다 한 줄에 원래 카드와 두 갈래. 넘기지 않고 다 보이게 */
    private void branches(final GdxIo.Request r) {
        guide.setText("갈래 하나로 바꾸고 시작해요. 카드를 누르면 크게 보여요.");
        float all = Ui.VW - 44, room = Math.max(Ui.VH * 0.72f, getHeight() - 310), w = (all - 24) / 3 - 8; list.maxHeight(room);
        Map<String, Table> rows = new LinkedHashMap<>(); int kinds = 0; String seen = ""; for (Snapshot.CardView c : r.ask.cards) if (!c.was.id.equals(seen)) { seen = c.was.id; kinds++; }
        float h = Math.max(200, Math.min(w * CardView.TALL, room / kinds - 62));
        for (int i = 0; i < r.ask.cards.size(); i++) {
            final int idx = i; final Snapshot.CardView card = r.ask.cards.get(i); Table g = rows.get(card.was.id);
            if (g == null) {
                rows.put(card.was.id, g = new Table()); g.setBackground(theme.box(TRAY, null, 12)); g.pad(4, 6, 6, 6);
                g.add(Ui.label(theme, "지금 카드", "smallBold", Theme.TEXT_DIM)); g.add(Ui.label(theme, "갈래", "smallBold", Theme.HIGHLIGHT)).colspan(2).row();
                final Snapshot.CardView was = card.was; CardView old = new CardView(theme, was, w, h, false, false, null, null); old.setTouchable(Touchable.enabled); old.getColor().a = 0.6f;
                old.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.zoomCard(was); } });
                g.add(old).size(w, h).pad(4); cards.add(g).width(all).padBottom(6).row();
            }
            CardView cv = new CardView(theme, card, w, h, false, false, null, null); cv.setTouchable(Touchable.enabled);
            cv.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.openPickCard(r, idx); } });
            Table f = new Table(); f.add(cv).size(w, h).pad(4); g.add(f); frames.add(f);
        }
    }
    /** 카드 여러 장. pick 이 있으면 고를 카드, 없으면 크게 보기만 */
    private void grid(List<Snapshot.CardView> cs, int per, float w, float h, float pad, final GdxIo.Request pick, Table to) {
        Table g = new Table();
        for (int i = 0; i < cs.size(); i++) {
            final int idx = i; final Snapshot.CardView card = cs.get(i);
            CardView cv = new CardView(theme, card, w, h, false, false, null, null, Float.MAX_VALUE, true); cv.setTouchable(Touchable.enabled);
            cv.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (pick != null) app.openPickCard(pick, idx); else app.zoomCard(card); } });
            Table f = new Table(); f.add(cv).size(w, h).pad(pad); g.add(f); if (pick != null) frames.add(f);
            if ((i + 1) % per == 0) g.row();
        }
        to.add(g).row();
    }
}
