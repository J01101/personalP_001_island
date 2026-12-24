package island.engine;

/**
 * 데이터 파일(settings.txt 등)을 읽어 오는 방법.
 * 콘솔은 폴더에서, libGDX 는 assets 에서 읽는다. (java.nio.file 을 쓰지 않아 안드로이드/iOS 에서도 동작)
 */
public interface DataSource {
    /** path 예: "cards.txt", "lesson/invaders.txt". 파일이 없으면 null. */
    String read(String path);
}
