package island.engine;

import java.util.*;

/**
 * 게임과 화면(콘솔, libGDX 등) 사이의 입출력 경계.
 * 게임 로직은 이 클래스만 통해 출력하고 선택을 받는다.
 *  - 콘솔: island.console.ConsoleIo
 *  - 그래픽: island.gdx.GdxIo (게임을 별도 스레드에서 돌리고 ask 에서 화면 입력을 기다림)
 */
public abstract class Io {
    /** 도움말 / 지도 텍스트. 게임이 시작될 때 채워진다. */
    public Supplier<String> help = new Supplier<String>() { public String get() { return "도움말이 없습니다."; } };
    public Supplier<String> map = new Supplier<String>() { public String get() { return "지도가 아직 없습니다."; } };
    /** 화면이 게임 상태를 읽어 가는 통로. 게임이 시작될 때 채워진다 (콘솔은 쓰지 않음). */
    public Game game;

    /** Java 8 / MobiVM 호환을 위해 java.util.function 대신 직접 정의. */
    public interface Supplier<T> { T get(); }

    /** 선택지 종류. 그래픽 화면이 어떻게 보여 줄지 정하는 데 쓴다. */
    public static final String KIND_CHOICE = "choice", KIND_LAND = "land", KIND_CARD = "card", KIND_GROWTH = "growth";
    /** 카드 몇 장 중 하나 고르기 (새 능력 획득, 회수, 잊기). cards 에 카드 정보가 들어 있다. */
    public static final String KIND_PICK = "pick";
    /** 이번에 해결할 능력 고르기 (낸 카드·선천 능력). cards 에 능력 정보, ids 에 id 가 들어 있다. 콘솔은 일반 목록과 같다. */
    public static final String KIND_ORDER = "order";
    /** 존재를 가져올 트랙 고르기. ids 가 "energy" / "plays". 콘솔은 일반 목록과 같다. */
    public static final String KIND_TRACK = "track";
    /** 카드 내기를 마치고 턴을 넘기는 확인 (선택지 하나라도 화면에서 직접 누름) */
    public static final String KIND_DONE = "done";
    /** 길 고르기: 다음에 열 지역 고르기. ids 가 지역 id. 콘솔은 일반 목록과 같다. */
    public static final String KIND_REGION = "region";
    /** previewTitle 이 이 글로 시작하면 이벤트·혼란 카드의 효과를 적용할 땅 고르기 (뒤가 효과 글) */
    public static final String EFFECT = "효과: ";

    /** 선택지 하나. 키(입력할 숫자)·추천 점수·추천 이유는 null 가능. 건너뛰기를 고르면 -1. */
    public static class Ask {
        public String prompt; public List<String> labels = new ArrayList<>(); public List<Integer> keys; public double[] scores; public String[] reasons;
        public String skipLabel; public String skipReason;
        /** KIND_* 중 하나. KIND_LAND 이면 keys 가 땅 번호, KIND_CARD 이면 ids 가 카드 id. */
        public String kind = KIND_CHOICE;
        public List<String> ids;
        /** KIND_PICK 일 때 고를 카드들 (labels 와 같은 순서). */
        public List<Snapshot.CardView> cards;
        /** KIND_LAND 일 때 땅 이름만 (labels 와 같은 순서). 그래픽 화면의 짧은 선택지에 쓴다. */
        public List<String> names;
        /** KIND_LAND 에서 능력 대상을 고를 때: 땅마다 이 능력을 쓰면 일어날 일 미리보기 (없으면 null) */
        public List<String> previews;
        /** 선택지마다 짧은 꼬리표 (예: 카드 고르기에서 "약탈 막기"). 없으면 null */
        public List<String> notes;
        /** 선택지마다 이걸 고르면 쓸 수 있는 땅 번호 (성장의 꿈조각, 카드·능력의 대상). 화면 표시용, 콘솔·봇은 null */
        public List<List<Integer>> lands;
        /** 카드마다 이번 라운드에 막을 수 있는 땅 (Game.aim). 배우는 말풍선용, 콘솔·봇은 null */
        public List<String> aims;
        /** 미리보기의 능력 이름 */
        public String previewTitle;
        /** 점수가 모두 0 이하면 자동 진행(봇, 미리 굴려 보기)도 건너뛰기를 고름 (유산: 쓸 데가 없으면 아낌) */
        public boolean mayPass;
        public Ask(String prompt) { this.prompt = prompt; }
        public int key(int i) { return keys != null ? keys.get(i) : i + 1; }
    }

    /** 화면에 한 줄(여러 줄 가능) 출력. */
    public abstract void println(String s);
    public void println() { println(""); }
    /** 묻지 않고 첫 번째로 넘어가는 질문인지: 규칙 27까지, 고를 것이 하나뿐이고 건너뛸 수도 없을 때 (능력 순서와 턴 넘기기는 늘 물음). 답을 기록하고 재생하는 쪽이 모두 이 기준을 따른다 */
    public final boolean passes(Ask a) {
        return a.labels.size() == 1 && a.skipLabel == null && !KIND_ORDER.equals(a.kind) && !KIND_DONE.equals(a.kind) && game != null && !game.ver.askOne;
    }
    /** 선택을 받는다. 선택지 번호(0부터), 건너뛰기면 -1. */
    public abstract int ask(Ask a);
    /** 잠깐 멈춰 플레이어가 읽게 한다. */
    public void pause() { pause("(Enter를 눌러 계속)"); }
    public abstract void pause(String msg);
    /** 침략자 단계 같은 긴 흐름 중간에 멈춤. title 은 그래픽 화면 결과 창 제목 (콘솔은 보통 멈춤과 같음). */
    public void pauseStep(String title) { pause(); }
    /**
     * 이벤트·혼란 카드를 펼쳤을 때의 멈춤. asks = 이 카드가 곧바로 고를 것을 물을 듯하면 true:
     * 화면은 멈추는 대신 그 질문에 카드 설명을 같이 보여 줄 수 있다. 카드 처리가 끝나면 cardEnd 가 불린다.
     */
    public void cardStep(String title, boolean asks) { pauseStep(title); }
    /** 카드 처리가 끝남. 묻지 않고 지나가 아직 못 보여 준 설명이 있으면 화면이 여기서 보여 준다. */
    public void cardEnd() { }
    /** 튜토리얼 안내 상자. 콘솔은 테두리 상자로 출력하고 멈춘다. */
    public void tutorial(String text) {
        println("\n+--- 튜토리얼 ------------------------------------");
        for (String line : text.split("\n")) println("| " + line);
        println("+-------------------------------------------------");
        pause();
    }
    /**
     * 지도 연출용 사건 (콘솔은 무시). 게임 상태가 바뀐 직후에 불린다.
     * type: explore, build, ravage, blight, destroy, native_lost, presence_lost, move, fear, defend, blocked, prevented, upgrade, downgrade, add, heal, presence
     * land: 땅 번호 (-1 = 땅 없음), to: 이동한 곳 (move 일 때, 아니면 -1), text: 짧은 설명 ("마을 건설")
     */
    public void event(String type, int land, int to, String text) { }
    /**
     * 처음 보는 규칙 알려 주기 (콘솔은 무시). key 가 같은 알림은 화면이 한 번만 보여 준다.
     * 게임 진행에는 영향이 없다.
     */
    public void tip(String key, String title, String text) { }

    /** 화면이 지도를 직접 그리면 true. 그러면 게임이 텍스트 지도를 출력하지 않는다. */
    public boolean drawsMap() { return false; }
    /** 그래픽 화면이면 true. 화면에 이미 보이는 정보(상태 숫자, 트랙, 손패 목록, 땅 상세, 예보)는 글로 다시 출력하지 않는다. */
    public boolean visual() { return drawsMap(); }

    /** 기록에 남길 선택 줄 머리표 */
    public static final String CHOICE_MARK = "▶ ";
    /** 기록에 남길 선택 한 줄 ("▶ 질문: 고른 것"). 적을 것이 없으면 null */
    public static String choiceLine(Ask a, int v) {
        String what;
        if (v == -1) what = a.skipLabel != null ? a.skipLabel : "건너뛰기";
        else if (v < 0 || v >= a.labels.size()) return null;
        else if (KIND_LAND.equals(a.kind) && a.names != null && v < a.names.size()) what = a.names.get(v);
        else what = a.labels.get(v);
        String q = a.prompt == null ? "" : a.prompt.split("\n")[0].trim();
        if (q.endsWith(":")) q = q.substring(0, q.length() - 1).trim();
        return CHOICE_MARK + (q.isEmpty() ? "" : q + (q.endsWith("?") ? " " : ": ")) + what.replaceAll(" ?인접:\\[[^\\]]*\\]", "").trim();
    }

    public int choose(String prompt, List<String> options) {
        Ask a = new Ask(prompt); a.labels.addAll(options); return ask(a);
    }
    public int choose(String prompt, List<String> options, double[] scores, String[] reasons) {
        Ask a = new Ask(prompt); a.labels.addAll(options); a.scores = scores; a.reasons = reasons; return ask(a);
    }

    /** 점수가 가장 높은 선택지 (noise 가 있으면 약간 무작위). */
    public static int best(Ask a, Random rnd) {
        int b = 0; double bv = -1e9;
        for (int i = 0; i < a.scores.length; i++) {
            double v = a.scores[i] + (rnd != null ? rnd.nextDouble() * 0.5 : 0);
            if (v > bv) { bv = v; b = i; }
        }
        if (a.mayPass && a.skipLabel != null && a.scores[b] <= 0) return -1;
        return b;
    }
    /** 추천 선택지 번호 (0부터), 건너뛰기 추천이면 -1, 추천이 없으면 -2. */
    public static int recommended(Ask a) {
        if (a.scores == null || a.labels.isEmpty()) return -2;
        int b = best(a, null);
        if (b < 0 || a.skipLabel != null && a.scores[b] <= 0) return -1;
        return b;
    }
    public static String hint(Ask a) {
        int b = recommended(a);
        if (b == -2) return "  [추천] 이 선택에는 정해진 추천이 없습니다. 원하는 대로 고르세요.";
        if (b == -1) return "  [추천] 0) " + a.skipLabel + (a.skipReason != null ? " - " + a.skipReason : "");
        String r = a.reasons != null && a.reasons[b] != null ? a.reasons[b] : "점수가 가장 높음";
        return "  [추천] " + a.key(b) + ") " + a.labels.get(b) + "\n         이유: " + r;
    }
}
