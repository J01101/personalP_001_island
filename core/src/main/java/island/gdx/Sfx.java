package island.gdx;

import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Disposable;

/**
 * 효과음과 진동. assets/sounds/이름.wav (또는 .ogg/.mp3) 가 있으면 그 소리를 낸다.
 * 지금 들어 있는 소리는 tools/gen_sounds.py 로 만든 임시 소리이므로, 같은 이름의 파일로 바꾸면 된다.
 * 이름: click card_play card_use hit explore build ravage blight destroy fear terror presence move prevent warn win lose
 * 소리 장치가 없는 환경에서도 게임이 멈추지 않도록 실패는 조용히 넘긴다.
 */
class Sfx implements Disposable {
    private final Map<String, Sound> sounds = new HashMap<>();
    private final Profile profile;
    Sfx(Profile profile) { this.profile = profile; }
    private float lastTime; private String lastName;

    void play(String name) { play(name, 1f); }
    void play(String name, float volume) {
        if (!profile.soundOn) return;
        // 같은 소리가 아주 짧은 간격으로 겹치면 한 번만
        float now = System.nanoTime() / 1e9f;
        if (name.equals(lastName) && now - lastTime < 0.06f) return;
        lastName = name; lastTime = now;
        Sound s = get(name);
        if (s != null) try { s.play(volume * profile.volume); } catch (Exception ignored) { }
    }

    /** 건너뛰었을 때 긴 소리를 끊는다 */
    void stop(String name) { Sound s = sounds.get(name); if (s != null) try { s.stop(); } catch (Exception ignored) { } }

    /** 진동 (안드로이드). ms 밀리초 */
    void vibrate(int ms) {
        if (!profile.vibrateOn) return;
        try { Gdx.input.vibrate(ms); } catch (Exception ignored) { }
    }

    private Sound get(String name) {
        if (sounds.containsKey(name)) return sounds.get(name);
        Sound s = null;
        for (String ext : new String[]{".wav", ".ogg", ".mp3"}) {
            FileHandle f = Gdx.files.internal("sounds/" + name + ext);
            if (f.exists()) {
                try { s = Gdx.audio.newSound(f); } catch (Throwable t) { Gdx.app.log("sfx", "소리를 열 수 없음: " + f.path()); }
                break;
            }
        }
        sounds.put(name, s);
        return s;
    }

    @Override public void dispose() { for (Sound s : sounds.values()) if (s != null) s.dispose(); }
}
