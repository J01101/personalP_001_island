package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Snapshot;

/** 위쪽 상태 바를 누르면 뜨는 "이기는 방법" 창: 혼란 단계마다 없애야 할 것. 아무 곳이나 누르면 닫힌다. */
class GoalPopup extends Table {
    private static final float W = Ui.VW - 30;
    private final Theme theme; private final Table win = new Table();

    GoalPopup(Theme theme) {
        this.theme = theme;
        setFillParent(true); setTouchable(Touchable.enabled); top();
        setBackground(theme.tint(new Color(0.03f, 0.015f, 0.06f, 0.72f)));
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { setVisible(false); } });
        win.setBackground(theme.paper.page(2)); win.pad(18).left();
        add(win).width(W).padTop(TopBar.H + 10);
        setVisible(false);
    }

    void show(Snapshot s) {
        win.clearChildren();
        Table head = new Table();
        head.add(Ui.label(theme, "이기는 방법", "headBig", null)).expandX().left();
        head.add(Ui.close(theme, new Runnable() { public void run() { setVisible(false); } })).size(Ui.CLOSE);
        win.add(head).growX().padBottom(8).row();
        String[] goals = {"침식을 모두 없애기", "침식Ⅱ·Ⅲ만 없애기", "침식Ⅲ만 없애기"};
        if (s.goalFixed) row("지금", goals[0], s.winLeft + "개 남음 · 혼란 단계가 올라도 그대로", true);
        else for (int i = s.terrorLevel - 1; i < 3; i++) {
            boolean now = i == s.terrorLevel - 1;
            row(now ? "지금" : "혼란 카드\n" + s.stageAt[i] + "장부터", goals[i], now ? s.winLeft + "개 남음" : "지금 땅에 " + s.stageGoal[i] + "개", now);
        }
        if (s.route == null) row("혼란 카드\n모두 모음", "바로 승리", s.terrorLeft + "장 남음", false);
        if (s.holdRounds > 0) row("버티기", s.holdRounds + "라운드까지 버티면 승리", "지금 " + s.round + "라운드", false);
        row("지는 조건", s.route != null || s.blightFlipped ? "얼룩이 " + s.blightCap + "칸을 넘기" : "얼룩 카드가 뒤집힌 뒤 얼룩이 다 차기", "지금 " + (s.blightCap - s.blightPool) + "칸", false);
        line("혼란 " + s.fearCap + "칸마다 혼란 카드 1장. 지금 " + s.terrorEarned + "장 모았어요");
        if (s.route != null) for (String[] l : s.route.legacies) line("유산 · " + l[0] + ": " + l[1]);
        theme.paper.ink(win);
        setVisible(true); toFront();
    }

    private void row(String when, String goal, String left, boolean now) {
        Table t = new Table(); t.setBackground(now ? theme.paper.note() : theme.paper.slip()); t.pad(10, 14, 10, 14);
        t.add(Ui.label(theme, when, "small", now ? Theme.HIGHLIGHT : when.startsWith("지는") ? Paper.ALARM : Theme.FEAR)).width(96).left();
        Table r = new Table();
        r.add(Ui.label(theme, goal, "default", null)).left().row();
        r.add(Ui.label(theme, left, "small", Theme.TEXT_DIM)).left();
        t.add(r).growX().left(); r.left();
        win.add(t).width(W - 36).padBottom(8).row();
    }
    private void line(String t) { win.add(Ui.wrap(theme, t, "small", null)).width(W - 36).left().padTop(4).row(); }
}
