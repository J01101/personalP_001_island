package island.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 판 기록을 짧게 줄인다 (사람과 LLM 이 읽는 용도). 게임은 건드리지 않고 다 나온 글만 바꾼다.
 *  - 행동 하나 = 한 줄: 무엇을 어디에 썼고 무엇이 일어났는지
 *  - 카드 글은 처음 나올 때만, 능력 효과 글은 바뀔 때만 적는다 (카드 글과 실제 결과를 견줄 수 있게 버리지는 않음)
 *  - 땅은 번호로, 이름은 맨 위에 한 번만
 *  - 모르는 줄은 그대로 둔다. 새 규칙의 글이 조용히 사라지지 않게
 * 판 요약 기록(#판기록 ... #끝)은 그대로 옮긴다: 콘솔 --replay 파일 --log 로 원래의 긴 기록을 다시 만들 수 있다.
 */
public final class LogBrief {
    private LogBrief() { }

    static final String FORECAST = "예고: ", BOARD = "판: ";
    private static final String GUIDE = "읽는 법: Ⅰ·Ⅱ·Ⅲ = 침식 단계, [번호] = 땅, > = 쓴 능력 → 대상 땅; 결과, (고름) = 플레이어 선택, 예고 = 앨리스의 차례 직전에 화면이 보여 준 공격 결과 (그 뒤 이벤트·혼란 카드로 달라질 수 있음), 판 = 라운드가 끝난 뒤 상태, 꿈 = 꿈조각";

    /** 긴 기록에만 덧붙이는 줄 (화면에는 안 보임): 앨리스의 차례 직전의 공격 예고, 라운드 끝의 판 상태. 없으면 null */
    public static String extra(String line, Game g) {
        if (g == null || line == null) return null;
        boolean before = line.contains("====== 앨리스의 차례"), after = line.contains("######## 라운드 ");
        if (!before && !after) return null;
        try { return before ? forecast(g.snapshot()) : board(g.snapshot()); }
        catch (RuntimeException e) { return null; } // 기록 때문에 판이 멈추면 안 됨
    }
    private static String forecast(Snapshot s) {
        List<String> out = new ArrayList<>();
        for (Snapshot.LandView l : s.lands) if (l.ravageHit >= 0)
            out.add("[" + l.id + "] 피해 " + l.ravageHit + (l.ravageSafe ? " 얼룩 없음" : " 얼룩" + (l.ravageSpread ? " 번짐" : "")) + (l.ravageNatives > 0 ? " 주민 -" + l.ravageNatives : ""));
        return out.isEmpty() ? null : FORECAST + String.join(", ", out);
    }
    private static String board(Snapshot s) {
        List<String> out = new ArrayList<>();
        for (Snapshot.LandView l : s.lands) {
            if (l.past && l.explorers + l.towns + l.forts == 0) continue;
            StringBuilder b = new StringBuilder();
            put(b, "Ⅰ", l.explorers); put(b, "Ⅱ", l.towns); put(b, "Ⅲ", l.forts); put(b, "주민", l.natives); put(b, "얼룩", l.blight);
            int p = 0; for (int x : l.presence) p += x; put(b, "꿈", p);
            put(b, "병정", l.beasts); put(b, "미로", l.wilds); put(b, "다과회", l.disease); put(b, "말다툼", l.strife);
            if (b.length() > 0) out.add("[" + l.id + "]" + b);
        }
        return BOARD + String.join(", ", out);
    }
    private static void put(StringBuilder b, String name, int n) { if (n > 0) b.append(' ').append(name).append(n); }

    // ---------------------------------------------------------------- 줄이기
    private static final Pattern LAND = Pattern.compile("\\[(\\d+)\\]");
    private static final Pattern CARD = Pattern.compile("^\\[(빠름|느림)\\] (.+?) \\((비용 .*)$");

    public static String of(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String[] lines = text.replace("\r", "").split("\n");
        Map<String, String> ids = landIds(lines);
        List<String> turns = new ArrayList<>();
        for (String l : lines) if (l.startsWith("----- ") && !turns.contains(l)) turns.add(l);
        Writer w = new Writer(ids, turns.size());
        for (String line : lines) w.line(line);
        w.flush();
        StringBuilder sb = new StringBuilder(GUIDE).append('\n');
        Map<Integer, String> names = new TreeMap<>();
        for (Map.Entry<String, String> e : ids.entrySet()) names.put(Integer.parseInt(e.getValue()), e.getKey());
        List<String> land = new ArrayList<>(); for (Map.Entry<Integer, String> e : names.entrySet()) land.add(e.getKey() + " " + e.getValue());
        if (!land.isEmpty()) sb.append("땅: ").append(String.join(", ", land)).append('\n');
        for (String s : w.out) sb.append(s).append('\n');
        return sb.toString();
    }

    /** 땅 이름 → 번호. 고른 땅 이름이 "[번호] 이름" 꼴로도 나온 것만 (긴 이름부터 맞춰 봄) */
    private static Map<String, String> landIds(String[] lines) {
        List<String> names = new ArrayList<>();
        for (String l : lines) {
            if (!l.startsWith(Io.CHOICE_MARK)) continue;
            int c = l.lastIndexOf(": "); if (c < 0) c = l.lastIndexOf("? ");
            if (c < 0 || !asksLand(l.substring(0, c))) continue;
            String n = l.substring(c + 2).trim().replaceFirst("^\\[\\d+\\] ", "");
            if (!n.isEmpty() && !n.matches(".* \\d.*") && !names.contains(n)) names.add(n); // 숫자가 든 답은 땅이 아니라 효과 ("병정 1")
        }
        names.sort((a, b) -> b.length() - a.length());
        Map<String, String> ids = new LinkedHashMap<>();
        for (String l : lines) {
            Matcher m = LAND.matcher(l);
            while (m.find()) for (String n : names) if (l.startsWith(" " + n, m.end())) { if (!ids.containsKey(n)) ids.put(n, m.group(1)); break; }
        }
        return ids;
    }

    /** 땅을 고르는 질문인지. 땅과 이름이 같은 카드가 있어서(눈물 웅덩이) 다른 질문의 답은 땅으로 읽지 않는다 */
    private static boolean asksLand(String ask) { return ask.contains("땅") || ask.contains("어디로"); }

    private static final class Writer {
        final List<String> out = new ArrayList<>();
        final Map<String, String> ids; final List<String> names;
        final Map<String, String> cards = new HashMap<>(), effects = new HashMap<>();
        /** 지금 줄, 그 줄에서 마지막으로 말한 땅, 아직 안 적은 단계 머리 */
        StringBuilder cur; String at = "", phase;
        boolean result, record, forecast, target;
        final List<String> newCards = new ArrayList<>();

        /** 수호자 수 (혼자면 "의 차례" 줄은 필요 없음) */
        final int turns;
        Writer(Map<String, String> ids, int turns) {
            this.turns = turns;
            this.ids = ids; names = new ArrayList<>(ids.keySet());
            names.sort((a, b) -> b.length() - a.length());
        }
        void flush() {
            if (cur != null) out.add(cur.toString());
            cur = null; at = ""; target = false;
            for (String c : newCards) out.add(c);
            newCards.clear();
        }
        void start(String s) {
            flush();
            if (phase != null) { out.add(phase); phase = null; }
            cur = new StringBuilder(); piece("", s);
        }
        /** 지금 줄에 덧붙임. 바로 앞에서 말한 땅의 번호는 다시 적지 않음 */
        void add(String s) { if (cur == null) start(s); else piece(cur.charAt(cur.length() - 1) == ':' ? " " : "; ", s); }
        /** 성장부터 에너지를 받을 때까지는 한 줄로 */
        boolean growing() { return cur != null && cur.indexOf("성장: ") == 0; }
        void next(String s) { if (growing()) add(s); else start(s); }
        private void piece(String sep, String s) {
            String t = shorten(s);
            Matcher m = LAND.matcher(t);
            if (cur.length() > 0 && m.lookingAt() && m.group(1).equals(at) && t.startsWith(" ", m.end()) && !t.startsWith(" :", m.end())) t = t.substring(m.end()).trim();
            if (t.isEmpty()) return;
            m = LAND.matcher(t); while (m.find()) at = m.group(1);
            cur.append(sep).append(t);
        }
        String shorten(String s) {
            String t = s;
            for (String n : names) t = t.replace("[" + ids.get(n) + "] " + n, "[" + ids.get(n) + "]");
            return t.replace("침식Ⅰ", "Ⅰ").replace("침식Ⅱ", "Ⅱ").replace("침식Ⅲ", "Ⅲ").replace(", 라운드 끝까지 유지", "").replace(" (라운드 끝까지 유지)", "");
        }
        String land(String name) {
            String n = name.replaceFirst("^\\[\\d+\\] ", "");
            return ids.containsKey(n) ? "[" + ids.get(n) + "]" : name;
        }
        /** 카드 글을 처음 보면 카드 줄을 따로 남기고 이름만 돌려준다 */
        String card(String label) {
            Matcher m = CARD.matcher(label);
            if (!m.matches()) return label;
            String name = m.group(2), text = shorten(m.group(1) + ", " + m.group(3));
            if (!text.equals(cards.get(name))) { cards.put(name, text); newCards.add("카드 " + name + ": " + text.replaceFirst("\\) ", ", ")); }
            return name;
        }

        void line(String raw) {
            String t = raw.trim();
            if (t.equals(PlayRecord.HEAD)) { flush(); record = true; }
            if (record) { out.add(raw); if (t.equals(PlayRecord.TAIL)) record = false; return; }
            if (t.isEmpty()) return;
            if (forecast) { if (raw.startsWith(" ")) return; forecast = false; }
            if (result) {
                if (t.startsWith("####")) { result = false; flush(); } else if (cur == null) start("결과: " + t); else piece(" | ", t);
                return;
            }
            if (raw.startsWith(Io.CHOICE_MARK)) { choice(t.substring(Io.CHOICE_MARK.length()).trim()); return; }
            if (t.startsWith("================ 새 게임")) return;
            if (t.startsWith("-- 현실 예보")) { forecast = true; return; } // 같은 내용이 '예고' 한 줄로 있음
            if (t.startsWith("=====") && t.contains("라운드 ")) { flush(); phase = null; out.add("## " + t.replace("=", "").trim()); return; }
            if (t.startsWith("######## 라운드 ")) { flush(); phase = null; result = true; return; }
            if (t.startsWith("====== ")) { flush(); phase = "[" + t.replace("=", "").trim().replace(" 단계", "") + "]"; return; }
            if (t.startsWith("----- ")) { flush(); phase = null; if (turns > 1) out.add("[" + t.replace("-", "").trim() + "]"); return; }
            if (t.startsWith(FORECAST) || t.startsWith(BOARD)) { start(t); flush(); return; }
            if (t.startsWith(">> ")) { use(t.substring(3)); return; }
            if (t.startsWith("낸 카드: ") && t.contains(" / 원소 ")) { start(t); flush(); return; }
            if (t.startsWith("에너지가 모자라 더 낼 카드가")) return; // 바로 아래 '낸 카드' 줄로 알 수 있음
            if (t.startsWith("대상: [") && target || t.equals("둘 중 하나를 골라요:") || t.startsWith("혼란 보상: ")) return; // 고른 것이 이미 적혀 있음
            if (growing() && (t.endsWith("에 꿈조각 놓음") || t.endsWith(" 획득!"))) return;
            if (raw.startsWith(" ") && cur != null) { add(t.replaceFirst("^-> (\\d+단계) 발동: ", "$1: ")); return; }
            Matcher ev = Pattern.compile("^== 이벤트: (.*?) ==\\s+(.+)$").matcher(t);
            if (ev.matches()) { start("이벤트 (" + ev.group(1) + "): " + ev.group(2)); return; }
            if (t.startsWith("-- ") || t.startsWith("== ")) { start(t.replaceFirst("^(--|==) (.*?):?( ==| --)?$", "$2").replaceFirst("^(\\S+): (.*)$", "$1 ($2)") + ":"); return; }
            next(t);
        }

        void use(String s) {
            int c = s.indexOf(" : "); String name = c < 0 ? s : s.substring(0, c), text = c < 0 ? "" : s.substring(c + 3);
            boolean same = text.equals(effects.get(name)); effects.put(name, text);
            String known = cards.get(name); // 카드 글에 이미 있는 효과면 다시 적지 않음. 카드 글과 다르게 쓰였으면 적힌다
            if (known != null && known.contains(" - " + shorten(text))) same = true;
            start("> " + name + (same || text.isEmpty() ? "" : " {" + text + "}"));
        }

        void choice(String s) {
            int c = s.indexOf(": "), q = s.indexOf("? ");
            int cut = c < 0 ? q : q < 0 ? c : Math.min(c, q); // 질문에 콜론이 또 있으면 아래에서 따로
            if (cut < 0) { add("(고름) " + s); return; }
            String ask = s.substring(0, cut).trim(), ans = s.substring(cut + 2).trim();
            if (s.charAt(cut) == '?') ask += "?";
            if (ask.endsWith("해결할 능력 순서를 고르세요") || ask.contains(" - 남은 능력 1장")) {
                int k = s.indexOf("세요: "); if (k >= 0) ans = s.substring(k + 4).trim();
                if (!ans.startsWith("카드: ") && !ans.startsWith("선천 능력: ") && !ans.startsWith("유산: ") && !ans.startsWith("유물: ")) start("(고름) " + ans);
                return; // 무엇을 썼는지는 바로 다음 '>>' 줄에
            }
            if (ans.equals("턴 넘기기")) return;
            if (ask.startsWith("사용할 카드 (")) { if (ans.equals("그만 고르기")) start("(고름) 그만 고르기"); else { card(ans); if (!CARD.matcher(ans).matches()) start("(고름) " + ans); } return; }
            if (ask.equals("대상 땅을 고르세요") && cur != null) { cur.append(" → "); String l = land(ans); cur.append(l); Matcher m = LAND.matcher(l); if (m.matches()) { at = m.group(1); target = true; } return; }
            if (ans.endsWith("추천대로 나머지 나누기")) return;
            Matcher hit = Pattern.compile("^(.*피해 \\d+[을를] 줄 침식): (.*)$").matcher(s);
            if (hit.matches()) { add("(고름) " + hit.group(2)); return; }
            String a = card(ans);
            if (ask.startsWith("성장 방식")) { start("성장: " + ans); return; }
            if (growing() && ask.contains("놓을 땅")) { add("꿈조각 → " + land(ans)); return; }
            if (growing() && ask.contains("어느 트랙")) { cur.append(" (").append(ans).append(")"); return; }
            String label = ask.replace("을 고르세요", "").replace("를 고르세요", "").replace("고르세요", "").trim();
            String line = "(고름) " + (label.isEmpty() ? "" : label + ": ") + (a.equals(ans) && (ans.startsWith("[") || asksLand(ask)) ? land(ans) : a);
            boolean inside = cur != null && (cur.charAt(0) == '>' || cur.toString().startsWith("공격 (") || cur.toString().startsWith("이벤트 (") || cur.toString().startsWith("혼란 카드"));
            if (inside) add(line); else next(line);
        }
    }
}
