package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * 능력 대상 땅을 눌렀을 때 바로 쓰지 않고, 그 땅에 쓰면 일어날 일을 먼저 보여 주는 작은 창.
 * "여기에 쓰기" 로 확정, 창 바깥이나 "다른 땅" 으로 취소.
 */
class PreviewBox extends Table {
    private final Theme theme;
    private final Table win = new Table(), body = new Table();
    private final Label title;
    private Runnable onOk, onCancel;

    private Label sub; private com.badlogic.gdx.scenes.scene2d.ui.TextButton okBtn;
    PreviewBox(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { if (e.getTarget() == PreviewBox.this) cancel(); }
        });
        win.setBackground(theme.tint(new Color(0.10f, 0.13f, 0.19f, 0.97f)));
        win.setTouchable(Touchable.enabled);
        win.pad(10, 12, 10, 12);
        title = new Label("", theme.skin, "default");
        title.setColor(Theme.HIGHLIGHT);
        title.setWrap(true);
        win.add(title).width(W).left().row();
        sub = Ui.label(theme, "이 땅에 쓰면", "dim", null);
        win.add(sub).left().padTop(4).row();
        body.left().top();
        win.add(body).width(W).left().padTop(2).row();
        Table btns = new Table();
        btns.add(Ui.button(theme, "다른 땅", "choice", new Runnable() { public void run() { cancel(); } })).width(150).height(42).padRight(8);
        okBtn = Ui.button(theme, "여기에 쓰기", "recommended", new Runnable() { public void run() { ok(); } });
        btns.add(okBtn).width(200).height(42);
        win.add(btns).right().padTop(10);
        add(win).width(W + 24).expand().bottom().padBottom(250);
        setVisible(false);
    }

    static final float W = Ui.VW - 64;

    /** text: " · " 로 나뉜 결과 목록 */
    void show(String head, String text, Runnable ok, Runnable cancel) {
        onOk = ok; onCancel = cancel;
        title.setText(head);
        boolean place = head.startsWith("존재 놓기"), spread = head.startsWith("황폐 번짐");
        sub.setText(place ? "이 땅에 놓으면" : spread ? "여기로 번지면" : "이 땅에 쓰면");
        okBtn.setText(place ? "여기에 놓기" : spread ? "여기로" : "여기에 쓰기");
        body.clear();
        for (String part : text.split(" · ")) {
            String t = part.trim();
            Color c = t.contains("파괴") || t.contains("막음") ? Color.valueOf("2f6b3a") : t.startsWith("공포") ? Ui.dark(Theme.FEAR, 0.6f)
                    : t.contains("황폐 생김") || t.contains("그대로 일어남") ? Ui.dark(Theme.RAVAGE, 0.6f) : Color.valueOf("33415a");
            Table chip = new Table(); chip.setBackground(theme.tint(c));
            chip.add(Ui.wrap(theme, t, "small", Color.WHITE)).width(W - 12).pad(3, 6, 3, 6);
            body.add(chip).width(W).left().padTop(3).row();
        }
        setVisible(true);
        toFront();
    }

    private void ok() { setVisible(false); Runnable r = onOk; onOk = onCancel = null; if (r != null) r.run(); }
    void cancel() { if (!isVisible()) return; setVisible(false); Runnable r = onCancel; onOk = onCancel = null; if (r != null) r.run(); }
    void hideSilently() { setVisible(false); onOk = onCancel = null; }
}
