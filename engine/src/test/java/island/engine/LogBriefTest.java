package island.engine;

import static org.junit.Assert.*;

import org.junit.Test;

/** 짧은 기록이 사실과 다르게 읽히지 않는지 */
public class LogBriefTest {
    private static final String M = Io.CHOICE_MARK;

    @Test public void 땅과_이름이_같은_카드는_번호로_바뀌지_않는다() {
        String t = LogBrief.of("  [135] 눈물 웅덩이에 Ⅰ 1 도착\n" + M + "효과를 적용할 땅: 눈물 웅덩이\n" + M + "대형 능력의 대가로 잊을 카드: 눈물 웅덩이\n");
        assertTrue(t, t.contains("잊을 카드: 눈물 웅덩이")); assertTrue(t, t.contains("효과를 적용할 땅: [135]"));
    }
    @Test public void 이름에_숫자가_든_땅도_번호로_적는다() {
        String t = LogBrief.of("  [103] 3월 토끼의 집에 Ⅰ 1 도착\n" + M + "효과를 적용할 땅: 3월 토끼의 집\n" + M + "효과를 적용할 땅: 병정 1\n");
        assertTrue(t, t.contains("땅: 103 3월 토끼의 집")); assertTrue(t, t.contains("효과를 적용할 땅: [103]")); assertTrue(t, t.contains("병정 1"));
    }
    @Test public void 설명이_있는_이벤트의_제목에_기호가_남지_않는다() {
        String t = LogBrief.of("== 이벤트: 고요한 낮잠 ==  침식이 쉬어 가는 때.\n== 이벤트: 들쥐 사냥꾼 ==\n");
        assertFalse(t, t.contains("==")); assertTrue(t, t.contains("이벤트 (고요한 낮잠): 침식이 쉬어 가는 때.")); assertTrue(t, t.contains("이벤트 (들쥐 사냥꾼):"));
    }
}
