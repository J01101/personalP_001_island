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
        public Ask(String prompt) { this.prompt = prompt; }
        public int key(int i) { return keys != null ? keys.get(i) : i + 1; }
    }

    /** 화면에 한 줄(여러 줄 가능) 출력. */
    public abstract void println(String s);
    public void println() { println(""); }
    /** 선택을 받는다. 선택지 번호(0부터), 건너뛰기면 -1. */
    public abstract int ask(Ask a);
    /** 잠깐 멈춰 플레이어가 읽게 한다. */
    public void pause() { pause("(Enter를 눌러 계속)"); }
    public abstract void pause(String msg);
    /** 튜토리얼 안내 상자. 콘솔은 테두리 상자로 출력하고 멈춘다. */
    public void tutorial(String text) {
        println("\n+--- 튜토리얼 ------------------------------------");
        for (String line : text.split("\n")) println("| " + line);
        println("+-------------------------------------------------");
        pause();
    }
    /** 화면이 지도를 직접 그리면 true. 그러면 게임이 텍스트 지도를 출력하지 않는다. */
    public boolean drawsMap() { return false; }
    /** 그래픽 화면이면 true. 화면에 이미 보이는 정보(상태 숫자, 트랙, 손패 목록, 땅 상세, 예보)는 글로 다시 출력하지 않는다. */
    public boolean visual() { return drawsMap(); }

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
        return b;
    }
    /** 추천 선택지 번호 (0부터), 건너뛰기 추천이면 -1, 추천이 없으면 -2. */
    public static int recommended(Ask a) {
        if (a.scores == null || a.labels.isEmpty()) return -2;
        int b = best(a, null);
        if (a.skipLabel != null && a.scores[b] <= 0) return -1;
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
