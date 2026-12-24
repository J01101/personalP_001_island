package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Snapshot;
import island.engine.Snapshot.LandView;

/**
 * 땅을 누르면(고를 수 있는 땅은 길게 누르면) 뜨는 땅 정보 창.
 * 지도 아이콘의 뜻을 여기서 글자와 함께 보여 준다. 아무 곳이나 누르면 닫힌다.
 */
class LandPopup extends Table {
    private final Theme theme;
    private final Table win = new Table();
    static final float W = Ui.VW - 60;

    LandPopup(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.45f)));
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { setVisible(false); } });
        win.setBackground(theme.box(Theme.POPUP, Theme.GOLD, 14));
        win.pad(16).left();
        add(win).width(W + 24);
        setVisible(false);
    }

    void show(LandView l, Snapshot s) {
        win.clear();
        Table head = new Table();
        head.add(Ui.label(theme, l.name, "big", null)).expandX().left();
        head.add(Ui.close(theme, new Runnable() { public void run() { setVisible(false); } })).size(Ui.CLOSE);
        win.add(head).growX().row();
        win.add(Ui.label(theme, l.terrain + (l.coastal ? " · 경계" : "") + (l.grove ? " · 성소" : ""), "dim", null)).left().padBottom(6).row();
        if (l.ravageNext) win.add(Ui.chip(theme, "이번 라운드 공격 대상", Theme.RAVAGE, Color.WHITE)).left().padTop(2).row();
        if (l.buildNext) win.add(Ui.chip(theme, "이번 라운드 강화 대상", Theme.BUILD, Color.BLACK)).left().padTop(2).row();
        if (l.skipBuild) win.add(Ui.label(theme, "이번 강화는 막혀 있음", "small", Theme.EXPLORE)).left().row();
        if (l.skipRavage) win.add(Ui.label(theme, "이번 공격은 막혀 있음", "small", Theme.EXPLORE)).left().row();
        Table grid = new Table();
        int n = 0;
        n += item(grid, n, "piece_explorer", "침식Ⅰ", l.explorers);
        n += item(grid, n, "piece_town", "침식Ⅱ", l.towns);
        n += item(grid, n, "piece_fort", "침식Ⅲ", l.forts);
        n += item(grid, n, "piece_native", "주민", l.natives);
        n += item(grid, n, "piece_blight", "얼룩", l.blight);
        for (int i = 0; i < l.presence.length; i++) {
            String nm = s.spirits.size() > i ? s.spirits.get(i).name.split(" ")[0] : "수호자";
            n += item(grid, n, "presence_" + i, nm + " 꿈조각" + (l.presence[i] >= s.sacredAt ? " (거점)" : ""), l.presence[i]);
        }
        n += item(grid, n, "token_beast", "병정", l.beasts);
        n += item(grid, n, "token_wilds", "미로", l.wilds);
        n += item(grid, n, "token_disease", "다과회", l.disease);
        n += item(grid, n, "token_strife", "말다툼", l.strife);
        n += item(grid, n, "token_defend", "방어", l.defend);
        if (n == 0) win.add(Ui.label(theme, "비어 있음", "small", Theme.TEXT_DIM)).left().padTop(6).row();
        else win.add(grid).left().padTop(6).row();
        win.add(Ui.label(theme, "화면을 누르면 닫혀요", "dim", null)).right().expandX().padTop(8);
        setVisible(true);
        toFront();
    }

    /** 아이콘 + 이름 + 개수 한 칸 (2열) */
    private int item(Table grid, int index, String img, String name, int count) {
        if (count <= 0) return 0;
        Table cell = new Table(); cell.left();
        TextureRegion r = theme.image(img);
        if (r != null) cell.add(new Image(r)).size(26).padRight(6);
        cell.add(Ui.label(theme, name + " " + count, "default", null)).left();
        grid.add(cell).width(W / 2).left().padTop(3);
        if (index % 2 == 1) grid.row();
        return 1;
    }
}
