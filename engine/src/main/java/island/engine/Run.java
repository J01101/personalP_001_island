package island.engine;

import java.util.*;

/**
 * 회차 시험판: 지역 3곳을 이어서 하는 모드 (data/run.txt). 카드·성장·얼룩이 다음 지역으로 이어지고, 얼룩이 한도를 넘으면 회차가 끝난다.
 * 지역 한 판은 Game 이 그대로 진행하고, 이 클래스는 판과 판 사이의 상태(성장, 얼룩, 고를 것)만 맡는다. 캠페인(Campaign)과는 따로다.
 * 무작위는 모두 회차 씨앗에서 나오므로, 같은 저장 글이면 늘 같은 판과 같은 선택지가 나온다.
 * 판이 도는 동안 Game 은 이 객체를 읽기만 한다.
 */
public final class Run {
    /** 지역 하나 */
    public static final class Region {
        public String id, name, scene = "", story = "";
        public int stage, rounds, presence, midRound;
        /** 도중에 대표 카드를 바꾸는지 (아니면 새 카드) */
        boolean transform, deal;
        RuleDef rules;
    }
    /** 거래 하나. ops 는 run.txt 의 효과 글 */
    public static final class Deal { public String id, name, text; String ops; }
    /** 거래를 제안하는 인물 */
    public static final class Person { public String id, name, line; public final List<Deal> deals = new ArrayList<>(); }

    /** pending 의 값: 지역 보상 카드, 인물 거래, 대형·소형 카드 받기, 카드 버리기 */
    public static final String REWARD = "reward", DEAL = "deal", MAJOR = "major", MINOR = "minor", LOSE = "lose";

    public final List<Region> regions = new ArrayList<>();
    private final List<Person> persons = new ArrayList<>();
    public int limit = 12; int earlyHeal = 1;
    final Map<String, Integer> settings = new LinkedHashMap<>();
    /** 대표 카드의 갈래 (CardDef.base 가 있음) */
    final List<CardDef> variants = new ArrayList<>();
    private final Map<String, CardDef> cardDefs = new LinkedHashMap<>();
    private final Map<String, SpiritDef> spiritDefs = new LinkedHashMap<>();
    private Campaign world;

    // ---- 진행 상태 (저장 대상)
    public String spiritId; public long seed;
    /** 지금(다음에 할) 지역 번호 0~ */
    public int stage;
    /** 지금까지 쌓인 얼룩 */
    public int blight;
    /** 가진 카드 (첫 지역 전에는 비어 있음: 판이 시작될 때 기본 카드를 받음) */
    public final List<String> cards = new ArrayList<>();
    /** 에너지·카드 수 트랙에서 열린 칸, 남은 에너지 */
    int energyRevealed, playsRevealed; public int energy;
    /** 받은 거래 id */
    public final List<String> deals = new ArrayList<>();
    /** 다음 지역에 가기 전에 고를 것 (앞에서부터) */
    public final List<String> pending = new ArrayList<>();
    /** 지역마다 결과: "이름:라운드:얼룩 증감" */
    public final List<String> log = new ArrayList<>();
    /** 끝났으면 won / lost, 아니면 빈 글 */
    private String status = ""; public String reason = "";
    /** 지금까지 고른 횟수: 같은 종류를 두 번 고를 때 선택지가 달라지게 */
    private int picks;

    public static Run load(DataSource ds) {
        Run r = new Run();
        r.world = Campaign.load(ds);
        for (Data.Block b : Data.require(ds, "cards.txt")) if (b.type.equals("card")) { CardDef c = CardDef.from(b); r.cardDefs.put(c.id, c); }
        for (Data.Block b : Data.require(ds, "spirits.txt")) if (b.type.equals("spirit")) { SpiritDef s = SpiritDef.from(b); r.spiritDefs.put(s.id, s); }
        for (Data.Block b : Data.require(ds, "run.txt")) switch (b.type) {
            case "run": r.limit = b.getInt("limit", 12); r.earlyHeal = b.getInt("early_heal", 1); break;
            case "settings": for (Map.Entry<String, List<String>> e : b.values.entrySet()) r.settings.put(e.getKey(), Integer.parseInt(e.getValue().get(0))); break;
            case "region": {
                Region g = new Region();
                g.id = b.req("id");
                Campaign.Region w = r.world.region(g.id);
                if (w == null) throw new IllegalArgumentException("run.txt: 없는 지역 " + g.id);
                g.name = w.name; g.scene = w.alice; g.story = w.story;
                g.stage = b.getInt("stage", 1); g.rounds = b.getInt("rounds", 5); g.presence = b.getInt("presence", 0);
                g.midRound = b.getInt("mid_round", 3); g.transform = b.get("mid", "card").equals("transform"); g.deal = b.get("deal", "no").equals("yes");
                if (!b.all("rule").isEmpty()) {
                    b.values.put("name", Collections.singletonList(w.name));
                    g.rules = RuleDef.from(b); g.rules.kind = "campaign";
                }
                r.regions.add(g); break;
            }
            case "person": {
                Person p = new Person(); p.id = b.req("id"); p.name = b.req("name"); p.line = b.get("line", "");
                for (String x : b.all("option")) {
                    String[] f = x.split("\\|"); Deal d = new Deal();
                    d.id = f[0].trim(); d.name = f[1].trim(); d.ops = f[2].trim(); d.text = f[3].trim(); p.deals.add(d);
                }
                r.persons.add(p); break;
            }
            case "card": {
                CardDef c = CardDef.from(b);
                if (!r.cardDefs.containsKey(c.base)) throw new IllegalArgumentException("run.txt: " + c.id + " 의 base 카드가 없습니다: " + c.base);
                r.variants.add(c); r.cardDefs.put(c.id, c); break;
            }
            default: break;
        }
        return r;
    }

    /** 새 회차 */
    public static Run start(DataSource ds, String spiritId, long seed) {
        Run r = load(ds); r.spiritId = spiritId; r.seed = seed; return r;
    }

    // ---------------------------------------------------------------- 상태
    public boolean isWon() { return status.equals("won"); }
    public boolean isOver() { return !status.isEmpty(); }
    public Region region() { return regions.get(Math.min(stage, regions.size() - 1)); }
    /** 지금 골라야 할 것 (없으면 null = 지역에 들어갈 수 있음) */
    public String choice() { return isOver() || pending.isEmpty() ? null : pending.get(0); }
    /** 지금 지역 판의 씨앗: 나갔다 들어와도 같은 판 */
    public long gameSeed() { return mix(1000 + stage); }
    private long mix(int salt) { return new Random(seed * 1000003L + salt).nextLong(); }

    private int perm(String op) {
        int n = 0;
        for (String id : deals) { Deal d = deal(id); if (d != null) for (String o : d.ops.split(";")) if (o.trim().startsWith(op + ":")) n += Integer.parseInt(o.trim().substring(op.length() + 1)); }
        return n;
    }
    int bonusIncome() { return perm("income"); }
    int bonusPlays() { return perm("plays"); }
    int extraPresence() { return region().presence + perm("presence"); }
    int startEnergy() { return energy + perm("energy"); }
    int enemyExtra() { return perm("enemy"); }

    /** 매 라운드 받는 에너지 / 낼 수 있는 카드 수 */
    public int income() { return Math.max(0, spiritDefs.get(spiritId).energyTrack.get(energyRevealed).value + bonusIncome()); }
    public int plays() { return spiritDefs.get(spiritId).playsTrack.get(playsRevealed).value + bonusPlays(); }

    public Deal deal(String id) { for (Person p : persons) for (Deal d : p.deals) if (d.id.equals(id)) return d; return null; }
    /** 이번 회차에서 거래를 제안하는 인물 */
    public Person person() { return persons.get(new Random(mix(2000)).nextInt(persons.size())); }

    public Snapshot.CardView cardView(String id) { CardDef c = cardDefs.get(id); return c == null ? null : Snapshot.card(c); }

    /** 카드 고르기의 선택지 (지역 보상, 대형·소형 받기, 버리기). 인물 거래면 빈 목록 */
    public List<String> cardChoices() {
        String k = choice(); List<String> out = new ArrayList<>();
        if (k == null || k.equals(DEAL)) return out;
        if (k.equals(LOSE)) { out.addAll(cards); return out; }
        Random rnd = new Random(mix(3000 + stage * 100 + picks));
        int majors = k.equals(MAJOR) ? 3 : k.equals(REWARD) ? 1 : 0;
        draw(out, "major", majors, rnd); draw(out, "minor", 3 - majors, rnd);
        return out;
    }
    /** 안 가진 카드에서 n장. 적어도 1장은 수호자와 맞는 원소 */
    private void draw(List<String> out, String type, int n, Random rnd) {
        if (n <= 0) return;
        List<CardDef> pool = new ArrayList<>();
        for (CardDef c : cardDefs.values()) if (c.type.equals(type) && !cards.contains(c.id)) pool.add(c);
        Collections.shuffle(pool, rnd);
        List<String> aff = spiritDefs.get(spiritId).affinity;
        for (int i = 0; i < pool.size(); i++) if (!Collections.disjoint(pool.get(i).elements.keySet(), aff)) { Collections.swap(pool, 0, i); break; }
        for (int i = 0; i < Math.min(n, pool.size()); i++) out.add(pool.get(i).id);
    }

    /** 카드 고르기의 답. null = 받지 않기 (버리기는 꼭 골라야 함) */
    public void chooseCard(String id) {
        String k = choice();
        if (k == null || k.equals(DEAL) || id == null && k.equals(LOSE) || id != null && !cardChoices().contains(id)) return;
        pending.remove(0); picks++;
        if (id == null) return;
        if (k.equals(LOSE)) cards.remove(id); else cards.add(id);
    }

    /** 이 거래를 받을 수 있는지: 얼룩 한도를 넘기는 거래는 안 됨 */
    public boolean canTake(Deal d) { return blight + blightOf(d) <= limit; }
    private static int blightOf(Deal d) { int n = 0; for (String o : d.ops.split(";")) if (o.trim().startsWith("blight:")) n += Integer.parseInt(o.trim().substring(7)); return n; }
    /** 거래의 답. null = 거절 */
    public void chooseDeal(String id) {
        if (!DEAL.equals(choice())) return;
        Deal d = null;
        if (id != null) { for (Deal x : person().deals) if (x.id.equals(id)) d = x; if (d == null || !canTake(d)) return; }
        pending.remove(0); picks++;
        if (d == null) return;
        limit -= perm("limit"); deals.add(d.id); limit += perm("limit");
        blight = Math.max(0, blight + blightOf(d));
        int at = 0;
        for (String o : d.ops.split(";")) { String t = o.trim(); if (t.equals(MAJOR) || t.equals(MINOR) || t.equals(LOSE)) pending.add(at++, t); }
    }

    // ---------------------------------------------------------------- 판
    /** 지금 지역 한 판의 설정 */
    public Setup.Options options() {
        Region r = region(); Campaign.Region w = world.region(r.id);
        Setup.Options o = new Setup.Options();
        o.autoPick = true; o.difficulty = 1; o.players = 1; o.spiritIds = Collections.singletonList(spiritId);
        o.scenId = "none"; o.advId = "none";
        o.regionMap = world.regionMap(w); o.ghosts.addAll(world.ghostsFor(w));
        o.regionName = r.name; o.regionScene = r.scene;
        if (r.rules != null) { o.extraRules.add(r.rules); o.extraLevels.add(0); }
        o.run = this;
        return o;
    }

    /** 끝난 판의 결과를 받아 성장과 얼룩을 잇는다 */
    public void record(Game g) {
        Region r = region(); Spirit s = g.spirits.get(0);
        int before = blight;
        blight = Math.max(0, limit - g.blightPool);
        log.add(r.name + ":" + g.round + ":" + (blight - before));
        cards.clear();
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard, s.played)) for (CardDef c : l) cards.add(c.id);
        energyRevealed = s.energyRevealed; playsRevealed = s.playsRevealed; energy = s.energy;
        pending.clear();
        reason = clean(g.result);
        if (!g.won) { status = "lost"; return; }
        if (stage + 1 >= regions.size()) { status = "won"; return; }
        stage++;
        pending.add(REWARD);
        if (region().deal) pending.add(DEAL);
    }
    private static String clean(String t) { return t == null ? "" : t.replaceAll("[\\n;|=@^]", " "); }

    // ---------------------------------------------------------------- 저장
    public String save() {
        return "spirit=" + spiritId + "\nseed=" + seed + "\nstage=" + stage + "\nblight=" + blight + "\ncards=" + String.join(",", cards)
                + "\ntracks=" + energyRevealed + "," + playsRevealed + "," + energy + "\ndeals=" + String.join(",", deals) + "\npending=" + String.join(",", pending)
                + "\nlog=" + String.join(",", log) + "\npicks=" + picks + "\nstatus=" + status + "\nreason=" + reason + "\n";
    }
    public static Run load(DataSource ds, String saved) {
        Run r = load(ds);
        for (String line : saved.split("\n")) {
            int e = line.indexOf('='); if (e < 0) continue;
            String v = line.substring(e + 1).trim();
            switch (line.substring(0, e).trim()) {
                case "spirit": r.spiritId = v; break;
                case "seed": r.seed = Long.parseLong(v); break;
                case "stage": r.stage = Integer.parseInt(v); break;
                case "blight": r.blight = Integer.parseInt(v); break;
                case "cards": addAll(r.cards, v); break;
                case "tracks": { String[] p = v.split(","); r.energyRevealed = Integer.parseInt(p[0]); r.playsRevealed = Integer.parseInt(p[1]); r.energy = Integer.parseInt(p[2]); break; }
                case "deals": addAll(r.deals, v); break;
                case "pending": addAll(r.pending, v); break;
                case "log": addAll(r.log, v); break;
                case "picks": r.picks = Integer.parseInt(v); break;
                case "status": r.status = v; break;
                case "reason": r.reason = v; break;
                default: break;
            }
        }
        r.limit += r.perm("limit");
        return r;
    }
    private static void addAll(List<String> to, String v) { if (!v.isEmpty()) to.addAll(Arrays.asList(v.split(","))); }

    /** 판 설정 글 한 줄에 넣는 모양 (줄바꿈·=·; 없이). 판 저장 안에 회차 상태가 함께 들어가 불러오기도 같은 판이 된다 */
    public String token() { return save().replace('\n', '^').replace('=', '@'); }
    public static Run fromToken(DataSource ds, String token) { return load(ds, token.replace('^', '\n').replace('@', '=')); }
}
