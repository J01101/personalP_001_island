package island.console;

import island.engine.Io;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 콘솔 입출력.
 *  - 모든 출력과 입력은 로그 파일에도 기록된다.
 *  - 선택 중 언제든 help(?) / hint(h) / map(m) 을 입력할 수 있다.
 *  - --auto 모드에서는 점수가 높은 선택지를 고른다(간단한 AI).
 */
public class ConsoleIo extends Io {
    final boolean auto, quiet;
    final Random rnd;
    int skipOdds = 5;
    private final BufferedReader in;
    private final PrintStream out;
    private PrintWriter log;
    String logPath;

    ConsoleIo(boolean auto, boolean quiet, Random rnd) {
        this.auto = auto; this.quiet = quiet; this.rnd = rnd;
        PrintStream ps;
        try { ps = new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"); }
        catch (UnsupportedEncodingException e) { ps = System.out; }
        this.out = ps;
        this.in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    }

    void openLog(String dir, long seed) {
        try {
            new File(dir).mkdirs();
            String ts = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            File f = new File(dir, "game_" + ts + "_seed" + seed + ".txt");
            log = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8), true);
            logPath = f.getAbsolutePath();
        } catch (IOException e) { out.println("(로그 파일을 만들 수 없습니다: " + e.getMessage() + ")"); }
    }
    void closeLog() { if (log != null) log.close(); }

    @Override public void println(String s) { if (!quiet) out.println(s); if (log != null) log.println(s); }

    private String readLine() {
        try {
            String s = in.readLine();
            if (s == null) { println("\n입력이 끝나 게임을 종료합니다."); closeLog(); System.exit(0); }
            s = s.trim();
            if (log != null) log.println("  입력> " + s);
            return s;
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    @Override public int ask(Ask a) {
        println(a.prompt);
        if (a.skipLabel != null) println("  0) " + a.skipLabel);
        for (int i = 0; i < a.labels.size(); i++) println("  " + a.key(i) + ") " + a.labels.get(i));
        if (auto) {
            int c;
            if (a.skipLabel != null && (a.labels.isEmpty() || rnd.nextInt(skipOdds) == 0)) c = -1;
            else if (a.scores != null) c = best(a, rnd);
            else c = rnd.nextInt(a.labels.size());
            println("  > " + (c < 0 ? 0 : a.key(c)));
            return c;
        }
        while (true) {
            out.print("  선택 (? 도움말, h 추천, m 지도)> "); out.flush();
            String s = readLine().toLowerCase();
            if (s.equals("?") || s.equals("help") || s.equals("도움말")) { println(help.get()); continue; }
            if (s.equals("m") || s.equals("map") || s.equals("지도")) { println(map.get()); continue; }
            if (s.equals("h") || s.equals("hint") || s.equals("힌트")) { println(hint(a)); continue; }
            try {
                int v = Integer.parseInt(s);
                if (v == 0 && a.skipLabel != null) return -1;
                for (int i = 0; i < a.labels.size(); i++) if (a.key(i) == v) return i;
            } catch (NumberFormatException ignored) { }
            println("  목록에 있는 번호를 입력하세요. (? 를 입력하면 도움말)");
        }
    }

    @Override public void pause(String msg) {
        if (auto || quiet) return;
        out.print("  " + msg + " "); out.flush();
        try { in.readLine(); } catch (IOException ignored) { }
    }
}
