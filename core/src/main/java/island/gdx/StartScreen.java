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
    interface Listener {
        void start(GameSpec spec); void resume(); void settings();
        /** 수동 저장 슬롯 (빈 칸이면 null) / 불러오기 / 지우기 */
        SaveStore.Saved slot(int i); void load(int i); void deleteSlot(int i);
    }
    private final Theme theme; private final Listener listener; private final Setup.Catalog cat; private final Profile profile;
    private final GameSpec spec = new GameSpec();
    private String resumeInfo;

    StartScreen(Theme theme, Setup.Catalog cat, Profile profile, Listener listener) {
        this.theme = theme; this.cat = cat; this.listener = listener; this.profile = profile;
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
        box.add(Ui.label(theme, "꿈에서 깨어나는 나라", "big", Theme.HIGHLIGHT)).row();
        box.add(Ui.label(theme, "시각 프로토타입", "small", Theme.TEXT_DIM)).padTop(4).row();
        if (resume != null) {
            box.add(Ui.button(theme, "이어하기", "recommended", new Runnable() { public void run() { listener.resume(); } })).width(320).height(56).padTop(40).row();
            Label ri = Ui.wrap(theme, resume, "dim", null); ri.setAlignment(com.badlogic.gdx.utils.Align.center);
            box.add(ri).width(320).padTop(4).row();
        }
        box.add(Ui.button(theme, "튜토리얼 (짧은 연습 판)", new Runnable() { public void run() {
            GameSpec t = new GameSpec(); t.tutorialScenario = true; t.hints = true; listener.start(t); } })).width(320).height(56).padTop(resume != null ? 16 : 40).row();
        box.add(Ui.button(theme, "새 게임", new Runnable() { public void run() { showSetup(); } })).width(320).height(56).padTop(12).row();
        boolean anySlot = false;
        for (int i = 0; i < SaveStore.SLOTS; i++) if (listener.slot(i) != null) anySlot = true;
        if (anySlot) box.add(Ui.button(theme, "불러오기", "choice", new Runnable() { public void run() { showLoad(-1); } })).width(320).height(48).padTop(12).row();
        box.add(Ui.button(theme, "기록 · 업적", "choice", new Runnable() { public void run() { showRecords(); } })).width(320).height(48).padTop(12).row();
        box.add(Ui.button(theme, "설정", "choice", new Runnable() { public void run() { listener.settings(); } })).width(320).height(48).padTop(12).row();
        if (profile.games > 0) box.add(Ui.label(theme, profile.games + "판 " + profile.wins + "승 · 최고 점수 " + profile.bestScore + " · 업적 " + profile.achieved.size() + "/" + Profile.ACHIEVEMENTS.length, "dim", null)).padTop(6).row();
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
        body.add(Ui.section(theme, "함께할 수호자 (1~3명, 누른 순서가 차례 순서)")).left().padTop(12).row();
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

        // 탭: 기본 / 추가 (적대 세력·시나리오)
        Table tabs = new Table();
        int extras = (spec.advId.equals("none") ? 0 : 1) + (spec.scenId.equals("none") ? 0 : 1);
        tabs.add(Ui.button(theme, "기본", !extraTab ? "recommended" : "choice", new Runnable() { public void run() { extraTab = false; showSetup(); } })).growX().uniformX().height(42).pad(2);
        tabs.add(Ui.button(theme, "추가: 적대 세력 · 시나리오" + (extras > 0 ? " (" + extras + ")" : ""), extraTab ? "recommended" : "choice", new Runnable() { public void run() { extraTab = true; showSetup(); } })).growX().height(42).pad(2);
        body.add(tabs).width(w).padTop(12).row();
        if (!extraTab) {
        // 난이도
        body.add(Ui.section(theme, "난이도")).left().padTop(12).row();
        Table diffs = new Table();
        if (!profile.difficultyUnlocked(spec.difficulty)) spec.difficulty = 1;
        for (int i = 0; i < cat.difficulties.size(); i++) {
            final int d = i;
            boolean open = profile.difficultyUnlocked(i);
            TextButton b = Ui.button(theme, cat.difficulties.get(i).name + (open ? "" : " (잠김)"), spec.difficulty == i ? "recommended" : "choice", new Runnable() { public void run() { spec.difficulty = d; showSetup(); } });
            b.setDisabled(!open);
            diffs.add(b).growX().uniformX().height(40).pad(2);
        }
        body.add(diffs).width(w).row();
        if (spec.difficulty < cat.difficulties.size()) body.add(Ui.wrap(theme, cat.difficulties.get(spec.difficulty).desc, "dim", null)).width(w).left().row();
        if (!profile.difficultyUnlocked(2)) body.add(Ui.wrap(theme, "어려움은 한 번 승리하면 열립니다.", "dim", null)).width(w).left().row();

        // 섬 크기
        body.add(Ui.label(theme, "나라 크기", "small", Theme.TEXT_DIM)).left().padTop(8).row();
        Table sizes = new Table();
        final String[][] sz = {{"small", "작은 나라 (6칸)"}, {"normal", "보통 (8칸)"}, {"large", "큰 나라 (11칸)"}};
        for (final String[] z : sz)
            sizes.add(Ui.button(theme, z[1], spec.mapSize.equals(z[0]) ? "recommended" : "choice", new Runnable() { public void run() { spec.mapSize = z[0]; showSetup(); } })).growX().uniformX().height(40).pad(2);
        body.add(sizes).width(w).row();
        if (!spec.mapSize.equals("normal")) body.add(Ui.wrap(theme, spec.mapSize.equals("small") ? "수호자 1명당 지도판 6칸. 짧은 판, 얼룩 한도 작음" : "수호자 1명당 지도판 11칸. 빈칸까지 땅, 긴 판", "dim", null)).width(w).left().row();

        // 판 변주 (난이도 옵션)
        body.add(Ui.label(theme, "판 변주", "small", Theme.TEXT_DIM)).left().padTop(8).row();
        Table vars = new Table();
        vars.add(Ui.button(theme, "끄기", spec.variant.equals("none") ? "recommended" : "choice", new Runnable() { public void run() { spec.variant = "none"; showSetup(); } })).growX().uniformX().height(40).pad(2);
        vars.add(Ui.button(theme, "무작위 1개", spec.variant.equals("random") ? "recommended" : "choice", new Runnable() { public void run() { spec.variant = "random"; showSetup(); } })).growX().uniformX().height(40).pad(2);
        body.add(vars).width(w).row();
        if (spec.variant.equals("random")) body.add(Ui.wrap(theme, "판마다 조건 1개가 붙어요 (예: 거친 상륙, 돌 성벽). 조금 더 어려워요.", "dim", null)).width(w).left().row();

            body.add(Ui.wrap(theme, "단계별 설명: 연습이면 자동으로 켜져요 (게임 중 설정에서 바꿈)", "dim", null)).width(w).left().padTop(10).row();
        } else {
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
            int maxLv = profile.maxAdvLevel(it.id);
            if (spec.advLevel > maxLv) spec.advLevel = maxLv;
            for (int l = 1; l <= 6; l++) {
                final int L = l;
                TextButton b = Ui.button(theme, String.valueOf(l), spec.advLevel == l ? "recommended" : "choice", new Runnable() { public void run() { spec.advLevel = L; showSetup(); } });
                b.setDisabled(l > maxLv);
                lv.add(b).size(40, 36).pad(2);
            }
            body.add(lv).left().padTop(4).row();
            if (maxLv < 6) body.add(Ui.wrap(theme, maxLv + "단계에서 이기면 " + (maxLv + 1) + "단계가 열립니다. (이긴 최고 단계: " + bestWon(it.id) + ")", "dim", null)).width(w).left().row();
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

        }

        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false);
        sc.setFadeScrollBars(false);
        add(sc).grow().row();
        Table bottom = new Table();
        bottom.setBackground(theme.tint(Theme.PANEL));
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(52).pad(6);
        bottom.add().expandX();
        bottom.add(Ui.button(theme, "시작", "recommended", new Runnable() { public void run() {
            GameSpec g = GameSpec.read(spec.write()); g.tutorialScenario = false; g.hints = g.difficulty == 0; listener.start(g); } })).width(200).height(52).pad(6);
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    private boolean extraTab;

    private int bestWon(String advId) { int[] a = profile.adv.get(advId); return a != null ? a[2] : 0; }

    // ---------------------------------------------------------------- 기록 · 업적
    private void showRecords() {
        clear();
        Table body = new Table();
        body.top().left().pad(12);
        float w = Ui.VW - 24;
        body.add(Ui.label(theme, "기록 · 업적", "big", null)).left().row();
        Table tot = new Table(); tot.defaults().growX().uniformX().pad(2);
        String[][] st = {{"판", profile.games + ""}, {"승리", profile.wins + ""}, {"승률", profile.games == 0 ? "-" : (profile.wins * 100 / profile.games) + "%"}, {"최고 점수", profile.bestScore + ""}};
        for (String[] x : st) {
            Table b = new Table(); b.setBackground(theme.tint(Theme.PANEL));
            b.add(Ui.label(theme, x[1], "default", null)).row(); b.add(Ui.label(theme, x[0], "dim", null));
            tot.add(b).minWidth(0);
        }
        body.add(tot).width(w).padTop(8).row();

        body.add(Ui.section(theme, "수호자별")).left().padTop(14).row();
        for (Setup.Catalog.Item it : cat.spirits) {
            int[] a = profile.spirit.get(it.id);
            int idx = cat.spirits.indexOf(it);
            Table r = new Table(); r.setBackground(theme.tint(Theme.PANEL)); r.pad(6);
            r.add(Ui.label(theme, it.name, "default", Theme.spiritColor(idx))).left().expandX();
            r.add(Ui.label(theme, a == null ? "아직 없음" : a[0] + "판 " + a[1] + "승", "small", null)).right();
            body.add(r).width(w).padTop(3).row();
        }

        body.add(Ui.section(theme, "적대 세력별")).left().padTop(14).row();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"none", "적대 세력 없음"});
        for (Setup.Catalog.Item it : cat.adversaries) rows.add(new String[]{it.id, it.name});
        for (String[] row : rows) {
            int[] a = profile.adv.get(row[0]);
            Table r = new Table(); r.setBackground(theme.tint(Theme.PANEL)); r.pad(6);
            r.add(Ui.label(theme, row[1], "default", null)).left().expandX();
            String txt = a == null ? "아직 없음" : a[0] + "판 " + a[1] + "승" + (!row[0].equals("none") ? " · 이긴 최고 단계 " + a[2] : "") + " · 최고 " + a[3] + "점";
            r.add(Ui.label(theme, txt, "small", null)).right();
            body.add(r).width(w).padTop(3).row();
        }

        body.add(Ui.section(theme, "업적 " + profile.achieved.size() + " / " + Profile.ACHIEVEMENTS.length)).left().padTop(14).row();
        for (String[] a : Profile.ACHIEVEMENTS) {
            boolean got = profile.achieved.contains(a[0]);
            Table r = new Table(); r.setBackground(theme.tint(got ? Color.valueOf("2f2850") : Theme.PANEL)); r.pad(6);
            r.add(Ui.label(theme, got ? "★" : "☆", "default", got ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).padRight(8).top();
            Table t = new Table();
            t.add(Ui.label(theme, a[1], "default", got ? Theme.TEXT : Theme.TEXT_DIM)).left().row();
            t.add(Ui.wrap(theme, a[2], "dim", null)).width(w - 60).left();
            r.add(t).growX().left();
            body.add(r).width(w).padTop(3).row();
        }

        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false);
        sc.setFadeScrollBars(false);
        add(sc).grow().row();
        Table bottom = new Table();
        bottom.setBackground(theme.tint(Theme.PANEL));
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(52).pad(6);
        bottom.add().expandX();
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    // ---------------------------------------------------------------- 불러오기 (설정 > 저장 으로 만든 슬롯)
    /** armedDelete: 지우기 확인 중인 슬롯 (-1 없음) */
    private void showLoad(final int armedDelete) {
        clear();
        Table body = new Table();
        body.top().left().pad(12);
        float w = Ui.VW - 24;
        body.add(Ui.label(theme, "불러오기", "big", null)).left().row();
        body.add(Ui.wrap(theme, "설정 > 저장으로 남긴 판" + (resumeInfo != null ? " (지금 이어하기 판은 불러온 판으로 바뀝니다)" : ""), "dim", null)).width(w).left().padTop(4).row();
        for (int i = 0; i < SaveStore.SLOTS; i++) {
            final int idx = i;
            SaveStore.Saved sv = listener.slot(i);
            Table r = new Table(); r.setBackground(theme.tint(Theme.PANEL)); r.pad(8);
            Table t = new Table(); t.left();
            t.add(Ui.label(theme, "저장 " + (i + 1), "default", Theme.HIGHLIGHT)).left().row();
            t.add(Ui.wrap(theme, sv == null ? "빈 칸" : sv.info + (sv.time.isEmpty() ? "" : "\n" + sv.time + " 저장"), "small", sv == null ? Theme.TEXT_DIM : null)).width(w - 190).left();
            r.add(t).growX().left();
            if (sv != null) {
                r.add(Ui.button(theme, "불러오기", "recommended", new Runnable() { public void run() { listener.load(idx); } })).width(96).height(48).padLeft(6);
                r.add(Ui.button(theme, armedDelete == idx ? "정말?" : "지우기", "skip", new Runnable() { public void run() {
                    if (armedDelete == idx) { listener.deleteSlot(idx); showLoad(-1); } else showLoad(idx);
                } })).width(70).height(48).padLeft(4);
            }
            body.add(r).width(w).padTop(6).row();
        }
        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false);
        add(sc).grow().row();
        Table bottom = new Table();
        bottom.setBackground(theme.tint(Theme.PANEL));
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(52).pad(6);
        bottom.add().expandX();
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    /** 자동 시연용 기본 설정 */
    GameSpec defaultSpec() { GameSpec g = GameSpec.read(spec.write()); return g; }
}
