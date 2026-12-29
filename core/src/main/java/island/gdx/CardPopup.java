package island.gdx;

import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Guide;
import island.engine.Snapshot;

/** 카드 크게 보기 창. 손패 카드를 눌렀을 때, 추천 카드를 보여 줄 때, 카드 고르기 창에서 쓴다. 카드 아래에 그 카드에 나온 용어의 뜻을 붙인다. */
class CardPopup extends Table {
    private final Theme theme;
    private final Table slot = new Table(), noteBox = new Table(), terms = new Table();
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
        noteBox.setBackground(theme.paper.sheet(Paper.YELLOW, 6));
        noteBox.add(note).width(484).pad(8); theme.paper.ink(noteBox);
        add(noteBox).width(500).padBottom(8).row();
        add(slot).width(380).minHeight(460).row();
        terms.setBackground(theme.paper.sheet(Paper.SHEET, 3)); terms.pad(8, 12, 8, 12); terms.left();
        add(terms).width(500).padTop(10).row();
        Table pb = new Table();
        action = Ui.button(theme, "", "go", new Runnable() { public void run() { Runnable a = onAction; close(); if (a != null) a.run(); } });
        pb.add(action).width(230).height(64).padRight(8);
        pb.add(Ui.button(theme, "닫기", new Runnable() { public void run() { close(); } })).width(130).height(64);
        add(pb).padTop(14);
        center();
        setVisible(false);
    }

    /** actionLabel 이 null 이면 보기만 (버튼 없음). note 는 추천 이유 등 (null 가능). onClose 는 닫힐 때. */
    void open(Snapshot.CardView card, boolean highlight, String actionLabel, Runnable act, String noteText, Runnable closed) {
        slot.clear();
        // 손패와 같은 비율로 길게. 화면이 짧으면 용어 설명 세 줄이 들어갈 만큼 줄인다
        float screenH = getStage() == null ? Ui.VH : getStage().getHeight(); boolean noted = noteText != null || card.was != null;
        float h = Math.max(460, Math.min(380 * CardView.TALL, screenH - rest(noted) - TERM_H * 3));
        slot.add(new CardView(theme, card, 380, h, highlight, true, null, null)).size(380, h);
        fillTerms(card, screenH - h - rest(noted));
        String change = card.was == null ? "" : card.was.name + "에서 바뀜\n" + String.join(" · ", CardChange.diff(card.was, card));
        String t = noteText == null ? change : change.isEmpty() ? noteText : change + "\n" + noteText;
        noteBox.setVisible(!t.isEmpty());
        note.setText(t);
        action.setVisible(actionLabel != null);
        action.setText(actionLabel != null ? actionLabel : "");
        onAction = act; onClose = closed;
        setVisible(true);
        toFront();
    }

    private static final float TERM_H = 26;
    /** 카드와 용어 설명 말고 단추, 추천 이유, 여백이 쓰는 높이 */
    private static float rest(boolean note) { return 74 + 26 + 20 + (note ? 100 : 40); }
    /** 화면에 남는 높이만큼만. 넘치면 뒤쪽(덜 헷갈리는 말)부터 뺀다 */
    private void fillTerms(Snapshot.CardView card, float left) {
        terms.clearChildren();
        List<String[]> list = Guide.terms(card, sacredAt);
        int room = (int) (left / TERM_H), n = Math.min(list.size(), Math.max(0, room));
        for (int i = 0; i < n; i++) {
            Label name = Ui.label(theme, list.get(i)[0], "smallBold", Theme.HIGHLIGHT), mean = Ui.label(theme, list.get(i)[1], "small", null);
            mean.setEllipsis(true);
            terms.add(name).left().height(TERM_H).padRight(12);
            terms.add(mean).left().growX().minWidth(0).row();
        }
        theme.paper.ink(terms); terms.setVisible(n > 0);
    }
    /** 거점이 되는 꿈조각 수 (판 설정) */
    private int sacredAt = 3;
    void setSacredAt(int n) { sacredAt = n; }

    void close() {
        if (!isVisible()) return;
        setVisible(false);
        Runnable c = onClose; onAction = null; onClose = null;
        if (c != null) c.run();
    }
}
