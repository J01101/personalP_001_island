package island.gdx;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import island.engine.Guide;
import island.engine.Snapshot;

/** 아래 버튼으로 여는 덮개 창: 예보 / 정령 / 도움말 / 기록. */
class InfoOverlay extends Table {
    static final String FORECAST = "forecast", SPIRIT = "spirit", HELP = "help", LOG = "log", SETTINGS = "settings";
    /** 설정 창이 부르는 동작 */
    interface SettingsHost {
        Profile profile();
        void settingsChanged();
        void openHelp();
        void openLog();
        /** 처음 화면으로 (진행은 저장되어 있음). 게임 중이 아니면 null 을 돌려주지 않고 false */
        boolean inGame();
        void quitToMenu();
        /** 수동 저장 슬롯 정보 (빈 칸이면 null) */
        SaveStore.Saved slot(int i);
        /** 지금 판을 슬롯 i 에 저장 */
        boolean saveSlot(int i);
    }
    private int armedSlot = -1;
    SettingsHost host;
    private final Theme theme;
    private final Label title;
    private final Table body = new Table();
    private final ScrollPane scroll;
    String kind = "";
    /** 기록 창: 펼쳐 둔 라운드 (-1 = 마지막 라운드) */
    private int openGroup = -1;
    private String helpTopic;

    private final Table win = new Table();
    private final Label closeHint;
    private com.badlogic.gdx.scenes.scene2d.ui.Cell<ScrollPane> scrollCell;

    InfoOverlay(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.62f)));  // 뒤 게임 화면은 어둡게
        setTouchable(Touchable.enabled);
        // 닫기 버튼 없음: 예보·정령은 아무 곳이나 누르면, 도움말·기록은 창 바깥을 누르면 닫힌다
        addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                boolean inside = e.getTarget() != InfoOverlay.this; // 창(win)은 터치를 받으므로 바깥(어두운 곳)만 덮개 자신이 맞는다
                if (!inside || kind.equals(FORECAST) || kind.equals(SPIRIT)) setVisible(false);
            }
        });
        win.setBackground(theme.tint(Theme.PANEL_LIGHT));
        win.setTouchable(Touchable.enabled);
        win.pad(12);
        title = new Label("", theme.skin, "big");
        win.add(title).left().row();
        body.top().left();
        scroll = new ScrollPane(body, theme.skin);
        scroll.setScrollingDisabled(true, false);
        scroll.setFadeScrollBars(false);
        scrollCell = win.add(scroll).growX().padTop(8);
        scrollCell.row();
        closeHint = Ui.label(theme, "", "dim", null);
        win.add(closeHint).right().padTop(8);
        // 전체 화면보다 조금 작게 (위아래 여백은 화면 높이의 약 6%)
        add(win).width(Ui.VW - 36);
        setVisible(false);
    }

    /** 내용 다시 채우기. snap/view/help/log 는 지금 게임 상태 (snap 은 null 가능). */
    void fill(String k, Snapshot snap, int view, String phaseHelp, List<String> log, boolean keepScroll) {
        kind = k;
        if (!keepScroll) armedSlot = -1;
        float sy = scroll.getScrollY();
        body.clear();
        if (k.equals(SPIRIT)) { title.setText("정령 상태"); if (snap != null && !snap.spirits.isEmpty()) spirit(snap.spirits.get(view)); else none(); }
        else if (k.equals(FORECAST)) { title.setText("침략 예보"); if (snap != null) forecast(snap); else none(); }
        else if (k.equals(HELP)) { title.setText("도움말"); help(snap, phaseHelp); }
        else if (k.equals(SETTINGS)) { title.setText("설정"); settings(); }
        else { title.setText("게임 기록"); log(log); }
        closeHint.setText(k.equals(FORECAST) || k.equals(SPIRIT) ? "아무 곳이나 누르면 닫힙니다" : "창 바깥을 누르면 닫힙니다");
        float vm = Math.max(40, getStage() != null ? getStage().getHeight() * 0.06f : 60);
        // 내용만큼만 크게, 최대는 화면 높이에서 위아래 여백을 뺀 만큼
        scrollCell.maxHeight((getStage() != null ? getStage().getHeight() : Ui.VH) - vm * 2 - 100);
        setVisible(true);
        toFront();
        invalidateHierarchy(); validate();
        scroll.layout();
        if (keepScroll) scroll.setScrollY(sy);
        else if (k.equals(LOG) && focus != null) { scroll.setScrollPercentY(0); scroll.layout(); scroll.scrollTo(0, focus.getY() - scroll.getHeight() + focus.getHeight(), 1, scroll.getHeight()); }
        else scroll.setScrollPercentY(k.equals(LOG) ? 1 : 0);
        scroll.updateVisualScroll();
    }

    private void none() { body.add(Ui.wrap(theme, "아직 게임이 시작되지 않았습니다.", "small", null)).width(Ui.OW).left(); }

    private void row(com.badlogic.gdx.scenes.scene2d.Actor a, float padTop) { body.add(a).width(Ui.OW).left().padTop(padTop).row(); }

    // ---------------------------------------------------------------- 정령
    private void spirit(Snapshot.SpiritView sv) {
        Color sc = Theme.spiritColor(sv.idx);
        row(Ui.label(theme, sv.name, "big", sc.cpy().lerp(Color.WHITE, 0.3f)), 0);
        row(Ui.wrap(theme, sv.desc, "small", Theme.TEXT_DIM), 2);
        Table stats = new Table();
        stats.defaults().growX().uniformX().pad(2);
        String[][] st = {{"에너지", sv.energy + ""}, {"수입", "+" + sv.income}, {"카드 사용", sv.plays + "장"}, {"섬 위 존재", sv.presenceOnIsland + ""}, {"버린 카드", sv.discardCount + "장"}};
        for (String[] x : st) {
            Table b = new Table(); b.setBackground(theme.tint(Theme.PANEL));
            b.add(Ui.label(theme, x[1], "default", null)).row(); b.add(Ui.label(theme, x[0], "dim", null));
            stats.add(b).minWidth(0);
        }
        row(stats, 8);
        row(Ui.section(theme, "존재 트랙"), 10);
        TrackStrip es = new TrackStrip(theme, "에너지", HandPanel.ENERGY); es.set(sv.energySlots, sv.energyRevealed, sc);
        TrackStrip ps = new TrackStrip(theme, "카드 수", HandPanel.PLAYS); ps.set(sv.playsSlots, sv.playsRevealed, sc);
        body.add(es).width(Ui.OW).height(TrackStrip.H).padTop(4).row();
        body.add(ps).width(Ui.OW).height(TrackStrip.H).padTop(4).row();
        row(Ui.wrap(theme, "에너지 = 매 차례 받는 수입 (카드 비용을 내는 데 쓰고, 남으면 다음 라운드로 이어짐). 카드 수 = 한 차례에 낼 수 있는 카드 장수. 흰 테두리 = 지금 값, 색 점 = 아직 존재가 덮고 있는 칸. 성장에서 존재를 섬에 놓을 때 고른 줄의 다음 칸이 열려 값이 오릅니다. 원소가 붙은 칸(3+불)은 열려 있는 동안 그 원소를 매 차례 1개 줍니다.", "dim", null), 4);
        row(Ui.section(theme, "이번 턴"), 10);
        StringBuilder played = new StringBuilder();
        for (Snapshot.CardView c : sv.played) played.append(played.length() > 0 ? ", " : "").append(c.name).append(c.fast ? " (빠름)" : " (느림)");
        row(Ui.wrap(theme, "원소: " + (sv.elements.isEmpty() ? "없음" : sv.elements), "small", Theme.HIGHLIGHT), 2);
        row(Ui.wrap(theme, "낸 카드: " + (played.length() > 0 ? played : "없음"), "small", null), 2);
        if (!sv.discardNames.isEmpty()) row(Ui.wrap(theme, "버린 카드: " + String.join(", ", sv.discardNames), "small", Theme.TEXT_DIM), 2);
        row(Ui.section(theme, "선천 능력"), 10);
        for (Snapshot.InnateView iv : sv.innateViews) {
            Table box = new Table(); box.setBackground(theme.tint(Theme.PANEL)); box.pad(6);
            Table head = new Table();
            head.add(Ui.chip(theme, iv.fast ? "빠름" : "느림", iv.fast ? Color.valueOf("6b3a22") : Color.valueOf("22416b"), Color.WHITE)).left();
            head.add(Ui.label(theme, iv.name, "default", null)).left().padLeft(6);
            head.add().expandX();
            head.add(Ui.label(theme, iv.levels == 0 ? "발동 안 함" : iv.levels + "단계 발동", "small", null)).right();
            box.add(head).width(Ui.OW - 12).row();
            box.add(Ui.wrap(theme, "범위 " + iv.range + " · 대상 " + iv.target, "dim", null)).width(Ui.OW - 12).left().row();
            for (int i = 0; i < iv.req.size(); i++) {
                boolean on = i < iv.levels;
                Table r = new Table(); r.setBackground(theme.tint(on ? Color.valueOf("24452e") : Color.valueOf("1a2130")));
                r.add(Ui.chip(theme, iv.req.get(i), on ? Color.valueOf("3f7a4f") : Color.valueOf("2e3646"), on ? Color.WHITE : Theme.TEXT_DIM)).top().left().pad(3);
                Table right = new Table();
                right.add(Ui.wrap(theme, iv.effect.get(i), "small", on ? Theme.TEXT : Theme.TEXT_DIM)).width(Ui.OW - 130).left().row();
                if (!on && !iv.lack.get(i).isEmpty()) right.add(Ui.wrap(theme, "부족: " + iv.lack.get(i), "dim", Color.valueOf("ff9a8a"))).width(Ui.OW - 130).left();
                r.add(right).growX().pad(3);
                box.add(r).width(Ui.OW - 12).padTop(3).row();
            }
            row(box, 4);
        }
    }

    // ---------------------------------------------------------------- 예보
    private void forecast(Snapshot s) {
        Table win = new Table(); win.setBackground(theme.tint(Color.valueOf("23324a"))); win.pad(6);
        win.add(Ui.wrap(theme, "승리 조건: " + s.winText, "small", null)).width(Ui.OW - 12);
        row(win, 0);
        if (s.winStages != null) {
            Table st = new Table(); st.setBackground(theme.tint(Ui.dark(Theme.FEAR, 0.35f))); st.pad(6);
            st.add(Ui.wrap(theme, "공포로 이기기: 공포 막대가 차면 공포 카드 1장 (지금 " + s.terrorEarned + "장, 공포 " + s.fear + "/" + s.fearCap + ")\n" + s.winStages, "small", null)).width(Ui.OW - 12);
            row(st, 4);
        }
        row(Ui.wrap(theme, "공포 단계 " + s.terrorLevel + " · " + (s.blightFlipped ? "병든 섬 [" + s.blightName + "] 황폐 " : "건강한 섬 황폐 ") + s.blightPool + " · 적대 세력 " + s.adversary + " · 시나리오 " + s.scenario, "dim", null), 4);
        row(Ui.section(theme, "이번 라운드 침략자 단계"), 10);
        for (String line : s.forecast.split("\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("--")) continue;
            Color c = null; String tag = null;
            if (t.startsWith("[약탈]")) { c = Theme.RAVAGE; tag = "약탈"; }
            else if (t.startsWith("[건설]")) { c = Theme.BUILD; tag = "건설"; }
            else if (t.startsWith("[탐험]")) { c = Theme.EXPLORE; tag = "탐험"; }
            Table r = new Table();
            if (tag != null) {
                r.add(Ui.chip(theme, tag, Ui.dark(c, 0.6f), Color.WHITE)).top().left().padRight(6);
                r.add(Ui.wrap(theme, Ui.noAdj(t.substring(4).trim()), "small", null)).width(Ui.OW - 60).left();
            } else if (t.startsWith("*")) r.add(Ui.wrap(theme, t.substring(1).trim(), "dim", null)).width(Ui.OW).left();
            else r.add(Ui.wrap(theme, t, "small", Theme.TEXT_DIM)).width(Ui.OW).left();
            row(r, 4);
        }
        row(Ui.wrap(theme, "침략 카드는 탐험 → 건설 → 약탈 칸으로 한 칸씩 옮겨 갑니다. 이번에 탐험된 땅은 다음 라운드 건설, 그다음 라운드 약탈 대상입니다.", "dim", null), 12);
    }

    // ---------------------------------------------------------------- 도움말 (주제 탭)
    private void help(final Snapshot snap, final String phaseHelp) {
        final Map<String, String> topics = Guide.topics();
        List<String> names = new ArrayList<>();
        names.add("지금 단계"); names.addAll(topics.keySet());
        if (helpTopic == null || !names.contains(helpTopic)) helpTopic = "지금 단계";
        Table tabs = new Table();
        int i = 0;
        for (final String n : names) {
            TextButton b = Ui.button(theme, n, n.equals(helpTopic) ? "recommended" : "choice", new Runnable() { public void run() {
                helpTopic = n; fill(HELP, snap, 0, phaseHelp, null, false); } });
            tabs.add(b).height(32).growX().uniformX().pad(2);
            if (++i % 4 == 0) tabs.row();
        }
        row(tabs, 0);
        String text;
        if (helpTopic.equals("지금 단계")) {
            text = phaseHelp != null ? phaseHelp.trim() : "게임이 시작되면 지금 단계에 맞는 설명이 나옵니다.";
            text = text.replace("[도움말] ", "");
        } else text = topics.get(helpTopic);
        Table box = new Table(); box.setBackground(theme.tint(Theme.PANEL)); box.pad(8);
        box.add(Ui.wrap(theme, text, "small", null)).width(Ui.OW - 16);
        row(box, 8);
        row(Ui.wrap(theme, "아래 버튼: 추천 = 추천 수와 이유 · 예보 = 이번 라운드 침략 · 정령 = 트랙과 선천 능력 · 되돌리기 = 마지막 선택 취소 (라운드마다 5번) · 설정 = 도움말·게임 기록·소리·진동·글자 크기 (PC: 숫자키 선택, 0 건너뛰기, Enter 계속/안내 창 닫기, Esc 창 닫기)", "dim", null), 8);
    }

    // ---------------------------------------------------------------- 설정
    private void settings() {
        final Profile p = host.profile();
        // 도움말 / 기록
        Table open = new Table();
        open.add(Ui.button(theme, "도움말", new Runnable() { public void run() { host.openHelp(); } })).growX().uniformX().height(52).pad(3);
        open.add(Ui.button(theme, "게임 기록", new Runnable() { public void run() { host.openLog(); } })).growX().uniformX().height(52).pad(3);
        row(open, 0);
        // 소리
        row(Ui.section(theme, "소리"), 14);
        Table snd = new Table();
        snd.add(Ui.button(theme, p.soundOn ? "켜짐" : "꺼짐", p.soundOn ? "recommended" : "choice", new Runnable() { public void run() { p.soundOn = !p.soundOn; changed(); } })).width(110).height(44);
        final com.badlogic.gdx.scenes.scene2d.ui.Slider vol = new com.badlogic.gdx.scenes.scene2d.ui.Slider(0, 1, 0.05f, false, theme.skin);
        vol.setValue(p.volume);
        final Label vl = Ui.label(theme, Math.round(p.volume * 100) + "%", "small", null);
        vol.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ChangeListener() {
            @Override public void changed(ChangeEvent e, com.badlogic.gdx.scenes.scene2d.Actor a) { p.volume = vol.getValue(); vl.setText(Math.round(p.volume * 100) + "%"); }
        });
        vol.addListener(new com.badlogic.gdx.scenes.scene2d.InputListener() {
            @Override public boolean touchDown(com.badlogic.gdx.scenes.scene2d.InputEvent e, float x, float y, int pt, int b) { return true; }
            @Override public void touchUp(com.badlogic.gdx.scenes.scene2d.InputEvent e, float x, float y, int pt, int b) { p.save(); host.settingsChanged(); }
        });
        snd.add(Ui.label(theme, "음량", "small", null)).padLeft(14);
        snd.add(vol).growX().height(36).padLeft(8);
        snd.add(vl).width(52).padLeft(6);
        row(snd, 4);
        // 진동
        row(Ui.section(theme, "진동 (안드로이드)"), 14);
        Table vib = new Table();
        vib.add(Ui.button(theme, p.vibrateOn ? "켜짐" : "꺼짐", p.vibrateOn ? "recommended" : "choice", new Runnable() { public void run() { p.vibrateOn = !p.vibrateOn; changed(); } })).width(110).height(44);
        vib.add().expandX();
        row(vib, 4);
        // 글자 크기
        row(Ui.section(theme, "글자 크기"), 14);
        Table ts = new Table();
        String[] names = {"보통", "크게", "아주 크게"}; final float[] vals = {1f, 1.12f, 1.25f};
        for (int i = 0; i < 3; i++) {
            final float v = vals[i];
            ts.add(Ui.button(theme, names[i], Math.abs(p.textScale - v) < 0.01f ? "recommended" : "choice", new Runnable() { public void run() { p.textScale = v; changed(); } })).growX().uniformX().height(44).pad(2);
        }
        row(ts, 4);
        row(Ui.wrap(theme, "글자 크기는 앱을 다시 켜면 적용됩니다.", "dim", null), 2);
        // 저장 (게임 중일 때)
        if (host.inGame()) {
            row(Ui.section(theme, "저장 (나중에 처음 화면 > 불러오기)"), 14);
            for (int i = 0; i < SaveStore.SLOTS; i++) {
                final int idx = i;
                SaveStore.Saved sv = host.slot(i);
                String label = armedSlot == i ? "저장 " + (i + 1) + ": 덮어쓸까요? 한 번 더 누르세요"
                        : "저장 " + (i + 1) + ": " + (sv == null ? "빈 칸 (눌러서 저장)" : sv.info + (sv.time.isEmpty() ? "" : " · " + sv.time));
                com.badlogic.gdx.scenes.scene2d.ui.TextButton b = Ui.button(theme, label, armedSlot == i ? "recommended" : "choice", new Runnable() { public void run() {
                    if (host.slot(idx) != null && armedSlot != idx) { armedSlot = idx; fill(SETTINGS, null, 0, null, null, true); return; }
                    armedSlot = -1;
                    boolean ok = host.saveSlot(idx);
                    fill(SETTINGS, null, 0, null, null, true);
                    title.setText(ok ? "설정 · 저장 " + (idx + 1) + "에 저장했어요" : "설정 · 첫 선택 뒤부터 저장할 수 있어요");
                } });
                b.getLabel().setWrap(true); b.getLabel().setAlignment(com.badlogic.gdx.utils.Align.left); b.getLabelCell().growX().pad(6, 8, 6, 8);
                row(b, 3);
            }
        }
        // 처음 화면으로
        if (host.inGame()) {
            row(Ui.section(theme, "게임"), 14);
            row(Ui.button(theme, "처음 화면으로 (진행은 저장됨)", "skip", new Runnable() { public void run() { setVisible(false); host.quitToMenu(); } }), 4);
            body.getCells().peek().height(48);
        }
    }
    private void changed() { host.profile().save(); host.settingsChanged(); fill(SETTINGS, null, 0, null, null, true); }

    // ---------------------------------------------------------------- 기록 (라운드별 접기)
    private List<String> lastLog;
    /** 지금 판의 기록 파일 위치 (게임 기록 창 맨 위에 보여 줌) */
    static volatile String logPath;
    private com.badlogic.gdx.scenes.scene2d.Actor focus;
    private void log(List<String> log) {
        if (log != null) lastLog = log; else log = lastLog;
        focus = null;
        if (log == null) { none(); return; }
        if (logPath != null) row(Ui.wrap(theme, "기록 파일: " + logPath, "dim", null), 0);
        // 라운드 머리줄로 나눈다
        List<String> heads = new ArrayList<>(); List<StringBuilder> parts = new ArrayList<>();
        heads.add("준비"); parts.add(new StringBuilder());
        for (String l : log) {
            String t = l.trim();
            if (t.startsWith("===== 라운드") || t.startsWith("=============== 라운드")) { heads.add(t.replace("=", "").trim()); parts.add(new StringBuilder()); continue; }
            if (t.startsWith("======== 새 게임") || t.startsWith("================ 새 게임")) { heads.add("새 게임"); parts.add(new StringBuilder()); continue; }
            StringBuilder sb = parts.get(parts.size() - 1);
            if (t.isEmpty() && (sb.length() == 0 || sb.charAt(sb.length() - 1) == '\n' && sb.length() > 1 && sb.charAt(sb.length() - 2) == '\n')) continue;
            sb.append(l).append('\n');
        }
        int last = heads.size() - 1, open = openGroup < 0 || openGroup > last ? last : openGroup;
        for (int g = 0; g <= last; g++) {
            if (parts.get(g).toString().trim().isEmpty()) continue;
            final int gi = g;
            int lines = parts.get(g).toString().split("\n").length;
            TextButton h = Ui.button(theme, (g == open ? "- " : "+ ") + heads.get(g) + "  (" + lines + "줄)", g == open ? "recommended" : "choice",
                    new Runnable() { public void run() { openGroup = gi; fill(LOG, null, 0, null, null, false); } });
            h.getLabel().setAlignment(com.badlogic.gdx.utils.Align.left);
            body.add(h).width(Ui.OW).height(32).padTop(4).row();
            if (g == open && openGroup >= 0) focus = h;
            if (g == open) {
                Table t = new Table(); t.top().left();
                NoticePopup.styled(theme, t, NoticePopup.split(parts.get(g).toString()), Ui.OW - 8);
                row(t, 4);
            }
        }
    }

    /** 새 게임이 시작되면 기록 창 펼침 상태를 처음으로 */
    void resetLog() { openGroup = -1; }
}
