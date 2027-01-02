package island.engine;

import java.util.*;

/**
 * 예고 계산: 능력을 이 땅에 쓰면 일어날 일, 다가올 공격과 강화. 판을 바꾸지 않고 따로 계산한다.
 * 실제 처리는 Game.apply, Game.damage, Game.ravage 에 있으므로, 효과를 더하거나 바꾸면 여기도 함께 고친다. 둘이 다르면 PreviewTest 가 잡는다.
 */
final class Preview {
    private final Game game;
    Preview(Game game) { this.game = game; }

    /** 효과들을 땅 l 에 썼을 때 일어날 일을 짧은 글로. 실제 상태는 바꾸지 않는다. 선택이 필요한 부분은 가장 센 말 기준. */
    String preview(List<String> effects, Land l) { return preview(effects, l, null); }
    /** 추천용: 효과를 이 땅에 썼을 때의 가치 (0 이하 = 효과 없음/손해). 미리보기와 같은 모의 계산 */
    double outcome(List<String> effects, Land l) { double[] v = {0}; preview(effects, l, v); return v[0]; }
    /** val 이 있으면 모의 결과의 가치를 val[0] 에 넣는다 (고르기 효과는 나은 쪽) */
    String preview(List<String> effects, Land l, double[] val) {
        for (int i = 0; i < effects.size(); i++) if (effects.get(i).contains("|")) { // 고르기 효과: 고를 수 있는 쪽마다 따로
            List<String> parts = new ArrayList<>(); double best = -1e9;
            for (String alt : effects.get(i).split("\\|")) {
                List<String> e2 = new ArrayList<>(effects); e2.set(i, alt);
                double[] v = {0};
                parts.add("[" + GameText.effectText(alt) + " 고르면] " + preview(e2, l, v));
                best = Math.max(best, v[0]);
            }
            if (val != null) val[0] = best;
            return String.join(" · ", parts);
        }
        int natStart = l.natives; double tokens = 0;
        int[] inv = {l.explorers, l.towns, l.forts};
        int nat = l.natives, def = game.guard(l), blight = l.blight, beasts = l.beasts, strife = l.strife;
        int fear = 0, roam = 0; boolean skipB = l.skipBuild, skipR = l.skipRavage, shelter = l.shelter; // roam: 이 땅과 옆 땅 사이를 오간 침식Ⅰ
        int[] killed = new int[3]; List<String> other = new ArrayList<>();
        int[] hp = {game.c("explorer_hp"), game.c("town_hp"), game.c("fort_hp")};
        boolean hits = false; for (String e : effects) hits |= e.contains("damage"); // 끌어온 뒤 때리는 효과인지
        l.trimHurt();
        List<List<Integer>> rem = new ArrayList<>(); boolean hurtAny = false;
        for (int i = 0; i < 3; i++) { List<Integer> r = new ArrayList<>(); for (int w : l.hurt.get(i)) r.add(hp[i] - w); rem.add(r); }
        for (String eff : effects) for (String op : eff.split(";")) {
            op = op.trim(); if (op.isEmpty()) continue;
            String[] p = op.split(":");
            int n = p.length > 1 ? Game.parseIntOr(p[p.length - 1], 0) : 0;
            switch (p[0]) {
                case "beast_if_none": if (beasts == 0) beasts = 1; break;
                case "damage": case "native_strike": case "damage_per_native": case "beast_strike": {
                    if (p[0].equals("native_strike") && !shelter) { // 먼저 맞고 살아남은 원주민만 싸움
                        int hit = game.nativeHit(l, Math.max(0, ravageDamageOf(inv[0], inv[1], inv[2], 0, 0) - def));
                        int lost = Math.min(nat, hit / game.c("native_hp"));
                        if (lost > 0) { nat -= lost; other.add("주민 " + lost + "명 희생"); }
                    }
                    int dmg = p[0].equals("damage") ? n : p[0].equals("native_strike") ? game.strikers(nat) * game.c("native_damage") * GameText.times(p)
                            : p[0].equals("beast_strike") ? beasts * game.c("beast_damage") * GameText.times(p) : nat * n;
                    simSync(rem, inv, hp);
                    while (dmg > 0 && inv[0] + inv[1] + inv[2] > 0) {
                        int k = -1;
                        for (int i = 2; i >= 0 && k < 0; i--) if (inv[i] > 0 && Collections.min(rem.get(i)) <= dmg) k = i;
                        if (k < 0) { int bestR = 99; for (int i = 2; i >= 0; i--) if (inv[i] > 0 && Collections.min(rem.get(i)) < bestR) { bestR = Collections.min(rem.get(i)); k = i; } }
                        int r = Collections.min(rem.get(k)); rem.get(k).remove(Integer.valueOf(r));
                        int used = Math.min(dmg, r); dmg -= used;
                        if (used >= r) { inv[k]--; killed[k]++; fear += game.fearOf(k); } else { rem.get(k).add(r - used); hurtAny = true; }
                    }
                    break;
                }
                case "damage_each": {
                    simSync(rem, inv, hp);
                    for (int i = 0; i < 3; i++) {
                        List<Integer> nr = new ArrayList<>();
                        for (int r : rem.get(i)) { if (n >= r) { inv[i]--; killed[i]++; fear += game.fearOf(i); } else { nr.add(r - n); hurtAny = true; } }
                        rem.set(i, nr);
                    }
                    break;
                }
                case "fear": fear += n; break;
                case "defend": def += n; break;
                case "destroy": case "remove": case "push": {
                    int cnt = Game.parseIntOr(p[2], 0);
                    for (int k = 0; k < cnt; k++) {
                        int best = -1;
                        for (String kd : game.kindsFor(p[1])) { int i = Arrays.asList(Game.KINDS).indexOf(kd); if (i >= 0 && inv[i] > 0 && i > best) best = i; }
                        if (best >= 0) {
                            inv[best]--;
                            if (p[0].equals("destroy")) { killed[best]++; fear += game.fearOf(best); }
                            else { if (best == 0 && p[0].equals("push")) roam++; other.add(GameText.kindName(Game.KINDS[best]) + (p[0].equals("push") ? " 밀어냄" : " 제거")); }
                        } else if (p[1].equals("native") && nat > 0 && !p[0].equals("destroy")) { nat--; other.add("주민 이동"); }
                    }
                    break;
                }
                case "downgrade": for (int k = 0; k < n; k++) { if (inv[2] > 0) { inv[2]--; inv[1]++; other.add("침식Ⅲ을 침식Ⅱ로"); } else if (inv[1] > 0) { inv[1]--; inv[0]++; other.add("침식Ⅱ를 침식Ⅰ로"); } } break;
                case "skip_build": skipB = true; other.add("다음 강화 무효"); break;
                case "skip_ravage": skipR = true; other.add("다음 공격 무효" + (l.ambush && l.natives > 0 && game.beforeInvaders() && game.hits(l) ? " (공격이 없어 주민의 먼저 반격도 없음)" : "")); break;
                case "shelter": shelter = true; other.add("주민 보호"); break;
                case "add_native": nat += n; other.add("주민 +" + n); if (!game.frozen(l)) tokens += 0.5 * n; break; // 공짜 주민이 추천에서 "아무 일 없음"이 되지 않게. 지나온 땅은 쓸모없음
                case "remove_blight": { int r = Math.min(blight, n); blight -= r; if (r > 0) other.add("얼룩 -" + r); break; }
                case "blight": blight += n; other.add("얼룩 +" + n); break;
                case "add": if (p[1].equals("strife")) strife += Game.parseIntOr(p[2], 0); if (p[1].equals("beast")) beasts += Game.parseIntOr(p[2], 0); other.add(GameText.effectText(op));
                    tokens += p[1].equals("wilds") || p[1].equals("disease") ? 0.8 : l.invaders() > 0 ? 0.8 : 0.3; break;
                case "gather": { // 옆 땅에 있는 만큼만 끌어온다
                    int have = 0; for (int a : l.adj) for (String k : game.kindsFor(p[1])) if (!game.crossesBack(game.byId.get(a), l, k)) have += game.byId.get(a).count(k);
                    int g = Math.min(n, have);
                    if (g == 0) { other.add("끌어올 " + GameText.j(GameText.kindName(p[1]), "이") + " 없음"); break; }
                    if (p[1].equals("native")) nat += g;
                    if (p[1].equals("beast")) beasts += g;
                    if (p[1].equals("explorer") && hits) { inv[0] += g; roam -= g; tokens += g * 0.8; } // 끌어온 것까지 함께 맞음 (끌어온 만큼 늘어난 건 손해로 세지 않음)
                    other.add(GameText.kindName(p[1]) + " " + g + GameText.unit(p[1]) + " 끌어오기"); tokens += 0.2; break;
                }
                case "spread": { // 지금 실제로 번질 수 있는 땅 수를 알린다
                    int can = game.current == null ? 0 : Math.min(Integer.parseInt(p[1]), game.spreadTo(game.current, Collections.singleton(l)).size());
                    other.add(can == 0 ? "번질 땅 없음" : "내 꿈조각이 있는 다른 땅 " + can + "곳에 피해 " + n + "씩"); tokens += 0.3; break;
                }
                case "add_presence": if (game.trip != null && game.trip.plain(l)) { other.add("평범해진 땅이라 꿈조각을 놓지 못함"); break; } // 아니면 아래로
                default: other.add(GameText.effectText(op)); tokens += 0.3;
            }
        }
        int scare = game.c("fear_scare"); // 이 땅에 혼란이 몰리면 겁먹어 다음 강화를 건너뜀
        if (scare > 0 && l.fearHere < scare && l.fearHere + fear >= scare && inv[0] + inv[1] + inv[2] > 0) skipB = true;
        if (l.fearHere < scare && game.smiles(l, l.fearHere + fear) && inv[0] + inv[1] + inv[2] > 0) { // 하던 능력이 끝난 뒤에 줄어듦
            int k = inv[2] > 0 ? 2 : inv[1] > 0 ? 1 : 0; inv[k]--; if (k > 0) inv[k - 1]++;
            other.add("남는 웃음: " + (k == 2 ? "침식Ⅲ을 침식Ⅱ로" : k == 1 ? "침식Ⅱ를 침식Ⅰ로" : "침식Ⅰ 사라짐"));
        }
        if (val != null) val[0] = outcomeValue(l, inv, nat, natStart, def, blight, strife, fear, skipB, skipR, shelter, tokens);
        List<String> out = new ArrayList<>();
        for (int i = 2; i >= 0; i--) if (killed[i] > 0) out.add(GameText.kindName(Game.KINDS[i]) + " " + killed[i] + " 파괴");
        if (hurtAny) out.add("남은 피해는 침식에 쌓임");
        if (fear > 0) out.add("혼란 +" + fear);
        int away = Math.min(chased(fear), inv[0] + roam + game.lands.stream().filter(x -> x != l && !game.frozen(x)).mapToInt(x -> x.explorers).sum());
        if (away > 0) out.add("혼란 카드로 침식Ⅰ " + away + " 달아남");
        if (def > game.guard(l)) out.add("방어 +" + (def - game.guard(l)));
        out.addAll(other);
        // 이번 라운드 약탈/건설에 미치는 영향
        boolean before = game.beforeInvaders();
        if (before && game.hits(l) && l.invaders() > 0) {
            int was = Math.max(0, game.ravageDamage(l, 0) - game.guard(l));
            int now = skipR ? 0 : Math.max(0, ravageDamageOf(inv[0], inv[1], inv[2], strife, blight) * game.twice(l) - def);
            int th = game.c("blight_damage");
            String t = "공격 피해 " + was + (now != was ? " -> " + now : " (그대로)");
            if (was >= th && now < th) t += ", 얼룩 막음!"; else if (now >= th) t += ", 얼룩 생김";
            out.add(t);
        }
        if (before && game.grows(l) && l.invaders() > 0 && !game.buildBlocked(l))
            out.add(inv[0] + inv[1] + inv[2] == 0 || skipB ? "강화 막음!" : "강화는 그대로 일어남");
        return out.isEmpty() ? "눈에 띄는 변화 없음" : String.join(" · ", out);
    }
    /** 모의 결과의 가치: 없앤 침식 + 혼란 + 이번/다음 공격에서 막은 얼룩 + 막은 강화 - 잃은 주민 */
    double outcomeValue(Land l, int[] inv, int nat, int natStart, int def, int blight, int strife, int fear, boolean skipB, boolean skipR, boolean shelter, double tokens) {
        double v = tokens;
        double before = l.explorers + 2.5 * l.towns + 4.0 * l.forts, after = inv[0] + 2.5 * inv[1] + 4.0 * inv[2];
        v += (before - after) * 0.8;
        v += fear * 0.6;
        v += (l.blight - blight) * 2.0;
        int th = game.c("blight_damage");
        int natHp = game.c("native_hp");
        if (!game.beforeInvaders()) { def = game.sacredGuard(l); shelter = false; } // 다음 라운드의 공격에는 이번 방어·피난처가 남지 않음
        if (game.hits(l) && l.invaders() > 0 && !l.skipRavage) { // 다가오는 공격
            int was = Math.max(0, game.ravageDamage(l, 0) - game.comingGuard(l));
            int now = skipR ? 0 : Math.max(0, ravageDamageOf(inv[0], inv[1], inv[2], strife, blight) * game.twice(l) - def);
            if (was >= th && now < th) v += 4 + (l.blight > 0 && game.cascades() ? 2 : 0);
            v += Math.min(was - now, 4) * 0.3;
            int dieWas = l.shelter && game.beforeInvaders() ? 0 : Math.min(natStart, was / natHp), dieNow = shelter ? 0 : Math.min(nat, now / natHp);
            v += (dieWas - dieNow) * 0.7;
        }
        if (game.grows(l) && l.invaders() > 0 && !game.buildBlocked(l)) { // 다가오는 강화 (= 그다음 공격)
            boolean stopped = inv[0] + inv[1] + inv[2] == 0 || skipB;
            if (stopped) v += 2.5;
        }
        if (nat < natStart) { // 반격하다 쓰러진 주민 (어차피 이번 공격에 쓰러질 주민은 빼고)
            int doomed = 0;
            if (game.hits(l) && !l.skipRavage && !(l.shelter && game.beforeInvaders()))
                doomed = Math.min(natStart, Math.max(0, game.ravageDamage(l, 0) - game.comingGuard(l)) / natHp);
            v -= Math.max(0, natStart - nat - doomed) * 1.5;
        }
        return v;
    }
    /** 모의 계산: 종류별 남은 체력 목록을 말 수에 맞춘다 (모자라면 멀쩡한 말, 넘치면 가장 멀쩡한 것부터 뺌) */
    private static void simSync(List<List<Integer>> rem, int[] inv, int[] hp) {
        for (int i = 0; i < 3; i++) {
            List<Integer> r = rem.get(i);
            while (r.size() > inv[i]) r.remove(Collections.max(r));
            while (r.size() < inv[i]) r.add(hp[i]);
        }
    }
    /** 침식 수로 계산한 공격 피해 (앞날 계산에도 씀): 말다툼 수만큼 센 것부터 빠지고, 얼룩진 땅 규칙만큼 더함 */
    int ravageDamageOf(int e, int t, int f, int strife, int blight) {
        List<Integer> d = new ArrayList<>();
        for (int i = 0; i < f; i++) d.add(game.c("fort_dmg"));
        for (int i = 0; i < t; i++) d.add(game.c("town_dmg"));
        for (int i = 0; i < e; i++) d.add(game.c("explorer_dmg"));
        int skip = Math.min(strife, d.size()), sum = 0;
        for (int i = skip; i < d.size(); i++) sum += d.get(i);
        if (sum > 0 && blight > 0) sum += game.rule("ravage_blighted");
        return sum;
    }
    /** 예보용: 이번 침략자 단계의 약탈(+원주민 반격) 뒤 남을 침략자 {정찰대, 마을, 요새}. 받은 피해는 반영, 이벤트는 모름. */
    int[] afterRavage(Land l) {
        int[] cnt = {l.explorers, l.towns, l.forts};
        int[][] hurt = hurtArr(l);
        boolean ravaged = !game.ravageDone && game.beforeInvaders() && game.hits(l) && !l.skipRavage;
        if (!ravaged) return cnt;
        int nat = l.natives, nd = game.c("native_damage");
        if (l.ambush && nat > 0) simKill(cnt, hurt, nat * nd);
        if (game.rule("beast_defend") > 0 && l.beasts > 0) simKill(cnt, hurt, l.beasts * game.rule("beast_defend"));
        if (cnt[0] + cnt[1] + cnt[2] == 0) return cnt;
        int real = Math.max(0, ravageDamageOf(cnt[0], cnt[1], cnt[2], l.strife, l.blight) * game.twice(l) - game.guard(l));
        int toNat = game.nativeHit(l, real);
        if (!l.shelter) nat -= Math.min(nat, toNat / game.c("native_hp"));
        if (nat > 0) simKill(cnt, hurt, nat * nd);
        return cnt;
    }
    /** 추천 배분(쓰러뜨릴 수 있는 가장 큰 것부터)을 흉내 낸 피해 계산 */
    private void simKill(int[] cnt, int[][] hurt, int dmg) {
        int[] hp = game.hpArr();
        while (dmg > 0) {
            int k = -1;
            for (int i = 2; i >= 0 && k < 0; i--) if (cnt[i] > 0 && hp[i] - maxOf(hurt[i], cnt[i]) <= dmg) k = i;
            if (k < 0) return; // 남은 피해로는 아무것도 못 쓰러뜨림 (예보에서는 무시)
            int idx = idxMax(hurt[k], cnt[k]); dmg -= hp[k] - hurt[k][idx];
            hurt[k][idx] = hurt[k][cnt[k] - 1]; hurt[k][cnt[k] - 1] = 0; cnt[k]--;
        }
    }
    private static int maxOf(int[] a, int n) { int m = 0; for (int i = 0; i < n; i++) m = Math.max(m, a[i]); return m; }
    private static int idxMax(int[] a, int n) { int b = 0; for (int i = 1; i < n; i++) if (a[i] > a[b]) b = i; return b; }
    /**
     * 지금 그대로면 다가올 공격이 이 땅에 할 일 {방어 뺀 피해, 얼룩 생김 0/1, 잃을 주민}. 공격이 없거나 이미 끝났으면 null.
     * 느린 능력 단계에서는 다음 라운드의 공격이다 (방어·피난처·매복은 라운드 끝에 사라지므로 빼고 센다).
     */
    int[] ravageAhead(Land l) {
        if (!game.hits(l) || l.invaders() == 0 || l.skipRavage) return null;
        boolean now = game.beforeInvaders();
        if (now && game.ravaged.contains(l)) return null;
        int[] cnt = {l.explorers, l.towns, l.forts};
        if (now) {
            int[][] hurt = hurtArr(l);
            if (l.ambush && l.natives > 0) simKill(cnt, hurt, l.natives * game.c("native_damage"));
            if (game.rule("beast_defend") > 0 && l.beasts > 0) simKill(cnt, hurt, l.beasts * game.rule("beast_defend"));
        }
        int real = Math.max(0, ravageDamageOf(cnt[0], cnt[1], cnt[2], l.strife, l.blight) * game.twice(l) - (now ? game.guard(l) : game.sacredGuard(l)));
        int lost = now && l.shelter ? 0 : Math.min(l.natives, game.nativeHit(l, real) / game.c("native_hp"));
        return new int[]{real, real >= game.c("blight_damage") ? 1 : 0, lost};
    }
    /** 종류마다 침식 하나하나가 이번 라운드에 받은 피해 */
    private int[][] hurtArr(Land l) {
        int[] cnt = {l.explorers, l.towns, l.forts}; int[][] hurt = new int[3][];
        l.trimHurt();
        for (int i = 0; i < 3; i++) { hurt[i] = new int[cnt[i]]; int j = 0; for (int w : l.hurt.get(i)) if (j < cnt[i]) hurt[i][j++] = w; }
        return hurt;
    }
    /** 예보: 이 땅은 건설 차례지만 약탈·반격 뒤 침략자가 남지 않아 건설이 없을 것 */
    boolean buildFizzles(Land l) {
        if (game.ravageDone || !game.beforeInvaders() || !game.grows(l) || l.invaders() == 0) return false;
        int[] a = afterRavage(l); return a[0] + a[1] + a[2] == 0;
    }
    /** 땅에 따라 달라지는 효과를 그 땅의 숫자로 바꾼 글 (미리보기·추천용) */
    List<String> forLand(List<String> effects, Spirit s, Land l) {
        if (game.twice(l) > 1) { List<String> two = new ArrayList<>(); for (String e : effects) two.add(game.boost(e, l)); effects = two; }
        boolean any = false; for (String e : effects) any |= e.contains("damage_per_presence:");
        if (!any || s == null) return effects;
        List<String> out = new ArrayList<>();
        for (String e : effects) {
            List<String> ops = new ArrayList<>();
            for (String op : e.split(";")) ops.add(op.startsWith("damage_per_presence:") ? "damage:" + l.presence[s.idx] * Integer.parseInt(op.substring(20)) : op);
            out.add(String.join(";", ops));
        }
        return out;
    }
    /** 규칙 24~25: 혼란을 n 얻으면 "남는 웃음"으로 달아날 침식Ⅰ 수 (미리보기용. 판에 남은 수는 따지지 않음) */
    private int chased(int n) {
        if (!game.ver.newSpecials || game.ver.smileShrinks || n <= 0) return 0;
        int cards = (game.fear + n) / game.fearCap, per = 0; if (game.route == null) cards = Math.min(cards, game.terrorDeck.size());
        for (Spirit s : game.spirits) if (game.special(s, "fog")) per += Game.SMILE_CHASE;
        return cards * per;
    }
}
