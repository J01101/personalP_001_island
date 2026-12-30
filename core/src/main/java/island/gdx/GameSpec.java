package island.gdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import island.engine.DataSource;
import island.engine.Game;
import island.engine.Io;
import island.engine.PlayRecord;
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
    /** 질문 흐름의 판: 2 = 낸 카드도 안 쓰고 넘길 수 있음, 3 = 시작 카드 교체, 4 = 거점에서 쓰는 카드가 거점 기준을 따름, 5 = 피해 나누기 추천이 쌓임 패배를 봄, 6 = 시작 카드 받지 않기, 7 = 기본 카드 2장 무작위, 8 = 혼란 보상 회수가 낸 카드까지, 9 = 성장이 끝나면 꿈조각을 그대로 둘 수 있음 + 회차의 새 규칙, 10 = "내 백성"을 꿈조각이 부서지기 전에 잼, 11 = 회차 토끼굴의 등장 +1이 2라운드부터, 12 = 거울 호수에서 지역을 되찾으면 바로 넘어감, 13 = 길 고르기에서 이벤트·혼란 카드가 지나온 지역에 닿지 않음, 14 = 길 고르기는 되찾아야 넘어감 (예전 길 고르기 저장은 이어지지 않음), 15 = 길 고르기의 거래 침식은 새 지역에만, 거친 지역의 등장 +1이 병정에게 통째로 막히지 않음, 16 = 거대 버섯 땅에서 병정 습격과 주민 반격도 2배, 강화·공격 무효가 같은 땅을 두 번 고르지 않음, 17 = 주민의 결의가 반격할 수 있는 땅만 내밀고 안 싸울 수 있음, 18 = 길 고르기에서 침식을 지나온 지역으로 못 옮김, 19 = 길 고르기 지도가 여섯 층이고 비전투 칸이 있음 (예전 길 고르기 저장은 이어지지 않음), 20 = 길 고르기의 얼룩 한도 7, 두 번째 칸은 현실 2단계, 새 지역 경계의 침식Ⅰ 2 (19 저장은 예전 수치 그대로), 21 = 짓밟기를 토끼굴로 옮기고 비좁은 집과 현실화를 넣음 (예전 저장은 그대로), 22 = 혼란 카드·이벤트가 효과를 쓸 땅이 없으면 묻지 않고, 에너지가 모자라면 에너지를 내는 이벤트 선택지를 못 고름, 23 = 카드·선천 능력이 어느 땅에 써도 아무 일이 없으면 땅을 묻지 않음, 24 = "남는 웃음"이 혼란 카드마다 침식Ⅰ 2개를 쫓아냄, "꺼지지 않는 눈"이 꿈조각 옮기기 대신 선천 능력의 피해를 옆 땅에 번지게 함, 토끼굴은 침식을 모두 없애야 이기고 체력 +3이 없음, 새 지역에 처음부터 있던 얼룩을 없앰 (예전 저장은 그대로). 저장에 없으면 1 (예전 저장이 그대로 이어지게) */
    static final int RULES = 24;
    int rules = RULES;
    /** 캠페인 지역 id (빈 문자열 = 캠페인 아님). 판 설정은 저장된 캠페인 상태에서 다시 만든다 */
    String campaignRegion = "";
    /** 길 고르기 (메인 게임): 갈림길을 지나 토끼굴까지 한 판. 수호자와 씨앗만으로 정해진다. false 면 단판 대전이나 캠페인 판 */
    boolean route;

    /** 판 만들기 (콘솔 재생과 같은 코드: PlayRecord.build). 캠페인 판은 저장된 캠페인 상태로 */
    Game build(DataSource ds, Io io) { return PlayRecord.build(ds, io, write(), campaignSave()); }

    /** 캠페인 판이면 지금 저장된 캠페인 글 (판 설정이 여기서 나옴), 아니면 null */
    String campaignSave() { return campaignRegion.isEmpty() ? null : CampaignStore.text(); }

    String write() {
        return "teach=" + teach + "\ndifficulty=" + difficulty + "\nadv=" + advId + "\nadvLevel=" + advLevel
                + "\nscen=" + scenId + "\nregion=" + region + "\npressure=" + pressure + "\nvariant=" + variant + "\nmap=" + mapSize + "\nspirits=" + String.join(",", spiritIds) + "\nseed=" + seed + "\ncampaign=" + campaignRegion + "\nperks=" + String.join(",", perks) + "\nrules=" + rules + "\n" + (route ? "route=true\n" : "");
    }

    /** 배우기 버튼으로 여는 판: 첫 지역, 연습 난이도 */
    static GameSpec lesson(String spirit) {
        GameSpec g = new GameSpec(); g.teach = true; g.region = Setup.LESSON_REGION; g.difficulty = 0; g.spiritIds.add(spirit);
        return g;
    }

    /** 길 고르기 새 판 */
    static GameSpec route(String spirit) { GameSpec g = new GameSpec(); g.route = true; g.spiritIds.add(spirit); return g; }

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
                case "campaign": g.campaignRegion = v; break;
                case "perks": g.perks = v.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(v.split(","))); break;
                default: break;
            }
        }
        return g;
    }
}
