package island.engine;

/**
 * 규칙 번호. 하던 판과 예전 기록은 시작할 때의 번호로 이어지고, 새 판과 봇은 늘 NOW 로 둔다 (Setup.Options.rules).
 * 이어하기는 저장한 답을 처음부터 다시 두는 방식이라, 묻는 순서나 결과가 달라지는 변경은 예전 판을 깨뜨린다. 그런 변경을 할 때:
 *  1. NOW 를 1 올리고 아래 목록에 한 줄 적는다. 다른 브랜치가 같은 번호를 먼저 썼으면 나중에 병합하는 쪽이 하나 더 올린다.
 *  2. 여기에 boolean 을 하나 더하고, Game 에서 ver.이름 으로 새 동작과 예전 동작을 가른다 (길 고르기의 수치는 Route.options).
 *  3. 새 번호의 기록을 만든다: ./gradlew engine:test --tests '*ReplayTest' -Drecords=write
 *     예전 번호의 기록 파일이 함께 바뀌었다면 예전 판이 깨진 것이다.
 *
 * 2 = 낸 카드도 안 쓰고 넘길 수 있음
 * 3 = 시작 카드 교체
 * 4 = 거점에서 쓰는 카드가 거점 기준을 따름
 * 5 = 피해 나누기 추천이 쌓임 패배를 봄
 * 6 = 시작 카드 받지 않기
 * 7 = 기본 카드 2장 무작위
 * 8 = 혼란 보상 회수가 낸 카드까지
 * 9 = 성장이 끝나면 꿈조각을 그대로 둘 수 있음 + 회차의 새 규칙
 * 10 = "내 백성"을 꿈조각이 부서지기 전에 잼
 * 11 = 회차 토끼굴의 등장 +1이 2라운드부터
 * 12 = 거울 호수에서 지역을 되찾으면 바로 넘어감
 * 13 = 길 고르기에서 이벤트·혼란 카드가 지나온 지역에 닿지 않음
 * 14 = 길 고르기는 되찾아야 넘어감 (예전 길 고르기 저장은 이어지지 않음)
 * 15 = 길 고르기의 거래 침식은 새 지역에만, 거친 지역의 등장 +1이 병정에게 통째로 막히지 않음
 * 16 = 거대 버섯 땅에서 병정 습격과 주민 반격도 2배, 강화·공격 무효가 같은 땅을 두 번 고르지 않음
 * 17 = 주민의 결의가 반격할 수 있는 땅만 내밀고 안 싸울 수 있음
 * 18 = 길 고르기에서 침식을 지나온 지역으로 못 옮김
 * 19 = 길 고르기 지도가 여섯 층이고 비전투 칸이 있음 (예전 길 고르기 저장은 이어지지 않음)
 * 20 = 길 고르기의 얼룩 한도 7, 두 번째 칸은 현실 2단계, 새 지역 경계의 침식Ⅰ 2 (19 저장은 예전 수치 그대로)
 * 21 = 짓밟기를 토끼굴로 옮기고 비좁은 집과 현실화를 넣음 (예전 저장은 그대로)
 * 22 = 혼란 카드·이벤트가 효과를 쓸 땅이 없으면 묻지 않고, 에너지가 모자라면 에너지를 내는 이벤트 선택지를 못 고름
 * 23 = 카드·선천 능력이 어느 땅에 써도 아무 일이 없으면 땅을 묻지 않음
 * 24 = "남는 웃음"이 혼란 카드마다 침식Ⅰ 2개를 쫓아냄, "꺼지지 않는 눈"이 꿈조각 옮기기 대신 선천 능력의 피해를 옆 땅에 번지게 함, 토끼굴은 침식을 모두 없애야 이기고 체력 +3이 없음, 새 지역에 처음부터 있던 얼룩을 없앰 (예전 저장은 그대로)
 * (번호가 없는 저장은 1)
 */
public final class Rules {
    public static final int NOW = 24;
    final int no;

    /** 낸 카드도 안 쓰고 넘길 수 있는 판인지. 이 규칙 전에 저장한 판은 질문이 달라지면 이어지지 않으므로 false */
    final boolean passable;
    /** 시작 카드 교체를 하는 판인지. 이 규칙 전에 저장한 판은 질문이 달라지면 이어지지 않으므로 false */
    final boolean startSwap;
    /** 거점에서 재는 카드가 거점 기준(sacred_at)을 따르는지. 예전 규칙(꿈조각 2개)으로 저장한 판만 false */
    final boolean sacredSource;
    /** 피해 나누기 추천이 "한 땅에 침식Ⅱ·Ⅲ n개면 패배" 규칙을 봄 (예전 저장 게임은 false) */
    final boolean stackSplit;
    /** 시작 카드를 받지 않을 수 있고, 뺄 후보에 받은 카드가 없는 판인지. 이 규칙 전에 저장한 판은 받은 카드를 도로 빼는 방식 */
    final boolean startSkip;
    /** 혼란 보상 회수가 이번 라운드에 낸 카드까지 돌려줌 (예전 저장은 버린 카드만) */
    final boolean reclaimPlayed;
    /** 성장 칸을 다 연 뒤 꿈조각을 옮기지 않고 그대로 둘 수 있는 판인지 (예전 저장은 꼭 옮겨야 함) */
    final boolean stayable;
    /** "내 백성"을 꿈조각이 부서지기 전에 재는지 (예전 저장은 부서진 뒤에 재서 예보와 달랐음) */
    final boolean wardFirst;
    /** 옛 기록 재생용: 끄면 후반 압박이 late_explore_from_round 를 기다리지 않음 */
    final boolean lateDelay;
    /** 지나온 지역의 땅: 침식이 남아 있어도 움직이지 않음 */
    final boolean pastStill;
    /** 거친 지역의 "등장 때마다 1개 더"를 병정이 쫓아내기 전에 더하는지 (예전 저장은 병정이 있으면 통째로 사라졌음) */
    final boolean threatFirst;
    /** 길 고르기의 거래에서 오는 침식을 새 지역에만 놓는지 (예전 저장은 방금 되찾은 지역에도 놓았음) */
    final boolean dealAhead;
    /** "땅 두 곳의 강화 무효"가 같은 땅을 두 번 고르지 않는지 (예전 저장은 고를 수 있었음) */
    final boolean pickOther;
    /** 거대 버섯 땅에서 병정 습격·주민 반격·꿈조각 에너지도 2배인지 (예전 저장은 그대로였음) */
    final boolean strikeTwice;
    /** 혼란 카드 "주민의 결의"가 반격할 수 있는 땅만 내밀고 안 싸울 수도 있는지 (예전 저장은 아니었음) */
    final boolean fightPick;
    /** 길 고르기에서 침식을 지나온 지역으로 못 옮기는지 (예전 저장은 옮길 수 있었음) */
    final boolean keepAhead;
    /** 혼란 카드·이벤트가 효과를 쓸 땅이 없으면 묻지 않고, 에너지가 모자라면 에너지를 내는 선택지를 못 고르는지 (예전 저장은 헛쓰이거나 공짜로 냈음) */
    final boolean noWaste;
    /** 카드·선천 능력이 어느 땅에 써도 아무 일이 없으면 땅을 묻지 않는지 (예전 저장은 물었음) */
    final boolean noIdle;
    /** 규칙 24의 고유 규칙: "남는 웃음"은 혼란 카드마다 침식Ⅰ을 쫓아내고, "꺼지지 않는 눈"은 꿈조각 옮기기 대신 선천 능력의 피해가 옆 땅에 번짐 */
    final boolean newSpecials;

    Rules(int no) {
        this.no = no;
        passable = no >= 2;
        startSwap = no >= 3;
        sacredSource = no >= 4;
        stackSplit = no >= 5;
        startSkip = no >= 6;
        reclaimPlayed = no >= 8;
        stayable = no >= 9;
        wardFirst = no >= 10;
        lateDelay = no >= 11;
        pastStill = no >= 13;
        threatFirst = no >= 15;
        dealAhead = no >= 15;
        pickOther = no >= 16;
        strikeTwice = no >= 16;
        fightPick = no >= 17;
        keepAhead = no >= 18;
        noWaste = no >= 22;
        noIdle = no >= 23;
        newSpecials = no >= 24;
    }
}
