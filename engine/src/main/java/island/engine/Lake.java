package island.engine;

import java.util.*;

/**
 * 거울 호수 시험판 (data/lake.txt): 지역 6곳이 한 지도에 이어진 한 판.
 * 지금 싸우는 지역을 되찾거나 정해진 라운드가 지나면 둘레의 양 끝 중 한 곳이 새로 열리고, 다섯 곳 다음에 가운데 토끼굴이 열린다.
 * 이 클래스는 지도와 순서(어느 지역이 열렸는지)만 맡고, 진행은 Game 이 한다. 판마다 새로 만든다.
 */
final class Lake {
    static final class Region {
        String id, name; boolean center; int forts, towns, explorers, natives; /** 길 고르기: 이 지역에서 침식Ⅱ·Ⅲ 체력 +, 열릴 때 경계마다 침식Ⅰ + (거친 지역) */ int hp, entry;
        final List<LandDef> lands = new ArrayList<>();
        /** 둘레 지역의 지형 수: "버섯숲 2 · 정원 1" */
        String terrains() {
            Map<String, Integer> n = new LinkedHashMap<>(); for (LandDef d : lands) n.merge(d.terrain, 1, Integer::sum);
            List<String> t = new ArrayList<>(); for (Map.Entry<String, Integer> e : n.entrySet()) t.add(e.getKey() + (e.getValue() > 1 ? " " + e.getValue() : "")); return String.join(" · ", t);
        }
    }
    /** 둘레를 도는 순서, 가운데 지역 */
    final List<Region> ring = new ArrayList<>(); Region center;
    /** 호수 칸 {행, 열(axial)}, 다리로 이어지는 땅 두 곳 */
    final List<int[]> water = new ArrayList<>(), bridges = new ArrayList<>();
    final Map<String, Integer> settings = new LinkedHashMap<>();
    int rounds, last, limit, cards, close, midRound, entryExplorer, finalHp; int[] stages;

    /** 길 고르기: 침식이 남은 지역마다 토끼굴에 더 나오는 침식Ⅱ / 새 지역에서 버린 카드를 돌려받는지 / 두 번째 갈림길에서 대형 카드를 고르는지 */
    int lateFrom, lateExtra, holds, leftover, refresh, deepMajor;
    /** 길 고르기에서만 바꾸는 성장 선택지 (수호자 id → 줄들) */
    final Map<String, List<String>> growth = new HashMap<>();
    /** growth 에서 모든 수호자에게 더하는 급한 불 끄기 */
    static final String HOLD = "hold";

    /** 길 고르기 시험판이면 갈림길과 지역 룰, 거울 호수면 null */
    Route route;

    // ---- 진행 상태
    /** 지금 지역을 되찾아 다음 지역으로 넘어가는 중 */
    boolean cleared;
    /** 봇 측정용 (Game.lakeLog) */
    final List<int[]> log = new ArrayList<>();
    /** 열린 순서. 마지막이 지금 싸우는 지역 */
    final List<Region> order = new ArrayList<>();
    /** 지금 지역이 열린 라운드 */
    int start = 1;
    /** 지금 지역에서 급한 불 끄기를 고른 횟수 (holds 번까지) */
    int held;
    /** 현실 덱 카드마다 몇 번째 지역 몫인지 (Game.invaderDeck 과 나란히) */
    final List<Integer> deckOf = new ArrayList<>();

    static Lake load(DataSource ds, Campaign world) {
        Lake k = new Lake(); int entries = 3; Map<String, LandDef> at = new LinkedHashMap<>(); Set<String> wet = new HashSet<>(); List<String> pairs = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "lake.txt")) switch (b.type) {
            case "lake": {
                k.rounds = b.getInt("rounds", 5); k.last = b.getInt("final", 5); k.limit = b.getInt("limit", 14); k.cards = b.getInt("cards", 10); k.close = b.getInt("close", 0);
                k.midRound = b.getInt("mid_round", 3); entries = b.getInt("entries", 3); k.entryExplorer = b.getInt("entry_explorer", 0); k.finalHp = b.getInt("final_hp", 0);
                String[] s = b.req("stages").split(","); k.stages = new int[s.length]; for (int i = 0; i < s.length; i++) k.stages[i] = Integer.parseInt(s[i].trim());
                break;
            }
            case "settings": for (Map.Entry<String, List<String>> e : b.values.entrySet()) k.settings.put(e.getKey(), Integer.parseInt(e.getValue().get(0))); break;
            case "region": {
                Region r = new Region(); r.id = b.req("id"); r.center = b.get("center", "no").equals("yes"); r.name = world.region(r.id).name;
                r.forts = b.getInt("forts", 0); r.towns = b.getInt("towns", 0); r.explorers = b.getInt("explorers", 0); r.natives = b.getInt("natives", 0);
                for (String x : b.all("land")) {
                    String[] f = x.split("\\|"); int row = cell(f[0], 0), col = cell(f[0], 1); LandDef d = new LandDef();
                    d.id = row * 10 + col + 1; d.name = f[2].trim(); d.terrain = f[1].trim(); d.row = row; d.col = col;
                    r.lands.add(d); at.put(row + "," + col, d);
                }
                if (r.center) k.center = r; else k.ring.add(r);
                break;
            }
            case "water": for (String x : b.all("at")) { int r = cell(x, 0), c = cell(x, 1); wet.add(r + "," + c); k.water.add(new int[]{r, axial(r, c)}); } break;
            case "bridge": pairs.addAll(b.all("pair")); break;
            default: break;
        }
        // 인접과 경계(호수 옆 땅)는 지도 모양에서 계산
        for (Region r : k.all()) {
            int coast = 0;
            for (LandDef d : r.lands) {
                int odd = d.row & 1; int[][] nb = {{0, 1}, {0, -1}, {1, odd - 1}, {1, odd}, {-1, odd - 1}, {-1, odd}};
                for (int[] n : nb) {
                    String c = (d.row + n[0]) + "," + (d.col + n[1]);
                    if (at.containsKey(c)) d.adj.add(at.get(c).id);
                    else if (wet.contains(c) && !d.coastal && coast < entries) { d.coastal = true; coast++; }
                }
            }
            startPieces(r);
        }
        for (String p : pairs) {
            LandDef a = at.get(p.split("-")[0].trim()), h = at.get(p.split("-")[1].trim());
            a.adj.add(h.id); h.adj.add(a.id); k.bridges.add(new int[]{a.id, h.id});
        }
        for (LandDef d : at.values()) d.col = axial(d.row, d.col); // 화면 좌표 (Snapshot.LandView 의 지도판 1 기준)
        k.order.add(k.ring.get(0));
        return k;
    }
    /** 지역의 시작 말 (자리는 열릴 때 섞음) */
    static void startPieces(Region r) {
        for (int i = 0; i < r.forts; i++) r.lands.get(i).forts++;
        for (int i = 0; i < r.towns; i++) r.lands.get((r.forts + i) % r.lands.size()).towns++;
        for (int i = 0; i < r.explorers; i++) r.lands.get(3).explorers++;
        for (int i = 0; i < r.natives; i++) r.lands.get(i % r.lands.size()).natives++;
        r.lands.get(0).disease++; r.lands.get(1).beasts++; r.lands.get(2).blight++;
    }
    /** 판 하나에서 쓸 새 상태 (지도 정의는 복사, 순서는 처음부터) */
    Lake fresh() {
        Lake k = new Lake(); k.water.addAll(water); k.bridges.addAll(bridges); k.settings.putAll(settings);
        k.rounds = rounds; k.last = last; k.limit = limit; k.cards = cards; k.close = close; k.midRound = midRound; k.entryExplorer = entryExplorer; k.finalHp = finalHp; k.stages = stages; k.lateFrom = lateFrom; k.lateExtra = lateExtra; k.holds = holds; k.leftover = leftover; k.refresh = refresh; k.deepMajor = deepMajor; k.growth.putAll(growth); if (route != null) k.route = route.fresh();
        for (Region r : ring) k.ring.add(copy(r));
        k.center = copy(center); k.order.add(k.ring.get(0));
        return k;
    }
    private static Region copy(Region r) {
        Region c = new Region(); c.id = r.id; c.name = r.name; c.center = r.center; c.forts = r.forts; c.towns = r.towns; c.explorers = r.explorers; c.natives = r.natives; c.hp = r.hp; c.entry = r.entry;
        for (LandDef d : r.lands) c.lands.add(d.copy());
        return c;
    }
    private static int cell(String x, int i) { return Integer.parseInt(x.split(",")[i].trim()); }
    static int axial(int row, int col) { return col - (row - (row & 1)) / 2; }

    List<Region> all() { List<Region> l = new ArrayList<>(ring); if (center != null) l.add(center); return l; }
    /** 열린 지역 수 - 1 (0 = 첫 지역) */
    int idx() { return order.size() - 1; }
    Region front() { return order.get(order.size() - 1); }
    boolean atCenter() { return front().center; }
    int regionRounds() { return atCenter() ? last : rounds; }
    /** 지금 지역의 몇 번째 라운드인지, 남은 라운드 (0 = 마지막 라운드) */
    int roundIn(int round) { return Math.max(1, round - start + 1); }
    int left(int round) { return route != null ? NO_LIMIT : regionRounds() - roundIn(round); }
    /** 길 고르기: 되찾아야만 넘어간다. 남은 라운드를 재는 곳(봇 평가)에는 넉넉한 값으로 */
    static final int NO_LIMIT = 6;
    /** 길 고르기: 오래 머문 지역이라 침식이 더 등장하는지 */
    boolean late(int round) { return route != null && lateExtra > 0 && roundIn(round) > lateFrom; }
    /** 길 고르기: 지역마다 준비하는 등장 카드 수 */
    static final int ROUTE_CARDS = 60;
    boolean inFront(int land) { for (LandDef d : front().lands) if (d.id == land) return true; return false; }
    Region regionOf(int land) { for (Region r : all()) for (LandDef d : r.lands) if (d.id == land) return r; return null; }

    Region byId(String id) { for (Region r : all()) if (r.id.equals(id)) return r; return null; }
    /** 이 판에서 들르는 지역 수 */
    int steps() { return route != null ? Route.STEPS : all().size(); }

    /** 다음에 열 수 있는 지역: 열린 곳들의 양 끝. 다 열렸으면 토끼굴 */
    List<Region> options() {
        List<Region> out = new ArrayList<>(); int n = ring.size();
        if (route != null) { for (Route.Road w : route.roads) if (w.from.equals(front().id)) out.add(byId(w.to)); return out; }
        if (order.size() >= n) { out.add(center); return out; }
        for (int step : new int[]{1, -1}) {
            int i = 0; while (order.contains(ring.get(((i % n) + n) % n))) i += step;
            Region r = ring.get(((i % n) + n) % n); if (!out.contains(r)) out.add(r);
        }
        return out;
    }
}
