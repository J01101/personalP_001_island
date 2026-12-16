package island.gdx;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import island.engine.Game;
import island.engine.Setup;

/**
 * 판 결과가 쌓이는 개인 기록: 점수·별점, 업적, 해금, 정령/적대 세력별 기록.
 * island-profile.txt (Gdx.files.local) 에 key=value 글로 저장한다.
 * 게임 스레드(판 끝)와 화면 스레드(시작 화면)가 함께 쓰므로 메서드는 synchronized.
 */
class Profile {
    static final String FILE = "island-profile.txt";

    /** 업적 정의: id, 이름, 조건 설명 */
    static final String[][] ACHIEVEMENTS = {
        {"first_game", "첫걸음", "한 판을 끝까지 마치기"},
        {"first_win", "섬의 수호자", "처음으로 승리하기"},
        {"tutorial", "연습 완료", "튜토리얼 판에서 승리하기"},
        {"win_ember", "불꽃의 길", "잿불 정령과 함께 승리하기"},
        {"win_mist", "안개의 길", "물안개 정령과 함께 승리하기"},
        {"win_root", "뿌리의 길", "뿌리돌 정령과 함께 승리하기"},
        {"team3", "셋이 하나로", "정령 3명으로 승리하기"},
        {"win_hard", "험난한 섬", "어려움 난이도로 승리하기"},
        {"win_adv", "맞서는 자", "적대 세력을 상대로 승리하기"},
        {"adv_lv3", "꺾이지 않는 섬", "적대 세력 3단계 이상에서 승리하기"},
        {"fear_win", "공포의 정령", "공포 카드를 모두 모아 승리하기"},
        {"flawless", "깨끗한 땅", "황폐가 하나도 생기지 않고 승리하기"},
        {"three_stars", "완벽한 수호", "별 3개로 승리하기"},
        {"scenario_win", "이야기의 끝", "시나리오 판에서 승리하기"},
        {"destroyer", "거센 반격", "한 판에 침략자 30개 이상 쓰러뜨리기"},
    };

    /** 한 판 결과 (결과 화면용) */
    static final class Result {
        boolean won, tutorial, newBest;
        int score, stars, bestScore;
        String reason = "";
        Game.Summary m;
        /** 별 조건: {설명, 충족 "1"/"0"} */
        final List<String[]> starRules = new ArrayList<>();
        final List<String> newAchievements = new ArrayList<>(), unlocks = new ArrayList<>();
        /** 점수 내역 줄 */
        final List<String> breakdown = new ArrayList<>();
    }

    int games, wins, bestScore;
    /** 설정: 소리 / 진동 */
    boolean soundOn = true, vibrateOn = true;
    float volume = 0.8f, textScale = 1f;
    final Map<String, int[]> spirit = new LinkedHashMap<>();   // id -> {판, 승}
    final Map<String, int[]> adv = new LinkedHashMap<>();      // id -> {판, 승, 이긴 최고 단계, 최고 점수}
    final Set<String> achieved = new LinkedHashSet<>();
    /** 이미 본 규칙 안내 (공포, 짐승 등) */
    final Set<String> seenTips = new LinkedHashSet<>();

    // ---------------------------------------------------------------- 해금
    /** 어려움 난이도: 한 번이라도 이기면 열림 */
    synchronized boolean difficultyUnlocked(int d) { return d < 2 || wins > 0; }
    /** 적대 세력 단계: 1·2단계는 처음부터, 그 위는 바로 아래 단계에서 이겨야 열림 */
    synchronized int maxAdvLevel(String id) { int[] a = adv.get(id); return Math.min(6, Math.max(2, (a != null ? a[2] : 0) + 1)); }

    // ---------------------------------------------------------------- 결과 반영
    synchronized Result record(GameSpec spec, Game.Summary m, Setup.Catalog cat) {
        Result r = new Result();
        r.m = m; r.won = m.won; r.reason = m.result; r.tutorial = spec.tutorialScenario;
        boolean hasAdv = !spec.tutorialScenario && !"none".equals(spec.advId);
        int diff = spec.tutorialScenario ? 0 : spec.difficulty;
        // 점수
        if (m.won) {
            add(r, "승리", 100);
            if (diff > 0) add(r, "난이도 " + nameOf(cat.difficulties, String.valueOf(diff)), 40 * diff);
            if (hasAdv) add(r, nameOf(cat.adversaries, spec.advId) + " " + spec.advLevel + "단계", 30 * spec.advLevel);
            if (!spec.tutorialScenario && !"none".equals(spec.scenId)) add(r, "시나리오", 20);
            add(r, "남은 침략자 카드 " + m.deckLeft + "장", 10 * m.deckLeft);
        } else {
            add(r, "버틴 라운드 " + m.rounds, 5 * m.rounds);
        }
        add(r, "쓰러뜨린 침략자 " + m.invadersDestroyed, m.invadersDestroyed);
        add(r, "얻은 공포 " + m.fearGained, m.fearGained);
        add(r, "생긴 황폐 " + m.blightAdded, -5 * m.blightAdded);
        add(r, "잃은 존재 " + m.presenceLost, -10 * m.presenceLost);
        add(r, "희생된 원주민 " + m.nativesLost, -2 * m.nativesLost);
        r.score = Math.max(m.won ? 10 : 0, r.score);
        // 별
        boolean s2 = m.blightAdded <= m.players * 2, s3 = m.presenceLost == 0;
        r.starRules.add(new String[]{"승리", m.won ? "1" : "0"});
        r.starRules.add(new String[]{"황폐를 " + (m.players * 2) + "개 이하로 막기 (" + m.blightAdded + "개 생김)", m.won && s2 ? "1" : "0"});
        r.starRules.add(new String[]{"정령 존재를 하나도 잃지 않기 (" + m.presenceLost + "개 잃음)", m.won && s3 ? "1" : "0"});
        r.stars = m.won ? 1 + (s2 ? 1 : 0) + (s3 ? 1 : 0) : 0;

        // 해금 확인용 이전 상태
        boolean hardBefore = difficultyUnlocked(2);
        int lvBefore = hasAdv ? maxAdvLevel(spec.advId) : 0;

        // 기록
        games++;
        if (m.won) wins++;
        r.newBest = r.score > bestScore && games > 1;
        bestScore = Math.max(bestScore, r.score);
        r.bestScore = bestScore;
        if (!spec.tutorialScenario) {
            for (String id : spec.spiritIds) { int[] a = get(spirit, id, 2); a[0]++; if (m.won) a[1]++; }
            String key = hasAdv ? spec.advId : "none";
            int[] a = get(adv, key, 4); a[0]++;
            if (m.won) { a[1]++; if (hasAdv) a[2] = Math.max(a[2], spec.advLevel); }
            a[3] = Math.max(a[3], r.score);
        }
        // 업적
        unlock(r, "first_game", true);
        unlock(r, "first_win", m.won);
        unlock(r, "tutorial", m.won && spec.tutorialScenario);
        for (String id : new String[]{"ember", "mist", "root"}) unlock(r, "win_" + id, m.won && !spec.tutorialScenario && spec.spiritIds.contains(id));
        unlock(r, "team3", m.won && m.players >= 3);
        unlock(r, "win_hard", m.won && diff >= 2);
        unlock(r, "win_adv", m.won && hasAdv);
        unlock(r, "adv_lv3", m.won && hasAdv && spec.advLevel >= 3);
        unlock(r, "fear_win", m.fearVictory);
        unlock(r, "flawless", m.won && m.blightAdded == 0);
        unlock(r, "three_stars", r.stars >= 3);
        unlock(r, "scenario_win", m.won && !spec.tutorialScenario && !"none".equals(spec.scenId));
        unlock(r, "destroyer", m.invadersDestroyed >= 30);
        // 새로 열린 것
        if (!hardBefore && difficultyUnlocked(2)) r.unlocks.add("어려움 난이도");
        if (hasAdv && maxAdvLevel(spec.advId) > lvBefore) r.unlocks.add(nameOf(cat.adversaries, spec.advId) + " " + maxAdvLevel(spec.advId) + "단계");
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
            FileHandle f = Gdx.files.local(FILE);
            if (!f.exists()) return;
            for (String line : f.readString("UTF-8").split("\n")) {
                int e = line.indexOf('='); if (e < 0) continue;
                String k = line.substring(0, e).trim(), v = line.substring(e + 1).trim();
                if (k.equals("games")) games = Integer.parseInt(v);
                else if (k.equals("wins")) wins = Integer.parseInt(v);
                else if (k.equals("best")) bestScore = Integer.parseInt(v);
                else if (k.equals("sound")) soundOn = !v.equals("0");
                else if (k.equals("vibrate")) vibrateOn = !v.equals("0");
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
        sb.append("sound=").append(soundOn ? 1 : 0).append('\n').append("vibrate=").append(vibrateOn ? 1 : 0).append('\n')
          .append("volume=").append(volume).append('\n').append("textScale=").append(textScale).append('\n');
        sb.append("achievements=").append(String.join(",", achieved)).append('\n');
        sb.append("tips=").append(String.join(",", seenTips)).append('\n');
        for (Map.Entry<String, int[]> e : spirit.entrySet()) sb.append("spirit.").append(e.getKey()).append('=').append(join(e.getValue())).append('\n');
        for (Map.Entry<String, int[]> e : adv.entrySet()) sb.append("adv.").append(e.getKey()).append('=').append(join(e.getValue())).append('\n');
        try { Gdx.files.local(FILE).writeString(sb.toString(), false, "UTF-8"); }
        catch (Exception ex) { Gdx.app.error("profile", "기록을 저장하지 못했습니다", ex); }
    }
    private static String join(int[] a) { StringBuilder s = new StringBuilder(); for (int i = 0; i < a.length; i++) s.append(i > 0 ? "," : "").append(a[i]); return s.toString(); }
}
