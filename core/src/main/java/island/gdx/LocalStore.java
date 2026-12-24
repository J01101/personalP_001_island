package island.gdx;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

/**
 * 작은 글 파일 저장소 (자동 저장, 슬롯, 프로필).
 * PC·안드로이드는 Gdx.files.local 파일, 웹(브라우저)은 파일이 남지 않으므로 Preferences(= 브라우저 localStorage)에도 같이 적는다.
 * 읽을 때는 파일이 있으면 파일, 없으면 Preferences.
 */
final class LocalStore {
    private LocalStore() { }
    private static Preferences prefs;
    private static Preferences prefs() {
        if (prefs == null) prefs = Gdx.app.getPreferences("island-store");
        return prefs;
    }
    static boolean web() { return Gdx.app != null && Gdx.app.getType() == Application.ApplicationType.WebGL; }

    static boolean exists(String name) {
        try { if (!web() && Gdx.files.local(name).exists()) return true; } catch (Exception ignored) { }
        try { return !prefs().getString(name, "").isEmpty(); } catch (Exception e) { return false; }
    }
    static String read(String name) {
        try { if (!web() && Gdx.files.local(name).exists()) return Gdx.files.local(name).readString("UTF-8"); } catch (Exception ignored) { }
        try { String s = prefs().getString(name, ""); return s.isEmpty() ? null : s; } catch (Exception e) { return null; }
    }
    static void write(String name, String text) {
        if (!web()) {
            try { Gdx.files.local(name).writeString(text, false, "UTF-8"); }
            catch (Exception e) { Gdx.app.error("island", "파일 저장 실패: " + name, e); }
        }
        try { prefs().putString(name, text); prefs().flush(); }
        catch (Exception e) { Gdx.app.error("island", "저장 실패: " + name, e); }
    }
    /** 웹에서는 지운 항목이 브라우저 저장소에 남는 때가 있어서 먼저 빈 글로 덮는다 (빈 글 = 없음) */
    static void delete(String name) {
        try { if (!web() && Gdx.files.local(name).exists()) Gdx.files.local(name).delete(); } catch (Exception ignored) { }
        try { if (prefs().contains(name)) { prefs().putString(name, ""); prefs().flush(); prefs().remove(name); prefs().flush(); } } catch (Exception ignored) { }
    }
}
