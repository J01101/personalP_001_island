package island.gdx;

import java.util.ArrayList;
import java.util.List;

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
    private final Cell<ScrollPane> list;

    PickPanel(Theme theme, final IslandApp app) {
        this.theme = theme; this.app = app;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.6f)));
        setTouchable(Touchable.enabled);
        Table win = new Table();
        win.setBackground(theme.box(Theme.PANEL_LIGHT, Theme.GOLD, 14));
        win.pad(10, 10, 4, 10);
        prompt = Ui.wrap(theme, "", "default", Theme.HIGHLIGHT);
        win.add(prompt).width(Ui.VW - 44).left().row();
        win.add(Ui.label(theme, "카드를 누르면 크게 보고 골라요.", "dim", null)).left().padTop(2).row();
        ScrollPane sp = new ScrollPane(cards, theme.skin); sp.setScrollingDisabled(true, false); sp.setFadeScrollBars(false);
        list = win.add(sp).padTop(10); win.row();
        hint = Ui.button(theme, "추천 보기", new Runnable() { public void run() { app.showHint(); } });
        skip = Ui.button(theme, "", "skip", new Runnable() { public void run() {
            if (!skipArmed) { skipArmed = true; skipText(); return; }
            setVisible(false); app.answer(req, -1);
        } });
        Table low = new Table(); low.add(skip).width(170).height(48).left(); low.add().growX(); low.add(hint).width(170).height(48);
        win.add(low).growX().padTop(6).row();
        win.add(mine).growX().row();
        add(win).width(Ui.VW - 16).expand().bottom(); // 엄지가 닿는 아래쪽에
        hand = new HandRow(theme, new HandRow.Listener() {
            @Override public void select(HandRow.Item it) { }
            @Override public void zoom(HandRow.Item it) { app.zoomCard(it.card); }
            @Override public void act(HandRow.Item it) { }
            @Override public void aim(HandRow.Item it) { }
        });
        setVisible(false);
    }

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
        List<HandRow.Item> have = own ? new ArrayList<HandRow.Item>() : ActionPanel.peekItems(sv);
        if (!have.isEmpty()) {
            float ph = tall ? 150 : 96;
            hand.peek(have, Ui.VW - 44, ph);
            Table clip = new Table(); clip.setClip(true); clip.add(hand).size(Ui.VW - 44, ph); // 내민 부분만 보이게
            mine.add(clip).size(Ui.VW - 44, ph).padTop(8);
        }
        prompt.setText(r.ask.prompt.replaceAll(":\\s*$", ""));
        cards.clear(); frames.clear();
        // 2열로 크게. 여섯 장이 넘으면 3열
        int n = r.ask.cards.size(), perRow = n > 6 ? 3 : Math.min(2, n);
        float w = (Ui.VW - 44) / perRow - 10, h;
        if (perRow == 1) w = 260;
        // 손패와 같은 비율로 길게. 네 장까지는 넘기지 않고 다 보이게 줄인다
        float room = Math.max(Ui.VH * 0.72f, getHeight() - 170 - (have.isEmpty() ? 0 : tall ? 158 : 104)); int rows = (n + perRow - 1) / perRow;
        list.maxHeight(room);
        h = Math.max(n > 6 ? 200 : 244, Math.min(w * CardView.TALL, room / Math.min(rows, 2) - 12));
        for (int i = 0; i < n; i++) {
            final int idx = i; final Snapshot.CardView card = r.ask.cards.get(i);
            if (card.was != null) { // 지금 카드 → 바뀐 카드를 한 줄에 하나씩
                Table f = new Table(); f.setBackground(theme.box(Theme.PANEL, Theme.LINE, 15)); f.pad(8); f.setTouchable(Touchable.enabled);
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
}
