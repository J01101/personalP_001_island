package island.gdx;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Guide;
import island.engine.Snapshot;

/** 아래 버튼으로 여는 덮개 창: 예보 / 정령 / 도움말 / 기록. */
class InfoOverlay extends Table {
    static final String FORECAST = "forecast", SPIRIT = "spirit", HELP = "help", LOG = "log", SETTINGS = "settings";
    /** 설정 창이 부르는 동작 */
    interface SettingsHost {
        Profile profile();
        void openHelp();
        void openLog();
        /** 최근 한 판 기록 전체를 클립보드로. 결과 안내 한 줄을 돌려줌 */
        String copyLog();
        /** 기록 저장소에 올리기와 올릴 글 (없으면 null) */
        LogUpload upload();
        String logText();
        /** 처음 화면으로 (진행은 저장되어 있음). 게임 중이 아니면 null 을 돌려주지 않고 false */
        boolean inGame();
        /** 처음 화면에서 연 설정인지 / 단판 대전 설정 / 불러오기 화면 열기 */
        boolean atMenu(); void openPractice(); void openLoad();
        void quitToMenu();
        /** 테스트용: 지금 판 승리 처리 */
        void forceWin();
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
    private Cell<ScrollPane> scrollCell;

    InfoOverlay(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.62f)));  // 뒤 게임 화면은 어둡게
        setTouchable(Touchable.enabled);
        // 닫기: 오른쪽 위 X 또는 창 바깥
        addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                if (e.getTarget() == InfoOverlay.this) setVisible(false); // 창(win)은 터치를 받으므로 바깥(어두운 곳)만 덮개 자신이 맞는다
            }
        });
        win.setBackground(theme.box(Theme.PANEL_LIGHT, Theme.GOLD, 14));
        win.setTouchable(Touchable.enabled);
        win.pad(12);
        title = new Label("", theme.skin, "big");
        Table head = new Table();
        head.add(title).expandX().left();
        head.add(Ui.close(theme, new Runnable() { public void run() { setVisible(false); } })).size(Ui.CLOSE);
        win.add(head).growX().row();
        body.top().left();
        scroll = new ScrollPane(body, theme.skin);
        scroll.setScrollingDisabled(true, false);
        scroll.setFadeScrollBars(false);
        scrollCell = win.add(scroll).growX().padTop(8);
        scrollCell.row();
        win.add(Ui.label(theme, "X 또는 창 바깥을 누르면 닫혀요", "dim", null)).right().padTop(8);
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
        if (k.equals(SPIRIT)) { title.setText("수호자 상태"); if (snap != null && !snap.spirits.isEmpty()) spirit(snap.spirits.get(view)); else none(); }
        else if (k.equals(FORECAST)) { title.setText("현실 예보"); if (snap != null) forecast(snap); else none(); }
        else if (k.equals(HELP)) { title.setText("도움말"); help(snap, phaseHelp); }
        else if (k.equals(SETTINGS)) { title.setText("설정"); settings(); }
        else { title.setText("게임 기록"); log(log); }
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

    private void none() { body.add(Ui.wrap(theme, "아직 게임 전이에요.", "small", null)).width(Ui.OW).left(); }

    private void row(Actor a, float padTop) { body.add(a).width(Ui.OW).left().padTop(padTop).row(); }

    // ---------------------------------------------------------------- 정령
    private void spirit(Snapshot.SpiritView sv) {
        // 간결하게: 이름·고유 규칙 한 줄 / 숫자 / 트랙 / 선천 능력. 긴 설명은 도움말에.
        Color sc = Theme.spiritColor(sv.idx);
        row(Ui.label(theme, sv.name, "big", sc.cpy().lerp(Color.WHITE, 0.3f)), 0);
        if (!sv.special.isEmpty()) row(Ui.wrap(theme, sv.special, "small", Theme.TEXT_DIM), 2);
        Table stats = new Table();
        stats.defaults().growX().uniformX().pad(2);
        String[][] st = {{"에너지", sv.energy + " (+" + sv.income + ")"}, {"카드", sv.plays + "장"}, {"꿈조각", sv.presenceOnIsland + ""}, {"버린 카드", sv.discardCount + "장"}};
        for (String[] x : st) {
            Table b = new Table(); b.setBackground(theme.box(Theme.PANEL, Theme.LINE, 10)); b.pad(6, 4, 8, 4);
            b.add(Ui.label(theme, x[1], "default", null)).row(); b.add(Ui.label(theme, x[0], "dim", null));
            stats.add(b).minWidth(0);
        }
        row(stats, 6);
        TrackStrip es = new TrackStrip(theme, "에너지", Theme.ENERGY); es.set(sv.energySlots, sv.energyRevealed, sc);
        TrackStrip ps = new TrackStrip(theme, "카드 수", Theme.PLAYS); ps.set(sv.playsSlots, sv.playsRevealed, sc);
        TrackStrip.sameSize(es, ps);
        body.add(es).width(Ui.OW).height(TrackStrip.H).padTop(8).row();
        body.add(ps).width(Ui.OW).height(TrackStrip.H).padTop(4).row();
        if (!sv.elements.isEmpty() && !sv.elements.equals("-")) row(Ui.wrap(theme, "이번 턴 원소: " + sv.elements, "small", Theme.HIGHLIGHT), 6);
        for (Snapshot.InnateView iv : sv.innateViews) {
            Table box = new Table(); box.setBackground(theme.box(Theme.PANEL, Theme.LINE, 10)); box.pad(5);
            Table head = new Table();
            head.add(Ui.chip(theme, iv.fast ? "빠름" : "느림", iv.fast ? Theme.CARD_FAST : Theme.CARD_SLOW, Color.WHITE)).left();
            head.add(Ui.label(theme, iv.name, "default", null)).left().padLeft(6);
            head.add().expandX();
            head.add(Ui.label(theme, iv.levels == 0 ? "발동 안 함" : iv.levels + "단계", "small", iv.levels > 0 ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).right();
            box.add(head).width(Ui.OW - 10).row();
            for (int i = 0; i < iv.req.size(); i++) {
                boolean on = i < iv.levels;
                Table r = new Table();
                r.add(Ui.chip(theme, iv.req.get(i), on ? Color.valueOf("3f7a4f") : Theme.OFF, on ? Color.WHITE : Theme.TEXT_DIM)).top().left().pad(2);
                r.add(Ui.wrap(theme, iv.effect.get(i), "small", on ? Theme.TEXT : Theme.TEXT_DIM)).width(Ui.OW - 120).left().pad(2);
                box.add(r).width(Ui.OW - 10).left().row();
            }
            row(box, 6);
        }
    }

    // ---------------------------------------------------------------- 예보
    private void forecast(Snapshot s) {
        // 간결하게: 이번 라운드 약탈·건설만. 승리 조건·규칙 설명은 도움말에 있음.
        for (String line : s.forecast.split("\n")) {
            String t = IslandApp.named(line.trim(), s);
            if (t.isEmpty() || t.startsWith("--") || t.startsWith("선명한 나라")) continue;
            if (t.startsWith("*") && !t.contains("특수 패배")) continue;
            Color c = null; String tag = null;
            if (t.startsWith("[공격]")) { c = Theme.RAVAGE; tag = "공격"; }
            else if (t.startsWith("[강화]")) { c = Theme.BUILD; tag = "강화"; }
            Table r = new Table();
            if (tag != null) {
                r.add(Ui.chip(theme, tag, Ui.dark(c, 0.6f), Color.WHITE)).top().left().padRight(6);
                r.add(Ui.wrap(theme, Ui.noAdj(t.substring(4).trim()), "small", null)).width(Ui.OW - 60).left();
            } else if (t.startsWith("*")) r.add(Ui.wrap(theme, t.substring(1).trim(), "dim", null)).width(Ui.OW).left();
            else r.add(Ui.wrap(theme, t, "small", Theme.TEXT_DIM)).width(Ui.OW).left();
            row(r, 4);
        }
    }

    // ---------------------------------------------------------------- 도움말 (주제 탭)
    private void help(final Snapshot snap, final String phaseHelp) {
        final Map<String, String> topics = Guide.topics(snap);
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
        Table box = new Table(); box.setBackground(theme.box(Theme.PANEL, Theme.LINE, 10)); box.pad(8);
        box.add(Ui.wrap(theme, text, "small", null)).width(Ui.OW - 16);
        row(box, 8);
        row(Ui.wrap(theme, "추천: 한 판에 5번 · 되돌리기: 라운드마다 3번, 지금 단계 안에서만 · PC: 숫자키 선택, Enter 계속, Esc 닫기", "dim", null), 8);
    }

    // ---------------------------------------------------------------- 설정
    private void settings() {
        final Profile p = host.profile();
        // 도움말 / 기록
        Table open = new Table();
        open.add(Ui.button(theme, "도움말", new Runnable() { public void run() { host.openHelp(); } })).growX().uniformX().height(52).pad(3);
        open.add(Ui.button(theme, "게임 기록", new Runnable() { public void run() { host.openLog(); } })).growX().uniformX().height(52).pad(3);
        row(open, 0);
        copyRow();
        // 처음 화면: 단판 대전과 불러오기 (첫 화면에는 길 고르기만 크게 둔다)
        if (host.atMenu()) {
            Table more = new Table();
            more.add(Ui.button(theme, "단판 대전", new Runnable() { public void run() { setVisible(false); host.openPractice(); } })).growX().uniformX().height(52).pad(3);
            more.add(Ui.button(theme, "불러오기", new Runnable() { public void run() { setVisible(false); host.openLoad(); } })).growX().uniformX().height(52).pad(3);
            row(Ui.section(theme, "연습 · 저장한 판"), 14);
            row(more, 4);
        }
        // 설명 말풍선
        row(Ui.section(theme, "설명 말풍선"), 14);
        Table ht = new Table();
        ht.add(Ui.button(theme, p.coachOn ? "켜짐" : "꺼짐", p.coachOn ? "recommended" : "choice", new Runnable() { public void run() { p.coachOn = !p.coachOn; changed(); } })).width(110).height(44);
        ht.add(Ui.label(theme, "처음 보는 것을 짧게 알려 줘요", "small", Theme.TEXT_DIM)).padLeft(10);
        ht.add().expandX();
        row(ht, 4);
        // 소리
        row(Ui.section(theme, "소리"), 14);
        Table snd = new Table();
        snd.add(Ui.button(theme, p.soundOn ? "켜짐" : "꺼짐", p.soundOn ? "recommended" : "choice", new Runnable() { public void run() { p.soundOn = !p.soundOn; changed(); } })).width(110).height(44);
        final Slider vol = new Slider(0, 1, 0.05f, false, theme.skin);
        vol.setValue(p.volume);
        final Label vl = Ui.label(theme, Math.round(p.volume * 100) + "%", "small", null);
        vol.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { p.volume = vol.getValue(); vl.setText(Math.round(p.volume * 100) + "%"); }
        });
        vol.addListener(new InputListener() {
            @Override public boolean touchDown(InputEvent e, float x, float y, int pt, int b) { return true; }
            @Override public void touchUp(InputEvent e, float x, float y, int pt, int b) { p.save(); }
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
            row(Ui.section(theme, "저장 (나중에 처음 화면의 설정 > 불러오기)"), 14);
            for (int i = 0; i < SaveStore.SLOTS; i++) {
                final int idx = i;
                SaveStore.Saved sv = host.slot(i);
                String label = armedSlot == i ? "저장 " + (i + 1) + ": 덮어쓸까요? 다시 누르면 확정"
                        : "저장 " + (i + 1) + ": " + (sv == null ? "빈 칸 (눌러서 저장)" : sv.info + (sv.time.isEmpty() ? "" : " · " + sv.time));
                TextButton b = Ui.button(theme, label, armedSlot == i ? "recommended" : "choice", new Runnable() { public void run() {
                    if (host.slot(idx) != null && armedSlot != idx) { armedSlot = idx; fill(SETTINGS, null, 0, null, null, true); return; }
                    armedSlot = -1;
                    boolean ok = host.saveSlot(idx);
                    fill(SETTINGS, null, 0, null, null, true);
                    title.setText(ok ? "설정 · 저장 " + (idx + 1) + "에 저장했어요" : "설정 · 첫 선택 뒤부터 저장할 수 있어요");
                } });
                b.getLabel().setWrap(true); b.getLabel().setAlignment(Align.left); b.getLabelCell().growX().pad(6, 8, 6, 8);
                row(b, 3);
            }
        }
        // 처음 화면으로
        if (host.inGame()) {
            row(Ui.section(theme, "게임"), 14);
            row(Ui.button(theme, "처음 화면으로 (진행은 저장됨)", "skip", new Runnable() { public void run() { setVisible(false); host.quitToMenu(); } }), 4);
            body.getCells().peek().height(48);
            // 테스트용 (출시 전에 뺌)
            row(Ui.button(theme, "테스트: 이번 판 승리 처리", "choice", new Runnable() { public void run() { setVisible(false); host.forceWin(); } }), 4);
            body.getCells().peek().height(44);
        }
    }
    /** '로그 복사' 버튼 + 결과 한 줄 (설정과 기록 창 맨 위). 토큰을 넣은 기기는 '로그 올리기', 올리지 못하면 다시 복사 */
    private String copyNote;
    private void copyRow() {
        final LogUpload up = host.upload();
        final Runnable again = new Runnable() { public void run() { if (isVisible() && (kind.equals(SETTINGS) || kind.equals(LOG))) fill(kind, null, 0, null, null, true); } };
        final boolean send = up.ready() && !up.failed;
        String note = up.note != null ? up.note : copyNote;
        Table t = new Table();
        t.add(Ui.button(theme, up.busy ? "올리는 중" : send ? "로그 올리기" : "로그 복사", "choice", new Runnable() { public void run() {
            if (up.busy) return;
            if (send) { copyNote = null; up.send(host.logText(), again); } else { up.failed = false; up.note = null; copyNote = host.copyLog(); }
            again.run();
        } })).width(130).height(44);
        t.add(Ui.wrap(theme, note != null ? note : send ? "최근 한 판 기록을 내 기록 저장소에 올려요" : "최근 한 판 기록을 짧게 줄여 복사해요", "small", note != null ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).width(Ui.OW - 150).left().padLeft(10);
        row(t, 4);
        if (!up.available() || !kind.equals(SETTINGS)) return;
        Table k = new Table();
        k.add(Ui.button(theme, up.ready() ? "토큰 지우기" : "토큰 넣기", "choice", new Runnable() { public void run() {
            if (up.busy) return;
            copyNote = null; if (up.ready()) up.forget(); else up.askToken(again);
            again.run();
        } })).width(130).height(44);
        k.add(Ui.wrap(theme, up.ready() ? "이 기기에만 저장돼 있어요" : "GitHub 토큰을 넣으면 복사 대신 올려요", "small", Theme.TEXT_DIM)).width(Ui.OW - 150).left().padLeft(10);
        row(k, 4);
    }

    private void changed() { host.profile().save(); fill(SETTINGS, null, 0, null, null, true); }

    // ---------------------------------------------------------------- 기록 (라운드별 접기)
    private List<String> lastLog;
    /** 지금 판의 기록 파일 위치 (게임 기록 창 맨 위에 보여 줌) */
    static volatile String logPath;
    private Actor focus;
    private void log(List<String> log) {
        if (log != null) lastLog = log; else log = lastLog;
        focus = null;
        copyRow();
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
            h.getLabel().setAlignment(Align.left);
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
