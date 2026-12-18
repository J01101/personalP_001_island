package island.gdx;

import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 지도 사건 연출 재생기. 게임이 넘겨준 사건(탐험, 건설, 약탈, 황폐, 파괴, 이동, 공포 ...)을
 * 하나씩 지도 위에서 깜빡임·글자·이동 표시로 보여 주고, 그 사건 직후 상태로 지도와 위쪽 막대를 바꾼다.
 * 재생 중에는 화면 입력을 막고, 누르면 남은 연출을 건너뛰고 마지막 상태로 간다.
 */
class FxPlayer extends Table {
    interface Host {
        /** 사건 직후 상태를 지도/위쪽 막대에 반영 */
        void showState(Snapshot s);
        /** 사건 하나가 시작될 때 (소리·진동) */
        void onEvent(GdxIo.Event e);
        /** 지도 위 단계 띠 글자 ("" = 숨김) */
        void banner(String text);
    }

    private final MapView map;
    private final Host host;
    private List<GdxIo.Event> queue;
    private int index;
    private float timer;
    private Runnable done;
    private int lastLand = -2;
    private final TerrorShuffle shuffle;
    private final Theme theme;
    private final Table chip;
    /** 단계 시작 창 (라운드 시작·침략자 단계): 누를 때까지 연출을 멈춤 */
    private Table modal;
    private boolean waiting;
    private float modalTime;
    /** 단계 시작 창이 떠 있는 시간 (2026-12-18 사용자: 매번 누르지 않고 몇 초 뒤 자동으로) */
    static final float MODAL_SECONDS = 2.5f;

    FxPlayer(Theme theme, MapView map, Host host) {
        this.map = map; this.host = host;
        setFillParent(true);
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) {
            if (waiting) { closeModal(); return; }
            skip(); } });
        Label hint = new Label("누르면 연출 건너뛰기", theme.skin, "dim");
        hint.setAlignment(Align.center);
        Table chip = new Table(); chip.setBackground(theme.tint(new Color(0, 0, 0, 0.55f)));
        chip.add(hint).pad(2, 10, 2, 10);
        add(chip).expand().top().padTop(150);
        this.chip = chip;
        shuffle = new TerrorShuffle(theme);
        addActor(shuffle); // 칸 배치 밖에서 화면 전체에 그림
        this.theme = theme;
        setVisible(false);
    }

    boolean playing() { return isVisible(); }
    /** 단계 시작 창이 떠서 누르기를 기다리는 중인지 */
    boolean waitingTap() { return waiting; }
    /** 창 닫기 (Enter·자동 진행) */
    void tap() { if (waiting) closeModal(); }

    void play(List<GdxIo.Event> events, Runnable whenDone) {
        queue = events; index = 0; timer = 0; done = whenDone; lastLand = -2;
        map.cinemaStart();
        setVisible(true);
        toFront();
    }

    /** 사건 종류별 보여 주는 시간(초) */
    static float duration(String type) {
        switch (type) {
            // 2026-12-17: 상황 파악이 어렵다 해서 조금씩 길게 (+약 20%)
            case "fear": case "defend": case "add": case "presence": return 0.55f;
            case "ravage": case "blight": case "terror": case "presence_lost": return 1.1f;
            case "move": return 1.0f;
            default: return 0.75f;
        }
    }

    static Color color(String type) {
        switch (type) {
            case "explore": return Theme.EXPLORE;
            case "build": case "upgrade": return Theme.BUILD;
            case "ravage": case "presence_lost": return Theme.RAVAGE;
            case "blight": return Color.valueOf("8a5a3a");
            case "native_lost": return Color.valueOf("ff9a5a");
            case "destroy": case "downgrade": case "prevented": case "heal": case "blocked": return Color.valueOf("7fe08a");
            case "move": return Color.valueOf("7fd8ff");
            case "fear": case "terror": return Theme.FEAR;
            case "defend": return Color.valueOf("6fa8ff");
            case "strike": return Theme.NATIVE;
            default: return Theme.HIGHLIGHT;
        }
    }

    @Override public void act(float delta) {
        super.act(delta);
        if (!isVisible() || queue == null) return;
        if (waiting) { // 단계 시작 창: 잠시 보여 준 뒤 저절로 닫힘 (누르면 바로)
            modalTime += delta;
            if (modalTime >= MODAL_SECONDS) closeModal();
            return;
        }
        timer -= delta;
        while (timer <= 0) {
            if (index >= queue.size()) { finish(); return; }
            GdxIo.Event e = queue.get(index++);
            host.showState(e.snap);
            if ("phase".equals(e.type)) { // 단계 시작: 창(누르면 계속) 또는 지도 위 띠
                String[] p = e.text.split("\\|", -1);
                if (p[0].equals("modal")) { host.banner(""); openModal(p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : ""); return; }
                host.banner(p.length > 1 ? p[1] : "");
                continue;
            }
            float d = duration(e.type);
            if ("terror".equals(e.type) && e.snap != null) { // 공포 카드: 카드 섞기 → 한 장 뽑기
                shuffle.start(e.snap.terrorLeft + 1, e.snap.terrorEarned);
                d = TerrorShuffle.LENGTH;
            } else if (e.type.startsWith("draw_") || "blight_flip".equals(e.type)) { // 그 밖의 무작위 뽑기
                d = startDraw(e);
            } else {
                if (e.land >= 0 && e.land != lastLand) { d += 0.3f; lastLand = e.land; } // 다른 땅으로 카메라가 옮겨 가는 시간
                map.flash(e.land, e.to, color(e.type), e.text, d + 0.5f);
            }
            host.onEvent(e);
            timer += d;
        }
    }

    /**
     * 뽑기 연출 시작. 게임이 보내는 글: "제목|더미 장수|앞면 글자" (앞면 없으면 비움).
     * draw_event 이벤트 카드, draw_invader 침략자 카드, draw_power 새 능력 후보(4장 펼침), blight_flip 황폐 카드
     */
    private float startDraw(GdxIo.Event e) {
        String[] p = e.text.split("\\|", -1);
        String name = p[0]; int left = p.length > 1 ? parseInt(p[1]) : 5; String face = p.length > 2 && !p[2].isEmpty() ? p[2] : null;
        switch (e.type) {
            case "draw_event": shuffle.start(Theme.EXPLORE, "이벤트", "이벤트 카드 " + left + "장 중 1장", name, face, left, 1, 2.0f); break;
            case "draw_invader": shuffle.start(Theme.RAVAGE, "침략자 카드", "침략자 덱에서 1장 (남은 " + left + "장)", name, face, left, 1, 1.9f); break;
            case "draw_reward": shuffle.start(Theme.FEAR, "공포 보상", "보상 더미에서 3장", "3장 중 1장을 고르세요", null, left, 3, 1.6f); break;
            case "draw_power": shuffle.start(Theme.HIGHLIGHT, name, "능력 카드 더미에서 4장", "4장 중 1장을 고르세요", null, left, 4, 1.8f); break;
            default: shuffle.start(Theme.BUILD, "황폐 카드가 뒤집혀요", "건강한 섬의 황폐가 다 떨어졌어요", "병든 섬: " + name, face, 1, 1, 2.2f); break;
        }
        return shuffle.length();
    }
    private static int parseInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception x) { return 5; } }

    private void openModal(String title, String lines) {
        waiting = true; modalTime = 0;
        chip.setVisible(false);
        modal = new Table();
        modal.setBackground(theme.tint(new Color(0.05f, 0.06f, 0.09f, 0.96f)));
        Color c = title.startsWith("침략자") ? Theme.RAVAGE : Theme.HIGHLIGHT;
        Table stripe = new Table(); stripe.setBackground(theme.tint(c));
        modal.add(stripe).growX().height(6).row();
        Label t = new Label(title, theme.skin, "big"); t.setColor(c); t.setAlignment(Align.center);
        modal.add(t).growX().pad(16, 16, 8, 16).row();
        for (String ln : lines.split("\n")) {
            if (ln.trim().isEmpty()) continue;
            Label l = new Label(ln, theme.skin, "default"); l.setWrap(true); l.setAlignment(Align.center);
            modal.add(l).width(Ui.VW - 90).pad(2, 16, 2, 16).row();
        }
        Label tap = new Label("잠시 후 계속 (누르면 바로)", theme.skin, "dim"); tap.setAlignment(Align.center);
        modal.add(tap).growX().pad(12, 16, 12, 16).row();
        modal.pack();
        modal.setWidth(Ui.VW - 60); modal.invalidate(); modal.pack(); modal.setWidth(Ui.VW - 60);
        modal.setPosition((getWidth() - modal.getWidth()) / 2, getHeight() * 0.55f - modal.getHeight() / 2);
        modal.setTouchable(Touchable.disabled); // 누르면 FxPlayer 가 받아서 닫음
        modal.getColor().a = 0;
        modal.addAction(com.badlogic.gdx.scenes.scene2d.actions.Actions.fadeIn(0.2f));
        addActor(modal);
    }
    private void closeModal() {
        waiting = false;
        chip.setVisible(true);
        if (modal != null) { modal.remove(); modal = null; }
        timer = 0;
    }

    /** 남은 연출을 건너뛰고 마지막 상태로 (단, 뒤에 단계 시작 창이 있으면 거기서 멈춤) */
    void skip() {
        if (!isVisible() || queue == null) return;
        for (int k = index; k < queue.size(); k++) {
            GdxIo.Event e = queue.get(k);
            if ("phase".equals(e.type)) {
                if (!e.text.startsWith("modal")) { host.banner(e.text.split("\\|", -1).length > 1 ? e.text.split("\\|", -1)[1] : ""); continue; }
                if (k > 0) host.showState(queue.get(k - 1).snap);
                map.clearFx(); shuffle.stop();
                index = k; timer = 0;
                return;
            }
        }
        if (!queue.isEmpty()) host.showState(queue.get(queue.size() - 1).snap);
        map.clearFx();
        shuffle.stop();
        map.cinemaEnd(true);
        finish();
    }

    private void finish() {
        if (waiting) closeModal();
        map.cinemaEnd(false);
        setVisible(false);
        queue = null;
        Runnable r = done; done = null;
        if (r != null) r.run();
    }
}
