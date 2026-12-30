package island.gdx;

import java.util.function.Consumer;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Snapshot;

/**
 * 맨 위 목표 종이. 첫 줄: 승리까지 남은 것 · 라운드 / 둘째 줄: 혼란과 얼룩 (그림으로 셈). 오른쪽에 메뉴.
 * 누르면 "이기는 방법" 창(GoalPopup): 승리가 쉬워지기까지 남은 혼란 카드는 거기서 보인다.
 * 앨리스의 다음 행동 책갈피(threat)와 전환점 알림(alert)도 여기서 채우고, 놓는 곳은 지도 위쪽(MapArea).
 */
class TopBar extends Table {
    static final float H = 100;
    private static final float SHEET_W = 466;
    /** 앨리스의 행동 칸을 눌렀을 때 ("explore" / "build" / "ravage") */
    Consumer<String> onTrack;
    final Table threat = new Table(), alert = new Table();
    /** 지도 위쪽에 놓는 묶음: 길 고르기의 지역 룰(늘 보임, 누르면 설명)과 그 아래 알림 */
    final Table notes = new Table(); private final Table rule = new Table(); private final Label ruleLabel; Runnable onRule;
    /** 전환점 알림 글 */
    private String turnMsg = "";
    private final Label goalLabel, roundLabel, fearLabel, blightLabel, alertLabel;
    private final Theme theme;
    private final IconBar fearBar, blightBar;
    private final TrackBox exploreBox, buildBox, ravageBox;
    // 전환점 알림: 직전 상태와 비교해 크게 바뀐 순간에만 한 줄 (그 라운드와 다음 라운드 동안 보임)
    private int prevLevel = -1, prevLeft = -1, prevPool = -1, alertRound = -99; private boolean prevFlipped, alertBlight; private int prevRegion = -1;

    TopBar(Theme theme, Runnable menu) {
        this.theme = theme;
        top().left();
        goalLabel = Ui.label(theme, "", "headBig", Theme.INK); goalLabel.setEllipsis(true);
        roundLabel = Ui.label(theme, "", "tinyBold", Paper.SOFT);
        fearLabel = Ui.label(theme, "혼란", "smallBold", Theme.INK); blightLabel = Ui.label(theme, "얼룩", "smallBold", Theme.INK);
        fearBar = new IconBar(theme, "act_fear", 47); blightBar = new IconBar(theme, "piece_blight", 50);
        // 목표 종이: 얇은 인쇄물 한 장
        Table sheet = new Table(); sheet.setBackground(theme.paper.sheet(Paper.SHEET, 5)); sheet.pad(0, 14, 4, 14);
        Table line = new Table();
        line.add(goalLabel).growX().minWidth(0).left(); line.add(roundLabel).right().padLeft(8);
        sheet.add(line).growX().height(47).row();
        Table thin = new Table(); thin.setBackground(theme.paper.rule()); sheet.add(thin).growX().height(1.2f).row();
        Table g = new Table();
        g.add(fearLabel).padRight(6); g.add(fearBar).growX().height(26).padRight(14); g.add(blightLabel).padRight(6); g.add(blightBar).width(150).height(26);
        sheet.add(g).growX().expandY();
        add(sheet).growX().height(H - 10).pad(10, 10, 0, 0);
        // 메뉴: 누르는 자리는 넓게, 보이는 판지는 작게
        TextButton m = Ui.button(theme, "", menu);
        m.clearChildren(); m.setStyle(new TextButton.TextButtonStyle(null, null, null, theme.small));
        Table board = new Table(); board.setBackground(theme.paper.board());
        for (int i = 0; i < 3; i++) { Table l = new Table(); l.setBackground(theme.tint(Theme.INK)); board.add(l).size(18, 3).pad(1.5f).row(); }
        m.add(board).size(42, 46).expandY().top().padTop(12);
        add(m).width(Ui.VW - SHEET_W - 10).height(H);

        exploreBox = new TrackBox(theme, Paper.TEAL, 76, theme.head);
        buildBox = new TrackBox(theme, Paper.AMBER, 82, theme.head);
        ravageBox = new TrackBox(theme, Paper.RED, 92, theme.headBig);
        threat.top(); // 뒤로 갈수록 급한 일: 책갈피가 넓고 길어진다
        threat.add(exploreBox).width(112).height(76).top(); threat.add().growX();
        threat.add(buildBox).width(150).height(82).top(); threat.add().growX();
        threat.add(ravageBox).width(184).height(92).top();
        trackClick(exploreBox, "explore"); trackClick(buildBox, "build"); trackClick(ravageBox, "ravage");

        alertLabel = Ui.label(theme, "", "smallBold", Theme.INK); alertLabel.setAlignment(com.badlogic.gdx.utils.Align.center);
        alert.setBackground(theme.paper.sheet(Paper.YELLOW, 3));
        alert.setTouchable(Touchable.disabled);
        alert.add(alertLabel).pad(1, 12, 2, 12);
        ruleLabel = Ui.label(theme, "", "tinyBold", Theme.INK); ruleLabel.setAlignment(com.badlogic.gdx.utils.Align.center);
        rule.setBackground(theme.paper.sheet(Paper.LILAC, 8)); rule.add(ruleLabel).pad(1, 14, 2, 14);
        rule.setTouchable(Touchable.enabled);
        rule.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (onRule != null) onRule.run(); } });
        notes.top(); notes.setTouchable(Touchable.childrenOnly);
        resetInfo();
    }

    /** 말풍선이 가리킬 자리: goal, fear, blight, explore, build, ravage */
    Rectangle spot(String what) {
        return Ui.spot("goal".equals(what) ? goalLabel : "fear".equals(what) ? fearBar : "blight".equals(what) ? blightBar : "explore".equals(what) ? exploreBox : "build".equals(what) ? buildBox : ravageBox, 5);
    }

    private void trackClick(TrackBox b, final String kind) {
        b.setTouchable(Touchable.enabled);
        b.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { if (onTrack != null) onTrack.accept(kind); }
        });
    }

    void resetInfo() {
        goalLabel.setText(""); roundLabel.setText(""); fearBar.set(0, 1); fearBar.glow = false;
        blightLabel.setText("얼룩"); blightLabel.setColor(Theme.INK); blightBar.set(0, 1); showAlert(false);
        prevLevel = prevLeft = prevPool = -1; prevFlipped = false; alertRound = -99;
        exploreBox.set("등장", ""); exploreBox.setWarn(false); buildBox.set("강화", ""); ravageBox.set("이번 공격", "");
        threat.setVisible(false);
    }

    private void showAlert(boolean on) { showNotes("", on); }
    private void showNotes(String ruleText, boolean on) {
        notes.clearChildren(); alert.setVisible(on);
        if (!ruleText.isEmpty()) { ruleLabel.setText(ruleText); notes.add(rule).expandX().left().padTop(rule.getPrefWidth() < 300 ? -5 : 5).row(); } // 짧으면 공격 책갈피 왼쪽에
        if (on) notes.add(alert).expandX().left().padTop(6).row();
    }

    /** 승리가 가까울 때 한 줄: 다음 공포 카드로 바로 이기거나, 남은 목표가 2개 이하 */
    static String winPreview(Snapshot s) {
        if (s.route != null && s.winLeft == 0) return null; // 이미 되찾음
        if (s.terrorLevel < 3 && !s.goalFixed) {
            int more = s.stageAt[s.terrorLevel] - s.terrorEarned; // 다음 단계까지 공포 카드
            if (more == 1 && s.stageGoal[s.terrorLevel] == 0)
                return "혼란 " + Math.max(1, s.fearCap - s.fear) + " 더 모으면 바로 " + (s.route != null && !s.route.last ? "되찾음" : "승리") + "! (다음 단계 목표가 이미 0)";
        }
        if (s.winLeft > 0 && s.winLeft <= 2) return (s.route != null && !s.route.last ? "되찾기까지 " : "승리까지 ") + s.winGoal + " " + s.winLeft + "개!";
        return null;
    }

    /** 승리 조건이 라운드 글 옆 자리를 넘으면 한 단계 작은 글꼴로 (끝이 잘리지 않게) */
    private void fitGoal() {
        float room = SHEET_W - 28 - 8 - roundLabel.getPrefWidth(); // 좌우 여백, 사이 간격
        boolean big = new GlyphLayout(theme.headBig, goalLabel.getText()).width <= room;
        goalLabel.setStyle(theme.skin.get(big ? "headBig" : "head", Label.LabelStyle.class));
    }

    private static String slot(String t) { return "-".equals(t) ? "없음" : t; }
    void update(Snapshot s) {
        threat.setVisible(true);
        boolean run = s.route != null, mid = run && !s.route.last; // 길 고르기: 마지막 지역 전에는 승리 대신 다음 칸으로 감
        goalLabel.setText(mid && s.winLeft == 0 ? "지역을 되찾았어요" : s.winGoal.replace("·침식", "·") + " " + s.winLeft + (mid ? "개 없애면 되찾음" : "개 없애면 승리"));
        if (run) roundLabel.setText((s.route.step + 1) + "/" + s.route.count + "칸" + (s.route.moving ? "" : " · " + s.route.round + "라운드"));
        else roundLabel.setText(s.round + (s.holdRounds > 0 ? "/" + s.holdRounds : "") + "라운드");
        fearBar.set(s.fear, s.fearCap);
        fearBar.glow = s.fearCap - s.fear <= Math.max(1, s.fearCap / 4); // 혼란 카드 직전
        fitGoal();
        int used = s.blightCap - s.blightPool; boolean danger = s.blightFlipped || run; // 길 고르기: 한도를 넘으면 바로 끝
        boolean near = danger ? s.blightPool <= 2 : s.blightPool <= 1;
        blightLabel.setText(s.blightFlipped ? "바랜 얼룩" : "얼룩");
        blightLabel.setColor(near ? Paper.ALARM : Theme.INK);
        blightBar.set(used, s.blightCap); blightBar.glow = near;
        // 전환점 알림
        String msg = null;
        if (prevLevel > 0 && s.terrorLevel > prevLevel && !s.goalFixed) msg = "혼란 단계 " + s.terrorLevel + "! 이제 " + s.winGoal + (mid ? "만 없애면 되찾음 (남은 " : "만 없애면 승리 (남은 ") + s.winLeft + "개)";
        else if (prevLevel == s.terrorLevel && prevLeft > 1 && s.winLeft == 1) msg = (mid ? "되찾기까지 " : "승리까지 ") + s.winGoal + " 1개 남았어요";
        else if (run && prevPool > 0 && s.blightPool == 0) msg = "얼룩이 꽉 찼어요. 하나만 더 생기면 패배해요";
        else if (!run && prevPool > 1 && s.blightPool == 1 && prevFlipped == s.blightFlipped)
            msg = s.blightFlipped ? "얼룩이 1개만 더 생기면 패배해요" : "얼룩이 1개 더 생기면 나라가 바래요";
        if (msg != null) { turnMsg = msg; alertRound = s.round; alertBlight = msg.startsWith("얼룩"); }
        boolean valid = !alertBlight || (s.blightPool == (run ? 0 : 1) && s.blightFlipped == prevFlipped); // 황폐 알림은 그 상황일 때만
        int region = run ? s.route.idx : -1;
        if (!valid || region != prevRegion) alertRound = -99; // 새 지역에서는 지난 지역의 알림을 지움
        prevRegion = region;
        boolean turning = s.round <= alertRound + 1 && !s.over && !(mid && s.winLeft == 0); // 되찾은 뒤에는 "1개 남았어요"를 지움
        // 승리 예고: 승리가 눈앞이면 늘 보여 줌 (2026-12-18 "흘러가다 이겼다" → 승리를 목표로 보이게)
        String preview = winPreview(s);
        if (turning) alertLabel.setText(turnMsg);
        if (!turning && preview != null) alertLabel.setText(preview);
        // 얼룩이 넘치면 바로 지는 판: 지금 그대로면 다가올 공격에서 넘치는지. 다른 알림보다 먼저
        boolean doom = danger && s.ravageBlights > s.blightPool;
        if (doom) alertLabel.setText("이대로면 다음 공격에서 패배할 수 있어요\n얼룩 여유 " + s.blightPool + "칸 · 생길 얼룩 " + s.ravageBlights + "개");
        alertLabel.setColor(doom ? Paper.ALARM : Theme.INK);
        boolean shown = turning || preview != null || doom;
        String r = !run || s.over ? "" : s.route.note + (s.route.note.isEmpty() || s.route.threat.isEmpty() ? "" : "\n") + s.route.threat;
        if (r.contains("\n") && !turning && !doom && preview != null && preview.endsWith("개!")) shown = false; // 룰이 두 줄이면 맨 윗줄에도 있는 남은 개수는 빼서 땅 이름을 가리지 않게
        showNotes(r, !s.over && shown);
        prevLevel = s.terrorLevel; prevLeft = s.winLeft; prevPool = s.blightPool; prevFlipped = s.blightFlipped;
        // 침략자 덱이 바닥난 뒤 탐험하면 패배 (버티기 판은 승리) -> 남은 장 수를 늘 보여 주고 2장 이하면 노랑
        if (s.deckLeft > 0) exploreBox.set("등장" + (run ? "" : " · 덱 " + s.deckLeft), s.nextStage + "단계"); else exploreBox.set("덱 0", s.holdRounds > 0 ? "버티면 승리" : "등장 때 패배");
        exploreBox.setWarn(!run && s.holdRounds == 0 && s.deckLeft <= 2);
        buildBox.set("강화", slot(s.buildSlot));
        ravageBox.set("이번 공격", slot(s.ravageSlot));
        buildBox.setActive(!"-".equals(s.buildSlot)); ravageBox.setActive(!"-".equals(s.ravageSlot));
    }
}
