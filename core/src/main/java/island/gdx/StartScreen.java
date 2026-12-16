package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.utils.Align;

import island.engine.Setup;

/** 시작 화면: 처음 메뉴(이어하기 / 튜토리얼 / 새 게임)와 새 게임 설정(정령·난이도·적대 세력·시나리오). */
class StartScreen extends Table {
    interface Listener { void start(GameSpec spec); void resume(); }
    private final Theme theme; private final Listener listener; private final Setup.Catalog cat;
    private final GameSpec spec = new GameSpec();
    private String resumeInfo;

    StartScreen(Theme theme, Setup.Catalog cat, Listener listener) {
        this.theme = theme; this.cat = cat; this.listener = listener;
        setFillParent(true);
        setBackground(theme.tint(Theme.BG));
        setTouchable(Touchable.enabled);
        // 기본: 첫 두 정령, 보통 난이도
        for (int i = 0; i < Math.min(1, cat.spirits.size()); i++) spec.spiritIds.add(cat.spirits.get(i).id);
        spec.difficulty = Math.min(1, cat.difficulties.size() - 1);
        setVisible(false);
    }

    /** 처음 메뉴. resume 이 null 이 아니면 이어하기 버튼을 보여 준다. */
    void showMenu(String resume) {
        resumeInfo = resume;
        clear();
        Table box = new Table();
        box.add(Ui.label(theme, "섬의 수호령", "big", Theme.HIGHLIGHT)).row();
        box.add(Ui.label(theme, "시각 프로토타입", "small", Theme.TEXT_DIM)).padTop(4).row();
        if (resume != null) {
            box.add(Ui.button(theme, "이어하기", "recommended", new Runnable() { public void run() { listener.resume(); } })).width(320).height(56).padTop(40).row();
            box.add(Ui.wrap(theme, resume, "dim", null)).width(320).padTop(4).row();
        }
        box.add(Ui.button(theme, "튜토리얼 (짧은 연습 판)", new Runnable() { public void run() {
            GameSpec t = new GameSpec(); t.tutorialScenario = true; t.hints = true; listener.start(t); } })).width(320).height(56).padTop(resume != null ? 16 : 40).row();
        box.add(Ui.button(theme, "새 게임", new Runnable() { public void run() { showSetup(); } })).width(320).height(56).padTop(12).row();
        add(box).expand().center();
        setVisible(true);
        toFront();
    }

    // ---------------------------------------------------------------- 새 게임 설정
    private void showSetup() {
        clear();
        Table body = new Table();
        body.top().left().pad(12);
        float w = Ui.VW - 24;
        body.add(Ui.label(theme, "새 게임", "big", null)).left().row();

        // 정령 (누른 순서대로 1~3명)
        body.add(Ui.section(theme, "함께할 정령 (1~3명, 누른 순서가 차례 순서)")).left().padTop(12).row();
        for (final Setup.Catalog.Item it : cat.spirits) {
            int order = spec.spiritIds.indexOf(it.id);
            int idx = cat.spirits.indexOf(it);
            Table card = new Table();
            card.setBackground(theme.tint(order >= 0 ? Ui.dark(Theme.spiritColor(idx), 0.45f) : Theme.PANEL));
            card.pad(6);
            card.add(Ui.label(theme, order >= 0 ? String.valueOf(order + 1) : "", "big", Color.WHITE)).width(28).top();
            Table t = new Table();
            t.add(Ui.label(theme, it.name, "default", Theme.spiritColor(idx))).left().row();
            t.add(Ui.wrap(theme, it.desc, "small", Theme.TEXT_DIM)).width(w - 60).left();
            card.add(t).growX().left();
            card.setTouchable(Touchable.enabled);
            card.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
                @Override public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent e, float x, float y) {
                    if (spec.spiritIds.contains(it.id)) { if (spec.spiritIds.size() > 1) spec.spiritIds.remove(it.id); }
                    else if (spec.spiritIds.size() < 3) spec.spiritIds.add(it.id);
                    showSetup();
                }
            });
            body.add(card).width(w).padTop(4).row();
        }

        // 난이도
        body.add(Ui.section(theme, "난이도")).left().padTop(12).row();
        Table diffs = new Table();
        for (int i = 0; i < cat.difficulties.size(); i++) {
            final int d = i;
            diffs.add(Ui.button(theme, cat.difficulties.get(i).name, spec.difficulty == i ? "recommended" : "choice", new Runnable() { public void run() { spec.difficulty = d; showSetup(); } }))
                 .growX().uniformX().height(40).pad(2);
        }
        body.add(diffs).width(w).row();
        if (spec.difficulty < cat.difficulties.size()) body.add(Ui.wrap(theme, cat.difficulties.get(spec.difficulty).desc, "dim", null)).width(w).left().row();

        // 적대 세력
        body.add(Ui.section(theme, "적대 세력 (선택)")).left().padTop(12).row();
        Table advs = new Table();
        advs.add(Ui.button(theme, "없음", spec.advId.equals("none") ? "recommended" : "choice", new Runnable() { public void run() { spec.advId = "none"; showSetup(); } })).growX().uniformX().height(40).pad(2);
        for (final Setup.Catalog.Item it : cat.adversaries)
            advs.add(Ui.button(theme, it.name, spec.advId.equals(it.id) ? "recommended" : "choice", new Runnable() { public void run() { spec.advId = it.id; showSetup(); } })).growX().uniformX().height(40).pad(2);
        body.add(advs).width(w).row();
        for (Setup.Catalog.Item it : cat.adversaries) if (it.id.equals(spec.advId)) {
            body.add(Ui.wrap(theme, it.desc, "dim", null)).width(w).left().row();
            Table lv = new Table();
            lv.add(Ui.label(theme, "단계", "small", null)).padRight(6);
            for (int l = 1; l <= 6; l++) {
                final int L = l;
                lv.add(Ui.button(theme, String.valueOf(l), spec.advLevel == l ? "recommended" : "choice", new Runnable() { public void run() { spec.advLevel = L; showSetup(); } })).size(40, 36).pad(2);
            }
            body.add(lv).left().padTop(4).row();
            StringBuilder rules = new StringBuilder();
            for (int l = 1; l <= spec.advLevel; l++) if (!it.levels.get(l - 1).isEmpty()) rules.append(l).append("단계: ").append(it.levels.get(l - 1)).append('\n');
            body.add(Ui.wrap(theme, rules.toString().trim(), "small", Color.valueOf("ffb4a8"))).width(w).left().padTop(4).row();
        }

        // 시나리오
        body.add(Ui.section(theme, "시나리오 (선택)")).left().padTop(12).row();
        Table scens = new Table();
        int n = 0;
        scens.add(Ui.button(theme, "없음", spec.scenId.equals("none") ? "recommended" : "choice", new Runnable() { public void run() { spec.scenId = "none"; showSetup(); } })).growX().uniformX().height(40).pad(2);
        n++;
        for (final Setup.Catalog.Item it : cat.scenarios) {
            scens.add(Ui.button(theme, it.name, spec.scenId.equals(it.id) ? "recommended" : "choice", new Runnable() { public void run() { spec.scenId = it.id; showSetup(); } })).growX().uniformX().height(40).pad(2);
            if (++n % 3 == 0) scens.row();
        }
        body.add(scens).width(w).row();
        for (Setup.Catalog.Item it : cat.scenarios) if (it.id.equals(spec.scenId)) body.add(Ui.wrap(theme, it.desc, "dim", null)).width(w).left().row();

        // 설명
        body.add(Ui.section(theme, "단계별 설명")).left().padTop(12).row();
        Table hints = new Table();
        hints.add(Ui.button(theme, "켜기 (처음이면 추천)", spec.hints ? "recommended" : "choice", new Runnable() { public void run() { spec.hints = true; showSetup(); } })).growX().uniformX().height(40).pad(2);
        hints.add(Ui.button(theme, "끄기", !spec.hints ? "recommended" : "choice", new Runnable() { public void run() { spec.hints = false; showSetup(); } })).growX().uniformX().height(40).pad(2);
        body.add(hints).width(w).row();

        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false);
        sc.setFadeScrollBars(false);
        add(sc).grow().row();
        Table bottom = new Table();
        bottom.setBackground(theme.tint(Theme.PANEL));
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(52).pad(6);
        bottom.add().expandX();
        bottom.add(Ui.button(theme, "시작", "recommended", new Runnable() { public void run() {
            GameSpec g = GameSpec.read(spec.write()); g.tutorialScenario = false; listener.start(g); } })).width(200).height(52).pad(6);
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    /** 자동 시연용 기본 설정 */
    GameSpec defaultSpec() { GameSpec g = GameSpec.read(spec.write()); return g; }
}
