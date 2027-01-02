package island.engine;

import static org.junit.Assert.*;

import org.junit.Test;

/** 추천과 선택지 글이 판의 상태와 맞는지: 공짜 주민을 쓰지 말라고 하지 않고, 쓸 땅이 없는 선택지에는 그렇다고 적는다 */
public class RecommendTest {
    @Test public void 공짜_주민은_대개_추천하고_얼룩이_없으면_없다고_적는다() {
        final int[] n = new int[4];
        for (int i = 0; i < 20; i++) {
            Play p = new Play("추천 " + i, i, 0) {
                @Override public int ask(Ask a) {
                    if ("선천 능력 여왕의 은총".equals(a.previewTitle)) { n[0]++; if (Io.recommended(a) < 0) n[1]++; }
                    boolean any = game.lands.stream().anyMatch(l -> l.blight > 0);
                    for (String l : a.labels) if (KIND_CHOICE.equals(a.kind) && (l.startsWith("얼룩 1개 제거") || l.startsWith("얼룩 1개 치우기"))) {
                        n[any ? 2 : 3]++; assertEquals(l, !any, l.endsWith("(지금 얼룩 없음)"));
                    }
                    return super.ask(a);
                }
            };
            p.play(Play.spec(true, Rules.NOW, "root", 9000 + i));
        }
        assertTrue("두 경우가 모두 나와야 함", n[0] > 0 && n[2] > 0 && n[3] > 0);
        assertTrue("은총 " + n[0] + "번 중 " + n[1] + "번 건너뛰기 추천", n[1] * 10 < n[0]);
    }
}
