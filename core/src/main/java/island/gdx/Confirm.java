package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/** 되돌릴 수 없는 일을 하기 전이나 판을 시작할 때 한 번 묻는 창. 창 바깥을 누르면 아무 일도 없다. */
final class Confirm extends Table {
    private static final float W = Ui.VW - 90;

    private Confirm(Theme theme, String title, String text, String no, final Runnable noAct, String ok, final Runnable act) {
        setFillParent(true); setTouchable(Touchable.enabled);
        setBackground(theme.tint(new Color(0, 0, 0, 0.7f)));
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (e.getTarget() == Confirm.this) remove(); } });
        Table win = new Table(); win.setTouchable(Touchable.enabled);
        win.setBackground(theme.box(Theme.POPUP, Theme.GOLD, 14)); win.pad(20);
        win.add(Ui.label(theme, title, "headBig", null)).left().row();
        win.add(Ui.wrap(theme, text, "default", null)).width(W - 40).left().padTop(10).padBottom(20).row();
        Table b = new Table(); b.defaults().growX().uniformX().height(60);
        b.add(Ui.button(theme, no, "choice", new Runnable() { public void run() { remove(); if (noAct != null) noAct.run(); } })).padRight(8);
        b.add(Ui.button(theme, ok, "recommended", new Runnable() { public void run() { remove(); act.run(); } }));
        win.add(b).growX();
        add(win).width(W);
    }

    static void ask(Stage stage, Theme theme, String title, String text, String ok, Runnable act) { stage.addActor(new Confirm(theme, title, text, "취소", null, ok, act)); }

    /** 처음 하는 판을 시작할 때: 말풍선을 보며 할지. 창 바깥을 누르면 시작하지 않는다 */
    static void askLesson(Stage stage, Theme theme, Runnable plain, Runnable lesson) {
        stage.addActor(new Confirm(theme, "배우며 할까요?", "3라운드 동안 누를 곳을 말풍선으로 알려 줘요. 무엇을 고를지는 자유예요. 이 판만 연습 난이도예요.", "바로 하기", plain, "배우며 하기", lesson));
    }

    static boolean open(Stage stage) { for (Actor a : stage.getActors()) if (a instanceof Confirm) return true; return false; }
    /** 떠 있는 확인 창을 닫는다. 없으면 false */
    static boolean dismiss(Stage stage) {
        for (Actor a : stage.getActors()) if (a instanceof Confirm) return a.remove();
        return false;
    }

    static void giveUpRun(Stage stage, Theme theme, Runnable act) {
        ask(stage, theme, "회차 포기", "이번 회차의 카드와 성장이 모두 사라지고 되돌릴 수 없어요. 정말 포기할까요?", "포기", act);
    }
    static void giveUpCampaign(Stage stage, Theme theme, Runnable act) {
        ask(stage, theme, "캠페인 포기", "되찾은 지역과 강화가 모두 사라지고 되돌릴 수 없어요. 정말 포기할까요?", "포기", act);
    }
}
