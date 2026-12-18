package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 카드 한 장.
 *  - 간단히(손패 부채꼴): 비용, 속도, 이름, 원소, 핵심 효과 요약(한 줄에 하나)
 *  - 자세히(눌렀을 때 크게): 효과 전문, 범위·대상, 원소 강화까지
 */
public class CardView extends Table {
    /** 이번 턴에 낸 카드로 손패에 보이는 중 (눌러서 취소할 수 있음) */
    public boolean played;
    /** 손패에서의 크기 */
    public static final float W = 134, H = 196;
    public final Snapshot.CardView card;

    private final Theme theme;
    /** 왼쪽 아래 빨간 꼬리표 (예: "약탈 막기"). 부채꼴에서 왼쪽은 가려지지 않는다. */
    private String mark;
    private Color markColor = Theme.RAVAGE;
    public void mark(String m) { mark = m; }
    public void mark(String m, Color c) { mark = m; markColor = c; }
    @Override protected void drawChildren(com.badlogic.gdx.graphics.g2d.Batch batch, float parentAlpha) {
        super.drawChildren(batch, parentAlpha);
        if (mark == null) return;
        float ox = isTransform() ? 0 : getX(), oy = isTransform() ? 0 : getY(); // 회전된 카드면 이미 카드 좌표계
        com.badlogic.gdx.graphics.g2d.BitmapFont f = theme.tiny;
        com.badlogic.gdx.graphics.g2d.GlyphLayout gl = new com.badlogic.gdx.graphics.g2d.GlyphLayout(f, mark);
        float w = gl.width + 10, h = f.getCapHeight() + 8, x = ox + 2, y = oy + getHeight() - 3; // 카드 윗변 위로 살짝 튀어나오게 (카드 글은 가리지 않음)
        Color old = batch.getColor().cpy();
        batch.setColor(0, 0, 0, 0.6f * parentAlpha); batch.draw(theme.whiteRegion(), x - 1, y - 1, w + 2, h + 2);
        batch.setColor(markColor.r, markColor.g, markColor.b, parentAlpha); batch.draw(theme.whiteRegion(), x, y, w, h);
        batch.setColor(old);
        f.setColor(1, 1, 1, parentAlpha); f.draw(batch, mark, x + 5, y + h / 2 + f.getCapHeight() / 2); f.setColor(Color.WHITE);
    }

    public CardView(Theme theme, Snapshot.CardView card, boolean selectable, boolean dimmed, boolean detail) {
        this.card = card; this.theme = theme;
        TextureRegion img = theme.image(card.fast ? "card_fast" : "card_slow");
        Drawable bg = img != null ? new TextureRegionDrawable(img) : theme.tint(card.fast ? Theme.CARD_FAST : Theme.CARD_SLOW);
        Table inner = new Table();
        inner.setBackground(bg);
        inner.pad(detail ? 12 : 6).top().left();

        // 머리: 비용 원 + 속도
        Table head = new Table();
        Label cost = new Label(card.cost < 0 ? "선" : String.valueOf(card.cost), theme.skin, detail ? "big" : "default");
        cost.setAlignment(Align.center);
        Table costBg = new Table(); costBg.setBackground(theme.tint(Color.valueOf("12161f"))); costBg.add(cost).size(detail ? 40 : 28);
        head.add(costBg).left();
        Label speed = new Label(card.fast ? "빠름" : "느림", theme.skin, "small");
        speed.setColor(card.fast ? Color.valueOf("ffc9a8") : Color.valueOf("b8d6ff"));
        // 부채꼴에서는 오른쪽이 다음 카드에 가려지므로 속도를 비용 바로 옆(왼쪽)에 둔다
        head.add(speed).left().padLeft(6);
        head.add().expandX();
        inner.add(head).growX().row();

        Label name = new Label(card.name, theme.skin, detail ? "big" : "default");
        name.setAlignment(detail ? Align.center : Align.left);
        if (detail) name.setWrap(true);
        else { // 손패: 이름은 한 줄, 다음 카드에 안 가리는 왼쪽에. 넘치면 작은 글꼴, 그래도 넘치면 두 줄
            float vw = W * 0.78f - 14;
            if (new com.badlogic.gdx.graphics.g2d.GlyphLayout(theme.normal, card.name).width > vw) {
                name.setStyle(theme.skin.get("small", Label.LabelStyle.class));
                if (new com.badlogic.gdx.graphics.g2d.GlyphLayout(theme.small, card.name).width > vw) name.setWrap(true);
            }
        }
        if (detail) inner.add(name).growX().padTop(10).row();
        else { Table nr = new Table(); nr.add(name).width(W * 0.78f - 14).left(); nr.add().growX(); inner.add(nr).growX().padTop(4).row(); }

        String elText = card.cost < 0 && card.elements.isEmpty() ? "선천 능력" : card.elements.replace(" ", "  ");
        Label el = new Label(elText, theme.skin, detail ? "small" : "tiny");
        el.setColor(Theme.HIGHLIGHT); el.setWrap(true); el.setAlignment(detail ? Align.center : Align.left);
        if (detail) inner.add(el).growX().padTop(4).row();
        else { Table er = new Table(); er.add(el).width(W * 0.78f - 14).left(); er.add().growX(); inner.add(er).growX().padTop(1).row(); }

        // 범위 · 대상: 눈에 띄는 띠 (고를 수 있는 땅을 정하는 중요한 정보)
        if (card.range != null && !card.range.isEmpty()) {
            Label rg = new Label(detail ? card.range + "  ·  대상: " + card.targetLong : card.range.replace("범위 ", "범위") + " · " + card.target, theme.skin, detail ? "default" : "tiny");
            rg.setColor(Color.valueOf("cfe6ff")); rg.setWrap(true);
            Table rb = new Table(); rb.setBackground(theme.tint(new Color(0.12f, 0.3f, 0.55f, 0.85f)));
            if (detail) { rb.add(rg).growX().pad(4, 8, 4, 8); inner.add(rb).growX().padTop(10).row(); }
            else { rb.add(rg).width(W * 0.78f - 22).left().pad(1, 4, 2, 4); Table rr = new Table(); rr.add(rb).left(); rr.add().growX(); inner.add(rr).growX().padTop(3).row(); }
        }

        if (detail) {
            Label text = new Label(card.text, theme.skin, "default");
            text.setWrap(true); text.setAlignment(Align.topLeft);
            inner.add(text).growX().padTop(14).row();
            // 추가 조건 (원소 강화 등): 노란 상자로 따로
            if (card.conds != null && !card.conds.isEmpty()) {
                Table cb = new Table(); cb.setBackground(theme.tint(new Color(1f, 0.85f, 0.29f, 0.18f)));
                cb.add(Ui.label(theme, "조건이 맞으면", "small", Theme.HIGHLIGHT)).left().pad(4, 8, 0, 8).row();
                for (String c : card.conds) { Label cl = new Label("★ " + c, theme.skin, "small"); cl.setWrap(true); cl.setColor(Theme.HIGHLIGHT); cb.add(cl).growX().pad(2, 8, 4, 8).row(); }
                inner.add(cb).growX().padTop(12).row();
            }
            inner.add().expandY();
        } else {
            // 핵심 효과 요약: 부채꼴에서 가려지지 않는 왼쪽에, 한 줄에 하나
            if (card.brief != null && !card.brief.isEmpty()) {
                // 넘침 방지: 보이는 칸(너비·높이)에 맞춰 보통 → 작은 글꼴, 그래도 넘치면 줄을 줄이고 "…" (전문은 꾹 누르거나 탭)
                float bw = W * 0.78f - 14, bh = H - 124; // 부채꼴에서 다음 카드에 안 가리는 너비
                String full = card.brief;
                if (card.conds != null) for (String c : card.conds) full += "\n★" + c;
                String txt = full; String style = "small";
                if (!fits(theme.small, txt, bw, bh)) {
                    style = "tiny";
                    String[] ls = full.split("\n");
                    for (int keep = ls.length - 1; keep >= 1 && !fits(theme.tiny, txt, bw, bh); keep--) {
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < keep; i++) sb.append(ls[i]).append('\n');
                        txt = sb.append("…").toString();
                    }
                }
                Label brief = new Label(txt, theme.skin, style);
                brief.setWrap(true);
                brief.setAlignment(Align.topLeft);
                Table box = new Table(); box.setBackground(theme.tint(new Color(0, 0, 0, 0.35f)));
                box.add(brief).left().width(bw).pad(2, 5, 3, 4); box.add().growX();
                inner.add(box).growX().padTop(6).row();
            }
            inner.add().expandY();
        }
        setBackground(theme.tint(selectable ? Theme.HIGHLIGHT : Color.valueOf("0d1118")));
        add(inner).grow().pad(selectable ? 4 : 2);
        if (dimmed) getColor().a = 0.55f;
    }

    private static boolean fits(com.badlogic.gdx.graphics.g2d.BitmapFont f, String t, float w, float h) {
        com.badlogic.gdx.graphics.g2d.GlyphLayout g = new com.badlogic.gdx.graphics.g2d.GlyphLayout(f, t, Color.WHITE, w, Align.left, true);
        return g.height - f.getCapHeight() + f.getLineHeight() <= h; // 라벨 실제 높이 ≈ 줄 수 × 줄 높이
    }
}
