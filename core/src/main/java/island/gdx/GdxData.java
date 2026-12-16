package island.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import island.engine.DataSource;

/** assets/data/ 에서 데이터 파일을 읽는다 (PC, 안드로이드, iOS 공통). */
public class GdxData implements DataSource {
    @Override public String read(String path) {
        FileHandle f = Gdx.files.internal("data/" + path);
        if (!f.exists()) return null;
        return f.readString("UTF-8");
    }
}
