package island.gdx;

/**
 * 도움 기능의 횟수 제한: 추천은 한 판에 HINTS 번, 되돌리기는 라운드마다 UNDOS 번.
 * 쓴 횟수를 판(seed)마다 바로 적어 두어 되돌리기·이어하기·불러오기로 다시 차지 않는다.
 * 파일 한 줄 = "seed=추천 쓴 횟수,되돌리기를 센 라운드,그 라운드에 쓴 횟수"
 */
final class UseLimit {
    static final int HINTS = 5, UNDOS = 3;
    private static final String FILE = "island-uses.txt";
    /** 기억할 판 수 (저장 슬롯보다 넉넉히) */
    private static final int KEEP = 12;

    private final long seed; private int hints, round, undos;

    UseLimit(long seed) {
        this.seed = seed;
        for (String s : lines()) if (s.startsWith(seed + "=")) {
            try {
                String[] p = s.substring(s.indexOf('=') + 1).trim().split(",");
                hints = Integer.parseInt(p[0]); round = Integer.parseInt(p[1]); undos = Integer.parseInt(p[2]);
            } catch (RuntimeException e) { hints = round = undos = 0; }
        }
    }
    boolean of(long seed) { return this.seed == seed; }

    int hintsLeft() { return Math.max(0, HINTS - hints); }
    /** 라운드가 넘어갔으면 되돌리기 횟수가 다시 찬다 */
    int undosLeft(int now) { return now > round ? UNDOS : Math.max(0, UNDOS - undos); }
    void useHint() { hints++; save(); }
    void useUndo(int now) { if (now > round) { round = now; undos = 0; } undos++; save(); }

    private void save() {
        StringBuilder sb = new StringBuilder().append(seed).append('=').append(hints).append(',').append(round).append(',').append(undos).append('\n');
        int n = 1;
        for (String s : lines()) if (!s.isEmpty() && !s.startsWith(seed + "=") && n++ < KEEP) sb.append(s).append('\n');
        LocalStore.write(FILE, sb.toString());
    }
    private static String[] lines() { String t = LocalStore.exists(FILE) ? LocalStore.read(FILE) : null; return t == null ? new String[0] : t.split("\n"); }
}
