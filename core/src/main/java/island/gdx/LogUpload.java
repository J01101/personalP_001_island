package island.gdx;

import java.util.List;
import java.util.Map;

import com.badlogic.gdx.Gdx;

import island.engine.PlayRecord;
import island.engine.Rules;

/**
 * 플레이 기록을 개발자의 기록 저장소(GitHub)에 올린다. 버튼을 눌렀을 때만 올리고, 저절로 보내지 않는다.
 * 토큰은 이 기기의 저장소에만 두고 기록·화면·콘솔 글 어디에도 적지 않는다. 테스트용이라 다른 사람의 기록을 모으는 데는 쓰지 않는다.
 */
public final class LogUpload {
    static final String REPO = "J01101/personalP_001_island_playLog", TOKEN = "island-log-token";

    /** 실행기가 하는 일 (지금은 웹만). 답은 나중에 온다 */
    public interface Net {
        /** 토큰을 묻는 창. 취소하면 빈 글 */
        void askToken(Reply r);
        /** 새 파일 만들기. 답은 HTTP 상태 번호, 연결되지 않으면 "0" */
        void put(String repo, String path, String token, String message, String text, Reply r);
        /** 빌드 표시 (어느 버전에서 둔 판인지) */
        String build();
    }
    public interface Reply { void done(String s); }

    boolean busy, failed;
    /** 버튼 옆 안내 한 줄 (없으면 null) */
    String note;

    boolean available() { return IslandApp.logNet != null; }
    boolean ready() { return available() && LocalStore.exists(TOKEN); }

    void askToken(final Runnable after) {
        IslandApp.logNet.askToken(new Reply() { @Override public void done(final String s) {
            later(new Runnable() { @Override public void run() {
                if (!s.isEmpty()) {
                    boolean ok = s.matches("[A-Za-z0-9_]{20,255}");
                    if (ok) LocalStore.write(TOKEN, s);
                    failed = false; note = ok ? "토큰을 저장했어요" : "토큰 모양이 아니에요. 다시 복사해 보세요";
                }
                after.run();
            } });
        } });
    }
    void forget() { LocalStore.delete(TOKEN); failed = false; note = "토큰을 지웠어요"; }

    /** 업데이트 전에 시작해 예전 규칙으로 이어 둔 판이면 그렇다고 (빌드 날짜만으로는 알 수 없음) */
    private static String oldRules(PlayRecord r) {
        String at = r == null ? null : r.specMap().get("rules");
        return at == null || Integer.parseInt(at) >= Rules.NOW ? "" : "\n규칙: " + at + " (지금은 " + Rules.NOW + "). 업데이트 전에 시작해 예전 규칙으로 이어 둔 판";
    }

    void send(String text, final Runnable after) {
        if (text == null) { note = "올릴 기록이 아직 없어요"; return; }
        String token = LocalStore.read(TOKEN); if (token == null) return;
        List<PlayRecord> l = PlayRecord.readAll(text); PlayRecord r = l.isEmpty() ? null : l.get(l.size() - 1);
        String path = path(r), title = r == null ? "판 기록" : r.line();
        busy = true; note = null;
        IslandApp.logNet.put(REPO, path, token, "플레이 기록: " + title, title + "\n빌드: " + IslandApp.logNet.build() + oldRules(r) + "\n\n" + text, new Reply() { @Override public void done(final String s) {
            later(new Runnable() { @Override public void run() { busy = false; result(s); after.run(); } });
        } });
    }

    /** logs/2026-12-28/1014-route-ember-loss-R10-seed900.md . 같은 판을 다시 올리면 같은 이름 */
    static String path(PlayRecord r) {
        String when = r == null || r.when.length() < 16 ? PlayLog.now() : r.when;
        String day = when.length() >= 16 ? when.substring(0, 10) : "unknown", time = when.length() >= 16 ? when.substring(11, 16).replace(":", "") : "0000";
        if (r == null) return "logs/" + day + "/" + time + "-unknown.md";
        Map<String, String> m = r.specMap(); String[] p = r.result.split("\\|");
        String mode = "true".equals(m.get("route")) ? "route" : "true".equals(m.get("lake")) ? "lake" : !get(m, "run").isEmpty() ? "run" : !get(m, "campaign").isEmpty() ? "campaign" : "single";
        String spirit = get(m, "spirits").replace(",", "+");
        String end = p.length > 1 ? (r.won() ? "win" : "loss") + "-R" + p[1] : "playing-" + r.answers.size();
        return "logs/" + day + "/" + time + "-" + mode + (spirit.isEmpty() ? "" : "-" + spirit) + "-" + end + "-seed" + get(m, "seed") + ".md";
    }
    private static String get(Map<String, String> m, String k) { String v = m.get(k); return v == null ? "" : v; }

    /** 상태 번호를 안내 글로. 422 = 같은 이름의 파일이 이미 있음 (같은 판을 두 번 올림) */
    private void result(String s) {
        failed = false;
        if (s.equals("200") || s.equals("201")) { note = "올렸어요"; return; }
        if (s.equals("422")) { note = "이미 올린 판이에요"; return; }
        failed = true;
        String why = s.equals("401") ? "토큰이 틀렸거나 기한이 지났어요" : s.equals("403") || s.equals("404") ? "토큰에 이 저장소의 쓰기 권한이 없어요" : s.equals("0") ? "인터넷에 연결되지 않았어요" : "GitHub 오류 " + s;
        note = "못 올렸어요. " + why + ". 다시 누르면 복사해요";
    }
    private static void later(Runnable r) { Gdx.app.postRunnable(r); }
}
