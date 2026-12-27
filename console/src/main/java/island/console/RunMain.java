package island.console;

import island.engine.*;

import java.util.*;
import java.util.concurrent.*;

/**
 * 회차 시험판 봇 (--run --games N): 회차 N번을 돌려 완주율, 지역별 결과와 얼룩, 거래별 완주율을 출력. --bot smart 권장.
 * 판 사이 선택: 보상은 원소가 맞고 낼 만한 카드, 거래는 무작위(거절 포함)로 골라 서로 비교한다.
 */
final class RunMain {
    private static final class Stage { int games, passed, early, rounds, blight, cross, crossMax, terror, terrorMax; }

    static void simulate(DataSource dir, long seed, int runs, boolean smart, List<String> spiritPick) throws Exception {
        final DataSource data = new CachedData(dir);
        Random seeder = new Random(seed);
        Setup.Catalog cat = Setup.catalog(data);
        int n = Run.load(data).regions.size();
        final Stage[] st = new Stage[n]; for (int i = 0; i < n; i++) st[i] = new Stage();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
        List<Future<Run>> results = new ArrayList<>();
        for (int k = 0; k < runs; k++) {
            final long rs = seeder.nextLong();
            final String spirit = spiritPick != null && !spiritPick.isEmpty() ? spiritPick.get(0) : cat.spirits.get(k % cat.spirits.size()).id;
            results.add(pool.submit(() -> {
                Random rnd = new Random(rs);
                Run r = Run.start(data, spirit, rs);
                while (!r.isOver()) {
                    if (r.choice() != null) { choose(r, rnd); continue; }
                    Setup.Options o = r.options(); long gs = r.gameSeed(); Game g;
                    if (smart) g = new SmartBot(data, o, gs).play();
                    else { ConsoleIo io = new ConsoleIo(true, true, new Random(gs)); io.skipOdds = 50; g = Setup.newGame(data, io, new Random(gs), o); g.run(); }
                    int at = r.stage, before = r.blight;
                    r.record(g);
                    synchronized (st) {
                        Stage s = st[at]; s.games++; s.rounds += g.round; s.blight += r.blight - before;
                        s.terror += r.terror; s.terrorMax = Math.max(s.terrorMax, r.terror); s.cross += r.crossing; s.crossMax = Math.max(s.crossMax, r.crossing);
                        if (g.won) s.passed++;
                        if (g.won && !g.result.contains("라운드를 버텼어요")) s.early++;
                    }
                    if (!Run.load(data, r.save()).save().equals(r.save())) throw new IllegalStateException("저장이 그대로 돌아오지 않음");
                }
                return r;
            }));
        }
        pool.shutdown();
        int won = 0, left = 0; Map<String, int[]> bySpirit = new TreeMap<>(), byDeal = new TreeMap<>(), reasons = new TreeMap<>();
        for (Future<Run> f : results) {
            Run r = f.get();
            if (r.isWon()) { won++; left += r.limit - r.blight; }
            else reasons.computeIfAbsent(r.region().name + ": " + r.reason, x -> new int[2])[1]++;
            count(bySpirit, r.spiritId, r.isWon());
            if (r.stage > 0) count(byDeal, r.deals.isEmpty() ? "(거절)" : r.deal(r.deals.get(0)).name, r.isWon());
        }
        System.out.printf("회차 %d번 중 완주 %d번 (%.0f%%)%s%n", runs, won, 100.0 * won / runs, won == 0 ? "" : String.format(", 완주 때 남은 얼룩 여유 %.1f", (double) left / won));
        for (int i = 0; i < n; i++) if (st[i].games > 0) {
            Stage s = st[i];
            System.out.printf("  %d지역: %d판 중 통과 %d (일찍 되찾음 %d), 평균 %.1f라운드, 얼룩 %+.1f, 끝날 때 혼란 카드 평균 %.1f 최대 %d, 넘어간 침식 평균 %.1f 최대 %d%n", i + 1, s.games, s.passed, s.early, (double) s.rounds / s.games, (double) s.blight / s.games,
                    (double) s.terror / s.games, s.terrorMax, (double) s.cross / s.games, s.crossMax);
        }
        reasons.forEach((k, v) -> System.out.println("  끝난 이유 " + v[1] + " x " + k));
        System.out.println("수호자별 완주:"); bySpirit.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
        System.out.println("거래별 완주 (첫 지역을 지난 회차만):"); byDeal.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
    }
    /** 거울 호수 시험판 (--lake --games N): 완주율, 어디서 졌는지, 성장이 다 찬 라운드 비율, 카드 수 */
    static void simulateLake(DataSource dir, long seed, int runs, boolean smart, List<String> spiritPick) throws Exception {
        final DataSource data = new CachedData(dir); Random seeder = new Random(seed); Setup.Catalog cat = Setup.catalog(data);
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
        List<Future<Game>> results = new ArrayList<>(); List<String> who = new ArrayList<>();
        for (int k = 0; k < runs; k++) {
            final long gs = seeder.nextLong();
            final String spirit = spiritPick != null && !spiritPick.isEmpty() ? spiritPick.get(k % spiritPick.size()) : cat.spirits.get(k % cat.spirits.size()).id;
            who.add(spirit);
            results.add(pool.submit(() -> {
                Setup.Options o = Run.lakeOptions(data, spirit, gs);
                if (smart) return new SmartBot(data, o, gs).play();
                ConsoleIo io = new ConsoleIo(true, true, new Random(gs)); io.skipOdds = 50; Game g = Setup.newGame(data, io, new Random(gs), o); g.run(); return g;
            }));
        }
        pool.shutdown();
        int won = 0, rounds = 0, cards = 0, blight = 0; int[] lostAt = new int[8]; int[][] at = new int[7][4]; int[][] hole = new int[2][4]; /* {진 판, 완주}: 판 수, 들어갈 때 얼룩, 끝날 때 얼룩, 버틴 라운드 */ Map<String, int[]> by = new TreeMap<>(), deals = new TreeMap<>();
        for (int i = 0; i < runs; i++) {
            Game g = results.get(i).get(); rounds += g.round; cards += g.cardCount();
            for (int k = 0; k < g.lakeLog().size(); k++) { int[] e = g.lakeLog().get(k); at[k][0]++; at[k][1] += e[0]; at[k][2] += e[1]; at[k][3] += e[2]; }
            if (g.lakeRegions() == 6) { int[] h = hole[g.won ? 1 : 0]; int r = 0; for (int[] e : g.lakeLog()) r += e[1]; h[0]++; h[1] += g.lakeLog().get(4)[2]; h[2] += g.blightUsed(); h[3] += g.round - r; }
            if (g.won) { won++; blight += g.blightUsed(); } else lostAt[g.lakeRegions()]++;
            count(by, who.get(i), g.won); if (g.lakeRegions() > 1) count(deals, g.dealName().isEmpty() ? "(거절)" : g.dealName(), g.won);
        }
        System.out.printf("거울 호수 %d번 중 완주 %d번 (%.0f%%), 평균 %.1f라운드, 끝날 때 카드 %.1f장%s%n", runs, won, 100.0 * won / runs, (double) rounds / runs, (double) cards / runs, won == 0 ? "" : String.format(", 완주 때 얼룩 %.1f", (double) blight / won));
        for (int i = 0; i < 5; i++) if (at[i][0] > 0) System.out.printf("  %d번째 지역: 지나감 %d, 되찾음 %d, 평균 %.1f라운드, 떠날 때 얼룩 %.1f%n", i + 1, at[i][0], at[i][1], (double) at[i][2] / at[i][0], (double) at[i][3] / at[i][0]);
        for (int w = 1; w >= 0; w--) if (hole[w][0] > 0) System.out.printf("  마지막 지역, %s %d판: 얼룩 %.1f → %.1f, 평균 %.1f라운드%n", w == 1 ? "완주한" : "진", hole[w][0], (double) hole[w][1] / hole[w][0], (double) hole[w][2] / hole[w][0], (double) hole[w][3] / hole[w][0]);
        for (int i = 1; i <= 6; i++) if (lostAt[i] > 0) System.out.println("  " + i + "번째 지역에서 끝남: " + lostAt[i]);
        System.out.println("수호자별 완주:"); by.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
        System.out.println("거래별 완주:"); deals.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
    }
    /** 길 고르기 시험판 (--route --games N): 완주율, 지역마다 되찾은 비율과 얼룩, 거친 길을 고른 수·유산 수별 완주 */
    static void simulateRoute(DataSource dir, long seed, int runs, boolean smart, List<String> spiritPick) throws Exception {
        final DataSource data = new CachedData(dir); Random seeder = new Random(seed); Setup.Catalog cat = Setup.catalog(data);
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
        List<Future<Game>> results = new ArrayList<>(); List<String> who = new ArrayList<>();
        for (int k = 0; k < runs; k++) {
            final long gs = seeder.nextLong();
            final String spirit = spiritPick != null && !spiritPick.isEmpty() ? spiritPick.get(k % spiritPick.size()) : cat.spirits.get(k % cat.spirits.size()).id;
            who.add(spirit);
            results.add(pool.submit(() -> {
                Setup.Options o = Run.routeOptions(data, spirit, gs);
                if (smart) return new SmartBot(data, o, gs).play();
                ConsoleIo io = new ConsoleIo(true, true, new Random(gs)); io.skipOdds = 50; Game g = Setup.newGame(data, io, new Random(gs), o); g.run(); return g;
            }));
        }
        pool.shutdown();
        int won = 0, rounds = 0, blight = 0; Map<String, int[]> by = new TreeMap<>(), harsh = new TreeMap<>(), legacy = new TreeMap<>(), at = new LinkedHashMap<>(), lost = new TreeMap<>();
        for (int i = 0; i < runs; i++) {
            Game g = results.get(i).get(); rounds += g.round; if (g.won) { won++; blight += g.blightUsed(); }
            List<String> v = g.visited(); int before = 0;
            for (int k = 0; k < g.lakeLog().size(); k++) {
                int[] e = g.lakeLog().get(k), a = at.computeIfAbsent(v.get(k), x -> new int[4]);
                a[0]++; a[1] += e[0]; a[2] += e[1]; a[3] += e[2] - before; before = e[2];
            }
            if (!g.won) count(lost, v.size() + "번째 " + v.get(v.size() - 1) + " · " + g.result, false);
            count(by, who.get(i), g.won); count(harsh, String.valueOf(g.harshCount()), g.won); count(legacy, String.valueOf(g.legacyCount()), g.won);
        }
        System.out.printf("길 고르기 %d번 중 완주 %d번 (%.0f%%), 평균 %.1f라운드%s%n", runs, won, 100.0 * won / runs, (double) rounds / runs, won == 0 ? "" : String.format(", 완주 때 얼룩 %.1f", (double) blight / won));
        at.forEach((k, a) -> System.out.printf("  %s: 지나감 %d, 되찾음 %d, 평균 %.1f라운드, 얼룩 %+.1f%n", k, a[0], a[1], (double) a[2] / a[0], (double) a[3] / a[0]));
        lost.forEach((k, a) -> System.out.println("  패배 " + a[1] + " x " + k));
        System.out.println("수호자별 완주:"); by.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
        List<Integer> len = new ArrayList<>(), all = new ArrayList<>(); for (Future<Game> f : results) { all.add(f.get().round); for (int[] e : f.get().lakeLog()) len.add(e[1]); }
        for (List<Integer> l : Arrays.asList(len, all)) if (!l.isEmpty()) { Collections.sort(l); System.out.printf("%s 라운드 수: 중간 %d, 90%% %d, 최대 %d%n", l == len ? "지역마다" : "판마다", l.get(l.size() / 2), l.get(l.size() * 9 / 10), l.get(l.size() - 1)); }
        System.out.println("거친 지역 수별 완주:"); harsh.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
        System.out.println("유산 수별 완주:"); legacy.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
    }
    private static void count(Map<String, int[]> m, String k, boolean won) { int[] w = m.computeIfAbsent(k, x -> new int[2]); w[1]++; if (won) w[0]++; }

    private static void choose(Run r, Random rnd) {
        if (r.choice().equals(Run.DEAL)) {
            List<String> ids = new ArrayList<>(); ids.add(null);
            for (Run.Deal d : r.person().deals) if (r.canTake(d)) ids.add(d.id);
            r.chooseDeal(ids.get(rnd.nextInt(ids.size()))); return;
        }
        if (r.choice().equals(Run.UPGRADE)) { // 피해가 있는 카드, 그다음 다른 숫자가 있는 카드
            String best = null; double bv = -1;
            for (String id : r.cardChoices()) {
                String e = r.cardView(id).brief;
                double v = (e.contains("각각 피해") ? 5 : e.contains("피해") ? 2 : 0) + (e.contains("혼란") ? 1 : 0) + (e.contains("주민 +") ? 1 : 0) + (e.contains("방어") ? 0.7 : 0) + (e.contains("끌기") || e.contains("밀기") ? 0.4 : 0);
                if (v > bv) { bv = v; best = id; }
            }
            r.chooseCard(best); return;
        }
        boolean lose = r.choice().equals(Run.LOSE);
        String best = null; double bv = -1e9;
        for (String id : r.cardChoices()) {
            Snapshot.CardView c = r.cardView(id);
            double v = c.cost - 2.5 * Math.max(0, c.cost - r.income() - 1) + rnd.nextDouble();
            if (lose) v = -v;
            if (v > bv) { bv = v; best = id; }
        }
        r.chooseCard(best);
    }
}
