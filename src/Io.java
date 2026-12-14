import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 콘솔 입출력. --auto 모드에서는 무작위로 선택한다(자동 테스트용). */
public class Io {
    final boolean auto;
    final boolean quiet;
    final Random rnd;
    int skipOdds = 5;
    private final BufferedReader in;
    private final PrintStream out;

    Io(boolean auto, boolean quiet, Random rnd) {
        this.auto = auto;
        this.quiet = quiet;
        this.rnd = rnd;
        PrintStream ps;
        try { ps = new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"); }
        catch (UnsupportedEncodingException e) { ps = System.out; }
        this.out = ps;
        this.in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    }

    void println(String s) { if (!quiet) out.println(s); }
    void println() { if (!quiet) out.println(); }
    void always(String s) { out.println(s); }

    private String readLine() {
        try {
            String s = in.readLine();
            if (s == null) { out.println("\n입력이 끝나 게임을 종료합니다."); System.exit(0); }
            return s.trim();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** 옵션 중 하나를 고른다. 반환값은 0부터 시작하는 인덱스. */
    int choose(String prompt, List<String> options) {
        if (options.isEmpty()) throw new IllegalArgumentException("선택지 없음: " + prompt);
        println(prompt);
        for (int i = 0; i < options.size(); i++) println("  " + (i + 1) + ") " + options.get(i));
        if (auto) { int c = rnd.nextInt(options.size()); println("  > " + (c + 1)); return c; }
        while (true) {
            out.print("  선택> "); out.flush();
            String s = readLine();
            try {
                int v = Integer.parseInt(s);
                if (v >= 1 && v <= options.size()) return v - 1;
            } catch (NumberFormatException ignored) { }
            out.println("  1~" + options.size() + " 사이 숫자를 입력하세요.");
        }
    }

    /** 자동 모드에서는 점수가 가장 높은 선택지를 고른다(간단한 AI). 사람은 일반 선택. */
    int chooseScored(String prompt, List<String> options, double[] scores) {
        if (!auto) return choose(prompt, options);
        println(prompt);
        for (int i = 0; i < options.size(); i++) println("  " + (i + 1) + ") " + options.get(i));
        int best = 0;
        for (int i = 0; i < scores.length; i++) {
            double a = scores[i] + rnd.nextDouble() * 0.5, b = scores[best] + rnd.nextDouble() * 0.5;
            if (a > b) best = i;
        }
        println("  > " + (best + 1));
        return best;
    }

    /** 0 = 건너뛰기를 허용하는 선택. 건너뛰면 -1. */
    int chooseOptional(String prompt, List<String> options, String skipLabel) {
        println(prompt);
        println("  0) " + skipLabel);
        for (int i = 0; i < options.size(); i++) println("  " + (i + 1) + ") " + options.get(i));
        if (auto) {
            int c = (options.isEmpty() || rnd.nextInt(skipOdds) == 0) ? -1 : rnd.nextInt(options.size());
            println("  > " + (c + 1)); return c;
        }
        while (true) {
            out.print("  선택> "); out.flush();
            String s = readLine();
            try {
                int v = Integer.parseInt(s);
                if (v >= 0 && v <= options.size()) return v - 1;
            } catch (NumberFormatException ignored) { }
            out.println("  0~" + options.size() + " 사이 숫자를 입력하세요.");
        }
    }

    void pause() {
        if (auto || quiet) return;
        out.print("  (Enter를 눌러 계속) "); out.flush();
        readLine();
    }
}
