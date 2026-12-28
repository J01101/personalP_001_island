package island.engine;

import java.util.*;

/**
 * 길 고르기 (data/route.txt): 재판정에서 갈림길을 지나 토끼굴까지 가는 한 판. 싸우는 지역(전선)이 옮겨 간다.
 * 이 클래스는 지도와 갈림길, 지역마다의 룰·위협·보상, 길 위의 장소, 어느 지역이 열렸는지, 되찾아 얻은 유산을 맡는다. 진행은 Game 이 한다.
 * 갈림길의 배치는 판 씨앗으로 섞고, 섞인 결과는 처음부터 모두 보여 준다.
 */
public final class Route {
    static final class Region {
        String id, name; boolean center; int forts, towns, explorers, natives; /** 이 지역에서 침식Ⅱ·Ⅲ 체력 +, 열릴 때 경계마다 침식Ⅰ + (거친 지역) */ int hp, entry;
        final List<LandDef> lands = new ArrayList<>();
        /** 시작 말 (자리는 열릴 때 섞음) */
        void startPieces() {
            for (int i = 0; i < forts; i++) lands.get(i).forts++;
            for (int i = 0; i < towns; i++) lands.get((forts + i) % lands.size()).towns++;
            for (int i = 0; i < explorers; i++) lands.get(3).explorers++;
            for (int i = 0; i < natives; i++) lands.get(i % lands.size()).natives++;
            lands.get(0).disease++; lands.get(1).beasts++; lands.get(2).blight++;
        }
        Region copy() {
            Region c = new Region(); c.id = id; c.name = name; c.center = center; c.forts = forts; c.towns = towns; c.explorers = explorers; c.natives = natives; c.hp = hp; c.entry = entry;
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
    /** 길 위의 장소 */
    static final String REST = "rest", DEAL = "deal", TREASURE = "treasure";
    /** 위협: 침식Ⅱ 1개 더 / 등장 때마다 침식Ⅰ 1개 더 / 주민 없음 */
    static final String TOWN = "town", EXPLORE = "explore", NO_NATIVE = "nonative";

    /** 갈림길 지역 하나에 붙는 것. rule 이 빈 글이면 평범한 지역(유산 없음), threat 가 빈 글이면 순한 지역 */
    static final class Trait {
        String rule = "", threat = "", reward = "";
        boolean harsh() { return !threat.isEmpty(); }
    }
    /** 두 지역을 잇는 길. a·b = 다리 끝의 땅 번호 */
    static final class Road { String from, to, place = REST; int a, b; }

    // ---- 판이 도는 동안 바뀌지 않는 것 (route.txt 와 씨앗에서)
    private long seed;
    /** 토끼굴을 뺀 지역들 (첫째 = 시작 지역), 마지막 지역 */
    final List<Region> ring = new ArrayList<>(); Region center;
    /** 이 모드에서만 덮어쓰는 settings.txt 의 값 */
    final Map<String, Integer> settings = new LinkedHashMap<>();
    /** 대표 카드의 갈래 (CardDef.base 가 있음) */
    final List<CardDef> variants = new ArrayList<>();
    private final List<Person> persons = new ArrayList<>();
    /** 얼룩 한도, 가질 수 있는 카드 수, 새 지역이 열릴 때 경계마다 침식Ⅰ, 순서대로 현실 카드 단계 */
    int limit, cards, entryExplorer; int[] stages;
    /** 한 지역에 lateFrom 라운드보다 오래 머물면 등장하는 땅마다 침식Ⅰ + / 지역마다 급한 불 끄기 횟수 / 침식이 남은 지역마다 토끼굴에 더 나오는 침식Ⅱ / 새 지역에서 버린 카드를 돌려받는지 / 두 번째 갈림길에서 대형 카드를 고르는지 */
    int lateFrom, lateExtra, holds, leftover, refresh, deepMajor;
    /** 이 모드에서만 바꾸는 성장 선택지 (수호자 id → 줄들) */
    final Map<String, List<String>> growth = new HashMap<>();
    /** growth 에서 모든 수호자에게 더하는 급한 불 끄기 */
    static final String HOLD = "hold";
    final List<Road> roads = new ArrayList<>();
    final Map<String, Trait> traits = new HashMap<>();

    // ---- 진행 상태
    /** 열린 순서. 마지막이 지금 싸우는 지역 */
    final List<Region> order = new ArrayList<>();
    /** 지금 지역을 되찾아 다음 지역으로 넘어가는 중 */
    boolean cleared;
    /** 지금 지역이 열린 라운드, 지금 지역에서 급한 불 끄기를 고른 횟수 (holds 번까지) */
    int start = 1, held;
    /** 현실 덱 카드마다 몇 번째 지역 몫인지 (Game.invaderDeck 과 나란히) */
    final List<Integer> deckOf = new ArrayList<>();
    /** 봇 측정용 (Game.regionLog) */
    final List<int[]> log = new ArrayList<>();
    /** 되찾은 갈림길 지역의 유산 (얻은 순서, 룰 이름) */
    final List<String> legacies = new ArrayList<>();
    /** 이번 지역에서 이미 쓴 유산 (지역마다 1번짜리) */
    final Set<String> used = new HashSet<>();
    /** 거대 버섯이 있는 땅과 다음에 갈 땅 (없으면 -1), 포자로 심은 땅 (이번 라운드만) */
    int mushroom = -1, mushroomNext = -1, spore = -1;
    /** 멈춘 시계: 이번 라운드 앨리스의 차례를 건너뜀 */
    boolean stopped;
    /** 앨리스의 차례가 이번 라운드의 두 번째인지 (다과회) */
    boolean second;

    /** 한 판에서 들르는 지역 수, 지역마다 준비하는 등장 카드 수 */
    static final int STEPS = 4, DECK = 60;

    static String placeName(String p) { return p.equals(REST) ? "쉼터" : p.equals(DEAL) ? "거래" : "보물"; }
    static String placeText(String p) { return p.equals(REST) ? "얼룩 2 치우기 또는 카드 강화" : p.equals(DEAL) ? "인물의 제안, 거절 가능" : "카드 3장 중 1장"; }
    static String threatText(String t) { return t.equals(TOWN) ? "침식Ⅱ 1개 더" : t.equals(EXPLORE) ? "등장 때마다 침식Ⅰ 1개 더" : t.equals(NO_NATIVE) ? "주민 없음" : "없음"; }
    static String rewardText(String r) {
        switch (r) {
            case "minor": return "소형 카드 1장"; case "upgrade": return "카드 1장 강화"; case "heal": return "얼룩 2 치우기";
            case "major": return "대형 카드 1장"; case "transform": return "대표 카드 바꾸기"; case "presence": return "꿈조각 2개"; default: return "카드 2장 강화";
        }
    }
    static String ruleText(String r) {
        switch (r) {
            case CROQUET: return "밀린 침식이 계속 굴러가요. 부딪히면 둘 다 피해 1, 맞은 침식도 굴러가요. 라운드마다 홍학 망치 1번";
            case TEA: return "홀수 라운드는 앨리스가 쉬고, 짝수 라운드는 두 번 와요";
            case MUSHROOM: return "거대 버섯 땅에서는 카드 숫자도, 침식의 공격도 2배. 버섯은 라운드마다 옮겨 가요";
            case RABBIT: return "라운드 끝마다 앨리스가 주민이 가장 많은 땅을 밟아요. 침식은 사라지고 얼룩 1. 라운드마다 나팔로 주민 1명을 옮겨요";
            default: return "특별한 룰 없음";
        }
    }
    /** 유산 {이름, 설명} */
    static String[] legacy(String r) {
        switch (r) {
            case CROQUET: return new String[] {"홍학 망치", "라운드마다 1번, 침식 1개를 옆 땅으로 쳐요. 부딪히면 둘 다 피해 1"};
            case TEA: return new String[] {"멈춘 시계", "지역마다 1번, 이번 라운드 앨리스의 차례를 멈춰요. 라운드 수도 안 늘어요"};
            case MUSHROOM: return new String[] {"버섯 포자", "지역마다 1번, 이번 라운드 한 땅에 거대 버섯을 심어요. 카드 숫자도 침식의 공격도 2배"};
            default: return new String[] {"앨리스의 발", "지역마다 1번, 고른 땅의 침식을 모두 없애요. 대신 얼룩 1"};
        }
    }

    static String hpText(Region r) { return "침식Ⅱ·Ⅲ 체력 +" + r.hp; }

    Road road(String from, String to) { for (Road r : roads) if (r.from.equals(from) && r.to.equals(to)) return r; return null; }
    Trait trait(Region r) { Trait t = traits.get(r.id); return t == null ? new Trait() : t; }

    /** from 에서 to 까지 길이 이어지는지 (같은 곳이면 참) */
    boolean reach(String from, String to) { if (from.equals(to)) return true; for (Road r : roads) if (r.from.equals(from) && reach(r.to, to)) return true; return false; }

    /** 지역 설명 줄들 (갈림길에서 고를 때와 지도에서 눌러 볼 때) */
    List<String> info(Region r) {
        List<String> l = new ArrayList<>(); Trait t = traits.get(r.id);
        if (t == null) { l.add(r.center ? "마지막 지역, 되찾으면 완주" : "시작 지역. 특별한 룰 없음"); if (r.hp > 0) l.add(hpText(r)); return l; }
        l.add("룰: " + ruleText(t.rule));
        if (t.harsh()) l.add("위협: " + threatText(t.threat));
        if (r.hp > 0) l.add(hpText(r));
        l.add("보상: " + rewardText(t.reward));
        l.add("유산: " + (t.rule.isEmpty() ? "없음" : legacy(t.rule)[0] + " · " + legacy(t.rule)[1]));
        return l;
    }
    /** 갈림길 선택지의 글: 이름과 위협, 룰, 보상과 유산, 가는 길 */
    String choice(Region g, Road w) {
        Trait t = trait(g);
        return g.name + (t.harsh() ? " · 거친 지역 (" + threatText(t.threat) + ")" : " · 순한 지역") + "\n" + (t.rule.isEmpty() ? "" : "룰: " + ruleText(t.rule) + "\n")
                + "보상: " + rewardText(t.reward) + (t.rule.isEmpty() ? "" : " + 유산 " + legacy(t.rule)[0]) + "\n가는 길: " + placeName(w.place) + " (" + placeText(w.place) + ")";
    }

    // ---------------------------------------------------------------- 상태
    /** 열린 지역 수 - 1 (0 = 첫 지역) */
    int idx() { return order.size() - 1; }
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
    /** 지금 지역에서 갈 수 있는 다음 지역들 */
    List<Region> options() { List<Region> out = new ArrayList<>(); for (Road w : roads) if (w.from.equals(front().id)) out.add(byId(w.to)); return out; }

    private long mix(int salt) { return Dice.of(seed * 1000003L + salt).nextLong(); }
    /** cycle 번째로 섞은 혼란 카드 순서 */
    List<TerrorDef> terrorOrder(List<TerrorDef> all, int cycle) { List<TerrorDef> l = new ArrayList<>(all); Collections.shuffle(l, Dice.of(mix(5000 + cycle))); return l; }
    /** 이번 판에서 거래를 제안하는 인물 */
    Person person() { return persons.get(Dice.of(mix(2000)).nextInt(persons.size())); }

    /** 판 하나에서 쓸 새 상태: 바뀌지 않는 것은 함께 쓰고, 지역(땅)은 복사하고, 진행은 처음부터 */
    Route fresh() {
        Route k = new Route(); k.seed = seed; k.settings.putAll(settings); k.variants.addAll(variants); k.persons.addAll(persons); k.growth.putAll(growth); k.roads.addAll(roads); k.traits.putAll(traits);
        k.limit = limit; k.cards = cards; k.entryExplorer = entryExplorer; k.stages = stages;
        k.lateFrom = lateFrom; k.lateExtra = lateExtra; k.holds = holds; k.leftover = leftover; k.refresh = refresh; k.deepMajor = deepMajor;
        for (Region r : ring) k.ring.add(r.copy());
        k.center = center.copy(); k.order.add(k.ring.get(0));
        return k;
    }

    /** 한 판의 설정. 갈림길의 배치는 씨앗으로 정해진다 */
    public static Setup.Options options(DataSource ds, String spiritId, long seed) {
        Campaign world = Campaign.load(ds); Route r = load(ds, world, seed); Region first = r.front();
        Setup.Options o = new Setup.Options();
        o.autoPick = true; o.difficulty = 1; o.players = 1; o.spiritIds = Collections.singletonList(spiritId); o.scenId = "none"; o.advId = "none";
        o.regionMap = new ArrayList<>(first.lands); for (LandDef d : o.regionMap) d.board = 1;
        o.regionName = first.name; o.regionScene = world.region(first.id).alice; o.route = r;
        return o;
    }

    // ---------------------------------------------------------------- 읽기
    private static final class Slot { String id; int layer; final List<int[]> cells = new ArrayList<>(); Region region; }

    static Route load(DataSource ds, Campaign world, long seed) {
        Route k = new Route(); k.seed = seed;
        Random rnd = Dice.of(seed * 1000003L + 77);
        Map<String, Slot> slots = new LinkedHashMap<>(); List<Region> pool = new ArrayList<>(); List<String> roads = new ArrayList<>();
        Map<String, String> rules = new HashMap<>(); Region first = null; int deep = 0; int[] hp = new int[STEPS]; int hardHp = 0, hardEntry = 0;
        for (Data.Block b : Data.require(ds, "route.txt")) switch (b.type) {
            case "route": {
                k.limit = b.getInt("limit", 10); k.cards = b.getInt("cards", 10);
                k.entryExplorer = b.getInt("entry_explorer", 0); deep = b.getInt("deep_towns", 0); hardHp = b.getInt("harsh_hp", 0); hardEntry = b.getInt("harsh_entry", 0); k.lateFrom = b.getInt("late_from", 0); k.lateExtra = b.getInt("late_extra", 0); k.leftover = b.getInt("leftover", 0); k.refresh = b.getInt("refresh", 0); k.deepMajor = b.getInt("deep_major", 0);
                String[] h = b.get("hp", "0,0,0,0").split(","); for (int i = 0; i < STEPS; i++) hp[i] = Integer.parseInt(h[i].trim());
                String[] s = b.req("stages").split(","); k.stages = new int[s.length]; for (int i = 0; i < s.length; i++) k.stages[i] = Integer.parseInt(s[i].trim());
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
                for (String c : b.req("cells").trim().split(" +")) { String[] f = c.split(","); s.cells.add(new int[] {Integer.parseInt(f[0]), Integer.parseInt(f[1])}); }
                slots.put(s.id, s); break;
            }
            case "link": roads.addAll(b.all("road")); break;
            case "region": {
                Region g = new Region(); g.id = b.req("id"); g.name = b.get("name", null) != null ? b.get("name", null) : world.region(g.id).name;
                g.forts = b.getInt("forts", 0); g.towns = b.getInt("towns", 0); g.explorers = b.getInt("explorers", 0); g.natives = b.getInt("natives", 0);
                for (String x : b.all("land")) { String[] f = x.split("\\|"); LandDef d = new LandDef(); d.terrain = f[0].trim(); d.name = f[1].trim(); g.lands.add(d); }
                int layer = b.getInt("layer", 1); g.center = layer == 3;
                if (layer == 0) first = g; else if (layer == 3) k.center = g; else { pool.add(g); rules.put(g.id, b.get("rule", "")); }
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
        place(slots, pool, rules, first, k.center, k, rnd);
        int no = 0; Map<String, LandDef> at = new HashMap<>();
        for (Slot s : slots.values()) {
            Region g = s.region; Trait t = k.trait(g);
            if (s.cells.size() != g.lands.size()) throw new IllegalStateException("route.txt: " + g.id + " 의 땅 수가 자리 " + s.id + " 와 다릅니다.");
            for (int i = 0; i < s.cells.size(); i++) {
                LandDef d = g.lands.get(i); int[] c = s.cells.get(i);
                d.id = no * 10 + i + 1; d.row = c[0]; d.col = axial(c[0], c[1]); d.coastal = i < 3; at.put(d.row + "," + d.col, d);
            }
            g.hp = hp[s.layer] + (t.harsh() ? hardHp : 0); g.entry = t.harsh() ? hardEntry : 0;
            if (s.layer == 2) g.towns += deep;
            if (t.threat.equals(TOWN)) g.towns++;
            if (t.threat.equals(NO_NATIVE)) g.natives = 0;
            g.startPieces();
            if (!g.center) k.ring.add(g);
            no++;
        }
        for (LandDef d : at.values()) for (int[] n : DIRS) { LandDef e = at.get((d.row + n[0]) + "," + (d.col + n[1])); if (e != null) d.adj.add(e.id); }
        for (String x : roads) {
            String[] p = x.trim().split("-"); Slot a = slots.get(p[0].split("\\.")[0]), b = slots.get(p[1].split("\\.")[0]);
            Road w = new Road(); w.from = a.region.id; w.to = b.region.id;
            LandDef la = a.region.lands.get(Integer.parseInt(p[0].split("\\.")[1])), lb = b.region.lands.get(Integer.parseInt(p[1].split("\\.")[1]));
            w.a = la.id; w.b = lb.id; la.adj.add(lb.id); lb.adj.add(la.id); k.roads.add(w);
        }
        places(k, first.id, rnd);
        k.order.add(k.ring.get(0));
        return k;
    }
    private static int axial(int row, int col) { return col - (row - (row & 1)) / 2; }
    /** 이웃 칸 (행, axial 열) */
    static final int[][] DIRS = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {-1, 1}, {1, -1}};

    /** 갈림길 층마다 평범한 지역 1곳과 룰이 있는 지역 2곳. 어느 갈림길에도 순한 곳과 거친 곳이 하나씩은 있게 */
    private static void place(Map<String, Slot> slots, List<Region> pool, Map<String, String> rules, Region first, Region last, Route r, Random rnd) {
        List<Region> plain = new ArrayList<>(), ruled = new ArrayList<>();
        for (Region g : pool) (rules.get(g.id).isEmpty() ? plain : ruled).add(g);
        Collections.shuffle(plain, rnd); Collections.shuffle(ruled, rnd);
        for (Slot s : slots.values()) if (s.layer == 0) s.region = first; else if (s.layer == 3) s.region = last;
        for (int layer = 1; layer <= 2; layer++) {
            List<Slot> row = new ArrayList<>(); for (Slot s : slots.values()) if (s.layer == layer) row.add(s);
            Region p = plain.remove(0), x = ruled.remove(0), y = ruled.remove(0);
            boolean[] harsh; Region[] in;
            if (layer == 2 && rnd.nextBoolean()) { in = new Region[] {x, p, y}; harsh = new boolean[] {true, false, true}; } // 가운데가 순함
            else if (layer == 2) { boolean left = rnd.nextBoolean(); in = new Region[] {left ? p : x, y, left ? x : p}; harsh = new boolean[] {false, true, false}; } // 가운데가 거침
            else {
                List<Region> mix = new ArrayList<>(Arrays.asList(p, x, y)); Collections.shuffle(mix, rnd);
                in = mix.toArray(new Region[0]); harsh = new boolean[3]; for (int i = 0; i < 3; i++) harsh[i] = in[i] == y;
            }
            List<String> mild = new ArrayList<>(Arrays.asList("minor", "upgrade", "heal")), rich = new ArrayList<>(Arrays.asList("major", "transform", "presence", "upgrade2")), bad = new ArrayList<>(Arrays.asList(TOWN, EXPLORE, NO_NATIVE));
            Collections.shuffle(mild, rnd); Collections.shuffle(rich, rnd); Collections.shuffle(bad, rnd);
            for (int i = 0; i < 3; i++) {
                Slot s = row.get(i); s.region = in[i]; Trait t = new Trait(); t.rule = rules.get(in[i].id);
                if (harsh[i]) { t.reward = rich.remove(0); t.threat = bad.remove(0); if (t.rule.equals(RABBIT) && t.threat.equals(NO_NATIVE)) t.threat = bad.remove(0); } // 토끼의 집은 주민이 있어야 룰이 돈다
                else t.reward = mild.remove(0);
                r.traits.put(in[i].id, t);
            }
        }
    }
    /** 길마다 장소 하나. 토끼굴로 가는 길은 늘 쉼터, 거래는 한 길에 한 번만 */
    private static void places(Route r, String start, Random rnd) {
        List<String> kinds = new ArrayList<>(Arrays.asList(REST, DEAL, TREASURE)); Collections.shuffle(kinds, rnd);
        Map<String, String> in = new HashMap<>();
        for (Road w : r.roads) if (w.from.equals(start)) { w.place = kinds.remove(0); in.put(w.to, w.place); }
        for (String from : new ArrayList<>(new TreeSet<>(in.keySet()))) {
            List<String> k = new ArrayList<>(Arrays.asList(REST, TREASURE)); if (!in.get(from).equals(DEAL)) k.add(DEAL); Collections.shuffle(k, rnd);
            int i = 0; for (Road w : r.roads) if (w.from.equals(from)) w.place = k.get(i++ % k.size());
        }
    }
}
