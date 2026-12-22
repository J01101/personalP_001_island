package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * 지도 위에 떠 있는 작은 말풍선 (추천 이유, 침략 안내바 설명).
 * 아래쪽 질문 창 바로 위에 한두 줄로 뜨고, 누르면 닫힌다. 질문이 바뀌면 IslandApp 이 닫는다.
 */
class HintBubble extends Table {
    private final Label title, text;
    private final Table box = new Table();

    HintBubble(Theme theme) {
        setFillParent(true);
        bottom().padBottom(110);
        setTouchable(Touchable.childrenOnly);
        box.setBackground(theme.box(new Color(0.165f, 0.082f, 0.094f, 0.97f), Theme.HIGHLIGHT, 10));
        box.setTouchable(Touchable.enabled);
        title = Ui.label(theme, "", "small", Theme.HIGHLIGHT);
        text = Ui.wrap(theme, "", "small", Theme.TEXT);
        box.add(title).left().row();
        box.add(text).width(Ui.VW - 80).left();
        box.pad(6, 10, 6, 10);
        box.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { hide(); } });
        add(box);
        setVisible(false);
    }

    /** head 가 null 이면 제목 줄 없이 한 줄만 */
    /** 아래쪽 질문 창 바로 위에 뜬다 (bottomPad = 질문 창 높이). 위쪽 땅을 가리지 않게. */
    void show(String body, String head, float bottomPad) {
        padBottom(bottomPad + 6);
        title.setText(head == null ? "" : head);
        getCell(box);
        box.getCell(title).height(head == null ? 0 : title.getPrefHeight());
        title.setVisible(head != null);
        text.setText(body);
        box.invalidateHierarchy();
        setVisible(true);
        toFront();
    }

    void hide() { setVisible(false); }
}
