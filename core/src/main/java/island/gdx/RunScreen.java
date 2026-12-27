package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Run;
import island.engine.Setup;
import island.engine.Snapshot;

/**
 * 회차 시험판 화면 (StartScreen 위에 그림): 새 회차 / 지역 사이(보상 카드, 인물 거래) / 다음 지역 / 회차 결과.
 * 고르기는 모두 한 번 눌러 고르고, 한 번 더 누르면 확정. 받지 않기와 거절은 늘 있다 (거래의 대가인 카드 버리기만 예외).
 */
final class RunScreen {
    private static final Color BAD = Color.valueOf("ffb4a8"), GOOD = Color.valueOf("b4f0c8");
    private static final float W = Ui.VW - 24;
    private final StartScreen host; private final Theme theme; private final Setup.Catalog cat; private final StartScreen.Listener listener;
    private String spirit;
    /** 고른 카드·거래 id. SKIP = 받지 않기를 한 번 누름 */
    private String sel; private static final String SKIP = "(skip)";
    private ScrollPane scroll;

    RunScreen(StartScreen host, Theme theme, Setup.Catalog cat, StartScreen.Listener listener) { this.host = host; this.theme = theme; this.cat = cat; this.listener = listener; }

    void show() { sel = null; draw(false); }

    private void draw(boolean keepScroll) {
        float y = keepScroll && scroll != null ? scroll.getScrollY() : 0;
        host.clear();
        final Run r = RunStore.load(new GdxData());
        Table body = new Table(); body.top().left().pad(12);
        Table top = new Table();
        top.add(Ui.label(theme, "회차 시험판", "big", Theme.HIGHLIGHT)).expandX().left();
        if (r != null && !r.isOver()) top.add(Ui.button(theme, "회차 포기", "skip", new Runnable() { public void run() { listener.giveUpRun(); } })).width(140).height(46);
        body.add(top).width(W).row();
        Table bottom = new Table(); bottom.setBackground(theme.tint(Theme.PANEL));
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { host.backToMenu(); } })).width(120).height(52).pad(6);
        bottom.add().expandX();
        Table detail = null;
        if (r == null) fresh(body, bottom);
        else {
            steps(body, r);
            if (r.isOver()) over(body, bottom, r);
            else if (Run.DEAL.equals(r.choice())) deal(body, bottom, r);
            else if (r.choice() != null) detail = cardPick(body, bottom, r);
            else next(body, bottom, r);
        }
        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false); sc.setFadeScrollBars(false);
        host.add(sc).grow().row();
        if (detail != null) host.add(detail).growX().row();
        host.add(bottom).growX();
        host.setVisible(true); host.toFront();
        host.validate(); sc.layout(); sc.setScrollY(y); sc.updateVisualScroll();
        scroll = sc;
    }

    // ---------------------------------------------------------------- 새 회차
    private void fresh(Table body, Table bottom) {
        Run r = Run.load(new GdxData());
        for (String t : new String[] {"지역 " + r.regions.size() + "곳을 한 판처럼 이어서 해요.", "못 없앤 침식Ⅱ·Ⅲ은 다음 지역으로 넘어와요.", "카드와 혼란이 이어지고, 성장은 일부가 닫혀요.",
                "얼룩도 이어져요. " + r.limit + "칸이 차고 더 생기면 회차가 끝나요.", "캠페인 진행과 기록은 바뀌지 않아요."})
            body.add(Ui.wrap(theme, "· " + t, "small", null)).width(W).left().padTop(4).row();
        guardians(body, new Runnable() { public void run() { draw(true); } });
        bottom.add(Ui.button(theme, "회차 시작", "primary", new Runnable() { public void run() {
            RunStore.save(Run.start(new GdxData(), spirit, System.nanoTime())); show(); } })).width(200).height(52).pad(6);
    }

    /** 거울 호수 시험판의 시작 화면: 한 판이라 고를 것은 수호자뿐 */
    void showLake() {
        single("거울 호수 시험판", new String[] {"지역 6곳이 한 지도에 이어진 한 판 (25~30라운드)", "지역을 되찾거나 5라운드가 지나면 다음 지역을 골라 열어요", "못 없앤 침식은 그 자리에 남아 계속 움직여요",
                "지역을 넘으면 에너지와 카드 수 칸이 2칸씩 닫혀요", "카드는 10장까지 가질 수 있어요", "마지막은 토끼굴, 침식Ⅱ·Ⅲ 체력 +1", "다른 모드의 진행은 바뀌지 않아요"}, false);
    }
    /** 길 고르기 시험판의 시작 화면 */
    void showRoute() {
        single("길 고르기 시험판", new String[] {"갈림길에서 다음 지역을 골라 토끼굴까지 가요 (지역 4곳)", "지역마다 룰, 위협, 보상이 다르고, 처음부터 다 보여요", "되찾으면 보상을 받고, 룰이 있던 지역은 유산도 줘요",
                "되찾아야 다음 지역으로 가고, 얼룩이 한도를 넘으면 끝나요", "갈림길의 배치는 판마다 섞여요", "다른 모드의 진행은 바뀌지 않아요"}, true);
    }
    private void single(final String title, final String[] lines, final boolean route) {
        host.clear();
        Table body = new Table(); body.top().left().pad(12);
        body.add(Ui.label(theme, title, "big", Theme.HIGHLIGHT)).left().row();
        for (String t : lines) body.add(Ui.wrap(theme, "· " + t, "small", null)).width(W).left().padTop(4).row();
        guardians(body, new Runnable() { public void run() { single(title, lines, route); } });
        Table bottom = new Table(); bottom.setBackground(theme.tint(Theme.PANEL));
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { host.backToMenu(); } })).width(120).height(52).pad(6);
        bottom.add().expandX();
        bottom.add(Ui.button(theme, "시작", "primary", new Runnable() { public void run() { GameSpec s = new GameSpec(); s.lake = !route; s.route = route; s.spiritIds.add(spirit); listener.start(s); } })).width(200).height(52).pad(6);
        ScrollPane sc = new ScrollPane(body, theme.skin); sc.setScrollingDisabled(true, false); sc.setFadeScrollBars(false);
        host.add(sc).grow().row(); host.add(bottom).growX();
        host.setVisible(true); host.toFront();
    }

    private void guardians(Table body, final Runnable redraw) {
        body.add(Ui.section(theme, "수호자 (1명, 끝까지 함께)")).left().padTop(14).row();
        if (spirit == null) spirit = cat.spirits.get(0).id;
        for (final Setup.Catalog.Item it : cat.spirits) {
            int idx = cat.spirits.indexOf(it);
            Table card = new Table();
            card.setBackground(theme.box(it.id.equals(spirit) ? Ui.dark(Theme.spiritColor(idx), 0.28f) : Theme.PANEL, Theme.LINE, 10)); card.pad(6);
            card.add(Ui.label(theme, it.name, "default", Theme.spiritColor(idx))).left().expandX().row();
            card.add(Ui.wrap(theme, it.desc, "small", Theme.TEXT_DIM)).width(W - 24).left();
            tap(card, new Runnable() { public void run() { spirit = it.id; redraw.run(); } });
            body.add(card).width(W).padTop(4).row();
        }
    }

    // ---------------------------------------------------------------- 공통: 지역 3곳과 지금 상태
    private void steps(Table body, Run r) {
        Table t = new Table(); t.defaults().growX().uniformX().fillY().pad(2);
        for (int i = 0; i < r.regions.size(); i++) {
            Run.Region g = r.regions.get(i);
            String[] log = i < r.log.size() ? r.log.get(i).split(":") : null;
            boolean now = i == r.stage && !r.isOver(), lost = log != null && r.isOver() && !r.isWon() && i == r.log.size() - 1;
            Table b = new Table(); b.setBackground(theme.box(now ? Theme.SELECTED : Theme.PANEL, now ? Theme.HIGHLIGHT : Theme.LINE, 10, now ? 2 : 1)); b.pad(6, 4, 8, 4);
            b.add(Ui.label(theme, g.name, "small", now ? Theme.HIGHLIGHT : log == null ? Theme.TEXT_DIM : null)).row();
            b.add(Ui.label(theme, lost ? "실패" : log != null ? log[1] + "라운드" : "현실 " + g.stage + "단계", "small", lost ? BAD : log != null ? GOOD : Theme.TEXT_DIM)).row();
            int d = log == null ? 0 : Integer.parseInt(log[2]);
            b.add(Ui.label(theme, log == null ? g.rounds + "라운드" : "얼룩 " + (d > 0 ? "+" : "") + d, "small", d > 0 ? BAD : Theme.TEXT_DIM));
            t.add(b).minWidth(0);
        }
        body.add(t).width(W).padTop(8).row();
        Table bl = new Table();
        boolean near = r.limit - r.blight <= 2;
        bl.add(Ui.label(theme, "얼룩 " + r.blight + "/" + r.limit, "default", near ? BAD : null)).left().padRight(10);
        Bar bar = new Bar(theme, near ? Theme.RAVAGE : Theme.PAPER); bar.set(r.blight, r.limit);
        bl.add(bar).growX().height(12);
        body.add(bl).width(W).padTop(8).row();
        if (!r.cards.isEmpty()) body.add(Ui.label(theme, nameOf(r) + " · 에너지 +" + r.income() + " · 카드 " + r.plays() + "장씩", "small", Theme.TEXT_DIM)).left().padTop(4).row();
        // 고르는 화면에서는 카드가 먼저 보이게 지도와 설명을 줄인다
        if (r.stage > 0 && !r.isOver() && r.choice() == null) follow(body, r);
        if (r.choice() == null || r.choice().equals(Run.REWARD)) body.add(WorldMap.run(theme, r.worldMap(), r.isOver() ? null : r.region().id, r.lastRegion())).size(W, 250).padTop(8).row();
        for (String id : r.deals) { Run.Deal d = r.deal(id); if (d != null) body.add(Ui.wrap(theme, "거래: " + d.name + " · " + d.text, "small", Theme.EVENT)).width(W).left().padTop(4).row(); }
    }
    /** 지난 지역에서 따라온 것 */
    private void follow(Table body, Run r) {
        Table b = new Table(); b.setBackground(theme.box(Theme.PANEL, Theme.LINE, 10)); b.pad(10); b.left();
        b.add(Ui.label(theme, r.regions.get(r.stage - 1).name + "에서 따라온 것", "default", Theme.HIGHLIGHT)).left().row();
        line(b, r.crossing > 0 ? "못 없앤 침식 " + r.crossing + "개: " + r.region().name + " 경계에 침식Ⅱ로" : "넘어온 침식 없음", r.crossing > 0 ? BAD : GOOD);
        line(b, "혼란 카드 " + r.terror + "장", null);
        if (r.guards() > 0) {
            line(b, "꿈조각 " + r.guards() + "개가 남아 지켜요. 성장 칸 " + r.guards() + "개는 다시 열어야 해요", null);
            List<String> ch = new ArrayList<>();
            if (r.incomeBefore() != r.income()) ch.add("에너지 +" + r.incomeBefore() + " → +" + r.income());
            if (r.playsBefore() != r.plays()) ch.add("카드 " + r.playsBefore() + "장 → " + r.plays() + "장");
            line(b, ch.isEmpty() ? "에너지와 카드 수는 그대로예요" : String.join(" · ", ch), Theme.TEXT_DIM);
        }
        body.add(b).width(W).padTop(8).row();
    }
    private void line(Table b, String t, Color c) { b.add(Ui.wrap(theme, t, "small", c)).width(W - 20).left().padTop(3).row(); }
    private String nameOf(Run r) { for (Setup.Catalog.Item it : cat.spirits) if (it.id.equals(r.spiritId)) return it.name; return r.spiritId; }

    // ---------------------------------------------------------------- 다음 지역
    private void next(Table body, Table bottom, final Run r) {
        Run.Region g = r.region();
        Table b = new Table(); b.setBackground(theme.box(Theme.PANEL, Theme.LINE, 10)); b.pad(10); b.left();
        b.add(Ui.label(theme, (r.stage + 1) + "번째 지역 · " + g.name, "default", Theme.HIGHLIGHT)).left().row();
        if (!g.scene.isEmpty()) b.add(Ui.wrap(theme, g.scene.replace("|", "\n"), "small", NoticePopup.SCENE)).width(W - 20).left().padTop(4).row();
        for (String t : new String[] {g.rounds + "라운드를 버티면 지나가요.", r.lastRegion() ? "끝날 때 침식Ⅱ·Ⅲ이 남은 땅마다 얼룩 1." : "남은 침식Ⅱ·Ⅲ은 다음 지역으로 넘어가요.", "침식을 다 없애면 바로 되찾아요.", g.midRound + "라운드에 카드를 바꾸거나 새로 얻어요."})
            b.add(Ui.wrap(theme, "· " + t, "small", null)).width(W - 20).left().padTop(3).row();
        body.add(b).width(W).padTop(10).row();
        myCards(body, r);
        final boolean saved = listener.savedRun(r.token());
        bottom.add(Ui.button(theme, saved ? "이어하기" : "들어가기", "primary", new Runnable() { public void run() {
            if (saved) { listener.resume(); return; }
            GameSpec s = new GameSpec(); s.run = r.token(); s.spiritIds.add(r.spiritId); s.seed = r.gameSeed(); listener.start(s); } })).width(200).height(52).pad(6);
    }

    private void myCards(Table body, Run r) {
        if (r.cards.isEmpty()) return;
        body.add(Ui.section(theme, "내 카드 " + r.cards.size() + "장")).left().padTop(12).row();
        Table grid = new Table(); int n = 0; float cw = (W - 6) / 3 - 6;
        for (String id : r.cards) {
            final Snapshot.CardView v = r.cardView(id); if (v == null) continue;
            CardView c = new CardView(theme, v, cw, 250, false, false, null, null);
            tap(c, new Runnable() { public void run() { listener.zoom(v); } });
            grid.add(c).size(cw, 250).pad(3); if (++n % 3 == 0) grid.row();
        }
        body.add(grid).left().padTop(4).row();
    }

    // ---------------------------------------------------------------- 카드 고르기 (지역 보상, 거래로 받기·버리기)
    private Table cardPick(Table body, Table bottom, final Run r) {
        final boolean lose = r.choice().equals(Run.LOSE), up = r.choice().equals(Run.UPGRADE);
        body.add(Ui.section(theme, lose ? "버릴 카드 1장" : up ? "강화할 카드 1장" : r.choice().equals(Run.REWARD) ? "지역 보상 · 카드 1장" : r.choice().equals(Run.MAJOR) ? "대형 카드 1장" : "소형 카드 1장")).left().padTop(14).row();
        body.add(Ui.label(theme, "누르면 고르고, 한 번 더 누르면 확정", "dim", null)).left().padTop(2).row();
        List<String> ids = r.cardChoices();
        int per = ids.size() > 4 ? 3 : 2; float cw = W / per - 8, ch = per == 3 ? 250 : 300;
        Table grid = new Table(); int n = 0; float fh = 0; Label full = Ui.wrap(theme, "", "small", null); Table change = null;
        for (final String id : ids) {
            Snapshot.CardView v = r.cardView(id); if (v == null) continue;
            final Snapshot.CardView next = up ? r.upgradedView(id) : null;
            if (up && id.equals(sel)) change = new CardChange(theme, v, next, W, 236, true);
            final boolean on = id.equals(sel);
            StringBuilder t = new StringBuilder(v.name + ": " + v.text); for (String x : v.conds) t.append("\n★ ").append(x);
            Label l = Ui.wrap(theme, t.toString(), "small", null); l.setWidth(W); fh = Math.max(fh, l.getPrefHeight()); if (on) full = l;
            CardView c = new CardView(theme, v, cw, ch, on, false, on ? lose ? "버리기" : up ? "강화" : "확정" : null, Theme.PRIMARY);
            tap(c, new Runnable() { public void run() {
                if (!on) { sel = id; draw(true); return; }
                r.chooseCard(id); RunStore.save(r); show();
            } });
            if (up) { // 카드 아래에 무엇이 달라지는지 바로 보이게
                Table cell = new Table(); cell.top(); cell.add(c).size(cw, ch).row();
                Label d = Ui.wrap(theme, String.join("\n", CardChange.diff(v, next)), "smallBold", Theme.HIGHLIGHT); d.setAlignment(Align.top);
                cell.add(d).width(cw).padTop(2);
                grid.add(cell).width(cw).top().pad(4);
            } else grid.add(c).size(cw, ch).pad(4);
            if (++n % per == 0) grid.row();
        }
        body.add(grid).left().padTop(6).row();
        if (!lose) { if (!up) myCards(body, r); skip(bottom, up ? "강화 안 하기" : "받지 않기", new Runnable() { public void run() { r.chooseCard(null); RunStore.save(r); show(); } }); }
        if (up) {
            if (change == null) return null;
            Table detail = new Table(); detail.setBackground(theme.tint(Theme.PANEL)); detail.add(change).pad(8, 12, 4, 12);
            return detail;
        }
        full.setAlignment(Align.topLeft);
        Table detail = new Table(); detail.setBackground(theme.tint(Theme.PANEL)); detail.add(full).width(W).height(fh).pad(8, 12, 4, 12);
        return detail;
    }

    // ---------------------------------------------------------------- 인물 거래
    private void deal(Table body, Table bottom, final Run r) {
        Run.Person p = r.person();
        Table s = new Table(); s.setBackground(theme.box(Ui.dark(Theme.EVENT, 0.3f), Theme.EVENT, 10)); s.pad(12); s.left();
        s.add(Ui.label(theme, r.region().name + " 입구 · " + p.name, "big", Theme.HIGHLIGHT)).left().row();
        s.add(Ui.wrap(theme, p.line, "default", NoticePopup.SCENE)).width(W - 24).left().padTop(6);
        body.add(s).width(W).padTop(12).row();
        body.add(Ui.label(theme, "거래 하나를 받거나 거절할 수 있어요", "dim", null)).left().padTop(8).row();
        for (final Run.Deal d : p.deals) {
            final boolean on = d.id.equals(sel), can = r.canTake(d);
            Table b = new Table(); b.setBackground(theme.box(on ? Theme.SELECTED : Theme.PANEL, on ? Theme.HIGHLIGHT : Theme.LINE, 10, on ? 2 : 1)); b.pad(12); b.left();
            Table head = new Table();
            head.add(Ui.label(theme, d.name, "default", can ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).expandX().left();
            if (on) head.add(Ui.chip(theme, "한 번 더 눌러 확정", Theme.PRIMARY, Color.WHITE)).right();
            b.add(head).growX().row();
            String[] half = d.text.split(" 대신 ", 2);
            b.add(Ui.wrap(theme, half[0], "small", GOOD)).width(W - 24).left().padTop(4).row();
            if (half.length > 1) b.add(Ui.wrap(theme, "대신 " + half[1], "small", BAD)).width(W - 24).left().padTop(2).row();
            if (!can) b.add(Ui.wrap(theme, "얼룩 한도를 넘어서 받을 수 없어요", "small", Theme.TEXT_DIM)).width(W - 24).left().padTop(2);
            if (can) tap(b, new Runnable() { public void run() {
                if (!on) { sel = d.id; draw(true); return; }
                r.chooseDeal(d.id); RunStore.save(r); show();
            } });
            body.add(b).width(W).padTop(8).row();
        }
        myCards(body, r);
        skip(bottom, "거절", new Runnable() { public void run() { r.chooseDeal(null); RunStore.save(r); show(); } });
    }

    private void skip(Table bottom, String text, final Runnable act) {
        final boolean armed = SKIP.equals(sel);
        bottom.add(Ui.button(theme, armed ? text + " 확정" : text, "skip", new Runnable() { public void run() { if (armed) act.run(); else { sel = SKIP; draw(true); } } })).width(200).height(52).pad(6);
    }

    // ---------------------------------------------------------------- 회차 끝
    private void over(Table body, Table bottom, Run r) {
        Table b = new Table(); b.setBackground(theme.box(r.isWon() ? Color.valueOf("2d2147") : Theme.PANEL, Theme.LINE, 10)); b.pad(12); b.left();
        b.add(Ui.label(theme, r.isWon() ? "완주!" : "회차 끝", "big", r.isWon() ? Theme.HIGHLIGHT : BAD)).left().row();
        b.add(Ui.wrap(theme, r.reason, "small", null)).width(W - 24).left().padTop(6);
        body.add(b).width(W).padTop(12).row();
        myCards(body, r);
        bottom.add(Ui.button(theme, "새 회차", "primary", new Runnable() { public void run() { spirit = RunStore.load(new GdxData()).spiritId; RunStore.delete(); show(); } })).width(200).height(52).pad(6);
    }

    private static void tap(Table t, final Runnable run) {
        t.setTouchable(Touchable.enabled);
        t.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (Ui.clickSound != null) Ui.clickSound.run(); run.run(); } });
    }
}
