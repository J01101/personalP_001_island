package island.engine;

import static org.junit.Assert.*;

import java.util.*;
import java.util.regex.*;
import org.junit.Test;

/**
 * 화면의 예고와 실제 결과가 같은지: 봇이 판을 두는 동안 능력을 쓸 때마다 비교한다.
 *  - 카드·선천 능력의 예고: 없앤 침식 수, 혼란, "남는 웃음"으로 작아지는 침식
 *  - 공격 예고: 땅마다 받을 피해
 * 비교하지 않는 것: 둘 중 하나 고르기, 크로켓 부딪힘, 얼룩 카드가 뒤집힌 뒤의 공격, 비교하는 사이에 지역이나 라운드가 넘어간 때.
 */
public class PreviewTest {
    static final int GAMES = 40;

    static final class Watch extends Play {
        final Set<String> wrong = new TreeSet<>(); int powers, attacks;
        private String text; private int at, killed, fear, round, region, smiled, gone; private boolean mixed, flipped; private Map<Integer, Integer> ahead;
        Watch(String id, long seed) { super(id, seed, 0.2); }

        @Override public int ask(Ask a) {
            boolean inside = a.kind.equals(KIND_CHOICE) || a.prompt.contains("밀어낼") || a.prompt.contains("끌어올"); // 쓰는 중인 능력의 나머지 선택
            if (!inside) compare();
            int v = super.ask(a);
            if (v >= 0 && a.kind.equals(KIND_LAND) && a.previews != null && g.previewEffects != null && !a.previews.get(v).contains("고르면]")) {
                text = a.previewTitle + ": " + a.previews.get(v); at = a.keys.get(v);
                killed = g.invadersDestroyed; fear = g.totalFearGained; round = g.round; region = g.route == null ? 0 : g.route.idx(); smiled = gone = 0; mixed = false;
            }
            return v;
        }
        @Override public void println(String s) {
            if (s.contains("부딪힘")) mixed = true;
            if (s.contains("남는 웃음에 침식이 작아짐")) smiled++;
            if (s.startsWith("\n-- 공격: ")) { ahead = new HashMap<>(); for (Land l : g.lands) { int[] r = g.pre.ravageAhead(l); if (r != null) ahead.put(l.id, r[0]); } } // 공격이 시작되기 직전의 예고
            else if (s.startsWith("\n-- ")) ahead = null;
        }
        @Override public void event(String type, int land, int to, String t) {
            if (type.equals("destroy") && t.contains("침식Ⅰ 사라짐")) gone++;
            if (type.equals("phase")) compare();
            if (g.blightFlipped != flipped) { flipped = g.blightFlipped; ahead = null; } // 얼룩 카드가 뒤집히면 공격 도중에 판이 바뀜
            if (type.equals("ravage") && ahead != null) {
                int real = Integer.parseInt(t.replaceAll(".*피해 ", "")); Integer said = ahead.get(land); attacks++;
                if (said == null || said != real) wrong.add("공격 예고 [" + land + "] " + said + ", 실제 " + real + " · " + id + " R" + g.round);
            }
        }
        private void compare() {
            if (text == null) return;
            String t = text; text = null;
            if (mixed || g.round != round || g.over || g.route != null && g.route.idx() != region) return;
            powers++;
            int kills = sum(t, "침식[ⅠⅡⅢ] (\\d+) 파괴") + count(t, "침식[ⅠⅡⅢ] 제거"), gain = sum(t, "혼란 \\+(\\d+)"), smile = count(t, "남는 웃음: ");
            int k = g.invadersDestroyed - killed - gone, f = g.totalFearGained - fear;
            if (k != kills || f != gain || smiled != smile) wrong.add("[" + at + "] " + t + " | 실제: 없앰 " + k + ", 혼란 " + f + ", 작아짐 " + smiled + " · " + id + " R" + g.round);
        }
        private static int sum(String t, String p) { Matcher m = Pattern.compile(p).matcher(t); int n = 0; while (m.find()) n += Integer.parseInt(m.group(1)); return n; }
        private static int count(String t, String p) { Matcher m = Pattern.compile(p).matcher(t); int n = 0; while (m.find()) n++; return n; }
    }

    @Test public void 길_고르기의_예고와_결과가_같다() { check(true, ""); }
    @Test public void 이회차의_예고와_결과가_같다() { check(true, "cycle=2\n"); }
    @Test public void 삼회차의_예고와_결과가_같다() { check(true, "cycle=3\n"); }
    @Test public void 단판의_예고와_결과가_같다() { check(false, ""); }

    private static void check(boolean route, String more) {
        Set<String> wrong = new TreeSet<>(); int powers = 0, attacks = 0;
        for (int i = 0; i < GAMES; i++) for (String s : Play.SPIRITS) {
            Watch w = new Watch((route ? "길 고르기 " : "단판 ") + s + " 시드 " + (9000 + i), i);
            w.play(Play.spec(route, Rules.NOW, s, 9000 + i) + more);
            wrong.addAll(w.wrong); powers += w.powers; attacks += w.attacks;
        }
        assertTrue("비교한 수가 너무 적음: " + powers + ", " + attacks, powers > 1000 && attacks > 200);
        assertTrue("예고와 결과가 다름 " + wrong.size() + "번 / 능력 " + powers + ", 공격 " + attacks + "\n" + String.join("\n", wrong), wrong.isEmpty());
    }
}
