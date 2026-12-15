import java.nio.file.*;
import java.util.*;

/**
 * 실행: java -cp out Main [--data 폴더] [--seed 숫자] [--auto] [--games N]
 *   --auto      : 모든 선택을 무작위로 자동 진행 (테스트용)
 *   --games N   : 자동으로 N판을 돌려 승률만 출력 (밸런스 확인용)
 */
public class Main {
    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        String dataDir = "data"; long seed = System.nanoTime(); boolean auto = false; int games = 0;
        int difficulty = -1, players = 0; boolean scenarioTest = false;
        String advId = null, scenId = null; int advLevel = -1;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--data": dataDir = args[++i]; break;
                case "--seed": seed = Long.parseLong(args[++i]); break;
                case "--auto": auto = true; break;
                case "--games": games = Integer.parseInt(args[++i]); auto = true; break;
                case "--difficulty": difficulty = Integer.parseInt(args[++i]) - 1; break;
                case "--players": players = Integer.parseInt(args[++i]); break;
                case "--scenario": scenarioTest = true; break;
                case "--adversary": advId = args[++i]; break;
                case "--level": advLevel = Integer.parseInt(args[++i]); break;
                case "--scen": scenId = args[++i]; break;
                default: System.out.println("알 수 없는 옵션: " + args[i]);
            }
        }
        Path dir = Paths.get(dataDir);
        if (games > 0) {
            int wins = 0; long rounds = 0;
            Random seeder = new Random(seed);
            Map<String, int[]> bySpirit = new TreeMap<>();
            Map<String, Integer> reasons = new TreeMap<>();
            Map<Integer, int[]> byPlayers = new TreeMap<>();
            for (int g = 0; g < games; g++) {
                long gs = seeder.nextLong();
                Io io0 = new Io(true, true, new Random(gs)); io0.skipOdds = 50;
                Game game = newGame(dir, io0, new Random(gs ^ 0x5DEECE66DL), true, Math.max(difficulty, 0), players, scenarioTest,
                        advId == null ? "none" : advId, Math.max(advLevel, advId == null ? 0 : 1), scenId == null ? "none" : scenId);
                game.run();
                if (game.won) wins++;
                for (Spirit sp : game.spirits) { int[] w = bySpirit.computeIfAbsent(sp.def.name + (game.spirits.size() == 1 ? " (혼자)" : " (" + game.spirits.size() + "인)"), k -> new int[2]); w[1]++; if (game.won) w[0]++; }
                int[] pw = byPlayers.computeIfAbsent(game.spirits.size(), k -> new int[2]); pw[1]++; if (game.won) pw[0]++;
                rounds += game.round;
                reasons.merge((game.won ? "승리: " : "패배: ") + game.result, 1, Integer::sum);
            }
            System.out.println("난이도: " + difficultyNames(dir).get(Math.max(difficulty, 0)) + (players > 0 ? ", 정령 " + players + "명" : "")
                    + (advId != null ? ", 적대 세력 " + advId + " " + Math.max(advLevel, 1) + "단계" : "") + (scenId != null ? ", 시나리오 " + scenId : ""));
            System.out.printf("%d판 중 %d승 (%.1f%%), 평균 %.1f 라운드%n", games, wins, 100.0 * wins / games, (double) rounds / games);
            reasons.forEach((k, v) -> System.out.println("  " + v + " x " + k));
            System.out.println("정령별 승률:");
            bySpirit.forEach((k, v) -> System.out.printf("  %s: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
            System.out.println("정령 수별 승률:");
            byPlayers.forEach((k, v) -> System.out.printf("  %d명: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
            return;
        }
        Random rnd = new Random(seed);
        Io io = new Io(auto, false, rnd);
        io.openLog("logs", seed);
        io.println("=== 섬의 수호령 (콘솔 프로토타입) ===  시드: " + seed);
        io.println("언제든 선택할 때 ? = 도움말, h = 추천 수, m = 지도 를 입력할 수 있습니다.");
        int mode = auto ? 2 : io.choose("어떻게 시작할까요?", List.of(
                "튜토리얼 시나리오 - 정찰대 몇 개를 몰아내는 짧은 연습 판 (처음이면 추천)",
                "본 게임 + 단계별 설명",
                "본 게임"));
        Game game;
        if (mode == 0) {
            game = newGame(dir, io, rnd, false, 0, 1, true, "none", 0, "none");
            game.scenario = true;
        } else game = newGame(dir, io, rnd, auto, difficulty, players, false, advId, advLevel, scenId);
        game.tutorial = mode <= 1;
        game.run();
        if (io.logPath != null) io.println("\n이번 판 기록이 저장되었습니다: " + io.logPath);
        io.closeLog();
        io.pause("Enter를 누르면 종료합니다.");
    }

    static List<String> difficultyNames(Path dir) throws Exception {
        List<String> n = new ArrayList<>();
        for (Data.Block b : difficulties(dir)) n.add(b.req("name"));
        return n;
    }
    static List<Data.Block> difficulties(Path dir) throws Exception {
        List<Data.Block> l = new ArrayList<>();
        Path p = dir.resolve("difficulty.txt");
        if (Files.exists(p)) for (Data.Block b : Data.parse(p)) if (b.type.equals("difficulty")) l.add(b);
        return l;
    }

    static List<RuleDef> ruleDefs(Path dir, String file) throws Exception {
        List<RuleDef> l = new ArrayList<>();
        Path p = dir.resolve(file);
        if (Files.exists(p)) for (Data.Block b : Data.parse(p)) l.add(RuleDef.from(b));
        return l;
    }

    /** advId/scenId: null 이면 물어봄(자동이면 없음), "none" 이면 없음. */
    static Game newGame(Path dir, Io io, Random rnd, boolean autoPick, int difficulty, int players, boolean scenario,
                        String advId, int advLevel, String scenId) throws Exception {
        Path sc = dir.resolve("tutorial");
        Map<String, Integer> cfg = new HashMap<>();
        for (Data.Block b : Data.parse(dir.resolve("settings.txt")))
            for (var e : b.values.entrySet()) cfg.put(e.getKey(), Integer.parseInt(e.getValue().get(0)));
        // 난이도: settings.txt 값을 덮어씀
        List<Data.Block> diffs = difficulties(dir);
        String diffName = "기본";
        if (!diffs.isEmpty()) {
            int d = difficulty;
            if (d < 0 || d >= diffs.size()) {
                if (autoPick) d = 0;
                else {
                    List<String> names = new ArrayList<>();
                    for (Data.Block b : diffs) names.add(b.req("name") + " - " + b.get("desc", ""));
                    d = io.choose("난이도를 고르세요:", names);
                }
            }
            Data.Block db = diffs.get(d);
            diffName = db.req("name");
            for (var e : db.values.entrySet()) if (!e.getKey().equals("name") && !e.getKey().equals("desc"))
                cfg.put(e.getKey(), Integer.parseInt(e.getValue().get(0)));
        }

        // 적대 세력 / 시나리오 선택
        RuleDef adv = null, scen = null;
        if (!scenario) {
            List<RuleDef> advs = ruleDefs(dir, "adversaries.txt"), scens = ruleDefs(dir, "scenarios.txt");
            if (advId == null && !autoPick && !advs.isEmpty()) {
                List<String> names = new ArrayList<>(List.of("없음 - 기본 침략자"));
                for (RuleDef r : advs) names.add(r.name + " - " + r.desc);
                int k = io.choose("적대 세력을 고르세요 (단계가 높을수록 어려움):", names);
                if (k > 0) {
                    adv = advs.get(k - 1);
                    List<String> lv = new ArrayList<>();
                    for (int i = 1; i <= 6; i++) {
                        StringBuilder t = new StringBuilder(i + "단계:");
                        for (int j : adv.active(i)) if (adv.lv.get(j) == i) t.append(" ").append(adv.text.get(j)).append(";");
                        lv.add(t.toString());
                    }
                    advLevel = io.choose("적대 세력 단계 (각 단계는 아래 단계 규칙을 모두 포함):", lv) + 1;
                }
            } else if (advId != null && !advId.equals("none")) {
                for (RuleDef r : advs) if (r.id.equals(advId)) adv = r;
                if (adv == null) throw new IllegalStateException("적대 세력 '" + advId + "' 이 adversaries.txt 에 없습니다.");
            }
            if (scenId == null && !autoPick && !scens.isEmpty()) {
                List<String> names = new ArrayList<>(List.of("없음 - 기본 규칙"));
                for (RuleDef r : scens) names.add(r.name + " - " + r.desc);
                int k = io.choose("시나리오를 고르세요:", names);
                if (k > 0) scen = scens.get(k - 1);
            } else if (scenId != null && !scenId.equals("none")) {
                for (RuleDef r : scens) if (r.id.equals(scenId)) scen = r;
                if (scen == null) throw new IllegalStateException("시나리오 '" + scenId + "' 이 scenarios.txt 에 없습니다.");
            }
            advLevel = Math.max(1, Math.min(6, advLevel));
            for (RuleDef r : new RuleDef[]{adv, scen}) if (r != null)
                for (int i : r.active(r == adv ? advLevel : 0)) {
                    String sp = r.spec.get(i);
                    if (sp.startsWith("cfg:")) { String[] p = sp.split(":"); cfg.merge(p[1], Integer.parseInt(p[2]), Integer::sum); }
                }
        }

        List<CardDef> cards = new ArrayList<>();
        for (Data.Block b : Data.parse(dir.resolve("cards.txt"))) if (b.type.equals("card")) cards.add(CardDef.from(b));

        List<SpiritDef> spirits = new ArrayList<>(); List<InnateDef> innates = new ArrayList<>();
        for (Data.Block b : Data.parse(dir.resolve("spirits.txt"))) {
            if (b.type.equals("spirit")) spirits.add(SpiritDef.from(b));
            else if (b.type.equals("innate")) innates.add(InnateDef.from(b));
        }
        for (InnateDef in : innates) {
            boolean found = false;
            for (SpiritDef s : spirits) if (s.id.equals(in.spirit)) { s.innates.add(in); found = true; }
            if (!found) throw new IllegalStateException("선천 능력 " + in.name + " 의 정령 '" + in.spirit + "' 이 없습니다.");
        }
        List<LandDef> map = new ArrayList<>(); List<int[]> links = new ArrayList<>();
        for (Data.Block b : Data.parse((scenario ? sc : dir).resolve("map.txt"))) {
            if (b.type.equals("land")) map.add(LandDef.from(b));
            else if (b.type.equals("link")) for (String x : b.all("pair")) { String[] p = x.split("-"); links.add(new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())}); }
        }
        List<EventDef> events = new ArrayList<>();
        Path ev = dir.resolve("events.txt");
        if (!scenario && Files.exists(ev)) for (Data.Block b : Data.parse(ev)) if (b.type.equals("event")) events.add(EventDef.from(b));
        List<TerrorDef> terrors = new ArrayList<>();
        for (Data.Block b : Data.parse(dir.resolve("terror.txt"))) if (b.type.equals("terror")) terrors.add(TerrorDef.from(b));
        List<StageDef> stages = new ArrayList<>();
        for (Data.Block b : Data.parse((scenario ? sc : dir).resolve("invaders.txt"))) if (b.type.equals("stage")) stages.add(StageDef.from(b));

        // 정령 선택
        List<SpiritDef> chosen = new ArrayList<>();
        if (scenario) {
            for (SpiritDef s : spirits) if (s.id.equals("ember")) chosen.add(s);
            if (chosen.isEmpty()) chosen.add(spirits.get(0));
        } else if (autoPick) {
            int n = players > 0 ? Math.min(players, spirits.size()) : 1 + rnd.nextInt(Math.min(2, spirits.size()));
            List<SpiritDef> pool = new ArrayList<>(spirits); Collections.shuffle(pool, rnd);
            chosen.addAll(pool.subList(0, n));
        } else {
            int n = io.choose("함께할 정령 수 (핫시트 협력):", List.of("1명", "2명", "3명")) + 1;
            List<SpiritDef> pool = new ArrayList<>(spirits);
            for (int i = 0; i < n && !pool.isEmpty(); i++) {
                List<String> names = new ArrayList<>();
                for (SpiritDef s : pool) names.add(s.name + " - " + s.desc);
                chosen.add(pool.remove(io.choose((i + 1) + "번째 정령을 고르세요:", names)));
            }
        }
        Game g = new Game(io, rnd, cfg);
        g.difficultyName = diffName;
        if (adv != null) g.addRules(adv, advLevel);
        if (scen != null) g.addRules(scen, 0);
        g.setup(map, links, chosen, cards, terrors, stages, events);
        return g;
    }
}
