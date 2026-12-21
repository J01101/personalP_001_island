package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Game;
import island.engine.Io;

/**
 * 질문 칸: 지도 아래쪽 위에 겹쳐 뜨는 '선택 창'. 화면 높이를 따로 차지하지 않아 지도가 넓다.
 *  - 지도·카드에서 직접 고르는 질문(땅, 카드 내기, 해결 순서, 카드 뽑기): 한 줄 안내 띠만 (+건너뛰기 버튼)
 *  - 목록에서 고르는 질문(성장, 트랙, 피해 나누기, 이벤트 선택 등): 아래에서 올라오는 선택 창.
 *    머리줄을 누르면 접혀서 지도를 볼 수 있고, 다시 누르면 펼쳐진다.
 *  - 진행 글은 따로 보여 주지 않는다 (지도 연출·결과 창·설정 > 게임 기록). 가장 최근 한 줄만 흐리게.
 */
class PromptPanel extends Table {
    private final Theme theme; private final IslandApp app; private final Ui.Layout lay;
    private final Label prompt, last, hint, toggle;
    private final ScrollPane optionScroll;
    private final Cell<Stack> optionCell;
    private final Label moreDown, moreUp;
    private final Table options = new Table(), head = new Table();
    private final com.badlogic.gdx.scenes.scene2d.ui.Image glow;
    private final List<TextButton> buttons = new ArrayList<>();
    private GdxIo.Request req;
    private boolean listMode, collapsed;
    /** 선택 창이 덮을 수 있는 최대 높이 (지도 높이의 비율) */
    private static final float MAX_FRAC = 0.62f;

    PromptPanel(Theme theme, IslandApp app, Ui.Layout lay) {
        this.theme = theme; this.app = app; this.lay = lay;
        setBackground(theme.tint(new Color(Theme.PANEL.r, Theme.PANEL.g, Theme.PANEL.b, 0.94f)));
        setTouchable(Touchable.enabled); // 창 안을 눌러도 지도로 새지 않게
        pad(4, 8, 6, 8).top();
        // 머리줄: 질문 + 접기/펼치기
        prompt = Ui.wrap(theme, "", "default", Theme.HIGHLIGHT);
        toggle = Ui.label(theme, "", "small", Theme.TEXT_DIM);
        head.add(prompt).growX().left();
        head.add(toggle).right().top().padLeft(6);
        head.setTouchable(Touchable.enabled);
        head.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (listMode) setCollapsed(!collapsed); } });
        glow = new com.badlogic.gdx.scenes.scene2d.ui.Image(theme.tint(Color.WHITE));
        glow.setColor(1f, 0.85f, 0.29f, 0f); glow.setTouchable(Touchable.disabled);
        Stack hs = new Stack(); hs.add(glow); hs.add(head);
        add(hs).width(Ui.CW).row();
        last = Ui.label(theme, "", "small", Theme.TEXT_DIM);
        last.setEllipsis(true);
        add(last).width(Ui.CW).left().row();
        options.top();
        optionScroll = new ScrollPane(options, theme.skin, "bar");
        optionScroll.setFadeScrollBars(false);
        optionScroll.setScrollingDisabled(true, false);
        moreDown = more("▼ 아래에 선택지가 더 있어요 (끌어서 보기)");
        moreUp = more("▲ 위에 선택지가 더 있어요");
        Table marks = new Table(); marks.setTouchable(Touchable.disabled);
        marks.add(moreUp).top().expandY().growX().padRight(14).row();
        marks.add(moreDown).bottom().expandY().growX().padRight(14);
        Stack st = new Stack(); st.add(optionScroll); st.add(marks);
        optionCell = add(st).width(Ui.CW).height(0).padTop(4);
        optionCell.row();
        hint = Ui.wrap(theme, "", "small", Theme.HIGHLIGHT);
        add(hint).width(Ui.CW).row();
        setVisible(false);
    }

    private Label more(String text) {
        Label.LabelStyle st = new Label.LabelStyle(theme.small, Theme.BG);
        st.background = theme.tint(new Color(1f, 0.85f, 0.29f, 0.92f));
        Label l = new Label(text, st);
        l.setAlignment(Align.center);
        return l;
    }

    @Override public void act(float delta) {
        super.act(delta);
        boolean over = optionScroll.isScrollY() && optionScroll.getMaxY() > 2 && !collapsed;
        moreDown.setVisible(over && optionScroll.getVisualScrollY() < optionScroll.getMaxY() - 2);
        moreUp.setVisible(over && optionScroll.getVisualScrollY() > 2);
    }

    /** 선택지 글. 땅 고르기는 지도에 다 보이므로 땅 이름만. */
    static String optionText(Io.Ask a, int i) {
        if (Io.KIND_LAND.equals(a.kind) && a.names != null && i < a.names.size())
            return a.names.get(i) + (a.previews != null && i < a.previews.size() ? "\n    " + a.previews.get(i) : "");
        return Ui.noAdj(a.labels.get(i));
    }

    /** 가장 최근 진행 글 한 줄 (비었으면 "") */
    private static String lastLine(String recent) {
        if (recent == null) return "";
        String[] ls = recent.split("\n");
        for (int i = ls.length - 1; i >= 0; i--) { String t = ls[i].trim(); if (!t.isEmpty() && !t.startsWith("[튜토리얼]") && !t.startsWith("==") && !t.startsWith("--")) return t; }
        return "";
    }

    void show(final GdxIo.Request r) {
        req = r;
        setVisible(true);
        boolean direct = !r.pause && (Io.KIND_LAND.equals(r.ask.kind) && r.ask.keys != null || Io.KIND_ORDER.equals(r.ask.kind) && r.ask.cards != null
                || Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null || Io.KIND_DONE.equals(r.ask.kind));
        listMode = !direct && !r.pause;
        collapsed = false;
        String np = r.pause ? "읽은 뒤 계속하세요" : r.ask.prompt;
        if (!r.pause) flash(); // 새 할 일: 띠를 번쩍여 놓치지 않게
        prompt.setText(np);
        String ll = r.pause ? "" : lastLine(r.recent);
        last.setText(ll);
        last.setVisible(!ll.isEmpty());
        getCell(last).height(ll.isEmpty() ? 0 : last.getPrefHeight());
        hint.setText("");
        options.clear(); buttons.clear();
        if (r.ask.skipLabel != null) addOption(-1, "0) " + r.ask.skipLabel, "skip");
        if (r.pause) {
            addOption(0, "계속", "choice");
        } else if (Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null) {
            options.add(Ui.button(theme, "카드 보기 창 다시 열기", "choice", new Runnable() { public void run() { app.openPick(); } })).growX().padBottom(4).row();
        } else if (Io.KIND_DONE.equals(r.ask.kind)) {
            TextButton b = Ui.button(theme, "턴 넘기기  ▶", "recommended", new Runnable() { public void run() { app.answer(req, 0); } });
            options.add(b).growX().height(48).padBottom(2).row();
            buttons.add(b);
            options.add(Ui.label(theme, r.ask.labels.size() > 1 ? "낸 카드를 누르면 취소할 수 있어요" : "다시 고르려면 되돌리기", "small", Theme.TEXT_DIM)).left().row();
        } else if (Io.KIND_CARD.equals(r.ask.kind)) {
            int playable = 0; for (String id : r.ask.ids) if (!id.startsWith(Game.CANCEL)) playable++;
            options.add(guide("손패에서 밝은 카드를 누르세요 (" + playable + "장 가능)")).growX().row();
        } else if (direct && Io.KIND_ORDER.equals(r.ask.kind)) {
            options.add(guide("아래에서 해결할 능력을 누르세요 (" + r.ask.cards.size() + "개 남음)")).growX().row();
        } else if (direct && Io.KIND_LAND.equals(r.ask.kind)) {
            options.add(guide("지도에서 깜빡이는 땅을 누르세요 (" + r.ask.keys.size() + "곳)")).growX().row();
        } else {
            if (Io.KIND_TRACK.equals(r.ask.kind))
                options.add(guide("아래 트랙의 깜빡이는 칸을 눌러도 됩니다")).growX().padBottom(4).row();
            boolean growth = Io.KIND_GROWTH.equals(r.ask.kind) || Io.KIND_TRACK.equals(r.ask.kind);
            int sp = r.snap != null ? Math.max(0, r.snap.current) : 0;
            for (int i = 0; i < r.ask.labels.size(); i++) {
                if (growth) addIconOption(i, String.valueOf(r.ask.key(i)), optionText(r.ask, i), sp);
                else addOption(i, r.ask.key(i) + ") " + optionText(r.ask, i), "choice");
            }
        }
        relayout();
        optionScroll.setScrollPercentY(0);
    }

    /** 새 질문이 오면 머리줄을 노랗게 번쩍였다가 돌아온다 (연속된 같은 종류 질문도 바뀐 걸 알게) */
    private void flash() {
        glow.clearActions();
        glow.setColor(1f, 0.85f, 0.29f, 0.55f);
        glow.addAction(com.badlogic.gdx.scenes.scene2d.actions.Actions.sequence(
                com.badlogic.gdx.scenes.scene2d.actions.Actions.color(new Color(1f, 0.85f, 0.29f, 0.15f), 0.25f),
                com.badlogic.gdx.scenes.scene2d.actions.Actions.color(new Color(1f, 0.85f, 0.29f, 0.5f), 0.25f),
                com.badlogic.gdx.scenes.scene2d.actions.Actions.color(new Color(1f, 0.85f, 0.29f, 0f), 0.6f)));
    }

    /** 선택지 칸 높이: 내용만큼, 단 지도 높이의 MAX_FRAC 까지 (넘치면 스크롤) */
    private void relayout() {
        options.invalidate(); options.layout();
        float want = collapsed ? 0 : options.getPrefHeight();
        float mapH = getParent() != null && getParent().getHeight() > 0 ? getParent().getHeight() : 600;
        float other = head.getPrefHeight() + (last.isVisible() ? last.getPrefHeight() : 0) + hint.getPrefHeight() + 24;
        float max = Math.max(60, mapH * MAX_FRAC - other);
        optionCell.height(Math.min(want, max));
        toggle.setText(listMode ? (collapsed ? "▲ 펼치기" : "▼ 지도 보기") : "");
        invalidateHierarchy();
        optionScroll.layout();
    }

    private void setCollapsed(boolean c) { collapsed = c; relayout(); }

    /** 직접 고르기 안내 한 줄 (밝은 글자, 테두리 칸) */
    private Table guide(String text) {
        Table t = new Table();
        t.setBackground(theme.tint(new Color(1f, 0.85f, 0.29f, 0.16f)));
        t.add(Ui.wrap(theme, text, "default", Theme.HIGHLIGHT)).growX().pad(6, 10, 6, 10);
        return t;
    }

    private void addOption(final int idx, String text, String style) {
        TextButton b = Ui.button(theme, text, style, new Runnable() { public void run() {
            if (idx >= 0 && Io.KIND_LAND.equals(req.ask.kind) && req.ask.keys != null) app.pickLand(req.ask.keys.get(idx));
            else app.answer(req, idx);
        } });
        b.getLabel().setWrap(true);
        b.getLabel().setAlignment(Align.left);
        b.getLabelCell().growX().pad(5, 8, 5, 8);
        options.add(b).growX().padBottom(4).row();
        buttons.add(b);
    }

    /** 성장 선택지: 동작마다 그림 + 짧은 글 (예: [회수 그림] 카드 전부 회수  [카드 그림] 새 카드) */
    private void addIconOption(final int idx, String key, String text, int spirit) {
        TextButton b = Ui.button(theme, "", "choice", new Runnable() { public void run() { app.answer(req, idx); } });
        b.clearChildren();
        Table c = new Table(); c.left();
        c.add(Ui.label(theme, key, "small", Theme.TEXT_DIM)).width(16).left().top().padTop(4);
        Table parts = new Table(); parts.left();
        String[] ps = text.split(", ");
        for (int k = 0; k < ps.length; k++) {
            String t = ps[k].trim();
            String img = t.contains("회수") ? "act_reclaim" : t.contains("카드") || t.contains("능력") ? "act_card"
                    : t.startsWith("꿈조각") ? "presence_" + Math.min(2, spirit) : t.startsWith("에너지") ? "act_energy" : null;
            Table pill = new Table();
            pill.setBackground(theme.tint(new Color(0, 0, 0, 0.28f)));
            com.badlogic.gdx.graphics.g2d.TextureRegion r = img != null ? theme.image(img) : null;
            if (r != null) pill.add(new com.badlogic.gdx.scenes.scene2d.ui.Image(r)).size(24).padLeft(4);
            pill.add(Ui.label(theme, t.replace("꿈조각 놓기", "꿈조각").replace("(범위 ", " 범위 ").replace(")", ""), "default", null)).pad(3, 5, 3, 8);
            parts.add(pill).left().padRight(6).padBottom(3);
            if (k % 2 == 1) parts.row();
        }
        c.add(parts).growX().left();
        b.add(c).growX().pad(4, 8, 4, 6);
        options.add(b).growX().padBottom(4).row();
        buttons.add(b);
    }

    /** 게임이 계산 중일 때: 버튼을 잠그고 창을 숨긴다 (연출이 지도를 가리지 않게) */
    void disable() { for (TextButton b : buttons) b.setDisabled(true); setVisible(false); }

    /** 추천 표시: b = 추천 선택지(건너뛰기 -1) */
    void showHint(int b, String text) {
        GdxIo.Request r = req;
        if (r == null) return;
        if (collapsed) setCollapsed(false);
        int btn = Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_PICK.equals(r.ask.kind) || Io.KIND_ORDER.equals(r.ask.kind)
                || Io.KIND_LAND.equals(r.ask.kind) && r.ask.keys != null ? (b == -1 ? 0 : -1) : (r.ask.skipLabel != null ? b + 1 : b);
        if (btn >= 0 && btn < buttons.size()) {
            TextButton tb = buttons.get(btn);
            tb.setStyle(theme.skin.get("recommended", TextButton.TextButtonStyle.class));
            optionScroll.scrollTo(tb.getX(), tb.getY(), tb.getWidth(), tb.getHeight());
        }
        hint.setText(text == null ? "" : text);
        relayout();
    }
}
