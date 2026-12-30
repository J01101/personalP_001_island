package island.engine;

import java.util.*;

/**
 * 화면이 그릴 게임 상태의 읽기 전용 복사본.
 * 게임 스레드에서 만들어 화면 스레드로 넘긴다. 화면은 이 클래스만 보고 그리므로
 * 게임 로직 내부 구조가 바뀌어도 화면 코드는 그대로 둘 수 있다.
 */
public final class Snapshot {
    public static final class LandView {
        public int id, board, row, col;
        public String name, terrain; public boolean coastal, grove;
        public int[] adj;
        public int explorers, towns, forts, natives, blight, defend;
        public int wilds, disease, strife, beasts;
        /** 이번 라운드 이 땅에서 생긴 공포 (fearScare 이상이면 겁먹음) */
        public int fearHere;
        public int[] presence;
        public boolean ravageNext, buildNext, skipBuild, skipRavage;
        /** 길 고르기의 지역 룰 표시: "버섯 ×2", "다음 버섯", "밟을 땅", "넘칠 땅" 등. 여러 개면 줄바꿈 (없으면 빈 글) */
        public String mark = "";
        /** 이번 라운드에 현실화가 쓰일 땅 (쓰고 나면 false) */
        public boolean reality;
        /** 비좁은 집: 라운드 끝에 여기서 밀려날 침식과 갈 땅 (없으면 빈 글) */
        public String spill = "";
        /** 길 고르기의 지나온 지역: 침식이 남아 있어도 움직이지 않음 */
        public boolean past;
        /** 다가올 공격에 얼룩이 안 생김 (공격이 막혔거나, 침식이 없거나, 방어 뺀 피해가 얼룩 기준보다 작음) */
        public boolean ravageSafe;
        /** 꿈조각을 놓을 수 없는 평범해진 땅 */
        public boolean plain;
        /** 다가올 공격의 피해 예고: 방어를 뺀 피해 (-1 = 공격 없음·이미 끝남), 잃을 주민, 얼룩이 옆 땅으로 번짐 */
        public int ravageHit = -1, ravageNatives; public boolean ravageSpread;
        /** 얼룩이 생길 때 수호자마다 이 땅의 꿈조각: 0 = 그대로, 1 = 1개 파괴, 2 = 1개가 옆 땅으로 옮겨 감. 얼룩이 안 생기면 null */
        public int[] ravageDream;
    }
    public static final class CardView {
        public String id, name, text, elements; public int cost; public boolean fast;
        /** 손패용 짧은 효과 요약 (한 줄에 하나) */
        public String brief = "";
        /** 범위 ("범위 1", "범위 0 (거점)", "정령") · 대상 짧게 ("침략자 땅") · 길게 */
        public String range = "", target = "", targetLong = "";
        /** 쓸 수 있는 땅이 정해진 카드면 짧게 ("버섯숲·웅덩이만"). 아무 땅·침식 땅·수호자 대상이면 "" */
        public String only() {
            if (target.isEmpty() || target.equals("아무 땅") || target.equals("침식 땅") || target.equals("수호자")) return "";
            return target.replace("침식Ⅱ·침식Ⅲ", "침식Ⅱ·Ⅲ").replace("/", "·") + "만";
        }
        /** 추가 조건 (원소 강화 등) 한 줄씩. 없으면 빈 목록 */
        public List<String> conds = new ArrayList<>();
        /** conds 와 같은 순서: 지금 내면(이미 냈으면 지금) 모자란 원소. "" = 채움, null = 원소 조건이 아님. 원소를 셈할 수 없는 자리(카드 고르기 창 등)면 빈 목록 */
        public List<String> condLack = new ArrayList<>();
        /** 손패의 카드: 지금 내면 선천 능력이 어떻게 되는지 (SpiritView.innateViews 와 같은 순서). 그 밖에는 null */
        public List<InnateView> innatesIf;
        /** 이 카드로 바뀌기 전의 카드 (강화, 대표 카드 바꾸기를 고를 때만) */
        public CardView was;
    }
    /** 캠페인: 판 밖의 나머지 지도 (흐리게 그림). 좌표는 LandView 와 같은 지도판 1 기준 */
    public static final class GhostView { public String terrain; public int row, col; }
    public final List<GhostView> ghosts = new ArrayList<>();
    /** 한 라운드에 한 땅 공포가 이만큼이면 겁먹음 (0 = 규칙 없음) */
    public int fearScare;
    /** 한 땅에 침식Ⅱ·Ⅲ이 이만큼이면 패배 (0 = 규칙 없음) */
    public int stackLimit;
    /** 침식Ⅰ·Ⅱ·Ⅲ 의 지금 체력 (지역·제약·변주로 늘어난 값 포함) */
    public int[] foeHp;
    /** 길 고르기: 열린 지역과 지금 지역, 갈림길 (다른 모드는 null) */
    public RouteView route;
    public static final class RouteView {
        /** 지금 있는 칸의 순서 (0부터, 비전투 칸 포함) */
        public int step; /** 지역을 되찾고 다음 칸으로 가는 중 (비전투 칸에 있을 때도) */ public boolean moving;
        /** 지금 싸우는 지역 번호 (0부터), 한 판에서 들르는 칸 수, 그 지역의 몇 번째 라운드. last = 지금이 마지막 지역 (되찾으면 완주) */
        public int idx, count, round, cycle, forkReality, plainRounds; /** 갈림길 지역에 들어갈 때 더 놓는 꿈조각 (0 = 지역이 넓지 않은 회차) */ public int entryPresence; public String front; public boolean last;
        public final List<RegionView> regions = new ArrayList<>();
        /** 지나온 다리로 이어지는 땅 두 곳씩 */
        public final List<int[]> bridges = new ArrayList<>();
        /** 갈림길의 길들, 이번 라운드에 지역 룰이 하는 일, 얻은 유산 {이름, 설명} */
        public final List<RoadView> roads = new ArrayList<>(); public String note = "", threat = "", end = "", rules = ""; /** 침식이 남은 지나온 지역마다 마지막 지역(end)에 더 나오는 침식Ⅱ */ public int leftover; public final List<String[]> legacies = new ArrayList<>();
        /** 이 땅이 있는 지역에 남은 침식 수 */
        public int left(int land) { for (RegionView r : regions) if (r.lands.contains(land)) return r.left; return 0; }
    }
    /** 길 하나: 양 끝 칸의 id, 지나온 길인지, 아직 갈 수 있는지 */
    public static final class RoadView { public String from, to; public boolean passed, open; }
    /** 지역 하나: cells = {행, 열} (LandView 와 같은 좌표) */
    public static final class RegionView { public String id, name; /** 비전투 칸의 종류 (빈 글 = 전투 지역), 지금 있는 칸, 한가운데 자리 {행, 열} */ public String stop = ""; public boolean here; public float[] mid; /** 갈림길 층 (0 = 시작) */ public int layer; /** 지난 지역에 침식이 하나도 없음, 지역에 있는 침식 수 */ public boolean open, front, calm; /** 거친 지역, 이제 갈 수 없는 지역, 설명 줄들 */ public boolean harsh, gone; public List<String> info = new ArrayList<>(); public int left; public final List<int[]> cells = new ArrayList<>(); public final List<Integer> lands = new ArrayList<>(); }
    private static RouteView route(Game g) {
        RouteView v = new RouteView(); Route k = g.route;
        v.idx = k.idx(); v.count = k.steps(); v.step = k.here().layer; v.moving = k.cleared && !k.atCenter(); v.round = k.roundIn(g.round); v.last = k.atCenter();
        v.rules = String.join("\n", g.ruleNotes); v.leftover = k.leftover; v.cycle = k.cycle; v.forkReality = k.forkReality; v.plainRounds = k.plainRounds; v.entryPresence = k.entryPresence; v.end = k.center.name; v.front = k.front().name;
        for (Route.Region r : k.all()) {
            RegionView w = new RegionView(); w.id = r.id; w.name = r.name; w.stop = r.stop; w.mid = r.mid(); w.layer = r.layer; w.here = r == k.here(); w.open = k.path.contains(r); w.front = r == k.front();
            for (LandDef d : r.lands) if (g.byId.containsKey(d.id)) w.left += g.byId.get(d.id).invaders();
            w.calm = w.open && r.battle() && w.left == 0 && (!w.front || k.cleared);
            w.cells.addAll(r.cells); for (LandDef d : r.lands) w.lands.add(d.id);
            w.harsh = k.trait(r).harsh(); w.gone = !w.open && !k.reach(k.here().id, r.id); w.info = k.info(r);
            v.regions.add(w);
        }
        v.note = k.cleared ? "" : g.trip.roundNote();
        List<String> more = new ArrayList<>(); // 다음 지역을 고르는 동안은 비움
        if (!k.cleared && k.trait(k.front()).threat.equals(Route.EXPLORE)) more.add("등장 때마다 침식Ⅰ 1개 더");
        if (!k.cleared && k.late(g.round)) more.add("오래 머물러 등장하는 땅마다 침식Ⅰ " + k.lateExtra + "개 더");
        else if (!k.cleared && k.lateExtra > 0 && k.roundIn(g.round) == k.lateFrom) more.add("다음 라운드부터 등장하는 땅마다 침식Ⅰ " + k.lateExtra + "개 더");
        v.threat = String.join("\n", more);
        for (String x : k.legacies) v.legacies.add(Route.legacy(x));
        v.bridges.addAll(k.bridges);
        for (Route.Road r : k.roads) {
            RoadView w = new RoadView(); w.from = r.from; w.to = r.to;
            int i = k.path.indexOf(k.byId(r.from)); w.passed = i >= 0 && i + 1 < k.path.size() && k.path.get(i + 1).id.equals(r.to);
            w.open = !w.passed && k.reach(k.here().id, r.from);
            v.roads.add(w);
        }
        return v;
    }
    public static final class SpiritView {
        public int idx; public String name;
        /** 고유 규칙 한 줄 ("[이름] 설명"), 없으면 "" */
        public String special = "";
        public int energy, income, plays, presenceOnIsland, discardCount;
        public String elements;
        /** 트랙 칸 글자("3", "3+불")와 공개된 마지막 칸 번호. 그래픽 트랙 표시용. */
        public List<String> energySlots = new ArrayList<>(), playsSlots = new ArrayList<>();
        public int energyRevealed, playsRevealed;
        public List<CardView> hand = new ArrayList<>(), played = new ArrayList<>(), discard = new ArrayList<>();
        public List<InnateView> innateViews = new ArrayList<>();
    }
    /** 선천 능력 하나: 단계별 원소 조건, 효과, 충족 여부, 부족한 원소. */
    public static final class InnateView {
        public String name; public boolean fast; public int levels;
        public List<String> req = new ArrayList<>(), effect = new ArrayList<>(), lack = new ArrayList<>();
    }

    public int round; public String phase;
    public int fear, fearCap, terrorEarned, terrorLevel, blightPool, blightCap;
    /** 황폐 카드가 병든 섬 면으로 뒤집혔는지, 그 카드 이름·설명 */
    public boolean blightFlipped; public String blightName = "";
    /** 아직 얻지 않은 공포 카드 수 */
    public int terrorLeft;
    public String ravageSlot, buildSlot, nextStage; public int deckLeft;
    /** 이 라운드까지 버티면 승리 (미친 다과회). 0 = 그런 규칙 없음 */
    public int holdRounds;
    /** 지금 승리 조건에서 남은 것 (예: 요새 1개) */
    public String winGoal = ""; public int winLeft; /** 혼란 단계가 올라도 승리 조건이 그대로인 곳 (토끼굴) */ public boolean goalFixed;
    /** 승리 사다리: 공포 단계 1~3 의 승리 목표 남은 개수, 그 단계가 되는 공포 카드 장수 */
    public int[] stageGoal = new int[3], stageAt = new int[3];
    /** 성지가 되는 존재 개수 */
    public int sacredAt = 3;
    public String forecast;
    /** 지금 그대로면 다가올 공격에서 생길 얼룩 수 (번짐 포함) */
    public int ravageBlights;
    public boolean over, won; public String result;
    public int current = -1;
    public List<LandView> lands = new ArrayList<>();
    public List<SpiritView> spirits = new ArrayList<>();

    static Snapshot of(Game g) {
        Snapshot s = new Snapshot();
        for (String[] gh : g.ghosts) {
            GhostView v = new GhostView(); v.terrain = gh[0]; v.row = Integer.parseInt(gh[1]); v.col = Integer.parseInt(gh[2]);
            s.ghosts.add(v);
        }
        if (g.route != null) for (Route.Region r : g.route.all()) if (!g.route.order.contains(r)) for (LandDef d : r.lands) s.ghosts.add(ghost(d.terrain, d.row, d.col));
        s.round = g.round; s.phase = g.phase;
        s.fear = g.fear; s.fearCap = g.fearCap; s.terrorEarned = g.terrorEarned; s.terrorLevel = g.terrorLevel(); s.terrorLeft = g.terrorDeck.size();
        s.blightPool = g.blightPool; s.blightCap = Math.max(g.blightCap, g.blightPool); s.blightFlipped = g.blightFlipped;
        if (g.blightCard != null && g.blightFlipped) s.blightName = g.blightCard.name;
        s.ravageSlot = GameText.slotText(g.ravageSlot); s.buildSlot = GameText.slotText(g.buildSlot);
        s.nextStage = g.nextStage(); s.deckLeft = g.invaderDeck.size(); s.holdRounds = g.holdRounds;
        s.winGoal = g.winGoalName(); s.winLeft = g.winGoalLeft(); s.goalFixed = g.goalFixed();
        for (int i = 0; i < 3; i++) s.stageGoal[i] = g.winGoalLeft(i + 1);
        s.fearScare = g.c("fear_scare"); s.stackLimit = g.rule("loss_buildings"); s.foeHp = g.hpArr(); s.sacredAt = g.c("sacred_at"); s.stageAt[1] = g.c("terror_level2_at"); s.stageAt[2] = g.c("terror_level3_at");
        if (g.route != null) s.route = route(g);
        s.forecast = g.forecast();
        s.over = g.over; s.won = g.won; s.result = g.result;
        s.current = g.current != null ? g.current.idx : -1;
        for (Land l : g.lands) {
            LandView v = new LandView();
            v.id = l.id; v.board = l.def.board; v.row = l.def.row; v.col = l.def.col; // 섬판 안에서의 위치 (섬판은 board 로 구분)
            v.name = l.def.name; v.terrain = l.def.terrain; v.coastal = l.def.coastal; v.grove = g.isGrove(l);
            v.adj = new int[l.adj.size()]; for (int i = 0; i < v.adj.length; i++) v.adj[i] = l.adj.get(i);
            v.explorers = l.explorers; v.towns = l.towns; v.forts = l.forts; v.natives = l.natives; v.blight = l.blight; v.defend = l.defend;
            v.wilds = l.wilds; v.disease = l.disease; v.strife = l.strife; v.beasts = l.beasts;
            v.presence = l.presence.clone();
            boolean rest = g.trip.aliceRests() && !g.phase.equals("slow"); // 이번 라운드는 앨리스가 쉼 (미친 다과회)
            v.ravageNext = !rest && g.hits(l);
            v.buildNext = !rest && g.grows(l); v.mark = g.trip.mark(l); v.reality = g.trip.reality(l); v.plain = g.trip.plain(l); v.spill = g.trip.spillText(l); v.past = g.frozen(l);
            v.fearHere = l.fearHere;
            v.skipBuild = l.skipBuild || l.disease > 0 || g.pre.buildFizzles(l); v.skipRavage = l.skipRavage;
            int[] ahead = v.ravageNext ? g.pre.ravageAhead(l) : null;
            if (ahead != null) { v.ravageHit = ahead[0]; v.ravageNatives = ahead[2]; v.ravageSpread = ahead[1] > 0 && l.blight > 0 && g.cascades(); }
            if (ahead != null && ahead[1] > 0) {
                s.ravageBlights += (v.ravageSpread ? 2 : 1) + (g.hitsTwice(l) ? 1 : 0);
                v.ravageDream = new int[l.presence.length];
                for (Spirit sp : g.spirits) if (l.presence[sp.idx] > 0) v.ravageDream[sp.idx] = g.relights(sp) && !g.relightTargets(l, sp).isEmpty() ? 2 : 1;
            }
            v.ravageSafe = l.skipRavage || l.invaders() == 0 || ahead != null && ahead[1] == 0;
            s.lands.add(v);
        }
        for (Spirit sp : g.spirits) {
            SpiritView v = new SpiritView();
            v.special = sp.def.specialName.isEmpty() ? "" : "[" + sp.def.specialName + "] " + (g.ver.smileShrinks ? sp.def.specialText : g.ver.newSpecials ? sp.def.chaseText : sp.def.oldSpecialText);
            v.idx = sp.idx; v.name = sp.def.name;
            v.energy = sp.energy; v.income = sp.income(); v.plays = sp.plays();
            int on = 0; for (Land l : g.lands) on += l.presence[sp.idx];
            v.presenceOnIsland = on; v.discardCount = sp.discard.size();
            for (TrackSlot t : sp.def.energyTrack) v.energySlots.add(t.toString());
            for (TrackSlot t : sp.def.playsTrack) v.playsSlots.add(t.toString());
            v.energyRevealed = sp.energyRevealed; v.playsRevealed = sp.playsRevealed;
            v.elements = Data.elemText(sp.elems);
            for (CardDef c : sp.hand) {
                Map<String, Integer> with = new LinkedHashMap<>(sp.elems);
                for (Map.Entry<String, Integer> e : c.elements.entrySet()) with.merge(e.getKey(), e.getValue(), Integer::sum);
                CardView cv = card(c, with); cv.innatesIf = new ArrayList<>();
                for (InnateDef in : sp.def.innates) cv.innatesIf.add(innate(in, with));
                v.hand.add(cv);
            }
            for (CardDef c : sp.played) v.played.add(card(c, sp.elems));
            for (InnateDef in : sp.def.innates) v.innateViews.add(innate(in, sp.elems));
            for (CardDef c : sp.discard) v.discard.add(card(c));
            s.spirits.add(v);
        }
        return s;
    }
    private static GhostView ghost(String terrain, int row, int col) { GhostView v = new GhostView(); v.terrain = terrain; v.row = row; v.col = col; return v; }
    private static InnateView innate(InnateDef in, Map<String, Integer> have) {
        InnateView v = new InnateView(); v.name = in.name; v.fast = in.fast;
        for (int i = 0; i < in.req.size(); i++) {
            v.req.add(Data.elemText(in.req.get(i))); v.effect.add(in.text.get(i)); v.lack.add(lack(in.req.get(i), have));
            if (v.levels == i && v.lack.get(i).isEmpty()) v.levels++;
        }
        return v;
    }
    /** 모자란 원소 ("체스1 버섯1"). 다 채웠으면 "" */
    private static String lack(Map<String, Integer> req, Map<String, Integer> have) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : req.entrySet()) { int n = e.getValue() - have.getOrDefault(e.getKey(), 0); if (n > 0) out.add(e.getKey() + n); }
        return String.join(" ", out);
    }
    /** have: 이 카드를 낸 뒤의 원소 합계. ★ 조건을 채웠는지까지 적는다 */
    static CardView card(CardDef c, Map<String, Integer> have) {
        CardView v = card(c);
        for (String[] bn : c.bonuses) if (v.condLack.size() < v.conds.size()) v.condLack.add(bn[0].equals("동료") ? null : lack(Data.elements(bn[0]), have));
        return v;
    }
    static CardView card(CardDef c) {
        CardView v = new CardView();
        v.id = c.id; v.name = c.name; v.text = c.text; v.cost = c.cost; v.fast = c.fast;
        v.elements = Data.elemText(c.elements); v.brief = GameText.briefText(c.effect);
        if (c.sacred != null) { // 성지 보너스는 카드 글과 요약 맨 아래 한 줄
            v.text += "\n거점에 쓰면: " + GameText.effectText(c.sacred) + " 추가";
            v.brief += "\n거점: " + GameText.briefText(c.sacred).replace("\n", ", ");
        }
        if (c.target.equals("spirit")) { v.range = "수호자 대상"; v.target = "수호자"; v.targetLong = "수호자 1명 (자신 또는 동료)"; }
        else {
            v.range = "범위 " + c.range + (c.source.equals("sacred") ? " (거점)" : "");
            v.target = GameText.targetShort(c.target); v.targetLong = GameText.targetText(c.target);
        }
        if (c.bonusText != null) v.conds.add(c.bonusText);
        else for (String[] bn : c.bonuses)
            v.conds.add((bn[0].equals("동료") ? "동료 대상" : bn[0].replace(",", " ")) + (bn[2].equals("replace") ? ": 대신 " : ": ") + GameText.briefText(bn[1]).replace("\n", ", "));
        return v;
    }
}
