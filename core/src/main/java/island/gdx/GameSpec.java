package island.gdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import island.engine.DataSource;
import island.engine.Game;
import island.engine.Io;
import island.engine.PlayRecord;
import island.engine.Rules;
import island.engine.Setup;

/** 시작 화면에서 고른 판 설정. 저장 파일에 글로 적어 두었다가 이어하기 때 같은 판을 다시 만든다. */
class GameSpec {
    /** 캠페인을 메뉴에 보일지. 숨긴 동안에는 캠페인 판을 이어 하거나 불러올 수 없다 (저장 파일과 코드는 그대로 둠) */
    static final boolean CAMPAIGN = false;
    /** 배우는 판: 재판정의 시작 배치가 정해져 있고(Setup.Options.lesson) 첫 3라운드 동안 말풍선(Coach)이 누를 곳을 가리킨다 */
    boolean teach;
    int difficulty = 1;
    String advId = "none"; int advLevel = 1;
    String scenId = "none";
    /** 단판 대전: 캠페인 지역 하나의 지도·특수 룰 ("none" = 기본 섬), 제약 = 침식 수위 단계 (0 = 없음) */
    String region = "none"; int pressure = 0;
    /** 단판 대전: 고른 캠페인 강화 id (빈 목록 = 없음) */
    List<String> perks = new ArrayList<>();
    /** 판 변주: "none" 또는 "random" (무작위 1개, 씨앗으로 정해져 이어하기도 같음) */
    String variant = "none";
    /** 섬 크기 small / normal / large */
    String mapSize = "normal";
    List<String> spiritIds = new ArrayList<>();
    long seed;
    /** 규칙 번호 (engine 의 Rules). 저장에 없으면 1 (예전 저장이 그대로 이어지게) */
    int rules = Rules.NOW;
    /** 캠페인 지역 id (빈 문자열 = 캠페인 아님). 판 설정은 저장된 캠페인 상태에서 다시 만든다 */
    String campaignRegion = "";
    /** 길 고르기 (메인 게임): 갈림길을 지나 토끼굴까지 한 판. 수호자와 씨앗만으로 정해진다. false 면 단판 대전이나 캠페인 판 */
    boolean route;
    /** 길 고르기의 회차 (1부터). 저장에 없으면 1회차 */
    int cycle = 1;
    /** 이어진 회차: 1회차 판의 씨앗 (로그를 하나로 묶는 데만 쓴다). 0 = 이어진 판이 아님 */
    long from;

    /** 판 만들기 (콘솔 재생과 같은 코드: PlayRecord.build). 캠페인 판은 저장된 캠페인 상태로 */
    Game build(DataSource ds, Io io) { return PlayRecord.build(ds, io, write(), campaignSave()); }

    /** 캠페인 판이면 지금 저장된 캠페인 글 (판 설정이 여기서 나옴), 아니면 null */
    String campaignSave() { return campaignRegion.isEmpty() ? null : CampaignStore.text(); }

    String write() {
        return "teach=" + teach + "\ndifficulty=" + difficulty + "\nadv=" + advId + "\nadvLevel=" + advLevel
                + "\nscen=" + scenId + "\nregion=" + region + "\npressure=" + pressure + "\nvariant=" + variant + "\nmap=" + mapSize + "\nspirits=" + String.join(",", spiritIds) + "\nseed=" + seed + "\ncampaign=" + campaignRegion + "\nperks=" + String.join(",", perks) + "\nrules=" + rules + "\n" + (route ? "route=true\n" : "") + (cycle > 1 ? "cycle=" + cycle + "\n" : "") + (from != 0 ? "from=" + from + "\n" : "");
    }

    /** 배우기 버튼으로 여는 판: 첫 지역, 연습 난이도 */
    static GameSpec lesson(String spirit) {
        GameSpec g = new GameSpec(); g.teach = true; g.region = Setup.LESSON_REGION; g.difficulty = 0; g.spiritIds.add(spirit);
        return g;
    }

    /** 길 고르기 새 판 */
    static GameSpec route(String spirit, int cycle) { GameSpec g = new GameSpec(); g.route = true; g.cycle = cycle; g.spiritIds.add(spirit); return g; }

    /** 완주한 판에 이어지는 다음 회차. 수호자는 그대로 */
    GameSpec next() { GameSpec g = route(spiritIds.get(0), cycle + 1); g.from = from != 0 ? from : seed; g.seed = System.nanoTime(); return g; }
    /** 같은 설정, 새 씨앗으로 처음부터 */
    GameSpec again() { GameSpec g = read(write()); g.seed = 0; g.rules = Rules.NOW; return g; }

    static GameSpec read(String text) {
        GameSpec g = new GameSpec(); g.rules = 1;
        for (String line : text.split("\n")) {
            int e = line.indexOf('='); if (e < 0) continue;
            String k = line.substring(0, e).trim(), v = line.substring(e + 1).trim();
            switch (k) {
                case "teach": g.teach = Boolean.parseBoolean(v); break;
                case "difficulty": g.difficulty = Integer.parseInt(v); break;
                case "adv": g.advId = v; break;
                case "advLevel": g.advLevel = Integer.parseInt(v); break;
                case "scen": g.scenId = v; break;
                case "region": g.region = v; break;
                case "pressure": g.pressure = Integer.parseInt(v); break;
                case "variant": g.variant = v; break;
                case "map": g.mapSize = v; break;
                case "spirits": g.spiritIds = v.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(v.split(","))); break;
                case "seed": g.seed = Long.parseLong(v); break;
                case "rules": g.rules = Integer.parseInt(v); break;
                case "route": g.route = Boolean.parseBoolean(v); break;
                case "cycle": g.cycle = Integer.parseInt(v); break;
                case "from": g.from = Long.parseLong(v); break;
                case "campaign": g.campaignRegion = v; break;
                case "perks": g.perks = v.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(v.split(","))); break;
                default: break;
            }
        }
        return g;
    }
}
