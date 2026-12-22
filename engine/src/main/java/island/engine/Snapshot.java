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
        /** 이번 라운드에 피해를 받고 살아남은 침략자 수 (정찰대, 마을, 요새) */
        public int[] hurt = new int[3];
        public boolean ravageNext, buildNext, skipBuild, skipRavage;
        /** 이번 약탈이 방어로 다 막힘 (피해 - 방어 < 황폐 기준) */
        public boolean ravageSafe;
        public String detail;
    }
    public static final class CardView {
        public String id, name, text, elements; public int cost; public boolean fast; public String desc;
        /** 손패용 짧은 효과 요약 (한 줄에 하나) */
        public String brief = "";
        /** 범위 ("범위 1", "범위 0 (성지)", "정령") · 대상 짧게 ("침략자 땅") · 길게 */
        public String range = "", target = "", targetLong = "";
        /** 추가 조건 (원소 강화 등) 한 줄씩. 없으면 빈 목록 */
        public List<String> conds = new ArrayList<>();
    }
    /** 캠페인: 판 밖의 나머지 지도 (흐리게 그림). 좌표는 LandView 와 같은 지도판 1 기준 */
    public static final class GhostView { public String name, terrain; public int row, col; public boolean reclaimed; }
    public final List<GhostView> ghosts = new ArrayList<>();
    /** 라운드 결과 ("키=값;...") - 결과 창이 뜰 때만, 아니면 null */
    public String roundSummary;
    /** 한 라운드에 한 땅 공포가 이만큼이면 겁먹음 (0 = 규칙 없음) */
    public int fearScare;
    public static final class SpiritView {
        public int idx; public String name, desc;
        /** 고유 규칙 한 줄 ("[이름] 설명"), 없으면 "" */
        public String special = "";
        public int energy, income, plays, presenceOnIsland, discardCount;
        public String energyTrack, playsTrack, elements;
        /** 트랙 칸 글자("3", "3+불")와 공개된 마지막 칸 번호. 그래픽 트랙 표시용. */
        public List<String> energySlots = new ArrayList<>(), playsSlots = new ArrayList<>();
        public int energyRevealed, playsRevealed;
        public List<CardView> hand = new ArrayList<>(), played = new ArrayList<>(), discard = new ArrayList<>();
        public List<String> innates = new ArrayList<>();
        public List<InnateView> innateViews = new ArrayList<>();
        public List<String> discardNames = new ArrayList<>();
    }
    /** 선천 능력 하나: 단계별 원소 조건, 효과, 충족 여부, 부족한 원소. */
    public static final class InnateView {
        public String name, target; public int range; public boolean fast; public int levels;
        public List<String> req = new ArrayList<>(), effect = new ArrayList<>(), lack = new ArrayList<>();
    }

    public int round; public String phase;
    public int fear, fearCap, terrorEarned, terrorLevel, blightPool, blightCap;
    /** 황폐 카드가 병든 섬 면으로 뒤집혔는지, 그 카드 이름·설명 */
    public boolean blightFlipped; public String blightName = "", blightText = "";
    /** 아직 얻지 않은 공포 카드 수 */
    public int terrorLeft;
    public String ravageSlot, buildSlot, nextStage; public int deckLeft;
    /** 지금 승리 조건에서 남은 것 (예: 요새 1개) */
    public String winGoal = ""; public int winLeft;
    /** 승리 사다리: 공포 단계 1~3 의 승리 목표 남은 개수, 그 단계가 되는 공포 카드 장수 */
    public int[] stageGoal = new int[3], stageAt = new int[3];
    /** 성지가 되는 존재 개수 */
    public int sacredAt = 3;
    public String winStages, winText, difficulty, adversary, scenario, forecast;
    public boolean over, won; public String result;
    public int current = -1;
    public List<LandView> lands = new ArrayList<>();
    public List<SpiritView> spirits = new ArrayList<>();

    static Snapshot of(Game g) {
        Snapshot s = new Snapshot();
        for (String[] gh : g.ghosts) {
            GhostView v = new GhostView(); v.name = gh[0]; v.terrain = gh[1]; v.row = Integer.parseInt(gh[2]); v.col = Integer.parseInt(gh[3]); v.reclaimed = "1".equals(gh[4]);
            s.ghosts.add(v);
        }
        s.round = g.round; s.phase = g.phase; s.roundSummary = g.summaryData;
        s.fear = g.fear; s.fearCap = g.fearCap; s.terrorEarned = g.terrorEarned; s.terrorLevel = g.terrorLevel(); s.terrorLeft = g.terrorDeck.size();
        s.blightPool = g.blightPool; s.blightCap = Math.max(g.blightCap, g.blightPool); s.blightFlipped = g.blightFlipped;
        if (g.blightCard != null && g.blightFlipped) { s.blightName = g.blightCard.name; s.blightText = g.blightCard.text; }
        s.ravageSlot = Game.slotText(g.ravageSlot); s.buildSlot = Game.slotText(g.buildSlot);
        s.nextStage = g.nextStage(); s.deckLeft = g.invaderDeck.size();
        s.winGoal = g.winGoalName(); s.winLeft = g.winGoalLeft();
        for (int i = 0; i < 3; i++) s.stageGoal[i] = g.winGoalLeft(i + 1);
        s.fearScare = g.c("fear_scare"); s.sacredAt = g.c("sacred_at"); s.stageAt[1] = g.c("terror_level2_at"); s.stageAt[2] = g.c("terror_level3_at");
        s.winText = g.winText(); s.winStages = Tips.stages(g); s.difficulty = g.difficultyName;
        s.adversary = g.adversary != null ? g.adversary.name + " " + g.adversaryLevel + "단계" : "없음";
        s.scenario = g.scenarioDef != null ? g.scenarioDef.name : "없음";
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
            l.trimHurt(); for (int i = 0; i < 3; i++) v.hurt[i] = l.hurt.get(i).size();
            v.ravageNext = g.ravageSlot != null && g.matchesCard(l, g.ravageSlot);
            v.buildNext = g.buildSlot != null && g.matchesCard(l, g.buildSlot);
            v.fearHere = l.fearHere;
            v.skipBuild = l.skipBuild || l.disease > 0 || g.buildFizzles(l); v.skipRavage = l.skipRavage;
            v.ravageSafe = l.skipRavage || l.invaders() == 0 || g.ravageDamage(l, 0) - g.guard(l) < g.c("blight_damage");
            v.detail = g.landLine(l).replace("\n      ", "\n");
            s.lands.add(v);
        }
        for (Spirit sp : g.spirits) {
            SpiritView v = new SpiritView();
            v.special = sp.def.specialName.isEmpty() ? "" : "[" + sp.def.specialName + "] " + sp.def.specialText;
            v.idx = sp.idx; v.name = sp.def.name; v.desc = sp.def.desc + (sp.def.specialName.isEmpty() ? "" : "\n고유 규칙 [" + sp.def.specialName + "] " + sp.def.specialText);
            v.energy = sp.energy; v.income = sp.income(); v.plays = sp.plays();
            int on = 0; for (Land l : g.lands) on += l.presence[sp.idx];
            v.presenceOnIsland = on; v.discardCount = sp.discard.size();
            v.energyTrack = Game.trackText(sp.def.energyTrack, sp.energyRevealed);
            v.playsTrack = Game.trackText(sp.def.playsTrack, sp.playsRevealed);
            for (TrackSlot t : sp.def.energyTrack) v.energySlots.add(t.toString());
            for (TrackSlot t : sp.def.playsTrack) v.playsSlots.add(t.toString());
            v.energyRevealed = sp.energyRevealed; v.playsRevealed = sp.playsRevealed;
            v.elements = Data.elemText(sp.elems);
            for (CardDef c : sp.hand) v.hand.add(card(c));
            for (CardDef c : sp.played) v.played.add(card(c));
            for (InnateDef in : sp.def.innates) {
                v.innates.add(g.innateDetail(sp, in, ""));
                InnateView iv = new InnateView();
                iv.name = in.name; iv.target = Game.targetText(in.target); iv.range = in.range; iv.fast = in.fast; iv.levels = g.innateLevels(sp, in);
                for (int i = 0; i < in.req.size(); i++) {
                    iv.req.add(Data.elemText(in.req.get(i))); iv.effect.add(in.text.get(i));
                    List<String> lack = new ArrayList<>();
                    for (Map.Entry<String, Integer> e : in.req.get(i).entrySet()) { int have = sp.elems.getOrDefault(e.getKey(), 0); if (have < e.getValue()) lack.add(e.getKey() + (e.getValue() - have)); }
                    iv.lack.add(String.join(" ", lack));
                }
                v.innateViews.add(iv);
            }
            for (CardDef c : sp.discard) { v.discardNames.add(c.name); v.discard.add(card(c)); }
            s.spirits.add(v);
        }
        return s;
    }
    static CardView card(CardDef c) {
        CardView v = new CardView();
        v.id = c.id; v.name = c.name; v.text = c.text; v.cost = c.cost; v.fast = c.fast;
        v.elements = Data.elemText(c.elements); v.desc = c.describe(); v.brief = Game.briefText(c.effect);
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
