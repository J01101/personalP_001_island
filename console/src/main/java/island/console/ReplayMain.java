package island.console;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import island.engine.DataSource;
import island.engine.Dice;
import island.engine.Game;
import island.engine.PlayRecord;
import island.engine.Setup;

/**
 * 판 요약 기록 재생 (--replay 파일 [--bot smart] [--log]).
 * 휴대폰 '기록 · 업적 > 판 요약 > 복사'로 받은 글을 파일로 저장해 넘기면, 판마다
 * (1) 기록된 선택 그대로 다시 두어 결과·라운드 기록이 같은지 확인하고 (어긋남 0 = 같은 빌드·데이터),
 * (2) --bot smart 이면 같은 섬·같은 조건으로 봇이 둔 결과를 나란히 보여 준다.
 * (3) --log 이면 그 판의 줄이지 않은 긴 기록을 출력한다 (짧은 기록에서 이상한 곳을 자세히 볼 때).
 * 라운드 칸: 라운드:수입/사용 횟수/낸 카드/남은 에너지/가진 카드:얼룩 여유:판 위 침식
 */
final class ReplayMain {
    private ReplayMain() { }

    static void run(DataSource data, String file, boolean bot, boolean log) throws Exception {
        String text = new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
        List<PlayRecord> recs = PlayRecord.readAll(text);
        if (recs.isEmpty()) { System.out.println("판 기록이 없어요 (" + PlayRecord.HEAD + " ... " + PlayRecord.TAIL + ")"); return; }
        for (PlayRecord r : recs) {
            System.out.println("== " + r.line());
            if (r.removed()) { System.out.println("  없어진 모드나 예전 지도의 판이라 재생할 수 없어요"); continue; }
            System.out.println("  기록: " + r.result);
            System.out.println("  라운드: " + String.join(" ", r.rounds));
            Once pc = new Once(data, r, false, log), one = pc;
            if (!pc.same) { Once web = new Once(data, r, true, log); if (web.same || web.mismatches < pc.mismatches) one = web; } // 폰(웹)에서 둔 판은 무작위 계산이 다름
            if (log) System.out.println(one.text);
            System.out.println("  재생: " + (one.ended ? one.result : "선택이 모자라 R" + one.round + "에서 멈춤") + " · 어긋남 " + one.mismatches
                    + (one.same ? " · 기록과 같음" : r.rounds.isEmpty() && one.mismatches == 0 ? " · 진행 중인 판" : " · 기록과 다름 (빌드·데이터가 바뀌었을 수 있음)") + (one.web ? " · 웹에서 둔 판" : ""));
            Dice.web = one.web;
            if (bot) {
                Setup.Options o = PlayRecord.options(data, r.spec.replace(';', '\n'), r.campaignSave());
                long seed = Long.parseLong(r.specMap().getOrDefault("seed", "0"));
                Game b = new SmartBot(data, o, seed).play();
                PlayRecord br = PlayRecord.of("", r.spec.replace(';', '\n'), r.campaignSave(), null, b);
                System.out.println("  봇:   " + br.result);
                System.out.println("  봇 라운드: " + String.join(" ", br.rounds));
            }
        }
    }

    /** 기록된 답으로 한 번 다시 둔 결과 */
    private static final class Once {
        final boolean web, ended, same; final int mismatches, round; final String result, text;
        Once(DataSource data, PlayRecord r, boolean web, boolean log) {
            this.web = web; Dice.web = web;
            PlayRecord.ReplayIo io = log ? new LogIo.Replay(r.answers) : new PlayRecord.ReplayIo(r.answers);
            Game g = PlayRecord.build(data, io, r.spec.replace(';', '\n'), r.campaignSave());
            boolean end = true;
            try { g.run(); } catch (PlayRecord.ReplayIo.End e) { end = false; }
            catch (RuntimeException e) { end = false; io.mismatches++; } // 답이 어긋난 채 두다 난 오류 (폰의 판을 PC 무작위로 먼저 둘 때)
            PlayRecord again = PlayRecord.of(r.when, r.spec.replace(';', '\n'), r.campaignSave(), null, g);
            ended = end; mismatches = io.mismatches; round = g.round; result = again.result;
            same = end && again.result.equals(r.result) && again.rounds.equals(r.rounds);
            text = log ? ((LogIo.Replay) io).text.toString() : "";
        }
    }
}
