package island.engine;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;

/**
 * 저장된 판과 예전 기록이 그대로 이어지는지. 저장과 되돌리기는 "같은 설정으로 판을 다시 만들어 답을 차례로 재생"하는 방식이라,
 * 같은 답에 같은 판이 나와야 한다.
 * records/ 의 기록은 규칙 번호마다 봇이 둔 판이다. 여기서 실패하면 지금 휴대폰에서 하던 판도 이어지지 않는다는 뜻이다.
 *  - 규칙(동작)을 바꿨다면: Rules 의 번호를 올리고, 예전 번호의 판은 예전처럼 움직이게 한다.
 *  - 카드나 지도의 숫자를 일부러 바꿔서 어쩔 수 없다면: 기록을 새로 만든다.
 *      ./gradlew engine:test --tests '*ReplayTest' -Drecords=write
 */
public class ReplayTest {
    private static final Path DIR = Paths.get("engine/src/test/resources/records");

    /** 파일 이름 → 기록할 판의 설정 */
    private static Map<String, String> specs() {
        Map<String, String> m = new TreeMap<>();
        for (int r = 19; r <= Rules.NOW; r++) for (String s : Play.SPIRITS) m.put("route-" + r + "-" + s, Play.spec(true, r, s, 100 + r));
        for (int r = 24; r <= Rules.NOW; r++) for (String s : Play.SPIRITS) m.put("route-" + r + "-2-" + s, Play.spec(true, r, s, 400 + r) + "cycle=2\n"); // 2회차
        for (int r = 27; r <= Rules.NOW; r++) for (String s : Play.SPIRITS) m.put("route-" + r + "-3-" + s, Play.spec(true, r, s, 600 + r) + "cycle=3\n"); // 3회차
        for (int r = 1; r <= Rules.NOW; r++) m.put(String.format("single-%02d", r), Play.spec(false, r, r % 4 == 0 ? "ember,seed" : Play.SPIRITS[r % 4], 200 + r));
        return m;
    }

    @Test public void 규칙_번호마다_기록한_판이_그대로_이어진다() throws Exception {
        if (System.getProperty("records", "").equals("write")) write();
        List<String> bad = new ArrayList<>();
        for (Map.Entry<String, String> e : specs().entrySet()) {
            Path f = DIR.resolve(e.getKey() + ".txt");
            if (!Files.exists(f)) { bad.add(e.getKey() + ": 기록이 없음 (새 규칙 번호라면 -Drecords=write 로 만드세요)"); continue; }
            PlayRecord r = PlayRecord.readAll(new String(Files.readAllBytes(f), StandardCharsets.UTF_8)).get(0);
            PlayRecord.ReplayIo io = new PlayRecord.ReplayIo(r.answers); String spec = r.spec.replace(';', '\n');
            Game g = PlayRecord.build(Play.DATA, io, spec, null); boolean end = true;
            try { g.run(); } catch (PlayRecord.ReplayIo.End x) { end = false; }
            PlayRecord again = PlayRecord.of("", spec, null, null, g);
            if (!end || io.mismatches > 0 || io.position() != r.answers.size() || !again.result.equals(r.result) || !again.rounds.equals(r.rounds))
                bad.add(e.getKey() + ": 어긋남 " + io.mismatches + ", 답 " + io.position() + "/" + r.answers.size() + "\n  기록 " + r.result + "\n  재생 " + again.result);
        }
        assertTrue("예전 판이 이어지지 않음 " + bad.size() + "개 (이 파일의 설명을 보세요)\n" + String.join("\n", bad), bad.isEmpty());
    }
    private static void write() throws Exception {
        Files.createDirectories(DIR);
        for (Map.Entry<String, String> e : specs().entrySet()) {
            Play p = new Play(e.getKey(), e.getKey().hashCode(), 0.15); Game g = p.play(e.getValue());
            Files.write(DIR.resolve(e.getKey() + ".txt"), PlayRecord.of("", e.getValue(), null, p.answers, g).write().getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test public void 되돌리면_그때의_판과_모든_상태가_같다() {
        for (boolean route : new boolean[] {true, false}) for (int i = 0; i < 12; i++) {
            String s = Play.SPIRITS[i % 4], spec = Play.spec(route, Rules.NOW, s, 300 + i), id = s + " 시드 " + (300 + i);
            int n; { Play p = new Play(id, i, 0.2); p.play(spec); n = p.answers.size(); }
            Play p = new Play(id, i, 0.2); p.cut = n * (i + 1) / 14; p.play(spec);
            PlayRecord.ReplayIo io = new PlayRecord.ReplayIo(p.answers.subList(0, p.cut));
            Game g = PlayRecord.build(Play.DATA, io, spec, null);
            try { g.run(); fail(id + ": 멈추지 않음"); } catch (PlayRecord.ReplayIo.End x) { }
            assertEquals(id, 0, io.mismatches); assertEquals(id + " 답 " + p.cut + "개째", p.atCut, Play.state(g));
        }
    }
}
