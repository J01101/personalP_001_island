package island.engine;

/** 처음 보는 규칙을 알려 주는 짧은 글 (화면판이 한 번씩 보여 줌). */
final class Tips {
    private Tips() { }

    // ---- 처음 한 번 뜨는 '알아두기' 창용 짧은 글 (도움말엔 *_LONG). 원칙: 한두 줄.
    static final String DAMAGE = "피해는 침식마다 나눠 줘요. 남은 피해는 라운드 끝까지 쌓여요.";
    static final String BLIGHT_FLIP = "나라가 바랬어요. 이제 얼룩이 옆 땅으로 번져요.\n이 얼룩까지 바닥나면 패배.";
    static final String FEAR = "혼란이 차면 혼란 카드. 혼란 카드를 모으면 승리.\n침식Ⅱ 파괴 +1, 침식Ⅲ 파괴 +2";
    static final String TERROR_CARD = "혼란 카드는 다음 앨리스의 차례에 발동.\n4장, 7장에서 혼란 단계가 올라 승리가 쉬워져요.";
    static final String TERROR_RESOLVE = "지금 혼란 단계의 효과만 적용돼요.";
    static final String BEASTS = "병정: '병정 습격' 때 1마리당 피해 2.\n등장이 오면 침식Ⅰ 1개를 쫓아내고 사라져요.";
    static final String LATE = "이제 등장마다 침식Ⅰ이 1개 더 와요.\n침식의 마지막 몰아치기예요!";
    static final String SCARED = "한 라운드에 한 땅에서 혼란이 2 이상 생기면\n침식이 겁먹어 그 땅 다음 강화를 건너뛰어요.";
    static final String TRACKS = "꿈조각을 놓으면 그 트랙 칸이 열려요.\n에너지 = 매 차례 수입, 카드 수 = 낼 수 있는 장수";

    static final String FEAR_LONG =
        "혼란: 침식Ⅱ 파괴 +1, 침식Ⅲ 파괴 +2, 카드 효과\n" +
        "혼란 막대가 차면 혼란 카드 1장";

    static final String TERROR_CARD_LONG =
        "혼란 카드는 다음 앨리스의 차례에 발동\n" +
        "혼란 카드 9장을 모두 얻으면 즉시 승리";

    static final String TERROR_RESOLVE_LONG = TERROR_RESOLVE;

    static final String BEASTS_LONG =
        "병정은 스스로 움직이지 않아요.\n" +
        "'병정 습격' 때 같은 땅 침식에 1마리당 피해 2\n" +
        "공격 피해 2마다 1마리 쓰러짐\n" +
        "등장이 오면 침식Ⅰ 1개를 쫓아내고 1마리 사라짐";

    static final String TRACKS_LONG =
        "꿈조각을 나라에 놓을 때 꺼낼 트랙을 고르면, 그 칸이 열려 값이 올라요.\n" +
        "에너지: 매 차례 수입. 남으면 이월\n" +
        "카드 수: 한 차례에 낼 수 있는 장수\n" +
        "'3+불꽃' 칸: 그 원소를 매 차례 1개\n" +
        "'회수' 칸: 매 성장 뒤 버린 카드 1장 회수";

    static final String WILDS = "미로: 등장을 1번 막고 사라져요.";
    static final String DISEASE = "다과회: 강화를 1번 막고 사라져요.";
    static final String STRIFE = "말다툼: 공격 때 가장 센 침식 1개가 쉬어요.";

    /** 공포 단계별 승리 조건 표 (지금 단계에 ▶) */
    static String stages(Game g) {
        int lv = g.terrorLevel(), lv2 = g.c("terror_level2_at"), lv3 = g.c("terror_level3_at"), all = g.terrorEarned + g.terrorDeck.size();
        return (lv == 1 ? "▶ " : "   ") + "1단계: 침식이 하나도 없으면 승리\n"
             + (lv == 2 ? "▶ " : "   ") + "2단계 (혼란 카드 " + lv2 + "장): 침식Ⅱ와 침식Ⅲ이 없으면 승리\n"
             + (lv == 3 ? "▶ " : "   ") + "3단계 (혼란 카드 " + lv3 + "장): 침식Ⅲ이 없으면 승리\n"
             + "   혼란 카드 " + all + "장을 모두 얻으면 즉시 승리";
    }

    /** 공포 단계별 승리 조건 안내 */
    static String level(int lv, Game g) {
        int lv2 = g.c("terror_level2_at"), lv3 = g.c("terror_level3_at"), all = g.terrorEarned + g.terrorDeck.size();
        StringBuilder sb = new StringBuilder();
        if (lv > 1) sb.append("승리 조건이 쉬워졌어요.\n");
        sb.append(lv == 1 ? "▶ " : "   ").append("1단계: 나라에 침식이 하나도 없으면 승리\n");
        sb.append(lv == 2 ? "▶ " : "   ").append("2단계 (혼란 카드 " + lv2 + "장): 침식Ⅱ와 침식Ⅲ이 없으면 승리\n");
        sb.append(lv == 3 ? "▶ " : "   ").append("3단계 (혼란 카드 " + lv3 + "장): 침식Ⅲ이 없으면 승리\n");
        sb.append("   혼란 카드 " + all + "장을 모두 얻으면 즉시 승리\n");
        sb.append("패배: 바랜 나라의 얼룩 바닥 · 꿈조각 전멸 · 현실 덱 바닥");
        return sb.toString();
    }
}
