package island.gdx;

import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

import island.engine.Snapshot;

/** 맨 위 상태 바: 라운드·공포 막대 / 승리 사다리·황폐 n/N / 알림 / 침략 트랙 한 줄(누르면 그 땅이 깜빡임). 단계·차례는 손패 위 흐름 줄에 있으니 여기엔 없음. */
class TopBar extends Table {
    /** 침략 트랙 칸을 눌렀을 때 ("explore" / "build" / "ravage") */
    java.util.function.Consumer<String> onTrack;
    private final Label fearLabel, blightLabel, goalLabel, alertLabel;
    private final Table alertRow; private com.badlogic.gdx.scenes.scene2d.ui.Cell<Table> alertCell;
    // 전환점 알림: 직전 상태와 비교해 크게 바뀐 순간에만 한 줄 (그 라운드와 다음 라운드 동안 보임)
    private int prevLevel = -1, prevLeft = -1, prevPool = -1, alertRound = -99; private boolean prevFlipped, alertBlight;
    private final Bar fearBar;
    private final TrackBox exploreBox, buildBox, ravageBox;

    private final Label roundLabel, levelLabel;
    private final Label[] stepHead = new Label[3], stepGoal = new Label[3]; private final Table[] steps = new Table[3];
    private com.badlogic.gdx.scenes.scene2d.utils.Drawable stepOn, stepOff;

    /** 어두운 바탕 칩 하나 */
    private static Table chip(Theme theme, com.badlogic.gdx.scenes.scene2d.Actor a) {
        Table t = new Table(); t.setBackground(theme.tint(new com.badlogic.gdx.graphics.Color(0.07f, 0.09f, 0.13f, 1)));
        t.add(a).pad(2, 7, 2, 7); return t;
    }

    TopBar(Theme theme) {
        setBackground(theme.tint(Theme.PANEL));
        pad(5, 6, 5, 6);
        // 큰 글씨, 필요한 숫자만: [라운드] [공포 막대 n/N] [단계] / [황폐 n/N] / [단계별 승리 사다리] / 침략 트랙
        roundLabel = new Label("", theme.skin, "default");
        levelLabel = new Label("", theme.skin, "default");
        fearLabel = new Label("", theme.skin, "default");
        fearLabel.setAlignment(com.badlogic.gdx.utils.Align.center);
        fearBar = new Bar(theme, Theme.FEAR) { @Override public float getPrefHeight() { return 30; } };
        blightLabel = new Label("", theme.skin, "default");
        goalLabel = new Label("", theme.skin, "default");
        alertLabel = new Label("", theme.skin, "small");
        alertLabel.setColor(Theme.HIGHLIGHT);
        exploreBox = new TrackBox(theme, "등장", Theme.EXPLORE);
        buildBox = new TrackBox(theme, "강화", Theme.BUILD);
        ravageBox = new TrackBox(theme, "공격", Theme.RAVAGE);
        Table fearRow = new Table();
        fearRow.add(chip(theme, roundLabel)).height(30);
        com.badlogic.gdx.scenes.scene2d.ui.Stack fear = new com.badlogic.gdx.scenes.scene2d.ui.Stack();
        fear.add(fearBar); fear.add(fearLabel);
        fearRow.add(fear).growX().height(30).padLeft(5).padRight(5);
        fearRow.add(chip(theme, blightLabel)).height(30);
        add(fearRow).growX().row();
        // 승리 사다리: 공포 단계 1·2·3 의 승리 목표가 줄어드는 게 보이게 (지금 단계 강조, 다음 단계까지 남은 공포 카드)
        Table ladder = new Table();
        ladder.defaults().growX().uniformX().height(44);
        for (int i = 0; i < 3; i++) {
            stepHead[i] = new Label("", theme.skin, "tiny");
            stepGoal[i] = new Label("", theme.skin, "small");
            Table c = new Table(); c.add(stepHead[i]).left().padLeft(6).row(); c.add(stepGoal[i]).left().padLeft(6);
            c.left(); steps[i] = c; stepOn = theme.tint(new com.badlogic.gdx.graphics.Color(0.36f, 0.30f, 0.08f, 1)); stepOff = theme.tint(new com.badlogic.gdx.graphics.Color(0.07f, 0.09f, 0.13f, 1));
            ladder.add(c).padRight(i < 2 ? 4 : 0);
        }
        add(ladder).growX().padTop(4).row();
        alertRow = new Table();
        alertRow.setBackground(theme.tint(new com.badlogic.gdx.graphics.Color(0.35f, 0.28f, 0.05f, 0.9f)));
        alertRow.add(alertLabel).left().pad(1, 6, 1, 6).expandX();
        alertCell = add(alertRow).growX().padTop(2);
        row();
        showAlert(false);
        Table track = new Table();
        track.defaults().growX().uniformX().padRight(4).height(28).minWidth(0);
        track.add(exploreBox); track.add(buildBox); track.add(ravageBox).padRight(0);
        add(track).growX().padTop(4);
        trackClick(exploreBox, "explore"); trackClick(buildBox, "build"); trackClick(ravageBox, "ravage");
        resetInfo();
    }

    private void trackClick(TrackBox b, final String kind) {
        b.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
        b.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent e, float x, float y) { e.stop(); if (onTrack != null) onTrack.accept(kind); }
        });
    }

    void resetInfo() {
        roundLabel.setText("라운드 1"); levelLabel.setText("단계 1"); fearLabel.setText("혼란"); fearBar.set(0, 1); fearBar.glow = false; blightLabel.setText("얼룩"); blightLabel.setColor(Theme.TEXT);
        goalLabel.setText("승리:"); alertLabel.setText(""); showAlert(false);
        prevLevel = prevLeft = prevPool = -1; prevFlipped = false; alertRound = -99;
        exploreBox.setText("등장"); exploreBox.setWarn(false); buildBox.setText("강화"); ravageBox.setText("공격");
    }

    /** 알림 줄 보이기/숨기기 (숨기면 자리도 차지하지 않음) */
    private void showAlert(boolean on) {
        alertRow.setVisible(on);
        if (on) alertCell.height(com.badlogic.gdx.scenes.scene2d.ui.Value.prefHeight).padTop(2);
        else alertCell.height(0).padTop(0);
        invalidateHierarchy();
    }

    private static final String[] PHASES = {"setup", "준비", "board", "라운드 시작", "growth", "성장", "play", "카드 고르기", "fast", "빠른 능력", "invader", "앨리스의 차례", "slow", "느린 능력"};
    static String phaseName(String p) {
        for (int i = 0; i < PHASES.length; i += 2) if (PHASES[i].equals(p)) return PHASES[i + 1];
        return p;
    }

    /** 승리가 가까울 때 한 줄: 다음 공포 카드로 바로 이기거나, 남은 목표가 2개 이하 */
    static String winPreview(Snapshot s) {
        if (s.terrorLevel < 3) {
            int more = s.stageAt[s.terrorLevel] - s.terrorEarned; // 다음 단계까지 공포 카드
            if (more == 1 && s.stageGoal[s.terrorLevel] == 0)
                return "혼란 " + Math.max(1, s.fearCap - s.fear) + " 더 모으면 바로 승리! (다음 단계 목표가 이미 0)";
        }
        if (s.winLeft > 0 && s.winLeft <= 2) return "승리까지 " + s.winGoal + " " + s.winLeft + "개!";
        return null;
    }

    void update(Snapshot s) {
        roundLabel.setText("라운드 " + s.round);
        levelLabel.setText("단계 " + s.terrorLevel);
        fearBar.set(s.fear, s.fearCap);
        fearBar.glow = s.fearCap - s.fear <= Math.max(1, s.fearCap / 4); // 공포 카드 직전
        fearLabel.setText("혼란 " + s.fear + "/" + s.fearCap + (s.terrorEarned > 0 ? " · 카드 " + s.terrorEarned : ""));
        blightLabel.setText((s.blightFlipped ? "바랜 나라 " : "얼룩 ") + (s.blightCap - s.blightPool) + "/" + s.blightCap);
        blightLabel.setColor(s.blightFlipped && s.blightPool <= 2 ? Theme.RAVAGE : s.blightFlipped || s.blightPool <= 1 ? Theme.BUILD : Theme.TEXT);
        goalLabel.setText("승리: " + s.winGoal + " " + s.winLeft);
        String[] goals = {"침식", "침식Ⅱ·침식Ⅲ", "침식Ⅲ"};
        for (int i = 0; i < 3; i++) {
            int lv = i + 1; boolean now = lv == s.terrorLevel, past = lv < s.terrorLevel;
            int more = s.stageAt[i] - s.terrorEarned;
            stepHead[i].setText(lv + "단계" + (now ? " · 다 없애면 승리" : past ? "" : " · 카드 " + more + "장 더"));
            stepGoal[i].setText(goals[i] + " " + s.stageGoal[i]);
            steps[i].setBackground(now ? stepOn : stepOff);
            float a = past ? 0.4f : 1f;
            stepHead[i].setColor(now ? Theme.HIGHLIGHT : Theme.TEXT_DIM); stepHead[i].getColor().a = a;
            stepGoal[i].setColor(now && s.stageGoal[i] <= 2 ? Theme.HIGHLIGHT : Theme.TEXT); stepGoal[i].getColor().a = a;
        }
        // 전환점 알림
        String alert = null;
        if (prevLevel > 0 && s.terrorLevel > prevLevel) alert = "혼란 단계 " + s.terrorLevel + "! 이제 " + s.winGoal + "만 없애면 승리 (남은 " + s.winLeft + "개)";
        else if (prevLevel == s.terrorLevel && prevLeft > 1 && s.winLeft == 1) alert = "승리까지 " + s.winGoal + " 1개 남았어요";
        else if (prevPool > 1 && s.blightPool == 1 && prevFlipped == s.blightFlipped)
            alert = s.blightFlipped ? "얼룩이 1개만 더 생기면 패배해요" : "얼룩이 1개 더 생기면 나라가 바래요";
        if (alert != null) { alertLabel.setText(alert); alertRound = s.round; alertBlight = alert.startsWith("얼룩"); }
        boolean valid = !alertBlight || (s.blightPool == 1 && s.blightFlipped == prevFlipped); // 황폐 알림은 그 상황일 때만
        if (!valid) alertRound = -99;
        boolean turning = s.round <= alertRound + 1 && !s.over;
        // 승리 예고: 승리가 눈앞이면 늘 보여 줌 (2026-12-18 "흘러가다 이겼다" → 승리를 목표로 보이게)
        String preview = winPreview(s);
        if (!turning && preview != null) alertLabel.setText(preview);
        showAlert(!s.over && (turning || preview != null));
        prevLevel = s.terrorLevel; prevLeft = s.winLeft; prevPool = s.blightPool; prevFlipped = s.blightFlipped;
        // 침략자 덱이 바닥난 뒤 탐험하면 패배 -> 남은 장 수를 늘 보여 주고 2장 이하면 노랑
        exploreBox.setText(s.deckLeft > 0 ? "등장 " + s.nextStage + "단계 · 덱 " + s.deckLeft : "덱 0: 등장 때 패배");
        exploreBox.setWarn(s.deckLeft <= 2);
        buildBox.setText("강화 " + s.buildSlot);
        ravageBox.setText("공격 " + s.ravageSlot);
    }
}
