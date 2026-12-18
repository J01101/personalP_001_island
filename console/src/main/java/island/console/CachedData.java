package island.console;

import island.engine.DataSource;
import java.util.concurrent.ConcurrentHashMap;

/** 데이터 파일을 한 번만 읽어 두는 DataSource (봇 시뮬레이션이 판을 여러 번 다시 만들 때 디스크를 안 읽게) */
final class CachedData implements DataSource {
    private final DataSource src;
    private final ConcurrentHashMap<String, String> cache = new ConcurrentHashMap<>();
    private static final String NONE = "\u0000none";
    CachedData(DataSource src) { this.src = src; }
    @Override public String read(String path) {
        String v = cache.computeIfAbsent(path, p -> { String r = src.read(p); return r == null ? NONE : r; });
        return v == NONE ? null : v;
    }
}
