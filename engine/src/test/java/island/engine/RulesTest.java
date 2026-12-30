package island.engine;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Before;
import org.junit.Test;

/** 핵심 규칙의 계산: 땅 하나를 원하는 모양으로 꾸며 놓고 규칙을 하나씩 돌려 본다. 숫자는 settings.txt 의 값을 읽어 쓴다 */
public class RulesTest {
    Game g; Land a, b; Spirit s;

    @Before public void board() { use("ember"); }
    /** 판을 새로 만들어 말과 꿈조각을 모두 치운다. a, b = 이웃한 두 땅 */
    private void use(String spirit) {
        Play io = new Play("규칙", 1, 0);
        g = PlayRecord.build(Play.DATA, io, Play.spec(true, Rules.NOW, spirit, 5), null); io.g = g; g.round = 1; g.phase = "fast"; s = g.spirits.get(0);
        for (Land l : g.lands) { l.explorers = l.towns = l.forts = l.natives = l.blight = l.defend = l.wilds = l.disease = l.strife = l.beasts = 0; Arrays.fill(l.presence, 0); }
        g.fear = 0; g.fearCap = 9;
        a = null; for (Land l : g.lands) if (a == null && !g.frozen(l)) for (int x : l.adj) if (a == null && !g.frozen(g.byId.get(x))) { a = l; b = g.byId.get(x); }
    }

    @Test public void 방어는_공격_피해에서_빠진다() {
        a.explorers = 1; a.towns = 1; // 1 + 2 = 3
        assertEquals(3, g.ravageDamage(a, 0));
        a.defend = 2; g.ravage(a);
        assertEquals("남은 피해 1로는 얼룩이 생기지 않음", 0, a.blight);
        a.defend = 1; g.ravage(a);
        assertEquals("남은 피해 2면 얼룩", 1, a.blight);
    }
    @Test public void 방어가_남아도_피해는_0보다_작아지지_않는다() {
        a.explorers = 1; a.natives = 1; a.defend = 9; g.ravage(a);
        assertEquals(0, a.blight); assertEquals(1, a.natives); assertEquals("살아남은 주민이 반격", 0, a.explorers);
    }
    @Test public void 주민은_체력만큼_피해를_받을_때마다_쓰러진다() {
        a.forts = 1; a.natives = 3; a.defend = 0; g.ravage(a); // 피해 3, 주민 체력 2 → 1명
        assertEquals(2, a.natives);
    }
    @Test public void 말다툼은_가장_센_침식을_공격에서_뺀다() {
        a.forts = 1; a.explorers = 1; a.strife = 1;
        assertEquals(1, g.ravageDamage(a, 0));
        g.ravage(a); assertEquals("쓴 말다툼은 사라짐", 0, a.strife); assertEquals(0, a.blight);
    }
    @Test public void 피해가_체력에_모자라면_쌓이고_채우면_없앤다() {
        a.forts = 1; int hp = g.c("fort_hp"); int fear = g.totalFearGained;
        g.damage(a, hp - 1); assertEquals(1, a.forts); assertEquals(hp - 1, a.worstHurt(2));
        g.damage(a, 1); assertEquals(0, a.forts); assertEquals("침식Ⅲ을 없앤 혼란", g.c("fear_fort"), g.totalFearGained - fear);
    }
    @Test public void 침식마다_피해는_모두에게_들어간다() {
        a.explorers = 2; a.towns = 1; a.towns++; g.apply("damage_each:1", s, a);
        assertEquals(0, a.explorers); assertEquals(2, a.towns); assertEquals(1, a.worstHurt(1));
    }
    @Test public void 강화는_침식2와_침식3을_번갈아_세운다() {
        g.build(a); assertEquals("침식이 없으면 강화도 없음", 0, a.invaders());
        a.explorers = 1; g.build(a); assertEquals(1, a.towns); g.build(a); assertEquals(1, a.forts);
    }
    @Test public void 강화_막기는_한_번만_막는다() {
        a.explorers = 1; a.skipBuild = true; g.build(a); assertEquals(0, a.towns); g.build(a); assertEquals(1, a.towns);
    }
    @Test public void 다과회는_강화를_막고_하나_사라진다() {
        a.explorers = 1; a.disease = 1; g.build(a); assertEquals(0, a.towns); assertEquals(0, a.disease);
    }
    @Test public void 공격_막기는_한_번만_막는다() {
        a.towns = 1; a.skipRavage = true; g.ravage(a); assertEquals(0, a.blight); g.ravage(a); assertEquals(1, a.blight);
    }
    @Test public void 혼란이_차면_혼란_카드를_얻고_나머지는_남는다() {
        int cards = g.terrorEarned; g.addFear(g.fearCap + 2);
        assertEquals(cards + 1, g.terrorEarned); assertEquals(2, g.fear); assertEquals(1, g.pendingTerror.size());
    }
    @Test public void 한_땅에_혼란이_몰리면_다음_강화를_건너뛴다() {
        a.towns = 1; g.apply("fear:" + (g.c("fear_scare") - 1), s, a); assertFalse(a.skipBuild);
        g.apply("fear:1", s, a); assertTrue(a.skipBuild);
    }
    @Test public void 예고는_판을_바꾸지_않는다() {
        a.forts = 1; a.towns = 2; a.natives = 2; b.explorers = 2; g.damage(a, 1); String was = Play.state(g);
        for (CardDef c : allCards()) { List<String> e = Collections.singletonList(c.effect); g.pre.preview(e, a); g.pre.outcome(e, a); }
        assertEquals(was, Play.state(g));
    }

    // ---- 체셔 "남는 웃음": 혼란 카드를 얻으면 침식Ⅰ 2개가 달아남
    @Test public void 체셔의_예고에_달아날_침식이_나온다() {
        use("mist"); g.fear = g.fearCap - 1; a.towns = 1; b.explorers = 3;
        String t = g.pre.preview(Collections.singletonList("fear:1"), a);
        assertTrue(t, t.contains("침식Ⅰ 2 달아남"));
        g.apply("fear:1", s, a); g.checkEnd(); assertEquals(1, b.explorers);
    }
    @Test public void 달아날_예고는_남은_침식까지만_센다() {
        use("mist"); g.fear = g.fearCap - 1; a.explorers = 1; a.towns = 1;
        String t = g.pre.preview(Arrays.asList("damage:1", "fear:1"), a); assertFalse("이 능력으로 없앤 침식은 달아나지 않음: " + t, t.contains("달아남"));
        b.explorers = 1; t = g.pre.preview(Collections.singletonList("fear:1"), b); assertTrue(t, t.contains("침식Ⅰ 2 달아남"));
    }
    @Test public void 혼란_카드를_못_얻거나_체셔가_없으면_달아나지_않는다() {
        use("mist"); g.fear = 0; b.explorers = 3; assertFalse(g.pre.preview(Collections.singletonList("fear:1"), a).contains("달아남"));
        use("root"); g.fear = g.fearCap - 1; b.explorers = 3; assertFalse(g.pre.preview(Collections.singletonList("fear:1"), a).contains("달아남"));
    }

    private List<CardDef> allCards() { List<CardDef> l = new ArrayList<>(g.minorDeck); l.addAll(g.majorDeck); l.addAll(s.hand); return l; }

    @Test public void 갈래는_원래_카드의_추가_효과를_잇고_예전_판에서는_없다() {
        for (int rules : new int[] {24, Rules.NOW}) {
            Route r = PlayRecord.options(Play.DATA, Play.spec(true, rules, "ember", 1), null).route; int n = 0;
            for (Data.Block b : Data.require(Play.DATA, "cards.txt")) if (b.type.equals("card")) { CardDef c = CardDef.from(b);
                for (CardDef v : r.variants) if (v.base.equals(c.id)) {
                    if (c.sacred != null || !c.bonuses.isEmpty()) n++;
                    assertEquals(v.name, rules < 25 ? null : c.sacred, v.sacred); assertEquals(v.name, rules < 25 ? 0 : c.bonuses.size(), v.bonuses.size());
                    for (int i = 0; i < v.bonuses.size(); i++) assertArrayEquals(v.name, c.bonuses.get(i), v.bonuses.get(i));
                } }
            assertEquals(6, n);
        }
    }
}
