package island.engine;

import java.util.*;

/**
 * 데이터 파일을 읽어 게임 한 판을 준비한다. 콘솔과 그래픽 화면이 함께 쓴다.
 * 선택(난이도, 적대 세력, 시나리오, 정령)은 Io 로 묻는다.
 */
public final class Setup {
    private Setup() { }

    /** 게임 옵션. 문자열 null = 물어봄(autoPick 이면 없음), "none" = 없음. 숫자 -1/0 = 물어봄. */
    public static class Options {
        public boolean autoPick;
        /** 배우는 판: 시작 배치와 첫 현실 카드가 정해져 있고 이벤트가 늦게 나옴 (assets/data/lesson). 난이도는 늘 연습 */
        public boolean lesson;
        public int difficulty = -1, players = 0, advLevel = -1;
        public String advId, scenId;
        /** 판 변주: 이 id 를 쓰거나 "random" 이면 무작위 1개 (null/"none" = 없음) */
        public String variantId;
        /** 시작 손패를 섞지 않음 (예전 저장 게임) */
        boolean fixedHand;
        /** 섬 크기: small(섬판당 6칸) / normal(8칸) / large(11칸). null = normal */
        public String mapSize;
        /** 정령 id 목록 (null 이면 물어봄). 시작 화면에서 미리 고른 경우 */
        public List<String> spiritIds;
        /** 캠페인에서 덧붙이는 규칙 (지역 혜택, 침식 수위). Campaign 이 채움 */
        final List<RuleDef> extraRules = new ArrayList<>();
        final List<Integer> extraLevels = new ArrayList<>();
        /** 캠페인에서 아직 잠긴 능력 카드 id (소형·대형 덱에서 뺌) */
        final Set<String> lockedCards = new HashSet<>();
        /** 캠페인: 이 지역의 지도판 (null 이면 map.txt), 시작 손에 더 넣을 카드 id */
        List<LandDef> regionMap;
        final List<String> extraStartCards = new ArrayList<>();
        /** 캠페인: 판 화면에 흐리게 보여 줄 나머지 지도 */
        final List<String[]> ghosts = new ArrayList<>();
        /** 캠페인: 시작 안내 창에 보여 줄 지역 이름과 짧은 장면 */
        String regionName = "", regionScene = "";
        /** 회차 시험판: 이어 온 성장과 얼룩 (null = 회차가 아닌 판). 판은 읽기만 한다 */
        Run run;
    }

    /** 시작 화면에 보여 줄 선택지 목록. */
    public static final class Catalog {
        public static final class Item { public String id, name, desc; public List<String> levels = new ArrayList<>(); }
        public List<Item> difficulties = new ArrayList<>(), adversaries = new ArrayList<>(), scenarios = new ArrayList<>(), spirits = new ArrayList<>();
    }
    public static Catalog catalog(DataSource ds) {
        Catalog c = new Catalog();
        int i = 0;
        for (Data.Block b : difficulties(ds)) { Catalog.Item it = new Catalog.Item(); it.id = String.valueOf(i++); it.name = b.req("name"); it.desc = b.get("desc", ""); c.difficulties.add(it); }
        for (RuleDef r : ruleDefs(ds, "adversaries.txt")) {
            Catalog.Item it = new Catalog.Item(); it.id = r.id; it.name = r.name; it.desc = r.desc;
            for (int lv = 1; lv <= 6; lv++) {
                StringBuilder t = new StringBuilder();
                for (int j : r.active(lv)) if (r.lv.get(j) == lv) t.append(t.length() > 0 ? " " : "").append(r.text.get(j));
                it.levels.add(t.toString());
            }
            c.adversaries.add(it);
        }
        for (RuleDef r : ruleDefs(ds, "scenarios.txt")) { Catalog.Item it = new Catalog.Item(); it.id = r.id; it.name = r.name; it.desc = r.desc; c.scenarios.add(it); }
        for (Data.Block b : Data.require(ds, "spirits.txt")) if (b.type.equals("spirit")) {
            SpiritDef s = SpiritDef.from(b); Catalog.Item it = new Catalog.Item(); it.id = s.id; it.name = s.name; it.desc = s.desc + (s.specialName.isEmpty() ? "" : "\n고유 규칙 [" + s.specialName + "] " + s.specialText); c.spirits.add(it);
        }
        return c;
    }
    /** 배우는 판 옵션: 첫 지역(재판정), 연습 난이도, 재버워크 */
    public static Options lessonOptions(DataSource ds) {
        Campaign c = Campaign.load(ds);
        Options o = c.singleOptions(c.region(LESSON_REGION), 0);
        o.difficulty = 0; o.players = 1; o.spiritIds = Collections.singletonList("ember"); o.lesson = true;
        return o;
    }
    /** 배우는 판이 열리는 지역 id */
    public static final String LESSON_REGION = "court";

    /** 처음 시작 화면: 튜토리얼 / 설명 있는 본 게임 / 본 게임 중 하나를 묻고 게임을 만든다. */
    /** main: 본 게임을 고를 때 쓸 옵션 (명령줄에서 미리 정한 값). */
    public static Game interactive(DataSource ds, Io io, Random rnd, Options main) {
        int mode = io.choose("어떻게 시작할까요?", Arrays.asList(
                "배우는 판 - 재판정에서 한 단계씩 (처음이면 추천)",
                "본 게임 + 단계별 설명",
                "본 게임"));
        Game game = newGame(ds, io, rnd, mode == 0 ? lessonOptions(ds) : main);
        game.tutorial = mode <= 1;
        return game;
    }

    public static List<String> difficultyNames(DataSource ds) {
        List<String> n = new ArrayList<>();
        for (Data.Block b : difficulties(ds)) n.add(b.req("name"));
        return n;
    }
    static List<Data.Block> difficulties(DataSource ds) {
        List<Data.Block> l = new ArrayList<>();
        for (Data.Block b : Data.parse(ds, "difficulty.txt")) if (b.type.equals("difficulty")) l.add(b);
        return l;
    }
    static List<RuleDef> ruleDefs(DataSource ds, String file) {
        List<RuleDef> l = new ArrayList<>();
        for (Data.Block b : Data.parse(ds, file)) l.add(RuleDef.from(b));
        return l;
    }

    public static Game newGame(DataSource ds, Io io, Random rnd, Options o) {
        boolean autoPick = o.autoPick;
        String advId = o.advId, scenId = o.scenId; int advLevel = o.advLevel;
        Map<String, Integer> cfg = new HashMap<>();
        for (Data.Block b : Data.require(ds, "settings.txt"))
            for (Map.Entry<String, List<String>> e : b.values.entrySet()) cfg.put(e.getKey(), Integer.parseInt(e.getValue().get(0)));
        // 난이도: settings.txt 값을 덮어씀
        List<Data.Block> diffs = difficulties(ds);
        String diffName = "기본";
        if (!diffs.isEmpty()) {
            int d = o.difficulty;
            if (d < 0 || d >= diffs.size()) {
                if (autoPick) d = 0;
                else {
                    List<String> names = new ArrayList<>();
                    for (Data.Block b : diffs) names.add(b.req("name") + " - " + b.get("desc", ""));
                    d = io.choose("난이도를 고르세요:", names);
                }
            }
            Data.Block db = diffs.get(d);
            diffName = db.req("name");
            for (Map.Entry<String, List<String>> e : db.values.entrySet()) if (!e.getKey().equals("name") && !e.getKey().equals("desc"))
                cfg.put(e.getKey(), Integer.parseInt(e.getValue().get(0)));
        }

        // 적대 세력 / 시나리오 선택
        RuleDef adv = null, scen = null, variant = null;
        List<RuleDef> advs = ruleDefs(ds, "adversaries.txt"), scens = ruleDefs(ds, "scenarios.txt");
        if (advId == null && !autoPick && !advs.isEmpty()) {
            List<String> names = new ArrayList<>(Collections.singletonList("없음 - 기본 침식"));
            for (RuleDef r : advs) names.add(r.name + " - " + r.desc);
            int k = io.choose("적대 세력을 고르세요 (단계가 높을수록 어려움):", names);
            if (k > 0) {
                adv = advs.get(k - 1);
                List<String> lv = new ArrayList<>();
                for (int i = 1; i <= 6; i++) {
                    StringBuilder t = new StringBuilder(i + "단계:");
                    for (int j : adv.active(i)) if (adv.lv.get(j) == i) t.append(" ").append(adv.text.get(j)).append(";");
                    lv.add(t.toString());
                }
                advLevel = io.choose("적대 세력 단계 (각 단계는 아래 단계 규칙을 모두 포함):", lv) + 1;
            }
        } else if (advId != null && !advId.equals("none")) {
            for (RuleDef r : advs) if (r.id.equals(advId)) adv = r;
            if (adv == null) throw new IllegalStateException("적대 세력 '" + advId + "' 이 adversaries.txt 에 없습니다.");
        }
        if (scenId == null && !autoPick && !scens.isEmpty()) {
            List<String> names = new ArrayList<>(Collections.singletonList("없음 - 기본 규칙"));
            for (RuleDef r : scens) names.add(r.name + " - " + r.desc);
            int k = io.choose("시나리오를 고르세요:", names);
            if (k > 0) scen = scens.get(k - 1);
        } else if (scenId != null && !scenId.equals("none")) {
            for (RuleDef r : scens) if (r.id.equals(scenId)) scen = r;
            if (scen == null) throw new IllegalStateException("시나리오 '" + scenId + "' 이 scenarios.txt 에 없습니다.");
        }
        advLevel = Math.max(1, Math.min(6, advLevel));
        if (o.variantId != null && !o.variantId.equals("none")) {
            List<RuleDef> vs = ruleDefs(ds, "variants.txt");
            if (!vs.isEmpty()) {
                if (o.variantId.equals("random")) variant = vs.get(rnd.nextInt(vs.size()));
                else for (RuleDef r : vs) if (r.id.equals(o.variantId)) variant = r;
            }
        }
        List<RuleDef> withLv = new ArrayList<>(); List<Integer> lvs = new ArrayList<>();
        for (RuleDef r : new RuleDef[]{adv, scen, variant}) if (r != null) { withLv.add(r); lvs.add(r == adv ? advLevel : 0); }
        withLv.addAll(o.extraRules); lvs.addAll(o.extraLevels);
        for (int k = 0; k < withLv.size(); k++) { RuleDef r = withLv.get(k);
            for (int i : r.active(lvs.get(k))) {
                String sp = r.spec.get(i);
                if (sp.startsWith("cfg:")) { String[] p = sp.split(":"); cfg.merge(p[1], Integer.parseInt(p[2]), Integer::sum); }
            }
        }

        if (o.run != null) {
            cfg.putAll(o.run.settings);
            if (!o.run.cards.isEmpty()) cfg.put("start_pick", 0); // 시작 카드 고르기는 첫 지역에서만
        }

        List<CardDef> cards = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "cards.txt")) if (b.type.equals("card")) cards.add(CardDef.from(b));
        if (o.run != null) {
            cards.addAll(o.run.variants);
            for (int i = 0; i < cards.size(); i++) if (o.run.upped(cards.get(i))) cards.set(i, cards.get(i).up());
        }

        List<SpiritDef> spirits = new ArrayList<>(); List<InnateDef> innates = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "spirits.txt")) {
            if (b.type.equals("spirit")) spirits.add(SpiritDef.from(b));
            else if (b.type.equals("innate")) innates.add(InnateDef.from(b));
        }
        for (InnateDef in : innates) {
            boolean found = false;
            for (SpiritDef s : spirits) if (s.id.equals(in.spirit)) { s.innates.add(in); found = true; }
            if (!found) throw new IllegalStateException("선천 능력 " + in.name + " 의 수호자 '" + in.spirit + "' 이 없습니다.");
        }
        List<LandDef> map = new ArrayList<>(); List<int[]> links = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "map.txt")) {
            if (b.type.equals("land")) map.add(LandDef.from(b));
            else if (b.type.equals("link")) for (String x : b.all("pair")) { String[] p = x.split("-"); links.add(new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())}); }
        }
        String mapSize = o.mapSize == null ? "normal" : o.mapSize;
        if (o.regionMap != null) { map = new ArrayList<>(); for (LandDef d : o.regionMap) map.add(d.copy()); links.clear(); mapSize = map.size() >= 10 && o.run == null ? "large" : "normal"; } // 큰 지역(토끼굴)은 큰 섬 보정
        else resizeMap(map, links, mapSize);
        List<EventDef> events = new ArrayList<>();
        for (Data.Block b : Data.parse(ds, "events.txt")) if (b.type.equals("event")) events.add(EventDef.from(b));
        List<TerrorDef> terrors = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "terror.txt")) if (b.type.equals("terror")) terrors.add(TerrorDef.from(b));
        List<StageDef> stages = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "invaders.txt")) if (b.type.equals("stage")) stages.add(StageDef.from(b));
        if (o.lesson) for (Data.Block b : Data.require(ds, "lesson/invaders.txt")) if (b.type.equals("stage")) { // 같은 단계를 통째로 바꿈
            final StageDef st = StageDef.from(b); stages.removeIf(x -> x.stage == st.stage); stages.add(st);
        }

        if (o.run != null) { // 지역마다 현실 카드 한 단계만, 라운드 수만큼
            final Run.Region rr = o.run.region();
            if (o.run.lake == null) stages.removeIf(x -> x.stage != rr.stage);
            for (StageDef st : stages) st.draw = rr.rounds;
        }

        // 정령 선택
        List<SpiritDef> chosen = new ArrayList<>();
        if (o.spiritIds != null && !o.spiritIds.isEmpty()) {
            for (String id : o.spiritIds) for (SpiritDef s : spirits) if (s.id.equals(id)) chosen.add(s);
            if (chosen.isEmpty()) throw new IllegalStateException("수호자 id 를 찾을 수 없습니다: " + o.spiritIds);
        } else if (autoPick) {
            int n = o.players > 0 ? Math.min(o.players, spirits.size()) : 1 + rnd.nextInt(Math.min(2, spirits.size()));
            List<SpiritDef> pool = new ArrayList<>(spirits); Collections.shuffle(pool, rnd);
            chosen.addAll(pool.subList(0, n));
        } else {
            int n = io.choose("함께할 수호자 수 (핫시트 협력):", Arrays.asList("1명", "2명", "3명")) + 1;
            List<SpiritDef> pool = new ArrayList<>(spirits);
            for (int i = 0; i < n && !pool.isEmpty(); i++) {
                List<String> names = new ArrayList<>();
                for (SpiritDef s : pool) names.add(s.name + " - " + s.desc);
                chosen.add(pool.remove(io.choose((i + 1) + "번째 수호자를 고르세요:", names)));
            }
        }
        if (o.lesson) for (Data.Block b : Data.require(ds, "lesson/settings.txt"))
            for (Map.Entry<String, List<String>> e : b.values.entrySet()) cfg.put(e.getKey(), Integer.parseInt(e.getValue().get(0)));
        if (o.fixedHand) cfg.put("start_random", 0);
        if (!mapSize.equals("normal")) { // 섬 크기에 맞춰 공포·황폐 조정 (settings.txt map_small_* / map_large_*)
            cfg.merge("fear_per_spirit", cfg.getOrDefault("map_" + mapSize + "_fear", 0), Integer::sum);
            cfg.merge("blight_healthy_per_spirit", cfg.getOrDefault("map_" + mapSize + "_blight", 0), Integer::sum);
        }
        if (mapSize.equals("large") && o.regionMap == null) coastFromHexes(map, Math.max(1, chosen.size()));
        if (o.regionMap != null) cfg.put("fixed_map", 1); // 지역 지도: 지형을 섞지 않음 (시작 말만 섞음)
        if (o.run != null) for (SpiritDef s : chosen) { // 거래로 얻은 수입·카드 수는 트랙 모든 칸에 더한다
            for (TrackSlot t : s.energyTrack) t.value = Math.max(0, t.value + o.run.bonusIncome());
            for (TrackSlot t : s.playsTrack) t.value += o.run.bonusPlays();
        }
        Game g = new Game(io, rnd, cfg);
        g.run = o.run; if (o.run != null && o.run.lake != null) g.lake = o.run.lake.fresh();
        g.extraStartCards.addAll(o.extraStartCards);
        g.ghosts.addAll(o.ghosts);
        g.regionName = o.regionName; g.regionScene = o.regionScene;
        g.difficultyName = diffName; g.mapSize = mapSize;
        if (adv != null) g.addRules(adv, advLevel);
        if (scen != null) g.addRules(scen, 0);
        if (variant != null) g.addRules(variant, 0);
        for (int k = 0; k < o.extraRules.size(); k++) g.addRules(o.extraRules.get(k), o.extraLevels.get(k));
        for (Data.Block b : Data.parse(ds, "blight.txt")) if (b.type.equals("blight") && o.run == null) g.blightCards.add(BlightDef.from(b));
        List<CardDef> deckCards = cards;
        if (!o.lockedCards.isEmpty()) {
            deckCards = new ArrayList<>();
            for (CardDef cd : cards) if (!o.lockedCards.contains(cd.id) || !(cd.type.equals("minor") || cd.type.equals("major"))) deckCards.add(cd);
        }
        g.setup(map, links, chosen, deckCards, terrors, stages, events);
        for (Data.Block b : Data.parse(ds, "rewards.txt")) if (b.type.equals("reward"))
            g.rewards.add(new String[]{b.req("name"), b.req("effect"), b.get("score", "1")});
        return g;
    }

    /** 큰 섬: 쓰는 섬판들 기준으로 빈 육각형과 맞닿은 땅 = 해안 (회색 황무지 칸이 남지 않게) */
    static void coastFromHexes(List<LandDef> map, int boards) {
        TreeSet<Integer> all = new TreeSet<>(); for (LandDef d : map) all.add(d.board);
        Set<Integer> used = new HashSet<>(); for (int b : all) if (used.size() < boards) used.add(b);
        Set<String> at = new HashSet<>();
        for (LandDef d : map) if (used.contains(d.board) && d.row >= 0) at.add((d.row + 3 * (d.board - 1)) + "," + (d.col - (d.board - 1)));
        int[][] nb = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {-1, 1}, {1, -1}};
        for (LandDef d : map) {
            if (!used.contains(d.board) || d.row < 0) continue;
            int r = d.row + 3 * (d.board - 1), c = d.col - (d.board - 1);
            boolean open = false;
            for (int[] o : nb) if (!at.contains((r + o[0]) + "," + (c + o[1]))) open = true;
            d.coastal = open;
        }
    }

    /** 섬 크기 이름 (시작 화면·결과용) */
    public static String mapSizeName(String size) {
        return "small".equals(size) ? "작은 나라" : "large".equals(size) ? "큰 나라" : "보통 나라";
    }

    /**
     * 섬 크기 바꾸기. normal = map.txt 그대로 (size=large 땅 제외).
     * small = 섬판마다 (0,0)·(1,2) 두 칸을 빼서 6칸 (지형 4종은 남도록 이름·지형을 맞바꾸고, 침략자·황폐는 옆 땅으로 옮김).
     * large = size=large 땅까지 넣어 11칸 (보통 섬의 회색 황무지 칸을 채움). small/large 는 인접을 육각형 위치로 다시 계산한다.
     */
    static void resizeMap(List<LandDef> map, List<int[]> links, String size) {
        if (!"large".equals(size)) map.removeIf(d -> "large".equals(d.size));
        if ("normal".equals(size)) return;
        Map<Integer, LandDef> byId = new HashMap<>(); for (LandDef d : map) byId.put(d.id, d);
        if ("small".equals(size)) {
            TreeSet<Integer> boards = new TreeSet<>(); for (LandDef d : map) boards.add(d.board);
            for (int b : boards) {
                List<LandDef> kept = new ArrayList<>(), gone = new ArrayList<>();
                for (LandDef d : map) if (d.board == b) ((d.row == 0 && d.col == 0) || (d.row == 1 && d.col == 2) ? gone : kept).add(d);
                if (gone.size() != 2 || kept.size() < 4) continue;
                for (int guard = 0; guard < 8; guard++) { // 지형 4종이 모두 남게
                    Map<String, Integer> cnt = new HashMap<>(); for (LandDef d : kept) cnt.merge(d.terrain, 1, Integer::sum);
                    LandDef miss = null; for (LandDef r : gone) if (!cnt.containsKey(r.terrain)) miss = r;
                    if (miss == null) break;
                    LandDef swap = null; for (LandDef k : kept) if (cnt.get(k.terrain) >= 2) swap = k;
                    if (swap == null) break;
                    String n = miss.name, t = miss.terrain; miss.name = swap.name; miss.terrain = swap.terrain; swap.name = n; swap.terrain = t;
                }
                for (LandDef r : gone) {
                    LandDef to = null;
                    for (int a : r.adj) { LandDef k = byId.get(a); if (k != null && kept.contains(k) && (to == null || k.towns + k.forts < to.towns + to.forts)) to = k; }
                    if (to == null) to = kept.get(0);
                    to.explorers += r.explorers; to.towns += r.towns; to.forts += r.forts; to.blight += r.blight;
                }
                map.removeAll(gone);
            }
        }
        // 육각형 위치로 인접 다시 계산: 같은 행 좌우, 같은 열 위아래, 오른쪽 위/왼쪽 아래. 섬판은 3행씩 아래로, 1열씩 왼쪽으로.
        Map<String, LandDef> at = new HashMap<>();
        for (LandDef d : map) if (d.row >= 0) at.put((d.row + 3 * (d.board - 1)) + "," + (d.col - (d.board - 1)), d);
        int[][] nb = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {-1, 1}, {1, -1}};
        links.clear();
        for (LandDef d : map) {
            if (d.row < 0) continue;
            d.adj.clear();
            int r = d.row + 3 * (d.board - 1), c = d.col - (d.board - 1);
            for (int[] o : nb) {
                LandDef e = at.get((r + o[0]) + "," + (c + o[1]));
                if (e == null) continue;
                if (e.board == d.board) d.adj.add(e.id);
                else if (e.board == d.board + 1) links.add(new int[]{d.id, e.id});
            }
        }
    }
}
