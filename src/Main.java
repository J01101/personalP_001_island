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
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--data": dataDir = args[++i]; break;
                case "--seed": seed = Long.parseLong(args[++i]); break;
                case "--auto": auto = true; break;
                case "--games": games = Integer.parseInt(args[++i]); auto = true; break;
                default: System.out.println("알 수 없는 옵션: " + args[i]);
            }
        }
        Path dir = Paths.get(dataDir);
        if (games > 0) {
            int wins = 0; long rounds = 0;
            Map<String, Integer> reasons = new TreeMap<>();
            for (int g = 0; g < games; g++) {
                Io io0 = new Io(true, true, new Random(seed + g)); io0.skipOdds = 50;
                Game game = newGame(dir, io0, new Random(seed + g), true);
                game.run();
                if (game.won) wins++;
                rounds += game.round;
                reasons.merge((game.won ? "승리: " : "패배: ") + game.result, 1, Integer::sum);
            }
            System.out.printf("%d판 중 %d승 (%.1f%%), 평균 %.1f 라운드%n", games, wins, 100.0 * wins / games, (double) rounds / games);
            reasons.forEach((k, v) -> System.out.println("  " + v + " x " + k));
            return;
        }
        Random rnd = new Random(seed);
        Io io = new Io(auto, false, rnd);
        io.println("=== 섬의 수호령 (콘솔 프로토타입) ===  시드: " + seed);
        newGame(dir, io, rnd, auto).run();
    }

    static Game newGame(Path dir, Io io, Random rnd, boolean autoPick) throws Exception {
        Map<String, Integer> cfg = new HashMap<>();
        for (Data.Block b : Data.parse(dir.resolve("settings.txt")))
            for (var e : b.values.entrySet()) cfg.put(e.getKey(), Integer.parseInt(e.getValue().get(0)));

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
        List<LandDef> map = new ArrayList<>();
        for (Data.Block b : Data.parse(dir.resolve("map.txt"))) if (b.type.equals("land")) map.add(LandDef.from(b));
        List<TerrorDef> terrors = new ArrayList<>();
        for (Data.Block b : Data.parse(dir.resolve("terror.txt"))) if (b.type.equals("terror")) terrors.add(TerrorDef.from(b));
        List<StageDef> stages = new ArrayList<>();
        for (Data.Block b : Data.parse(dir.resolve("invaders.txt"))) if (b.type.equals("stage")) stages.add(StageDef.from(b));

        // 정령 선택
        List<SpiritDef> chosen = new ArrayList<>();
        if (autoPick) {
            int n = 1 + rnd.nextInt(Math.min(2, spirits.size()));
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
        g.setup(map, chosen, cards, terrors, stages);
        return g;
    }
}
