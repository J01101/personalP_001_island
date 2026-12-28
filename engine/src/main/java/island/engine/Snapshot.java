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
        /** 길 고르기의 지역 룰 표시: "버섯 ×2", "다음 버섯", "밟을 땅" (없으면 빈 글) */
        public String mark = "";
        /** 길 고르기의 지나온 지역: 침식이 남아 있어도 움직이지 않음 */
        public boolean past;
        /** 다가올 공격에 얼룩이 안 생김 (공격이 막혔거나, 침식이 없거나, 방어 뺀 피해가 얼룩 기준보다 작음) */
        public boolean ravageSafe;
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
        /** 추가 조건 (원소 강화 등) 한 줄씩. 없으면 빈 목록 */
        public List<String> conds = new ArrayList<>();
        /** 이 카드로 바뀌기 전의 카드 (강화, 대표 카드 바꾸기를 고를 때만) */
        public CardView was;
    }
    /** 캠페인: 판 밖의 나머지 지도 (흐리게 그림). 좌표는 LandView 와 같은 지도판 1 기준 */
    public static final class GhostView { public String terrain; public int row, col; /** 회차에서 이미 되찾은 지역의 이름 (아니면 null) */ public String kept; }
    public final List<GhostView> ghosts = new ArrayList<>();
    /** 라운드 결과 ("키=값;...") - 결과 창이 뜰 때만, 아니면 null */
    public String roundSummary;
    /** 한 라운드에 한 땅 공포가 이만큼이면 겁먹음 (0 = 규칙 없음) */
    public int fearScare;
    /** 한 땅에 침식Ⅱ·Ⅲ이 이만큼이면 패배 (0 = 규칙 없음) */
    public int stackLimit;
    /** 침식Ⅰ·Ⅱ·Ⅲ 의 지금 체력 (지역·제약·변주로 늘어난 값 포함) */
    public int[] foeHp;
    /** 회차 시험판: 이 지역의 라운드 수 (0 = 회차가 아닌 판), 지금 끝나면 얼룩이 생길 땅 수, 일찍 되찾으면 라운드마다 치우는 얼룩, 지금 끝나면 다음 지역으로 넘어갈 침식Ⅱ·Ⅲ 수 (마지막 지역이면 -1) */
    public int runRounds, runUncleared, runHeal, runCross;
    /** 거울 호수: 열린 지역과 지금 지역 (아닌 판은 null) */
    public LakeView lake;
    public static final class LakeView {
        /** 지금 지역 번호 (0부터), 지역 수, 그 지역의 몇 번째 라운드 / 라운드 수 */
        public int idx, count, round, rounds; public String front;
        public final List<RegionView> regions = new ArrayList<>();
        /** 토끼굴이 열리면 다리로 이어지는 땅 두 곳씩 */
        public final List<int[]> bridges = new ArrayList<>();
        /** 길 고르기 시험판이면 갈림길의 길들 (거울 호수면 null), 이번 라운드에 지역 룰이 하는 일, 얻은 유산 {이름, 설명} */
        public List<RoadView> roads; public String note = "", threat = "", end = ""; /** 침식이 남은 지나온 지역마다 마지막 지역(end)에 더 나오는 침식Ⅱ */ public int leftover; public final List<String[]> legacies = new ArrayList<>();
        /** 이 땅이 있는 지역에 남은 침식 수 */
        public int left(int land) { for (RegionView r : regions) if (r.lands.contains(land)) return r.left; return 0; }
    }
    /** 길 하나: 다리 끝 두 칸 {행, 열}, 길 위의 장소, 지나온 길인지, 아직 갈 수 있는지 */
    public static final class RoadView { public int[] a, b; public String place; public boolean passed, open; }
    /** 지역 하나: cells = {행, 열} (LandView 와 같은 좌표) */
    public static final class RegionView { public String id, name; /** 지난 지역에 침식이 하나도 없음, 지역에 있는 침식 수 */ public boolean open, front, calm; /** 길 고르기: 거친 지역, 이제 갈 수 없는 지역, 설명 줄들 */ public boolean harsh, gone; public List<String> info = new ArrayList<>(); public int left; public final List<int[]> cells = new ArrayList<>(); public final List<Integer> lands = new ArrayList<>(); }
    /** 라운드 제한이 없는 회차의 runRounds */
    static final int NO_LIMIT = 9999;
    private static LakeView lake(Game g) {
        LakeView v = new LakeView(); Lake k = g.lake;
        v.idx = k.idx(); v.count = k.steps(); v.round = k.route != null ? k.roundIn(g.round) : Math.min(k.regionRounds(), k.roundIn(g.round)); // 다음 지역을 고르는 동안은 라운드가 하나 넘어가 있다
        v.rounds = k.route != null ? 0 : k.regionRounds(); v.leftover = k.leftover; v.end = k.center.name; v.front = k.front().name;
        for (Lake.Region r : k.all()) {
            RegionView w = new RegionView(); w.id = r.id; w.name = r.name; w.open = k.order.contains(r); w.front = r == k.front();
            for (LandDef d : r.lands) if (g.byId.containsKey(d.id)) w.left += g.byId.get(d.id).invaders();
            w.calm = w.open && w.left == 0 && (!w.front || k.cleared);
            for (LandDef d : r.lands) { w.cells.add(new int[]{d.row, d.col}); w.lands.add(d.id); }
            if (k.route != null) { w.harsh = k.route.trait(r).harsh(); w.gone = !w.open && !k.route.reach(k.front().id, r.id); w.info = k.route.info(r); }
            v.regions.add(w);
        }
        if (k.route != null) roads(g, k, v); else if (k.atCenter()) v.bridges.addAll(k.bridges);
        return v;
    }
    private static void roads(Game g, Lake k, LakeView v) {
        v.roads = new ArrayList<>(); v.note = k.cleared ? "" : g.roundNote();
        List<String> more = new ArrayList<>(); // 다음 지역을 고르는 동안은 비움
        if (!k.cleared && k.route.trait(k.front()).threat.equals(Route.EXPLORE)) more.add("등장 때마다 침식Ⅰ 1개 더");
        if (!k.cleared && k.late(g.round)) more.add("오래 머물러 등장하는 땅마다 침식Ⅰ " + k.lateExtra + "개 더");
        else if (!k.cleared && k.lateExtra > 0 && k.roundIn(g.round) == k.lateFrom) more.add("다음 라운드부터 등장하는 땅마다 침식Ⅰ " + k.lateExtra + "개 더");
        v.threat = String.join("\n", more);
        for (String x : k.route.legacies) v.legacies.add(Route.legacy(x));
        for (Route.Road r : k.route.roads) {
            RoadView w = new RoadView(); w.a = cell(k, r.a); w.b = cell(k, r.b); w.place = Route.placeName(r.place);
            int i = k.order.indexOf(k.byId(r.from)); w.passed = i >= 0 && i + 1 < k.order.size() && k.order.get(i + 1).id.equals(r.to);
            w.open = !w.passed && k.route.reach(k.front().id, r.from);
            if (w.passed) v.bridges.add(new int[]{r.a, r.b});
            v.roads.add(w);
        }
    }
    private static int[] cell(Lake k, int land) { for (LandDef d : k.regionOf(land).lands) if (d.id == land) return new int[]{d.row, d.col}; return null; }
    private static String mark(Game g, Land l) {
        Route r = g.lake == null ? null : g.lake.route; if (r == null) return "";
        if (l.id == r.mushroom || l.id == r.spore) return "버섯 ×2";
        return l.id == r.mushroomNext ? "다음 버섯" : l == g.stompTarget() ? "밟을 땅" : "";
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
    public String winGoal = ""; public int winLeft;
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
            if (gh.length > 3) v.kept = gh[3];
            s.ghosts.add(v);
        }
        if (g.lake != null) {
            for (Lake.Region r : g.lake.all()) if (!g.lake.order.contains(r)) for (LandDef d : r.lands) s.ghosts.add(ghost(d.terrain, d.row, d.col));
            for (int[] w : g.lake.water) s.ghosts.add(ghost(Campaign.LAKE, w[0], w[1]));
        }
        s.round = g.round; s.phase = g.phase; s.roundSummary = g.summaryData;
        s.fear = g.fear; s.fearCap = g.fearCap; s.terrorEarned = g.terrorEarned; s.terrorLevel = g.terrorLevel(); s.terrorLeft = g.terrorDeck.size();
        s.blightPool = g.blightPool; s.blightCap = Math.max(g.blightCap, g.blightPool); s.blightFlipped = g.blightFlipped;
        if (g.blightCard != null && g.blightFlipped) s.blightName = g.blightCard.name;
        s.ravageSlot = Game.slotText(g.ravageSlot); s.buildSlot = Game.slotText(g.buildSlot);
        s.nextStage = g.nextStage(); s.deckLeft = g.invaderDeck.size(); s.holdRounds = g.holdRounds;
        s.winGoal = g.winGoalName(); s.winLeft = g.winGoalLeft();
        for (int i = 0; i < 3; i++) s.stageGoal[i] = g.winGoalLeft(i + 1);
        s.fearScare = g.c("fear_scare"); s.stackLimit = g.rule("loss_buildings"); s.foeHp = g.hpArr(); s.sacredAt = g.c("sacred_at"); s.stageAt[1] = g.c("terror_level2_at"); s.stageAt[2] = g.c("terror_level3_at");
        if (g.lake != null) { s.lake = lake(g); s.runRounds = g.lake.route != null ? NO_LIMIT : g.lake.start + g.lake.regionRounds() - 1; s.runUncleared = g.unclearedLands(); s.runCross = g.lastRegion() ? -1 : g.winGoalLeft(1); }
        else if (g.run != null) { s.runRounds = g.run.region().rounds; s.runUncleared = g.unclearedLands(); s.runHeal = g.run.earlyHeal; s.runCross = g.run.lastRegion() ? -1 : g.winGoalLeft(2); }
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
            boolean rest = g.aliceRests() && !g.phase.equals("slow"); // 이번 라운드는 앨리스가 쉼 (미친 다과회)
            v.ravageNext = !rest && g.ravageSlot != null && g.matchesCard(l, g.ravageSlot);
            v.buildNext = !rest && g.buildSlot != null && g.matchesCard(l, g.buildSlot); v.mark = mark(g, l); v.past = g.frozen(l);
            v.fearHere = l.fearHere;
            v.skipBuild = l.skipBuild || l.disease > 0 || g.buildFizzles(l); v.skipRavage = l.skipRavage;
            int[] ahead = v.ravageNext ? g.ravageAhead(l) : null;
            if (ahead != null) { v.ravageHit = ahead[0]; v.ravageNatives = ahead[2]; v.ravageSpread = ahead[1] > 0 && l.blight > 0 && g.cascades(); }
            if (ahead != null && ahead[1] > 0) {
                s.ravageBlights += v.ravageSpread ? 2 : 1;
                v.ravageDream = new int[l.presence.length];
                for (Spirit sp : g.spirits) if (l.presence[sp.idx] > 0) v.ravageDream[sp.idx] = g.special(sp, "relight") && !g.relightTargets(l, sp).isEmpty() ? 2 : 1;
            }
            v.ravageSafe = l.skipRavage || l.invaders() == 0 || ahead != null && ahead[1] == 0;
            s.lands.add(v);
        }
        for (Spirit sp : g.spirits) {
            SpiritView v = new SpiritView();
            v.special = sp.def.specialName.isEmpty() ? "" : "[" + sp.def.specialName + "] " + sp.def.specialText;
            v.idx = sp.idx; v.name = sp.def.name;
            v.energy = sp.energy; v.income = sp.income(); v.plays = sp.plays();
            int on = 0; for (Land l : g.lands) on += l.presence[sp.idx];
            v.presenceOnIsland = on; v.discardCount = sp.discard.size();
            for (TrackSlot t : sp.def.energyTrack) v.energySlots.add(t.toString());
            for (TrackSlot t : sp.def.playsTrack) v.playsSlots.add(t.toString());
            v.energyRevealed = sp.energyRevealed; v.playsRevealed = sp.playsRevealed;
            v.elements = Data.elemText(sp.elems);
            for (CardDef c : sp.hand) v.hand.add(card(c));
            for (CardDef c : sp.played) v.played.add(card(c));
            for (InnateDef in : sp.def.innates) {
                InnateView iv = new InnateView();
                iv.name = in.name; iv.fast = in.fast; iv.levels = g.innateLevels(sp, in);
                for (int i = 0; i < in.req.size(); i++) {
                    iv.req.add(Data.elemText(in.req.get(i))); iv.effect.add(in.text.get(i));
                    List<String> lack = new ArrayList<>();
                    for (Map.Entry<String, Integer> e : in.req.get(i).entrySet()) { int have = sp.elems.getOrDefault(e.getKey(), 0); if (have < e.getValue()) lack.add(e.getKey() + (e.getValue() - have)); }
                    iv.lack.add(String.join(" ", lack));
                }
                v.innateViews.add(iv);
            }
            for (CardDef c : sp.discard) v.discard.add(card(c));
            s.spirits.add(v);
        }
        return s;
    }
    private static GhostView ghost(String terrain, int row, int col) { GhostView v = new GhostView(); v.terrain = terrain; v.row = row; v.col = col; return v; }
    static CardView card(CardDef c) {
        CardView v = new CardView();
        v.id = c.id; v.name = c.name; v.text = c.text; v.cost = c.cost; v.fast = c.fast;
        v.elements = Data.elemText(c.elements); v.brief = Game.briefText(c.effect);
        if (c.sacred != null) { // 성지 보너스는 카드 글과 요약 맨 아래 한 줄
            v.text += "\n거점에 쓰면: " + Game.effectText(c.sacred) + " 추가";
            v.brief += "\n거점: " + Game.briefText(c.sacred).replace("\n", ", ");
        }
        if (c.target.equals("spirit")) { v.range = "수호자 대상"; v.target = "수호자"; v.targetLong = "수호자 1명 (자신 또는 동료)"; }
        else {
            v.range = "범위 " + c.range + (c.source.equals("sacred") ? " (거점)" : "");
            v.target = Game.targetShort(c.target); v.targetLong = Game.targetText(c.target);
        }
        if (c.bonusText != null) v.conds.add(c.bonusText);
        else for (String[] bn : c.bonuses)
            v.conds.add((bn[0].equals("동료") ? "동료 대상" : bn[0].replace(",", " ")) + (bn[2].equals("replace") ? ": 대신 " : ": ") + Game.briefText(bn[1]).replace("\n", ", "));
        return v;
    }
}
