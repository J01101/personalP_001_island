package island.console;

import island.engine.DataSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** 폴더에서 데이터 파일을 읽는다. */
class FolderData implements DataSource {
    final Path dir;
    FolderData(Path dir) { this.dir = dir; }
    @Override public String read(String path) {
        Path p = dir.resolve(path);
        if (!Files.exists(p)) return null;
        try { return new String(Files.readAllBytes(p), StandardCharsets.UTF_8); }
        catch (IOException e) { throw new RuntimeException(p + " 을(를) 읽을 수 없습니다: " + e.getMessage(), e); }
    }
}
