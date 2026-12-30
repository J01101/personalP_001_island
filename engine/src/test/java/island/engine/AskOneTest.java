package island.engine;

import static org.junit.Assert.*;

import org.junit.Test;

/** 고를 것이 하나뿐이어도 직접 고르는지: 칸을 옮길 때마다 (토끼굴로 갈 때도) 어디로 갈지 묻는다 */
public class AskOneTest {
    /** {지나온 칸 수, 칸 고르기를 물은 횟수, 묻지 않고 넘어간 질문 수, 토끼굴 도착 (1/0)} */
    private static int[] count(int rules, int seed) {
        final int[] n = new int[4];
        Play p = new Play("하나 " + seed, seed, 0.1) {
            @Override public int ask(Ask a) { if (passes(a)) n[2]++; if (KIND_REGION.equals(a.kind)) n[1]++; return super.ask(a); }
        };
        Game g = p.play(Play.spec(true, rules, Play.SPIRITS[seed % 4], 700 + seed));
        n[0] = g.route.path.size() - 1; n[3] = g.route.atCenter() ? 1 : 0;
        return n;
    }
    @Test public void 칸을_옮길_때마다_묻고_저절로_넘어가는_질문이_없다() {
        int hole = 0, before = 0;
        for (int i = 0; i < 40; i++) {
            int[] n = count(Rules.NOW, i); hole += n[3]; before += count(27, i)[2];
            assertEquals("시드 " + i + " 칸 고르기", n[0], n[1]); assertEquals("시드 " + i + " 넘어간 질문", 0, n[2]);
        }
        assertTrue("토끼굴까지 간 판이 있어야 함", hole > 0); assertTrue("예전 규칙은 그대로 넘어감", before > 0);
    }
}
