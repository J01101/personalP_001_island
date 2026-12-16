package island.gdx;

import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

import island.engine.Snapshot;

/** 맨 위 상태 바: 라운드·단계·차례 / 공포 막대·황폐 더미 / 침략 트랙(탐험·건설·약탈). */
class TopBar extends Table {
    private final Label roundLabel, fearLabel, blightLabel;
    private final Bar fearBar;
    private final TrackBox exploreBox, buildBox, ravageBox;

    TopBar(Theme theme) {
        setBackground(theme.tint(Theme.PANEL));
        pad(4, 8, 4, 8);
        roundLabel = new Label("", theme.skin);
        fearLabel = new Label("", theme.skin, "small");
        fearBar = new Bar(theme, Theme.FEAR);
        blightLabel = new Label("", theme.skin, "small");
        exploreBox = new TrackBox(theme, "탐험", Theme.EXPLORE);
        buildBox = new TrackBox(theme, "건설", Theme.BUILD);
        ravageBox = new TrackBox(theme, "약탈", Theme.RAVAGE);
        add(roundLabel).left().row();
        Table fearRow = new Table();
        fearRow.add(fearLabel).left();
        fearRow.add(fearBar).width(90).height(12).padLeft(6);
        fearRow.add(blightLabel).padLeft(12);
        fearRow.add().expandX();
        add(fearRow).growX().padTop(2).row();
        Table track = new Table();
        track.defaults().growX().uniformX().padRight(3);
        track.add(exploreBox).height(26).minWidth(0);
        track.add(buildBox).height(26).minWidth(0);
        track.add(ravageBox).height(26).minWidth(0);
        add(track).growX().padTop(3);
        resetInfo();
    }

    void resetInfo() {
        roundLabel.setText("준비 중"); fearLabel.setText("공포"); fearBar.set(0, 1); blightLabel.setText("황폐 더미");
        exploreBox.setText("탐험"); buildBox.setText("건설"); ravageBox.setText("약탈");
    }

    private static final String[] PHASES = {"setup", "준비", "board", "라운드 시작", "growth", "성장", "play", "카드 고르기", "fast", "빠른 능력", "invader", "침략자 단계", "slow", "느린 능력"};
    static String phaseName(String p) {
        for (int i = 0; i < PHASES.length; i += 2) if (PHASES[i].equals(p)) return PHASES[i + 1];
        return p;
    }

    void update(Snapshot s) {
        String who = s.current >= 0 && s.current < s.spirits.size() ? " · " + s.spirits.get(s.current).name + " 차례" : "";
        roundLabel.setText("라운드 " + s.round + " · " + phaseName(s.phase) + who);
        fearLabel.setText("공포 " + s.fear + "/" + s.fearCap + "  (공포 카드 " + s.terrorEarned + "장, 단계 " + s.terrorLevel + ")");
        fearBar.set(s.fear, s.fearCap);
        blightLabel.setText("황폐 더미 " + s.blightPool);
        exploreBox.setText("탐험: 단계 " + s.nextStage + " (" + s.deckLeft + "장)");
        buildBox.setText("건설: " + s.buildSlot);
        ravageBox.setText("약탈: " + s.ravageSlot);
    }
}
