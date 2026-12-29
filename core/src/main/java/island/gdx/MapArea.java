package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/** 지도 칸: 육각 지도 (땅을 누르면 땅 정보 창). */
class MapArea extends Table {
    final MapView map;
    /** 지도 위쪽에 위에서부터 쌓이는 알림들 (행동 띠, 지역 룰, 전환점, 위기, 연출 안내). 한 줄로 쌓아 서로 겹치지 않는다 */
    private final Table column = new Table();
    void below(Actor a) { column.add(a).padTop(6).row(); }
    private final Label title;
    private final boolean compact;
    MapArea(Theme theme, ShapeRenderer sr, final IslandApp app, Ui.Layout lay, TopBar bar) {
        compact = lay.compact;
        map = new MapView(theme, sr);
        title = new Label("", theme.skin, "big");
        title.setVisible(false);
        title.setAlignment(Align.center);
        title.setTouchable(Touchable.disabled);
        Stack st = new Stack();
        st.add(map); st.add(title);
        // 지도 위쪽: 앨리스의 다음 행동 띠, 그 아래 전환점 알림
        column.top(); column.setTouchable(Touchable.childrenOnly);
        column.add(bar.threat).width(Ui.VW - 56).height(92).pad(0, 30, 0, 26).left().row();
        column.add(bar.notes).growX().pad(0, 26, 0, 10).row();
        map.setInsets(14, compact ? 78 : 94); // 짧은 화면: 책 위쪽 장식은 책갈피 밑으로 들어가도 된다
        st.add(column);
        st.add(legendLayer(theme));
        add(st).grow().minHeight(0).minWidth(0).row();
        map.setListener(new MapView.Listener() {
            @Override public void landTapped(int id) { app.pickLand(id); }
            @Override public void landInfo(Snapshot.LandView land) { if (land != null) app.showLand(land); }
            @Override public void regionTapped(String id) { app.pickRegion(id); }
            @Override public void regionInfo(String id) { app.showRegion(id); }
        });
    }

    // ---------------------------------------------------------------- 아이콘 설명 (메뉴에서 엶)
    private static final String[][] LEGEND = {
        {"piece_explorer", "침식Ⅰ", "체력 %d"},
        {"piece_town", "침식Ⅱ", "체력 %d · 파괴 혼란 +1"},
        {"piece_fort", "침식Ⅲ", "체력 %d · 파괴 혼란 +2"},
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
    /** 메뉴 > 아이콘 설명 */
    void toggleLegend(Snapshot s) {
        for (int i = 0; i < foeText.length; i++) if (foeText[i] != null) foeText[i].setText(LEGEND[i][2].replace("%d", String.valueOf(s.foeHp[i])));
        legendPanel.setVisible(!legendPanel.isVisible());
    }
    /** 침식Ⅰ·Ⅱ·Ⅲ 설명 글 (LEGEND 앞의 셋). 체력이 지역마다 달라서 열 때 채운다 */
    private final Label[] foeText = new Label[3];

    private Table legendLayer(final Theme theme) {
        Table layer = new Table();
        layer.center();
        legendPanel = new Table();
        legendPanel.setBackground(theme.paper.page(4));
        legendPanel.pad(12, 14, 12, 14);
        int col = 0, at = 0;
        for (String[] e : LEGEND) {
            TextureRegion r = theme.image(e[0]);
            if (r != null) legendPanel.add(new Image(r)).size(20).padRight(6);
            else legendPanel.add().size(20);
            if (compact) { // 짧은 화면: 이름만 3열
                legendPanel.add(Ui.label(theme, e[1], "small", null)).left().padRight(10);
                if (++col % 3 == 0) legendPanel.row();
            } else {
                legendPanel.add(Ui.label(theme, e[1], "small", null)).left().padRight(8);
                Label what = Ui.label(theme, e[2], "small", Theme.TEXT_DIM); if (at < foeText.length) foeText[at] = what;
                legendPanel.add(what).left().row();
            }
            at++;
        }
        if (compact) legendPanel.row();
        final int span = compact ? 6 : 3;
        Table badges = new Table();
        badges.add(Ui.chip(theme, "공격", Theme.RAVAGE, Color.WHITE)).padRight(4);
        badges.add(Ui.chip(theme, "강화", Theme.BUILD, Color.BLACK)).padRight(8);
        badges.add(Ui.label(theme, "이번 라운드 대상 땅", "small", Theme.TEXT_DIM));
        legendPanel.add(badges).colspan(span).left().padTop(4).row();
        Table hit = new Table(); // 공격 숫자와 그림
        hit.add(Ui.chip(theme, "공격 5", Theme.RAVAGE, Color.WHITE)).padRight(6);
        hit.add(Ui.label(theme, "피해 5.", "small", Theme.TEXT_DIM)).padRight(8);
        for (String n : new String[]{"piece_blight", "presence_0"}) { TextureRegion r = theme.image(n); if (r != null) hit.add(new Image(r)).size(20).padRight(4); }
        hit.add(Ui.label(theme, "얼룩 생김, 꿈조각 잃음", "small", Theme.TEXT_DIM)).padLeft(2);
        legendPanel.add(hit).colspan(span).left().padTop(4).row();
        legendPanel.add(Ui.label(theme, "땅을 누르고 있거나 크게 확대하면 이름 표시", "small", Theme.TEXT_DIM)).colspan(span).left().padTop(2);
        theme.paper.ink(legendPanel);
        legendPanel.setTouchable(Touchable.enabled);
        legendPanel.addListener(new ClickListener() {
            @Override public void clicked(InputEvent ev, float x, float y) { legendPanel.setVisible(false); }
        });
        legendPanel.setVisible(false);
        layer.add(legendPanel);
        layer.setTouchable(Touchable.childrenOnly);
        return layer;
    }

    void setTitleVisible(boolean v) { if (!v) { title.clearActions(); title.setVisible(false); } }
    /** 판 시작 때 지역 이름을 잠깐 띄웠다가 사라지게 */
    void flashTitle(String text) {
        title.setText(text);
        title.clearActions(); title.getColor().a = 0; title.setVisible(true);
        title.addAction(Actions.sequence(
                Actions.fadeIn(0.4f),
                Actions.delay(1.8f),
                Actions.fadeOut(0.6f),
                Actions.visible(false)));
    }
}
