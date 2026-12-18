package island.console;

import island.engine.DataSource;
import island.engine.Game;
import island.engine.Io;
import island.engine.Setup;

import java.util.*;

/**
 * 시뮬레이션 봇 (밸런스 측정용, --bot smart).
 * 중요한 선택마다 후보를 하나씩 골라 본 뒤, 판을 처음부터 같은 시드로 다시 돌려(지금까지의 답 + 후보)
 * 2라운드 앞까지 기본 봇(추천 점수)으로 진행해 보고, 끝 상태 점수(Game.botEval)가 가장 좋은 후보를 고른다.
 * 미래를 훔쳐보지 않도록 시뮬레이션에서는 후보를 고른 직후 모르는 덱 순서를 다시 섞는다 (Game.scrambleHidden).
 */
final class SmartBot {
    /** 시뮬레이션 중단 신호 */
    static final class Stop extends RuntimeException { Stop() { super(null, null, false, false); } }

    final DataSource data; final Setup.Options opts; final long gameSeed;
    int horizon = 2, rollouts = 2, maxCandidates = 5;
    long sims;

    SmartBot(DataSource data, Setup.Options opts, long gameSeed) { this.data = data; this.opts = opts; this.gameSeed = gameSeed; }

    /** 시드 하나로 판 하나를 끝까지 둔다. */
    Game play() {
        TopIo io = new TopIo();
        Game g = Setup.newGame(data, io, new Random(gameSeed), opts);
        g.run();
        return g;
    }

    /** 이 선택을 시뮬레이션할 가치가 있는지 (피해 나누기·해결 순서 같은 사소한 선택은 기본 봇에 맡김) */
    static boolean worthSearching(Io.Ask a) {
        int n = a.labels.size() + (a.skipLabel != null ? 1 : 0);
        if (n < 2 || a.scores == null) return false;
        String p = a.prompt;
        if (p.contains("줄 침략자") || p.contains("순서")) return false;
        return true;
    }

    /** 후보 목록: 점수 상위 maxCandidates 개 (+건너뛰기). -1 = 건너뛰기 */
    List<Integer> candidates(Io.Ask a) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < a.labels.size(); i++) idx.add(i);
        idx.sort((x, y) -> Double.compare(a.scores[y], a.scores[x]));
        List<Integer> out = new ArrayList<>(idx.subList(0, Math.min(maxCandidates, idx.size())));
        if (a.skipLabel != null) out.add(-1);
        return out;
    }

    double simulate(List<Integer> answers, long scrambleSeed) {
        SimIo io = new SimIo(answers, scrambleSeed);
        Game g = Setup.newGame(data, io, new Random(gameSeed), opts);
        io.g = g;
        try { g.run(); } catch (Stop s) { /* 지평선 도달 */ }
        sims++;
        return g.botEval();
    }

    /** 실제 판의 Io: 중요한 선택은 시뮬레이션으로, 나머지는 기본 봇으로 */
    final class TopIo extends Io {
        final List<Integer> answers = new ArrayList<>();
        final Random noise = new Random(gameSeed * 31 + 7);
        @Override public void println(String s) { }
        @Override public void pause(String prompt) { }
        @Override public int ask(Ask a) {
            int pick;
            if (a.labels.isEmpty()) pick = -1;
            else if (worthSearching(a)) {
                double bestV = -1e18; pick = Io.best(a, null);
                for (int c : candidates(a)) {
                    List<Integer> tryAns = new ArrayList<>(answers); tryAns.add(c);
                    double v = 0;
                    for (int r = 0; r < rollouts; r++) v += simulate(tryAns, gameSeed * 1000003L + answers.size() * 101L + r);
                    v /= rollouts;
                    if (c >= 0 && a.scores != null) v += a.scores[c] * 0.01; // 동점이면 추천 점수 순
                    if (v > bestV) { bestV = v; pick = c; }
                }
            } else pick = a.scores != null ? Io.best(a, noise) : noise.nextInt(a.labels.size());
            answers.add(pick);
            return pick;
        }
    }

    /** 시뮬레이션 Io: 정해진 답을 재생한 뒤 기본 봇으로 horizon 라운드까지 진행 */
    final class SimIo extends Io {
        final List<Integer> answers; final long scrambleSeed; int pos; Game g; int startRound = -1; final Random noise;
        SimIo(List<Integer> answers, long scrambleSeed) { this.answers = answers; this.scrambleSeed = scrambleSeed; noise = new Random(scrambleSeed); }
        @Override public void println(String s) { }
        @Override public void pause(String prompt) { }
        @Override public int ask(Ask a) {
            if (pos < answers.size()) {
                int v = answers.get(pos++);
                if (pos == answers.size()) { startRound = g.round; g.scrambleHidden(new Random(scrambleSeed)); }
                return v;
            }
            if (g.round >= startRound + horizon) throw new Stop();
            if (a.labels.isEmpty()) return -1;
            return a.scores != null ? Io.best(a, noise) : noise.nextInt(a.labels.size());
        }
    }
}
