package island.engine;

import java.util.*;

/** 그래픽 화면의 도움말 창에 쓰는 주제별 설명 (콘솔 전용 안내는 화면용으로 바꿈). */
public final class Guide {
    private Guide() { }
    /** 주제 이름 -> 설명. 순서대로 탭이 된다. */
    public static LinkedHashMap<String, String> topics(Snapshot s) {
        int at2 = s != null ? s.stageAt[1] : 4, at3 = s != null ? s.stageAt[2] : 7; // 회차 시험판은 더 적은 장수로 오름
        boolean run = s != null && s.runRounds > 0, route = run && s.lake != null && s.lake.roads != null; // 여러 지역을 이어 가는 판은 승패가 다름
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        String[] intro = Tutorial.INTRO.split("\n");
        if (run) { intro[1] = route ? Tutorial.GOAL_ROUTE : Tutorial.GOAL_RUN; intro[2] = Tutorial.LOSS_RUN; }
        m.put("기본 규칙", String.join("\n", intro));
        m.put("지도", Tutorial.BOARD_VISUAL);
        m.put("성장", Tutorial.GROWTH);
        m.put("트랙", Tips.TRACKS_LONG);
        m.put("카드", Tutorial.PLAY);
        m.put("능력 해결", Tutorial.FAST + "\n\n" + Tutorial.SLOW);
        m.put("침식", Tutorial.INVADER);
        String win = run ? "이면 되찾음" : "이면 승리";
        m.put("혼란·승리", Tips.FEAR_LONG + "\n" + Tips.TERROR_CARD_LONG + "\n" + (run ? "" : "혼란 카드 " + (s != null ? s.terrorEarned + s.terrorLeft : 9) + "장을 모두 얻으면 즉시 승리\n") + "\n"
                + "1단계: 침식 0" + win + "\n2단계 (혼란 카드 " + at2 + "장): 침식Ⅱ·침식Ⅲ 0" + win + "\n3단계 (혼란 카드 " + at3 + "장): 침식Ⅲ 0" + win);
        m.put("병정", Tips.BEASTS_LONG);
        m.put("토큰", Tutorial.TOKENS);
        m.put("거점", "내 꿈조각이 3개 이상인 땅 = 거점\n'거점:' 줄이 있는 카드를 거점에 쓰면 효과 추가");
        for (Map.Entry<String, String> e : m.entrySet()) e.setValue(Tutorial.forScreen(e.getKey(), e.getValue()));
        return m;
    }
    /** 에너지·카드 수 트랙 설명 (트랙 이름을 누르면 보여 줌) */
    public static String tracks() { return Tips.TRACKS_LONG; }

    /**
     * 카드를 크게 볼 때 아래에 붙는 용어 풀이: 이 카드에 실제로 나온 말만 {용어, 뜻} 으로. 뜻은 한 줄에 들어가게 짧게.
     * sacredAt: 거점이 되는 꿈조각 수
     */
    public static List<String[]> terms(Snapshot.CardView c, int sacredAt) {
        StringBuilder sb = new StringBuilder(c.text).append('\n').append(c.range).append('\n').append(c.targetLong);
        for (String s : c.conds) sb.append('\n').append(s);
        String t = sb.toString();
        List<String[]> out = new ArrayList<>();
        if (t.contains("거점")) out.add(new String[]{"거점", "내 꿈조각이 " + sacredAt + "개 이상인 땅"});
        if (c.range.startsWith("범위 ")) {
            String from = c.range.contains("거점") ? "내 거점" : "내 꿈조각", n = c.range.substring(3).split(" ")[0];
            out.add(new String[]{"범위 " + n, n.equals("0") ? from + (from.endsWith("거점") ? "에만 씀" : "이 있는 땅에만 씀") : from + "에서 " + n + "칸 안"});
        }
        for (String[] w : TERMS) {
            boolean has = false;
            for (String k : w[0].split("/")) has |= t.contains(k);
            if (has) out.add(new String[]{w[1], w[2]});
        }
        if (!c.conds.isEmpty() && !c.conds.get(0).startsWith("동료")) out.add(new String[]{"★ 원소", "이번에 낸 카드의 원소가 이만큼 모이면 추가"});
        if (c.cost < 0) out.add(new String[]{"선천 능력", "원소가 모이면 에너지 없이 저절로 쓸 수 있음"});
        return out;
    }
    /** {카드 글에서 찾을 말(/ 로 여러 개), 보여 줄 이름, 뜻}. 헷갈리기 쉬운 것부터 */
    private static final String[][] TERMS = {
        {"미로", "미로", "그 땅의 등장을 1번 막고 사라짐"},
        {"다과회", "다과회", "그 땅의 강화를 1번 막고 사라짐"},
        {"말다툼", "말다툼", "공격 때 가장 센 침식 1개가 쉼"},
        {"병정", "병정", "병정 습격 때 1마리당 피해 2"},
        {"격하", "격하", "침식을 한 단계 낮춤 (Ⅲ → Ⅱ → Ⅰ)"},
        {"강화 무효/강화를 막음", "강화", "침식이 있는 땅에 침식Ⅱ·Ⅲ이 더 생김"},
        {"얼룩", "얼룩", "공격 피해 2 이상이면 생김. 다 차면 패배"},
        {"방어", "방어", "이번 라운드 그 땅의 공격 피해를 줄임"},
        {"혼란", "혼란", "모으면 혼란 카드를 얻고 승리가 쉬워짐"},
        {"밀어내", "밀어내기", "옆 땅으로 옮김"},
        {"끌어오", "끌어오기", "옆 땅에서 데려옴"},
        {"침식", "침식Ⅰ·Ⅱ·Ⅲ", "적. 공격력과 기본 체력이 1·2·3"},
        {"주민", "주민", "체력 2. 공격에서 살아남으면 반격"},
        {"경계", "경계", "보라 테두리 땅. 침식이 들어오는 곳"},
    };
}
