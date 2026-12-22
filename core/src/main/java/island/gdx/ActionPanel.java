package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Game;
import island.engine.Io;
import island.engine.Snapshot;

/**
 * 화면 아래 고정 칸. 모든 선택은 여기서 하고 지도를 덮지 않는다. 높이가 늘 같아서 지도 크기도 바뀌지 않는다.
 *
 *  ┌ 단계 줄    성장 → 카드 → 빠름 → 앨리스 → 느림 (StepLine)
 *  ├ 자원 줄    에너지, 낼 카드, 선천 능력까지 부족한 원소 (성장 때는 트랙 두 줄)
 *  ├ 본문      성장 타일 / 손패 / 고른 카드 + 땅 결과 / 앨리스의 차례 결과 / 선택지 목록
 *  └ 버튼 줄    추천, 되돌리기, 건너뛰기, 주 버튼(하나)
 *
 * 고르기는 두 단계: 눌러서 고르고, 주 버튼으로 확정한다.
 */
class ActionPanel extends Table {
    static final float W = Ui.VW - 16;
    private final Theme theme; private final IslandApp app;
    private final Table stepper = new Table(), res = new Table(), body = new Table(), bar = new Table();
    private final TrackStrip energyStrip, playsStrip;
    private final TextButton hintBtn, undoBtn;
    private final HandRow hand;
    private final float bodyH;

    private Snapshot snap; private GdxIo.Request req; private int view;
    /** 지금 고른 것: 성장·트랙·땅 = 선택지 번호, 카드 = id */
    private int sel = -1, rec = -2; private String selCard;
    private boolean locked;
    /** 앨리스의 차례 결과 (계속을 누를 때까지 질문보다 먼저 보여 줌) */
    private List<String> result; private String resultTitle; private Runnable afterResult;
    /** 연출 중 지금까지 일어난 일 */
    private final List<Object[]> feed = new ArrayList<>();

    ActionPanel(Theme theme, final IslandApp app, Ui.Layout lay) {
        this.theme = theme; this.app = app;
        setBackground(theme.tint(Theme.PANEL));
        setTouchable(Touchable.enabled);
        top();
        Table edge = new Table(); edge.setBackground(theme.tint(Theme.GOLD));
        add(edge).growX().height(2).row();
        add(stepper).growX().height(StepLine.H).row();
        bodyH = lay.panelH - 2 - StepLine.H - 86;
        Table mid = new Table(); mid.top();
        mid.add(res).width(W).row();
        mid.add(body).width(W).growY().top();
        add(mid).growX().height(bodyH).row();
        bar.setBackground(theme.tint(Theme.PANEL)); bar.pad(6, 8, 12, 8); // 부채꼴 카드 아랫부분을 덮는다
        add(bar).width(Ui.VW).height(86);
        energyStrip = new TrackStrip(theme, "에너지", Theme.ENERGY);
        playsStrip = new TrackStrip(theme, "카드 수", Theme.PLAYS);
        Runnable info = new Runnable() { public void run() { app.showTracksHelp(); } };
        energyStrip.setInfo(info); playsStrip.setInfo(info);
        hintBtn = Ui.button(theme, "추천", new Runnable() { public void run() { app.showHint(); } });
        undoBtn = Ui.button(theme, "되돌리기", new Runnable() { public void run() { app.undo(); } });
        hand = new HandRow(theme, new HandRow.Listener() {
            @Override public void select(HandRow.Item it) { selCard = it.card.id; rebuild(); }
            @Override public void zoom(HandRow.Item it) { app.zoomCard(it.card); }
            @Override public void drop(HandRow.Item it) { selCard = it.card.id; rebuild(); int i = cardIndex(it.card.id); if (i >= 0) app.answer(req, i); }
        });
        clearAll();
    }

    // ---------------------------------------------------------------- 밖에서 부르는 것
    void clearAll() { snap = null; req = null; result = null; feed.clear(); rebuild(); }

    /** 새 질문 */
    void show(Snapshot s, GdxIo.Request r, int view) {
        snap = s; req = r; this.view = view; locked = false; sel = -1; rec = -2; feed.clear();
        // 방금 낸 카드에서는 고르기를 푼다 (주 버튼을 연달아 눌러 "내기 취소"가 되지 않게)
        if (r != null && Io.KIND_CARD.equals(r.ask.kind) && selCard != null && r.ask.ids != null && !r.ask.ids.contains(selCard)) selCard = null;
        rebuild();
    }
    void setView(int v) { view = v; rebuild(); }
    GdxIo.Request request() { return req; }

    /** 게임이 계산 중이거나 연출 중: 버튼을 잠근다 */
    void lock() { if (locked) return; locked = true; sel = -1; feed.clear(); rebuild(); }

    /** 연출 중 사건 하나: 상태를 맞추고 앨리스의 차례면 한 줄씩 쌓는다 */
    void event(GdxIo.Event e) {
        if (e.snap == null) return;
        boolean step = snap == null || !String.valueOf(e.snap.phase).equals(String.valueOf(snap.phase));
        snap = e.snap;
        if (step) { feed.clear(); rebuild(); }
        if (!"invader".equals(snap.phase) || e.text == null || e.text.isEmpty() || e.type.equals("phase") || e.type.startsWith("draw_") || e.type.equals("terror") || e.type.equals("blight_flip")) return;
        String land = ""; for (Snapshot.LandView l : snap.lands) if (l.id == e.land) land = l.name;
        feed.add(new Object[] { FxPlayer.color(e.type), land, e.text });
        rebuild();
    }

    /** 앨리스의 차례 결과를 본문에 보여 준다. 계속을 누르면 next */
    void showResult(String title, List<String> lines, Runnable next) { resultTitle = title; result = lines; afterResult = next; rebuild(); }
    boolean hasResult() { return result != null; }
    void clearResult() { result = null; afterResult = null; }
    void continueResult() {
        if (result == null) return;
        Runnable n = afterResult; clearResult(); rebuild();
        if (n != null) n.run();
    }

    /** 지도에서 땅을 눌렀을 때: 그 땅을 고른 상태로. 이미 고른 땅이면 true (= 바로 쓰기) */
    boolean selectLand(int idx) { if (sel == idx) return true; sel = idx; rebuild(); return false; }

    /** 추천: 그 선택지를 고른 상태로 하고 표시만 한다 (확정은 직접) */
    void recommend(int b) {
        if (req == null) return;
        rec = b;
        String k = req.ask.kind;
        if (b >= 0 && (Io.KIND_CARD.equals(k) || Io.KIND_ORDER.equals(k)) && req.ask.ids != null) selCard = req.ask.ids.get(b);
        else if (b >= 0 && (Io.KIND_GROWTH.equals(k) || Io.KIND_TRACK.equals(k) || Io.KIND_LAND.equals(k))) sel = b;
        rebuild();
    }

    void setUndo(int left, boolean enabled) { undoBtn.setText("되돌리기\n" + left + "번"); undoBtn.setDisabled(!enabled); }

    // ---------------------------------------------------------------- 그리기
    private Snapshot.SpiritView spirit() { return snap == null || snap.spirits.isEmpty() ? null : snap.spirits.get(Math.min(view, snap.spirits.size() - 1)); }
    private boolean mine() { return snap != null && view == snap.current; }
    private int cardIndex(String id) { return req == null || locked || req.ask.ids == null || !mine() ? -1 : req.ask.ids.indexOf(id); }

    private void rebuild() {
        stepper.clear(); res.clear(); body.clear(); bar.clear(); body.top();
        app.hintLands(null);
        steps();
        if (snap == null) { buttons(null, null, null, null); return; }
        if (result != null) { resultBody(); return; }
        if (locked || req == null) { lockedBody(); return; }
        Io.Ask a = req.ask;
        if (req.pause) { resources(); heading("읽은 뒤 계속하세요"); buttons(null, null, "계속", answer(0)); }
        else if (Io.KIND_GROWTH.equals(a.kind) || Io.KIND_TRACK.equals(a.kind)) growth(a);
        else if (Io.KIND_CARD.equals(a.kind) || Io.KIND_DONE.equals(a.kind) || Io.KIND_ORDER.equals(a.kind) && a.cards != null) cards(a);
        else if (Io.KIND_LAND.equals(a.kind) && a.keys != null) land(a);
        else if (Io.KIND_PICK.equals(a.kind) && a.cards != null) {
            resources(); heading(a.prompt);
            buttons(a.skipLabel, a.skipLabel == null ? null : answer(-1), "카드 보기", new Runnable() { public void run() { app.openPick(); } });
        }
        else list(a);
    }

    private Runnable answer(final int i) { return new Runnable() { public void run() { app.answer(req, i); } }; }

    private void steps() {
        int now = snap == null ? -1 : phaseIndex(snap.phase);
        if (snap != null && snap.spirits.size() > 1) { // 수호자가 여럿: 눌러서 다음 수호자 손패 보기
            final Snapshot.SpiritView sv = spirit(); final int n = snap.spirits.size();
            Table chip = new Table(); chip.setBackground(theme.box(Ui.dark(Theme.spiritColor(sv.idx), 0.4f), Theme.spiritColor(sv.idx), 8));
            chip.add(Ui.label(theme, sv.name.split(" ")[0] + " " + (sv.idx + 1) + "/" + n, "small", null)).pad(0, 8, 0, 8);
            chip.setTouchable(Touchable.enabled);
            chip.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.selectSpirit((sv.idx + 1) % n); } });
            stepper.add(chip).height(32).pad(0, 8, 0, 4);
        }
        stepper.add(new StepLine(theme, now)).grow();
    }
    /** 라운드 흐름에서 지금 단계 번호 (성장 0, 카드 1, 빠른 능력 2, 앨리스 3, 느린 능력 4) */
    static int phaseIndex(String phase) {
        if (phase == null) return -1;
        switch (phase) {
            case "growth": return 0; case "play": return 1; case "fast": return 2; case "invader": return 3; case "slow": return 4;
            default: return -1;
        }
    }

    /** 자원 줄: 에너지(수입) · 더 낼 수 있는 카드 · 선천 능력까지 부족한 원소. 누르면 수호자 상태 창 */
    private void resources() {
        Snapshot.SpiritView sv = spirit();
        if (sv == null) return;
        Table t = new Table(); t.setTouchable(Touchable.enabled);
        t.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.toggleInfo(InfoOverlay.SPIRIT); } });
        t.add(Ui.label(theme, "에너지", "small", Theme.TEXT_DIM)).padRight(5);
        t.add(Ui.label(theme, String.valueOf(sv.energy), "headBig", Theme.GOLD)).padRight(4);
        t.add(Ui.label(theme, "+" + sv.income, "small", Theme.TEXT_DIM)).padRight(14);
        // 카드를 고르는 중이면 더 낼 수 있는 장수, 아니면 이번 턴에 낸 장수
        java.util.regex.Matcher m = req != null && !locked && mine() && Io.KIND_CARD.equals(req.ask.kind) ? LEFT.matcher(req.ask.prompt) : null;
        boolean left = m != null && m.find();
        t.add(Ui.label(theme, left ? "낼 카드" : "낸 카드", "small", Theme.TEXT_DIM)).padRight(5);
        t.add(Ui.label(theme, left ? m.group(1) : String.valueOf(sv.played.size()), "headBig", Theme.GOLD));
        Label in = Ui.label(theme, innateLine(sv), "small", null); in.setEllipsis(true); in.setAlignment(Align.right);
        t.add(in).growX().minWidth(0).padLeft(12);
        res.add(t).growX().height(44).pad(0, 6, 0, 6);
    }
    private static final java.util.regex.Pattern LEFT = java.util.regex.Pattern.compile("남은 사용 횟수 (\\d+)");
    /** "여왕의 분노 · 체스1 버섯1 부족" / "여왕의 분노 1단계 · 다음 체스1" */
    static String innateLine(Snapshot.SpiritView sv) {
        if (sv.innateViews.isEmpty()) return "";
        Snapshot.InnateView iv = sv.innateViews.get(0);
        if (iv.levels >= iv.req.size()) return iv.name + " " + iv.levels + "단계";
        String lack = iv.lack.get(iv.levels).replace(" ", " · ");
        return iv.levels == 0 ? iv.name + ": " + lack + " 부족" : iv.name + " " + iv.levels + "단계, 다음 " + lack;
    }

    private void heading(String text) {
        String t = text == null ? "" : text.trim(); if (t.endsWith(":")) t = t.substring(0, t.length() - 1);
        Label l = Ui.wrap(theme, t, "default", Theme.HIGHLIGHT);
        body.add(l).width(W - 12).left().pad(4, 6, 6, 6).row();
    }

    /** 버튼 줄. mainAct 가 null 이면 주 버튼은 잠김 (글만) */
    private void buttons(String skip, Runnable skipAct, String main, Runnable mainAct) {
        boolean ask = req != null && !locked && result == null && !req.pause && !GdxIo.KIND_END.equals(req.ask.kind);
        hintBtn.setDisabled(!ask || !mine() && snap != null && snap.current >= 0);
        bar.add(hintBtn).width(76).growY().padRight(6);
        bar.add(undoBtn).width(88).growY().padRight(6);
        if (skip != null) {
            TextButton b = Ui.button(theme, skip, rec == -1 ? "recommended" : "skip", skipAct);
            b.getLabel().setWrap(true); b.getLabelCell().width(96);
            bar.add(b).width(108).growY().padRight(6);
        }
        if (main != null) {
            TextButton b = Ui.button(theme, main, "primary", mainAct != null ? mainAct : new Runnable() { public void run() { } });
            b.setDisabled(mainAct == null);
            if (mainAct == null || main.length() > 9) Ui.font(b, mainAct == null ? theme.small : theme.head);
            if (mainAct == null) b.getLabel().setColor(Theme.TEXT_DIM);
            b.getLabel().setWrap(true);
            bar.add(b).grow().minWidth(0);
        } else bar.add().grow();
    }

    // ---- 연출 중 / 결과
    private void lockedBody() {
        if ("invader".equals(snap.phase)) {
            body.padTop(4);
            int from = Math.max(0, feed.size() - (int) ((bodyH - 10) / 40));
            for (int i = from; i < feed.size(); i++) {
                Object[] f = feed.get(i);
                Table row = new Table(); row.left();
                Table dot = new Table(); dot.setBackground(theme.box((Color) f[0], null, 5));
                row.add(dot).size(10, 22).padRight(10);
                if (((String) f[1]).length() > 0) row.add(Ui.label(theme, (String) f[1], "default", null)).padRight(10);
                Label l = Ui.label(theme, (String) f[2], "small", Theme.TEXT_DIM); l.setEllipsis(true);
                row.add(l).growX().minWidth(0);
                body.add(row).width(W - 20).height(40).row();
            }
        } else if ("growth".equals(snap.phase)) { tracks(null); }
        else { resources(); handBody(false); }
        buttons(null, null, null, null);
    }

    private void resultBody() {
        Table in = new Table(); in.top().left();
        NoticePopup.styled(theme, in, result, W - 28, resultTitle);
        ScrollPane sp = new ScrollPane(in, theme.skin, "bar"); sp.setScrollingDisabled(true, false); sp.setFadeScrollBars(false);
        Label t = Ui.label(theme, resultTitle, "head", null);
        body.add(t).left().pad(6, 6, 4, 6).row();
        body.add(sp).width(W - 8).height(bodyH - 44).top().left();
        buttons(null, null, "계속", new Runnable() { public void run() { continueResult(); } });
    }

    // ---- 성장
    private void tracks(Io.Ask a) {
        Snapshot.SpiritView sv = spirit(); if (sv == null) return;
        Color pc = Theme.spiritColor(sv.idx);
        energyStrip.set(sv.energySlots, sv.energyRevealed, pc); playsStrip.set(sv.playsSlots, sv.playsRevealed, pc);
        boolean t = a != null && Io.KIND_TRACK.equals(a.kind) && a.ids != null && mine();
        energyStrip.setPick(t && a.ids.contains("energy") ? choose(a.ids.indexOf("energy")) : null);
        playsStrip.setPick(t && a.ids.contains("plays") ? choose(a.ids.indexOf("plays")) : null);
        res.add(energyStrip).width(W - 12).height(34).padTop(6).row();
        res.add(playsStrip).width(W - 12).height(34).padTop(6).padBottom(6);
    }
    private Runnable choose(final int i) { return new Runnable() { public void run() { sel = i; rebuild(); } }; }

    private void growth(Io.Ask a) {
        tracks(a);
        boolean track = Io.KIND_TRACK.equals(a.kind);
        int n = a.labels.size(), rows = (n + 1) / 2;
        float room = bodyH - 86 - 30, h = Math.min(track ? 76 : 108, (room - 8 * (rows - 1)) / rows);
        Table grid = new Table();
        for (int i = 0; i < n; i++) {
            grid.add(tile(a, i)).width((W - 8) / 2).height(h).padRight(i % 2 == 0 ? 8 : 0).padBottom(i / 2 < rows - 1 ? 8 : 4);
            if (i % 2 == 1) grid.row();
        }
        body.add(grid).width(W).left().row();
        String note = track ? a.prompt : "";
        List<Integer> lands = sel >= 0 && a.lands != null ? a.lands.get(sel) : null;
        if (lands != null && !lands.isEmpty()) { note = "꿈조각을 놓을 수 있는 땅 " + lands.size() + "곳"; app.hintLands(lands); }
        Label l = Ui.label(theme, note, "small", Theme.HIGHLIGHT); l.setAlignment(Align.center);
        body.add(l).width(W).height(24);
        buttons(a.skipLabel, a.skipLabel == null ? null : answer(-1), sel < 0 ? "위에서 하나를 고르세요" : track ? "여기서 꺼내기" : "이걸로 성장", sel < 0 ? null : answer(sel));
    }

    /** 성장 타일: 동작마다 그림 + 짧은 글 */
    private Table tile(Io.Ask a, final int i) {
        boolean on = sel == i;
        Table t = new Table(); t.left();
        t.setBackground(theme.box(on ? Theme.SELECTED : Theme.PANEL_LIGHT, on ? Theme.HIGHLIGHT : Theme.LINE, 10, on ? 3 : 1.5f));
        for (String part : a.labels.get(i).split(", ")) {
            String s = part.trim();
            String img = s.contains("회수") ? "act_reclaim" : s.startsWith("카드") || s.contains("새 카드") || s.contains("능력") ? "act_card"
                    : s.startsWith("꿈조각") ? "presence_" + Math.min(2, Math.max(0, snap.current)) : s.startsWith("에너지") ? "act_energy" : null;
            TextureRegion r = img == null ? null : theme.image(img);
            Table row = new Table(); row.left();
            if (r != null) row.add(new Image(r)).size(26).padRight(10);
            Label txt = Ui.label(theme, s.replaceAll(": .*\\(그대로\\) \\+ 매 ", ": ").replace("꿈조각 놓기(", "꿈조각 · ").replace(")", "").replace("버린 카드 1장 회수", "카드 1장 회수"), "default", null);
            float room = (W - 8) / 2 - 24 - (r != null ? 36 : 0);
            if (txt.getPrefWidth() > room) { txt.setStyle(theme.skin.get("small", Label.LabelStyle.class)); txt.setWrap(true); row.add(txt).width(room).left(); } // 길면 작은 글꼴로 줄바꿈
            else row.add(txt).left();
            t.add(row).left().pad(3, 14, 3, 6).row();
        }
        if (rec == i) { Table c = Ui.chip(theme, "추천", Theme.HIGHLIGHT, Theme.INK); t.addActor(c); c.pack(); c.setPosition((W - 8) / 2 - c.getWidth() - 8, 8); }
        t.setTouchable(Touchable.enabled);
        t.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (Ui.clickSound != null) Ui.clickSound.run(); sel = i; rebuild(); } });
        return t;
    }

    // ---- 카드
    private List<HandRow.Item> items(boolean live) {
        List<HandRow.Item> list = new ArrayList<>(); Snapshot.SpiritView sv = spirit();
        if (sv == null) return list;
        Io.Ask a = live && mine() ? req.ask : null;
        if (a != null && Io.KIND_ORDER.equals(a.kind)) { // 해결할 능력(낸 카드·선천 능력)만
            for (int i = 0; i < a.cards.size(); i++) { HandRow.Item it = new HandRow.Item(a.cards.get(i)); it.usable = true; tag(it, i); list.add(it); }
            return list;
        }
        for (Snapshot.CardView c : sv.played) { HandRow.Item it = new HandRow.Item(c); it.played = true; it.mark = "낸 카드"; it.markColor = Color.valueOf("2c6b40"); list.add(it); }
        boolean ask = a != null && Io.KIND_CARD.equals(a.kind);
        for (Snapshot.CardView c : sv.hand) {
            HandRow.Item it = new HandRow.Item(c);
            int i = ask ? a.ids.indexOf(c.id) : -1;
            it.usable = i >= 0 || !live;
            if (i >= 0) { if (a.notes != null) it.mark = a.notes.get(i); tag(it, i); }
            else if (c.cost > sv.energy && sv.income > 0) { it.mark = (c.cost - sv.energy + sv.income - 1) / sv.income + "턴 뒤"; it.markColor = Theme.INK_DIM; } // 에너지를 모으면 언제 낼 수 있는지
            list.add(it);
        }
        return list;
    }
    private void tag(HandRow.Item it, int i) { if (rec == i) { it.mark = "추천"; it.markColor = Color.valueOf("9a6a10"); } }

    private void handBody(boolean live) {
        List<HandRow.Item> list = items(live);
        boolean has = false; for (HandRow.Item it : list) if (it.card.id.equals(selCard)) has = true;
        if (!has) { selCard = null; for (HandRow.Item it : list) if (it.usable && live) { selCard = it.card.id; break; } }
        if (list.isEmpty()) { heading("손패가 비었어요"); return; }
        hand.set(list, live ? selCard : null, W, bodyH - 44 - 6);
        body.add(hand).width(W).height(bodyH - 44 - 6).top();
    }

    private void cards(Io.Ask a) {
        resources(); handBody(true);
        int i = selCard == null ? -1 : cardIndex(selCard), undo = selCard == null ? -1 : cardIndex(Game.CANCEL + selCard);
        if (i >= 0 && a.lands != null && i < a.lands.size()) app.hintLands(a.lands.get(i)); // 이 카드를 쓸 수 있는 땅
        if (!mine()) { buttons(null, null, "다른 수호자의 차례예요", null); return; }
        if (Io.KIND_DONE.equals(a.kind)) {
            buttons(undo >= 0 ? "내기 취소" : null, undo >= 0 ? answer(undo) : null, "턴 넘기기", answer(0));
        } else if (Io.KIND_ORDER.equals(a.kind)) {
            buttons(a.skipLabel, a.skipLabel == null ? null : answer(-1), "이 능력 쓰기", i >= 0 ? answer(i) : null);
        } else {
            String skip = a.skipLabel == null ? null : "그만";
            if (undo >= 0) buttons(skip, answer(-1), "내기 취소", answer(undo));
            else buttons(skip, answer(-1), i >= 0 ? "이 카드 내기" : selCard == null ? "더 낼 카드가 없어요" : "에너지가 모자라요", i >= 0 ? answer(i) : null);
        }
    }

    // ---- 땅: 왼쪽에 쓰는 카드, 오른쪽에 그 땅의 결과
    private void land(Io.Ask a) {
        resources();
        float h = bodyH - 44 - 6, cw = 0;
        Snapshot.SpiritView sv = spirit(); Snapshot.CardView card = null;
        if (sv != null && a.previewTitle != null) for (Snapshot.CardView c : sv.played) if (c.name.equals(a.previewTitle)) card = c;
        Table row = new Table(); row.left().top();
        if (card != null) {
            cw = 172; final Snapshot.CardView fc = card;
            CardView cv = new CardView(theme, card, cw, h, false, false, null, null);
            cv.setTouchable(Touchable.enabled);
            cv.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.zoomCard(fc); } });
            row.add(cv).width(cw).height(h).padRight(16);
        }
        float rw = W - cw - (card != null ? 16 : 0) - 12;
        Table right = new Table(); right.top().left();
        String title = a.previewTitle, prompt = IslandApp.named(a.prompt.trim(), snap); if (prompt.endsWith(":")) prompt = prompt.substring(0, prompt.length() - 1);
        boolean place = "꿈조각 놓기".equals(title), spread = "얼룩 번짐".equals(title);
        right.add(Ui.wrap(theme, card == null && title != null && !place && !spread ? title + "\n" + prompt : prompt, "small", Theme.TEXT_DIM)).width(rw).left().padTop(4).row();
        String main;
        if (sel >= 0 && sel < a.keys.size()) {
            right.add(Ui.label(theme, a.names != null ? a.names.get(sel) : "땅 " + a.keys.get(sel), "headBig", null)).left().padTop(2).padBottom(4).row();
            Table rows = new Table(); rows.top().left();
            if (a.previews != null) for (String part : a.previews.get(sel).split(" · ")) {
                String t = part.trim(); if (t.isEmpty()) continue;
                Color c = t.contains("파괴") && !t.contains("꿈조각") || t.contains("막음") || t.contains("안 생김") ? Theme.GOOD
                        : t.contains("얼룩 생김") || t.contains("그대로 일어남") || t.contains("희생") || t.contains("꿈조각 1개 파괴") || t.contains("또 번짐") ? Color.valueOf("ff9a94") : Theme.TEXT;
                rows.add(Ui.wrap(theme, t, "default", c)).width(rw - 14).left().padTop(4).row();
            }
            ScrollPane sp = new ScrollPane(rows, theme.skin, "bar"); sp.setScrollingDisabled(true, false); sp.setFadeScrollBars(false);
            right.add(sp).width(rw).growY().top().left().row();
            right.add(Ui.label(theme, "다른 땅을 누르면 바뀌어요", "small", Theme.HIGHLIGHT)).left();
            main = place ? "여기에 놓기" : spread ? "여기로" : "여기에 쓰기";
        } else {
            right.add(Ui.wrap(theme, "지도에서 빛나는 땅\n" + a.keys.size() + "곳 중 하나를 누르세요", "default", Theme.HIGHLIGHT)).width(rw).left().padTop(10);
            main = "땅을 고르세요";
        }
        row.add(right).width(rw).height(h);
        body.add(row).width(W - 12).left();
        String skip = a.skipLabel == null ? null : a.skipLabel.length() > 8 ? "안 쓰기" : a.skipLabel;
        buttons(skip, skip == null ? null : answer(-1), main, sel >= 0 ? answer(sel) : null);
    }

    // ---- 그 밖의 선택지 목록 (이벤트, 피해 나누기 등): 누르면 바로
    private void list(Io.Ask a) {
        boolean end = GdxIo.KIND_END.equals(a.kind);
        if (end) { heading(a.prompt); buttons(null, null, a.labels.get(0), answer(0)); return; }
        Label head = Ui.wrap(theme, IslandApp.named(a.prompt, snap).replaceAll(":\\s*$", ""), "default", Theme.HIGHLIGHT);
        Table in = new Table(); in.top();
        in.add(head).width(W - 28).left().pad(6, 6, 8, 6).row();
        for (int i = 0; i < a.labels.size(); i++) {
            TextButton b = Ui.button(theme, IslandApp.named(Ui.noAdj(a.labels.get(i)), snap), rec == i ? "recommended" : "choice", answer(i));
            Ui.font(b, theme.normal);
            b.getLabel().setWrap(true); b.getLabel().setAlignment(Align.left); b.getLabelCell().pad(9, 14, 9, 14);
            in.add(b).width(W - 16).minHeight(50).padBottom(7).row();
        }
        ScrollPane sp = new ScrollPane(in, theme.skin, "bar"); sp.setScrollingDisabled(true, false); sp.setFadeScrollBars(false);
        body.add(sp).width(W).height(bodyH - 2);
        buttons(a.skipLabel, a.skipLabel == null ? null : answer(-1), null, null);
    }
}
