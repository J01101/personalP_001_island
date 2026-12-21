package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import island.engine.Game;
import island.engine.Io;
import island.engine.Snapshot;

/** 손패 칸: 정령 이름·라운드 흐름 + 에너지 / 존재 트랙 그림 / 이번 턴 낼 카드 한 줄 / 부채꼴 손패. */
class HandPanel extends Table {
    static final Color ENERGY = Color.valueOf("f2c14e"), PLAYS = Color.valueOf("7fb2f0");
    private final Theme theme; private final IslandApp app;
    private final Table tabs = new Table();
    private final Label energy, summary;
    private final TrackStrip energyStrip, playsStrip;
    final FanHand fan = new FanHand();
    private com.badlogic.gdx.scenes.scene2d.ui.Cell<TrackStrip> energyCell, playsCell;
    private boolean tracksOpen = true;
    /** 트랙 두 줄 펼치기/접기 (지금은 늘 펼침) */
    private void setTracksOpen(boolean open) {
        if (energyCell == null || open == tracksOpen) return;
        tracksOpen = open;
        energyStrip.setVisible(open); playsStrip.setVisible(open);
        energyCell.height(open ? TrackStrip.H : 0).padTop(open ? 4 : 0);
        playsCell.height(open ? TrackStrip.H : 0).padTop(open ? 3 : 0);
        invalidateHierarchy();
    }

    HandPanel(Theme theme, final IslandApp app, Ui.Layout lay) {
        this.theme = theme; this.app = app;
        setBackground(theme.tint(Theme.PANEL_LIGHT));
        Table tabRow = new Table();
        tabRow.add(tabs).left();
        tabRow.add().expandX();
        energy = Ui.label(theme, "", "small", ENERGY);
        tabRow.add(energy).right();
        add(tabRow).width(Ui.CW).pad(4, 8, 0, 8).row();
        energyStrip = new TrackStrip(theme, "에너지", ENERGY);
        playsStrip = new TrackStrip(theme, "카드 수", PLAYS);
        Runnable info = new Runnable() { public void run() { app.showTracksHelp(); } };
        energyStrip.setInfo(info); playsStrip.setInfo(info);
        // 에너지·카드 수 트랙은 화면 높이와 상관없이 늘 보여 준다 (2026-12-17 사용자 요청)
        energyCell = add(energyStrip).width(Ui.CW).height(TrackStrip.H).left().pad(4, 8, 0, 8); row();
        playsCell = add(playsStrip).width(Ui.CW).height(TrackStrip.H).left().pad(3, 8, 0, 8); row();
        summary = new Label("", theme.skin, "small");
        summary.setEllipsis(true);
        add(summary).width(Ui.CW).left().pad(3, 8, 0, 8).row();
        fan.setListener(new FanHand.Listener() {
            @Override public void cardTapped(CardView c) { app.openHandCard(c); }
            @Override public boolean cardDropped(CardView c) { return app.dropHandCard(c); }
            @Override public void cardDragging(CardView c, boolean over) { app.dragHint(c, over); }
        });
        add(fan).growX();
    }

    /** 라운드 흐름에서 지금 단계 번호 (성장 0, 카드 1, 빠른 능력 2, 침략자 3, 느린 능력 4) */
    static int phaseIndex(String phase) {
        if (phase == null) return -1;
        switch (phase) {
            case "growth": return 0; case "play": return 1; case "fast": return 2; case "invader": return 3; case "slow": return 4;
            default: return -1;
        }
    }

    private Runnable pick(final GdxIo.Request r, final String id) {
        return new Runnable() { public void run() { app.answer(r, r.ask.ids.indexOf(id)); } };
    }

    void clearAll() {
        energyStrip.setPick(null); playsStrip.setPick(null);
        tabs.clear(); energy.setText(""); summary.setText("");
        energyStrip.set(new ArrayList<String>(), -1, Color.WHITE); playsStrip.set(new ArrayList<String>(), -1, Color.WHITE);
        fan.setCards(new ArrayList<CardView>());
    }

    /** 정령 탭, 트랙, 요약, 손패 카드를 다시 그린다. r 은 지금 질문 (카드 고르기면 낼 수 있는 카드를 밝게). */
    void update(Snapshot s, GdxIo.Request r, int view) {
        if (s == null || s.spirits.isEmpty()) { clearAll(); return; }
        tabs.clear();
        // 정령 이름 (여럿이면 눌러서 다른 정령 손패 보기) + 이번 라운드 흐름 (지금 단계 상자)
        final Snapshot.SpiritView vs = s.spirits.get(view);
        final int nSp = s.spirits.size();
        Table chip = new Table();
        chip.setBackground(theme.tint(Ui.dark(Theme.spiritColor(vs.idx), 0.42f)));
        chip.add(Ui.label(theme, vs.name.split(" ")[0], "small", Theme.spiritColor(vs.idx).cpy().lerp(Color.WHITE, 0.35f))).pad(1, 7, 1, nSp > 1 ? 3 : 7);
        if (nSp > 1) chip.add(Ui.label(theme, (vs.idx + 1) + "/" + nSp, "small", Theme.TEXT_DIM)).padRight(6); // 눌러서 다음 정령
        if (nSp > 1) {
            chip.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
            chip.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
                @Override public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent e, float x, float y) { app.selectSpirit((vs.idx + 1) % nSp); }
            });
        }
        tabs.add(chip).height(26).padRight(8);
        String[] steps = { "성장", "카드", "빠름", "앨리스", "느림" };
        int now = phaseIndex(s.phase);
        for (int i = 0; i < steps.length; i++) {
            boolean cur = i == now;
            Table st = new Table();
            if (cur) st.setBackground(theme.tint(Theme.HIGHLIGHT));
            Label l = Ui.label(theme, steps[i], "small", cur ? Color.valueOf("141b26") : i < now ? Color.valueOf("6f7b8f") : Theme.TEXT_DIM);
            st.add(l).pad(0, 5, 0, 5);
            tabs.add(st).height(24);
            if (i < steps.length - 1) tabs.add(Ui.label(theme, "›", "small", Color.valueOf("5a6678"))).padLeft(2).padRight(2);
        }
        Snapshot.SpiritView sv = vs;
        Color pc = Theme.spiritColor(sv.idx);
        energyStrip.set(sv.energySlots, sv.energyRevealed, pc);
        playsStrip.set(sv.playsSlots, sv.playsRevealed, pc);
        boolean trackAsk = r != null && Io.KIND_TRACK.equals(r.ask.kind) && r.ask.ids != null && sv.idx == s.current;
        energyStrip.setPick(trackAsk && r.ask.ids.contains("energy") ? pick(r, "energy") : null);
        playsStrip.setPick(trackAsk && r.ask.ids.contains("plays") ? pick(r, "plays") : null);
        setTracksOpen(true); // 2026-12-17: 사용자 요청으로 트랙(에너지·카드 수) 항상 표시
        energy.setText("에너지 " + sv.energy + " (+" + sv.income + ")" + (tracksOpen ? "" : " · 카드 " + sv.plays + "장"));
        StringBuilder names = new StringBuilder();
        for (Snapshot.CardView c : sv.played) names.append(names.length() > 0 ? ", " : "").append(c.name);
        summary.setText("낼 카드: " + (names.length() > 0 ? names : "아직 없음") + (sv.elements.isEmpty() ? "" : "  ·  원소 " + sv.elements));
        summary.setColor(pc.cpy().lerp(Color.WHITE, 0.6f));
        // 카드를 내거나 능력을 고를 때만 손패를 다 올리고, 나머지 때는 윗부분만 보이게 내려 지도를 넓힌다
        boolean handTime = r != null && sv.idx == s.current && (Io.KIND_CARD.equals(r.ask.kind) || Io.KIND_DONE.equals(r.ask.kind)
                || Io.KIND_ORDER.equals(r.ask.kind) && r.ask.cards != null);
        fan.setSink(handTime ? 0 : CardView.H * 0.55f);
        List<CardView> list = new ArrayList<>();
        if (r != null && Io.KIND_ORDER.equals(r.ask.kind) && r.ask.cards != null && sv.idx == s.current) {
            // 능력 해결 차례: 손패 대신 아직 해결하지 않은 능력(낸 카드·선천 능력)을 보여 준다
            for (Snapshot.CardView c : r.ask.cards) list.add(new CardView(theme, c, true, false, false));
            summary.setText("해결할 능력을 누르거나 위로 끌어 올리세요" + (sv.elements.isEmpty() ? "" : "  ·  원소 " + sv.elements));
            fan.setCards(list);
            return;
        }
        boolean cardAsk = r != null && Io.KIND_CARD.equals(r.ask.kind) && sv.idx == s.current;
        // 이번 턴에 낸 카드: 손패 앞에 초록 꼬리표 "냄" 으로 (무엇을 골랐는지 보이게)
        for (Snapshot.CardView c : sv.played) {
            CardView cv = new CardView(theme, c, false, false, false);
            cv.played = true;
            boolean undoable = r != null && r.ask.ids != null && r.ask.ids.contains(Game.CANCEL + c.id) && sv.idx == s.current;
            cv.mark(undoable ? "낸 카드 · 눌러 취소" : "낸 카드", Color.valueOf("2f9e55"));
            list.add(cv);
        }
        for (Snapshot.CardView c : sv.hand) {
            boolean sel = cardAsk && r.ask.ids.contains(c.id);
            CardView cv = new CardView(theme, c, sel, cardAsk && !sel, false);
            if (sel && r.ask.notes != null) { String n = r.ask.notes.get(r.ask.ids.indexOf(c.id)); if (n != null) cv.mark(n); }
            else if (c.cost > sv.energy && sv.income > 0) // 비싼 카드: 에너지를 모으면 언제 낼 수 있는지 (사실만)
                cv.mark((c.cost - sv.energy + sv.income - 1) / sv.income + "턴 뒤", Color.valueOf("5a6678"));
            list.add(cv);
        }
        fan.setCards(list);
    }
}
