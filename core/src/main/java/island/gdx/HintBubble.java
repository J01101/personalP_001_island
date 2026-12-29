package island.gdx;

import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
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
        box.setBackground(theme.paper.sheet(Paper.YELLOW, 3));
        box.setTouchable(Touchable.enabled);
        title = Ui.label(theme, "", "small", Theme.HIGHLIGHT);
        text = Ui.wrap(theme, "", "small", Theme.TEXT);
        box.add(title).left().row();
        box.add(text).width(Ui.VW - 80).left();
        box.pad(6, 10, 6, 10);
        box.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { hide(); } });
        theme.paper.ink(box);
        add(box);
        setVisible(false);
    }

    /** 아래쪽 질문 창 바로 위에 뜬다 (bottomPad = 질문 창 높이, 위쪽 땅을 가리지 않게). head 가 null 이면 제목 줄 없이 */
    void show(String body, String head, float bottomPad) {
        clearActions(); padBottom(bottomPad + 6);
        title.setText(head == null ? "" : head);
        box.getCell(title).height(head == null ? 0 : title.getPrefHeight());
        title.setVisible(head != null);
        text.setText(body);
        box.invalidateHierarchy();
        setVisible(true);
        toFront();
    }

    /** 잠깐만 떴다가 스스로 닫힌다 (띠의 칸을 눌러 본 안내) */
    void flash(String body, float seconds) { show(body, null, 0); addAction(Actions.delay(seconds, Actions.visible(false))); }

    void hide() { setVisible(false); }
}
