package island.gdx;

import java.util.function.Consumer;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Snapshot;

/**
 * 맨 위 상태 바. 첫 줄: 승리까지 남은 것 · 라운드 · 메뉴 / 둘째 줄: 혼란과 얼룩 (칸 막대)
 * / 셋째 줄: 승리가 쉬워지기까지 남은 혼란 카드. 누르면 "이기는 방법" 창(GoalPopup).
 * 앨리스의 다음 행동 띠(threat)와 전환점 알림(alert)도 여기서 채우고, 놓는 곳은 지도 위쪽(MapArea).
 */
class TopBar extends Table {
    static final float H = 152;
    /** 앨리스의 행동 칸을 눌렀을 때 ("explore" / "build" / "ravage") */
    Consumer<String> onTrack;
    final Table threat = new Table(), alert = new Table();
    /** 지도 위쪽에 놓는 묶음: 길 고르기의 지역 룰(늘 보임, 누르면 설명)과 그 아래 알림 */
    final Table notes = new Table(); private final Table rule = new Table(); private final Label ruleLabel; Runnable onRule;
    /** 전환점 알림 글 */
    private String turnMsg = "";
    private final Label goalLabel, roundLabel, fearLabel, blightLabel, alertLabel, nextLabel;
    private final Table pips = new Table(); private final Theme theme;
    private final Bar fearBar, blightBar;
    private final TrackBox exploreBox, buildBox, ravageBox;
    // 전환점 알림: 직전 상태와 비교해 크게 바뀐 순간에만 한 줄 (그 라운드와 다음 라운드 동안 보임)
    private int prevLevel = -1, prevLeft = -1, prevPool = -1, alertRound = -99; private boolean prevFlipped, alertBlight; private int prevRegion = -1;

    TopBar(Theme theme, Runnable menu) {
        this.theme = theme;
        setBackground(theme.tint(Theme.BG));
        pad(4, 18, 6, 18).top();
        goalLabel = Ui.label(theme, "", "headBig", null); goalLabel.setEllipsis(true);
        roundLabel = Ui.label(theme, "", "default", Theme.TEXT_DIM);
        TextButton m = Ui.button(theme, "", menu);
        m.clearChildren(); m.setStyle(new TextButton.TextButtonStyle(null, null, null, theme.small));
        Table lines = new Table(); // 메뉴 그림: 가로줄 셋
        for (int i = 0; i < 3; i++) { Table l = new Table(); l.setBackground(theme.box(Theme.TEXT, null, 2)); lines.add(l).size(27, 3).pad(2.5f).row(); }
        m.add(lines).grow();
        Table top = new Table();
        top.add(goalLabel).growX().minWidth(0).left();
        top.add(roundLabel).right().padLeft(8);
        top.add(m).size(66, 58).padRight(-18);
        add(top).growX().height(58).row();

        fearLabel = Ui.label(theme, "", "small", null); blightLabel = Ui.label(theme, "", "small", null);
        fearBar = new Bar(theme, Theme.FEAR); blightBar = new Bar(theme, Theme.PAPER);
        Table g = new Table();
        g.add(fearLabel).left().growX().padRight(22); g.add(blightLabel).left().width(150).row();
        g.add(fearBar).growX().height(10).padTop(5).padRight(22); g.add(blightBar).width(150).height(10).padTop(5);
        add(g).growX().row();
        nextLabel = Ui.label(theme, "", "small", Theme.TEXT_DIM); nextLabel.setEllipsis(true);
        Table more = new Table();
        more.add(pips).padRight(8); more.add(nextLabel).growX().minWidth(0).left(); more.add(Ui.label(theme, "›", "default", Theme.GOLD)).padLeft(6);
        add(more).growX().expandY();

        exploreBox = new TrackBox(theme, "등장", Color.valueOf("26333f"), Color.valueOf("cfe4f7"));
        buildBox = new TrackBox(theme, "강화", Theme.BUILD, Theme.INK);
        ravageBox = new TrackBox(theme, "공격", Theme.RAVAGE, Color.WHITE);
        threat.defaults().growY();
        threat.add(exploreBox).growX().uniformX(); threat.add(Ui.label(theme, "›", "head", Theme.GOLD)).padLeft(6).padRight(6);
        threat.add(buildBox).growX().uniformX(); threat.add(Ui.label(theme, "›", "head", Theme.GOLD)).padLeft(6).padRight(6);
        threat.add(ravageBox).growX().uniformX();
        trackClick(exploreBox, "explore"); trackClick(buildBox, "build"); trackClick(ravageBox, "ravage");

        alertLabel = Ui.label(theme, "", "small", Theme.HIGHLIGHT); alertLabel.setAlignment(com.badlogic.gdx.utils.Align.center);
        alert.setBackground(theme.box(new Color(0.23f, 0.13f, 0.04f, 0.96f), Theme.BUILD, 8));
        alert.setTouchable(Touchable.disabled);
        alert.add(alertLabel).pad(3, 12, 3, 12);
        ruleLabel = Ui.label(theme, "", "small", Theme.TEXT); ruleLabel.setAlignment(com.badlogic.gdx.utils.Align.center);
        rule.setBackground(theme.box(new Color(0.17f, 0.1f, 0.3f, 0.96f), Theme.ENEMY_EDGE, 8)); rule.add(ruleLabel).pad(3, 12, 3, 12);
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
        goalLabel.setText(""); roundLabel.setText(""); fearLabel.setText("혼란"); nextLabel.setText(""); pips.clearChildren(); fearBar.set(0, 1); fearBar.glow = false;
        blightLabel.setText("얼룩"); blightLabel.setColor(Color.WHITE); blightBar.set(0, 1); showAlert(false);
        prevLevel = prevLeft = prevPool = -1; prevFlipped = false; alertRound = -99;
        exploreBox.setText("등장"); exploreBox.setWarn(false); buildBox.setText("강화"); ravageBox.setText("공격");
        threat.setVisible(false);
    }

    private void showAlert(boolean on) { showNotes("", on); }
    private void showNotes(String ruleText, boolean on) {
        notes.clearChildren(); alert.setVisible(on);
        if (!ruleText.isEmpty()) { ruleLabel.setText(ruleText); notes.add(rule).padTop(6).row(); }
        if (on) notes.add(alert).padTop(6).row();
    }

    /** 승리가 가까울 때 한 줄: 다음 공포 카드로 바로 이기거나, 남은 목표가 2개 이하 */
    static String winPreview(Snapshot s) {
        if (s.lake != null && s.winLeft == 0) return null; // 이미 되찾음
        if (s.terrorLevel < 3) {
            int more = s.stageAt[s.terrorLevel] - s.terrorEarned; // 다음 단계까지 공포 카드
            if (more == 1 && s.stageGoal[s.terrorLevel] == 0)
                return "혼란 " + Math.max(1, s.fearCap - s.fear) + " 더 모으면 바로 " + (s.lake != null && s.runCross >= 0 ? "되찾음" : "승리") + "! (다음 단계 목표가 이미 0)";
        }
        if (s.winLeft > 0 && s.winLeft <= 2) return (s.lake != null && s.runCross >= 0 ? "되찾기까지 " : "승리까지 ") + s.winGoal + " " + s.winLeft + "개!";
        return null;
    }

    private static String slot(String t) { return "-".equals(t) ? "없음" : t; }
    void update(Snapshot s) {
        threat.setVisible(true);
        boolean lake = s.lake != null, mid = lake && s.runCross >= 0; // 거울 호수: 마지막 지역 전에는 승리 대신 다음 지역이 열림
        goalLabel.setText(mid && s.winLeft == 0 ? "지역을 되찾았어요" : s.winGoal.replace("·침식", "·") + " " + s.winLeft + (mid ? "개 없애면 되찾음" : "개 없애면 승리"));
        if (lake) roundLabel.setText((s.lake.idx + 1) + "지역 " + s.lake.round + (s.lake.rounds > 0 ? "/" + s.lake.rounds : "라운드"));
        else roundLabel.setText(s.round + (s.runRounds > 0 ? "/" + s.runRounds : s.holdRounds > 0 ? "/" + s.holdRounds : "") + "라운드");
        fearBar.set(s.fear, s.fearCap);
        fearBar.glow = s.fearCap - s.fear <= Math.max(1, s.fearCap / 4); // 혼란 카드 직전
        // 다음 단계가 되면 승리 조건이 쉬워진다: 몇 장 남았는지 (자세한 것은 눌러서)
        fearLabel.setText("혼란 " + s.fear + "/" + s.fearCap);
        pips.clearChildren();
        if (s.terrorLevel < 3) {
            int from = s.terrorLevel == 1 ? 0 : s.stageAt[s.terrorLevel - 1], need = s.stageAt[s.terrorLevel] - from, got = s.terrorEarned - from;
            for (int i = 0; i < need; i++) { // 혼란 카드 그림: 모은 만큼 채움
                Table p = new Table(); p.setBackground(theme.box(i < got ? Theme.FEAR : Theme.BG, Theme.FEAR, 3, 2));
                pips.add(p).size(13, 19).padRight(4);
            }
            nextLabel.setText("혼란 카드 " + (need - got) + (s.holdRounds > 0 ? "장 더 · " + s.holdRounds + "라운드까지 버텨도 승리" : mid ? "장 더 모으면 되찾기가 쉬워져요" : "장 더 모으면 승리가 쉬워져요"));
        } else if (s.runRounds > 0) nextLabel.setText("혼란 카드 " + s.terrorEarned + "장 · 가장 쉬운 " + (mid ? "되찾기" : "승리") + " 조건");
        else nextLabel.setText("혼란 카드 " + s.terrorLeft + (s.holdRounds > 0 ? "장 더 또는 " + s.holdRounds + "라운드까지 버티면 승리" : "장 더 모으면 바로 승리"));
        int used = s.blightCap - s.blightPool; boolean run = s.runRounds > 0, danger = s.blightFlipped || run; // 회차 시험판: 한도를 넘으면 바로 끝
        boolean near = danger ? s.blightPool <= 2 : s.blightPool <= 1;
        blightLabel.setText((s.blightFlipped ? "바랜 얼룩 " : "얼룩 ") + used + "/" + s.blightCap);
        blightLabel.setColor(near ? danger ? Color.valueOf("ff9a94") : Theme.BUILD : Color.WHITE);
        blightBar.setFill(near ? danger ? Theme.RAVAGE : Theme.BUILD : Theme.PAPER);
        blightBar.set(used, s.blightCap);
        // 전환점 알림
        String msg = null;
        if (prevLevel > 0 && s.terrorLevel > prevLevel) msg = "혼란 단계 " + s.terrorLevel + "! 이제 " + s.winGoal + (mid ? "만 없애면 되찾음 (남은 " : "만 없애면 승리 (남은 ") + s.winLeft + "개)";
        else if (prevLevel == s.terrorLevel && prevLeft > 1 && s.winLeft == 1) msg = (mid ? "되찾기까지 " : "승리까지 ") + s.winGoal + " 1개 남았어요";
        else if (run && prevPool > 0 && s.blightPool == 0) msg = "얼룩이 꽉 찼어요. 하나만 더 생기면 회차 끝";
        else if (!run && prevPool > 1 && s.blightPool == 1 && prevFlipped == s.blightFlipped)
            msg = s.blightFlipped ? "얼룩이 1개만 더 생기면 패배해요" : "얼룩이 1개 더 생기면 나라가 바래요";
        if (msg != null) { turnMsg = msg; alertRound = s.round; alertBlight = msg.startsWith("얼룩"); }
        boolean valid = !alertBlight || (s.blightPool == (run ? 0 : 1) && s.blightFlipped == prevFlipped); // 황폐 알림은 그 상황일 때만
        int region = lake ? s.lake.idx : -1;
        if (!valid || region != prevRegion) alertRound = -99; // 새 지역에서는 지난 지역의 알림을 지움
        prevRegion = region;
        boolean turning = s.round <= alertRound + 1 && !s.over && !(mid && s.winLeft == 0); // 되찾은 뒤에는 "1개 남았어요"를 지움
        // 승리 예고: 승리가 눈앞이면 늘 보여 줌 (2026-12-18 "흘러가다 이겼다" → 승리를 목표로 보이게)
        String preview = winPreview(s);
        if (turning) alertLabel.setText(turnMsg);
        if (!turning && preview != null) alertLabel.setText(preview);
        boolean last = run && s.round >= s.runRounds && s.runUncleared > 0; // 마지막 라운드: 지금 끝나면 넘어갈 침식이나 생길 얼룩
        if (last && mid && s.round > s.runRounds) last = false; // 다음 지역을 고르는 중
        if (last && mid && !turning) alertLabel.setText("이 지역의 마지막 라운드 · 다음 라운드에 새 지역이 열려요");
        else if (last && !turning) alertLabel.setText(s.runCross >= 0 ? "마지막 라운드 · 침식Ⅱ·Ⅲ " + s.runCross + "개가 다음 지역으로 넘어가요"
                : "마지막 라운드 · 침식Ⅱ·Ⅲ 남은 땅 " + s.runUncleared + "곳 (얼룩 +" + s.runUncleared + ")");
        // 얼룩이 넘치면 바로 지는 판: 지금 그대로면 다가올 공격에서 넘치는지. 다른 알림보다 먼저
        boolean doom = danger && s.ravageBlights > s.blightPool;
        if (doom) alertLabel.setText("이대로면 다음 공격에서 패배할 수 있어요\n얼룩 여유 " + s.blightPool + "칸 · 생길 얼룩 " + s.ravageBlights + "개");
        alertLabel.setColor(doom ? Color.valueOf("ff9a94") : Theme.HIGHLIGHT);
        boolean shown = turning || preview != null || last || doom;
        String r = !lake || s.over ? "" : s.lake.note + (s.lake.note.isEmpty() || s.lake.threat.isEmpty() ? "" : "\n") + s.lake.threat;
        showNotes(r, !s.over && shown);
        prevLevel = s.terrorLevel; prevLeft = s.winLeft; prevPool = s.blightPool; prevFlipped = s.blightFlipped;
        // 침략자 덱이 바닥난 뒤 탐험하면 패배 (버티기 판은 승리) -> 남은 장 수를 늘 보여 주고 2장 이하면 노랑
        exploreBox.setText(s.deckLeft > 0 ? "등장 " + s.nextStage + "단계" + (s.lake != null && s.lake.roads != null ? "" : " · 덱 " + s.deckLeft) : run ? "등장 없음" : s.holdRounds > 0 ? "덱 0: 버티면 승리" : "덱 0: 등장 때 패배");
        exploreBox.setWarn(!run && s.holdRounds == 0 && s.deckLeft <= 2);
        buildBox.setText("강화 " + slot(s.buildSlot));
        ravageBox.setText("공격 " + slot(s.ravageSlot));
        buildBox.setActive(!"-".equals(s.buildSlot)); ravageBox.setActive(!"-".equals(s.ravageSlot));
    }
}
