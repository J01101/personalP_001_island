package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import island.engine.Io;
import island.engine.LogBrief;
import island.engine.PlayRecord;
import island.engine.Snapshot;

/**
 * 게임 로직(별도 스레드)과 libGDX 화면(렌더 스레드) 사이의 다리.
 *  - 게임 스레드는 ask/pause 에서 멈추고, 화면이 answer() 를 부르면 다시 진행한다.
 *  - 게임 상태는 ask 시점에 Snapshot 으로 복사해 넘기므로 화면은 게임 객체를 직접 만지지 않는다.
 */
public class GdxIo extends Io {
    /** 화면에 보여 줄 선택 요청 하나. */
    public static final class Request {
        public final Ask ask; public final Snapshot snap; public final String recent, help; public final boolean pause;
        /** 직전에 지나간 침략자 단계 결과 줄들 (없으면 null). 화면이 결과 창으로 띄운다. */
        public List<String> invader;
        /** 직전 요청 뒤로 일어난 지도 사건들 (없으면 null). 화면이 지도 위 연출로 보여 준다. */
        public List<Event> events;
        /** 처음 보는 규칙 안내 (없으면 null) */
        public List<String[]> tips;
        /** 침략자 단계 중간 멈춤의 창 제목 (없으면 null) */
        public String title;
        /** 지금 쓰는 능력 (바로 앞 능력 고르기에서 고른 카드·선천 능력, 없으면 null). 대상 땅을 고를 때 같이 보여 준다 */
        public Snapshot.CardView using;
        /** 이 질문을 낳은 이벤트·혼란 카드: 설명을 질문과 한 화면에 보여 준다 (없으면 null) */
        public Card card;
        Request(Ask ask, Snapshot snap, String recent, String help, boolean pause) {
            this.ask = ask; this.snap = snap; this.recent = recent; this.help = help; this.pause = pause;
        }
    }
    /** 펼쳐진 이벤트·혼란 카드: 창 제목("이벤트: 이름")과 설명 줄들 */
    public static final class Card {
        public final String title; public final List<String> lines;
        Card(String title, List<String> lines) { this.title = title; this.lines = lines; }
    }
    /** 지도 사건 하나와 그 직후의 게임 상태 */
    public static final class Event {
        public final String type, text; public final int land, to; public final Snapshot snap;
        Event(String type, int land, int to, String text, Snapshot snap) { this.type = type; this.land = land; this.to = to; this.text = text; this.snap = snap; }
    }
    private final List<Event> events = new ArrayList<>();

    @Override public void event(String type, int land, int to, String text) {
        if (game == null) return;
        synchronized (lock) { if (quiet || !replay.isEmpty()) return; } // 이어하기/되돌리기 재생 중에는 연출 없음
        Snapshot sn = game.snapshot();
        synchronized (lock) { events.add(new Event(type, land, to, text, sn)); }
    }

    private final List<String[]> tips = new ArrayList<>();
    @Override public void tip(String key, String title, String text) {
        synchronized (lock) {
            if (quiet || !replay.isEmpty()) return;
            for (String[] t : tips) if (t[0].equals(key)) return;
            tips.add(new String[]{key, title, text});
        }
    }

    /** 화면이 닫힐 때 게임 스레드를 끝내기 위한 신호. */
    static final class Shutdown extends RuntimeException { }
    /** 되돌리기: 판을 처음부터 다시 만들고 answers 까지 재생한다. */
    static final class Undo extends RuntimeException {
        final List<Integer> answers;
        Undo(List<Integer> a) { super(null, null, false, false); answers = a; }
    }
    /** 처음 화면으로: 저장은 그대로 두고 판을 멈춘다. */
    static final class Quit extends RuntimeException { Quit() { super(null, null, false, false); } }
    /** 테스트용: 지금 판을 승리로 끝냄 */
    static final class ForceWin extends RuntimeException { ForceWin() { super(null, null, false, false); } }
    /** 기록에서 읽기 멈춤(계속)의 답 표시. 되돌리기는 이것을 건너뛰고 실제 선택을 하나 지운다. */
    private static final int PAUSE_MARK = PlayRecord.PAUSE_MARK;
    private boolean undoRequested, quitRequested, logReset, winRequested;
    /** 재생(이어하기/되돌리기)이 끝난 뒤 진행 메시지 칸에 보여 줄 한 줄 */
    private volatile String replayNote;
    public void setReplayNote(String s) { replayNote = s; }

    private static final int RECENT_MAX = 600;
    private final Object lock = new Object();
    private final List<String> newLines = new ArrayList<>();
    private final List<String> recent = new ArrayList<>();
    private Request current;
    /** 되돌린 뒤 그 질문이 다시 뜰 때까지: 이미 본 연출·안내를 되풀이하지 않는다 */
    private boolean quiet;
    /** 침략자 단계 동안 출력된 줄 모음 */
    private final List<String> invaderLines = new ArrayList<>();
    private boolean inInvader;
    private int answer;
    private boolean answered, shutdown;

    @Override public boolean drawsMap() { return true; }

    // ---- 판 기록 파일 (logs/game_날짜_seed번호.txt). 되돌리기·이어하기 때는 처음부터 다시 쓰므로 늘 한 판 전체가 들어 있다.
    private final StringBuilder logText = new StringBuilder();
    private FileHandle logFile;
    /** 앞 회차의 (줄인) 기록. 이어진 회차에서는 이것까지 한 로그로 남긴다. 없으면 빈 글 */
    private String logBefore = "";
    /** 앞 회차 기록과 이번 회차 기록 사이의 줄 */
    static final String LOG_NEXT = "\n######## 이어진 회차 ########\n";
    /** before : 앞 회차의 기록 (없으면 빈 글) */
    void setLogFile(FileHandle f, String before) { synchronized (lock) { logFile = f; logText.setLength(0); logBefore = before; } }
    FileHandle logFile() { return logFile; }
    /** 웹에서 최근 한 판 기록을 남겨 두는 이름 (로그 복사용) */
    static final String LAST_LOG = "island-lastlog.txt";
    /** 지금(또는 방금 끝난) 판의 기록 전체. 앞 회차가 있으면 LOG_NEXT 로 나눠 앞에 붙는다. 없으면 빈 글 */
    String logSnapshot() { synchronized (lock) { return logBefore.isEmpty() || logText.length() == 0 ? logText.toString() : logBefore + LOG_NEXT + logText; } }
    /** 복사용 기록에만 덧붙인다 (판이 끝난 뒤의 판 요약) */
    void logOnly(String text) { synchronized (lock) { logText.append(text); } }
    void flushLog() {
        String text; FileHandle f;
        synchronized (lock) { f = logFile; text = logSnapshot(); }
        if (LocalStore.web()) { if (text.length() > 0) LocalStore.write(LAST_LOG, text); return; } // 웹: 파일 대신 브라우저 저장소에 최근 한 판
        if (f == null) return;
        try { f.writeString(text, false, "UTF-8"); } catch (Exception e) { Gdx.app.error("island", "log write", e); }
    }

    @Override public void println(String s) {
        synchronized (lock) {
            logText.append(s).append('\n');
            String more = LogBrief.extra(s, game); if (more != null) logText.append(more).append('\n'); // 복사용 기록에만 (화면에는 안 나옴)
            newLines.add(s);
            for (String line : s.split("\n", -1)) {
                // 판 구분선, 라운드 머리말, "의 차례" 줄은 기록 창에만 (화면 위쪽 줄과 흐름 표시에 이미 보임)
                boolean logOnly = line.startsWith("================ 새 게임") || line.startsWith("===== 라운드")
                        || (line.startsWith("----- ") && line.endsWith("의 차례 -----"));
                if (!logOnly) recent.add(line);
                String t = line.trim();
                if (t.startsWith("====== 앨리스의 차례")) { inInvader = true; invaderLines.clear(); }
                else if (t.startsWith("======") || t.startsWith("#####")) inInvader = false;
                else if (inInvader && !t.isEmpty()) invaderLines.add(line);
            }
            while (recent.size() > RECENT_MAX) recent.remove(0);
        }
    }

    /** 게임이 끝났을 때 묻는 질문의 종류 (한 개짜리라도 자동으로 넘기지 않음) */
    public static final String KIND_END = "end";

    @Override public int ask(Ask a) {
        // 고를 것이 하나뿐이고 건너뛸 수도 없으면 묻지 않고 바로 진행 (단, 능력 해결 순서는 마지막 한 장도 직접 눌러 무엇을 쓰는지 알게 함)
        if (a.labels.size() == 1 && a.skipLabel == null && !KIND_END.equals(a.kind) && !Io.KIND_ORDER.equals(a.kind) && !Io.KIND_DONE.equals(a.kind)) return 0;
        return request(a, false);
    }

    private String stepTitle;
    private static final String ATTACK = "공격 결과";
    /** 공격 결과가 다음 결과 창에 같이 들어간다 */
    private boolean attackShown;
    /** 멈추지 않고 지나가되, 답 기록에는 '계속'을 남긴다 (예전 저장도 그대로 이어지게) */
    private void passPause() {
        synchronized (lock) {
            if (!replay.isEmpty()) { if (replay.get(0) == PAUSE_MARK) { replay.remove(0); mark(PAUSE_MARK, null); if (replay.isEmpty()) replayed(); } }
            else if (recorder != null) { mark(PAUSE_MARK, null); recorder.answered(new ArrayList<>(record)); } // 이 공격으로 판이 끝나도 기록에 남게
        }
    }
    private Snapshot.CardView using;
    private void remember(Ask a, int v) { if (KIND_ORDER.equals(a.kind) && a.cards != null && v >= 0) using = a.cards.get(v); }
    @Override public void pauseStep(String title) {
        if (ATTACK.equals(title)) { synchronized (lock) { attackShown = true; } passPause(); return; } // 공격 결과는 따로 멈추지 않고 강화·등장 결과와 한 번에
        if (island.engine.Game.ROUND_RESULT.equals(title)) { // 라운드 결과는 다음 배너에 한 줄로. 자세한 내용은 기록 창에
            boolean idle; synchronized (lock) { idle = invaderLines.isEmpty(); if (idle) recent.clear(); }
            if (idle) { passPause(); return; }
            title = null; // 아직 못 보여 준 결과가 남아 있으면 그것을 보여 주고 멈춘다
        }
        synchronized (lock) { stepTitle = attackShown && title != null ? "공격·" + title : title; attackShown = false; }
        pause();
    }

    /** 펼쳤지만 아직 화면에 보이지 않은 카드. 다음 질문에 붙거나, 묻는 것이 없으면 cardEnd 에서 창으로 뜬다 */
    private Card card;
    @Override public void cardStep(String title, boolean asks) {
        if (!asks) { pauseStep(title); return; }
        synchronized (lock) { 
            int from = invaderLines.size() - 1; // 이 카드의 줄만. 앞 카드가 한 일은 다음 결과 창에 남긴다
            while (from > 0 && !invaderLines.get(from).startsWith("== 이벤트") && !invaderLines.get(from).startsWith("혼란 카드 [")) from--;
            List<String> own = invaderLines.subList(Math.max(0, from), invaderLines.size());
            card = new Card(title, new ArrayList<>(own)); own.clear();
        }
        passPause();
    }
    @Override public void cardEnd() {
        Card c; synchronized (lock) { c = card; card = null; if (quiet || !replay.isEmpty()) return; }
        if (c != null) request(readOn(), true, c);
    }
    private static Ask readOn() { Ask a = new Ask("읽은 뒤 계속하세요."); a.labels.add("계속"); return a; }

    @Override public void pause(String msg) {
        request(readOn(), true);
    }

    // ------------------------------------------------ 저장 / 이어하기
    /** 답 하나가 정해질 때마다 불린다 (게임 스레드). 저장 파일 갱신용. */
    public interface Recorder { void answered(List<Integer> all); }
    private final List<Integer> replay = new ArrayList<>(), record = new ArrayList<>();
    /** record 의 답마다 그때의 단계 (Game.stepKey), 플레이어가 고르지 않은 답이면 null / 지금 질문의 단계 */
    private final List<String> steps = new ArrayList<>();
    private String step = "";
    private Recorder recorder;
    /** 새 판 시작 전에: 이전 판의 답 목록(이어하기면 그 목록, 아니면 빈 목록) */
    public void startRecording(List<Integer> previous, Recorder r) {
        synchronized (lock) {
            replay.clear(); record.clear(); steps.clear(); recorder = r; using = null; card = null; attackShown = false;
            if (previous != null) replay.addAll(previous);
        }
    }
    /** 이 판의 지금까지 답 (미리 굴려 보는 추천용) */
    public List<Integer> recordSoFar() { synchronized (lock) { return new ArrayList<>(record); } }
    public void stopRecording() { synchronized (lock) { replay.clear(); recorder = null; } }

    private void mark(int v, String at) { record.add(v); steps.add(at); }
    /** 재생이 막 끝났을 때 */
    private void replayed() {
        invaderLines.clear(); inInvader = false; events.clear();
        recent.clear(); if (replayNote != null) recent.add(replayNote); // 재생된 진행 글은 기록 창에만
    }

    private int request(Ask a, boolean pause) { return request(a, pause, null); }
    /** late : 늦게 보여 주는 카드 설명 (답 기록에는 이미 '계속'이 남아 있어 다시 적지 않는다). 보통은 null */
    private int request(Ask a, boolean pause, Card late) {
        String now = game != null ? game.stepKey() : "";
        // 이어하기: 저장된 답을 바로 돌려준다
        synchronized (lock) {
            if (!replay.isEmpty() && !KIND_END.equals(a.kind)) {
                int raw = replay.remove(0);
                int v = raw == PAUSE_MARK ? 0 : raw;
                if (pause) stepTitle = null;
                mark(pause ? PAUSE_MARK : v, pause ? null : now);
                remember(a, v); if (!pause) card = null;
                logChoice(a, v, pause);
                if (replay.isEmpty()) replayed();
                return v;
            }
        }
        // 상태 복사는 게임 스레드에서 (게임 객체를 만지는 유일한 스레드)
        Snapshot snap = game != null ? game.snapshot() : null;
        String helpText = help.get();
        synchronized (lock) {
            if (quiet) { quiet = false; replayed(); tips.clear(); }
            StringBuilder sb = new StringBuilder();
            int start = 0, end = recent.size();
            while (start < end && recent.get(start).trim().isEmpty()) start++;
            while (end > start && recent.get(end - 1).trim().isEmpty()) end--;
            for (int i = start; i < end; i++) { if (sb.length() > 0) sb.append('\n'); sb.append(recent.get(i)); }
            recent.clear();
            step = now;
            current = new Request(a, snap, sb.toString(), helpText, pause);
            current.using = using;
            if (pause) { current.title = stepTitle; stepTitle = null; }
            if (late != null) { current.title = late.title; current.invader = late.lines; }
            else if (!pause && card != null && (KIND_CHOICE.equals(a.kind) || KIND_LAND.equals(a.kind))) { current.card = card; card = null; }
            else if (!invaderLines.isEmpty() && (pause || !inInvader)) { current.invader = new ArrayList<>(invaderLines); invaderLines.clear(); }
            if (!events.isEmpty()) { current.events = new ArrayList<>(events); events.clear(); }
            if (!tips.isEmpty()) { current.tips = new ArrayList<>(tips); tips.clear(); }
            answered = false;
            while (!answered) {
                if (shutdown) throw new Shutdown();
                if (quitRequested) { quitRequested = false; current = null; throw new Quit(); }
                if (winRequested) { winRequested = false; current = null; throw new ForceWin(); }
                if (undoRequested) { undoRequested = false; current = null; throw new Undo(undoList()); }
                try { lock.wait(); } catch (InterruptedException e) { throw new Shutdown(); }
            }
            current = null;
            logChoice(a, answer, pause); remember(a, answer);
            if (recorder != null && late == null && !KIND_END.equals(a.kind)) { mark(pause ? PAUSE_MARK : answer, pause ? null : now); recorder.answered(new ArrayList<>(record)); }
            return answer;
        }
    }

    /** 플레이어가 고른 것을 기록 창에만 남긴다 (진행 메시지에는 넣지 않음). lock 안에서 부른다. */
    private void logChoice(Ask a, int v, boolean pause) {
        if (pause || KIND_END.equals(a.kind)) return;
        String choice = choiceLine(a, v); if (choice == null) return;
        newLines.add(choice);
        logText.append(choice).append('\n');
    }

    // ------------------------------------------------ 화면(렌더) 스레드에서 부르는 메서드
    /** 지금 대기 중인 요청. 없으면 null (게임이 계산 중). */
    public Request pending() { synchronized (lock) { return current; } }

    // ------------------------------------------------ 되돌리기
    /** 지금 단계에서 한 실제 선택이 있는지 (계속 누르기만 있거나 앞 단계의 선택이면 false) */
    public boolean canUndo() {
        synchronized (lock) {
            if (current == null || recorder == null || KIND_END.equals(current.ask.kind)) return false;
            for (int i = record.size() - 1; i >= 0; i--) if (steps.get(i) != null) return steps.get(i).equals(step);
            return false;
        }
    }
    /** 마지막 실제 선택(과 그 뒤의 계속 누르기)을 지운 답 목록 */
    private List<Integer> undoList() {
        List<Integer> l = new ArrayList<>(record);
        while (!l.isEmpty() && steps.get(l.size() - 1) == null) l.remove(l.size() - 1);
        if (!l.isEmpty()) l.remove(l.size() - 1);
        return l;
    }
    /** 화면에서: 마지막 선택 되돌리기 요청 */
    public void undo() {
        synchronized (lock) { if (current != null && !answered) { undoRequested = true; lock.notifyAll(); } }
    }
    /** 화면에서 (테스트용): 지금 판을 승리로 끝냄 */
    public void forceWin() {
        synchronized (lock) { if (current != null && !answered && !KIND_END.equals(current.ask.kind)) { winRequested = true; lock.notifyAll(); } }
    }
    /** 화면에서: 판을 멈추고 처음 화면으로 (저장은 남김) */
    public void quit() {
        synchronized (lock) { if (current != null && !answered && !KIND_END.equals(current.ask.kind)) { quitRequested = true; lock.notifyAll(); } }
    }
    /** 게임 스레드에서: 되돌리기 재생을 시작하기 전에 진행 글·기록을 비운다 */
    void resetForReplay() {
        synchronized (lock) { quiet = true; newLines.clear(); recent.clear(); invaderLines.clear(); events.clear(); tips.clear(); inInvader = false; logReset = true; logText.setLength(0); }
    }

    /** 마지막으로 가져간 뒤 새로 출력된 줄들. reset[0] 이 true 가 되면 화면 기록을 먼저 비워야 한다. */
    public List<String> drainLines(boolean[] reset) {
        synchronized (lock) {
            reset[0] = logReset; logReset = false;
            if (newLines.isEmpty()) return null;
            List<String> l = new ArrayList<>(newLines);
            newLines.clear();
            return l;
        }
    }

    /** 선택 완료. choice = 선택지 번호(0부터), 건너뛰기는 -1. */
    public void answer(Request r, int choice) {
        synchronized (lock) {
            if (current != r || answered) return;
            answer = choice; answered = true;
            lock.notifyAll();
        }
    }

    public void shutdown() {
        synchronized (lock) { shutdown = true; lock.notifyAll(); }
    }
}
