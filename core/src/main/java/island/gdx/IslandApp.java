package island.gdx;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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

import island.engine.Campaign;
import island.engine.Game;
import island.engine.PlayRecord;
import island.engine.Io;
import island.engine.Setup;
import island.engine.Snapshot;

/**
 * 시각 프로토타입의 진입점. PC/안드로이드/iOS 가 모두 이 클래스를 띄운다.
 * 여기서는 조각들을 이어 붙이고, 게임 스레드·저장·키 입력만 맡는다.
 *
 *  ┌ TopBar      라운드·공포·황폐·침략 트랙
 *  ├ MapArea     육각 지도 + 범례/땅 정보 줄
 *  ├ PromptPanel 진행 메시지·질문·선택지 (높이 고정)
 *  ├ HandPanel   정령 탭·트랙·부채꼴 손패
 *  └ 버튼 줄     추천 / 예보 / 정령 / 되돌리기 / 설정(도움말·기록·소리·진동·글자 크기)
 *  덮개: InfoOverlay(예보·정령·도움말·기록·설정), CardPopup, PickPanel, NoticePopup(안내·침략자 결과), StartScreen
 *
 * 색·글꼴은 Theme, 크기는 Ui, 그림 교체는 assets/images (README 참고).
 */
public class IslandApp extends ApplicationAdapter {
    /** 0 이면 매번 다른 판. */
    public long seed = 0;
    /** 개발 점검용: true 면 시작하자마자 기본 설정으로 추천 수를 자동 진행 (화면에는 자동 버튼 없음, PC 실행 인자 --auto). */
    public boolean startAuto = false;
    /** 개발 점검용: --auto 판 설정 덮어쓰기 "난이도,적대세력id,단계,정령id+정령id" (예: 2,guild,2,ember) */
    public String autoSpec;
    /** 자동 진행 간격(초) */
    public float autoDelay = 0.6f;

    private Theme theme;
    private Stage stage;
    private ShapeRenderer sr;
    private GdxIo io;
    private Ui.Layout lay;
    private Setup.Catalog catalog;
    private final SaveStore save = new SaveStore();
    private final StartQueue<GameSpec> startQueue = new StartQueue<>();
    private volatile List<Integer> resumeAnswers;

    // 화면 조각
    private TopBar topBar;
    /** 지도 위 작은 말풍선: 추천 이유, 침략 안내바 설명 */
    private HintBubble bubble;
    private MapArea mapArea;
    private PromptPanel prompt;
    /** 지도 아래쪽에 겹치는 한 줄 안내 띠의 대략 높이 (지도 내용은 그 위에 맞춤) */
    static final float PROMPT_BAND = 100;
    private HandPanel handPanel;
    private CardPopup cardPopup;
    private PickPanel pickPanel;
    private NoticePopup notice;
    /** 처음 보는 규칙 안내 창 (게임 진행과 따로, 눌러서 닫음) */
    private NoticePopup tipPopup;
    private LandPopup landPopup;
    private volatile GameSpec curSpec;
    private final java.util.ArrayDeque<String[]> tipQueue = new java.util.ArrayDeque<>();
    private FxPlayer fx;
    private TextButton undoButton;
    private PreviewBox previewBox;
    private ResultScreen resultScreen;
    /** 캠페인 판이 끝나면 처음 화면 대신 지역 지도로. 되찾은 지역의 장면 글 */
    /** 판 시작 때 띄울 지역 이름 (첫 화면 상태가 오면 띄우고 비움) */
    private volatile String pendingTitle;
    private volatile boolean backToCampaign; private volatile String campaignStory = "";
    private final Profile profile = new Profile();
    private volatile Profile.Result pendingResult;
    private Sfx sfx;
    private TensionOverlay tension;
    private InfoOverlay info;
    private StartScreen start;

    // 상태
    private boolean auto; private float autoTimer;
    private GdxIo.Request shown;
    private Snapshot snap;
    private int viewSpirit = 0, lastCurrent = -2;
    /** 되돌리기는 라운드마다 UNDO_PER_ROUND 번까지 (되돌려서 앞 라운드로 가도 횟수는 다시 차지 않음) */
    static final int UNDO_PER_ROUND = 5;
    private int undoRound = -1, undoLeft = UNDO_PER_ROUND, undoShown = -1;
    private final ArrayList<String> log = new ArrayList<>();

    @Override public void create() {
        float w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
        // 화면 배율대로 글꼴을 만들어 작은 창에서도, 고해상도 폰에서도 또렷하게
        profile.load();
        theme = new Theme(Math.max(0.5f, Math.min(w / Ui.VW, h / Ui.VH)), profile.textScale);
        lay = new Ui.Layout(Math.max(Ui.VH, Ui.VW * h / w));
        sr = new ShapeRenderer();
        stage = new Stage(new ExtendViewport(Ui.VW, Ui.VH));
        Gdx.input.setInputProcessor(stage);
        Gdx.input.setCatchKey(Input.Keys.BACK, true);
        catalog = Setup.catalog(new GdxData());
        sfx = new Sfx(profile);
        Ui.clickSound = new Runnable() { public void run() { sfx.play("click", 0.5f); } };
        io = new GdxIo();
        buildUi();
        startGameThread();
        if (startAuto) {
            auto = true;
            GameSpec g = start.defaultSpec();
            if (catalog.spirits.size() > 1 && g.spiritIds.size() < 2) g.spiritIds.add(catalog.spirits.get(1).id);
            g.hints = false;
            if (autoSpec != null) {
                String[] p = autoSpec.split(",");
                if (p.length > 0) g.difficulty = Integer.parseInt(p[0]);
                if (p.length > 2) { g.advId = p[1]; g.advLevel = Integer.parseInt(p[2]); }
                if (p.length > 3) g.spiritIds = new ArrayList<>(java.util.Arrays.asList(p[3].split("\\+")));
            }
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
                        Gdx.app.postRunnable(new Runnable() { public void run() {
                            if (backToCampaign) { backToCampaign = false; clearBoard(); start.showCampaign(campaignStory); campaignStory = ""; }
                            else showStartMenu();
                        } });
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
        curSpec = spec;
        try {
            io.game = null;
            if (LocalStore.web()) { io.setLogFile(null); InfoOverlay.logPath = null; } // 웹: 기록 파일 없음
            else {
                io.setLogFile(logFileFor(spec));
                try { InfoOverlay.logPath = io.logFile().file().getAbsolutePath(); } catch (Exception e) { InfoOverlay.logPath = io.logFile().path(); }
            }
            io.println("================ 새 게임 ================");
            io.setReplayNote("(저장된 판을 이어갑니다)");
            pendingTitle = titleFor(spec);
            Game g; boolean forced = false;
            final List<Integer> answersSoFar = new ArrayList<>();
            if (prev != null) answersSoFar.addAll(prev);
            while (true) {
                final Game gg = spec.build(new GdxData(), io);
                io.startRecording(prev, new GdxIo.Recorder() {
                    @Override public void answered(List<Integer> all) {
                        answersSoFar.clear(); answersSoFar.addAll(all);
                        save.save(spec, all, "라운드 " + gg.round + " · " + String.join(", ", gg.spiritNames()));
                        io.flushLog();
                    }
                });
                try { gg.run(); g = gg; break; }
                catch (GdxIo.ForceWin fw) { gg.won = true; gg.result = "테스트: 승리 처리"; g = gg; forced = true; break; }
                catch (GdxIo.Undo u) {
                    // 되돌리기: 같은 판을 처음부터 다시 만들어 마지막 선택 직전까지 재생
                    prev = u.answers;
                    save.save(spec, prev, "라운드 " + gg.round + " · " + String.join(", ", gg.spiritNames())); // 되돌린 선택이 이어하기에 남지 않게
                    io.setReplayNote("(마지막 선택 되돌림)");
                    io.resetForReplay();
                    io.println("================ 새 게임 ================");
                    if (prev.isEmpty()) prev = null;
                }
            }
            io.stopRecording();
            io.flushLog();
            save.delete();
            pendingResult = forced ? null : profile.record(spec, g.summary(), catalog); // 테스트 승리는 기록·업적에 안 남김
            if (!forced) { // 판 요약 기록 (기기 안에만). 캠페인 상태는 아직 이 판 결과를 반영하기 전 = 판을 만든 상태
                try { PlayLog.add(PlayRecord.of(PlayLog.now(), spec.write(), spec.campaignSave(), answersSoFar, g)); }
                catch (Throwable t2) { io.println("(판 요약 저장 실패: " + t2 + ")"); }
            }
            String campaignLine = "";
            if (!spec.campaignRegion.isEmpty()) {
                // 캠페인: 계절 1 소모, 이기면 지역을 되찾음. 끝나면 지역 지도로 돌아감
                Campaign c = CampaignStore.load(new GdxData());
                Campaign.Region cr = c.region(spec.campaignRegion);
                if (cr != null) {
                    c.record(cr, g.won, g.summary().gainedCards);
                    CampaignStore.save(c);
                    campaignStory = "";
                    campaignLine = "\n" + (g.won ? cr.name + " 되찾음! 지도에서 강화를 골라요" : cr.name + " 실패. 앨리스가 한 걸음 더 깨어났다. 이 지역과 이웃 지역 침식 수위 +1") + " · 남은 계절 " + c.seasonsLeft;
                }
                backToCampaign = true;
            }
            Io.Ask a = new Io.Ask((g.won ? "승리! " : "패배... ") + g.result + campaignLine + "\n(결과 요약: 설정 > 게임 기록)");
            a.kind = GdxIo.KIND_END;
            a.labels.add(spec.campaignRegion.isEmpty() ? "처음 화면으로" : "지역 지도로");
            io.ask(a);
        } catch (GdxIo.Shutdown e) {
            throw e;
        } catch (GdxIo.Quit q) {
            io.stopRecording(); // 저장 파일은 그대로 (처음 화면에서 이어하기)
            io.flushLog();
        } catch (Throwable t) {
            io.stopRecording();
            if (resumed) save.delete(); // 이어하기가 맞지 않으면 (데이터가 바뀐 경우 등) 저장을 버린다
            io.println("\n[오류] " + t);
            for (StackTraceElement el : t.getStackTrace()) io.println("    at " + el);
            io.flushLog();
            Gdx.app.error("island", "game thread", t);
            Io.Ask a = new Io.Ask("오류가 났어요. 설정 > 게임 기록에서 확인해요." + (resumed ? " 저장된 판을 이어갈 수 없어 지웠습니다." : ""));
            a.kind = GdxIo.KIND_END;
            a.labels.add("처음 화면으로");
            io.ask(a);
        }
    }

    /** 플랫폼별 클립보드 복사 (웹 실행기가 브라우저용으로 바꿔 끼움). 성공하면 true */
    public interface Copier { boolean copy(String text); }
    public static Copier copier;

    /** 클립보드로 복사 (웹은 브라우저용 copier). 성공하면 true */
    static boolean copyText(String t) {
        try {
            if (copier != null) return copier.copy(t);
            Gdx.app.getClipboard().setContents(t); return true;
        } catch (Throwable e) { return false; }
    }

    /** 최근 한 판 기록 전체를 클립보드로 (이번 실행의 판, 없으면 웹 저장소의 지난 판) */
    String copyLastLog() {
        String t = io.logSnapshot();
        if (t == null || t.trim().isEmpty()) t = LocalStore.read(GdxIo.LAST_LOG);
        if (t == null || t.trim().isEmpty()) return "복사할 기록이 아직 없어요";
        boolean ok = copyText(t);
        int lines = t.split("\n", -1).length;
        return ok ? "복사했어요 (" + lines + "줄). 대화창에 붙여 넣으세요" : "복사가 막혔어요. 다시 눌러 보세요";
    }

    /** 판 기록 파일: 같은 판(같은 seed)을 이어 하면 같은 파일을 다시 쓴다 */
    private static com.badlogic.gdx.files.FileHandle logFileFor(GameSpec spec) {
        String tail = "_seed" + spec.seed + ".txt";
        com.badlogic.gdx.files.FileHandle dir = Gdx.files.local("logs");
        if (dir.isDirectory()) for (com.badlogic.gdx.files.FileHandle f : dir.list()) if (f.name().startsWith("game_") && f.name().endsWith(tail)) return f;
        return dir.child("game_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.ROOT).format(new java.util.Date()) + tail);
    }

    /** 판 시작 때 지도 위에 잠깐 띄울 이름 */
    private String titleFor(GameSpec spec) {
        if (spec.tutorialScenario) return "튜토리얼";
        if (!spec.campaignRegion.isEmpty()) {
            Campaign.Region r = CampaignStore.load(new GdxData()).region(spec.campaignRegion);
            if (r != null) return r.name;
        }
        return "단판 대전";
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
        // 위쪽 막대(공포·황폐·침략 트랙)를 누르면 예보 창: 공포 단계별 승리 조건도 여기서 본다
        topBar.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
        topBar.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { if (snap != null && !(e.getTarget() instanceof TrackBox)) toggleInfo(InfoOverlay.FORECAST); }
        });
        topBar.onTrack = new java.util.function.Consumer<String>() { public void accept(String k) { flashTrack(k); } };
        root.add(topBar).growX().row();
        mapArea = new MapArea(theme, sr, this, lay);
        // 지도가 남는 높이를 모두 쓰고, 질문 칸(선택 창)은 지도 아래쪽 위에 겹쳐 뜬다
        prompt = new PromptPanel(theme, this, lay);
        Table promptLayer = new Table();
        promptLayer.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.childrenOnly);
        promptLayer.bottom();
        promptLayer.add(prompt).growX();
        com.badlogic.gdx.scenes.scene2d.ui.Stack mapStack = new com.badlogic.gdx.scenes.scene2d.ui.Stack();
        bubble = new HintBubble(theme);
        Table bubbleLayer = new Table(); bubbleLayer.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.childrenOnly); bubbleLayer.addActor(bubble);
        mapStack.add(mapArea); mapStack.add(promptLayer); mapStack.add(bubbleLayer);
        root.add(mapStack).grow().minHeight(0).minWidth(0).row();
        mapArea.map.setBottomInset(PROMPT_BAND); // 한 줄 안내 띠가 지도 내용을 가리지 않게
        handPanel = new HandPanel(theme, this, lay);
        root.add(handPanel).growX().row();

        Table buttons = new Table();
        buttons.setBackground(theme.tint(Theme.PANEL));
        buttons.defaults().growX().uniformX().height(46).pad(3);
        buttons.add(Ui.button(theme, "추천", new Runnable() { public void run() { showHint(); } }));
        buttons.add(Ui.button(theme, "예보", new Runnable() { public void run() { toggleInfo(InfoOverlay.FORECAST); } }));
        buttons.add(Ui.button(theme, "수호자", new Runnable() { public void run() { toggleInfo(InfoOverlay.SPIRIT); } }));
        undoButton = Ui.button(theme, "되돌리기", new Runnable() { public void run() { undo(); } });
        buttons.add(undoButton);
        buttons.add(Ui.button(theme, "설정", new Runnable() { public void run() { toggleInfo(InfoOverlay.SETTINGS); } }));
        root.add(buttons).growX();

        tension = new TensionOverlay(theme); stage.addActor(tension);
        tension.listener = new TensionOverlay.Listener() { public void raised(int level) { sfx.play("warn"); sfx.vibrate(level == 2 ? 250 : 120); } };

        info = new InfoOverlay(theme); stage.addActor(info);
        info.host = new InfoOverlay.SettingsHost() {
            @Override public Profile profile() { return profile; }
            @Override public void settingsChanged() { }
            @Override public void openHelp() { toggleInfo(InfoOverlay.HELP); }
            @Override public void openLog() { toggleInfo(InfoOverlay.LOG); }
            @Override public String copyLog() { return copyLastLog(); }
            @Override public boolean inGame() { return !start.isVisible() && shown != null && !GdxIo.KIND_END.equals(shown.ask.kind); }
            @Override public SaveStore.Saved slot(int i) { SaveStore s = SaveStore.slot(i); return s.exists() ? s.load() : null; }
            @Override public boolean saveSlot(int i) {
                String time = new java.text.SimpleDateFormat("M월 d일 HH:mm", java.util.Locale.KOREA).format(new java.util.Date());
                return SaveStore.slot(i).copyFrom(save, time);
            }
            @Override public boolean hints() { GameSpec c = curSpec; return c != null && c.hints; }
            @Override public void setHints(boolean on) { GameSpec c = curSpec; if (c != null) c.hints = on; island.engine.Game g = io.game; if (g != null) g.tutorial = on; }
            @Override public void forceWin() { cardPopup.close(); pickPanel.setVisible(false); previewBox.hideSilently(); notice.hideSilently(); io.forceWin(); }
            @Override public void quitToMenu() { cardPopup.close(); pickPanel.setVisible(false); previewBox.hideSilently(); notice.hideSilently(); io.quit(); }
        };
        pickPanel = new PickPanel(theme, this); stage.addActor(pickPanel);
        cardPopup = new CardPopup(theme); stage.addActor(cardPopup);
        previewBox = new PreviewBox(theme); stage.addActor(previewBox);
        notice = new NoticePopup(theme); stage.addActor(notice);
        tipPopup = new NoticePopup(theme); stage.addActor(tipPopup);
        landPopup = new LandPopup(theme); stage.addActor(landPopup);
        fx = new FxPlayer(theme, mapArea.map, new FxPlayer.Host() {
            @Override public void showState(Snapshot s) { mapArea.map.setSnapshot(s); topBar.update(s); tension.update(s); }
            @Override public void onEvent(GdxIo.Event e) { eventFeedback(e); }
            @Override public void banner(String text) { mapArea.setBanner(text); }
        });
        stage.addActor(fx);
        resultScreen = new ResultScreen(theme); stage.addActor(resultScreen);
        start = new StartScreen(theme, catalog, profile, new StartScreen.Listener() {
            @Override public void start(GameSpec spec) { begin(spec); }
            @Override public void resume() { resumeSaved(); }
            @Override public void settings() { toggleInfo(InfoOverlay.SETTINGS); }
            @Override public SaveStore.Saved slot(int i) { SaveStore s = SaveStore.slot(i); return s.exists() ? s.load() : null; }
            @Override public void load(int i) {
                // 불러오기: 슬롯을 이어하기 저장으로 복사한 뒤 이어하기와 같은 길로 재생
                if (SaveStore.slot(i).exists() && save.copyFrom(SaveStore.slot(i), null)) resumeSaved();
            }
            @Override public void deleteSlot(int i) { SaveStore.slot(i).delete(); }
        });
        stage.addActor(start);

        // ---- 키보드 (PC): 숫자 = 선택, 0 = 건너뛰기, Enter/Space = 계속, Esc/뒤로 = 창 닫기
        stage.addListener(new InputListener() {
            @Override public boolean keyDown(InputEvent event, int keycode) {
                boolean back = keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK;
                if (fx.playing()) { if (back || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) { if (fx.waitingTap()) fx.tap(); else fx.skip(); } return true; }
                if ((back || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) && tipPopup.isVisible()) { tipPopup.dismiss(); return true; }
                if (back && cardPopup.isVisible()) { cardPopup.close(); return true; }
                if ((back || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) && landPopup.isVisible()) { landPopup.setVisible(false); return true; }
                if ((back || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) && notice.isVisible()) { notice.dismiss(); return true; }
                if (resultScreen.isVisible()) return back; // 결과 화면은 버튼으로만 닫음
                if (back && info.isVisible()) { info.setVisible(false); return true; }
                if (back) return true; // 안드로이드 뒤로 버튼으로 앱이 바로 꺼지지 않게
                if (start.isVisible()) return false;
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
        boolean[] reset = {false};
        List<String> lines = io.drainLines(reset);
        if (reset[0]) { log.clear(); info.resetLog(); }
        if (lines != null) {
            for (String s : lines) Collections.addAll(log, s.split("\n", -1));
            while (log.size() > 8000) log.remove(0);
            if (info.isVisible() && info.kind.equals(InfoOverlay.LOG)) info.fill(InfoOverlay.LOG, snap, viewSpirit, null, log, true);
        }
        GdxIo.Request r = io.pending();
        if (r != shown) {
            shown = r; autoTimer = 0; bubble.hide();
            if (r != null && r.events != null && !r.events.isEmpty()) {
                // 지도 위 사건 연출을 먼저 보여 주고, 끝나면 질문/안내 창
                prompt.disable();
                mapArea.map.setSelectable(null); mapArea.map.setRecommended(-1);
                cardPopup.close(); pickPanel.setVisible(false);
                final GdxIo.Request req = r;
                fx.play(r.events, new Runnable() { public void run() { if (shown == req) show(req); } });
            } else if (r != null) show(r);
            else prompt.disable();
        }
        if (auto && fx.waitingTap() && (autoTimer += dt) >= autoDelay) { autoTimer = 0; fx.tap(); }
        if (auto && shown != null && !start.isVisible() && (autoTimer += dt) >= autoDelay) {
            autoTimer = 0;
            if (fx.playing()) { if (fx.waitingTap()) fx.tap(); else if (autoDelay < 0.3f) fx.skip(); }
            else if (GdxIo.KIND_END.equals(shown.ask.kind)) auto = false;
            else if (tipPopup.isVisible()) tipPopup.dismiss();
            else if (notice.isVisible()) notice.dismiss();
            else {
                int c = Io.recommended(shown.ask);
                if (c == -2) c = shown.ask.labels.isEmpty() ? -1 : 0;
                io.answer(shown, c);
            }
        }
        if (snap != null && snap.round > undoRound) { undoRound = snap.round; undoLeft = UNDO_PER_ROUND; }
        if (undoShown != undoLeft) { undoShown = undoLeft; undoButton.setText("되돌리기 " + undoLeft); }
        // 규칙 안내는 안내 창·연출이 끝난 뒤에 하나씩
        if (!tipQueue.isEmpty() && !tipPopup.isVisible() && !notice.isVisible() && !fx.playing() && !resultScreen.isVisible()) nextTip();
        undoButton.setDisabled(undoLeft <= 0 || fx.playing() || notice.isVisible() || !io.canUndo());
        ScreenUtils.clear(Theme.BG);
        stage.act(Math.min(dt, 1 / 30f));
        stage.draw();
    }

    private void clearBoard() {
        snap = null; lastCurrent = -2; viewSpirit = 0;
        undoRound = -1; undoLeft = UNDO_PER_ROUND;
        mapArea.map.setSnapshot(null);
        topBar.resetInfo();
        tension.calm();
        handPanel.update(null, null, 0);
        mapArea.setTitleVisible(false);
    }

    private void show(final GdxIo.Request r) {
        if (r.snap != null) { snap = r.snap; updateBoard(); if (pendingTitle != null) { mapArea.flashTitle(pendingTitle); pendingTitle = null; } }
        else if (snap != null) clearBoard();
        mapArea.map.setRecommended(-1);
        cardPopup.close();
        previewBox.hideSilently();
        showNotice(r);
        if (r.tips != null) for (String[] t : r.tips) {
            if (t[0].startsWith("~")) tipQueue.add(t); // 단계별 설명: 매 판 보여 줌
            else if (profile.seenTips.add(t[0])) { tipQueue.add(t); profile.save(); }
        }
        if (tipPopup.isVisible()) tipPopup.toFront();
        if (GdxIo.KIND_END.equals(r.ask.kind) && pendingResult != null) {
            // 승패 장면 (침략자 결과 창이 떠 있으면 그 창을 닫은 뒤)
            final Profile.Result res = pendingResult; pendingResult = null;
            notice.then(new Runnable() { public void run() {
                resultScreen.backLabel = curSpec != null && !curSpec.campaignRegion.isEmpty() ? "지역 지도로" : "처음 화면으로";
                resultScreen.show(res, new Runnable() { public void run() { io.answer(r, 0); } });
                onGameEnd(res);
            } });
        }
        pickPanel.setVisible(false);
        if (Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null) pickPanel.show(r);
        prompt.show(r);
        mapArea.map.setSelectable(Io.KIND_LAND.equals(r.ask.kind) ? r.ask.keys : null);
        if (Io.KIND_LAND.equals(r.ask.kind)) mapArea.map.focus(r.ask.keys);
        // 카드 고르기·빠른 능력 동안: 이번 라운드 약탈될 땅을 빨갛게 계속 깜빡여 "먼저 막을 곳"을 보여 줌
        List<Integer> rav = new ArrayList<>();
        if (snap != null && ("play".equals(snap.phase) || "fast".equals(snap.phase)))
            for (Snapshot.LandView l : snap.lands) if (l.ravageNext && !l.skipRavage && l.explorers + l.towns + l.forts > 0) rav.add(l.id);
        mapArea.map.setAlert(rav);
        updateHand();
    }

    /** 땅 정보 창 */
    void showLand(island.engine.Snapshot.LandView l) { if (snap != null) landPopup.show(l, snap); }

    /** 에너지·카드 수 트랙 설명 (트랙 이름을 눌렀을 때) */
    void showTracksHelp() {
        tipQueue.addFirst(new String[] { "tracks", "에너지와 카드 수", island.engine.Guide.tracks() });
        if (!tipPopup.isVisible()) nextTip();
    }

    /** 규칙 안내를 하나씩 (닫으면 다음 것) */
    private void nextTip() {
        String[] t = tipQueue.poll();
        if (t == null) return;
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String s : t[2].split("\n")) lines.add(s);
        tipPopup.show(t[1], Theme.FEAR.cpy().lerp(com.badlogic.gdx.graphics.Color.WHITE, 0.45f), lines, new Runnable() { public void run() { nextTip(); } });
    }

    private void updateBoard() {
        Snapshot s = snap;
        topBar.update(s);
        tension.update(s);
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

    /** 땅 선택. 능력 대상이면 바로 쓰지 않고 결과 미리보기를 먼저 보여 준다. */
    void pickLand(int id) {
        final GdxIo.Request r = shown;
        if (r == null || r.ask.keys == null || !Io.KIND_LAND.equals(r.ask.kind)) return;
        final int i = r.ask.keys.indexOf(id);
        if (i < 0) return;
        if (r.ask.previews == null || i >= r.ask.previews.size()) { io.answer(r, i); return; }
        mapArea.map.setRecommended(id);
        final int chosen = id;
        previewBox.outside = new PreviewBox.Outside() { public boolean tapped(float sx, float sy) {
            int land = mapArea.map.landAtStage(sx, sy);
            if (land == chosen) { previewBox.confirm(); return true; } // 같은 땅을 한 번 더 = 바로 쓰기
            if (land >= 0 && r.ask.keys.contains(land)) { previewBox.hideSilently(); pickLand(land); return true; } // 다른 땅으로 바꾸기
            return false;
        } };
        String name = r.ask.names != null && i < r.ask.names.size() ? r.ask.names.get(i) : "땅 " + id;
        previewBox.show((r.ask.previewTitle != null ? r.ask.previewTitle : "능력") + " : [" + id + "] " + name, r.ask.previews.get(i),
                new Runnable() { public void run() { io.answer(r, i); } },
                new Runnable() { public void run() { mapArea.map.setRecommended(-1); } });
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
        return r != null && (Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_ORDER.equals(r.ask.kind)) && r.ask.ids != null && r.ask.ids.contains(c.id) && snap != null && viewSpirit == snap.current;
    }

    /** 손패 카드를 눌렀을 때: 위에 크게 보여 주고, 지금 낼 수 있으면 '이 카드 내기' 버튼. */
    void openHandCard(CardView small) { openHandCard(small, null); }
    private void openHandCard(CardView small, String note) {
        final String id = small.card.id;
        final GdxIo.Request cr = shown;
        if (small.played && cr != null && cr.ask.ids != null && cr.ask.ids.contains(Game.CANCEL + id) && snap != null && viewSpirit == snap.current) {
            handPanel.fan.setRaised(small);
            cardPopup.open(small.card, false, small.card.cost > 0 ? "내기 취소 (에너지 +" + small.card.cost + ")" : "내기 취소", new Runnable() { public void run() {
                sfx.play("card"); int i = cr.ask.ids.indexOf(Game.CANCEL + id); if (i >= 0 && shown == cr) io.answer(cr, i); } },
                    "이번 턴에 낸 카드예요", new Runnable() { public void run() { handPanel.fan.setRaised(null); } });
            return;
        }
        boolean ok = playable(small.card);
        handPanel.fan.setRaised(small);
        boolean order = shown != null && Io.KIND_ORDER.equals(shown.ask.kind);
        cardPopup.open(small.card, ok, ok ? (order ? "이 능력 지금 해결" : "이 카드 내기") : null, new Runnable() { public void run() { sfx.play("card"); pickCard(id); } }, note,
                new Runnable() { public void run() { handPanel.fan.setRaised(null); } });
    }

    void openPick() { if (shown != null && Io.KIND_PICK.equals(shown.ask.kind)) pickPanel.show(shown); }

    void openPickCard(final GdxIo.Request r, final int idx, String reason) {
        cardPopup.open(r.ask.cards.get(idx), true, "이 카드 고르기", new Runnable() { public void run() { pickPanel.setVisible(false); io.answer(r, idx); } },
                reason != null ? "추천 카드\n이유: " + reason : null, null);
    }

    private float bubblePad() { return prompt.isVisible() ? prompt.getHeight() : 0; }

    /** 추천 이유를 말풍선용으로 짧게: 앞의 두 가지만 */
    static String shortReason(String r) {
        String[] p = r.split("; ");
        return p.length <= 2 ? r : p[0] + "\n" + p[1];
    }
    static String shortWhat(String w) {
        if (w == null) return "";
        int i = w.indexOf(" :: "); if (i > 0) w = w.substring(0, i);
        i = w.indexOf(" - "); if (i > 0) w = w.substring(0, i);
        return w.length() > 28 ? w.substring(0, 27) + "…" : w;
    }

    /** 침략 안내바 칸을 누르면 그 칸의 땅이 지도에서 잠깐 깜빡인다 (탐험은 아직 모르는 카드라 안내만). */
    void flashTrack(String kind) {
        if (snap == null) return;
        List<Integer> ids = new ArrayList<>();
        for (Snapshot.LandView l : snap.lands) if (kind.equals("build") ? l.buildNext : kind.equals("ravage") && l.ravageNext) ids.add(l.id);
        mapArea.map.flash(ids, 2.2f);
        String msg = kind.equals("explore") ? "다음 등장 카드는 아직 몰라요 (" + snap.nextStage + "단계 카드, 남은 " + snap.deckLeft + "장)"
                : ids.isEmpty() ? (kind.equals("build") ? "이번 라운드 강화될 땅이 없어요" : "이번 라운드 공격될 땅이 없어요")
                : (kind.equals("build") ? "이번 라운드 강화: " : "이번 라운드 공격: ") + ids.size() + "곳 (깜빡이는 땅)";
        bubble.show(msg, null, bubblePad());
    }

    /** 추천: 선택지를 강조하고, 땅이면 지도에서, 카드면 손패/카드 창에서 크게 보여 준다. */
    void showHint() {
        GdxIo.Request r = shown;
        if (r == null) return;
        int b = Io.recommended(r.ask);
        if (b == -2) { bubble.show("이 선택에는 정해진 추천이 없어요.", null, bubblePad()); return; }
        String reason = b == -1 ? r.ask.skipReason : (r.ask.reasons != null ? r.ask.reasons[b] : null);
        String what = b == -1 ? r.ask.skipLabel : PromptPanel.optionText(r.ask, b);
        // 추천은 살짝 표시만: 카드는 손패에서 들어 올리고, 땅은 지도에서 흰 테두리, 목록은 버튼 색. 이유는 말풍선으로.
        if ((Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_ORDER.equals(r.ask.kind)) && b >= 0 && r.ask.ids != null && snap != null) {
            if (viewSpirit != snap.current) { viewSpirit = snap.current; updateHand(); }
            String id = r.ask.ids.get(b);
            for (CardView c : handPanel.fan.cards()) if (c.card.id.equals(id)) { handPanel.fan.setRaised(c); what = c.card.name; break; }
        }
        if (Io.KIND_LAND.equals(r.ask.kind) && b >= 0 && r.ask.keys != null) { mapArea.map.setRecommended(r.ask.keys.get(b)); if (r.ask.names != null) what = r.ask.names.get(b); }
        if (Io.KIND_PICK.equals(r.ask.kind) && b >= 0 && r.ask.cards != null) { pickPanel.show(r); what = r.ask.cards.get(b).name; pickPanel.recommend(b); }
        prompt.showHint(b, null);
        bubble.show(reason != null && !reason.isEmpty() ? shortReason(reason) : "특별한 이유 없이 무난한 선택이에요.", "추천: " + shortWhat(what), bubblePad());
    }

    private void toggleInfo(String kind) {
        if (info.isVisible() && info.kind.equals(kind)) { info.setVisible(false); return; }
        info.fill(kind, snap, viewSpirit, shown != null ? shown.help : null, log, false);
    }

    /** 마지막 선택 되돌리기 (같은 판을 다시 재생하므로 결과가 똑같이 이어진다) */
    private void undo() {
        if (!io.canUndo() || undoLeft <= 0) return;
        undoLeft--;
        cardPopup.close(); pickPanel.setVisible(false); info.setVisible(false);
        io.undo();
    }

    /** 손패 카드를 위로 끌어 놓았을 때: 지금 낼 수 있으면 낸다 */
    boolean dropHandCard(CardView c) {
        if (playable(c.card)) { sfx.play("card"); pickCard(c.card.id); return true; }
        prompt.showHint(-2, "지금은 낼 수 없어요");
        return false;
    }
    void dragHint(CardView c, boolean over) {
        if (!over) { prompt.showHint(-2, ""); return; }
        boolean order = shown != null && Io.KIND_ORDER.equals(shown.ask.kind);
        prompt.showHint(-2, playable(c.card) ? "놓으면 '" + c.card.name + (order ? "' 해결" : "' 내기") : "지금은 낼 수 없어요");
    }

    /** 판이 끝났을 때 (소리·진동은 5단계) */
    private void onGameEnd(Profile.Result res) {
        tension.calm();
        sfx.play(res.won ? "win" : "lose");
        sfx.vibrate(res.won ? 120 : 500);
    }

    /** 사건 하나가 지도에 나올 때의 소리·진동 (5단계에서 채움) */
    private void eventFeedback(GdxIo.Event e) {
        switch (e.type) {
            case "explore": sfx.play("explore", 0.7f); break;
            case "build": case "upgrade": sfx.play("build"); break;
            case "ravage": sfx.play("ravage"); sfx.vibrate(60); break;
            case "blight": sfx.play("blight"); sfx.vibrate(150); break;
            case "presence_lost": sfx.play("blight"); sfx.vibrate(250); break;
            case "native_lost": sfx.play("ravage", 0.6f); break;
            case "destroy": case "downgrade": sfx.play("destroy"); break;
            case "fear": sfx.play("fear", 0.6f); break;
            case "terror": sfx.play("terror"); sfx.vibrate(80); break;
            case "presence": case "heal": sfx.play("presence", 0.8f); break;
            case "move": sfx.play("move"); break;
            case "prevented": case "blocked": sfx.play("prevent"); break;
            case "defend": case "strike": sfx.play("destroy", 0.6f); break;
            default: break;
        }
    }

    /**
     * 큰 안내 창: 침략자 단계 결과, 읽기 멈춤(튜토리얼·라운드 성과 등), 게임 시작 안내.
     * 읽기 멈춤이면 창을 눌러 닫을 때 게임이 넘어간다.
     */
    private void showNotice(final GdxIo.Request r) {
        notice.hideSilently();
        Runnable cont = r.pause ? new Runnable() { public void run() { io.answer(r, 0); } } : null;
        if (r.invader != null) {
            String t = r.title != null ? r.title : "앨리스의 차례 결과";
            com.badlogic.gdx.graphics.Color c = t.startsWith("혼란 카드") ? Theme.FEAR : t.startsWith("이벤트") ? Theme.EVENT : Theme.ENEMY;
            List<String> lines = NoticePopup.compress(r.invader);
            String kind = t.startsWith("이벤트: ") ? "이벤트" : t.startsWith("혼란 카드: ") ? "혼란 카드" : t.startsWith("얼룩 카드") ? "얼룩 카드" : null;
            if (kind != null) { // 방금 뽑은 카드를 그대로 보여 주고 옆에 설명
                String name = kind.equals("얼룩 카드") ? (r.snap != null && r.snap.blightName != null ? r.snap.blightName : "바랜 나라") : t.substring(t.indexOf(": ") + 2);
                List<String> clean = new ArrayList<>();
                for (String ln : lines) {
                    String s = ln.trim();
                    if (s.startsWith("== 이벤트")) continue; // 제목과 카드에 이미 있음
                    if (s.startsWith("혼란 카드 [" + name + "] ")) ln = "  " + s.substring(("혼란 카드 [" + name + "] ").length());
                    clean.add(ln);
                }
                notice.showCard(kind.equals("얼룩 카드") ? "나라가 바랬어요" : kind, c, kind, name, clean, cont);
            } else notice.show(t, c.cpy().lerp(com.badlogic.gdx.graphics.Color.WHITE, 0.35f), lines, cont);
        } else if (r.pause && r.snap != null && r.snap.roundSummary != null) {
            notice.showSummary(r.snap.roundSummary, cont);
        } else if (r.recent != null && !r.recent.trim().isEmpty() && (r.pause || r.recent.contains("게임 시작!"))) {
            notice.show(NoticePopup.titleFor(r.recent), null, NoticePopup.split(r.recent), cont);
        }
    }

    @Override public void resize(int width, int height) { stage.getViewport().update(width, height, true); }

    @Override public void dispose() {
        if (io != null) io.shutdown();
        stage.dispose(); sr.dispose(); theme.dispose(); if (sfx != null) sfx.dispose();
    }
}
