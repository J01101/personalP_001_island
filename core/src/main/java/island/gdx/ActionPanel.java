package island.gdx;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.TimeUtils;

import island.engine.Game;
import island.engine.Io;
import island.engine.Snapshot;

/**
 * 화면 아래 고정 칸. 모든 선택은 여기서 하고 지도를 덮지 않는다. 높이가 늘 같아서 지도 크기도 바뀌지 않는다.
 *
 *  ┌ 단계 줄    성장 → 카드 → 빠름 → 앨리스 → 느림 (StepLine)
 *  ├ 자원 줄    에너지, 낼 카드, 선천 능력마다 단계와 다음 단계까지 모자란 원소 (성장 때는 트랙 두 줄)
 *  ├ 버튼 줄    추천, 되돌리기, 건너뛰기, 주 버튼(하나)
 *  └ 본문      성장 타일 / 손패 / 고른 카드 + 땅 결과 / 앨리스의 차례 결과 / 선택지 목록. 카드는 늘 화면 맨 아래
 *
 * 한 손(엄지)으로 하는 화면: 카드가 맨 아래, 버튼은 그 위.
 * 모든 선택은 같은 규칙: 한 번 누르면 고르고, 같은 곳을 다시 누르면 결정. 건너뛰기·안 쓰기도 다시 눌러 확정한다.
 * 카드를 저절로 올리거나 고르지 않는다. 낸 카드도 쓸지 말지는 언제나 플레이어가 정한다
 * (넘어간 단계는 되돌릴 수 없으므로 한 번에 끝나는 선택은 두지 않는다).
 */
class ActionPanel extends Table {
    static final float W = Ui.VW - 16;
    /** 자원 줄 높이 */
    private static final float RES = 38;
    private final Theme theme; private final IslandApp app;
    private final Table stepper = new Table(), res = new Table(), body = new Table(), bar = new Table();
    private final TrackStrip energyStrip, playsStrip;
    private final TextButton hintBtn, undoBtn;
    private final HandRow hand;
    /** 버튼 줄 높이 */
    private static final float BAR = 70;
    private float bodyH; private final Table mid = new Table();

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
        bodyH = lay.panelH - 2 - StepLine.H - BAR;
        mid.top();
        mid.add(res).width(W).minHeight(RES).row();
        bar.setBackground(theme.tint(Theme.PANEL)); bar.pad(4, 8, 6, 8);
        mid.add(bar).width(Ui.VW).height(BAR).row();
        mid.add(body).width(W).growY().top();
        add(mid).growX().height(bodyH + BAR).row();
        energyStrip = new TrackStrip(theme, "에너지", Theme.ENERGY);
        playsStrip = new TrackStrip(theme, "카드 수", Theme.PLAYS);
        Runnable info = new Runnable() { public void run() { app.showTracksHelp(); } };
        energyStrip.setInfo(info); playsStrip.setInfo(info);
        hintBtn = Ui.button(theme, "추천", new Runnable() { public void run() { app.showHint(); } });
        undoBtn = Ui.button(theme, "되돌리기", new Runnable() { public void run() { app.undo(); } });
        hand = new HandRow(theme, new HandRow.Listener() {
            @Override public void select(HandRow.Item it) { endAsked = false; selCard = it.card.id; rebuild(); }
            @Override public void zoom(HandRow.Item it) { app.zoomCard(it.card); }
            @Override public void aim(HandRow.Item it) { hintFor(it == null ? selCard : it.card.id); }
            @Override public void act(HandRow.Item it) {
                if (!settled()) return;
                int i = cardIndex(it.card.id); if (i < 0) i = cardIndex(Game.CANCEL + it.card.id);
                if (i >= 0) { if (Io.KIND_CARD.equals(req.ask.kind)) app.cardMoved(); app.answer(req, i); } else { selCard = it.card.id; rebuild(); }
            }
        });
        // 앨리스의 차례 결과: 버튼까지 가지 않고 글 아무 데나 눌러도 계속
        body.setTouchable(Touchable.enabled);
        body.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (result != null && settled()) continueResult(); } });
        clearAll();
    }

    /** 새 질문이 뜬 직후의 누르기는 무시한다: 두 번 연달아 누른 손가락이 다음 질문까지 답하지 않게 */
    private long shownAt; private static final long SETTLE_MS = 350;
    private boolean settled() { return TimeUtils.millis() - shownAt >= SETTLE_MS; }
    private Runnable quick(final int i) { return new Runnable() { public void run() { if (settled()) app.answer(req, i); } }; }
    /** 성장·트랙·목록: 처음 누르면 고르기, 고른 것을 다시 누르면 결정 */
    void pick(int i) {
        if (!settled() || i < 0) return;
        if (sel == i) { app.answer(req, i); return; }
        sel = i; endAsked = false; rebuild();
        if (Io.KIND_REGION.equals(req.ask.kind)) app.regionPicked(req.ask.ids.get(i));
    }
    /** 건너뛰기·턴 넘기기: 한 번 더 눌러야 넘어간다 */
    private Runnable twice() {
        return endAsked ? quick(-1) : new Runnable() { public void run() { selCard = null; sel = -1; endAsked = true; shownAt = TimeUtils.millis(); rebuild(); } };
    }
    private String twiceText(String t, String armed) { return endAsked ? armed : t; }

    // ---------------------------------------------------------------- 말풍선(Coach)이 가리킬 자리. 화면에 없으면 null
    private final List<Table> tiles = new ArrayList<>(); private TextButton mainBtn;
    int picked() { return locked ? -1 : sel; }
    String pickedCard() { return locked ? null : selCard; }
    Rectangle choiceSpot(int i) { return i < tiles.size() ? Ui.spot(tiles.get(i), 0) : null; }
    Rectangle trackSpot() { Rectangle a = Ui.spot(energyStrip, 2), b = Ui.spot(playsStrip, 2); return a == null || b == null ? null : a.merge(b); }
    Rectangle cardSpot(String id) { return hand.getStage() == null ? null : hand.spot(id); }
    Rectangle handSpot() { return Ui.spot(hand, 0); }
    Rectangle mainSpot() { return Ui.spot(mainBtn, 0); }

    // ---------------------------------------------------------------- 밖에서 부르는 것
    /** 화면 높이가 바뀌었을 때 (전체화면 켜기·끄기). 고르던 것은 그대로 둔다 */
    void setPanelHeight(float h) { bodyH = h - 2 - StepLine.H - BAR; getCell(mid).height(bodyH + BAR); invalidateHierarchy(); rebuild(); }
    void clearAll() { snap = null; req = null; result = null; feed.clear(); rebuild(); }

    /** 새 질문 */
    void show(Snapshot s, GdxIo.Request r, int view) {
        snap = s; req = r; this.view = view; locked = false; endAsked = false; sel = -1; rec = -2; listAt = 0; feed.clear(); shownAt = TimeUtils.millis();
        selCard = null; // 새 질문은 아무 카드도 올리지 않은 채로 시작한다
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
    void showResult(String title, List<String> lines, Runnable next) { resultTitle = title; result = lines; afterResult = next; shownAt = TimeUtils.millis(); rebuild(); }
    boolean hasResult() { return result != null; }
    void clearResult() { result = null; afterResult = null; }
    void continueResult() {
        if (result == null) return;
        Runnable n = afterResult; clearResult(); rebuild();
        if (n != null) n.run();
    }

    /** 지도에서 땅을 눌렀을 때: 그 땅을 고른 상태로. 이미 고른 땅이면 true (= 바로 쓰기) */
    boolean selectLand(int idx) { if (sel == idx) return true; sel = idx; endAsked = false; rebuild(); return false; }

    /** 추천: 그 선택지를 고른 상태로 하고 표시만 한다 (확정은 직접) */
    void recommend(int b) {
        if (req == null) return;
        rec = b;
        String k = req.ask.kind;
        if (b >= 0 && (Io.KIND_CARD.equals(k) || Io.KIND_ORDER.equals(k)) && req.ask.ids != null) selCard = req.ask.ids.get(b);
        else if (b >= 0 && (Io.KIND_GROWTH.equals(k) || Io.KIND_TRACK.equals(k) || Io.KIND_LAND.equals(k) || listed(k))) sel = b;
        rebuild();
    }

    /** 이번 판에 남은 추천 횟수 */
    void setHints(int left) { hints = left; hintBtn.setText("추천\n" + left + "번"); }
    private int hints = UseLimit.HINTS;
    void setUndo(int left, boolean enabled) { undoBtn.setText("되돌리기\n" + left + "번"); undoBtn.setDisabled(!enabled); }

    // ---------------------------------------------------------------- 그리기
    private Snapshot.SpiritView spirit() { return snap == null || snap.spirits.isEmpty() ? null : snap.spirits.get(Math.min(view, snap.spirits.size() - 1)); }
    private boolean mine() { return snap != null && view == snap.current; }
    private int cardIndex(String id) { return req == null || locked || req.ask.ids == null || !mine() ? -1 : req.ask.ids.indexOf(id); }

    /** 땅을 고르는 동안 왼쪽에 놓인, 지금 쓰는 카드 */
    private CardView using;
    /** 답 i 를 정하면 쓰이는 카드 그림: 땅을 골랐거나, 땅 없이 수호자에게 쓰는 카드를 골랐을 때. 아니면 null */
    CardView cast(int i) {
        if (req == null || locked || i < 0) return null;
        if (Io.KIND_LAND.equals(req.ask.kind)) return using;
        if (Io.KIND_ORDER.equals(req.ask.kind) && req.ask.cards != null && toSpirit(req.ask.cards.get(i))) return hand.view(req.ask.cards.get(i).id);
        return null;
    }
    static boolean toSpirit(Snapshot.CardView c) { return "수호자 대상".equals(c.range); }

    private void rebuild() {
        using = null; tiles.clear(); mainBtn = null;
        stepper.clear(); res.clear(); body.clearChildren(); /* clear() 는 누르기까지 지운다 */ bar.clear(); body.top(); resShown = false;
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
            buttons(a.skipLabel, a.skipLabel == null ? null : twice(), "카드 보기", new Runnable() { public void run() { app.openPick(); } });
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

    /** 자원 줄: 에너지(수입) · 더 낼 수 있는 카드 · 선천 능력. 누르면 수호자 상태 창 */
    private void resources() {
        Snapshot.SpiritView sv = spirit();
        if (sv == null) return;
        resShown = true;
        Table t = new Table(); t.setTouchable(Touchable.enabled);
        t.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.toggleInfo(InfoOverlay.SPIRIT); } });
        t.add(Ui.label(theme, "에너지", "small", Theme.TEXT_DIM)).padRight(5);
        t.add(Ui.label(theme, String.valueOf(sv.energy), "headBig", Theme.GOLD)).padRight(4);
        t.add(Ui.label(theme, "+" + sv.income, "small", Theme.TEXT_DIM)).padRight(14);
        // 카드를 고르는 중이면 더 낼 수 있는 장수, 아니면 이번 턴에 낸 장수
        Matcher m = req != null && !locked && mine() && Io.KIND_CARD.equals(req.ask.kind) ? LEFT.matcher(req.ask.prompt) : null;
        boolean left = m != null && m.find();
        t.add(Ui.label(theme, left ? "낼 카드" : "낸 카드", "small", Theme.TEXT_DIM)).padRight(5);
        t.add(Ui.label(theme, left ? m.group(1) : String.valueOf(sv.played.size()), "headBig", Theme.GOLD));
        t.add(innates(sv)).growX().minWidth(0).padLeft(12);
        res.add(t).growX().height(RES).pad(0, 6, 0, 6);
    }
    private static final Pattern LEFT = Pattern.compile("남은 사용 횟수 (\\d+)");
    /** 선천 능력마다 한 줄: 이름, 지금 단계, 다음 단계까지 모자란 원소. 낼 카드를 올리면 그 카드를 냈을 때로 ("1→2단계") */
    private Table innates(Snapshot.SpiritView sv) {
        Table t = new Table(); t.right(); List<Snapshot.InnateView> then = sv.innateViews;
        if (selCard != null && cardIndex(selCard) >= 0) for (Snapshot.CardView c : sv.hand) if (c.id.equals(selCard) && c.innatesIf != null) then = c.innatesIf;
        for (int i = 0; i < then.size(); i++) {
            Snapshot.InnateView iv = then.get(i); int now = sv.innateViews.get(i).levels; boolean up = iv.levels > now;
            Table row = new Table(); row.right();
            Label name = Ui.label(theme, iv.name, "tiny", iv.levels > 0 ? Theme.TEXT : Theme.TEXT_DIM); name.setEllipsis(true); name.setAlignment(Align.right);
            row.add(name).growX().minWidth(0).padRight(6);
            row.add(Ui.label(theme, (up ? now + "→" : "") + iv.levels + "단계", "tinyBold", up ? Theme.GOOD : iv.levels > 0 ? Theme.HIGHLIGHT : Theme.TEXT_DIM));
            boolean more = iv.levels < iv.req.size();
            if (more) for (String e : iv.lack.get(iv.levels).split(" ")) { // 다음 단계까지: 원소 그림 + 모자란 수
                String el = e.replaceAll("\\d+$", ""); TextureRegion r = CardView.elementImage(theme, el);
                if (r != null) row.add(new Image(r)).size(16).padLeft(6);
                row.add(Ui.label(theme, (r == null ? el : "") + e.substring(el.length()), "tiny", Theme.TEXT)).padLeft(r == null ? 6 : 1);
            }
            if (more) row.add(Ui.label(theme, "부족", "tiny", Theme.TEXT_DIM)).padLeft(4);
            t.add(row).growX().height(RES / 2).row();
        }
        return t;
    }

    private void heading(String text) {
        String t = text == null ? "" : text.trim(); if (t.endsWith(":")) t = t.substring(0, t.length() - 1);
        Label l = Ui.wrap(theme, t, "default", Theme.HIGHLIGHT);
        body.add(l).width(W - 12).left().pad(4, 6, 6, 6).row();
    }

    private boolean mainCalm, endAsked;
    /** 이번에 그린 화면에 자원 줄이 있는지 */
    private boolean resShown;
    /** 버튼 줄. mainAct 가 null 이면 주 버튼은 잠김 (글만) */
    private void buttons(String skip, Runnable skipAct, String main, Runnable mainAct) {
        boolean ask = req != null && !locked && result == null && !req.pause && !GdxIo.KIND_END.equals(req.ask.kind);
        hintBtn.setDisabled(!ask || hints <= 0 && rec == -2 || !mine() && snap != null && snap.current >= 0);
        bar.add(hintBtn).width(76).growY().padRight(6);
        bar.add(undoBtn).width(88).growY().padRight(6);
        if (skip != null) {
            TextButton b = Ui.button(theme, endAsked ? skip + " 확정" : skip, rec == -1 || endAsked ? "recommended" : "skip", skipAct);
            b.getLabel().setWrap(true); b.getLabelCell().width(96);
            bar.add(b).width(108).growY().padRight(6);
        }
        if (main != null) {
            TextButton b = Ui.button(theme, main, mainCalm ? "default" : "primary", mainAct != null ? mainAct : new Runnable() { public void run() { } });
            b.setDisabled(mainAct == null);
            if (mainAct == null || main.length() > 9) Ui.font(b, mainAct == null ? theme.small : theme.head);
            if (mainAct == null) b.getLabel().setColor(Theme.TEXT_DIM);
            b.getLabel().setWrap(true);
            bar.add(b).grow().minWidth(0); mainBtn = b;
        } else if (growing() && spirit() != null && !resShown) { // 트랙이 자원 줄 자리를 쓰는 동안: 지금 가진 에너지는 여기에
            Snapshot.SpiritView sv = spirit(); Table t = new Table();
            t.add(Ui.label(theme, "지금 에너지", "small", Theme.TEXT_DIM)).padRight(6);
            t.add(Ui.label(theme, String.valueOf(sv.energy), "headBig", Theme.GOLD)).padRight(4);
            t.add(Ui.label(theme, "+" + sv.income, "small", Theme.TEXT_DIM));
            bar.add(t).grow();
        } else bar.add().grow();
        mainCalm = false;
    }

    // ---- 연출 중 / 결과
    private void lockedBody() {
        if ("invader".equals(snap.phase)) {
            resources(); body.padTop(4);
            int from = Math.max(0, feed.size() - (int) ((bodyH - RES - 10) / 40));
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
        } else if ("growth".equals(snap.phase)) { tracks(null); peekHand(peekH()); }
        else { resources(); handBody(false); }
        buttons(null, null, null, null);
    }

    private void resultBody() {
        resources();
        Table in = new Table(); in.top().left();
        NoticePopup.styled(theme, in, result, W - 28, resultTitle);
        ScrollPane sp = new ScrollPane(in, theme.skin, "bar"); sp.setScrollingDisabled(true, false); sp.setFadeScrollBars(false);
        Label t = Ui.label(theme, resultTitle, "head", null);
        body.add(t).left().pad(6, 6, 4, 6).row();
        body.add(sp).width(W - 8).height(bodyH - RES - 52).top().left();
        buttons(null, null, "계속", new Runnable() { public void run() { continueResult(); } });
    }

    // ---- 성장
    private void tracks(Io.Ask a) {
        Snapshot.SpiritView sv = spirit(); if (sv == null) return;
        Color pc = Theme.spiritColor(sv.idx);
        energyStrip.set(sv.energySlots, sv.energyRevealed, pc); playsStrip.set(sv.playsSlots, sv.playsRevealed, pc);
        TrackStrip.sameSize(energyStrip, playsStrip);
        boolean t = a != null && Io.KIND_TRACK.equals(a.kind) && a.ids != null && mine();
        energyStrip.setPick(t && a.ids.contains("energy") ? picker(a.ids.indexOf("energy")) : null);
        playsStrip.setPick(t && a.ids.contains("plays") ? picker(a.ids.indexOf("plays")) : null);
        res.add(energyStrip).width(W - 12).height(34).padTop(6).row();
        res.add(playsStrip).width(W - 12).height(34).padTop(6).padBottom(6);
    }

    private Runnable picker(final int i) { return new Runnable() { public void run() { pick(i); } }; }
    /** 성장 타일 높이 */
    private float tileH() { return bodyH > 340 ? 64 : 52; }
    /** 성장 중 화면 맨 아래에 내미는 손패 높이. 성장 단계 내내 같아서 카드가 움직이지 않는다 */
    private float peekH() { return bodyH - 86 - 2 * (tileH() + 6) - 2; }
    /** 지금 가진 카드를 보며 고르도록 손패(뒤에는 버린 카드)를 윗부분만 내민다 */
    private void peekHand(float h) {
        List<HandRow.Item> list = peekItems(spirit());
        if (h < 60 || list.isEmpty()) return;
        body.add().expandY().row();
        hand.peek(list, W, h);
        body.add(hand).width(W).height(h).bottom().row();
    }
    static List<HandRow.Item> peekItems(Snapshot.SpiritView sv) {
        List<HandRow.Item> list = new ArrayList<>(); if (sv == null) return list;
        for (Snapshot.CardView c : sv.hand) { HandRow.Item it = new HandRow.Item(c); it.usable = true; list.add(it); }
        for (Snapshot.CardView c : sv.discard) { HandRow.Item it = new HandRow.Item(c); it.discard = true; it.mark = "버림"; it.markColor = Theme.INK_DIM; list.add(it); }
        return list;
    }
    private boolean growing() { return snap != null && "growth".equals(snap.phase); }

    private void growth(Io.Ask a) {
        tracks(a);
        boolean track = Io.KIND_TRACK.equals(a.kind);
        int n = a.labels.size(), rows = (n + 1) / 2;
        float room = bodyH - 86, h = tileH();
        Table grid = new Table();
        for (int i = 0; i < n; i++) {
            Table t = tile(a, i); tiles.add(t);
            grid.add(t).width((W - 8) / 2).height(h).padRight(i % 2 == 0 ? 8 : 0).padBottom(i / 2 < rows - 1 ? 6 : 2);
            if (i % 2 == 1) grid.row();
        }
        body.add(grid).width(W).left().row();
        String note = track ? a.prompt : null;
        List<Integer> lands = sel >= 0 && a.lands != null ? a.lands.get(sel) : null;
        if (lands != null && !lands.isEmpty()) { app.hintLands(lands); }
        room -= rows * (h + 6);
        if (note != null) { Label l = Ui.label(theme, note, "small", Theme.HIGHLIGHT); l.setAlignment(Align.center); body.add(l).width(W).height(24).row(); room -= 24; }
        peekHand(Math.min(peekH(), room - 2));
        buttons(a.skipLabel, a.skipLabel == null ? null : twice(), null, null);
    }

    /** 성장 타일: 동작마다 그림 + 짧은 글 */
    private Table tile(Io.Ask a, final int i) {
        boolean on = sel == i;
        Table t = new Table(); t.left();
        t.setBackground(theme.box(on ? Theme.SELECTED : Theme.PANEL_LIGHT, on ? Theme.HIGHLIGHT : Theme.LINE, 10, on ? 3 : 1.5f));
        for (String part : a.labels.get(i).split(", ")) {
            String s = part.trim();
            String img = s.contains("막기") ? "act_noattack" : s.contains("회수") ? "act_reclaim" : s.startsWith("카드") || s.contains("새 카드") || s.contains("능력") ? "act_card"
                    : s.startsWith("꿈조각") ? "presence_" + Math.min(2, Math.max(0, snap.current)) : s.startsWith("에너지") ? "act_energy" : null;
            TextureRegion r = img == null ? null : theme.image(img);
            Table row = new Table(); row.left();
            if (r != null) row.add(new Image(r)).size(22).padRight(10);
            Label txt = Ui.label(theme, s.replaceAll(": .*\\(그대로\\) \\+ 매 ", ": ").replace("에너지: 수입 ", "에너지 ").replaceAll("카드 수: (\\d+)장 → (\\d+)장", "카드 수 $1 → $2").replace("꿈조각 놓기(", "꿈조각 · ").replace(")", "").replace("버린 카드 1장 회수", "카드 1장 회수"), "default", null);
            float room = (W - 8) / 2 - 24 - (r != null ? 36 : 0);
            if (txt.getPrefWidth() > room) { txt.setStyle(theme.skin.get("small", Label.LabelStyle.class)); txt.setWrap(true); row.add(txt).width(room).left(); } // 길면 작은 글꼴로 줄바꿈
            else row.add(txt).left();
            t.add(row).left().height(tileH() > 60 ? 28 : 23).padLeft(14).padRight(6).row();
        }
        if (on || rec == i) {
            Table c = on ? Ui.chip(theme, "확정", Theme.PRIMARY, Color.WHITE) : Ui.chip(theme, "추천", Theme.HIGHLIGHT, Theme.INK);
            t.addActor(c); c.pack(); c.setPosition((W - 8) / 2 - c.getWidth() - 7, tileH() < 60 ? tileH() - c.getHeight() - 4 : (tileH() - c.getHeight()) / 2);
        }
        t.setTouchable(Touchable.enabled);
        t.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (Ui.clickSound != null) Ui.clickSound.run(); pick(i); } });
        return t;
    }

    // ---- 카드
    private List<HandRow.Item> items(boolean live) {
        List<HandRow.Item> list = new ArrayList<>(); Snapshot.SpiritView sv = spirit();
        if (sv == null) return list;
        Io.Ask a = live && mine() ? req.ask : null;
        if (a != null && Io.KIND_ORDER.equals(a.kind)) { // 해결할 능력(낸 카드·선천 능력)만
            for (int i = 0; i < a.cards.size(); i++) { HandRow.Item it = new HandRow.Item(a.cards.get(i)); it.usable = true; it.action = "쓰기 확정"; tag(it, i); list.add(it); }
            return list;
        }
        for (Snapshot.CardView c : sv.played) { HandRow.Item it = new HandRow.Item(c); it.played = true; if (live && cardIndex(Game.CANCEL + c.id) >= 0) it.action = "내기 취소"; list.add(it); }
        boolean ask = a != null && Io.KIND_CARD.equals(a.kind);
        for (Snapshot.CardView c : sv.hand) {
            HandRow.Item it = new HandRow.Item(c);
            int i = ask ? a.ids.indexOf(c.id) : -1;
            it.usable = i >= 0 || !live;
            if (i >= 0) { it.action = "내기 확정"; if (a.notes != null) it.mark = a.notes.get(i); if (a.lands != null && i < a.lands.size() && a.lands.get(i).isEmpty() && !c.target.equals("수호자")) { it.mark = "지금 쓸 땅 없음"; it.markColor = Theme.INK_DIM; } tag(it, i); }
            else if (c.cost > sv.energy) { it.mark = (c.cost - sv.energy) + " 부족"; it.markColor = Theme.INK_DIM; }
            list.add(it);
        }
        return list;
    }
    private void tag(HandRow.Item it, int i) { if (rec == i) { it.mark = "추천"; it.markColor = Color.valueOf("9a6a10"); } }

    private void handBody(boolean live) {
        List<HandRow.Item> list = items(live);
        boolean has = false; for (HandRow.Item it : list) if (it.card.id.equals(selCard)) has = true;
        if (!has) selCard = null;
        if (list.isEmpty()) { heading("손패가 비었어요"); return; }
        hand.set(list, live ? selCard : null, W, bodyH - RES - 8);
        body.add(hand).width(W).height(bodyH - RES - 8).top();
    }

    /** 이 카드를 쓸 수 있는 땅을 지도에 노랗게 (null 이면 지움) */
    private void hintFor(String id) {
        if (req == null) return;
        int i = id == null ? -1 : cardIndex(id); List<List<Integer>> lands = req.ask.lands;
        app.hintLands(i >= 0 && lands != null && i < lands.size() ? lands.get(i) : null);
    }

    private void cards(Io.Ask a) {
        resources(); handBody(true);
        hintFor(selCard);
        if (!mine()) { buttons(null, null, "다른 수호자의 차례예요", null); return; }
        if (Io.KIND_ORDER.equals(a.kind)) { mainCalm = !endAsked; buttons(null, null, a.skipLabel == null ? null : twiceText(a.skipLabel, "안 쓰기 확정"), a.skipLabel == null ? null : twice()); return; }
        // 아직 낼 수 있는 카드가 있으면 눈에 덜 띄게. 카드를 냈거나 낼 것이 없으면 한 번에 넘기고, 낼 수 있는데 한 장도 안 냈을 때만 한 번 더 확인
        boolean done = Io.KIND_DONE.equals(a.kind), once = done || !spirit().played.isEmpty();
        mainCalm = !done && !endAsked;
        buttons(null, null, !done && a.skipLabel == null ? null : once ? "턴 넘기기" : twiceText("턴 넘기기", "턴 넘기기 확정"), done ? quick(0) : once ? quick(-1) : twice());
    }

    // ---- 땅: 왼쪽에 쓰는 카드, 오른쪽에 그 땅의 결과
    private void land(Io.Ask a) {
        resources();
        float mini = growing() && "꿈조각 놓기".equals(a.previewTitle) ? peekH() : 0; // 성장 중 꿈조각 놓기: 손패도 같이
        float h = bodyH - RES - 10 - (mini > 0 ? mini + 4 : 0), cw = 0;
        Snapshot.SpiritView sv = spirit(); Snapshot.CardView card = null;
        if (sv != null && a.previewTitle != null) for (Snapshot.CardView c : sv.played) if (c.name.equals(a.previewTitle)) card = c;
        if (card == null && a.previewTitle != null && req.using != null && a.previewTitle.endsWith(req.using.name)) card = req.using; // 선천 능력
        Table row = new Table(); row.left().top();
        if (card != null) {
            cw = 172; final Snapshot.CardView fc = card;
            CardView cv = new CardView(theme, card, cw, h, false, false, null, null);
            cv.setTouchable(Touchable.enabled);
            cv.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { app.zoomCard(fc); } });
            row.add(cv).width(cw).height(h).padRight(16);
            using = cv;
        }
        float rw = W - cw - (card != null ? 16 : 0) - 12;
        Table right = new Table(); right.top().left();
        String title = a.previewTitle, prompt = IslandApp.named(a.prompt.trim(), snap); if (prompt.endsWith(":")) prompt = prompt.substring(0, prompt.length() - 1);
        boolean place = "꿈조각 놓기".equals(title), spread = "얼룩 번짐".equals(title), effect = title != null && title.startsWith(Io.EFFECT);
        if (effect) { // 이벤트·혼란 카드: 무슨 효과인지 먼저
            right.add(Ui.wrap(theme, IslandApp.named(title.substring(Io.EFFECT.length()), snap), "head", null)).width(rw).left().padTop(4).row();
            prompt = prompt.replace("효과를 적용할", "적용할");
        }
        right.add(Ui.wrap(theme, card == null && title != null && !place && !spread && !effect ? title + "\n" + prompt : prompt, "small", Theme.TEXT_DIM)).width(rw).left().padTop(4).row();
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
            right.add(Ui.label(theme, "그 땅을 다시 누르면 확정", "small", Theme.HIGHLIGHT)).left();
            main = place ? "여기에 놓기" : effect ? "여기에 적용" : spread || a.previews == null ? "여기로" : "여기에 쓰기";
        } else {
            int far = 0; for (Snapshot.LandView l : snap.lands) if (l.past && a.keys.contains(l.id)) far++;
            right.add(Ui.wrap(theme, "노란 땅 " + a.keys.size() + "곳 중 하나를 누르세요", "default", Theme.HIGHLIGHT)).width(rw).left().padTop(10);
            if (far > 0) { right.row(); right.add(Ui.wrap(theme, far == a.keys.size() ? "지나온 지역의 땅이에요" : "지나온 지역에도 " + far + "곳. 지도의 노란 칸을 누르면 펼쳐져요", "small", Theme.TEXT_DIM)).width(rw).left().padTop(6); }
            main = null; // 고르기 전에는 버튼을 비워 둔다 (지도에서 누르면 됨)
        }
        row.add(right).width(rw).height(h);
        body.add(row).width(W - 12).left().row();
        if (mini > 0) peekHand(mini);
        String skip = a.skipLabel == null ? null : a.skipLabel.length() > 8 ? "안 쓰기" : a.skipLabel;
        buttons(skip, skip == null ? null : twice(), main, sel >= 0 ? answer(sel) : null);
    }

    // ---- 그 밖의 선택지 목록 (이벤트, 피해 나누기 등)
    private ScrollPane listSp; private float listAt;
    /** 목록으로 보여 주는 질문인가 */
    private static boolean listed(String kind) { return !Io.KIND_CARD.equals(kind) && !Io.KIND_ORDER.equals(kind) && !Io.KIND_PICK.equals(kind) && !Io.KIND_DONE.equals(kind); }
    private void list(Io.Ask a) {
        boolean end = GdxIo.KIND_END.equals(a.kind);
        resources();
        if (end) { heading(a.prompt); buttons(null, null, a.labels.get(0), answer(0)); return; }
        Label head = Ui.wrap(theme, IslandApp.named(a.prompt, snap).replaceAll(":\\s*$", ""), "default", Theme.HIGHLIGHT);
        Table in = new Table(); in.top();
        in.add(head).width(W - 28).left().pad(6, 6, 8, 6).row();
        for (int i = 0; i < a.labels.size(); i++) {
            final int n = i;
            TextButton b = Ui.button(theme, IslandApp.named(Ui.noAdj(a.labels.get(i)), snap), rec == i || sel == i ? "recommended" : "choice", new Runnable() { public void run() { listAt = listSp == null ? 0 : listSp.getScrollY(); pick(n); } });
            Ui.font(b, theme.normal);
            b.getLabel().setWrap(true); b.getLabel().setAlignment(Align.left); b.getLabelCell().pad(9, 14, 9, 14);
            if (sel == i) b.add(Ui.chip(theme, "확정", Theme.PRIMARY, Color.WHITE)).padRight(10);
            tiles.add(b);
            in.add(b).width(W - 16).minHeight(50).padBottom(7).row();
        }
        ScrollPane sp = new ScrollPane(in, theme.skin, "bar"); sp.setScrollingDisabled(true, false); sp.setFadeScrollBars(false);
        float mini = growing() && a.labels.size() <= 3 ? peekH() : 0; // 성장 중 선택: 손패도 같이
        body.add(sp).width(W).height(bodyH - RES - 8 - (mini > 0 ? mini + 4 : 0)).row();
        listSp = sp; sp.validate(); sp.setScrollY(listAt);
        if (sel >= 0 && Io.KIND_REGION.equals(a.kind)) { Table b = tiles.get(sel); sp.scrollTo(0, b.getY(), 1, b.getHeight()); } // 지도에서 고른 지역의 설명이 보이게
        sp.updateVisualScroll();
        if (mini > 0) peekHand(mini);
        buttons(a.skipLabel, a.skipLabel == null ? null : twice(), null, null);
    }
}
