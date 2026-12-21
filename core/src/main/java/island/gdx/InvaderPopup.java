package island.gdx;

import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/** 침략자 단계 결과 창: 몇 초간 게임 화면 위에 떴다가 사라진다 (누르면 바로 닫힘). */
class InvaderPopup extends Table {
    private final Theme theme;
    private final Table body = new Table();
    private final Bar bar;
    private float timer, time;

    InvaderPopup(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { setVisible(false); } });
        Table win = new Table();
        win.setBackground(theme.tint(new Color(0.08f, 0.05f, 0.12f, 0.97f)));
        win.pad(12);
        win.add(Ui.label(theme, "앨리스의 차례", "big", Theme.ENEMY.cpy().lerp(Color.WHITE, 0.45f))).left().row();
        body.top().left();
        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false);
        win.add(sc).width(Ui.VW - 48).maxHeight(Ui.VH * 0.55f).padTop(6).row();
        bar = new Bar(theme, Theme.RAVAGE);
        win.add(bar).growX().height(8).padTop(8).row();
        win.add(Ui.label(theme, "누르면 닫힙니다", "dim", null)).right().padTop(4);
        add(win).width(Ui.VW - 24).top().padTop(90);
        top();
        setVisible(false);
    }

    void show(List<String> lines) {
        body.clear();
        for (String raw : lines) {
            String t = raw.trim();
            int indent = raw.length() - raw.replaceAll("^\\s+", "").length();
            Color c = null; String head = null;
            if (t.startsWith("-- 등장")) { c = Theme.EXPLORE; head = t.substring(3); }
            else if (t.startsWith("-- 강화")) { c = Theme.BUILD; head = t.substring(3); }
            else if (t.startsWith("-- 공격")) { c = Theme.RAVAGE; head = t.substring(3); }
            else if (t.startsWith("== ")) { c = Theme.EVENT; head = t.replace("==", "").trim(); }
            else if (t.startsWith("혼란 카드")) { c = Theme.FEAR; head = t; }
            if (head != null) {
                body.add(Ui.chip(theme, head, Ui.dark(c, 0.55f), Color.WHITE)).left().padTop(body.getChildren().size > 0 ? 8 : 2).row();
            } else {
                boolean sub = indent >= 4;
                Label l = Ui.wrap(theme, t, sub ? "dim" : "small", sub ? null : (t.startsWith("**") ? Theme.HIGHLIGHT : Theme.TEXT));
                body.add(l).width(Ui.VW - 60 - (sub ? 14 : 0)).left().padLeft(sub ? 14 : 0).padTop(2).row();
            }
        }
        time = Math.max(4f, Math.min(9f, 3f + lines.size() * 0.25f));
        timer = 0;
        bar.set(time, time);
        setVisible(true);
        toFront();
    }

    /** 매 프레임: 시간이 다 되면 닫는다. */
    void tick(float dt) {
        if (!isVisible()) return;
        timer += dt;
        bar.set(Math.max(0, time - timer), time);
        if (timer >= time) setVisible(false);
    }
}
