package island.engine;

import java.util.*;

/**
 * 길 고르기의 진행: 지역을 열고 넘어가기, 지역 룰(두 번 오는 공격, 크로켓, 짓밟기, 현실화), 비전투 칸, 유산, 거래.
 * 지도와 갈림길의 자료는 Route, 모든 모드가 함께 쓰는 라운드 진행은 Game 에 있다.
 */
final class RoutePlay {
    private final Game game;
    RoutePlay(Game game) { this.game = game; }

    void trimAdj(Land l) { l.adj.clear(); for (int a : l.def.adj) if (game.byId.containsKey(a)) l.adj.add(a); }
    void routeSetup(List<TerrorDef> terrors, List<StageDef> stages) {
        game.blightCap = game.blightPool = game.route.limit; game.curStage = game.route.stages[0];
        game.routeTerrors = terrors; game.refillTerror();
        game.invaderDeck.clear(); game.deckStage.clear();
        for (int k = 0; k < game.route.stages.length; k++) { // 층마다 (그 층이 비전투 칸이면 버려짐). 되찾을 때까지 이어지므로 넉넉히. 모자라면 다시 섞어 이어 쓴다
            StageDef sd = null; for (StageDef x : stages) if (x.stage == game.route.stages[k]) sd = x;
            List<String> pool = new ArrayList<>();
            for (int i = 0; i < Route.DECK; i++) {
                if (pool.isEmpty()) { pool.addAll(sd.cards); Collections.shuffle(pool, game.rnd); }
                game.invaderDeck.add(pool.remove(0)); game.deckStage.add(sd.stage); game.route.deckOf.add(k);
            }
        }
        game.ruleNotes.add("갈림길에서 다음 칸을 골라 " + game.route.center.name + "까지 가요. 고른 길에 따라 전투 수가 달라요");
        if (game.route.forkReality > 0) game.ruleNotes.add(game.route.cycle + "회차: 앨리스가 갈림길 지역에서도 " + game.route.forkReality + "라운드마다 현실화를 써요");
        if (game.route.entryPresence > 0) game.ruleNotes.add(game.route.cycle + "회차: 전투 지역이 넓어요. 대신 갈림길 지역에 들어갈 때 꿈조각을 " + game.route.entryPresence + "개 더 놓아요");
        if (game.route.plainRounds > 0) game.ruleNotes.add(game.route.cycle + "회차: 새 지역마다 " + game.route.plainText());
        game.ruleNotes.add("전투 지역을 되찾으면 보상을 받고, 룰이 있던 지역은 유산도 줘요");
        if (game.route.holds > 0) game.ruleNotes.add("성장 대신 공격 1곳을 막을 수 있어요. 지역마다 " + game.route.holds + "번");
        if (game.route.lateExtra > 0) game.ruleNotes.add("한 지역에 " + game.route.lateFrom + "라운드 넘게 머물면 등장하는 땅마다 침식Ⅰ " + game.route.lateExtra + "개 더");
        if (game.route.leftover > 0) game.ruleNotes.add("지나온 지역에 침식이 남아 있으면 지역마다 " + game.route.center.name + "에 침식Ⅱ " + game.route.leftover + "개 더");
        game.ruleNotes.add("침식은 지나온 지역으로 옮길 수 없어요");
        game.ruleNotes.add("얼룩이 " + game.route.limit + "칸을 넘으면 끝나요");
        game.ruleNotes.add("지도의 칸을 누르면 룰과 보상이 보여요");
    }
    /** 지금 지역을 이번 라운드에 되찾았는지. 되찾으면 앨리스의 남은 차례를 건너뛰고 다음 지역으로 간다 */
    boolean regionDone() {
        if (game.route == null || game.over || game.route.atCenter()) return false;
        if (!game.route.cleared && game.winGoalLeft() == 0) { game.route.cleared = true; String t = GameText.j(game.route.front().name, "을") + " 되찾았어요!"; game.io.println("\n** " + t); game.phaseFx(false, t, ""); }
        return game.route.cleared;
    }
    /** 되찾은 뒤에도 쓸 데가 있는 능력이 남았는지: 지나온 지역에 침식이 남았거나, 얼룩을 치우거나 에너지를 주는 카드 */
    boolean worthUsing(List<Object> pending) {
        if (pending.isEmpty()) return false;
        boolean blight = false; for (Land l : game.lands) { if (l.invaders() > 0) return true; blight |= l.blight > 0; }
        for (Object o : pending) if (o instanceof CardDef) { String e = ((CardDef) o).effect; if (blight && e.contains("remove_blight") || e.contains("energy:")) return true; }
        return false;
    }
    /** 다음 지역의 땅을 지도에 놓고 전선을 옮긴다. exit·enter = 다리로 이을 지난 지역의 땅과 새 지역의 땅 */
    private void openRegion(Route.Region to, int exit, int enter) {
        int hp = to.hp - game.route.front().hp; // 깊은 지역일수록 단단한 침식
        if (hp != 0) { game.cfg.put("town_hp", game.c("town_hp") + hp); game.cfg.put("fort_hp", game.c("fort_hp") + hp); }
        game.route.order.add(to); game.route.held = 0; game.route.start = game.round; game.route.cleared = false;
        for (int i = 0; i < game.route.deckOf.size(); ) if (game.route.deckOf.get(i) < to.layer) { game.route.deckOf.remove(i); game.invaderDeck.remove(i); game.deckStage.remove(i); } else i++; // 일찍 되찾은 지역의 남은 카드는 버림
        for (Land l : game.lands) l.def.coastal = false; // 현실은 새 지역으로만 들어온다
        int board = 100 + game.route.idx(); List<Land> fresh = new ArrayList<>();
        for (LandDef d : to.lands) { d.board = board; Land l = new Land(d, game.spirits.size()); l.row = d.row; l.col = d.col; game.lands.add(l); game.byId.put(l.id, l); fresh.add(l); }
        game.byId.get(exit).def.adj.add(enter); game.byId.get(enter).def.adj.add(exit); game.route.bridges.add(new int[] {exit, enter});
        for (Land l : game.lands) trimAdj(l);
        game.randomizeStart(board);
        for (Land l : fresh) { l.def.board = 1; if (l.def.coastal) l.explorers += game.route.entryExplorer + to.entry + dealOp("enemy"); }
        pickPlain(enter);
    }
    /** 꿈조각을 놓을 수 없는 평범해진 땅인지 (3회차) */
    boolean plain(Land l) { return game.route != null && l.id == game.route.plain && l.invaders() > 0; }
    /** 3회차: 새 지역의 땅 하나가 평범해진다. 침식Ⅱ·Ⅲ이 있고 꿈조각이 없는 땅 중에서. enter = 수호자가 들어서는 땅 (-1 = 시작 지역) */
    void pickPlain(int enter) {
        game.route.plain = -1; if (game.route.plainRounds <= 0) return;
        List<Land> can = new ArrayList<>();
        for (Land l : game.lands) { int dreams = 0; for (int x : l.presence) dreams += x; if (!game.frozen(l) && dreams == 0 && l.id != enter && l.towns + l.forts > 0) can.add(l); }
        if (can.isEmpty()) return;
        Land l = can.get(game.rnd.nextInt(can.size())); game.route.plain = l.id;
        game.io.println("· 평범해진 땅: " + l.def.name + ". " + game.route.plainRounds + "라운드 동안, 침식을 다 없애기 전에는 꿈조각을 놓을 수 없어요");
        if (enter < 0) game.io.tip("plain", "평범해진 땅이란?", Tips.PLAIN);
    }
    /** 지금 지역의 룰이 rule 인지 */
    boolean inRule(String rule) { return game.route != null && game.route.trait(game.route.front()).rule.equals(rule); }
    /** 이번 라운드 앨리스가 쉬는지 / 두 번 오는지 (다과회) */
    boolean aliceRests() { return game.route != null && (game.route.stopped || inRule(Route.TEA) && game.route.roundIn(game.round) % 2 == 1); }
    boolean aliceTwice() { return inRule(Route.TEA) && !game.route.stopped && game.route.roundIn(game.round) % 2 == 0; }
    /** 이번 라운드에 지역 룰이 하는 일 한 줄 (없으면 빈 글) */
    String roundNote() {
        if (game.route == null) return "";
        if (game.route.stopped) return "시간이 멈췄어요. 이번 라운드는 앨리스가 쉬어요";
        String t = placeNote(), r = realityNote(); return r.isEmpty() ? t : t.isEmpty() ? r : r + "\n" + t;
    }
    /** 이번 라운드에 지역 룰이 하는 일 */
    private String placeNote() {
        if (aliceRests()) return "앨리스가 쉬는 라운드. 다음 라운드에 두 번 와요";
        if (aliceTwice()) return "앨리스가 두 번 와요. 공격 " + GameText.slotText(game.ravageSlot) + ", 이어서 공격 " + GameText.slotText(game.buildSlot);
        if (inRule(Route.MUSHROOM) && game.byId.containsKey(game.route.mushroom)) return "거대 버섯: " + game.byId.get(game.route.mushroom).def.name + ", 다음은 " + game.byId.get(game.route.mushroomNext).def.name;
        if (crowdedHouse()) return crowdNote();
        if (stomps()) { Land f = stompTarget(); return f == null ? "주민이 없어 앨리스가 밟지 않아요" : "라운드 끝에 앨리스가 밟을 땅: " + f.def.name; }
        return inRule(Route.CROQUET) ? "밀린 침식이 굴러가 부딪히면 둘 다 피해 1" : "";
    }
    /** 룰에 따라 쉬거나 두 번 오는 앨리스의 차례 */
    void aliceTurn() {
        if (aliceRests()) {
            game.phase = "invader"; game.current = null; String t = game.route.stopped ? "시간이 멈췄어요" : "앨리스가 쉬어요";
            game.io.println("\n-- " + t); game.phaseFx(false, t, "");
            return;
        }
        game.invaderPhase();
        if (!aliceTwice() || game.checkEnd() || regionDone()) return;
        game.io.println("\n-- 앨리스가 한 번 더 와요"); game.route.second = true;
        game.markThreats(true);
        try { game.invaderPhase(); } finally { game.route.second = false; }
    }
    /** 이 지역에서 앨리스가 라운드 끝마다 땅을 밟는지: 토끼굴 (예전 저장은 토끼의 집) */
    private boolean stomps() { return game.route != null && (game.route.stompHouse ? inRule(Route.RABBIT) : game.route.atCenter()); }
    /** 비좁은 집: 침식이 몰린 땅이 라운드 끝에 넘치는 지역인지 */
    private boolean crowdedHouse() { return inRule(Route.RABBIT) && !game.route.stompHouse; }
    /** 비좁은 집에서 밀려날 침식 하나 */
    static final class Spill { Land from, to; String kind; }
    /** 지금 라운드가 끝나면 밀려날 침식들. 큰 것부터, 침식이 가장 적은 옆 땅으로 (같으면 앞에 이어진 땅). 새로 밀려온 침식 때문에 또 넘치지는 않는다 */
    List<Spill> spills() {
        List<Spill> out = new ArrayList<>(); if (game.route == null || game.route.stopped || !crowdedHouse()) return out;
        Map<Land, Integer> now = new HashMap<>(); for (Land l : game.lands) now.put(l, l.invaders());
        for (Land l : game.lands) {
            int over = game.frozen(l) ? 0 : l.invaders() - game.route.crowd + 1; int[] left = {l.explorers, l.towns, l.forts};
            for (int i = 2; i >= 0; i--) for (; left[i] > 0 && over > 0; left[i]--, over--) {
                Land to = null; for (int a : l.adj) { Land x = game.byId.get(a); if (!game.frozen(x) && (to == null || now.get(x) < now.get(to))) to = x; }
                if (to == null) return out;
                Spill p = new Spill(); p.from = l; p.to = to; p.kind = Game.KINDS[i]; out.add(p);
                now.merge(l, -1, Integer::sum); now.merge(to, 1, Integer::sum);
            }
        }
        return out;
    }
    private String crowdNote() {
        Map<Land, Set<String>> to = new LinkedHashMap<>(); for (Spill p : spills()) to.computeIfAbsent(p.from, x -> new LinkedHashSet<>()).add(p.to.def.name);
        if (to.isEmpty()) return "침식이 " + game.route.crowd + "개 모인 땅은 라운드 끝에 옆 땅으로 넘쳐요";
        if (to.size() > 1) return "라운드 끝에 " + to.size() + "곳이 넘쳐요. 땅을 누르면 방향이 보여요";
        Map.Entry<Land, Set<String>> e = to.entrySet().iterator().next();
        return "넘칠 땅: " + e.getKey().def.name + " → " + String.join(", ", e.getValue());
    }
    /** 이 땅에서 밀려날 침식: "침식Ⅲ → 오이 온상, 침식Ⅰ → 작은 창문" (없으면 빈 글) */
    String spillText(Land l) { Set<String> t = new LinkedHashSet<>(); for (Spill p : spills()) if (p.from == l) t.add(GameText.kindName(p.kind) + " → " + p.to.def.name); return String.join(", ", t); }
    /** 넘친 침식을 옆 땅으로 밀어내고 피해 1. 다친 침식부터 밀려나고, 받은 피해도 함께 간다 */
    private void spill() {
        List<Spill> plan = spills(); if (plan.isEmpty()) return;
        game.io.println("\n-- 비좁은 집");
        for (Spill p : plan) {
            int i = Arrays.asList(Game.KINDS).indexOf(p.kind); p.from.trimHurt(); p.to.trimHurt();
            List<Integer> h = p.from.hurt.get(i); Integer w = h.isEmpty() ? null : Collections.max(h); if (w != null) h.remove(w);
            p.from.add(p.kind, -1); game.io.println("  " + GameText.kindName(p.kind) + " 밀려남: [" + p.from.id + "] -> [" + p.to.id + "]"); game.io.event("move", p.from.id, p.to.id, GameText.kindName(p.kind) + " 밀려남");
            p.to.add(p.kind, 1); int hurt = 1 + (w == null ? 0 : w);
            if (hurt < game.hpArr()[i]) { p.to.hurt.get(i).add(hurt); game.ev("hurt", p.to, GameText.kindName(p.kind) + " 피해 1"); continue; }
            Land pf = game.fearLand; game.fearLand = p.to;
            try { p.to.add(p.kind, -1); game.fearFor(p.kind); game.countKill(p.kind); game.io.println("    " + GameText.kindName(p.kind) + " 파괴"); game.ev("destroy", p.to, GameText.kindName(p.kind) + " 파괴"); } finally { game.fearLand = pf; }
        }
        game.io.pauseStep("비좁은 집");
        regionDone();
    }
    /** 현실화 능력: 고른 땅에 강화 한 번 더 / 침식Ⅰ 등장 / 공격 한 번 더 */
    static final int BUILD = 0, FORCE = 1, FOCUS = 2;
    /** 이번 라운드의 현실화 kind 가 고른 땅. 없거나 이미 썼으면 null */
    Land realityLand(int kind) { return game.route == null || game.route.reality != kind ? null : game.byId.get(game.route.realityAt); }
    boolean reality(Land l) { return game.route != null && !game.route.stopped && game.route.reality >= 0 && game.route.realityAt == l.id; }
    /** 토끼굴 (2회차부터는 갈림길 지역도): 정해진 라운드마다 앨리스가 쓸 현실화를 라운드 시작에 정해 알린다 */
    void announceReality() {
        Route r = game.route; if (r == null) return; r.reality = -1;
        if (r.plain >= 0 && (r.roundIn(game.round) > r.plainRounds || game.byId.get(r.plain).invaders() == 0)) { game.io.println("· " + GameText.j(game.byId.get(r.plain).def.name, "이") + " 색을 되찾았어요"); r.plain = -1; }
        int every = r.realityIn(r.front()); if (every <= 0 || r.roundIn(game.round) % every != 0) return;
        int kind = game.rnd.nextInt(3); Land at = null; List<Land> here = new ArrayList<>(); for (Land l : game.lands) if (!game.frozen(l)) here.add(l);
        if (kind == FORCE) at = here.get(game.rnd.nextInt(here.size()));
        else for (Land l : here) if (l.invaders() > 0 && (at == null || (kind == FOCUS ? l.invaders() > at.invaders() : weight(l) > weight(at)))) at = l;
        if (at == null) return;
        r.reality = kind; r.realityAt = at.id;
    }
    private String realityNote() {
        int k = game.route.reality; if (k < 0) return ""; String at = game.byId.get(game.route.realityAt).def.name;
        return k == BUILD ? "현실화 지정: " + at + " 강화 한 번 더" : k == FORCE ? "강제 현실화: " + at + "에 침식Ⅰ " + game.route.realityExplorers + "개" : "현실화 집중: " + at + " 공격 한 번 더";
    }
    /** 지도에 붙는 룰 표시. 여러 개면 줄바꿈 */
    String mark(Land l) {
        Route r = game.route; if (r == null) return "";
        List<String> m = new ArrayList<>();
        if (l.id == r.mushroom || l.id == r.spore) m.add("버섯 ×2"); else if (l.id == r.mushroomNext) m.add("다음 버섯");
        if (r.stopped) return String.join("\n", m); // 멈춘 라운드에는 앨리스가 아무것도 안 함
        if (l == realityLand(BUILD)) m.add("강화 +1"); if (l == realityLand(FORCE)) m.add("침식Ⅰ +" + r.realityExplorers); if (l == realityLand(FOCUS)) m.add("공격 +1");
        if (l == stompTarget()) m.add("밟을 땅");
        boolean from = false, to = false; for (Spill p : spills()) { from |= p.from == l; to |= p.to == l; }
        if (from) m.add("넘칠 땅"); else if (to) m.add("밀려올 땅");
        return String.join("\n", m);
    }
    /** 라운드 끝: 토끼굴에서는 앨리스가 땅을 밟고, 비좁은 집에서는 몰린 침식이 넘치고, 버섯이 옮겨 간다 */
    void routeRoundEnd() {
        Route r = game.route;
        if (r.stopped) game.route.start++; // 멈춘 라운드는 세지 않음
        else if (crowdedHouse()) { if (!regionDone()) spill(); }
        else if (stomps() && !regionDone()) { Land f = stompTarget(); if (f != null) { game.io.println("\n-- 앨리스의 발"); stomp(f, true); game.io.pauseStep("앨리스의 발"); } }
        r.spore = -1; r.stopped = false;
        if (game.over) return;
        if (r.mushroom >= 0) { r.mushroom = r.mushroomNext; r.mushroomNext = nextMushroom(r.mushroom); }
    }
    private int nextMushroom(int at) {
        List<Integer> to = new ArrayList<>(); for (int a : game.byId.get(at).adj) if (game.route.inFront(a)) to.add(a);
        return to.isEmpty() ? at : to.get(game.rnd.nextInt(to.size()));
    }
    private void gainLegacy(Route.Region g) {
        Route r = game.route; String rule = r.trait(g).rule; r.legacies.add(rule);
        String[] l = Route.legacy(rule); game.io.println("유산을 얻었어요: " + l[0] + " · " + l[1]);
    }
    /** 앨리스가 밟을 땅: 지금 지역에서 주민이 가장 많은 땅 (같으면 앞 번호). 주민이 없으면 null */
    Land stompTarget() {
        if (!stomps()) return null;
        Land best = null; for (Land l : game.lands) if (!game.frozen(l) && l.natives > 0 && (best == null || l.natives > best.natives)) best = l;
        return best;
    }
    /** 라운드 끝에 밟을 때 사라질 침식의 무게 (추천용). 토끼굴에서는 침식Ⅰ만 사라진다 */
    private double stomped(Land l) { return l == null ? 0 : game.route.stompHouse ? weight(l) : l.explorers; }
    /** 땅을 밟음: 침식은 모두 사라지고 (혼란 없음) 얼룩 1. flee = 라운드 끝의 짓밟기: 주민이 침식이 가장 적은 옆 땅으로 달아나고, 토끼굴에서는 침식Ⅰ만 사라짐 */
    private void stomp(Land l, boolean flee) {
        boolean all = !flee || game.route.stompHouse; int n = all ? l.invaders() : l.explorers; String what = all ? "침식" : "침식Ⅰ";
        for (String k : Game.KINDS) if (all || k.equals("explorer")) for (int i = l.count(k); i > 0; i--) { game.countKill(k); l.add(k, -1); }
        l.trimHurt();
        game.io.println("  [" + l.id + "] " + l.def.name + (n > 0 ? "의 " + what + " " + n + "개가 사라짐" : "에는 " + what + "이 없었음"));
        if (n > 0) game.ev("destroy", l, what + " " + n + " 사라짐");
        if (flee && l.natives > 0) {
            Land to = null; for (int a : l.adj) { Land x = game.byId.get(a); if (!game.frozen(x) && (to == null || x.invaders() < to.invaders())) to = x; }
            if (to != null) { to.natives += l.natives; game.io.println("    주민 " + l.natives + "명이 [" + to.id + "] " + GameText.j(to.def.name, "로") + " 달아남"); l.natives = 0; game.io.event("move", l.id, to.id, "주민이 달아남"); }
        }
        game.addBlight(l, false);
    }
    /** 침식 kind 하나가 from 에서 to 로 밀려 들어온 뒤: 그 땅에 다른 침식이 있으면 둘 다 피해 1. rolling = 멈추지 않고 같은 방향으로 굴러가며, 맞은 침식이 이어서 굴러감 */
    void roll(Land from, Land to, String kind, boolean rolling) {
        int dr = to.def.row - from.def.row, dc = to.def.col - from.def.col; boolean near = false;
        for (int[] d : Route.DIRS) near |= d[0] == dr && d[1] == dc;
        Land at = to; String piece = kind;
        while (!game.over) {
            Land next = null; if (rolling && near) for (Land x : game.lands) if (x.def.row == at.def.row + dr && x.def.col == at.def.col + dc && !game.frozen(x)) next = x;
            if (at.invaders() > 1) {
                String hit = null; for (String k : Game.KINDS) if (at.count(k) - (k.equals(piece) ? 1 : 0) > 0) hit = k; // 가장 큰 것
                game.io.println("    [" + at.id + "] " + at.def.name + ": " + GameText.kindName(piece) + " 와 " + GameText.kindName(hit) + " 부딪힘! 둘 다 피해 1");
                Land pf = game.fearLand; game.fearLand = at;
                try { knock(at, piece); if (!knock(at, hit)) return; } finally { game.fearLand = pf; }
                if (next == null) return;
                List<Integer> h = at.hurt.get(Arrays.asList(Game.KINDS).indexOf(hit)); int w = h.isEmpty() ? 0 : h.remove(h.indexOf(1) >= 0 ? h.indexOf(1) : 0);
                piece = hit; shove(at, next, piece); if (w > 0) next.hurt.get(Arrays.asList(Game.KINDS).indexOf(piece)).add(w);
            } else { if (next == null) return; shove(at, next, piece); }
            at = next;
        }
    }
    private void shove(Land a, Land b, String kind) { a.add(kind, -1); b.add(kind, 1); game.io.println("    " + GameText.kindName(kind) + " 굴러감: [" + a.id + "] -> [" + b.id + "]"); game.io.event("move", a.id, b.id, GameText.kindName(kind) + " 굴러감"); }
    /** 아직 덜 다친 말 하나에 피해 1. 살아남으면 true */
    private boolean knock(Land l, String kind) {
        int i = Arrays.asList(Game.KINDS).indexOf(kind), hp = game.hpArr()[i]; l.trimHurt(); List<Integer> h = l.hurt.get(i);
        int w = h.size() < l.count(kind) ? 0 : h.remove(0);
        if (w + 1 >= hp) { l.add(kind, -1); l.trimHurt(); game.fearFor(kind); game.countKill(kind); game.io.println("    " + GameText.kindName(kind) + " 파괴"); game.ev("destroy", l, GameText.kindName(kind) + " 파괴"); return false; }
        h.add(w + 1); game.ev("hurt", l, GameText.kindName(kind) + " 피해 1"); return true;
    }
    // 유산: 빠른 능력 차례에 카드처럼 고른다 (안 써도 됨)
    private static final String HORN = "horn";
    private final Map<String, CardDef> toolCards = new HashMap<>();
    static boolean isTool(Object o) { return o instanceof CardDef && "tool".equals(((CardDef) o).type); }
    private CardDef tool(String id) {
        CardDef t = toolCards.get(id); if (t != null) return t;
        String[] x = id.equals(HORN) ? new String[] {"토끼의 나팔", "라운드마다 1번, 주민 1명을 옆 땅으로 불러요"} : Route.legacy(id);
        t = new CardDef(); t.id = "tool:" + id; t.name = x[0]; t.text = x[1]; t.type = "tool"; t.fast = true; t.cost = -1; t.source = "presence"; t.target = "any"; t.effect = "";
        toolCards.put(id, t); return t;
    }
    /** 지금 쓸 수 있는 유산과 지금 지역의 도구 */
    List<CardDef> tools() {
        Route r = game.route; List<CardDef> out = new ArrayList<>(); Set<String> ids = new LinkedHashSet<>();
        if (stomps()) ids.add(HORN);
        if (inRule(Route.CROQUET)) ids.add(Route.CROQUET);
        ids.addAll(r.legacies);
        for (String id : ids) if (!r.used.contains(id) && (id.equals(Route.TEA) ? !aliceRests() : !toolLands("tool:" + id).isEmpty())) out.add(tool(id));
        return out;
    }
    List<Land> toolLands(String id) {
        List<Land> out = new ArrayList<>(); id = id.substring(5);
        for (Land l : game.lands) switch (id) {
            case HORN: if (!game.frozen(l) && l.natives > 0) out.add(l); break;
            case Route.CROQUET: if (l.invaders() > 0) for (int a : l.adj) if (!game.crossesBack(l, game.byId.get(a), "explorer")) { out.add(l); break; } break;
            case Route.MUSHROOM: if (!game.frozen(l) && game.twice(l) == 1) out.add(l); break;
            case Route.RABBIT: if (l.invaders() > 0) out.add(l); break;
            default: break;
        }
        return out;
    }
    private static double weight(Land l) { return l.explorers + 2.5 * l.towns + 4 * l.forts; }
    /** 추천: 0 이하 = 아낄 때 */
    double toolScore(Spirit s, String id) {
        double top = 0;
        switch (id.substring(5)) {
            case Route.CROQUET: return 1.8;
            case HORN: { Land f = stompTarget(); for (Land l : toolLands(id)) for (int a : l.adj) if (!game.frozen(game.byId.get(a))) top = Math.max(top, hornValue(l, game.byId.get(a)) - stomped(f)); return top; }
            case Route.TEA: { int n = 0; for (Land l : game.lands) { int[] a = game.pre.ravageAhead(l); if (a != null) n += a[1]; } return n >= 2 || n == 1 && game.blightPool <= 2 ? 3 : -1; }
            case Route.MUSHROOM: { int hits = 0; for (CardDef c : s.played) if (c.effect.contains("damage")) hits++; for (Land l : toolLands(id)) top = Math.max(top, weight(l)); return hits > 0 && top >= 4 ? 3 : -1; }
            default: for (Land l : toolLands(id)) top = Math.max(top, weight(l)); return top >= 6 && game.blightPool > 1 ? 1.5 : -1;
        }
    }
    /** 주민 1명을 a 에서 b 로 옮기면 밟힐 땅의 침식 */
    private double hornValue(Land a, Land b) { a.natives--; b.natives++; Land f = stompTarget(); a.natives++; b.natives--; return stomped(f); }
    void useTool(Spirit s, CardDef t) {
        final String id = t.id.substring(5); final Route r = game.route;
        game.io.println("\n>> " + t.name + " : " + t.text);
        if (id.equals(Route.TEA)) { r.used.add(id); r.stopped = true; r.reality = -1; game.io.println("  이번 라운드 앨리스의 차례가 멈춤"); game.phaseFx(false, "시간이 멈췄어요", ""); return; }
        game.landSkip = "안 쓰기"; game.landNoteTitle = t.name; game.previewTitle = null;
        game.landNote = id.equals(Route.RABBIT) ? x -> "침식 " + x.invaders() + "개 사라짐 · 얼룩 +1" + (game.sumPresence(x) > 0 ? " · 꿈조각 1개 파괴" : "") : id.equals(Route.MUSHROOM) ? x -> "이번 라운드 카드 숫자 2배 · 공격도 2배"
                : id.equals(HORN) ? x -> "주민 " + x.natives + "명" : x -> "침식 " + x.invaders() + "개";
        Land l;
        try { l = game.pickLand(toolLands(t.id), id.equals(HORN) ? "주민을 데려올 땅을 고르세요:" : id.equals(Route.CROQUET) ? "침식을 칠 땅을 고르세요:" : "대상 땅을 고르세요:",
                x -> id.equals(HORN) ? hornBest(x) : id.equals(Route.CROQUET) ? Game.threat(x) + 1 : weight(x) + 0.1); }
        finally { game.landSkip = null; game.landNote = null; game.landNoteTitle = null; }
        if (l == null) { game.io.println("  쓰지 않음"); return; }
        if (id.equals(Route.RABBIT)) { r.used.add(id); stomp(l, false); return; }
        if (id.equals(Route.MUSHROOM)) { r.used.add(id); r.spore = l.id; game.io.println("  [" + l.id + "] " + l.def.name + "에 거대 버섯"); game.ev("add", l, "거대 버섯"); return; }
        String kind = "native";
        if (id.equals(Route.CROQUET)) {
            List<String> kinds = new ArrayList<>(); for (String k : Game.KINDS) if (l.count(k) > 0) kinds.add(k);
            double[] sc = new double[kinds.size()]; String[] why = new String[kinds.size()]; for (int i = 0; i < sc.length; i++) { sc[i] = i + 1; why[i] = "큰 침식부터"; }
            kind = kinds.size() == 1 ? kinds.get(0) : kinds.get(game.io.choose("칠 침식을 고르세요:", Game.namesOf(kinds), sc, why));
        }
        final String k = kind; final Land from = l; List<Land> adj = new ArrayList<>(); for (int a : l.adj) if (id.equals(Route.CROQUET) ? !game.crossesBack(l, game.byId.get(a), k) : !game.frozen(game.byId.get(a))) adj.add(game.byId.get(a));
        game.landNoteTitle = t.name; game.landNote = id.equals(HORN) ? x -> { from.natives--; x.natives++; Land f = stompTarget(); from.natives++; x.natives--; return f == null ? "" : "앨리스가 밟을 땅: " + f.def.name; } : x -> x.invaders() > 0 ? "부딪힘! 둘 다 피해 1" : "옮기기만 함";
        Land to;
        try { to = game.pickLand(adj, id.equals(HORN) ? "주민을 어디로 부를까요?" : GameText.j(GameText.kindName(k), "을") + " 어디로 칠까요?", x -> id.equals(HORN) ? hornValue(from, x) : (x.invaders() > 0 ? 3 : 0) - game.lookahead(x, null) * 0.3); }
        finally { game.landNote = null; game.landNoteTitle = null; }
        if (to == null) return;
        l.add(k, -1); to.add(k, 1); l.trimHurt();
        game.io.println("  " + GameText.kindName(k) + " : [" + l.id + "] -> [" + to.id + "]"); game.io.event("move", l.id, to.id, GameText.kindName(k) + (id.equals(HORN) ? " 부름" : " 침"));
        if (id.equals(Route.CROQUET)) roll(l, to, k, inRule(Route.CROQUET) && game.route.inFront(l.id));
    }
    private double hornBest(Land l) { double b = 0; for (int a : l.adj) if (!game.frozen(game.byId.get(a))) b = Math.max(b, hornValue(l, game.byId.get(a))); return b; }
    /** 침식이 남아 있는 지나온 지역 수 (지금 지역은 빼고) */
    int leftRegions() { int c = 0; for (Route.Region g : game.route.order) if (g != game.route.front()) for (LandDef d : g.lands) if (game.byId.get(d.id).invaders() > 0) { c++; break; } return c; }
    /** 지역을 되찾음: 유산과 보상 → 갈림길에서 고르기 (비전투 칸이면 들렀다가 다시 고르기) → 새 지역. 이동하는 동안 라운드는 멈춰 있다 */
    void nextRegion() {
        final Spirit s = game.spirits.get(0); game.current = s; game.route.cleared = true;
        Route r = game.route; Route.Region from = game.route.front(); Route.Trait done = r.trait(from); int bonus = 0;
        if (!done.rule.isEmpty()) { gainLegacy(from); game.io.pauseStep("유산"); }
        if (!done.reward.isEmpty()) bonus = reward(s, done.reward);
        if (r.deep(from)) gainOne(s, "지역 보상 · 대형 카드 1장을 고르세요:", game.drawFor(s, game.majorDeck, Math.min(3, game.majorDeck.size())), new ArrayList<>());
        r.log.add(new int[] {1, game.round - r.start, game.blightUsed()});
        Route.Region to; int exit = 0, enter;
        while (true) {
            to = pickNext(); Route.Road w = r.road(r.here().id, to.id); if (exit == 0) exit = w.a;
            enter = w.b; r.path.add(to);
            if (to.battle()) break;
            game.io.println("\n===== " + to.name + " ====="); game.io.println("· " + (to.layer + 1) + "번째 칸");
            visit(s, to.stop);
        }
        openRegion(to, exit, enter); r.used.clear();
        int late = to.center ? leftRegions() * game.route.leftover : 0, back = game.route.refresh > 0 ? s.discard.size() : 0;
        for (int i = 0; i < late; i++) game.byId.get(to.lands.get(i % 3).id).towns++; // 앞의 3칸이 경계
        if (back > 0) { s.hand.addAll(s.discard); s.discard.clear(); } r.mushroom = r.mushroomNext = -1;
        if (inRule(Route.MUSHROOM)) { r.mushroom = to.lands.get(game.rnd.nextInt(to.lands.size())).id; r.mushroomNext = nextMushroom(r.mushroom); }
        if (to.center) { int own = 0; for (Land l : game.lands) own += l.presence[s.idx]; game.atHole = new int[] {game.round, own, game.legacyCount(), game.blightUsed(), leftRegions(), game.growthFull() ? 1 : 0}; }
        Land foot = game.byId.get(enter); foot.presence[s.idx]++; // 다리를 건너며 하나 놓음
        game.ev("presence", foot, "꿈조각 +1");
        game.io.println("\n===== " + to.name + " ====="); game.io.println("· " + (to.layer + 1) + "번째 칸");
        if (!to.center) for (String x : r.info(to)) game.io.println("· " + x);
        game.io.println("· 꿈조각 1개가 다리 끝 " + foot.def.name + "에 놓였어요");
        if (to.center) { for (String x : r.info(to)) game.io.println("· " + x); if (late > 0) game.io.println("· 못 치운 지역 " + leftRegions() + "곳 때문에 침식Ⅱ " + late + "개가 더 나왔어요"); }
        if (back > 0) game.io.println("· 버린 카드 " + back + "장이 손으로 돌아왔어요");
        game.io.pauseStep(to.name);
        s.energy += dealOp("energy"); game.extraPresence(dealOp("presence") + bonus + (to.center ? 0 : r.entryPresence));
        game.current = null;
    }
    /** 갈림길에서 다음 칸 고르기 (하나뿐이어도 지도를 보고 직접 누름) */
    private Route.Region pickNext() {
        List<Route.Region> opts = game.route.options(); if (opts.size() == 1 && !game.ver.askOne) return opts.get(0);
        Io.Ask a = new Io.Ask("다음에 갈 칸을 고르세요:"); a.kind = Io.KIND_REGION; a.ids = new ArrayList<>();
        for (Route.Region g : opts) { a.ids.add(g.id); a.labels.add(game.route.choice(g)); }
        return opts.get(game.io.ask(a));
    }
    /** 비전투 칸에서 하는 일 */
    private void visit(Spirit s, String stop) {
        switch (stop) {
            case Route.REST: rest(s); break;
            case Route.DEAL: deal(s); break;
            case Route.UPGRADE: forge(s); break;
            default: gainOne(s, "보물 · 새 카드 1장을 고르세요:", game.drawFor(s, game.majorDeck, Math.min(1, game.majorDeck.size())), game.drawFor(s, game.minorDeck, Math.min(2, game.minorDeck.size())));
        }
    }
    /** 카드 강화 칸: 카드 2장 강화와 대표 카드 바꾸기 중 하나 (그냥 지나가도 됨) */
    private void forge(Spirit s) {
        Io.Ask a = new Io.Ask("카드 강화예요. 하나를 고르세요:"); a.labels.add("카드 2장 강화\n고른 카드의 숫자 +1");
        boolean swap = false; for (CardDef v : game.route.variants) swap |= game.owned(s, v.base) != null;
        if (swap) a.labels.add("대표 카드 바꾸기\n두 갈래 중 하나로");
        a.scores = swap ? new double[] {1.2, 1} : new double[] {1.2}; a.reasons = swap ? new String[] {"카드 2장이 더 세짐", "카드가 달라짐"} : new String[] {"카드 2장이 더 세짐"}; a.skipLabel = "그냥 지나가기";
        int k = game.io.ask(a); if (k == 0) { upgradeOne(s); upgradeOne(s); } else if (k == 1) game.transformOne();
    }
    /** 지역 보상. 꿈조각은 새 지역에 놓을 수 있게 나중에: 놓을 개수를 돌려준다 */
    private int reward(Spirit s, String kind) {
        switch (kind) {
            case "minor": gainOne(s, "지역 보상 · 소형 카드 1장을 고르세요:", new ArrayList<>(), game.drawFor(s, game.minorDeck, Math.min(3, game.minorDeck.size()))); break;
            case "major": gainOne(s, "지역 보상 · 대형 카드 1장을 고르세요:", game.drawFor(s, game.majorDeck, Math.min(3, game.majorDeck.size())), new ArrayList<>()); break;
            case "upgrade2": upgradeOne(s); upgradeOne(s); break;
            case "upgrade": upgradeOne(s); break;
            case "transform": game.transformOne(); break;
            case "heal": healPool(2); break;
            default: return 2;
        }
        return 0;
    }
    private void healPool(int n) {
        n = Math.min(n, game.blightUsed()); game.blightPool += n;
        game.io.println(n == 0 ? "치울 얼룩이 없어요" : "얼룩 -" + n + " (" + game.blightUsed() + "/" + game.blightCap + ")"); game.io.pauseStep(n == 0 ? "얼룩이 없어요" : "얼룩을 치웠어요");
    }
    /** 쉼터: 얼룩 치우기와 카드 강화 중 하나 (그냥 지나가도 됨) */
    private void rest(Spirit s) {
        Io.Ask a = new Io.Ask("쉼터예요. 하나를 고르세요:"); a.labels.add("얼룩 2 치우기\n지금 얼룩 " + game.blightUsed() + "/" + game.blightCap); a.labels.add("카드 1장 강화\n고른 카드의 숫자 +1");
        a.scores = new double[] {game.blightUsed() >= 4 ? 2 : game.blightUsed() * 0.3, 1}; a.reasons = new String[] {"얼룩 여유가 적음", "카드가 더 세짐"}; a.skipLabel = "그냥 지나가기";
        int k = game.io.ask(a); if (k == 0) healPool(2); else if (k == 1) upgradeOne(s);
    }
    /** 대형·소형 후보 중 1장 받기 (받지 않을 수 있음). 나머지는 덱 맨 아래로 */
    private void gainOne(Spirit s, String prompt, List<CardDef> major, List<CardDef> minor) {
        List<CardDef> all = new ArrayList<>(major); all.addAll(minor);
        int k = all.isEmpty() ? -1 : game.midPick(s, prompt, all, "받지 않기");
        if (k >= 0) { CardDef x = all.get(k); s.hand.add(x); major.remove(x); minor.remove(x); game.io.println(x.name + " 획득!"); }
        game.majorDeck.addAll(major); game.minorDeck.addAll(minor); trimCards(s);
    }
    /** 카드 1장 강화 (안 할 수 있음) */
    private void upgradeOne(Spirit s) {
        List<CardDef> from = new ArrayList<>(), to = new ArrayList<>();
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard)) for (CardDef x : l) if (!x.name.endsWith("+") && x.canUp()) { from.add(x); to.add(x.up()); }
        if (from.isEmpty()) return;
        Io.Ask a = new Io.Ask("강화할 카드 1장을 고르세요:"); a.kind = Io.KIND_PICK; a.skipLabel = "강화 안 하기"; a.cards = new ArrayList<>(); a.scores = new double[from.size()]; a.reasons = new String[from.size()];
        for (int i = 0; i < from.size(); i++) {
            Snapshot.CardView v = Snapshot.card(to.get(i)); v.was = Snapshot.card(from.get(i)); a.cards.add(v); a.labels.add(to.get(i).describe());
            String e = from.get(i).effect; a.scores[i] = 1 + (e.contains("damage_each") ? 5 : e.contains("damage") ? 2 : 0) + (e.contains("fear") ? 1 : 0) + (e.contains("defend") ? 0.7 : 0); a.reasons[i] = e.contains("damage") ? "피해가 커짐" : "더 세짐";
        }
        int k = game.io.ask(a); if (k < 0) return;
        for (List<CardDef> l : Arrays.asList(s.hand, s.discard)) { int i = l.indexOf(from.get(k)); if (i >= 0) l.set(i, to.get(k)); }
        game.io.println(from.get(k).name + " 강화!");
    }
    /** 가질 수 있는 카드보다 많으면 넘친 만큼 잊는다 (길 고르기). 방금 얻은 카드도 고를 수 있다 */
    void trimCards(Spirit s) { if (game.route != null) while (s.hand.size() + s.discard.size() + s.played.size() > game.route.cards) forget(s, "카드는 " + game.route.cards + "장까지예요. 잊을 카드 1장을 고르세요:"); }
    private void forget(Spirit s, String prompt) {
        List<CardDef> all = new ArrayList<>(s.hand); all.addAll(s.discard); all.addAll(s.played); if (all.isEmpty()) return;
        List<String> names = new ArrayList<>(); double[] sc = new double[all.size()]; String[] why = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            CardDef x = all.get(i); names.add(x.describe()); why[i] = "가장 가벼운 카드";
            sc[i] = 10 - x.cost - (x.name.endsWith("+") ? 1.5 : 0) - (x.type.equals("unique") ? 1 : 0) - (x.effect.contains("damage") ? 0.8 : 0);
        }
        CardDef f = all.get(game.chooseCard(prompt, all, names, sc, why));
        if (!s.hand.remove(f) && !s.discard.remove(f)) s.played.remove(f);
        game.io.println(GameText.j(f.name, "을") + " 잊었어요.");
    }
    /** 받은 거래 (없으면 null) */
    Route.Offer taken;
    private int dealOp(String op) {
        int n = 0; if (taken != null) for (String o : taken.ops.split(";")) if (o.trim().startsWith(op + ":")) n += Integer.parseInt(o.trim().substring(op.length() + 1));
        return n;
    }
    /** 길 위의 인물 거래. 거절할 수 있음 */
    private void deal(Spirit s) {
        Route.Person who = game.route.person(); List<Route.Offer> can = new ArrayList<>();
        for (Route.Offer d : who.offers) if (d.blight() <= game.blightPool) can.add(d); // 얼룩 한도를 넘기는 거래는 안 됨
        if (can.isEmpty()) return;
        Io.Ask a = new Io.Ask(who.name + "의 거래. " + who.line); a.skipLabel = "거절"; a.skipReason = "대가 없이 그대로 갈 때"; a.scores = new double[can.size()];
        for (Route.Offer d : can) a.labels.add(d.name + "\n" + d.text);
        int k = game.io.ask(a); if (k < 0) { game.io.println(who.name + "의 거래를 거절함"); return; }
        taken = can.get(k); game.io.println("거래: " + taken.name + " · " + taken.text);
        game.blightPool -= dealOp("blight"); game.blightCap += dealOp("limit"); game.blightPool += dealOp("limit");
        for (TrackSlot t : s.def.energyTrack) t.value = Math.max(0, t.value + dealOp("income"));
        for (TrackSlot t : s.def.playsTrack) t.value += dealOp("plays");
        for (String o : taken.ops.split(";")) switch (o.trim()) {
            case "major": gainOne(s, "대형 카드 1장을 고르세요:", game.drawFor(s, game.majorDeck, Math.min(3, game.majorDeck.size())), new ArrayList<>()); break;
            case "minor": gainOne(s, "소형 카드 1장을 고르세요:", new ArrayList<>(), game.drawFor(s, game.minorDeck, Math.min(3, game.minorDeck.size()))); break;
            case "lose": forget(s, "버릴 카드 1장을 고르세요:"); break;
            default: break;
        }
    }
}
