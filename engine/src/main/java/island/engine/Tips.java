package island.engine;

/** 처음 보는 규칙을 알려 주는 짧은 글 (화면판이 한 번씩 보여 줌). */
final class Tips {
    private Tips() { }

    // ---- 처음 한 번 뜨는 말풍선용 짧은 글 (도움말엔 *_LONG). 원칙: 짧은 두 줄.
    static final String DAMAGE = "침식마다 피해를 나눠 줘요.\n남은 피해는 라운드 끝까지 쌓여요.";
    static final String BLIGHT_FLIP = "이제 얼룩이 옆 땅으로 번져요.\n얼룩이 다 차면 패배해요.";
    static final String FEAR = "막대가 차면 혼란 카드를 얻어요.\n모을수록 승리가 쉬워져요.";
    static String terrorCard(Game g) {
        return "다음 앨리스의 차례에 효과가 나와요.\n" + g.c("terror_level2_at") + "장을 모으면 승리가 쉬워져요.";
    }
    static final String TERROR_RESOLVE = "지금 혼란 단계의 효과만 적용돼요.";
    static final String BEASTS = "'병정 습격' 때 침식에 피해 2를 줘요.\n등장이 오면 침식Ⅰ 1개를 쫓아내요.";
    static final String LATE = "마지막 몰아치기예요!\n이제 등장마다 침식Ⅰ이 1개 더 와요.";
    static String scared(int at) { return "한 땅에 혼란이 " + at + " 이상 생기면\n그 땅은 다음 강화를 건너뛰어요."; }
    static final String TRACKS = "꿈조각을 놓으면 다음 칸이 열려요.\n에너지는 매 차례 받고, 카드 수만큼 내요.";

    static final String FEAR_LONG =
        "혼란: 침식Ⅱ 파괴 +1, 침식Ⅲ 파괴 +2, 카드 효과\n" +
        "혼란 막대가 차면 혼란 카드 1장";

    static final String TERROR_CARD_LONG = "혼란 카드는 다음 앨리스의 차례에 발동";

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

    static final String WILDS = "등장을 1번 막고 사라져요.";
    static final String DISEASE = "강화를 1번 막고 사라져요.";
    static final String STRIFE = "공격 때 가장 센 침식 1개가 쉬어요.";

    static final String INNATE = "낸 카드의 원소가 모이면 열려요.\n에너지 없이 쓸 수 있어요.";
    static final String EVENT = "앨리스의 차례 전에 한 번씩 일어나요.\n좋은 일도, 나쁜 일도 있어요.";
    static final String WIN_ROUTE = "이 지역의 침식을 모두 없애면 보상을 받고 다음 길을 골라요.\n토끼굴까지 되찾으면 완주예요.";
    static String winLake(int last) { return "이 지역의 침식을 모두 없애면 다음 지역이 열려요.\n토끼굴에서 " + last + "라운드를 버티면 완주예요."; }
    static final String WIN_RUN = "침식을 모두 없애거나 라운드를 버티면 다음 지역으로 가요.\n토끼굴까지 넘기면 완주예요.";
    static final String WIN = "침식을 모두 없애면 승리예요.\n혼란 카드를 모으면 더 쉬워져요.";
    /** 혼란 단계가 오른 순간. 단계별 조건 전체는 위쪽 막대를 누르면 나오는 창(GoalPopup)에 있다 */
    static String level(String goal) { return "승리 조건이 쉬워졌어요.\n이제 " + goal + "만 없애면 승리예요."; }
}
