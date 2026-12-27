package island.engine;

import java.util.*;

/**
 * 길 고르기 시험판 (data/route.txt): 재판정에서 갈림길을 지나 토끼굴까지. 지도는 거울 호수(Lake)와 같은 방식으로 이어지고,
 * 이 클래스는 갈림길, 지역마다의 룰·위협·보상, 길 위의 장소, 되찾아 얻은 유산을 맡는다. 진행은 Game 이 한다.
 * 갈림길의 배치는 판 씨앗으로 섞고, 섞인 결과는 처음부터 모두 보여 준다.
 */
final class Route {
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

    final List<Road> roads = new ArrayList<>();
    final Map<String, Trait> traits = new HashMap<>();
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

    static final int STEPS = 4;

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

    static String hpText(Lake.Region r) { return "침식Ⅱ·Ⅲ 체력 +" + r.hp; }

    Road road(String from, String to) { for (Road r : roads) if (r.from.equals(from) && r.to.equals(to)) return r; return null; }
    Trait trait(Lake.Region r) { Trait t = traits.get(r.id); return t == null ? new Trait() : t; }

    /** from 에서 to 까지 길이 이어지는지 (같은 곳이면 참) */
    boolean reach(String from, String to) { if (from.equals(to)) return true; for (Road r : roads) if (r.from.equals(from) && reach(r.to, to)) return true; return false; }

    /** 지역 설명 줄들 (갈림길에서 고를 때와 지도에서 눌러 볼 때) */
    List<String> info(Lake.Region r) {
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
    String choice(Lake.Region g, Road w) {
        Trait t = trait(g);
        return g.name + (t.harsh() ? " · 거친 지역 (" + threatText(t.threat) + ")" : " · 순한 지역") + "\n" + (t.rule.isEmpty() ? "" : "룰: " + ruleText(t.rule) + "\n")
                + "보상: " + rewardText(t.reward) + (t.rule.isEmpty() ? "" : " + 유산 " + legacy(t.rule)[0]) + "\n가는 길: " + placeName(w.place) + " (" + placeText(w.place) + ")";
    }

    Route fresh() { // 배치는 판 안에서 바뀌지 않으므로 함께 쓰고, 진행 상태만 새로
        Route r = new Route(); r.roads.addAll(roads); r.traits.putAll(traits); return r;
    }

    // ---------------------------------------------------------------- 읽기
    private static final class Slot { String id; int layer; final List<int[]> cells = new ArrayList<>(); Lake.Region region; }

    static Lake load(DataSource ds, Campaign world, long seed) {
        Lake k = new Lake(); Route r = new Route(); k.route = r;
        Random rnd = new Random(seed * 1000003L + 77);
        Map<String, Slot> slots = new LinkedHashMap<>(); List<Lake.Region> pool = new ArrayList<>(); List<String> roads = new ArrayList<>();
        Map<String, String> rules = new HashMap<>(); Lake.Region first = null; int deep = 0; int[] hp = new int[STEPS]; int hardHp = 0, hardEntry = 0;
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
                if (b.req("spirit").equals(Lake.HOLD)) for (String a : b.req("line").split(",")) if (a.trim().startsWith("hold:")) k.holds = Integer.parseInt(a.trim().substring(5));
                break;
            }
            case "slot": {
                Slot s = new Slot(); s.id = b.req("id"); s.layer = b.getInt("layer", 0);
                for (String c : b.req("cells").trim().split(" +")) { String[] f = c.split(","); s.cells.add(new int[] {Integer.parseInt(f[0]), Integer.parseInt(f[1])}); }
                slots.put(s.id, s); break;
            }
            case "link": roads.addAll(b.all("road")); break;
            case "region": {
                Lake.Region g = new Lake.Region(); g.id = b.req("id"); g.name = b.get("name", null) != null ? b.get("name", null) : world.region(g.id).name;
                g.forts = b.getInt("forts", 0); g.towns = b.getInt("towns", 0); g.explorers = b.getInt("explorers", 0); g.natives = b.getInt("natives", 0);
                for (String x : b.all("land")) { String[] f = x.split("\\|"); LandDef d = new LandDef(); d.terrain = f[0].trim(); d.name = f[1].trim(); g.lands.add(d); }
                int layer = b.getInt("layer", 1); g.center = layer == 3;
                if (layer == 0) first = g; else if (layer == 3) k.center = g; else { pool.add(g); rules.put(g.id, b.get("rule", "")); }
                break;
            }
            default: break;
        }
        place(slots, pool, rules, first, k.center, r, rnd);
        int no = 0; Map<String, LandDef> at = new HashMap<>();
        for (Slot s : slots.values()) {
            Lake.Region g = s.region; Trait t = r.trait(g);
            if (s.cells.size() != g.lands.size()) throw new IllegalStateException("route.txt: " + g.id + " 의 땅 수가 자리 " + s.id + " 와 다릅니다.");
            for (int i = 0; i < s.cells.size(); i++) {
                LandDef d = g.lands.get(i); int[] c = s.cells.get(i);
                d.id = no * 10 + i + 1; d.row = c[0]; d.col = Lake.axial(c[0], c[1]); d.coastal = i < 3; at.put(d.row + "," + d.col, d);
            }
            g.hp = hp[s.layer] + (t.harsh() ? hardHp : 0); g.entry = t.harsh() ? hardEntry : 0;
            if (s.layer == 2) g.towns += deep;
            if (t.threat.equals(TOWN)) g.towns++;
            if (t.threat.equals(NO_NATIVE)) g.natives = 0;
            Lake.startPieces(g);
            if (!g.center) k.ring.add(g);
            no++;
        }
        for (LandDef d : at.values()) for (int[] n : DIRS) { LandDef e = at.get((d.row + n[0]) + "," + (d.col + n[1])); if (e != null) d.adj.add(e.id); }
        for (String x : roads) {
            String[] p = x.trim().split("-"); Slot a = slots.get(p[0].split("\\.")[0]), b = slots.get(p[1].split("\\.")[0]);
            Road w = new Road(); w.from = a.region.id; w.to = b.region.id;
            LandDef la = a.region.lands.get(Integer.parseInt(p[0].split("\\.")[1])), lb = b.region.lands.get(Integer.parseInt(p[1].split("\\.")[1]));
            w.a = la.id; w.b = lb.id; la.adj.add(lb.id); lb.adj.add(la.id); k.bridges.add(new int[] {la.id, lb.id}); r.roads.add(w);
        }
        places(r, first.id, rnd);
        k.order.add(k.ring.get(0));
        return k;
    }
    /** 이웃 칸 (행, axial 열) */
    static final int[][] DIRS = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {-1, 1}, {1, -1}};

    /** 갈림길 층마다 평범한 지역 1곳과 룰이 있는 지역 2곳. 어느 갈림길에도 순한 곳과 거친 곳이 하나씩은 있게 */
    private static void place(Map<String, Slot> slots, List<Lake.Region> pool, Map<String, String> rules, Lake.Region first, Lake.Region last, Route r, Random rnd) {
        List<Lake.Region> plain = new ArrayList<>(), ruled = new ArrayList<>();
        for (Lake.Region g : pool) (rules.get(g.id).isEmpty() ? plain : ruled).add(g);
        Collections.shuffle(plain, rnd); Collections.shuffle(ruled, rnd);
        for (Slot s : slots.values()) if (s.layer == 0) s.region = first; else if (s.layer == 3) s.region = last;
        for (int layer = 1; layer <= 2; layer++) {
            List<Slot> row = new ArrayList<>(); for (Slot s : slots.values()) if (s.layer == layer) row.add(s);
            Lake.Region p = plain.remove(0), x = ruled.remove(0), y = ruled.remove(0);
            boolean[] harsh; Lake.Region[] in;
            if (layer == 2 && rnd.nextBoolean()) { in = new Lake.Region[] {x, p, y}; harsh = new boolean[] {true, false, true}; } // 가운데가 순함
            else if (layer == 2) { boolean left = rnd.nextBoolean(); in = new Lake.Region[] {left ? p : x, y, left ? x : p}; harsh = new boolean[] {false, true, false}; } // 가운데가 거침
            else {
                List<Lake.Region> mix = new ArrayList<>(Arrays.asList(p, x, y)); Collections.shuffle(mix, rnd);
                in = mix.toArray(new Lake.Region[0]); harsh = new boolean[3]; for (int i = 0; i < 3; i++) harsh[i] = in[i] == y;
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
