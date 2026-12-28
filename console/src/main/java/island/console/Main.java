package island.console;

import island.engine.*;

import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;

/**
 * 실행: java -cp out island.console.Main [--data 폴더] [--seed 숫자] [--auto] [--games N]
 *   --auto      : 모든 선택을 점수 추천대로 자동 진행 (테스트용)
 *   --games N   : 자동으로 N판을 돌려 승률만 출력 (밸런스 확인용)
 *   --replay 파일 : 휴대폰 '판 요약'에서 복사한 기록을 다시 두어 확인 (--bot smart 와 함께 쓰면 같은 섬으로 봇 결과도)
 *   --campaign  : 캠페인 (지역 6곳). --games N 과 함께 쓰면 봇 캠페인 N번 (--new = 저장 무시하고 새로)
 *   --run --games N : 회차 시험판 (지역 3곳 이어서) 봇 N번
 *   --route --games N : 길 고르기 시험판 봇 N번
 *   --route --game-seed 시드 --spirit 수호자 [--bot smart] [--log] : 길 고르기 한 판의 짧은 기록 (--log 는 긴 기록)
 *   --report 폴더 --games N --smart-games M [--commit SHA] : 길 고르기 자동 테스트. 수호자마다 N판 / M판을 돌려 요약과 대표 판 기록을 폴더에 씀 (GitHub Actions 용)
 *   --lake --games N : 거울 호수 시험판 (6지역이 이어진 한 판) 봇 N번
 */
public class Main {
    /** 봇으로 여러 판 (판마다 스레드 하나). 난이도·수호자별 승률을 출력 */
    private static void simulate(DataSource dir, Setup.Options o, long seed, int games, boolean smart) {
        Random seeder = new Random(seed);
        DataSource data = new CachedData(dir);
        List<Future<Game>> results = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
        for (int g = 0; g < games; g++) {
            long gs = seeder.nextLong();
            results.add(pool.submit(() -> {
                if (smart) return new SmartBot(data, o, gs ^ 0x5DEECE66DL).play();
                ConsoleIo io = new ConsoleIo(true, true, new Random(gs)); io.skipOdds = 50;
                Game gm = Setup.newGame(data, io, new Random(gs ^ 0x5DEECE66DL), o);
                gm.run();
                return gm;
            }));
        }
        pool.shutdown();
        int wins = 0; long rounds = 0, winRounds = 0;
        Map<String, int[]> bySpirit = new TreeMap<>();
        Map<String, Integer> reasons = new TreeMap<>();
        Map<Integer, int[]> byPlayers = new TreeMap<>();
        for (Future<Game> fut : results) {
            Game game;
            try { game = fut.get(); } catch (Exception ex) { throw new RuntimeException(ex); }
            if (game.won) { wins++; winRounds += game.round; }
            List<String> names = game.spiritNames();
            for (String sp : names) count(bySpirit, sp + (names.size() == 1 ? " (혼자)" : " (" + names.size() + "인)"), game.won);
            count(byPlayers, names.size(), game.won);
            rounds += game.round;
            reasons.merge((game.won ? "승리: " : "패배: ") + game.result, 1, Integer::sum);
        }
        System.out.println("난이도: " + Setup.difficultyNames(dir).get(o.difficulty) + (o.players > 0 ? ", 수호자 " + o.players + "명" : "")
                + (!o.advId.equals("none") ? ", 적대 세력 " + o.advId + " " + o.advLevel + "단계" : "") + (!o.scenId.equals("none") ? ", 시나리오 " + o.scenId : ""));
        System.out.printf("%d판 중 %d승 (%.1f%%), 평균 %.1f 라운드%n", games, wins, 100.0 * wins / games, (double) rounds / games);
        if (wins > 0) System.out.printf("  이긴 판 평균 %.1f 라운드%n", (double) winRounds / wins);
        reasons.forEach((k, v) -> System.out.println("  " + v + " x " + k));
        System.out.println("수호자별 승률:");
        bySpirit.forEach((k, v) -> System.out.printf("  %s: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
        System.out.println("수호자 수별 승률:");
        byPlayers.forEach((k, v) -> System.out.printf("  %d명: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
    }
    /** {승, 판} 세기 */
    private static <K> void count(Map<K, int[]> m, K key, boolean won) {
        int[] w = m.computeIfAbsent(key, k -> new int[2]);
        w[1]++; if (won) w[0]++;
    }

    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        String dataDir = "assets/data"; long seed = System.nanoTime(); boolean auto = false, smartBot = false; List<String> spiritPick = null; int games = 0;
        int difficulty = -1, players = 0; boolean lesson = false, campaign = false, fresh = false, run = false, lake = false, route = false;
        String advId = null, scenId = null, variantId = null, mapSize = null, replayFile = null, reportDir = null, commit = ""; Long gameSeed = null; int smartGames = 0; boolean fullLog = false; int advLevel = -1;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--data": dataDir = args[++i]; break;
                case "--seed": seed = Long.parseLong(args[++i]); break;
                case "--auto": auto = true; break;
                case "--games": games = Integer.parseInt(args[++i]); auto = true; break;
                case "--difficulty": difficulty = Integer.parseInt(args[++i]) - 1; break;
                case "--players": players = Integer.parseInt(args[++i]); break;
                case "--lesson": lesson = true; break;
                case "--adversary": advId = args[++i]; break;
                case "--level": advLevel = Integer.parseInt(args[++i]); break;
                case "--scen": scenId = args[++i]; break;
                case "--variant": variantId = args[++i]; break;
                case "--map": mapSize = args[++i]; break;
                case "--bot": smartBot = args[++i].equals("smart"); break;
                case "--campaign": campaign = true; break;
                case "--run": run = true; break;
                case "--lake": lake = true; break;
                case "--route": route = true; break;
                case "--new": fresh = true; break;
                case "--replay": replayFile = args[++i]; break;
                case "--log": fullLog = true; break;
                case "--game-seed": gameSeed = Long.parseLong(args[++i]); break;
                case "--report": reportDir = args[++i]; break;
                case "--smart-games": smartGames = Integer.parseInt(args[++i]); break;
                case "--commit": commit = args[++i]; break;
                case "--spirit": spiritPick = Arrays.asList(args[++i].split("\\+")); break;
                default: System.out.println("알 수 없는 옵션: " + args[i]);
            }
        }
        DataSource dir = new FolderData(Paths.get(dataDir));
        if (replayFile != null) { ReplayMain.run(new CachedData(dir), replayFile, smartBot, fullLog); return; }
        if (reportDir != null) { TestMain.run(dir, seed, Math.max(0, games), smartGames, spiritPick, reportDir, commit); return; }
        if (route && gameSeed != null) { TestMain.one(dir, gameSeed, smartBot, spiritPick, fullLog); return; }
        if (route) { RunMain.simulateRoute(dir, seed, Math.max(1, games), smartBot, spiritPick); return; }
        if (lake) { RunMain.simulateLake(dir, seed, Math.max(1, games), smartBot, spiritPick); return; }
        if (run) { RunMain.simulate(dir, seed, Math.max(1, games), smartBot, spiritPick); return; }
        if (campaign) {
            if (games > 0) CampaignMain.simulate(dir, seed, games, smartBot, difficulty, spiritPick);
            else CampaignMain.interactive(dir, seed, auto, fresh, difficulty, spiritPick);
            return;
        }
        final Setup.Options o = lesson ? Setup.lessonOptions(dir) : new Setup.Options(); // --lesson: 배우는 판 (재판정)
        o.players = players; o.variantId = variantId; o.mapSize = mapSize; if (spiritPick != null || !lesson) o.spiritIds = spiritPick;
        if (auto) { // 자동 진행: 정하지 않은 것은 기본 난이도, 적대 세력·시나리오 없음
            o.autoPick = true; o.difficulty = difficulty < 0 ? 1 : difficulty;
            o.advId = advId == null ? "none" : advId; o.advLevel = Math.max(advLevel, advId == null ? 0 : 1); o.scenId = scenId == null ? "none" : scenId;
        } else { o.difficulty = difficulty; o.advId = advId; o.advLevel = advLevel; o.scenId = scenId; }
        if (games > 0) { simulate(dir, o, seed, games, smartBot); return; }
        Random rnd = new Random(seed);
        ConsoleIo io = new ConsoleIo(auto, false, rnd);
        io.openLog("logs", seed);
        io.println("=== Wonder Land (콘솔 프로토타입) ===  시드: " + seed);
        io.println("언제든 선택할 때 ? = 도움말, h = 추천 수, m = 지도 를 입력할 수 있습니다.");
        Game game = auto ? Setup.newGame(dir, io, rnd, o) : Setup.interactive(dir, io, rnd, o);
        game.run();
        if (io.logPath != null) io.println("\n이번 판 기록이 저장되었습니다: " + io.logPath);
        io.closeLog();
        io.pause("Enter를 누르면 종료합니다.");
    }
}
