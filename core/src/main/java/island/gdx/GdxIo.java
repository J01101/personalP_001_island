package island.gdx;

import java.util.ArrayList;
import java.util.List;

import island.engine.Io;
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
        Request(Ask ask, Snapshot snap, String recent, String help, boolean pause) {
            this.ask = ask; this.snap = snap; this.recent = recent; this.help = help; this.pause = pause;
        }
    }
    /** 화면이 닫힐 때 게임 스레드를 끝내기 위한 신호. */
    static final class Shutdown extends RuntimeException { }

    private static final int RECENT_MAX = 80;
    private final Object lock = new Object();
    private final List<String> newLines = new ArrayList<>();
    private final List<String> recent = new ArrayList<>();
    private Request current;
    /** 침략자 단계 동안 출력된 줄 모음 */
    private final List<String> invaderLines = new ArrayList<>();
    private boolean inInvader, inTut;
    private int answer;
    private boolean answered, shutdown;

    @Override public boolean drawsMap() { return true; }

    @Override public void println(String s) {
        synchronized (lock) {
            newLines.add(s);
            for (String line : s.split("\n", -1)) {
                if (!line.startsWith("================ 새 게임")) recent.add(line); // 판 구분선은 기록 창에만
                String t = line.trim();
                if (t.startsWith("====== 침략자 단계")) { inInvader = true; invaderLines.clear(); }
                else if (t.startsWith("======") || t.startsWith("#####")) inInvader = false;
                else if (inInvader && !inTut && !t.isEmpty() && !t.equals("[튜토리얼]")) invaderLines.add(line);
            }
            while (recent.size() > RECENT_MAX) recent.remove(0);
        }
    }

    /** 튜토리얼 안내: 상자 장식 없이 [튜토리얼] 머리말과 본문만 (침략자 결과 창에는 넣지 않음). */
    @Override public void tutorial(String text) {
        synchronized (lock) { inTut = true; }
        println("[튜토리얼]");
        println(text);
        synchronized (lock) { inTut = false; }
        pause();
    }

    /** 게임이 끝났을 때 묻는 질문의 종류 (한 개짜리라도 자동으로 넘기지 않음) */
    public static final String KIND_END = "end";

    @Override public int ask(Ask a) {
        // 고를 것이 하나뿐이고 건너뛸 수도 없으면 (예: 해결 순서 마지막 하나) 묻지 않고 바로 진행
        if (a.labels.size() == 1 && a.skipLabel == null && !KIND_END.equals(a.kind)) return 0;
        return request(a, false);
    }

    @Override public void pause(String msg) {
        Ask a = new Ask("읽은 뒤 계속하세요.");
        a.labels.add("계속");
        request(a, true);
    }

    // ------------------------------------------------ 저장 / 이어하기
    /** 답 하나가 정해질 때마다 불린다 (게임 스레드). 저장 파일 갱신용. */
    public interface Recorder { void answered(List<Integer> all); }
    private final List<Integer> replay = new ArrayList<>(), record = new ArrayList<>();
    private Recorder recorder;
    /** 새 판 시작 전에: 이전 판의 답 목록(이어하기면 그 목록, 아니면 빈 목록) */
    public void startRecording(List<Integer> previous, Recorder r) {
        synchronized (lock) {
            replay.clear(); record.clear(); recorder = r;
            if (previous != null) replay.addAll(previous);
        }
    }
    public void stopRecording() { synchronized (lock) { replay.clear(); recorder = null; } }
    /** 이어하기로 답을 다시 넣는 중인지 */
    public boolean replaying() { synchronized (lock) { return !replay.isEmpty(); } }

    private int request(Ask a, boolean pause) {
        // 이어하기: 저장된 답을 바로 돌려준다
        synchronized (lock) {
            if (!replay.isEmpty() && !KIND_END.equals(a.kind)) {
                int v = replay.remove(0);
                record.add(v);
                if (replay.isEmpty()) { invaderLines.clear(); inInvader = false; }
                return v;
            }
        }
        // 상태 복사는 게임 스레드에서 (게임 객체를 만지는 유일한 스레드)
        Snapshot snap = game != null ? game.snapshot() : null;
        String helpText = help.get();
        synchronized (lock) {
            StringBuilder sb = new StringBuilder();
            int start = 0, end = recent.size();
            while (start < end && recent.get(start).trim().isEmpty()) start++;
            while (end > start && recent.get(end - 1).trim().isEmpty()) end--;
            for (int i = start; i < end; i++) { if (sb.length() > 0) sb.append('\n'); sb.append(recent.get(i)); }
            recent.clear();
            current = new Request(a, snap, sb.toString(), helpText, pause);
            if (!invaderLines.isEmpty() && (pause || !inInvader)) { current.invader = new ArrayList<>(invaderLines); invaderLines.clear(); }
            answered = false;
            while (!answered) {
                if (shutdown) throw new Shutdown();
                try { lock.wait(); } catch (InterruptedException e) { throw new Shutdown(); }
            }
            current = null;
            if (recorder != null && !KIND_END.equals(a.kind)) { record.add(answer); recorder.answered(new ArrayList<>(record)); }
            return answer;
        }
    }

    // ------------------------------------------------ 화면(렌더) 스레드에서 부르는 메서드
    /** 지금 대기 중인 요청. 없으면 null (게임이 계산 중). */
    public Request pending() { synchronized (lock) { return current; } }

    /** 마지막으로 가져간 뒤 새로 출력된 줄들. */
    public List<String> drainLines() {
        synchronized (lock) {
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
