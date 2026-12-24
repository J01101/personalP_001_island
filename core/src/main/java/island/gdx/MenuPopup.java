package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/** 오른쪽 위 메뉴: 자주 안 쓰는 창들을 여는 목록과 판 그만두기. 바깥을 누르면 닫힌다. */
class MenuPopup extends Table {
    private final Theme theme;
    private final Table win = new Table();

    MenuPopup(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.55f)));
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (e.getTarget() == MenuPopup.this) setVisible(false); } });
        win.setBackground(theme.box(Theme.PANEL, Theme.GOLD, 14));
        win.setTouchable(Touchable.enabled);
        win.pad(10);
        top().right();
        add(win).padTop(66).padRight(10);
        setVisible(false);
    }

    /** 항목을 다시 채우기 전에 비운다 (판마다 항목이 달라서 열 때마다 채움) */
    void clearItems() { win.clearChildren(); }
    void item(String text, final Runnable r) {
        win.add(Ui.button(theme, text, "choice", new Runnable() { public void run() { setVisible(false); r.run(); } })).width(230).height(58).pad(4).row();
    }

    void open() { setVisible(true); toFront(); }
}
