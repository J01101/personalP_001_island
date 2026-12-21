package island.engine;

import java.util.*;

/**
 * 보드게임식 캠페인: 이상한 나라의 지역 6곳을 한 판씩 되찾는다 (data/campaign.txt).
 * 한 판은 완결된 게임 그대로. 판 사이에는 지역 혜택, 침식 수위, 계절만 이어진다.
 * 화면과 무관한 상태·규칙만 들고 있고, 저장은 save()/load() 의 짧은 텍스트로 한다.
 */
public final class Campaign {
    public static final class Region {
        public String id, name, desc, story, perkText = "";
        public int order, advLevel;
        /** 되찾으면 능력 카드 덱에 들어오는 카드 id (그 전엔 잠김) */
        public final List<String> unlocks = new ArrayList<>(), unlockNames = new ArrayList<>();
        public String scenId, advId;
        String perkSpec;
    }

    public String name = "캠페인", ending = "", failText = "";
    public final List<Region> regions = new ArrayList<>();
    public int seasonsMax = 9;
    RuleDef pressure;

    // ---- 진행 상태 (저장 대상)
    public String spiritId;
    public int difficulty = 1;
    public int seasonsLeft;
    public int losses;
    public final List<String> reclaimed = new ArrayList<>();
    public final List<String> log = new ArrayList<>();

    public static Campaign load(DataSource ds) {
        Campaign c = new Campaign();
        for (Data.Block b : Data.require(ds, "campaign.txt")) {
            switch (b.type) {
                case "campaign":
                    c.name = b.get("name", c.name); c.seasonsMax = b.getInt("seasons", 9);
                    c.ending = b.get("ending", ""); c.failText = b.get("fail", "");
                    break;
                case "pressure": { RuleDef r = RuleDef.from(b); r.kind = "campaign"; c.pressure = r; break; }
                case "region": {
                    Region r = new Region();
                    r.id = b.req("id"); r.name = b.req("name"); r.desc = b.get("desc", ""); r.story = b.get("story", "");
                    r.order = b.getInt("order", 2); r.scenId = b.get("scenario", "none"); r.advId = b.get("adversary", "none");
                    r.advLevel = b.getInt("level", 0);
                    for (String u : b.get("unlock", "").split(",")) if (!u.trim().isEmpty()) r.unlocks.add(u.trim());
                    String perk = b.get("perk", "");
                    if (perk != null && !perk.trim().isEmpty()) {
                        String[] p = perk.split("\\|");
                        r.perkSpec = p[0].trim(); r.perkText = p.length > 1 ? p[1].trim() : p[0].trim();
                    }
                    c.regions.add(r);
                    break;
                }
                default: break;
            }
        }
        Map<String, String> cardNames = new HashMap<>();
        for (Data.Block b : Data.parse(ds, "cards.txt")) if (b.type.equals("card")) cardNames.put(b.get("id", ""), b.get("name", ""));
        for (Region r : c.regions) for (String id : r.unlocks) {
            if (!cardNames.containsKey(id)) throw new IllegalArgumentException("campaign.txt: 없는 카드 id " + id);
            r.unlockNames.add(cardNames.get(id));
        }
        c.regions.sort(Comparator.comparingInt(r -> r.order));
        c.seasonsLeft = c.seasonsMax;
        return c;
    }

    // ---------------------------------------------------------------- 진행

    public Region region(String id) { for (Region r : regions) if (r.id.equals(id)) return r; return null; }
    int firstOrder() { return regions.isEmpty() ? 1 : regions.get(0).order; }
    int lastOrder() { return regions.isEmpty() ? 1 : regions.get(regions.size() - 1).order; }

    /** 지금 도전할 수 있는 지역: 첫 지역 → 가운데 지역들(순서 자유) → 마지막 지역 */
    public List<Region> available() {
        List<Region> out = new ArrayList<>();
        if (isOver()) return out;
        boolean firstDone = false, middleDone = true;
        for (Region r : regions) {
            if (r.order == firstOrder()) firstDone |= reclaimed.contains(r.id);
            else if (r.order != lastOrder() && !reclaimed.contains(r.id)) middleDone = false;
        }
        for (Region r : regions) {
            if (reclaimed.contains(r.id)) continue;
            if (r.order == firstOrder() || (firstDone && r.order != lastOrder()) || (firstDone && middleDone && r.order == lastOrder())) out.add(r);
        }
        return out;
    }

    /** 침식 수위 = 되찾은 지역 수 + 진 횟수 (첫 지역은 세지 않음) */
    public int pressureLevel() {
        int n = losses;
        for (String id : reclaimed) { Region r = region(id); if (r != null && r.order != firstOrder()) n++; }
        return n;
    }

    public boolean isWon() { return !regions.isEmpty() && reclaimed.size() == regions.size(); }
    public boolean isLost() { return !isWon() && seasonsLeft <= 0; }
    public boolean isOver() { return isWon() || isLost(); }
    /** 점수: 남은 계절 x 10 + 되찾은 지역 x 5 */
    public int score() { return seasonsLeft * 10 + reclaimed.size() * 5; }

    /** 이 지역 한 판의 설정. 수호자·난이도·지역 규칙·혜택·침식 수위가 들어 있다. */
    public Setup.Options optionsFor(Region r) {
        Setup.Options o = new Setup.Options();
        o.autoPick = true; o.difficulty = difficulty;
        o.spiritIds = spiritId == null ? null : Collections.singletonList(spiritId);
        o.players = 1;
        o.scenId = r.scenId; o.advId = r.advId; o.advLevel = r.advLevel;
        for (String id : reclaimed) {
            Region done = region(id);
            if (done == null || done.perkSpec == null) continue;
            RuleDef perk = new RuleDef();
            perk.kind = "campaign"; perk.id = done.id; perk.name = done.name + " 혜택";
            perk.lv.add(0); perk.spec.add(done.perkSpec); perk.text.add(done.perkText);
            o.extraRules.add(perk); o.extraLevels.add(0);
        }
        for (Region x : regions) if (!reclaimed.contains(x.id)) o.lockedCards.addAll(x.unlocks);
        int lv = pressureLevel();
        if (pressure != null && lv > 0) { o.extraRules.add(pressure); o.extraLevels.add(lv); }
        return o;
    }

    /** 판 하나가 끝났을 때. 계절 1 소모, 이기면 지역을 되찾고, 지면 침식 수위 +1 */
    public void record(Region r, boolean won) {
        seasonsLeft--;
        if (won) { if (!reclaimed.contains(r.id)) reclaimed.add(r.id); }
        else losses++;
        log.add((won ? "되찾음 " : "실패 ") + r.id);
    }

    /** 침식 수위에서 지금 붙는 규칙 설명들 */
    public List<String> pressureNotes() {
        List<String> o = new ArrayList<>();
        if (pressure == null) return o;
        for (int i : pressure.active(pressureLevel())) o.add(pressure.text.get(i));
        return o;
    }

    /** 되찾은 지역 혜택 설명들 */
    public List<String> perkNotes() {
        List<String> o = new ArrayList<>();
        for (String id : reclaimed) { Region r = region(id); if (r != null && !r.perkText.isEmpty()) o.add(r.name + ": " + r.perkText); }
        return o;
    }

    // ---------------------------------------------------------------- 저장

    public String save() {
        StringBuilder sb = new StringBuilder();
        sb.append("spirit=").append(spiritId == null ? "" : spiritId).append('\n');
        sb.append("difficulty=").append(difficulty).append('\n');
        sb.append("seasons=").append(seasonsLeft).append('\n');
        sb.append("losses=").append(losses).append('\n');
        sb.append("reclaimed=").append(String.join(",", reclaimed)).append('\n');
        sb.append("log=").append(String.join(",", log)).append('\n');
        return sb.toString();
    }

    public static Campaign load(DataSource ds, String saved) {
        Campaign c = load(ds);
        if (saved == null) return c;
        for (String line : saved.split("\n")) {
            int e = line.indexOf('='); if (e < 0) continue;
            String k = line.substring(0, e).trim(), v = line.substring(e + 1).trim();
            switch (k) {
                case "spirit": c.spiritId = v.isEmpty() ? null : v; break;
                case "difficulty": c.difficulty = Integer.parseInt(v); break;
                case "seasons": c.seasonsLeft = Integer.parseInt(v); break;
                case "losses": c.losses = Integer.parseInt(v); break;
                case "reclaimed": if (!v.isEmpty()) c.reclaimed.addAll(Arrays.asList(v.split(","))); break;
                case "log": if (!v.isEmpty()) c.log.addAll(Arrays.asList(v.split(","))); break;
                default: break;
            }
        }
        return c;
    }
}
