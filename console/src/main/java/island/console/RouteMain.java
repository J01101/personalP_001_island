package island.console;

import island.engine.*;

import java.util.*;
import java.util.concurrent.*;

/** 길 고르기 봇 (--route --games N). --bot smart 권장. --battles 1~3 이면 중간 전투가 그만큼인 길로만 (길끼리 견줄 때). --cycle 2 면 2회차. */
final class RouteMain {
    /** 길 고르기 (--route --games N): 완주율, 지역마다 되찾은 비율과 얼룩, 거친 길을 고른 수·유산 수별 완주 */
    static void simulate(DataSource dir, long seed, int runs, boolean smart, List<String> spiritPick, int battles, int cycle) throws Exception {
        final DataSource data = new CachedData(dir); Random seeder = new Random(seed); Setup.Catalog cat = Setup.catalog(data);
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
        List<Future<Game>> results = new ArrayList<>(); List<String> who = new ArrayList<>();
        for (int k = 0; k < runs; k++) {
            final long gs = seeder.nextLong();
            final String spirit = spiritPick != null && !spiritPick.isEmpty() ? spiritPick.get(k % spiritPick.size()) : cat.spirits.get(k % cat.spirits.size()).id;
            who.add(spirit);
            results.add(pool.submit(() -> {
                Setup.Options o = Route.cycleOptions(data, spirit, gs, battles, cycle);
                if (smart) return new SmartBot(data, o, gs).play();
                ConsoleIo io = new ConsoleIo(true, true, new Random(gs)); io.skipOdds = 50; Game g = Setup.newGame(data, io, gs, o); g.run(); return g;
            }));
        }
        pool.shutdown();
        int won = 0, rounds = 0, blight = 0; Map<String, int[]> by = new TreeMap<>(), harsh = new TreeMap<>(), legacy = new TreeMap<>(), at = new LinkedHashMap<>(), lost = new TreeMap<>(), size = new TreeMap<>(), fights = new TreeMap<>(); int[] hole = new int[6]; int holes = 0;
        for (int i = 0; i < runs; i++) {
            Game g = results.get(i).get(); rounds += g.round; if (g.won) { won++; blight += g.blightUsed(); }
            if (g.atHole != null) { holes++; for (int k = 0; k < 6; k++) hole[k] += g.atHole[k]; }
            List<Integer> cells = g.sizes(); for (int k = 1; k < cells.size(); k++) if (cells.get(k) < 7) count(size, cells.get(k) + "칸", k < g.regionLog().size());
            if (g.atHole != null) count(fights, String.valueOf(cells.size() - 2), g.won);
            List<String> v = g.visited(); int before = 0;
            for (int k = 0; k < g.regionLog().size(); k++) {
                int[] e = g.regionLog().get(k), a = at.computeIfAbsent(v.get(k), x -> new int[4]);
                a[0]++; a[1] += e[0]; a[2] += e[1]; a[3] += e[2] - before; before = e[2];
            }
            if (!g.won) count(lost, v.size() + "번째 " + v.get(v.size() - 1) + " · " + g.result, false);
            count(by, who.get(i), g.won); count(harsh, String.valueOf(g.harshCount()), g.won); count(legacy, String.valueOf(g.legacyCount()), g.won);
        }
        System.out.printf("길 고르기 %d번 중 완주 %d번 (%.0f%%), 평균 %.1f라운드%s%n", runs, won, 100.0 * won / runs, (double) rounds / runs, won == 0 ? "" : String.format(", 완주 때 얼룩 %.1f", (double) blight / won));
        at.forEach((k, a) -> System.out.printf("  %s: 지나감 %d, 되찾음 %d, 평균 %.1f라운드, 얼룩 %+.1f%n", k, a[0], a[1], (double) a[2] / a[0], (double) a[3] / a[0]));
        lost.forEach((k, a) -> System.out.println("  패배 " + a[1] + " x " + k));
        System.out.println("수호자별 완주:"); by.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
        List<Integer> len = new ArrayList<>(), all = new ArrayList<>(); for (Future<Game> f : results) { all.add(f.get().round); for (int[] e : f.get().regionLog()) len.add(e[1]); }
        for (List<Integer> l : Arrays.asList(len, all)) if (!l.isEmpty()) { Collections.sort(l); System.out.printf("%s 라운드 수: 중간 %d, 90%% %d, 최대 %d%n", l == len ? "지역마다" : "판마다", l.get(l.size() / 2), l.get(l.size() * 9 / 10), l.get(l.size() - 1)); }
        if (holes > 0) System.out.printf("토끼굴에 들어선 판 %d: 평균 라운드 %.1f, 꿈조각 %.1f, 유산 %.1f, 얼룩 %.1f, 침식이 남은 지역 %.1f, 성장 끝남 %.0f%%%n", holes, (double) hole[0] / holes, (double) hole[1] / holes, (double) hole[2] / holes, (double) hole[3] / holes, (double) hole[4] / holes, 100.0 * hole[5] / holes);
        System.out.println("토끼굴에 들어선 판의 완주 (중간 전투 수별):"); fights.forEach((k, v) -> System.out.printf("  %s번: %d/%d%n", k, v[0], v[1]));
        System.out.println("중간 지역을 되찾은 비율 (땅 수별):"); size.forEach((k, v) -> System.out.printf("  %s: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
        System.out.println("거친 지역 수별 완주:"); harsh.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
        System.out.println("유산 수별 완주:"); legacy.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
    }
    private static void count(Map<String, int[]> m, String k, boolean won) { int[] w = m.computeIfAbsent(k, x -> new int[2]); w[1]++; if (won) w[0]++; }
}
