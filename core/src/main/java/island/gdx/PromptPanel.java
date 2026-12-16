package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.utils.Align;

import island.engine.Io;

/**
 * 가운데 질문 칸: 진행 메시지 / 질문 / 선택지 버튼 / 추천 이유.
 * 높이는 고정이라 선택지 수가 바뀌어도 지도가 흔들리지 않는다.
 */
class PromptPanel extends Table {
    private final Theme theme; private final IslandApp app; private final Ui.Layout lay;
    private final Label recent, prompt, hint;
    private final ScrollPane recentScroll, optionScroll;
    private final Cell<ScrollPane> recentCell;
    private final Cell<Stack> optionCell;
    /** 선택지가 넘칠 때 아래/위에 더 있다는 표시 */
    private final Label moreDown, moreUp;
    private final Table options = new Table();
    private final List<TextButton> buttons = new ArrayList<>();
    private GdxIo.Request req;

    PromptPanel(Theme theme, IslandApp app, Ui.Layout lay) {
        this.theme = theme; this.app = app; this.lay = lay;
        setBackground(theme.tint(Theme.PANEL));
        pad(4, 8, 4, 8).top();
        recent = Ui.wrap(theme, "", "small", Theme.TEXT_DIM);
        recentScroll = new ScrollPane(recent, theme.skin);
        recentScroll.setFadeScrollBars(false);
        recentCell = add(recentScroll).width(Ui.CW).height(lay.recentH);
        recentCell.row();
        prompt = Ui.wrap(theme, "", "default", Theme.HIGHLIGHT);
        add(prompt).width(Ui.CW).padTop(4).row();
        options.top();
        optionScroll = new ScrollPane(options, theme.skin, "bar");
        optionScroll.setFadeScrollBars(false);
        optionScroll.setScrollingDisabled(true, false);
        moreDown = more("▼ 아래에 선택지가 더 있어요 (끌어서 보기)");
        moreUp = more("▲ 위에 선택지가 더 있어요");
        Table marks = new Table(); marks.setTouchable(Touchable.disabled);
        marks.add(moreUp).top().expandY().growX().padRight(14).row();
        marks.add(moreDown).bottom().expandY().growX().padRight(14);
        Stack st = new Stack(); st.add(optionScroll); st.add(marks);
        optionCell = add(st).width(Ui.CW).height(0).expandY().fillY().padTop(4);
        optionCell.row();
        hint = Ui.wrap(theme, "", "small", Theme.HIGHLIGHT);
        add(hint).width(Ui.CW).row();
    }

    private Label more(String text) {
        Label.LabelStyle st = new Label.LabelStyle(theme.small, Theme.BG);
        st.background = theme.tint(new com.badlogic.gdx.graphics.Color(1f, 0.85f, 0.29f, 0.92f));
        Label l = new Label(text, st);
        l.setAlignment(Align.center);
        return l;
    }

    @Override public void act(float delta) {
        super.act(delta);
        boolean over = optionScroll.isScrollY() && optionScroll.getMaxY() > 2;
        moreDown.setVisible(over && optionScroll.getVisualScrollY() < optionScroll.getMaxY() - 2);
        moreUp.setVisible(over && optionScroll.getVisualScrollY() > 2);
    }

    /** 선택지 글. 땅 고르기는 지도에 다 보이므로 땅 이름만. */
    static String optionText(Io.Ask a, int i) {
        if (Io.KIND_LAND.equals(a.kind) && a.names != null && i < a.names.size())
            return a.names.get(i) + (a.previews != null && i < a.previews.size() ? "\n    " + a.previews.get(i) : "");
        return Ui.noAdj(a.labels.get(i));
    }

    void show(final GdxIo.Request r) {
        req = r;
        recent.setText(r.recent);
        recent.setColor(r.pause ? Theme.TEXT : Theme.TEXT_DIM);
        // 읽기 멈춤이면 진행 글이 칸을 다 쓰고, 아니면 선택지가 남는 칸을 다 쓴다 (진행 글이 없으면 그 칸도 접음)
        boolean direct = !r.pause && (Io.KIND_LAND.equals(r.ask.kind) && r.ask.keys != null || Io.KIND_ORDER.equals(r.ask.kind) && r.ask.cards != null
                || Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null);
        if (r.pause) { recentCell.height(0).expandY().fillY(); optionCell.height(44).expand(0, 0); }
        else if (direct) {
            // 지도·카드에서 직접 고르는 질문: 선택지 목록 대신 짧은 안내(+건너뛰기)만, 남는 칸은 진행 글에
            float oh = (r.ask.skipLabel != null ? 52 : 0) + 60;
            if (r.recent.isEmpty()) { recentCell.height(0).expand(0, 0); optionCell.height(0).expandY().fillY(); }
            else { recentCell.height(lay.recentH).expandY().fillY(); optionCell.height(oh).expand(0, 0); }
        } else { recentCell.height(r.recent.isEmpty() ? 0 : lay.recentH).expand(0, 0); optionCell.height(0).expandY().fillY(); }
        recentScroll.setVisible(r.pause || !r.recent.isEmpty()); // 높이 0 칸에 스크롤 막대만 남지 않게
        invalidateHierarchy(); layout();
        recentScroll.layout(); recentScroll.setScrollPercentY(r.pause ? 0 : 1); recentScroll.updateVisualScroll();
        prompt.setText(r.ask.prompt);
        hint.setText("");
        options.clear(); buttons.clear();
        if (r.ask.skipLabel != null) addOption(-1, "0) " + r.ask.skipLabel, "skip");
        if (Io.KIND_PICK.equals(r.ask.kind) && r.ask.cards != null) {
            options.add(Ui.button(theme, "카드 보기 창 다시 열기", "choice", new Runnable() { public void run() { app.openPick(); } })).growX().padBottom(4).row();
        } else if (Io.KIND_CARD.equals(r.ask.kind)) {
            // 카드는 아래 부채꼴 손패에서 고른다. 목록에는 '그만 고르기'만 남긴다.
            options.add(guide("손패에서 밝은 카드를 누르세요 (" + r.ask.labels.size() + "장 가능)")).growX().row();
        } else if (direct && Io.KIND_ORDER.equals(r.ask.kind)) {
            options.add(guide("아래에서 해결할 능력을 누르세요 (" + r.ask.cards.size() + "개 남음)")).growX().row();
        } else if (direct && Io.KIND_LAND.equals(r.ask.kind)) {
            options.add(guide("지도에서 깜빡이는 땅을 누르세요 (" + r.ask.keys.size() + "곳)")).growX().row();
        } else {
            if (Io.KIND_TRACK.equals(r.ask.kind) && !lay.compact)
                options.add(guide("아래 트랙의 깜빡이는 칸을 눌러도 됩니다")).growX().padBottom(4).row();
            for (int i = 0; i < r.ask.labels.size(); i++)
                addOption(i, (r.pause ? "" : r.ask.key(i) + ") ") + optionText(r.ask, i), "choice");
        }
        optionScroll.layout(); optionScroll.setScrollPercentY(0);
    }

    /** 직접 고르기 안내 한 줄 (밝은 글자, 테두리 칸) */
    private Table guide(String text) {
        Table t = new Table();
        t.setBackground(theme.tint(new com.badlogic.gdx.graphics.Color(1f, 0.85f, 0.29f, 0.16f)));
        t.add(Ui.wrap(theme, text, "default", Theme.HIGHLIGHT)).growX().pad(8, 10, 8, 10);
        return t;
    }

    private void addOption(final int idx, String text, String style) {
        TextButton b = Ui.button(theme, text, style, new Runnable() { public void run() {
            // 땅 고르기는 지도와 같은 길로 (능력 대상이면 미리보기 먼저)
            if (idx >= 0 && Io.KIND_LAND.equals(req.ask.kind) && req.ask.keys != null) app.pickLand(req.ask.keys.get(idx));
            else app.answer(req, idx);
        } });
        b.getLabel().setWrap(true);
        b.getLabel().setAlignment(Align.left);
        b.getLabelCell().growX().pad(5, 8, 5, 8);
        options.add(b).growX().padBottom(4).row();
        buttons.add(b);
    }

    /** 게임이 계산 중일 때 버튼을 잠근다 */
    void disable() { for (TextButton b : buttons) b.setDisabled(true); }

    /** 추천 표시: b = 추천 선택지(건너뛰기 -1) */
    void showHint(int b, String text) {
        GdxIo.Request r = req;
        if (r == null) return;
        int btn = Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_PICK.equals(r.ask.kind) || Io.KIND_ORDER.equals(r.ask.kind)
                || Io.KIND_LAND.equals(r.ask.kind) && r.ask.keys != null ? (b == -1 ? 0 : -1) : (r.ask.skipLabel != null ? b + 1 : b);
        if (btn >= 0 && btn < buttons.size()) {
            TextButton tb = buttons.get(btn);
            tb.setStyle(theme.skin.get("recommended", TextButton.TextButtonStyle.class));
            optionScroll.scrollTo(tb.getX(), tb.getY(), tb.getWidth(), tb.getHeight());
        }
        hint.setText(text);
    }
}
