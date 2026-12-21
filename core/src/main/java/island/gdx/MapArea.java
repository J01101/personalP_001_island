package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Container;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/** 지도 칸: 육각 지도 (땅을 누르면 땅 정보 창). */
class MapArea extends Table {
    final MapView map;
    private final Label title;
    private final boolean compact;
    private final Label banner;
    private final Table bannerBox;
    /** 지금 단계 띠 (왼쪽 위). "" 이면 숨김 */
    void setBanner(String text) {
        boolean show = text != null && !text.isEmpty();
        if (show && !text.contentEquals(banner.getText())) {
            bannerBox.clearActions(); bannerBox.getColor().a = 0;
            bannerBox.addAction(com.badlogic.gdx.scenes.scene2d.actions.Actions.sequence(
                    com.badlogic.gdx.scenes.scene2d.actions.Actions.fadeIn(0.2f),
                    com.badlogic.gdx.scenes.scene2d.actions.Actions.scaleTo(1, 1)));
        }
        banner.setText(show ? text : "");
        bannerBox.setVisible(show);
    }

    MapArea(Theme theme, ShapeRenderer sr, final IslandApp app, Ui.Layout lay) {
        compact = lay.compact;
        map = new MapView(theme, sr);
        title = new Label("", theme.skin, "big");
        title.setVisible(false);
        title.setAlignment(Align.center);
        title.setTouchable(Touchable.disabled);
        Stack st = new Stack();
        st.add(map); st.add(title);
        Table bl = new Table(); bl.top().left(); bl.setTouchable(Touchable.disabled);
        banner = new Label("", theme.skin, "default"); banner.setColor(Color.BLACK);
        bannerBox = new Table(); bannerBox.setBackground(theme.tint(new Color(1f, 0.85f, 0.29f, 0.92f)));
        bannerBox.add(banner).pad(3, 10, 3, 10);
        bannerBox.setVisible(false);
        bl.add(bannerBox).pad(6, 6, 0, 0).left();
        st.add(bl);
        st.add(legendLayer(theme));
        add(st).grow().minHeight(0).minWidth(0).row();
        map.setListener(new MapView.Listener() {
            @Override public void landTapped(int id) { app.pickLand(id); }
            @Override public void landInfo(Snapshot.LandView land) { if (land != null) app.showLand(land); }
        });
    }

    // ---------------------------------------------------------------- 오른쪽 위 아이콘 설명
    private static final String[][] LEGEND = {
        {"piece_explorer", "침식Ⅰ", "체력 1"},
        {"piece_town", "침식Ⅱ", "체력 2 · 파괴 혼란 +1"},
        {"piece_fort", "침식Ⅲ", "체력 3 · 파괴 혼란 +2"},
        {"piece_native", "주민", "체력 2 · 침식과 싸움"},
        {"piece_blight", "얼룩", "망가진 땅"},
        {"presence_0", "꿈조각", "수호자의 꿈조각 (색 = 수호자)"},
        {"token_beast", "병정", "습격 피해 2 · 침식Ⅰ 1 쫓아냄"},
        {"token_wilds", "미로", "등장 1번 막음"},
        {"token_disease", "다과회", "강화 1번 막음"},
        {"token_strife", "말다툼", "공격 때 침식 1개 빠짐"},
        {"token_defend", "방어", "공격 피해 줄임"},
    };
    private Table legendPanel;

    private Table legendLayer(final Theme theme) {
        Table layer = new Table();
        layer.top().right();
        final com.badlogic.gdx.scenes.scene2d.ui.TextButton btn = Ui.button(theme, "아이콘 설명", "choice", new Runnable() { public void run() {
            legendPanel.setVisible(!legendPanel.isVisible()); } });
        btn.getColor().a = 0.92f;
        layer.add(btn).height(30).width(110).pad(6, 0, 0, 6).right().row();
        legendPanel = new Table();
        legendPanel.setBackground(theme.tint(new Color(0.07f, 0.09f, 0.12f, 0.93f)));
        legendPanel.pad(6, 8, 6, 8);
        int col = 0;
        for (String[] e : LEGEND) {
            com.badlogic.gdx.graphics.g2d.TextureRegion r = theme.image(e[0]);
            if (r != null) legendPanel.add(new com.badlogic.gdx.scenes.scene2d.ui.Image(r)).size(20).padRight(6);
            else legendPanel.add().size(20);
            if (compact) { // 짧은 화면: 이름만 3열
                legendPanel.add(Ui.label(theme, e[1], "small", null)).left().padRight(10);
                if (++col % 3 == 0) legendPanel.row();
            } else {
                legendPanel.add(Ui.label(theme, e[1], "small", null)).left().padRight(8);
                legendPanel.add(Ui.label(theme, e[2], "small", Theme.TEXT_DIM)).left().row();
            }
        }
        if (compact) legendPanel.row();
        final int span = compact ? 6 : 3;
        Table badges = new Table();
        badges.add(Ui.chip(theme, "공격", Theme.RAVAGE, Color.WHITE)).padRight(4);
        badges.add(Ui.chip(theme, "강화", Theme.BUILD, Color.BLACK)).padRight(8);
        badges.add(Ui.label(theme, "이번 라운드 대상 땅", "small", Theme.TEXT_DIM));
        legendPanel.add(badges).colspan(span).left().padTop(4).row();
        legendPanel.add(Ui.label(theme, compact ? "땅을 누르고 있거나 크게 확대하면 이름 표시" : "땅에 마우스를 올리거나 누르고 있으면, 또는 크게 확대하면 이름 표시", "small", Theme.TEXT_DIM)).colspan(span).left().padTop(2);
        legendPanel.setTouchable(Touchable.enabled);
        legendPanel.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent ev, float x, float y) { legendPanel.setVisible(false); }
        });
        legendPanel.setVisible(false);
        layer.add(legendPanel).right().pad(4, 0, 0, 6);
        layer.setTouchable(Touchable.childrenOnly);
        return layer;
    }

    void setTitleVisible(boolean v) { if (!v) { title.clearActions(); title.setVisible(false); } }
    /** 판 시작 때 지역 이름을 잠깐 띄웠다가 사라지게 */
    void flashTitle(String text) {
        title.setText(text);
        title.clearActions(); title.getColor().a = 0; title.setVisible(true);
        title.addAction(com.badlogic.gdx.scenes.scene2d.actions.Actions.sequence(
                com.badlogic.gdx.scenes.scene2d.actions.Actions.fadeIn(0.4f),
                com.badlogic.gdx.scenes.scene2d.actions.Actions.delay(1.8f),
                com.badlogic.gdx.scenes.scene2d.actions.Actions.fadeOut(0.6f),
                com.badlogic.gdx.scenes.scene2d.actions.Actions.visible(false)));
    }
}
