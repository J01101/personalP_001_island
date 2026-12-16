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
    static final class Saved { GameSpec spec; List<Integer> answers = new ArrayList<>(); String info = "", time = ""; }

    /** 수동 저장 슬롯 수 (설정 > 저장, 처음 화면 > 불러오기) */
    static final int SLOTS = 3;
    private final String name;
    /** 자동 저장 (이어하기) */
    SaveStore() { this("island-save.txt"); }
    SaveStore(String name) { this.name = name; }
    /** 수동 저장 슬롯 i (0부터) */
    static SaveStore slot(int i) { return new SaveStore("island-slot-" + (i + 1) + ".txt"); }

    private FileHandle file() { return Gdx.files.local(name); }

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
                else if (line.startsWith("time=")) s.time = line.substring(5).trim();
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

    /** 다른 저장 파일 내용을 그대로 복사 (자동 저장 -> 슬롯, 슬롯 -> 자동 저장). time 이 있으면 저장 시각을 붙임 */
    boolean copyFrom(SaveStore other, String time) {
        try {
            if (!other.exists()) return false;
            String text = other.file().readString("UTF-8");
            StringBuilder sb = new StringBuilder();
            for (String line : text.split("\n")) if (!line.startsWith("time=") && !line.isEmpty()) sb.append(line).append('\n');
            if (time != null) sb.append("time=").append(time).append('\n');
            file().writeString(sb.toString(), false, "UTF-8");
            return true;
        } catch (Exception e) { Gdx.app.error("island", "저장 복사 실패", e); return false; }
    }

    void delete() { try { if (file().exists()) file().delete(); } catch (Exception ignored) { } }
}
