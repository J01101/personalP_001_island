package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/** 되돌릴 수 없는 일을 하기 전에 한 번 묻는 창. 취소나 창 바깥을 누르면 아무 일도 없다. */
final class Confirm extends Table {
    private static final float W = Ui.VW - 90;

    private Confirm(Theme theme, String title, String text, String ok, final Runnable act) {
        setFillParent(true); setTouchable(Touchable.enabled);
        setBackground(theme.tint(new Color(0, 0, 0, 0.7f)));
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (e.getTarget() == Confirm.this) remove(); } });
        Table win = new Table(); win.setTouchable(Touchable.enabled);
        win.setBackground(theme.box(Theme.POPUP, Theme.GOLD, 14)); win.pad(20);
        win.add(Ui.label(theme, title, "headBig", null)).left().row();
        win.add(Ui.wrap(theme, text, "default", null)).width(W - 40).left().padTop(10).padBottom(20).row();
        Table b = new Table(); b.defaults().growX().uniformX().height(60);
        b.add(Ui.button(theme, "취소", "choice", new Runnable() { public void run() { remove(); } })).padRight(8);
        b.add(Ui.button(theme, ok, "recommended", new Runnable() { public void run() { remove(); act.run(); } }));
        win.add(b).growX();
        add(win).width(W);
    }

    static void ask(Stage stage, Theme theme, String title, String text, String ok, Runnable act) { stage.addActor(new Confirm(theme, title, text, ok, act)); }

    /** 떠 있는 확인 창을 닫는다. 없으면 false */
    static boolean dismiss(Stage stage) {
        for (Actor a : stage.getActors()) if (a instanceof Confirm) return a.remove();
        return false;
    }

    static void giveUpCampaign(Stage stage, Theme theme, Runnable act) {
        ask(stage, theme, "캠페인 포기", "되찾은 지역과 강화가 모두 사라지고 되돌릴 수 없어요. 정말 포기할까요?", "포기", act);
    }
}
