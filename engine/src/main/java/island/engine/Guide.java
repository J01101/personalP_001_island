package island.engine;

import java.util.*;

/** 그래픽 화면의 도움말 창에 쓰는 주제별 설명 (콘솔 전용 안내는 화면용으로 바꿈). */
public final class Guide {
    private Guide() { }
    /** 주제 이름 -> 설명. 순서대로 탭이 된다. */
    public static LinkedHashMap<String, String> topics() {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        m.put("기본 규칙", Tutorial.forScreen("intro", Tutorial.INTRO));
        m.put("지도", Tutorial.BOARD_VISUAL);
        m.put("성장", Tutorial.GROWTH);
        m.put("카드", Tutorial.PLAY);
        m.put("능력 해결", Tutorial.FAST + "\n\n" + Tutorial.SLOW);
        m.put("침략자", Tutorial.INVADER);
        m.put("공포·승리", Tutorial.SUMMARY);
        m.put("토큰", Tutorial.forScreen("tokens", Tutorial.TOKENS));
        for (Map.Entry<String, String> e : m.entrySet()) e.setValue(Tutorial.forScreen(e.getKey(), e.getValue()));
        return m;
    }
    /** 게임 단계(Snapshot.phase)에 맞는 주제 이름 */
    public static String topicFor(String phase) {
        if (phase == null) return "기본 규칙";
        switch (phase) {
            case "growth": return "성장";
            case "play": return "카드";
            case "fast": case "slow": return "능력 해결";
            case "invader": return "침략자";
            case "board": return "지도";
            default: return "기본 규칙";
        }
    }
}
