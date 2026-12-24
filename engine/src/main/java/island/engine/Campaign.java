package island.engine;

import java.util.*;

/**
 * 보드게임식 캠페인: 이상한 나라 전체 지도(data/campaign/world.txt)를 지역 6곳으로 나눠 한 판씩 되찾는다 (data/campaign.txt).
 * 앨리스를 재판정에서 토끼굴까지 밀어내는 구도. 한 판은 완결된 게임 그대로이고, 판 사이에는
 * 계절, 침식 수위, 고른 보상(수호자 강화·가져간 카드), 해금 카드만 이어진다.
 * 화면과 무관한 상태·규칙만 들고 있고, 저장은 save()/load() 의 짧은 텍스트로 한다.
 */
public final class Campaign {
    public static final class Region {
        public String id, name, desc, alice = "", story;
        public int order, advLevel;
        /** 되찾으면 능력 카드 덱에 들어오는 카드 id (그 전엔 잠김) */
        public final List<String> unlocks = new ArrayList<>(), unlockNames = new ArrayList<>();
        public String scenId, advId;
        /** 이 지역 판에만 붙는 규칙 설명 (적대 세력·시나리오 포함) */
        public final List<String> ruleTexts = new ArrayList<>();
        RuleDef rules;
        /** 전체 지도 위 땅 (행, 열은 odd-r 오프셋) */
        public final List<WorldLand> lands = new ArrayList<>();
    }
    /** 전체 지도의 땅 한 칸 */
    public static final class WorldLand {
        public String region, name, terrain; public int row, col;
        /** 마지막 지역(토끼굴) 판에서 현실이 들어오는 땅 */
        public boolean entry;
        /** 현실 주둔지: 성벽에서 떨어져 있어도 경계 */
        public boolean base;
        LandDef def;
    }
    /** 토끼굴을 두른 성벽 칸 {행, 열}. 땅이 아님. 다섯 지역을 모두 되찾으면 무너진다 */
    public final List<int[]> walls = new ArrayList<>();
    /** 호수 칸 {행, 열}. 땅이 아님. 지도 모양·길 끊기용 (경계와 상관없음) */
    public final List<int[]> lakes = new ArrayList<>();
    public boolean isLake(int row, int col) { for (int[] w : lakes) if (w[0] == row && w[1] == col) return true; return false; }
    public boolean isWall(int row, int col) { for (int[] w : walls) if (w[0] == row && w[1] == col) return true; return false; }
    /** 마지막 지역(토끼굴)만 남아 성벽이 무너졌나 */
    public boolean wallDown() {
        for (Region r : regions) if (r.order != lastOrder() && !reclaimed.contains(r.id)) return false;
        return true;
    }
    /** 지역을 되찾을 때 고르는 보상 */
    public static final class Reward {
        public String id, name, text; String spec;
        /** 이 수호자들만 받는 강화 (비면 모두) */
        public final List<String> spirits = new ArrayList<>();
    }
    /** 보상 선택지 id: 이번 판에서 얻은 카드 1장을 다음 판부터 시작 손에 */
    public static final String KEEP_CARD = "keep_card";

    public String name = "캠페인", ending = "", failText = "", prologue = "";
    public final List<Region> regions = new ArrayList<>();
    public final List<Reward> rewardPool = new ArrayList<>();
    public int seasonsMax = 9;
    RuleDef pressure;
    final Map<String, String> cardNames = new HashMap<>();
    private final Map<String, Data.Block> cardBlocks = new HashMap<>();

    // ---- 진행 상태 (저장 대상)
    public String spiritId;
    public int difficulty = 1;
    public int seasonsLeft;
    public int losses;
    /** 지역별 침식 수위. 지면 그 지역과, 맞닿은 아직 못 되찾은 지역이 +1 (2026-12-21: 모든 판 +1 이던 것을 바꿈) */
    public final Map<String, Integer> regionPressure = new LinkedHashMap<>();
    public final List<String> reclaimed = new ArrayList<>();
    public final List<String> log = new ArrayList<>();
    /** 고른 보상 id */
    public final List<String> rewards = new ArrayList<>();
    /** 가져간 카드 id. 1장만 지닌다 (제한이 없던 예전 저장은 여러 장일 수 있고, 다음에 새로 고를 때 1장이 됨) */
    public final List<String> keptCards = new ArrayList<>();
    /** 되찾은 직후 아직 보상을 안 고른 지역 (없으면 null), 그 판에서 얻은 카드 */
    public String pendingReward;
    public final List<String> pendingCards = new ArrayList<>();

    public static Campaign load(DataSource ds) {
        Campaign c = new Campaign();
        for (Data.Block b : Data.require(ds, "campaign.txt")) {
            switch (b.type) {
                case "campaign":
                    c.name = b.get("name", c.name); c.seasonsMax = b.getInt("seasons", 9);
                    c.ending = b.get("ending", ""); c.failText = b.get("fail", ""); c.prologue = b.get("prologue", "");
                    break;
                case "pressure": { RuleDef r = RuleDef.from(b); r.kind = "campaign"; c.pressure = r; break; }
                case "reward": {
                    Reward w = new Reward();
                    w.id = b.req("id"); w.name = b.req("name"); w.spec = b.req("spec"); w.text = b.get("text", w.name);
                    for (String x : b.get("spirit", "").split(",")) if (!x.trim().isEmpty()) w.spirits.add(x.trim());
                    c.rewardPool.add(w);
                    break;
                }
                case "region": {
                    Region r = new Region();
                    r.id = b.req("id"); r.name = b.req("name"); r.desc = b.get("desc", ""); r.alice = b.get("alice", ""); r.story = b.get("story", "");
                    r.order = b.getInt("order", 2); r.scenId = b.get("scenario", "none"); r.advId = b.get("adversary", "none");
                    r.advLevel = b.getInt("level", 0);
                    for (String u : b.get("unlock", "").split(",")) if (!u.trim().isEmpty()) r.unlocks.add(u.trim());
                    if (!b.all("rule").isEmpty()) {
                        RuleDef rd = RuleDef.from(b); rd.kind = "campaign";
                        r.rules = rd; r.ruleTexts.addAll(rd.text);
                    }
                    c.regions.add(r);
                    break;
                }
                default: break;
            }
        }
        // 지역 판에 붙는 적대 세력·시나리오 규칙 설명
        Map<String, RuleDef> advs = new HashMap<>(), scens = new HashMap<>();
        for (Data.Block b : Data.parse(ds, "adversaries.txt")) if (b.type.equals("adversary")) { RuleDef d = RuleDef.from(b); advs.put(d.id, d); }
        for (Data.Block b : Data.parse(ds, "scenarios.txt")) if (b.type.equals("scenario")) { RuleDef d = RuleDef.from(b); scens.put(d.id, d); }
        for (Region r : c.regions) {
            List<String> pre = new ArrayList<>();
            RuleDef sc = scens.get(r.scenId);
            if (sc != null) pre.addAll(sc.text);
            RuleDef ad = advs.get(r.advId);
            if (ad != null) {
                for (int i : ad.active(r.advLevel)) pre.add(ad.text.get(i));
                if (ad.escalation != null) pre.add("현실 확대: " + ad.escalationText);
            }
            r.ruleTexts.addAll(0, pre);
        }
        for (Data.Block b : Data.parse(ds, "cards.txt")) if (b.type.equals("card")) { c.cardNames.put(b.get("id", ""), b.get("name", "")); c.cardBlocks.put(b.get("id", ""), b); }
        for (Region r : c.regions) for (String id : r.unlocks) {
            if (!c.cardNames.containsKey(id)) throw new IllegalArgumentException("campaign.txt: 없는 카드 id " + id);
            r.unlockNames.add(c.cardNames.get(id));
        }
        // 전체 지도
        for (Data.Block b : Data.parse(ds, "campaign/world.txt")) {
            if (b.type.equals("lake")) { String[] at = b.req("at").split(","); c.lakes.add(new int[]{Integer.parseInt(at[0].trim()), Integer.parseInt(at[1].trim())}); continue; }
            if (b.type.equals("wall")) { String[] at = b.req("at").split(","); c.walls.add(new int[]{Integer.parseInt(at[0].trim()), Integer.parseInt(at[1].trim())}); continue; }
            if (!b.type.equals("land")) continue;
            WorldLand w = new WorldLand();
            w.region = b.req("region"); w.name = b.req("name"); w.terrain = b.req("terrain");
            String[] at = b.req("at").split(",");
            w.row = Integer.parseInt(at[0].trim()); w.col = Integer.parseInt(at[1].trim());
            w.entry = b.get("entry", "no").equals("yes");
            w.base = b.get("base", "no").equals("yes");
            LandDef d = new LandDef();
            d.name = w.name; d.terrain = w.terrain; d.board = 1;
            d.explorers = b.getInt("explorers", 0); d.towns = b.getInt("towns", 0); d.forts = b.getInt("forts", 0);
            d.natives = b.getInt("natives", 0); d.blight = b.getInt("blight", 0);
            d.beasts = b.getInt("beasts", 0); d.wilds = b.getInt("wilds", 0); d.disease = b.getInt("disease", 0); d.strife = b.getInt("strife", 0);
            w.def = d;
            Region r = c.region(w.region);
            if (r == null) throw new IllegalArgumentException("campaign/world.txt: 없는 지역 " + w.region);
            r.lands.add(w);
        }
        c.regions.sort(Comparator.comparingInt(r -> r.order));
        c.seasonsLeft = c.seasonsMax;
        return c;
    }

    // ---------------------------------------------------------------- 진행

    public Region region(String id) { for (Region r : regions) if (r.id.equals(id)) return r; return null; }
    int firstOrder() { return regions.isEmpty() ? 1 : regions.get(0).order; }
    int lastOrder() { return regions.isEmpty() ? 1 : regions.get(regions.size() - 1).order; }

    /** 지금 도전할 수 있는 지역: 첫 지역 → 가운데 지역들(순서 자유) → 마지막 지역. 보상을 안 골랐으면 없음 */
    public List<Region> available() {
        List<Region> out = new ArrayList<>();
        if (isOver() || pendingReward != null) return out;
        boolean middleDone = true;
        for (Region r : regions) if (r.order != lastOrder() && !reclaimed.contains(r.id)) middleDone = false;
        for (Region r : regions) {
            if (reclaimed.contains(r.id)) continue;
            if (r.order == lastOrder()) { if (middleDone) out.add(r); continue; }
            // 첫 지역, 또는 되찾은 지역과 맞닿은 지역
            if (r.order == firstOrder() || touchesReclaimed(r)) out.add(r);
        }
        return out;
    }

    /** 되찾은 지역과 맞닿았나 */
    public boolean touchesReclaimed(Region r) {
        for (WorldLand w : r.lands) for (int[] n : neighbors(w.row, w.col)) {
            WorldLand o = landAt(n[0], n[1]);
            if (o != null && !o.region.equals(r.id) && reclaimed.contains(o.region)) return true;
        }
        return false;
    }

    /** 이 지역의 침식 수위. (지역이 뒤로 갈수록 어려운 건 지역 규칙이 맡음) */
    public int pressureLevel(Region r) { return r == null ? 0 : regionPressure.getOrDefault(r.id, 0); }
    /** 아직 못 되찾은 지역 중 가장 높은 침식 수위 */
    public int pressureLevel() {
        int m = 0;
        for (Region r : regions) if (!reclaimed.contains(r.id)) m = Math.max(m, pressureLevel(r));
        return m;
    }
    /** 두 지역이 맞닿았나 */
    public boolean touches(Region a, Region b) {
        for (WorldLand w : a.lands) for (int[] n : neighbors(w.row, w.col)) {
            WorldLand o = landAt(n[0], n[1]);
            if (o != null && o.region.equals(b.id)) return true;
        }
        return false;
    }

    public boolean isWon() { return !regions.isEmpty() && reclaimed.size() == regions.size(); }
    public boolean isLost() { return !isWon() && seasonsLeft <= 0; }
    public boolean isOver() { return isWon() || isLost(); }
    /** 점수: 남은 계절 x 10 + 되찾은 지역 x 5 */
    public int score() { return seasonsLeft * 10 + reclaimed.size() * 5; }

    // ---------------------------------------------------------------- 지도

    /** odd-r 오프셋 이웃 */
    static int[][] neighbors(int r, int c) {
        if (r % 2 == 0) return new int[][]{{r - 1, c - 1}, {r - 1, c}, {r, c - 1}, {r, c + 1}, {r + 1, c - 1}, {r + 1, c}};
        return new int[][]{{r - 1, c}, {r - 1, c + 1}, {r, c - 1}, {r, c + 1}, {r + 1, c}, {r + 1, c + 1}};
    }
    /** 칸 (행, 열) 의 땅 (없으면 null) */
    public WorldLand landAt(int row, int col) {
        for (Region r : regions) for (WorldLand w : r.lands) if (w.row == row && w.col == col) return w;
        return null;
    }
    /** 땅이 나라 가장자리(지도 바깥과 맞닿음)인가. 현실은 바깥에서 밀려온다 */
    public boolean isEdge(WorldLand w) {
        for (int[] n : neighbors(w.row, w.col)) if (landAt(n[0], n[1]) == null) return true;
        return false;
    }
    /** 성벽과 맞닿았나 */
    boolean touchesWall(WorldLand w) {
        for (int[] n : neighbors(w.row, w.col)) if (isWall(n[0], n[1])) return true;
        return false;
    }
    public static final String WALL = "성벽", WALL_DOWN = "무너진 성벽", LAKE = "호수";
    /** 순서가 order 인 지역과 맞닿았나 */
    boolean bordersRegionOrder(WorldLand w, int order) {
        for (int[] n : neighbors(w.row, w.col)) {
            WorldLand o = landAt(n[0], n[1]);
            if (o != null && !o.region.equals(w.region)) { Region or = region(o.region); if (or != null && or.order == order) return true; }
        }
        return false;
    }
    /** 판 화면에 흐리게 보여 줄 나머지 지도 (지역 판 좌표로 옮김). {이름, 지형, 행, 열, 되찾음 1/0} */
    List<String[]> ghostsFor(Region r) {
        List<String[]> out = new ArrayList<>();
        int minR = Integer.MAX_VALUE, minQ = Integer.MAX_VALUE;
        for (WorldLand w : r.lands) { minR = Math.min(minR, w.row); minQ = Math.min(minQ, axialQ(w)); }
        for (Region o : regions) if (o != r) for (WorldLand w : o.lands)
            out.add(new String[]{w.name, w.terrain, String.valueOf(w.row - minR), String.valueOf(axialQ(w) - minQ), reclaimed.contains(o.id) ? "1" : "0"});
        boolean down = wallDown();
        for (int[] wl : walls) { // 성벽: 지형 "성벽" (무너졌으면 "무너진 성벽")
            int q = wl[1] - (wl[0] - (wl[0] & 1)) / 2;
            out.add(new String[]{down ? "무너진 성벽" : "성벽", down ? WALL_DOWN : WALL, String.valueOf(wl[0] - minR), String.valueOf(q - minQ), "0"});
        }
        for (int[] lk : lakes) {
            int q = lk[1] - (lk[0] - (lk[0] & 1)) / 2;
            out.add(new String[]{"호수", LAKE, String.valueOf(lk[0] - minR), String.valueOf(q - minQ), "0"});
        }
        return out;
    }

    /** 지역 한 판의 지도판 (땅 1~8). 위치는 전체 지도에서 잘라 온 그대로, 인접·경계는 계산 */
    List<LandDef> regionMap(Region r) {
        List<LandDef> out = new ArrayList<>();
        if (r.lands.isEmpty()) return null;
        int minR = Integer.MAX_VALUE, minQ = Integer.MAX_VALUE;
        for (WorldLand w : r.lands) { minR = Math.min(minR, w.row); minQ = Math.min(minQ, axialQ(w)); }
        Map<WorldLand, LandDef> made = new LinkedHashMap<>();
        int id = 1;
        boolean last = r.order == lastOrder();
        for (WorldLand w : r.lands) {
            LandDef d = w.def.copy();
            d.id = id++; d.row = w.row - minR; d.col = axialQ(w) - minQ;
            // 경계(현실이 들어오는 곳) = 성벽과 맞닿은 땅 + 현실 주둔지(base). 토끼굴 판에서는 굴 입구(entry). 호수는 모양용
            d.coastal = last ? w.entry : w.base || (!walls.isEmpty() ? touchesWall(w) : bordersRegionOrder(w, lastOrder()));
            d.adj = new ArrayList<>();
            made.put(w, d);
        }
        if (countCoastal(made.values()) == 0) for (LandDef d : made.values()) d.coastal = true; // 데이터 실수 대비
        for (Map.Entry<WorldLand, LandDef> e : made.entrySet())
            for (int[] n : neighbors(e.getKey().row, e.getKey().col)) {
                WorldLand o = landAt(n[0], n[1]);
                if (o != null && made.containsKey(o)) e.getValue().adj.add(made.get(o).id);
            }
        out.addAll(made.values());
        return out;
    }
    private static int countCoastal(Collection<LandDef> ds) { int n = 0; for (LandDef d : ds) if (d.coastal) n++; return n; }
    static int axialQ(WorldLand w) { return w.col - (w.row - (w.row & 1)) / 2; }

    // ---------------------------------------------------------------- 판 설정

    /** 이 지역 한 판의 설정. 수호자·난이도·지역 규칙·보상·침식 수위·지도가 들어 있다. */
    public Setup.Options optionsFor(Region r) {
        Setup.Options o = new Setup.Options();
        o.autoPick = true; o.difficulty = difficulty;
        o.spiritIds = spiritId == null ? null : Collections.singletonList(spiritId);
        o.players = 1;
        o.scenId = r.scenId; o.advId = r.advId; o.advLevel = r.advLevel;
        o.regionMap = regionMap(r);
        o.ghosts.addAll(ghostsFor(r));
        o.regionName = r.name; o.regionScene = r.alice;
        if (r.rules != null) { o.extraRules.add(r.rules); o.extraLevels.add(0); }
        addRewards(o, rewards, null);
        for (Region x : regions) if (!reclaimed.contains(x.id)) o.lockedCards.addAll(x.unlocks);
        o.extraStartCards.addAll(keptCards);
        int lv = pressureLevel(r);
        if (pressure != null && lv > 0) { o.extraRules.add(pressure); o.extraLevels.add(lv); }
        return o;
    }

    /** 강화(보상)를 판 규칙으로 붙인다. spiritIds 가 있으면 그 수호자용이 아닌 강화는 건너뜀 (null = 거르지 않음) */
    public void addRewards(Setup.Options o, List<String> ids, List<String> spiritIds) {
        for (String id : ids) {
            Reward w = reward(id);
            if (w == null) continue;
            if (spiritIds != null && !w.spirits.isEmpty() && Collections.disjoint(w.spirits, spiritIds)) continue;
            RuleDef rd = new RuleDef();
            rd.kind = "campaign"; rd.id = w.id; rd.name = w.name;
            rd.lv.add(0); rd.spec.add(w.spec); rd.text.add(w.text);
            o.extraRules.add(rd); o.extraLevels.add(0);
        }
    }

    /** 단판 대전: 지역 하나의 지도·특수 룰(r = null 이면 기본 섬) + 제약(침식 수위 lv 단계 패널티). 카드는 모두 열려 있고 강화는 없음 */
    public Setup.Options singleOptions(Region r, int lv) {
        Setup.Options o = new Setup.Options();
        o.advId = "none"; o.scenId = "none";
        if (r != null) {
            o.scenId = r.scenId; o.advId = r.advId; o.advLevel = r.advLevel;
            o.regionMap = regionMap(r);
            o.regionName = r.name; o.regionScene = r.alice;
            if (r.rules != null) { o.extraRules.add(r.rules); o.extraLevels.add(0); }
        }
        if (pressure != null && lv > 0) { o.extraRules.add(pressure); o.extraLevels.add(lv); }
        return o;
    }
    /** 제약(침식 수위) lv 단계에서 붙는 규칙 설명 */
    public List<String> pressureNotes(int lv) {
        List<String> o = new ArrayList<>();
        if (pressure == null || lv <= 0) return o;
        for (int i : pressure.active(lv)) o.add(pressure.text.get(i));
        return o;
    }
    public int pressureMax() { return pressure == null || pressure.lv.isEmpty() ? 0 : Collections.max(pressure.lv); }

    /** 판 하나가 끝났을 때. 계절 1 소모, 이기면 지역을 되찾고 보상 고르기 대기, 지면 그 지역과 맞닿은 못 되찾은 지역의 침식 수위 +1 (첫 지역은 제외). gained = 이번 판에 얻은 카드 id */
    public void record(Region r, boolean won, List<String> gained) {
        seasonsLeft--;
        if (won) {
            if (!reclaimed.contains(r.id)) reclaimed.add(r.id);
            if (!isWon()) {
                pendingReward = r.id;
                pendingCards.clear();
                if (gained != null) for (String g : gained) if (!keptCards.contains(g) && !pendingCards.contains(g)) pendingCards.add(g);
            }
        } else {
            losses++;
            if (r.order != firstOrder()) // 첫 지역(재판정)은 연습 판이라 져도 수위가 오르지 않음
            for (Region x : regions)
                if (!reclaimed.contains(x.id) && (x == r || touches(r, x))) regionPressure.merge(x.id, 1, Integer::sum);
        }
        log.add((won ? "되찾음 " : "실패 ") + r.id);
    }

    public Reward reward(String id) { for (Reward w : rewardPool) if (w.id.equals(id)) return w; return null; }
    /** 화면에 카드 그림으로 보여 줄 때 (없는 id 면 null) */
    public Snapshot.CardView cardView(String id) { Data.Block b = cardBlocks.get(id); return b == null ? null : Snapshot.card(CardDef.from(b)); }
    public String cardName(String id) { String n = cardNames.get(id); return n == null ? id : n; }

    /** 지금 고를 수 있는 보상 3개 (같은 상태면 늘 같은 3개). 얻은 카드가 있으면 하나는 '카드 가져가기' */
    public List<String> rewardOptions() {
        List<String> out = new ArrayList<>();
        if (pendingReward == null) return out;
        List<String> pool = new ArrayList<>();
        for (Reward w : rewardPool) if (!rewards.contains(w.id) && (w.spirits.isEmpty() || w.spirits.contains(spiritId))) pool.add(w.id);
        Collections.shuffle(pool, new Random(31L * reclaimed.size() + 7L * losses + (spiritId == null ? 0 : spiritId.hashCode())));
        int n = pendingCards.isEmpty() ? 3 : 2;
        for (int i = 0; i < Math.min(n, pool.size()); i++) out.add(pool.get(i));
        if (!pendingCards.isEmpty()) out.add(KEEP_CARD);
        return out;
    }

    /** 카드 가져가기 설명. 이미 가져간 카드가 있으면 무엇과 바뀌는지 알려 준다 */
    public String keepNote() {
        if (keptCards.isEmpty()) return "이번 판에서 얻은 카드 1장이 다음 판부터 시작 손에 들어와요";
        List<String> names = new ArrayList<>(); for (String id : keptCards) names.add(cardName(id));
        return "카드는 1장만 가져갈 수 있어요. 지금 카드(" + String.join(", ", names) + ")와 바꿔요";
    }

    /** 보상 고르기. id = 보상 id, 또는 KEEP_CARD 와 함께 card = 가져갈 카드 id */
    public void chooseReward(String id, String card) {
        if (pendingReward == null) return;
        if (KEEP_CARD.equals(id)) { if (card != null && pendingCards.contains(card)) { keptCards.clear(); keptCards.add(card); } } // 1장만 지님: 새로 고르면 교체
        else if (reward(id) != null) rewards.add(id);
        pendingReward = null; pendingCards.clear();
    }

    /** 이 지역의 침식 수위에서 붙는 규칙 설명들 */
    public List<String> pressureNotes(Region r) {
        List<String> o = new ArrayList<>();
        int lv = pressureLevel(r);
        if (pressure == null || lv <= 0) return o;
        for (int i : pressure.active(lv)) o.add(pressure.text.get(i));
        return o;
    }

    /** 고른 보상 설명들 (수호자 강화 + 가져간 카드) */
    public List<String> rewardNotes() {
        List<String> o = new ArrayList<>();
        for (String id : rewards) { Reward w = reward(id); if (w != null) o.add(w.text); }
        for (String id : keptCards) o.add("시작 손에 " + cardName(id));
        return o;
    }

    // ---------------------------------------------------------------- 저장

    public String save() {
        StringBuilder sb = new StringBuilder();
        sb.append("spirit=").append(spiritId == null ? "" : spiritId).append('\n');
        sb.append("difficulty=").append(difficulty).append('\n');
        sb.append("seasons=").append(seasonsLeft).append('\n');
        sb.append("losses=").append(losses).append('\n');
        List<String> pr = new ArrayList<>();
        for (Map.Entry<String, Integer> e : regionPressure.entrySet()) pr.add(e.getKey() + ":" + e.getValue());
        sb.append("pressure=").append(String.join(",", pr)).append('\n');
        sb.append("reclaimed=").append(String.join(",", reclaimed)).append('\n');
        sb.append("log=").append(String.join(",", log)).append('\n');
        sb.append("rewards=").append(String.join(",", rewards)).append('\n');
        sb.append("cards=").append(String.join(",", keptCards)).append('\n');
        sb.append("pending=").append(pendingReward == null ? "" : pendingReward).append('\n');
        sb.append("pendingCards=").append(String.join(",", pendingCards)).append('\n');
        return sb.toString();
    }

    public static Campaign load(DataSource ds, String saved) {
        Campaign c = load(ds);
        if (saved == null) return c;
        boolean hasPressure = false;
        for (String line : saved.split("\n")) {
            int e = line.indexOf('='); if (e < 0) continue;
            String k = line.substring(0, e).trim(), v = line.substring(e + 1).trim();
            switch (k) {
                case "spirit": c.spiritId = v.isEmpty() ? null : v; break;
                case "difficulty": c.difficulty = Integer.parseInt(v); break;
                case "seasons": c.seasonsLeft = Integer.parseInt(v); break;
                case "losses": c.losses = Integer.parseInt(v); break;
                case "pressure": hasPressure = true; for (String x : v.split(",")) { int k2 = x.indexOf(':'); if (k2 > 0) c.regionPressure.put(x.substring(0, k2), Integer.parseInt(x.substring(k2 + 1))); } break;
                case "reclaimed": addAll(c.reclaimed, v); break;
                case "log": addAll(c.log, v); break;
                case "rewards": addAll(c.rewards, v); break;
                case "cards": addAll(c.keptCards, v); break;
                case "pending": c.pendingReward = v.isEmpty() ? null : v; break;
                case "pendingCards": addAll(c.pendingCards, v); break;
                default: break;
            }
        }
        // 예전 저장(지역 id 가 바뀐 경우)에 남은 지역은 버린다
        c.reclaimed.removeIf(id -> c.region(id) == null);
        // 지역별 수위가 없던 예전 저장: 진 횟수를 못 되찾은 지역 모두에 붙임 (예전 규칙과 같은 상태)
        if (!hasPressure && c.losses > 0) for (Region r : c.regions) if (!c.reclaimed.contains(r.id)) c.regionPressure.put(r.id, c.losses);
        if (c.pendingReward != null && c.region(c.pendingReward) == null) c.pendingReward = null;
        return c;
    }
    private static void addAll(List<String> to, String v) { if (!v.isEmpty()) to.addAll(Arrays.asList(v.split(","))); }
}
