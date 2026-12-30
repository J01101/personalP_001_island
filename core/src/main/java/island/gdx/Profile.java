package island.gdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.badlogic.gdx.Gdx;

import island.engine.Game;
import island.engine.Setup;

/**
 * 판 결과가 쌓이는 개인 기록: 점수·별점, 업적, 해금, 정령/적대 세력별 기록.
 * island-profile.txt (Gdx.files.local) 에 key=value 글로 저장한다.
 * 게임 스레드(판 끝)와 화면 스레드(시작 화면)가 함께 쓰므로 메서드는 synchronized.
 */
class Profile {
    static final String FILE = "island-profile.txt";

    /** 업적 정의: id, 이름, 조건 설명. adv_lv3 는 옛 조건(적대 세력 3단계) 때의 id 로, 이미 얻은 기록이 남도록 그대로 둠 */
    static final String[][] ACHIEVEMENTS = {
        {"first_game", "첫걸음", "한 판을 끝까지 마치기"},
        {"first_win", "나라의 참모", "처음으로 승리하거나 완주하기"},
        {"tutorial", "연습 완료", "배우는 판에서 승리하기"},
        {"win_ember", "불타는 눈의 길", "재버워크와 함께 승리하기"},
        {"win_mist", "웃음의 길", "체셔 고양이와 함께 승리하기"},
        {"win_root", "여왕의 길", "하트 여왕과 함께 승리하기"},
        {"win_seed", "탈바꿈의 길", "애벌레와 함께 승리하기"},
        {"route_clear", "토끼굴 너머", "길 고르기 완주하기"},
        {"route_harsh", "거친 길", "거친 지역을 2곳 지나 완주하기"},
        {"team3", "셋이 하나로", "단판 대전에서 수호자 3명으로 승리하기"},
        {"win_hard", "험난한 나라", "단판 대전에서 어려움 난이도로 승리하기"},
        {"win_adv", "맞서는 자", "적대 세력을 상대로 승리하기"},
        {"adv_lv3", "꺾이지 않는 나라", "단판 대전에서 제약 3단계 이상으로 승리하기"},
        {"fear_win", "혼란의 전략가", "단판 대전에서 혼란 카드를 모두 모아 승리하기"},
        {"flawless", "선명한 땅", "얼룩이 하나도 생기지 않고 승리하기"},
        {"three_stars", "완벽한 수호", "별 3개 받기"},
        {"scenario_win", "이야기의 끝", "시나리오 판에서 승리하기"},
        {"destroyer", "거센 반격", "한 판에 침식 30개 이상 쓰러뜨리기"},
    };

    /** 캠페인에서만 얻는 업적: 캠페인을 숨긴 동안에는 이미 얻은 것만 보여 준다 */
    private static final Set<String> CAMPAIGN_ONLY = new LinkedHashSet<>(Arrays.asList("win_adv", "scenario_win"));
    /** 지금 보여 줄 업적 */
    synchronized List<String[]> achievements() {
        List<String[]> out = new ArrayList<>();
        for (String[] a : ACHIEVEMENTS) if (GameSpec.CAMPAIGN || !CAMPAIGN_ONLY.contains(a[0]) || achieved.contains(a[0])) out.add(a);
        return out;
    }
    synchronized int achievedShown() { int n = 0; for (String[] a : achievements()) if (achieved.contains(a[0])) n++; return n; }

    /** 한 판 결과 (결과 화면용) */
    static final class Result {
        boolean won, newBest, route;
        int score, stars, bestScore;
        String reason = "";
        Game.Summary m;
        /** 별 조건: {설명, 충족 "1"/"0"} */
        final List<String[]> starRules = new ArrayList<>();
        final List<String> newAchievements = new ArrayList<>(), unlocks = new ArrayList<>();
        /** 점수 내역 줄 */
        final List<String> breakdown = new ArrayList<>();
    }

    /** 모든 판 */
    int games, wins, bestScore;
    /** 길 고르기: {판, 완주, 최고 점수}. 점수 기준이 단판과 달라 따로 센다 */
    int[] route = new int[3];
    /** 2회차부터 회차마다 {판, 완주} (1회차는 route 에서 뺀 나머지) */
    final Map<Integer, int[]> cycles = new TreeMap<>();
    /** 열린 회차: 앞 회차를 어느 수호자로든 완주하면 다음 회차가 모든 수호자에게 열린다. last = 지금 있는 마지막 회차 */
    synchronized int openCycle(int last) { int n = 1; while (n < last && cycle(n)[1] > 0) n++; return n; }
    synchronized int[] cycle(int n) {
        if (n > 1) { int[] a = cycles.get(n); return a == null ? new int[2] : a; }
        int[] a = {route[0], route[1]}; for (int[] c : cycles.values()) { a[0] -= c[0]; a[1] -= c[1]; } return a;
    }
    /** 설정: 소리 / 진동 */
    boolean soundOn = true, vibrateOn = true;
    /** 설명 말풍선 (Coach) */
    boolean coachOn = true;
    float volume = 0.8f, textScale = 1f;
    final Map<String, int[]> spirit = new LinkedHashMap<>();   // id -> {판, 승}
    final Map<String, int[]> adv = new LinkedHashMap<>();      // id -> {판, 승, 이긴 최고 단계, 최고 점수}
    final Set<String> achieved = new LinkedHashSet<>();
    /** 이미 본 규칙 안내 (공포, 짐승 등) */
    final Set<String> seenTips = new LinkedHashSet<>();

    /** 길 고르기의 별 조건: 생긴 얼룩 수 (지역 3~5곳을 잇는 긴 판이라 단판보다 넉넉하게. 단순 봇이 완주한 판의 가운데 값쯤) */
    private static final int ROUTE_BLIGHT = 6;

    // ---------------------------------------------------------------- 해금
    /** 어려움 난이도: 한 번이라도 이기거나 완주하면 열림 */
    synchronized boolean difficultyUnlocked(int d) { return d < 2 || wins > 0; }

    // ---------------------------------------------------------------- 결과 반영
    synchronized Result record(GameSpec spec, Game.Summary m, Setup.Catalog cat) {
        Result r = new Result();
        r.m = m; r.won = m.won; r.reason = m.result + (m.scene.isEmpty() ? "" : "\n\n" + m.scene); r.route = spec.route;
        boolean hasAdv = !"none".equals(spec.advId);
        int diff = spec.difficulty;
        // 점수
        if (spec.route) {
            if (m.won) add(r, "완주", 100);
            add(r, "되찾은 지역 " + m.regions + "곳", 30 * m.regions);
            add(r, "지나온 거친 지역 " + m.harsh + "곳", 10 * m.harsh);
        } else if (m.won) {
            add(r, "승리", 100);
            if (diff > 0) add(r, "난이도 " + nameOf(cat.difficulties, String.valueOf(diff)), 40 * diff);
            if (hasAdv) add(r, nameOf(cat.adversaries, spec.advId) + " " + spec.advLevel + "단계", 30 * spec.advLevel);
            if (!"none".equals(spec.scenId)) add(r, "시나리오", 20);
            add(r, "남은 현실 카드 " + m.deckLeft + "장", 10 * m.deckLeft);
        } else {
            add(r, "버틴 라운드 " + m.rounds, 5 * m.rounds);
        }
        add(r, "쓰러뜨린 침식 " + m.invadersDestroyed, m.invadersDestroyed);
        add(r, "얻은 혼란 " + m.fearGained, m.fearGained);
        add(r, "생긴 얼룩 " + m.blightAdded, -5 * m.blightAdded);
        add(r, "잃은 꿈조각 " + m.presenceLost, -10 * m.presenceLost);
        add(r, "희생된 주민 " + m.nativesLost, -2 * m.nativesLost);
        r.score = Math.max(m.won ? 10 : 0, r.score);
        // 별
        int maxBlight = spec.route ? ROUTE_BLIGHT : m.players * 2;
        boolean s2 = m.blightAdded <= maxBlight, s3 = m.presenceLost == 0;
        r.starRules.add(new String[]{spec.route ? "완주" : "승리", m.won ? "1" : "0"});
        r.starRules.add(new String[]{"얼룩을 " + maxBlight + "개 이하로 막기 (" + m.blightAdded + "개 생김)", m.won && s2 ? "1" : "0"});
        r.starRules.add(new String[]{"수호자 꿈조각을 하나도 잃지 않기 (" + m.presenceLost + "개 잃음)", m.won && s3 ? "1" : "0"});
        r.stars = m.won ? 1 + (s2 ? 1 : 0) + (s3 ? 1 : 0) : 0;

        // 해금 확인용 이전 상태
        boolean hardBefore = difficultyUnlocked(2);

        // 기록
        games++;
        if (m.won) wins++;
        if (spec.route) {
            int openBefore = openCycle(cat.cycles);
            route[0]++; if (m.won) route[1]++;
            if (spec.cycle > 1) { int[] c = cycles.get(spec.cycle); if (c == null) cycles.put(spec.cycle, c = new int[2]); c[0]++; if (m.won) c[1]++; }
            if (openCycle(cat.cycles) > openBefore) r.unlocks.add(openCycle(cat.cycles) + "회차");
            r.newBest = r.score > route[2] && route[0] > 1;
            r.bestScore = route[2] = Math.max(route[2], r.score);
        } else {
            r.newBest = r.score > bestScore && bestScore > 0;
            r.bestScore = bestScore = Math.max(bestScore, r.score);
        }
        for (String id : spec.spiritIds) { int[] a = get(spirit, id, 2); a[0]++; if (m.won) a[1]++; }
        if (!spec.route) {
        String key = hasAdv ? spec.advId : "none";
        int[] a = get(adv, key, 4); a[0]++;
        if (m.won) { a[1]++; if (hasAdv) a[2] = Math.max(a[2], spec.advLevel); }
        a[3] = Math.max(a[3], r.score);
        }
        // 업적
        unlock(r, "first_game", true);
        unlock(r, "first_win", m.won);
        unlock(r, "tutorial", m.won && spec.teach);
        for (String id : new String[]{"ember", "mist", "root", "seed"}) unlock(r, "win_" + id, m.won && spec.spiritIds.contains(id));
        unlock(r, "route_clear", m.won && spec.route);
        unlock(r, "route_harsh", m.won && spec.route && m.harsh >= 2);
        unlock(r, "team3", m.won && m.players >= 3);
        unlock(r, "win_hard", m.won && !spec.route && diff >= 2);
        unlock(r, "win_adv", m.won && hasAdv);
        unlock(r, "adv_lv3", m.won && spec.pressure >= 3);
        unlock(r, "fear_win", m.fearVictory);
        unlock(r, "flawless", m.won && m.blightAdded == 0);
        unlock(r, "three_stars", r.stars >= 3);
        unlock(r, "scenario_win", m.won && !"none".equals(spec.scenId));
        unlock(r, "destroyer", m.invadersDestroyed >= 30);
        // 새로 열린 것
        if (!hardBefore && difficultyUnlocked(2)) r.unlocks.add("단판 대전 어려움 난이도");
        save();
        return r;
    }

    private static void add(Result r, String what, int pts) {
        if (pts == 0) return;
        r.score += pts;
        r.breakdown.add(what + "  " + (pts > 0 ? "+" : "") + pts);
    }
    private void unlock(Result r, String id, boolean cond) {
        if (cond && achieved.add(id)) r.newAchievements.add(achName(id));
    }
    static String achName(String id) { for (String[] a : ACHIEVEMENTS) if (a[0].equals(id)) return a[1]; return id; }
    static String nameOf(List<Setup.Catalog.Item> items, String id) { for (Setup.Catalog.Item it : items) if (it.id.equals(id)) return it.name; return id; }
    private static int[] get(Map<String, int[]> m, String k, int n) { int[] a = m.get(k); if (a == null) { a = new int[n]; m.put(k, a); } return a; }

    // ---------------------------------------------------------------- 저장 / 읽기
    synchronized void load() {
        try {
            String text = LocalStore.read(FILE);
            if (text == null) return;
            for (String line : text.split("\n")) {
                int e = line.indexOf('='); if (e < 0) continue;
                String k = line.substring(0, e).trim(), v = line.substring(e + 1).trim();
                if (k.equals("games")) games = Integer.parseInt(v);
                else if (k.equals("wins")) wins = Integer.parseInt(v);
                else if (k.equals("best")) bestScore = Integer.parseInt(v);
                else if (k.equals("route")) route = ints(v, 3);
                else if (k.startsWith("cycle.")) cycles.put(Integer.parseInt(k.substring(6)), ints(v, 2));
                else if (k.equals("sound")) soundOn = !v.equals("0");
                else if (k.equals("vibrate")) vibrateOn = !v.equals("0");
                else if (k.equals("coach")) coachOn = !v.equals("0");
                else if (k.equals("volume")) volume = Float.parseFloat(v);
                else if (k.equals("textScale")) textScale = Float.parseFloat(v);
                else if (k.equals("achievements")) { for (String a : v.split(",")) if (!a.isEmpty()) achieved.add(a); }
                else if (k.equals("tips")) { for (String a : v.split(",")) if (!a.isEmpty()) seenTips.add(a); }
                else if (k.startsWith("spirit.")) spirit.put(k.substring(7), ints(v, 2));
                else if (k.startsWith("adv.")) adv.put(k.substring(4), ints(v, 4));
            }
        } catch (Exception ex) { Gdx.app.error("profile", "기록을 읽지 못했습니다", ex); }
    }
    private static int[] ints(String v, int n) {
        int[] a = new int[n]; String[] p = v.split(",");
        for (int i = 0; i < n && i < p.length; i++) a[i] = Integer.parseInt(p[i].trim());
        return a;
    }
    synchronized void save() {
        StringBuilder sb = new StringBuilder();
        sb.append("games=").append(games).append('\n').append("wins=").append(wins).append('\n').append("best=").append(bestScore).append('\n');
        sb.append("route=").append(join(route)).append('\n');
        for (Map.Entry<Integer, int[]> e : cycles.entrySet()) sb.append("cycle.").append(e.getKey()).append('=').append(join(e.getValue())).append('\n');
        sb.append("sound=").append(soundOn ? 1 : 0).append('\n').append("vibrate=").append(vibrateOn ? 1 : 0).append('\n')
          .append("volume=").append(volume).append('\n').append("textScale=").append(textScale).append('\n');
        sb.append("coach=").append(coachOn ? 1 : 0).append('\n');
        sb.append("achievements=").append(String.join(",", achieved)).append('\n');
        sb.append("tips=").append(String.join(",", seenTips)).append('\n');
        for (Map.Entry<String, int[]> e : spirit.entrySet()) sb.append("spirit.").append(e.getKey()).append('=').append(join(e.getValue())).append('\n');
        for (Map.Entry<String, int[]> e : adv.entrySet()) sb.append("adv.").append(e.getKey()).append('=').append(join(e.getValue())).append('\n');
        LocalStore.write(FILE, sb.toString());
    }
    private static String join(int[] a) { StringBuilder s = new StringBuilder(); for (int i = 0; i < a.length; i++) s.append(i > 0 ? "," : "").append(a[i]); return s.toString(); }
}
