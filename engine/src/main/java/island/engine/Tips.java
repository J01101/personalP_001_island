package island.engine;

/** 처음 보는 규칙을 알려 주는 짧은 글 (화면판이 한 번씩 보여 줌). */
final class Tips {
    private Tips() { }

    // ---- 처음 한 번 뜨는 '알아두기' 창용 짧은 글 (도움말엔 *_LONG). 원칙: 한두 줄.
    static final String DAMAGE = "피해는 침략자마다 나눠 줘요. 남은 피해는 라운드 끝까지 쌓여요.";
    static final String BLIGHT_FLIP = "섬이 병들었어요. 이제 황폐가 옆 땅으로 번져요.\n이 황폐까지 바닥나면 패배.";
    static final String FEAR = "공포가 차면 공포 카드. 공포 카드를 모으면 승리.\n마을 파괴 +1, 요새 파괴 +2";
    static final String TERROR_CARD = "공포 카드는 다음 침략자 단계에 발동.\n4장, 7장에서 공포 단계가 올라 승리가 쉬워져요.";
    static final String TERROR_RESOLVE = "지금 공포 단계의 효과만 적용돼요.";
    static final String BEASTS = "짐승: '짐승 습격' 때 1마리당 피해 2.\n탐험이 오면 정찰대 1개를 쫓아내고 사라져요.";
    static final String LATE = "이제 탐험마다 정찰대가 1개 더 와요.\n침략자의 마지막 몰아치기예요!";
    static final String SCARED = "한 라운드에 한 땅에서 공포가 2 이상 생기면\n침략자가 겁먹어 그 땅 다음 건설을 건너뛰어요.";
    static final String TRACKS = "존재를 놓으면 그 트랙 칸이 열려요.\n에너지 = 매 차례 수입, 카드 수 = 낼 수 있는 장수";

    static final String FEAR_LONG =
        "공포: 마을 파괴 +1, 요새 파괴 +2, 카드 효과\n" +
        "공포 막대가 차면 공포 카드 1장";

    static final String TERROR_CARD_LONG =
        "공포 카드는 다음 침략자 단계에 발동\n" +
        "공포 카드 9장을 모두 얻으면 즉시 승리";

    static final String TERROR_RESOLVE_LONG = TERROR_RESOLVE;

    static final String BEASTS_LONG =
        "짐승은 스스로 움직이지 않아요.\n" +
        "'짐승 습격' 때 같은 땅 침략자에게 1마리당 피해 2\n" +
        "약탈 피해 2마다 1마리 쓰러짐\n" +
        "탐험이 오면 정찰대 1개를 쫓아내고 1마리 사라짐";

    static final String TRACKS_LONG =
        "존재를 섬에 놓을 때 꺼낼 트랙을 고르면, 그 칸이 열려 값이 올라요.\n" +
        "에너지: 매 차례 수입. 남으면 이월\n" +
        "카드 수: 한 차례에 낼 수 있는 장수\n" +
        "'3+불' 칸: 그 원소를 매 차례 1개\n" +
        "'회수' 칸: 매 성장 뒤 버린 카드 1장 회수";

    static final String WILDS = "덤불: 탐험을 1번 막고 사라져요.";
    static final String DISEASE = "열병: 건설을 1번 막고 사라져요.";
    static final String STRIFE = "분열: 약탈 때 가장 센 침략자 1개가 쉬어요.";

    /** 공포 단계별 승리 조건 표 (지금 단계에 ▶) */
    static String stages(Game g) {
        int lv = g.terrorLevel(), lv2 = g.c("terror_level2_at"), lv3 = g.c("terror_level3_at"), all = g.terrorEarned + g.terrorDeck.size();
        return (lv == 1 ? "▶ " : "   ") + "1단계: 침략자가 하나도 없으면 승리\n"
             + (lv == 2 ? "▶ " : "   ") + "2단계 (공포 카드 " + lv2 + "장): 마을과 요새가 없으면 승리\n"
             + (lv == 3 ? "▶ " : "   ") + "3단계 (공포 카드 " + lv3 + "장): 요새가 없으면 승리\n"
             + "   공포 카드 " + all + "장을 모두 얻으면 즉시 승리";
    }

    /** 공포 단계별 승리 조건 안내 */
    static String level(int lv, Game g) {
        int lv2 = g.c("terror_level2_at"), lv3 = g.c("terror_level3_at"), all = g.terrorEarned + g.terrorDeck.size();
        StringBuilder sb = new StringBuilder();
        if (lv > 1) sb.append("승리 조건이 쉬워졌어요.\n");
        sb.append(lv == 1 ? "▶ " : "   ").append("1단계: 섬에 침략자가 하나도 없으면 승리\n");
        sb.append(lv == 2 ? "▶ " : "   ").append("2단계 (공포 카드 " + lv2 + "장): 마을과 요새가 없으면 승리\n");
        sb.append(lv == 3 ? "▶ " : "   ").append("3단계 (공포 카드 " + lv3 + "장): 요새가 없으면 승리\n");
        sb.append("   공포 카드 " + all + "장을 모두 얻으면 즉시 승리\n");
        sb.append("패배: 병든 섬의 황폐 바닥 · 존재 전멸 · 침략자 덱 바닥");
        return sb.toString();
    }
}
