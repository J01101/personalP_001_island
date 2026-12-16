package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

/**
 * 진행 중인 판 저장. 판 설정(시드 포함)과 지금까지 고른 답 번호들만 적어 두고,
 * 이어하기 때 같은 시드로 판을 다시 만든 뒤 답을 차례로 넣어 그 자리까지 되돌린다.
 * 앱이 백그라운드에서 꺼져도 마지막 선택까지 복구된다.
 */
class SaveStore {
    static final class Saved { GameSpec spec; List<Integer> answers = new ArrayList<>(); String info = ""; }

    private FileHandle file() { return Gdx.files.local("island-save.txt"); }

    boolean exists() { try { return file().exists(); } catch (Exception e) { return false; } }

    Saved load() {
        try {
            String text = file().readString("UTF-8");
            Saved s = new Saved();
            s.spec = GameSpec.read(text);
            for (String line : text.split("\n")) {
                if (line.startsWith("answers=")) {
                    String v = line.substring(8).trim();
                    if (!v.isEmpty()) for (String x : v.split(",")) s.answers.add(Integer.parseInt(x.trim()));
                } else if (line.startsWith("info=")) s.info = line.substring(5).trim();
            }
            return s;
        } catch (Exception e) {
            Gdx.app.error("island", "저장 파일을 읽지 못했습니다", e);
            return null;
        }
    }

    void save(GameSpec spec, List<Integer> answers, String info) {
        StringBuilder sb = new StringBuilder(spec.write()).append("answers=");
        for (int i = 0; i < answers.size(); i++) { if (i > 0) sb.append(','); sb.append(answers.get(i)); }
        sb.append("\ninfo=").append(info == null ? "" : info.replace("\n", " ")).append('\n');
        try { file().writeString(sb.toString(), false, "UTF-8"); }
        catch (Exception e) { Gdx.app.error("island", "저장하지 못했습니다", e); }
    }

    void delete() { try { if (file().exists()) file().delete(); } catch (Exception ignored) { } }
}
