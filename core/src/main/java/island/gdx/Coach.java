package island.gdx;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.WidgetGroup;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Game;
import island.engine.Io;
import island.engine.Snapshot;

/**
 * 누를 곳을 가리키는 작은 말풍선. 가리키기만 하고 화면을 막지 않는다: 다른 것을 눌러도 되고, 말풍선을 누르면 닫힌다.
 *  - 배우는 판(GameSpec.teach): 첫 3라운드 동안 한 번에 한 가지씩 (lesson)
 *  - 모든 판: 새 요소가 처음 나올 때 한 번 (Io.tip, 본 것은 Profile.seenTips)
 * 설정의 "설명 말풍선"을 끄면 둘 다 나오지 않는다. 글은 두 문장 이하로 짧게.
 */
class Coach extends WidgetGroup {
    /** 보여 줄 말풍선 하나: key 마다 한 판에 한 번 */
    private static final class Cue {
        final String key, head, text; final Rectangle at;
        Cue(String key, String head, String text, Rectangle at) { this.key = key; this.head = head; this.text = text; this.at = at; }
    }
    /** 배우는 라운드 수. 다음 라운드 첫 화면에서 마무리 말을 한다 */
    private static final int ROUNDS = 3;
    /** 이보다 짧게 스친 말풍선은 못 본 것으로 치고 다음에 다시 보여 준다 */
    private static final float GLIMPSE = 0.7f;
    private static final float TEXT_W = 330, EDGE = 8, TAIL = 26;

    private final Theme theme; private final ActionPanel panel; private final MapView map; private final TopBar top;
    private final Table box = new Table(); private final Label head, text;
    private final Set<String> done = new HashSet<>();
    private boolean teach, started; private Cue cur; private GdxIo.Request req; private float time;

    Coach(Theme theme, ActionPanel panel, MapView map, TopBar top) {
        this.theme = theme; this.panel = panel; this.map = map; this.top = top;
        setFillParent(true); setTouchable(Touchable.childrenOnly);
        box.setBackground(theme.paper.sheet(Paper.CREAM, 1)); box.setTouchable(Touchable.enabled);
        head = Ui.label(theme, "", "small", Theme.PRIMARY); text = Ui.wrap(theme, "", "default", Theme.INK);
        box.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (cur != null) { done.add(cur.key); show(null); } } });
        addActor(box); setVisible(false);
    }

    /** 새 판. 이어하기로 이미 배운 라운드를 지났으면 처음 설명을 되풀이하지 않는다 */
    void begin(boolean teach) { this.teach = teach; started = false; done.clear(); req = null; show(null); }
    /** 배우는 판의 말풍선에 이미 들어 있는 안내인가 */
    boolean teaches(String tipKey) { return teach && (tipKey.equals("win") || tipKey.equals("tracks")); }

    /** 매 화면마다: 지금 질문과 고른 상태에 맞는 말풍선. r 이 null 이면 (창이 떠 있거나 연출 중) 잠깐 숨긴다 */
    void update(GdxIo.Request r, String[] tip) {
        if (r == null || r.snap == null || r.pause && !panel.hasResult()) { setVisible(false); return; }
        if (!started) { started = true; if (r.snap.round > ROUNDS) teach = false; }
        if (r != req) { if (cur != null && time > GLIMPSE) done.add(cur.key); cur = null; req = r; } // 다음 질문으로 넘어갔으면 그 설명은 끝
        Cue c = teach ? lesson(r) : null;
        if (c == null && tip != null && !(teach && r.snap.round == 1)) c = new Cue("tip:" + tip[0], tip[1], tip[2], tipAt(tip[0], r));
        if (c != null && done.contains(c.key)) c = null;
        if (cur != null && (c == null || !c.key.equals(cur.key))) done.add(cur.key);
        show(c);
    }
    /** 이 안내를 다 보았는가 */
    boolean seen(String tipKey) { return done.contains("tip:" + tipKey); }

    // ---------------------------------------------------------------- 무엇을 가르칠지
    /** 아직 안 보여 준 것이면 그 말풍선 */
    private Cue cue(String key, String text, Rectangle at) { return done.contains(key) || at == null ? null : new Cue(key, null, text, at); }
    private static Cue first(Cue... cs) { for (Cue c : cs) if (c != null) return c; return null; }

    private Cue lesson(GdxIo.Request r) {
        Io.Ask a = r.ask; Snapshot s = r.snap; int round = s.round;
        if (s.over || GdxIo.KIND_END.equals(a.kind)) return null;
        if (panel.hasResult()) return round != 1 ? null : cue("next", "방금 강해진 땅은\n다음 라운드에 공격해요.", top.spot("ravage"));
        if (round > ROUNDS) return cue("end", "이제 다 배웠어요!\n모르는 말은 카드를 길게 눌러 보세요.", panel.handSpot());
        boolean picked = panel.picked() >= 0;
        if (Io.KIND_GROWTH.equals(a.kind)) {
            if (picked) return cue("twice", "한 번 더 누르면 확정이에요.", panel.choiceSpot(panel.picked()));
            Snapshot.SpiritView me = s.spirits.get(Math.max(0, s.current));
            Cue back = round > 1 && (me.hand.size() <= 2 || round == ROUNDS) ? cue("reclaim", "손패가 적으면 회수해요.\n버린 카드가 모두 돌아와요.", choice(a, "회수")) : null;
            return first(round > 1 ? null : cue("goal", "침식을 모두 없애면 승리예요.\n지도의 검은 띠 위에 있는 조각이에요.", top.spot("goal")), back,
                    round > 1 ? null : cue("growth", "꿈조각을 놓으면\n카드가 닿는 땅이 넓어져요.", choice(a, "꿈조각")));
        }
        if (Io.KIND_TRACK.equals(a.kind)) return picked ? null
                : cue("track", "꿈조각을 꺼낼 줄을 골라요.\n그 줄의 다음 칸이 열려요.", panel.trackSpot());
        if (Io.KIND_LAND.equals(a.kind) && a.keys != null) {
            boolean use = r.using != null && ("fast".equals(s.phase) || "slow".equals(s.phase));
            if (!use && !"growth".equals(s.phase)) return null;
            if (picked) return cue(use ? "use2" : "place2", use ? "아래에 결과가 미리 보여요.\n같은 땅을 한 번 더 누르면 써요." : "같은 땅을 한 번 더 누르면 놓아요.", map.landSpot(a.keys.get(panel.picked())));
            if (!use) return cue("place", "노란 땅 중 한 곳을 눌러요.", map.landSpot(placeAt(a, s)));
            int i = shows(a, "막음"), less = i < 0 ? shows(a, " -> ") : -1; // 막는 땅, 없으면 공격 피해가 줄어드는 땅
            return less >= 0 ? cue("use:less", "여기에 쓰면 공격 피해가 줄어요.", map.landSpot(a.keys.get(less)))
                    : i < 0 ? cue("use", "노란 땅 중 한 곳을 눌러요.", map.landSpot(a.keys.get(0)))
                    : cue(a.previews.get(i).contains("강화 막음") ? "use:build" : "use:ravage", a.previews.get(i).contains("강화 막음") ? "여기에 쓰면 강화가 안 일어나요." : "여기에 쓰면 얼룩이 안 생겨요.", map.landSpot(a.keys.get(i)));
        }
        if (Io.KIND_CARD.equals(a.kind) || Io.KIND_DONE.equals(a.kind)) return play(a, s, round);
        if (Io.KIND_ORDER.equals(a.kind) && a.cards != null && !a.cards.isEmpty()) {
            boolean slow = "slow".equals(s.phase);
            return cue(slow ? "order:slow" : "order", slow ? "느린 카드는 지금 써요." : "낸 카드를 이제 써요.\n두 번 눌러 고르세요.", panel.cardSpot(a.cards.get(0).id));
        }
        if (!picked && a.labels.get(0).startsWith("소형")) return cue("card:new", "소형은 싸서 바로 쓰기 좋아요.\n대형은 비싼 대신 강해요.", panel.choiceSpot(0));
        return null;
    }

    /** 카드 내기: 1라운드는 강화, 2라운드는 공격, 3라운드는 느린 카드 */
    private Cue play(Io.Ask a, Snapshot s, int round) {
        boolean played = !s.spirits.get(Math.max(0, s.current)).played.isEmpty();
        if (panel.pickedCard() != null) return cue("play2", "한 번 더 누르면 내요.\n노란 땅에 쓸 수 있어요.", panel.cardSpot(panel.pickedCard()));
        Cue c = null;
        if (round == 1) {
            String id = played ? null : aimed(a, "build");
            c = first(cue("threat", "앨리스가 다음에 할 일이에요.\n주황 땅에서는 침식이 강해져요.", top.spot("build")),
                    id == null ? null : cue("card:build", "이 카드로 강화를 막을 수 있어요.", panel.cardSpot(id)),
                    id != null || played || a.ids == null || a.ids.isEmpty() ? null : cue("card", "카드를 내 보세요.\n왼쪽 위 숫자가 에너지 비용이에요.", panel.cardSpot(a.ids.get(0))));
        } else if (round == 2) {
            Snapshot.LandView hit = attacked(s); String id = played ? null : aimed(a, "ravage"), less = played || id != null ? null : noted(a);
            c = first(hit == null ? cue("safe", "잘 막았어요!\n이번 라운드에는 공격이 없어요.", top.spot("ravage"))
                            : cue("ravage", "빨간 땅은 이번에 공격받아요.\n숫자가 피해예요.", map.landSpot(hit.id)),
                    id == null ? null : cue("card:ravage", "이 카드로 공격을 막을 수 있어요.", panel.cardSpot(id)),
                    less == null ? null : cue("card:less", "이 카드로 공격 피해를 줄일 수 있어요.", panel.cardSpot(less)));
        } else if (a.cards == null && a.ids != null) {
            for (Snapshot.CardView v : s.spirits.get(Math.max(0, s.current)).hand) if (!v.fast && a.ids.contains(v.id)) {
                c = cue("slow", "파란 카드는 느려요.\n앨리스가 움직인 뒤에 써요.", panel.cardSpot(v.id)); break;
            }
        }
        boolean more = false;
        if (Io.KIND_CARD.equals(a.kind) && a.ids != null) for (String id : a.ids) if (!id.startsWith(Game.CANCEL)) more = true;
        return first(c, played ? cue("pass", more ? "카드를 더 내거나 턴을 넘겨요." : "다 냈으니 턴을 넘겨요.", panel.mainSpot()) : null);
    }

    /** 이번 라운드에 kind("build" / "ravage")를 막을 수 있는 카드 id */
    private static String aimed(Io.Ask a, String kind) {
        if (a.aims != null) for (int i = 0; i < a.aims.size(); i++) if (a.aims.get(i) != null && a.aims.get(i).contains(kind)) return a.ids.get(i);
        return null;
    }
    /** "공격 막기" 표시가 붙은 카드 id */
    private static String noted(Io.Ask a) {
        if (a.notes != null) for (int i = 0; i < a.notes.size(); i++) if (a.notes.get(i) != null) return a.ids.get(i);
        return null;
    }
    /** 미리보기에 word 가 나오는 첫 땅의 선택지 번호 */
    private static int shows(Io.Ask a, String word) {
        if (a.previews != null) for (int i = 0; i < a.previews.size(); i++) if (a.previews.get(i).contains(word)) return i;
        return -1;
    }
    private static Snapshot.LandView attacked(Snapshot s) {
        for (Snapshot.LandView l : s.lands) if (l.ravageNext && !l.skipRavage && l.explorers + l.towns + l.forts > 0) return l;
        return null;
    }
    /** 꿈조각 놓을 곳의 보기: 침식이 있는 땅 (카드가 닿게), 없으면 첫 땅 */
    private static int placeAt(Io.Ask a, Snapshot s) {
        for (Snapshot.LandView l : s.lands) if (a.keys.contains(l.id) && l.buildNext && l.explorers + l.towns + l.forts > 0) return l.id;
        for (Snapshot.LandView l : s.lands) if (a.keys.contains(l.id) && l.explorers + l.towns + l.forts > 0) return l.id;
        return a.keys.get(0);
    }
    private Rectangle choice(Io.Ask a, String word) {
        int at = -1; // 그것만 있는 선택지를 먼저 (회수와 묶인 꿈조각은 첫 라운드에 보기로 알맞지 않다)
        for (int i = 0; i < a.labels.size(); i++) if (a.labels.get(i).contains(word) && (at < 0 || a.labels.get(at).contains("회수") && !a.labels.get(i).contains("회수"))) at = i;
        return at < 0 ? null : panel.choiceSpot(at);
    }
    /** 새 요소 안내가 가리킬 곳 */
    private Rectangle tipAt(String key, GdxIo.Request r) {
        Snapshot s = r.snap;
        if (key.equals("win")) return top.spot("goal");
        if (key.equals("blight_flip")) return top.spot("blight");
        if (key.equals("late")) return top.spot("explore");
        if (key.equals("tracks")) return panel.trackSpot();
        if (key.startsWith("terror") || key.equals("fear")) return top.spot("fear");
        if (key.equals("innate")) {
            if (r.ask.ids != null) for (String id : r.ask.ids) if (id.startsWith("innate:")) return panel.cardSpot(id);
            return null;
        }
        for (Snapshot.LandView l : s.lands)
            if (key.equals("plain") && l.plain || key.equals("beasts") && l.beasts > 0 || key.equals("wilds") && l.wilds > 0 || key.equals("disease") && l.disease > 0 || key.equals("strife") && l.strife > 0) return map.landSpot(l.id);
        return null;
    }

    // ---------------------------------------------------------------- 그리기
    private void show(Cue c) {
        boolean fresh = c != null && (cur == null || !cur.key.equals(c.key));
        cur = c; setVisible(c != null);
        if (c == null) return;
        if (fresh) {
            time = 0; box.clearChildren(); box.pad(8, 14, 9, 8);
            Table t = new Table();
            if (c.head != null) { head.setText(c.head); t.add(head).left().row(); }
            text.setWrap(false); text.setText(c.text); float w = Math.min(TEXT_W, text.getPrefWidth() + 2); text.setWrap(true); text.setWidth(w); // 글 길이에 맞춘 폭 (폭을 먼저 정해야 높이가 맞다)
            t.add(text).width(w).left();
            box.add(t); box.add(Ui.label(theme, "×", "default", Theme.INK_DIM)).top().padLeft(12).padRight(4);
            box.pack();
        }
        place(c.at);
    }

    /** 가리키는 곳의 위나 아래, 자리가 넓은 쪽. 아래 칸을 가리킬 때는 버튼을 가리지 않게 칸 바로 위에 */
    private void place(Rectangle at) {
        float w = box.getWidth(), h = box.getHeight(), W = getStage().getWidth(), H = getStage().getHeight();
        if (at == null) { box.setPosition((W - w) / 2, panel.getHeight() + 10); return; }
        float cx = at.x + at.width / 2, edge = panel.getHeight();
        float x = MathUtils.clamp(cx - w / 2, EDGE, W - w - EDGE), below = at.y - TAIL - h, above = at.y + at.height + TAIL;
        boolean high = at.y + at.height / 2 > (edge + H) / 2; float strip = H - TopBar.H - h - 4; // strip = 앨리스의 행동 띠 자리
        float[] ys = at.y < edge ? new float[] { edge + 10 } : high ? new float[] { below, above, edge + 10, strip } : new float[] { above, below, edge + 10, strip };
        float y = ys[0], least = Float.MAX_VALUE; // 고를 수 있는 땅을 가장 덜 가리는 자리
        for (float v : ys) {
            if (v != ys[0] && (v < edge || v + h > H - TopBar.H)) continue; // 지도 밖
            float hidden = 0;
            if (req != null && Io.KIND_LAND.equals(req.ask.kind) && req.ask.keys != null) for (int id : req.ask.keys) hidden += overlap(map.landSpot(id), x, v, w, h);
            if (hidden < least - 1) { least = hidden; y = v; }
        }
        box.setPosition(x, y);
    }

    private static float overlap(Rectangle r, float x, float y, float w, float h) {
        return Math.max(0, Math.min(r.x + r.width, x + w) - Math.max(r.x, x)) * Math.max(0, Math.min(r.y + r.height, y + h) - Math.max(r.y, y));
    }

    @Override public void act(float delta) { super.act(delta); if (isVisible()) time += delta; }

    @Override public void draw(Batch batch, float parentAlpha) {
        if (cur == null) return;
        Rectangle at = cur.at; float a = Math.min(1, time * 5) * parentAlpha;
        box.getColor().a = a;
        if (at != null) {
            float g = 3 + 3 * MathUtils.sin(time * 5); // 테두리가 살짝 숨 쉬듯
            frame(batch, at.x - g, at.y - g, at.width + 2 * g, at.height + 2 * g, a);
            boolean above = box.getY() > at.y; float cx = MathUtils.clamp(at.x + at.width / 2, box.getX() + 22, box.getRight() - 22);
            float from = above ? box.getY() + 2 : box.getTop() - 2, to = above ? at.y + at.height : at.y;
            batch.setColor(Theme.GOLD.r, Theme.GOLD.g, Theme.GOLD.b, a);
            batch.draw(theme.whiteRegion(), cx - 2, Math.min(from, to), 4, Math.abs(from - to));
            batch.setColor(Theme.PAPER.r, Theme.PAPER.g, Theme.PAPER.b, a); // 꼬리: 상자 끝에 반쯤 묻힌 마름모
            batch.draw(theme.whiteRegion(), cx - 8, from - 8, 8, 8, 16, 16, 1, 1, 45);
            batch.setColor(Color.WHITE);
        }
        super.draw(batch, parentAlpha);
    }

    /** 속이 빈 네모 테두리 */
    private void frame(Batch b, float x, float y, float w, float h, float a) {
        final float t = 4;
        b.setColor(Theme.HIGHLIGHT.r, Theme.HIGHLIGHT.g, Theme.HIGHLIGHT.b, a);
        b.draw(theme.whiteRegion(), x, y, w, t); b.draw(theme.whiteRegion(), x, y + h - t, w, t);
        b.draw(theme.whiteRegion(), x, y + t, t, h - 2 * t); b.draw(theme.whiteRegion(), x + w - t, y + t, t, h - 2 * t);
    }
}
