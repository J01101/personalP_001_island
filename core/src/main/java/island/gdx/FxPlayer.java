package island.gdx;

import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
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
    }

    /** 연출 빠르기 (설정의 "빠른 연출"). 읽을 글이 있는 배너는 그대로 둔다 */
    float speed = 1;
    private final MapView map;
    private final Host host;
    private List<GdxIo.Event> queue;
    private int index;
    private float timer;
    private Runnable done;
    private int lastLand = -2;
    private final TerrorShuffle shuffle;
    private final Theme theme;
    /** "누르면 연출 건너뛰기". 지도 위쪽 알림 줄에 놓는다 (MapArea.below) */
    final Table chip;
    /** 단계 시작 창 (라운드 시작·침략자 단계): 누를 때까지 연출을 멈춤 */
    private Table modal;
    private boolean waiting;
    private float modalTime, modalFor;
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
        Table chip = new Table() { @Override public void act(float dt) { super.act(dt); setVisible(FxPlayer.this.isVisible() && !waiting); } }; chip.setBackground(theme.tint(new Color(0, 0, 0, 0.55f)));
        chip.add(hint).pad(2, 10, 2, 10);
        chip.setTouchable(Touchable.disabled); chip.setVisible(false);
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

    /** flight: 지금 날아가는 카드 (없으면 null). 카드가 land 에 닿는 순간부터 사건을 보여 준다 */
    void play(List<GdxIo.Event> events, CardFlight flight, int land, Runnable whenDone) {
        queue = events; index = 0; timer = flight == null ? 0 : flight.remaining(); done = whenDone; lastLand = -2;
        map.cinemaStart();
        if (flight != null && land >= 0) { map.aim(land); lastLand = land; } // 카메라는 카드와 함께 먼저 간다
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
        super.act(waiting ? delta : delta * speed);
        if (!isVisible() || queue == null) return;
        if (waiting) { // 단계 시작 창: 잠시 보여 준 뒤 저절로 닫힘 (누르면 바로)
            modalTime += delta;
            if (modalTime >= modalFor) closeModal();
            return;
        }
        timer -= delta * speed;
        while (timer <= 0) {
            if (index >= queue.size()) { finish(); return; }
            GdxIo.Event e = queue.get(index++);
            host.showState(e.snap);
            if ("phase".equals(e.type)) { // 단계 시작: 창(누르면 계속) 또는 지도 위 띠
                String[] p = e.text.split("\\|", -1);
                if (p[0].equals("modal")) { openModal(p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : ""); return; }
                continue; // 단계 이름은 아래 칸의 단계 줄에 보임
            }
            float d = duration(e.type);
            if ("terror".equals(e.type) && e.snap != null) { // 공포 카드: 카드 섞기 → 한 장 뽑기
                shuffle.start(e.snap.terrorLeft + 1, e.snap.terrorEarned);
                d = TerrorShuffle.LENGTH;
            } else if (e.type.startsWith("draw_") || "blight_flip".equals(e.type)) { // 그 밖의 무작위 뽑기
                d = startDraw(e);
            } else {
                if (e.land >= 0 && e.land != lastLand) { d += 0.3f; lastLand = e.land; } // 다른 땅으로 카메라가 옮겨 가는 시간
                map.flash(e.land, e.to, color(e.type), e.text, (d + 0.5f) / speed);
            }
            hits(e);
            host.onEvent(e);
            timer += d;
        }
    }

    private static final String[] KINDS = {"침식Ⅲ", "piece_fort", "침식Ⅱ", "piece_town", "침식Ⅰ", "piece_explorer"};
    /** 큰 연출은 뜻이 있을 때만: 침식이 없어지면 깨지고, 버티면 흔들리고, 공격·얼룩을 막으면 방패 */
    private void hits(GdxIo.Event e) {
        if (e.land < 0) return;
        if ("prevented".equals(e.type)) { map.stamp(e.land, "token_defend"); return; }
        if (!"destroy".equals(e.type) && !"hurt".equals(e.type)) return;
        for (int i = 0; i < KINDS.length; i += 2) if (e.text.startsWith(KINDS[i])) {
            if ("hurt".equals(e.type)) map.shake(e.land, KINDS[i + 1]);
            else { String n = e.text.replaceAll("\\D", ""); map.shatter(e.land, KINDS[i + 1], n.isEmpty() ? 1 : Integer.parseInt(n)); }
            return;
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
            case "draw_event": shuffle.start(Theme.EVENT, "이벤트", "이벤트 카드 " + left + "장 중 1장", name, face, left, 1, 2.0f); break;
            case "draw_invader": shuffle.start(Theme.ENEMY, "현실 카드", "현실 덱에서 1장" + (e.snap != null && e.snap.route != null ? "" : " (남은 " + left + "장)"), name, face, left, 1, 1.9f); break;
            case "draw_reward": shuffle.start(Theme.FEAR, "혼란 보상", "보상 더미에서 3장", "3장 중 1장을 고르세요", null, left, 3, 1.6f); break;
            case "draw_power": shuffle.start(Theme.HIGHLIGHT, name, "능력 카드 더미에서 4장", "4장 중 1장을 고르세요", null, left, 4, 1.8f); break;
            default: shuffle.start(Theme.ENEMY, "얼룩 카드가 뒤집혀요", "선명한 나라의 얼룩이 다 떨어졌어요", "바랜 나라: " + name, face, 1, 1, 2.2f); break;
        }
        return shuffle.length();
    }
    private static int parseInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception x) { return 5; } }

    private void openModal(String title, String lines) {
        waiting = true; modalTime = 0;
        List<String> notes = new java.util.ArrayList<>(); // 공격·강화 지형은 위쪽 책갈피에 늘 보인다
        for (String ln : lines.split("\n")) { String s = ln.trim(); if (!s.isEmpty() && !s.endsWith("순서") && !s.matches("(이번 )?(공격|강화): .*")) notes.add(s); }
        modalFor = notes.isEmpty() ? 0.9f : notes.size() == 1 && (notes.get(0).startsWith(island.engine.Game.LAST_ROUND) || title.endsWith("되찾음!")) ? 1.6f : MODAL_SECONDS;
        modal = new Table();
        modal.setBackground(theme.paper.page(5));
        Label t = new Label(title, theme.skin, "headBig"); t.setColor(title.startsWith("앨리스") ? NoticePopup.SCENE : Theme.HIGHLIGHT); t.setAlignment(Align.center);
        modal.add(t).growX().pad(12, 16, notes.isEmpty() ? 14 : 4, 16).row();
        for (int i = 0; i < notes.size(); i++) {
            Label l = new Label(notes.get(i), theme.skin, "default"); l.setWrap(true); l.setAlignment(Align.center);
            modal.add(l).width(Ui.VW - 90).pad(2, 16, i == notes.size() - 1 ? 14 : 2, 16).row();
        }
        theme.paper.ink(modal);
        modal.pack();
        modal.setWidth(notes.isEmpty() ? 300 : Ui.VW - 60); modal.invalidate(); modal.pack(); modal.setWidth(notes.isEmpty() ? 300 : Ui.VW - 60);
        modal.setPosition((getWidth() - modal.getWidth()) / 2, getHeight() * 0.55f - modal.getHeight() / 2);
        modal.setTouchable(Touchable.disabled); // 누르면 FxPlayer 가 받아서 닫음
        modal.getColor().a = 0;
        modal.addAction(Actions.fadeIn(0.2f));
        addActor(modal);
    }
    private void closeModal() {
        waiting = false;
        if (modal != null) { modal.remove(); modal = null; }
        timer = 0;
    }

    /** 남은 연출을 건너뛰고 마지막 상태로 (단, 뒤에 단계 시작 창이 있으면 거기서 멈춤) */
    void skip() {
        if (!isVisible() || queue == null) return;
        for (int k = index; k < queue.size(); k++) {
            GdxIo.Event e = queue.get(k);
            if ("phase".equals(e.type)) {
                if (!e.text.startsWith("modal")) continue;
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
