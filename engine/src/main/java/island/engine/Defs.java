package island.engine;

import java.util.*;

/** 데이터 파일에서 읽어 온 정의들. */
class CardDef {
    String id, name, type, text, target, source, effect;
    /** 길 고르기: 이 카드로 바뀌기 전의 대표 카드 id (보통 카드는 null) */
    String base;
    /** 원소 강화: {조건, 효과, "replace" 또는 "add"}. 조건 "동료" = 다른 정령을 대상으로 함. */
    final List<String[]> bonuses = new ArrayList<>();
    String bonusText;
    /** 성지 보너스: 대상 땅이 내 성지(존재 sacred_at개 이상, 기본 3)이면 추가로 해결하는 효과. 없으면 null */
    String sacred;
    int cost, range;
    boolean fast;
    Map<String, Integer> elements;

    static CardDef from(Data.Block b) {
        CardDef c = new CardDef();
        c.id = b.req("id"); c.name = b.req("name"); c.base = b.get("base");
        c.type = b.get("type", "minor");
        c.cost = b.getInt("cost", 0);
        c.fast = b.get("speed", "slow").equals("fast");
        c.elements = Data.elements(b.get("elements", ""));
        c.range = b.getInt("range", 1);
        c.source = b.get("source", "presence");
        c.target = b.get("target", "any");
        c.effect = b.req("effect");
        for (String bonus : b.all("bonus")) {
            String[] p = bonus.split("\\|", 2);
            String eff = p[1].trim(); boolean rep = eff.startsWith("!");
            c.bonuses.add(new String[]{p[0].trim(), rep ? eff.substring(1).trim() : eff, rep ? "replace" : "add"});
        }
        c.sacred = b.get("sacred");
        c.text = b.get("text", c.effect);
        c.bonusText = b.get("bonus_text");
        return c;
    }

    /** 강화하면 1 커지는 효과 */
    private static final Set<String> UP = new HashSet<>(Arrays.asList("damage", "damage_each", "fear", "defend", "gather", "push", "add_native", "spread"));
    private static String raise(String effect) {
        List<String> alts = new ArrayList<>();
        for (String alt : effect.split("\\|")) {
            List<String> ops = new ArrayList<>();
            for (String op : alt.split(";")) {
                String[] p = op.trim().split(":");
                if (UP.contains(p[0]) && p.length > 1) p[p.length - 1] = String.valueOf(Integer.parseInt(p[p.length - 1].trim()) + 1);
                ops.add(String.join(":", p));
            }
            alts.add(String.join(";", ops));
        }
        return String.join("|", alts);
    }
    boolean canUp() { return cost > 0 || !raise(effect).equals(effect); }
    /** 카드 강화 (길 고르기): 효과 숫자 +1, 커질 숫자가 없으면 비용 -1. 이 정의는 그대로 두고 새 정의를 돌려준다 */
    CardDef up() {
        CardDef c = new CardDef();
        c.id = id; c.name = name + "+"; c.base = base; c.type = type; c.source = source; c.target = target; c.sacred = sacred;
        c.range = range; c.fast = fast; c.elements = elements; c.bonusText = bonusText;
        c.effect = raise(effect);
        boolean num = !c.effect.equals(effect);
        c.cost = num ? cost : Math.max(0, cost - 1);
        for (String[] b : bonuses) c.bonuses.add(num && b[2].equals("replace") ? new String[]{b[0], raise(b[1]), b[2]} : b);
        if (num && bonuses.stream().anyMatch(b -> b[2].equals("replace"))) c.bonusText = null; // 손으로 쓴 글은 숫자가 맞지 않음
        c.text = num ? GameText.effectText(c.effect) : text;
        return c;
    }

    String speedText() { return fast ? "빠름" : "느림"; }

    String describe() {
        String t = "[" + speedText() + "] " + name + " (비용 " + cost + ", 원소 " + Data.elemText(elements) + ") "
                + (target.equals("spirit") ? "대상 수호자" : "범위 " + range + (source.equals("sacred") ? "(거점)" : "") + ", 대상 " + GameText.targetText(target)) + " - " + text;
        if (sacred != null) t += " / 거점에 쓰면 추가: " + GameText.effectText(sacred);
        if (bonusText != null) t += " / " + bonusText;
        else for (String[] bn : bonuses)
            t += " / " + (bn[0].equals("동료") ? "다른 수호자가 대상이면" : "원소 " + bn[0] + " 충족 시") + (bn[2].equals("replace") ? " 대신: " : " 추가: ") + GameText.effectText(bn[1]);
        return t;
    }
}

class InnateDef {
    String spirit, name, target, source;
    int range;
    boolean fast;
    final List<Map<String, Integer>> req = new ArrayList<>();
    final List<String> effect = new ArrayList<>();
    final List<String> text = new ArrayList<>();

    static InnateDef from(Data.Block b) {
        InnateDef d = new InnateDef();
        d.spirit = b.req("spirit"); d.name = b.req("name");
        d.fast = b.get("speed", "slow").equals("fast");
        d.range = b.getInt("range", 1);
        d.source = b.get("source", "presence");
        d.target = b.get("target", "any");
        for (String lv : b.all("level")) {
            String[] p = lv.split("\\|");
            d.req.add(Data.elements(p[0]));
            d.effect.add(p[1].trim());
            d.text.add(p.length > 2 ? p[2].trim() : p[1].trim());
        }
        return d;
    }
}

class TrackSlot {
    /** reclaim: '회수' 칸. 숫자는 바로 앞 칸과 같고, 공개되면 매 성장 뒤 버린 카드 1장을 회수한다. */
    int value; String element; boolean reclaim;
    static TrackSlot parse(String s) {
        TrackSlot t = new TrackSlot();
        String[] p = s.trim().split("\\+");
        if (p[0].trim().equals("회수")) { t.reclaim = true; t.value = -1; }
        else t.value = Integer.parseInt(p[0].trim());
        t.element = p.length > 1 ? p[1].trim() : null;
        return t;
    }
    @Override public String toString() { return (reclaim ? "회수" : String.valueOf(value)) + (element != null ? "+" + element : ""); }
    static void fill(List<TrackSlot> track) { for (int i = 0; i < track.size(); i++) if (track.get(i).value < 0) track.get(i).value = i > 0 ? track.get(i - 1).value : 0; }
}

class SpiritDef {
    String id, name, desc;
    List<TrackSlot> energyTrack = new ArrayList<>(), playsTrack = new ArrayList<>();
    List<String> growth = new ArrayList<>();
    /** 능력 뽑기 때 최소 1장은 이 원소가 든 카드로 (spirits.txt affinity=불,바람) */
    List<String> affinity = new ArrayList<>();
    List<String> startCards = new ArrayList<>();
    /** 시작 손패를 섞을 때: 늘 받는 대표 카드 / 나머지 자리를 채울 후보 (spirits.txt fixed, pool) */
    List<String> fixedCards = new ArrayList<>(), cardPool = new ArrayList<>();
    List<String> start = new ArrayList<>();
    List<InnateDef> innates = new ArrayList<>();
    /** 정령 고유 규칙: 키 (Game 이 처리) 와 설명 */
    String special = "", specialName = "", specialText = "", oldSpecialText = "", chaseText = "";

    static SpiritDef from(Data.Block b) {
        SpiritDef s = new SpiritDef();
        s.id = b.req("id"); s.name = b.req("name"); s.desc = b.get("desc", "");
        for (String x : b.req("energy_track").split(",")) s.energyTrack.add(TrackSlot.parse(x));
        for (String x : b.req("plays_track").split(",")) s.playsTrack.add(TrackSlot.parse(x));
        TrackSlot.fill(s.energyTrack); TrackSlot.fill(s.playsTrack);
        String sp = b.get("special");
        if (sp != null) { String[] p = sp.split("\\|"); s.special = p[0].trim(); s.specialName = p.length > 1 ? p[1].trim() : ""; s.specialText = p.length > 2 ? p[2].trim() : ""; s.oldSpecialText = p.length > 3 ? p[3].trim() : s.specialText; s.chaseText = p.length > 4 ? p[4].trim() : s.specialText; }
        s.growth.addAll(b.all("growth"));
        String af = b.get("affinity"); if (af != null) for (String x : af.split(",")) if (!x.trim().isEmpty()) s.affinity.add(x.trim());
        for (String x : b.req("cards").split(",")) s.startCards.add(x.trim());
        if (b.get("fixed") != null) for (String x : b.get("fixed").split(",")) s.fixedCards.add(x.trim());
        if (b.get("pool") != null) for (String x : b.get("pool").split(",")) s.cardPool.add(x.trim());
        for (String x : b.req("start").split(",")) s.start.add(x.trim());
        return s;
    }
}

class LandDef {
    int id, board; String name, terrain; boolean coastal;
    int beasts, wilds, disease, strife;
    int row = -1, col = -1;
    List<Integer> adj = new ArrayList<>();
    int explorers, towns, forts, natives, blight;
    /** "large" = 큰 섬에서만 쓰는 땅 (map.txt size=large) */
    String size = "";

    /** 이 판에서만 쓸 복사본 (이름·지형을 바꿔 섞을 때) */
    LandDef copy() {
        LandDef l = new LandDef();
        l.id = id; l.board = board; l.name = name; l.terrain = terrain; l.coastal = coastal;
        l.beasts = beasts; l.wilds = wilds; l.disease = disease; l.strife = strife; l.row = row; l.col = col;
        l.adj = new ArrayList<>(adj); l.explorers = explorers; l.towns = towns; l.forts = forts; l.natives = natives; l.blight = blight; l.size = size;
        return l;
    }

    static LandDef from(Data.Block b) {
        LandDef l = new LandDef();
        l.id = b.getInt("id", 0); l.name = b.get("name", "땅" + l.id);
        l.terrain = b.req("terrain");
        l.coastal = b.get("coastal", "no").equals("yes");
        String pos = b.get("pos");
        if (pos != null) { String[] p = pos.split(","); l.row = Integer.parseInt(p[0].trim()); l.col = Integer.parseInt(p[1].trim()); }
        for (String x : b.req("adj").split(",")) l.adj.add(Integer.parseInt(x.trim()));
        l.explorers = b.getInt("explorers", 0); l.towns = b.getInt("towns", 0); l.forts = b.getInt("forts", 0);
        l.natives = b.getInt("natives", 0); l.blight = b.getInt("blight", 0);
        l.board = b.getInt("board", 1);
        l.size = b.get("size", "");
        l.beasts = b.getInt("beasts", 0); l.wilds = b.getInt("wilds", 0); l.disease = b.getInt("disease", 0); l.strife = b.getInt("strife", 0);
        return l;
    }
}

class BlightDef {
    String name, flip = "", round = "none", text; int perSpirit; boolean cascadeNative;
    /** 뒤집힐 때 한 번만 일어나고 끝나는 카드 (그 뒤에는 예보에 효과를 다시 적지 않음) */
    boolean once() { return !flip.isEmpty() && round.equals("none") && !cascadeNative; }
    static BlightDef from(Data.Block b) {
        BlightDef d = new BlightDef();
        d.name = b.req("name"); d.perSpirit = b.getInt("per_spirit", 4);
        d.flip = b.get("flip", ""); d.round = b.get("round", "none"); d.text = b.get("text", "");
        d.cascadeNative = b.getInt("cascade_native", 0) > 0;
        return d;
    }
}

class TerrorDef {
    String name; String[] effect = new String[3]; String[] text = new String[3];
    static TerrorDef from(Data.Block b) {
        TerrorDef t = new TerrorDef();
        t.name = b.req("name");
        for (int i = 0; i < 3; i++) {
            String[] p = b.req("level" + (i + 1)).split("\\|");
            t.effect[i] = p[0].trim();
            t.text[i] = p.length > 1 ? p[1].trim() : p[0].trim();
        }
        return t;
    }
}

class StageDef {
    int stage, draw; boolean shuffle = true; List<String> cards = new ArrayList<>();
    static StageDef from(Data.Block b) {
        StageDef s = new StageDef();
        s.stage = b.getInt("stage", 1); s.draw = b.getInt("draw", 3); s.shuffle = !b.get("shuffle", "yes").equals("no");
        for (String x : b.req("cards").split(",")) s.cards.add(x.trim());
        return s;
    }
}

/** 이벤트 카드. 침략자 단계마다 1장 (첫 라운드 제외). */
class EventDef {
    String name, desc = "";
    String[] effect = new String[3], text = new String[3];
    String token, tokenText;
    final List<String[]> choices = new ArrayList<>(); // {효과, 설명, 추천 점수}
    static EventDef from(Data.Block b) {
        EventDef e = new EventDef();
        e.name = b.req("name"); e.desc = b.get("desc", "");
        for (int i = 0; i < 3; i++) {
            String v = b.get("stage" + (i + 1));
            if (v == null) { if (i > 0) { e.effect[i] = e.effect[i - 1]; e.text[i] = e.text[i - 1]; } continue; }
            String[] p = v.split("\\|");
            e.effect[i] = p[0].trim(); e.text[i] = p.length > 1 ? p[1].trim() : p[0].trim();
        }
        String t = b.get("token");
        if (t != null) { String[] p = t.split("\\|"); e.token = p[0].trim(); e.tokenText = p.length > 1 ? p[1].trim() : e.token; }
        for (String c : b.all("choice")) {
            String[] p = c.split("\\|");
            e.choices.add(new String[]{p[0].trim(), p.length > 1 ? p[1].trim() : p[0].trim(), p.length > 2 ? p[2].trim() : "0"});
        }
        return e;
    }
}

/**
 * 적대 세력 / 시나리오 공통 규칙 묶음.
 *   level=단계|종류:내용|설명   (적대 세력, 단계 이하 전부 적용)
 *   rule=종류:내용|설명        (시나리오, 항상 적용)
 * 종류: cfg:키:증감  setup:효과  round:효과  escalation:효과  rule:이름:값  loss:이름:값
 */
class RuleDef {
    String id, name, desc = "", kind;
    String escalation, escalationText;
    final List<Integer> lv = new ArrayList<>();
    final List<String> spec = new ArrayList<>(), text = new ArrayList<>();
    static RuleDef from(Data.Block b) {
        RuleDef r = new RuleDef();
        r.kind = b.type; r.id = b.req("id"); r.name = b.req("name"); r.desc = b.get("desc", "");
        String esc = b.get("escalation");
        if (esc != null) { String[] p = esc.split("\\|"); r.escalation = p[0].trim(); r.escalationText = p.length > 1 ? p[1].trim() : esc; }
        for (String x : b.all("level")) {
            String[] p = x.split("\\|");
            r.lv.add(Integer.parseInt(p[0].trim())); r.spec.add(p[1].trim()); r.text.add(p.length > 2 ? p[2].trim() : p[1].trim());
        }
        for (String x : b.all("rule")) {
            String[] p = x.split("\\|");
            r.lv.add(0); r.spec.add(p[0].trim()); r.text.add(p.length > 1 ? p[1].trim() : p[0].trim());
        }
        return r;
    }
    /** 이 단계에서 적용되는 규칙 번호들. */
    List<Integer> active(int level) {
        List<Integer> o = new ArrayList<>();
        for (int i = 0; i < lv.size(); i++) if (lv.get(i) <= level) o.add(i);
        return o;
    }
}
