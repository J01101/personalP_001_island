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

/** 지도 칸: 육각 지도 + 그 아래 정보 줄(평소 범례, 땅을 누르면 그 땅 정보). */
class MapArea extends Table {
    final MapView map;
    private final Label info, title;
    private final boolean compact;

    MapArea(Theme theme, ShapeRenderer sr, final IslandApp app, Ui.Layout lay) {
        compact = lay.compact;
        map = new MapView(theme, sr);
        title = new Label("섬의 수호령\n시각 프로토타입", theme.skin, "big");
        title.setAlignment(Align.center);
        title.setTouchable(Touchable.disabled);
        Stack st = new Stack();
        st.add(map); st.add(title);
        add(st).grow().minHeight(0).minWidth(0).row();
        info = new Label("", theme.skin, "small");
        info.setWrap(!compact); info.setEllipsis(compact);
        info.setAlignment(Align.topLeft);
        Container<Label> bg = new Container<>(info);
        bg.setBackground(theme.tint(Color.valueOf("10151e")));
        bg.pad(3, 8, 3, 8).fill();
        add(bg).growX().height(lay.infoH);
        map.setListener(new MapView.Listener() {
            @Override public void landTapped(int id) { app.pickLand(id); }
            @Override public void landInfo(Snapshot.LandView land) {
                info.setText(land == null ? legend() : (compact ? Ui.noAdj(land.detail).replace("\n", " · ") : Ui.noAdj(land.detail))
                        + (land.ravageNext ? " / 이번 라운드 약탈 대상" : "") + (land.buildNext ? " / 이번 라운드 건설 대상" : ""));
            }
        });
        info.setText(legend());
    }

    private String legend() { return compact ? Ui.LEGEND_SHORT : Ui.LEGEND; }

    void setTitleVisible(boolean v) { title.setVisible(v); }
}
