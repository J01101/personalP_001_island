package island.gdx;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;

import island.engine.Game;
import island.engine.Io;
import island.engine.Setup;
import island.engine.Snapshot;

/**
 * 시각 프로토타입의 진입점. PC/안드로이드/iOS 가 모두 이 클래스를 띄운다.
 * 여기서는 조각들을 이어 붙이고, 게임 스레드·저장·자동 진행·키 입력만 맡는다.
 *
 *  ┌ TopBar      라운드·공포·황폐·침략 트랙
 *  ├ MapArea     육각 지도 + 범례/땅 정보 줄
 *  ├ PromptPanel 진행 메시지·질문·선택지 (높이 고정)
 *  ├ HandPanel   정령 탭·트랙·부채꼴 손패
 *  └ 버튼 줄     추천 / 예보 / 정령 / 도움말 / 기록 / 자동
 *  덮개: InfoOverlay(예보·정령·도움말·기록), CardPopup, PickPanel, InvaderPopup, StartScreen
 *
 * 색·글꼴은 Theme, 크기는 Ui, 그림 교체는 assets/images (README 참고).
 */
public class IslandApp extends ApplicationAdapter {
    /** 0 이면 매번 다른 판. */
    public long seed = 0;
    /** true 면 시작하자마자 기본 설정으로 자동 진행 (시연/점검용). */
    public boolean startAuto = false;
    /** 자동 진행 간격(초) */
    public float autoDelay = 0.6f;

    private Theme theme;
    private Stage stage;
    private ShapeRenderer sr;
    private GdxIo io;
    private Ui.Layout lay;
    private Setup.Catalog catalog;
    private final SaveStore save = new SaveStore();
    private final LinkedBlockingQueue<GameSpec> startQueue = new LinkedBlockingQueue<>();
    private volatile List<Integer> resumeAnswers;

    // 화면 조각
    private TopBar topBar;
    private MapArea mapArea;
    private PromptPanel prompt;
    private HandPanel handPanel;
    private CardPopup cardPopup;
    private PickPanel pickPanel;
    private InvaderPopup invPopup;
    private InfoOverlay info;
    private StartScreen start;
    private TextButton autoButton;

    // 상태
    private boolean auto; private float autoTimer;
    private GdxIo.Request shown;
    private Snapshot snap;
    private int viewSpirit = 0, lastCurrent = -2;
    private final ArrayList<String> log = new ArrayList<>();

    @Override public void create() {
        float w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
        // 화면 배율대로 글꼴을 만들어 작은 창에서도, 고해상도 폰에서도 또렷하게
        theme = new Theme(Math.max(0.5f, Math.min(w / Ui.VW, h / Ui.VH)));
        lay = new Ui.Layout(Math.max(Ui.VH, Ui.VW * h / w));
        sr = new ShapeRenderer();
        stage = new Stage(new ExtendViewport(Ui.VW, Ui.VH));
        Gdx.input.setInputProcessor(stage);
        Gdx.input.setCatchKey(Input.Keys.BACK, true);
        catalog = Setup.catalog(new GdxData());
        io = new GdxIo();
        buildUi();
        startGameThread();
        if (startAuto) {
            setAuto(true);
            GameSpec g = start.defaultSpec();
            if (catalog.spirits.size() > 1 && g.spiritIds.size() < 2) g.spiritIds.add(catalog.spirits.get(1).id);
            g.hints = false;
            begin(g);
        } else showStartMenu();
    }

    // ================================================================ 게임 스레드
    private void startGameThread() {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    while (true) {
                        GameSpec spec;
                        try { spec = startQueue.take(); } catch (InterruptedException e) { return; }
                        final List<Integer> prev = resumeAnswers; resumeAnswers = null;
                        runOne(spec, prev);
                        Gdx.app.postRunnable(new Runnable() { public void run() { showStartMenu(); } });
                    }
                } catch (GdxIo.Shutdown ignored) { }
            }
        }, "game-logic");
        t.setDaemon(true);
        t.start();
    }

    /** 한 판 진행 (게임 스레드). 매 선택마다 저장하고, 끝나면 저장을 지운다. */
    private void runOne(final GameSpec spec, List<Integer> prev) {
        boolean resumed = prev != null;
        try {
            io.game = null;
            io.println("================ 새 게임 ================");
            final Game g = spec.build(new GdxData(), io);
            io.startRecording(prev, new GdxIo.Recorder() {
                @Override public void answered(List<Integer> all) {
                    save.save(spec, all, "라운드 " + g.round + " · " + String.join(", ", g.spiritNames()));
                }
            });
            g.run();
            io.stopRecording();
            save.delete();
            Io.Ask a = new Io.Ask((g.won ? "승리! " : "패배... ") + g.result + "\n(결과 요약은 위 진행 메시지와 기록에 있습니다)");
            a.kind = GdxIo.KIND_END;
            a.labels.add("처음 화면으로");
            io.ask(a);
        } catch (GdxIo.Shutdown e) {
            throw e;
        } catch (Throwable t) {
            io.stopRecording();
            if (resumed) save.delete(); // 이어하기가 맞지 않으면 (데이터가 바뀐 경우 등) 저장을 버린다
            io.println("\n[오류] " + t);
            for (StackTraceElement el : t.getStackTrace()) io.println("    at " + el);
            Gdx.app.error("island", "game thread", t);
            Io.Ask a = new Io.Ask("오류가 났습니다. 기록 버튼으로 내용을 확인할 수 있습니다." + (resumed ? " 저장된 판을 이어갈 수 없어 지웠습니다." : ""));
            a.kind = GdxIo.KIND_END;
            a.labels.add("처음 화면으로");
            io.ask(a);
        }
    }

    /** 시작 화면에서 판을 고르면 */
    private void begin(GameSpec spec) {
        if (spec.seed == 0) spec.seed = seed != 0 ? seed : System.nanoTime();
        save.delete();
        info.resetLog();
        start.setVisible(false);
        startQueue.offer(spec);
    }

    private void resumeSaved() {
        SaveStore.Saved s = save.load();
        if (s == null || s.spec == null) { save.delete(); showStartMenu(); return; }
        resumeAnswers = s.answers;
        info.resetLog();
        start.setVisible(false);
        startQueue.offer(s.spec);
    }

    private void showStartMenu() {
        clearBoard();
        String resume = null;
        if (save.exists()) { SaveStore.Saved s = save.load(); if (s != null) resume = s.info.isEmpty() ? "진행 중인 판" : s.info; }
        start.showMenu(resume);
    }

    // ================================================================ 화면 구성
    private void buildUi() {
        Table root = new Table();
        root.setFillParent(true);
        root.setBackground(theme.tint(Theme.BG));
        stage.addActor(root);

        topBar = new TopBar(theme);
        root.add(topBar).growX().row();
        mapArea = new MapArea(theme, sr, this, lay);
        root.add(mapArea).grow().minHeight(0).minWidth(0).row();
        prompt = new PromptPanel(theme, this, lay);
        root.add(prompt).growX().height(lay.midH).row(); // 높이 고정: 선택지 수가 바뀌어도 지도가 흔들리지 않게
        handPanel = new HandPanel(theme, this, lay);
        root.add(handPanel).growX().row();

        Table buttons = new Table();
        buttons.setBackground(theme.tint(Theme.PANEL));
        buttons.defaults().growX().uniformX().height(46).pad(3);
        buttons.add(Ui.button(theme, "추천", new Runnable() { public void run() { showHint(); } }));
        buttons.add(Ui.button(theme, "예보", new Runnable() { public void run() { toggleInfo(InfoOverlay.FORECAST); } }));
        buttons.add(Ui.button(theme, "정령", new Runnable() { public void run() { toggleInfo(InfoOverlay.SPIRIT); } }));
        buttons.add(Ui.button(theme, "도움말", new Runnable() { public void run() { toggleInfo(InfoOverlay.HELP); } }));
        buttons.add(Ui.button(theme, "기록", new Runnable() { public void run() { toggleInfo(InfoOverlay.LOG); } }));
        autoButton = Ui.button(theme, "자동", new Runnable() { public void run() { setAuto(!auto); } });
        buttons.add(autoButton);
        root.add(buttons).growX();

        info = new InfoOverlay(theme); stage.addActor(info);
        pickPanel = new PickPanel(theme, this); stage.addActor(pickPanel);
        cardPopup = new CardPopup(theme); stage.addActor(cardPopup);
        invPopup = new InvaderPopup(theme); stage.addActor(invPopup);
        start = new StartScreen(theme, catalog, new StartScreen.Listener() {
            @Override public void start(GameSpec spec) { begin(spec); }
            @Override public void resume() { resumeSaved(); }
        });
        stage.addActor(start);

        // ---- 키보드 (PC): 숫자 = 선택, 0 = 건너뛰기, Enter/Space = 계속, Esc/뒤로 = 창 닫기, A = 자동
        stage.addListener(new InputListener() {
            @Override public boolean keyDown(InputEvent event, int keycode) {
                boolean back = keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK;
                if (back && cardPopup.isVisible()) { cardPopup.close(); return true; }
                if (back && invPopup.isVisible()) { invPopup.setVisible(false); return true; }
                if (back && info.isVisible()) { info.setVisible(false); return true; }
                if (back) return true; // 안드로이드 뒤로 버튼으로 앱이 바로 꺼지지 않게
                if (start.isVisible()) return false;
                if (keycode == Input.Keys.A) { setAuto(!auto); return true; }
                GdxIo.Request r = shown;
                if (r == null) return false;
                if ((keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) && (r.pause || GdxIo.KIND_END.equals(r.ask.kind))) { io.answer(r, 0); return true; }
                int n = -1;
                if (keycode >= Input.Keys.NUM_0 && keycode <= Input.Keys.NUM_9) n = keycode - Input.Keys.NUM_0;
                if (keycode >= Input.Keys.NUMPAD_0 && keycode <= Input.Keys.NUMPAD_9) n = keycode - Input.Keys.NUMPAD_0;
                if (n < 0) return false;
                if (n == 0 && r.ask.skipLabel != null) { io.answer(r, -1); return true; }
                if (r.ask.keys == null && n >= 1 && n <= r.ask.labels.size()) { io.answer(r, n - 1); return true; }
                return false;
            }
        });
    }

    // ================================================================ 갱신
    @Override public void render() {
        float dt = Gdx.graphics.getDeltaTime();
        List<String> lines = io.drainLines();
        if (lines != null) {
            for (String s : lines) Collections.addAll(log, s.split("\n", -1));
            while (log.size() > 1500) log.remove(0);
            if (info.isVisible() && info.kind.equals(InfoOverlay.LOG)) info.fill(InfoOverlay.LOG, snap, viewSpirit, null, log, true);
        }
        GdxIo.Request r = io.pending();
        if (r != shown) {
            shown = r; autoTimer = 0;
            if (r != null) show(r);
            else prompt.disable();
        }
        invPopup.tick(dt);
        if (auto && shown != null && !invPopup.isVisible() && !start.isVisible() && (autoTimer += dt) >= autoDelay) {
            if (GdxIo.KIND_END.equals(shown.ask.kind)) setAuto(false);
            else {
                int c = Io.recommended(shown.ask);
                if (c == -2) c = shown.ask.labels.isEmpty() ? -1 : 0;
                io.answer(shown, c);
            }
        }
        ScreenUtils.clear(Theme.BG);
        stage.act(Math.min(dt, 1 / 30f));
        stage.draw();
    }

    private void clearBoard() {
        snap = null; lastCurrent = -2; viewSpirit = 0;
        mapArea.map.setSnapshot(null);
        topBar.resetInfo();
        handPanel.update(null, null, 0);
        mapArea.setTitleVisible(true);
    }

    private void show(GdxIo.Request r) {
        if (r.snap != null) { snap = r.snap; updateBoard(); }
        else if (snap != null) clearBoard();
        mapArea.setTitleVisible(snap == null);
        mapArea.map.setRecommended(-1);
        cardPopup.close();
        if (r.invader != null) invPopup.show(r.invader);
        pickPanel.setVisible(false);
        if (Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null) pickPanel.show(r);
        prompt.show(r);
        mapArea.map.setSelectable(Io.KIND_LAND.equals(r.ask.kind) ? r.ask.keys : null);
        if (Io.KIND_LAND.equals(r.ask.kind)) mapArea.map.focus(r.ask.keys);
        updateHand();
    }

    private void updateBoard() {
        Snapshot s = snap;
        topBar.update(s);
        mapArea.map.setSnapshot(s);
        if (s.current >= 0 && s.current != lastCurrent) {
            viewSpirit = s.current;
            // 차례가 바뀌면 그 정령의 존재가 있는 곳으로 지도 이동
            List<Integer> mine = new ArrayList<>();
            for (Snapshot.LandView l : s.lands) if (l.presence[s.current] > 0) mine.add(l.id);
            mapArea.map.focus(mine);
        }
        lastCurrent = s.current;
        if (viewSpirit >= s.spirits.size()) viewSpirit = 0;
        if (info.isVisible() && (info.kind.equals(InfoOverlay.SPIRIT) || info.kind.equals(InfoOverlay.FORECAST)))
            info.fill(info.kind, snap, viewSpirit, null, null, true);
    }

    private void updateHand() { handPanel.update(snap, shown, viewSpirit); }

    // ================================================================ 조각들이 부르는 동작
    void answer(GdxIo.Request r, int idx) { if (r != null) io.answer(r, idx); }

    void pickLand(int id) {
        GdxIo.Request r = shown;
        if (r == null || r.ask.keys == null || !Io.KIND_LAND.equals(r.ask.kind)) return;
        int i = r.ask.keys.indexOf(id);
        if (i >= 0) io.answer(r, i);
    }

    private void pickCard(String id) {
        GdxIo.Request r = shown;
        if (r == null || r.ask.ids == null) return;
        int i = r.ask.ids.indexOf(id);
        if (i >= 0) io.answer(r, i);
    }

    void selectSpirit(int idx) {
        viewSpirit = idx; updateHand();
        if (info.isVisible() && info.kind.equals(InfoOverlay.SPIRIT)) info.fill(InfoOverlay.SPIRIT, snap, viewSpirit, null, null, true);
    }

    private boolean playable(Snapshot.CardView c) {
        GdxIo.Request r = shown;
        return r != null && Io.KIND_CARD.equals(r.ask.kind) && r.ask.ids != null && r.ask.ids.contains(c.id) && snap != null && viewSpirit == snap.current;
    }

    /** 손패 카드를 눌렀을 때: 위에 크게 보여 주고, 지금 낼 수 있으면 '이 카드 내기' 버튼. */
    void openHandCard(CardView small) { openHandCard(small, null); }
    private void openHandCard(CardView small, String note) {
        final String id = small.card.id;
        boolean ok = playable(small.card);
        handPanel.fan.setRaised(small);
        cardPopup.open(small.card, ok, ok ? "이 카드 내기" : null, new Runnable() { public void run() { pickCard(id); } }, note,
                new Runnable() { public void run() { handPanel.fan.setRaised(null); } });
    }

    void openPick() { if (shown != null && Io.KIND_PICK.equals(shown.ask.kind)) pickPanel.show(shown); }

    void openPickCard(final GdxIo.Request r, final int idx, String reason) {
        cardPopup.open(r.ask.cards.get(idx), true, "이 카드 고르기", new Runnable() { public void run() { pickPanel.setVisible(false); io.answer(r, idx); } },
                reason != null ? "추천 카드\n이유: " + reason : null, null);
    }

    /** 추천: 선택지를 강조하고, 땅이면 지도에서, 카드면 손패/카드 창에서 크게 보여 준다. */
    void showHint() {
        GdxIo.Request r = shown;
        if (r == null) return;
        int b = Io.recommended(r.ask);
        if (b == -2) { prompt.showHint(-2, "이 선택에는 정해진 추천이 없습니다."); return; }
        String reason = b == -1 ? r.ask.skipReason : (r.ask.reasons != null ? r.ask.reasons[b] : null);
        if (Io.KIND_CARD.equals(r.ask.kind) && b >= 0 && r.ask.ids != null && snap != null) {
            if (viewSpirit != snap.current) { viewSpirit = snap.current; updateHand(); }
            String id = r.ask.ids.get(b);
            for (CardView c : handPanel.fan.cards()) if (c.card.id.equals(id)) { openHandCard(c, "추천 카드" + (reason != null ? "\n이유: " + reason : "")); break; }
        }
        if (Io.KIND_LAND.equals(r.ask.kind) && b >= 0 && r.ask.keys != null) mapArea.map.setRecommended(r.ask.keys.get(b));
        if (Io.KIND_PICK.equals(r.ask.kind) && b >= 0 && r.ask.cards != null) { pickPanel.show(r); openPickCard(r, b, reason); }
        prompt.showHint(b, "추천: " + (b == -1 ? r.ask.skipLabel : PromptPanel.optionText(r.ask, b)) + (reason != null ? "\n이유: " + reason : ""));
    }

    private void toggleInfo(String kind) {
        if (info.isVisible() && info.kind.equals(kind)) { info.setVisible(false); return; }
        info.fill(kind, snap, viewSpirit, shown != null ? shown.help : null, log, false);
    }

    public void setAuto(boolean on) {
        auto = on;
        if (autoButton != null) autoButton.setStyle(theme.skin.get(on ? "recommended" : "default", TextButton.TextButtonStyle.class));
    }

    @Override public void resize(int width, int height) { stage.getViewport().update(width, height, true); }

    @Override public void dispose() {
        if (io != null) io.shutdown();
        stage.dispose(); sr.dispose(); theme.dispose();
    }
}
