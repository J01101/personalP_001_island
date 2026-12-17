package island.gdx;

import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

import island.engine.Snapshot;

/** 맨 위 상태 바: 라운드·단계·차례 / 공포 막대·황폐 더미 / 침략 트랙(탐험·건설·약탈). */
class TopBar extends Table {
    private final Label roundLabel, fearLabel, blightLabel, goalLabel, alertLabel;
    private final Table alertRow; private com.badlogic.gdx.scenes.scene2d.ui.Cell<Table> alertCell;
    // 전환점 알림: 직전 상태와 비교해 크게 바뀐 순간에만 한 줄 (그 라운드와 다음 라운드 동안 보임)
    private int prevLevel = -1, prevLeft = -1, prevPool = -1, alertRound = -99; private boolean prevFlipped, alertBlight;
    private final Bar fearBar;
    private final TrackBox exploreBox, buildBox, ravageBox;

    TopBar(Theme theme) {
        setBackground(theme.tint(Theme.PANEL));
        pad(4, 8, 4, 8);
        roundLabel = new Label("", theme.skin);
        fearLabel = new Label("", theme.skin, "small");
        fearBar = new Bar(theme, Theme.FEAR);
        blightLabel = new Label("", theme.skin, "small");
        goalLabel = new Label("", theme.skin, "small");
        alertLabel = new Label("", theme.skin, "small");
        alertLabel.setColor(Theme.HIGHLIGHT);
        exploreBox = new TrackBox(theme, "탐험", Theme.EXPLORE);
        buildBox = new TrackBox(theme, "건설", Theme.BUILD);
        ravageBox = new TrackBox(theme, "약탈", Theme.RAVAGE);
        add(roundLabel).left().row();
        Table fearRow = new Table();
        fearRow.add(fearLabel).left();
        fearRow.add(fearBar).width(110).height(14).padLeft(8);
        fearRow.add().expandX();
        add(fearRow).growX().padTop(2).row();
        // 판단에 필요한 두 사실을 나란히: 승리까지 남은 것 / 황폐 여유
        Table goalRow = new Table();
        goalRow.add(goalLabel).left();
        goalRow.add().expandX();
        goalRow.add(blightLabel).right();
        add(goalRow).growX().padTop(1).row();
        alertRow = new Table();
        alertRow.setBackground(theme.tint(new com.badlogic.gdx.graphics.Color(0.35f, 0.28f, 0.05f, 0.9f)));
        alertRow.add(alertLabel).left().pad(1, 6, 1, 6).expandX();
        alertCell = add(alertRow).growX().padTop(2);
        row();
        showAlert(false);
        Table track = new Table();
        track.defaults().growX().uniformX().padRight(3);
        track.add(exploreBox).height(26).minWidth(0);
        track.add(buildBox).height(26).minWidth(0);
        track.add(ravageBox).height(26).minWidth(0);
        add(track).growX().padTop(3);
        resetInfo();
    }

    void resetInfo() {
        roundLabel.setText("준비 중"); fearLabel.setText("공포"); fearBar.set(0, 1); fearBar.glow = false; blightLabel.setText("황폐 여유"); blightLabel.setColor(Theme.TEXT);
        goalLabel.setText("승리까지"); alertLabel.setText(""); showAlert(false);
        prevLevel = prevLeft = prevPool = -1; prevFlipped = false; alertRound = -99;
        exploreBox.setText("탐험"); buildBox.setText("건설"); ravageBox.setText("약탈");
    }

    /** 알림 줄 보이기/숨기기 (숨기면 자리도 차지하지 않음) */
    private void showAlert(boolean on) {
        alertRow.setVisible(on);
        if (on) alertCell.height(com.badlogic.gdx.scenes.scene2d.ui.Value.prefHeight).padTop(2);
        else alertCell.height(0).padTop(0);
        invalidateHierarchy();
    }

    private static final String[] PHASES = {"setup", "준비", "board", "라운드 시작", "growth", "성장", "play", "카드 고르기", "fast", "빠른 능력", "invader", "침략자 단계", "slow", "느린 능력"};
    static String phaseName(String p) {
        for (int i = 0; i < PHASES.length; i += 2) if (PHASES[i].equals(p)) return PHASES[i + 1];
        return p;
    }

    void update(Snapshot s) {
        String who = s.current >= 0 && s.current < s.spirits.size() ? " · " + s.spirits.get(s.current).name + " 차례" : "";
        roundLabel.setText("라운드 " + s.round + " · " + phaseName(s.phase) + who);
        fearLabel.setText("공포 " + s.fear + "/" + s.fearCap + " · 카드 " + s.terrorEarned + "장 · 단계 " + s.terrorLevel);
        fearBar.set(s.fear, s.fearCap);
        fearBar.glow = s.fearCap - s.fear <= Math.max(1, s.fearCap / 4); // 공포 카드 직전
        if (fearBar.glow) { // 공포 카드 직전: 글자도 강조
            fearLabel.setText("공포 " + s.fear + "/" + s.fearCap + " · 곧 공포 카드!");
            fearLabel.setColor(Theme.FEAR.cpy().lerp(com.badlogic.gdx.graphics.Color.WHITE, 0.45f));
        } else fearLabel.setColor(Theme.TEXT);
        blightLabel.setText("황폐 여유 " + s.blightPool + (s.blightFlipped ? " · 병든 섬" : " · 건강한 섬"));
        blightLabel.setColor(s.blightFlipped && s.blightPool <= 2 ? Theme.RAVAGE : s.blightFlipped || s.blightPool <= 1 ? Theme.BUILD : Theme.TEXT);
        goalLabel.setText("승리까지: " + s.winGoal + " " + s.winLeft + "개");
        goalLabel.setColor(s.winLeft <= 2 ? Theme.HIGHLIGHT : Theme.TEXT);
        // 전환점 알림
        String alert = null;
        if (prevLevel > 0 && s.terrorLevel > prevLevel) alert = "공포 단계 " + s.terrorLevel + "! 이제 " + s.winGoal + "만 없애면 승리 (남은 " + s.winLeft + "개)";
        else if (prevLevel == s.terrorLevel && prevLeft > 1 && s.winLeft == 1) alert = "승리까지 " + s.winGoal + " 1개 남았어요";
        else if (prevPool > 1 && s.blightPool == 1 && prevFlipped == s.blightFlipped)
            alert = s.blightFlipped ? "황폐가 1개만 더 생기면 패배해요" : "황폐가 1개 더 생기면 섬이 병들어요";
        if (alert != null) { alertLabel.setText(alert); alertRound = s.round; alertBlight = alert.startsWith("황폐"); }
        boolean valid = !alertBlight || (s.blightPool == 1 && s.blightFlipped == prevFlipped); // 황폐 알림은 그 상황일 때만
        if (!valid) alertRound = -99;
        showAlert(s.round <= alertRound + 1 && !s.over);
        prevLevel = s.terrorLevel; prevLeft = s.winLeft; prevPool = s.blightPool; prevFlipped = s.blightFlipped;
        exploreBox.setText("탐험: 단계 " + s.nextStage + " (" + s.deckLeft + "장)");
        buildBox.setText("건설: " + s.buildSlot);
        ravageBox.setText("약탈: " + s.ravageSlot);
    }
}
