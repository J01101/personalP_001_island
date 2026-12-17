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
        public boolean autoPick, scenario;
        public int difficulty = -1, players = 0, advLevel = -1;
        public String advId, scenId;
        /** 판 변주: 이 id 를 쓰거나 "random" 이면 무작위 1개 (null/"none" = 없음) */
        public String variantId;
        /** 정령 id 목록 (null 이면 물어봄). 시작 화면에서 미리 고른 경우 */
        public List<String> spiritIds;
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
            SpiritDef s = SpiritDef.from(b); Catalog.Item it = new Catalog.Item(); it.id = s.id; it.name = s.name; it.desc = s.desc + (s.specialName.isEmpty() ? "" : " 고유 규칙 [" + s.specialName + "] " + s.specialText); c.spirits.add(it);
        }
        return c;
    }
    /** 튜토리얼 시나리오 옵션 */
    public static Game tutorialGame(DataSource ds, Io io, Random rnd) {
        Options o = new Options();
        o.difficulty = 0; o.players = 1; o.scenario = true; o.advId = "none"; o.scenId = "none"; o.advLevel = 0;
        Game g = newGame(ds, io, rnd, o);
        g.scenario = true; g.tutorial = true;
        return g;
    }

    /** 처음 시작 화면: 튜토리얼 / 설명 있는 본 게임 / 본 게임 중 하나를 묻고 게임을 만든다. */
    public static Game interactive(DataSource ds, Io io, Random rnd) { return interactive(ds, io, rnd, new Options()); }
    /** main: 본 게임을 고를 때 쓸 옵션 (명령줄에서 미리 정한 값). */
    public static Game interactive(DataSource ds, Io io, Random rnd, Options main) {
        int mode = io.choose("어떻게 시작할까요?", Arrays.asList(
                "튜토리얼 시나리오 - 정찰대 몇 개를 몰아내는 짧은 연습 판 (처음이면 추천)",
                "본 게임 + 단계별 설명",
                "본 게임"));
        Game game;
        if (mode == 0) {
            Options o = new Options();
            o.difficulty = 0; o.players = 1; o.scenario = true; o.advId = "none"; o.scenId = "none"; o.advLevel = 0;
            game = newGame(ds, io, rnd, o);
            game.scenario = true;
        } else game = newGame(ds, io, rnd, main);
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
        boolean autoPick = o.autoPick, scenario = o.scenario;
        String advId = o.advId, scenId = o.scenId; int advLevel = o.advLevel;
        String sc = scenario ? "tutorial/" : "";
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
        if (!scenario) {
            List<RuleDef> advs = ruleDefs(ds, "adversaries.txt"), scens = ruleDefs(ds, "scenarios.txt");
            if (advId == null && !autoPick && !advs.isEmpty()) {
                List<String> names = new ArrayList<>(Collections.singletonList("없음 - 기본 침략자"));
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
            for (RuleDef r : new RuleDef[]{adv, scen, variant}) if (r != null)
                for (int i : r.active(r == adv ? advLevel : 0)) {
                    String sp = r.spec.get(i);
                    if (sp.startsWith("cfg:")) { String[] p = sp.split(":"); cfg.merge(p[1], Integer.parseInt(p[2]), Integer::sum); }
                }
        }

        List<CardDef> cards = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "cards.txt")) if (b.type.equals("card")) cards.add(CardDef.from(b));

        List<SpiritDef> spirits = new ArrayList<>(); List<InnateDef> innates = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "spirits.txt")) {
            if (b.type.equals("spirit")) spirits.add(SpiritDef.from(b));
            else if (b.type.equals("innate")) innates.add(InnateDef.from(b));
        }
        for (InnateDef in : innates) {
            boolean found = false;
            for (SpiritDef s : spirits) if (s.id.equals(in.spirit)) { s.innates.add(in); found = true; }
            if (!found) throw new IllegalStateException("선천 능력 " + in.name + " 의 정령 '" + in.spirit + "' 이 없습니다.");
        }
        List<LandDef> map = new ArrayList<>(); List<int[]> links = new ArrayList<>();
        for (Data.Block b : Data.require(ds, sc + "map.txt")) {
            if (b.type.equals("land")) map.add(LandDef.from(b));
            else if (b.type.equals("link")) for (String x : b.all("pair")) { String[] p = x.split("-"); links.add(new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())}); }
        }
        List<EventDef> events = new ArrayList<>();
        if (!scenario) for (Data.Block b : Data.parse(ds, "events.txt")) if (b.type.equals("event")) events.add(EventDef.from(b));
        List<TerrorDef> terrors = new ArrayList<>();
        for (Data.Block b : Data.require(ds, "terror.txt")) if (b.type.equals("terror")) terrors.add(TerrorDef.from(b));
        List<StageDef> stages = new ArrayList<>();
        for (Data.Block b : Data.require(ds, sc + "invaders.txt")) if (b.type.equals("stage")) stages.add(StageDef.from(b));

        // 정령 선택
        List<SpiritDef> chosen = new ArrayList<>();
        if (scenario) {
            for (SpiritDef s : spirits) if (s.id.equals("ember")) chosen.add(s);
            if (chosen.isEmpty()) chosen.add(spirits.get(0));
        } else if (o.spiritIds != null && !o.spiritIds.isEmpty()) {
            for (String id : o.spiritIds) for (SpiritDef s : spirits) if (s.id.equals(id)) chosen.add(s);
            if (chosen.isEmpty()) throw new IllegalStateException("정령 id 를 찾을 수 없습니다: " + o.spiritIds);
        } else if (autoPick) {
            int n = o.players > 0 ? Math.min(o.players, spirits.size()) : 1 + rnd.nextInt(Math.min(2, spirits.size()));
            List<SpiritDef> pool = new ArrayList<>(spirits); Collections.shuffle(pool, rnd);
            chosen.addAll(pool.subList(0, n));
        } else {
            int n = io.choose("함께할 정령 수 (핫시트 협력):", Arrays.asList("1명", "2명", "3명")) + 1;
            List<SpiritDef> pool = new ArrayList<>(spirits);
            for (int i = 0; i < n && !pool.isEmpty(); i++) {
                List<String> names = new ArrayList<>();
                for (SpiritDef s : pool) names.add(s.name + " - " + s.desc);
                chosen.add(pool.remove(io.choose((i + 1) + "번째 정령을 고르세요:", names)));
            }
        }
        if (scenario) { cfg.put("random_setup", 0); cfg.put("start_pick", 0); cfg.put("rewards", 0); } // 튜토리얼 판은 정해진 배치
        Game g = new Game(io, rnd, cfg);
        g.difficultyName = diffName;
        if (adv != null) g.addRules(adv, advLevel);
        if (scen != null) g.addRules(scen, 0);
        if (variant != null) g.addRules(variant, 0);
        for (Data.Block b : Data.parse(ds, "blight.txt")) if (b.type.equals("blight")) g.blightCards.add(BlightDef.from(b));
        g.setup(map, links, chosen, cards, terrors, stages, events);
        for (Data.Block b : Data.parse(ds, "rewards.txt")) if (b.type.equals("reward"))
            g.rewards.add(new String[]{b.req("name"), b.req("effect"), b.get("score", "1")});
        return g;
    }
}
