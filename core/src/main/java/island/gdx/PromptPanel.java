package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.ui.Cell;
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
    private final Cell<ScrollPane> recentCell, optionCell;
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
        optionScroll = new ScrollPane(options, theme.skin);
        optionScroll.setFadeScrollBars(false);
        optionScroll.setScrollingDisabled(true, false);
        optionCell = add(optionScroll).width(Ui.CW).height(0).expandY().fillY().padTop(4);
        optionCell.row();
        hint = Ui.wrap(theme, "", "small", Theme.HIGHLIGHT);
        add(hint).width(Ui.CW).row();
    }

    /** 선택지 글. 땅 고르기는 지도에 다 보이므로 땅 이름만. */
    static String optionText(Io.Ask a, int i) {
        if (Io.KIND_LAND.equals(a.kind) && a.names != null && i < a.names.size()) return a.names.get(i);
        return Ui.noAdj(a.labels.get(i));
    }

    void show(final GdxIo.Request r) {
        req = r;
        recent.setText(r.recent);
        recent.setColor(r.pause ? Theme.TEXT : Theme.TEXT_DIM);
        // 읽기 멈춤이면 진행 글이 칸을 다 쓰고, 아니면 선택지가 남는 칸을 다 쓴다 (진행 글이 없으면 그 칸도 접음)
        if (r.pause) { recentCell.height(0).expandY().fillY(); optionCell.height(44).expand(0, 0); }
        else { recentCell.height(r.recent.isEmpty() ? 0 : lay.recentH).expand(0, 0); optionCell.height(0).expandY().fillY(); }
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
            options.add(Ui.wrap(theme, "아래 손패에서 밝게 표시된 카드를 눌러 내세요. (" + r.ask.labels.size() + "장 낼 수 있음)", "dim", null)).growX().pad(6, 8, 6, 8).row();
        } else {
            for (int i = 0; i < r.ask.labels.size(); i++)
                addOption(i, (r.pause ? "" : r.ask.key(i) + ") ") + optionText(r.ask, i), "choice");
        }
        optionScroll.layout(); optionScroll.setScrollPercentY(0);
    }

    private void addOption(final int idx, String text, String style) {
        TextButton b = Ui.button(theme, text, style, new Runnable() { public void run() { app.answer(req, idx); } });
        b.getLabel().setWrap(true);
        b.getLabel().setAlignment(Align.left);
        b.getLabelCell().growX().pad(6, 8, 6, 8);
        options.add(b).growX().padBottom(4).row();
        buttons.add(b);
    }

    /** 게임이 계산 중일 때 버튼을 잠근다 */
    void disable() { for (TextButton b : buttons) b.setDisabled(true); }

    /** 추천 표시: b = 추천 선택지(건너뛰기 -1) */
    void showHint(int b, String text) {
        GdxIo.Request r = req;
        if (r == null) return;
        int btn = Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_PICK.equals(r.ask.kind) ? (b == -1 ? 0 : -1) : (r.ask.skipLabel != null ? b + 1 : b);
        if (btn >= 0 && btn < buttons.size()) {
            TextButton tb = buttons.get(btn);
            tb.setStyle(theme.skin.get("recommended", TextButton.TextButtonStyle.class));
            optionScroll.scrollTo(tb.getX(), tb.getY(), tb.getWidth(), tb.getHeight());
        }
        hint.setText(text);
    }
}
