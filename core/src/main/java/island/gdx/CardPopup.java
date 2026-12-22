package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Snapshot;

/** 카드 크게 보기 창. 손패 카드를 눌렀을 때, 추천 카드를 보여 줄 때, 카드 고르기 창에서 쓴다. */
class CardPopup extends Table {
    private final Theme theme;
    private final Table slot = new Table(), noteBox = new Table();
    private final Label note;
    private final TextButton action;
    private Runnable onAction, onClose;

    CardPopup(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.55f)));
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() { // 카드 바깥을 누르면 닫기
            @Override public void clicked(InputEvent e, float x, float y) { if (e.getTarget() == CardPopup.this) close(); }
        });
        note = Ui.wrap(theme, "", "small", Theme.HIGHLIGHT);
        noteBox.setBackground(theme.box(new Color(0.165f, 0.082f, 0.094f, 0.98f), Theme.HIGHLIGHT, 10));
        noteBox.add(note).width(484).pad(8);
        add(noteBox).width(500).padBottom(8).row();
        add(slot).width(380).minHeight(460).row();
        Table pb = new Table();
        action = Ui.button(theme, "", "primary", new Runnable() { public void run() { Runnable a = onAction; close(); if (a != null) a.run(); } });
        pb.add(action).width(230).height(60).padRight(8);
        pb.add(Ui.button(theme, "닫기", new Runnable() { public void run() { close(); } })).width(130).height(60);
        add(pb).padTop(14);
        center();
        setVisible(false);
    }

    /** actionLabel 이 null 이면 보기만 (버튼 없음). note 는 추천 이유 등 (null 가능). onClose 는 닫힐 때. */
    void open(Snapshot.CardView card, boolean highlight, String actionLabel, Runnable act, String noteText, Runnable closed) {
        slot.clear();
        slot.add(new CardView(theme, card, 380, 460, highlight, true, null, null)).grow();
        noteBox.setVisible(noteText != null);
        note.setText(noteText != null ? noteText : "");
        action.setVisible(actionLabel != null);
        action.setText(actionLabel != null ? actionLabel : "");
        onAction = act; onClose = closed;
        setVisible(true);
        toFront();
    }

    void close() {
        if (!isVisible()) return;
        setVisible(false);
        Runnable c = onClose; onAction = null; onClose = null;
        if (c != null) c.run();
    }
}
