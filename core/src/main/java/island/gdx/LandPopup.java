package island.gdx;

import java.util.ArrayList;
import java.util.List;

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
        win.setBackground(theme.paper.page(1));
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
        if (l.past) win.add(Ui.wrap(theme, s.route.leftover > 0 && s.route.left(l.id) > 0 ? "지나온 지역이라 움직이지 않아요. 남은 침식 " + s.route.left(l.id) + "개를 다 치우지 않으면 " + s.route.end + "에 침식Ⅱ " + s.route.leftover + "개가 더 나와요" : "지나온 지역이라 움직이지 않아요. 더 치우지 않아도 돼요", "small", Theme.CALM)).width(W).left().padBottom(4).row();
        if (l.plain) win.add(Ui.wrap(theme, "평범해진 땅이라 꿈조각을 놓을 수 없어요. 침식을 다 없애거나 지역의 " + s.route.plainRounds + "라운드가 지나면 돌아와요", "small", LOSS)).width(W).left().padTop(2).padBottom(4).row();
        String when = "slow".equals(s.phase) ? "다음 라운드 " : "이번 라운드 "; // 느린 단계에서는 표시가 이미 다음 차례
        if (l.ravageNext) {
            win.add(Ui.chip(theme, when + (l.ravageHit >= 0 ? "공격 · 피해 " + l.ravageHit : "공격 대상"), Theme.RAVAGE, Color.WHITE)).left().padTop(2).row();
            String after = ravageText(l, s);
            if (after != null) win.add(Ui.wrap(theme, after, "small", l.ravageSafe ? Theme.GOOD : LOSS)).width(W).left().padTop(4).padBottom(4).row();
        }
        if (l.buildNext) win.add(Ui.chip(theme, when + (l.skipBuild ? "강화 막음" : "강화 대상"), Theme.BUILD, Color.BLACK)).left().padTop(2).row();
        if (!l.spill.isEmpty()) win.add(Ui.wrap(theme, "라운드 끝에 밀려남: " + l.spill, "small", LOSS)).width(W).left().padTop(4).row();
        if (l.skipBuild && !l.buildNext) win.add(Ui.label(theme, "이번 강화는 막혀 있음", "small", Theme.EXPLORE)).left().row();
        int stack = l.towns + l.forts;
        if (s.stackLimit > 0 && stack > 0) win.add(Ui.label(theme, "침식Ⅱ·Ⅲ " + stack + "/" + s.stackLimit + " · " + s.stackLimit + "개면 패배", "small", stack >= s.stackLimit - 3 ? LOSS : Theme.TEXT_DIM)).left().padTop(4).row();
        Table grid = new Table();
        int n = 0;
        n += item(grid, n, "piece_explorer", "침식Ⅰ", l.explorers);
        n += item(grid, n, "piece_town", "침식Ⅱ", l.towns, s.foeHp[1]);
        n += item(grid, n, "piece_fort", "침식Ⅲ", l.forts, s.foeHp[2]);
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
        theme.paper.ink(win);
        setVisible(true);
        toFront();
    }

    private static final Color LOSS = Color.valueOf("ff9a94");
    /** 지금 그대로면 공격이 이 땅에 할 일 한 줄. 공격이 이미 끝났으면 null */
    static String ravageText(LandView l, Snapshot s) {
        if (l.skipRavage) return "공격이 막혀 있어요";
        if (l.explorers + l.towns + l.forts == 0) return "침식이 없어 공격도 없어요";
        if (l.ravageHit < 0) return null;
        List<String> p = new ArrayList<>();
        if (l.ravageDream == null) p.add("얼룩 안 생김");
        else {
            p.add(l.ravageSpread ? "얼룩 +1, 옆 땅으로 번짐" : "얼룩 +1");
            for (int i = 0; i < l.ravageDream.length; i++) if (l.ravageDream[i] > 0)
                p.add((s.spirits.size() > 1 ? s.spirits.get(i).name.split(" ")[0] + " " : "") + (l.ravageDream[i] == 1 ? "꿈조각 1개 파괴" : "꿈조각 1개가 옆 땅으로"));
        }
        if (l.ravageNatives > 0) p.add("주민 " + l.ravageNatives + "명 희생");
        return "지금 그대로면: " + String.join(", ", p);
    }

    /** 아이콘 + 이름 + 개수 한 칸 (2열) */
    private int item(Table grid, int index, String img, String name, int count) { return item(grid, index, img, name, count, 0); }
    private int item(Table grid, int index, String img, String name, int count, int hp) {
        if (count <= 0) return 0;
        Table cell = new Table(); cell.left();
        TextureRegion r = theme.image(img);
        if (r != null) cell.add(new Image(r)).size(26).padRight(6);
        cell.add(Ui.label(theme, name + " " + count + (hp > 0 ? " · 체력 " + hp : ""), "default", null)).left();
        grid.add(cell).width(W / 2).left().padTop(3);
        if (index % 2 == 1) grid.row();
        return 1;
    }
}
