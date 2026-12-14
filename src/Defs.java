import java.util.*;

/** 데이터 파일에서 읽어 온 정의들. */
class CardDef {
    String id, name, type, text, target, source, effect, bonusReq, bonusEffect;
    int cost, range;
    boolean fast;
    Map<String, Integer> elements;

    static CardDef from(Data.Block b) {
        CardDef c = new CardDef();
        c.id = b.req("id"); c.name = b.req("name");
        c.type = b.get("type", "minor");
        c.cost = b.getInt("cost", 0);
        c.fast = b.get("speed", "slow").equals("fast");
        c.elements = Data.elements(b.get("elements", ""));
        c.range = b.getInt("range", 1);
        c.source = b.get("source", "presence");
        c.target = b.get("target", "any");
        c.effect = b.req("effect");
        String bonus = b.get("bonus");
        if (bonus != null) {
            String[] p = bonus.split("\\|", 2);
            c.bonusReq = p[0].trim(); c.bonusEffect = p[1].trim();
        }
        c.text = b.get("text", c.effect);
        return c;
    }

    String speedText() { return fast ? "빠름" : "느림"; }

    String describe() {
        String t = "[" + speedText() + "] " + name + " (비용 " + cost + ", 원소 " + Data.elemText(elements) + ") "
                + "범위 " + range + (source.equals("sacred") ? "(성지)" : "") + ", 대상 " + Game.targetText(target) + " - " + text;
        if (bonusReq != null) t += " / 원소 " + bonusReq + " 충족 시 추가: " + bonusEffect;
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
    int value; String element;
    static TrackSlot parse(String s) {
        TrackSlot t = new TrackSlot();
        String[] p = s.trim().split("\\+");
        t.value = Integer.parseInt(p[0].trim());
        t.element = p.length > 1 ? p[1].trim() : null;
        return t;
    }
    public String toString() { return value + (element != null ? "+" + element : ""); }
}

class SpiritDef {
    String id, name, desc;
    List<TrackSlot> energyTrack = new ArrayList<>(), playsTrack = new ArrayList<>();
    List<String> growth = new ArrayList<>();
    List<String> startCards = new ArrayList<>();
    List<String> start = new ArrayList<>();
    List<InnateDef> innates = new ArrayList<>();

    static SpiritDef from(Data.Block b) {
        SpiritDef s = new SpiritDef();
        s.id = b.req("id"); s.name = b.req("name"); s.desc = b.get("desc", "");
        for (String x : b.req("energy_track").split(",")) s.energyTrack.add(TrackSlot.parse(x));
        for (String x : b.req("plays_track").split(",")) s.playsTrack.add(TrackSlot.parse(x));
        s.growth.addAll(b.all("growth"));
        for (String x : b.req("cards").split(",")) s.startCards.add(x.trim());
        for (String x : b.req("start").split(",")) s.start.add(x.trim());
        return s;
    }
}

class LandDef {
    int id; String name, terrain; boolean coastal;
    int row = -1, col = -1;
    List<Integer> adj = new ArrayList<>();
    int explorers, towns, forts, natives, blight;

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
        return l;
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
