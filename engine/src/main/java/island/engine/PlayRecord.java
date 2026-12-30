package island.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 판 요약 기록: 사람이 둔 판을 봇 기준점으로 쓰기 위한 기록 (기기 안에만 저장, 밖으로 보내지 않음).
 * 판 설정(시드 포함)·캠페인 상태·모든 답을 담아서, 콘솔(--replay)에서 같은 판을 그대로 다시 두거나 같은 섬으로 봇을 돌릴 수 있다.
 * 같은 판 재생은 기록을 만든 빌드와 데이터가 같을 때만 정확하다 (규칙·카드가 바뀌면 중간에 어긋날 수 있음).
 *
 * 글 형식 (한 판):
 * <pre>
 * #판기록 v1
 * when=2026-12-22 14:03
 * spec=tutorial=false;difficulty=1;...;seed=123;campaign=hole      (판 설정, 줄바꿈 대신 ;)
 * campaign=spirit=root;rewards=energy,blight;...                     (캠페인 판이면 판 시작 때의 캠페인 상태)
 * result=패|9|얼룩이 바닥났어요.|대형4|얼룩0                          (승패|라운드|이유|처음 대형 능력 라운드|남은 얼룩)
 * rounds=1:2/1/1/0/4:8:5 2:...                                      (라운드:수입/사용 횟수/낸 카드/남은 에너지/가진 카드(수호자마다 ,):얼룩 여유:판 위 침식)
 * answers=0,3,p,1,...                                               (모든 선택, p = 읽기 멈춤의 '계속')
 * #끝
 * </pre>
 */
public final class PlayRecord {
    public static final String HEAD = "#판기록 v1", TAIL = "#끝";
    /** 화면판 기록에서 읽기 멈춤('계속')의 답 표시 */
    public static final int PAUSE_MARK = -100;

    public String when = "", spec = "", campaign = "", result = "";
    public final List<Integer> answers = new ArrayList<>();
    public final List<String> rounds = new ArrayList<>();

    /** 판이 끝난 직후에 만든다. specText = 판 설정 글 (key=value 줄), campaignSave = 판 시작 때 캠페인 저장 글 (캠페인 판이 아니면 null) */
    public static PlayRecord of(String when, String specText, String campaignSave, List<Integer> answers, Game g) {
        PlayRecord r = new PlayRecord();
        r.when = when;
        r.spec = flat(specText);
        r.campaign = campaignSave == null ? "" : flat(campaignSave);
        if (answers != null) r.answers.addAll(answers);
        r.rounds.addAll(g.roundLog);
        r.result = (g.won ? "승" : "패") + "|" + g.round + "|" + clean(g.result) + "|대형" + g.firstMajorRound + "|얼룩" + g.blightPool;
        return r;
    }

    /** 아직 끝나지 않은 판: 지금까지의 답만 */
    public static PlayRecord partial(String when, String specText, String campaignSave, List<Integer> answers) {
        PlayRecord r = new PlayRecord();
        r.when = when; r.spec = flat(specText); r.campaign = campaignSave == null ? "" : flat(campaignSave);
        r.answers.addAll(answers); r.result = "진행 중";
        return r;
    }

    private static String flat(String text) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\n")) if (!line.trim().isEmpty()) out.add(clean(line.trim()));
        return String.join(";", out);
    }
    private static String clean(String s) { return s == null ? "" : s.replace('\n', ' ').replace(';', ',').replace('|', '/'); }

    /** 판 설정 글을 key → 값으로 */
    public Map<String, String> specMap() { return map(spec); }
    static Map<String, String> map(String flatOrLines) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String kv : flatOrLines.split("[;\n]")) {
            int e = kv.indexOf('='); if (e < 0) continue;
            m.put(kv.substring(0, e).trim(), kv.substring(e + 1).trim());
        }
        return m;
    }
    /** 캠페인 저장 글로 되돌림 (캠페인 판이 아니면 null) */
    public String campaignSave() { return campaign.isEmpty() ? null : campaign.replace(';', '\n') + "\n"; }

    public boolean won() { return result.startsWith("승"); }

    /** 목록에 보여 줄 한 줄: "12-22 14:03 · 캠페인 hole · root · 승 R11" */
    public String line() { return line(null); }
    /** names: id → 보여 줄 이름 (지역·수호자, 없으면 id 그대로) */
    public String line(Map<String, String> names) {
        Map<String, String> m = specMap();
        String where = "true".equals(m.get("route")) ? "길 고르기" : "true".equals(m.get("lake")) ? "거울 호수" : !m.getOrDefault("run", "").isEmpty() ? "회차 시험판"
                : !m.getOrDefault("campaign", "").isEmpty() ? "캠페인 " + name(names, m.get("campaign"))
                : "true".equals(m.get("tutorial")) ? "튜토리얼"
                : !"none".equals(m.getOrDefault("region", "none")) ? "단판 " + name(names, m.get("region")) : "단판";
        String[] r = result.split("\\|");
        String spirits = m.getOrDefault("spirits", "");
        if (!campaign.isEmpty()) spirits = map(campaign).getOrDefault("spirit", spirits);
        List<String> sn = new ArrayList<>(); for (String id : spirits.split(",")) if (!id.isEmpty()) sn.add(name(names, id));
        spirits = String.join("+", sn);
        return (when.length() >= 16 ? when.substring(5, 16) : when) + " · " + where + " · " + spirits + " · " + (r.length > 1 ? r[0] + " R" + r[1] : result);
    }

    private static String name(Map<String, String> names, String id) { return names != null && names.containsKey(id) ? names.get(id) : id; }

    public String write() {
        StringBuilder sb = new StringBuilder();
        sb.append(HEAD).append('\n');
        sb.append("when=").append(when).append('\n');
        sb.append("spec=").append(spec).append('\n');
        if (!campaign.isEmpty()) sb.append("campaign=").append(campaign).append('\n');
        sb.append("result=").append(result).append('\n');
        sb.append("rounds=").append(String.join(" ", rounds)).append('\n');
        StringBuilder a = new StringBuilder();
        for (int v : answers) { if (a.length() > 0) a.append(','); a.append(v == PAUSE_MARK ? "p" : String.valueOf(v)); }
        sb.append("answers=").append(a).append('\n');
        sb.append(TAIL).append('\n');
        return sb.toString();
    }

    /** 글 안의 판 기록을 모두 읽는다 (앞뒤에 다른 글이 섞여 있어도 됨) */
    public static List<PlayRecord> readAll(String text) {
        List<PlayRecord> out = new ArrayList<>();
        if (text == null) return out;
        PlayRecord cur = null;
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.equals(HEAD)) { cur = new PlayRecord(); continue; }
            if (cur == null) continue;
            if (line.equals(TAIL)) { out.add(cur); cur = null; continue; }
            int e = line.indexOf('='); if (e < 0) continue;
            String k = line.substring(0, e), v = line.substring(e + 1);
            switch (k) {
                case "when": cur.when = v; break;
                case "spec": cur.spec = v; break;
                case "campaign": cur.campaign = v; break;
                case "result": cur.result = v; break;
                case "rounds": for (String x : v.trim().split(" ")) if (!x.isEmpty()) cur.rounds.add(x); break;
                case "answers": for (String x : v.split(",")) if (!x.trim().isEmpty()) cur.answers.add(x.trim().equals("p") ? PAUSE_MARK : Integer.parseInt(x.trim())); break;
                default: break;
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- 판 만들기 (화면판 GameSpec 과 콘솔 재생이 함께 씀)
    /** 판 설정 글(key=value)과 캠페인 저장 글로 판을 만든다. 같은 글이면 같은 판 */
    public static Game build(DataSource ds, Io io, String specText, String campaignSave) {
        Map<String, String> m = map(specText);
        Random rnd = Dice.of(Long.parseLong(m.getOrDefault("seed", "0")));
        int rules = Integer.parseInt(m.getOrDefault("rules", "1")); boolean pass = rules >= 2;
        Game g = Setup.newGame(ds, io, rnd, options(ds, m, campaignSave));
        g.passable = pass; g.startSwap = rules >= 3; g.sacredSource = rules >= 4; g.stackSplit = rules >= 5; g.startSkip = rules >= 6; g.stayable = rules >= 9; g.pastStill = rules >= 13; g.reclaimPlayed = rules >= 8; g.wardFirst = rules >= 10; g.lateDelay = rules >= 11; g.threatFirst = g.dealAhead = rules >= 15; g.strikeTwice = g.pickOther = rules >= 16; g.fightPick = rules >= 17; g.keepAhead = rules >= 18; g.noWaste = rules >= 22; g.noIdle = rules >= 23; g.newSpecials = rules >= 24;
        return g;
    }

    /** 없어진 모드(회차 시험판, 거울 호수, 예전 연습 판)이거나 지도가 바뀌기 전(규칙 19 전)의 길 고르기 기록인지. 목록에는 남지만 다시 둘 수 없다 */
    public boolean removed() { return removed(specMap()); }
    public static boolean removed(String specText) { return removed(map(specText)); }
    static boolean removed(Map<String, String> m) { return "true".equals(m.get("lake")) || !m.getOrDefault("run", "").isEmpty() || "true".equals(m.get("tutorial"))
            || "true".equals(m.get("route")) && Integer.parseInt(m.getOrDefault("rules", "1")) < 19; }

    /** 판 설정 글의 Setup.Options . 봇을 같은 섬·같은 조건으로 돌릴 때 쓴다 */
    public static Setup.Options options(DataSource ds, String specText, String campaignSave) { return options(ds, map(specText), campaignSave); }

    static Setup.Options options(DataSource ds, Map<String, String> m, String campaignSave) {
        Setup.Options o = baseOptions(ds, m, campaignSave);
        o.fixedHand = Integer.parseInt(m.getOrDefault("rules", "1")) < 7;
        return o;
    }

    private static Setup.Options baseOptions(DataSource ds, Map<String, String> m, String campaignSave) {
        if ("true".equals(m.get("route"))) {
            long seed = Long.parseLong(m.getOrDefault("seed", "0"));
            return Route.options(ds, m.get("spirits"), seed, m.getOrDefault("rules", "1"));
        }
        if (removed(m)) throw new IllegalStateException("없어진 모드의 판이라 다시 만들 수 없어요");
        String campaignRegion = m.getOrDefault("campaign", ""); boolean lesson = Boolean.parseBoolean(m.getOrDefault("teach", "false"));
        if (!campaignRegion.isEmpty()) {
            Campaign c = Campaign.load(ds, campaignSave);
            Setup.Options co = c.optionsFor(c.region(campaignRegion)); if (lesson) { co.lesson = true; co.difficulty = 0; }
            return co;
        }
        String region = m.getOrDefault("region", "none");
        int pressure = Integer.parseInt(m.getOrDefault("pressure", "0"));
        List<String> spiritIds = new ArrayList<>();
        String sp = m.getOrDefault("spirits", "");
        if (!sp.isEmpty()) for (String s : sp.split(",")) spiritIds.add(s);
        Setup.Options o;
        if (!region.equals("none") || pressure > 0) {
            Campaign c = Campaign.load(ds);
            o = c.singleOptions(c.region(region), pressure);
        } else {
            o = new Setup.Options();
            o.advId = m.getOrDefault("adv", "none"); o.advLevel = Integer.parseInt(m.getOrDefault("advLevel", "1")); o.scenId = m.getOrDefault("scen", "none");
        }
        String perks = m.getOrDefault("perks", "");
        if (!perks.isEmpty()) { // 단판 대전에서 고른 캠페인 강화
            List<String> ids = new ArrayList<>(); for (String x : perks.split(",")) if (!x.isEmpty()) ids.add(x);
            Campaign.load(ds).addRewards(o, ids, spiritIds);
        }
        o.difficulty = Integer.parseInt(m.getOrDefault("difficulty", "1"));
        o.variantId = m.getOrDefault("variant", "none"); o.mapSize = m.getOrDefault("map", "normal");
        o.spiritIds = spiritIds; o.players = spiritIds.size(); o.lesson = lesson;
        return o;
    }

    // ---------------------------------------------------------------- 기록된 답 재생
    /** 기록된 답을 화면판과 똑같이 돌려주는 Io (화면판처럼 visual, 하나뿐인 선택은 묻지 않고 0, 읽기 멈춤은 'p' 하나씩). 답이 다 떨어지면 End */
    public static class ReplayIo extends Io {
        public static final class End extends RuntimeException { End() { super(null, null, false, false); } }
        final List<Integer> answers; int pos;
        /** 답과 질문이 어긋난 횟수 (0 이 아니면 빌드·데이터가 기록 때와 다를 가능성) */
        public int mismatches;
        public ReplayIo(List<Integer> answers) { this.answers = answers; }
        @Override public boolean drawsMap() { return true; }
        @Override public void println(String s) { }
        @Override public void pause(String msg) {
            if (pos >= answers.size()) throw new End();
            if (answers.get(pos) == PAUSE_MARK) pos++; else mismatches++;
        }
        @Override public int ask(Ask a) {
            if (a.labels.size() == 1 && a.skipLabel == null && !KIND_ORDER.equals(a.kind) && !KIND_DONE.equals(a.kind)) return 0;
            while (pos < answers.size() && answers.get(pos) == PAUSE_MARK) { pos++; mismatches++; }
            if (pos >= answers.size()) throw new End();
            int v = answers.get(pos++);
            if (v < -1 || v >= a.labels.size()) { mismatches++; v = a.labels.isEmpty() ? -1 : 0; }
            onAnswer(a, v);
            return v;
        }
        /** 재생 중 답 하나마다 (기록 비교용으로 덮어씀) */
        protected void onAnswer(Ask a, int v) { }
        public int position() { return pos; }
    }
}
