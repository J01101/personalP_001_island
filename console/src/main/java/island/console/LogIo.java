package island.console;

import island.engine.Io;
import island.engine.LogBrief;
import island.engine.PlayRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * 봇이 둔 판을 정해진 답으로 다시 두며 긴 기록을 모으는 Io. 화면판의 '로그 복사'와 같은 꼴이 되도록 화면판처럼 출력시킨다.
 * 봇은 콘솔 방식으로 두었으므로 화면판에만 있는 질문은 봇이 하던 대로 넘긴다. 두 판이 같은지는 TestMain 이 결과로 확인한다.
 */
final class LogIo extends Io {
    final StringBuilder text = new StringBuilder();
    private final List<Integer> answers; private int pos;
    LogIo(List<Integer> answers) { this.answers = answers; }

    /** 봇이 고른 답을 적어 둠 (나중에 그대로 다시 두려고) */
    static final class Keep extends Io {
        final Io brain; final List<Integer> answers = new ArrayList<>();
        Keep(Io brain) { this.brain = brain; }
        @Override public void println(String s) { }
        @Override public void pause(String msg) { }
        @Override public int ask(Ask a) { int v = brain.ask(a); answers.add(v); return v; }
    }

    private static void line(StringBuilder text, String s, Io io) {
        text.append(s).append('\n');
        String more = LogBrief.extra(s, io.game); if (more != null) text.append(more).append('\n');
    }
    private static void choice(StringBuilder text, Ask a, int v) { String s = choiceLine(a, v); if (s != null) text.append(s).append('\n'); }

    @Override public boolean drawsMap() { return true; }
    @Override public void println(String s) { line(text, s, this); }
    @Override public void pause(String msg) { }
    @Override public int ask(Ask a) {
        if (KIND_DONE.equals(a.kind)) return 0; // 콘솔에는 없는 확인
        int v = answers.get(pos++);
        if (a.labels.size() > 1 || a.skipLabel != null || KIND_ORDER.equals(a.kind)) choice(text, a, v); // 하나뿐인 선택은 화면판처럼 안 적음
        return v;
    }

    /** 사람이 둔 판 요약(#판기록)을 다시 두며 긴 기록을 모음 */
    static final class Replay extends PlayRecord.ReplayIo {
        final StringBuilder text = new StringBuilder();
        Replay(List<Integer> answers) { super(answers); }
        @Override public void println(String s) { line(text, s, this); }
        @Override protected void onAnswer(Ask a, int v) { choice(text, a, v); }
    }
}
