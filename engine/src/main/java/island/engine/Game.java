package island.engine;

import java.util.*;
import java.util.function.Predicate;

class Land {
    final LandDef def; final int id;
    int explorers, towns, forts, natives, blight, defend;
    /** 특수 토큰: 덤불(다음 탐험 막음) 열병(다음 건설 막음) 분열(다음 약탈 때 침략자 1개 피해 0) 짐승 */
    int wilds, disease, strife, beasts;
    boolean skipBuild, skipRavage, shelter, ambush;
    int row, col;
    final List<Integer> adj = new ArrayList<>();
    final int[] presence;
    Land(LandDef d, int spirits) {
        def = d; id = d.id;
        explorers = d.explorers; towns = d.towns; forts = d.forts; natives = d.natives; blight = d.blight;
        wilds = d.wilds; disease = d.disease; strife = d.strife; beasts = d.beasts;
        adj.addAll(d.adj);
        presence = new int[spirits];
    }
    int invaders() { return explorers + towns + forts; }
    boolean hasBuilding() { return towns + forts > 0; }
    int count(String kind) {
        switch (kind) {
            case "explorer": return explorers; case "town": return towns; case "fort": return forts;
            case "native": return natives; case "beast": return beasts; case "wilds": return wilds;
            case "disease": return disease; case "strife": return strife; case "blight": return blight; default: return 0;
        }
    }
    void add(String kind, int n) {
        switch (kind) {
            case "explorer": explorers += n; break; case "town": towns += n; break;
            case "fort": forts += n; break; case "native": natives += n; break;
            case "beast": beasts += n; break; case "wilds": wilds += n; break;
            case "disease": disease += n; break; case "strife": strife += n; break;
            default: throw new IllegalArgumentException("알 수 없는 말 종류: " + kind);
        }
    }
}

class Spirit {
    final int idx; final SpiritDef def;
    int energyRevealed = 0, playsRevealed = 0, energy = 0;
    final List<CardDef> hand = new ArrayList<>(), discard = new ArrayList<>(), played = new ArrayList<>();
    Map<String, Integer> elems = new LinkedHashMap<>();
    /** 다른 정령이 준 이번 턴 원소, 다음 턴 추가 카드 사용, 이번 턴 느린 능력을 빠르게 */
    final Map<String, Integer> giftElems = new LinkedHashMap<>();
    int extraPlays, nextExtraPlays; boolean haste;
    final Set<Object> resolved = Collections.newSetFromMap(new IdentityHashMap<>());
    Spirit(int idx, SpiritDef d) { this.idx = idx; def = d; }
    int income() { return def.energyTrack.get(energyRevealed).value; }
    int plays() { return def.playsTrack.get(playsRevealed).value; }
    Map<String, Integer> trackElements() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i <= energyRevealed; i++) { String e = def.energyTrack.get(i).element; if (e != null) m.merge(e, 1, Integer::sum); }
        for (int i = 0; i <= playsRevealed; i++) { String e = def.playsTrack.get(i).element; if (e != null) m.merge(e, 1, Integer::sum); }
        return m;
    }
    void recomputeElements() {
        elems = trackElements();
        for (CardDef c : played) for (Map.Entry<String, Integer> e : c.elements.entrySet()) elems.merge(e.getKey(), e.getValue(), Integer::sum);
        for (Map.Entry<String, Integer> e : giftElems.entrySet()) elems.merge(e.getKey(), e.getValue(), Integer::sum);
    }
    boolean meets(Map<String, Integer> req) {
        for (Map.Entry<String, Integer> e : req.entrySet()) if (elems.getOrDefault(e.getKey(), 0) < e.getValue()) return false;
        return true;
    }
}

public class Game {
    final Io io; final Random rnd; final Map<String, Integer> cfg;
    final List<Land> lands = new ArrayList<>(); final Map<Integer, Land> byId = new HashMap<>();
    final List<Spirit> spirits = new ArrayList<>();
    final List<CardDef> minorDeck = new ArrayList<>(), majorDeck = new ArrayList<>();
    final List<TerrorDef> terrorDeck = new ArrayList<>(), pendingTerror = new ArrayList<>();
    final List<String> invaderDeck = new ArrayList<>();
    String buildSlot, ravageSlot;
    int fear, fearCap, terrorEarned, blightPool; public int round;
    boolean over; public boolean won; public String result = "";
    public boolean tutorial, scenario; String phase = "setup";
    /** 지금 행동 중인 정령 (화면 표시용). */
    Spirit current;
    final Set<String> tutorialShown = new HashSet<>();
    int totalFearGained, invadersDestroyed;
    String difficultyName = "";
    // 라운드 성과 집계
    final int[] rDestroyed = new int[3];
    int rFear, rBlight, rNativesLost, rPresenceLost, rPrevented, rTerror, rInvadersStart;
    final Set<Land> blightThreat = new HashSet<>();
    // 섬판, 침략자 덱 단계, 이벤트
    int boards = 1, curStage = 1;
    final List<Integer> deckStage = new ArrayList<>();
    final List<EventDef> eventDeck = new ArrayList<>(), allEvents = new ArrayList<>();
    // 적대 세력 / 시나리오 규칙
    RuleDef adversary, scenarioDef; int adversaryLevel;
    final Map<String, Integer> rules = new HashMap<>();
    final List<String> setupEffects = new ArrayList<>(), roundEffects = new ArrayList<>(), escalations = new ArrayList<>();
    final List<String> ruleNotes = new ArrayList<>();
    int rule(String k) { return rules.getOrDefault(k, 0); }

    static final String[] KINDS = {"explorer", "town", "fort"};

    Game(Io io, Random rnd, Map<String, Integer> cfg) { this.io = io; this.rnd = rnd; this.cfg = cfg; }
    int c(String k) { Integer v = cfg.get(k); if (v == null) throw new IllegalStateException("settings.txt 에 '" + k + "' 값이 없습니다."); return v; }

    // ---------------------------------------------------------------- 표시용 텍스트
    static String kindName(String k) {
        switch (k) {
            case "explorer": return "정찰대"; case "town": return "마을"; case "fort": return "요새";
            case "native": return "원주민"; case "invader": return "침략자(정찰대/마을)"; case "any_invader": return "침략자";
            case "beast": return "짐승"; case "wilds": return "덤불"; case "disease": return "열병"; case "strife": return "분열"; case "blight": return "황폐";
            default: return k;
        }
    }
    static String targetText(String t) {
        List<String> out = new ArrayList<>();
        for (String a : t.split("/")) {
            switch (a) {
                case "any": out.add("아무 땅"); break; case "invaders": out.add("침략자가 있는 땅"); break;
                case "natives": out.add("원주민이 있는 땅"); break; case "blight": out.add("황폐가 있는 땅"); break;
                case "coastal": out.add("해안 땅"); break; case "inland": out.add("내륙 땅"); break;
                case "building": out.add("마을/요새가 있는 땅"); break; case "noblight": out.add("황폐가 없는 땅"); break;
                case "beasts": out.add("짐승이 있는 땅"); break; case "wilds": out.add("덤불이 있는 땅"); break;
                case "disease": out.add("열병이 있는 땅"); break; case "strife": out.add("분열이 있는 땅"); break;
                case "ravage": out.add("이번 약탈 지형"); break; case "build": out.add("이번 건설 지형"); break;
                case "grove": out.add("성소"); break; case "nobuilding": out.add("마을/요새가 없는 땅"); break; case "presence": out.add("정령의 존재가 있는 땅"); break;
                default: out.add(a.replace("&", "이면서 "));
            }
        }
        return String.join(" 또는 ", out);
    }
    /** 효과 코드를 읽기 쉬운 말로 (카드 강화 설명 등). */
    static String effectText(String effect) {
        List<String> out = new ArrayList<>();
        for (String op : effect.split(";")) {
            String[] p = op.trim().split(":");
            String n = p.length > 1 ? p[p.length - 1] : "";
            switch (p[0]) {
                case "damage": out.add("피해 " + n); break;
                case "damage_each": out.add("모든 침략자에게 각각 피해 " + n); break;
                case "fear": out.add("공포 " + n); break;
                case "defend": out.add("방어 " + n); break;
                case "native_strike": out.add("원주민 반격"); break;
                case "add_native": out.add("원주민 " + n); break;
                case "remove_blight": out.add("황폐 " + n + "개 제거"); break;
                case "push": out.add(kindName(p[1]) + " " + n + "개 밀어내기"); break;
                case "gather": out.add(kindName(p[1]) + " " + n + "개 끌어오기"); break;
                case "remove": out.add(kindName(p[1]) + " " + n + "개 제거"); break;
                case "destroy": out.add(kindName(p[1]) + " " + n + "개 파괴"); break;
                case "add": out.add(kindName(p[1]) + " " + n); break;
                case "skip_build": out.add("다음 건설 무효"); break;
                case "skip_ravage": out.add("다음 약탈 무효"); break;
                case "energy": out.add("에너지 " + n); break;
                case "beast_strike": out.add("짐승 습격(짐승 1마리당 피해 2)"); break;
                case "damage_per_native": out.add("원주민 1명당 피해 " + n); break;
                case "shelter": out.add("원주민 약탈 피해 없음"); break;
                case "native_first": out.add("약탈 전 원주민이 먼저 반격"); break;
                case "downgrade": out.add("격하 " + n + "번"); break;
                case "upgrade": out.add("격상 " + n + "번"); break;
                case "energy_present": out.add("이 땅에 존재가 있는 정령 에너지 " + n); break;
                case "s_energy": out.add("대상 정령 에너지 +" + n); break;
                case "s_plays": out.add("대상 정령 다음 턴 카드 사용 +" + n); break;
                case "s_haste": out.add("대상 정령 느린 능력을 빠르게"); break;
                case "s_reclaim": out.add("대상 정령 카드 " + n + "장 회수"); break;
                case "s_elem": out.add("대상 정령 원소 " + n.replace(",", " ")); break;
                default: out.add(op.trim());
            }
        }
        return String.join(", ", out);
    }
    static String slotText(String card) { return card == null ? "-" : card.replace("+", " 또는 "); }

    String landLine(Land l) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("[%d] %s (%s%s) 인접:%s", l.id, l.def.name, l.def.terrain, l.def.coastal ? ", 해안" : "", l.adj));
        sb.append("\n      ");
        List<String> parts = new ArrayList<>();
        if (l.explorers > 0) parts.add("정찰대 " + l.explorers);
        if (l.towns > 0) parts.add("마을 " + l.towns);
        if (l.forts > 0) parts.add("요새 " + l.forts);
        if (l.natives > 0) parts.add("원주민 " + l.natives);
        if (l.blight > 0) parts.add("황폐 " + l.blight);
        if (l.wilds > 0) parts.add("덤불 " + l.wilds); if (l.disease > 0) parts.add("열병 " + l.disease);
        if (l.strife > 0) parts.add("분열 " + l.strife); if (l.beasts > 0) parts.add("짐승 " + l.beasts);
        if (isGrove(l)) parts.add("성소");
        for (Spirit s : spirits) if (l.presence[s.idx] > 0) parts.add(s.def.name + " 존재 " + l.presence[s.idx] + (l.presence[s.idx] >= 2 ? "(성지)" : ""));
        if (l.defend > 0) parts.add("방어 " + l.defend);
        if (l.skipBuild) parts.add("건설 무효");
        if (l.skipRavage) parts.add("약탈 무효");
        sb.append(parts.isEmpty() ? "(비어 있음)" : String.join(" | ", parts));
        return sb.toString();
    }

    void startRoundStats() {
        Arrays.fill(rDestroyed, 0); rFear = rBlight = rNativesLost = rPresenceLost = rPrevented = rTerror = 0;
        rInvadersStart = lands.stream().mapToInt(Land::invaders).sum();
        blightThreat.clear();
        if (ravageSlot != null) for (Land l : lands) if (matchesCard(l, ravageSlot) && l.invaders() > 0 && !l.skipRavage) {
            int dmg = ravageDamage(l, 0);
            if (dmg >= c("blight_damage")) blightThreat.add(l);
        }
    }
    void countKill(String kind) {
        invadersDestroyed++;
        for (int i = 0; i < 3; i++) if (KINDS[i].equals(kind)) rDestroyed[i]++;
    }

    void roundSummary() {
        int inv = 0, bld = 0, forts = 0;
        for (Land l : lands) { inv += l.invaders(); bld += l.towns + l.forts; forts += l.forts; }
        StringBuilder sb = new StringBuilder();
        sb.append("\n######## 라운드 ").append(round).append(" 성과 ########\n");
        int killed = rDestroyed[0] + rDestroyed[1] + rDestroyed[2];
        sb.append(String.format("  처치한 침략자 : %d  (정찰대 %d, 마을 %d, 요새 %d)%n", killed, rDestroyed[0], rDestroyed[1], rDestroyed[2]));
        int diff = inv - rInvadersStart;
        sb.append(String.format("  섬 위 침략자  : %d -> %d  (%s)%n", rInvadersStart, inv, diff < 0 ? (-diff) + " 줄어듦 - 밀어내는 중!" : diff == 0 ? "그대로" : diff + " 늘어남"));
        sb.append(String.format("  황폐          : 막음 %d / 예상 %d 곳, 새로 생김 %d  (남은 더미 %d)%n", rPrevented, blightThreat.size(), rBlight, blightPool));
        if (rNativesLost + rPresenceLost > 0) sb.append(String.format("  잃은 것       : 원주민 %d, 존재 %d%n", rNativesLost, rPresenceLost));
        int nextAt = terrorLevel() == 1 ? c("terror_level2_at") : terrorLevel() == 2 ? c("terror_level3_at") : -1;
        sb.append(String.format("  공포          : 이번 라운드 +%d%s, 다음 공포 카드까지 %d 남음  %s%n", rFear,
                rTerror > 0 ? " (공포 카드 " + rTerror + "장 획득!)" : "", fearCap - fear, bar(fear, fearCap)));
        sb.append("  공포 단계     : ").append(terrorLevel())
          .append(nextAt > 0 ? " (공포 카드 " + (nextAt - terrorEarned) + "장 더 모으면 단계 " + (terrorLevel() + 1) + ")" : " (최고 단계)")
          .append(", 공포 카드 덱 남은 ").append(terrorDeck.size()).append("장 (모두 얻으면 승리)\n");
        String goal; int remain;
        switch (terrorLevel()) {
            case 1: goal = "침략자 전부 제거"; remain = inv; break;
            case 2: goal = "마을·요새 전부 제거"; remain = bld; break;
            default: goal = "요새 전부 제거"; remain = forts;
        }
        sb.append("  승리까지      : ").append(goal).append(" - ").append(remain).append("개 남음");
        if (terrorLevel() < 3) {
            int nxt = terrorLevel() == 1 ? bld : forts;
            sb.append(" (공포 단계가 오르면 ").append(terrorLevel() == 1 ? "마을·요새" : "요새").append(" ").append(nxt).append("개만 처리하면 됨)");
        }
        sb.append("\n  남은 시간     : 침략자 카드 ").append(invaderDeck.size()).append("장 (약 ").append(invaderDeck.size()).append(" 라운드)\n");
        sb.append("##################################");
        io.println(sb.toString());
        io.pause();
    }
    static String bar(int v, int max) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < max; i++) b.append(i < v ? "#" : ".");
        return b.append("]").toString();
    }

    void showBoard() {
        io.println("");
        if (io.visual()) { io.println("===== 라운드 " + round + " ====="); return; }
        io.println("=============== 라운드 " + round + " ===============");
        io.println(String.format("공포 %d/%d | 공포 단계 %d (획득한 공포카드 %d, 남은 %d) | 황폐 더미 %d",
                fear, fearCap, terrorLevel(), terrorEarned, terrorDeck.size(), blightPool));
        io.println(String.format("침략 트랙 - 약탈: %s | 건설: %s | 다음 탐험 단계 %s (남은 카드 %d)",
                slotText(ravageSlot), slotText(buildSlot), invaderDeck.isEmpty() ? "-" : nextStage(), invaderDeck.size()));
        io.println("승리 조건(현재): " + winText());
        if (adversary != null || scenarioDef != null)
            io.println("적대 세력: " + (adversary != null ? adversary.name + " " + adversaryLevel + "단계" : "없음") + " | 시나리오: " + (scenarioDef != null ? scenarioDef.name : "없음")
                    + (lossText().isEmpty() ? "" : " | 특수 패배: " + lossText()));
        if (!io.drawsMap()) io.println(renderMap(Collections.<Integer>emptySet()));
        io.println(forecast());
    }
    String nextStage() { return deckStage.isEmpty() ? "-" : String.valueOf(deckStage.get(0)); }

    /** 적대 세력(단계 포함) 또는 시나리오 규칙을 등록. cfg 증감은 Main 에서 미리 적용된다. */
    void addRules(RuleDef r, int level) {
        if (r.kind.equals("adversary")) { adversary = r; adversaryLevel = level; if (r.escalation != null) escalations.add(r.escalation); }
        else scenarioDef = r;
        for (int i : r.active(level)) {
            String sp = r.spec.get(i); int c = sp.indexOf(':');
            String type = sp.substring(0, c), rest = sp.substring(c + 1);
            switch (type) {
                case "cfg": break;
                case "setup": setupEffects.add(rest); break;
                case "round": roundEffects.add(rest); break;
                case "escalation": escalations.add(rest); break;
                case "rule": case "loss": { String[] p = rest.split(":"); rules.put((type.equals("loss") ? "loss_" : "") + p[0], Integer.parseInt(p[1])); break; }
                default: throw new IllegalStateException(r.name + ": 알 수 없는 규칙 종류 " + type);
            }
            ruleNotes.add((r.kind.equals("adversary") ? r.name + " " + r.lv.get(i) + "단계: " : r.name + ": ") + r.text.get(i));
        }
    }

    // ---------------------------------------------------------------- 설정
    void setup(List<LandDef> map, List<int[]> links, List<SpiritDef> chosen, List<CardDef> allCards, List<TerrorDef> terrors, List<StageDef> stages, List<EventDef> events) {
        // 정령 1명당 섬판 1장. 섬판이 모자라면 있는 만큼만 사용
        TreeSet<Integer> avail = new TreeSet<>(); for (LandDef d : map) avail.add(d.board);
        List<Integer> used = new ArrayList<>();
        for (int b : avail) if (used.size() < Math.max(1, chosen.size())) used.add(b);
        boards = used.size();
        int rowOff = 0;
        for (int b : used) {
            int h = 0;
            for (LandDef d : map) if (d.board == b) {
                Land l = new Land(d, chosen.size()); l.row = d.row < 0 ? -1 : d.row + rowOff; l.col = d.col;
                lands.add(l); byId.put(l.id, l); h = Math.max(h, d.row + 1);
            }
            rowOff += h;
        }
        for (int[] k : links) if (byId.containsKey(k[0]) && byId.containsKey(k[1])) {
            Land a = byId.get(k[0]), b = byId.get(k[1]);
            if (!a.adj.contains(b.id)) a.adj.add(b.id);
            if (!b.adj.contains(a.id)) b.adj.add(a.id);
        }
        for (Land l : lands) for (int a : l.adj) if (!byId.containsKey(a)) throw new IllegalStateException("땅 " + l.id + "의 인접 땅 " + a + " 이 없습니다.");
        Map<String, CardDef> cards = new HashMap<>();
        for (CardDef cd : allCards) cards.put(cd.id, cd);
        for (int i = 0; i < chosen.size(); i++) {
            Spirit s = new Spirit(i, chosen.get(i));
            for (String id : s.def.startCards) {
                CardDef cd = cards.get(id);
                if (cd == null) throw new IllegalStateException(s.def.name + " 의 시작 카드 '" + id + "' 가 cards.txt 에 없습니다.");
                s.hand.add(cd);
            }
            spirits.add(s);
            int myBoard = used.get(Math.min(i, used.size() - 1));
            for (String st : s.def.start) {
                Land best = null;
                for (Land l : lands) if (l.def.board == myBoard && matchesCard(l, st)) best = l;
                if (best == null) for (Land l : lands) if (matchesCard(l, st)) best = l;
                if (best == null) best = lands.get(lands.size() - 1);
                best.presence[i]++;
            }
            s.energy = c("start_energy");
        }
        for (CardDef cd : allCards) {
            if (cd.type.equals("minor")) minorDeck.add(cd); else if (cd.type.equals("major")) majorDeck.add(cd);
        }
        Collections.shuffle(minorDeck, rnd); Collections.shuffle(majorDeck, rnd);
        List<TerrorDef> t = new ArrayList<>(terrors); Collections.shuffle(t, rnd);
        for (int i = 0; i < Math.min(c("terror_cards"), t.size()); i++) terrorDeck.add(t.get(i));
        stages.sort(Comparator.comparingInt(s -> s.stage));
        for (StageDef st : stages) {
            List<String> pool = new ArrayList<>(st.cards); if (st.shuffle) Collections.shuffle(pool, rnd);
            int skip = st.stage == 1 ? Math.min(rule("deck_short"), Math.max(0, st.draw - 1)) : 0;
            for (int i = skip; i < Math.min(st.draw, pool.size()); i++) { invaderDeck.add(pool.get(i)); deckStage.add(st.stage); }
        }
        allEvents.addAll(events);
        if (c("events") > 0) { eventDeck.addAll(events); Collections.shuffle(eventDeck, rnd); }
        fearCap = Math.max(1, cfg.getOrDefault("fear_base", 0) + c("fear_per_spirit") * spirits.size());
        blightPool = c("blight_base") + c("blight_per_spirit") * spirits.size();
    }

    // ---------------------------------------------------------------- 진행
    /** 화면 표시용 상태 복사본. 반드시 게임 스레드에서 호출 (ask/println 안에서). */
    public Snapshot snapshot() { return Snapshot.of(this); }

    public List<String> spiritNames() { List<String> n = new ArrayList<>(); for (Spirit s : spirits) n.add(s.def.name); return n; }

    public void run() {
        io.game = this;
        io.help = this::helpText;
        io.map = () -> renderMap(Collections.<Integer>emptySet()) + "\n" + forecast();
        if (scenario) { tut("scenario", Tutorial.SCENARIO_INTRO); tutorialShown.add("intro"); }
        else tut("intro", Tutorial.INTRO);
        if (!ruleNotes.isEmpty()) {
            io.println("\n-- 이번 판 특별 규칙 --");
            for (String n : ruleNotes) io.println("  * " + n);
            if (!escalations.isEmpty() && adversary != null) io.println("  * 침략 확대 (2단계 침략자 카드가 뒤집힐 때마다): " + adversary.escalationText);
        }
        for (String e : setupEffects) apply(e, null, null);
        io.println("\n게임 시작! 침략자들이 섬에 처음 상륙합니다.");
        String first = invaderDeck.remove(0); deckStage.remove(0);
        explore(first);
        buildSlot = first;
        while (!over) {
            round++;
            phase = "board";
            startRoundStats();
            showBoard();
            tut("board", Tutorial.BOARD);
            if (scenario && round <= Tutorial.SCENARIO_ROUNDS.length) tut("sc" + round, Tutorial.SCENARIO_ROUNDS[round - 1]);
            if (!roundEffects.isEmpty()) { io.println("\n-- 라운드 시작 효과 --"); for (String e : roundEffects) apply(e, null, null); }
            for (Spirit s : spirits) { if (over) break; spiritPhase(s); }
            if (over) break;
            resolvePowers(true);
            if (checkEnd()) break;
            invaderPhase();
            if (checkEnd()) break;
            resolvePowers(false);
            if (checkEnd()) break;
            cleanup();
            roundSummary();
        }
        io.println("");
        io.println("############ " + (won ? "승리!" : "패배...") + " ############");
        if (scenario) { String t = won ? Tutorial.SCENARIO_WIN : Tutorial.SCENARIO_LOSE; io.println(io.visual() ? Tutorial.forScreen("end", t) : t); }
        io.println(result);
        if (!io.drawsMap()) io.println(renderMap(Collections.<Integer>emptySet()));
        io.println("-- 결과 요약 (난이도 " + difficultyName + ") --");
        io.println("  진행 라운드: " + round);
        io.println("  얻은 공포 합계: " + totalFearGained + " / 획득한 공포 카드: " + terrorEarned + " / 최종 공포 단계: " + terrorLevel());
        io.println("  남은 황폐 더미: " + blightPool + " / 섬 위 황폐: " + lands.stream().mapToInt(l -> l.blight).sum());
        io.println("  파괴한 침략자: " + invadersDestroyed);
        for (Spirit s : spirits) io.println("  " + s.def.name + ": 섬 위 존재 " + lands.stream().mapToInt(l -> l.presence[s.idx]).sum()
                + ", 카드 " + (s.hand.size() + s.discard.size() + s.played.size()) + "장");
    }

    void cleanup() {
        for (Spirit s : spirits) {
            s.discard.addAll(s.played); s.played.clear(); s.elems.clear();
            s.giftElems.clear(); s.haste = false; s.resolved.clear();
        }
        for (Land l : lands) { l.defend = 0; l.shelter = false; l.ambush = false; l.strife = Math.min(l.strife, l.invaders()); }
    }

    // ---------------------------------------------------------------- 정령 단계
    void spiritPhase(Spirit s) {
        current = s;
        io.println("\n----- " + s.def.name + " 의 차례 -----");
        if (!io.visual()) io.println(spiritStatus(s));
        // 성장
        List<String> opts = new ArrayList<>();
        for (String g : s.def.growth) opts.add(growthText(g));
        phase = "growth";
        tut("growth", Tutorial.GROWTH);
        double[] gs = new double[opts.size()]; String[] gr = new String[opts.size()];
        for (int i = 0; i < opts.size(); i++) { gs[i] = growthScore(s, s.def.growth.get(i)); gr[i] = growthReason(s, s.def.growth.get(i)); }
        Io.Ask ga = new Io.Ask("성장 방식을 고르세요:");
        ga.labels.addAll(opts); ga.scores = gs; ga.reasons = gr; ga.kind = Io.KIND_GROWTH;
        int g = io.ask(ga);
        for (String act : s.def.growth.get(g).split(",")) { doGrowth(s, act.trim()); if (over) return; }
        // 에너지
        s.energy += s.income();
        io.println(s.def.name + " 에너지 +" + s.income() + " -> " + s.energy);
        // 카드 사용
        phase = "play";
        tut("play", Tutorial.PLAY);
        s.extraPlays = s.nextExtraPlays; s.nextExtraPlays = 0;
        int plays = s.plays() + s.extraPlays;
        if (s.extraPlays > 0) io.println("동료의 도움으로 이번 턴 카드 사용 +" + s.extraPlays);
        while (plays > 0) {
            List<CardDef> afford = new ArrayList<>();
            Io.Ask a = new Io.Ask(String.format("사용할 카드 (에너지 %d, 남은 사용 횟수 %d):", s.energy, plays));
            a.kind = Io.KIND_CARD; a.ids = new ArrayList<>();
            List<Double> sc = new ArrayList<>(); List<String> rs = new ArrayList<>();
            for (CardDef cd : s.hand) if (cd.cost <= s.energy) {
                afford.add(cd); a.labels.add(cd.describe()); a.ids.add(cd.id);
                String[] why = new String[1]; sc.add(cardScore(s, cd, why)); rs.add(why[0]);
            }
            if (afford.isEmpty()) { io.println("에너지로 낼 수 있는 카드가 없습니다."); break; }
            a.scores = sc.stream().mapToDouble(Double::doubleValue).toArray(); a.reasons = rs.toArray(new String[0]);
            a.skipLabel = "그만 고르기"; a.skipReason = "지금 낼 만한 카드가 없습니다. 남은 에너지는 다음 턴으로 이월됩니다.";
            int pick = io.ask(a);
            if (pick < 0) break;
            CardDef cd = afford.get(pick);
            s.hand.remove(cd); s.played.add(cd); s.energy -= cd.cost; plays--;
        }
        s.recomputeElements();
        if (io.visual()) {
            // 화면용 한 줄 요약: 낸 카드와 선천 능력 발동 단계 (자세한 단계는 '정령' 버튼)
            List<String> pl = new ArrayList<>(), inn = new ArrayList<>();
            for (CardDef cd : s.played) pl.add(cd.name);
            for (InnateDef in : s.def.innates) { int n = innateLevels(s, in); inn.add(in.name + (n == 0 ? " 발동 안 함" : " " + n + "단계")); }
            io.println("낸 카드: " + (pl.isEmpty() ? "없음" : String.join(", ", pl)) + " / 원소 " + Data.elemText(s.elems) + " / 선천 능력: " + String.join(", ", inn));
            return;
        }
        io.println("이번 턴 원소: " + Data.elemText(s.elems));
        for (InnateDef in : s.def.innates) io.println(innateDetail(s, in, "  "));
    }

    /** 원소 조건을 앞에서부터 연속으로 채운 단계 수 (해결할 때도 이 단계까지만 발동). */
    int innateLevels(Spirit s, InnateDef in) {
        int n = 0; for (Map<String, Integer> r : in.req) { if (!s.meets(r)) break; n++; }
        return n;
    }
    /** 선천 능력 이름, 발동 단계, 단계별 효과와 충족 여부, 부족한 원소. */
    String innateDetail(Spirit s, InnateDef in, String ind) {
        int n = innateLevels(s, in);
        StringBuilder sb = new StringBuilder(ind + "선천 능력 [" + (in.fast ? "빠름" : "느림") + "] " + in.name + " - "
                + (n == 0 ? "발동 안 함" : n + "단계까지 발동") + " (범위 " + in.range + ", 대상 " + targetText(in.target) + ")");
        for (int i = 0; i < in.req.size(); i++) {
            sb.append("\n").append(ind).append("  ").append(i < n ? "[O] " : "[ ] ").append(i + 1).append("단계 ")
              .append(Data.elemText(in.req.get(i))).append(" : ").append(in.text.get(i));
            if (i >= n) {
                List<String> lack = new ArrayList<>();
                for (Map.Entry<String, Integer> e : in.req.get(i).entrySet()) { int have = s.elems.getOrDefault(e.getKey(), 0); if (have < e.getValue()) lack.add(e.getKey() + (e.getValue() - have)); }
                if (!lack.isEmpty()) sb.append("  (부족: ").append(String.join(" ", lack)).append(")");
            }
        }
        return sb.toString();
    }
    String innateEffects(Spirit s, InnateDef in) {
        List<String> t = new ArrayList<>();
        for (int i = 0; i < innateLevels(s, in); i++) t.add(in.text.get(i));
        return String.join(" + ", t);
    }

    String spiritStatus(Spirit s) {
        StringBuilder sb = new StringBuilder();
        sb.append(s.def.name).append(" - ").append(s.def.desc).append("\n");
        sb.append("  에너지 ").append(s.energy).append(" | 수입 ").append(s.income()).append(" | 카드 사용 ").append(s.plays()).append("\n");
        sb.append("  에너지 트랙: ").append(trackText(s.def.energyTrack, s.energyRevealed)).append("\n");
        sb.append("  카드 트랙:   ").append(trackText(s.def.playsTrack, s.playsRevealed)).append("\n");
        sb.append("  손패: ");
        for (CardDef cd : s.hand) sb.append("\n    ").append(cd.describe());
        sb.append("\n  버린 카드: ");
        for (CardDef cd : s.discard) sb.append(cd.name).append(" ");
        for (InnateDef in : s.def.innates) {
            sb.append("\n  선천 능력 [").append(in.fast ? "빠름" : "느림").append("] ").append(in.name)
              .append(" 범위 ").append(in.range).append(", 대상 ").append(targetText(in.target));
            for (int i = 0; i < in.req.size(); i++) sb.append("\n    ").append(Data.elemText(in.req.get(i))).append(" : ").append(in.text.get(i));
        }
        return sb.toString();
    }
    static String trackText(List<TrackSlot> t, int revealed) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.size(); i++) sb.append(i <= revealed ? "[" + t.get(i) + "]" : " (" + t.get(i) + ")").append(" ");
        return sb.toString() + "  ([ ]=공개, ( )=존재로 덮임)";
    }
    String innateLevelText(Spirit s, InnateDef in) {
        int n = 0; for (Map<String, Integer> r : in.req) if (s.meets(r)) n++;
        n = innateLevels(s, in);
        return n == 0 ? "발동 불가" : n + "단계까지 발동 (" + (in.fast ? "빠름" : "느림") + ")";
    }

    static String growthText(String g) {
        List<String> out = new ArrayList<>();
        for (String a : g.split(",")) {
            String[] p = a.trim().split(":");
            switch (p[0]) {
                case "reclaim_all": out.add("버린 카드 전부 회수"); break;
                case "reclaim1": out.add("버린 카드 1장 회수"); break;
                case "gain_power": out.add("능력 카드 획득(소형/대형 선택)"); break;
                case "gain_minor": out.add("소형 능력 획득"); break;
                case "gain_major": out.add("대형 능력 획득"); break;
                case "presence": out.add("존재 배치(범위 " + p[1] + ")"); break;
                case "energy": out.add("에너지 +" + p[1]); break;
                default: out.add(a);
            }
        }
        return String.join(", ", out);
    }

    void doGrowth(Spirit s, String act) {
        String[] p = act.split(":");
        switch (p[0]) {
            case "reclaim_all": s.hand.addAll(s.discard); s.discard.clear(); io.println("버린 카드를 모두 회수했습니다."); break;
            case "reclaim1": {
                if (s.discard.isEmpty()) break;
                List<String> l = new ArrayList<>(); for (CardDef cd : s.discard) l.add(cd.name);
                CardDef cd = s.discard.remove(chooseCard("회수할 카드:", s.discard, l)); s.hand.add(cd); break;
            }
            case "gain_power": {
                int t = io.choose("어떤 능력을 얻을까요?", Arrays.asList("소형 능력 (싸고 가벼움)", "대형 능력 (강력, 카드 1장을 잊어야 함)"));
                gainPower(s, t == 1); break;
            }
            case "gain_minor": gainPower(s, false); break;
            case "gain_major": gainPower(s, true); break;
            case "energy": s.energy += Integer.parseInt(p[1]); break;
            case "presence": {
                int r = Integer.parseInt(p[1]);
                Land l = chooseLand(s, r, "presence", "any", "존재를 놓을 땅 (범위 " + r + "):");
                if (l != null) placePresence(s, l);
                break;
            }
            default: throw new IllegalStateException("알 수 없는 성장 동작: " + act);
        }
    }

    void gainPower(Spirit s, boolean major) {
        List<CardDef> deck = major ? majorDeck : minorDeck;
        int n = Math.min(c("power_draw"), deck.size());
        if (n == 0) { io.println("덱에 남은 카드가 없습니다."); return; }
        List<CardDef> drawn = new ArrayList<>(deck.subList(0, n));
        deck.subList(0, n).clear();
        List<String> l = new ArrayList<>(); for (CardDef cd : drawn) l.add(cd.describe());
        CardDef pick = drawn.remove(chooseCard("가져갈 카드를 고르세요:", drawn, l));
        s.hand.add(pick);
        deck.addAll(drawn); // 나머지는 덱 맨 아래로
        io.println(pick.name + " 획득!");
        if (major && c("major_forget") > 0) {
            List<CardDef> all = new ArrayList<>(); all.addAll(s.hand); all.addAll(s.discard); all.remove(pick);
            if (!all.isEmpty()) {
                List<String> names = new ArrayList<>(); for (CardDef cd : all) names.add(cd.name);
                CardDef f = all.get(chooseCard("대형 능력의 대가로 잊을 카드를 고르세요:", all, names));
                s.hand.remove(f); s.discard.remove(f);
                io.println(f.name + " 을(를) 잊었습니다.");
            }
        }
    }

    /** 카드 중 하나 고르기. 콘솔은 labels 목록, 그래픽 화면은 cards 로 카드 그림을 보여 준다. */
    int chooseCard(String prompt, List<CardDef> cards, List<String> labels) {
        Io.Ask a = new Io.Ask(prompt);
        a.labels.addAll(labels); a.kind = Io.KIND_PICK;
        a.cards = new ArrayList<>(); for (CardDef cd : cards) a.cards.add(Snapshot.card(cd));
        return io.ask(a);
    }

    void placePresence(Spirit s, Land l) {
        List<String> opts = new ArrayList<>(); List<Integer> kind = new ArrayList<>();
        if (s.energyRevealed < s.def.energyTrack.size() - 1) { opts.add("에너지 트랙에서 (공개: " + s.def.energyTrack.get(s.energyRevealed + 1) + ")"); kind.add(0); }
        if (s.playsRevealed < s.def.playsTrack.size() - 1) { opts.add("카드 트랙에서 (공개: " + s.def.playsTrack.get(s.playsRevealed + 1) + ")"); kind.add(1); }
        if (opts.isEmpty()) {
            List<Land> from = new ArrayList<>(); List<String> names = new ArrayList<>();
            for (Land x : lands) if (x.presence[s.idx] > 0 && x != l) { from.add(x); names.add(x.id + " " + x.def.name); }
            if (from.isEmpty()) return;
            Land f = from.get(io.choose("트랙이 비었습니다. 옮겨 올 존재가 있는 땅:", names));
            f.presence[s.idx]--; l.presence[s.idx]++;
            return;
        }
        double[] ts = new double[opts.size()]; String[] tr = new String[opts.size()];
        for (int i = 0; i < opts.size(); i++) {
            if (kind.get(i) == 1) { ts[i] = s.plays() < 2 ? 2 : 1; tr[i] = "카드를 한 번에 더 많이 낼 수 있게 됩니다. 카드 사용 수가 적을 때 우선."; }
            else { ts[i] = s.plays() < 2 ? 1 : 1.5; tr[i] = "매 턴 에너지 수입이 늘어 비싼 카드를 쓸 수 있게 됩니다."; }
        }
        int k = kind.get(io.choose("어느 트랙에서 존재를 가져올까요?", opts, ts, tr));
        if (k == 0) s.energyRevealed++; else s.playsRevealed++;
        l.presence[s.idx]++;
        io.println(s.def.name + " 의 존재가 [" + l.id + "] " + l.def.name + " 에 놓였습니다.");
    }

    // ---------------------------------------------------------------- 범위와 대상
    Set<Land> inRange(Spirit s, int range, String source) {
        int min = source.equals("sacred") ? 2 : 1;
        Map<Land, Integer> dist = new HashMap<>(); Deque<Land> q = new ArrayDeque<>();
        for (Land l : lands) if (l.presence[s.idx] >= min) { dist.put(l, 0); q.add(l); }
        while (!q.isEmpty()) {
            Land l = q.poll(); int d = dist.get(l);
            if (d >= range) continue;
            for (int a : l.adj) { Land n = byId.get(a); if (!dist.containsKey(n)) { dist.put(n, d + 1); q.add(n); } }
        }
        return new LinkedHashSet<>(sortById(dist.keySet()));
    }
    List<Land> sortById(Collection<Land> c) { List<Land> l = new ArrayList<>(c); l.sort(Comparator.comparingInt(x -> x.id)); return l; }

    boolean matchesTarget(Land l, String target) {
        for (String a : target.split("/")) {
            if (a.contains("&")) {
                boolean all = true; for (String b : a.split("&")) if (!matchesTarget(l, b)) all = false;
                if (all) return true; continue;
            }
            switch (a) {
                case "beasts": if (l.beasts > 0) return true; break;
                case "wilds": if (l.wilds > 0) return true; break;
                case "disease": if (l.disease > 0) return true; break;
                case "strife": if (l.strife > 0) return true; break;
                case "ravage": if (ravageSlot != null && matchesCard(l, ravageSlot)) return true; break;
                case "build": if (buildSlot != null && matchesCard(l, buildSlot)) return true; break;
                case "grove": if (isGrove(l)) return true; break;
                case "presence": if (sumPresence(l) > 0) return true; break;
                case "nobuilding": if (!l.hasBuilding()) return true; break;
                case "any": return true;
                case "invaders": if (l.invaders() > 0) return true; break;
                case "natives": if (l.natives > 0) return true; break;
                case "blight": if (l.blight > 0) return true; break;
                case "noblight": if (l.blight == 0) return true; break;
                case "coastal": if (l.def.coastal) return true; break;
                case "inland": if (!l.def.coastal) return true; break;
                case "building": if (l.hasBuilding()) return true; break;
                default: if (l.def.terrain.equals(a)) return true;
            }
        }
        return false;
    }

    Land chooseLand(Spirit s, int range, String source, String target, String prompt) {
        List<Land> cand = new ArrayList<>();
        for (Land l : inRange(s, range, source)) if (matchesTarget(l, target)) cand.add(l);
        return pickLand(cand, prompt);
    }
    Land pickLand(List<Land> cand, String prompt) { return pickLand(cand, prompt, this::targetScore); }
    Land pickLand(List<Land> cand, String prompt, java.util.function.ToDoubleFunction<Land> score) {
        if (cand.isEmpty()) { io.println("  (대상으로 삼을 수 있는 땅이 없습니다)"); return null; }
        Set<Integer> mark = new HashSet<>(); for (Land l : cand) mark.add(l.id);
        if (!io.drawsMap()) io.println(renderMap(mark));
        Io.Ask a = new Io.Ask(io.visual() ? prompt : prompt + "  (지도의 땅 번호를 입력, >> 표시가 선택 가능)");
        a.kind = Io.KIND_LAND; a.names = new ArrayList<>();
        a.keys = new ArrayList<>(); a.scores = new double[cand.size()]; a.reasons = new String[cand.size()];
        for (int i = 0; i < cand.size(); i++) {
            Land l = cand.get(i); a.names.add(l.def.name);
            a.keys.add(l.id); a.labels.add(landLine(l).replace("\n      ", " :: "));
            a.scores[i] = score.applyAsDouble(l); a.reasons[i] = landReason(l);
        }
        return cand.get(io.ask(a));
    }
    /** 아직 이번 라운드 침략자 단계가 오지 않았는지 (슬롯이 '이번 턴'을 뜻하는지). */
    boolean beforeInvaders() { return !phase.equals("slow"); }
    /** 약탈 피해: 분열 토큰 수만큼 가장 센 침략자가 빠지고, 규칙에 따라 추가 피해. */
    int ravageDamage(Land l, int extraTowns) {
        List<Integer> d = new ArrayList<>();
        for (int i = 0; i < l.forts; i++) d.add(c("fort_dmg"));
        for (int i = 0; i < l.towns + extraTowns; i++) d.add(c("town_dmg"));
        for (int i = 0; i < l.explorers; i++) d.add(c("explorer_dmg"));
        int skip = Math.min(l.strife, d.size()), sum = 0;
        for (int i = skip; i < d.size(); i++) sum += d.get(i);
        if (sum > 0 && l.blight > 0) sum += rule("ravage_blighted");
        return sum;
    }
    boolean isGrove(Land l) { return rule("grove") > 0 && l.id % 10 == rule("grove"); }
    boolean buildBlocked(Land l) { return l.skipBuild || l.disease > 0; }

    /** 2턴 앞까지 보는 땅 평가. reasons 가 null 이 아니면 이유를 채운다. */
    double lookahead(Land l, List<String> reasons) {
        double t = threat(l);
        if (l.invaders() == 0) return t;
        String now = beforeInvaders() ? "이번 턴" : "다음 턴", next = beforeInvaders() ? "다음 턴" : "그다음 턴";
        int th = c("blight_damage");
        boolean ravNow = ravageSlot != null && matchesCard(l, ravageSlot) && !l.skipRavage;
        boolean bldNow = buildSlot != null && matchesCard(l, buildSlot) && !buildBlocked(l);
        if (ravNow) {
            int d = Math.max(0, ravageDamage(l, 0) - l.defend);
            t += 2;
            if (d >= th) { t += 1.5; if (reasons != null) reasons.add(now + " 약탈 예정, 피해 " + d + "로 황폐가 생김" + (l.blight > 0 ? " (이미 황폐가 있어 번짐!)" : "")); }
            else if (reasons != null) reasons.add(now + " 약탈 예정 (피해 " + d + ")");
        }
        if (bldNow) {
            int nextDmg = ravageDamage(l, l.towns <= l.forts ? 1 : 0) + (l.towns <= l.forts ? 0 : c("fort_dmg"));
            t += 1.5;
            if (reasons != null) {
                String what = l.towns <= l.forts ? "마을" : "요새";
                reasons.add(now + " " + what + " 건설 예정 -> " + next + "에 이 땅이 약탈되며 예상 피해 " + nextDmg + (nextDmg >= th ? " (황폐 위험)" : ""));
                if (l.towns + l.forts == 0) reasons.add("지금은 정찰대뿐이라, 정찰대를 없애면 건설과 " + next + " 약탈이 함께 사라짐");
            }
            if (l.towns + l.forts == 0) t += 1;
        }
        if (!ravNow && !bldNow && reasons != null) reasons.add("당장 약탈/건설 예정은 없음 (위협도 " + (int) threat(l) + ")");
        return t;
    }
    double targetScore(Land l) { return lookahead(l, null); }
    String landReason(Land l) {
        List<String> r = new ArrayList<>();
        lookahead(l, r);
        if (l.natives > 0) r.add("지켜야 할 원주민 " + l.natives + "명");
        if (l.invaders() == 0) r.add("침략자는 없음 (존재/방어 목적이면 무난)");
        return String.join("; ", r);
    }
    /** 자동 플레이용 위협도: 침략자가 많고 원주민/존재가 있는 땅일수록 높다. */
    static double threat(Land l) {
        double t = l.explorers + 2.0 * l.towns + 3.0 * l.forts;
        if (t > 0) t += 0.5 * l.natives + l.blight * 0.5;
        return t;
    }

    // ---------------------------------------------------------------- 능력 해결
    void resolvePowers(boolean fast) {
        phase = fast ? "fast" : "slow";
        io.println("\n====== " + (fast ? "빠른" : "느린") + " 능력 단계 ======");
        tut(phase, fast ? Tutorial.FAST : Tutorial.SLOW);
        boolean again = true;
        while (again && !over) {
          again = false;
          for (Spirit s : spirits) {
            if (over) break;
            current = s;
            boolean now = fast && s.haste;
            List<Object> pending = new ArrayList<>();
            for (CardDef cd : s.played) if ((cd.fast == fast || now) && !s.resolved.contains(cd)) pending.add(cd);
            for (InnateDef in : s.def.innates) if ((in.fast == fast || now) && !s.resolved.contains(in) && !in.req.isEmpty() && s.meets(in.req.get(0))) pending.add(in);
            if (!pending.isEmpty()) again = true;
            if (now && pending.stream().anyMatch(o -> o instanceof CardDef ? !((CardDef) o).fast : !((InnateDef) o).fast))
                io.println("  (" + s.def.name + " 은(는) 동료의 도움으로 느린 능력도 지금 해결합니다)");
            while (!pending.isEmpty() && !over) {
                List<String> names = new ArrayList<>();
                for (Object o : pending) names.add(o instanceof CardDef ? "카드: " + ((CardDef) o).name + " - " + ((CardDef) o).text
                        : "선천 능력: " + ((InnateDef) o).name + " (" + innateLevels(s, (InnateDef) o) + "단계) - " + innateEffects(s, (InnateDef) o));
                double[] os = new double[pending.size()]; String[] orr = new String[pending.size()];
                for (int i = 0; i < pending.size(); i++) {
                    Object x = pending.get(i);
                    boolean mv = x instanceof CardDef && (((CardDef) x).effect.contains("push") || ((CardDef) x).effect.contains("gather"));
                    os[i] = mv ? 2 : 1;
                    orr[i] = mv ? "밀어내기/끌어오기를 먼저 해 두면 다음 능력의 피해를 한곳에 모을 수 있음" : "순서는 크게 상관없음";
                }
                Object o = pending.remove(io.choose(s.def.name + " - 해결할 능력 순서를 고르세요:", names, os, orr));
                s.resolved.add(o);
                if (o instanceof CardDef) resolveCard(s, (CardDef) o); else resolveInnate(s, (InnateDef) o);
                checkEnd();
            }
          }
        }
    }

    void resolveCard(Spirit s, CardDef cd) {
        io.println("\n>> " + cd.name + " : " + cd.text);
        Spirit ally = null; Land l = null;
        if (cd.target.equals("spirit")) { ally = chooseSpirit(s, cd); }
        else { l = chooseLand(s, cd.range, cd.source, cd.target, "대상 땅을 고르세요:"); if (l == null) return; }
        // 원소 강화: "대신" 효과가 충족되면 기본 효과를 바꾸고, "추가" 효과는 더한다
        String base = cd.effect; List<String> extra = new ArrayList<>();
        for (String[] bn : cd.bonuses) {
            boolean ok = bn[0].equals("동료") ? ally != null && ally != s : s.meets(Data.elements(bn[0]));
            if (!ok) continue;
            if (bn[2].equals("replace")) { base = bn[1]; io.println("  원소 조건 " + bn[0] + " 충족! 효과가 강해집니다: " + effectText(bn[1])); }
            else { extra.add(bn[1]); io.println("  " + (bn[0].equals("동료") ? "동료를 도왔습니다! " : "원소 조건 " + bn[0] + " 충족! ") + "추가 효과: " + effectText(bn[1])); }
        }
        allyCtx = ally;
        apply(base, s, l);
        for (String e : extra) apply(e, s, l);
        allyCtx = null;
    }

    Spirit allyCtx;
    Spirit chooseSpirit(Spirit caster, CardDef cd) {
        if (spirits.size() == 1) return caster;
        List<String> names = new ArrayList<>(); double[] sc = new double[spirits.size()]; String[] rs = new String[spirits.size()];
        for (int i = 0; i < spirits.size(); i++) {
            Spirit x = spirits.get(i);
            names.add(x.def.name + (x == caster ? " (자신)" : "") + " - 에너지 " + x.energy + ", 손패 " + x.hand.size() + "장, 버린 카드 " + x.discard.size() + "장");
            long slow = x.played.stream().filter(c -> !c.fast).count();
            sc[i] = (x == caster ? 0 : 1) + (cd.effect.contains("s_haste") ? slow : 0) + (x.energy < 2 ? 0.5 : 0);
            rs[i] = x == caster ? "자신에게 쓰면 '동료' 추가 효과가 없음" : "다른 정령을 도우면 '동료' 추가 효과까지 받음" + (slow > 0 && cd.effect.contains("s_haste") ? " (느린 카드 " + slow + "장을 먼저 쓰게 됨)" : "");
        }
        return spirits.get(io.choose("대상 정령을 고르세요:", names, sc, rs));
    }

    void resolveInnate(Spirit s, InnateDef in) {
        io.println("\n>> 선천 능력 " + in.name + " : " + innateEffects(s, in));
        if (!io.visual()) {
            io.println("  이번 턴 원소: " + Data.elemText(s.elems));
            io.println(innateDetail(s, in, "  "));
        }
        Land l = chooseLand(s, in.range, in.source, in.target, "대상 땅을 고르세요:");
        if (l == null) { io.println("  " + in.name + " 은(는) 대상이 없어 효과가 없습니다."); return; }
        io.println("  대상: [" + l.id + "] " + l.def.name);
        int n = innateLevels(s, in);
        for (int i = 0; i < n; i++) {
            io.println("  -> " + (i + 1) + "단계 발동: " + in.text.get(i));
            apply(in.effect.get(i), s, l);
        }
        if (!io.visual()) io.println("  " + in.name + " 결과: " + landLine(l).replace("\n      ", " :: "));
    }

    /** 효과 문자열을 해결한다. s 는 null 일 수 있다(공포 카드). */
    void apply(String effect, Spirit s, Land l) {
        for (String op : effect.split(";")) {
            op = op.trim(); if (op.isEmpty() || over) continue;
            String[] p = op.split(":");
            switch (p[0]) {
                case "pick": case "all": {
                    // pick:대상조건:효과...  /  all:대상조건:효과...
                    String filter = p[1];
                    String rest = op.substring(p[0].length() + p[1].length() + 2);
                    List<Land> cand = new ArrayList<>();
                    for (Land x : lands) if (matchesTarget(x, filter)) cand.add(x);
                    if (p[0].equals("all")) { for (Land x : cand) apply(rest, s, x); }
                    else { Land x = pickLand(cand, "효과를 적용할 땅을 고르세요 (" + targetText(filter) + "):"); if (x != null) apply(rest, s, x); }
                    break;
                }
                case "top": {
                    // top:조건:효과  섬판마다 조건에 맞는 땅 중 침략자가 가장 강한 땅 하나 (침략자가 고름, 동점이면 번호가 작은 땅)
                    String rest = op.substring(p[0].length() + p[1].length() + 2);
                    for (int b : boardIds()) {
                        Land best = null;
                        for (Land x : lands) if (x.def.board == b && matchesTarget(x, p[1]) && (best == null || strength(x) > strength(best))) best = x;
                        if (best != null) { io.println("  섬판 " + b + ": [" + best.id + "] " + best.def.name); apply(rest, s, best); }
                    }
                    break;
                }
                case "add": {
                    int n = Integer.parseInt(p[2]); l.add(p[1], n);
                    io.println("  [" + l.id + "] " + kindName(p[1]) + " +" + n); break;
                }
                case "beast_strike": {
                    if (l.beasts == 0) { io.println("  [" + l.id + "] 짐승이 없습니다."); break; }
                    io.println("  [" + l.id + "] 짐승 " + l.beasts + "마리가 침략자를 덮칩니다."); damage(l, l.beasts * c("beast_damage")); break;
                }
                case "damage_per_native": {
                    int d = l.natives * Integer.parseInt(p[1]);
                    io.println("  [" + l.id + "] 원주민 " + l.natives + "명의 힘으로 피해 " + d); damage(l, d); break;
                }
                case "shelter": l.shelter = true; io.println("  [" + l.id + "] 이번 라운드 원주민이 약탈 피해를 받지 않음"); break;
                case "native_first": l.ambush = true; io.println("  [" + l.id + "] 이번 라운드 약탈 전에 원주민이 먼저 반격"); break;
                case "downgrade": for (int i = 0; i < Integer.parseInt(p[1]); i++) downgrade(l); break;
                case "upgrade": for (int i = 0; i < Integer.parseInt(p[1]); i++) upgrade(l); break;
                case "blight": for (int i = 0; i < Integer.parseInt(p[1]) && !over; i++) addBlight(l, true); break;
                case "energy_all": {
                    int n = Integer.parseInt(p[1]);
                    for (Spirit x : spirits) { x.energy = Math.max(0, x.energy + n); }
                    io.println("  모든 정령 에너지 " + (n >= 0 ? "+" : "") + n); break;
                }
                case "fear_lose": { int n = Math.min(fear, Integer.parseInt(p[1])); fear -= n; io.println("  공포 -" + n + " (" + fear + "/" + fearCap + ")"); break; }
                case "energy_present": {
                    for (Spirit x : spirits) if (l.presence[x.idx] > 0) { x.energy += Integer.parseInt(p[1]); io.println("  " + x.def.name + " 에너지 +" + p[1] + " (이 땅에 존재가 있음)"); }
                    break;
                }
                case "s_energy": { Spirit t = ally(s); t.energy += Integer.parseInt(p[1]); io.println("  " + t.def.name + " 에너지 +" + p[1]); break; }
                case "s_plays": { Spirit t = ally(s); t.nextExtraPlays += Integer.parseInt(p[1]); io.println("  " + t.def.name + " 다음 턴 카드 사용 +" + p[1]); break; }
                case "s_haste": { Spirit t = ally(s); t.haste = true; io.println("  " + t.def.name + " 의 이번 턴 느린 능력이 빠르게 해결됩니다"); break; }
                case "s_elem": {
                    Spirit t = ally(s);
                    for (Map.Entry<String, Integer> e : Data.elements(p[1]).entrySet()) t.giftElems.merge(e.getKey(), e.getValue(), Integer::sum);
                    t.recomputeElements(); io.println("  " + t.def.name + " 이번 턴 원소 +" + p[1] + " -> " + Data.elemText(t.elems)); break;
                }
                case "s_reclaim": {
                    Spirit t = ally(s);
                    for (int i = 0; i < Integer.parseInt(p[1]) && !t.discard.isEmpty(); i++) {
                        List<String> l2 = new ArrayList<>(); double[] sc = new double[t.discard.size()];
                        for (int j = 0; j < t.discard.size(); j++) { l2.add(t.discard.get(j).name); sc[j] = t.discard.get(j).cost; }
                        CardDef cd = t.discard.remove(io.choose(t.def.name + " - 회수할 카드:", l2, sc, null)); t.hand.add(cd);
                        io.println("  " + t.def.name + " 이(가) " + cd.name + " 회수");
                    }
                    break;
                }
                case "damage": damage(l, Integer.parseInt(p[1])); break;
                case "damage_each": damageEach(l, Integer.parseInt(p[1])); break;
                case "native_strike": io.println("  원주민 " + l.natives + "명이 반격합니다."); damage(l, l.natives * c("native_damage")); break;
                case "fear": addFear(Integer.parseInt(p[1])); break;
                case "defend": l.defend += Integer.parseInt(p[1]); io.println("  [" + l.id + "] 방어 +" + p[1]); break;
                case "push": push(l, p[1], Integer.parseInt(p[2])); break;
                case "gather": gather(l, p[1], Integer.parseInt(p[2])); break;
                case "remove": removePieces(l, p[1], Integer.parseInt(p[2]), false); break;
                case "destroy": removePieces(l, p[1], Integer.parseInt(p[2]), true); break;
                case "add_native": l.natives += Integer.parseInt(p[1]); io.println("  [" + l.id + "] 원주민 +" + p[1]); break;
                case "remove_blight": {
                    int n = Math.min(l.blight, Integer.parseInt(p[1]));
                    l.blight -= n; blightPool += n; io.println("  [" + l.id + "] 황폐 -" + n + " (더미로 돌아감)"); break;
                }
                case "skip_build": l.skipBuild = true; io.println("  [" + l.id + "] 다음 건설 무효"); break;
                case "skip_ravage": l.skipRavage = true; io.println("  [" + l.id + "] 다음 약탈 무효"); break;
                case "energy": if (s != null) { s.energy += Integer.parseInt(p[1]); io.println("  에너지 +" + p[1]); } break;
                case "add_presence": if (s != null) for (int i = 0; i < Integer.parseInt(p[1]); i++) placePresence(s, l); break;
                default: throw new IllegalStateException("알 수 없는 효과: " + op);
            }
        }
    }

    Spirit ally(Spirit s) { return allyCtx != null ? allyCtx : s != null ? s : spirits.get(0); }
    List<Integer> boardIds() { TreeSet<Integer> b = new TreeSet<>(); for (Land l : lands) b.add(l.def.board); return new ArrayList<>(b); }
    static double strength(Land l) { return l.explorers + 2.0 * l.towns + 3.0 * l.forts - l.id * 0.001; }
    void downgrade(Land l) {
        if (l.forts > 0) { l.forts--; l.towns++; io.println("  [" + l.id + "] 요새 -> 마을"); }
        else if (l.towns > 0) { l.towns--; l.explorers++; io.println("  [" + l.id + "] 마을 -> 정찰대"); }
    }
    void upgrade(Land l) {
        if (l.towns > 0) { l.towns--; l.forts++; io.println("  [" + l.id + "] 마을 -> 요새"); }
        else if (l.explorers > 0) { l.explorers--; l.towns++; io.println("  [" + l.id + "] 정찰대 -> 마을"); }
    }

    List<String> kindsFor(String type) {
        switch (type) {
            case "invader": return Arrays.asList("explorer", "town");
            case "any_invader": return Arrays.asList("explorer", "town", "fort");
            default: return Collections.singletonList(type);
        }
    }

    void push(Land l, String type, int n) {
        for (int i = 0; i < n; i++) {
            List<String> kinds = new ArrayList<>();
            for (String k : kindsFor(type)) if (l.count(k) > 0) kinds.add(k);
            if (kinds.isEmpty()) return;
            Io.Ask ask = new Io.Ask("[" + l.id + "] 에서 밀어낼 말 (" + (i + 1) + "/" + n + "):");
            ask.labels.addAll(namesOf(kinds)); ask.skipLabel = "그만 밀어내기";
            ask.scores = new double[kinds.size()]; ask.reasons = new String[kinds.size()];
            for (int j = 0; j < kinds.size(); j++) {
                boolean nat = kinds.get(j).equals("native");
                ask.scores[j] = nat ? 0.5 : 1 + j; ask.reasons[j] = nat ? "원주민을 침략자 곁으로 보내 반격하게 할 수 있음" : "이 땅의 침략자를 줄여 약탈/건설 피해를 막음";
            }
            int k = io.ask(ask);
            if (k < 0) return;
            List<Land> adj = new ArrayList<>(); for (int a : l.adj) adj.add(byId.get(a));
            boolean nat = kinds.get(k).equals("native");
            Land to = pickLand(adj, kindName(kinds.get(k)) + " 을(를) 어디로 밀어낼까요?",
                    nat ? (x -> x.invaders() * 1.0) : (x -> -targetScore(x) - x.natives - sumPresence(x) - (x.blight > 0 ? 2 : 0)));
            l.add(kinds.get(k), -1); to.add(kinds.get(k), 1);
            io.println("  " + kindName(kinds.get(k)) + " : [" + l.id + "] -> [" + to.id + "]");
        }
    }

    void gather(Land l, String type, int n) {
        for (int i = 0; i < n; i++) {
            List<Land> src = new ArrayList<>(); List<String> kind = new ArrayList<>(); List<String> names = new ArrayList<>();
            for (int a : l.adj) {
                Land x = byId.get(a);
                for (String k : kindsFor(type)) if (x.count(k) > 0) { src.add(x); kind.add(k); names.add("[" + x.id + "] " + x.def.name + " 의 " + kindName(k)); }
            }
            if (src.isEmpty()) return;
            Io.Ask ask = new Io.Ask("[" + l.id + "] 로 끌어올 말 (" + (i + 1) + "/" + n + "):");
            ask.labels.addAll(names); ask.skipLabel = "그만 끌어오기";
            ask.scores = new double[names.size()]; ask.reasons = new String[names.size()];
            for (int j = 0; j < names.size(); j++) { ask.scores[j] = targetScore(src.get(j)); ask.reasons[j] = "위협이 큰 땅에서 끌어와 한곳에 모아 처리"; }
            int c = io.ask(ask);
            if (c < 0) return;
            src.get(c).add(kind.get(c), -1); l.add(kind.get(c), 1);
            io.println("  " + kindName(kind.get(c)) + " : [" + src.get(c).id + "] -> [" + l.id + "]");
        }
    }

    void removePieces(Land l, String type, int n, boolean destroy) {
        for (int i = 0; i < n; i++) {
            List<String> kinds = new ArrayList<>();
            for (String k : kindsFor(type)) if (l.count(k) > 0) kinds.add(k);
            if (kinds.isEmpty()) return;
            String k = kinds.size() == 1 ? kinds.get(0) : kinds.get(io.choose("제거할 말:", namesOf(kinds)));
            l.add(k, -1);
            io.println("  [" + l.id + "] " + kindName(k) + (destroy ? " 파괴" : " 제거"));
            if (destroy) { fearFor(k); if (Arrays.asList(KINDS).contains(k)) countKill(k); }
        }
    }
    static List<String> namesOf(List<String> kinds) { List<String> o = new ArrayList<>(); for (String k : kinds) o.add(kindName(k)); return o; }

    void fearFor(String kind) {
        if (kind.equals("town")) addFear(c("fear_town"));
        if (kind.equals("fort")) addFear(c("fear_fort"));
    }

    /** 피해를 탐욕적으로 배분: 처치 가능한 가장 큰 침략자부터. 남는 피해는 사라진다. */
    void damage(Land l, int dmg) {
        if (dmg <= 0 || l.invaders() == 0) { if (dmg > 0) io.println("  피해 " + dmg + " - 침략자가 없습니다."); return; }
        io.println("  [" + l.id + "] 침략자에게 피해 " + dmg);
        int[] hp = {c("explorer_hp"), c("town_hp"), c("fort_hp")};
        boolean progress = true;
        while (progress && dmg > 0) {
            progress = false;
            for (int i = 2; i >= 0; i--) {
                if (l.count(KINDS[i]) > 0 && dmg >= hp[i]) {
                    dmg -= hp[i]; l.add(KINDS[i], -1); fearFor(KINDS[i]); countKill(KINDS[i]);
                    io.println("    " + kindName(KINDS[i]) + " 파괴");
                    progress = true; break;
                }
            }
        }
    }

    void damageEach(Land l, int dmg) {
        int[] hp = {c("explorer_hp"), c("town_hp"), c("fort_hp")};
        io.println("  [" + l.id + "] 모든 침략자에게 각각 피해 " + dmg);
        for (int i = 0; i < 3; i++) if (dmg >= hp[i]) {
            int n = l.count(KINDS[i]);
            for (int j = 0; j < n; j++) { l.add(KINDS[i], -1); fearFor(KINDS[i]); countKill(KINDS[i]); }
            if (n > 0) io.println("    " + kindName(KINDS[i]) + " " + n + " 파괴");
        }
    }

    // ---------------------------------------------------------------- 공포
    void addFear(int n) {
        if (n <= 0) return;
        fear += n; totalFearGained += n; rFear += n;
        io.println("  공포 +" + n + " (" + fear + "/" + fearCap + ")");
        while (fear >= fearCap && !over) {
            fear -= fearCap;
            if (terrorDeck.isEmpty()) break;
            pendingTerror.add(terrorDeck.remove(0));
            terrorEarned++; rTerror++;
            io.println("  ** 공포 카드 획득! (총 " + terrorEarned + "장, 공포 단계 " + terrorLevel() + ")");
            if (terrorDeck.isEmpty()) { end(true, "공포 카드를 모두 획득했습니다. 침략자들이 섬을 버리고 떠납니다!"); }
        }
    }
    int terrorLevel() { return terrorEarned >= c("terror_level3_at") ? 3 : terrorEarned >= c("terror_level2_at") ? 2 : 1; }
    String winText() {
        switch (terrorLevel()) {
            case 1: return "섬에 침략자가 하나도 없으면 승리";
            case 2: return "섬에 마을/요새가 없으면 승리";
            default: return "섬에 요새가 없으면 승리";
        }
    }

    // ---------------------------------------------------------------- 침략자 단계
    void invaderPhase() {
        current = null;
        phase = "invader";
        io.println("\n====== 침략자 단계 ======");
        tut("invader", Tutorial.INVADER);
        if (!io.visual()) { io.println(forecast()); io.pause(); }
        // 이벤트 (첫 라운드 제외)
        if (round >= 2 && c("events") > 0 && !allEvents.isEmpty()) { drawEvent(); if (checkEnd()) return; }
        // 공포 카드
        while (!pendingTerror.isEmpty() && !over) {
            TerrorDef t = pendingTerror.remove(0);
            int lv = terrorLevel();
            io.println("\n공포 카드 [" + t.name + "] 단계 " + lv + ": " + t.text[lv - 1]);
            apply(t.effect[lv - 1], null, null);
            if (checkEnd()) return;
        }
        // 약탈 -> 건설 -> 탐험
        if (ravageSlot != null) { io.println("\n-- 약탈: " + slotText(ravageSlot)); for (Land l : lands) if (matchesCard(l, ravageSlot)) { ravage(l); if (over) return; } }
        if (buildSlot != null) { io.println("\n-- 건설: " + slotText(buildSlot)); for (Land l : lands) if (matchesCard(l, buildSlot)) build(l); }
        if (checkEnd()) return;
        if (invaderDeck.isEmpty()) {
            if (rule("win_deck_out") > 0) end(true, "마지막 침략자 카드까지 버텼습니다. 계절이 바뀌어 침략자들이 물러갑니다!");
            else end(false, "침략자 덱이 바닥났습니다. 시간 안에 섬을 지키지 못했습니다.");
            return;
        }
        String card = invaderDeck.remove(0);
        curStage = deckStage.remove(0);
        explore(card);
        if (curStage == 2 && !escalations.isEmpty()) {
            io.println("\n-- 침략 확대! (" + (adversary != null ? adversary.name : "규칙") + ") " + (adversary != null ? adversary.escalationText : ""));
            for (String e : escalations) apply(e, null, null);
            if (checkEnd()) return;
        }
        ravageSlot = buildSlot; buildSlot = card;
        io.pause();
    }

    boolean matchesCard(Land l, String card) {
        for (String t : card.split("\\+")) {
            t = t.trim();
            if (t.equals("해안") ? l.def.coastal : l.def.terrain.equals(t)) return true;
        }
        return false;
    }

    void explore(String card) {
        io.println("\n-- 탐험: " + slotText(card));
        List<Land> targets = new ArrayList<>();
        for (Land l : lands) {
            if (!matchesCard(l, card)) continue;
            boolean src = l.def.coastal || l.hasBuilding();
            for (int a : l.adj) if (byId.get(a).hasBuilding()) src = true;
            if (src) targets.add(l);
        }
        for (Land l : targets) {
            if (l.wilds > 0) { l.wilds--; io.println("  [" + l.id + "] " + l.def.name + " : 덤불에 막혀 탐험 실패 (덤불 1 제거)"); continue; }
            int n = 1 + (l.def.coastal ? rule("explore_coastal_extra") : 0);
            l.explorers += n; io.println("  [" + l.id + "] " + l.def.name + " 에 정찰대 " + n + " 도착");
        }
        if (targets.isEmpty()) io.println("  (탐험할 수 있는 땅이 없습니다)");
    }

    void build(Land l) {
        if (l.invaders() == 0) return;
        if (l.skipBuild) { l.skipBuild = false; io.println("  [" + l.id + "] 건설이 막혔습니다."); return; }
        if (l.disease > 0) { l.disease--; io.println("  [" + l.id + "] 열병이 돌아 건설이 막혔습니다. (열병 1 제거)"); return; }
        int times = rule("build_twice_at") > 0 && l.towns + l.forts >= rule("build_twice_at") ? 2 : 1;
        for (int i = 0; i < times; i++) {
            if (l.towns <= l.forts) { l.towns++; io.println("  [" + l.id + "] " + l.def.name + " 에 마을 건설"); }
            else { l.forts++; io.println("  [" + l.id + "] " + l.def.name + " 에 요새 건설"); }
        }
    }

    void ravage(Land l) {
        if (l.invaders() == 0) { if (blightThreat.contains(l)) { rPrevented++; io.println("  [" + l.id + "] 침략자가 없어 약탈이 일어나지 않았습니다. (황폐 막음!)"); } return; }
        if (l.skipRavage) { l.skipRavage = false; if (blightThreat.contains(l)) rPrevented++; io.println("  [" + l.id + "] 약탈이 막혔습니다."); return; }
        if (l.ambush && l.natives > 0) {
            io.println("  [" + l.id + "] 원주민 " + l.natives + "명이 매복해 먼저 반격!"); damage(l, l.natives * c("native_damage"));
        }
        if (rule("beast_defend") > 0 && l.beasts > 0) {
            io.println("  [" + l.id + "] 짐승 " + l.beasts + "마리가 땅을 지킵니다!"); damage(l, l.beasts * rule("beast_defend"));
        }
        if (l.invaders() == 0) { if (blightThreat.contains(l)) rPrevented++; io.println("  [" + l.id + "] 침략자가 모두 쓰러져 약탈이 일어나지 않았습니다."); return; }
        int usedStrife = Math.min(l.strife, l.invaders());
        int dmg = ravageDamage(l, 0);
        if (usedStrife > 0) { l.strife -= usedStrife; io.println("  [" + l.id + "] 분열 " + usedStrife + "개: 침략자 " + usedStrife + "개가 다투느라 약탈에 빠짐 (분열 제거)"); }
        int real = Math.max(0, dmg - l.defend);
        io.println("  [" + l.id + "] " + l.def.name + " 약탈! 피해 " + dmg + (l.defend > 0 ? " - 방어 " + l.defend + " = " + real : ""));
        if (real >= c("blight_damage")) addBlight(l, true);
        else if (blightThreat.contains(l)) { rPrevented++; io.println("    피해가 줄어 황폐가 생기지 않았습니다. (황폐 막음!)"); }
        if (over) return;
        int killed = l.shelter ? 0 : Math.min(l.natives, real / c("native_hp"));
        if (l.shelter && l.natives > 0) io.println("    원주민은 피난처에 숨어 피해를 받지 않았습니다.");
        if (killed > 0) { l.natives -= killed; rNativesLost += killed; io.println("    원주민 " + killed + "명 희생"); }
        // 짐승도 약탈에 휘말림 (피해 2마다 1마리)
        int bk = Math.min(l.beasts, Math.max(0, real - killed * c("native_hp")) / 2);
        if (bk > 0) { l.beasts -= bk; io.println("    짐승 " + bk + "마리 쓰러짐"); }
        if (l.natives > 0) { io.println("    살아남은 원주민 " + l.natives + "명이 반격!"); damage(l, l.natives * c("native_damage")); }
    }

    void addBlight(Land l, boolean cascade) {
        if (blightPool <= 0) { end(false, "황폐 더미가 바닥났습니다. 섬이 회복할 수 없을 만큼 병들었습니다."); return; }
        boolean had = l.blight > 0;
        l.blight++; blightPool--; rBlight++;
        io.println("    [" + l.id + "] 황폐 추가 (남은 더미 " + blightPool + ")");
        if (isGrove(l)) { end(false, "성소 [" + l.id + "] " + l.def.name + " 이(가) 황폐해졌습니다."); return; }
        for (Spirit s : spirits) if (l.presence[s.idx] > 0) {
            l.presence[s.idx]--; rPresenceLost++;
            io.println("    " + s.def.name + " 의 존재 1개 파괴");
            int total = 0; for (Land x : lands) total += x.presence[s.idx];
            if (total == 0) { end(false, s.def.name + " 의 존재가 섬에서 모두 사라졌습니다."); return; }
        }
        if (had && cascade && c("blight_cascade") > 0) {
            List<Land> adj = new ArrayList<>(); for (int a : l.adj) adj.add(byId.get(a));
            Land to = pickLand(adj, "황폐가 번집니다! 번질 인접 땅을 고르세요:", x -> (x.blight > 0 ? -10 : 0) - sumPresence(x) * 3 - x.natives);
            if (to != null) addBlight(to, true);
        }
    }

    int sumPresence(Land l) { int n = 0; for (int v : l.presence) n += v; return n; }

    // ---------------------------------------------------------------- 튜토리얼 / 도움말 / 추천
    void tut(String key, String text) {
        if (!tutorial || !tutorialShown.add(key)) return;
        if (io.visual()) text = Tutorial.forScreen(key, text);
        io.tutorial(text);
    }

    String helpText() {
        StringBuilder sb = new StringBuilder("\n[도움말] 지금 단계: ");
        switch (phase) {
            case "growth": sb.append("성장\n").append(Tutorial.GROWTH); break;
            case "play": sb.append("카드 고르기\n").append(Tutorial.PLAY); break;
            case "fast": sb.append("빠른 능력\n").append(Tutorial.FAST); break;
            case "slow": sb.append("느린 능력\n").append(Tutorial.SLOW); break;
            case "invader": sb.append("침략자 단계\n").append(Tutorial.INVADER); break;
            default: sb.append("준비\n").append(io.visual() ? Tutorial.BOARD_VISUAL : Tutorial.BOARD);
        }
        sb.append("\n\n").append(Tutorial.SUMMARY);
        sb.append("\n현재 승리 조건: ").append(winText());
        return io.visual() ? Tutorial.forScreen("help", sb.toString()) : sb.toString();
    }

    /** 이번 라운드에 사용 가능한 땅(범위 내) 중 하나라도 대상이 되는지. */
    boolean hasTarget(Spirit s, int range, String source, String target) {
        for (Land l : inRange(s, range, source)) if (matchesTarget(l, target)) return true;
        return false;
    }
    boolean threatInRange(Spirit s, int range, String source) {
        for (Land l : inRange(s, range, source)) if (l.invaders() > 0 && ((ravageSlot != null && matchesCard(l, ravageSlot)) || (buildSlot != null && matchesCard(l, buildSlot)))) return true;
        return false;
    }

    double cardScore(Spirit s, CardDef cd, String[] why) {
        boolean spiritCard = cd.target.equals("spirit");
        if (!spiritCard && !hasTarget(s, cd.range, cd.source, cd.target)) { why[0] = "지금 범위 안에 대상(" + targetText(cd.target) + ")이 없어 쓸 수 없음"; return -1; }
        double sc = 1.0 + cd.cost * 0.3;
        List<String> r = new ArrayList<>();
        if (spiritCard) {
            if (spirits.size() > 1) { sc += 1.2; r.add("동료 정령을 도와 함께 더 많은 일을 함 (다른 정령이 대상이면 추가 효과)"); }
            else { sc += 0.3; r.add("혼자일 때는 자신에게 사용"); }
        }
        if (cd.effect.contains("add:wilds") || cd.effect.contains("add:disease") || cd.effect.contains("add:strife")) { sc += 0.9; r.add("토큰을 깔아 다음 탐험/건설/약탈을 미리 막아 둠"); }
        if (cd.effect.contains("beast") || cd.effect.contains("native")) { sc += 0.6; r.add("짐승·원주민의 힘으로 싸움"); }
        if (cd.fast && threatInRange(s, cd.range, cd.source)) { sc += 1.5; r.add("이번 턴 약탈/건설될 땅이 범위 안에 있어 빠른 카드로 먼저 막을 수 있음 (막으면 다음 턴 약탈도 줄어듦)"); }
        if (cd.effect.contains("damage") || cd.effect.contains("destroy")) { sc += 1; r.add("침략자를 직접 줄임"); }
        if (cd.effect.contains("fear")) { sc += 0.5; r.add("공포를 쌓아 승리 조건을 쉽게 만듦"); }
        if (cd.effect.contains("remove_blight") && lands.stream().anyMatch(l -> l.blight > 0)) { sc += 0.7; r.add("황폐를 되돌려 패배를 늦춤"); }
        for (InnateDef in : s.def.innates) for (Map<String, Integer> req : in.req) for (String e : req.keySet())
            if (cd.elements.containsKey(e) && s.elems.getOrDefault(e, 0) < req.get(e)) { sc += 0.2; r.add("선천 능력 '" + in.name + "' 에 필요한 " + e + " 원소"); break; }
        why[0] = r.isEmpty() ? "쓸 수 있는 대상이 있음" : String.join(", ", new LinkedHashSet<>(r));
        return sc;
    }

    double growthScore(Spirit s, String g) {
        double sc = 0;
        int affordable = 0; for (CardDef cd : s.hand) if (cd.cost <= s.energy + s.income() + 2) affordable++;
        for (String a : g.split(",")) {
            String k = a.trim().split(":")[0];
            switch (k) {
                case "reclaim_all": sc += affordable < s.plays() ? 3 + s.discard.size() * 0.5 : s.discard.size() * 0.3; break;
                case "reclaim1": sc += s.discard.isEmpty() ? 0 : 1; break;
                case "presence": sc += round <= 4 ? 2 : 1; break;
                case "gain_power": case "gain_minor": case "gain_major": sc += s.hand.size() + s.discard.size() < 6 ? 2 : 1; break;
                case "energy": sc += 0.5; break;
            }
        }
        return sc;
    }
    String growthReason(Spirit s, String g) {
        int affordable = 0; for (CardDef cd : s.hand) if (cd.cost <= s.energy + s.income() + 2) affordable++;
        if (g.contains("reclaim_all") && affordable < s.plays()) return "손패가 부족합니다. 버린 카드를 회수해야 이번 턴에 카드를 충분히 낼 수 있습니다.";
        if (g.contains("presence") && round <= 4) return "초반에는 존재를 늘려 트랙을 공개하는 것이 좋습니다 (수입/카드 사용 증가, 범위 확장).";
        if (g.contains("gain")) return "카드 종류를 늘리면 다양한 상황에 대응할 수 있습니다.";
        return "무난한 선택입니다.";
    }

    // ---------------------------------------------------------------- 지도 / 예보
    static int dispWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); w += (ch >= 0x1100 && (ch <= 0x115F || (ch >= 0x2E80 && ch <= 0xA4CF) || (ch >= 0xAC00 && ch <= 0xD7A3) || (ch >= 0xF900 && ch <= 0xFAFF) || (ch >= 0xFF00 && ch <= 0xFF60))) ? 2 : 1; }
        return w;
    }
    static String rep(String s, int n) { StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) b.append(s); return b.toString(); }
    static String pad(String s, int w) {
        while (dispWidth(s) > w) s = s.substring(0, s.length() - 1);
        StringBuilder sb = new StringBuilder(s); for (int i = dispWidth(s); i < w; i++) sb.append(' ');
        return sb.toString();
    }

    static final int CELL = 22;
    String renderMap(Set<Integer> mark) {
        int rows = 0, cols = 0;
        for (Land l : lands) { rows = Math.max(rows, l.row + 1); cols = Math.max(cols, l.col + 1); }
        Land[][] grid = new Land[rows][cols];
        for (Land l : lands) if (l.row >= 0) grid[l.row][l.col] = l;
        StringBuilder sb = new StringBuilder();
        sb.append("  ~~~ 바다 ~~~  정=정찰대 마=마을 요=요새 원=원주민 황=황폐 방=방어 | 약탈!=이번 약탈 지형 건설!=이번 건설 지형 | ~~ 테두리=해안\n");
        sb.append("  토큰: 덤=덤불(탐험 막음) 열=열병(건설 막음) 분=분열(약탈 때 침략자 1개 빠짐) 짐=짐승" + (rule("grove") > 0 ? " | 성소=황폐되면 패배" : "") + (boards > 1 ? " | 섬판: 1~8 / 11~18 / 21~28" : "") + "\n");
        for (int r = 0; r < rows; r++) {
            List<String[]> cells = new ArrayList<>();
            for (int c = 0; c < cols; c++) cells.add(cellLines(grid[r][c], mark));
            for (int line = 0; line < 7; line++) {
                sb.append("  ");
                for (int c = 0; c < cols; c++) {
                    sb.append(cells.get(c)[line]);
                    if (c < cols - 1) {
                        boolean conn = line >= 2 && line <= 4 && grid[r][c] != null && grid[r][c + 1] != null && grid[r][c].adj.contains(grid[r][c + 1].id);
                        sb.append(conn ? "--" : "  ");
                    }
                }
                sb.append("\n");
            }
            if (r < rows - 1) {
                sb.append("  ");
                for (int c = 0; c < cols; c++) {
                    boolean v = grid[r][c] != null && grid[r + 1][c] != null && grid[r][c].adj.contains(grid[r + 1][c].id);
                    sb.append(pad(v ? "          |" : "", CELL));
                    if (c < cols - 1) {
                        boolean back = grid[r][c] != null && grid[r + 1][c + 1] != null && grid[r][c].adj.contains(grid[r + 1][c + 1].id);
                        boolean fwd = grid[r][c + 1] != null && grid[r + 1][c] != null && grid[r][c + 1].adj.contains(grid[r + 1][c].id);
                        sb.append(back && fwd ? "X " : back ? "\\ " : fwd ? "/ " : "  ");
                    }
                }
                sb.append("\n");
            }
        }
        for (Land l : lands) if (l.row < 0) sb.append("  ").append(landLine(l).replace("\n      ", " :: ")).append("\n");
        return sb.toString();
    }

    String[] cellLines(Land l, Set<Integer> mark) {
        String[] o = new String[7];
        int in = CELL - 2;
        if (l == null) { for (int i = 0; i < 7; i++) o[i] = pad("", CELL); return o; }
        String tag = (ravageSlot != null && matchesCard(l, ravageSlot) ? "약탈! " : "") + (buildSlot != null && matchesCard(l, buildSlot) ? "건설!" : "");
        String top = (mark.contains(l.id) ? ">>" : "") + l.id + " " + l.def.name;
        o[0] = "+" + rep(l.def.coastal ? "~" : "-", in) + "+";
        o[1] = "|" + pad(top, in) + "|";
        o[2] = "|" + pad(l.def.terrain + (l.def.coastal ? "(해안)" : "") + " " + tag, in) + "|";
        List<String> inv = new ArrayList<>();
        if (l.explorers > 0) inv.add("정" + l.explorers); if (l.towns > 0) inv.add("마" + l.towns); if (l.forts > 0) inv.add("요" + l.forts);
        if (l.natives > 0) inv.add("원" + l.natives); if (l.blight > 0) inv.add("황" + l.blight);
        o[3] = "|" + pad(String.join(" ", inv), in) + "|";
        List<String> pr = new ArrayList<>();
        for (Spirit s : spirits) if (l.presence[s.idx] > 0) pr.add(s.def.name.substring(0, Math.min(2, s.def.name.length())) + l.presence[s.idx]);
        if (l.defend > 0) pr.add("방" + l.defend);
        if (l.skipBuild) pr.add("건설X"); if (l.skipRavage) pr.add("약탈X");
        o[4] = "|" + pad(String.join(" ", pr), in) + "|";
        List<String> tk = new ArrayList<>();
        if (l.wilds > 0) tk.add("덤" + l.wilds); if (l.disease > 0) tk.add("열" + l.disease);
        if (l.strife > 0) tk.add("분" + l.strife); if (l.beasts > 0) tk.add("짐" + l.beasts);
        if (isGrove(l)) tk.add("성소");
        o[5] = "|" + pad(String.join(" ", tk), in) + "|";
        o[6] = "+" + rep(l.def.coastal ? "~" : "-", in) + "+";
        return o;
    }

    String forecast() {
        StringBuilder sb = new StringBuilder("-- 침략 예보 (이번 라운드 침략자 단계) --\n");
        if (!pendingTerror.isEmpty()) sb.append("  공포 카드 ").append(pendingTerror.size()).append("장이 먼저 해결됩니다.\n");
        int th = c("blight_damage");
        boolean any = false;
        if (ravageSlot != null) for (Land l : lands) if (matchesCard(l, ravageSlot) && l.invaders() > 0) {
            any = true;
            int dmg = ravageDamage(l, 0);
            int real = Math.max(0, dmg - l.defend);
            sb.append("  [약탈] [").append(l.id).append("] ").append(l.def.name).append(": 피해 ").append(dmg);
            if (l.strife > 0) sb.append(" (분열 ").append(Math.min(l.strife, l.invaders())).append(" 반영)");
            if (l.ambush && l.natives > 0) sb.append(" (원주민 매복: 먼저 반격)");
            if (l.defend > 0) sb.append(" - 방어 ").append(l.defend).append(" = ").append(real);
            if (l.skipRavage) sb.append(" (약탈 무효 예정)");
            else if (real >= th) {
                sb.append(" -> 황폐 발생");
                if (l.blight > 0) sb.append(", 이미 황폐가 있어 인접 땅 ").append(l.adj).append(" 중 하나로 번짐!");
                if (sumPresence(l) > 0) sb.append(", 이 땅의 존재 1개 파괴");
            } else sb.append(" -> 황폐 없음");
            int killed = l.shelter ? 0 : Math.min(l.natives, real / c("native_hp"));
            if (l.natives > 0) sb.append(" | 원주민 ").append(killed).append("명 희생, ").append(l.natives - killed).append("명 반격");
            sb.append("\n");
        }
        if (buildSlot != null) for (Land l : lands) if (matchesCard(l, buildSlot) && l.invaders() > 0) {
            any = true;
            sb.append("  [건설] [").append(l.id).append("] ").append(l.def.name).append(": ")
              .append(l.skipBuild ? "건설 무효 예정" : l.disease > 0 ? "열병 때문에 건설 막힘 (열병 1 소모)" : (l.towns <= l.forts ? "마을" : "요새") + " 생김"
                      + (rule("build_twice_at") > 0 && l.towns + l.forts >= rule("build_twice_at") ? " x2 (적대 세력 규칙)" : "")).append("\n");
        }
        if (!any) sb.append("  약탈/건설 대상 없음\n");
        sb.append("  다음 탐험: 아직 모름 (").append(invaderDeck.isEmpty() ? "덱 없음 - 다음 탐험 때 패배" : "단계 " + nextStage() + " 카드").append(")");
        sb.append("\n  * 탐험 규칙: 뒤집힌 지형 중 해안이거나 마을/요새가 있거나 그 옆인 땅에 정찰대 1 (덤불이 있으면 덤불 1을 없애고 막힘)");
        if (c("events") > 0 && round >= 2) sb.append("\n  * 침략자 단계 시작 때 이벤트 카드 1장 (남은 ").append(eventDeck.size()).append("장)");
        String loss = lossText(); if (!loss.isEmpty()) sb.append("\n  * 특수 패배 조건: ").append(loss);
        return sb.toString();
    }

    // ---------------------------------------------------------------- 이벤트
    void drawEvent() {
        if (eventDeck.isEmpty()) { eventDeck.addAll(allEvents); Collections.shuffle(eventDeck, rnd); }
        EventDef e = eventDeck.remove(0);
        int st = Math.max(1, Math.min(3, curStage)) - 1;
        io.println("\n== 이벤트: " + e.name + " ==" + (e.desc.isEmpty() ? "" : "  " + e.desc));
        if (!e.choices.isEmpty()) {
            List<String> names = new ArrayList<>(); double[] sc = new double[e.choices.size()]; String[] rs = new String[e.choices.size()];
            for (int i = 0; i < e.choices.size(); i++) { names.add(e.choices.get(i)[1]); sc[i] = Double.parseDouble(e.choices.get(i)[2]); rs[i] = "피해가 덜한 쪽 (상황에 따라 다를 수 있음)"; }
            int k = io.choose("정령들이 함께 고르세요:", names, sc, rs);
            apply(e.choices.get(k)[0], null, null);
        } else if (e.effect[st] != null) {
            io.println("  (침략 " + (st + 1) + "단계) " + e.text[st]);
            apply(e.effect[st], null, null);
        }
        if (!over && e.token != null) { io.println("  [토큰] " + e.tokenText); apply(e.token, null, null); }
        io.pause();
    }

    String lossText() {
        List<String> o = new ArrayList<>();
        if (rule("loss_buildings") > 0) o.add("한 땅에 마을·요새 " + rule("loss_buildings") + "개 이상");
        if (rule("loss_explorers") > 0) o.add("섬 위 정찰대 " + rule("loss_explorers") * spirits.size() + "개 이상");
        if (rule("loss_blighted_lands") > 0) o.add("황폐한 땅이 전체의 " + rule("loss_blighted_lands") + "% 이상");
        if (rule("grove") > 0) o.add("성소(끝자리 " + rule("grove") + "번 땅)에 황폐");
        return String.join(", ", o);
    }
    String specialLoss() {
        int ex = 0, bl = 0;
        for (Land l : lands) {
            ex += l.explorers; if (l.blight > 0) bl++;
            if (rule("loss_buildings") > 0 && l.towns + l.forts >= rule("loss_buildings"))
                return "[" + l.id + "] " + l.def.name + " 에 마을·요새가 " + (l.towns + l.forts) + "개 쌓여 침략자의 거점이 되었습니다.";
        }
        if (rule("loss_explorers") > 0 && ex >= rule("loss_explorers") * spirits.size()) return "정찰대가 " + ex + "개나 섬을 뒤덮었습니다.";
        if (rule("loss_blighted_lands") > 0 && bl * 100 >= rule("loss_blighted_lands") * lands.size()) return "섬의 땅 " + bl + "곳이 황폐해져 섬이 버티지 못합니다.";
        return null;
    }

    // ---------------------------------------------------------------- 종료 판정
    void end(boolean win, String why) { if (over) return; over = true; won = win; result = why; }

    boolean checkEnd() {
        if (over) return true;
        int inv = 0, bld = 0, forts = 0;
        for (Land l : lands) { inv += l.invaders(); bld += l.towns + l.forts; forts += l.forts; }
        String loss = specialLoss();
        if (loss != null) { end(false, loss); return true; }
        int tl = terrorLevel();
        if (tl == 1 && inv == 0) end(true, "섬에서 침략자를 모두 몰아냈습니다!");
        else if (tl == 2 && bld == 0) end(true, "마을과 요새가 모두 사라졌습니다. 남은 정찰대는 섬을 떠납니다!");
        else if (tl == 3 && forts == 0) end(true, "요새가 모두 사라졌습니다. 공포에 질린 침략자들이 섬을 떠납니다!");
        return over;
    }
}
