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
        m.put("트랙", Tips.TRACKS_LONG);
        m.put("카드", Tutorial.PLAY);
        m.put("능력 해결", Tutorial.FAST + "\n\n" + Tutorial.SLOW);
        m.put("침략자", Tutorial.INVADER);
        m.put("공포·승리", Tips.FEAR_LONG + "\n\n" + Tips.TERROR_CARD_LONG + "\n\n" + "승리 조건 (공포 단계별)\n"
                + "  1단계: 침략자가 하나도 없으면 승리\n  2단계 (공포 카드 3장): 마을과 요새가 없으면 승리\n  3단계 (공포 카드 6장): 요새가 없으면 승리\n  공포 카드를 모두 얻으면 즉시 승리\n\n" + Tutorial.SUMMARY);
        m.put("짐승", Tips.BEASTS_LONG);
        m.put("토큰", Tutorial.forScreen("tokens", Tutorial.TOKENS) + "\n\n" + Tips.WILDS + "\n" + Tips.DISEASE + "\n" + Tips.STRIFE);
        for (Map.Entry<String, String> e : m.entrySet()) e.setValue(Tutorial.forScreen(e.getKey(), e.getValue()));
        return m;
    }
    /** 에너지·카드 수 트랙 설명 (트랙 이름을 누르면 보여 줌) */
    public static String tracks() { return Tips.TRACKS_LONG; }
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
