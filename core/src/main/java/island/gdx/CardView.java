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
    /** 손패에서의 크기 */
    public static final float W = 128, H = 182;
    public final Snapshot.CardView card;

    public CardView(Theme theme, Snapshot.CardView card, boolean selectable, boolean dimmed, boolean detail) {
        this.card = card;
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
        name.setWrap(true); name.setAlignment(Align.center);
        inner.add(name).growX().padTop(detail ? 10 : 6).row();

        Label el = new Label(card.cost < 0 && card.elements.isEmpty() ? "선천 능력" : card.elements.replace(" ", "  "), theme.skin, "small");
        el.setColor(Theme.HIGHLIGHT); el.setWrap(true); el.setAlignment(Align.center);
        inner.add(el).growX().padTop(4).row();

        if (detail) {
            Label text = new Label(card.text, theme.skin, "default");
            text.setWrap(true); text.setAlignment(Align.topLeft);
            inner.add(text).growX().padTop(14).row();
            // describe() = "[속도] 이름 (비용, 원소) 범위.., 대상.. - 효과 / 강화"
            String rest = card.cost < 0 || card.desc == null ? "" : card.desc;
            int p = rest.indexOf(") ");
            if (p >= 0) rest = rest.substring(p + 2);
            Label more = new Label(rest.replace(" / ", "\n"), theme.skin, "small");
            more.setWrap(true); more.setAlignment(Align.topLeft); more.setColor(Color.valueOf("d0d6e0"));
            inner.add(more).growX().padTop(12).row();
            inner.add().expandY();
        } else {
            // 핵심 효과 요약: 부채꼴에서 가려지지 않는 왼쪽에, 한 줄에 하나
            if (card.brief != null && !card.brief.isEmpty()) {
                Label brief = new Label(card.brief, theme.skin, "small");
                brief.setAlignment(Align.topLeft);
                Table box = new Table(); box.setBackground(theme.tint(new Color(0, 0, 0, 0.35f)));
                box.add(brief).left().growX().pad(2, 5, 3, 4);
                inner.add(box).growX().padTop(6).row();
            }
            inner.add().expandY();
        }
        setBackground(theme.tint(selectable ? Theme.HIGHLIGHT : Color.valueOf("0d1118")));
        add(inner).grow().pad(selectable ? 4 : 2);
        if (dimmed) getColor().a = 0.55f;
    }
}
