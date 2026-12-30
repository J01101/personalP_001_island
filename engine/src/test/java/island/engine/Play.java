package island.engine;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 검사에 쓰는 도구: 게임 데이터와, 화면판처럼 묻고 답을 적어 두는 자동 플레이 */
class Play extends Io {
    static final String[] SPIRITS = {"ember", "mist", "root", "seed"};
    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();
    static final DataSource DATA = path -> {
        String t = CACHE.computeIfAbsent(path, p -> {
            Path f = Paths.get("assets/data").resolve(p);
            try { return Files.exists(f) ? new String(Files.readAllBytes(f), StandardCharsets.UTF_8) : "\0"; } catch (java.io.IOException e) { throw new RuntimeException(e); }
        });
        return t.equals("\0") ? null : t;
    };

    final Random rnd; final double wild; final List<Integer> answers = new ArrayList<>(); Game g; String id;
    /** 답이 이만큼 쌓였을 때의 판 상태를 남긴다 (되돌리기 검사) */
    int cut = -1; String atCut;

    /** wild : 추천을 따르지 않고 아무거나 고르는 비율 */
    Play(String id, long seed, double wild) { this.id = id; rnd = new Random(seed); this.wild = wild; }

    static String spec(boolean route, int rules, String spirits, long seed) {
        return "rules=" + rules + "\nseed=" + seed + "\nspirits=" + spirits + "\n" + (route ? "route=true\n" : "difficulty=1\n");
    }
    Game play(String spec) { g = PlayRecord.build(DATA, this, spec, null); g.run(); return g; }

    @Override public boolean drawsMap() { return true; }
    @Override public void println(String s) { }
    @Override public void pause(String s) { mark(PlayRecord.PAUSE_MARK); }
    @Override public int ask(Ask a) {
        if (answers.size() > 8000) throw new IllegalStateException(id + ": 판이 끝나지 않음 (" + a.prompt + ")");
        int n = a.labels.size();
        if (n == 1 && a.skipLabel == null && !KIND_ORDER.equals(a.kind) && !KIND_DONE.equals(a.kind)) return 0; // 하나뿐인 선택은 화면판도 묻지 않음
        int v;
        if (KIND_DONE.equals(a.kind)) v = 0;
        else if (a.scores == null || a.scores.length == 0 || !KIND_CHOICE.equals(a.kind) && rnd.nextDouble() < wild) { v = rnd.nextInt(n + (a.skipLabel != null ? 1 : 0)); if (v == n) v = -1; }
        else v = Io.recommended(a);
        mark(v);
        return v;
    }
    private void mark(int v) { if (answers.size() == cut) atCut = state(g); answers.add(v); }

    /** 판 상태를 글 하나로: 땅의 말, 수호자의 카드와 에너지, 남은 덱 순서까지 */
    static String state(Game g) {
        StringBuilder b = new StringBuilder("R" + g.round + " " + g.phase + " fear " + g.fear + "/" + g.fearCap + " " + g.terrorEarned + " blight " + g.blightPool + " " + g.ravageSlot + " " + g.buildSlot + " " + g.invaderDeck + " end " + g.over + g.won + g.result + "\n");
        for (Land l : g.lands) b.append(l.id).append(' ').append(l.def.terrain).append(' ').append(Arrays.toString(new int[] {l.explorers, l.towns, l.forts, l.natives, l.blight, l.defend, l.wilds, l.disease, l.strife, l.beasts, l.fearHere}))
                .append(l.skipBuild).append(l.skipRavage).append(l.shelter).append(l.ambush).append(l.hurt).append(Arrays.toString(l.presence)).append('\n');
        for (Spirit s : g.spirits) b.append(s.def.id).append(' ').append(s.energy).append(' ').append(s.energyRevealed).append(' ').append(s.playsRevealed).append(' ').append(s.elems).append(ids(s.hand)).append(ids(s.discard)).append(ids(s.played)).append('\n');
        b.append(ids(g.minorDeck)).append(ids(g.majorDeck)); for (TerrorDef t : g.terrorDeck) b.append(t.name).append(',');
        return b.toString();
    }
    private static String ids(List<CardDef> cards) { StringBuilder b = new StringBuilder("["); for (CardDef c : cards) b.append(c.id).append(' '); return b.append("] ").toString(); }
}
