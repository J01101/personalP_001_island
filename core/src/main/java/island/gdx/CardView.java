package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 카드 한 장 (종이 바탕).
 *  - 간단히(손패에서 고른 카드, 카드 고르기 창): 비용, 속도, 이름, 핵심 효과(한 줄에 하나), 원소, 범위·대상
 *  - 자세히(크게 보기): 효과 전문, 원소 조건까지
 */
class CardView extends Table {
    final Snapshot.CardView card;
    private final Theme theme;

    static Color speedColor(Snapshot.CardView c) { return c.fast ? Theme.CARD_FAST : Theme.CARD_SLOW; }
    static String costText(Snapshot.CardView c) { return c.cost < 0 ? "선" : String.valueOf(c.cost); }
    /** 비용 동그라미 */
    static Table cost(Theme theme, Snapshot.CardView c, int size) {
        Table t = new Table(); t.setBackground(theme.box(speedColor(c), null, size / 2));
        Label l = Ui.label(theme, costText(c), size >= 40 ? "head" : "default", Theme.PAPER); l.setAlignment(Align.center);
        t.add(l).size(size); return t;
    }

    /** w, h: 놓일 크기 (글이 넘치지 않게 맞추는 데 씀). mark: 오른쪽 위 꼬리표 (null 가능) */
    CardView(Theme theme, Snapshot.CardView card, float w, float h, boolean highlight, boolean detail, String mark, Color markColor) {
        this.card = card; this.theme = theme;
        setBackground(theme.box(Theme.PAPER, highlight ? Theme.HIGHLIGHT : Theme.GOLD, 12, highlight ? 4 : 2));
        float pad = detail ? 18 : 12, tw = w - pad * 2;
        pad(pad).top().left();

        Table head = new Table();
        head.add(cost(theme, card, detail ? 44 : 36)).size(detail ? 44 : 36).left();
        head.add(Ui.label(theme, card.fast ? "빠름" : "느림", "default", speedColor(card))).left().padLeft(8);
        head.add().expandX();
        if (mark != null) head.add(Ui.chip(theme, mark, markColor, Color.WHITE)).right();
        add(head).growX().row();

        Label name = Ui.label(theme, card.name, detail ? "headBig" : "head", Theme.INK);
        name.setWrap(true); name.setAlignment(Align.left);
        add(name).width(tw).left().padTop(detail ? 10 : 6).row();
        Table line = new Table(); line.setBackground(theme.tint(new Color(0.42f, 0.33f, 0.28f, 0.45f)));
        add(line).growX().height(1.5f).padTop(5).padBottom(5).row();

        String el = card.cost < 0 && card.elements.isEmpty() ? "선천 능력" : card.elements.replace(" ", " · ");
        String range = card.range == null || card.range.isEmpty() ? "" : detail ? card.range + " · 대상: " + card.targetLong
                : card.range.equals("수호자 대상") ? card.range : card.range + " · " + card.target;
        Color brown = Color.valueOf("7a4f10");
        if (detail) {
            add(ink(card.text, "default", Theme.INK)).width(tw).left().row();
            if (card.conds != null) for (String c : card.conds) add(ink("★ " + c, "default", brown)).width(tw).left().padTop(6).row();
        } else {
            // 남는 높이에 맞춰 한 줄로 잇기 → 작은 → 아주 작은 글꼴, 그래도 넘치면 뒤 줄을 "…" 로 (전문은 한 번 더 누르면)
            float used = 36 + 6 + height(theme.head, card.name, tw) + 12 + (el.isEmpty() ? 0 : height(theme.small, el, tw)) + (range.isEmpty() ? 0 : height(theme.small, range, tw)) + 6;
            float left = h - pad * 2 - used;
            String body = card.brief == null || card.brief.isEmpty() ? card.text : card.brief;
            if (card.conds != null) for (String c : card.conds) body += "\n★" + c;
            String style = "default"; BitmapFont f = theme.normal;
            if (height(f, body, tw) > left) body = body.replace("\n★", "\u0001").replace("\n거점", "\u0002").replace("\n또는", " 또는").replace("\n", ", ").replace("\u0001", "\n★").replace("\u0002", "\n거점"); // 짧은 효과는 한 줄로 잇기
            if (height(f, body, tw) > left) { style = "small"; f = theme.small; }
            if (height(f, body, tw) > left) { style = "tiny"; f = theme.tiny; }
            String[] ls = body.split("\n");
            for (int keep = ls.length - 1; keep >= 1 && height(f, body, tw) > left; keep--) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < keep; i++) sb.append(ls[i]).append('\n');
                body = sb.append("…").toString();
            }
            add(ink(body, style, Theme.INK)).width(tw).left().row();
        }
        add().expandY().row();
        if (!el.isEmpty()) add(ink(el, "small", brown)).width(tw).left().row();
        if (!range.isEmpty()) add(ink(range, "small", Theme.INK_DIM)).width(tw).left().row();
    }

    private Label ink(String t, String style, Color c) {
        Label l = Ui.label(theme, t, style, c); l.setWrap(true); l.setAlignment(Align.topLeft); return l;
    }

    /** 줄바꿈했을 때 라벨 높이 */
    static float height(BitmapFont f, String t, float w) {
        GlyphLayout g = new GlyphLayout(f, t, Color.WHITE, w, Align.left, true);
        return g.height - f.getCapHeight() + f.getLineHeight();
    }
}
