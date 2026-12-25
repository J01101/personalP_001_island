package island.gdx;

import island.engine.DataSource;
import island.engine.Run;

/** 회차 시험판 진행 저장 (지역 하나가 끝나거나 무언가 고를 때마다). 판 도중 상태는 SaveStore 가 맡고, 그 안에도 판을 시작할 때의 회차 상태가 들어 있다. */
final class RunStore {
    private RunStore() { }
    static final String NAME = "island-run.txt";

    static boolean exists() { return LocalStore.exists(NAME); }
    /** 저장된 회차 (없거나 읽을 수 없으면 null) */
    static Run load(DataSource ds) {
        String t = LocalStore.read(NAME);
        if (t == null) return null;
        try { Run r = Run.load(ds, t); return r.spiritId == null ? null : r; } catch (RuntimeException e) { return null; }
    }
    static void save(Run r) { LocalStore.write(NAME, r.save()); }
    static void delete() { LocalStore.delete(NAME); }
}
