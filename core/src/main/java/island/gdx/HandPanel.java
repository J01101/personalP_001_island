package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import island.engine.Io;
import island.engine.Snapshot;

/** 손패 칸: 정령 탭 + 에너지 / 존재 트랙 그림 / 이번 턴 낼 카드 한 줄 / 부채꼴 손패. */
class HandPanel extends Table {
    static final Color ENERGY = Color.valueOf("f2c14e"), PLAYS = Color.valueOf("7fb2f0");
    private final Theme theme; private final IslandApp app;
    private final Table tabs = new Table();
    private final Label energy, summary;
    private final TrackStrip energyStrip, playsStrip;
    final FanHand fan = new FanHand();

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
        if (!lay.compact) { // 짧은 화면에서는 트랙 그림을 '정령' 창에서만 보여 준다
            add(energyStrip).width(Ui.CW).height(TrackStrip.H).left().pad(4, 8, 0, 8).row();
            add(playsStrip).width(Ui.CW).height(TrackStrip.H).left().pad(3, 8, 0, 8).row();
        }
        summary = new Label("", theme.skin, "small");
        summary.setEllipsis(true);
        add(summary).width(Ui.CW).left().pad(3, 8, 0, 8).row();
        fan.setListener(new FanHand.Listener() { @Override public void cardTapped(CardView c) { app.openHandCard(c); } });
        add(fan).growX();
    }

    void clearAll() {
        tabs.clear(); energy.setText(""); summary.setText("");
        energyStrip.set(new ArrayList<String>(), -1, Color.WHITE); playsStrip.set(new ArrayList<String>(), -1, Color.WHITE);
        fan.setCards(new ArrayList<CardView>());
    }

    /** 정령 탭, 트랙, 요약, 손패 카드를 다시 그린다. r 은 지금 질문 (카드 고르기면 낼 수 있는 카드를 밝게). */
    void update(Snapshot s, GdxIo.Request r, int view) {
        if (s == null || s.spirits.isEmpty()) { clearAll(); return; }
        tabs.clear();
        for (final Snapshot.SpiritView sv : s.spirits) {
            TextButton b = Ui.button(theme, sv.name + (sv.idx == s.current ? " (차례)" : ""), sv.idx == view ? "recommended" : "choice",
                    new Runnable() { public void run() { app.selectSpirit(sv.idx); } });
            b.getLabel().setColor(Theme.spiritColor(sv.idx));
            tabs.add(b).height(26).padRight(4);
        }
        Snapshot.SpiritView sv = s.spirits.get(view);
        Color pc = Theme.spiritColor(sv.idx);
        energyStrip.set(sv.energySlots, sv.energyRevealed, pc);
        playsStrip.set(sv.playsSlots, sv.playsRevealed, pc);
        energy.setText("에너지 " + sv.energy + " (+" + sv.income + ")");
        StringBuilder names = new StringBuilder();
        for (Snapshot.CardView c : sv.played) names.append(names.length() > 0 ? ", " : "").append(c.name);
        summary.setText("낼 카드: " + (names.length() > 0 ? names : "아직 없음") + (sv.elements.isEmpty() ? "" : "  ·  원소 " + sv.elements));
        summary.setColor(pc.cpy().lerp(Color.WHITE, 0.6f));
        List<CardView> list = new ArrayList<>();
        boolean cardAsk = r != null && Io.KIND_CARD.equals(r.ask.kind) && sv.idx == s.current;
        for (Snapshot.CardView c : sv.hand) {
            boolean sel = cardAsk && r.ask.ids.contains(c.id);
            list.add(new CardView(theme, c, sel, cardAsk && !sel, false));
        }
        fan.setCards(list);
    }
}
