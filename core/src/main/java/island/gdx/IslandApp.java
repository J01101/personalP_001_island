package island.gdx;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;

import island.engine.Campaign;
import island.engine.DataSource;
import island.engine.Game;
import island.engine.GameText;
import island.engine.Guide;
import island.engine.Io;
import island.engine.LogBrief;
import island.engine.Lookahead;
import island.engine.PlayRecord;
import island.engine.Rules;
import island.engine.Setup;
import island.engine.Snapshot;

/**
 * 시각 프로토타입의 진입점. PC/안드로이드/iOS 가 모두 이 클래스를 띄운다.
 * 여기서는 조각들을 이어 붙이고, 게임 스레드·저장·키 입력만 맡는다.
 *
 *  ┌ TopBar      승리까지 남은 것 · 라운드 · 메뉴 / 혼란 · 얼룩
 *  ├ MapArea     앨리스의 다음 행동 띠 + 육각 지도 (늘 같은 크기, 창이 덮지 않음)
 *  └ ActionPanel 단계 · 자원 · 고르기(성장, 손패, 땅 결과, 앨리스의 차례 결과) · 버튼 (높이 고정)
 *  덮개: MenuPopup(예보·수호자·아이콘·도움말·설정), InfoOverlay, CardPopup, PickPanel, NoticePopup, StartScreen
 *
 * 색·글꼴은 Theme, 크기는 Ui, 그림 교체는 assets/images (목록은 Theme).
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
    /** 게임 화면 전체 (위 막대 · 지도 · 아래 칸) */
    private Table root;
    private Setup.Catalog catalog;
    private final SaveStore save = new SaveStore();
    private final StartQueue<GameSpec> startQueue = new StartQueue<>();
    private volatile List<Integer> resumeAnswers;

    // 화면 조각
    private TopBar topBar;
    /** 지도 위 작은 말풍선: 추천 이유, 침략 안내바 설명 */
    private HintBubble bubble;
    private MapArea mapArea;
    private ActionPanel panel;
    private MenuPopup menu;
    private CardPopup cardPopup;
    private PickPanel pickPanel;
    private GoalPopup goalPopup;
    private NoticePopup notice;
    /** 눌러서 여는 짧은 설명 창 (에너지·카드 수 트랙) */
    private NoticePopup tipPopup;
    /** 누를 곳을 가리키는 말풍선 (배우는 판, 처음 보는 요소) */
    private Coach coach;
    private LandPopup landPopup;
    private volatile GameSpec curSpec;
    /** 처음 보는 요소 안내 {열쇠, 제목, 글}: 앞에서부터 하나씩 말풍선으로 */
    private final ArrayDeque<String[]> tipQueue = new ArrayDeque<>();
    private FxPlayer fx;
    private ResultScreen resultScreen;
    /** 판 시작 때 띄울 지역 이름 (첫 화면 상태가 오면 띄우고 비움) */
    private volatile String pendingTitle;
    /** 캠페인 판이 끝나면 처음 화면 대신 지역 지도로. 되찾은 지역의 장면 글 */
    private volatile boolean backToCampaign; private volatile String campaignStory = "";
    /** 결과 화면에서 "다시 하기"를 눌렀을 때 바로 시작할 판 */
    private GameSpec retry;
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
    /** 이번 판의 추천·되돌리기 남은 횟수 */
    private UseLimit uses;
    private UseLimit uses() {
        GameSpec sp = curSpec; long s = sp == null ? 0 : sp.seed;
        if (uses == null || !uses.of(s)) uses = new UseLimit(s);
        return uses;
    }
    private int undosLeft() { return snap == null ? 0 : uses().undosLeft(snap.round); }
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
            if (autoSpec != null) {
                String[] p = autoSpec.split(",");
                if (p.length > 0) g.difficulty = Integer.parseInt(p[0]);
                if (p.length > 2) { g.advId = p[1]; g.advLevel = Integer.parseInt(p[2]); }
                if (p.length > 3) g.spiritIds = new ArrayList<>(Arrays.asList(p[3].split("\\+")));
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
                            GameSpec again = retry; retry = null;
                            if (giveUp && stopped) dropCampaign();
                            giveUp = false;
                            if (again != null) { backToCampaign = false; clearBoard(); begin(again); }
                            else if (backToCampaign) { backToCampaign = false; clearBoard(); start.showCampaign(campaignStory); campaignStory = ""; }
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
        curSpec = spec; nextSpec = null; stopped = false;
        try {
            io.game = null;
            if (LocalStore.web()) { io.setLogFile(null, logBefore(spec)); InfoOverlay.logPath = null; } // 웹: 기록 파일 없음
            else {
                io.setLogFile(logFileFor(spec), logBefore(spec));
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
                        liveRecord = PlayRecord.partial(PlayLog.now(), spec.write(), spec.campaignSave(), all);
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
            io.stopRecording(); liveRecord = null;
            io.flushLog();
            save.delete();
            pendingResult = forced ? null : profile.record(spec, g.summary(), catalog); // 테스트 승리는 기록·업적에 안 남김
            if (!forced) { // 판 요약 기록 (기기 안에만). 캠페인 상태는 아직 이 판 결과를 반영하기 전 = 판을 만든 상태
                try {
                    PlayRecord pr = PlayRecord.of(PlayLog.now(), spec.write(), spec.campaignSave(), answersSoFar, g);
                    PlayLog.add(pr);
                    io.logOnly(pr.write()); io.flushLog(); // 짧게 복사한 기록에서도 같은 판을 다시 둘 수 있게
                }
                catch (Throwable t2) { io.println("(판 요약 저장 실패: " + t2 + ")"); }
                if (spec.route) { // 완주하면 다음 회차, 2회차부터는 져도 그 회차 처음부터. 바로 안 해도 이어하기로 남는다
                    GameSpec next = !g.won ? (spec.cycle > 1 ? spec.again() : null) : spec.cycle < catalog.cycles ? spec.next() : null;
                    if (next != null) {
                        if (next.seed == 0) next.seed = System.nanoTime();
                        if (g.won) LocalStore.write(RUN_LOG, next.from + "\n" + lastLogText());
                        saveFresh(next, String.join(", ", g.spiritNames())); nextSpec = next;
                    }
                }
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
                    campaignLine = "\n" + (g.won ? cr.name + " 되찾음! 지도에서 강화를 골라요" : cr.name + " 실패. 앨리스가 이 땅을 더 평범하게 만들었다. 이 지역과 이웃 지역 침식 수위 +1") + " · 남은 계절 " + c.seasonsLeft;
                }
                backToCampaign = true;
            }
            String head = !g.won ? "패배... " : spec.route ? "완주! " : "승리! ";
            Io.Ask a = new Io.Ask(head + g.result + campaignLine + "\n(결과 요약: 설정 > 게임 기록)");
            a.kind = GdxIo.KIND_END;
            a.labels.add(spec.campaignRegion.isEmpty() ? "처음 화면으로" : "지역 지도로");
            io.ask(a);
        } catch (GdxIo.Shutdown e) {
            throw e;
        } catch (GdxIo.Quit q) {
            stopped = true;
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

    /** 전체화면 켜고 끄기. 바꿀 수 있는 곳(전체화면을 지원하는 브라우저)에서만 실행기가 끼운다 */
    public interface Fullscreen {
        /** 지금 켜거나 끌 수 있는지. 홈 화면 아이콘으로 열어 이미 전체화면이면 false */
        boolean available();
        boolean on();
        void toggle();
    }
    public static Fullscreen fullscreen;
    static boolean canFullscreen() { return fullscreen != null && fullscreen.available(); }

    /** 플레이 기록 올리기 (LogUpload). 웹 실행기만 끼운다 */
    public static LogUpload.Net logNet;
    final LogUpload upload = new LogUpload();

    /** 클립보드로 복사 (웹은 브라우저용 copier). 성공하면 true */
    static boolean copyText(String t) {
        try {
            if (copier != null) return copier.copy(t);
            Gdx.app.getClipboard().setContents(t); return true;
        } catch (Throwable e) { return false; }
    }

    /** 끝난 판에 이어지는 판: 완주했으면 다음 회차, 2회차부터 졌으면 그 회차를 다시. 없으면 null */
    private volatile GameSpec nextSpec;
    private void saveFresh(GameSpec s, String who) { save.save(s, new ArrayList<Integer>(), "처음부터" + (who.isEmpty() ? "" : " · " + who)); }

    /** 완주한 앞 회차들의 줄인 기록: 첫 줄은 1회차 판의 씨앗, 그다음은 기록 */
    private static final String RUN_LOG = "island-runlog.txt";
    /** 이어진 회차면 앞 회차의 기록. 다른 판을 사이에 해서 지워졌으면 판 요약이라도 (콘솔 --replay 로 되살릴 수 있음), 그것도 없으면 빈 글 */
    private static String logBefore(GameSpec spec) {
        if (spec.from == 0) return "";
        String t = LocalStore.read(RUN_LOG), head = spec.from + "\n";
        if (t != null && t.startsWith(head)) return t.substring(head.length()).trim();
        for (PlayRecord r : PlayLog.all()) if (String.valueOf(spec.from).equals(r.specMap().get("seed"))) return r.write().trim();
        return "";
    }

    /** 진행 중인 판의 답 기록 (복사용). 판이 끝나면 완성된 판 요약이 기록에 들어가므로 null */
    private volatile PlayRecord liveRecord;

    /** 최근 한 판 기록을 짧게 줄인 글 (이번 실행의 판, 없으면 웹 저장소의 지난 판). 없으면 null */
    String lastLogText() {
        String t = io.logSnapshot();
        if (t == null || t.trim().isEmpty()) t = LocalStore.read(GdxIo.LAST_LOG);
        if (t == null || t.trim().isEmpty()) return null;
        String before = ""; int cut = t.indexOf(GdxIo.LOG_NEXT); // 앞 회차 기록은 이미 줄인 글
        if (cut >= 0) { before = t.substring(0, cut) + "\n" + GdxIo.LOG_NEXT; t = t.substring(cut + GdxIo.LOG_NEXT.length()); }
        if (!t.contains(PlayRecord.HEAD)) { PlayRecord now = liveRecord; if (now != null) t += "\n" + now.write(); }
        try { t = LogBrief.of(t); } catch (RuntimeException e) { Gdx.app.error("island", "log brief", e); } // 줄이지 못하면 긴 기록 그대로
        return before + t;
    }
    String copyLastLog() {
        String t = lastLogText();
        if (t == null) return "복사할 기록이 아직 없어요";
        boolean ok = copyText(t);
        int lines = t.split("\n", -1).length;
        return ok ? "복사했어요 (" + lines + "줄). 대화창에 붙여 넣으세요" : "복사가 막혔어요. 다시 눌러 보세요";
    }

    /** 판 기록 파일: 같은 판(같은 seed)을 이어 하면 같은 파일을 다시 쓴다 */
    private static FileHandle logFileFor(GameSpec spec) {
        String tail = "_seed" + spec.seed + ".txt";
        FileHandle dir = Gdx.files.local("logs");
        if (dir.isDirectory()) for (FileHandle f : dir.list()) if (f.name().startsWith("game_") && f.name().endsWith(tail)) return f;
        return dir.child("game_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date()) + tail);
    }

    /** 판 시작 때 지도 위에 잠깐 띄울 이름 */
    private String titleFor(GameSpec spec) {
        if (!spec.campaignRegion.isEmpty()) {
            Campaign.Region r = CampaignStore.load(new GdxData()).region(spec.campaignRegion);
            if (r != null) return r.name;
        }
        if (spec.route) return spec.cycle > 1 ? spec.cycle + "회차" : "길 고르기";
        return spec.teach ? "배우는 판" : "단판 대전";
    }

    /** 시작 화면에서 판을 고르면 */
    private void begin(GameSpec spec) {
        if (spec.seed == 0) spec.seed = seed != 0 ? seed : System.nanoTime();
        save.delete();
        if (!spec.campaignRegion.isEmpty()) save.save(spec, new ArrayList<Integer>(), ""); // 시작 배치만 보고 나가도 이어하기로 남게
        if (spec.cycle > 1) saveFresh(spec, "");
        info.resetLog();
        start.leave(true);
        coach.begin(spec.teach); tipQueue.clear();
        startQueue.offer(spec);
    }

    /** 하던 캠페인 판을 버리면 진 것으로 친다: 지기 직전에 나가 다시 시작해도 계절이 그대로이던 것을 막음. 버릴 캠페인 판이 없으면 null */
    private Campaign forfeited(SaveStore.Saved s) {
        if (s == null || s.spec.campaignRegion.isEmpty() || !CampaignStore.exists()) return null;
        Campaign c = CampaignStore.load(new GdxData()); Campaign.Region r = c.region(s.spec.campaignRegion);
        if (r == null || c.isOver() || c.reclaimed.contains(r.id)) return null;
        c.record(r, false, null);
        return c;
    }

    /** 새 판 시작. 하던 캠페인 판이 있으면 진 것으로 적은 뒤에 */
    private void startNew(final GameSpec spec) {
        SaveStore.Saved s = save.exists() ? save.load() : null;
        final Campaign c = forfeited(s);
        if (c == null) { replaceSave("새로 시작", new Runnable() { public void run() { begin(spec); } }); return; }
        final boolean camp = !spec.campaignRegion.isEmpty();
        Confirm.ask(stage, theme, "하던 판이 있어요", forfeitText(s, c, "새로 시작"), "새로 시작", new Runnable() { public void run() {
            save.delete(); CampaignStore.save(c);
            if (camp && c.isOver()) { start.clearResume(); start.showCampaign(""); return; } // 마지막 계절이었음
            if (camp) spec.pressure = c.pressureLevel(c.region(spec.campaignRegion));
            begin(spec);
        } });
    }
    private String forfeitText(SaveStore.Saved s, Campaign after, String ok) {
        return resumeText(s) + "\n\n" + ok + "하면 이 판은 진 것으로 쳐요. 계절 1개를 써서 " + (after.isOver() ? "캠페인이 끝나요." : after.seasonsLeft + "개가 남아요.");
    }

    /** 하던 판이 있으면 사라진다고 알리고 물은 뒤에, 없으면 바로 */
    private void replaceSave(String ok, Runnable act) {
        SaveStore.Saved s = save.exists() ? save.load() : null;
        if (s == null || s.answers.isEmpty() && s.spec.cycle == 1) { act.run(); return; } // 아직 시작 안 한 2회차도 사라지기 전에 묻는다
        Confirm.ask(stage, theme, "하던 판이 있어요", resumeText(s) + "\n\n" + ok + "하면 이 판은 사라져요. 남기려면 이어하기 후 설정 > 저장에 담아 두세요.", ok, act);
    }
    /** 저장 칸의 판 (없으면 null). 설명 줄에는 어느 모드인지도 */
    private SaveStore.Saved savedSlot(int i) {
        SaveStore slot = SaveStore.slot(i); SaveStore.Saved s = slot.exists() ? slot.load() : null;
        if (s != null && s.spec != null) s.info = resumeText(s);
        return s;
    }
    private String resumeText(SaveStore.Saved s) { return (s.spec.campaignRegion.isEmpty() ? "" : "캠페인 ") + titleFor(s.spec) + (s.info.isEmpty() ? "" : " · " + s.info) + (s.spec.rules < Rules.NOW ? " · 업데이트 전 규칙" : ""); }

    /** 불러오기: 슬롯을 이어하기 저장으로 복사한 뒤 이어하기와 같은 길로 재생. 캠페인 판은 저장한 때의 캠페인에서만 똑같이 재생되므로 캠페인도 그때로 되돌린다 */
    private void loadSlot(int i) {
        final SaveStore slot = SaveStore.slot(i); SaveStore.Saved s = slot.load();
        if (s == null) return;
        final Runnable go = new Runnable() { public void run() { if (save.copyFrom(slot, null, null)) resumeSaved(); } };
        final String camp = s.campaign;
        if (s.spec.campaignRegion.isEmpty()) { // 다른 모드의 판으로 갈아타면 하던 캠페인 판은 진 것
            SaveStore.Saved now = save.exists() ? save.load() : null; final Campaign lost = forfeited(now);
            if (lost != null) {
                Confirm.ask(stage, theme, "하던 판이 있어요", forfeitText(now, lost, "불러오기"), "불러오기", new Runnable() { public void run() { CampaignStore.save(lost); go.run(); } });
                return;
            }
        }
        if (camp == null || camp.equals(CampaignStore.text())) { replaceSave("불러오기", go); return; }
        final Runnable back = new Runnable() { public void run() { CampaignStore.write(camp); go.run(); } };
        if (!CampaignStore.exists()) { replaceSave("불러오기", back); return; }
        Confirm.ask(stage, theme, "캠페인도 돌아가요", "이 판을 저장한 뒤로 캠페인이 바뀌었어요. 불러오면 캠페인도 저장한 때로 돌아가고, 그 뒤에 되찾은 지역과 강화, 하던 판은 사라져요.", "불러오기", back);
    }

    private void resumeSaved() {
        SaveStore.Saved s = save.load();
        if (s == null || s.spec == null) { save.delete(); showStartMenu(); return; }
        resumeAnswers = s.answers.isEmpty() ? null : s.answers;
        info.resetLog();
        start.leave(false);
        coach.begin(s.spec.teach); tipQueue.clear();
        startQueue.offer(s.spec);
    }

    private void showStartMenu() {
        clearBoard();
        String resume = null;
        if (save.exists()) { SaveStore.Saved s = save.load(); if (s != null) resume = resumeText(s); }
        start.showMenu(resume);
    }

    // ================================================================ 화면 구성
    private void buildUi() {
        root = new Table();
        root.setFillParent(true);
        root.setBackground(theme.tint(Theme.BG));
        stage.addActor(root);

        topBar = new TopBar(theme, new Runnable() { public void run() { if (snap != null) openMenu(); } });
        // 위쪽 막대를 누르면 "이기는 방법" 창 (혼란 단계별 승리 조건)
        topBar.setTouchable(Touchable.enabled);
        topBar.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                if (snap != null && e.getTarget().firstAscendant(TextButton.class) == null) goalPopup.show(snap); // 메뉴 버튼은 따로
            }
        });
        topBar.onRule = new Runnable() { public void run() { if (snap != null && snap.route != null) for (Snapshot.RegionView r : snap.route.regions) if (r.front) showRegion(r.id); } };
        topBar.onTrack = new Consumer<String>() { public void accept(String k) { flashTrack(k); } };
        root.add(topBar).growX().height(TopBar.H).row();
        mapArea = new MapArea(theme, sr, this, lay, topBar);
        Stack mapStack = new Stack();
        bubble = new HintBubble(theme);
        Table bubbleLayer = new Table(); bubbleLayer.setTouchable(Touchable.childrenOnly); bubbleLayer.addActor(bubble);
        mapStack.add(mapArea); mapStack.add(bubbleLayer);
        root.add(mapStack).grow().minHeight(0).minWidth(0).row();
        panel = new ActionPanel(theme, this, lay);
        root.add(panel).growX().height(lay.panelH);
        topBar.toFront(); // 책갈피가 목표 종이 밑에 끼워지게

        tension = new TensionOverlay(theme); stage.addActor(tension); mapArea.below(tension.box);
        tension.listener = new TensionOverlay.Listener() { public void raised(int level) { sfx.play("warn"); sfx.vibrate(level == 2 ? 250 : 120); } };

        coach = new Coach(theme, panel, mapArea.map, topBar); stage.addActor(coach);
        info = new InfoOverlay(theme); stage.addActor(info);
        info.host = new InfoOverlay.SettingsHost() {
            @Override public Profile profile() { return profile; }
            @Override public void openHelp() { toggleInfo(InfoOverlay.HELP); }
            @Override public void openLog() { toggleInfo(InfoOverlay.LOG); }
            @Override public String copyLog() { return copyLastLog(); }
            @Override public LogUpload upload() { return upload; }
            @Override public String logText() { return lastLogText(); }
            @Override public boolean atMenu() { return start.isVisible(); }
            @Override public void openPractice() { start.showSetup(); }
            @Override public void openLoad() { start.showLoad(); }
            @Override public boolean inGame() { return !start.isVisible() && shown != null && !GdxIo.KIND_END.equals(shown.ask.kind); }
            @Override public SaveStore.Saved slot(int i) { return savedSlot(i); }
            @Override public boolean saveSlot(int i) {
                String time = new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(new Date());
                return SaveStore.slot(i).copyFrom(save, time, curSpec == null ? null : curSpec.campaignSave());
            }
            @Override public void forceWin() { cardPopup.close(); pickPanel.setVisible(false); panel.clearResult(); notice.hideSilently(); io.forceWin(); }
            @Override public void quitToMenu() { giveUp = false; cardPopup.close(); pickPanel.setVisible(false); panel.clearResult(); notice.hideSilently(); io.quit(); }
        };
        menu = new MenuPopup(theme); stage.addActor(menu);
        pickPanel = new PickPanel(theme, this); stage.addActor(pickPanel);
        cardPopup = new CardPopup(theme); stage.addActor(cardPopup);
        notice = new NoticePopup(theme); stage.addActor(notice);
        tipPopup = new NoticePopup(theme); stage.addActor(tipPopup);
        landPopup = new LandPopup(theme); stage.addActor(landPopup);
        goalPopup = new GoalPopup(theme); stage.addActor(goalPopup);
        fx = new FxPlayer(theme, mapArea.map, new FxPlayer.Host() {
            @Override public void showState(Snapshot s) { mapArea.map.setSnapshot(s); topBar.update(s); tension.update(s); }
            @Override public void onEvent(GdxIo.Event e) { eventFeedback(e); panel.event(e); }
        });
        stage.addActor(fx); mapArea.below(fx.chip);
        resultScreen = new ResultScreen(theme); stage.addActor(resultScreen);
        start = new StartScreen(theme, sfx, catalog, profile, new StartScreen.Listener() {
            @Override public void start(GameSpec spec) { startNew(spec); }
            @Override public void resume() { resumeSaved(); }
            @Override public void settings() { toggleInfo(InfoOverlay.SETTINGS); }
            @Override public SaveStore.Saved slot(int i) { return savedSlot(i); }
            @Override public void load(int i) { loadSlot(i); }
            @Override public void giveUpCampaign() {
                Confirm.giveUpCampaign(stage, theme, new Runnable() { public void run() { dropCampaign(); if (!save.exists()) start.clearResume(); start.showCampaign(""); } });
            }
            @Override public void deleteSlot(int i) { SaveStore.slot(i).delete(); }
        });
        stage.addActor(start);

        // ---- 키보드 (PC): 숫자 = 선택, 0 = 건너뛰기, Enter/Space = 계속, Esc/뒤로 = 창 닫기
        stage.addListener(new InputListener() {
            @Override public boolean keyDown(InputEvent event, int keycode) {
                boolean back = keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK, enter = keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE;
                if (fx.playing()) { if (back || enter) { if (fx.waitingTap()) fx.tap(); else fx.skip(); } return true; }
                if ((back || enter) && tipPopup.isVisible()) { tipPopup.dismiss(); return true; }
                if (back && Confirm.dismiss(stage)) return true;
                if (back && menu.isVisible()) { menu.setVisible(false); return true; }
                if (back && cardPopup.isVisible()) { cardPopup.close(); return true; }
                if ((back || enter) && landPopup.isVisible()) { landPopup.setVisible(false); return true; }
                if ((back || enter) && goalPopup.isVisible()) { goalPopup.setVisible(false); return true; }
                if ((back || enter) && notice.isVisible()) { notice.dismiss(); return true; }
                if (resultScreen.isVisible()) return back; // 결과 화면은 버튼으로만 닫음
                if (back && info.isVisible()) { info.setVisible(false); return true; }
                if (back) return true; // 안드로이드 뒤로 버튼으로 앱이 바로 꺼지지 않게
                if (start.isVisible()) return false;
                GdxIo.Request r = shown;
                if (r == null) return false;
                if (enter && panel.hasResult()) { panel.continueResult(); return true; }
                if (enter && (r.pause || GdxIo.KIND_END.equals(r.ask.kind))) { io.answer(r, 0); return true; }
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

    private void openMenu() {
        menu.clearItems();
        menu.item("수호자 상태", new Runnable() { public void run() { toggleInfo(InfoOverlay.SPIRIT); } });
        menu.item("현실 예보", new Runnable() { public void run() { toggleInfo(InfoOverlay.FORECAST); } });
        menu.item("게임 기록", new Runnable() { public void run() { toggleInfo(InfoOverlay.LOG); } });
        menu.item("아이콘 설명", new Runnable() { public void run() { mapArea.toggleLegend(snap); } });
        menu.item("도움말", new Runnable() { public void run() { toggleInfo(InfoOverlay.HELP); } });
        menu.item("설정 · 저장", new Runnable() { public void run() { toggleInfo(InfoOverlay.SETTINGS); } });
        if (canFullscreen()) menu.item(fullscreen.on() ? "전체화면 끄기" : "전체화면", new Runnable() { public void run() { fullscreen.toggle(); } });
        if (info.host.inGame()) {
            menu.item("처음 화면으로 (저장됨)", new Runnable() { public void run() { info.host.quitToMenu(); } });
            if (curSpec != null && !curSpec.campaignRegion.isEmpty()) menu.item("캠페인 포기", new Runnable() { public void run() {
                Confirm.giveUpCampaign(stage, theme, new Runnable() { public void run() { info.host.quitToMenu(); giveUp = true; } });
            } });
        }
        menu.open();
    }
    /** 판 도중에 캠페인을 포기함: 판이 멈춘 뒤에 저장을 지운다 */
    private boolean giveUp;
    /** 지난 판이 끝까지 가지 않고 처음 화면으로 멈췄는지 */
    private volatile boolean stopped;
    /** 캠페인 진행과, 그 캠페인에서 하던 판의 이어하기 저장을 지운다 */
    private void dropCampaign() {
        CampaignStore.delete();
        SaveStore.Saved s = save.exists() ? save.load() : null;
        if (s != null && s.spec != null && !s.spec.campaignRegion.isEmpty()) save.delete();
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
        if (r != shown && !start.leaving()) {
            shown = r; autoTimer = 0; bubble.hide();
            if (r != null && r.events != null && !r.events.isEmpty()) {
                // 지도 위 사건 연출을 먼저 보여 주고, 끝나면 질문/안내 창
                panel.lock();
                mapArea.map.setSelectable(null); mapArea.map.setRecommended(-1);
                cardPopup.close(); pickPanel.setVisible(false);
                final GdxIo.Request req = r;
                fx.speed = profile.fastFx ? 2 : 1;
                fx.play(r.events, flight, flightLand, new Runnable() { public void run() { if (shown == req) show(req); } });
            } else if (r != null) show(r);
            else panel.lock();
        }
        if (auto && fx.waitingTap() && (autoTimer += dt) >= autoDelay) { autoTimer = 0; fx.tap(); }
        if (auto && shown != null && !start.isVisible() && (autoTimer += dt) >= autoDelay) {
            autoTimer = 0;
            if (fx.playing()) { if (fx.waitingTap()) fx.tap(); else if (autoDelay < 0.3f) fx.skip(); }
            else if (GdxIo.KIND_END.equals(shown.ask.kind)) auto = false;
            else if (notice.isVisible()) notice.dismiss();
            else if (panel.hasResult()) panel.continueResult();
            else {
                int c = Io.recommended(shown.ask);
                if (c == -2) c = shown.ask.labels.isEmpty() ? -1 : 0;
                io.answer(shown, c);
            }
        }
        coach();
        int undos = undosLeft();
        panel.setUndo(undos, undos > 0 && !fx.playing() && !notice.isVisible() && io.canUndo());
        ScreenUtils.clear(Theme.BG);
        stage.act(Math.min(dt, 1 / 30f));
        stage.draw();
    }

    private void clearBoard() {
        snap = null; lastCurrent = -2; viewSpirit = 0;
        mapArea.map.setSnapshot(null);
        topBar.resetInfo();
        tension.calm();
        panel.clearAll();
        mapArea.setTitleVisible(false);
    }

    private void show(final GdxIo.Request r) {
        if (r.snap != null) { snap = r.snap; updateBoard(); if (pendingTitle != null) { mapArea.flashTitle(pendingTitle); pendingTitle = null; } }
        else if (snap != null) clearBoard();
        mapArea.map.setRecommended(-1);
        cardPopup.close(); if (snap != null) cardPopup.setSacredAt(snap.sacredAt);
        showNotice(r);
        if (r.tips != null && profile.coachOn) for (String[] t : r.tips) {
            if (coach.teaches(t[0])) profile.seenTips.add(t[0]); // 배우는 말풍선이 같은 것을 알려 준다
            else if (!profile.seenTips.contains(t[0])) tipQueue.add(t);
        }
        if (GdxIo.KIND_END.equals(r.ask.kind) && pendingResult != null) {
            // 승패 장면 (침략자 결과 창이 떠 있으면 그 창을 닫은 뒤)
            final Profile.Result res = pendingResult; pendingResult = null;
            notice.then(new Runnable() { public void run() {
                resultScreen.backLabel = curSpec != null && !curSpec.campaignRegion.isEmpty() ? "지역 지도로" : "처음 화면으로";
                Runnable again = null; String note = null, label = "다시 하기"; int cycle = 0;
                final GameSpec old = curSpec, next = nextSpec;
                if (next != null) { // 다음 회차, 또는 진 회차를 처음부터
                    if (res.won) { label = next.cycle + "회차로 이어가기"; note = "같은 수호자로 대표 카드의 갈래를 골라 시작해요"; cycle = old.cycle; }
                    else note = next.cycle + "회차 처음부터 다시 해요";
                    again = new Runnable() { public void run() { retry = next; io.answer(r, 0); } };
                } else
                if (!res.won && old != null) {
                    boolean ok = true;
                    if (!old.campaignRegion.isEmpty()) { // 캠페인: 남은 계절이 있고 그 지역에 아직 들어갈 수 있을 때만
                        Campaign c = CampaignStore.load(new GdxData()); Campaign.Region cr = c.region(old.campaignRegion);
                        ok = cr != null && !c.isOver() && c.available().contains(cr);
                        note = "다시 하면 계절 1개를 써요 · 남은 계절 " + c.seasonsLeft;
                    }
                    if (ok) again = new Runnable() { public void run() {
                        retry = old.again(); io.answer(r, 0);
                    } };
                }
                resultScreen.show(res, new Runnable() { public void run() { io.answer(r, 0); } }, again, label, note, cycle);
                onGameEnd(res);
            } });
        }
        updateHints();
        pickPanel.setVisible(false);
        if (Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null)
            notice.then(new Runnable() { public void run() { if (shown == r) pickPanel.show(r); } }); // 안내 창(게임 시작 등)을 가리지 않게, 닫은 뒤에
        panel.show(snap, r, viewSpirit);
        boolean land = Io.KIND_LAND.equals(r.ask.kind) && !panel.hasResult();
        mapArea.map.setSelectable(land ? r.ask.keys : null);
        if (land) mapArea.map.focus(r.ask.keys); else mapArea.map.backToFront();
        mapArea.map.setRegionOptions(Io.KIND_REGION.equals(r.ask.kind) && !panel.hasResult() ? r.ask.ids : null);
        // 카드 고르기·빠른 능력 동안: 이번 라운드 약탈될 땅을 빨갛게 계속 깜빡여 "먼저 막을 곳"을 보여 줌
        List<Integer> rav = new ArrayList<>();
        if (snap != null && ("play".equals(snap.phase) || "fast".equals(snap.phase)))
            for (Snapshot.LandView l : snap.lands) if (l.ravageNext && !l.skipRavage && l.explorers + l.towns + l.forts > 0) rav.add(l.id);
        mapArea.map.setAlert(rav);
    }

    /** 길 고르기: 지도의 지역을 누르면 룰·위협·보상 */
    void showRegion(String id) {
        if (snap == null || snap.route == null) return;
        for (Snapshot.RegionView r : snap.route.regions) if (r.id.equals(id))
            tipPopup.show(r.name + (r.open || !r.stop.isEmpty() || r.info.size() < 3 ? "" : r.harsh ? " · 거친 지역" : " · 순한 지역"), Theme.HIGHLIGHT, r.info, null);
    }

    /** 땅 정보 창 */
    void showLand(Snapshot.LandView l) { if (snap != null) landPopup.show(l, snap); }

    /** 에너지·카드 수 트랙 설명 (트랙 이름을 눌렀을 때) */
    void showTracksHelp() {
        tipPopup.show("에너지와 카드 수", Theme.FEAR.cpy().lerp(Color.WHITE, 0.45f), Arrays.asList(Guide.tracks().split("\n")), null);
    }

    /** 말풍선: 다른 창이나 연출이 없을 때만. 본 안내는 다시 나오지 않게 적어 둔다 */
    private void coach() {
        while (!tipQueue.isEmpty() && (profile.seenTips.contains(tipQueue.peek()[0]) || coach.seen(tipQueue.peek()[0]))) if (profile.seenTips.add(tipQueue.poll()[0])) profile.save();
        boolean busy = shown == null || !profile.coachOn || fx.playing() || bubble.isVisible() || Confirm.open(stage);
        for (Actor a : new Actor[] { start, notice, tipPopup, info, menu, pickPanel, cardPopup, landPopup, goalPopup, resultScreen }) busy |= a.isVisible();
        coach.update(busy ? null : shown, tipQueue.peek());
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
            if (s.route == null) mapArea.map.focus(mine); // 길 고르기는 싸우는 지역을 보여 준다
        }
        lastCurrent = s.current;
        if (viewSpirit >= s.spirits.size()) viewSpirit = 0;
        if (info.isVisible() && (info.kind.equals(InfoOverlay.SPIRIT) || info.kind.equals(InfoOverlay.FORECAST)))
            info.fill(info.kind, snap, viewSpirit, null, null, true);
    }

    /** 카드·성장을 고르는 동안 쓸 수 있는 땅을 밝게 (null = 끄기) */
    void hintLands(List<Integer> ids) { if (mapArea != null) mapArea.map.setHinted(ids); }

    // ================================================================ 조각들이 부르는 동작
    void answer(GdxIo.Request r, int idx) { if (r == null) return; if (r == shown) castCard(r, idx); io.answer(r, idx); }

    /** 카드를 내거나 취소해서 손패와 낸 카드 더미 사이를 옮겨 갈 때의 소리 */
    void cardMoved() { sfx.play("card_play", 0.8f); }

    /** 지금 날아가는 카드와 닿을 땅 (수호자에게 쓰면 -1) */
    private CardFlight flight; private int flightLand = -1;
    /** 카드를 쓰기로 정한 순간: 카드가 대상 땅으로 날아가 꽂힌다 */
    private void castCard(GdxIo.Request r, int idx) {
        final CardView v = panel.cast(idx);
        if (v == null || v.getStage() == null) return;
        final int land = r.ask.keys != null ? r.ask.keys.get(idx) : -1;
        Vector2 at = v.localToStageCoordinates(new Vector2(0, 0));
        flightLand = land;
        flight = new CardFlight(theme, v.card, at.x, at.y, v.getWidth(), v.getHeight(), new CardFlight.Target() {
            @Override public Vector2 at() { return land >= 0 ? mapArea.map.landPoint(land) : new Vector2(Ui.VW * 0.2f, lay.panelH - 40); } // 땅이 없으면 수호자의 에너지 쪽으로
            @Override public void hit() { flight = null; if (land >= 0) mapArea.map.flash(land, -1, CardView.speedColor(v.card), "", 0.3f); }
        });
        stage.addActor(flight);
        sfx.play("card_use", 0.7f);
    }

    /** 지도에서 땅을 누름. 언제나 먼저 고르기만 하고, 같은 땅을 한 번 더 누르면 결정. */
    void pickLand(int id) {
        final GdxIo.Request r = shown;
        if (r == null || r.ask.keys == null || !Io.KIND_LAND.equals(r.ask.kind) || panel.hasResult()) return;
        int i = r.ask.keys.indexOf(id);
        if (i < 0) return;
        if (panel.selectLand(i)) { answer(r, i); return; }
        mapArea.map.setChosen(id);
    }

    /** 길 고르기: 지도에서 다음 지역을 누름. 처음은 고르기, 한 번 더 누르면 확정 */
    void pickRegion(String id) {
        if (shown != null && Io.KIND_REGION.equals(shown.ask.kind)) panel.pick(shown.ask.ids.indexOf(id));
    }
    void regionPicked(String id) { mapArea.map.setRegionChosen(id); }

    void selectSpirit(int idx) {
        viewSpirit = idx; panel.setView(idx);
        if (info.isVisible() && info.kind.equals(InfoOverlay.SPIRIT)) info.fill(InfoOverlay.SPIRIT, snap, viewSpirit, null, null, true);
    }

    /** 카드 크게 보기 (읽기만) */
    void zoomCard(Snapshot.CardView c) { cardPopup.open(c, false, null, null, null, null); }

    void openPick() { if (shown != null && Io.KIND_PICK.equals(shown.ask.kind)) pickPanel.show(shown); }

    void openPickCard(final GdxIo.Request r, final int idx) {
        cardPopup.open(r.ask.cards.get(idx), true, r.ask.prompt.contains("뺄 카드") ? "이 카드 빼기" : "이 카드 고르기", new Runnable() { public void run() { pickPanel.setVisible(false); io.answer(r, idx); } }, null, null);
    }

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
        for (Snapshot.LandView l : snap.lands) if (kind.equals("build") ? l.buildNext : kind.equals("ravage") && l.ravageNext) if (!mapArea.map.isCalm(l.id)) ids.add(l.id);
        mapArea.map.flash(ids, 2.2f);
        String msg = kind.equals("explore") ? snap.deckLeft == 0 ? snap.holdRounds > 0 ? "다음 등장 차례까지 버티면 승리예요" : "현실 덱이 비었어요. 다음 등장 차례가 되면 패배해요"
                : "다음 등장 카드는 아직 몰라요 (" + snap.nextStage + "단계 카드" + (snap.route != null ? ")" : ", 남은 " + snap.deckLeft + "장)")
                : ids.isEmpty() ? (kind.equals("build") ? "이번 라운드 강화될 땅이 없어요" : "이번 라운드 공격될 땅이 없어요")
                : (kind.equals("build") ? "이번 라운드 강화: " : "이번 라운드 공격: ") + ids.size() + "곳 (깜빡이는 땅)";
        bubble.flash(msg, 3);
    }

    /** 마지막으로 추천을 본 질문 */
    private GdxIo.Request hinted;
    private void updateHints() { int n = uses().hintsLeft(); panel.setHints(n); pickPanel.setHints(n); }

    /** 마지막으로 미리 굴려 본 질문과 그 답 (같은 질문을 다시 누르면 다시 계산하지 않음) */
    private GdxIo.Request lookedAt; private int lookedPick;
    /** 미리 굴려 보는 추천: 같은 판을 다시 만들어 지금까지의 답을 재생하고 후보마다 이번 라운드 끝까지 굴려 본다 (엔진 Lookahead) */
    private int lookahead(GdxIo.Request r) {
        if (lookedAt == r) return lookedPick;
        GameSpec sp = curSpec;
        int b;
        if (sp == null) b = Io.recommended(r.ask);
        else {
            final String specText = sp.write(), camp = sp.campaignSave();
            final Map<String, String> cache = new HashMap<>();
            final GdxData raw = new GdxData();
            final DataSource ds = new DataSource() {
                @Override public String read(String path) {
                    if (cache.containsKey(path)) return cache.get(path);
                    String v = raw.read(path); cache.put(path, v); return v;
                }
            };
            long t0 = System.currentTimeMillis();
            b = Lookahead.recommend(new Lookahead.Factory() {
                @Override public Game build(Io x) { return PlayRecord.build(ds, x, specText, camp); }
            }, io.recordSoFar(), r.ask);
            Gdx.app.log("island", "lookahead " + (System.currentTimeMillis() - t0) + "ms");
        }
        lookedAt = r; lookedPick = b;
        return b;
    }

    /** 추천: 선택지를 강조하고, 땅이면 지도에서, 카드면 손패/카드 창에서 크게 보여 준다. */
    void showHint() {
        GdxIo.Request r = shown;
        if (r == null) return;
        int b = lookahead(r);
        if (b == -2) { bubble.show("이 선택에는 정해진 추천이 없어요.", null, 0); return; }
        if (hinted != r) { // 같은 질문에서 다시 보는 건 세지 않는다
            if (uses().hintsLeft() <= 0) return;
            hinted = r; uses().useHint();
            updateHints();
        }
        // 선택지에 붙은 이유는 점수로 고른 추천의 것. 미리 굴려 보고 다른 것을 골랐으면 그 이유를 말한다
        String reason = b != Io.recommended(r.ask) ? "이번 라운드를 미리 굴려 보니 결과가 가장 좋았어요." : b == -1 ? r.ask.skipReason : r.ask.reasons != null ? r.ask.reasons[b] : null;
        String what = b == -1 ? r.ask.skipLabel : Io.KIND_LAND.equals(r.ask.kind) && r.ask.names != null ? r.ask.names.get(b) : Ui.noAdj(r.ask.labels.get(b));
        // 추천은 고른 상태로 보여 주기만 한다. 확정은 플레이어가 주 버튼으로. 이유는 말풍선으로.
        if (snap != null && snap.current >= 0 && viewSpirit != snap.current) selectSpirit(snap.current);
        if (Io.KIND_CARD.equals(r.ask.kind) && b >= 0 && r.ask.ids != null && snap != null) {
            for (Snapshot.CardView c : snap.spirits.get(viewSpirit).hand) if (c.id.equals(r.ask.ids.get(b))) what = c.name;
        }
        if (b >= 0 && r.ask.cards != null) what = r.ask.cards.get(b).name;
        if (Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null) { pickPanel.show(r); pickPanel.recommend(b); }
        panel.recommend(b);
        if (Io.KIND_LAND.equals(r.ask.kind) && b >= 0 && r.ask.keys != null) mapArea.map.setRecommended(r.ask.keys.get(b));
        bubble.show(reason != null && !reason.isEmpty() ? shortReason(named(reason, shown == null ? null : shown.snap)) : "특별한 이유 없이 무난한 선택이에요.", "추천: " + shortWhat(named(what, shown == null ? null : shown.snap)), 0);
    }

    void toggleInfo(String kind) {
        if (info.isVisible() && info.kind.equals(kind)) { info.setVisible(false); return; }
        info.fill(kind, snap, viewSpirit, shown != null ? shown.help : null, log, false);
    }

    /** 마지막 선택 되돌리기. 지금 단계에서 한 선택만 되고, 넘긴 단계로는 못 돌아간다 (같은 판을 다시 재생하므로 결과가 똑같이 이어진다) */
    void undo() {
        if (!io.canUndo() || undosLeft() <= 0) return;
        uses().useUndo(snap.round);
        cardPopup.close(); pickPanel.setVisible(false); info.setVisible(false);
        io.undo();
    }

    /** 판이 끝났을 때 (소리·진동은 5단계) */
    private void onGameEnd(Profile.Result res) {
        tension.calm();
        sfx.play(res.won ? "win" : "lose");
        sfx.vibrate(res.won ? 120 : 500);
    }

    /** 사건 하나가 지도에 나올 때의 소리·진동 */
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
            case "hurt": sfx.play("hit", 0.8f); break;
            case "defend": case "strike": sfx.play("destroy", 0.6f); break;
            default: break;
        }
    }

    private void showLands(GdxIo.Request r) {
        if (!Io.KIND_LAND.equals(r.ask.kind)) return;
        mapArea.map.setSelectable(r.ask.keys); mapArea.map.focus(r.ask.keys);
    }
    /** "[3] 증인석: ..." / "[3] [5] ..." 의 땅 번호를 이름으로 (지도에는 이름만 있으므로) */
    static String named(String t, Snapshot s) {
        if (t == null || s == null || t.indexOf('[') < 0) return t;
        for (Snapshot.LandView l : s.lands) {
            String id = "[" + l.id + "]";
            t = t.replace(id + " " + l.name, l.name).replace(id + " 에서", l.name + "에서")
                    .replace(id + " 로 ", GameText.j(l.name, "로") + " ").replace(id, l.name);
        }
        return t;
    }
    static List<String> named(List<String> lines, Snapshot s) {
        List<String> out = new ArrayList<>();
        for (String ln : lines) out.add(named(ln, s));
        return out;
    }
    /** 카드 설명 줄에서 카드 이름처럼 이미 보이는 것을 뺀다 */
    static List<String> cardLines(List<String> lines, String name) {
        List<String> clean = new ArrayList<>(); String head = "혼란 카드 [" + name + "] ";
        for (String ln : lines) {
            String s = ln.trim();
            if (s.startsWith("== 이벤트")) continue; // 제목과 카드에 이미 있음
            clean.add(s.startsWith(head) ? "  " + s.substring(head.length()) : ln);
        }
        return clean;
    }
    /**
     * 큰 안내 창: 침략자 단계 결과, 읽기 멈춤(라운드 성과 등), 게임 시작 안내.
     * 읽기 멈춤이면 창을 눌러 닫을 때 게임이 넘어간다.
     */
    private void showNotice(final GdxIo.Request r) {
        notice.hideSilently();
        Runnable cont = r.pause ? new Runnable() { public void run() { io.answer(r, 0); } } : null;
        if (r.invader != null) {
            String t = r.title != null ? r.title : "앨리스의 차례 결과";
            Color c = t.startsWith("혼란 카드") ? Theme.FEAR : t.startsWith("이벤트") ? Theme.EVENT : Theme.ENEMY;
            List<String> lines = named(NoticePopup.compress(r.invader), r.snap);
            String kind = t.startsWith("이벤트: ") ? "이벤트" : t.startsWith("혼란 카드: ") ? "혼란 카드" : t.startsWith("얼룩 카드") ? "얼룩 카드" : null;
            if (kind != null) { // 방금 뽑은 카드를 그대로 보여 주고 옆에 설명
                String name = kind.equals("얼룩 카드") ? (r.snap != null && r.snap.blightName != null ? r.snap.blightName : "바랜 나라") : t.substring(t.indexOf(": ") + 2);
                notice.showCard(kind.equals("얼룩 카드") ? "나라가 바랬어요" : kind, c, kind, name, cardLines(lines, name), cont);
            } else if (GdxIo.KIND_END.equals(r.ask.kind)) notice.show(t, c.cpy().lerp(Color.WHITE, 0.35f), lines, cont);
            else panel.showResult(t, lines, cont != null ? cont : new Runnable() { public void run() { if (shown == r) showLands(r); } });
        } else if (r.recent != null && !r.recent.trim().isEmpty() && (r.pause || r.recent.contains("게임 시작!"))) {
            String head = NoticePopup.titleFor(r.recent);
            List<String> start = NoticePopup.split(r.recent);
            if (OpeningArt.told && r.recent.contains("카드 한 벌일 뿐")) { start = new ArrayList<>(); for (String l : NoticePopup.split(r.recent)) if (!l.trim().startsWith("> ")) start.add(l); } // 방금 그림으로 본 장면은 글로 되풀이하지 않는다
            OpeningArt.told = false;
            if ("게임 시작".equals(head) && r.snap != null && r.snap.route != null) { notice.showStart(r.snap, start, cont); return; }
            int from = r.recent.indexOf("\n===== " + head + " ====="); // 새 지역 안내에 앞서 고른 보상 글이 섞이지 않게
            notice.show(head, null, from < 0 ? start : NoticePopup.split(r.recent.substring(from + 1)), cont);
        }
    }

    @Override public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
        // 전체화면을 켜고 끄면 화면 높이가 달라진다: 아래 칸 높이를 다시 맞춘다
        float h = new Ui.Layout(stage.getHeight()).panelH;
        if (h != lay.panelH) {
            lay = new Ui.Layout(stage.getHeight());
            root.getCell(panel).height(h); root.invalidateHierarchy();
            panel.setPanelHeight(h);
        }
    }

    @Override public void dispose() {
        if (io != null) io.shutdown();
        stage.dispose(); sr.dispose(); theme.dispose(); if (sfx != null) sfx.dispose();
    }
}
