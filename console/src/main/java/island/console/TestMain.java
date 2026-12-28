package island.console;

import island.engine.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * 길 고르기 자동 테스트 (--report 폴더). .github/workflows/game-test.yml 이 부른다.
 * 수호자마다 같은 시드 묶음으로 돌리므로 같은 커밋이면 결과가 늘 같고, 커밋끼리는 같은 판을 견줄 수 있다.
 *  - summary.md : 한 쪽 요약 (사람·LLM 이 읽는 것)
 *  - games.csv  : 판마다 한 줄
 *  - logs/      : 대표 판의 짧은 기록, logs/full/ : 같은 판의 긴 기록
 * 먼저 지도 2000개가 배치 규칙에 맞는지 본다 (Route.check).
 * 승률이 낮다고 실패로 끝내지 않는다. 지도가 틀리거나, 오류가 나거나 같은 판을 다시 두었을 때 결과가 다르면 실패.
 */
final class TestMain {
    private TestMain() { }

    /** 판 하나의 결과 */
    private static final class Row {
        String spirit, name; long seed; boolean smart, won; int rounds, blight, harsh, legacy; int lastBlight; boolean spread; String cause = "", route = "";
        final List<String> regions = new ArrayList<>(); final List<int[]> parts = new ArrayList<>(); // 지역마다 {라운드 수, 늘어난 얼룩}
        List<Integer> answers;
        List<String> log; // 라운드마다의 상태 (같은 판인지 확인용)
        String file() { return (smart ? "smart" : "simple") + "-" + spirit + "-" + (won ? "win" : "loss") + "-R" + rounds + "-seed" + seed; }
        String outcome() { return won + "/" + rounds + "/" + blight + "/" + route + "/" + log; }
    }

    static void run(DataSource dir, long seed, int simple, int smart, List<String> pick, String out, String commit) throws Exception {
        final DataSource data = new CachedData(dir);
        Map<String, String> names = new LinkedHashMap<>();
        for (Setup.Catalog.Item p : Setup.catalog(data).spirits) if (pick == null || pick.isEmpty() || pick.contains(p.id)) names.put(p.id, p.name);
        if (names.isEmpty()) throw new IllegalArgumentException("없는 수호자: " + pick);
        List<Long> seeds = new ArrayList<>(); Random r = new Random(seed); // 수호자가 달라도 같은 시드들
        for (int i = 0; i < Math.max(simple, smart); i++) seeds.add(r.nextLong());

        for (int i = 0; i < 2000; i++) { String bad = Route.check(data, seed * 7919 + i); if (bad != null) throw new IllegalStateException("지도가 규칙과 다름 (시드 " + (seed * 7919 + i) + "): " + bad); }

        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
        List<Row> rows = new ArrayList<>(); long t0 = System.currentTimeMillis();
        try {
            List<Future<Row>> jobs = new ArrayList<>();
            for (boolean s : new boolean[] {true, false}) for (int i = 0; i < (s ? smart : simple); i++) for (String id : names.keySet()) {
                final long gs = seeds.get(i);
                jobs.add(pool.submit(() -> play(data, id, gs, s)));
            }
            for (Future<Row> f : jobs) rows.add(f.get());
        } finally { pool.shutdownNow(); }
        for (Row x : rows) x.name = names.get(x.spirit);

        Path root = Paths.get(out), logs = root.resolve("logs"), full = logs.resolve("full");
        Files.createDirectories(full);
        List<Row> shown = examples(rows, names.keySet());
        for (Row x : shown) {
            LogIo io = replay(data, x);
            String head = "커밋 " + commit + "\n" + x.name + " (" + x.spirit + "), " + bot(x.smart) + ", 판 시드 " + x.seed + ", " + (x.won ? "완주" : "패배: " + x.cause) + "\n다시 보기: " + again(x) + "\n\n";
            write(logs.resolve(x.file() + ".txt"), head + LogBrief.of(io.text.toString()));
            write(full.resolve(x.file() + ".txt"), head + io.text);
        }
        write(root.resolve("games.csv"), csv(rows, commit));
        String sum = summary(rows, shown, names, seed, simple, smart, commit);
        write(root.resolve("summary.md"), sum);
        System.out.println(sum);
        System.out.println("걸린 시간 " + (System.currentTimeMillis() - t0) / 1000 + "초");
    }

    /** 시드 하나의 판 기록을 화면에 (요약의 '다시 보기') */
    static void one(DataSource dir, long gs, boolean smart, List<String> pick, boolean fullLog) {
        if (pick == null || pick.size() != 1) throw new IllegalArgumentException("--spirit 수호자 하나를 정하세요");
        DataSource data = new CachedData(dir);
        Row r = play(data, pick.get(0), gs, smart); LogIo io = replay(data, r);
        System.out.println(fullLog ? io.text.toString() : LogBrief.of(io.text.toString()));
    }

    // ---------------------------------------------------------------- 판 돌리기
    private static Io simpleBot(long gs) { ConsoleIo io = new ConsoleIo(true, true, new Random(gs)); io.skipOdds = 50; return io; } // RouteMain.simulate 와 같은 기본 봇
    private static Game newGame(DataSource data, String spirit, long gs, Io io) { Game g = Setup.newGame(data, io, new Random(gs), Route.options(data, spirit, gs)); g.run(); return g; }
    private static Row play(DataSource data, String spirit, long gs, boolean smart) {
        try {
            Row r; List<Integer> answers;
            if (smart) { SmartBot b = new SmartBot(data, Route.options(data, spirit, gs), gs); r = result(b.play(), spirit, gs, true); answers = b.answers; }
            else { LogIo.Keep io = new LogIo.Keep(simpleBot(gs)); r = result(newGame(data, spirit, gs, io), spirit, gs, false); answers = io.answers; }
            r.answers = answers; return r;
        } catch (RuntimeException e) { throw new IllegalStateException("판이 멈춤: " + spirit + ", " + bot(smart) + ", 판 시드 " + gs, e); }
    }
    /** 같은 답으로 다시 두어 기록을 모은다. 결과나 라운드 기록이 하나라도 다르면 멈춤 */
    private static LogIo replay(DataSource data, Row x) {
        LogIo io = new LogIo(x.answers);
        Row again = result(newGame(data, x.spirit, x.seed, io), x.spirit, x.seed, x.smart);
        if (!again.outcome().equals(x.outcome())) throw new IllegalStateException("같은 판을 다시 두었는데 결과가 다름: " + x.file() + "\n" + x.outcome() + "\n" + again.outcome());
        return io;
    }
    private static Row result(Game g, String spirit, long gs, boolean smart) {
        Row r = new Row(); r.spirit = spirit; r.seed = gs; r.smart = smart; r.won = g.won; r.rounds = g.round; r.blight = g.blightUsed(); r.harsh = g.harshCount(); r.legacy = g.legacyCount(); r.log = new ArrayList<>(g.roundLog);
        r.regions.addAll(g.visitedNames()); int rounds = 0, blight = 0; List<String> way = new ArrayList<>();
        for (int[] e : g.regionLog()) { r.parts.add(new int[] {e[1], e[2] - blight}); rounds += e[1]; blight = e[2]; }
        if (r.parts.size() < r.regions.size()) r.parts.add(new int[] {g.round - rounds, g.blightUsed() - blight}); // 끝난 지역
        for (int i = 0; i < r.regions.size(); i++) way.add(r.regions.get(i) + " " + r.parts.get(i)[0] + "R");
        List<String> all = new ArrayList<>(g.pathNames()); int nth = 0; // 비전투 칸은 이름만
        for (int i = 0; i < all.size() && nth < way.size(); i++) if (all.get(i).equals(r.regions.get(nth))) all.set(i, way.get(nth++));
        r.route = String.join(" > ", all);
        if (!r.won) r.cause = g.result;
        if (!r.won) {
            Map<String, Integer> n = new LinkedHashMap<>(); int spread = 0;
            for (String[] l : g.summary().lastRound) if (l[0].equals("blight")) { n.merge(l[1], 1, Integer::sum); if (!l[3].isEmpty()) spread++; }
            List<String> at = new ArrayList<>(); for (int v : n.values()) r.lastBlight += v; r.spread = spread > 0; n.forEach((k, v) -> at.add(k + (v > 1 ? " " + v : "")));
            if (!at.isEmpty()) r.cause += " 마지막 라운드의 얼룩: " + String.join(", ", at) + (spread > 0 ? " (번짐 " + spread + ")" : "");
        }
        return r;
    }

    /** 대표 판: 수호자마다 진 판 하나(라운드 수가 가운데인 판, 진 판이 없으면 이긴 판), 그리고 이긴 판 하나 */
    private static List<Row> examples(List<Row> rows, Collection<String> spirits) {
        boolean smart = rows.stream().anyMatch(x -> x.smart); List<Row> out = new ArrayList<>();
        for (String id : spirits) { Row m = middle(rows, id, smart, false); if (m == null) m = middle(rows, id, smart, true); if (m != null) out.add(m); }
        Row win = middle(rows, null, smart, true); if (win != null && !out.contains(win)) out.add(win);
        return out;
    }
    private static Row middle(List<Row> rows, String spirit, boolean smart, boolean won) {
        List<Row> l = new ArrayList<>(); for (Row x : rows) if (x.smart == smart && x.won == won && (spirit == null || spirit.equals(x.spirit))) l.add(x);
        l.sort(Comparator.comparingInt(x -> x.rounds)); return l.isEmpty() ? null : l.get(l.size() / 2);
    }

    // ---------------------------------------------------------------- 글로 쓰기
    private static String bot(boolean smart) { return smart ? "SmartBot" : "추천만 따르는 봇"; }
    private static String again(Row x) { return "./run.sh --route --game-seed " + x.seed + " --spirit " + x.spirit + (x.smart ? " --bot smart" : ""); }
    private static void write(Path p, String s) throws IOException { Files.write(p, s.getBytes(StandardCharsets.UTF_8)); }
    private static String one(double v) { return String.format(Locale.ROOT, "%.1f", v); }

    /** 완주율과 95% 범위 (윌슨). 판 수가 적으면 범위가 넓다 */
    private static String rate(int won, int n) {
        if (n == 0) return "-";
        double z = 1.96, p = (double) won / n, d = 1 + z * z / n, c = (p + z * z / (2 * n)) / d, h = z * Math.sqrt(p * (1 - p) / n + z * z / (4.0 * n * n)) / d;
        return String.format(Locale.ROOT, "%d/%d (%.0f%%, 범위 %.0f~%.0f%%)", won, n, 100 * p, 100 * Math.max(0, c - h), 100 * Math.min(1, c + h));
    }

    private static String summary(List<Row> rows, List<Row> shown, Map<String, String> names, long seed, int simple, int smart, String commit) {
        StringBuilder s = new StringBuilder("# 길 고르기 자동 테스트\n\n");
        s.append("- 커밋: `").append(commit.isEmpty() ? "(없음)" : commit).append("`\n- 시드 묶음 ").append(seed).append(", 수호자마다 SmartBot ").append(smart).append("판, 추천만 따르는 봇 ").append(simple).append("판\n");
        s.append("- 같은 커밋과 설정이면 결과가 같아요. 다른 커밋과는 같은 시드의 판끼리 견주세요.\n- 범위는 95% 구간이에요. 두 결과의 범위가 겹치면 우연일 수 있어요.\n");
        for (boolean b : new boolean[] {true, false}) {
            List<Row> l = new ArrayList<>(); for (Row x : rows) if (x.smart == b) l.add(x);
            if (l.isEmpty()) continue;
            s.append("\n## ").append(bot(b)).append(b ? " (몇 수 앞을 미리 두어 봄)\n" : " (게임의 추천 그대로)\n");
            s.append("\n| 수호자 | 완주 | 라운드 중간 | 끝날 때 얼룩 평균 |\n|---|---|---|---|\n");
            for (String id : names.keySet()) { List<Row> m = new ArrayList<>(); for (Row x : l) if (x.spirit.equals(id)) m.add(x); line(s, names.get(id) + " (" + id + ")", m); }
            line(s, "**전체**", l);

            Map<String, int[]> at = new LinkedHashMap<>(); // 지역: 들어감, 되찾음, 되찾은 라운드 합, 얼룩, 여기서 짐 / 라운드 최대
            Map<String, List<Integer>> len = new HashMap<>(); Map<String, Integer> why = new TreeMap<>();
            for (Row x : l) {
                for (int i = 0; i < x.regions.size(); i++) {
                    int[] a = at.computeIfAbsent(x.regions.get(i), k -> new int[4]); boolean lost = !x.won && i == x.regions.size() - 1;
                    a[0]++; a[lost ? 2 : 1]++; a[3] += x.parts.get(i)[1];
                    if (!lost) len.computeIfAbsent(x.regions.get(i), k -> new ArrayList<>()).add(x.parts.get(i)[0]);
                }
                if (!x.won) why.merge(x.regions.size() + "번째 지역 · " + x.cause.replaceFirst(" 마지막 라운드의 얼룩.*", ""), 1, Integer::sum);
            }
            s.append("\n| 지역 | 들어감 | 되찾음 | 여기서 짐 | 되찾기까지 라운드 (중간 / 최대) | 얼룩 평균 |\n|---|---|---|---|---|---|\n");
            at.forEach((k, a) -> {
                List<Integer> n = len.getOrDefault(k, new ArrayList<>()); Collections.sort(n);
                s.append("| ").append(k).append(" | ").append(a[0]).append(" | ").append(a[1]).append(" | ").append(a[2]).append(" | ").append(n.isEmpty() ? "-" : n.get(n.size() / 2) + " / " + n.get(n.size() - 1)).append(" | ").append(String.format(Locale.ROOT, "%+.1f", (double) a[3] / a[0])).append(" |\n");
            });
            s.append("\n패배 원인:").append(why.isEmpty() ? " 없음\n" : "\n");
            why.forEach((k, v) -> s.append("- ").append(v).append("판: ").append(k).append("\n"));
            int lost = 0, spread = 0, last = 0, late = 0;
            for (Row x : l) if (!x.won) { lost++; last += x.lastBlight; if (x.spread) spread++; if (x.parts.get(x.parts.size() - 1)[0] > 4) late++; }
            if (lost > 0) s.append("- 진 ").append(lost).append("판의 마지막 라운드: 얼룩 평균 ").append(one((double) last / lost)).append("개, 얼룩이 옆 땅으로 번진 판 ").append(spread).append(", 그 지역에 5라운드 이상 머문 판 ").append(late).append("\n");
        }
        s.append("\n## 대표 판\n\n짧은 기록은 `logs/`, 긴 기록은 `logs/full/`에 같은 이름으로 있어요. 짧은 것부터 읽으세요.\n\n");
        for (Row x : shown) s.append("- `").append(x.file()).append(".txt`: ").append(x.route).append(x.won ? " · 완주\n" : " · " + x.cause + "\n");
        s.append("\n다른 판을 보려면 `games.csv`의 시드로 `./run.sh --route --game-seed 시드 --spirit 수호자 [--bot smart]`를 실행하세요.\n");
        return s.toString();
    }
    private static void line(StringBuilder s, String name, List<Row> l) {
        if (l.isEmpty()) return;
        int won = 0; double blight = 0; List<Integer> n = new ArrayList<>(); for (Row x : l) { if (x.won) won++; blight += x.blight; n.add(x.rounds); } Collections.sort(n);
        s.append("| ").append(name).append(" | ").append(rate(won, l.size())).append(" | ").append(n.get(n.size() / 2)).append(" | ").append(one(blight / l.size())).append(" |\n");
    }

    private static String csv(List<Row> rows, String commit) {
        StringBuilder s = new StringBuilder("# commit=" + commit + "\nbot,spirit,seed,result,rounds,blight,harsh_regions,legacies,regions_rounds,cause\n");
        for (Row x : rows) s.append(x.smart ? "smart" : "simple").append(',').append(x.spirit).append(',').append(x.seed).append(',').append(x.won ? "win" : "loss").append(',').append(x.rounds).append(',').append(x.blight).append(',')
                .append(x.harsh).append(',').append(x.legacy).append(",\"").append(x.route).append("\",\"").append(x.cause.replace("\"", "'")).append("\"\n");
        return s.toString();
    }
}
