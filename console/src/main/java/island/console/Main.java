package island.console;

import island.engine.*;

import java.nio.file.*;
import java.util.*;

/**
 * 실행: java -cp out island.console.Main [--data 폴더] [--seed 숫자] [--auto] [--games N]
 *   --auto      : 모든 선택을 무작위로 자동 진행 (테스트용)
 *   --games N   : 자동으로 N판을 돌려 승률만 출력 (밸런스 확인용)
 *   --replay 파일 : 휴대폰 '판 요약'에서 복사한 기록을 다시 두어 확인 (--bot smart 와 함께 쓰면 같은 섬으로 봇 결과도)
 *   --campaign  : 캠페인 (지역 6곳). --games N 과 함께 쓰면 봇 캠페인 N번 (--new = 저장 무시하고 새로)
 */
public class Main {
    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        String dataDir = Files.isDirectory(Paths.get("assets/data")) ? "assets/data" : "data"; long seed = System.nanoTime(); boolean auto = false, smartBot = false; List<String> spiritPick = null; int games = 0;
        int difficulty = -1, players = 0; boolean scenarioTest = false, campaign = false, fresh = false;
        String advId = null, scenId = null, variantId = null, mapSize = null, replayFile = null; int advLevel = -1;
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
                case "--variant": variantId = args[++i]; break;
                case "--map": mapSize = args[++i]; break;
                case "--bot": smartBot = args[++i].equals("smart"); break;
                case "--campaign": campaign = true; break;
                case "--new": fresh = true; break;
                case "--replay": replayFile = args[++i]; break;
                case "--spirit": spiritPick = Arrays.asList(args[++i].split("\\+")); break;
                default: System.out.println("알 수 없는 옵션: " + args[i]);
            }
        }
        DataSource dir = new FolderData(Paths.get(dataDir));
        if (replayFile != null) { ReplayMain.run(new CachedData(dir), replayFile, smartBot); return; }
        if (campaign) {
            if (games > 0) CampaignMain.simulate(dir, seed, games, smartBot, difficulty, spiritPick);
            else CampaignMain.interactive(dir, seed, auto, fresh, difficulty, spiritPick);
            return;
        }
        if (games > 0) {
            int wins = 0; long rounds = 0, winRounds = 0;
            Random seeder = new Random(seed);
            Map<String, int[]> bySpirit = new TreeMap<>();
            Map<String, Integer> reasons = new TreeMap<>();
            Map<Integer, int[]> byPlayers = new TreeMap<>();
            final DataSource data = new CachedData(dir);
            List<java.util.concurrent.Future<Game>> results = new ArrayList<>();
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
            for (int g = 0; g < games; g++) {
                final long gs = seeder.nextLong();
                final Setup.Options o = new Setup.Options();
                o.autoPick = true; o.difficulty = difficulty < 0 ? 1 : difficulty; o.players = players; o.scenario = scenarioTest;
                o.advId = advId == null ? "none" : advId; o.advLevel = Math.max(advLevel, advId == null ? 0 : 1); o.scenId = scenId == null ? "none" : scenId; o.variantId = variantId; o.mapSize = mapSize; o.spiritIds = spiritPick;
                final boolean smart = smartBot;
                results.add(pool.submit(() -> {
                    if (smart) return new SmartBot(data, o, gs ^ 0x5DEECE66DL).play();
                    ConsoleIo io0 = new ConsoleIo(true, true, new Random(gs)); io0.skipOdds = 50;
                    Game gm = Setup.newGame(data, io0, new Random(gs ^ 0x5DEECE66DL), o);
                    gm.run();
                    return gm;
                }));
            }
            pool.shutdown();
            for (java.util.concurrent.Future<Game> fut : results) {
                Game game;
                try { game = fut.get(); } catch (Exception ex) { throw new RuntimeException(ex); }
                if (game.won) { wins++; winRounds += game.round; }
                List<String> names = game.spiritNames();
                for (String sp : names) { int[] w = bySpirit.computeIfAbsent(sp + (names.size() == 1 ? " (혼자)" : " (" + names.size() + "인)"), k -> new int[2]); w[1]++; if (game.won) w[0]++; }
                int[] pw = byPlayers.computeIfAbsent(names.size(), k -> new int[2]); pw[1]++; if (game.won) pw[0]++;
                rounds += game.round;
                reasons.merge((game.won ? "승리: " : "패배: ") + game.result, 1, Integer::sum);
            }
            System.out.println("난이도: " + Setup.difficultyNames(dir).get(difficulty < 0 ? 1 : difficulty) + (players > 0 ? ", 수호자 " + players + "명" : "")
                    + (advId != null ? ", 적대 세력 " + advId + " " + Math.max(advLevel, 1) + "단계" : "") + (scenId != null ? ", 시나리오 " + scenId : ""));
            System.out.printf("%d판 중 %d승 (%.1f%%), 평균 %.1f 라운드%n", games, wins, 100.0 * wins / games, (double) rounds / games);
            if (wins > 0) System.out.printf("  이긴 판 평균 %.1f 라운드%n", (double) winRounds / wins);
            reasons.forEach((k, v) -> System.out.println("  " + v + " x " + k));
            System.out.println("수호자별 승률:");
            bySpirit.forEach((k, v) -> System.out.printf("  %s: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
            System.out.println("수호자 수별 승률:");
            byPlayers.forEach((k, v) -> System.out.printf("  %d명: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
            return;
        }
        Random rnd = new Random(seed);
        ConsoleIo io = new ConsoleIo(auto, false, rnd);
        io.openLog("logs", seed);
        io.println("=== Wonder Land (콘솔 프로토타입) ===  시드: " + seed);
        io.println("언제든 선택할 때 ? = 도움말, h = 추천 수, m = 지도 를 입력할 수 있습니다.");
        Game game;
        if (auto) {
            Setup.Options o = new Setup.Options();
            o.autoPick = true; o.difficulty = difficulty; o.players = players; o.advId = advId; o.advLevel = advLevel; o.scenId = scenId; o.variantId = variantId; o.mapSize = mapSize;
            game = Setup.newGame(dir, io, rnd, o);
        } else {
            Setup.Options o = new Setup.Options();
            o.difficulty = difficulty; o.players = players; o.advId = advId; o.advLevel = advLevel; o.scenId = scenId; o.variantId = variantId; o.mapSize = mapSize;
            game = Setup.interactive(dir, io, rnd, o);
        }
        game.run();
        if (io.logPath != null) io.println("\n이번 판 기록이 저장되었습니다: " + io.logPath);
        io.closeLog();
        io.pause("Enter를 누르면 종료합니다.");
    }
}
