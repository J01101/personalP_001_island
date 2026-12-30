package island.engine;

import java.util.*;

class Land {
    final LandDef def; final int id;
    int explorers, towns, forts, natives, blight, defend;
    /** 특수 토큰: 덤불(다음 탐험 막음) 열병(다음 건설 막음) 분열(다음 약탈 때 침략자 1개 피해 0) 짐승 */
    int wilds, disease, strife, beasts;
    boolean skipBuild, skipRavage, shelter, ambush;
    /** 이번 라운드에 이 땅에서 생긴 공포 (fear_scare 이상이면 겁먹어 다음 건설 건너뜀) */
    int fearHere;
    int row, col;
    final List<Integer> adj = new ArrayList<>();
    final int[] presence;
    Land(LandDef d, int spirits) {
        def = d; id = d.id;
        explorers = d.explorers; towns = d.towns; forts = d.forts; natives = d.natives; blight = d.blight;
        wilds = d.wilds; disease = d.disease; strife = d.strife; beasts = d.beasts;
        adj.addAll(d.adj);
        presence = new int[spirits];
    }
    int invaders() { return explorers + towns + forts; }
    /** 이번 라운드에 피해를 받고 살아남은 침략자: 종류별(0 정찰대, 1 마을, 2 요새) 받은 피해 목록. 라운드 정리 때 회복한다. */
    final List<List<Integer>> hurt = Arrays.<List<Integer>>asList(new ArrayList<Integer>(), new ArrayList<Integer>(), new ArrayList<Integer>());
    /** 말이 줄어든 만큼 피해 기록을 맞춘다 (덜 다친 것부터 지움). */
    void trimHurt() {
        int[] n = {explorers, towns, forts};
        for (int i = 0; i < 3; i++) { List<Integer> h = hurt.get(i); Collections.sort(h); while (h.size() > n[i]) h.remove(0); }
    }
    /** 종류 i 의 말 중 가장 많이 다친 것의 받은 피해 (없으면 0) */
    int worstHurt(int i) { trimHurt(); int w = 0; for (int x : hurt.get(i)) w = Math.max(w, x); return w; }
    boolean hasBuilding() { return towns + forts > 0; }
    int count(String kind) {
        switch (kind) {
            case "explorer": return explorers; case "town": return towns; case "fort": return forts;
            case "native": return natives; case "beast": return beasts; case "wilds": return wilds;
            case "disease": return disease; case "strife": return strife; case "blight": return blight; default: return 0;
        }
    }
    void add(String kind, int n) {
        switch (kind) {
            case "explorer": explorers += n; break; case "town": towns += n; break;
            case "fort": forts += n; break; case "native": natives += n; break;
            case "beast": beasts += n; break; case "wilds": wilds += n; break;
            case "disease": disease += n; break; case "strife": strife += n; break;
            case "blight": blight += n; break;
            default: throw new IllegalArgumentException("알 수 없는 말 종류: " + kind);
        }
    }
}

class Spirit {
    final int idx; final SpiritDef def;
    int energyRevealed = 0, playsRevealed = 0, energy = 0;
    final List<CardDef> hand = new ArrayList<>(), discard = new ArrayList<>(), played = new ArrayList<>();
    Map<String, Integer> elems = new LinkedHashMap<>();
    /** 다른 정령이 준 이번 턴 원소, 다음 턴 추가 카드 사용, 이번 턴 느린 능력을 빠르게 */
    final Map<String, Integer> giftElems = new LinkedHashMap<>();
    int extraPlays, nextExtraPlays; boolean haste;
    /** 이번 라운드에 낸 카드가 라운드 끝에 버려지지 않고 손으로 돌아옴 (혼란 보상 회수) */
    boolean keepPlayed;
    final Set<Object> resolved = Collections.newSetFromMap(new IdentityHashMap<>());
    Spirit(int idx, SpiritDef d) { this.idx = idx; def = d; }
    int income() { return def.energyTrack.get(energyRevealed).value; }
    int plays() { return def.playsTrack.get(playsRevealed).value; }
    Map<String, Integer> trackElements() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i <= energyRevealed; i++) { String e = def.energyTrack.get(i).element; if (e != null) m.merge(e, 1, Integer::sum); }
        for (int i = 0; i <= playsRevealed; i++) { String e = def.playsTrack.get(i).element; if (e != null) m.merge(e, 1, Integer::sum); }
        return m;
    }
    void recomputeElements() {
        elems = trackElements();
        for (CardDef c : played) for (Map.Entry<String, Integer> e : c.elements.entrySet()) elems.merge(e.getKey(), e.getValue(), Integer::sum);
        for (Map.Entry<String, Integer> e : giftElems.entrySet()) elems.merge(e.getKey(), e.getValue(), Integer::sum);
    }
    boolean meets(Map<String, Integer> req) {
        for (Map.Entry<String, Integer> e : req.entrySet()) if (elems.getOrDefault(e.getKey(), 0) < e.getValue()) return false;
        return true;
    }
}

/**
 * 게임 규칙과 진행.
 * 코드·주석은 테마를 입히기 전 이름을 쓴다 (테마가 바뀌어도 코드는 그대로 두려고). 화면 이름과의 짝:
 *   정령 spirit = 수호자 / 존재 presence = 꿈조각 / 성지 sacred = 거점 / 섬 = 나라 / 해안 coastal = 경계
 *   침략자 invader = 침식 (정찰대 explorer Ⅰ, 마을 town Ⅱ, 요새 fort Ⅲ) / 원주민 native = 주민 / 황폐 blight = 얼룩 / 공포 fear, terror = 혼란
 *   탐험 explore = 등장 / 건설 build = 강화 / 약탈 ravage = 공격 / 침략자 단계 = 앨리스의 차례
 *   짐승 beast = 병정 / 덤불 wilds = 미로 / 열병 disease = 다과회 / 분열 strife = 말다툼
 */
public class Game {
    final Io io; Random rnd; final Map<String, Integer> cfg;
    final List<Land> lands = new ArrayList<>(); final Map<Integer, Land> byId = new HashMap<>();
    final List<Spirit> spirits = new ArrayList<>();
    final List<CardDef> minorDeck = new ArrayList<>(), majorDeck = new ArrayList<>();
    final List<TerrorDef> terrorDeck = new ArrayList<>(), pendingTerror = new ArrayList<>();
    /** 공포 보상 후보: {이름, 효과, 점수} (data/rewards.txt) */
    final List<String[]> rewards = new ArrayList<>();
    final List<String> invaderDeck = new ArrayList<>();
    String buildSlot, ravageSlot;
    int fear, fearCap, terrorEarned, blightPool; public int round;
    /** 황폐 카드 (원작식 2면): 건강한 섬 더미가 떨어지면 뒤집혀 병든 섬 효과 + 황폐 추가 */
    final List<BlightDef> blightCards = new ArrayList<>(); BlightDef blightCard; boolean blightFlipped;
    /** 지금 면(건강한 섬 / 병든 섬)의 황폐 더미 총량. 표시용 "황폐 (총량-남은)/총량" */
    int blightCap;
    boolean over; public boolean won; public String result = "";
    public volatile boolean tutorial; String phase = "setup";
    /** 지금 단계의 이름표 (라운드 + 단계, 성장·카드는 수호자마다 따로). 화면이 "같은 단계 안에서만 되돌리기"를 판단하는 데 쓴다 */
    public String stepKey() { return round + "/" + phase + ("growth".equals(phase) || "play".equals(phase) ? "/" + (current == null ? -1 : current.idx) : ""); }
    /** 지금 행동 중인 정령 (화면 표시용). */
    Spirit current;
    final Set<String> tutorialShown = new HashSet<>();
    int totalFearGained, invadersDestroyed;
    /** 판 전체 누계 (결과 점수용) */
    public int totalBlight, totalPresenceLost, totalNativesLost;
    /** 공포 사건을 표시할 땅 (능력을 쓴 땅). 없으면 null */
    Land fearLand;
    void ev(String type, Land l, String text) { io.event(type, l.id, -1, text); }
    String difficultyName = "";
    /** 섬 크기 small/normal/large */
    String mapSize = "normal";
    // 라운드 성과 집계
    final int[] rDestroyed = new int[3];
    int rFear, rBlight, rNativesLost, rPresenceLost, rPrevented, rTerror, rInvadersStart;
    final Set<Land> blightThreat = new HashSet<>();
    /** 이번 라운드 약탈이 이미 끝났는지 (예보 시뮬레이션이 약탈을 두 번 세지 않게) */
    boolean ravageDone;
    // 섬판, 침략자 덱 단계, 이벤트
    int boards = 1, curStage = 1;
    final List<Integer> deckStage = new ArrayList<>();
    final List<EventDef> eventDeck = new ArrayList<>(), allEvents = new ArrayList<>();
    // 적대 세력 / 시나리오 규칙
    RuleDef adversary, scenarioDef; int adversaryLevel;
    final Map<String, Integer> rules = new HashMap<>();
    /** 캠페인: 첫 수호자 시작 손에 더 넣을 카드 id */
    final List<String> extraStartCards = new ArrayList<>();
    /** 캠페인: 판 밖의 나머지 지도 {지형, 행, 열} (화면에 흐리게) */
    final List<String[]> ghosts = new ArrayList<>();
    /** 캠페인 지역 판: 이름과 시작 장면 (빈 문자열 = 캠페인 아님) */
    String regionName = "", regionScene = "";
    final List<String> setupEffects = new ArrayList<>(), roundEffects = new ArrayList<>(), escalations = new ArrayList<>();
    final List<String> ruleNotes = new ArrayList<>();
    /** 길 고르기이면 지도와 갈림길, 열린 지역 (이 판만의 상태), 아니면 null */
    Route route;
    int rule(String k) { return rules.getOrDefault(k, 0); }

    static final String[] KINDS = {"explorer", "town", "fort"};

    Game(Io io, Random rnd, Map<String, Integer> cfg) { this.io = io; this.rnd = rnd; this.cfg = cfg; }
    int c(String k) { Integer v = cfg.get(k); if (v == null) throw new IllegalStateException("settings.txt 에 '" + k + "' 값이 없습니다."); return v; }

    // ---------------------------------------------------------------- 표시용 텍스트
    static String kindName(String k) {
        switch (k) {
            case "explorer": return "침식Ⅰ"; case "town": return "침식Ⅱ"; case "fort": return "침식Ⅲ";
            case "native": return "주민"; case "invader": return "침식(침식Ⅰ/침식Ⅱ)"; case "any_invader": return "침식";
            case "beast": return "병정"; case "wilds": return "미로"; case "disease": return "다과회"; case "strife": return "말다툼"; case "blight": return "얼룩";
            default: return k;
        }
    }
    /** 손패용 짧은 대상 이름 */
    static String targetShort(String t) {
        List<String> out = new ArrayList<>();
        for (String a : t.split("/")) {
            switch (a) {
                case "any": out.add("아무 땅"); break; case "invaders": out.add("침식 땅"); break;
                case "natives": out.add("주민 땅"); break; case "blight": out.add("얼룩 땅"); break;
                case "coastal": out.add("경계"); break; case "inland": out.add("내륙"); break;
                case "building": out.add("침식Ⅱ·침식Ⅲ 땅"); break; case "noblight": out.add("얼룩 없는 땅"); break;
                case "beasts": out.add("병정 땅"); break; case "wilds": out.add("미로 땅"); break;
                case "disease": out.add("다과회 땅"); break; case "strife": out.add("말다툼 땅"); break;
                case "ravage": out.add("공격 지형"); break; case "build": out.add("강화 지형"); break;
                case "grove": out.add("성소"); break; case "nobuilding": out.add("침식Ⅱ·Ⅲ 없는 땅"); break; case "presence": out.add("내 꿈조각 땅"); break;
                case "natives&building": out.add("주민+침식Ⅱ·Ⅲ 땅"); break; case "natives&invaders": out.add("주민+침식 땅"); break;
                default: out.add(targetText(a));
            }
        }
        return String.join("/", out);
    }

    static String targetText(String t) {
        List<String> out = new ArrayList<>();
        for (String a : t.split("/")) {
            switch (a) {
                case "any": out.add("아무 땅"); break; case "invaders": out.add("침식이 있는 땅"); break;
                case "natives": out.add("주민이 있는 땅"); break; case "blight": out.add("얼룩이 있는 땅"); break;
                case "coastal": out.add("경계 땅"); break; case "inland": out.add("내륙 땅"); break;
                case "building": out.add("침식Ⅱ/침식Ⅲ이 있는 땅"); break; case "noblight": out.add("얼룩이 없는 땅"); break;
                case "beasts": out.add("병정이 있는 땅"); break; case "wilds": out.add("미로가 있는 땅"); break;
                case "disease": out.add("다과회가 있는 땅"); break; case "strife": out.add("말다툼이 있는 땅"); break;
                case "ravage": out.add("이번 공격 지형"); break; case "build": out.add("이번 강화 지형"); break;
                case "grove": out.add("성소"); break; case "nobuilding": out.add("침식Ⅱ/침식Ⅲ이 없는 땅"); break; case "presence": out.add("수호자의 꿈조각이 있는 땅"); break;
                case "natives&invaders": out.add("주민+침식 있는 땅"); break;
                case "natives&building": out.add("주민과 침식Ⅱ/침식Ⅲ이 있는 땅"); break;
                default: out.add(a.replace("&", "이면서 "));
            }
        }
        return String.join(" 또는 ", out);
    }
    /** 손패 부채꼴용 아주 짧은 효과 요약: 한 줄에 효과 하나 ("피해 2", "황폐 -1"). */
    static String briefText(String effect) {
        if (effect != null && effect.contains("|")) { // 둘 중 하나 고르기
            List<String> alts = new ArrayList<>();
            for (String a : effect.split("\\|")) alts.add(briefText(a).replace("\n", ", "));
            return String.join("\n또는 ", alts);
        }
        List<String> out = new ArrayList<>();
        if (effect == null) return "";
        for (String op : effect.split(";")) {
            String[] p = op.trim().split(":");
            String n = p.length > 1 ? p[p.length - 1] : "";
            String k = p.length > 2 ? shortKind(p[1]) : "";
            String t;
            switch (p[0]) {
                case "damage": t = "피해 " + n; break;
                case "damage_each": t = "각각 피해 " + n; break;
                case "fear": t = "혼란 " + n; break;
                case "defend": t = "방어 +" + n; break;
                case "native_strike": t = "주민 반격"; break;
                case "add_native": t = "주민 +" + n; break;
                case "remove_blight": t = "얼룩 -" + n; break;
                case "push": t = k + " 밀기 " + n; break;
                case "gather": t = k + " 끌기 " + n; break;
                case "remove": t = k + " -" + n; break;
                case "destroy": t = k + " 파괴 " + n; break;
                case "add": t = k + " +" + n; break;
                case "blight": t = "얼룩 +" + n; break;
                case "skip_build": t = "강화 막기"; break;
                case "skip_ravage": t = "공격 막기"; break;
                case "energy": case "energy_present": t = "에너지 +" + n; break;
                case "beast_strike": t = "병정 습격"; break;
                case "beast_if_none": t = "병정 없으면 +1"; break;
                case "damage_per_presence": t = "꿈조각당 피해 " + n; break;
                case "spread": t = "다른 " + p[1] + "곳 피해 " + n; break;
                case "reclaim": t = "카드 회수 " + n; break;
                case "damage_per_native": t = "주민당 피해 " + n; break;
                case "shelter": t = "주민 보호"; break;
                case "native_first": t = "주민 선제"; break;
                case "downgrade": t = "격하 " + n; break;
                case "upgrade": t = "격상 " + n; break;
                case "s_energy": t = "동료 에너지 +" + n; break;
                case "s_plays": t = "동료 카드 +" + n; break;
                case "s_haste": t = "동료 빠르게"; break;
                case "s_reclaim": t = "동료 회수 " + n; break;
                case "s_elem": t = "동료 원소"; break;
                default: t = null;
            }
            if (t != null && !out.contains(t)) out.add(t);
        }
        return String.join("\n", out);
    }
    private static String shortKind(String k) {
        switch (k) {
            case "invader": case "any_invader": return "침식";
            default: return kindName(k);
        }
    }

    /** 효과 코드를 읽기 쉬운 말로 (카드 강화 설명 등). */
    private static String unit(String kind) { return kind.equals("native") ? "명" : kind.equals("beast") ? "마리" : "개"; }
    /** beast_strike / native_strike 뒤에 붙은 배수 (거대 버섯 땅이면 2, 없으면 1) */
    private static int times(String[] op) { return op.length > 1 ? Integer.parseInt(op[1].trim()) : 1; }
    static String effectText(String effect) {
        if (effect.contains("|")) { // 둘 중 하나 고르기
            List<String> alts = new ArrayList<>();
            for (String a : effect.split("\\|")) alts.add(effectText(a));
            return String.join(" 또는 ", alts);
        }
        List<String> out = new ArrayList<>();
        for (String op : effect.split(";")) {
            String[] p = op.trim().split(":");
            String n = p.length > 1 ? p[p.length - 1] : "";
            switch (p[0]) {
                case "damage": out.add("피해 " + n); break;
                case "damage_each": out.add("모든 침식에 각각 피해 " + n); break;
                case "fear": out.add("혼란 " + n); break;
                case "defend": out.add("방어 " + n); break;
                case "native_strike": out.add("주민이 맞서 싸움(침식에 먼저 맞고, 살아남은 최대 3명이 1명당 피해 " + 2 * times(p) + ")"); break;
                case "add_native": out.add("주민 " + n); break;
                case "remove_blight": out.add("얼룩 " + n + "개 제거"); break;
                case "blight": out.add("이 땅에 얼룩 " + n); break;
                case "add_presence": out.add("내 꿈조각 " + n + "개 놓기"); break;
                case "push": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 밀어내기"); break;
                case "gather": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 끌어오기"); break;
                case "remove": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 제거"); break;
                case "destroy": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 파괴"); break;
                case "add": out.add(kindName(p[1]) + " " + n); break;
                case "skip_build": out.add("다음 강화 무효"); break;
                case "skip_ravage": out.add("다음 공격 무효"); break;
                case "energy": out.add("에너지 " + n); break;
                case "beast_strike": out.add("병정 습격(병정 1마리당 피해 " + 2 * times(p) + ")"); break;
                case "beast_if_none": out.add("병정이 없으면 병정 1"); break;
                case "damage_per_presence": out.add("이 땅의 내 꿈조각 1개당 피해 " + n); break;
                case "spread": out.add("내 꿈조각이 있는 다른 땅 " + p[1] + "곳까지 피해 " + n + "씩"); break;
                case "reclaim": out.add("버린 카드 " + n + "장 회수"); break;
                case "damage_per_native": out.add("주민 1명당 피해 " + n); break;
                case "shelter": out.add("주민 공격 피해 없음"); break;
                case "native_first": out.add("공격 전 주민이 먼저 반격"); break;
                case "downgrade": out.add("격하 " + n + "번"); break;
                case "upgrade": out.add("격상 " + n + "번"); break;
                case "energy_present": out.add("이 땅에 꿈조각이 있는 수호자 에너지 " + n); break;
                case "s_energy": out.add("대상 수호자 에너지 +" + n); break;
                case "s_plays": out.add("대상 수호자 다음 턴 카드 사용 +" + n); break;
                case "s_haste": out.add("대상 수호자 느린 능력을 빠르게"); break;
                case "s_reclaim": out.add("대상 수호자 카드 " + n + "장 회수"); break;
                case "s_elem": out.add("대상 수호자 원소 " + n.replace(",", " ")); break;
                default: out.add(op.trim());
            }
        }
        return String.join(", ", out);
    }
    static String slotText(String card) { return card == null ? "-" : card.replace("+", " 또는 "); }

    String landLine(Land l) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("[%d] %s (%s%s) 인접:%s", l.id, l.def.name, l.def.terrain, l.def.coastal ? ", 경계" : "", l.adj));
        sb.append("\n      ");
        List<String> parts = new ArrayList<>();
        if (l.explorers > 0) parts.add("침식Ⅰ " + l.explorers);
        if (l.towns > 0) parts.add("침식Ⅱ " + l.towns);
        if (l.forts > 0) parts.add("침식Ⅲ " + l.forts);
        if (l.natives > 0) parts.add("주민 " + l.natives);
        if (l.blight > 0) parts.add("얼룩 " + l.blight);
        if (l.wilds > 0) parts.add("미로 " + l.wilds); if (l.disease > 0) parts.add("다과회 " + l.disease);
        if (l.strife > 0) parts.add("말다툼 " + l.strife); if (l.beasts > 0) parts.add("병정 " + l.beasts);
        if (isGrove(l)) parts.add("성소");
        for (Spirit s : spirits) if (l.presence[s.idx] > 0) parts.add(s.def.name + " 꿈조각 " + l.presence[s.idx] + (l.presence[s.idx] >= c("sacred_at") ? "(거점)" : ""));
        l.trimHurt();
        for (int i = 2; i >= 0; i--) for (int w : l.hurt.get(i)) parts.add("다친 " + kindName(KINDS[i]) + "(피해 " + w + ")");
        if (l.defend > 0) parts.add("방어 " + l.defend);
        if (sacredGuard(l) > 0) parts.add("거점 방어 " + sacredGuard(l));
        if (l.skipBuild) parts.add("강화 무효");
        if (l.skipRavage) parts.add("공격 무효");
        sb.append(parts.isEmpty() ? "(비어 있음)" : String.join(" | ", parts));
        return sb.toString();
    }

    /** 판 요약용 라운드 기록 (규칙에는 영향 없음): 라운드마다 수호자별 "수입/사용 횟수/낸 카드/남은 에너지/가진 카드", 얼룩 여유, 판 위 침식 수 */
    public final List<String> roundLog = new ArrayList<>();
    /** 처음 대형 능력을 얻은 라운드 (0 = 없음) */
    public int firstMajorRound;
    void recordRound() {
        if (roundLog.size() >= round) return;
        List<String> sp = new ArrayList<>();
        for (Spirit s : spirits) sp.add(s.income() + "/" + s.plays() + "/" + s.played.size() + "/" + s.energy + "/" + (s.hand.size() + s.discard.size() + s.played.size()));
        int inv = 0; for (Land l : lands) inv += l.invaders();
        roundLog.add(round + ":" + String.join(",", sp) + ":" + blightPool + ":" + inv);
    }

    void startRoundStats() {
        for (Land l : lands) l.fearHere = 0;
        Arrays.fill(rDestroyed, 0); rFear = rBlight = rNativesLost = rPresenceLost = rPrevented = rTerror = 0;
        rInvadersStart = winGoalLeft(1); // 라운드 결과의 "침식 a → b"는 양쪽 다 같은 범위로 센다
        markThreats(false);
    }
    /** 공격 전: 그대로 두면 얼룩이 생길 땅을 적어 둔다 ("막음" 세기). second = 한 라운드의 두 번째 공격 (이미 쓴 카드의 방어·공격 무효도 막은 것으로 셈) */
    private void markThreats(boolean second) {
        blightThreat.clear(); ravaged.clear(); ravageDone = false;
        for (Land l : lands) if (hits(l) && l.invaders() > 0 && (second || !l.skipRavage)
                && ravageDamage(l, 0) - sacredGuard(l) >= c("blight_damage")) blightThreat.add(l);
    }
    /** 없앤 침식 수 (파괴·제거 모두). 라운드 결과의 "처치"와 판 전체 합계에 함께 쓴다 */
    void countKill(String kind) {
        invadersDestroyed++;
        for (int i = 0; i < 3; i++) if (KINDS[i].equals(kind)) rDestroyed[i]++;
    }

    void roundSummary() {
        // 한 줄에 하나, 짧게 (2026-12-17 "구구절절 설명 줄이기")
        int inv = winGoalLeft(1); // 남은 침식 전체
        StringBuilder sb = new StringBuilder();
        sb.append("\n######## 라운드 ").append(round).append(" 결과 ########\n");
        int killed = rDestroyed[0] + rDestroyed[1] + rDestroyed[2];
        List<String> kp = new ArrayList<>();
        for (int i = 0; i < 3; i++) if (rDestroyed[i] > 0) kp.add(kindName(KINDS[i]) + " " + rDestroyed[i]);
        sb.append("  처치 ").append(killed).append(kp.isEmpty() ? "" : " (" + String.join(", ", kp) + ")").append("\n");
        sb.append("  침식 ").append(rInvadersStart).append(" → ").append(inv).append("\n");
        sb.append("  얼룩 +").append(rBlight).append(rPrevented > 0 ? " (막음 " + rPrevented + ")" : "").append(" · 얼룩 ").append(blightCap - blightPool).append("/").append(blightCap).append("\n");
        if (rNativesLost + rPresenceLost > 0) {
            List<String> lp = new ArrayList<>();
            if (rNativesLost > 0) lp.add("주민 " + rNativesLost); if (rPresenceLost > 0) lp.add("꿈조각 " + rPresenceLost);
            sb.append("  잃음: ").append(String.join(", ", lp)).append("\n");
        }
        sb.append("  혼란 +").append(rFear).append(rTerror > 0 ? " · 혼란 카드 " + rTerror + "장!" : "").append(" · 다음 카드까지 ").append(fearCap - fear).append("\n");
        String goal = winGoalName(); int remain = winGoalLeft();
        boolean mid = route != null && !route.atCenter(), done = mid && remain == 0;
        if (done) sb.append("  ").append(route.front().name).append(" 되찾음\n");
        else sb.append(mid ? "  되찾기까지: " : "  승리까지: ").append(goal).append(" ").append(remain).append("개 (혼란 단계 ").append(terrorLevel()).append(")\n");
        int roundsLeft = invaderDeck.size() + 1; // 덱이 0이어도 다음 등장 차례까지 한 라운드가 더 있음
        if (holdRounds > 0) sb.append("  ").append(roundsLeft).append("라운드 더 버티면 승리\n");
        else if (!done && route == null) sb.append("  남은 라운드 약 ").append(roundsLeft).append("\n");
        sb.append("##################################");
        io.println(sb.toString());
        List<String> line = new ArrayList<>();
        line.add("침식 " + (rInvadersStart == inv ? inv + "개 그대로" : rInvadersStart + " → " + inv));
        if (rBlight > 0) line.add("얼룩 +" + rBlight);
        if (rFear > 0) line.add("혼란 +" + rFear);
        if (done) phaseFx(true, route.front().name + " 되찾음!", String.join(" · ", line)); else lastRound = String.join(" · ", line);
        io.pauseStep(ROUND_RESULT);
    }
    /** 덱 끝까지 버티면 이기는 판(win_deck_out)에서 버텨야 하는 라운드. 0 = 그런 규칙 없음 */
    int holdRounds;
    /** 라운드 결과 멈춤의 이름. 화면판은 멈추지 않고, 다음 라운드 배너에 한 줄로 보여 준다 */
    public static final String ROUND_RESULT = "라운드 결과", LAST_ROUND = "지난 라운드: ";
    private String lastRound = "";
    /** 화면에 보이는 라운드 수. 길 고르기는 지역마다 1부터 (위 막대, 지역 룰의 홀수·짝수 라운드와 같은 수) */
    int roundShown;
    void showBoard() {
        io.println("");
        if (io.visual()) { io.println("===== 라운드 " + round + (route == null ? "" : " · 이 지역 " + route.roundIn(round) + "라운드") + " ====="); if (inRule(Route.MUSHROOM)) io.println("거대 버섯: [" + route.mushroom + "] " + byId.get(route.mushroom).def.name); return; }
        io.println("=============== 라운드 " + round + " ===============");
        io.println(String.format("혼란 %d/%d | 혼란 단계 %d (획득한 혼란카드 %d, 남은 %d) | 얼룩 더미 %d",
                fear, fearCap, terrorLevel(), terrorEarned, terrorDeck.size(), blightPool));
        io.println(String.format("현실 트랙 - 공격: %s | 강화: %s | 다음 등장 단계 %s (남은 카드 %d)",
                slotText(ravageSlot), slotText(buildSlot), invaderDeck.isEmpty() ? "-" : nextStage(), invaderDeck.size()));
        io.println("승리 조건(현재): " + winText() + (holdRounds > 0 ? " / " + holdRounds + "라운드까지 버텨도 승리" : ""));
        if (adversary != null || scenarioDef != null)
            io.println("적대 세력: " + (adversary != null ? adversary.name + " " + adversaryLevel + "단계" : "없음") + " | 시나리오: " + (scenarioDef != null ? scenarioDef.name : "없음")
                    + (lossText().isEmpty() ? "" : " | 특수 패배: " + lossText()));
        if (!io.drawsMap()) io.println(renderMap(Collections.<Integer>emptySet()));
        io.println(forecast());
    }
    String nextStage() { return deckStage.isEmpty() ? "-" : String.valueOf(deckStage.get(0)); }

    /** 적대 세력(단계 포함) 또는 시나리오 규칙을 등록. cfg 증감은 Main 에서 미리 적용된다. */
    void addRules(RuleDef r, int level) {
        if (r.kind.equals("adversary")) { adversary = r; adversaryLevel = level; if (r.escalation != null) escalations.add(r.escalation); }
        else if (!r.kind.equals("variant") && !r.kind.equals("campaign")) scenarioDef = r; // 판 변주·캠페인 강화·침식 수위는 규칙만 붙임
        for (int i : r.active(level)) {
            String sp = r.spec.get(i); int c = sp.indexOf(':');
            String type = sp.substring(0, c), rest = sp.substring(c + 1);
            switch (type) {
                case "cfg": break;
                case "setup": setupEffects.add(rest); break;
                case "round": roundEffects.add(rest); break;
                case "escalation": escalations.add(rest); break;
                case "rule": case "loss": { String[] p = rest.split(":"); rules.put((type.equals("loss") ? "loss_" : "") + p[0], Integer.parseInt(p[1])); break; }
                default: throw new IllegalStateException(r.name + ": 알 수 없는 규칙 종류 " + type);
            }
            ruleNotes.add((r.kind.equals("adversary") ? r.name + " " + r.lv.get(i) + "단계: " : r.name + ": ") + r.text.get(i));
        }
    }

    // ---------------------------------------------------------------- 설정
    void setup(List<LandDef> map, List<int[]> links, List<SpiritDef> chosen, List<CardDef> allCards, List<TerrorDef> terrors, List<StageDef> stages, List<EventDef> events) {
        // 정령 1명당 섬판 1장. 섬판이 모자라면 있는 만큼만 사용
        TreeSet<Integer> avail = new TreeSet<>(); for (LandDef d : map) avail.add(d.board);
        List<Integer> used = new ArrayList<>();
        for (int b : avail) if (used.size() < Math.max(1, chosen.size())) used.add(b);
        boards = used.size();
        int rowOff = 0;
        Map<Integer, LandDef> mixed = c("random_setup") > 0 && c("fixed_map") == 0 ? mixTerrains(map, used) : new HashMap<>();
        for (int b : used) {
            int h = 0;
            for (LandDef d0 : map) if (d0.board == b) {
                LandDef d = mixed.getOrDefault(d0.id, d0);
                Land l = new Land(d, chosen.size()); l.row = d.row < 0 ? -1 : d.row + rowOff; l.col = d.col;
                lands.add(l); byId.put(l.id, l); h = Math.max(h, d.row + 1);
            }
            rowOff += h;
        }
        for (int[] k : links) if (byId.containsKey(k[0]) && byId.containsKey(k[1])) {
            Land a = byId.get(k[0]), b = byId.get(k[1]);
            if (!a.adj.contains(b.id)) a.adj.add(b.id);
            if (!b.adj.contains(a.id)) b.adj.add(a.id);
        }
        if (route != null) for (Land l : lands) trimAdj(l);
        for (Land l : lands) for (int a : l.adj) if (!byId.containsKey(a)) throw new IllegalStateException("땅 " + l.id + "의 인접 땅 " + a + " 이 없습니다.");
        Map<String, CardDef> cards = new HashMap<>();
        for (CardDef cd : allCards) cards.put(cd.id, cd);
        for (int i = 0; i < chosen.size(); i++) {
            Spirit s = new Spirit(i, chosen.get(i));
            for (String id : basicHand(s.def, cards)) {
                CardDef cd = cards.get(id);
                if (cd == null) throw new IllegalStateException(s.def.name + " 의 시작 카드 '" + id + "' 가 cards.txt 에 없습니다.");
                s.hand.add(cd); basicCards.add(id);
            }
            if (i == 0) for (String id : extraStartCards) { CardDef cd = cards.get(id); if (cd != null) s.hand.add(cd); } // 캠페인: 가져간 카드
            spirits.add(s);
            int myBoard = used.get(Math.min(i, used.size() - 1));
            for (String st : s.def.start) {
                Land best = null;
                for (Land l : lands) if (l.def.board == myBoard && matchesCard(l, st)) best = l;
                if (best == null) for (Land l : lands) if (matchesCard(l, st)) best = l;
                if (best == null) best = lands.get(lands.size() - 1);
                best.presence[i]++;
            }
            s.energy = c("start_energy");
        }
        if (c("random_setup") > 0) for (int b : used) randomizeStart(b);
        for (CardDef cd : allCards) {
            if (extraStartCards.contains(cd.id) || basicCards.contains(cd.id)) continue; // 이미 시작 손에 있는 카드는 덱에 넣지 않음
            if (cd.type.equals("minor")) minorDeck.add(cd); else if (cd.type.equals("major")) majorDeck.add(cd);
        }
        Collections.shuffle(minorDeck, rnd); Collections.shuffle(majorDeck, rnd);
        List<TerrorDef> t = new ArrayList<>(terrors); Collections.shuffle(t, rnd);
        for (int i = 0; i < Math.min(c("terror_cards"), t.size()); i++) terrorDeck.add(t.get(i));
        stages.sort(Comparator.comparingInt(s -> s.stage));
        for (StageDef st : stages) {
            List<String> pool = new ArrayList<>(st.cards); if (st.shuffle) Collections.shuffle(pool, rnd);
            int skip = st.stage == 1 ? Math.min(rule("deck_short"), Math.max(0, st.draw - 1)) : 0;
            for (int i = skip; i < Math.min(st.draw, pool.size()); i++) { invaderDeck.add(pool.get(i)); deckStage.add(st.stage); }
        }
        allEvents.addAll(events);
        if (c("events") > 0) { eventDeck.addAll(events); Collections.shuffle(eventDeck, rnd); }
        fearCap = Math.max(1, cfg.getOrDefault("fear_base", 0) + c("fear_per_spirit") * spirits.size());
        blightPool = c("blight_healthy_base") + c("blight_healthy_per_spirit") * spirits.size(); blightCap = blightPool;
        if (route != null) routeSetup(terrors, stages);
        if (!blightCards.isEmpty()) blightCard = blightCards.get(rnd.nextInt(blightCards.size()));
    }

    /** 건강한 섬 더미가 다 떨어지면 황폐 카드를 뒤집는다. */
    void flipBlight() {
        if (blightFlipped || blightCard == null) return;
        blightFlipped = true;
        int add = blightCard.perSpirit * spirits.size();
        blightPool += add; blightCap = blightPool;
        io.println("\n!! 얼룩 카드 뒤집힘: [" + blightCard.name + "] " + blightCard.text + " (얼룩 더미 +" + add + ")");
        io.tip("blight_flip", "바랜 나라", Tips.BLIGHT_FLIP);
        io.event("blight_flip", -1, -1, blightCard.name + "|1|" + blightCard.name);
        io.pauseStep("얼룩 카드가 뒤집혔어요: 바랜 나라");
        if (!blightCard.flip.isEmpty()) apply(blightCard.flip, null, null);
    }
    /** 뒤집힌 황폐 카드의 매 침략자 단계 효과 */
    void blightRoundEffect() {
        if (!blightFlipped || !"lose_presence".equals(blightCard.round)) return;
        io.println("\n-- 바랜 나라 [" + blightCard.name + "]: 수호자마다 꿈조각 1개가 시듭니다.");
        for (Spirit s : spirits) {
            List<Land> cand = new ArrayList<>(); for (Land x : lands) if (x.presence[s.idx] > 0) cand.add(x);
            if (cand.isEmpty()) continue;
            final Spirit sp = s;
            Land x = pickLand(cand, s.def.name + ": 시들 꿈조각을 고르세요:", y -> y.presence[sp.idx] * 2 - y.invaders() - (isGrove(y) ? 5 : 0));
            if (x == null) x = cand.get(0);
            x.presence[s.idx]--; rPresenceLost++; totalPresenceLost++;
            io.println("  [" + x.id + "] " + s.def.name + "의 꿈조각 1개가 시듦");
            loss("presence", x, false); ev("presence_lost", x, s.def.name.split(" ")[0] + " 꿈조각 시듦");
            int total = 0; for (Land y : lands) total += y.presence[s.idx];
            if (total == 0) { end(false, s.def.name + "의 꿈조각이 나라에서 모두 사라졌어요."); return; }
        }
    }
    /** 공개된 트랙 칸 중 '회수' 칸이 있으면 true */
    boolean trackReclaim(Spirit s) {
        for (int i = 0; i <= s.energyRevealed; i++) if (s.def.energyTrack.get(i).reclaim) return true;
        for (int i = 0; i <= s.playsRevealed; i++) if (s.def.playsTrack.get(i).reclaim) return true;
        return false;
    }
    /** 규칙 24 전의 "꺼지지 않는 눈": 얼룩으로 부서질 꿈조각이 옆 땅으로 옮겨붙음 */
    boolean relights(Spirit s) { return !newSpecials && special(s, "relight"); }
    boolean special(Spirit s, String key) { return key.equals(s.def.special); }
    /** 그 땅에 고유 규칙 key 를 가진 정령의 존재가 있으면 그 정령 */
    Spirit specialHere(Land l, String key) { for (Spirit s : spirits) if (special(s, key) && l.presence[s.idx] > 0) return s; return null; }
    /** 이번 성장 때 받을 수입 (병든 섬 '수입 -1' 반영) */
    int incomeNow(Spirit s) {
        int v = s.income();
        if (blightFlipped && "income_minus".equals(blightCard.round)) v = Math.max(0, v - 1);
        return v;
    }

    /**
     * 판마다 다른 섬: 섬판 안에서 땅의 (이름, 지형)을 섞는다. 해안은 해안끼리, 내륙은 내륙끼리 (이름이 해변·포구인 땅이 내륙으로 가지 않게).
     * 지형 수는 그대로라 침략자 카드·정령 시작 위치는 똑같이 작동. 같은 지형이 붙는 쌍이 가장 적은 배치를 고른다.
     */
    Map<Integer, LandDef> mixTerrains(List<LandDef> map, List<Integer> boardsUsed) {
        Map<Integer, LandDef> out = new HashMap<>();
        for (int b : boardsUsed) {
            List<LandDef> bl = new ArrayList<>(); for (LandDef d : map) if (d.board == b) bl.add(d);
            Map<Integer, LandDef> best = null; int bestBad = Integer.MAX_VALUE;
            for (int attempt = 0; attempt < 40; attempt++) {
                Map<Integer, LandDef> m = new HashMap<>();
                for (int coast = 0; coast < 2; coast++) {
                    List<LandDef> g = new ArrayList<>(); for (LandDef d : bl) if (d.coastal == (coast == 1)) g.add(d);
                    List<LandDef> src = new ArrayList<>(g); Collections.shuffle(src, rnd);
                    for (int i = 0; i < g.size(); i++) { LandDef c = g.get(i).copy(); c.name = src.get(i).name; c.terrain = src.get(i).terrain; m.put(c.id, c); }
                }
                int bad = 0;
                for (LandDef d : m.values()) for (int a : d.adj) { LandDef o = m.get(a); if (o != null && o.terrain.equals(d.terrain)) bad++; }
                if (bad < bestBad) { bestBad = bad; best = m; }
                if (bad == 0) break;
            }
            if (best != null) out.putAll(best);
        }
        return out;
    }

    /**
     * 시작 말 자리 섞기 (보정된 랜덤). 섬판별 총량은 그대로.
     *  - 정령 존재가 있는 땅에는 침략자를 두지 않음
     *  - 마을·요새는 서로 다른 땅, 그중 하나 이상은 해안
     *  - 정령 존재가 있는 땅과 그 옆에는 마을·요새가 1개까지 (시작부터 몰리지 않게)
     *  - 원주민·토큰(짐승·덤불·열병·분열)·황폐는 땅별 개수를 섬판 안에서 섞음
     */
    void randomizeStart(int board) {
        List<Land> bl = new ArrayList<>(); for (Land l : lands) if (l.def.board == board) bl.add(l);
        if (bl.size() < 3) return;
        int forts = 0, towns = 0, explorers = 0;
        for (Land l : bl) { forts += l.forts; towns += l.towns; explorers += l.explorers; }
        Set<Integer> near = new HashSet<>();
        List<Land> free = new ArrayList<>();
        for (Land l : bl) {
            boolean pres = false; for (int p : l.presence) if (p > 0) pres = true;
            if (pres) { near.add(l.id); near.addAll(l.adj); } else free.add(l);
        }
        boolean pack = route != null && !free.isEmpty(); // 길 고르기의 깊은 지역은 땅보다 침식Ⅱ·Ⅲ이 많을 수 있어 한 땅에 둘도 둔다
        if (free.size() < forts + towns && !pack) return;
        for (int attempt = 0; attempt < 300; attempt++) {
            for (Land l : bl) { l.forts = 0; l.towns = 0; l.explorers = 0; }
            Collections.shuffle(free, rnd);
            int k = 0, nearB = 0; boolean coast = forts + towns == 0;
            for (int i = 0; i < forts; i++, k++) { Land l = free.get(k % free.size()); l.forts++; if (near.contains(l.id)) nearB++; if (l.def.coastal) coast = true; }
            for (int i = 0; i < towns; i++, k++) { Land l = free.get(k % free.size()); l.towns++; if (near.contains(l.id)) nearB++; if (l.def.coastal) coast = true; }
            for (int i = 0; i < explorers; i++) free.get(rnd.nextInt(free.size())).explorers++;
            if (coast && nearB <= 1) break;
        }
        shuffleCounts(bl, "native"); shuffleCounts(bl, "beast"); shuffleCounts(bl, "wilds");
        shuffleCounts(bl, "disease"); shuffleCounts(bl, "strife"); shuffleCounts(bl, "blight");
    }
    private void shuffleCounts(List<Land> bl, String kind) {
        List<Integer> v = new ArrayList<>();
        for (Land l : bl) v.add(l.count(kind));
        boolean any = false; for (int x : v) if (x > 0) any = true;
        if (!any) return;
        Collections.shuffle(v, rnd);
        for (int i = 0; i < bl.size(); i++) { Land l = bl.get(i); l.add(kind, v.get(i) - l.count(kind)); }
    }
    /** 시작 카드 교체를 하는 판인지. 이 규칙 전에 저장한 판은 질문이 달라지면 이어지지 않으므로 false */
    boolean startSwap = true;
    /** 시작 카드를 받지 않을 수 있고, 뺄 후보에 받은 카드가 없는 판인지. 이 규칙 전에 저장한 판은 받은 카드를 도로 빼는 방식 */
    boolean startSkip = true;
    /** 규칙 24의 고유 규칙: "남는 웃음"은 혼란 카드마다 침식Ⅰ을 쫓아내고, "꺼지지 않는 눈"은 꿈조각 옮기기 대신 선천 능력의 피해가 옆 땅에 번짐 */
    boolean newSpecials = true;
    /** 혼란 보상 회수가 이번 라운드에 낸 카드까지 돌려줌 (예전 저장은 버린 카드만) */
    boolean reclaimPlayed = true;
    /** 시작할 때 받은 카드 id (이번 판에서만 씀: 캠페인 '카드 가져가기' 후보가 아님) */
    private final Set<String> startGained = new HashSet<>();
    /** 피해 나누기 추천이 "한 땅에 침식Ⅱ·Ⅲ n개면 패배" 규칙을 봄 (예전 저장 게임은 false) */
    boolean stackSplit = true;
    /** 이 판의 기본 카드 id (모든 수호자) */
    private final Set<String> basicCards = new HashSet<>();
    /**
     * 수호자의 기본 카드: 대표 카드는 늘 있고, start_random 장은 후보에서 무작위로 뽑는다. 0 이면 정해진 카드 그대로.
     * 잠긴 카드, 캠페인에서 가져온 카드, 다른 수호자가 이미 뽑은 카드는 뽑지 않는다.
     */
    private List<String> basicHand(SpiritDef d, Map<String, CardDef> cards) {
        int n = c("start_random");
        if (n <= 0 || d.cardPool.isEmpty()) return d.startCards;
        List<String> hand = new ArrayList<>(d.fixedCards), pool = new ArrayList<>();
        for (String id : d.cardPool) if (cards.containsKey(id) && !extraStartCards.contains(id) && !basicCards.contains(id)) pool.add(id);
        Collections.shuffle(pool, rnd);
        hand.addAll(pool.subList(0, Math.min(n, pool.size())));
        return hand;
    }
    /**
     * 시작 카드 교체: 수호자마다 소형 능력 start_pick 장 중 1장을 받고, 기본 카드 1장을 뺀다 (손패 수는 그대로).
     * 받지 않으면 원래 손패로 시작한다. 캠페인에서 가져온 카드는 빼지 않는다.
     */
    void startPick() {
        for (Spirit s : spirits) {
            int n = Math.min(c("start_pick"), minorDeck.size());
            if (n == 0) return;
            current = s;
            String who = spirits.size() > 1 ? s.def.name + " · " : "";
            CardDef pick = pickNew(s, drawFor(s, minorDeck, n), minorDeck, who + "시작 카드 바꾸기 1/2 · 받을 카드를 고르세요:", startSkip ? "안 바꾸기" : null);
            if (pick == null) { io.println(s.def.name + ": 시작 카드를 받지 않음"); continue; }
            startGained.add(pick.id);
            io.println(s.def.name + ": " + pick.name + " 받음");
            List<CardDef> out = new ArrayList<>(); if (!startSkip) out.add(pick);
            for (CardDef cd : s.hand) if (cd != pick && basicCards.contains(cd.id)) out.add(cd);
            List<String> names = new ArrayList<>(); double[] sc = new double[out.size()]; String[] why = new String[out.size()];
            for (int i = 0; i < out.size(); i++) {
                String[] w = new String[1];
                names.add(out.get(i).describe()); sc[i] = -pickScore(s, out.get(i), w); why[i] = "가장 덜 쓰일 카드";
            }
            if (startSkip) { double low = Double.MAX_VALUE; for (double v : sc) low = Math.min(low, v); for (int i = 0; i < sc.length; i++) sc[i] += 1 - low; } // 추천과 봇은 점수가 0 이하면 건너뛰므로 순서만 두고 올린다
            int k = chooseCard(who + (startSkip ? "시작 카드 바꾸기 2/2 · 대신 뺄 카드를 고르세요:" : "시작 카드 2/2 · 뺄 카드 (새 카드를 빼면 그대로):"), out, names, sc, why, startSkip ? "안 바꾸기" : null);
            CardDef drop = k < 0 ? pick : out.get(k); // 여기서도 그만두면 받은 카드를 돌려놓는다
            s.hand.remove(drop);
            if (drop == pick) { minorDeck.add(drop); if (k < 0) { startGained.remove(pick.id); io.println(s.def.name + ": 시작 카드를 받지 않음"); continue; } }
            io.println(s.def.name + ": " + drop.name + " 뺌");
        }
    }

    // ---------------------------------------------------------------- 진행
    /** 화면 표시용 상태 복사본. 반드시 게임 스레드에서 호출 (ask/println 안에서). */
    public Snapshot snapshot() { return Snapshot.of(this); }

    /** 판이 끝난 뒤 점수·업적 계산용 요약 */
    public static final class Summary {
        public boolean won, fearVictory;
        /** 이번 판에 얻은 카드 id (첫 수호자) */
        public final List<String> gainedCards = new ArrayList<>();
        public int rounds, deckLeft, blightAdded, presenceLost, nativesLost, invadersDestroyed, fearGained, terrorCards, players;
        public String result;
        /** 결과 이유 아래에 붙는 짧은 장면 (길 고르기만, 없으면 빈 글). result 는 기록을 다시 둘 때 견주므로 따로 둔다 */
        public String scene = "";
        /** 길 고르기: 되찾은 지역, 지나온 거친 지역, 유산 수 (다른 판은 0) */
        public int regions, harsh, legacies;
        /** 마지막 라운드에 잃은 것 (패배 원인 보여 주기): {종류 blight/presence, 땅 이름, 단계, 번짐 "1"/""} */
        public final List<String[]> lastRound = new ArrayList<>();
        /** 끝났을 때 땅에 남은 침식 Ⅰ, Ⅱ, Ⅲ 수 */
        public int[] left = new int[3];
    }
    /** 이번 라운드에 생긴 얼룩과 잃은 꿈조각 (lossRound 가 바뀌면 비움). 규칙에는 쓰지 않는다 */
    private final List<String[]> losses = new ArrayList<>(); private int lossRound = -1;
    private void loss(String kind, Land l, boolean spread) {
        if (lossRound != round) { losses.clear(); lossRound = round; }
        losses.add(new String[]{kind, l.def.name, phase, spread ? "1" : ""});
    }
    public Summary summary() {
        Summary m = new Summary();
        m.won = won; m.result = result; if (route != null) m.scene = won ? route.winScene : route.loseScene;
        if (lossRound == round) m.lastRound.addAll(losses);
        for (Land l : lands) { m.left[0] += l.explorers; m.left[1] += l.towns; m.left[2] += l.forts; }
        m.fearVictory = won && terrorDeck.isEmpty() && route == null;
        m.rounds = round; m.deckLeft = invaderDeck.size(); m.blightAdded = totalBlight;
        m.presenceLost = totalPresenceLost; m.nativesLost = totalNativesLost; m.invadersDestroyed = invadersDestroyed;
        m.fearGained = totalFearGained; m.terrorCards = terrorEarned; m.players = spirits.size();
        if (route != null) { m.regions = regionCount() - (won || route.cleared ? 0 : 1); m.harsh = harshCount(); m.legacies = legacyCount(); }
        if (!spirits.isEmpty()) { // 이번 판 도중에 얻은 카드 (첫 수호자, 기본 카드와 시작할 때 받은 카드 제외)
            Spirit s = spirits.get(0); List<CardDef> all = new ArrayList<>(s.hand); all.addAll(s.discard); all.addAll(s.played);
            for (CardDef cd : all) if (!basicCards.contains(cd.id) && !extraStartCards.contains(cd.id) && !startGained.contains(cd.id) && !m.gainedCards.contains(cd.id)) m.gainedCards.add(cd.id);
        }
        return m;
    }

    public List<String> spiritNames() { List<String> n = new ArrayList<>(); for (Spirit s : spirits) n.add(s.def.name); return n; }

    // ---------------------------------------------------------------- 봇(시뮬레이션)용
    /** 봇이 미래를 미리 보지 않도록, 플레이어가 모르는 순서(침략자 덱 단계 안, 이벤트·공포·능력 덱)를 다시 섞는다. */
    public void scrambleHidden(Random r) {
        Map<Integer, List<Integer>> byStage = new HashMap<>();
        for (int i = 0; i < deckStage.size(); i++) byStage.computeIfAbsent(deckStage.get(i), k -> new ArrayList<>()).add(i);
        for (List<Integer> idx : byStage.values()) {
            List<String> cards = new ArrayList<>(); for (int i : idx) cards.add(invaderDeck.get(i));
            Collections.shuffle(cards, r);
            for (int k = 0; k < idx.size(); k++) invaderDeck.set(idx.get(k), cards.get(k));
        }
        Collections.shuffle(eventDeck, r); Collections.shuffle(terrorDeck, r);
        Collections.shuffle(minorDeck, r); Collections.shuffle(majorDeck, r);
        rnd = Dice.of(r.nextLong()); // 앞으로의 무작위(보상 선택지 등)도 실제 판과 다르게
    }
    public boolean isOver() { return over; }
    /** 봇 평가: 지금 판이 얼마나 좋은지 (높을수록 좋음). 시뮬레이션 끝에서 비교용. */
    public double botEval() {
        if (over && (route == null || !won)) return won ? 1000 - round * 5 : -1000 + round * 10;
        if (route != null) return routeEval();
        double v = 0;
        int e = 0, t = 0, f = 0, natives = 0;
        for (Land l : lands) { e += l.explorers; t += l.towns; f += l.forts; natives += l.natives; }
        v -= e * 1.0 + t * 2.5 + f * 4.0;
        int used = blightCap - blightPool;
        v -= used * 4 + (blightFlipped ? 12 : 0) + (blightPool <= 2 ? (3 - blightPool) * 8 : 0);
        v += terrorEarned * 5 + 5.0 * fear / Math.max(1, fearCap);
        v -= winGoalLeft() * 1.5;
        v += natives * 0.4;
        for (Spirit s : spirits) {
            int pres = 0; for (Land l : lands) pres += l.presence[s.idx];
            v += pres * 1.5 + s.income() * 1.5 + s.plays() * 2.5 + (s.hand.size() + s.discard.size() + s.played.size()) * 0.6 + s.energy * 0.15;
            if (pres == 0) v -= 200;
        }
        if (invaderDeck.size() <= 1) v -= 10;
        return v;
    }

    /** 봇 평가 (길 고르기): 지역이 끝나도 남는 것(얼룩 여유, 성장)이 가장 중요하다 */
    private double routeEval() {
        double v = blightPool * 5 + (blightPool <= 2 ? (blightPool - 3) * 8 : 0);
        Spirit s = spirits.get(0); int pres = 0; for (Land l : lands) pres += l.presence[s.idx];
        boolean last = route.atCenter(); double chaos = terrorEarned * 4 + 4.0 * fear / Math.max(1, fearCap);
        double grow = 0;
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard, s.played)) for (CardDef c : l) grow += 0.6 + c.cost * 0.15;
        grow += s.income() * 1.5 + s.plays() * 2.5 + (last ? 0 : chaos);
        grow += 4 * route.legacies.size() + 30 * (route.here().layer + 1); // 나아가는 값 (새 지역의 침식보다 커야 머물러 있지 않음). 비전투 칸도 한 걸음이라 전투 칸으로 치우치지 않는다
        if (over) return v + grow + 60;
        for (Land l : lands) v -= frozen(l) ? 0.3 * l.invaders() : l.explorers + l.towns * 2.5 + l.forts * 4.0;
        v += pres * 1.5 + s.energy * 0.1 * 6 + (last ? chaos : 0);
        if (pres <= 1) v -= 15;
        return v + grow;
    }

    public void run() {
        io.game = this;
        io.help = this::helpText;
        io.map = () -> renderMap(Collections.<Integer>emptySet()) + "\n" + forecast();
        tut("intro", Tutorial.INTRO);
        if (!regionName.isEmpty()) {
            // 캠페인: 장면 몇 줄("> ") → 큰 머리줄("## ") + 구분선 → 규칙
            // 화면판의 "게임 시작" 창에 그대로 나옴 (NoticePopup: "> " 장면, "## " 큰 머리줄 + 구분선)
            StringBuilder intro = new StringBuilder();
            for (String line : regionScene.split("\\|")) if (!line.trim().isEmpty()) intro.append("> ").append(line.trim()).append('\n');
            intro.append("## ").append(regionName).append(route != null ? " - 1/" + route.steps() + "번째 칸\n" : " - 특수 룰\n");
            if (ruleNotes.isEmpty()) intro.append("· 특별한 규칙 없음\n");
            for (String n : ruleNotes) intro.append("· ").append(n.startsWith(regionName + ": ") ? n.substring(regionName.length() + 2) : n).append('\n');
            if (!escalations.isEmpty() && adversary != null) intro.append("· 현실 확대 (2단계 현실 카드가 뒤집힐 때마다): ").append(adversary.escalationText).append('\n');
            String text = intro.toString().trim();
            io.println("\n" + text);
        } else if (!ruleNotes.isEmpty()) {
            io.println("\n-- 이번 판 특별 규칙 --");
            for (String n : ruleNotes) io.println("  * " + n);
            if (!escalations.isEmpty() && adversary != null) io.println("  * 현실 확대 (2단계 현실 카드가 뒤집힐 때마다): " + adversary.escalationText);
        }
        for (String e : setupEffects) apply(e, spirits.isEmpty() ? null : spirits.get(0), null);
        io.println("\n게임 시작! 침식이 나라에 처음 스며들어요.");
        if (!mapSize.equals("normal")) io.println(Setup.mapSizeName(mapSize) + ": 지도판마다 " + (mapSize.equals("small") ? 6 : 11) + "칸");
        io.tip("win", "어떻게 이기나요?", route != null ? Tips.WIN_ROUTE : Tips.WIN);
        for (Land x : lands) if (x.beasts > 0) { io.tip("beasts", "병정이란?", Tips.BEASTS); break; }
        String first = invaderDeck.remove(0); deckStage.remove(0); if (route != null) route.deckOf.remove(0);
        if (rule("win_deck_out") > 0) holdRounds = invaderDeck.size() + 1;
        io.event("draw_invader", -1, -1, slotText(first) + " 지형에 침식이 처음 들어와요|" + (invaderDeck.size() + 1) + "|" + slotText(first));
        explore(first);
        buildSlot = first;
        if (c("start_pick") > 0 && startSwap) startPick(); // 침식이 들어온 땅을 보고 고르게
        while (!over) {
            round++;
            phase = "board";
            if (route != null && round > 1 && !route.atCenter() && (route.cleared || winGoalLeft() == 0)) nextRegion();
            if (over) break;
            roundShown = route == null ? round : route.roundIn(round); startRoundStats(); announceReality();
            phaseFx(true, "라운드 " + roundShown, (aliceRests() ? "이번 공격: 없음\n이번 강화: 없음" : "이번 공격: " + (ravageSlot == null ? "없음" : slotText(ravageSlot)) + "\n이번 강화: " + (buildSlot == null ? "없음" : slotText(buildSlot)))
                    + (lastRound.isEmpty() ? "" : "\n" + LAST_ROUND + lastRound) + (roundNote().isEmpty() ? "" : "\n" + roundNote()));
            lastRound = ""; showBoard();
            tut("board", Tutorial.BOARD);
            if (!roundEffects.isEmpty()) { io.println("\n-- 라운드 시작 효과 --"); for (String e : roundEffects) apply(e, null, null); }
            for (Spirit s : spirits) { if (over) break; spiritPhase(s); }
            if (over) break;
            resolvePowers(true);
            if (checkEnd()) break;
            if (!regionDone()) { if (route == null) invaderPhase(); else aliceTurn(); }
            if (checkEnd()) break;
            resolvePowers(false);
            if (checkEnd()) break;
            if (route != null) { routeRoundEnd(); if (checkEnd()) break; }
            recordRound();
            cleanup();
            roundSummary();
        }
        recordRound();
        io.println("");
        io.println("############ " + (won ? "승리!" : "패배...") + " ############");
        io.println(result);
        if (!io.drawsMap()) io.println(renderMap(Collections.<Integer>emptySet()));
        io.println("-- 결과 요약 (난이도 " + difficultyName + ") --");
        io.println("  진행 라운드: " + round);
        io.println("  얻은 혼란 합계: " + totalFearGained + " / 획득한 혼란 카드: " + terrorEarned + " / 최종 혼란 단계: " + terrorLevel());
        io.println(route != null ? "  얼룩: " + blightUsed() + "/" + blightCap : "  남은 얼룩 더미: " + blightPool + " / 나라 위 얼룩: " + lands.stream().mapToInt(l -> l.blight).sum());
        io.println("  쓰러뜨린 침식: " + invadersDestroyed);
        for (Spirit s : spirits) io.println("  " + s.def.name + ": 나라 위 꿈조각 " + lands.stream().mapToInt(l -> l.presence[s.idx]).sum()
                + ", 카드 " + (s.hand.size() + s.discard.size() + s.played.size()) + "장");
    }

    void cleanup() {
        for (Spirit s : spirits) {
            if (s.keepPlayed && !s.played.isEmpty()) io.println(s.def.name + ": 낸 카드 " + s.played.size() + "장이 손으로 돌아옴");
            (s.keepPlayed ? s.hand : s.discard).addAll(s.played); s.keepPlayed = false; s.played.clear(); s.elems.clear();
            s.giftElems.clear(); s.haste = false; s.resolved.clear();
        }
        for (Land l : lands) { for (List<Integer> h : l.hurt) h.clear(); l.defend = 0; l.shelter = false; l.ambush = false; l.strife = Math.min(l.strife, l.invaders()); }
    }

    // ---------------------------------------------------------------- 정령 단계
    /** 성장 선택지: 길 고르기에서 따로 정한 수호자면 그것. 공격받을 땅이 있으면 급한 불 끄기(Route.HOLD)도 */
    private List<String> growthOf(Spirit s) {
        if (route == null) return s.def.growth;
        List<String> l = new ArrayList<>(route.growth.getOrDefault(s.def.id, s.def.growth));
        if (route.held < route.holds && !holdLands().isEmpty()) l.addAll(route.growth.getOrDefault(Route.HOLD, Collections.<String>emptyList()));
        return l;
    }
    /** 이번 라운드에 공격받을 땅 (급한 불 끄기로 막을 수 있는 곳) */
    private List<Land> holdLands() { List<Land> l = new ArrayList<>(); if (!aliceRests()) for (Land x : lands) if (!frozen(x) && ravageAhead(x) != null) l.add(x); return l; }
    /** 공격을 막는 값어치: 얼룩, 잃을 주민 */
    private double holdScore(Land l) { int[] a = ravageAhead(l); return a == null ? 0 : (a[1] > 0 ? 2 + (blightPool <= 3 ? 1.5 : 0) + (l.blight > 0 && cascades() ? 1 : 0) : 0) + Math.min(4, a[2]) * 0.2; }
    void spiritPhase(Spirit s) {
        current = s;
        io.println("\n----- " + s.def.name + "의 차례 -----");
        if (!io.visual()) io.println(spiritStatus(s));
        // 성장
        List<String> opts = new ArrayList<>();
        final List<String> ways = growthOf(s);
        for (String g : ways) opts.add(growthText(g));
        phase = "growth";
        phaseFx(false, s.def.name.split(" ")[0] + " · 성장", "");
        tut("growth", Tutorial.GROWTH);
        double[] gs = new double[opts.size()]; String[] gr = new String[opts.size()];
        for (int i = 0; i < opts.size(); i++) { gs[i] = growthScore(s, ways.get(i)); gr[i] = growthReason(s, ways.get(i)); }
        Io.Ask ga = new Io.Ask("성장 방식을 고르세요:");
        ga.labels.addAll(opts); ga.scores = gs; ga.reasons = gr; ga.kind = Io.KIND_GROWTH;
        if (io.visual()) {
            ga.lands = new ArrayList<>();
            for (String line : ways) { // 꿈조각을 놓는 성장이면 놓을 수 있는 땅 (여러 번이면 가장 넓은 범위)
                int range = -1;
                for (String act : line.split(",")) if (act.trim().startsWith("presence:")) range = Math.max(range, Integer.parseInt(act.trim().split(":")[1]));
                ga.lands.add(range < 0 ? new ArrayList<Integer>() : ids(inRange(s, range, "presence")));
            }
        }
        int g = io.ask(ga);
        String[] acts = ways.get(g).split(",");
        presTotal = 0; presStep = 0; for (String a : acts) if (a.trim().startsWith("presence")) presTotal++;
        try { for (String act : acts) { doGrowth(s, act.trim()); if (over) return; } }
        finally { presTotal = 0; presStep = 0; }
        // 에너지
        int inc = incomeNow(s);
        s.energy += inc;
        io.println(s.def.name + " 에너지 +" + inc + (inc < s.income() ? " (바랜 나라 -1)" : "") + " -> " + s.energy);
        if (trackReclaim(s) && !s.discard.isEmpty()) { io.println("트랙의 '회수' 칸: 버린 카드 1장을 회수합니다."); doGrowth(s, "reclaim1"); }
        // 카드 사용
        phase = "play";
        phaseFx(false, s.def.name.split(" ")[0] + " · 카드 내기", "");
        tut("play", Tutorial.PLAY);
        s.extraPlays = s.nextExtraPlays; s.nextExtraPlays = 0;
        int plays = s.plays() + s.extraPlays;
        if (s.extraPlays > 0) io.println("동료의 도움으로 이번 턴 카드 사용 +" + s.extraPlays);
        if (special(s, "bloom") && s.energy >= c("bloom_cost") && s.hand.size() > plays) {
            int cost = c("bloom_cost");
            Io.Ask ba = new Io.Ask(s.def.name.split(" ")[0] + " 탈바꿈: 에너지 " + cost + " 내고 이번 턴 카드 1장 더 낼까요?");
            ba.labels.add("카드 +1 (에너지 " + s.energy + " → " + (s.energy - cost) + ")"); ba.labels.add("그대로");
            // 에너지를 내고 한 장 더 내는 쪽이, 아낀 에너지의 값까지 쳐도 나을 때만 추천
            boolean good = handValue(s, s.energy - cost, plays + 1) > handValue(s, s.energy, plays);
            ba.scores = new double[] { good ? 2 : 0.5, 1 };
            ba.reasons = new String[] { good ? "한 장 더 내는 쪽이 이득" : "에너지를 아끼는 쪽이 이득", "에너지를 아껴 비싼 카드에" };
            if (io.ask(ba) == 0) { s.energy -= cost; plays++; io.println(s.def.name + ": 탈바꿈, 에너지 -" + cost + ", 이번 턴 카드 +1"); }
        }
        s.recomputeElements(); // 고르는 동안에도 원소 합계와 선천 능력 단계가 보이게
        while (true) {
            if (plays <= 0) {
                int c = confirmEnd(s, s.played.isEmpty() ? "이번 턴엔 낼 수 있는 카드가 없어요" : "카드를 다 골랐어요");
                if (c < 0) break;
                plays += cancelPlayed(s, c); continue;
            }
            List<CardDef> afford = new ArrayList<>();
            Io.Ask a = new Io.Ask(String.format("사용할 카드 (에너지 %d, 남은 사용 횟수 %d):", s.energy, plays));
            a.kind = Io.KIND_CARD; a.ids = new ArrayList<>(); a.notes = new ArrayList<>();
            List<Double> sc = new ArrayList<>(); List<String> rs = new ArrayList<>();
            for (CardDef cd : s.hand) if (cd.cost <= s.energy) {
                afford.add(cd); a.labels.add(cd.describe()); a.ids.add(cd.id); a.notes.add(canStopRavage(s, cd) ? "공격 막기" : null);
                String[] why = new String[1]; sc.add(cardScore(s, cd, why)); rs.add(why[0]);
            }
            if (afford.isEmpty()) {
                io.println(s.hand.isEmpty() ? "손에 남은 카드가 없어요." : "에너지가 모자라 더 낼 카드가 없어요.");
                int c = confirmEnd(s, "더 낼 수 있는 카드가 없어요");
                if (c < 0) break;
                plays += cancelPlayed(s, c); continue;
            }
            if (io.visual()) { a.lands = new ArrayList<>(); a.aims = new ArrayList<>(); for (CardDef cd : afford) { a.lands.add(targets(s, cd.range, cd.source, cd.target)); a.aims.add(aim(s, cd)); } }
            addCancels(s, a, sc, rs);
            a.scores = sc.stream().mapToDouble(Double::doubleValue).toArray(); a.reasons = rs.toArray(new String[0]);
            a.skipLabel = "그만 고르기"; a.skipReason = "남은 에너지는 다음 턴으로";
            int pick = io.ask(a);
            if (pick < 0) break;
            if (pick >= afford.size()) { plays += cancelPlayed(s, pick - afford.size()); continue; }
            CardDef cd = afford.get(pick);
            s.hand.remove(cd); s.played.add(cd); s.energy -= cd.cost; plays--;
            s.recomputeElements();
        }
        s.recomputeElements();
        if (io.visual()) {
            // 화면용 한 줄 요약: 낸 카드와 선천 능력 발동 단계 (자세한 단계는 '정령' 버튼)
            List<String> pl = new ArrayList<>(), inn = new ArrayList<>();
            for (CardDef cd : s.played) pl.add(cd.name);
            for (InnateDef in : s.def.innates) { int n = innateLevels(s, in); inn.add(in.name + (n == 0 ? " 발동 안 함" : " " + n + "단계")); }
            io.println("낸 카드: " + (pl.isEmpty() ? "없음" : String.join(", ", pl)) + " / 원소 " + Data.elemText(s.elems) + " / 선천 능력: " + String.join(", ", inn));
            return;
        }
        io.println("이번 턴 원소: " + Data.elemText(s.elems));
        for (InnateDef in : s.def.innates) io.println(innateDetail(s, in, "  "));
    }

    /** 추천용: 남긴 에너지 1의 값 (카드 점수 기준, 봇 비교로 정함) */
    private static final double SAVED_ENERGY = 0.8;
    /** 추천용: 이 에너지와 장수로 낼 수 있는 손패 조합 가운데 가장 큰 값 (카드 점수 합 + 남긴 에너지) */
    private double handValue(Spirit s, int energy, int plays) {
        int n = Math.min(s.hand.size(), 12); double[] v = new double[n];
        for (int i = 0; i < n; i++) v[i] = cardScore(s, s.hand.get(i), new String[1]);
        double best = 0;
        for (int set = 0; set < 1 << n; set++) {
            if (Integer.bitCount(set) > plays) continue;
            int left = energy; double sum = 0;
            for (int i = 0; i < n; i++) if ((set >> i & 1) > 0) { left -= s.hand.get(i).cost; sum += v[i]; }
            if (left >= 0) best = Math.max(best, sum + left * SAVED_ENERGY);
        }
        return best;
    }
    /** 원소 조건을 앞에서부터 연속으로 채운 단계 수 (해결할 때도 이 단계까지만 발동). */
    int innateLevels(Spirit s, InnateDef in) {
        int n = 0; for (Map<String, Integer> r : in.req) { if (!s.meets(r)) break; n++; }
        return n;
    }
    /** 선천 능력 이름, 발동 단계, 단계별 효과와 충족 여부, 부족한 원소. */
    String innateDetail(Spirit s, InnateDef in, String ind) {
        int n = innateLevels(s, in);
        StringBuilder sb = new StringBuilder(ind + "선천 능력 [" + (in.fast ? "빠름" : "느림") + "] " + in.name + " - "
                + (n == 0 ? "발동 안 함" : n + "단계까지 발동") + " (범위 " + in.range + ", 대상 " + targetText(in.target) + ")");
        for (int i = 0; i < in.req.size(); i++) {
            sb.append("\n").append(ind).append("  ").append(i < n ? "[O] " : "[ ] ").append(i + 1).append("단계 ")
              .append(Data.elemText(in.req.get(i))).append(" : ").append(in.text.get(i));
            if (i >= n) {
                List<String> lack = new ArrayList<>();
                for (Map.Entry<String, Integer> e : in.req.get(i).entrySet()) { int have = s.elems.getOrDefault(e.getKey(), 0); if (have < e.getValue()) lack.add(e.getKey() + (e.getValue() - have)); }
                if (!lack.isEmpty()) sb.append("  (부족: ").append(String.join(" ", lack)).append(")");
            }
        }
        return sb.toString();
    }
    String innateEffects(Spirit s, InnateDef in) {
        List<String> t = new ArrayList<>();
        for (int i = 0; i < innateLevels(s, in); i++) t.add(in.text.get(i));
        return String.join(" + ", t);
    }

    String spiritStatus(Spirit s) {
        StringBuilder sb = new StringBuilder();
        sb.append(s.def.name).append(" - ").append(s.def.desc).append("\n");
        sb.append("  에너지 ").append(s.energy).append(" | 수입 ").append(s.income()).append(" | 카드 사용 ").append(s.plays()).append("\n");
        sb.append("  에너지 트랙: ").append(trackText(s.def.energyTrack, s.energyRevealed)).append("\n");
        sb.append("  카드 트랙:   ").append(trackText(s.def.playsTrack, s.playsRevealed)).append("\n");
        sb.append("  손패: ");
        for (CardDef cd : s.hand) sb.append("\n    ").append(cd.describe());
        sb.append("\n  버린 카드: ");
        for (CardDef cd : s.discard) sb.append(cd.name).append(" ");
        for (InnateDef in : s.def.innates) {
            sb.append("\n  선천 능력 [").append(in.fast ? "빠름" : "느림").append("] ").append(in.name)
              .append(" 범위 ").append(in.range).append(", 대상 ").append(targetText(in.target));
            for (int i = 0; i < in.req.size(); i++) sb.append("\n    ").append(Data.elemText(in.req.get(i))).append(" : ").append(in.text.get(i));
        }
        return sb.toString();
    }
    static String trackText(List<TrackSlot> t, int revealed) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.size(); i++) sb.append(i <= revealed ? "[" + t.get(i) + "]" : " (" + t.get(i) + ")").append(" ");
        return sb.toString() + "  ([ ]=공개, ( )=꿈조각으로 덮임)";
    }
    static String growthText(String g) {
        List<String> out = new ArrayList<>();
        for (String a : g.split(",")) {
            String[] p = a.trim().split(":");
            switch (p[0]) {
                case "reclaim_all": out.add("카드 전부 회수"); break;
                case "reclaim1": out.add("버린 카드 1장 회수"); break;
                case "gain_power": out.add("새 카드"); break;
                case "gain_minor": out.add("소형 능력 획득"); break;
                case "gain_major": out.add("대형 능력 획득"); break;
                case "presence": out.add("꿈조각 놓기(범위 " + p[1] + ")"); break;
                case "energy": out.add("에너지 +" + p[1]); break;
                case "hold": out.add("공격 1곳 막기"); break;
                default: out.add(a);
            }
        }
        return String.join(", ", out);
    }

    /** 성장 중 존재 놓기 몇 번째인지 (질문에 "존재 놓기 2/2" 로 보여 줌) */
    int presStep, presTotal;

    void doGrowth(Spirit s, String act) {
        String[] p = act.split(":");
        switch (p[0]) {
            case "reclaim_all": s.hand.addAll(s.discard); s.discard.clear(); io.println("버린 카드 모두 회수"); break;
            case "reclaim1": {
                if (s.discard.isEmpty()) break;
                List<String> l = new ArrayList<>(); for (CardDef cd : s.discard) l.add(cd.name);
                double[] sc = new double[s.discard.size()]; String[] rs = new String[s.discard.size()];
                reclaimScores(s, s.discard, sc, rs);
                CardDef cd = s.discard.remove(chooseCard("회수할 카드:", s.discard, l, sc, rs)); s.hand.add(cd); break;
            }
            case "gain_power": {
                double[] ps = new double[2]; String[] pr = new String[2];
                powerKindScore(s, ps, pr);
                int t = io.choose("어떤 능력을 얻을까요?", Arrays.asList("소형 (비용 0~2)", "대형 (비용 5~8, 카드 1장 잊음)"), ps, pr);
                gainPower(s, t == 1); break;
            }
            case "gain_minor": gainPower(s, false); break;
            case "gain_major": gainPower(s, true); break;
            case "energy": s.energy += Integer.parseInt(p[1]); break;
            case "hold": {
                route.held++;
                Land l = pickLand(holdLands(), "이번 공격을 막을 땅:", this::holdScore);
                if (l != null) { l.skipRavage = true; io.println("  [" + l.id + "] " + l.def.name + ": 이번 공격 막기"); ev("prevented", l, "공격 막기"); }
                break;
            }
            case "presence": {
                int r = Integer.parseInt(p[1]);
                List<Land> cand = new ArrayList<>(inRange(s, r, "presence"));
                landNoteTitle = "꿈조각 놓기"; landNote = x -> presenceNote(s, x);
                Land l;
                presStep++;
                String step = presTotal > 1 ? "꿈조각 놓기 " + presStep + "/" + presTotal + " · " : "";
                boolean full = tracksFull(s);
                if (full && mayStay()) landSkip = "그대로 두기";
                try { l = pickLand(cand, step + (full && mayStay() ? "꿈조각을 옮겨 갈 땅 (범위 " : "꿈조각을 놓을 땅 (범위 ") + r + "):", x -> presenceScore(s, x)); }
                finally { landNote = null; landNoteTitle = null; landSkip = null; }
                if (l != null) placePresence(s, l);
                break;
            }
            default: throw new IllegalStateException("알 수 없는 성장 동작: " + act);
        }
    }

    /** 카드 원소에 정령 affinity 원소가 하나라도 있는지 */
    static boolean fits(Spirit s, CardDef cd) {
        for (String e : s.def.affinity) if (cd.elements != null && cd.elements.containsKey(e)) return true;
        return false;
    }

    void gainPower(Spirit s, boolean major) {
        List<CardDef> deck = major ? majorDeck : minorDeck;
        int n = Math.min(c("power_draw"), deck.size());
        if (n == 0) { io.println("능력 더미가 비었어요."); return; }
        io.event("draw_power", -1, -1, (major ? "대형 능력" : "소형 능력") + "|" + deck.size() + "|");
        CardDef pick = pickNew(s, drawFor(s, deck, n), deck, "가져갈 카드를 고르세요:", null);
        if (major && firstMajorRound == 0) firstMajorRound = round;
        io.println(pick.name + " 획득!");
        if (major && c("major_forget") > 0) {
            List<CardDef> all = new ArrayList<>(); all.addAll(s.hand); all.addAll(s.discard); all.remove(pick);
            if (!all.isEmpty()) {
                List<String> names = new ArrayList<>(); for (CardDef cd : all) names.add(cd.name);
                double[] fs = new double[all.size()]; String[] fw = new String[all.size()];
                for (int i = 0; i < all.size(); i++) { CardDef x = all.get(i); fs[i] = 10 - x.cost - (fits(s, x) ? 0.5 : 0); fw[i] = "가장 가벼운 카드"; }
                CardDef f = all.get(chooseCard("대형 능력의 대가로 잊을 카드를 고르세요:", all, names, fs, fw));
                s.hand.remove(f); s.discard.remove(f);
                io.println(j(f.name, "을") + " 잊었어요.");
            }
        }
        trimCards(s);
    }

    /** 덱 위에서 n장 뽑기. 수호자와 맞는 카드 보장: affinity 원소가 하나도 없으면, 덱에서 처음 나오는 맞는 카드와 마지막 장을 바꾼다 */
    private List<CardDef> drawFor(Spirit s, List<CardDef> deck, int n) {
        List<CardDef> drawn = new ArrayList<>(deck.subList(0, n));
        deck.subList(0, n).clear();
        if (!s.def.affinity.isEmpty() && c("power_affinity") > 0) {
            boolean ok = false; for (CardDef cd : drawn) if (fits(s, cd)) ok = true;
            if (!ok) for (int i = 0; i < deck.size(); i++) if (fits(s, deck.get(i))) {
                CardDef good = deck.remove(i); deck.add(drawn.remove(drawn.size() - 1)); drawn.add(good); break;
            }
        }
        return drawn;
    }
    /** 펼친 카드 중 1장을 골라 손에 넣고, 나머지는 덱 맨 아래로. skip = 받지 않기 글 (null 이면 꼭 골라야 함), 받지 않으면 null */
    private CardDef pickNew(Spirit s, List<CardDef> drawn, List<CardDef> deck, String prompt, String skip) {
        List<String> l = new ArrayList<>(); for (CardDef cd : drawn) l.add(cd.describe());
        double[] sc = new double[drawn.size()]; String[] why = new String[drawn.size()];
        for (int i = 0; i < drawn.size(); i++) { String[] w = new String[1]; sc[i] = pickScore(s, drawn.get(i), w); why[i] = w[0]; }
        int k = chooseCard(prompt, drawn, l, sc, why, skip);
        CardDef pick = k < 0 ? null : drawn.remove(k);
        if (pick != null) s.hand.add(pick);
        deck.addAll(drawn);
        return pick;
    }

    /** 카드 중 하나 고르기. 콘솔은 labels 목록, 그래픽 화면은 cards 로 카드 그림을 보여 준다. */
    int chooseCard(String prompt, List<CardDef> cards, List<String> labels, double[] scores, String[] reasons) { return chooseCard(prompt, cards, labels, scores, reasons, null); }
    private int chooseCard(String prompt, List<CardDef> cards, List<String> labels, double[] scores, String[] reasons, String skip) {
        Io.Ask a = new Io.Ask(prompt); if (skip != null) { a.skipLabel = skip; a.skipReason = "지금 손패가 더 나을 때"; } a.scores = scores; a.reasons = reasons;
        a.labels.addAll(labels); a.kind = Io.KIND_PICK;
        a.cards = new ArrayList<>(); for (CardDef cd : cards) a.cards.add(Snapshot.card(cd));
        return io.ask(a);
    }

    /** 트랙 칸이 열리면 얻는 것: "3" 또는 "3 + 불 원소" */
    static String trackGain(TrackSlot t) {
        return t.value + (t.reclaim ? " (그대로) + 매 성장 뒤 카드 1장 회수" : "") + (t.element != null ? " + " + t.element + " 원소" : "");
    }

    /** 존재 놓을 땅 점수 (자동 플레이/추천): 위협 + 성지를 새로 만들면 가산, 황폐 위험이면 감산 */
    double presenceScore(Spirit s, Land l) {
        double sc = targetScore(l);
        int at = c("sacred_at");
        if (l.presence[s.idx] == at - 1) sc += 2.0; else if (l.presence[s.idx] == at - 2) sc += 0.7;
        if (l.blight > 0 || blightThreat.contains(l)) sc -= 1.0;
        return sc;
    }
    String presenceNote(Spirit s, Land l) {
        int n = l.presence[s.idx];
        String guardTxt = c("sacred_defend") > 0 ? "공격 방어 " + c("sacred_defend") + ", " : "";
        int at = c("sacred_at");
        if (n == at - 1) return "거점이 돼요! (" + guardTxt + "거점 카드 보너스)";
        if (n >= at) return "이미 거점 (꿈조각 " + (n + 1) + "개)";
        return (at - 1 - n) + "번 더 놓으면 거점";
    }

    void placePresence(Spirit s, Land l) {
        List<String> opts = new ArrayList<>(); List<Integer> kind = new ArrayList<>();
        if (s.energyRevealed < s.def.energyTrack.size() - 1) { opts.add("에너지: 수입 " + s.income() + " → " + trackGain(s.def.energyTrack.get(s.energyRevealed + 1))); kind.add(0); }
        if (s.playsRevealed < s.def.playsTrack.size() - 1) { opts.add("카드 수: " + s.plays() + "장 → " + trackGain(s.def.playsTrack.get(s.playsRevealed + 1)).replaceFirst("^(\\d+)", "$1장")); kind.add(1); }
        if (opts.isEmpty()) {
            List<Land> from = new ArrayList<>(); List<String> names = new ArrayList<>();
            for (Land x : lands) if (x.presence[s.idx] > 0 && x != l) { from.add(x); names.add("[" + x.id + "] " + x.def.name); }
            if (from.isEmpty()) return;
            Io.Ask fa = new Io.Ask("성장 칸을 다 열었어요. 꿈조각을 옮겨 올 땅:"); fa.labels.addAll(names);
            if (mayStay()) { fa.skipLabel = "그대로 두기"; fa.skipReason = "지금 자리가 더 나을 때"; }
            int fi = io.ask(fa);
            if (fi < 0) { io.println("꿈조각을 그대로 둠"); return; }
            Land f = from.get(fi);
            f.presence[s.idx]--; l.presence[s.idx]++;
            io.println("  꿈조각: [" + f.id + "] -> [" + l.id + "] " + l.def.name); io.event("move", f.id, l.id, "꿈조각 옮김");
            return;
        }
        double[] ts = new double[opts.size()]; String[] tr = new String[opts.size()];
        for (int i = 0; i < opts.size(); i++) {
            if (kind.get(i) == 1) { // 카드 수: 낼 카드가 사용 횟수보다 많을수록 좋음
                int gain = s.def.playsTrack.get(s.playsRevealed + 1).value - s.plays();
                int cards = s.hand.size() + s.discard.size();
                ts[i] = gain > 0 ? (cards > s.plays() + 1 ? 2.5 : 1.6) : 1.2; tr[i] = gain > 0 ? "한 번에 카드를 더 냄" : "카드 수는 그대로";
            } else { // 에너지: 비싼 카드를 들고 있으면 좋음
                int gain = s.def.energyTrack.get(s.energyRevealed + 1).value - s.income();
                int pricey = 0; for (CardDef cd : s.hand) if (cd.cost > s.energy + s.income()) pricey++;
                ts[i] = gain > 0 ? 1.2 + Math.min(pricey, 2) * 0.5 : 0.6; tr[i] = gain > 0 ? (pricey > 0 ? "비싼 카드를 낼 수 있게" : "수입이 늘어 비싼 카드") : "수입은 그대로";
            }
        }
        Io.Ask ta = new Io.Ask("꿈조각을 어느 트랙에서 꺼낼까요?");
        io.tip("tracks", "에너지와 카드 수", Tips.TRACKS);
        ta.labels.addAll(opts); ta.scores = ts; ta.reasons = tr; ta.kind = Io.KIND_TRACK; ta.ids = new ArrayList<>();
        for (int x : kind) ta.ids.add(x == 0 ? "energy" : "plays");
        int k = kind.get(io.ask(ta));
        if (k == 0) s.energyRevealed++; else s.playsRevealed++;
        l.presence[s.idx]++;
        io.println("  [" + l.id + "] " + l.def.name + "에 꿈조각 놓음");
        ev("presence", l, s.def.name.split(" ")[0] + " 꿈조각 +1");
    }

    // ---------------------------------------------------------------- 성지
    /** 성지 = 한 정령의 존재가 sacred_at(3)개 이상 있는 땅 */
    boolean sacred(Spirit s, Land l) { return l.presence[s.idx] >= c("sacred_at"); }
    boolean anySacred(Land l) { for (Spirit s : spirits) if (sacred(s, l)) return true; return false; }
    /** 성지 보너스를 받는 땅 = 내 성지 */
    boolean onSacred(Spirit s, Land l) { return s != null && sacred(s, l); } // 2026-12-17: 성지 땅에서만 (옆 땅은 보너스 없음)
    /** 성지가 지켜 주는 방어 (매 약탈마다, 카드 방어와 합산) */
    int sacredGuard(Land l) { return anySacred(l) ? c("sacred_defend") : 0; }
    /** 약탈 피해에서 빼는 전체 방어 = 카드 방어 + 성지 방어 */
    int guard(Land l) { return l.defend + sacredGuard(l); }

    // ---------------------------------------------------------------- 범위와 대상
    /** 거점에서 재는 카드가 거점 기준(sacred_at)을 따르는지. 예전 규칙(꿈조각 2개)으로 저장한 판만 false */
    boolean sacredSource = true;
    Set<Land> inRange(Spirit s, int range, String source) {
        int min = source.equals("sacred") ? (sacredSource ? c("sacred_at") : 2) : 1;
        Map<Land, Integer> dist = new HashMap<>(); Deque<Land> q = new ArrayDeque<>();
        for (Land l : lands) if (l.presence[s.idx] >= min) { dist.put(l, 0); q.add(l); }
        while (!q.isEmpty()) {
            Land l = q.poll(); int d = dist.get(l);
            if (d >= range) continue;
            for (int a : l.adj) { Land n = byId.get(a); if (!dist.containsKey(n)) { dist.put(n, d + 1); q.add(n); } }
        }
        return new LinkedHashSet<>(sortById(dist.keySet()));
    }
    List<Land> sortById(Collection<Land> c) { List<Land> l = new ArrayList<>(c); l.sort(Comparator.comparingInt(x -> x.id)); return l; }

    boolean matchesTarget(Land l, String target) {
        for (String a : target.split("/")) {
            if (a.contains("&")) {
                boolean all = true; for (String b : a.split("&")) if (!matchesTarget(l, b)) all = false;
                if (all) return true; continue;
            }
            switch (a) {
                case "beasts": if (l.beasts > 0) return true; break;
                case "wilds": if (l.wilds > 0) return true; break;
                case "disease": if (l.disease > 0) return true; break;
                case "strife": if (l.strife > 0) return true; break;
                case "ravage": if (hits(l)) return true; break;
                case "build": if (grows(l)) return true; break;
                case "grove": if (isGrove(l)) return true; break;
                case "presence": if (sumPresence(l) > 0) return true; break;
                case "nobuilding": if (!l.hasBuilding()) return true; break;
                case "any": return true;
                case "invaders": if (l.invaders() > 0) return true; break;
                case "natives": if (l.natives > 0) return true; break;
                case "blight": if (l.blight > 0) return true; break;
                case "noblight": if (l.blight == 0) return true; break;
                case "coastal": if (l.def.coastal) return true; break;
                case "inland": if (!l.def.coastal) return true; break;
                case "building": if (l.hasBuilding()) return true; break;
                default: if (l.def.terrain.equals(a)) return true;
            }
        }
        return false;
    }

    private static List<Integer> ids(Collection<Land> ls) { List<Integer> o = new ArrayList<>(); for (Land l : ls) o.add(l.id); return o; }
    /** 화면 표시용: 지금 이 범위·대상으로 고를 수 있는 땅 번호 (수호자 대상이면 빈 목록) */
    List<Integer> targets(Spirit s, int range, String source, String target) {
        List<Land> out = new ArrayList<>();
        if (!"spirit".equals(target)) for (Land l : inRange(s, range, source)) if (matchesTarget(l, target)) out.add(l);
        return ids(out);
    }
    Land chooseLand(Spirit s, int range, String source, String target, String prompt) {
        List<Land> cand = new ArrayList<>();
        for (Land l : inRange(s, range, source)) if (matchesTarget(l, target)) cand.add(l);
        return pickLand(cand, prompt);
    }
    Land pickLand(List<Land> cand, String prompt) { return pickLand(cand, prompt, this::targetScore); }
    Land pickLand(List<Land> cand, String prompt, java.util.function.ToDoubleFunction<Land> score) {
        if (cand.isEmpty()) { io.println("  (고를 수 있는 땅 없음)"); return null; }
        Set<Integer> mark = new HashSet<>(); for (Land l : cand) mark.add(l.id);
        if (!io.drawsMap()) io.println(renderMap(mark));
        Io.Ask a = new Io.Ask(io.visual() ? prompt : prompt + "  (지도의 땅 번호를 입력, >> 표시가 선택 가능)");
        a.kind = Io.KIND_LAND; a.names = new ArrayList<>();
        a.keys = new ArrayList<>(); a.scores = new double[cand.size()]; a.reasons = new String[cand.size()];
        for (int i = 0; i < cand.size(); i++) {
            Land l = cand.get(i); a.names.add(l.def.name);
            a.keys.add(l.id); a.labels.add(landLine(l).replace("\n      ", " :: "));
            a.scores[i] = score.applyAsDouble(l); a.reasons[i] = landReason(l);
        }
        if (previewEffects != null) {
            a.previews = new ArrayList<>(); a.previewTitle = previewTitle;
            for (Land l : cand) {
                List<String> pe = previewEffects;
                if (previewSacred != null && onSacred(previewSpirit, l)) { pe = new ArrayList<>(pe); pe.add(previewSacred); }
                String pv = preview(forLand(pe, previewSpirit, l), l);
                a.previews.add(pe != previewEffects ? "거점 보너스: " + effectText(previewSacred) + " 추가 · " + pv : pv);
            }
        } else if (landNote != null) {
            a.previews = new ArrayList<>(); a.previewTitle = landNoteTitle;
            for (Land l : cand) a.previews.add(landNote.apply(l));
        }
        if (landSkip != null) {
            a.skipLabel = landSkip; a.skipReason = "이번에는 쓸 곳이 마땅치 않을 때";
            if (previewTitle != null && !previewTitle.startsWith("선천 능력")) { // 낸 카드: 점수가 0 이하여도 (방어 등) 안 쓰기를 먼저 권하지 않는다
                aboveZero(a.scores);
            }
        }
        int pick = io.ask(a);
        return pick < 0 ? null : cand.get(pick);
    }
    /** 가장 높은 점수가 0 이하면 순서는 그대로 두고 모두 올려, 추천이 '건너뛰기'가 되지 않게 한다 */
    private static void aboveZero(double[] scores) {
        double top = -1e9; for (double v : scores) top = Math.max(top, v);
        if (top <= 0) for (int i = 0; i < scores.length; i++) scores[i] += 0.01 - top;
    }
    /** 땅 고르기에서 땅마다 보여 줄 짧은 설명 (능력 미리보기가 아닐 때, 예: 황폐 번짐) */
    java.util.function.Function<Land, String> landNote; String landNoteTitle;
    /** 낸 카드도 안 쓰고 넘길 수 있는 판인지. 이 규칙 전에 저장한 판은 질문이 달라지면 이어지지 않으므로 false */
    boolean passable;
    /** 성장 칸을 다 연 뒤 꿈조각을 옮기지 않고 그대로 둘 수 있는 판인지 (예전 저장은 꼭 옮겨야 함) */
    boolean stayable;
    // 봇·콘솔에는 묻지 않는다 (측정 기준이 그대로이게)
    private boolean mayStay() { return stayable && io.visual(); }
    private static boolean tracksFull(Spirit s) { return s.energyRevealed >= s.def.energyTrack.size() - 1 && s.playsRevealed >= s.def.playsTrack.size() - 1; }
    private boolean mayPass() { return passable && io.visual(); }
    /** 땅 고르기에 '건너뛰기'를 넣을 때의 글 (능력을 쓰지 않고 넘기기) */
    String landSkip;
    /** 이번 라운드에 앨리스의 차례가 아직 남았는지 (슬롯이 '이번 턴'을 뜻하는지). 앨리스가 쉬는 라운드는 처음부터 '다음 턴' */
    boolean beforeInvaders() { return !phase.equals("slow") && !aliceRests(); }
    /** 다가올 공격에서 빼 줄 방어: 이번 라운드에 오면 카드 방어까지, 다음 라운드면 거점 방어만 (카드 방어는 라운드 끝에 사라짐) */
    private int comingGuard(Land l) { return beforeInvaders() ? guard(l) : sacredGuard(l); }
    /** 약탈 피해: 분열 토큰 수만큼 가장 센 침략자가 빠지고, 규칙에 따라 추가 피해. */
    int ravageDamage(Land l, int extraTowns) { return ravageDamageOf(l.explorers, l.towns + extraTowns, l.forts, l.strife, l.blight) * twice(l); }
    boolean isGrove(Land l) { return rule("grove") > 0 && l.id % 10 == rule("grove"); }
    boolean buildBlocked(Land l) { return l.skipBuild || l.disease > 0; }

    /** 2턴 앞까지 보는 땅 평가. reasons 가 null 이 아니면 이유를 채운다. */
    double lookahead(Land l, List<String> reasons) {
        double t = threat(l);
        if (l.invaders() == 0) return t;
        String now = beforeInvaders() ? "이번 턴" : "다음 턴", next = beforeInvaders() ? "다음 턴" : "그다음 턴";
        int th = c("blight_damage");
        boolean ravNow = hits(l) && !l.skipRavage;
        boolean bldNow = grows(l) && !buildBlocked(l);
        if (ravNow) {
            int d = Math.max(0, ravageDamage(l, 0) - comingGuard(l));
            t += 2;
            if (d >= th) { t += 1.5; if (reasons != null) reasons.add(now + " 공격: 피해 " + d + ", 얼룩" + (l.blight > 0 && cascades() ? " 번짐!" : " 생김")); }
            else if (reasons != null) reasons.add(now + " 공격: 피해 " + d);
        }
        if (bldNow) {
            int nextDmg = ravageDamage(l, l.towns <= l.forts ? 1 : 0) + (l.towns <= l.forts ? 0 : c("fort_dmg")) - sacredGuard(l);
            t += 1.5;
            if (reasons != null) {
                String what = l.towns <= l.forts ? "침식Ⅱ" : "침식Ⅲ";
                reasons.add(now + " " + what + " 강화, " + next + " 공격 피해 " + nextDmg + (nextDmg >= th ? " (얼룩)" : ""));
                if (l.towns + l.forts == 0) reasons.add("침식Ⅰ만 없애면 강화·공격 둘 다 막음");
            }
            if (l.towns + l.forts == 0) t += 1;
        }
        if (!ravNow && !bldNow && reasons != null) reasons.add("당장 공격·강화 없음");
        return t;
    }
    double targetScore(Land l) {
        double base = lookahead(l, null);
        if (previewEffects == null) return base;
        double v = outcome(previewEffectsAt(l), l);
        if (effectValue(previewEffectsAt(l), l, null) <= 0) v = Math.min(v, 0);
        if (v < 0) return v - 5;          // 손해 (주민이 쓰러짐 등): 추천하지 않음
        if (v == 0) return -0.5 + base * 0.01; // 아무 일도 없음
        return v + base * 0.1;
    }
    /** 미리보기 효과 + 이 땅이 거점이면 거점 보너스 */
    List<String> previewEffectsAt(Land l) {
        if (previewSacred == null || previewSpirit == null || !onSacred(previewSpirit, l)) return forLand(previewEffects, previewSpirit, l);
        List<String> pe = new ArrayList<>(previewEffects); pe.add(previewSacred); return forLand(pe, previewSpirit, l);
    }

    /** 추천용: 효과들이 이 땅에서 얼마나 쓸모 있는지. 0 이하 = 아무 일도 없거나 손해 (why 에 이유) */
    double effectValue(List<String> effects, Land x, List<String> why) {
        double v = 0;
        for (String eff : effects) {
            double best = -1e9; List<String> bw = null;
            for (String alt : eff.split("\\|")) { // A|B 는 둘 중 나은 쪽
                List<String> w = new ArrayList<>();
                double a = partsValue(alt, x, w);
                if (a > best) { best = a; bw = w; }
            }
            v += best;
            if (why != null && bw != null) why.addAll(bw);
        }
        return v;
    }
    double partsValue(String alt, Land x, List<String> why) {
        String[] parts = alt.split(";");
        int defend = 0;
        for (String pt : parts) { String[] q = pt.trim().split(":"); if (q[0].equals("defend") && q.length > 1) defend += Integer.parseInt(q[1]); }
        boolean ravSoon = hits(x) && !x.skipRavage;
        int soak = comingGuard(x) + (beforeInvaders() ? defend : 0); // 다가올 공격에서 빠질 방어
        double v = 0;
        for (String pt : parts) {
            String t = pt.trim(); if (t.isEmpty()) continue;
            String[] q = t.split(":");
            switch (q[0]) {
                case "damage": case "damage_each": case "destroy": case "remove": case "push": case "skip_ravage": case "skip_build":
                case "downgrade": case "beast_strike": case "damage_per_native": case "remove_blight":
                    if (usefulFor(t, x)) v += 2; break;
                case "defend":
                    v += x.invaders() == 0 ? 0 : ravSoon && beforeInvaders() ? 1.5 : 0.3; break;
                case "native_strike": case "native_first": {
                    if (x.natives == 0 || x.invaders() == 0) break;
                    int hit = Math.max(0, ravageDamageOf(x.explorers, x.towns, x.forts, 0, 0) - guard(x) - defend);
                    hit = nativeHit(x, hit);
                    int lost = x.shelter ? 0 : Math.min(x.natives, hit / c("native_hp"));
                    int doomed = ravSoon && !x.shelter ? Math.min(x.natives, Math.max(0, ravageDamage(x, 0) - soak) / c("native_hp")) : 0; // 어차피 공격에 쓰러질 주민
                    if (lost >= x.natives && doomed < x.natives) { v -= 3; if (why != null) why.add("주민이 먼저 다 쓰러짐"); }
                    else v += lost >= x.natives ? 0 : 2;
                    break;
                }
                case "gather": case "add_native":
                    if (t.contains("native") || q[0].equals("add_native")) {
                        int n = q.length > 2 ? Integer.parseInt(q[2]) : q.length > 1 ? Integer.parseInt(q[1]) : 1;
                        int hit = ravSoon ? Math.max(0, ravageDamage(x, 0) - soak) : 0;
                        if (hit >= (x.natives + n) * c("native_hp") && !x.shelter && !alt.contains("shelter")) { v -= 1; if (why != null) why.add("공격에 주민이 쓰러질 땅"); }
                        else v += 0.5;
                    } else v += x.invaders() > 0 || t.contains("beast") ? 0.3 : 0;
                    break;
                case "fear": v += 0.5; break;
                case "add": v += x.invaders() > 0 ? 0.8 : 0.4; break;
                case "shelter": v += x.natives > 0 && ravSoon && beforeInvaders() ? 1 : 0; break;
                default: v += 0.3;
            }
        }
        return v;
    }
    String landReason(Land l) {
        List<String> r = new ArrayList<>();
        if (previewEffects != null) { List<String> w = new ArrayList<>(); if (effectValue(previewEffectsAt(l), l, w) <= 0) r.add(w.isEmpty() ? "효과 없음" : w.get(0)); }
        lookahead(l, r);
        if (l.natives > 0) r.add("주민 " + l.natives + "명");
        if (l.invaders() == 0) r.add("침식 없음");
        if (cfg.getOrDefault("friendly_hints", 0) > 0) { // 연습 난이도: 판단에 쓸 사실 한 줄 더
            int lv = goalLevel(), here = lv == 1 ? l.invaders() : lv == 2 ? l.towns + l.forts : l.forts;
            if (here > 0) r.add("승리 조건 " + winGoalName() + " " + here + "개 (전체 " + winGoalLeft() + ")");
            if (blightPool <= 2 && l.blight > 0 && l.invaders() > 0) r.add("얼룩 " + (blightCap - blightPool) + "/" + blightCap + (cascades() ? ", 여기 얼룩은 번짐" : ""));
        }
        return String.join("; ", r);
    }
    /** 자동 플레이용 위협도: 침략자가 많고 원주민/존재가 있는 땅일수록 높다. */
    static double threat(Land l) {
        double t = l.explorers + 2.0 * l.towns + 3.0 * l.forts;
        if (t > 0) t += 0.5 * l.natives + l.blight * 0.5;
        return t;
    }

    // ---------------------------------------------------------------- 능력 해결
    /** 이번 빠름/느림 차례에 아직 안 쓴 카드와 선천 능력 */
    private List<Object> pendingPowers(Spirit s, boolean fast) {
        boolean now = fast && s.haste; List<Object> pending = new ArrayList<>();
        for (CardDef cd : s.played) if ((cd.fast == fast || now) && !s.resolved.contains(cd)) pending.add(cd);
        for (InnateDef in : s.def.innates) if ((in.fast == fast || now) && !s.resolved.contains(in) && !in.req.isEmpty() && s.meets(in.req.get(0))) pending.add(in);
        if (fast && route != null) for (CardDef t : tools()) if (!s.resolved.contains(t)) pending.add(t);
        return pending;
    }
    void resolvePowers(boolean fast) {
        phase = fast ? "fast" : "slow";
        if (regionDone()) { boolean any = false; for (Spirit s : spirits) any |= worthUsing(pendingPowers(s, fast)); if (!any) return; }
        phaseFx(false, fast ? "빠른 능력 해결" : "느린 능력 해결", "");
        io.println("\n====== " + (fast ? "빠른" : "느린") + " 능력 단계 ======");
        tut(phase, fast ? Tutorial.FAST : Tutorial.SLOW);
        boolean again = true;
        while (again && !over) {
          again = false;
          for (Spirit s : spirits) {
            if (over) break;
            current = s;
            boolean now = fast && s.haste;
            List<Object> pending = pendingPowers(s, fast);
            if (!pending.isEmpty()) again = true;
            if (now && pending.stream().anyMatch(o -> o instanceof CardDef ? !((CardDef) o).fast : !((InnateDef) o).fast))
                io.println("  (" + s.def.name + ": 동료 덕에 느린 능력도 지금 해결)");
            while (!pending.isEmpty() && !over) {
                if (regionDone() && !worthUsing(pending)) { s.resolved.addAll(pending); break; }
                List<String> names = new ArrayList<>();
                for (Object o : pending) names.add(isTool(o) ? "유산: " + ((CardDef) o).name + " - " + ((CardDef) o).text : o instanceof CardDef ? "카드: " + ((CardDef) o).name + " - " + ((CardDef) o).text
                        : "선천 능력: " + ((InnateDef) o).name + " (" + innateLevels(s, (InnateDef) o) + "단계) - " + innateEffects(s, (InnateDef) o));
                boolean hasTool = false; double[] os = new double[pending.size()]; String[] orr = new String[pending.size()];
                for (int i = 0; i < pending.size(); i++) {
                    Object x = pending.get(i);
                    boolean mv = x instanceof CardDef && (((CardDef) x).effect.contains("push") || ((CardDef) x).effect.contains("gather"));
                    os[i] = mv ? 2 : 1;
                    orr[i] = mv ? "먼저 옮겨 두면 피해를 한곳에 모음" : "순서 상관없음";
                    if (!isTool(x) && noLand(s, x)) { os[i] = -1; orr[i] = "지금 쓸 땅 없음"; } // 헛쓸 능력은 추천하지 않는다 (다른 능력을 먼저 쓰면 생길 수도 있음)
                    if (isTool(x)) { os[i] = toolScore(s, ((CardDef) x).id); orr[i] = os[i] > 0 ? "지금 쓰면 효과가 큼" : "지금은 아끼기"; hasTool = true; }
                }
                Io.Ask oa = new Io.Ask(s.def.name + (pending.size() == 1 ? (mayPass() ? " - 남은 능력 1장: 쓰거나 넘기세요" : io.visual() ? " - 남은 능력 1장: 눌러서 쓰세요" : " - 남은 능력 1장: 번호로 쓰세요") : " - 해결할 능력 순서를 고르세요:"));
                oa.labels.addAll(names); oa.scores = os; oa.reasons = orr;
                oa.kind = Io.KIND_ORDER; oa.ids = new ArrayList<>(); oa.cards = new ArrayList<>();
                for (Object x : pending) {
                    Snapshot.CardView v;
                    if (isTool(x)) { CardDef t = (CardDef) x; v = new Snapshot.CardView(); v.id = t.id; v.name = t.name; v.fast = true; v.cost = -1; v.elements = ""; v.text = t.text; v.brief = t.text; }
                    else if (x instanceof CardDef) v = Snapshot.card((CardDef) x, s.elems);
                    else {
                        InnateDef in = (InnateDef) x; io.tip("innate", "선천 능력", Tips.INNATE);
                        v = new Snapshot.CardView();
                        v.id = "innate:" + in.name; v.name = in.name; v.fast = in.fast; v.cost = -1; v.elements = "";
                        v.text = "선천 능력 " + innateLevels(s, in) + "단계: " + innateEffects(s, in) + "\n범위 " + in.range + ", 대상 " + targetText(in.target);
                        v.brief = innateEffects(s, in).replaceAll(" ?\\([^)]*\\)", "").replace(" + ", "\n"); v.range = "범위 " + in.range; v.target = v.targetLong = targetText(in.target); // 손패 크기에서는 효과만, 괄호 설명은 크게 볼 때
                    }
                    oa.ids.add(v.id); oa.cards.add(v);
                }
                if (io.visual()) {
                    oa.lands = new ArrayList<>();
                    for (Object x : pending) oa.lands.add(isTool(x) ? ids(toolLands(((CardDef) x).id)) : noLand(s, x) ? new ArrayList<Integer>() : x instanceof CardDef ? targets(s, ((CardDef) x).range, ((CardDef) x).source, ((CardDef) x).target)
                            : targets(s, ((InnateDef) x).range, ((InnateDef) x).source, ((InnateDef) x).target));
                }
                oa.mayPass = hasTool;
                if (mayPass() || hasTool) { oa.skipLabel = pending.size() == 1 ? "이 능력 안 쓰기" : "남은 능력 모두 안 쓰기"; oa.skipReason = "지금 쓰면 손해일 때"; }
                int pick = io.ask(oa);
                if (pick < 0) { s.resolved.addAll(pending); pending.clear(); io.println("  남은 능력은 쓰지 않음"); break; }
                Object o = pending.remove(pick);
                s.resolved.add(o);
                if (isTool(o)) useTool(s, (CardDef) o); else if (o instanceof CardDef) resolveCard(s, (CardDef) o); else resolveInnate(s, (InnateDef) o);
                checkEnd();
            }
          }
        }
    }

    /** 이 카드·선천 능력을 지금 쓰면 일어날 효과들. 땅과 무관한 원소 강화까지 (거점 보너스는 땅마다 달라 빠짐) */
    private List<String> effectsNow(Spirit s, Object power) {
        List<String> out = new ArrayList<>();
        if (power instanceof InnateDef) { InnateDef in = (InnateDef) power; for (int i = 0; i < innateLevels(s, in); i++) out.add(in.effect.get(i)); return out; }
        CardDef cd = (CardDef) power; String base = cd.effect;
        for (String[] bn : cd.bonuses) {
            if (bn[0].equals("동료") || !s.meets(Data.elements(bn[0]))) continue;
            if (bn[2].equals("replace")) base = bn[1]; else out.add(bn[1]);
        }
        out.add(0, base); return out;
    }
    /** 땅에 쓰는 능력인데, 고를 수 있는 땅이 없거나 어느 땅에 써도 아무 일이 없는지 */
    boolean noLand(Spirit s, Object power) {
        CardDef cd = power instanceof CardDef ? (CardDef) power : null; InnateDef in = cd == null ? (InnateDef) power : null;
        String target = cd != null ? cd.target : in.target;
        if (target.equals("spirit")) return false;
        List<String> effects = effectsNow(s, power);
        for (Land l : inRange(s, cd != null ? cd.range : in.range, cd != null ? cd.source : in.source)) if (matchesTarget(l, target)) {
            for (String e : effects) if (!idle(e, l)) return false;
            if (cd != null && cd.sacred != null && onSacred(s, l) && !idle(cd.sacred, l)) return false;
        }
        return true;
    }
    /** 효과를 이 땅에 써도 아무 일이 없는지. 확실한 것만 true (모르는 효과는 쓸모 있다고 본다) */
    private boolean idle(String effect, Land l) {
        for (String op : effect.split("[|;]")) {
            op = op.trim(); if (op.isEmpty()) continue;
            String[] p = op.split(":");
            if (p[0].equals("push")) { for (String k : kindsFor(p[1])) if (l.count(k) > 0) for (int a : l.adj) if (!crossesBack(l, byId.get(a), k)) return false; }
            else if (p[0].equals("gather")) { for (int a : l.adj) for (String k : kindsFor(p[1])) if (byId.get(a).count(k) > 0 && !crossesBack(byId.get(a), l, k)) return false; }
            else if (p[0].startsWith("skip_") || usefulFor(op, l)) return false; // 무효 표시는 빈 땅에도 남는다
        }
        return true;
    }
    /** 고를 땅은 있어도 모두 헛것이면 땅을 묻지 않고 알린다 */
    private boolean skipIdle(Spirit s, Object power, String target) {
        if (!noIdle || !noLand(s, power)) return false;
        boolean card = power instanceof CardDef; List<String> e = effectsNow(s, power);
        if (!hasTarget(s, card ? ((CardDef) power).range : ((InnateDef) power).range, card ? ((CardDef) power).source : ((InnateDef) power).source, target)) return false; // 고를 땅이 아예 없으면 pickLand 가 알림
        io.println("  " + (card ? ((CardDef) power).name : ((InnateDef) power).name) + ": " + (e.size() == 1 && !e.get(0).matches(".*[|;].*") ? nothingFor("any", e.get(0)) : "지금 효과를 볼 땅이 없음"));
        return true;
    }

    void resolveCard(Spirit s, CardDef cd) {
        io.println("\n>> " + cd.name + " : " + cd.text);
        Spirit ally = null; Land l = null;
        if (cd.target.equals("spirit")) { ally = chooseSpirit(s, cd); }
        else {
            if (skipIdle(s, cd, cd.target)) return;
            previewEffects = effectsNow(s, cd); previewTitle = cd.name; previewSacred = cd.sacred; previewSpirit = s;
            if (mayPass()) landSkip = "이 카드 안 쓰기";
            try { l = chooseLand(s, cd.range, cd.source, cd.target, "대상 땅을 고르세요:"); }
            finally { previewEffects = null; previewSacred = null; landSkip = null; }
            if (l == null) { io.println("  " + cd.name + ": 이번엔 쓰지 않음"); return; }
        }
        // 원소 강화: "대신" 효과가 충족되면 기본 효과를 바꾸고, "추가" 효과는 더한다
        String base = cd.effect; List<String> extra = new ArrayList<>();
        for (String[] bn : cd.bonuses) {
            boolean ok = bn[0].equals("동료") ? ally != null && ally != s : s.meets(Data.elements(bn[0]));
            if (!ok) continue;
            if (bn[2].equals("replace")) { base = bn[1]; io.println("  원소 조건 " + bn[0] + " 충족! 효과가 강해집니다: " + effectText(bn[1])); }
            else { extra.add(bn[1]); io.println("  " + (bn[0].equals("동료") ? "동료 도움! " : "원소 " + bn[0] + " 충족! ") + "추가: " + effectText(bn[1])); }
        }
        if (cd.sacred != null && l != null && onSacred(s, l)) {
            extra.add(cd.sacred); io.println("  거점에서 썼어요! 추가 효과: " + effectText(cd.sacred));
            ev("sacred", l, "거점: " + briefText(cd.sacred).replace("\n", ", "));
        }
        allyCtx = ally;
        apply(boost(base, l), s, l);
        for (String e : extra) apply(boost(e, l), s, l);
        allyCtx = null;
    }

    Spirit allyCtx;
    Spirit chooseSpirit(Spirit caster, CardDef cd) {
        if (spirits.size() == 1) return caster;
        List<String> names = new ArrayList<>(); double[] sc = new double[spirits.size()]; String[] rs = new String[spirits.size()];
        for (int i = 0; i < spirits.size(); i++) {
            Spirit x = spirits.get(i);
            names.add(x.def.name + (x == caster ? " (자신)" : "") + " - 에너지 " + x.energy + ", 손패 " + x.hand.size() + "장, 버린 카드 " + x.discard.size() + "장");
            long slow = x.played.stream().filter(c -> !c.fast).count();
            sc[i] = (x == caster ? 0 : 1) + (cd.effect.contains("s_haste") ? slow : 0) + (x.energy < 2 ? 0.5 : 0);
            rs[i] = x == caster ? "자신: 동료 효과 없음" : "동료: 추가 효과" + (slow > 0 && cd.effect.contains("s_haste") ? ", 느린 카드 " + slow + "장 먼저" : "");
        }
        return spirits.get(io.choose("대상 수호자를 고르세요:", names, sc, rs));
    }

    void resolveInnate(Spirit s, InnateDef in) {
        io.println("\n>> 선천 능력 " + in.name + " : " + innateEffects(s, in));
        if (!io.visual()) {
            io.println("  이번 턴 원소: " + Data.elemText(s.elems));
            io.println(innateDetail(s, in, "  "));
        }
        if (skipIdle(s, in, in.target)) return;
        previewEffects = effectsNow(s, in); previewTitle = "선천 능력 " + in.name;
        Land l;
        landSkip = "이번에는 발동하지 않기";
        try { l = chooseLand(s, in.range, in.source, in.target, "대상 땅을 고르세요:"); }
        finally { previewEffects = null; landSkip = null; }
        if (l == null) { io.println("  " + in.name + ": 이번엔 발동 안 함"); return; }
        io.println("  대상: [" + l.id + "] " + l.def.name);
        int n = innateLevels(s, in);
        for (int i = 0; i < n; i++) {
            io.println("  -> " + (i + 1) + "단계 발동: " + in.text.get(i));
            apply(boost(in.effect.get(i), l), s, l);
        }
        if (newSpecials && special(s, "relight") && in.effect.subList(0, n).stream().anyMatch(e -> e.contains("damage"))) flare(s, l);
        if (!io.visual()) io.println("  " + in.name + " 결과: " + landLine(l).replace("\n      ", " :: "));
    }

    private static final String FLARE = "damage:2";
    /** "꺼지지 않는 눈": 선천 능력으로 피해를 준 뒤 침식이 있는 옆 땅 하나에도 피해 */
    private void flare(Spirit s, Land from) {
        List<Land> cand = new ArrayList<>();
        for (int a : from.adj) { Land x = byId.get(a); if (!frozen(x) && x.invaders() > 0) cand.add(x); }
        if (over || cand.isEmpty()) return;
        Land to; previewEffects = Collections.singletonList(FLARE); previewTitle = s.def.specialName; landSkip = "번지지 않기";
        try { to = pickLand(cand, "불이 번질 땅을 고르세요:"); }
        finally { previewEffects = null; landSkip = null; }
        if (to == null) return;
        io.println("  " + s.def.specialName + ": 불이 [" + to.id + "] " + j(to.def.name, "로") + " 번짐");
        apply(boost(FLARE, to), s, to);
    }

    /** 효과 문자열을 해결한다. s 는 null 일 수 있다(공포 카드). */
    void apply(String effect, Spirit s, Land l) {
        if (effect.contains("|")) effect = chooseAlt(effect, l);
        Land prevFear = fearLand;
        if (l != null) fearLand = l;
        try { applyOps(effect, s, l); } finally { fearLand = prevFear; }
    }
    private void applyOps(String effect, Spirit s, Land l) {
        for (String op : effect.split(";")) {
            op = op.trim(); if (op.isEmpty() || over) continue;
            String[] p = op.split(":");
            switch (p[0]) {
                case "pick": case "all": {
                    // pick:대상조건:효과...  /  all:대상조건:효과...
                    String filter = p[1];
                    String rest = op.substring(p[0].length() + p[1].length() + 2);
                    List<Land> cand = new ArrayList<>();
                    for (Land x : lands) if (matchesTarget(x, filter) && (!still(x) || filter.equals("blight"))) cand.add(x);
                    if (p[0].equals("all")) { for (Land x : cand) if (usefulFor(rest, x)) apply(rest, s, x); }
                    else {
                        // 효과가 아무 일도 하지 않는 땅은 후보에서 뺀다 (모두 빠지면 묻지 않고 없다고 알림)
                        boolean fight = fightPick && rest.startsWith("native_strike"); // 주민이 다 쓰러져 반격도 못 할 땅은 빼고, 안 싸울 수도 있게
                        List<Land> useful = new ArrayList<>(); for (Land x : cand) if (usefulFor(rest, x) && !(fight && !canStrike(x))) useful.add(x);
                        if (fight && useful.isEmpty()) { io.println("  주민이 반격할 수 있는 땅이 없음"); break; }
                        if (!useful.isEmpty()) cand = useful;
                        else if (pickOther && rest.startsWith("skip_")) { io.println("  막을 땅이 더 없음"); break; }
                        else if (noWaste && !cand.isEmpty()) { io.println("  " + nothingFor(filter, rest)); break; }
                        final String what = rest; Land x;
                        if (io.visual()) { landNoteTitle = Io.EFFECT + effectText(what).replaceAll("(주민|병정|다과회|미로|말다툼|방어|혼란|꿈조각) (\\d+)", "$1 +$2"); landNote = y -> preview(Collections.singletonList(what), y); } // 무슨 효과인지, 그 땅에서 어떻게 되는지
                        if (fight) landSkip = "안 싸우기";
                        try { x = pickLand(cand, "효과를 적용할 땅을 고르세요 (" + targetText(filter) + "):"); }
                        finally { landNote = null; landNoteTitle = null; if (fight) landSkip = null; }
                        if (x != null) apply(rest, s, x);
                    }
                    break;
                }
                case "top": {
                    // top:조건:효과  섬판마다 조건에 맞는 땅 중 침략자가 가장 강한 땅 하나 (침략자가 고름, 동점이면 번호가 작은 땅)
                    String rest = op.substring(p[0].length() + p[1].length() + 2);
                    for (int b : boardIds()) {
                        Land best = null;
                        for (Land x : lands) if (x.def.board == b && !still(x) && matchesTarget(x, p[1]) && (best == null || strength(x) > strength(best))) best = x;
                        if (best != null) { io.println("  지도판 " + b + ": [" + best.id + "] " + best.def.name); apply(rest, s, best); }
                    }
                    break;
                }
                case "add": {
                    int n = Integer.parseInt(p[2]); l.add(p[1], n);
                    io.println("  [" + l.id + "] " + kindName(p[1]) + " +" + n); ev("add", l, kindName(p[1]) + " +" + n); break;
                }
                case "beast_if_none": {
                    if (l.beasts > 0) break;
                    l.beasts++; io.println("  [" + l.id + "] 병정 +1"); ev("add", l, "병정 +1"); break;
                }
                case "beast_strike": {
                    io.tip("beasts", "병정이란?", Tips.BEASTS);
                    if (l.beasts == 0) { io.println("  [" + l.id + "] 병정 없음"); break; }
                    io.println("  [" + l.id + "] 병정 " + l.beasts + "마리가 침식을 덮칩니다."); damage(l, l.beasts * c("beast_damage") * times(p)); break;
                }
                case "damage_per_presence": damage(l, l.presence[s.idx] * Integer.parseInt(p[1])); break;
                case "spread": spread(s, l, Integer.parseInt(p[1]), Integer.parseInt(p[2])); break;
                case "damage_per_native": {
                    int d = l.natives * Integer.parseInt(p[1]);
                    io.println("  [" + l.id + "] 주민 " + l.natives + "명의 힘으로 피해 " + d); damage(l, d); break;
                }
                case "shelter": l.shelter = true; io.println("  [" + l.id + "] 이번 라운드 주민이 공격 피해를 받지 않음"); break;
                case "native_first": l.ambush = true; io.println("  [" + l.id + "] 이번 라운드 공격 전에 주민이 먼저 반격"); break;
                case "downgrade": for (int i = 0; i < Integer.parseInt(p[1]); i++) downgrade(l); break;
                case "upgrade": for (int i = 0; i < Integer.parseInt(p[1]); i++) upgrade(l); break;
                case "blight": for (int i = 0; i < Integer.parseInt(p[1]) && !over; i++) addBlight(l, true); break;
                case "plays_all": { for (Spirit x : spirits) x.nextExtraPlays += Integer.parseInt(p[1]); io.println("  다음 턴 카드 사용 +" + p[1]); break; }
                case "gain_minor_all": { for (Spirit x : spirits) { if (spirits.size() > 1) io.println("  " + x.def.name + ":"); gainPower(x, false); } break; }
                case "reclaim_all_spirits": { for (Spirit x : spirits) { x.hand.addAll(x.discard); x.discard.clear(); x.keepPlayed = reclaimPlayed; } io.println(reclaimPlayed ? "  버린 카드 모두 회수. 이번 라운드에 낸 카드도 라운드가 끝나면 손으로" : "  버린 카드 모두 회수"); break; }
                case "energy_all": {
                    int n = Integer.parseInt(p[1]);
                    for (Spirit x : spirits) { x.energy = Math.max(0, x.energy + n); }
                    io.println("  모든 수호자 에너지 " + (n >= 0 ? "+" : "") + n); break;
                }
                case "fear_lose": { int n = Math.min(fear, Integer.parseInt(p[1])); fear -= n; io.println(n == 0 ? "  모인 혼란이 없어 그대로" : "  혼란 -" + n + " (" + fear + "/" + fearCap + ")"); break; }
                case "energy_present": {
                    for (Spirit x : spirits) if (l.presence[x.idx] > 0) { x.energy += Integer.parseInt(p[1]); io.println("  " + x.def.name + " 에너지 +" + p[1] + " (이 땅에 꿈조각이 있음)"); }
                    break;
                }
                case "s_energy": { Spirit t = ally(s); t.energy += Integer.parseInt(p[1]); io.println("  " + t.def.name + " 에너지 +" + p[1]); break; }
                case "s_plays": { Spirit t = ally(s); t.nextExtraPlays += Integer.parseInt(p[1]); io.println("  " + t.def.name + " 다음 턴 카드 사용 +" + p[1]); break; }
                case "s_haste": { Spirit t = ally(s); t.haste = true; io.println("  " + t.def.name + ": 이번 턴 느린 능력도 빠르게"); break; }
                case "s_elem": {
                    Spirit t = ally(s);
                    for (Map.Entry<String, Integer> e : Data.elements(p[1]).entrySet()) t.giftElems.merge(e.getKey(), e.getValue(), Integer::sum);
                    t.recomputeElements(); io.println("  " + t.def.name + " 이번 턴 원소 +" + p[1] + " -> " + Data.elemText(t.elems)); break;
                }
                case "s_reclaim": case "reclaim": {
                    Spirit t = ally(s);
                    for (int i = 0; i < Integer.parseInt(p[1]) && !t.discard.isEmpty(); i++) {
                        List<String> l2 = new ArrayList<>(); double[] sc = new double[t.discard.size()]; String[] rs = new String[t.discard.size()];
                        for (int j = 0; j < t.discard.size(); j++) l2.add(t.discard.get(j).name);
                        reclaimScores(t, t.discard, sc, rs);
                        CardDef cd = t.discard.remove(io.choose(t.def.name + " - 회수할 카드:", l2, sc, rs)); t.hand.add(cd);
                        io.println("  " + t.def.name + ": " + cd.name + " 회수");
                    }
                    break;
                }
                case "damage": damage(l, Integer.parseInt(p[1])); break;
                case "damage_each": damageEach(l, Integer.parseInt(p[1])); break;
                case "native_strike": nativeFight(l, times(p)); break;
                case "fear": addFear(Integer.parseInt(p[1])); break;
                case "defend": l.defend += Integer.parseInt(p[1]); io.println("  [" + l.id + "] 방어 +" + p[1]); ev("defend", l, "방어 +" + p[1]); break;
                case "push": push(l, p[1], Integer.parseInt(p[2])); break;
                case "gather": gather(l, p[1], Integer.parseInt(p[2])); break;
                case "remove": removePieces(l, p[1], Integer.parseInt(p[2]), false); break;
                case "destroy": removePieces(l, p[1], Integer.parseInt(p[2]), true); break;
                case "add_native": l.natives += Integer.parseInt(p[1]); io.println("  [" + l.id + "] 주민 +" + p[1]); ev("heal", l, "주민 +" + p[1]); break;
                case "remove_blight": {
                    int n = Math.min(l.blight, Integer.parseInt(p[1]));
                    l.blight -= n; blightPool += n; if (route != null) blightPool = Math.min(blightPool, blightCap); blightCap = Math.max(blightCap, blightPool); if (n > 0) { io.println("  [" + l.id + "] 얼룩 -" + n + " (더미로 돌아감)"); ev("heal", l, "얼룩 -" + n); } break;
                }
                case "skip_build": l.skipBuild = true; io.println("  [" + l.id + "] 다음 강화 무효"); break;
                case "skip_ravage": l.skipRavage = true; io.println("  [" + l.id + "] 다음 공격 무효"); break;
                case "energy": if (s != null) { s.energy += Integer.parseInt(p[1]); io.println("  에너지 +" + p[1]); } break;
                case "add_presence": if (s != null) for (int i = 0; i < Integer.parseInt(p[1]); i++) placePresence(s, l); break;
                default: throw new IllegalStateException("알 수 없는 효과: " + op);
            }
        }
    }

    // ---------------------------------------------------------------- 능력 결과 미리보기 (상태를 바꾸지 않는 모의 계산)
    /** 대상 땅을 고르는 중인 능력의 효과 목록 (없으면 null) */
    List<String> previewEffects; String previewTitle;
    /** 고르는 중인 카드의 성지 보너스 (땅마다 성지인지 따져 미리보기에 더함) */
    String previewSacred; Spirit previewSpirit;

    /** "A|B" 효과: 둘 중 하나를 고른다. 이번 라운드 약탈될 땅이면 막는 쪽(방어/약탈 무효)을 추천. */
    String chooseAlt(String effect, Land l) {
        String[] alts = effect.split("\\|");
        boolean ravNow = l != null && beforeInvaders() && hits(l) && l.invaders() > 0 && !l.skipRavage;
        List<String> names = new ArrayList<>(); double[] sc = new double[alts.length]; String[] rs = new String[alts.length];
        for (int i = 0; i < alts.length; i++) {
            names.add(effectText(alts[i]));
            boolean guardAlt = alts[i].contains("defend") || alts[i].contains("skip_ravage");
            sc[i] = guardAlt == ravNow ? 1 : 0;
            rs[i] = guardAlt ? (ravNow ? "이번 공격을 막음" : "이번엔 공격 없음") : (ravNow ? "공격은 일어나고 다음 턴 준비" : "다음 턴 미리 줄이기");
        }
        int k = io.choose("둘 중 하나만 고르세요" + (l != null ? " ([" + l.id + "] " + l.def.name + ")" : "") + ":", names, sc, rs);
        io.println("  고른 효과: " + names.get(k));
        return alts[k];
    }

    /** 효과들을 땅 l 에 썼을 때 일어날 일을 짧은 글로. 실제 상태는 바꾸지 않는다. 선택이 필요한 부분은 가장 센 말 기준. */
    String preview(List<String> effects, Land l) { return preview(effects, l, null); }
    /** 추천용: 효과를 이 땅에 썼을 때의 가치 (0 이하 = 효과 없음/손해). 미리보기와 같은 모의 계산 */
    double outcome(List<String> effects, Land l) { double[] v = {0}; preview(effects, l, v); return v[0]; }
    /** val 이 있으면 모의 결과의 가치를 val[0] 에 넣는다 (고르기 효과는 나은 쪽) */
    String preview(List<String> effects, Land l, double[] val) {
        for (int i = 0; i < effects.size(); i++) if (effects.get(i).contains("|")) { // 고르기 효과: 고를 수 있는 쪽마다 따로
            List<String> parts = new ArrayList<>(); double best = -1e9;
            for (String alt : effects.get(i).split("\\|")) {
                List<String> e2 = new ArrayList<>(effects); e2.set(i, alt);
                double[] v = {0};
                parts.add("[" + effectText(alt) + " 고르면] " + preview(e2, l, v));
                best = Math.max(best, v[0]);
            }
            if (val != null) val[0] = best;
            return String.join(" · ", parts);
        }
        int natStart = l.natives; double tokens = 0;
        int[] inv = {l.explorers, l.towns, l.forts};
        int nat = l.natives, def = guard(l), blight = l.blight, beasts = l.beasts, strife = l.strife;
        int fear = 0, roam = 0; boolean skipB = l.skipBuild, skipR = l.skipRavage, shelter = l.shelter; // roam: 이 땅과 옆 땅 사이를 오간 침식Ⅰ
        int[] killed = new int[3]; List<String> other = new ArrayList<>();
        int[] hp = {c("explorer_hp"), c("town_hp"), c("fort_hp")};
        boolean hits = false; for (String e : effects) hits |= e.contains("damage"); // 끌어온 뒤 때리는 효과인지
        l.trimHurt();
        List<List<Integer>> rem = new ArrayList<>(); boolean hurtAny = false;
        for (int i = 0; i < 3; i++) { List<Integer> r = new ArrayList<>(); for (int w : l.hurt.get(i)) r.add(hp[i] - w); rem.add(r); }
        for (String eff : effects) for (String op : eff.split(";")) {
            op = op.trim(); if (op.isEmpty()) continue;
            String[] p = op.split(":");
            int n = p.length > 1 ? parseIntOr(p[p.length - 1], 0) : 0;
            switch (p[0]) {
                case "beast_if_none": if (beasts == 0) beasts = 1; break;
                case "damage": case "native_strike": case "damage_per_native": case "beast_strike": {
                    if (p[0].equals("native_strike") && !shelter) { // 먼저 맞고 살아남은 원주민만 싸움
                        int hit = nativeHit(l, Math.max(0, ravageDamageOf(inv[0], inv[1], inv[2], 0, 0) - def));
                        int lost = Math.min(nat, hit / c("native_hp"));
                        if (lost > 0) { nat -= lost; other.add("주민 " + lost + "명 희생"); }
                    }
                    int dmg = p[0].equals("damage") ? n : p[0].equals("native_strike") ? strikers(nat) * c("native_damage") * times(p)
                            : p[0].equals("beast_strike") ? beasts * c("beast_damage") * times(p) : nat * n;
                    simSync(rem, inv, hp);
                    while (dmg > 0 && inv[0] + inv[1] + inv[2] > 0) {
                        int k = -1;
                        for (int i = 2; i >= 0 && k < 0; i--) if (inv[i] > 0 && Collections.min(rem.get(i)) <= dmg) k = i;
                        if (k < 0) { int bestR = 99; for (int i = 2; i >= 0; i--) if (inv[i] > 0 && Collections.min(rem.get(i)) < bestR) { bestR = Collections.min(rem.get(i)); k = i; } }
                        int r = Collections.min(rem.get(k)); rem.get(k).remove(Integer.valueOf(r));
                        int used = Math.min(dmg, r); dmg -= used;
                        if (used >= r) { inv[k]--; killed[k]++; fear += fearOf(k); } else { rem.get(k).add(r - used); hurtAny = true; }
                    }
                    break;
                }
                case "damage_each": {
                    simSync(rem, inv, hp);
                    for (int i = 0; i < 3; i++) {
                        List<Integer> nr = new ArrayList<>();
                        for (int r : rem.get(i)) { if (n >= r) { inv[i]--; killed[i]++; fear += fearOf(i); } else { nr.add(r - n); hurtAny = true; } }
                        rem.set(i, nr);
                    }
                    break;
                }
                case "fear": fear += n; break;
                case "defend": def += n; break;
                case "destroy": case "remove": case "push": {
                    int cnt = parseIntOr(p[2], 0);
                    for (int k = 0; k < cnt; k++) {
                        int best = -1;
                        for (String kd : kindsFor(p[1])) { int i = Arrays.asList(KINDS).indexOf(kd); if (i >= 0 && inv[i] > 0 && i > best) best = i; }
                        if (best >= 0) {
                            inv[best]--;
                            if (p[0].equals("destroy")) { killed[best]++; fear += fearOf(best); }
                            else { if (best == 0 && p[0].equals("push")) roam++; other.add(kindName(KINDS[best]) + (p[0].equals("push") ? " 밀어냄" : " 제거")); }
                        } else if (p[1].equals("native") && nat > 0 && !p[0].equals("destroy")) { nat--; other.add("주민 이동"); }
                    }
                    break;
                }
                case "downgrade": for (int k = 0; k < n; k++) { if (inv[2] > 0) { inv[2]--; inv[1]++; other.add("침식Ⅲ을 침식Ⅱ로"); } else if (inv[1] > 0) { inv[1]--; inv[0]++; other.add("침식Ⅱ를 침식Ⅰ로"); } } break;
                case "skip_build": skipB = true; other.add("다음 강화 무효"); break;
                case "skip_ravage": skipR = true; other.add("다음 공격 무효" + (l.ambush && l.natives > 0 && beforeInvaders() && hits(l) ? " (공격이 없어 주민의 먼저 반격도 없음)" : "")); break;
                case "shelter": shelter = true; other.add("주민 보호"); break;
                case "add_native": nat += n; other.add("주민 +" + n); break;
                case "remove_blight": { int r = Math.min(blight, n); blight -= r; if (r > 0) other.add("얼룩 -" + r); break; }
                case "blight": blight += n; other.add("얼룩 +" + n); break;
                case "add": if (p[1].equals("strife")) strife += parseIntOr(p[2], 0); if (p[1].equals("beast")) beasts += parseIntOr(p[2], 0); other.add(effectText(op));
                    tokens += p[1].equals("wilds") || p[1].equals("disease") ? 0.8 : l.invaders() > 0 ? 0.8 : 0.3; break;
                case "gather": { // 옆 땅에 있는 만큼만 끌어온다
                    int have = 0; for (int a : l.adj) for (String k : kindsFor(p[1])) if (!crossesBack(byId.get(a), l, k)) have += byId.get(a).count(k);
                    int g = Math.min(n, have);
                    if (g == 0) { other.add("끌어올 " + j(kindName(p[1]), "이") + " 없음"); break; }
                    if (p[1].equals("native")) nat += g;
                    if (p[1].equals("beast")) beasts += g;
                    if (p[1].equals("explorer") && hits) { inv[0] += g; roam -= g; tokens += g * 0.8; } // 끌어온 것까지 함께 맞음 (끌어온 만큼 늘어난 건 손해로 세지 않음)
                    other.add(kindName(p[1]) + " " + g + unit(p[1]) + " 끌어오기"); tokens += 0.2; break;
                }
                default: other.add(effectText(op)); tokens += 0.3;
            }
        }
        if (val != null) val[0] = outcomeValue(l, inv, nat, natStart, def, blight, strife, fear, skipB, skipR, shelter, tokens);
        List<String> out = new ArrayList<>();
        for (int i = 2; i >= 0; i--) if (killed[i] > 0) out.add(kindName(KINDS[i]) + " " + killed[i] + " 파괴");
        if (hurtAny) out.add("남은 피해는 침식에 쌓임");
        if (fear > 0) out.add("혼란 +" + fear);
        int away = Math.min(chased(fear), inv[0] + roam + lands.stream().filter(x -> x != l && !frozen(x)).mapToInt(x -> x.explorers).sum());
        if (away > 0) out.add("혼란 카드로 침식Ⅰ " + away + " 달아남");
        if (def > guard(l)) out.add("방어 +" + (def - guard(l)));
        out.addAll(other);
        // 이번 라운드 약탈/건설에 미치는 영향
        boolean before = beforeInvaders();
        if (before && hits(l) && l.invaders() > 0) {
            int was = Math.max(0, ravageDamage(l, 0) - guard(l));
            int now = skipR ? 0 : Math.max(0, ravageDamageOf(inv[0], inv[1], inv[2], strife, blight) * twice(l) - def);
            int th = c("blight_damage");
            String t = "공격 피해 " + was + (now != was ? " -> " + now : " (그대로)");
            if (was >= th && now < th) t += ", 얼룩 막음!"; else if (now >= th) t += ", 얼룩 생김";
            out.add(t);
        }
        if (before && grows(l) && l.invaders() > 0 && !buildBlocked(l))
            out.add(inv[0] + inv[1] + inv[2] == 0 || skipB ? "강화 막음!" : "강화는 그대로 일어남");
        return out.isEmpty() ? "눈에 띄는 변화 없음" : String.join(" · ", out);
    }
    /** 모의 결과의 가치: 없앤 침식 + 혼란 + 이번/다음 공격에서 막은 얼룩 + 막은 강화 - 잃은 주민 */
    double outcomeValue(Land l, int[] inv, int nat, int natStart, int def, int blight, int strife, int fear, boolean skipB, boolean skipR, boolean shelter, double tokens) {
        double v = tokens;
        double before = l.explorers + 2.5 * l.towns + 4.0 * l.forts, after = inv[0] + 2.5 * inv[1] + 4.0 * inv[2];
        v += (before - after) * 0.8;
        v += fear * 0.6;
        v += (l.blight - blight) * 2.0;
        int th = c("blight_damage");
        int natHp = c("native_hp");
        if (!beforeInvaders()) { def = sacredGuard(l); shelter = false; } // 다음 라운드의 공격에는 이번 방어·피난처가 남지 않음
        if (hits(l) && l.invaders() > 0 && !l.skipRavage) { // 다가오는 공격
            int was = Math.max(0, ravageDamage(l, 0) - comingGuard(l));
            int now = skipR ? 0 : Math.max(0, ravageDamageOf(inv[0], inv[1], inv[2], strife, blight) * twice(l) - def);
            if (was >= th && now < th) v += 4 + (l.blight > 0 && cascades() ? 2 : 0);
            v += Math.min(was - now, 4) * 0.3;
            int dieWas = l.shelter && beforeInvaders() ? 0 : Math.min(natStart, was / natHp), dieNow = shelter ? 0 : Math.min(nat, now / natHp);
            v += (dieWas - dieNow) * 0.7;
        }
        if (grows(l) && l.invaders() > 0 && !buildBlocked(l)) { // 다가오는 강화 (= 그다음 공격)
            boolean stopped = inv[0] + inv[1] + inv[2] == 0 || skipB;
            if (stopped) v += 2.5;
        }
        if (nat < natStart) { // 반격하다 쓰러진 주민 (어차피 이번 공격에 쓰러질 주민은 빼고)
            int doomed = 0;
            if (hits(l) && !l.skipRavage && !(l.shelter && beforeInvaders()))
                doomed = Math.min(natStart, Math.max(0, ravageDamage(l, 0) - comingGuard(l)) / natHp);
            v -= Math.max(0, natStart - nat - doomed) * 1.5;
        }
        return v;
    }
    /** 모의 계산: 종류별 남은 체력 목록을 말 수에 맞춘다 (모자라면 멀쩡한 말, 넘치면 가장 멀쩡한 것부터 뺌) */
    private static void simSync(List<List<Integer>> rem, int[] inv, int[] hp) {
        for (int i = 0; i < 3; i++) {
            List<Integer> r = rem.get(i);
            while (r.size() > inv[i]) r.remove(Collections.max(r));
            while (r.size() < inv[i]) r.add(hp[i]);
        }
    }
    private int fearOf(int kindIdx) { return kindIdx == 1 ? c("fear_town") : kindIdx == 2 ? c("fear_fort") : 0; }
    private static int parseIntOr(String s, int d) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return d; } }
    /** 침식 수로 계산한 공격 피해 (앞날 계산에도 씀): 말다툼 수만큼 센 것부터 빠지고, 얼룩진 땅 규칙만큼 더함 */
    int ravageDamageOf(int e, int t, int f, int strife, int blight) {
        List<Integer> d = new ArrayList<>();
        for (int i = 0; i < f; i++) d.add(c("fort_dmg"));
        for (int i = 0; i < t; i++) d.add(c("town_dmg"));
        for (int i = 0; i < e; i++) d.add(c("explorer_dmg"));
        int skip = Math.min(strife, d.size()), sum = 0;
        for (int i = skip; i < d.size(); i++) sum += d.get(i);
        if (sum > 0 && blight > 0) sum += rule("ravage_blighted");
        return sum;
    }

    Spirit ally(Spirit s) { return allyCtx != null ? allyCtx : s != null ? s : spirits.get(0); }
    List<Integer> boardIds() { TreeSet<Integer> b = new TreeSet<>(); for (Land l : lands) b.add(l.def.board); return new ArrayList<>(b); }
    static double strength(Land l) { return l.explorers + 2.0 * l.towns + 3.0 * l.forts - l.id * 0.001; }
    void downgrade(Land l) {
        if (l.forts > 0) { l.forts--; l.towns++; io.println("  [" + l.id + "] 침식Ⅲ -> 침식Ⅱ"); ev("downgrade", l, "침식Ⅲ이 침식Ⅱ로"); }
        else if (l.towns > 0) { l.towns--; l.explorers++; io.println("  [" + l.id + "] 침식Ⅱ -> 침식Ⅰ"); ev("downgrade", l, "침식Ⅱ가 침식Ⅰ로"); }
    }
    void upgrade(Land l) {
        if (l.towns > 0) { l.towns--; l.forts++; io.println("  [" + l.id + "] 침식Ⅱ -> 침식Ⅲ"); ev("upgrade", l, "침식Ⅱ가 침식Ⅲ으로"); }
        else if (l.explorers > 0) { l.explorers--; l.towns++; io.println("  [" + l.id + "] 침식Ⅰ -> 침식Ⅱ"); ev("upgrade", l, "침식Ⅰ이 침식Ⅱ로"); }
        else io.println(l.forts > 0 ? "  [" + l.id + "] 이미 침식Ⅲ이라 그대로" : "  [" + l.id + "] 침식이 없어 그대로");
    }

    List<String> kindsFor(String type) {
        switch (type) {
            case "invader": return Arrays.asList("explorer", "town");
            case "any_invader": return Arrays.asList("explorer", "town", "fort");
            default: return Collections.singletonList(type);
        }
    }

    void push(Land l, String type, int n) {
        for (int i = 0; i < n; i++) {
            List<String> kinds = new ArrayList<>();
            for (String k : kindsFor(type)) if (l.count(k) > 0) kinds.add(k);
            if (kinds.isEmpty()) { if (i == 0) io.println("  [" + l.id + "] 밀어낼 " + kindName(type) + " 없음"); return; }
            Io.Ask ask = new Io.Ask("[" + l.id + "] 에서 밀어낼 말 (" + (i + 1) + "/" + n + "):");
            ask.labels.addAll(namesOf(kinds)); ask.skipLabel = "그만 밀어내기";
            ask.scores = new double[kinds.size()]; ask.reasons = new String[kinds.size()];
            for (int j = 0; j < kinds.size(); j++) {
                boolean nat = kinds.get(j).equals("native");
                ask.scores[j] = nat ? 0.5 : 1 + j; ask.reasons[j] = nat ? "주민을 침식 곁으로" : "이 땅 침식 줄이기";
            }
            int k = io.ask(ask);
            if (k < 0) return;
            List<Land> adj = new ArrayList<>(); for (int a : l.adj) if (!crossesBack(l, byId.get(a), kinds.get(k))) adj.add(byId.get(a));
            if (adj.isEmpty()) { io.println("  [" + l.id + "] 밀어낼 곳 없음 (지나온 지역으로는 못 밀어냄)"); return; }
            boolean nat = kinds.get(k).equals("native");
            Land to = pickLand(adj, j(kindName(kinds.get(k)), "을") + " 어디로 밀어낼까요?",
                    nat ? (x -> x.invaders() * 1.0) : (x -> -targetScore(x) - x.natives - sumPresence(x) - (x.blight > 0 ? 2 : 0)));
            l.add(kinds.get(k), -1); to.add(kinds.get(k), 1);
            io.println("  " + kindName(kinds.get(k)) + " : [" + l.id + "] -> [" + to.id + "]");
            io.event("move", l.id, to.id, kindName(kinds.get(k)) + " 밀어내기");
            if (!nat && inRule(Route.CROQUET) && route.inFront(l.id)) roll(l, to, kinds.get(k), true);
        }
    }

    void gather(Land l, String type, int n) {
        for (int i = 0; i < n; i++) {
            List<Land> src = new ArrayList<>(); List<String> kind = new ArrayList<>(); List<String> names = new ArrayList<>();
            for (int a : l.adj) {
                Land x = byId.get(a);
                for (String k : kindsFor(type)) if (x.count(k) > 0 && !crossesBack(x, l, k)) { src.add(x); kind.add(k); names.add("[" + x.id + "] " + x.def.name + "의 " + kindName(k)); }
            }
            if (src.isEmpty()) return;
            Io.Ask ask = new Io.Ask("[" + l.id + "] 로 끌어올 말 (" + (i + 1) + "/" + n + "):");
            ask.labels.addAll(names); ask.skipLabel = "그만 끌어오기";
            ask.scores = new double[names.size()]; ask.reasons = new String[names.size()];
            for (int j = 0; j < names.size(); j++) { ask.scores[j] = targetScore(src.get(j)); ask.reasons[j] = "위협 큰 땅에서 모으기"; }
            if (type.equals("native") || type.equals("beast")) aboveZero(ask.scores); // 도와줄 말을 부르는 효과: 한가한 땅에서 오는 것뿐이어도 '그만'을 권하지 않는다
            int c = io.ask(ask);
            if (c < 0) return;
            src.get(c).add(kind.get(c), -1); l.add(kind.get(c), 1);
            io.println("  " + kindName(kind.get(c)) + " : [" + src.get(c).id + "] -> [" + l.id + "]");
            io.event("move", src.get(c).id, l.id, kindName(kind.get(c)) + " 끌어오기");
        }
    }

    void removePieces(Land l, String type, int n, boolean destroy) {
        for (int i = 0; i < n; i++) {
            List<String> kinds = new ArrayList<>();
            for (String k : kindsFor(type)) if (l.count(k) > 0) kinds.add(k);
            if (kinds.isEmpty()) return;
            String k = kinds.size() == 1 ? kinds.get(0) : kinds.get(io.choose("제거할 말:", namesOf(kinds)));
            l.add(k, -1);
            io.println("  [" + l.id + "] " + kindName(k) + (destroy ? " 파괴" : " 제거"));
            ev("destroy", l, kindName(k) + (destroy ? " 파괴" : " 제거"));
            if (Arrays.asList(KINDS).contains(k)) countKill(k);
            if (destroy) fearFor(k); // 제거는 혼란을 주지 않음
        }
    }
    static List<String> namesOf(List<String> kinds) { List<String> o = new ArrayList<>(); for (String k : kinds) o.add(kindName(k)); return o; }

    void fearFor(String kind) {
        if (kind.equals("town")) addFear(c("fear_town"));
        if (kind.equals("fort")) addFear(c("fear_fort"));
    }

    /**
     * 능력·반격 피해 (원작 방식): 플레이어가 침략자마다 나눠 준다. 받은 피해는 라운드 끝까지 남아 다음 피해와 합쳐진다.
     * 모두 쓰러뜨릴 만큼이거나 한 종류만 있으면 자동, 아니면 한 마리씩 대상을 묻는다 (첫 선택지 = 추천대로 나머지 배분).
     */
    void damage(Land l, int dmg) {
        if (dmg <= 0 || l.invaders() == 0) { if (dmg > 0) io.println("  (남은 피해 " + dmg + ": 맞을 침식 없음)"); return; }
        io.println("  [" + l.id + "] 침식에 피해 " + dmg);
        int[] hp = hpArr();
        boolean auto = false, tight = stackTight(l);
        while (dmg > 0 && l.invaders() > 0) {
            l.trimHurt();
            int total = 0; List<Integer> kinds = new ArrayList<>();
            for (int i = 2; i >= 0; i--) {
                int n = l.count(KINDS[i]); if (n == 0) continue;
                kinds.add(i); total += n * hp[i]; for (int w : l.hurt.get(i)) total -= w;
            }
            int rec = recommendTarget(l, dmg, hp, tight);
            int k = rec;
            if (!auto && dmg < total && kinds.size() > 1) {
                io.tip("damage", "피해 나누기", Tips.DAMAGE);
                Io.Ask a = new Io.Ask("[" + l.id + "] " + l.def.name + ": " + j("피해 " + dmg, "을") + " 줄 침식");
                a.labels.add("추천대로 나머지 나누기");
                for (int i : kinds) {
                    int r = hp[i] - l.worstHurt(i);
                    a.labels.add(kindName(KINDS[i]) + " (남은 체력 " + r + "/" + hp[i] + (r <= dmg ? ", 쓰러뜨림" : "") + ")");
                }
                a.scores = new double[a.labels.size()]; a.reasons = new String[a.labels.size()];
                a.scores[0] = 10; a.reasons[0] = tight && stackPick(l, dmg, hp) >= 0 ? "침식Ⅱ·Ⅲ " + rule("loss_buildings") + "개면 패배: 개수부터 줄이기" : "쓰러뜨릴 수 있는 가장 큰 것부터";
                for (int j = 0; j < kinds.size(); j++) if (kinds.get(j) == rec) { a.scores[j + 1] = 5; a.reasons[j + 1] = a.reasons[0]; }
                int pick = io.ask(a);
                if (pick <= 0) auto = true; else k = kinds.get(pick - 1);
            }
            int w = l.worstHurt(k), r = hp[k] - w, used = Math.min(dmg, r);
            dmg -= used;
            if (w > 0) l.hurt.get(k).remove(Integer.valueOf(w));
            if (used >= r) {
                l.add(KINDS[k], -1); fearFor(KINDS[k]); countKill(KINDS[k]);
                io.println("    " + kindName(KINDS[k]) + " 파괴");
                ev("destroy", l, kindName(KINDS[k]) + " 파괴");
            } else {
                l.hurt.get(k).add(w + used);
                io.println("    " + kindName(KINDS[k]) + " 피해 " + used + " (남은 체력 " + (r - used) + ", 라운드 끝까지 유지)");
                ev("hurt", l, kindName(KINDS[k]) + " 피해 " + used);
            }
        }
    }
    int[] hpArr() { return new int[]{c("explorer_hp"), c("town_hp"), c("fort_hp")}; }

    /** 예보용: 이번 침략자 단계의 약탈(+원주민 반격) 뒤 남을 침략자 {정찰대, 마을, 요새}. 받은 피해는 반영, 이벤트는 모름. */
    int[] afterRavage(Land l) {
        int[] cnt = {l.explorers, l.towns, l.forts};
        int[][] hurt = hurtArr(l);
        boolean ravaged = !ravageDone && beforeInvaders() && hits(l) && !l.skipRavage;
        if (!ravaged) return cnt;
        int nat = l.natives, nd = c("native_damage");
        if (l.ambush && nat > 0) simKill(cnt, hurt, nat * nd);
        if (rule("beast_defend") > 0 && l.beasts > 0) simKill(cnt, hurt, l.beasts * rule("beast_defend"));
        if (cnt[0] + cnt[1] + cnt[2] == 0) return cnt;
        int real = Math.max(0, ravageDamageOf(cnt[0], cnt[1], cnt[2], l.strife, l.blight) * twice(l) - guard(l));
        int toNat = nativeHit(l, real);
        if (!l.shelter) nat -= Math.min(nat, toNat / c("native_hp"));
        if (nat > 0) simKill(cnt, hurt, nat * nd);
        return cnt;
    }
    /** 추천 배분(쓰러뜨릴 수 있는 가장 큰 것부터)을 흉내 낸 피해 계산 */
    private void simKill(int[] cnt, int[][] hurt, int dmg) {
        int[] hp = hpArr();
        while (dmg > 0) {
            int k = -1;
            for (int i = 2; i >= 0 && k < 0; i--) if (cnt[i] > 0 && hp[i] - maxOf(hurt[i], cnt[i]) <= dmg) k = i;
            if (k < 0) return; // 남은 피해로는 아무것도 못 쓰러뜨림 (예보에서는 무시)
            int idx = idxMax(hurt[k], cnt[k]); dmg -= hp[k] - hurt[k][idx];
            hurt[k][idx] = hurt[k][cnt[k] - 1]; hurt[k][cnt[k] - 1] = 0; cnt[k]--;
        }
    }
    private static int maxOf(int[] a, int n) { int m = 0; for (int i = 0; i < n; i++) m = Math.max(m, a[i]); return m; }
    private static int idxMax(int[] a, int n) { int b = 0; for (int i = 1; i < n; i++) if (a[i] > a[b]) b = i; return b; }
    /** 이번 라운드에 이미 공격이 끝난 땅 (피해 예고를 더 보여 주지 않음) */
    private final Set<Land> ravaged = new HashSet<>();
    /**
     * 지금 그대로면 다가올 공격이 이 땅에 할 일 {방어 뺀 피해, 얼룩 생김 0/1, 잃을 주민}. 공격이 없거나 이미 끝났으면 null.
     * 느린 능력 단계에서는 다음 라운드의 공격이다 (방어·피난처·매복은 라운드 끝에 사라지므로 빼고 센다).
     */
    int[] ravageAhead(Land l) {
        if (!hits(l) || l.invaders() == 0 || l.skipRavage) return null;
        boolean now = beforeInvaders();
        if (now && ravaged.contains(l)) return null;
        int[] cnt = {l.explorers, l.towns, l.forts};
        if (now) {
            int[][] hurt = hurtArr(l);
            if (l.ambush && l.natives > 0) simKill(cnt, hurt, l.natives * c("native_damage"));
            if (rule("beast_defend") > 0 && l.beasts > 0) simKill(cnt, hurt, l.beasts * rule("beast_defend"));
        }
        int real = Math.max(0, ravageDamageOf(cnt[0], cnt[1], cnt[2], l.strife, l.blight) * twice(l) - (now ? guard(l) : sacredGuard(l)));
        int lost = now && l.shelter ? 0 : Math.min(l.natives, nativeHit(l, real) / c("native_hp"));
        return new int[]{real, real >= c("blight_damage") ? 1 : 0, lost};
    }
    /** 종류마다 침식 하나하나가 이번 라운드에 받은 피해 */
    private int[][] hurtArr(Land l) {
        int[] cnt = {l.explorers, l.towns, l.forts}; int[][] hurt = new int[3][];
        l.trimHurt();
        for (int i = 0; i < 3; i++) { hurt[i] = new int[cnt[i]]; int j = 0; for (int w : l.hurt.get(i)) if (j < cnt[i]) hurt[i][j++] = w; }
        return hurt;
    }
    /** 예보: 이 땅은 건설 차례지만 약탈·반격 뒤 침략자가 남지 않아 건설이 없을 것 */
    boolean buildFizzles(Land l) {
        if (ravageDone || !beforeInvaders() || !grows(l) || l.invaders() == 0) return false;
        int[] a = afterRavage(l); return a[0] + a[1] + a[2] == 0;
    }
    /** 추천 대상: 쓰러뜨릴 수 있는 가장 큰 침략자, 없으면 가장 덜 남은 침략자(같으면 큰 쪽) */
    int recommendTarget(Land l, int dmg, int[] hp, boolean tight) {
        int best = tight ? stackPick(l, dmg, hp) : -1, bestR = 99;
        if (best >= 0) return best;
        for (int i = 2; i >= 0; i--) if (l.count(KINDS[i]) > 0 && hp[i] - l.worstHurt(i) <= dmg) return i;
        for (int i = 2; i >= 0; i--) if (l.count(KINDS[i]) > 0) { int r = hp[i] - l.worstHurt(i); if (r < bestR) { bestR = r; best = i; } }
        return best;
    }

    /** "한 땅에 침식Ⅱ·Ⅲ n개면 패배" 규칙에서 그 수까지 3개 이하로 남은 땅 (피해를 나누기 시작할 때 한 번 판단) */
    private boolean stackTight(Land l) { return stackSplit && rule("loss_buildings") > 0 && l.towns + l.forts >= rule("loss_buildings") - 3; }
    /** 침식Ⅱ·Ⅲ을 가장 많이 줄이는 대상 (같으면 큰 것). 쓰러뜨릴 수 있는 것이 없으면 -1 */
    private int stackPick(Land l, int dmg, int[] hp) {
        List<Integer> left = new ArrayList<>();
        for (int i = 1; i <= 2; i++) for (int n = 0; n < l.count(KINDS[i]); n++) left.add(hp[i] - (n < l.hurt.get(i).size() ? l.hurt.get(i).get(n) : 0));
        int most = killsWith(left, dmg);
        for (int i = 2; i >= 1 && most > 0; i--) {
            if (l.count(KINDS[i]) == 0) continue;
            int r = hp[i] - l.worstHurt(i);
            if (r > dmg) continue;
            List<Integer> rest = new ArrayList<>(left); rest.remove(Integer.valueOf(r));
            if (1 + killsWith(rest, dmg - r) == most) return i;
        }
        return -1;
    }
    /** 피해 dmg 로 쓰러뜨릴 수 있는 최대 개수 (남은 체력이 적은 것부터) */
    private static int killsWith(List<Integer> left, int dmg) {
        List<Integer> s = new ArrayList<>(left); Collections.sort(s);
        int n = 0; for (int r : s) if ((dmg -= r) >= 0) n++; else break;
        return n;
    }

    /** 모든 침략자에게 각각 피해 (받은 피해와 합쳐짐) */
    void damageEach(Land l, int dmg) {
        int[] hp = hpArr();
        io.println("  [" + l.id + "] 모든 침식에 각각 피해 " + dmg);
        l.trimHurt();
        for (int i = 0; i < 3; i++) {
            int n = l.count(KINDS[i]); if (n == 0) continue;
            List<Integer> ws = new ArrayList<>(l.hurt.get(i)); while (ws.size() < n) ws.add(0);
            l.hurt.get(i).clear();
            int dead = 0;
            for (int w : ws) {
                if (w + dmg >= hp[i]) { dead++; l.add(KINDS[i], -1); fearFor(KINDS[i]); countKill(KINDS[i]); }
                else l.hurt.get(i).add(w + dmg);
            }
            if (dead > 0) { io.println("    " + kindName(KINDS[i]) + " " + dead + " 파괴"); ev("destroy", l, kindName(KINDS[i]) + " " + dead + " 파괴"); }
            if (dead < n) io.println("    " + kindName(KINDS[i]) + " " + (n - dead) + " 피해 " + dmg + " (라운드 끝까지 유지)");
        }
    }

    // ---------------------------------------------------------------- 공포
    void addFear(int n) {
        if (n <= 0) return;
        fear += n; totalFearGained += n; rFear += n;
        io.tip("fear", "혼란이란?", Tips.FEAR);
        io.println("  혼란 +" + n + " (" + fear + "/" + fearCap + ")");
        io.event("fear", fearLand != null ? fearLand.id : -1, -1, "혼란 +" + n);
        if (fearLand != null && c("fear_scare") > 0) { // 한 땅에 공포가 몰리면 침략자가 겁먹음
            Land fl = fearLand; int before = fl.fearHere; fl.fearHere += n;
            if (before < c("fear_scare") && fl.fearHere >= c("fear_scare") && !fl.skipBuild && fl.invaders() > 0) {
                fl.skipBuild = true;
                io.tip("scared", "겁먹은 땅", Tips.scared(c("fear_scare")));
                io.println("  [" + fl.id + "] " + fl.def.name + ": 혼란 " + fl.fearHere + ", 침식이 겁먹어 다음 강화를 건너뜀");
                ev("blocked", fl, "겁먹음: 다음 강화 건너뜀");
            }
        }
        while (fear >= fearCap && !over) {
            fear -= fearCap;
            if (terrorDeck.isEmpty()) break;
            pendingTerror.add(terrorDeck.remove(0));
            int lvBefore = terrorLevel();
            terrorEarned++; rTerror++;
            if (newSpecials) for (Spirit s : spirits) if (special(s, "fog")) fleeing += SMILE_CHASE;
            io.tip("terror_card", "혼란 카드 획득", Tips.terrorCard(this));
            if (terrorLevel() > lvBefore && !goalFixed()) io.tip("terror" + terrorLevel(), "혼란 단계 " + terrorLevel() + "!", route != null && !route.atCenter() ? "지역 되찾기가 쉬워졌어요.\n이제 " + winGoalName() + "만 없애면 다음 지역이 열려요." : Tips.level(winGoalName()));
            io.println("  ** 혼란 카드 획득! (총 " + terrorEarned + "장, 혼란 단계 " + terrorLevel() + ")");
            io.event("terror", -1, -1, "혼란 카드 획득!");
            if (terrorDeck.isEmpty() && route != null) refillTerror(); // 길 고르기: 덱이 비면 다시 섞고, 바로 이기지 않음
            else if (terrorDeck.isEmpty()) { end(true, "혼란 카드를 모두 모았어요. 침식들이 나라를 떠나요!"); }
        }
    }
    private List<TerrorDef> routeTerrors;
    /** 길 고르기: 혼란 덱을 (다시) 채움. 몇 번째 섞기인지는 모은 장수로 정해짐 */
    private void refillTerror() { terrorDeck.clear(); terrorDeck.addAll(route.terrorOrder(routeTerrors, terrorEarned / routeTerrors.size())); }
    int terrorLevel() { return terrorEarned >= c("terror_level3_at") ? 3 : terrorEarned >= c("terror_level2_at") ? 2 : 1; }
    /** 혼란 단계가 올라도 승리 조건이 쉬워지지 않는 곳 (길 고르기의 토끼굴) */
    boolean goalFixed() { return route != null && route.endAll && route.atCenter(); }
    /** 승리 조건을 정하는 단계 */
    int goalLevel() { return goalFixed() ? 1 : terrorLevel(); }
    /** 지금 승리 조건에서 남은 것: 이름과 개수 */
    String winGoalName() { int lv = goalLevel(); return lv == 1 ? "침식" : lv == 2 ? "침식Ⅱ·침식Ⅲ" : "침식Ⅲ"; }
    int winGoalLeft() { return winGoalLeft(goalLevel()); }
    /** 공포 단계 lv 의 승리 조건에서 지금 남은 개수 (승리 사다리 표시용) */
    int winGoalLeft(int lv) {
        int n = 0;
        for (Land l : lands) if (!frozen(l)) n += lv == 1 ? l.invaders() : lv == 2 ? l.towns + l.forts : l.forts;
        return n;
    }
    String winText() {
        if (route != null && !route.atCenter()) return route.front().name + "에 " + winGoalName() + "이 하나도 없으면 다음 지역이 열림";
        switch (goalLevel()) {
            case 1: return "나라에 침식이 하나도 없으면 승리";
            case 2: return "나라에 침식Ⅱ/침식Ⅲ이 없으면 승리";
            default: return "나라에 침식Ⅲ이 없으면 승리";
        }
    }

    /** 카드 내기 끝: 바로 넘어가지 않고 '턴 넘기기'를 직접 누르게 한다. 낸 카드를 눌러 취소하면 그 카드 번호(0부터), 넘기면 -1 */
    int confirmEnd(Spirit s, String why) {
        if (!io.visual()) return -1;
        Io.Ask a = new Io.Ask(why + ". 낸 카드를 확인하고 턴을 넘기세요:");
        a.kind = Io.KIND_DONE; a.labels.add("턴 넘기기"); a.ids = new ArrayList<>(); a.ids.add("");
        List<Double> sc = new ArrayList<>(); sc.add(1.0); List<String> rs = new ArrayList<>(); rs.add("");
        addCancels(s, a, sc, rs);
        a.scores = sc.stream().mapToDouble(Double::doubleValue).toArray(); a.reasons = rs.toArray(new String[0]);
        int k = io.ask(a);
        return k <= 0 ? -1 : k - 1;
    }

    /** 화면에서만: 이번 턴에 낸 카드를 다시 눌러 취소하는 선택지 (id 앞에 CANCEL). 봇·콘솔에는 없음 */
    public static final String CANCEL = "~";
    void addCancels(Spirit s, Io.Ask a, List<Double> sc, List<String> rs) {
        if (!io.visual()) return;
        for (CardDef cd : s.played) { a.labels.add("낸 카드 취소: " + cd.name); a.ids.add(CANCEL + cd.id); if (a.notes != null) a.notes.add(null); sc.add(-1000.0); rs.add("이 카드 내기 취소"); }
    }

    /** 낸 카드 i번째를 손패로 되돌리고 에너지를 돌려준다. 돌려받은 사용 횟수(1)를 돌려준다 */
    int cancelPlayed(Spirit s, int i) {
        CardDef cd = s.played.remove(i);
        s.hand.add(cd); s.energy += cd.cost;
        s.recomputeElements();
        io.println(cd.name + " 내기 취소" + (cd.cost > 0 ? " (에너지 +" + cd.cost + ")" : ""));
        return 1;
    }

    /** 단계 시작 알림 (화면용 연출). modal = 눌러서 닫는 창, 아니면 지도 위 띠. 글: "modal|제목|줄\n줄" */
    void phaseFx(boolean modal, String title, String lines) {
        io.event("phase", -1, -1, (modal ? "modal" : "banner") + "|" + title + "|" + lines);
    }

    // ---------------------------------------------------------------- 침략자 단계
    void invaderPhase() {
        current = null;
        phase = "invader";
        phaseFx(true, "앨리스의 차례", (round >= c("events_from") && c("events") > 0 ? "이벤트, " : "") + "혼란 카드, 공격, 강화, 등장 순서\n공격: " + (ravageSlot == null ? "없음" : slotText(ravageSlot)) + "\n강화: " + (buildSlot == null ? "없음" : slotText(buildSlot))
                + (!deckStage.isEmpty() && lateExtra(deckStage.get(0)) > 0 ? "\n후반 몰아치기: 등장마다 침식Ⅰ +" + lateExtra(deckStage.get(0)) : ""));
        io.println("\n====== 앨리스의 차례 ======");
        tut("invader", Tutorial.INVADER);
        if (!io.visual()) { io.println(forecast()); io.pause(); }
        // 이벤트 (첫 라운드 제외)
        blightRoundEffect(); if (checkEnd()) return;
        if (round >= c("events_from") && c("events") > 0 && !allEvents.isEmpty() && (route == null || !route.second)) { drawEvent(); if (checkEnd() || regionDone()) return; }
        // 공포 카드
        while (!pendingTerror.isEmpty() && !over) {
            TerrorDef t = pendingTerror.remove(0);
            int lv = terrorLevel();
            io.println("\n혼란 카드 [" + t.name + "] 단계 " + lv + ": " + t.text[lv - 1]);
            io.tip("terror_resolve", "혼란 카드 발동", Tips.TERROR_RESOLVE);
            io.pauseStep("혼란 카드: " + t.name);
            apply(t.effect[lv - 1], null, null);
            if (checkEnd()) return;
            chooseReward(); if (checkEnd() || regionDone()) return;
        }
        // 약탈 -> 건설 -> 탐험
        // 현실 카드와 현실화가 같은 땅에 겹쳐도, 이번 라운드의 공격(강화)을 막아 둔 땅이면 둘 다 막힌다
        Land focus = realityLand(FOCUS); boolean held = focus != null && hitsTwice(focus) && focus.skipRavage;
        if (ravageSlot != null) { io.println("\n-- 공격: " + slotText(ravageSlot)); for (Land l : lands) if (matchesCard(l, ravageSlot)) { ravage(l); if (over) return; } }
        if (focus != null) { io.println("\n-- 현실화 집중: " + focus.def.name); route.reality = -1; if (held) focus.skipRavage = true; ravage(focus); if (over) return; }
        if (ravageSlot != null || focus != null) { ravageDone = true; io.pauseStep("공격 결과"); }
        if (regionDone()) { ravageSlot = null; return; } // 공격은 끝났고, 못 한 강화는 다음 라운드로
        Land target = realityLand(BUILD); held = target != null && buildSlot != null && matchesCard(target, buildSlot) && buildBlocked(target);
        if (buildSlot != null) { io.println("\n-- 강화: " + slotText(buildSlot)); for (Land l : lands) if (matchesCard(l, buildSlot)) build(l); }
        if (target != null) { io.println("\n-- 현실화 지정: " + target.def.name); route.reality = -1; if (held) target.skipBuild = true; build(target); }
        if (checkEnd()) return;
        if (invaderDeck.isEmpty()) {
            if (rule("win_deck_out") > 0) end(true, "마지막 현실 카드까지 버텼어요. 침식이 물러가요!");
            else end(false, "현실 덱이 바닥났어요. 시간 안에 지키지 못했어요.");
            return;
        }
        String card = invaderDeck.remove(0);
        curStage = deckStage.remove(0); if (route != null) route.deckOf.remove(0);
        if (lateExtra(curStage) > 0) io.tip("late", "현실 " + curStage + "단계", Tips.LATE);
        io.event("draw_invader", -1, -1, slotText(card) + (exploreTargets(card).isEmpty() ? ": 길이 끊겨서 침식이 못 들어와요|" : " 지형에 침식이 들어와요|") + (invaderDeck.size() + 1) + "|" + slotText(card));
        explore(card);
        if (curStage == 2 && !escalations.isEmpty()) {
            io.println("\n-- 현실 확대! (" + (adversary != null ? adversary.name : "규칙") + ") " + (adversary != null ? adversary.escalationText : ""));
            for (String e : escalations) apply(e, null, null);
            if (checkEnd()) return;
        }
        Land forced = realityLand(FORCE);
        if (forced != null) {
            io.println("\n-- 강제 현실화: " + forced.def.name); route.reality = -1;
            int n = mazed(forced) ? 0 : scared(forced, route.realityExplorers); if (n > 0) arrive(forced, n);
        }
        ravageSlot = buildSlot; buildSlot = card;
        io.pauseStep("강화·등장 결과");
    }

    /** 이번 라운드에 공격받는 / 강화되는 땅: 현실 카드의 지형이거나 현실화 능력이 고른 땅 */
    boolean hits(Land l) { return ravageSlot != null && matchesCard(l, ravageSlot) || l == realityLand(FOCUS); }
    boolean grows(Land l) { return buildSlot != null && matchesCard(l, buildSlot) || l == realityLand(BUILD); }
    boolean hitsTwice(Land l) { return l == realityLand(FOCUS) && ravageSlot != null && matchesCard(l, ravageSlot); }
    boolean matchesCard(Land l, String card) {
        if (frozen(l)) return false; // 길 고르기: 지나온 지역은 멈춰 있음
        for (String t : card.split("\\+")) {
            t = t.trim();
            if (t.equals("경계") ? l.def.coastal : l.def.terrain.equals(t)) return true;
        }
        return false;
    }

    /** 후반 압박이 켜지는 라운드. 옛 기록은 처음부터 (lateDelay 끔) */
    int lateFrom() { return lateDelay ? c("late_explore_from_round") : 0; }

    /** 지금 라운드에 stage 단계 현실 카드로 등장할 때 땅마다 더 오는 침식Ⅰ */
    int lateExtra(int stage) { return stage >= c("late_explore_stage") && round >= lateFrom() ? c("late_explore_extra") : 0; }

    /** 이 현실 카드로 침식이 들어올 수 있는 땅: 경계이거나, 그 땅이나 옆 땅에 침식Ⅱ·Ⅲ이 있는 곳 (비면 아무 데도 못 들어옴) */
    private List<Land> exploreTargets(String card) {
        List<Land> targets = new ArrayList<>();
        for (Land l : lands) {
            if (!matchesCard(l, card)) continue;
            boolean src = l.def.coastal || l.hasBuilding();
            for (int a : l.adj) if (byId.get(a).hasBuilding() && !frozen(byId.get(a))) src = true;
            if (src) targets.add(l);
        }
        return targets;
    }

    void explore(String card) {
        io.println("\n-- 등장: " + slotText(card));
        List<Land> targets = exploreTargets(card);
        boolean moreExplore = route != null && route.trait(route.front()).threat.equals(Route.EXPLORE); // 거친 지역: 첫 땅에 1개 더
        for (Land l : targets) {
            if (mazed(l)) continue;
            int n = 1 + (l.def.coastal ? rule("explore_coastal_extra") : 0) + lateExtra(curStage) + (route != null && route.late(round) ? route.lateExtra : 0); // 후반 압박 (기본 침략 3단계부터)
            if (threatFirst && moreExplore && l == targets.get(0)) n++;
            n = scared(l, n); if (n <= 0) continue;
            if (!threatFirst && moreExplore && l == targets.get(0)) n++;
            arrive(l, n);
        }
        if (targets.isEmpty()) io.println("  (길이 끊겨서 침식이 못 들어옴)");
    }
    /** 미로가 등장을 막는지 (막으면 미로 1개가 사라짐) */
    private boolean mazed(Land l) {
        if (l.wilds <= 0) return false;
        io.tip("wilds", "미로", Tips.WILDS); l.wilds--; io.println("  [" + l.id + "] " + l.def.name + " : 미로에 막혀 등장 실패 (미로 1 제거)"); ev("blocked", l, "미로가 등장을 막음"); return true;
    }
    /** 병정이 침식Ⅰ 1개를 쫓아내고 함께 사라짐. 남은 등장 수를 돌려준다 */
    private int scared(Land l, int n) {
        if (l.beasts <= 0 || c("beast_scare") <= 0) return n;
        io.tip("beasts", "병정이란?", Tips.BEASTS); l.beasts--;
        io.println("  [" + l.id + "] " + l.def.name + ": 병정이 침식Ⅰ 1개를 쫓아내고 사라짐"); ev("blocked", l, "병정이 침식Ⅰ을 쫓아냄"); return n - 1;
    }
    private void arrive(Land l, int n) { l.explorers += n; io.println("  [" + l.id + "] " + l.def.name + "에 침식Ⅰ " + n + " 도착"); ev("explore", l, "침식Ⅰ +" + n); }

    void build(Land l) {
        if (l.invaders() == 0) return;
        if (l.skipBuild) { l.skipBuild = false; io.println("  [" + l.id + "] 강화 막힘"); ev("blocked", l, "강화 막힘"); return; }
        if (l.disease > 0) { io.tip("disease", "다과회", Tips.DISEASE); l.disease--; io.println("  [" + l.id + "] 다과회: 강화 막힘 (다과회 -1)"); ev("blocked", l, "다과회가 강화를 막음"); return; }
        Spirit fog = specialHere(l, "fog");
        if (fog != null) { io.println("  [" + l.id + "] " + fog.def.specialName + ": 강화하다 겁먹음"); Land pf = fearLand; fearLand = l; addFear(1); fearLand = pf; }
        int times = rule("build_twice_at") > 0 && l.towns + l.forts >= rule("build_twice_at") ? 2 : 1;
        for (int i = 0; i < times; i++) {
            if (l.towns <= l.forts) { l.towns++; io.println("  [" + l.id + "] " + l.def.name + "에 침식Ⅱ 강화"); ev("build", l, "침식Ⅱ 강화"); }
            else { l.forts++; io.println("  [" + l.id + "] " + l.def.name + "에 침식Ⅲ 강화"); ev("build", l, "침식Ⅲ 강화"); }
        }
    }

    void ravage(Land l) {
        if (l.invaders() == 0) { if (blightThreat.contains(l)) { rPrevented++; io.println("  [" + l.id + "] 침식이 없어 공격 없음"); ev("prevented", l, "공격 없음"); } return; }
        if (l.skipRavage) { l.skipRavage = false; if (blightThreat.contains(l)) rPrevented++; io.println("  [" + l.id + "] 공격 막힘"); ev("prevented", l, "공격 막힘"); return; }
        if (l.ambush && l.natives > 0) {
            io.println("  [" + l.id + "] 주민 " + l.natives + "명이 매복해 먼저 반격!"); damage(l, l.natives * c("native_damage"));
        }
        if (rule("beast_defend") > 0 && l.beasts > 0) {
            io.println("  [" + l.id + "] 병정 " + l.beasts + "마리가 땅을 지킵니다!"); damage(l, l.beasts * rule("beast_defend"));
        }
        if (l.invaders() == 0) { if (blightThreat.contains(l)) rPrevented++; io.println("  [" + l.id + "] 침식이 다 쓰러져 공격 없음"); return; }
        int usedStrife = Math.min(l.strife, l.invaders());
        int dmg = ravageDamage(l, 0);
        if (usedStrife > 0) { io.tip("strife", "말다툼", Tips.STRIFE); l.strife -= usedStrife; io.println("  [" + l.id + "] 말다툼: 침식 " + usedStrife + "개가 공격에서 빠짐"); ev("blocked", l, "말다툼: 침식 " + usedStrife + "개 공격 빠짐"); }
        int g = guard(l), real = Math.max(0, dmg - g);
        boolean makesBlight = real >= c("blight_damage");
        io.println("  [" + l.id + "] " + l.def.name + " 공격! 피해 " + dmg + (g > 0 ? " - 방어 " + g + (sacredGuard(l) > 0 ? "(거점 " + sacredGuard(l) + " 포함)" : "") + " = " + real : "")
                + (makesBlight ? "" : " → 얼룩 없음" + (blightThreat.contains(l) ? " (막음!)" : "")));
        ravaged.add(l);
        ev("ravage", l, "공격! 피해 " + real);
        Spirit guard = specialHere(l, "rootguard"); // 공격이 시작될 때 꿈조각이 있었으면, 이 공격으로 꿈조각이 부서져도 주민을 지킨다 (예보와 같게)
        if (makesBlight) addBlight(l, true);
        else if (blightThreat.contains(l)) { rPrevented++; ev("prevented", l, "얼룩 막음!"); }
        if (!wardFirst) guard = specialHere(l, "rootguard");
        if (over) return;
        int toNatives = real;
        if (guard != null && l.natives > 0 && real > 0) { toNatives = Math.max(0, real - ROOTGUARD); io.println("    " + guard.def.specialName + ": 주민이 받는 피해 -" + ROOTGUARD); }
        int killed = l.shelter ? 0 : Math.min(l.natives, toNatives / c("native_hp"));
        if (l.shelter && l.natives > 0) io.println("    주민은 피난처에 숨어 무사");
        if (killed > 0) { l.natives -= killed; rNativesLost += killed; totalNativesLost += killed; io.println("    주민 " + killed + "명 희생"); ev("native_lost", l, "주민 " + killed + "명 희생"); }
        // 짐승도 약탈에 휘말림 (피해 2마다 1마리)
        int bk = Math.min(l.beasts, Math.max(0, real - killed * c("native_hp")) / 2);
        if (bk > 0) { l.beasts -= bk; io.println("    병정 " + bk + "마리 쓰러짐"); }
        if (l.natives > 0) { io.println("    살아남은 주민 " + l.natives + "명이 반격!"); ev("strike", l, "주민 반격!"); damage(l, l.natives * c("native_damage")); }
    }

    /** 효과 첫 동작이 이 땅에서 실제로 무언가를 하는지 (공포 카드·이벤트의 땅 후보 거르기) */
    boolean usefulFor(String effect, Land x) {
        String[] p = effect.split(";")[0].trim().split(":");
        switch (p[0]) {
            case "remove": case "destroy": case "push": {
                for (String k : kindsFor(p[1])) if (x.count(k) > 0) return true;
                return false;
            }
            case "damage": case "damage_each": case "damage_per_presence": return x.invaders() > 0;
            case "skip_ravage": return x.invaders() > 0 && !(pickOther && x.skipRavage); // 이미 막은 땅을 또 고르지 않게
            case "skip_build": return x.invaders() > 0 && !(pickOther && x.skipBuild);
            case "downgrade": return x.towns + x.forts > 0;
            case "native_strike": case "damage_per_native": return x.natives > 0 && x.invaders() > 0;
            case "beast_strike": return x.beasts > 0 && x.invaders() > 0;
            case "remove_blight": return x.blight > 0;
            default: return true;
        }
    }

    /** 땅을 고르는 효과를 쓸 곳이 하나도 없을 때의 안내 ("제거할 침식Ⅰ 없음") */
    private static String nothingFor(String filter, String effect) {
        String[] p = effect.split(";")[0].trim().split(":");
        String where = filter.equals("coastal") ? "경계 땅에 " : "";
        String verb = p[0].equals("remove") ? "제거할" : p[0].equals("destroy") ? "처치할" : p[0].equals("push") ? "밀어낼" : null;
        if (verb == null) return where + "효과를 쓸 땅이 없음";
        return where + verb + " " + (p[1].equals("invader") ? "침식Ⅰ/침식Ⅱ" : kindName(p[1])) + " 없음";
    }

    /** 고유 규칙 rootguard: 그 수호자의 꿈조각이 있는 땅은 주민이 받는 피해가 이만큼 줄어든다 */
    private static final int ROOTGUARD = 2;
    /** "내 백성"을 꿈조각이 부서지기 전에 재는지 (예전 저장은 부서진 뒤에 재서 예보와 달랐음) */
    boolean wardFirst = true;
    /** 거친 지역의 "등장 때마다 1개 더"를 병정이 쫓아내기 전에 더하는지 (예전 저장은 병정이 있으면 통째로 사라졌음) */
    boolean threatFirst = true;
    /** "땅 두 곳의 강화 무효"가 같은 땅을 두 번 고르지 않는지 (예전 저장은 고를 수 있었음) */
    boolean pickOther = true;
    /** 혼란 카드 "주민의 결의"가 반격할 수 있는 땅만 내밀고 안 싸울 수도 있는지 (예전 저장은 아니었음) */
    boolean fightPick = true;
    /** 혼란 카드·이벤트가 효과를 쓸 땅이 없으면 묻지 않고, 에너지가 모자라면 에너지를 내는 선택지를 못 고르는지 (예전 저장은 헛쓰이거나 공짜로 냈음) */
    boolean noWaste = true;
    /** 카드·선천 능력이 어느 땅에 써도 아무 일이 없으면 땅을 묻지 않는지 (예전 저장은 물었음) */
    boolean noIdle = true;
    /** 길 고르기에서 침식을 지나온 지역으로 못 옮기는지 (예전 저장은 옮길 수 있었음) */
    boolean keepAhead = true;
    /** 길 고르기의 거래에서 오는 침식을 새 지역에만 놓는지 (예전 저장은 방금 되찾은 지역에도 놓았음) */
    boolean dealAhead = true;
    /** 옛 기록 재생용: 끄면 후반 압박이 late_explore_from_round 를 기다리지 않음 */
    boolean lateDelay = true;
    /** 침식의 피해 dmg 중 주민이 받는 피해 */
    int nativeHit(Land l, int dmg) { return specialHere(l, "rootguard") != null ? Math.max(0, dmg - ROOTGUARD) : dmg; }

    /** 능력으로 부른 반격에 나서는 원주민 수 (settings native_strike_max, 0 = 제한 없음) */
    int strikers(int nat) { int m = c("native_strike_max"); return m > 0 ? Math.min(nat, m) : nat; }

    /** 맞서 싸울 때 먼저 받는 피해와 그때 쓰러지는 주민 수 */
    private int strikeHit(Land l) { return nativeHit(l, Math.max(0, ravageDamageOf(l.explorers, l.towns, l.forts, 0, 0) - guard(l))); }
    private int strikeLost(Land l) { return l.shelter ? 0 : Math.min(l.natives, strikeHit(l) / c("native_hp")); }
    /** 맞서 싸우면 반격할 주민이 남는 땅 */
    private boolean canStrike(Land l) { return l.natives > strikeLost(l); }

    /** 원주민이 맞서 싸움: 침략자가 먼저 원주민을 공격하고(방어만큼 줄고, 황폐는 생기지 않음), 살아남은 원주민이 1명당 피해를 준다. */
    void nativeFight(Land l, int times) {
        if (l.natives == 0) { io.println("  [" + l.id + "] 주민 없음"); return; }
        if (l.invaders() == 0) { io.println("  [" + l.id + "] 싸울 침식 없음"); return; }
        int hit = strikeHit(l), lost = strikeLost(l);
        io.println("  [" + l.id + "] 주민 " + l.natives + "명이 침식에 맞서 싸웁니다. (침식 피해 " + hit + (l.shelter ? ", 피난처라 주민 무사" : "") + ")");
        if (lost > 0) { l.natives -= lost; rNativesLost += lost; totalNativesLost += lost; io.println("    주민 " + lost + "명 희생"); ev("native_lost", l, "주민 " + lost + "명 희생"); }
        if (l.natives > 0) { int f = strikers(l.natives); io.println("    살아남은 주민 " + l.natives + "명" + (f < l.natives ? " 중 " + f + "명" : "") + "이 반격!"); ev("strike", l, "주민 반격!"); damage(l, f * c("native_damage") * times); }
        else io.println("    주민이 다 쓰러져 반격 못 함");
    }

    void addBlight(Land l, boolean cascade) {
        if (blightPool <= 0 && !blightFlipped && blightCard != null) flipBlight();
        if (over) return;
        if (blightPool <= 0) { loss("blight", l, cascadeFrom); io.println("    [" + l.id + "] 얼룩을 더 둘 곳이 없음 (" + blightUsed() + "/" + blightCap + ")"); ev("blight", l, "더 놓을 얼룩이 없음"); end(false, route != null ? "얼룩이 한도를 넘었어요." : "얼룩이 바닥났어요. 나라가 버티지 못했어요."); return; }
        boolean had = l.blight > 0;
        l.blight++; blightPool--; rBlight++; totalBlight++; loss("blight", l, cascadeFrom);
        io.println("    [" + l.id + "] 얼룩 추가 (남은 더미 " + blightPool + ")");
        if (cascadeFrom && blightFlipped && blightCard.cascadeNative && l.natives > 0) {
            l.natives--; rNativesLost++; totalNativesLost++;
            io.println("    번진 얼룩에 주민 1명이 쓰러짐 (바랜 나라)"); ev("native_lost", l, "주민 1명 쓰러짐");
        }
        ev("blight", l, had && cascade && cascades() ? "얼룩 +1 (번짐 주의)" : "얼룩 +1");
        if (isGrove(l)) { end(false, "성소 [" + l.id + "] " + j(l.def.name, "이") + " 얼룩졌어요."); return; }
        for (Spirit s : spirits) if (l.presence[s.idx] > 0) {
            l.presence[s.idx]--;
            if (relights(s)) { // 잿불: 존재 1개가 옆 땅으로 옮겨붙음
                List<Land> adj = relightTargets(l, s);
                Land to = adj.isEmpty() ? null : adj.size() == 1 ? adj.get(0)
                        : pickLand(adj, s.def.name + " [" + s.def.specialName + "] 꿈조각이 옮겨붙을 땅을 고르세요 (얼룩 없는 땅만):", x -> -x.invaders() + x.presence[s.idx] * 3);
                if (to != null) {
                    to.presence[s.idx]++;
                    io.println("    꿈조각이 [" + to.id + "] " + j(to.def.name, "로") + " 옮겨붙음 (" + s.def.specialName + ")");
                    io.event("move", l.id, to.id, "꿈조각이 옮겨붙음");
                    continue;
                }
            }
            rPresenceLost++; totalPresenceLost++; loss("presence", l, false);
            io.println("    " + s.def.name + " 꿈조각 1개 파괴");
            ev("presence_lost", l, s.def.name.split(" ")[0] + " 꿈조각 파괴");
            int total = 0; for (Land x : lands) total += x.presence[s.idx];
            if (total == 0) { end(false, s.def.name + "의 꿈조각이 나라에서 모두 사라졌어요."); return; }
        }
        // 번짐: blight_cascade 1 = 항상, 2 = 섬이 병든 뒤에만 (초반 실수는 회복할 여유를 두고 후반에 압박)
        if (had && cascade && cascades()) {
            List<Land> adj = new ArrayList<>(); for (int a : l.adj) adj.add(byId.get(a));
            landNoteTitle = "얼룩 번짐";
            landNote = x -> x.blight > 0 ? "얼룩 있음: 또 번짐!"
                    : "얼룩 +1" + (sumPresence(x) > 0 ? ", 꿈조각 1개 파괴" : "") + (x.natives > 0 ? " (주민 " + x.natives + "명 있음)" : "") + ", 여기서 멈춤";
            Land to;
            try { to = pickLand(adj, "얼룩이 옆으로 번져요. 번질 땅을 고르세요:", x -> (x.blight > 0 ? -10 : 0) - sumPresence(x) * 3 - x.natives); }
            finally { landNote = null; landNoteTitle = null; }
            if (to != null) { cascadeFrom = true; try { addBlight(to, true); } finally { cascadeFrom = false; } }
        }
        if (blightPool == 0 && !blightFlipped && blightCard != null && !over) flipBlight();
    }
    private boolean cascadeFrom;
    /** 지금 황폐가 번지는가 (blight_cascade 1 = 항상, 2 = 섬이 병든 뒤에만) */
    boolean cascades() { int v = c("blight_cascade"); return v == 1 || (v >= 2 && blightFlipped); }

    int sumPresence(Land l) { int n = 0; for (int v : l.presence) n += v; return n; }

    // ---------------------------------------------------------------- 튜토리얼 / 도움말 / 추천
    void tut(String key, String text) {
        if (tutorial && tutorialShown.add(key)) io.tutorial(text); // 콘솔에서만 켜짐. 화면판은 말풍선(Coach)이 대신 알려 준다
    }

    String helpText() {
        StringBuilder sb = new StringBuilder("\n[도움말] 지금 단계: ");
        switch (phase) {
            case "growth": sb.append("성장\n").append(Tutorial.GROWTH); break;
            case "play": sb.append("카드 고르기\n").append(Tutorial.PLAY); break;
            case "fast": sb.append("빠른 능력\n").append(Tutorial.FAST); break;
            case "slow": sb.append("느린 능력\n").append(Tutorial.SLOW); break;
            case "invader": sb.append("앨리스의 차례\n").append(Tutorial.INVADER); break;
            default: sb.append("준비\n").append(io.visual() ? Tutorial.BOARD_VISUAL : Tutorial.BOARD);
        }
        if (!io.visual()) sb.append("\n\n").append(Tutorial.SUMMARY);
        sb.append("\n현재 승리 조건: ").append(winText());
        return io.visual() ? Tutorial.forScreen("help", sb.toString()) : sb.toString();
    }

    /** 이번 라운드에 사용 가능한 땅(범위 내) 중 하나라도 대상이 되는지. */
    boolean hasTarget(Spirit s, int range, String source, String target) {
        for (Land l : inRange(s, range, source)) if (matchesTarget(l, target)) return true;
        return false;
    }
    boolean threatInRange(Spirit s, int range, String source) {
        if (!beforeInvaders()) return false;
        for (Land l : inRange(s, range, source)) if (l.invaders() > 0 && ((hits(l)) || (grows(l)))) return true;
        return false;
    }

    /** 빠른 카드이고, 범위 안에 이번 라운드 약탈될 땅이 있으며, 약탈을 줄이는 효과가 있으면 true (손패 꼬리표 "약탈 막기") */
    boolean canStopRavage(Spirit s, CardDef cd) {
        if (!cd.fast || cd.target.equals("spirit") || ravageSlot == null || !beforeInvaders()) return false;
        String e = cd.effect;
        if (!(e.contains("defend") || e.contains("damage") || e.contains("destroy") || e.contains("skip_ravage") || e.contains("push")
                || e.contains("remove:") || e.contains("downgrade") || e.contains("native_strike") || e.contains("beast_strike") || e.contains("strife"))) return false;
        for (Land l : inRange(s, cd.range, cd.source))
            if (matchesTarget(l, cd.target) && hits(l) && l.invaders() > 0 && !l.skipRavage) return true;
        return false;
    }

    /** 배우는 말풍선용: 이 빠른 카드로 이번 라운드에 막을 수 있는 땅 ("build:3" 강화, "ravage:5" 얼룩, 둘 다면 쉼표로). 없으면 null */
    String aim(Spirit s, CardDef cd) {
        if (!cd.fast || cd.target.equals("spirit") || !beforeInvaders()) return null;
        String build = null, rav = null;
        for (Land l : inRange(s, cd.range, cd.source)) if (matchesTarget(l, cd.target)) {
            List<String> e = new ArrayList<>(); e.add(cd.effect); if (cd.sacred != null && onSacred(s, l)) e.add(cd.sacred);
            String pv = preview(forLand(e, s, l), l);
            if (build == null && pv.contains("강화 막음")) build = "build:" + l.id;
            if (rav == null && pv.contains("얼룩 막음")) rav = "ravage:" + l.id;
        }
        return build == null ? rav : rav == null ? build : build + "," + rav;
    }

    double cardScore(Spirit s, CardDef cd, String[] why) {
        boolean spiritCard = cd.target.equals("spirit");
        if (!spiritCard && !hasTarget(s, cd.range, cd.source, cd.target)) { why[0] = "범위 안에 대상 없음"; return -1; }
        double sc = 1.0 + cd.cost * 0.3;
        List<String> r = new ArrayList<>();
        if (!spiritCard) {
            double best = -1e9, bestOut = 0; List<String> eff = new ArrayList<>(); eff.add(cd.effect);
            for (Land l : inRange(s, cd.range, cd.source)) if (matchesTarget(l, cd.target)) {
                List<String> e2 = eff; if (cd.sacred != null && onSacred(s, l)) { e2 = new ArrayList<>(eff); e2.add(cd.sacred); }
                e2 = forLand(e2, s, l);
                double u = effectValue(e2, l, null);
                if (u > best) best = u;
                if (u > 0) bestOut = Math.max(bestOut, outcome(e2, l));
            }
            if (best <= 0) { why[0] = "지금은 효과 볼 땅 없음"; return -0.5; }
            sc += bestOut * 0.6;
            if (bestOut >= 4) r.add("얼룩을 막거나 침식을 크게 줄임");
        }
        if (spiritCard) {
            if (spirits.size() > 1) { sc += 1.2; r.add("동료를 도우면 추가 효과"); }
            else { sc += 0.3; r.add("자신에게 사용"); }
        }
        if (cd.effect.contains("add:wilds") || cd.effect.contains("add:disease") || cd.effect.contains("add:strife")) { sc += 0.9; r.add("토큰으로 미리 막기"); }
        if (cd.effect.contains("beast") || cd.effect.contains("native")) { sc += 0.6; r.add("병정·주민 활용"); }
        if (cd.fast && threatInRange(s, cd.range, cd.source)) { sc += 1.5; r.add("이번 공격·강화를 먼저 막을 수 있음"); }
        if (cd.effect.contains("damage") || cd.effect.contains("destroy")) { sc += 1; r.add("침식 처치"); }
        if (cd.effect.contains("fear")) { sc += 0.5; r.add("혼란"); }
        if (cd.effect.contains("remove_blight") && lands.stream().anyMatch(l -> l.blight > 0)) { sc += 0.7; r.add("얼룩 제거"); }
        for (InnateDef in : s.def.innates) for (Map<String, Integer> req : in.req) for (String e : req.keySet())
            if (cd.elements.containsKey(e) && s.elems.getOrDefault(e, 0) < req.get(e)) { sc += 0.2; r.add("'" + in.name + "'에 필요한 " + e); break; }
        why[0] = r.isEmpty() ? "무난함" : String.join("; ", new LinkedHashSet<>(r));
        return sc;
    }

    /** 회수할 카드 추천: 다음 턴에 낼 수 있고, 지금 쓸 데가 있고, 비싼(강한) 카드 */
    void reclaimScores(Spirit s, List<CardDef> cards, double[] sc, String[] why) {
        int next = s.energy + s.income();
        for (int i = 0; i < cards.size(); i++) {
            CardDef cd = cards.get(i); String[] w = new String[1];
            double v = cardScore(s, cd, w);
            if (cd.cost > next) { v -= 1; w[0] = "다음 턴엔 에너지 부족 (" + cd.cost + ")"; }
            sc[i] = v + cd.cost * 0.1; why[i] = w[0];
        }
    }

    /** 소형/대형 고르기 추천: 2턴 안에 모을 에너지로 가장 싼 대형을 낼 수 있으면 대형 */
    void powerKindScore(Spirit s, double[] sc, String[] why) {
        int minMajor = 99; for (CardDef cd : majorDeck) minMajor = Math.min(minMajor, cd.cost);
        int soon = s.energy + s.income() * 2, cards = s.hand.size() + s.discard.size();
        boolean canMajor = !majorDeck.isEmpty() && soon >= minMajor;
        sc[0] = 1.5; why[0] = canMajor ? "가볍게 바로 쓰기 좋음" : "에너지가 적어 바로 쓰기 좋음";
        if (!canMajor) { sc[1] = 0.5; why[1] = "에너지 " + s.energy + ": 대형은 아직 못 냄"; }
        else if (cards <= 4) { sc[1] = 1.0; why[1] = "손패가 적어 1장 잊기가 아픔"; }
        else { sc[1] = 2 + Math.min(1.5, (soon - minMajor) * 0.2); why[1] = "에너지 " + s.energy + "(+" + s.income() + "): 곧 대형을 낼 수 있음"; }
    }

    /** 새 카드 고르기 추천: 곧 낼 수 있는지 + 침략자 처치·공포·황폐 */
    double pickScore(Spirit s, CardDef cd, String[] why) {
        int next = s.energy + s.income(), soon = s.energy + s.income() * 2;
        double sc = 1 + cd.cost * 0.25;
        String r;
        if (cd.cost <= next) { sc += 1; r = "다음 턴에 바로 낼 수 있음"; }
        else if (cd.cost <= soon) { sc += 0.3; r = "2턴 모으면 낼 수 있음"; }
        else { sc -= 1; r = "에너지를 오래 모아야 함"; }
        String e = cd.effect;
        if (e.contains("damage") || e.contains("destroy") || e.contains("native_strike") || e.contains("beast_strike")) sc += 0.5;
        if (e.contains("fear")) sc += 0.3;
        if (e.contains("remove_blight") && lands.stream().anyMatch(x -> x.blight > 0)) { sc += 0.4; r += ", 얼룩 제거"; }
        if (fits(s, cd)) { sc += 0.4; r += ", 수호자와 잘 맞음"; }
        why[0] = r;
        return sc;
    }

    double growthScore(Spirit s, String g) {
        double sc = 0; int presSeen = 0;
        int affordable = 0; for (CardDef cd : s.hand) if (cd.cost <= s.energy + s.income() + 2) affordable++;
        for (String a : g.split(",")) {
            String k = a.trim().split(":")[0];
            switch (k) {
                case "reclaim_all": sc += affordable < s.plays() ? 3 + s.discard.size() * 0.5 : s.discard.size() * 0.3; break;
                case "reclaim1": sc += s.discard.isEmpty() ? 0 : 1; break;
                case "hold": { double b = 0; for (Land l : holdLands()) b = Math.max(b, holdScore(l)); sc += b; break; }
                case "presence": sc += presSeen++ == 0 ? (round <= 4 ? 2 : 1) : (round <= 4 ? 1 : 0.5); break;
                case "gain_power": case "gain_minor": case "gain_major": sc += s.hand.size() + s.discard.size() < 6 ? 2 : 1; break;
                case "energy": { int n = a.split(":").length > 1 ? parseIntOr(a.split(":")[1], 1) : 1; sc += 0.6 * n; break; }
            }
        }
        return sc;
    }
    String growthReason(Spirit s, String g) {
        int affordable = 0; for (CardDef cd : s.hand) if (cd.cost <= s.energy + s.income() + 2) affordable++;
        if (g.contains("hold")) return "이번 공격의 얼룩을 막음";
        if (g.contains("reclaim_all") && affordable < s.plays()) return "손패 부족";
        if (g.contains("presence") && round <= 4) return "초반엔 꿈조각을 늘려 수입·카드 수 늘리기";
        if (g.contains("gain")) return "카드 늘리기";
        return "무난함";
    }

    /** 잿불 옮겨붙기 후보: 황폐 없는 옆 땅. 옆 땅마다 이미 불씨(존재)가 있으면 한 칸씩 넓혀 가며 비어 있는 땅도 넣음 */
    List<Land> relightTargets(Land from, Spirit s) {
        List<Land> out = new ArrayList<>();
        boolean free = false;
        for (int a : from.adj) { Land x = byId.get(a); if (x.blight == 0) { out.add(x); if (x.presence[s.idx] == 0) free = true; } }
        if (free) return out;
        Set<Integer> seen = new HashSet<>(); seen.add(from.id);
        List<Land> ring = new ArrayList<>(); for (int a : from.adj) { seen.add(a); ring.add(byId.get(a)); }
        while (!ring.isEmpty()) {
            List<Land> next = new ArrayList<>(), found = new ArrayList<>();
            for (Land r : ring) for (int a : r.adj) if (seen.add(a)) {
                Land x = byId.get(a); next.add(x);
                if (x.blight == 0 && x.presence[s.idx] == 0) found.add(x);
            }
            if (!found.isEmpty()) { out.addAll(found); return out; }
            ring = next;
        }
        return out;
    }

    // ---------------------------------------------------------------- 지도 / 예보
    static int dispWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); w += (ch >= 0x1100 && (ch <= 0x115F || (ch >= 0x2E80 && ch <= 0xA4CF) || (ch >= 0xAC00 && ch <= 0xD7A3) || (ch >= 0xF900 && ch <= 0xFAFF) || (ch >= 0xFF00 && ch <= 0xFF60))) ? 2 : 1; }
        return w;
    }
    static String rep(String s, int n) { StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) b.append(s); return b.toString(); }
    static String pad(String s, int w) {
        while (dispWidth(s) > w) s = s.substring(0, s.length() - 1);
        StringBuilder sb = new StringBuilder(s); for (int i = dispWidth(s); i < w; i++) sb.append(' ');
        return sb.toString();
    }

    static final int CELL = 22;
    String renderMap(Set<Integer> mark) {
        int rows = 0, cols = 0, minC = 0; // 큰 섬은 열이 음수일 수 있어 왼쪽으로 맞춤
        for (Land l : lands) if (l.row >= 0) minC = Math.min(minC, l.col);
        for (Land l : lands) { rows = Math.max(rows, l.row + 1); cols = Math.max(cols, l.col - minC + 1); }
        Land[][] grid = new Land[rows][cols];
        for (Land l : lands) if (l.row >= 0) grid[l.row][l.col - minC] = l;
        StringBuilder sb = new StringBuilder();
        sb.append("  ~~~ 물 ~~~  Ⅰ·Ⅱ·Ⅲ=침식 1·2·3단계 주=주민 얼=얼룩 방=방어 | 공격!=이번 공격 지형 강화!=이번 강화 지형 | ~~ 테두리=경계\n");
        sb.append("  토큰: 미=미로(등장 막음) 다=다과회(강화 막음) 말=말다툼(공격 때 침식 1개 빠짐) 병=병정" + (rule("grove") > 0 ? " | 성소=얼룩되면 패배" : "") + (boards > 1 ? " | 지도판: 1~8 / 11~18 / 21~28" : "") + "\n");
        for (int r = 0; r < rows; r++) {
            List<String[]> cells = new ArrayList<>();
            for (int c = 0; c < cols; c++) cells.add(cellLines(grid[r][c], mark));
            for (int line = 0; line < 7; line++) {
                sb.append("  ");
                for (int c = 0; c < cols; c++) {
                    sb.append(cells.get(c)[line]);
                    if (c < cols - 1) {
                        boolean conn = line >= 2 && line <= 4 && grid[r][c] != null && grid[r][c + 1] != null && grid[r][c].adj.contains(grid[r][c + 1].id);
                        sb.append(conn ? "--" : "  ");
                    }
                }
                sb.append("\n");
            }
            if (r < rows - 1) {
                sb.append("  ");
                for (int c = 0; c < cols; c++) {
                    boolean v = grid[r][c] != null && grid[r + 1][c] != null && grid[r][c].adj.contains(grid[r + 1][c].id);
                    sb.append(pad(v ? "          |" : "", CELL));
                    if (c < cols - 1) {
                        boolean back = grid[r][c] != null && grid[r + 1][c + 1] != null && grid[r][c].adj.contains(grid[r + 1][c + 1].id);
                        boolean fwd = grid[r][c + 1] != null && grid[r + 1][c] != null && grid[r][c + 1].adj.contains(grid[r + 1][c].id);
                        sb.append(back && fwd ? "X " : back ? "\\ " : fwd ? "/ " : "  ");
                    }
                }
                sb.append("\n");
            }
        }
        for (Land l : lands) if (l.row < 0) sb.append("  ").append(landLine(l).replace("\n      ", " :: ")).append("\n");
        return sb.toString();
    }

    String[] cellLines(Land l, Set<Integer> mark) {
        String[] o = new String[7];
        int in = CELL - 2;
        if (l == null) { for (int i = 0; i < 7; i++) o[i] = pad("", CELL); return o; }
        String tag = (hits(l) ? "공격! " : "") + (grows(l) ? "강화!" : "");
        String top = (mark.contains(l.id) ? ">>" : "") + l.id + " " + l.def.name;
        o[0] = "+" + rep(l.def.coastal ? "~" : "-", in) + "+";
        o[1] = "|" + pad(top, in) + "|";
        o[2] = "|" + pad(l.def.terrain + (l.def.coastal ? "(경계)" : "") + " " + tag, in) + "|";
        List<String> inv = new ArrayList<>();
        if (l.explorers > 0) inv.add("Ⅰ" + l.explorers); if (l.towns > 0) inv.add("Ⅱ" + l.towns); if (l.forts > 0) inv.add("Ⅲ" + l.forts);
        if (l.natives > 0) inv.add("주" + l.natives); if (l.blight > 0) inv.add("얼" + l.blight);
        o[3] = "|" + pad(String.join(" ", inv), in) + "|";
        List<String> pr = new ArrayList<>();
        for (Spirit s : spirits) if (l.presence[s.idx] > 0) pr.add(s.def.name.substring(0, Math.min(2, s.def.name.length())) + l.presence[s.idx]);
        if (guard(l) > 0) pr.add("방" + guard(l));
        if (l.skipBuild) pr.add("강화X"); if (l.skipRavage) pr.add("공격X");
        o[4] = "|" + pad(String.join(" ", pr), in) + "|";
        List<String> tk = new ArrayList<>();
        if (l.wilds > 0) tk.add("미" + l.wilds); if (l.disease > 0) tk.add("다" + l.disease);
        if (l.strife > 0) tk.add("말" + l.strife); if (l.beasts > 0) tk.add("병" + l.beasts);
        if (isGrove(l)) tk.add("성소");
        o[5] = "|" + pad(String.join(" ", tk), in) + "|";
        o[6] = "+" + rep(l.def.coastal ? "~" : "-", in) + "+";
        return o;
    }

    String forecast() {
        StringBuilder sb = new StringBuilder("-- 현실 예보 (이번 라운드 앨리스의 차례) --\n");
        if (aliceRests()) return sb.append("  ").append(roundNote()).toString();
        if (!pendingTerror.isEmpty()) sb.append("  혼란 카드 ").append(pendingTerror.size()).append("장이 먼저 해결됩니다.\n");
        if (blightFlipped) sb.append("  바랜 나라 [").append(blightCard.name).append("]: ").append(blightCard.once() ? "효과는 뒤집힐 때 한 번으로 끝남" : blightCard.text).append("\n");
        else if (blightCard != null) sb.append("  선명한 나라: 얼룩 ").append(blightPool).append("개가 더 생기면 얼룩 카드가 뒤집혀요.\n");
        int th = c("blight_damage");
        boolean any = false;
        for (Land l : lands) if (hits(l) && l.invaders() > 0) {
            any = true;
            int dmg = ravageDamage(l, 0);
            int real = Math.max(0, dmg - guard(l));
            sb.append("  [공격] [").append(l.id).append("] ").append(l.def.name).append(": 피해 ").append(dmg);
            if (l.strife > 0) sb.append(" (말다툼 ").append(Math.min(l.strife, l.invaders())).append(" 반영)");
            if (l.ambush && l.natives > 0) sb.append(" (주민 매복: 먼저 반격)");
            if (guard(l) > 0) sb.append(" - 방어 ").append(guard(l)).append(sacredGuard(l) > 0 ? "(거점 포함)" : "").append(" = ").append(real);
            if (l.skipRavage) sb.append(" (공격 무효 예정)");
            else if (real >= th) {
                sb.append(" -> 얼룩 발생");
                if (l.blight > 0 && cascades()) sb.append(", 이미 얼룩이 있어 인접 땅 ").append(l.adj).append(" 중 하나로 번짐!");
                for (Spirit s : spirits) if (l.presence[s.idx] > 0)
                    sb.append(relights(s) && !relightTargets(l, s).isEmpty() ? ", 꿈조각 1개가 옆 땅으로 옮겨 감" : ", 이 땅의 꿈조각 1개 파괴");
            } else sb.append(" -> 얼룩 없음");
            int killed = l.shelter ? 0 : Math.min(l.natives, nativeHit(l, real) / c("native_hp"));
            if (l.natives > 0) sb.append(" | 주민 ").append(killed).append("명 희생, ").append(l.natives - killed).append("명 반격");
            if (!l.skipRavage) { int[] a = afterRavage(l); sb.append(a[0] + a[1] + a[2] == 0 ? " | 침식 전멸 예상" : ""); }
            sb.append("\n");
        }
        for (Land l : lands) if (grows(l) && l.invaders() > 0) {
            any = true;
            sb.append("  [강화] [").append(l.id).append("] ").append(l.def.name).append(": ")
              .append(l.skipBuild ? "강화 무효 예정" : buildFizzles(l) ? "공격 때 주민 반격으로 침식이 다 쓰러져 강화 없음 (예상)" : l.disease > 0 ? "다과회 때문에 강화 막힘 (다과회 1 소모)" : (l.towns <= l.forts ? "침식Ⅱ" : "침식Ⅲ") + " 생김"
                      + (rule("build_twice_at") > 0 && l.towns + l.forts >= rule("build_twice_at") ? " x2 (적대 세력 규칙)" : "")).append("\n");
        }
        if (!any) sb.append("  공격/강화 대상 없음\n");
        sb.append("  다음 등장: 아직 모름 (").append(invaderDeck.isEmpty() ? holdRounds > 0 ? "덱 없음 - 다음 등장 차례까지 버티면 승리" : "덱 없음 - 다음 등장 때 패배" : "단계 " + nextStage() + " 카드").append(")");
        sb.append("\n  * 등장 규칙: 뒤집힌 지형 중 경계이거나 침식Ⅱ/침식Ⅲ이 있거나 그 옆인 땅에 침식Ⅰ 1 (미로가 있으면 미로 1을 없애고 막힘)");
        if (c("events") > 0 && round >= c("events_from")) sb.append("\n  * 앨리스의 차례 시작 때 이벤트 카드 1장 (남은 ").append(eventDeck.size()).append("장)");
        String loss = lossText(); if (!loss.isEmpty()) sb.append("\n  * 특수 패배 조건: ").append(loss);
        return sb.toString();
    }


    // ---------------------------------------------------------------- 한글 조사 (받침 따라 을/를, 이/가 ... 띄어쓰기 없이 붙임)
    static boolean batchim(String w) {
        if (w == null || w.isEmpty()) return false;
        char c = w.charAt(w.length() - 1);
        if (c >= '0' && c <= '9') return "013678".indexOf(c) >= 0; // 영, 일, 삼, 육, 칠, 팔
        if (c < 0xAC00 || c > 0xD7A3) return false;
        return (c - 0xAC00) % 28 != 0;
    }
    static boolean rieul(String w) { char c = w.isEmpty() ? 0 : w.charAt(w.length() - 1); return c >= 0xAC00 && c <= 0xD7A3 && (c - 0xAC00) % 28 == 8; }
    /** 단어 + 조사. p = "을" "이" "은" "로" "과" 중 하나 (받침 없는 꼴은 자동) */
    public static String j(String w, String p) {
        boolean b = batchim(w);
        switch (p) {
            case "을": return w + (b ? "을" : "를");
            case "이": return w + (b ? "이" : "가");
            case "은": return w + (b ? "은" : "는");
            case "과": return w + (b ? "과" : "와");
            case "로": return w + (b && !rieul(w) ? "으로" : "로");
            default: return w + p;
        }
    }

    // ---------------------------------------------------------------- 이벤트
    void drawEvent() {
        if (eventDeck.isEmpty()) { eventDeck.addAll(allEvents); Collections.shuffle(eventDeck, rnd); }
        EventDef e = eventDeck.remove(0);
        io.event("draw_event", -1, -1, e.name + "|" + (eventDeck.size() + 1) + "|" + e.name);
        int st = Math.max(1, Math.min(3, curStage)) - 1;
        io.tip("event", "이벤트란?", Tips.EVENT);
        io.println("\n== 이벤트: " + e.name + " ==" + (e.desc.isEmpty() ? "" : "  " + e.desc));
        // 카드 내용을 먼저 보여 주고 (읽을 시간), 그다음 해결
        if (e.choices.isEmpty() && e.effect[st] != null) io.println("  (현실 " + (st + 1) + "단계) " + e.text[st]);
        if (!e.choices.isEmpty()) { // 무엇과 무엇 중에 고르는지 카드와 함께 미리 보여 줌
            io.println("  둘 중 하나를 골라요:");
            for (int i = 0; i < e.choices.size(); i++) io.println("  " + (i == 0 ? "① " : i == 1 ? "② " : "③ ") + e.choices.get(i)[1] + (canPay(e.choices.get(i)[0]) ? "" : " → 에너지가 모자라 못 고름"));
        }
        if (e.token != null) io.println("  [토큰] " + e.tokenText);
        io.pauseStep("이벤트: " + e.name);
        if (!e.choices.isEmpty()) {
            List<String[]> open = new ArrayList<>(); for (String[] x : e.choices) if (canPay(x[0])) open.add(x);
            List<String> names = new ArrayList<>(); double[] sc = new double[open.size()]; String[] rs = new String[open.size()];
            for (int i = 0; i < open.size(); i++) { names.add(open.get(i)[1]); sc[i] = Double.parseDouble(open.get(i)[2]); rs[i] = "피해가 덜한 쪽"; }
            int k = io.choose("수호자들이 함께 고르세요:", names, sc, rs);
            apply(open.get(k)[0], null, null);
        } else if (e.effect[st] != null) {
            apply(e.effect[st], null, null);
        }
        if (!over && e.token != null) apply(e.token, null, null);
    }

    /** 이벤트 선택지가 내라는 에너지를 모든 수호자가 갖고 있는지. 에너지를 내지 않는 선택지는 늘 true */
    private boolean canPay(String effect) {
        if (!noWaste) return true;
        int cost = 0;
        for (String op : effect.split(";")) { String[] p = op.trim().split(":"); if (p[0].equals("energy_all")) cost -= Math.min(0, Integer.parseInt(p[1])); }
        for (Spirit s : spirits) if (s.energy < cost) return false;
        return true;
    }

    /** 공포 보상: 무작위 3개 중 하나 (판마다 다른 선택지 = 운 요소, 결과는 확정) */
    void chooseReward() {
        if (c("rewards") <= 0 || rewards.isEmpty()) return;
        List<String[]> pool = new ArrayList<>(rewards); Collections.shuffle(pool, rnd);
        List<String[]> offer = pool.subList(0, Math.min(3, pool.size()));
        List<String> names = new ArrayList<>(); double[] sc = new double[offer.size()]; String[] rs = new String[offer.size()];
        for (int i = 0; i < offer.size(); i++) { names.add(offer.get(i)[0]); sc[i] = rewardScore(offer.get(i)); rs[i] = "지금 가장 급한 것"; }
        io.event("draw_reward", -1, -1, "혼란 보상|" + rewards.size() + "|");
        int k = io.choose("혼란 보상: 하나를 고르세요", names, sc, rs);
        io.println("  혼란 보상: " + names.get(k));
        apply(offer.get(k)[1], null, null);
    }
    private double rewardScore(String[] r) {
        double v = Double.parseDouble(r[2]);
        String e = r[1];
        if (e.contains(":blight:") && lands.stream().noneMatch(l -> l.blight > 0)) v -= 5;
        if (e.contains(":ravage:") && lands.stream().noneMatch(l -> hits(l) && l.invaders() > 0)) v -= 5;
        if (e.contains(":build:") && lands.stream().noneMatch(l -> grows(l) && l.invaders() > 0 && !buildBlocked(l) && !buildFizzles(l))) v -= 5; // 실제로 강화될 땅이 있을 때만
        if (e.contains(":building:") && lands.stream().noneMatch(l -> l.hasBuilding() && !still(l))) v -= 5;
        if (e.contains(":natives:") && lands.stream().noneMatch(l -> l.natives > 0 && !still(l))) v -= 5;
        if (e.contains("remove_blight") && blightPool <= 2) v += 2;
        return v;
    }

    String lossText() {
        List<String> o = new ArrayList<>();
        if (rule("loss_buildings") > 0) o.add("한 땅에 침식Ⅱ·침식Ⅲ " + rule("loss_buildings") + "개 이상");
        if (rule("loss_explorers") > 0) o.add("나라 위 침식Ⅰ " + rule("loss_explorers") * spirits.size() + "개 이상");
        if (rule("loss_blighted_lands") > 0) o.add("얼룩진 땅이 전체의 " + rule("loss_blighted_lands") + "% 이상");
        if (rule("grove") > 0) o.add("성소(끝자리 " + rule("grove") + "번 땅)에 얼룩");
        return String.join(", ", o);
    }
    String specialLoss() {
        int ex = 0, bl = 0;
        for (Land l : lands) {
            ex += l.explorers; if (l.blight > 0) bl++;
            if (rule("loss_buildings") > 0 && l.towns + l.forts >= rule("loss_buildings"))
                return "[" + l.id + "] " + l.def.name + "에 침식Ⅱ·침식Ⅲ이 " + (l.towns + l.forts) + "개: 침식이 너무 단단히 쌓였어요.";
        }
        if (rule("loss_explorers") > 0 && ex >= rule("loss_explorers") * spirits.size()) return "침식Ⅰ " + ex + "개가 나라를 뒤덮었어요.";
        if (rule("loss_blighted_lands") > 0 && bl * 100 >= rule("loss_blighted_lands") * lands.size()) return "나라의 땅 " + bl + "곳이 얼룩져 나라가 버티지 못합니다.";
        return null;
    }

    // ---------------------------------------------------------------- 종료 판정
    void end(boolean win, String why) {
        if (over) return;
        over = true; won = win; result = why;
    }

    // ---------------------------------------------------------------- 지역 보상 (길 고르기)
    /** 새 지역에 들어설 때 꿈조각을 더 놓는다 (트랙은 그대로) */
    private void extraPresence(int n) {
        final Spirit s = spirits.get(0); current = s;
        for (int i = 1; i <= n; i++) {
            landNoteTitle = "꿈조각 놓기"; landNote = x -> presenceNote(s, x);
            Land l;
            try { l = pickLand(new ArrayList<>(inRange(s, 1, "presence")), "시작 꿈조각 " + i + "/" + n + " · 놓을 땅 (범위 1):", x -> presenceScore(s, x)); }
            finally { landNote = null; landNoteTitle = null; }
            if (l == null) return;
            l.presence[s.idx]++; ev("presence", l, "꿈조각 +1");
        }
    }

    /** 대표 카드 바꾸기. 바꿀 카드가 없으면 새 카드 */
    private void transformOne() {
        Spirit s = spirits.get(0); current = s;
        List<CardDef> opts = new ArrayList<>();
        for (CardDef v : route.variants) {
            CardDef old = owned(s, v.base);
            if (old != null) opts.add(old.name.endsWith("+") && v.canUp() ? v.up() : v); // 강화는 갈래로 바뀌어도 따라감
        }
        Collections.shuffle(opts, rnd);
        if (opts.isEmpty()) {
            List<CardDef> major = drawFor(s, majorDeck, Math.min(1, majorDeck.size())), minor = drawFor(s, minorDeck, Math.min(2, minorDeck.size()));
            opts.addAll(major); opts.addAll(minor);
            int k = midPick(s, "성장의 순간 · 새 카드 1장을 고르세요:", opts, "받지 않기");
            CardDef pick = k < 0 ? null : opts.get(k);
            if (pick != null) { s.hand.add(pick); major.remove(pick); minor.remove(pick); io.println(pick.name + " 획득!"); }
            majorDeck.addAll(major); minorDeck.addAll(minor); trimCards(s);
            return;
        }
        opts = opts.subList(0, Math.min(3, opts.size()));
        int k = midPick(s, "성장의 순간 · 대표 카드 바꾸기:", opts, "그대로 두기");
        if (k < 0) { io.println("대표 카드를 그대로 둠"); return; }
        CardDef v = opts.get(k), old = owned(s, v.base);
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard)) { int i = l.indexOf(old); if (i >= 0) l.set(i, v); }
        io.println(old.name + " → " + v.name);
    }
    private CardDef owned(Spirit s, String id) {
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard)) for (CardDef c : l) if (c.id.equals(id)) return c;
        return null;
    }
    private int midPick(Spirit s, String prompt, List<CardDef> cards, String skip) {
        Io.Ask a = new Io.Ask(prompt); a.kind = Io.KIND_PICK; a.skipLabel = skip; a.skipReason = "지금 카드가 더 나을 때";
        a.cards = new ArrayList<>(); a.scores = new double[cards.size()]; a.reasons = new String[cards.size()];
        for (int i = 0; i < cards.size(); i++) {
            CardDef c = cards.get(i); String[] why = new String[1];
            a.scores[i] = pickScore(s, c, why); a.reasons[i] = why[0];
            Snapshot.CardView v = Snapshot.card(c);
            String label = c.describe();
            if (c.base != null) {
                CardDef old = owned(s, c.base);
                v.was = Snapshot.card(old); label += " (바뀌는 카드: " + old.name + ")";
            }
            a.cards.add(v); a.labels.add(label);
        }
        return io.ask(a);
    }

    // ---------------------------------------------------------------- 길 고르기 (Route): 갈림길, 지역 룰, 유산
    private void trimAdj(Land l) { l.adj.clear(); for (int a : l.def.adj) if (byId.containsKey(a)) l.adj.add(a); }

    private void routeSetup(List<TerrorDef> terrors, List<StageDef> stages) {
        blightCap = blightPool = route.limit; curStage = route.stages[0];
        routeTerrors = terrors; refillTerror();
        invaderDeck.clear(); deckStage.clear();
        for (int k = 0; k < route.stages.length; k++) { // 층마다 (그 층이 비전투 칸이면 버려짐). 되찾을 때까지 이어지므로 넉넉히. 모자라면 다시 섞어 이어 쓴다
            StageDef sd = null; for (StageDef x : stages) if (x.stage == route.stages[k]) sd = x;
            List<String> pool = new ArrayList<>();
            for (int i = 0; i < Route.DECK; i++) {
                if (pool.isEmpty()) { pool.addAll(sd.cards); Collections.shuffle(pool, rnd); }
                invaderDeck.add(pool.remove(0)); deckStage.add(sd.stage); route.deckOf.add(k);
            }
        }
        ruleNotes.add("갈림길에서 다음 칸을 골라 " + route.center.name + "까지 가요. 고른 길에 따라 전투 수가 달라요");
        ruleNotes.add("전투 지역을 되찾으면 보상을 받고, 룰이 있던 지역은 유산도 줘요");
        if (route.holds > 0) ruleNotes.add("성장 대신 공격 1곳을 막을 수 있어요. 지역마다 " + route.holds + "번");
        if (route.lateExtra > 0) ruleNotes.add("한 지역에 " + route.lateFrom + "라운드 넘게 머물면 등장하는 땅마다 침식Ⅰ " + route.lateExtra + "개 더");
        if (route.leftover > 0) ruleNotes.add("지나온 지역에 침식이 남아 있으면 지역마다 " + route.center.name + "에 침식Ⅱ " + route.leftover + "개 더");
        ruleNotes.add("침식은 지나온 지역으로 옮길 수 없어요");
        ruleNotes.add("얼룩이 " + route.limit + "칸을 넘으면 끝나요");
        ruleNotes.add("지도의 칸을 누르면 룰과 보상이 보여요");
    }

    /** 지금 지역을 이번 라운드에 되찾았는지. 되찾으면 앨리스의 남은 차례를 건너뛰고 다음 지역으로 간다 */
    private boolean regionDone() {
        if (route == null || over || route.atCenter()) return false;
        if (!route.cleared && winGoalLeft() == 0) { route.cleared = true; String t = j(route.front().name, "을") + " 되찾았어요!"; io.println("\n** " + t); phaseFx(false, t, ""); }
        return route.cleared;
    }
    /** 되찾은 뒤에도 쓸 데가 있는 능력이 남았는지: 지나온 지역에 침식이 남았거나, 얼룩을 치우거나 에너지를 주는 카드 */
    private boolean worthUsing(List<Object> pending) {
        if (pending.isEmpty()) return false;
        boolean blight = false; for (Land l : lands) { if (l.invaders() > 0) return true; blight |= l.blight > 0; }
        for (Object o : pending) if (o instanceof CardDef) { String e = ((CardDef) o).effect; if (blight && e.contains("remove_blight") || e.contains("energy:")) return true; }
        return false;
    }

    /** 다음 지역의 땅을 지도에 놓고 전선을 옮긴다. exit·enter = 다리로 이을 지난 지역의 땅과 새 지역의 땅 */
    private void openRegion(Route.Region to, int exit, int enter) {
        int hp = to.hp - route.front().hp; // 깊은 지역일수록 단단한 침식
        if (hp != 0) { cfg.put("town_hp", c("town_hp") + hp); cfg.put("fort_hp", c("fort_hp") + hp); }
        route.order.add(to); route.held = 0; route.start = round; route.cleared = false;
        for (int i = 0; i < route.deckOf.size(); ) if (route.deckOf.get(i) < to.layer) { route.deckOf.remove(i); invaderDeck.remove(i); deckStage.remove(i); } else i++; // 일찍 되찾은 지역의 남은 카드는 버림
        for (Land l : lands) l.def.coastal = false; // 현실은 새 지역으로만 들어온다
        int board = 100 + route.idx(); List<Land> fresh = new ArrayList<>();
        for (LandDef d : to.lands) { d.board = board; Land l = new Land(d, spirits.size()); l.row = d.row; l.col = d.col; lands.add(l); byId.put(l.id, l); fresh.add(l); }
        byId.get(exit).def.adj.add(enter); byId.get(enter).def.adj.add(exit); route.bridges.add(new int[] {exit, enter});
        for (Land l : lands) trimAdj(l);
        randomizeStart(board);
        for (Land l : fresh) { l.def.board = 1; if (l.def.coastal) l.explorers += route.entryExplorer + to.entry + dealOp("enemy"); }
    }

    /** 지나온 지역의 땅: 침식이 남아 있어도 움직이지 않음 */
    boolean pastStill = true;
    /** 이벤트·혼란 카드도 지나온 지역에는 닿지 않음 (예전 저장을 이을 때만 닿음) */
    private boolean still(Land l) { return pastStill && frozen(l); }
    boolean frozen(Land l) { return route != null && !route.inFront(l.id); }
    /** 길 고르기: 침식을 다른 지역에서 지나온 지역으로 옮기는 것. 되찾을 침식에서 거저 빠지므로 막는다 (같은 지역 안과 지금 지역으로 옮기기는 됨) */
    private boolean crossesBack(Land from, Land to, String kind) {
        return keepAhead && Arrays.asList(KINDS).contains(kind) && frozen(to) && route.regionOf(from.id) != route.regionOf(to.id);
    }
    /** 지금 지역의 룰이 rule 인지 */
    private boolean inRule(String rule) { return route != null && route.trait(route.front()).rule.equals(rule); }
    /** 거대 버섯이 있는 땅은 카드 숫자와 침식의 공격이 2배 */
    int twice(Land l) { return l != null && route != null && (route.mushroom == l.id || route.spore == l.id) ? 2 : 1; }
    private static final Set<String> BOOST = new HashSet<>(Arrays.asList("damage", "damage_each", "damage_per_presence", "damage_per_native", "spread", "fear", "defend", "push", "gather",
            "add", "add_native", "remove", "destroy", "downgrade", "remove_blight", "energy"));
    /** 거대 버섯 땅에서 병정 습격·주민 반격·꿈조각 에너지도 2배인지 (예전 저장은 그대로였음) */
    boolean strikeTwice = true;
    private String boost(String effect, Land l) {
        if (twice(l) == 1) return effect;
        List<String> alts = new ArrayList<>();
        for (String alt : effect.split("\\|")) {
            List<String> ops = new ArrayList<>();
            for (String op : alt.split(";")) {
                String[] p = op.trim().split(":");
                if ((BOOST.contains(p[0]) || strikeTwice && p[0].equals("energy_present")) && p.length > 1) p[p.length - 1] = String.valueOf(2 * Integer.parseInt(p[p.length - 1].trim()));
                // 때리는 수도 2배. 카드가 병정을 더하면 그 수가 이미 2배라 그대로
                if (strikeTwice && (p[0].equals("native_strike") || p[0].equals("beast_strike") && !alt.contains("add:beast"))) p = new String[] {p[0], "2"};
                ops.add(String.join(":", p));
            }
            alts.add(String.join(";", ops));
        }
        return String.join("|", alts);
    }

    /** 이번 라운드 앨리스가 쉬는지 / 두 번 오는지 (다과회) */
    boolean aliceRests() { return route != null && (route.stopped || inRule(Route.TEA) && route.roundIn(round) % 2 == 1); }
    boolean aliceTwice() { return inRule(Route.TEA) && !route.stopped && route.roundIn(round) % 2 == 0; }
    /** 이번 라운드에 지역 룰이 하는 일 한 줄 (없으면 빈 글) */
    String roundNote() {
        if (route == null) return "";
        if (route.stopped) return "시간이 멈췄어요. 이번 라운드는 앨리스가 쉬어요";
        if (aliceRests()) return "앨리스가 쉬는 라운드. 다음 라운드에 두 번 와요";
        if (aliceTwice()) return "앨리스가 두 번 와요. 공격 " + slotText(ravageSlot) + ", 이어서 공격 " + slotText(buildSlot);
        if (inRule(Route.MUSHROOM) && byId.containsKey(route.mushroom)) return "거대 버섯: " + byId.get(route.mushroom).def.name + ", 다음은 " + byId.get(route.mushroomNext).def.name;
        if (crowdedHouse()) return crowdNote();
        if (stomps()) { Land f = stompTarget(); String t = f == null ? "주민이 없어 앨리스가 밟지 않아요" : "라운드 끝에 앨리스가 밟을 땅: " + f.def.name, r = realityNote(); return r.isEmpty() ? t : r + "\n" + t; }
        return inRule(Route.CROQUET) ? "밀린 침식이 굴러가 부딪히면 둘 다 피해 1" : "";
    }
    /** 룰에 따라 쉬거나 두 번 오는 앨리스의 차례 */
    private void aliceTurn() {
        if (aliceRests()) {
            phase = "invader"; current = null; String t = route.stopped ? "시간이 멈췄어요" : "앨리스가 쉬어요";
            io.println("\n-- " + t); phaseFx(false, t, "");
            return;
        }
        invaderPhase();
        if (!aliceTwice() || checkEnd() || regionDone()) return;
        io.println("\n-- 앨리스가 한 번 더 와요"); route.second = true;
        markThreats(true);
        try { invaderPhase(); } finally { route.second = false; }
    }
    /** 이 지역에서 앨리스가 라운드 끝마다 땅을 밟는지: 토끼굴 (예전 저장은 토끼의 집) */
    private boolean stomps() { return route != null && (route.stompHouse ? inRule(Route.RABBIT) : route.atCenter()); }
    /** 비좁은 집: 침식이 몰린 땅이 라운드 끝에 넘치는 지역인지 */
    private boolean crowdedHouse() { return inRule(Route.RABBIT) && !route.stompHouse; }

    /** 비좁은 집에서 밀려날 침식 하나 */
    static final class Spill { Land from, to; String kind; }
    /** 지금 라운드가 끝나면 밀려날 침식들. 큰 것부터, 침식이 가장 적은 옆 땅으로 (같으면 앞에 이어진 땅). 새로 밀려온 침식 때문에 또 넘치지는 않는다 */
    List<Spill> spills() {
        List<Spill> out = new ArrayList<>(); if (route == null || route.stopped || !crowdedHouse()) return out;
        Map<Land, Integer> now = new HashMap<>(); for (Land l : lands) now.put(l, l.invaders());
        for (Land l : lands) {
            int over = frozen(l) ? 0 : l.invaders() - route.crowd + 1; int[] left = {l.explorers, l.towns, l.forts};
            for (int i = 2; i >= 0; i--) for (; left[i] > 0 && over > 0; left[i]--, over--) {
                Land to = null; for (int a : l.adj) { Land x = byId.get(a); if (!frozen(x) && (to == null || now.get(x) < now.get(to))) to = x; }
                if (to == null) return out;
                Spill p = new Spill(); p.from = l; p.to = to; p.kind = KINDS[i]; out.add(p);
                now.merge(l, -1, Integer::sum); now.merge(to, 1, Integer::sum);
            }
        }
        return out;
    }
    private String crowdNote() {
        Map<Land, Set<String>> to = new LinkedHashMap<>(); for (Spill p : spills()) to.computeIfAbsent(p.from, x -> new LinkedHashSet<>()).add(p.to.def.name);
        if (to.isEmpty()) return "침식이 " + route.crowd + "개 모인 땅은 라운드 끝에 옆 땅으로 넘쳐요";
        if (to.size() > 1) return "라운드 끝에 " + to.size() + "곳이 넘쳐요. 땅을 누르면 방향이 보여요";
        Map.Entry<Land, Set<String>> e = to.entrySet().iterator().next();
        return "넘칠 땅: " + e.getKey().def.name + " → " + String.join(", ", e.getValue());
    }
    /** 이 땅에서 밀려날 침식: "침식Ⅲ → 오이 온상, 침식Ⅰ → 작은 창문" (없으면 빈 글) */
    String spillText(Land l) { Set<String> t = new LinkedHashSet<>(); for (Spill p : spills()) if (p.from == l) t.add(kindName(p.kind) + " → " + p.to.def.name); return String.join(", ", t); }
    /** 넘친 침식을 옆 땅으로 밀어내고 피해 1. 다친 침식부터 밀려나고, 받은 피해도 함께 간다 */
    private void spill() {
        List<Spill> plan = spills(); if (plan.isEmpty()) return;
        io.println("\n-- 비좁은 집");
        for (Spill p : plan) {
            int i = Arrays.asList(KINDS).indexOf(p.kind); p.from.trimHurt(); p.to.trimHurt();
            List<Integer> h = p.from.hurt.get(i); Integer w = h.isEmpty() ? null : Collections.max(h); if (w != null) h.remove(w);
            p.from.add(p.kind, -1); io.println("  " + kindName(p.kind) + " 밀려남: [" + p.from.id + "] -> [" + p.to.id + "]"); io.event("move", p.from.id, p.to.id, kindName(p.kind) + " 밀려남");
            p.to.add(p.kind, 1); int hurt = 1 + (w == null ? 0 : w);
            if (hurt < hpArr()[i]) { p.to.hurt.get(i).add(hurt); ev("hurt", p.to, kindName(p.kind) + " 피해 1"); continue; }
            Land pf = fearLand; fearLand = p.to;
            try { p.to.add(p.kind, -1); fearFor(p.kind); countKill(p.kind); io.println("    " + kindName(p.kind) + " 파괴"); ev("destroy", p.to, kindName(p.kind) + " 파괴"); } finally { fearLand = pf; }
        }
        io.pauseStep("비좁은 집");
        regionDone();
    }

    /** 현실화 능력: 고른 땅에 강화 한 번 더 / 침식Ⅰ 등장 / 공격 한 번 더 */
    static final int BUILD = 0, FORCE = 1, FOCUS = 2;
    /** 이번 라운드의 현실화 kind 가 고른 땅. 없거나 이미 썼으면 null */
    Land realityLand(int kind) { return route == null || route.reality != kind ? null : byId.get(route.realityAt); }
    boolean reality(Land l) { return route != null && !route.stopped && route.reality >= 0 && route.realityAt == l.id; }
    /** 토끼굴: 정해진 라운드마다 앨리스가 쓸 현실화를 라운드 시작에 정해 알린다 */
    private void announceReality() {
        Route r = route; if (r == null) return; r.reality = -1;
        if (!r.atCenter() || r.realityEvery <= 0 || r.roundIn(round) % r.realityEvery != 0) return;
        int kind = rnd.nextInt(3); Land at = null; List<Land> here = new ArrayList<>(); for (Land l : lands) if (!frozen(l)) here.add(l);
        if (kind == FORCE) at = here.get(rnd.nextInt(here.size()));
        else for (Land l : here) if (l.invaders() > 0 && (at == null || (kind == FOCUS ? l.invaders() > at.invaders() : weight(l) > weight(at)))) at = l;
        if (at == null) return;
        r.reality = kind; r.realityAt = at.id;
    }
    private String realityNote() {
        int k = route.reality; if (k < 0) return ""; String at = byId.get(route.realityAt).def.name;
        return k == BUILD ? "현실화 지정: " + at + " 강화 한 번 더" : k == FORCE ? "강제 현실화: " + at + "에 침식Ⅰ " + route.realityExplorers + "개" : "현실화 집중: " + at + " 공격 한 번 더";
    }
    /** 지도에 붙는 룰 표시. 여러 개면 줄바꿈 */
    String mark(Land l) {
        Route r = route; if (r == null) return "";
        List<String> m = new ArrayList<>();
        if (l.id == r.mushroom || l.id == r.spore) m.add("버섯 ×2"); else if (l.id == r.mushroomNext) m.add("다음 버섯");
        if (r.stopped) return String.join("\n", m); // 멈춘 라운드에는 앨리스가 아무것도 안 함
        if (l == realityLand(BUILD)) m.add("강화 +1"); if (l == realityLand(FORCE)) m.add("침식Ⅰ +" + r.realityExplorers); if (l == realityLand(FOCUS)) m.add("공격 +1");
        if (l == stompTarget()) m.add("밟을 땅");
        boolean from = false, to = false; for (Spill p : spills()) { from |= p.from == l; to |= p.to == l; }
        if (from) m.add("넘칠 땅"); else if (to) m.add("밀려올 땅");
        return String.join("\n", m);
    }
    /** 라운드 끝: 토끼굴에서는 앨리스가 땅을 밟고, 비좁은 집에서는 몰린 침식이 넘치고, 버섯이 옮겨 간다 */
    private void routeRoundEnd() {
        Route r = route;
        if (r.stopped) route.start++; // 멈춘 라운드는 세지 않음
        else if (crowdedHouse()) { if (!regionDone()) spill(); }
        else if (stomps() && !regionDone()) { Land f = stompTarget(); if (f != null) { io.println("\n-- 앨리스의 발"); stomp(f, true); io.pauseStep("앨리스의 발"); } }
        r.spore = -1; r.stopped = false;
        if (over) return;
        if (r.mushroom >= 0) { r.mushroom = r.mushroomNext; r.mushroomNext = nextMushroom(r.mushroom); }
    }
    private int nextMushroom(int at) {
        List<Integer> to = new ArrayList<>(); for (int a : byId.get(at).adj) if (route.inFront(a)) to.add(a);
        return to.isEmpty() ? at : to.get(rnd.nextInt(to.size()));
    }
    private void gainLegacy(Route.Region g) {
        Route r = route; String rule = r.trait(g).rule; r.legacies.add(rule);
        String[] l = Route.legacy(rule); io.println("유산을 얻었어요: " + l[0] + " · " + l[1]);
    }
    /** 앨리스가 밟을 땅: 지금 지역에서 주민이 가장 많은 땅 (같으면 앞 번호). 주민이 없으면 null */
    Land stompTarget() {
        if (!stomps()) return null;
        Land best = null; for (Land l : lands) if (!frozen(l) && l.natives > 0 && (best == null || l.natives > best.natives)) best = l;
        return best;
    }
    /** 라운드 끝에 밟을 때 사라질 침식의 무게 (추천용). 토끼굴에서는 침식Ⅰ만 사라진다 */
    private double stomped(Land l) { return l == null ? 0 : route.stompHouse ? weight(l) : l.explorers; }
    /** 땅을 밟음: 침식은 모두 사라지고 (혼란 없음) 얼룩 1. flee = 라운드 끝의 짓밟기: 주민이 침식이 가장 적은 옆 땅으로 달아나고, 토끼굴에서는 침식Ⅰ만 사라짐 */
    private void stomp(Land l, boolean flee) {
        boolean all = !flee || route.stompHouse; int n = all ? l.invaders() : l.explorers; String what = all ? "침식" : "침식Ⅰ";
        for (String k : KINDS) if (all || k.equals("explorer")) for (int i = l.count(k); i > 0; i--) { countKill(k); l.add(k, -1); }
        l.trimHurt();
        io.println("  [" + l.id + "] " + l.def.name + (n > 0 ? "의 " + what + " " + n + "개가 사라짐" : "에는 " + what + "이 없었음"));
        if (n > 0) ev("destroy", l, what + " " + n + " 사라짐");
        if (flee && l.natives > 0) {
            Land to = null; for (int a : l.adj) { Land x = byId.get(a); if (!frozen(x) && (to == null || x.invaders() < to.invaders())) to = x; }
            if (to != null) { to.natives += l.natives; io.println("    주민 " + l.natives + "명이 [" + to.id + "] " + j(to.def.name, "로") + " 달아남"); l.natives = 0; io.event("move", l.id, to.id, "주민이 달아남"); }
        }
        addBlight(l, false);
    }

    /** 침식 kind 하나가 from 에서 to 로 밀려 들어온 뒤: 그 땅에 다른 침식이 있으면 둘 다 피해 1. rolling = 멈추지 않고 같은 방향으로 굴러가며, 맞은 침식이 이어서 굴러감 */
    private void roll(Land from, Land to, String kind, boolean rolling) {
        int dr = to.def.row - from.def.row, dc = to.def.col - from.def.col; boolean near = false;
        for (int[] d : Route.DIRS) near |= d[0] == dr && d[1] == dc;
        Land at = to; String piece = kind;
        while (!over) {
            Land next = null; if (rolling && near) for (Land x : lands) if (x.def.row == at.def.row + dr && x.def.col == at.def.col + dc && !frozen(x)) next = x;
            if (at.invaders() > 1) {
                String hit = null; for (String k : KINDS) if (at.count(k) - (k.equals(piece) ? 1 : 0) > 0) hit = k; // 가장 큰 것
                io.println("    [" + at.id + "] " + at.def.name + ": " + kindName(piece) + " 와 " + kindName(hit) + " 부딪힘! 둘 다 피해 1");
                Land pf = fearLand; fearLand = at;
                try { knock(at, piece); if (!knock(at, hit)) return; } finally { fearLand = pf; }
                if (next == null) return;
                List<Integer> h = at.hurt.get(Arrays.asList(KINDS).indexOf(hit)); int w = h.isEmpty() ? 0 : h.remove(h.indexOf(1) >= 0 ? h.indexOf(1) : 0);
                piece = hit; shove(at, next, piece); if (w > 0) next.hurt.get(Arrays.asList(KINDS).indexOf(piece)).add(w);
            } else { if (next == null) return; shove(at, next, piece); }
            at = next;
        }
    }
    private void shove(Land a, Land b, String kind) { a.add(kind, -1); b.add(kind, 1); io.println("    " + kindName(kind) + " 굴러감: [" + a.id + "] -> [" + b.id + "]"); io.event("move", a.id, b.id, kindName(kind) + " 굴러감"); }
    /** 아직 덜 다친 말 하나에 피해 1. 살아남으면 true */
    private boolean knock(Land l, String kind) {
        int i = Arrays.asList(KINDS).indexOf(kind), hp = hpArr()[i]; l.trimHurt(); List<Integer> h = l.hurt.get(i);
        int w = h.size() < l.count(kind) ? 0 : h.remove(0);
        if (w + 1 >= hp) { l.add(kind, -1); l.trimHurt(); fearFor(kind); countKill(kind); io.println("    " + kindName(kind) + " 파괴"); ev("destroy", l, kindName(kind) + " 파괴"); return false; }
        h.add(w + 1); ev("hurt", l, kindName(kind) + " 피해 1"); return true;
    }

    // 유산: 빠른 능력 차례에 카드처럼 고른다 (안 써도 됨)
    private static final String HORN = "horn";
    private final Map<String, CardDef> toolCards = new HashMap<>();
    static boolean isTool(Object o) { return o instanceof CardDef && "tool".equals(((CardDef) o).type); }
    private CardDef tool(String id) {
        CardDef t = toolCards.get(id); if (t != null) return t;
        String[] x = id.equals(HORN) ? new String[] {"토끼의 나팔", "라운드마다 1번, 주민 1명을 옆 땅으로 불러요"} : Route.legacy(id);
        t = new CardDef(); t.id = "tool:" + id; t.name = x[0]; t.text = x[1]; t.type = "tool"; t.fast = true; t.cost = -1; t.source = "presence"; t.target = "any"; t.effect = "";
        toolCards.put(id, t); return t;
    }
    /** 지금 쓸 수 있는 유산과 지금 지역의 도구 */
    private List<CardDef> tools() {
        Route r = route; List<CardDef> out = new ArrayList<>(); Set<String> ids = new LinkedHashSet<>();
        if (stomps()) ids.add(HORN);
        if (inRule(Route.CROQUET)) ids.add(Route.CROQUET);
        ids.addAll(r.legacies);
        for (String id : ids) if (!r.used.contains(id) && (id.equals(Route.TEA) ? !aliceRests() : !toolLands("tool:" + id).isEmpty())) out.add(tool(id));
        return out;
    }
    private List<Land> toolLands(String id) {
        List<Land> out = new ArrayList<>(); id = id.substring(5);
        for (Land l : lands) switch (id) {
            case HORN: if (!frozen(l) && l.natives > 0) out.add(l); break;
            case Route.CROQUET: if (l.invaders() > 0) for (int a : l.adj) if (!crossesBack(l, byId.get(a), "explorer")) { out.add(l); break; } break;
            case Route.MUSHROOM: if (!frozen(l) && twice(l) == 1) out.add(l); break;
            case Route.RABBIT: if (l.invaders() > 0) out.add(l); break;
            default: break;
        }
        return out;
    }
    private static double weight(Land l) { return l.explorers + 2.5 * l.towns + 4 * l.forts; }
    /** 추천: 0 이하 = 아낄 때 */
    private double toolScore(Spirit s, String id) {
        double top = 0;
        switch (id.substring(5)) {
            case Route.CROQUET: return 1.8;
            case HORN: { Land f = stompTarget(); for (Land l : toolLands(id)) for (int a : l.adj) if (!frozen(byId.get(a))) top = Math.max(top, hornValue(l, byId.get(a)) - stomped(f)); return top; }
            case Route.TEA: { int n = 0; for (Land l : lands) { int[] a = ravageAhead(l); if (a != null) n += a[1]; } return n >= 2 || n == 1 && blightPool <= 2 ? 3 : -1; }
            case Route.MUSHROOM: { int hits = 0; for (CardDef c : s.played) if (c.effect.contains("damage")) hits++; for (Land l : toolLands(id)) top = Math.max(top, weight(l)); return hits > 0 && top >= 4 ? 3 : -1; }
            default: for (Land l : toolLands(id)) top = Math.max(top, weight(l)); return top >= 6 && blightPool > 1 ? 1.5 : -1;
        }
    }
    /** 주민 1명을 a 에서 b 로 옮기면 밟힐 땅의 침식 */
    private double hornValue(Land a, Land b) { a.natives--; b.natives++; Land f = stompTarget(); a.natives++; b.natives--; return stomped(f); }

    private void useTool(Spirit s, CardDef t) {
        final String id = t.id.substring(5); final Route r = route;
        io.println("\n>> " + t.name + " : " + t.text);
        if (id.equals(Route.TEA)) { r.used.add(id); r.stopped = true; r.reality = -1; io.println("  이번 라운드 앨리스의 차례가 멈춤"); phaseFx(false, "시간이 멈췄어요", ""); return; }
        landSkip = "안 쓰기"; landNoteTitle = t.name; previewTitle = null;
        landNote = id.equals(Route.RABBIT) ? x -> "침식 " + x.invaders() + "개 사라짐 · 얼룩 +1" + (sumPresence(x) > 0 ? " · 꿈조각 1개 파괴" : "") : id.equals(Route.MUSHROOM) ? x -> "이번 라운드 카드 숫자 2배 · 공격도 2배"
                : id.equals(HORN) ? x -> "주민 " + x.natives + "명" : x -> "침식 " + x.invaders() + "개";
        Land l;
        try { l = pickLand(toolLands(t.id), id.equals(HORN) ? "주민을 데려올 땅을 고르세요:" : id.equals(Route.CROQUET) ? "침식을 칠 땅을 고르세요:" : "대상 땅을 고르세요:",
                x -> id.equals(HORN) ? hornBest(x) : id.equals(Route.CROQUET) ? threat(x) + 1 : weight(x) + 0.1); }
        finally { landSkip = null; landNote = null; landNoteTitle = null; }
        if (l == null) { io.println("  쓰지 않음"); return; }
        if (id.equals(Route.RABBIT)) { r.used.add(id); stomp(l, false); return; }
        if (id.equals(Route.MUSHROOM)) { r.used.add(id); r.spore = l.id; io.println("  [" + l.id + "] " + l.def.name + "에 거대 버섯"); ev("add", l, "거대 버섯"); return; }
        String kind = "native";
        if (id.equals(Route.CROQUET)) {
            List<String> kinds = new ArrayList<>(); for (String k : KINDS) if (l.count(k) > 0) kinds.add(k);
            double[] sc = new double[kinds.size()]; String[] why = new String[kinds.size()]; for (int i = 0; i < sc.length; i++) { sc[i] = i + 1; why[i] = "큰 침식부터"; }
            kind = kinds.size() == 1 ? kinds.get(0) : kinds.get(io.choose("칠 침식을 고르세요:", namesOf(kinds), sc, why));
        }
        final String k = kind; final Land from = l; List<Land> adj = new ArrayList<>(); for (int a : l.adj) if (id.equals(Route.CROQUET) ? !crossesBack(l, byId.get(a), k) : !frozen(byId.get(a))) adj.add(byId.get(a));
        landNoteTitle = t.name; landNote = id.equals(HORN) ? x -> { from.natives--; x.natives++; Land f = stompTarget(); from.natives++; x.natives--; return f == null ? "" : "앨리스가 밟을 땅: " + f.def.name; } : x -> x.invaders() > 0 ? "부딪힘! 둘 다 피해 1" : "옮기기만 함";
        Land to;
        try { to = pickLand(adj, id.equals(HORN) ? "주민을 어디로 부를까요?" : j(kindName(k), "을") + " 어디로 칠까요?", x -> id.equals(HORN) ? hornValue(from, x) : (x.invaders() > 0 ? 3 : 0) - lookahead(x, null) * 0.3); }
        finally { landNote = null; landNoteTitle = null; }
        if (to == null) return;
        l.add(k, -1); to.add(k, 1); l.trimHurt();
        io.println("  " + kindName(k) + " : [" + l.id + "] -> [" + to.id + "]"); io.event("move", l.id, to.id, kindName(k) + (id.equals(HORN) ? " 부름" : " 침"));
        if (id.equals(Route.CROQUET)) roll(l, to, k, inRule(Route.CROQUET) && route.inFront(l.id));
    }
    private double hornBest(Land l) { double b = 0; for (int a : l.adj) if (!frozen(byId.get(a))) b = Math.max(b, hornValue(l, byId.get(a))); return b; }

    /** 침식이 남아 있는 지나온 지역 수 (지금 지역은 빼고) */
    int leftRegions() { int c = 0; for (Route.Region g : route.order) if (g != route.front()) for (LandDef d : g.lands) if (byId.get(d.id).invaders() > 0) { c++; break; } return c; }

    /** 지역을 되찾음: 유산과 보상 → 갈림길에서 고르기 (비전투 칸이면 들렀다가 다시 고르기) → 새 지역. 이동하는 동안 라운드는 멈춰 있다 */
    private void nextRegion() {
        final Spirit s = spirits.get(0); current = s; route.cleared = true;
        Route r = route; Route.Region from = route.front(); Route.Trait done = r.trait(from); int bonus = 0;
        if (!done.rule.isEmpty()) { gainLegacy(from); io.pauseStep("유산"); }
        if (!done.reward.isEmpty()) bonus = reward(s, done.reward);
        if (r.deep(from)) gainOne(s, "지역 보상 · 대형 카드 1장을 고르세요:", drawFor(s, majorDeck, Math.min(3, majorDeck.size())), new ArrayList<>());
        r.log.add(new int[] {1, round - r.start, blightUsed()});
        Route.Region to; int exit = 0, enter;
        while (true) {
            to = pickNext(); Route.Road w = r.road(r.here().id, to.id); if (exit == 0) exit = w.a;
            enter = w.b; r.path.add(to);
            if (to.battle()) break;
            io.println("\n===== " + to.name + " ====="); io.println("· " + (to.layer + 1) + "번째 칸");
            visit(s, to.stop);
        }
        openRegion(to, exit, enter); r.used.clear();
        int late = to.center ? leftRegions() * route.leftover : 0, back = route.refresh > 0 ? s.discard.size() : 0;
        for (int i = 0; i < late; i++) byId.get(to.lands.get(i % 3).id).towns++; // 앞의 3칸이 경계
        if (back > 0) { s.hand.addAll(s.discard); s.discard.clear(); } r.mushroom = r.mushroomNext = -1;
        if (inRule(Route.MUSHROOM)) { r.mushroom = to.lands.get(rnd.nextInt(to.lands.size())).id; r.mushroomNext = nextMushroom(r.mushroom); }
        if (to.center) { int own = 0; for (Land l : lands) own += l.presence[s.idx]; atHole = new int[] {round, own, legacyCount(), blightUsed(), leftRegions(), growthFull() ? 1 : 0}; }
        Land foot = byId.get(enter); foot.presence[s.idx]++; // 다리를 건너며 하나 놓음
        ev("presence", foot, "꿈조각 +1");
        io.println("\n===== " + to.name + " ====="); io.println("· " + (to.layer + 1) + "번째 칸");
        if (!to.center) for (String x : r.info(to)) io.println("· " + x);
        io.println("· 꿈조각 1개가 다리 끝 " + foot.def.name + "에 놓였어요");
        if (to.center) { for (String x : r.info(to)) io.println("· " + x); if (late > 0) io.println("· 못 치운 지역 " + leftRegions() + "곳 때문에 침식Ⅱ " + late + "개가 더 나왔어요"); }
        if (back > 0) io.println("· 버린 카드 " + back + "장이 손으로 돌아왔어요");
        io.pauseStep(to.name);
        s.energy += dealOp("energy"); extraPresence(dealOp("presence") + bonus);
        current = null;
    }
    /** 갈림길에서 다음 칸 고르기 (하나뿐이면 묻지 않음) */
    private Route.Region pickNext() {
        List<Route.Region> opts = route.options(); if (opts.size() == 1) return opts.get(0);
        Io.Ask a = new Io.Ask("다음에 갈 칸을 고르세요:"); a.kind = Io.KIND_REGION; a.ids = new ArrayList<>();
        for (Route.Region g : opts) { a.ids.add(g.id); a.labels.add(route.choice(g)); }
        return opts.get(io.ask(a));
    }
    /** 비전투 칸에서 하는 일 */
    private void visit(Spirit s, String stop) {
        switch (stop) {
            case Route.REST: rest(s); break;
            case Route.DEAL: deal(s); break;
            case Route.UPGRADE: forge(s); break;
            default: gainOne(s, "보물 · 새 카드 1장을 고르세요:", drawFor(s, majorDeck, Math.min(1, majorDeck.size())), drawFor(s, minorDeck, Math.min(2, minorDeck.size())));
        }
    }
    /** 카드 강화 칸: 카드 2장 강화와 대표 카드 바꾸기 중 하나 (그냥 지나가도 됨) */
    private void forge(Spirit s) {
        Io.Ask a = new Io.Ask("카드 강화예요. 하나를 고르세요:"); a.labels.add("카드 2장 강화\n고른 카드의 숫자 +1");
        boolean swap = false; for (CardDef v : route.variants) swap |= owned(s, v.base) != null;
        if (swap) a.labels.add("대표 카드 바꾸기\n두 갈래 중 하나로");
        a.scores = swap ? new double[] {1.2, 1} : new double[] {1.2}; a.reasons = swap ? new String[] {"카드 2장이 더 세짐", "카드가 달라짐"} : new String[] {"카드 2장이 더 세짐"}; a.skipLabel = "그냥 지나가기";
        int k = io.ask(a); if (k == 0) { upgradeOne(s); upgradeOne(s); } else if (k == 1) transformOne();
    }
    /** 지역 보상. 꿈조각은 새 지역에 놓을 수 있게 나중에: 놓을 개수를 돌려준다 */
    private int reward(Spirit s, String kind) {
        switch (kind) {
            case "minor": gainOne(s, "지역 보상 · 소형 카드 1장을 고르세요:", new ArrayList<>(), drawFor(s, minorDeck, Math.min(3, minorDeck.size()))); break;
            case "major": gainOne(s, "지역 보상 · 대형 카드 1장을 고르세요:", drawFor(s, majorDeck, Math.min(3, majorDeck.size())), new ArrayList<>()); break;
            case "upgrade2": upgradeOne(s); upgradeOne(s); break;
            case "upgrade": upgradeOne(s); break;
            case "transform": transformOne(); break;
            case "heal": healPool(2); break;
            default: return 2;
        }
        return 0;
    }
    private void healPool(int n) {
        n = Math.min(n, blightUsed()); blightPool += n;
        io.println(n == 0 ? "치울 얼룩이 없어요" : "얼룩 -" + n + " (" + blightUsed() + "/" + blightCap + ")"); io.pauseStep(n == 0 ? "얼룩이 없어요" : "얼룩을 치웠어요");
    }
    /** 쉼터: 얼룩 치우기와 카드 강화 중 하나 (그냥 지나가도 됨) */
    private void rest(Spirit s) {
        Io.Ask a = new Io.Ask("쉼터예요. 하나를 고르세요:"); a.labels.add("얼룩 2 치우기\n지금 얼룩 " + blightUsed() + "/" + blightCap); a.labels.add("카드 1장 강화\n고른 카드의 숫자 +1");
        a.scores = new double[] {blightUsed() >= 4 ? 2 : blightUsed() * 0.3, 1}; a.reasons = new String[] {"얼룩 여유가 적음", "카드가 더 세짐"}; a.skipLabel = "그냥 지나가기";
        int k = io.ask(a); if (k == 0) healPool(2); else if (k == 1) upgradeOne(s);
    }
    /** 봇 측정용: 비전투 칸까지 넣은 지나온 칸 이름들 */
    public List<String> pathNames() { List<String> l = new ArrayList<>(); for (Route.Region g : route.path) l.add(g.name); return l; }
    /** 봇 측정용: 들른 지역 id 들, 얻은 유산 수, 거친 지역 수 */
    public List<String> visited() { List<String> l = new ArrayList<>(); for (Route.Region g : route.order) l.add(g.id); return l; }
    public List<String> visitedNames() { List<String> l = new ArrayList<>(); for (Route.Region g : route.order) l.add(g.name); return l; }
    public int legacyCount() { return route.legacies.size(); }
    public int harshCount() { int n = 0; for (Route.Region g : route.order) if (route.trait(g).harsh()) n++; return n; }

    /** 대형·소형 후보 중 1장 받기 (받지 않을 수 있음). 나머지는 덱 맨 아래로 */
    private void gainOne(Spirit s, String prompt, List<CardDef> major, List<CardDef> minor) {
        List<CardDef> all = new ArrayList<>(major); all.addAll(minor);
        int k = all.isEmpty() ? -1 : midPick(s, prompt, all, "받지 않기");
        if (k >= 0) { CardDef x = all.get(k); s.hand.add(x); major.remove(x); minor.remove(x); io.println(x.name + " 획득!"); }
        majorDeck.addAll(major); minorDeck.addAll(minor); trimCards(s);
    }

    /** 카드 1장 강화 (안 할 수 있음) */
    private void upgradeOne(Spirit s) {
        List<CardDef> from = new ArrayList<>(), to = new ArrayList<>();
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard)) for (CardDef x : l) if (!x.name.endsWith("+") && x.canUp()) { from.add(x); to.add(x.up()); }
        if (from.isEmpty()) return;
        Io.Ask a = new Io.Ask("강화할 카드 1장을 고르세요:"); a.kind = Io.KIND_PICK; a.skipLabel = "강화 안 하기"; a.cards = new ArrayList<>(); a.scores = new double[from.size()]; a.reasons = new String[from.size()];
        for (int i = 0; i < from.size(); i++) {
            Snapshot.CardView v = Snapshot.card(to.get(i)); v.was = Snapshot.card(from.get(i)); a.cards.add(v); a.labels.add(to.get(i).describe());
            String e = from.get(i).effect; a.scores[i] = 1 + (e.contains("damage_each") ? 5 : e.contains("damage") ? 2 : 0) + (e.contains("fear") ? 1 : 0) + (e.contains("defend") ? 0.7 : 0); a.reasons[i] = e.contains("damage") ? "피해가 커짐" : "더 세짐";
        }
        int k = io.ask(a); if (k < 0) return;
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard)) { int i = l.indexOf(from.get(k)); if (i >= 0) l.set(i, to.get(k)); }
        io.println(from.get(k).name + " 강화!");
    }

    /** 가질 수 있는 카드보다 많으면 넘친 만큼 잊는다 (길 고르기). 방금 얻은 카드도 고를 수 있다 */
    private void trimCards(Spirit s) { if (route != null) while (s.hand.size() + s.discard.size() + s.played.size() > route.cards) forget(s, "카드는 " + route.cards + "장까지예요. 잊을 카드 1장을 고르세요:"); }
    private void forget(Spirit s, String prompt) {
        List<CardDef> all = new ArrayList<>(s.hand); all.addAll(s.discard); all.addAll(s.played); if (all.isEmpty()) return;
        List<String> names = new ArrayList<>(); double[] sc = new double[all.size()]; String[] why = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            CardDef x = all.get(i); names.add(x.describe()); why[i] = "가장 가벼운 카드";
            sc[i] = 10 - x.cost - (x.name.endsWith("+") ? 1.5 : 0) - (x.type.equals("unique") ? 1 : 0) - (x.effect.contains("damage") ? 0.8 : 0);
        }
        CardDef f = all.get(chooseCard(prompt, all, names, sc, why));
        if (!s.hand.remove(f) && !s.discard.remove(f)) s.played.remove(f);
        io.println(j(f.name, "을") + " 잊었어요.");
    }

    /** 봇 측정용: 열린 지역 수, 지금 가진 카드 수, 성장 칸이 다 열렸는지, 받은 거래 이름 (없으면 "") */
    public int regionCount() { return route.order.size(); }
    public int cardCount() { Spirit s = spirits.get(0); return s.hand.size() + s.discard.size() + s.played.size(); }
    public boolean growthFull() { return tracksFull(spirits.get(0)); }
    public String dealName() { return taken == null ? "" : taken.name; }
    /** 봇 측정용: 지나온 지역마다 {되찾았는지, 라운드 수, 떠날 때 얼룩} */
    public List<int[]> regionLog() { return route.log; }
    /** 봇 측정용: 토끼굴에 들어설 때 {라운드, 꿈조각, 유산, 얼룩, 침식이 남은 지역, 성장 칸이 다 열렸는지} (못 갔으면 null), 싸운 지역마다의 땅 수 */
    public int[] atHole;
    public List<Integer> sizes() { List<Integer> l = new ArrayList<>(); for (Route.Region g : route.order) l.add(g.lands.size()); return l; }
    public int blightUsed() { return blightCap - blightPool; }
    /** 받은 거래 (없으면 null) */
    private Route.Offer taken;
    private int dealOp(String op) {
        int n = 0; if (taken != null) for (String o : taken.ops.split(";")) if (o.trim().startsWith(op + ":")) n += Integer.parseInt(o.trim().substring(op.length() + 1));
        return n;
    }
    /** 길 위의 인물 거래. 거절할 수 있음 */
    private void deal(Spirit s) {
        Route.Person who = route.person(); List<Route.Offer> can = new ArrayList<>();
        for (Route.Offer d : who.offers) if (d.blight() <= blightPool) can.add(d); // 얼룩 한도를 넘기는 거래는 안 됨
        if (can.isEmpty()) return;
        Io.Ask a = new Io.Ask(who.name + "의 거래. " + who.line); a.skipLabel = "거절"; a.skipReason = "대가 없이 그대로 갈 때"; a.scores = new double[can.size()];
        for (Route.Offer d : can) a.labels.add(d.name + "\n" + d.text);
        int k = io.ask(a); if (k < 0) { io.println(who.name + "의 거래를 거절함"); return; }
        taken = can.get(k); io.println("거래: " + taken.name + " · " + taken.text);
        blightPool -= dealOp("blight"); blightCap += dealOp("limit"); blightPool += dealOp("limit");
        for (TrackSlot t : s.def.energyTrack) t.value = Math.max(0, t.value + dealOp("income"));
        for (TrackSlot t : s.def.playsTrack) t.value += dealOp("plays");
        if (!dealAhead) for (Land l : lands) if (l.def.coastal) l.explorers += dealOp("enemy"); // 예전 저장. 지금은 새 지역을 열 때 놓는다 (openRegion)
        for (String o : taken.ops.split(";")) switch (o.trim()) {
            case "major": gainOne(s, "대형 카드 1장을 고르세요:", drawFor(s, majorDeck, Math.min(3, majorDeck.size())), new ArrayList<>()); break;
            case "minor": gainOne(s, "소형 카드 1장을 고르세요:", new ArrayList<>(), drawFor(s, minorDeck, Math.min(3, minorDeck.size()))); break;
            case "lose": forget(s, "버릴 카드 1장을 고르세요:"); break;
            default: break;
        }
    }

    /** 내 꿈조각이 있는 다른 땅 n곳까지 피해 dmg 씩 */
    private void spread(Spirit s, Land from, int n, int dmg) {
        Set<Land> done = new HashSet<>(); done.add(from);
        for (int i = 1; i <= n && !over; i++) {
            List<Land> cand = new ArrayList<>();
            for (Land x : lands) if (!done.contains(x) && x.presence[s.idx] > 0 && x.invaders() > 0) cand.add(x);
            if (cand.isEmpty()) return;
            Land to;
            landSkip = "그만하기"; landNoteTitle = "피해 " + dmg; landNote = x -> preview(Collections.singletonList("damage:" + dmg), x);
            try { to = pickLand(cand, "번질 땅을 고르세요 (" + i + "/" + n + "):"); }
            finally { landSkip = null; landNote = null; landNoteTitle = null; }
            if (to == null) return;
            done.add(to); damage(to, dmg);
        }
    }
    /** 땅에 따라 달라지는 효과를 그 땅의 숫자로 바꾼 글 (미리보기·추천용) */
    private List<String> forLand(List<String> effects, Spirit s, Land l) {
        if (twice(l) > 1) { List<String> two = new ArrayList<>(); for (String e : effects) two.add(boost(e, l)); effects = two; }
        boolean any = false; for (String e : effects) any |= e.contains("damage_per_presence:");
        if (!any || s == null) return effects;
        List<String> out = new ArrayList<>();
        for (String e : effects) {
            List<String> ops = new ArrayList<>();
            for (String op : e.split(";")) ops.add(op.startsWith("damage_per_presence:") ? "damage:" + l.presence[s.idx] * Integer.parseInt(op.substring(20)) : op);
            out.add(String.join(";", ops));
        }
        return out;
    }

    private static final int SMILE_CHASE = 2;
    /** "남는 웃음"으로 달아날 침식Ⅰ. 피해를 나누는 중에 말 수가 바뀌지 않게, 하던 능력이 끝난 뒤에 없앤다 */
    private int fleeing;
    /** 혼란을 n 얻으면 "남는 웃음"으로 달아날 침식Ⅰ 수 (미리보기용. 판에 남은 수는 따지지 않음) */
    private int chased(int n) {
        if (!newSpecials || n <= 0) return 0;
        int cards = (fear + n) / fearCap, per = 0; if (route == null) cards = Math.min(cards, terrorDeck.size());
        for (Spirit s : spirits) if (special(s, "fog")) per += SMILE_CHASE;
        return cards * per;
    }
    /** 침식Ⅰ이 가장 많은 땅부터 하나씩. 제거라서 혼란은 주지 않음 */
    private void flee() {
        int n = fleeing; fleeing = 0;
        for (; n > 0; n--) {
            Land from = null; for (Land l : lands) if (!frozen(l) && l.explorers > 0 && (from == null || l.explorers > from.explorers)) from = l;
            if (from == null) return;
            from.explorers--; countKill("explorer"); from.trimHurt();
            io.println("  [" + from.id + "] " + from.def.name + ": 남는 웃음에 침식Ⅰ 1개가 달아남"); ev("destroy", from, "침식Ⅰ 달아남");
        }
    }

    boolean checkEnd() {
        if (over) return true;
        if (fleeing > 0) flee();
        String loss = specialLoss();
        if (loss != null) { end(false, loss); return true; }
        if (route != null && !route.atCenter()) return false; // 앞 지역을 다 치우면 이기는 대신 다음 지역이 열린다 (nextRegion)
        if (winGoalLeft() == 0) switch (goalLevel()) {
            case 1: end(true, "침식을 모두 몰아냈어요!"); break;
            case 2: end(true, "침식Ⅱ·침식Ⅲ이 모두 사라졌어요. 침식들이 떠나요!"); break;
            default: end(true, "침식Ⅲ이 모두 사라졌어요. 침식들이 떠나요!");
        }
        return over;
    }
}
