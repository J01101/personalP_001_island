package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/** 카드 고르기 창 (새 능력 획득 / 회수 / 잊기): 카드 그림을 나란히 보여 준다. */
class PickPanel extends Table {
    private final Theme theme; private final IslandApp app;
    private final Label prompt;
    private final Table cards = new Table();

    PickPanel(Theme theme, final IslandApp app) {
        this.theme = theme; this.app = app;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.6f)));
        setTouchable(Touchable.enabled);
        Table win = new Table();
        win.setBackground(theme.tint(Theme.PANEL_LIGHT));
        win.pad(10);
        prompt = Ui.wrap(theme, "", "default", Theme.HIGHLIGHT);
        win.add(prompt).width(Ui.VW - 44).left().row();
        win.add(Ui.label(theme, "카드를 누르면 크게 보고 고를 수 있습니다.", "dim", null)).left().padTop(2).row();
        win.add(cards).padTop(10).row();
        win.add(Ui.button(theme, "추천 보기", new Runnable() { public void run() { app.showHint(); } })).width(160).height(42).right().padTop(6).row();
        add(win).width(Ui.VW - 20);
        setVisible(false);
    }

    private final java.util.List<CardView> views = new java.util.ArrayList<>();
    /** 추천 카드에 노란 테두리 */
    void recommend(int idx) {
        if (idx < 0 || idx >= views.size()) return;
        CardView v = views.get(idx); v.setBackground(theme.tint(Theme.HIGHLIGHT)); v.pad(3);
    }

    void show(final GdxIo.Request r) {
        prompt.setText(r.ask.prompt);
        cards.clear(); views.clear();
        int n = r.ask.cards.size(), perRow = Math.min(4, n);
        float w = Math.min(CardView.W, (Ui.VW - 50 - 6 * perRow) / perRow), h = w * CardView.H / CardView.W;
        for (int i = 0; i < n; i++) {
            final int idx = i;
            CardView cv = new CardView(theme, r.ask.cards.get(i), true, false, false);
            cv.setTouchable(Touchable.enabled);
            cv.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.openPickCard(r, idx, null); } });
            cards.add(cv).size(w, h).pad(3); views.add(cv);
            if ((i + 1) % perRow == 0) cards.row();
        }
        setVisible(true);
        toFront();
    }
}
