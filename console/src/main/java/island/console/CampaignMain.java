package island.console;

import island.engine.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * 콘솔 캠페인 (--campaign).
 *   직접 하기 : 지역을 골라 한 판씩. 판이 끝날 때마다 campaign-save.txt 에 저장 (--new 로 새로 시작)
 *   --games N : 봇으로 캠페인 N번을 돌려 클리어율, 지역별 승률, 남은 계절을 출력 (--bot smart 권장)
 */
final class CampaignMain {
    static final String SAVE = "campaign-save.txt";

    static void interactive(DataSource data, long seed, boolean auto, boolean fresh, int difficulty, List<String> spiritPick) throws Exception {
        Random rnd = new Random(seed);
        ConsoleIo io = new ConsoleIo(auto, false, rnd);
        Path save = Paths.get(SAVE);
        Campaign c;
        if (!fresh && Files.exists(save)) {
            c = Campaign.load(data, new String(Files.readAllBytes(save), StandardCharsets.UTF_8));
            io.println("저장된 캠페인을 이어서 합니다. (새로 하려면 --new)");
        } else {
            c = Campaign.load(data);
            c.difficulty = difficulty < 0 ? 1 : difficulty;
            if (spiritPick != null && !spiritPick.isEmpty()) c.spiritId = spiritPick.get(0);
            else {
                Setup.Catalog cat = Setup.catalog(data);
                List<String> names = new ArrayList<>();
                for (Setup.Catalog.Item s : cat.spirits) names.add(s.name + " - " + s.desc);
                c.spiritId = cat.spirits.get(io.choose("캠페인을 함께할 수호자를 고르세요:", names)).id;
            }
        }
        io.println("=== " + c.name + " (캠페인) ===");
        while (!c.isOver()) {
            if (c.pendingReward != null) { chooseReward(c, io); Files.write(save, c.save().getBytes(StandardCharsets.UTF_8)); continue; }
            io.println(status(c));
            List<Campaign.Region> av = c.available();
            List<String> names = new ArrayList<>();
            for (Campaign.Region r : av) names.add(r.name + " - " + r.desc + (r.alice.isEmpty() ? "" : " | 앨리스: " + r.alice) + (r.unlockNames.isEmpty() ? "" : " | 되찾으면 카드 " + String.join(", ", r.unlockNames)));
            Campaign.Region r = av.get(io.choose("되찾을 지역을 고르세요:", names));
            io.println("\n######## " + r.name + " ########");
            Game g = Setup.newGame(data, io, new Random(rnd.nextLong()), c.optionsFor(r));
            g.run();
            c.record(r, g.won, g.summary().gainedCards);
            io.println(g.won ? "\n** " + eul(r.name) + " 되찾았어요! **\n" + r.story : "\n" + eul(r.name) + " 되찾지 못했어요. 이 지역과 이웃 지역의 침식 수위가 올라요.");
            Files.write(save, c.save().getBytes(StandardCharsets.UTF_8));
            if (!c.isOver()) io.pause("Enter를 누르면 지역 지도로 돌아갑니다.");
        }
        io.println("\n############ " + (c.isWon() ? "캠페인 승리!" : "캠페인 실패") + " ############");
        io.println(c.isWon() ? c.ending : c.failText);
        io.println("점수: " + c.score() + " (남은 계절 " + c.seasonsLeft + ", 되찾은 지역 " + c.reclaimed.size() + "/" + c.regions.size() + ")");
        Files.deleteIfExists(save);
    }

    /** 지역을 되찾은 뒤 보상 3개 중 1개 */
    static void chooseReward(Campaign c, ConsoleIo io) {
        List<String> opts = c.rewardOptions();
        List<String> names = new ArrayList<>();
        for (String id : opts) names.add(Campaign.KEEP_CARD.equals(id) ? "카드 가져가기 - " + c.keepNote() : c.reward(id).name + " - " + c.reward(id).text);
        String id = opts.get(io.choose("수호자 강화를 고르세요:", names));
        String card = null;
        if (Campaign.KEEP_CARD.equals(id)) {
            List<String> cn = new ArrayList<>(); for (String x : c.pendingCards) cn.add(c.cardName(x));
            card = c.pendingCards.get(io.choose("가져갈 카드:", cn));
        }
        c.chooseReward(id, card);
    }

    /** 받침에 맞춰 을/를 */
    static String eul(String w) {
        char ch = w.charAt(w.length() - 1);
        boolean b = ch >= 0xAC00 && ch <= 0xD7A3 && (ch - 0xAC00) % 28 != 0;
        return w + (b ? "을" : "를");
    }

    static String status(Campaign c) {
        StringBuilder sb = new StringBuilder("\n------ 이상한 나라 지도 ------\n");
        for (Campaign.Region r : c.regions) {
            boolean done = c.reclaimed.contains(r.id), open = c.available().contains(r);
            sb.append(done ? "  [되찾음] " : open ? "  [도전 가능] " : "  [잠김] ").append(r.order).append(". ").append(r.name);
            if (!done && c.pressureLevel(r) > 0) sb.append("  (침식 수위 ").append(c.pressureLevel(r)).append(": ").append(String.join(", ", c.pressureNotes(r))).append(")");
            sb.append('\n');
        }
        sb.append("남은 계절 ").append(c.seasonsLeft).append("/").append(c.seasonsMax).append(" · 지면 그 지역과 이웃 지역의 침식 수위 +1");
        for (String n : c.rewardNotes()) sb.append("\n  강화: ").append(n);
        return sb.toString();
    }

    /** 봇으로 캠페인 여러 번. 지역은 도전 가능한 것 중 무작위. */
    static void simulate(DataSource dir, long seed, int runs, boolean smart, int difficulty, List<String> spiritPick) throws Exception {
        final DataSource data = new CachedData(dir);
        Random seeder = new Random(seed);
        List<java.util.concurrent.Future<Campaign>> results = new ArrayList<>();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()));
        final Map<String, int[]> byRegion = Collections.synchronizedMap(new TreeMap<String, int[]>());
        Campaign proto = Campaign.load(data);
        Setup.Catalog cat = Setup.catalog(data);
        for (int k = 0; k < runs; k++) {
            final long cs = seeder.nextLong();
            final String spirit = spiritPick != null && !spiritPick.isEmpty() ? spiritPick.get(0) : cat.spirits.get(k % cat.spirits.size()).id;
            results.add(pool.submit(() -> {
                Random rnd = new Random(cs);
                Campaign c = Campaign.load(data);
                c.spiritId = spirit; c.difficulty = difficulty < 0 ? 1 : difficulty;
                while (!c.isOver()) {
                    if (c.pendingReward != null) { // 봇: 가져간 카드가 없으면 카드 가져가기, 있으면 첫 번째 강화
                        List<String> opts = c.rewardOptions();
                        String id = c.keptCards.isEmpty() && opts.contains(Campaign.KEEP_CARD) ? Campaign.KEEP_CARD : opts.get(0);
                        c.chooseReward(id, c.pendingCards.isEmpty() ? null : c.pendingCards.get(rnd.nextInt(c.pendingCards.size())));
                        continue;
                    }
                    List<Campaign.Region> av = c.available();
                    Campaign.Region r = av.get(rnd.nextInt(av.size()));
                    long gs = rnd.nextLong();
                    Setup.Options o = c.optionsFor(r);
                    Game g;
                    if (smart) g = new SmartBot(data, o, gs).play();
                    else { ConsoleIo io = new ConsoleIo(true, true, new Random(gs)); io.skipOdds = 50; g = Setup.newGame(data, io, new Random(gs ^ 0x5DEECE66DL), o); g.run(); }
                    String key = r.order + " " + r.name + " (수위 " + c.pressureLevel(r) + ")";
                    synchronized (byRegion) { int[] w = byRegion.computeIfAbsent(key, x -> new int[2]); w[1]++; if (g.won) w[0]++; }
                    c.record(r, g.won, g.summary().gainedCards);
                }
                return c;
            }));
        }
        pool.shutdown();
        int cleared = 0, seasons = 0; Map<String, int[]> bySpirit = new TreeMap<>(); int[] reached = new int[proto.regions.size() + 1];
        for (java.util.concurrent.Future<Campaign> f : results) {
            Campaign c = f.get();
            if (c.isWon()) { cleared++; seasons += c.seasonsLeft; }
            reached[c.reclaimed.size()]++;
            int[] w = bySpirit.computeIfAbsent(c.spiritId, x -> new int[2]); w[1]++; if (c.isWon()) w[0]++;
        }
        System.out.printf("캠페인 %d번 중 클리어 %d번 (%.0f%%)%s%n", runs, cleared, 100.0 * cleared / runs, cleared > 0 ? String.format(", 클리어 때 평균 남은 계절 %.1f", (double) seasons / cleared) : "");
        System.out.println("되찾은 지역 수 분포:");
        for (int i = 0; i < reached.length; i++) if (reached[i] > 0) System.out.printf("  %d곳: %d번%n", i, reached[i]);
        System.out.println("수호자별 클리어:");
        bySpirit.forEach((k, v) -> System.out.printf("  %s: %d/%d%n", k, v[0], v[1]));
        System.out.println("지역별 한 판 승률 (침식 수위별):");
        byRegion.forEach((k, v) -> System.out.printf("  %s: %d/%d (%.0f%%)%n", k, v[0], v[1], 100.0 * v[0] / v[1]));
    }
}
