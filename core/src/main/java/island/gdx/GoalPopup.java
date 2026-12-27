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
        win.setBackground(theme.box(Theme.POPUP, Theme.GOLD, 14)); win.pad(18).left();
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
        for (int i = s.terrorLevel - 1; i < 3; i++) {
            boolean now = i == s.terrorLevel - 1;
            row(now ? "지금" : "혼란 카드\n" + s.stageAt[i] + "장부터", goals[i], now ? s.winLeft + "개 남음" : "지금 땅에 " + s.stageGoal[i] + "개", now);
        }
        if (s.runRounds == 0) row("혼란 카드\n모두 모음", "바로 승리", s.terrorLeft + "장 남음", false);
        if (s.holdRounds > 0) row("버티기", s.holdRounds + "라운드까지 버티면 승리", "지금 " + s.round + "라운드", false);
        line("혼란 " + s.fearCap + "칸이 차면 혼란 카드 1장 (모은 카드 " + s.terrorEarned + "장)" + (s.runRounds > 0 ? ". 회차 내내 이어져요" : ""));
        if (s.runRounds > 0) {
            if (s.lake != null) { // 거울 호수
                if (s.lake.roads != null && s.runCross >= 0) {
                    line("위는 " + s.lake.front + "를 되찾는 조건이에요. 되찾아야 다음 지역으로 가요 (지금 " + s.lake.round + "라운드째)");
                } else if (s.runCross >= 0) line("위는 " + s.lake.front + "를 되찾는 조건이에요. 되찾거나 " + s.lake.rounds + "라운드가 지나면 다음 지역이 열려요 (지금 " + s.lake.round + "라운드째)");
                else if (s.lake.roads != null) line("위 조건을 채우면 완주예요 (지금 " + s.lake.round + "라운드째)");
                else line("못 이겨도 " + s.lake.rounds + "라운드를 버티면 완주예요. 끝날 때 침식Ⅱ·Ⅲ이 남은 땅마다 얼룩 1 (지금 " + s.runUncleared + "곳)");
            } else line("못 이겨도 " + s.runRounds + "라운드를 버티면 " + (s.runCross >= 0 ? "이 지역을 지나요. 남은 침식Ⅱ·Ⅲ은 다음 지역으로 넘어가요 (지금 " + s.runCross + "개)" : "완주예요. 끝날 때 침식Ⅱ·Ⅲ이 남은 땅마다 얼룩 1 (지금 " + s.runUncleared + "곳)"));
            if (s.lake != null) for (String[] l : s.lake.legacies) line("유산 · " + l[0] + ": " + l[1]);
            if (s.runHeal > 0) line("일찍 이기면 남은 라운드마다 얼룩 " + s.runHeal + "을 치워요");
            line("얼룩 " + s.blightCap + "칸이 차고 더 생기면 회차 끝");
        } else line(s.blightFlipped ? "바랜 얼룩 " + s.blightCap + "칸이 차고 더 생기면 패배" : "얼룩 " + s.blightCap + "칸이 차고 더 생기면 나라가 바래요");
        win.add(Ui.label(theme, "화면을 누르면 닫혀요", "dim", null)).right().padTop(10);
        setVisible(true); toFront();
    }

    private void row(String when, String goal, String left, boolean now) {
        Table t = new Table(); t.setBackground(theme.box(now ? Theme.SELECTED : Theme.PANEL_LIGHT, now ? Theme.HIGHLIGHT : null, 10, 2)); t.pad(10, 14, 10, 14);
        t.add(Ui.label(theme, when, "small", now ? Theme.HIGHLIGHT : Theme.FEAR)).width(96).left();
        Table r = new Table();
        r.add(Ui.label(theme, goal, "default", null)).left().row();
        r.add(Ui.label(theme, left, "small", Theme.TEXT_DIM)).left();
        t.add(r).growX().left(); r.left();
        win.add(t).width(W - 36).padBottom(8).row();
    }
    private void line(String t) { win.add(Ui.wrap(theme, t, "small", null)).width(W - 36).left().padTop(4).row(); }
}
