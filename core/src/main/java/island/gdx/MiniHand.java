package island.gdx;

import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 보기만 하는 작은 카드 줄: 성장·새 카드를 고를 때 지금 가진 카드를 보면서 정하게 한다.
 * 왼쪽부터 손패, 그 뒤에 버린 카드(회수하면 돌아올 카드, 어둡게). 넘치면 옆으로 끌어 보고, 누르면 크게 보기.
 */
final class MiniHand {
    private MiniHand() { }
    private static final float W = 148;

    /** 보여 줄 카드가 없으면 null */
    static ScrollPane of(Theme theme, final IslandApp app, Snapshot.SpiritView sv, float h) {
        if (sv == null || sv.hand.isEmpty() && sv.discard.isEmpty()) return null;
        Table row = new Table(); row.left();
        group(theme, app, row, "손패", sv.hand, false, h);
        group(theme, app, row, "버림", sv.discard, true, h);
        ScrollPane sp = new ScrollPane(row, theme.skin); sp.setScrollingDisabled(false, true); sp.setFadeScrollBars(true); sp.setOverscroll(false, false);
        return sp;
    }

    private static void group(Theme theme, final IslandApp app, Table row, String title, List<Snapshot.CardView> cards, boolean dim, float h) {
        if (cards.isEmpty()) return;
        Label t = Ui.label(theme, title.charAt(0) + "\n" + title.charAt(1), "small", Theme.TEXT_DIM); t.setAlignment(Align.center);
        row.add(t).width(20).padRight(4);
        for (final Snapshot.CardView c : cards) {
            Table v = card(theme, c, h - 6, dim);
            v.setTouchable(Touchable.enabled);
            v.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.zoomCard(c); } });
            row.add(v).size(W, h - 6).padRight(6);
        }
    }

    private static Table card(Theme theme, Snapshot.CardView c, float h, boolean dim) {
        Color edge = CardView.speedColor(c), paper = Theme.PAPER.cpy().lerp(edge, 0.12f);
        if (dim) { edge = Ui.dark(edge, 0.6f); paper = Ui.dark(paper, 0.6f); }
        Table t = new Table(); t.top().left(); t.pad(5, 7, 4, 6);
        t.setBackground(theme.box(paper, edge, 9, 3)); t.setClip(true);
        Table head = new Table(); head.left();
        head.add(CardView.cost(theme, c, 26)).size(26).padRight(6);
        for (String e : c.elements.split(" ")) {
            String name = e.replaceAll("\\d+$", ""); if (name.isEmpty()) continue;
            TextureRegion r = CardView.elementImage(theme, name);
            if (r != null) head.add(new Image(r)).size(18).padRight(3);
        }
        t.add(head).growX().height(26).row();
        float w = W - 13, left = h - 9 - 26;
        Label n = Ui.wrap(theme, c.name, "small", Theme.INK); n.setWidth(w);
        t.add(n).width(w).left().row();
        left -= n.getPrefHeight();
        // 효과는 남는 줄 수만큼. 다 못 보여 주면 "…" (누르면 전문)
        String[] lines = (c.brief == null || c.brief.isEmpty() ? c.text : c.brief).split("\n");
        float line = theme.tiny.getLineHeight(); int fit = Math.min(lines.length, (int) (left / line));
        for (int i = 0; i < fit; i++) {
            Label l = Ui.label(theme, lines[i] + (i == fit - 1 && fit < lines.length ? " …" : ""), "tiny", Theme.INK_DIM); l.setEllipsis(true);
            t.add(l).width(w).height(line).left().row();
        }
        return t;
    }
}
