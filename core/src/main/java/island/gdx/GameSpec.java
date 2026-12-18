package island.gdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import island.engine.DataSource;
import island.engine.Game;
import island.engine.Io;
import island.engine.Setup;

/** 시작 화면에서 고른 판 설정. 저장 파일에 글로 적어 두었다가 이어하기 때 같은 판을 다시 만든다. */
class GameSpec {
    boolean tutorialScenario;   // 튜토리얼 시나리오 (짧은 연습 판)
    boolean hints = true;       // 단계별 설명 (튜토리얼 안내 상자)
    int difficulty = 1;
    String advId = "none"; int advLevel = 1;
    String scenId = "none";
    /** 판 변주: "none" 또는 "random" (무작위 1개, 씨앗으로 정해져 이어하기도 같음) */
    String variant = "none";
    /** 섬 크기 small / normal / large */
    String mapSize = "normal";
    List<String> spiritIds = new ArrayList<>();
    long seed;

    Game build(DataSource ds, Io io) {
        Random rnd = new Random(seed);
        if (tutorialScenario) return Setup.tutorialGame(ds, io, rnd);
        Setup.Options o = new Setup.Options();
        o.difficulty = difficulty; o.advId = advId; o.advLevel = advLevel; o.scenId = scenId; o.variantId = variant; o.mapSize = mapSize;
        o.spiritIds = spiritIds; o.players = spiritIds.size();
        Game g = Setup.newGame(ds, io, rnd, o);
        g.tutorial = hints;
        return g;
    }

    String write() {
        return "tutorial=" + tutorialScenario + "\nhints=" + hints + "\ndifficulty=" + difficulty + "\nadv=" + advId + "\nadvLevel=" + advLevel
                + "\nscen=" + scenId + "\nvariant=" + variant + "\nmap=" + mapSize + "\nspirits=" + String.join(",", spiritIds) + "\nseed=" + seed + "\n";
    }

    static GameSpec read(String text) {
        GameSpec g = new GameSpec();
        for (String line : text.split("\n")) {
            int e = line.indexOf('='); if (e < 0) continue;
            String k = line.substring(0, e).trim(), v = line.substring(e + 1).trim();
            switch (k) {
                case "tutorial": g.tutorialScenario = Boolean.parseBoolean(v); break;
                case "hints": g.hints = Boolean.parseBoolean(v); break;
                case "difficulty": g.difficulty = Integer.parseInt(v); break;
                case "adv": g.advId = v; break;
                case "advLevel": g.advLevel = Integer.parseInt(v); break;
                case "scen": g.scenId = v; break;
                case "variant": g.variant = v; break;
                case "map": g.mapSize = v; break;
                case "spirits": g.spiritIds = v.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(v.split(","))); break;
                case "seed": g.seed = Long.parseLong(v); break;
                default: break;
            }
        }
        return g;
    }
}
