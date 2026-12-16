package island.gdx;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import island.engine.Guide;
import island.engine.Snapshot;

/** 아래 버튼으로 여는 덮개 창: 예보 / 정령 / 도움말 / 기록. */
class InfoOverlay extends Table {
    static final String FORECAST = "forecast", SPIRIT = "spirit", HELP = "help", LOG = "log";
    private final Theme theme;
    private final Label title;
    private final Table body = new Table();
    private final ScrollPane scroll;
    String kind = "";
    /** 기록 창: 펼쳐 둔 라운드 (-1 = 마지막 라운드) */
    private int openGroup = -1;
    private String helpTopic;

    InfoOverlay(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.7f)));
        setTouchable(Touchable.enabled);
        Table win = new Table();
        win.setBackground(theme.tint(Theme.PANEL_LIGHT));
        win.pad(12);
        title = new Label("", theme.skin, "big");
        win.add(title).left().row();
        body.top().left();
        scroll = new ScrollPane(body, theme.skin);
        scroll.setScrollingDisabled(true, false);
        scroll.setFadeScrollBars(false);
        win.add(scroll).grow().padTop(8).row();
        win.add(Ui.button(theme, "닫기", new Runnable() { public void run() { setVisible(false); } })).width(160).height(40).padTop(8).right();
        add(win).grow().pad(12, 10, 12, 10);
        setVisible(false);
    }

    /** 내용 다시 채우기. snap/view/help/log 는 지금 게임 상태 (snap 은 null 가능). */
    void fill(String k, Snapshot snap, int view, String phaseHelp, List<String> log, boolean keepScroll) {
        kind = k;
        float sy = scroll.getScrollY();
        body.clear();
        if (k.equals(SPIRIT)) { title.setText("정령 상태"); if (snap != null && !snap.spirits.isEmpty()) spirit(snap.spirits.get(view)); else none(); }
        else if (k.equals(FORECAST)) { title.setText("침략 예보"); if (snap != null) forecast(snap); else none(); }
        else if (k.equals(HELP)) { title.setText("도움말"); help(snap, phaseHelp); }
        else { title.setText("게임 기록"); log(log); }
        setVisible(true);
        toFront();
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
        row(Ui.wrap(theme, "밝은 칸 = 열린 칸, 흰 테두리 = 지금 값, 색 점 = 아직 존재가 덮고 있는 칸. 존재를 섬에 놓을수록 칸이 열립니다.", "dim", null), 4);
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
        row(Ui.wrap(theme, "공포 단계 " + s.terrorLevel + " · 황폐 더미 " + s.blightPool + " · 적대 세력 " + s.adversary + " · 시나리오 " + s.scenario, "dim", null), 4);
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
            if (++i % 5 == 0) tabs.row();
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
        row(Ui.wrap(theme, "아래 버튼: 추천 = 추천 수와 이유 · 예보 = 이번 라운드 침략 · 정령 = 트랙과 선천 능력 · 기록 = 지난 진행 · 자동 = 추천 수로 자동 진행 (PC: 숫자키 선택, 0 건너뛰기, Enter 계속, A 자동)", "dim", null), 8);
    }

    // ---------------------------------------------------------------- 기록 (라운드별 접기)
    private List<String> lastLog;
    private com.badlogic.gdx.scenes.scene2d.Actor focus;
    private void log(List<String> log) {
        if (log != null) lastLog = log; else log = lastLog;
        focus = null;
        if (log == null) { none(); return; }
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
            if (g == open) row(Ui.wrap(theme, parts.get(g).toString().trim(), "small", null), 4);
        }
    }

    /** 새 게임이 시작되면 기록 창 펼침 상태를 처음으로 */
    void resetLog() { openGroup = -1; }
}
