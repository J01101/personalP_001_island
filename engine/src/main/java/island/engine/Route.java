package island.engine;

import java.util.*;

/**
 * 길 고르기 (data/route.txt): 재판정에서 갈림길을 지나 토끼굴까지 가는 한 판. 싸우는 지역(전선)이 옮겨 간다.
 * 지도의 칸은 전투 지역이거나 비전투 칸(쉼터, 보물, 카드 강화, 거래)이고, 고른 길에 따라 전투 수가 달라진다.
 * 이 클래스는 지도와 갈림길, 칸마다의 내용, 지나온 길, 되찾아 얻은 유산을 맡는다. 진행은 Game 이 한다.
 * 갈림길의 배치는 판 씨앗으로 섞고, 섞인 결과는 처음부터 모두 보여 준다.
 */
public final class Route {
    /** 지도의 칸 하나. stop 이 빈 글이면 전투 지역, 아니면 비전투 칸 (땅이 없음) */
    static final class Region {
        String id, name, stop = ""; boolean center; /** 갈림길 층 (0 = 시작) */ int layer; /** 지도에서 차지하는 자리 {행, axial 열} */ List<int[]> cells = new ArrayList<>();
        boolean battle() { return stop.isEmpty(); }
        /** 지도에서 한가운데 {행, 열} */
        float[] mid() { float[] m = new float[2]; for (int[] c : cells) { m[0] += c[0]; m[1] += c[1]; } m[0] /= cells.size(); m[1] /= cells.size(); return m; }
        int forts, towns, explorers, natives; /** 이 지역에서 침식Ⅱ·Ⅲ 체력 +, 열릴 때 경계마다 침식Ⅰ + (거친 지역) */ int hp, entry;
        final List<LandDef> lands = new ArrayList<>();
        /** 시작 말 (자리는 열릴 때 섞음) */
        void startPieces() {
            for (int i = 0; i < forts; i++) lands.get(i).forts++;
            for (int i = 0; i < towns; i++) lands.get((forts + i) % lands.size()).towns++;
            for (int i = 0; i < explorers; i++) lands.get(3).explorers++;
            for (int i = 0; i < natives; i++) lands.get(i % lands.size()).natives++;
            lands.get(0).disease++; lands.get(1).beasts++;
        }
        Region copy() {
            Region c = new Region(); c.id = id; c.name = name; c.center = center; c.forts = forts; c.towns = towns; c.explorers = explorers; c.natives = natives; c.hp = hp; c.entry = entry; c.stop = stop; c.layer = layer; c.cells = cells;
            for (LandDef d : lands) c.lands.add(d.copy());
            return c;
        }
    }
    /** 인물의 거래 하나. ops 는 route.txt 의 효과 글 */
    static final class Offer {
        String id, name, text, ops;
        int blight() { int n = 0; for (String o : ops.split(";")) if (o.trim().startsWith("blight:")) n += Integer.parseInt(o.trim().substring(7)); return n; }
    }
    /** 거래를 제안하는 인물 */
    static final class Person { String id, name, line; final List<Offer> offers = new ArrayList<>(); }

    static final String CROQUET = "croquet", TEA = "tea", MUSHROOM = "mushroom", RABBIT = "rabbithouse";
    /** 비전투 칸 */
    static final String REST = "rest", DEAL = "deal", TREASURE = "treasure", UPGRADE = "upgrade";
    /** 위협: 침식Ⅱ 1개 더 / 등장 때마다 침식Ⅰ 1개 더 / 주민 없음 */
    static final String TOWN = "town", EXPLORE = "explore", NO_NATIVE = "nonative";

    /** 갈림길 지역 하나에 붙는 것. rule 이 빈 글이면 평범한 지역(유산 없음), threat 가 빈 글이면 순한 지역 */
    static final class Trait {
        String rule = "", threat = "", reward = "";
        boolean harsh() { return !threat.isEmpty(); }
    }
    /** 두 칸을 잇는 길. a·b = 길 끝의 땅 번호 (비전투 칸 쪽은 0) */
    static final class Road { String from, to; int a, b; }

    // ---- 판이 도는 동안 바뀌지 않는 것 (route.txt 와 씨앗에서)
    private long seed;
    /** 토끼굴을 뺀 칸들 (첫째 = 시작 지역), 마지막 지역 */
    final List<Region> ring = new ArrayList<>(); Region center;
    /** 이 모드에서만 덮어쓰는 settings.txt 의 값 */
    final Map<String, Integer> settings = new LinkedHashMap<>();
    /** 대표 카드의 갈래 (CardDef.base 가 있음) */
    final List<CardDef> variants = new ArrayList<>();
    private final List<Person> persons = new ArrayList<>();
    /** 얼룩 한도, 가질 수 있는 카드 수, 새 지역이 열릴 때 경계마다 침식Ⅰ, 층마다 현실 카드 단계 */
    int limit, cards, entryExplorer; int[] stages;
    /** 한 지역에 lateFrom 라운드보다 오래 머물면 등장하는 땅마다 침식Ⅰ + / 지역마다 급한 불 끄기 횟수 / 침식이 남은 지역마다 토끼굴에 더 나오는 침식Ⅱ / 새 지역에서 버린 카드를 돌려받는지 / 이 층부터 되찾을 때 대형 카드도 고름 (0 = 없음) */
    int lateFrom, lateExtra, holds, leftover, refresh, deepMajor;
    /** 비좁은 집: 침식이 이만큼 모인 땅은 라운드 끝에 넘침 / 토끼굴: 이 라운드마다 현실화 (0 = 없음), 강제 현실화의 침식Ⅰ */
    int crowd, realityEvery, realityExplorers;
    /** 완주했을 때 / 졌을 때 결과 화면의 짧은 장면 */
    String winScene = "", loseScene = "";
    /** 몇 회차인지, 갈림길 지역에서도 이 라운드마다 현실화 (0 = 토끼굴에서만), 시작할 때 대표 카드의 갈래를 고르는지, 시작 장면 (빈 글 = 시작 지역의 장면) */
    int cycle = 1, forkReality; boolean branch; String startScene = "";
    /** 새 갈림길 지역마다 더 놓는 꿈조각, 새 지역마다 땅 하나가 평범해지는 라운드 수 (0 = 없음) */
    int entryPresence, plainRounds;
    /** 지금 지역의 평범해진 땅 (없으면 -1). 침식이 있는 동안 꿈조각을 놓을 수 없다. 라운드 시작에만 바뀐다 (RoutePlay.announceReality) */
    int plain = -1;
    /** 규칙 21 전의 저장: 짓밟기가 토끼의 집에 있고 (침식을 모두 없앰) 비좁은 집과 현실화가 없음 */
    boolean stompHouse;
    /** 토끼굴에서는 혼란 단계와 상관없이 침식을 모두 없애야 이김 */
    boolean endAll;
    /** 이 모드에서만 바꾸는 성장 선택지 (수호자 id → 줄들) */
    final Map<String, List<String>> growth = new HashMap<>();
    /** growth 에서 모든 수호자에게 더하는 급한 불 끄기 */
    static final String HOLD = "hold";
    final List<Road> roads = new ArrayList<>();
    final Map<String, Trait> traits = new HashMap<>();

    // ---- 진행 상태
    /** 싸운 지역이 열린 순서. 마지막이 지금 싸우는 (또는 방금 되찾은) 지역. 비전투 칸은 넣지 않는다 */
    final List<Region> order = new ArrayList<>();
    /** 비전투 칸까지 넣은 지나온 길. 마지막이 지금 있는 칸 */
    final List<Region> path = new ArrayList<>();
    /** 지나온 두 전투 지역을 잇는 땅 번호 둘. 사이에 비전투 칸이 있어도 바로 이어진다 */
    final List<int[]> bridges = new ArrayList<>();
    /** 봇 비교용: 중간 전투가 꼭 이만큼인 길만 고르게 함 (0 = 제한 없음) */
    int battles;
    /** 지금 지역을 되찾아 다음 지역으로 넘어가는 중 */
    boolean cleared;
    /** 지금 지역이 열린 라운드, 지금 지역에서 급한 불 끄기를 고른 횟수 (holds 번까지) */
    int start = 1, held;
    /** 현실 덱 카드마다 몇 번째 층 몫인지 (Game.invaderDeck 과 나란히) */
    final List<Integer> deckOf = new ArrayList<>();
    /** 봇 측정용 (Game.regionLog) */
    final List<int[]> log = new ArrayList<>();
    /** 되찾은 갈림길 지역의 유산 (얻은 순서, 룰 이름) */
    final List<String> legacies = new ArrayList<>();
    /** 이번 지역에서 이미 쓴 유산 (지역마다 1번짜리) */
    final Set<String> used = new HashSet<>();
    /** 거대 버섯이 있는 땅과 다음에 갈 땅 (없으면 -1), 포자로 심은 땅 (이번 라운드만) */
    int mushroom = -1, mushroomNext = -1, spore = -1;
    /** 이번 라운드에 앨리스가 쓸 현실화 (Game.BUILD 등, 없거나 쓴 뒤면 -1)와 그 땅 */
    int reality = -1, realityAt;
    /** 멈춘 티타임: 이번 라운드 앨리스의 차례를 건너뜀 */
    boolean stopped;
    /** 앨리스의 차례가 이번 라운드의 두 번째인지 (다과회) */
    boolean second;

    /** 지역마다 준비하는 등장 카드 수 */
    static final int DECK = 60;
    /** 한 판에서 들르는 칸 수 (층 수) */
    int steps() { return center.layer + 1; }

    static String placeName(String p) { return p.equals(REST) ? "쉼터" : p.equals(DEAL) ? "거래" : p.equals(UPGRADE) ? "카드 강화" : "보물"; }
    static String placeText(String p) { return p.equals(REST) ? "얼룩 2 치우기 또는 카드 1장 강화" : p.equals(DEAL) ? "인물의 제안, 거절 가능" : p.equals(UPGRADE) ? "카드 2장 강화 또는 대표 카드 바꾸기" : "카드 3장 중 1장"; }
    static String threatText(String t) { return t.equals(TOWN) ? "침식Ⅱ 1개 더" : t.equals(EXPLORE) ? "등장 때마다 침식Ⅰ 1개 더" : t.equals(NO_NATIVE) ? "주민 없음" : "없음"; }
    static String rewardText(String r) {
        switch (r) {
            case "minor": return "소형 카드 1장"; case "upgrade": return "카드 1장 강화"; case "heal": return "얼룩 2 치우기";
            case "major": return "대형 카드 1장"; case "transform": return "대표 카드 바꾸기"; case "presence": return "꿈조각 2개"; default: return "카드 2장 강화";
        }
    }
    String ruleText(String r) {
        switch (r) {
            case CROQUET: return "밀린 침식이 계속 굴러가요. 부딪히면 둘 다 피해 1, 맞은 침식도 굴러가요. 라운드마다 홍학 망치 1번";
            case TEA: return "홀수 라운드는 앨리스가 쉬고, 짝수 라운드는 두 번 와요";
            case MUSHROOM: return "거대 버섯 땅에서는 카드 숫자도, 침식의 공격도 2배. 버섯은 라운드마다 옮겨 가요";
            case RABBIT: if (!stompHouse) return "라운드 끝에 침식이 " + crowd + "개 이상인 땅은 " + (crowd - 1) + "개만 남아요. 나머지는 옆 땅으로 밀려나며 피해 1";
                return "라운드 끝마다 앨리스가 주민이 가장 많은 땅을 밟아요. 침식은 사라지고 얼룩 1. 라운드마다 나팔로 주민 1명을 옮겨요";
            default: return "특별한 룰 없음";
        }
    }
    /** 유산 {이름, 설명} */
    static String[] legacy(String r) {
        switch (r) {
            case CROQUET: return new String[] {"홍학 망치", "라운드마다 1번, 침식 1개를 옆 땅으로 쳐요. 부딪히면 둘 다 피해 1"};
            case TEA: return new String[] {"멈춘 티타임", "지역마다 1번, 이번 라운드 앨리스의 차례를 멈춰요. 라운드 수도 안 늘어요"};
            case MUSHROOM: return new String[] {"버섯 포자", "지역마다 1번, 이번 라운드 한 땅에 거대 버섯을 심어요. 카드 숫자도 침식의 공격도 2배"};
            default: return new String[] {"앨리스의 발", "지역마다 1번, 고른 땅의 침식을 모두 없애요. 대신 얼룩 1"};
        }
    }

    static String hpText(Region r) { return "침식Ⅱ·Ⅲ 체력 +" + r.hp; }

    Road road(String from, String to) { for (Road r : roads) if (r.from.equals(from) && r.to.equals(to)) return r; return null; }
    Trait trait(Region r) { Trait t = traits.get(r.id); return t == null ? new Trait() : t; }

    /** from 에서 to 까지 길이 이어지는지 (같은 곳이면 참) */
    boolean reach(String from, String to) { if (from.equals(to)) return true; for (Road r : roads) if (r.from.equals(from) && reach(r.to, to)) return true; return false; }

    private static String realityText(int every) { return every + "라운드마다 앨리스가 현실화를 써요. 공격, 강화, 등장 중 하나가 늘고, 라운드 시작에 알려 줘요"; }
    String plainText() { return "땅 하나가 평범해져요. " + plainRounds + "라운드 동안, 그 땅의 침식을 다 없애기 전에는 꿈조각을 놓을 수 없어요"; }
    /** 지역 설명 줄들 (갈림길에서 고를 때와 지도에서 눌러 볼 때) */
    List<String> info(Region r) {
        if (!r.battle()) return new ArrayList<>(Arrays.asList(placeText(r.stop), "싸우지 않는 칸이에요"));
        List<String> l = new ArrayList<>(); Trait t = traits.get(r.id);
        if (t == null) {
            l.add(r.center ? (endAll ? "침식을 모두 없애면 완주예요. 혼란 단계가 올라도 조건은 그대로예요" : "마지막 지역, 되찾으면 완주") : "시작 지역. 특별한 룰 없음");
            if (r.center && !stompHouse) {
                l.add("라운드 끝마다 앨리스가 주민이 가장 많은 땅을 밟아요. 침식Ⅰ은 사라지고 얼룩 1. 나팔로 주민 1명을 옮길 수 있어요");
                if (realityEvery > 0) l.add(realityText(realityEvery));
            }
            if (plainRounds > 0) l.add(plainText()); if (r.hp > 0) l.add(hpText(r)); return l; }
        l.add("룰: " + ruleText(t.rule));
        if (t.harsh()) l.add("위협: " + threatText(t.threat));
        if (forkReality > 0) l.add(realityText(forkReality)); if (plainRounds > 0) l.add(plainText());
        if (r.hp > 0) l.add(hpText(r));
        l.add("보상: " + rewards(r));
        l.add("유산: " + (t.rule.isEmpty() ? "없음" : legacy(t.rule)[0] + " · " + legacy(t.rule)[1]));
        return l;
    }
    /** 이 지역을 되찾으면 대형 카드도 고르는지 */
    boolean deep(Region r) { return deepMajor > 0 && r.layer >= deepMajor && !r.center; }
    private String rewards(Region r) { return rewardText(trait(r).reward) + (deep(r) ? ", 대형 카드 1장" : ""); }
    /** 갈림길 선택지의 글: 전투 지역은 이름과 위협, 룰, 보상과 유산. 비전투 칸은 하는 일 */
    String choice(Region g) {
        if (!g.battle()) return g.name + " · 비전투\n" + placeText(g.stop);
        if (g.center) return g.name + " · 마지막 전투\n" + info(g).get(0);
        Trait t = trait(g);
        return g.name + " · 전투, " + (t.harsh() ? "거친 지역 (" + threatText(t.threat) + ")" : "순한 지역") + "\n" + (t.rule.isEmpty() ? "" : "룰: " + ruleText(t.rule) + "\n")
                + "보상: " + rewards(g) + (t.rule.isEmpty() ? "" : " + 유산 " + legacy(t.rule)[0]);
    }

    // ---------------------------------------------------------------- 상태
    /** 열린 지역 수 - 1 (0 = 첫 지역) */
    int idx() { return order.size() - 1; }
    /** 지금 있는 칸 (비전투 칸일 수도 있음) */
    Region here() { return path.get(path.size() - 1); }
    Region front() { return order.get(order.size() - 1); }
    boolean atCenter() { return front().center; }
    /** 지금 지역의 몇 번째 라운드인지 */
    int roundIn(int round) { return Math.max(1, round - start + 1); }
    /** 오래 머문 지역이라 침식이 더 등장하는지 */
    boolean late(int round) { return lateExtra > 0 && roundIn(round) > lateFrom; }
    boolean inFront(int land) { for (LandDef d : front().lands) if (d.id == land) return true; return false; }
    List<Region> all() { List<Region> l = new ArrayList<>(ring); l.add(center); return l; }
    Region regionOf(int land) { for (Region r : all()) for (LandDef d : r.lands) if (d.id == land) return r; return null; }
    Region byId(String id) { for (Region r : all()) if (r.id.equals(id)) return r; return null; }
    /** 지금 칸에서 갈 수 있는 다음 칸들 */
    List<Region> options() {
        List<Region> out = new ArrayList<>(); int left = battles; for (Region r : path) if (r.battle() && r.layer > 0) left--;
        for (Road w : roads) if (w.from.equals(here().id)) { Region g = byId(w.to); if (battles == 0 || leaves(g, left)) out.add(g); }
        return out;
    }
    /** r 부터 토끼굴까지 중간 전투가 꼭 n번인 길이 있는지 */
    private boolean leaves(Region r, int n) {
        if (r.center) return n == 0;
        if (r.battle()) n--;
        for (Road w : roads) if (w.from.equals(r.id) && leaves(byId(w.to), n)) return true;
        return false;
    }

    private long mix(int salt) { return Dice.of(seed * 1000003L + salt).nextLong(); }
    /** cycle 번째로 섞은 혼란 카드 순서 */
    List<TerrorDef> terrorOrder(List<TerrorDef> all, int cycle) { List<TerrorDef> l = new ArrayList<>(all); Collections.shuffle(l, Dice.of(mix(5000 + cycle))); return l; }
    /** 이번 판에서 거래를 제안하는 인물 */
    Person person() { return persons.get(Dice.of(mix(2000)).nextInt(persons.size())); }

    /** 판 하나에서 쓸 새 상태: 바뀌지 않는 것은 함께 쓰고, 지역(땅)은 복사하고, 진행은 처음부터 */
    Route fresh() {
        Route k = new Route(); k.seed = seed; k.settings.putAll(settings); k.variants.addAll(variants); k.persons.addAll(persons); k.growth.putAll(growth); k.roads.addAll(roads); k.traits.putAll(traits);
        k.limit = limit; k.cards = cards; k.entryExplorer = entryExplorer; k.stages = stages; k.winScene = winScene; k.loseScene = loseScene;
        k.lateFrom = lateFrom; k.lateExtra = lateExtra; k.holds = holds; k.leftover = leftover; k.refresh = refresh; k.deepMajor = deepMajor; k.crowd = crowd; k.realityEvery = realityEvery; k.realityExplorers = realityExplorers; k.stompHouse = stompHouse; k.endAll = endAll;
        k.cycle = cycle; k.forkReality = forkReality; k.branch = branch; k.startScene = startScene; k.entryPresence = entryPresence; k.plainRounds = plainRounds;
        for (Region r : ring) k.ring.add(r.copy());
        k.center = center.copy(); k.battles = battles; k.order.add(k.ring.get(0)); k.path.add(k.ring.get(0));
        return k;
    }

    /** 한 판의 설정. 갈림길의 배치는 씨앗으로 정해진다 */
    public static Setup.Options options(DataSource ds, String spiritId, long seed) { return options(ds, spiritId, seed, 0); }
    /** battles : 봇 비교용. 중간 전투가 꼭 이만큼인 길만 (0 = 제한 없음) */
    public static Setup.Options options(DataSource ds, String spiritId, long seed, int battles) {
        return options(ds, spiritId, load(ds, Campaign.load(ds), seed, null), battles);
    }
    /** 봇 비교용: cycle 회차의 판 */
    public static Setup.Options cycleOptions(DataSource ds, String spiritId, long seed, int battles, int cycle) {
        return options(ds, spiritId, load(ds, Campaign.load(ds), seed, cycleBlock(ds, cycle)), battles);
    }
    /** route.txt 에 있는 마지막 회차 */
    public static int lastCycle(DataSource ds) { int n = 1; for (Data.Block b : Data.require(ds, "route.txt")) if (b.type.equals("cycle")) n = Math.max(n, b.getInt("no", 1)); return n; }
    /** no 회차의 [cycle] (1회차는 null) */
    private static Data.Block cycleBlock(DataSource ds, int no) {
        if (no <= 1) return null;
        for (Data.Block b : Data.require(ds, "route.txt")) if (b.type.equals("cycle") && b.getInt("no", 0) == no) return b;
        throw new IllegalStateException("route.txt 에 " + no + "회차가 없어요");
    }
    /** 2회차부터: [cycle] 에 적은 것만 1회차와 달라진다 */
    private void enter(Data.Block b) {
        cycle = b.getInt("no", 2); forkReality = b.getInt("fork_reality", 0); branch = b.getInt("branch", 0) > 0; startScene = b.get("start_scene", "");
        entryPresence = b.getInt("presence", 0); plainRounds = b.getInt("plain", 0);
        winScene = b.get("win_scene", "").replace("|", "\n"); loseScene = b.get("lose_scene", loseScene).replace("|", "\n");
    }
    /** 이 지역에서 앨리스가 현실화를 쓰는 라운드 간격 (0 = 쓰지 않음) */
    int realityIn(Region r) { return r == center ? realityEvery : r.layer > 0 ? forkReality : 0; }
    /** 예전 규칙의 판 (하던 판 저장과 예전 기록을 그대로 이어 두게). 20 = 1회차를 쉽게, 21 = 짓밟기를 토끼굴로 옮기고 비좁은 집과 현실화를 넣음, 24 = 토끼굴은 침식을 모두 없애야 이기고 체력 +3이 없음, 새 지역에 처음부터 있던 얼룩을 없앰, 25 = 대표 카드의 갈래에도 추가 효과, 27 = 2회차부터 지역이 큼 */
    static Setup.Options options(DataSource ds, String spiritId, long seed, String rules, int cycle) {
        int at = Integer.parseInt(rules); Data.Block later = cycleBlock(ds, cycle);
        Route r = load(ds, Campaign.load(ds), seed, at < 27 ? null : later); if (at < 27 && later != null) { r.enter(later); r.entryPresence = 0; }
        if (at < 20) { r.limit = 5; r.entryExplorer = 3; r.stages[1] = 3; }
        if (at < 21) { r.stompHouse = true; r.realityEvery = 0; }
        if (at < 24) { r.endAll = false; r.center.hp = 3; r.center.lands.get(2).blight++; for (Region g : r.ring) if (g.battle()) g.lands.get(2).blight++; }
        if (at < 25) for (CardDef c : r.variants) { c.sacred = null; c.bonuses.clear(); }
        return options(ds, spiritId, r, 0);
    }
    private static Setup.Options options(DataSource ds, String spiritId, Route r, int battles) {
        Campaign world = Campaign.load(ds); r.battles = battles; Region first = r.front();
        Setup.Options o = new Setup.Options();
        o.autoPick = true; o.difficulty = 1; o.players = 1; o.spiritIds = Collections.singletonList(spiritId); o.scenId = "none"; o.advId = "none";
        o.regionMap = new ArrayList<>(first.lands); for (LandDef d : o.regionMap) d.board = 1;
        o.regionName = first.name; o.regionScene = r.startScene.isEmpty() ? world.region(first.id).alice : r.startScene; o.route = r;
        return o;
    }

    /** 이 씨앗의 지도가 규칙에 맞는지. 맞으면 null, 아니면 무엇이 틀렸는지 (자동 테스트용) */
    public static String check(DataSource ds, long seed) {
        for (int n = 1; n <= lastCycle(ds); n++) { String bad = check(ds, seed, n); if (bad != null) return n + "회차: " + bad; }
        return null;
    }
    private static String check(DataSource ds, long seed, int cycle) {
        Route k = load(ds, Campaign.load(ds), seed, cycleBlock(ds, cycle)).fresh(); List<Region> all = k.all(); Set<String> cells = new HashSet<>(); Map<String, Integer> kinds = new TreeMap<>(); int fights = 0;
        for (Region g : all) {
            for (int[] c : g.cells) if (!cells.add(c[0] + "," + c[1])) return g.id + " 의 자리가 겹침";
            if (!g.battle()) { kinds.merge(g.stop, 1, Integer::sum); continue; }
            if (g != k.center && g.layer > 0) fights++;
            if (g.lands.size() != g.cells.size()) return g.id + " 의 땅 수가 모양과 다름";
            Set<Integer> in = new HashSet<>(Collections.singleton(g.lands.get(0).id)); Set<String> terrain = new HashSet<>(); int edge = 0;
            for (int n = 0; n < g.lands.size(); n++) for (LandDef d : g.lands) if (in.contains(d.id)) in.addAll(d.adj);
            for (LandDef d : g.lands) { terrain.add(d.terrain); if (d.coastal) edge++; for (int a : d.adj) if (!k.regionOf(a).id.equals(g.id)) return g.id + " 의 땅이 다른 지역과 붙어 있음"; }
            if (in.size() != g.lands.size()) return g.id + " 의 땅이 끊겨 있음";
            if (terrain.size() != 4 || edge != 3) return g.id + " 의 지형이나 경계 수가 다름";
            if (k.trait(g).rule.equals(RABBIT) && k.trait(g).threat.equals(NO_NATIVE)) return "토끼의 집에 주민이 없음";
        }
        if (all.size() != 14 || fights != FIGHTS) return "칸 수가 다름: " + all.size() + ", 전투 " + fights;
        boolean[] seen = new boolean[FORKS + 1]; String bad = k.follow(k.here(), 0, 0, seen);
        if (bad != null) return bad;
        for (int n = MIN_FIGHTS; n <= MAX_FIGHTS; n++) if (!seen[n]) return "전투 " + n + "번인 길이 없음";
        for (Region g : all) if (!k.reach(k.here().id, g.id) || !k.reach(g.id, k.center.id)) return g.id + " 에 갈 수 없거나 막다른 길";
        return null;
    }
    private String follow(Region r, int n, int quiet, boolean[] seen) {
        if (r.center) { if (n < MIN_FIGHTS || n > MAX_FIGHTS) return "중간 전투가 " + n + "번인 길이 있음"; seen[n] = true; return null; }
        if (r.battle()) { quiet = 0; if (r.layer > 0) n++; } else if (++quiet > 2) return "비전투 칸이 세 번 이어짐";
        int next = 0;
        for (Road w : roads) if (w.from.equals(r.id)) {
            Region g = byId(w.to); next++; if (g.layer != r.layer + 1) return "층을 건너뛰는 길이 있음";
            if ((w.a == 0) == r.battle() || (w.b == 0) == g.battle()) return "길 끝의 땅이 없음";
            String bad = follow(g, n, quiet, seen); if (bad != null) return bad;
        }
        return next < (r.layer < FORKS ? 2 : 1) ? "고를 칸이 모자람" : null;
    }

    // ---------------------------------------------------------------- 읽기
    /** 지도의 자리. row·col = 왼쪽 위 칸 (row 는 짝수) */
    private static final class Slot { String id; int layer, row, col; Region region; }

    /** later: 2회차부터의 [cycle]. sizes 가 있으면 전투 지역을 그 크기로 키운다 (null = 1회차, 또는 규칙 27 전의 저장) */
    static Route load(DataSource ds, Campaign world, long seed, Data.Block later) {
        Route k = new Route(); k.seed = seed; boolean big = later != null && later.get("sizes", null) != null;
        Random rnd = Dice.of(seed * 1000003L + 77);
        Map<String, Slot> slots = new LinkedHashMap<>(); List<Region> pool = new ArrayList<>(); List<String> stops = new ArrayList<>();
        Map<String, String> rules = new HashMap<>(); Region first = null; Map<Integer, List<List<int[]>>> shapes = new TreeMap<>(), wide = new TreeMap<>(); int deep = 0, deepFrom = 0; int[] hp = {0}; int hardHp = 0, hardEntry = 0; int[] sizeNative = new int[3], sizeTown = new int[3];
        for (Data.Block b : Data.require(ds, "route.txt")) switch (b.type) {
            case "route": {
                k.limit = b.getInt("limit", 10); k.cards = b.getInt("cards", 10);
                k.winScene = b.get("win_scene", "").replace("|", "\n"); k.loseScene = b.get("lose_scene", "").replace("|", "\n");
                k.entryExplorer = b.getInt("entry_explorer", 0); deep = b.getInt("deep_towns", 0); deepFrom = b.getInt("deep_from", 1); hardHp = b.getInt("harsh_hp", 0); hardEntry = b.getInt("harsh_entry", 0); k.lateFrom = b.getInt("late_from", 0); k.lateExtra = b.getInt("late_extra", 0); k.leftover = b.getInt("leftover", 0); k.crowd = b.getInt("crowd", 4); k.realityEvery = b.getInt("reality_every", 0); k.realityExplorers = b.getInt("reality_explorer", 2); k.refresh = b.getInt("refresh", 0); k.endAll = b.getInt("end_all", 0) > 0; k.deepMajor = b.getInt("deep_major", 0) > 0 ? deepFrom : 0;
                hp = ints(b.req("hp")); sizeNative = ints(b.get("size_natives", "0,0,0")); sizeTown = ints(b.get("size_towns", "0,0,0")); k.stages = ints(b.req("stages"));
                for (String x : b.req("stops").split(",")) { String[] f = x.trim().split(":"); for (int i = 0; i < Integer.parseInt(f[1]); i++) stops.add(f[0]); }
                break;
            }
            case "settings": for (Map.Entry<String, List<String>> e : b.values.entrySet()) k.settings.put(e.getKey(), Integer.parseInt(e.getValue().get(0))); break;
            case "growth": {
                k.growth.put(b.req("spirit"), b.all("line"));
                if (b.req("spirit").equals(HOLD)) for (String a : b.req("line").split(",")) if (a.trim().startsWith("hold:")) k.holds = Integer.parseInt(a.trim().substring(5));
                break;
            }
            case "slot": {
                Slot s = new Slot(); s.id = b.req("id"); s.layer = b.getInt("layer", 0);
                int[] c = ints(b.req("at")); s.row = c[0]; s.col = c[1];
                slots.put(s.id, s); break;
            }
            case "shape": {
                List<int[]> l = new ArrayList<>(); for (String c : b.req("cells").trim().split(" +")) l.add(ints(c));
                if (b.getInt("big", 0) == 0 || big) (b.getInt("big", 0) > 0 ? wide : shapes).computeIfAbsent(l.size(), x -> new ArrayList<>()).add(l); break;
            }
            case "region": {
                Region g = new Region(); g.id = b.req("id"); g.name = b.get("name", null) != null ? b.get("name", null) : world.region(g.id).name;
                g.forts = b.getInt("forts", 0); g.towns = b.getInt("towns", 0); g.explorers = b.getInt("explorers", 0); g.natives = b.getInt("natives", 0);
                for (String x : b.all("land")) { String[] f = x.split("\\|"); LandDef d = new LandDef(); d.terrain = f[0].trim(); d.name = f[1].trim(); g.lands.add(d); }
                String at = b.get("at", ""); g.center = at.equals("end");
                if (at.equals("start")) first = g; else if (g.center) k.center = g; else { pool.add(g); rules.put(g.id, b.get("rule", "")); }
                break;
            }
            case "person": {
                Person p = new Person(); p.id = b.req("id"); p.name = b.req("name"); p.line = b.get("line", "");
                for (String x : b.all("option")) {
                    String[] f = x.split("\\|"); Offer d = new Offer();
                    d.id = f[0].trim(); d.name = f[1].trim(); d.ops = f[2].trim(); d.text = f[3].trim(); p.offers.add(d);
                }
                k.persons.add(p); break;
            }
            case "card": {
                CardDef c = CardDef.from(b); k.variants.add(c); break;
            }
            default: break;
        }
        Set<String> known = new HashSet<>(); for (Data.Block b : Data.require(ds, "cards.txt")) if (b.type.equals("card")) known.add(b.req("id"));
        for (CardDef c : k.variants) if (!known.contains(c.base)) throw new IllegalArgumentException("route.txt: " + c.id + " 의 base 카드가 없습니다: " + c.base);
        int end = 0; for (Slot s : slots.values()) end = Math.max(end, s.layer);
        if (hp.length <= end || k.stages.length <= end) throw new IllegalStateException("route.txt: hp 와 stages 는 층마다 하나씩 있어야 합니다.");
        List<List<Slot>> rows = new ArrayList<>(); for (int i = 0; i <= end; i++) rows.add(new ArrayList<>());
        for (Slot s : slots.values()) rows.get(s.layer).add(s);
        rows.get(0).get(0).region = first; rows.get(end).get(0).region = k.center;
        List<String[]> roads = arrange(rows, pool, rules, stops, k, rnd);
        // 지역의 모양: 중간 지역은 4·5·6칸이 두 곳씩, 시작 지역은 5칸. 한 판에 같은 모양이 두 번 나오지 않는다
        for (List<List<int[]>> l : shapes.values()) Collections.shuffle(l, rnd);
        List<Integer> sizes = new ArrayList<>(Arrays.asList(4, 4, 5, 5, 6, 6)); int firstSize = 5; int[] bigNative = null, bigTown = null;
        if (big) { // 2회차부터: 모양도 말 수도 큰 지역의 것
            for (List<List<int[]>> l : wide.values()) Collections.shuffle(l, rnd);
            sizes.clear(); for (int x : ints(later.req("sizes"))) sizes.add(x);
            firstSize = later.getInt("start_size", 7); bigNative = ints(later.req("size_natives")); bigTown = ints(later.req("size_towns"));
        }
        Collections.shuffle(sizes, rnd);
        int no = 0; Map<String, LandDef> at = new HashMap<>();
        for (Slot s : slots.values()) {
            Region g = s.region; Trait t = k.trait(g); g.layer = s.layer;
            for (int[] c : !g.battle() ? STOP : (big && !g.center ? wide : shapes).get(g.center ? g.lands.size() : g == first ? firstSize : sizes.remove(0)).remove(0)) g.cells.add(new int[] {s.row + c[0], axial(s.row + c[0], s.col + c[1])});
            if (g.battle()) {
                fit(g, rnd); int n = g.lands.size();
                for (int i = 0; i < n; i++) {
                    LandDef d = g.lands.get(i); int[] c = g.cells.get(i);
                    d.id = no * 10 + i + 1; d.row = c[0]; d.col = c[1]; d.coastal = i < 3; at.put(d.row + "," + d.col, d);
                }
                g.hp = hp[s.layer] + (t.harsh() ? hardHp : 0); g.entry = t.harsh() ? hardEntry : 0;
                if (!g.center) { // 말 수는 땅 수에 맞춤
                    if (n > 6) { g.natives += bigNative[n - 7]; g.towns += bigTown[n - 7]; } else if (n != 5) { g.natives += sizeNative[n - 4]; g.towns += sizeTown[n - 4]; }
                    if (s.layer >= deepFrom) g.towns += deep;
                }
                if (t.threat.equals(TOWN)) g.towns++;
                if (t.threat.equals(NO_NATIVE)) g.natives = 0;
                g.startPieces();
            }
            if (!g.center) k.ring.add(g);
            no++;
        }
        for (LandDef d : at.values()) for (int[] n : DIRS) { LandDef e = at.get((d.row + n[0]) + "," + (d.col + n[1])); if (e != null) d.adj.add(e.id); }
        for (String[] x : roads) {
            Region a = slots.get(x[0]).region, b = slots.get(x[1]).region; Road w = new Road(); w.from = a.id; w.to = b.id;
            LandDef la = nearest(a, b), lb = nearest(b, a);
            w.a = la == null ? 0 : la.id; w.b = lb == null ? 0 : lb.id;
            k.roads.add(w);
        }
        k.order.add(first); k.path.add(first); if (later != null) k.enter(later);
        return k;
    }
    /** 비전투 칸이 차지하는 자리 (누르는 곳과 가운데를 정할 때만) */
    private static final List<int[]> STOP = Arrays.asList(new int[] {0, 1}, new int[] {1, 0}, new int[] {1, 1}, new int[] {2, 1});
    /** 땅을 모양에 맞춘다: 4칸이면 겹치는 지형 하나를 빼고, 여섯째부터는 모양이 그만큼 클 때만. 같은 지형끼리 되도록 붙지 않게 섞는다 */
    private static void fit(Region g, Random rnd) {
        int n = g.cells.size(); if (g.lands.size() < Math.min(n, 5)) throw new IllegalStateException("route.txt: " + g.id + " 의 땅이 모자랍니다.");
        if (n > g.lands.size()) throw new IllegalStateException("route.txt: " + g.id + " 의 땅이 " + n + "칸 모양에 모자랍니다.");
        while (g.lands.size() > Math.max(n, 5)) g.lands.remove(g.lands.size() - 1);
        if (n < g.lands.size()) {
            List<LandDef> twin = new ArrayList<>(); for (LandDef d : g.lands) for (LandDef e : g.lands) if (d != e && d.terrain.equals(e.terrain)) { twin.add(d); break; }
            g.lands.remove(twin.get(rnd.nextInt(twin.size())));
        }
        List<LandDef> best = null; int low = Integer.MAX_VALUE;
        for (int t = 0; t < 40 && low > 0; t++) {
            List<LandDef> l = new ArrayList<>(g.lands); Collections.shuffle(l, rnd); int bad = 0;
            for (int i = 0; i < n; i++) for (int j = 0; j < i; j++) if (l.get(i).terrain.equals(l.get(j).terrain) && touch(g.cells.get(i), g.cells.get(j))) bad++;
            if (bad < low) { low = bad; best = l; }
        }
        g.lands.clear(); g.lands.addAll(best);
    }
    private static boolean touch(int[] a, int[] b) { for (int[] d : DIRS) if (a[0] + d[0] == b[0] && a[1] + d[1] == b[1]) return true; return false; }
    private static int[] ints(String s) { String[] p = s.split(","); int[] n = new int[p.length]; for (int i = 0; i < n.length; i++) n[i] = Integer.parseInt(p[i].trim()); return n; }
    /** a 의 땅 중 b 와 가장 가까운 땅 (같으면 앞 번호). 비전투 칸이면 null */
    private static LandDef nearest(Region a, Region b) {
        LandDef best = null; double top = 1e9;
        for (LandDef d : a.lands) {
            double near = 1e9;
            if (b.battle()) for (LandDef e : b.lands) near = Math.min(near, dist(d.row, d.col, e.row, e.col)); else { float[] m = b.mid(); near = dist(d.row, d.col, m[0], m[1]); }
            if (near < top - 1e-6) { top = near; best = d; }
        }
        return best;
    }
    private static double dist(double r1, double c1, double r2, double c2) { double x = Math.sqrt(3) * (c1 - c2 + (r1 - r2) / 2), y = 1.5 * (r1 - r2); return Math.sqrt(x * x + y * y); }
    private static int axial(int row, int col) { return col - (row - (row & 1)) / 2; }
    /** 이웃 칸 (행, axial 열) */
    static final int[][] DIRS = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {-1, 1}, {1, -1}};

    /** 가운데 칸에서 다음 층으로 가는 길의 모양 (양 끝 칸은 늘 가까운 두 칸으로) */
    private static final int[][] MIDDLE = {{0, 1, 2}, {0, 1}, {1, 2}, {0, 2}};
    /** 갈림길 층 수, 중간 전투 칸 수, 어느 길로 가도 지나는 중간 전투 수의 최소와 최대 */
    static final int FORKS = 4, FIGHTS = 6, MIN_FIGHTS = 1, MAX_FIGHTS = 3;

    /**
     * 갈림길 칸을 섞는다. 층마다 전투와 비전투가 모두 있고, 어느 길로 가도 중간 전투는 1~3번이며, 비전투가 세 번 이어지지 않는다.
     * 한 지도에 전투 1·2·3번인 길이 모두 있다. 조건에 맞을 때까지 다시 섞는다 (평균 수백 번, 씨앗이 같으면 결과도 같다).
     * 돌려주는 것은 이어진 자리 이름 둘씩.
     */
    private static List<String[]> arrange(List<List<Slot>> rows, List<Region> pool, Map<String, String> rules, List<String> stops, Route r, Random rnd) {
        if (rows.size() != FORKS + 2 || pool.size() != FIGHTS || stops.size() != FORKS * 3 - FIGHTS) throw new IllegalStateException("route.txt: 갈림길 " + FORKS + "층, 중간 전투 지역 " + FIGHTS + "곳, 비전투 칸 " + (FORKS * 3 - FIGHTS) + "곳이어야 합니다.");
        boolean[][] fight = new boolean[FORKS][3]; int[][][] next = new int[FORKS - 1][][];
        do {
            for (boolean[] row : fight) { int one = rnd.nextInt(3); boolean two = rnd.nextBoolean(); for (int i = 0; i < 3; i++) row[i] = (i == one) != two; }
            for (int i = 0; i < next.length; i++) next[i] = new int[][] {{0, 1}, MIDDLE[rnd.nextInt(MIDDLE.length)], {1, 2}};
        } while (!fair(fight, next));

        // 전투 지역: 룰이 있는 네 곳 중 세 곳이 거친 지역 (위협과 큰 보상)
        List<Region> fights = new ArrayList<>(pool), ruled = new ArrayList<>(); Collections.shuffle(fights, rnd);
        for (Region g : fights) if (!rules.get(g.id).isEmpty()) ruled.add(g);
        Collections.shuffle(ruled, rnd); Set<Region> harsh = new HashSet<>(ruled.subList(0, 3));
        List<String> mild = new ArrayList<>(Arrays.asList("minor", "upgrade", "heal")), rich = new ArrayList<>(Arrays.asList("major", "transform", "presence", "upgrade2")), bad = new ArrayList<>(Arrays.asList(TOWN, EXPLORE, NO_NATIVE));
        Collections.shuffle(mild, rnd); Collections.shuffle(rich, rnd); Collections.shuffle(bad, rnd);
        for (Region g : fights) {
            Trait t = new Trait(); t.rule = rules.get(g.id);
            if (harsh.contains(g)) {
                int b = 0; if (t.rule.equals(RABBIT) && bad.get(0).equals(NO_NATIVE)) b = 1; // 토끼의 집은 주민이 있어야 룰이 돈다
                if (bad.size() == 2 && bad.contains(NO_NATIVE) && !t.rule.equals(RABBIT) && harsh.stream().anyMatch(x -> rules.get(x.id).equals(RABBIT) && !r.traits.containsKey(x.id))) b = bad.indexOf(NO_NATIVE); // 토끼의 집에 주민 없음만 남지 않게
                t.threat = bad.remove(b); t.reward = rich.remove(0);
            } else t.reward = mild.remove(0);
            r.traits.put(g.id, t);
        }
        // 비전투 칸: 한 층에 같은 칸이 둘 나오지 않게
        List<String> kinds = new ArrayList<>(stops); boolean twin;
        do {
            Collections.shuffle(kinds, rnd); twin = false; int n = 0;
            for (boolean[] row : fight) { Set<String> seen = new HashSet<>(); for (boolean f : row) if (!f) twin |= !seen.add(kinds.get(n++)); }
        } while (twin);
        int f = 0, n = 0; List<String[]> out = new ArrayList<>();
        for (int i = 0; i < FORKS; i++) for (int j = 0; j < 3; j++) {
            Slot s = rows.get(i + 1).get(j);
            if (fight[i][j]) s.region = fights.get(f++); else { Region g = new Region(); g.id = s.id; g.stop = kinds.get(n++); g.name = placeName(g.stop); s.region = g; }
        }
        for (Slot s : rows.get(1)) out.add(new String[] {rows.get(0).get(0).id, s.id});
        for (int i = 0; i < next.length; i++) for (int j = 0; j < 3; j++) for (int to : next[i][j]) out.add(new String[] {rows.get(i + 1).get(j).id, rows.get(i + 2).get(to).id});
        for (Slot s : rows.get(FORKS)) out.add(new String[] {s.id, rows.get(FORKS + 1).get(0).id});
        return out;
    }
    private static boolean fair(boolean[][] fight, int[][][] next) {
        int all = 0; for (boolean[] row : fight) for (boolean f : row) if (f) all++;
        if (all != FIGHTS) return false;
        boolean[] seen = new boolean[FORKS + 1];
        for (int j = 0; j < 3; j++) if (!walk(fight, next, 0, j, 0, 0, seen)) return false;
        for (int c = MIN_FIGHTS; c <= MAX_FIGHTS; c++) if (!seen[c]) return false;
        return true;
    }
    /** 이 칸부터 갈 수 있는 모든 길이 조건에 맞는지. n = 지금까지의 전투 수, quiet = 이어진 비전투 칸 수 */
    private static boolean walk(boolean[][] fight, int[][][] next, int i, int j, int n, int quiet, boolean[] seen) {
        if (fight[i][j]) { n++; quiet = 0; } else if (++quiet > 2) return false;
        if (n > MAX_FIGHTS) return false;
        if (i == FORKS - 1) { seen[n] = true; return n >= MIN_FIGHTS; }
        for (int to : next[i][j]) if (!walk(fight, next, i + 1, to, n, quiet, seen)) return false;
        return true;
    }
}
