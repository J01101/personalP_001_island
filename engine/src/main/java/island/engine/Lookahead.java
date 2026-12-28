package island.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 미리 굴려 보는 추천.
 * 점수가 높은 선택지 몇 개(와 건너뛰기)를 하나씩 골랐다 치고, 같은 판을 처음부터 다시 만들어 지금까지의 답을 재생한 뒤
 * 이번 라운드가 끝날 때까지 점수 추천대로 굴려 보고, 판 상태가 가장 좋은 선택지를 고른다.
 * 굴려 보기 직전에 숨은 정보(덱 순서, 앞으로의 무작위)를 섞으므로 플레이어가 모르는 것을 미리 보지 않는다.
 * 재생이 어긋나거나 실패하면 점수 추천(Io.recommended)으로 돌아간다.
 */
public final class Lookahead {
    /** 같은 판(같은 설정·씨앗)을 새로 만든다. io 는 이 클래스가 준다. */
    public interface Factory { Game build(Io io); }

    /** 후보 수, 굴려 볼 라운드 수, 후보마다 굴려 보는 횟수 */
    public static final int CAND = 3, HORIZON = 1, ROLLOUTS = 1;

    private static final class Stop extends RuntimeException { Stop() { super(null, null, false, false); } }
    private static final class Mismatch extends RuntimeException { Mismatch() { super(null, null, false, false); } }

    private Lookahead() { }
    /** 봇 측정용: 재생이 어긋나면 이유를 찍는다 */
    public static boolean DEBUG = false;

    /** 미리 굴려 보기가 의미 있는 질문인지 (선택지가 둘 이상이고 점수가 있음, 순서 정하기류는 제외) */
    public static boolean worth(Io.Ask a) {
        int n = a.labels.size() + (a.skipLabel != null ? 1 : 0);
        if (n < 2 || a.scores == null) return false;
        return a.prompt == null || !(a.prompt.contains("줄 침식") || a.prompt.contains("순서"));
    }

    /**
     * answers: 이 판의 지금까지 답 (읽기 멈춤은 PlayRecord.PAUSE_MARK, 하나뿐인 선택은 기록하지 않음 = 화면 기록과 같은 규칙).
     * 반환: Io.recommended 와 같은 규칙 (선택지 번호, 건너뛰기 -1, 추천 없음 -2).
     */
    public static int recommend(Factory f, List<Integer> answers, Io.Ask a) {
        int base = Io.recommended(a);
        if (base == -2 || !worth(a)) return base;
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < a.labels.size(); i++) idx.add(i);
        final double[] sc = a.scores;
        idx.sort((x, y) -> Double.compare(sc[y], sc[x]));
        List<Integer> cands = new ArrayList<>(idx.subList(0, Math.min(CAND, idx.size())));
        if (a.skipLabel != null) cands.add(-1);
        int pick = base; double bestV = -1e18;
        try {
            for (int c : cands) {
                double v = 0;
                for (int r = 0; r < ROLLOUTS; r++) v += rollout(f, answers, a, c, answers.size() * 101L + r);
                v /= ROLLOUTS;
                if (c >= 0) v += a.scores[c] * 0.01; // 비슷하면 점수 높은 쪽
                if (v > bestV) { bestV = v; pick = c; }
            }
        } catch (Mismatch m) {
            if (DEBUG) System.err.println("LA mismatch " + a.prompt);
            return base;
        } catch (RuntimeException e) {
            if (DEBUG) e.printStackTrace();
            return base;
        }
        return pick;
    }

    private static double rollout(Factory f, List<Integer> answers, Io.Ask target, int choice, long scr) {
        Sim io = new Sim(answers, target, choice, scr);
        Game g = f.build(io);
        io.g = g;
        try { g.run(); } catch (Stop s) { } catch (PlayRecord.ReplayIo.End e) { if (DEBUG) System.err.println("  why End pos=" + io.position() + "/" + answers.size()); throw new Mismatch(); }
        if (!io.started) throw new Mismatch();
        return eval(g);
    }

    /** 판 상태 점수: botEval + 남은 판 길이에 비례한 수입·카드 사용 수 가치 + 남은 에너지 */
    static double eval(Game g) {
        double v = g.botEval();
        if (g.over || g.route != null) return v;
        double left = Math.max(0, g.invaderDeck.size());
        for (Spirit s : g.spirits) v += (s.income() * 1.0 + s.plays() * 1.5) * Math.min(left, 8) / 4.0 + Math.min(s.energy, 8) * 0.3;
        return v;
    }

    /** 답을 재생하다가 지금 질문에 닿으면 후보를 답하고, 숨은 정보를 섞은 뒤 점수 추천대로 굴린다. */
    private static final class Sim extends PlayRecord.ReplayIo {
        final Io.Ask target; final int choice; final long scr; final Random noise;
        Game g; boolean started; int startRound;
        Sim(List<Integer> answers, Io.Ask target, int choice, long scr) {
            super(answers); this.target = target; this.choice = choice; this.scr = scr; noise = new Random(scr * 31 + 7);
        }
        @Override public void pause(String msg) { if (!started) super.pause(msg); }
        @Override public int ask(Io.Ask a) {
            if (!started) {
                if (position() < answers.size()) return super.ask(a);
                if (a.labels.size() == 1 && a.skipLabel == null && !KIND_ORDER.equals(a.kind) && !KIND_DONE.equals(a.kind)) return 0;
                // 지금 화면의 질문에 닿음
                if (mismatches > 0 || !same(a, target)) { if (DEBUG) System.err.println("  why mm=" + mismatches + " got=" + a.prompt + " " + a.labels); throw new Mismatch(); }
                started = true; startRound = g.round;
                g.scrambleHidden(new Random(scr));
                return choice;
            }
            if (g.round >= startRound + HORIZON) throw new Stop();
            if (a.labels.isEmpty()) return -1;
            return a.scores != null ? Io.best(a, noise) : noise.nextInt(a.labels.size());
        }
        static boolean same(Io.Ask a, Io.Ask b) {
            return a.labels.size() == b.labels.size() && (a.prompt == null ? b.prompt == null : a.prompt.equals(b.prompt)) && a.labels.equals(b.labels);
        }
    }
}
