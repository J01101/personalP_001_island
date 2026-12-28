package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;

import island.engine.PlayRecord;

/**
 * 진행 중인 판 저장. 판 설정(시드 포함)과 지금까지 고른 답 번호들만 적어 두고,
 * 이어하기 때 같은 시드로 판을 다시 만든 뒤 답을 차례로 넣어 그 자리까지 되돌린다.
 * 앱이 백그라운드에서 꺼져도 마지막 선택까지 복구된다.
 */
class SaveStore {
    static final class Saved { GameSpec spec; List<Integer> answers = new ArrayList<>(); String info = "", time = ""; /** 슬롯: 저장한 때의 캠페인 글 (캠페인 판이 아니거나 예전 슬롯이면 null) */ String campaign; }

    /** 수동 저장 슬롯 수 (설정 > 저장, 처음 화면의 설정 > 불러오기) */
    static final int SLOTS = 3;
    private final String name;
    /** 자동 저장 (이어하기) */
    SaveStore() { this("island-save.txt"); }
    SaveStore(String name) { this.name = name; }
    /** 수동 저장 슬롯 i (0부터) */
    static SaveStore slot(int i) { return new SaveStore("island-slot-" + (i + 1) + ".txt"); }

    boolean exists() { return LocalStore.exists(name); }

    Saved load() {
        try {
            String text = LocalStore.read(name);
            if (text == null || PlayRecord.removed(text)) return null; // 없어진 모드의 판은 이어갈 수 없음
            Saved s = new Saved();
            s.spec = GameSpec.read(text);
            if (!s.spec.campaignRegion.isEmpty() && !GameSpec.CAMPAIGN) return null; // 캠페인을 숨긴 동안
            if (s.spec.route && s.spec.rules < 14) return null; // 되찾아야 넘어가는 규칙이 되기 전의 길 고르기 판
            for (String line : text.split("\n")) {
                if (line.startsWith("answers=")) {
                    String v = line.substring(8).trim();
                    if (!v.isEmpty()) for (String x : v.split(",")) s.answers.add(Integer.parseInt(x.trim()));
                } else if (line.startsWith("info=")) s.info = line.substring(5).trim();
                else if (line.startsWith("time=")) s.time = line.substring(5).trim();
                else if (line.startsWith(CAMPAIGN)) s.campaign = line.substring(CAMPAIGN.length()).replace(';', '\n') + "\n";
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
        LocalStore.write(name, sb.toString());
    }

    private static final String CAMPAIGN = "campaignState=";
    /** 다른 저장 파일 내용을 그대로 복사 (자동 저장 -> 슬롯, 슬롯 -> 자동 저장). time 이 있으면 저장 시각을, campaign 이 있으면 지금 캠페인 글을 붙임 */
    boolean copyFrom(SaveStore other, String time, String campaign) {
        try {
            if (!other.exists()) return false;
            String text = LocalStore.read(other.name);
            if (text == null) return false;
            StringBuilder sb = new StringBuilder();
            for (String line : text.split("\n")) if (!line.startsWith("time=") && !line.startsWith(CAMPAIGN) && !line.isEmpty()) sb.append(line).append('\n');
            if (time != null) sb.append("time=").append(time).append('\n');
            if (campaign != null) sb.append(CAMPAIGN).append(campaign.trim().replace('\n', ';')).append('\n');
            LocalStore.write(name, sb.toString());
            return true;
        } catch (Exception e) { Gdx.app.error("island", "저장 복사 실패", e); return false; }
    }

    void delete() { LocalStore.delete(name); }
}
