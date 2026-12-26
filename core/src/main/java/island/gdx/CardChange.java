package island.gdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/** 카드가 바뀌는 모습 (강화, 대표 카드 바꾸기): 왼쪽에 지금 카드, 오른쪽에 바뀐 카드, 아래에 달라진 점만. */
final class CardChange extends Table {
    static final Color ADD = Color.valueOf("b4f0c8"), CUT = Color.valueOf("ffb4a8");
    private static final float ARROW = 34;

    /** w: 전체 폭, h: 카드 높이 */
    CardChange(Theme theme, Snapshot.CardView before, Snapshot.CardView after, float w, float h, boolean chosen) {
        float cw = (w - ARROW) / 2;
        CardView old = new CardView(theme, before, cw, h, false, false, null, null);
        old.shade(0.35f);
        add(old).size(cw, h);
        Label to = Ui.label(theme, "→", "headBig", Theme.HIGHLIGHT); to.setAlignment(Align.center);
        add(to).width(ARROW);
        add(new CardView(theme, after, cw, h, chosen, false, "바뀐 뒤", Theme.PRIMARY)).size(cw, h).row();
        add(lines(theme, before, after, w)).colspan(3).width(w).left().padTop(4);
    }

    /** 달라진 점 목록: 숫자가 바뀜 = 노랑, 생김 = 초록, 없어짐 = 분홍 */
    static Table lines(Theme theme, Snapshot.CardView before, Snapshot.CardView after, float w) {
        Table t = new Table(); t.left();
        for (String s : diff(before, after)) t.add(Ui.wrap(theme, s, "smallBold", s.startsWith(NEW) ? ADD : s.startsWith(GONE) ? CUT : Theme.HIGHLIGHT)).width(w).left().row();
        return t;
    }

    private static final String NEW = "생김: ", GONE = "빠짐: ";
    /** "피해 2 → 3" (숫자가 바뀜), "생김: 방어 +2", "빠짐: 혼란 1" */
    static List<String> diff(Snapshot.CardView a, Snapshot.CardView b) {
        List<String> out = new ArrayList<>();
        if (a.cost != b.cost) out.add("비용 " + a.cost + " → " + b.cost);
        if (a.fast != b.fast) out.add((a.fast ? "빠름" : "느림") + " → " + (b.fast ? "빠름" : "느림"));
        List<String> old = parts(a), now = parts(b), same = new ArrayList<>(old);
        same.retainAll(now); old.removeAll(same); now.removeAll(same);
        for (int i = 0; i < old.size(); i++) for (int k = 0; k < now.size(); k++) { // 숫자만 다른 줄은 한 줄로
            String x = old.get(i), y = now.get(k);
            if (!x.replaceAll("\\d+", "#").equals(y.replaceAll("\\d+", "#"))) continue;
            String[] p = x.split("(?<=\\D)(?=\\d+$)"), q = y.split("(?<=\\D)(?=\\d+$)");
            out.add(p.length == 2 && q.length == 2 && p[0].equals(q[0]) ? x + " → " + q[1] : x + " → " + y);
            old.remove(i--); now.remove(k); break;
        }
        for (String x : old) out.add(GONE + x);
        for (String y : now) out.add(NEW + y);
        if (!a.range.equals(b.range)) out.add(a.range + " → " + b.range);
        if (!a.targetLong.equals(b.targetLong)) out.add("대상 " + a.targetLong + " → " + b.targetLong);
        if (!a.elements.equals(b.elements)) out.add("원소 " + a.elements + " → " + b.elements);
        return out;
    }
    private static List<String> parts(Snapshot.CardView c) {
        List<String> l = new ArrayList<>(Arrays.asList((c.brief == null || c.brief.isEmpty() ? c.text : c.brief).split("\n")));
        if (c.conds != null) for (String s : c.conds) l.add("★ " + s);
        return l;
    }
}
