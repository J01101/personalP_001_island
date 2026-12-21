package island.gdx;

import java.util.Random;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Container;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;

/**
 * 판이 끝났을 때의 승패 장면: 큰 제목이 튀어나오고, 별이 하나씩 켜지고, 점수가 올라가고,
 * 새 업적·해금이 나온다. 승리면 금빛 조각이 흩날리고, 패배면 잿빛 재가 내려앉는다.
 */
class ResultScreen extends Table {
    /** 아래 버튼 글 (캠페인이면 "지역 지도로") */
    String backLabel = "처음 화면으로";
    private final Theme theme;
    private final Table body = new Table();
    private final Particles particles = new Particles();
    private Label scoreLabel;
    private float shownScore, targetScore, time;
    private Runnable onDone;

    ResultScreen(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setTouchable(Touchable.enabled);
        setBackground(theme.tint(new Color(0.04f, 0.05f, 0.08f, 1f)));
        Stack st = new Stack();
        particles.setTouchable(Touchable.disabled);
        body.top();
        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false);
        sc.setFadeScrollBars(false);
        st.add(sc);
        st.add(particles);
        add(st).grow();
        setVisible(false);
    }

    static final float W = Ui.VW - 48;

    void show(Profile.Result r, Runnable done) {
        onDone = done; time = 0;
        body.clear();
        Color main = r.won ? Theme.HIGHLIGHT : Color.valueOf("ff6b5e");
        particles.start(r.won);

        // 제목: 작게 시작해 튀어나온다
        Label title = Ui.label(theme, r.won ? "승리!" : "패배", "big", main);
        title.setFontScale(2.2f);
        Container<Label> tc = new Container<>(title);
        tc.setTransform(true);
        tc.setOrigin(W / 2, 40);
        tc.setScale(0.2f);
        tc.getColor().a = 0;
        tc.addAction(Actions.parallel(Actions.fadeIn(0.35f), Actions.scaleTo(1, 1, 0.6f, Interpolation.swingOut)));
        body.add(tc).width(W).height(90).padTop(50).row();
        body.add(Ui.wrap(theme, r.reason, "default", Theme.TEXT)).width(W).padTop(6).row();
        ((Label) body.getCells().peek().getActor()).setAlignment(Align.center);

        // 별
        if (!r.tutorial) {
            Table stars = new Table();
            for (int i = 0; i < 3; i++) {
                boolean on = i < r.stars;
                Label s = Ui.label(theme, "★", "big", on ? Theme.HIGHLIGHT : Color.valueOf("3a4256"));
                s.setFontScale(2f);
                Container<Label> c = new Container<>(s); c.setTransform(true); c.setOrigin(28, 28);
                if (on) { c.setScale(0); c.addAction(Actions.sequence(Actions.delay(0.7f + i * 0.35f), Actions.scaleTo(1.3f, 1.3f, 0.18f), Actions.scaleTo(1, 1, 0.15f))); }
                stars.add(c).size(56).pad(4);
            }
            body.add(stars).padTop(14).row();
            Table rules = new Table();
            for (String[] sr : r.starRules) {
                boolean ok = sr[1].equals("1");
                rules.add(Ui.label(theme, ok ? "★" : "☆", "small", ok ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).top().padRight(6);
                rules.add(Ui.wrap(theme, sr[0], "small", ok ? Theme.TEXT : Theme.TEXT_DIM)).width(W - 40).left().row();
            }
            body.add(rules).width(W).padTop(6).row();
        }

        // 점수 (올라가는 숫자)
        Table sb = new Table(); sb.setBackground(theme.tint(Theme.PANEL)); sb.pad(10);
        sb.add(Ui.label(theme, "점수", "small", Theme.TEXT_DIM)).left();
        scoreLabel = Ui.label(theme, "0", "big", main);
        scoreLabel.setFontScale(1.4f);
        sb.add(scoreLabel).expandX().right().row();
        String bestLine = r.newBest ? "최고 점수 갱신!" : "최고 점수 " + r.bestScore;
        sb.add(Ui.label(theme, bestLine, "small", r.newBest ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).colspan(2).right().row();
        for (String b : r.breakdown) sb.add(Ui.label(theme, b, "dim", null)).colspan(2).left().padTop(2).row();
        body.add(sb).width(W).padTop(14).row();
        shownScore = 0; targetScore = r.score;

        // 판 기록
        { // 판 기록 숫자
            Table stats = new Table();
            stats.defaults().growX().uniformX().pad(2);
            String[][] st = {{"라운드", r.m.rounds + ""}, {"쓰러뜨림", r.m.invadersDestroyed + ""}, {"얼룩", r.m.blightAdded + ""}, {"혼란 카드", r.m.terrorCards + ""}};
            for (String[] x : st) {
                Table b = new Table(); b.setBackground(theme.tint(Theme.PANEL));
                b.add(Ui.label(theme, x[1], "default", null)).row(); b.add(Ui.label(theme, x[0], "dim", null));
                stats.add(b).minWidth(0);
            }
            body.add(stats).width(W).padTop(8).row();
        }

        // 새 업적 / 해금
        if (!r.newAchievements.isEmpty() || !r.unlocks.isEmpty()) {
            Table box = new Table(); box.setBackground(theme.tint(Color.valueOf("2a2442"))); box.pad(8);
            if (!r.newAchievements.isEmpty()) {
                box.add(Ui.label(theme, "새 업적", "default", Theme.FEAR.cpy().lerp(Color.WHITE, 0.3f))).left().row();
                for (String a : r.newAchievements) box.add(Ui.chip(theme, a, Ui.dark(Theme.FEAR, 0.55f), Color.WHITE)).left().padTop(3).row();
            }
            if (!r.unlocks.isEmpty()) {
                box.add(Ui.label(theme, "새로 열림", "default", Theme.HIGHLIGHT)).left().padTop(r.newAchievements.isEmpty() ? 0 : 8).row();
                for (String u : r.unlocks) box.add(Ui.chip(theme, u, Ui.dark(Theme.HIGHLIGHT, 0.45f), Color.WHITE)).left().padTop(3).row();
            }
            box.getColor().a = 0;
            box.addAction(Actions.sequence(Actions.delay(1.8f), Actions.fadeIn(0.4f)));
            body.add(box).width(W).padTop(12).row();
        }

        body.add(Ui.button(theme, backLabel, "recommended", new Runnable() { public void run() { finish(); } })).width(260).height(54).padTop(18).padBottom(30).row();
        setVisible(true);
        toFront();
    }

    private void finish() {
        setVisible(false);
        Runnable r = onDone; onDone = null;
        if (r != null) r.run();
    }

    @Override public void act(float delta) {
        super.act(delta);
        if (!isVisible()) return;
        time += delta;
        if (scoreLabel != null && shownScore != targetScore && time > 0.6f) {
            float step = Math.max(1, Math.abs(targetScore) * delta * 1.2f);
            shownScore = targetScore > shownScore ? Math.min(targetScore, shownScore + step) : Math.max(targetScore, shownScore - step);
            scoreLabel.setText(String.valueOf((int) shownScore));
        }
    }

    /** 흩날리는 조각 (승리: 금빛 색종이, 패배: 잿빛 재) */
    private final class Particles extends Actor {
        private final int N = 70;
        private final float[] x = new float[N], y = new float[N], vx = new float[N], vy = new float[N], rot = new float[N], size = new float[N];
        private final Color[] col = new Color[N];
        private boolean win;
        private final Random rnd = new Random();
        void start(boolean w) {
            win = w;
            for (int i = 0; i < N; i++) reset(i, true);
        }
        private void reset(int i, boolean anywhere) {
            float W0 = getWidth() > 0 ? getWidth() : Ui.VW, H0 = getHeight() > 0 ? getHeight() : Ui.VH;
            x[i] = rnd.nextFloat() * W0;
            y[i] = anywhere ? H0 + rnd.nextFloat() * H0 : H0 + 10;
            vx[i] = (rnd.nextFloat() - 0.5f) * (win ? 60 : 20);
            vy[i] = -(win ? 90 + rnd.nextFloat() * 120 : 25 + rnd.nextFloat() * 35);
            rot[i] = rnd.nextFloat() * 6.28f;
            size[i] = win ? 5 + rnd.nextFloat() * 6 : 2 + rnd.nextFloat() * 4;
            col[i] = win ? (rnd.nextBoolean() ? Theme.HIGHLIGHT : rnd.nextBoolean() ? Theme.BUILD : Color.WHITE)
                    : new Color(0.55f, 0.55f, 0.58f, 1);
        }
        @Override public void act(float dt) {
            super.act(dt);
            if (!ResultScreen.this.isVisible()) return;
            for (int i = 0; i < N; i++) {
                x[i] += vx[i] * dt; y[i] += vy[i] * dt; rot[i] += dt * (win ? 4 : 1);
                if (y[i] < -20) reset(i, false);
            }
        }
        @Override public void draw(Batch batch, float a) {
            for (int i = 0; i < N; i++) {
                float w = size[i] * (win ? Math.abs((float) Math.cos(rot[i])) + 0.2f : 1);
                batch.setColor(col[i].r, col[i].g, col[i].b, win ? 0.9f : 0.5f);
                batch.draw(theme.whiteRegion(), getX() + x[i], getY() + y[i], w, size[i]);
            }
            batch.setColor(Color.WHITE);
        }
    }
}
