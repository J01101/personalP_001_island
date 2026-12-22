package island.gdx;

import java.util.ArrayList;
import java.util.List;

import island.engine.PlayRecord;

/**
 * 판 요약 기록 보관 (기기 안에만, 최근 MAX 판). 기록 · 업적 화면에서 복사해 대화창에 붙여 넣으면
 * 같은 판(시드·설정·모든 선택)을 콘솔에서 다시 두거나 봇과 비교할 수 있다 (PlayRecord, console --replay).
 */
final class PlayLog {
    private PlayLog() { }
    static final String NAME = "island-playlog.txt";
    static final int MAX = 30;

    static synchronized List<PlayRecord> all() { return PlayRecord.readAll(LocalStore.read(NAME)); }

    static synchronized void add(PlayRecord r) {
        List<PlayRecord> l = all();
        l.add(r);
        while (l.size() > MAX) l.remove(0);
        StringBuilder sb = new StringBuilder();
        for (PlayRecord x : l) sb.append(x.write());
        LocalStore.write(NAME, sb.toString());
    }

    /** 복사용 글: 최근 n 판 (n <= 0 이면 전부) */
    static synchronized String text(int n) {
        List<PlayRecord> l = all();
        int from = n <= 0 ? 0 : Math.max(0, l.size() - n);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < l.size(); i++) sb.append(l.get(i).write());
        return sb.toString();
    }

    static synchronized void clear() { LocalStore.delete(NAME); }

    /** "2026-12-22 14:03" (실패하면 빈 글) */
    static String now() {
        try { return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(new java.util.Date()); }
        catch (Throwable e) { return ""; }
    }
}
