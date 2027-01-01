package island.gdx;

import java.util.*;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ActorGestureListener;
import com.badlogic.gdx.utils.Align;

import island.engine.Campaign;
import island.engine.Snapshot.LandView;
import island.engine.Snapshot;

/**
 * 섬 지도. 땅 = 육각형, 맞닿은 땅 = 인접, 침략자/원주민/황폐/존재 = 글자 이름표(그림 PNG 가 있으면 그림 + 개수).
 * 이번 라운드 약탈/건설 대상은 땅 아래쪽의 빨강/주황 표시판과 테두리 색.
 * 선택 가능한 땅은 노란 테두리로 표시되고 누르면 listener 로 알린다.
 */
public class MapView extends Actor {
    public interface Listener { void landTapped(int id); void landInfo(LandView land); void regionTapped(String id); void regionInfo(String id); }

    private final Theme theme;
    private final ShapeRenderer sr;
    private final GlyphLayout gl = new GlyphLayout();
    private Snapshot snap;
    private final Set<Integer> selectable = new HashSet<>();
    private final Map<Integer, Rectangle> rects = new LinkedHashMap<>();
    private final Map<Integer, LandView> byId = new HashMap<>();
    private Listener listener;
    private int hover = -1;
    private float time;
    private float laidW = -1, laidH = -1, laidZoom = -1; private Snapshot laidFor;

    // ---- 확대/이동. 지도 내용은 (액터 크기 x zoom) 크기로 배치하고 pan 만큼 옮겨 그린다.
    public static final float MIN_ZOOM = 1f, MAX_ZOOM = 3.5f;
    /** 섬판이 2장 이상일 때 처음 확대 배율 (약 절반이 보임). */
    public static float defaultZoom = 2f;
    /** 아래쪽 여백 */
    private float bottomInset;
    /** 위쪽에 겹쳐 뜨는 앨리스의 행동 띠 높이 */
    private float topInset;
    /** 길 고르기는 행동 띠 아래에 지역 룰 한 줄이 늘 있다 */
    private float top() { return topInset + (routed() && !low() ? 34 : 0); }
    void setInsets(float bottom, float top) { bottomInset = bottom; topInset = top; laidFor = null; clampPan(); }
    /** 땅을 그리는 자리의 아래 끝. 접어 둔 지역과 작은 전체 지도는 자리를 따로 두지 않고 책 아래쪽 위에 떠 있다 */
    private float bottom() { return bottomInset; }
    /** 짧은 화면: 지도가 낮아 접어 둔 지역은 왼쪽에 쌓고 땅은 그 사이에 그린다 */
    private boolean low() { return getHeight() < 420; }
    private float effH() { return Math.max(40, getHeight() - bottom() - top()); }
    private float zoom = 1f, panX, panY;      // panX/panY: 내용 왼쪽 아래 모서리의 위치 (0 이하)
    private float pinchStartZoom, pinchStartDist = -1;
    private int lastBoards = -1;

    public MapView(Theme theme, ShapeRenderer sr) {
        this.theme = theme; this.sr = sr;
        setTouchable(Touchable.enabled);
        addListener(new InputListener() {
            @Override public boolean mouseMoved(InputEvent e, float x, float y) {
                if (getStage() != null && getStage().getScrollFocus() != MapView.this) getStage().setScrollFocus(MapView.this); // 휠 확대
                setHover(hit(x, y)); return false;
            }
            @Override public void exit(InputEvent e, float x, float y, int pointer, Actor to) { if (pointer == -1) setHover(-1); }
            // 손가락을 대고 있는 동안 그 땅을 풀어 쓴다 (모바일에는 마우스 올리기가 없음)
            @Override public boolean touchDown(InputEvent e, float x, float y, int pointer, int button) { if (pointer == 0) setHover(hit(x, y)); return true; }
            @Override public void touchUp(InputEvent e, float x, float y, int pointer, int button) {
                if (pointer == 0) setHover(Gdx.app.getType() == Application.ApplicationType.Desktop ? hit(x, y) : -1);
            }
            @Override public boolean scrolled(InputEvent e, float x, float y, float amountX, float amountY) {
                if (overview()) return true;
                zoomAt(zoom * (amountY > 0 ? 0.85f : 1.18f), x, y); return true;
            }
        });
        addListener(new ActorGestureListener(14, 0.4f, 1.1f, Integer.MAX_VALUE) {
            @Override public void tap(InputEvent e, float x, float y, int count, int button) {
                if (routed() && tapRoute(x, y)) return;
                int at = hit(x, y);
                if (count >= 2 && !(at >= 0 && at == chosen)) { // 고른 땅을 빠르게 다시 누르면 확대가 아니라 결정
                    // 두 번 탭: 전체 보기 <-> 확대
                    if (zoom > 1.05f) zoomAt(1f, x, y); else zoomAt(defaultZoom, x, y);
                    return;
                }
                int id = hit(x, y);
                if (id < 0 || listener == null) return;
                if (selectable.contains(id)) listener.landTapped(id);
                else listener.landInfo(byId.get(id));
            }
            @Override public boolean longPress(Actor a, float x, float y) {
                return hit(x, y) >= 0; // 길게 누르기 = 누르고 있는 동안 풀어 쓴 표시만 (손을 떼도 고르지 않음)
            }
            @Override public void pan(InputEvent e, float x, float y, float dx, float dy) {
                if (overview()) return;
                panAnim = false;
                if (Gdx.app.getType() != Application.ApplicationType.Desktop) hover = -1; // 끌어서 옮기는 중엔 풀어 쓰지 않음
                panX += dx; panY += dy; clampPan();
            }
            @Override public void zoom(InputEvent e, float initialDistance, float distance) {
                if (overview()) return;
                if (initialDistance != pinchStartDist) { pinchStartDist = initialDistance; pinchStartZoom = zoom; }
                zoomAt(pinchStartZoom * distance / initialDistance, getWidth() / 2, getHeight() / 2);
            }
        });
    }

    /** 액터 좌표 (fx, fy) 를 고정점으로 확대/축소. */
    public void zoomAt(float z, float fx, float fy) {
        z = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
        float cx = (fx - panX) / zoom, cy = (fy - panY) / zoom; // 확대 전 내용 좌표(배율 1 기준)
        zoom = z;
        panX = fx - cx * zoom; panY = fy - cy * zoom;
        clampPan();
    }
    private void clampPan() {
        panX = Math.max(getWidth() - getWidth() * zoom, Math.min(0, panX));
        panY = Math.max(effH() - effH() * zoom, Math.min(0, panY));
    }
    /** 땅들이 화면 가운데 오도록 이동 (모두 이미 보이면 그대로). */
    public void focus(Collection<Integer> ids) { focus(ids, false); }
    /** smooth = true 면 부드럽게 이동 (사건 연출용) */
    public void focus(Collection<Integer> ids, boolean smooth) {
        if (ids == null || ids.isEmpty()) return;
        if (routed()) { focusRegion(ids); return; }
        layout();
        float minX = 1e9f, minY = 1e9f, maxX = -1e9f, maxY = -1e9f;
        for (int id : ids) {
            Rectangle r = rects.get(id); if (r == null) continue;
            minX = Math.min(minX, r.x); minY = Math.min(minY, r.y); maxX = Math.max(maxX, r.x + r.width); maxY = Math.max(maxY, r.y + r.height);
        }
        if (minX > maxX) return;
        boolean visible = minX + panX >= 0 && maxX + panX <= getWidth() && minY + panY >= bottom() && maxY + panY <= getHeight() - top();
        if (visible) { panAnim = false; return; }
        float nx = getWidth() / 2 - (minX + maxX) / 2, ny = bottom() + effH() / 2 - (minY + maxY) / 2;
        if (smooth) { tgtX = nx; tgtY = ny; panAnim = true; return; }
        panX = nx; panY = ny; panAnim = false;
        clampPan();
    }
    private float tgtX, tgtY; private boolean panAnim;

    // ---------------------------------------------------------------- 길 고르기: 필드에는 지역 하나만, 전체 지도는 칸과 길만
    /** 필드에 펼쳐 둔 지나온 지역 (null = 지금 지역), 전체 지도를 펼쳤는지 */
    private String view; private boolean mapOpen; private int lastRegion = -1;
    /** 다음 지역 고르기: 고를 수 있는 지역 id 들 (null = 아님), 눌러 고른 지역 */
    private List<String> regionOptions; private String regionChosen;
    /** 필드에 펼칠 지역들. 길 고르기가 아니어도 지도판 하나짜리 판(배우기 등)은 지역 하나로 쳐서 똑같이 책 위에 놓는다 (solo) */
    private Snapshot.RouteView run;
    private boolean routed() { return run != null; }
    private boolean solo() { return run != null && snap.route == null; }
    private static Snapshot.RouteView solo(Snapshot s) {
        for (LandView l : s.lands) if (l.board != s.lands.get(0).board) return null;
        Snapshot.RouteView v = new Snapshot.RouteView(); Snapshot.RegionView r = new Snapshot.RegionView(); v.count = 1; v.last = true; v.regions.add(r);
        r.id = r.name = ""; r.front = r.open = r.here = true; r.mid = new float[2];
        for (LandView l : s.lands) { r.lands.add(l.id); r.cells.add(new int[] { l.row, l.col }); r.left += l.explorers + l.towns + l.forts; }
        return v;
    }
    /** 전체 지도를 보는 중 */
    private boolean overview() { return routed() && !solo() && (regionOptions != null || mapOpen); }
    private Snapshot.RegionView front() { for (Snapshot.RegionView r : run.regions) if (r.front) return r; return null; }
    /** 필드에 보이는 지역 */
    private Snapshot.RegionView shownRegion() { for (Snapshot.RegionView r : run.regions) if (r.id.equals(view)) return r; return front(); }
    private Snapshot.RegionView regionOf(int land) { for (Snapshot.RegionView r : run.regions) if (r.lands.contains(land)) return r; return null; }
    /** 필드에 이 지역을 펼친다. 배율은 지역이 꽉 차는 처음 상태로 */
    private void open(Snapshot.RegionView r) {
        mapOpen = false; String id = r == null || r.front ? null : r.id;
        if (Objects.equals(id, view)) return;
        view = id; resetView();
    }
    private void resetView() {
        laidFor = null; hover = -1; zoom = savedZoom = 1; panX = panY = 0; savedU = getWidth() / 2; savedV = effH() / 2 + bottom(); // 연출 중에 바뀌어도 새 지역 그대로 끝나게
        panAnim = camRestore = false; camIds = null;
    }
    /** 이 땅들이 있는 지역을 보여 준다. 보이는 지역에 하나라도 있으면 그대로, 아니면 지금 지역, 그래도 없으면 지나온 지역 */
    private void focusRegion(Collection<Integer> ids) {
        if (regionOptions != null) return;
        Snapshot.RegionView r = shownRegion();
        if (r == null || Collections.disjoint(ids, r.lands)) { r = front(); if (r == null || Collections.disjoint(ids, r.lands)) r = regionOf(ids.iterator().next()); }
        if (r != null) open(r);
    }
    /** 땅 고르기가 끝남: 지금 지역으로 돌아간다. 비전투 칸에 있는 동안은 전체 지도를 그대로 둔다 */
    void backToFront() { if (routed() && !(mapOpen && run.moving)) open(front()); }
    void setRegionOptions(List<String> ids) {
        if (ids != null) mapOpen = true; else if (regionOptions != null && !(routed() && run.moving)) mapOpen = false;
        regionOptions = ids; regionChosen = null;
    }
    void setRegionChosen(String id) { regionChosen = id; }

    /** 길 고르기에서만 쓰는 누르기. 처리했으면 true, 필드의 땅이면 false */
    private boolean tapRoute(float x, float y) {
        if (solo()) return false;
        if (regionOptions == null && inMini(x, y)) { mapOpen = !mapOpen; return true; }
        if (!overview()) {
            for (Tab b : tabs()) if (b.at.contains(x, y)) { open(b.r); return true; }
            return false;
        }
        for (Snapshot.RegionView r : run.regions) {
            float[] c = node(r); if (Math.abs(c[0] - x) > nodeW() / 2 || Math.abs(c[1] - y) > nodeH() / 2) continue;
            if (regionOptions != null && regionOptions.contains(r.id)) listener.regionTapped(r.id);
            else if (regionOptions == null && r.open && !r.lands.isEmpty()) open(r); // 열린 지역은 필드에 펼치기
            else listener.regionInfo(r.id);
            break;
        }
        return true;
    }

    // ---- 전체 지도: 층마다 한 줄 (시작이 맨 아래), 칸은 육각형(전투)이나 동그라미(비전투)
    private static final int COLS = 3;
    private float nodeW() { return getWidth() / COLS; }
    private float nodeH() { return (getHeight() - bottomInset - topInset - 34) / run.count; }
    /** 칸의 {몇 번째 열 (0~2, 한 칸뿐인 층은 가운데), 층} */
    private float[] slot(Snapshot.RegionView r) {
        int n = 0, before = 0;
        for (Snapshot.RegionView o : run.regions) if (o.layer == r.layer) { n++; if (o.mid[1] + o.mid[0] / 2 < r.mid[1] + r.mid[0] / 2) before++; }
        return new float[] {before + (COLS - n) / 2f, r.layer};
    }
    /** 전체 지도에서 칸의 가운데 (액터 좌표) */
    private float[] node(Snapshot.RegionView r) { float[] s = slot(r); return new float[] {nodeW() * (s[0] + 0.5f), bottomInset + nodeH() * (s[1] + 0.5f)}; }
    private static Color stopColor(String stop) { return "deal".equals(stop) ? Theme.EVENT : "rest".equals(stop) ? Theme.CALM : "upgrade".equals(stop) ? Theme.FEAR : Theme.GOLD; }
    private Color nodeColor(Snapshot.RegionView r) { return !r.stop.isEmpty() ? stopColor(r.stop) : r.calm ? Theme.CALM : r.harsh || r.layer == run.count - 1 ? Theme.RAVAGE : r.open ? Theme.ENEMY_EDGE : MILD; }
    private static final Color HARSH = Color.valueOf("ffb4a8"), MILD = Color.valueOf("b4f0c8"), DARK = Color.valueOf("120d1d");
    private void nodeShape(Snapshot.RegionView r, float x, float y, float rad) { if (r.stop.isEmpty()) hex(x, y, rad); else sr.circle(x, y, rad * 0.9f, 28); }
    /** 길과 칸. 작은 지도와 큰 지도가 같이 쓴다: 가운데 (cx, cy), 칸 사이 (dx, dy), 칸 반지름 rad */
    private void drawGraph(float cx, float cy, float dx, float dy, float rad, boolean big) {
        Map<String, float[]> at = new HashMap<>();
        for (Snapshot.RegionView r : run.regions) { float[] s = slot(r); at.put(r.id, new float[] {cx + dx * (s[0] - (COLS - 1) / 2f), cy + dy * (s[1] - (run.count - 1) / 2f)}); }
        for (int pass = 0; pass < 2; pass++) for (Snapshot.RoadView w : run.roads) if (w.passed == (pass == 1)) { // 지나온 길을 위에
            float[] a = at.get(w.from), b = at.get(w.to); Color c = w.passed || w.open ? Theme.GOLD : Theme.TEXT_DIM;
            sr.setColor(c.r, c.g, c.b, w.passed ? 1 : w.open ? 0.5f : 0.15f); sr.rectLine(a[0], a[1], b[0], b[1], w.passed ? rad * 0.28f : Math.max(1, rad * 0.12f));
        }
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 5);
        for (Snapshot.RegionView r : run.regions) {
            float x = at.get(r.id)[0], y = at.get(r.id)[1]; boolean opt = regionOptions != null && regionOptions.contains(r.id), on = r.id.equals(regionChosen);
            boolean pick = big ? opt : can(r); // 고를 땅이 있는 지역은 작은 지도에도 노랗게
            if (r.here || pick) { sr.setColor(pick ? Theme.HIGHLIGHT : Color.WHITE); nodeShape(r, x, y, rad * (on ? 1.4f : pick ? 1.2f + 0.1f * pulse : 1.22f)); }
            sr.setColor(DARK); nodeShape(r, x, y, rad * 1.08f);
            Color c = nodeColor(r); float k = r.gone ? 0.2f : on || opt || r.here ? 0.75f : r.open ? 0.6f : 0.45f; if (!big && !r.gone) k = Math.min(1, k + 0.25f);
            sr.setColor(c.r * k, c.g * k, c.b * k, 1); nodeShape(r, x, y, rad);
            if (big && r.open && r.left > 0) { sr.setColor(Theme.RAVAGE); sr.circle(x + rad * 0.8f, y + rad * 0.75f, 13, 20); }
            else if (!big && r.open && !r.front && r.left > 0) { sr.setColor(Theme.RAVAGE); sr.circle(x, y, rad * 0.5f, 8); }
        }
    }
    private void drawOverview(Batch batch) {
        float w = nodeW(), h = nodeH(), rad = Math.min(38, h * 0.4f);
        shapes(batch); sr.setColor(Theme.SEA); sr.rect(getX(), getY(), getWidth(), getHeight());
        drawGraph(getX() + getWidth() / 2, getY() + bottomInset + h * run.count / 2, w, h, rad, true);
        if (regionOptions == null) drawMini();
        sr.end(); batch.begin();
        for (Snapshot.RegionView r : run.regions) {
            float[] c = node(r); float x = getX() + c[0], y = getY() + c[1]; boolean opt = regionOptions != null && regionOptions.contains(r.id), last = r.layer == run.count - 1;
            String name = (r.calm || !r.stop.isEmpty() && r.open && !r.here ? "✓ " : "") + r.name;
            String kind = !r.stop.isEmpty() || r.calm || last || r.layer == 0 || r.open ? "" : r.harsh ? "\n거침" : "\n순함";
            label(batch, name + kind, r.gone ? Theme.TEXT_DIM : opt ? Theme.HIGHLIGHT : r.calm ? Theme.CALM : kind.isEmpty() ? Theme.TEXT : r.harsh ? HARSH : MILD, x, y);
            if (r.open && r.left > 0) number(batch, r.left, x + rad * 0.8f, y + rad * 0.75f);
        }
        if (regionOptions == null) miniText(batch);
        fxText(batch, getX(), getY());
    }
    private void number(Batch batch, int n, float x, float y) { BitmapFont f = theme.mapTagSmall; gl.setText(f, String.valueOf(n), Color.WHITE, 0, Align.center, false); f.draw(batch, gl, x, y + f.getCapHeight() / 2); }
    private void label(Batch batch, String t, Color c, float x, float y) {
        BitmapFont f = theme.mapTagSmall; gl.setText(f, t, c, 0, Align.center, false);
        float w = gl.width + 12, h = gl.height + 10; x = Math.max(getX() + 4, Math.min(getX() + getWidth() - w - 4, x - w / 2));
        batch.setColor(0, 0, 0, 0.75f); batch.draw(theme.whiteRegion(), x, y - h / 2, w, h); batch.setColor(Color.WHITE);
        f.draw(batch, gl, x + w / 2, y + h / 2 - 5);
    }

    // ---- 책 위에 뜨는 것: 왼쪽 아래의 접어 둔 지역들과 오른쪽 아래의 작은 전체 지도
    private static final float STRIP = 66, MINI = 58, TAB = 44;
    private boolean inMini(float x, float y) { return x >= getWidth() - MINI - 8 && y <= bottomInset + STRIP; }
    /** 작은 전체 지도. 전체 지도를 펼친 동안에는 되돌아가는 버튼 */
    private void drawMini() {
        float x = getX() + getWidth() - MINI - 4, y = getY() + bottomInset + 2, h = STRIP - 6;
        sr.setColor(Theme.LINE); pill(x - 1.5f, y - 1.5f, MINI + 3, h + 3); sr.setColor(DARK); pill(x, y, MINI, h);
        if (!mapOpen) drawGraph(x + MINI / 2, y + h / 2, 22, (h - 8) / run.count, 4.2f, false);
    }
    private void miniText(Batch batch) {
        gl.setText(theme.mapTagSmall, "지역\n보기", Theme.TEXT, 0, Align.center, false);
        theme.mapTagSmall.draw(batch, gl, getX() + getWidth() - MINI / 2 - 4, getY() + bottomInset + (STRIP - 2 + gl.height) / 2);
    }
    /** 접어 둔 지역 하나 (at = 액터 좌표) */
    private static final class Tab { Snapshot.RegionView r; Rectangle at; }
    /** 이 지역에 지금 고르거나 쓸 수 있는 땅이 있는지 */
    private boolean can(Snapshot.RegionView r) { return !Collections.disjoint(r.lands, selectable) || !Collections.disjoint(r.lands, hinted); }
    /** 접어 둘 지역: 지나온 지역 중 침식이 남았거나 고를 땅이 있는 곳. 지나온 지역을 펼친 동안에는 지금 지역도 */
    private List<Tab> tabs() {
        List<Tab> out = new ArrayList<>(); Snapshot.RegionView on = shownRegion();
        for (Snapshot.RegionView r : run.regions) if (r != on && r.open && !r.lands.isEmpty() && (r.front || r.left > 0 || can(r))) { Tab b = new Tab(); b.r = r; if (r.front) out.add(0, b); else out.add(b); }
        float w = low() ? 124 : Math.min(108, (getWidth() - MINI - 14) / Math.max(1, out.size()) - 6);
        for (int i = 0; i < out.size(); i++) out.get(i).at = low() ? new Rectangle(6, bottomInset + 2 + i * STRIP, w, STRIP - 6) : new Rectangle(6 + i * (w + 6), bottomInset + 2, w, TAB);
        return out;
    }
    private void drawTabs(List<Tab> tabs) {
        for (Tab b : tabs) {
            float x = getX() + b.at.x, y = getY() + b.at.y, w = b.at.width, h = b.at.height; boolean pick = can(b.r);
            sr.setColor(pick ? Theme.HIGHLIGHT : b.r.front ? Theme.GOLD : Theme.LINE); float e = pick ? 3 : 1.5f; pill(x - e, y - e, w + 2 * e, h + 2 * e);
            sr.setColor(DARK); pill(x, y, w, h);
            // 지역 모양: 침식이 있는 땅은 빨갛게, 고를 수 있는 땅은 노랗게
            float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
            for (int[] c : b.r.cells) { float u = SQ3 * (c[1] + c[0] / 2f), v = -1.5f * c[0]; minX = Math.min(minX, u); maxX = Math.max(maxX, u); minY = Math.min(minY, v); maxY = Math.max(maxY, v); }
            float s = Math.min(22 / (maxX - minX + SQ3), 22 / (maxY - minY + 2)), ax = x + 17 - s * (minX + maxX) / 2, ay = y + 14 - s * (minY + maxY) / 2;
            for (int id : b.r.lands) {
                LandView l = byId.get(id); if (l == null) continue;
                sr.setColor(selectable.contains(id) || hinted.contains(id) ? Theme.HIGHLIGHT : l.explorers + l.towns + l.forts > 0 ? Theme.RAVAGE : Theme.terrainColor(l.terrain));
                hex(ax + s * SQ3 * (hq(l) + hr(l) / 2f), ay - s * 1.5f * hr(l), s * 0.92f);
            }
        }
    }
    private void tabText(List<Tab> tabs, Batch batch) {
        BitmapFont f = theme.mapTagSmall;
        for (Tab b : tabs) {
            float x = getX() + b.at.x, y = getY() + b.at.y; Color c = can(b.r) ? Theme.HIGHLIGHT : Theme.TEXT;
            gl.setText(f, b.r.name, 0, b.r.name.length(), c, b.at.width - 8, Align.center, false, ".."); f.draw(batch, gl, x + 4, y + b.at.height - 5);
            gl.setText(f, b.r.left > 0 ? "침식 " + b.r.left : "침식 없음", c, 0, Align.left, false); f.draw(batch, gl, x + 32, y + 14 + f.getCapHeight() / 2);
        }
    }
    /** 되찾아 침식이 하나도 없는 지역의 땅 */
    private final Set<Integer> calm = new HashSet<>();
    boolean isCalm(int land) { return calm.contains(land); }
    /** 다른 지역으로 이어지는 땅: 그쪽으로 다리 끝을 조금 내민다 */
    private void drawBridges(float ox, float oy) {
        for (int[] b : run.bridges) for (int i = 0; i < 2; i++) {
            LandView to = byId.get(b[1 - i]), from = byId.get(b[i]); float[] c = centers.get(b[i]); if (c == null || to == null || centers.containsKey(to.id)) continue;
            float dx = SQ3 * (hq(to) - hq(from) + (hr(to) - hr(from)) / 2f), dy = -1.5f * (hr(to) - hr(from)) * tilt(), len = (float) Math.sqrt(dx * dx + dy * dy); dx /= len; dy /= len;
            float x = ox + c[0], y = oy + c[1], end = R * BRIDGE;
            sr.setColor(DARK); sr.rectLine(x, y, x + dx * (end + 2), y + dy * (end + 2), R * 0.42f);
            sr.setColor(Theme.GOLD); sr.rectLine(x, y, x + dx * end, y + dy * end, R * 0.3f);
            sr.setColor(DARK); for (float p = 0.95f; p < BRIDGE; p += 0.14f) { float u = x + dx * R * p, v = y + dy * R * p, nx = -dy * R * 0.15f, ny = dx * R * 0.15f; sr.rectLine(u - nx, v - ny, u + nx, v + ny, 1.5f); }
        }
    }
    private static final float BRIDGE = 1.4f;
    private void shapes(Batch batch) {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        sr.setProjectionMatrix(batch.getProjectionMatrix());
        sr.setTransformMatrix(batch.getTransformMatrix());
        sr.begin(ShapeRenderer.ShapeType.Filled);
    }
    /** 땅의 가운데 (액터 좌표). 필드에 없는 땅은 접어 둔 칸이나 전체 지도의 칸, 그것도 없으면 null */
    private float[] spot(int land) {
        layout(); float[] c = centers.get(land);
        if (!overview() && c != null) return new float[] {c[0] + panX, c[1] + panY};
        if (!routed()) return null;
        Snapshot.RegionView r = regionOf(land); if (r == null) return null;
        if (overview()) return node(r);
        for (Tab b : tabs()) if (b.r == r) return new float[] {b.at.x + b.at.width / 2, b.at.y + b.at.height / 2};
        return null;
    }

    public void setListener(Listener l) { listener = l; }
    public void setSnapshot(Snapshot s) {
        snap = s; run = s == null ? null : s.route != null ? s.route : solo(s); byId.clear(); calm.clear();
        if (run != null) for (Snapshot.RegionView r : run.regions) if (r.calm) calm.addAll(r.lands);
        if (s != null) for (LandView l : s.lands) byId.put(l.id, l);
        // 새 판(섬판 수가 바뀜)이면 기본 배율로
        int boards = 0;
        if (s != null) { Set<Integer> b = new HashSet<>(); for (LandView l : s.lands) b.add(l.board); boards = b.size(); }
        int region = run == null ? -1 : run.idx;
        if (region != lastRegion) { lastRegion = region; view = null; mapOpen = false; if (region < 0) regionOptions = null; resetView(); } // 새 지역이 열리면 그 지역을
        if (boards != lastBoards) {
            lastBoards = boards;
            zoom = 1f; panX = (getWidth() - getWidth() * zoom) / 2; panY = effH() - effH() * zoom; // 섬 위쪽 가운데부터
            clampPan();
        }
    }
    /** 카드·성장을 고르는 동안 쓸 수 있는 땅 (누르지는 못하고 밝게만) */
    private final Set<Integer> hinted = new HashSet<>();
    public void setHinted(Collection<Integer> ids) { hinted.clear(); if (ids != null) hinted.addAll(ids); }
    public void setSelectable(Collection<Integer> ids) { selectable.clear(); if (ids != null) selectable.addAll(ids); recommended = -1; chosen = -1; }
    /** 추천 버튼: 추천 땅을 흰 테두리로 강조 (-1 이면 없음). */
    private int recommended = -1;
    /** 눌러서 고른 땅: 한 번 더 누르면 정해진다. 손가락 밑에서 땅이 움직이지 않게 지도는 옮기지 않는다 */
    private int chosen = -1;
    public void setChosen(int id) { chosen = recommended = id; }
    /** 계속 빨갛게 깜빡일 땅 (카드 고를 때 이번 라운드 약탈 땅) */
    private final Set<Integer> alert = new HashSet<>();
    public void setAlert(Collection<Integer> ids) { alert.clear(); if (ids != null) alert.addAll(ids); }
    /** 잠깐 깜빡일 땅 (침략 안내바를 눌렀을 때) */
    private final Set<Integer> flash = new HashSet<>(); private float flashTime;
    public void flash(Collection<Integer> ids, float seconds) {
        flash.clear(); flash.addAll(ids); flashTime = seconds;
        if (!ids.isEmpty()) focus(new ArrayList<>(ids));
    }
    public void setRecommended(int id) { recommended = chosen = id; if (id >= 0) focus(Collections.singletonList(id)); }

    private void setHover(int id) {
        if (id == hover) return;
        hover = id; // 마우스: 테두리만 (설명은 누르면 창으로)
    }

    private int hit(float x, float y) {
        if (overview()) return -1;
        float px = x - panX, py = y - panY; int best = -1; float bd = Float.MAX_VALUE;
        for (Map.Entry<Integer, float[]> e : centers.entrySet()) {
            float dx = e.getValue()[0] - px, dy = (e.getValue()[1] - py) / tilt(), d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = e.getKey(); }
        }
        return bd <= R * R ? best : -1; // 육각형 = 가장 가까운 중심 영역
    }

    @Override public void act(float delta) {
        super.act(delta); time += delta;
        if (flashTime > 0) { flashTime -= delta; if (flashTime <= 0) flash.clear(); }
        camStep(delta); actHits(delta);
        if (panAnim) {
            float k = Math.min(1, delta * 9);
            float ox = panX, oy = panY;
            panX += (tgtX - panX) * k; panY += (tgtY - panY) * k; clampPan();
            if (Math.abs(panX - ox) < 0.3f && Math.abs(panY - oy) < 0.3f) panAnim = false;
        }
        for (Iterator<Fx> it = fx.iterator(); it.hasNext(); ) { Fx e = it.next(); e.t += delta; if (e.t >= e.life) it.remove(); }
    }

    // ---------------------------------------------------------------- 사건 연출 (깜빡임 + 떠오르는 글자 + 이동 화살표)
    private static final class Fx { int land, to; Color c; String text; float t, life; }
    private final List<Fx> fx = new ArrayList<>();
    /** 땅 하나를 색으로 깜빡이고 글자를 띄운다. to >= 0 이면 land -> to 이동 표시. land < 0 이면 지도 위쪽 가운데에 글자만. */
    public void flash(int land, int to, Color c, String text, float life) {
        Fx e = new Fx(); e.land = land; e.to = to; e.c = c; e.text = text; e.life = life;
        fx.add(e);
        if (land >= 0) {
            List<Integer> ids = new ArrayList<>(); ids.add(land); if (to >= 0) ids.add(to);
            if (routed()) return; // 길 고르기: 연출이 나와도 보던 화면을 그대로
            if (cinema) { camIds = ids; camZoom = FX_ZOOM; camRestore = false; panAnim = false; }
            else focus(ids, true);
        }
    }

    // ---------------------------------------------------------------- 사건 연출 카메라
    // 연출 중에는 사건마다 그 땅으로 확대해 따라가고(항상 같은 방식), 끝나면 원래 보던 화면으로 돌아간다.
    static final float FX_ZOOM = 1.5f;
    private boolean cinema, camRestore;
    private List<Integer> camIds;
    private float camZoom, savedZoom, savedU, savedV;
    public void cinemaStart() {
        if (cinema) return;
        cinema = true; camIds = null; camRestore = false;
        savedZoom = zoom; savedU = (getWidth() / 2 - panX) / zoom; savedV = (effH() / 2 + bottom() - panY) / zoom;
    }
    public void cinemaEnd(boolean instant) {
        if (!cinema) return;
        cinema = false; camIds = null; camZoom = savedZoom; camRestore = true;
        if (instant) { zoom = savedZoom; restorePan(1); camRestore = false; }
    }
    private void restorePan(float k) {
        float nx = getWidth() / 2 - savedU * zoom, ny = effH() / 2 + bottom() - savedV * zoom;
        panX += (nx - panX) * k; panY += (ny - panY) * k; clampPan();
    }
    private void camStep(float delta) {
        if (camIds == null && !camRestore) return;
        float k = Math.min(1, delta * 6);
        float z0 = zoom;
        zoom += (camZoom - zoom) * k;
        if (Math.abs(camZoom - zoom) < 0.005f) zoom = camZoom;
        // 확대 중심 유지: 화면 가운데 내용 좌표를 그대로 두고 배율만 바꾼 뒤 목표로 끌어감
        float cu = (getWidth() / 2 - panX) / z0, cv = (effH() / 2 + bottom() - panY) / z0;
        panX = getWidth() / 2 - cu * zoom; panY = effH() / 2 + bottom() - cv * zoom;
        if (camRestore) {
            restorePan(k);
            if (zoom == camZoom && Math.abs(getWidth() / 2 - savedU * zoom - panX) < 0.5f) camRestore = false;
            return;
        }
        layout();
        float minX = 1e9f, minY = 1e9f, maxX = -1e9f, maxY = -1e9f;
        for (int id : camIds) {
            Rectangle r = rects.get(id); if (r == null) continue;
            minX = Math.min(minX, r.x); minY = Math.min(minY, r.y); maxX = Math.max(maxX, r.x + r.width); maxY = Math.max(maxY, r.y + r.height);
        }
        if (minX > maxX) return;
        float nx = getWidth() / 2 - (minX + maxX) / 2, ny = bottom() + effH() / 2 - (minY + maxY) / 2;
        panX += (nx - panX) * k; panY += (ny - panY) * k; clampPan();
    }
    public void clearFx() { fx.clear(); shards.clear(); stamps.clear(); shake = null; }

    // ---------------------------------------------------------------- 닿는 느낌: 침식이 깨져 흩어짐, 맞은 침식이 흔들림, 막아낸 땅에 방패
    /** 지도 그림마다 마지막으로 그린 자리 {땅 가운데에서 x, y, 크기} (육각형 반지름 단위) */
    private final Map<String, float[]> drawnAt = new HashMap<>();
    private int drawing = -1;
    private static final class Shard { int land; TextureRegion r; float x, y, vx, vy, turn, size, t, life; }
    private final List<Shard> shards = new ArrayList<>();
    /** 침식 그림을 조각내 흩뿌린다. 사건 직후 지도에서는 이미 사라졌으므로 마지막으로 그린 자리에서 */
    void shatter(int land, String img, int count) {
        TextureRegion whole = theme.image(img); float[] at = drawnAt.get(land + img);
        if (whole == null) return;
        if (at == null) at = new float[]{0, 0, 0.33f};
        int cut = 3, pw = whole.getRegionWidth() / cut, ph = whole.getRegionHeight() / cut; float s = at[2] / cut;
        for (int k = 0; k < Math.min(3, count); k++) for (int i = 0; i < cut * cut; i++) {
            Shard d = new Shard(); d.land = land; d.size = s; d.life = 0.8f + (float) Math.random() * 0.25f;
            int cx = i % cut, cy = i / cut;
            d.r = new TextureRegion(whole, cx * pw, cy * ph, pw, ph);
            d.x = at[0] + s * cx; d.y = at[1] + s * (cut - 1 - cy);
            double dir = Math.atan2(1 - cy + 0.35, cx - 1 + (Math.random() - 0.5) * 0.8), v = 0.35 + Math.random() * 0.45;
            d.vx = (float) (Math.cos(dir) * v); d.vy = (float) (Math.sin(dir) * v) + 0.35f; d.turn = (float) (Math.random() - 0.5) * 700;
            shards.add(d);
        }
    }
    /** 맞았지만 버틴 침식: 그 그림만 잠깐 흔든다 */
    private String shake; private float shakeT;
    void shake(int land, String img) { shake = land + img; shakeT = 0.35f; }
    /** 땅 가운데에 도장처럼 찍히는 그림 (막아냄 = 방패) */
    private static final class Stamp { int land; String img; float t; }
    private final List<Stamp> stamps = new ArrayList<>();
    private static final float STAMP = 0.7f;
    void stamp(int land, String img) { Stamp e = new Stamp(); e.land = land; e.img = img; stamps.add(e); }
    private void actHits(float delta) {
        if (shake != null && (shakeT -= delta) <= 0) shake = null;
        for (Iterator<Shard> it = shards.iterator(); it.hasNext(); ) {
            Shard d = it.next(); d.t += delta; d.x += d.vx * delta; d.y += d.vy * delta; d.vy -= 1.5f * delta;
            if (d.t >= d.life) it.remove();
        }
        for (Iterator<Stamp> it = stamps.iterator(); it.hasNext(); ) if ((it.next().t += delta) >= STAMP) it.remove();
    }
    private void drawHits(Batch batch, float ox, float oy) {
        for (Shard d : shards) {
            float[] c = centers.get(d.land); if (c == null) continue;
            float s = d.size * R * 1.25f, k = d.t / d.life; batch.setColor(1, 1, 1, k < 0.5f ? 1 : 2 - 2 * k);
            batch.draw(d.r, ox + c[0] + d.x * R, oy + c[1] + d.y * R, s / 2, s / 2, s, s, 1, 1, d.turn * d.t);
        }
        for (Stamp e : stamps) {
            float[] c = centers.get(e.land); TextureRegion r = theme.image(e.img); if (c == null || r == null) continue;
            float s = R * 0.75f * (e.t < 0.12f ? 1.7f - 0.7f * e.t / 0.12f : 1), a = e.t < STAMP * 0.6f ? 1 : 1 - (e.t / STAMP - 0.6f) / 0.4f;
            batch.setColor(1, 1, 1, a); batch.draw(r, ox + c[0] - s / 2, oy + c[1] - s * 0.62f, s, s);
        }
        batch.setColor(Color.WHITE);
    }
    /** 땅 가운데의 화면 좌표 (카드가 날아갈 곳) */
    Vector2 landPoint(int id) {
        float[] c = spot(id);
        return localToStageCoordinates(c == null ? new Vector2(getWidth() / 2, getHeight() / 2) : new Vector2(c[0], c[1]));
    }
    /** 땅 하나가 차지하는 화면 자리 (말풍선이 가리킬 곳) */
    Rectangle landSpot(int id) { Vector2 p = landPoint(id); return new Rectangle(p.x - R * 0.8f, p.y - R * 0.8f, R * 1.6f, R * 1.6f); }
    /** 연출 카메라를 미리 그 땅으로 (카드가 날아가는 동안) */
    void aim(int land) { if (cinema && !routed() && centers.containsKey(land)) { camIds = Collections.singletonList(land); camZoom = FX_ZOOM; camRestore = false; panAnim = false; } }

    private void fxShapes(float ox, float oy) {
        for (Fx e : fx) {
            float k = e.t / e.life, a = k < 0.15f ? k / 0.15f : 1 - (k - 0.15f) / 0.85f;
            float[] c = e.land >= 0 ? centers.get(e.land) : null;
            if (c == null) continue;
            float x = ox + c[0], y = oy + c[1];
            float pulse = 0.5f + 0.5f * (float) Math.sin(e.t * 18);
            sr.setColor(e.c.r, e.c.g, e.c.b, 0.38f * a); hex(x, y, R * 0.98f);
            sr.setColor(e.c.r, e.c.g, e.c.b, a * (0.6f + 0.4f * pulse)); hexOutline(x, y, R * (0.9f + 0.12f * k), Math.max(4, R * 0.1f));
            float[] d = e.to >= 0 ? centers.get(e.to) : null;
            if (d != null) {
                float x2 = ox + d[0], y2 = oy + d[1], m = Math.min(1, e.t / (e.life * 0.6f));
                sr.setColor(e.c.r, e.c.g, e.c.b, a);
                sr.rectLine(x, y, x + (x2 - x) * m, y + (y2 - y) * m, Math.max(4, R * 0.07f));
                sr.circle(x + (x2 - x) * m, y + (y2 - y) * m, Math.max(7, R * 0.14f), 20);
                sr.setColor(e.c.r, e.c.g, e.c.b, 0.3f * a); hex(x2, y2, R * 0.98f);
            }
        }
    }

    /** 고른 땅 위에: 다시 누르면 확정된다는 표시 */
    private void again(Batch batch, float x, float y) {
        BitmapFont f = theme.mapTag;
        gl.setText(f, "확정");
        float w = gl.width + 18, h = gl.height + 14, cx = Math.max(getX() + w / 2 + 4, Math.min(getX() + getWidth() - w / 2 - 4, x)), cy = y - R * 0.3f;
        batch.setColor(Theme.HIGHLIGHT); batch.draw(theme.whiteRegion(), cx - w / 2 - 2, cy - h / 2 - 2, w + 4, h + 4);
        batch.setColor(Paper.GREEN); batch.draw(theme.whiteRegion(), cx - w / 2, cy - h / 2, w, h);
        batch.setColor(Color.WHITE);
        f.setColor(Color.WHITE);
        f.draw(batch, "확정", cx - gl.width / 2, cy + gl.height / 2);
    }

    private void fxText(Batch batch, float ox, float oy) {
        BitmapFont f = theme.mapFx;
        int stackTop = 0;
        for (Fx e : fx) {
            if (e.text == null || e.text.isEmpty()) continue;
            float k = e.t / e.life, a = k < 0.1f ? k / 0.1f : k > 0.7f ? 1 - (k - 0.7f) / 0.3f : 1;
            float[] c = e.land >= 0 ? spot(e.land) : null;
            float x, y;
            if (e.land >= 0 && c == null) continue; // 필드에도 접어 둔 칸에도 없는 땅
            if (c != null) { x = getX() + c[0]; y = getY() + c[1] - R * 0.25f + k * R * 0.3f; } // 땅 위쪽의 말 그림을 가리지 않게 아래쪽에서
            else { x = getX() + getWidth() / 2; y = getY() + getHeight() - 30 - (stackTop++) * 40 - k * 10; }
            gl.setText(f, e.text);
            float w = gl.width + 16, h = gl.height + 14;
            batch.setColor(0, 0, 0, 0.72f * a);
            batch.draw(theme.whiteRegion(), x - w / 2, y - h / 2, w, h);
            batch.setColor(e.c.r, e.c.g, e.c.b, a);
            batch.draw(theme.whiteRegion(), x - w / 2, y - h / 2, w, 3);
            batch.setColor(Color.WHITE);
            f.setColor(1, 1, 1, a);
            f.draw(batch, e.text, x - gl.width / 2, y + gl.height / 2);
        }
        f.setColor(Color.WHITE);
    }

    // ---------------------------------------------------------------- 배치 계산
    // 땅 하나 = 큰 육각형 하나. 맞닿은 육각형끼리 인접 (연결선 없음).
    // 육각 좌표(axial q,r): q = 열 - (섬판-1), r = 행 + 3*(섬판-1)
    //  -> 섬판 안: 같은 행 좌우, 같은 열 위아래, 오른쪽 위/왼쪽 아래 대각선이 인접 (map.txt 의 adj 와 같음)
    //  -> 섬판은 아래로 이어 붙어 하나의 섬이 된다 (map.txt [link] 와 같음)
    // 땅이 아닌 칸: 해안이 아닌 땅 옆이면 "내륙 황무지"(지나갈 수 없는 산지), 아니면 바다.
    static final float SQ3 = (float) Math.sqrt(3);
    private static final int[][] DIRS = {{1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1}};
    private final Map<Integer, float[]> centers = new HashMap<>();   // 땅 id -> {x, y} (내용 좌표)
    private final Map<Long, Integer> cellLand = new HashMap<>();     // 칸 -> 땅 id
    private final List<float[]> wild = new ArrayList<>();           // 황무지 칸 중심
    /** 캠페인: 판 밖 나머지 지도 칸 {x, y, r, g, b} (흐리게) */
    private final List<float[]> ghostCells = new ArrayList<>();
    private static final Color GHOST = Color.valueOf("1b1528");
    private final List<LandView> lands = new ArrayList<>();         // 필드에 그리는 땅 (길 고르기는 보이는 지역만)
    /** 책 위에 놓인 듯 비스듬히: 지도를 위아래로 누르고 땅 아래에 두께를 붙인다 (길 고르기만) */
    private static final float TILT = 0.88f, DEPTH = 0.16f;
    private float tilt() { return routed() ? TILT : 1; }
    /** 지금 그리는 육각형의 세로 배율 (지도를 그리는 동안만 tilt) */
    private float sy = 1;
    private float R; // 육각형 반지름 (중심~꼭짓점)
    private String geomWarning;

    static int hq(LandView l) { return l.col - (l.board - 1); }
    static int hr(LandView l) { return l.row + 3 * (l.board - 1); }
    static long key(int q, int r) { return ((long) q << 32) ^ (r & 0xffffffffL); }

    private void layout() {
        if (snap == null) return;
        if (laidFor == snap && laidW == getWidth() && laidH == effH() && laidZoom == zoom) return;
        laidFor = snap; laidW = getWidth(); laidH = effH(); laidZoom = zoom;
        float aw = getWidth() * zoom, ah = effH() * zoom; // 확대된 내용 크기 (아래 질문 띠 높이는 빼고)
        rects.clear(); centers.clear(); cellLand.clear(); wild.clear(); ghostCells.clear();
        lands.clear(); for (LandView l : snap.lands) if (run == null || shownRegion().lands.contains(l.id)) lands.add(l);
        for (LandView l : snap.lands) cellLand.put(key(hq(l), hr(l)), l.id);
        Set<Long> ghostKeys = new HashSet<>();
        for (Snapshot.GhostView gv : snap.ghosts) ghostKeys.add(key(gv.col, gv.row));
        // 황무지 칸 (해안이 아닌 땅의 빈 이웃)
        Set<Long> wildCells = new LinkedHashSet<>();
        if (snap.ghosts.isEmpty() && run == null) for (LandView l : snap.lands) if (!l.coastal) // 캠페인은 둘레가 흐린 지도라 황무지 칸 없음
            for (int[] d : DIRS) { long k = key(hq(l) + d[0], hr(l) + d[1]); if (!cellLand.containsKey(k) && !ghostKeys.contains(k)) wildCells.add(k); }
        // 범위 (단위 반지름 1 기준), 바깥 한 줄 여유
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
        for (LandView l : lands) {
            float x = SQ3 * (hq(l) + hr(l) / 2f), y = -1.5f * hr(l);
            minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
        }
        // 나머지 지도(흐린 칸)는 범위에 넣지 않음: 내 지역을 최대한 크게
        float uw = maxX - minX + SQ3 * 1.3f, uh = (maxY - minY + 2.35f) * tilt();
        if (run != null) { uw += 0.8f; uh += 0.4f + DEPTH; } // 다리 끝이 보일 자리
        float left = run != null && !solo() && low() ? 132 * zoom : 0, right = run != null && !solo() && low() ? (MINI + 8) * zoom : 0; // 양옆의 접어 둔 지역과 작은 지도
        R = Math.min((aw - 16 - left - right) / uw, (ah - 16) / uh);
        if (run != null) R = Math.min(R, 100 * zoom); // 작은 지역이 너무 커지지 않게
        float cx = (aw + left - right) / 2 - R * (minX + maxX) / 2, cy = bottom() + ah / 2 - R * tilt() * (minY + maxY) / 2 + (routed() ? (low() ? 5 : 17) * zoom : 0); // 아래에 떠 있는 것들과 겹치지 않게 조금 위로
        for (LandView l : lands) {
            float x = cx + R * SQ3 * (hq(l) + hr(l) / 2f), y = cy - R * 1.5f * tilt() * hr(l);
            centers.put(l.id, new float[]{x, y});
            float w = R * SQ3 * 0.9f, h = R * (routed() ? 1.44f * TILT : 1.34f); // 육각형 안에 들어가는 내용 상자
            rects.put(l.id, new Rectangle(x - w / 2, y - h / 2, w, h));
        }
        if (run == null) for (Snapshot.GhostView gv : snap.ghosts) {
            // 지금 판이 아닌 지역은 한 색으로 흐리게 (게임에 방해 안 되게). 호수는 물색, 성벽은 보라 (경계가 성벽 쪽이라)
            String tr = gv.terrain;
            Color c = Campaign.LAKE.equals(tr) ? Theme.LAKE
                    : Campaign.WALL.equals(tr) ? Theme.WALL : Campaign.WALL_DOWN.equals(tr) ? Theme.RUBBLE : GHOST;
            ghostCells.add(new float[]{cx + R * SQ3 * (gv.col + gv.row / 2f), cy - R * 1.5f * gv.row, c.r, c.g, c.b, Campaign.WALL.equals(tr) ? 1 : 0});
        }
        for (long k : wildCells) {
            int q = (int) (k >> 32), r = (int) k;
            wild.add(new float[]{cx + R * SQ3 * (q + r / 2f), cy - R * 1.5f * r});
        }
        compact = R * SQ3 * 0.86f < 90; // 이보다 좁을 때만 작은 글꼴
        zoomLabels = !cinema && R * SQ3 * 0.86f >= 165; // 이만큼 크면 모든 땅을 "아이콘 (이름) 숫자"로 (연출 확대 중엔 아이콘만)
        // 그림과 데이터의 인접이 같은지 검사 (다르면 로그로 알림)
        StringBuilder bad = new StringBuilder();
        for (LandView l : snap.lands) {
            Set<Integer> geo = new TreeSet<>(), data = new TreeSet<>();
            for (int[] d : DIRS) { Integer o = cellLand.get(key(hq(l) + d[0], hr(l) + d[1])); if (o != null) geo.add(o); }
            for (int a : l.adj) data.add(a);
            if (run != null) for (int[] b : run.bridges) { if (b[0] == l.id) data.remove(b[1]); if (b[1] == l.id) data.remove(b[0]); } // 다리는 칸이 맞닿지 않음
            if (!geo.equals(data)) bad.append(l.id).append(": 그림 ").append(geo).append(" / 데이터 ").append(data).append("; ");
        }
        String w = bad.length() == 0 ? null : bad.toString();
        if (w != null && !w.equals(geomWarning)) Gdx.app.error("map", "지도 그림과 인접 데이터가 다릅니다: " + w);
        geomWarning = w;
    }

    private void hex(float x, float y, float rad) {
        for (int i = 0; i < 6; i++) {
            double a1 = Math.toRadians(60 * i - 30), a2 = Math.toRadians(60 * (i + 1) - 30);
            sr.triangle(x, y, x + rad * (float) Math.cos(a1), y + rad * sy * (float) Math.sin(a1), x + rad * (float) Math.cos(a2), y + rad * sy * (float) Math.sin(a2));
        }
    }
    /** 모서리가 둥근 띠 */
    private void pill(float x, float y, float w, float h) {
        float r = Math.min(h / 2, 6);
        sr.rect(x + r, y, w - 2 * r, h); sr.rect(x, y + r, w, h - 2 * r);
        sr.circle(x + r, y + r, r, 10); sr.circle(x + w - r, y + r, r, 10); sr.circle(x + r, y + h - r, r, 10); sr.circle(x + w - r, y + h - r, r, 10);
    }
    /** 양끝이 반원인 띠 (겹치는 곳이 없어 반투명해도 고르다) */
    private void bar(float x, float y, float w, float h) {
        float r = h / 2; sr.rect(x + r, y, w - h, h);
        sr.arc(x + r, y + r, r, 90, 180, 12); sr.arc(x + w - r, y + r, r, 270, 180, 12);
    }
    /** 땅 아래에 펼친 팝업북 한 장: 지역 그림(map_book_<지역 id>)이 있으면 그것, 없으면 map_book. 빈 책장 가운데가 지도 가운데보다 조금 아래에 온다 (아래쪽 땅이 책 밖으로 나가지 않게) */
    private void book(Batch batch, float ox, float oy) {
        Snapshot.RegionView on = shownRegion(); TextureRegion r = on == null ? null : theme.image("map_book_" + on.id);
        if (r == null) r = theme.image("map_book"); if (r == null) return;
        float w = Math.min(getWidth() * 1.02f, effH() * 1.35f) * zoom, h = w * r.getRegionHeight() / r.getRegionWidth() * 1.08f;
        batch.setColor(BOOK); batch.draw(r, ox + getWidth() * zoom / 2 - w / 2, oy + bottom() + effH() * zoom / 2 - h * (1 - PAGE) - w * 0.055f + (low() ? 0 : 12 * zoom), w, h); batch.setColor(Color.WHITE);
    }
    /** 책 그림에서 빈 책장의 가운데가 위에서 얼마나 내려온 곳인지 */
    private static final float PAGE = 0.6f;
    private static final Color BOOK = Color.valueOf("e6deda");
    /** 책 위에 맞춰 놓은 판 조각들: 그림자, 두께, 지형, 그리고 색 테두리. 이웃과 겹치지 않고 변이 맞닿는다. 부품 그림은 tools/art/tile_parts.py */
    private void tiles(Batch b, float ox, float oy) {
        float d = R * DEPTH, pulse = 0.55f + 0.45f * (float) Math.sin(time * 5); boolean picking = !selectable.isEmpty() || !hinted.isEmpty();
        for (LandView l : lands) { float[] c = centers.get(l.id); part(b, "tile_shadow", ox + c[0], oy + c[1] - d * 1.9f, 1.2f, Color.WHITE, 1); }
        for (LandView l : lands) { float[] c = centers.get(l.id); for (float s = d; s > 0; s -= 1) part(b, "tile_mask", ox + c[0], oy + c[1] - s, TILE, s > d - 1.5f ? DARK : SIDE, 1); }
        for (LandView l : lands) {
            float[] c = centers.get(l.id); float x = ox + c[0], y = oy + c[1]; boolean can = selectable.contains(l.id) || hinted.contains(l.id);
            String pic = theme.landPic(l); if (theme.image(pic) != null) part(b, pic, x, y, TILE, Color.WHITE, 1);
            else part(b, "tile_mask", x, y, TILE, Theme.terrainColor(l.terrain), 1);
            if (calm.contains(l.id)) part(b, "tile_mask", x, y, TILE, Theme.CALM, 0.2f);
            if (l.reality) { if (!l.plain) part(b, "tile_mask", x, y, TILE, REAL, 0.3f); tear(b, l.id, x, y); }
            if (can) part(b, "tile_mask", x, y, TILE, Theme.HIGHLIGHT, 0.34f + (selectable.contains(l.id) ? 0.06f * pulse : 0));
            else if (picking) part(b, "tile_mask", x, y, TILE, DARK, 0.6f);
        }
        for (int rank = 0; rank < RIMS.length; rank++) for (LandView l : lands) if (rim(l) == rank) { // 급한 표시가 나중에
            float[] c = centers.get(l.id); float x = ox + c[0], y = oy + c[1]; int id = l.id; tint.set(RIMS[rank]);
            if (picking && rank < 5) tint.lerp(DARK, 0.5f); else if (rank == 4 && noAttack(l) || rank == 3 && l.skipBuild) tint.lerp(DARK, 0.6f); // 막혀서 일어나지 않을 일은 약하게
            part(b, "tile_rim", x, y, TILE, tint, 1);
            if (alert.contains(id)) part(b, "tile_rim", x, y, TILE, Theme.RAVAGE, 0.3f + 0.7f * pulse);
            if (selectable.contains(id)) part(b, "tile_rim", x, y, TILE, Color.WHITE, 0.4f * pulse);
            part(b, "tile_line", x, y, TILE, Color.WHITE, 1);
            if (flash.contains(id)) part(b, "tile_rim", x, y, TILE * 0.9f, Color.WHITE, 0.35f + 0.65f * pulse);
            if (id == recommended) part(b, "tile_rim", x, y, TILE * 0.9f, Color.WHITE, 0.6f + 0.4f * pulse);
            if (id == hover && !selectable.contains(id)) part(b, "tile_rim", x, y, TILE, Color.WHITE, 0.6f);
        }
        b.setColor(Color.WHITE);
    }
    /** 테두리 색: 안쪽 땅, 되찾은 땅, 경계, 강화, 공격, 고를 수 있음 */
    private static final Color[] RIMS = {Color.valueOf("8d7a66"), Theme.CALM, Color.valueOf("a566e0"), Theme.BUILD, Theme.RAVAGE, Theme.HIGHLIGHT};
    private int rim(LandView l) { return selectable.contains(l.id) || hinted.contains(l.id) ? 5 : calm.contains(l.id) ? 1 : l.ravageNext && !(noAttack(l) && l.buildNext && !l.skipBuild) ? 4 : l.buildNext ? 3 : l.coastal ? 2 : 0; }
    /** 공격할 차례지만 아예 일어나지 않음 (표시판의 빗금) */
    private static boolean noAttack(LandView l) { return l.ravageSafe && l.ravageHit < 0; }
    /** 칸에 꼭 맞게: 이웃과 겹치지 않고 변이 맞닿는다 */
    private static final float TILE = 1;
    private static final Color SIDE = Color.valueOf("3b2437");
    /** 현실화: 찢어진 종이는 테두리 안쪽에 맞춘다 */
    private static final float TEAR = TILE * 0.93f;
    private final Color tint = new Color();
    private void part(Batch b, String name, float x, float y, float k, Color c, float a) { part(b, name, x, y, k, c, a, false); }
    private void part(Batch b, String name, float x, float y, float k, Color c, float a, boolean flip) {
        TextureRegion r = theme.image(name); if (r == null) return;
        b.setColor(c.r, c.g, c.b, a); float w = R * k * (flip ? -SQ3 : SQ3); b.draw(r, x - w / 2, y - R * k * sy, w, R * k * 2 * sy);
    }
    /** 현실화된 땅을 덮는 콘크리트 색의 진하기: 평소에는 없고, 3초마다 한 번 땅 전체가 콘크리트로 바뀌었다 돌아온다 */
    private float reality() { float t = time % 3f; return t < 0.9f ? 0.92f * (float) Math.pow(Math.sin(Math.PI * t / 0.9f), 2) : 0; }
    private static final Color REAL = Color.valueOf("5c6068");
    /** 현실화된 땅의 찢어진 모서리. 땅마다 모양이 다르다: 양쪽 / 오른쪽이 크게 / 왼쪽이 크게 (뒤집은 그림) */
    private void tear(Batch b, int id, float x, float y) {
        int v = id % 3; part(b, v == 0 ? "land_reality_1" : "land_reality_2", x, y, TEAR, Color.WHITE, 1, v == 2);
    }
    private String title(LandView l) { return (calm.contains(l.id) ? "✓ " : "") + l.name + (l.grove ? " ★" : ""); }
    /** 땅 이름 뒤의 이름판 */
    private void plate(LandView l, float x, float y, Rectangle r) {
        BitmapFont f = font(); gl.setText(f, title(l));
        float w = Math.min(gl.width, r.width) + 14, h = f.getCapHeight() + 9, px = x + (r.width - w) / 2, py = y + r.height - 1 - f.getCapHeight() - 4.5f;
        sr.setColor(Theme.GOLD); bar(px - 1, py - 1, w + 2, h + 2); sr.setColor(DARK); bar(px, py, w, h);
    }
    private void hexOutline(float x, float y, float rad, float width) {
        for (int i = 0; i < 6; i++) {
            double a1 = Math.toRadians(60 * i - 30), a2 = Math.toRadians(60 * (i + 1) - 30);
            sr.rectLine(x + rad * (float) Math.cos(a1), y + rad * sy * (float) Math.sin(a1), x + rad * (float) Math.cos(a2), y + rad * sy * (float) Math.sin(a2), width);
        }
    }

    // ---------------------------------------------------------------- 그리기
    @Override public void draw(Batch batch, float parentAlpha) {
        if (snap == null) return;
        layout();
        clampPan();
        batch.flush(); // clipBegin 은 flush 하지 않으므로, 먼저 그린 다른 위젯 글자가 잘리지 않게
        if (!clipBegin()) return;
        float ox = getX() + panX, oy = getY() + panY;
        batch.end();
        if (overview()) { drawOverview(batch); batch.flush(); clipEnd(); return; }
        shapes(batch); sy = tilt();
        sr.setColor(Theme.SEA); sr.rect(getX(), getY(), getWidth(), getHeight());
        if (routed()) { sr.end(); batch.begin(); book(batch, ox, oy); batch.end(); shapes(batch); drawBridges(ox, oy); sr.end(); batch.begin(); tiles(batch, ox, oy); batch.end(); shapes(batch); }
        else {
        // 나머지 지도 (캠페인, 흐리게)
        for (float[] gc : ghostCells) { sr.setColor(gc[2], gc[3], gc[4], 1); hex(ox + gc[0], oy + gc[1], R * 0.96f); }
        sr.setColor(Theme.WALL_LINE); // 성벽: 벽돌 줄
        for (float[] gc : ghostCells) if (gc[5] > 0) bricks(sr, ox + gc[0], oy + gc[1], R);
        // 경계 땅 둘레 (현실이 스며드는 보라. 캠페인은 더 밝게)
        sr.setColor(snap.ghosts.isEmpty() ? Theme.SHALLOW : Theme.ENEMY_EDGE);
        for (LandView l : lands) if (l.coastal) { float[] c = centers.get(l.id); hex(ox + c[0], oy + c[1], R * 1.1f); }
        sr.setColor(Theme.CALM); for (int id : calm) { float[] c = centers.get(id); if (c != null) hex(ox + c[0], oy + c[1], R * 1.1f); }
        // 내륙 황무지
        sr.setColor(Theme.WILD);
        for (float[] c : wild) hex(ox + c[0], oy + c[1], R);
        // 땅
        for (LandView l : lands) {
            float[] c = centers.get(l.id);
            if (theme.image("terrain_" + Theme.terrainKey(l.terrain)) == null) {
                sr.setColor(Theme.terrainColor(l.terrain)); hex(ox + c[0], oy + c[1], R);
            }
        }
        sr.end();
        batch.begin();
        for (LandView l : lands) { // 땅 그림 (육각형, 바깥 투명 PNG)
            TextureRegion img = theme.image("terrain_" + Theme.terrainKey(l.terrain));
            float[] c = centers.get(l.id);
            if (img != null) batch.draw(img, ox + c[0] - R * SQ3 / 2, oy + c[1] - R * sy, R * SQ3, R * 2 * sy);
        }
        batch.end();
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        sr.begin(ShapeRenderer.ShapeType.Filled);
        sr.setColor(Theme.CALM.r, Theme.CALM.g, Theme.CALM.b, 0.2f); for (int id : calm) { float[] c = centers.get(id); if (c != null) hex(ox + c[0], oy + c[1], R); }
        // 경계선 (모든 땅 테두리 = 이웃 땅과의 경계)
        sr.setColor(0.07f, 0.05f, 0.114f, 1);
        for (LandView l : lands) { float[] c = centers.get(l.id); hexOutline(ox + c[0], oy + c[1], R, Math.max(2.5f, R * 0.055f)); }
        sr.setColor(0.07f, 0.05f, 0.114f, 0.5f);
        for (float[] c : wild) hexOutline(ox + c[0], oy + c[1], R, 1);
        }
        // 선택 가능 / 마우스 / 약탈·건설
        float pulse = 0.55f + 0.45f * (float) Math.sin(time * 5);
        // 땅을 고르는 중: 고를 수 있는 땅은 노란색으로 채우고, 나머지는 어둡게
        boolean picking = !selectable.isEmpty() || !hinted.isEmpty();
        if (picking && !routed()) for (LandView l : lands) {
            float[] c = centers.get(l.id);
            boolean can = selectable.contains(l.id) || hinted.contains(l.id);
            if (can) sr.setColor(Theme.HIGHLIGHT.r, Theme.HIGHLIGHT.g, Theme.HIGHLIGHT.b, 0.36f + (selectable.contains(l.id) ? 0.06f * pulse : 0));
            else sr.setColor(0.04f, 0.03f, 0.08f, 0.62f);
            hex(ox + c[0], oy + c[1], can ? R * 0.94f : R);
        }
        for (LandView l : lands) {
            float[] c = centers.get(l.id); float x = ox + c[0], y = oy + c[1];
            if (!routed()) {
            if (selectable.contains(l.id)) { sr.setColor(Theme.HIGHLIGHT.r, Theme.HIGHLIGHT.g, Theme.HIGHLIGHT.b, 0.8f + 0.2f * pulse); hexOutline(x, y, R * 0.93f, Math.max(3, R * 0.075f)); }
            else if (hinted.contains(l.id)) { sr.setColor(Theme.HIGHLIGHT.r, Theme.HIGHLIGHT.g, Theme.HIGHLIGHT.b, 0.85f); hexOutline(x, y, R * 0.93f, Math.max(3, R * 0.06f)); }
            if (alert.contains(l.id)) { sr.setColor(Theme.RAVAGE.r, Theme.RAVAGE.g, Theme.RAVAGE.b, 0.3f + 0.7f * pulse); hexOutline(x, y, R * 0.97f, Math.max(3, R * 0.08f)); }
            if (flash.contains(l.id)) { sr.setColor(1, 1, 1, 0.35f + 0.65f * pulse); hexOutline(x, y, R * 0.86f, Math.max(4, R * 0.12f)); }
            if (l.id == recommended) { sr.setColor(1, 1, 1, 0.6f + 0.4f * pulse); hexOutline(x, y, R * 0.80f, Math.max(4, R * 0.11f)); }
            if (l.id == hover && !selectable.contains(l.id)) { sr.setColor(1, 1, 1, 0.7f); hexOutline(x, y, R * 0.94f, Math.max(2, R * 0.05f)); }
            }
            // 약탈/건설 대상: 땅 아래쪽에 글자 표시판
            if (!calm.contains(l.id) && (l.ravageNext || l.buildNext) && !(l.id == hover && !zoomLabels)) { // 풀어 쓴 땅은 표시판을 잠시 숨김 (테두리 색은 남김)
                badges(l, x, y, true, batch);
                // 테두리도 그 색으로 (선택 가능 표시와 겹치지 않게 조금 안쪽)
                if (!routed() && !selectable.contains(l.id) && !hinted.contains(l.id)) { Color b = l.ravageNext ? Theme.RAVAGE : Theme.BUILD; sr.setColor(b.r, b.g, b.b, picking || (l.ravageNext ? noAttack(l) : l.skipBuild) ? 0.4f : 1); hexOutline(x, y, R * 0.96f, Math.max(2, R * 0.045f)); }
            }
        }
        // 말 도형
        for (LandView l : lands) {
            Rectangle r = rects.get(l.id);
            if (routed()) plate(l, ox + r.x, oy + r.y, r);
            pieces(l, ox + r.x, oy + r.y, r, true, batch);
            if (l.reality && routed() && l.id != hover && reality() > 0.01f) { // 검은 틈까지 땅 전체가 콘크리트로. 이름판과 표시판은 그 위에 다시
                float[] c = centers.get(l.id); sr.setColor(REAL.r, REAL.g, REAL.b, reality()); hex(ox + c[0], oy + c[1], R * 0.925f);
                plate(l, ox + r.x, oy + r.y, r); if (!calm.contains(l.id) && (l.ravageNext || l.buildNext)) badges(l, ox + c[0], oy + c[1], true, batch);
            }
        }
        fxShapes(ox, oy);
        sr.end();
        batch.begin();
        // 글자
        BitmapFont f = font();
        for (LandView l : lands) {
            Rectangle r = rects.get(l.id);
            float x = ox + r.x, y = oy + r.y;
            String title = title(l); Color tc = calm.contains(l.id) ? Theme.CALM : Theme.TEXT;
            f.setColor(tc);
            gl.setText(f, title, tc, r.width, Align.center, false);
            if (gl.width > r.width) gl.setText(f, title, 0, title.length(), tc, r.width, Align.center, false, "..");
            f.draw(batch, gl, x, y + r.height - 1);
            pieces(l, x, y, r, false, batch);
            float[] c = centers.get(l.id);
            if (!calm.contains(l.id) && (l.ravageNext || l.buildNext) && !(l.id == hover && !zoomLabels)) badges(l, ox + c[0], oy + c[1], false, batch);
        }
        if (chosen >= 0 && centers.containsKey(chosen)) again(batch, ox + centers.get(chosen)[0], oy + centers.get(chosen)[1]);
        drawHits(batch, ox, oy); sy = 1;
        f.setColor(Color.WHITE);
        if (routed() && !solo()) { // 아래 띠: 확대한 땅 위에
            List<Tab> tabs = tabs(); batch.end(); shapes(batch);
            drawTabs(tabs); drawMini(); sr.end();
            batch.begin(); tabText(tabs, batch);
            Snapshot.RegionView on = shownRegion(); if (on != null) label(batch, on.front ? on.name : "지나온 지역 · " + on.name, on.front ? Theme.TEXT_DIM : Theme.GOLD, getX() + getWidth() / 2, getY() + bottom() + (low() ? 14 : TAB + 16));
        }
        fxText(batch, ox, oy);
        batch.flush();
        clipEnd();
    }

    /** 칸이 작으면 작은 글꼴. */
    private BitmapFont font() { return compact ? theme.mapTagSmall : theme.mapTitle; }
    private boolean compact;

    private static float lineH(BitmapFont f) { return f.getCapHeight() + 6; }

    // ---------------------------------------------------------------- 말 이름표
    /** 말 하나의 이름표: 글자, 바탕색, 글자색, 교체 이미지 이름 */
    private static final class Tag {
        final String text, img, name; final Color bg, fg; final int n;
        /** 성지: 아이콘 뒤에 금색 고리 */
        boolean ring;
        /** 특수 토큰(덤불·열병·분열): 아이콘만으로는 잘 안 보여서 이름을 늘 같이 씀 */
        boolean word;
        /** 침식Ⅱ·Ⅲ 의 지금 체력 (0 = 표시 안 함), 기본값보다 늘었는지 */
        int hp; boolean hpUp;
        Tag(String text, Color bg, Color fg, String img, int n, int hp, int base) { this(text, bg, fg, img, n); this.hp = hp; hpUp = hp > base; }
        /** 접힌 상태 글자: 이름까지 쓰는 토큰은 "덤불 2", 아니면 개수만 */
        String brief() { return word ? text : count(); }
        boolean foe() { return img == null ? text.startsWith("쌓임") : (img.equals("piece_explorer") || img.equals("piece_town") || img.equals("piece_fort")); }
        /** 침식이 있는 줄에 함께 서는 것: 얼룩과 룰 표시(공격 +1, 밟을 땅) */
        boolean withFoe() { return foe() || (img == null ? word : img.equals("piece_blight")); }
        String count() { return n > 1 ? String.valueOf(n) : null; }
        Tag(String text, Color bg, Color fg, String img, int n) {
            this.text = text; this.bg = bg; this.fg = fg; this.img = img; this.n = n;
            this.name = text.replaceAll(" \\d+$", "");
        }
        /** 풀어 쓴 글: "(정찰대) 2" */
        String full() { return "(" + name + ") " + n + (hp > 0 ? " 체력 " + hp : ""); }
    }
    private static final Color C_EXPLORER = Theme.ENEMY, C_TOWN = Theme.ENEMY, C_FORT = Theme.ENEMY,
            C_NATIVE = Color.valueOf("e0b83c"), C_BLIGHT = Color.valueOf("221d2e"), C_TOKEN = Color.valueOf("33404f");

    static final Color SACRED = Color.valueOf("ffd54a");
    private static String named(String name, int n) { return n > 1 ? name + " " + n : name; }

    private static Tag stain(LandView l) { return new Tag(named("얼룩", l.blight), C_BLIGHT, Color.valueOf("d9b38c"), "piece_blight", l.blight); }
    /** 땅의 말 목록. null = 줄 나눔 후보 (침략자 / 원주민·황폐·토큰 / 정령 존재). */
    private List<Tag> tags(LandView l) {
        List<Tag> t = new ArrayList<>();
        if (l.explorers > 0) t.add(new Tag(named("침식Ⅰ", l.explorers), C_EXPLORER, Color.WHITE, "piece_explorer", l.explorers));
        if (l.towns > 0) t.add(new Tag(named("침식Ⅱ", l.towns), C_TOWN, Color.WHITE, "piece_town", l.towns, snap.foeHp[1], 2));
        if (l.forts > 0) t.add(new Tag(named("침식Ⅲ", l.forts), C_FORT, Color.WHITE, "piece_fort", l.forts, snap.foeHp[2], 3));
        boolean torn = routed() && !t.isEmpty(); if (torn && l.blight > 0) t.add(stain(l)); // 길 고르기: 침식이 있으면 얼룩도 검은 틈 안에
        int stack = l.towns + l.forts; // 한 땅에 쌓이면 지는 규칙: 3개 이하로 남으면 늘 보임
        if (snap.stackLimit > 0 && stack >= snap.stackLimit - 3) t.add(new Tag("쌓임 " + stack + "/" + snap.stackLimit, Theme.RAVAGE, Color.WHITE, null, stack));
        if (!l.mark.isEmpty()) for (String m : l.mark.split("\n")) {
            String c = m.startsWith("밟") || m.startsWith("넘") ? "8a2f3f" : m.startsWith("다") || m.startsWith("밀") ? "4a3a66" : m.startsWith("버") ? "a0467c" : "35566e"; // 나머지는 현실화
            Tag w = new Tag(m, Color.valueOf(c), Color.WHITE, null, 1); w.word = true; t.add(w);
        }
        t.add(null);
        if (l.natives > 0) t.add(new Tag(named("주민", l.natives), C_NATIVE, Color.BLACK, "piece_native", l.natives));
        if (l.blight > 0 && !torn) t.add(stain(l));
        if (l.beasts > 0) t.add(new Tag(named("병정", l.beasts), C_TOKEN, Theme.TEXT, "token_beast", l.beasts));
        if (l.wilds > 0) { Tag w = new Tag(named("미로", l.wilds), C_TOKEN, Theme.TEXT, "token_wilds", l.wilds); w.word = true; t.add(w); }
        if (l.disease > 0) { Tag w = new Tag(named("다과회", l.disease), C_TOKEN, Theme.TEXT, "token_disease", l.disease); w.word = true; t.add(w); }
        if (l.strife > 0) { Tag w = new Tag(named("말다툼", l.strife), C_TOKEN, Theme.TEXT, "token_strife", l.strife); w.word = true; t.add(w); }
        if (snap.fearScare > 0 && l.fearHere > 0) { // 이번 라운드 이 땅 공포: 다 차면 겁먹어 다음 건설 건너뜀
            Tag w = new Tag(l.fearHere >= snap.fearScare ? "겁먹음" : "혼란 " + l.fearHere + "/" + snap.fearScare, Theme.FEAR, Color.WHITE, null, l.fearHere);
            t.add(w);
        }
        if (l.defend > 0) t.add(new Tag(named("방어", l.defend), Color.valueOf("2f5a7a"), Theme.TEXT, "token_defend", l.defend));
        t.add(null);
        for (int i = 0; i < l.presence.length; i++) if (l.presence[i] > 0) {
            String nm = snap.spirits.size() > i ? snap.spirits.get(i).name.split(" ")[0] : "수호자" + (i + 1);
            Tag pt = new Tag(named(l.presence[i] >= snap.sacredAt ? nm + " 거점" : nm, l.presence[i]), Theme.spiritColor(i), Color.BLACK, "presence_" + i, l.presence[i]);
            pt.ring = l.presence[i] >= snap.sacredAt; t.add(pt);
        }
        return t;
    }

    /** 말 한 변. 지도 전체가 같은 크기를 쓰고, 말이 많아 넘치는 땅만 한 단계씩 줄인다. 확대해도 ICON_MAX 까지만 커진다 */
    private float icon = 22;
    private static final float ICON_MAX = 28;
    private BitmapFont tagFont() { return icon < 22 ? theme.mapTagSmall : theme.mapTag; }
    /** 아이콘 한 변 */
    private float iconH() { return icon; }
    private float padX() { return 4; }
    private float badgeH() { return compact ? theme.mapTagSmall.getCapHeight() + 5 : theme.mapBadge.getCapHeight() + 8; }

    /** 그림 없는 표시의 글. 자리가 모자란 땅은 "혼란 1/3"을 보라 바탕의 "1/3"만 */
    private String word(Tag t) { return terse && t.text.startsWith("혼란 ") ? t.text.substring(3) : t.text; }
    private float tagWidth(Tag t) {
        TextureRegion img = t.img != null ? theme.image(t.img) : null;
        if (img != null) {
            if (expanded) { gl.setText(tagFont(), t.full()); return iconH() + 2 + gl.width; }
            String b = (terse ? t.count() : t.brief());
            if (b == null) return iconH() + hpWidth(t); gl.setText(tagFont(), b); return iconH() + 1 + gl.width + hpWidth(t);
        }
        gl.setText(tagFont(), word(t));
        return gl.width + padX() * 2;
    }

    /** shapes=true 이면 바탕 상자, false 이면 글자를 그린다 (같은 배치를 두 번 계산). */
    private void pieces(LandView l, float x, float y, Rectangle r, boolean shapes, Batch batch) {
        expanded = zoomLabels || l.id == hover; drawing = l.id;
        boolean hovered = l.id == hover && !zoomLabels;
        float bottom = !hovered && (l.ravageNext || l.buildNext) ? y + r.height / 2 - badgeDrop(badgesOf(l)) + badgeH() + 2 : y;
        terse = false; if (!fit(l, x, y, r, bottom, 14, ICON_SIZES) && !hovered) { terse = true; fit(l, x, y, r, bottom, 11, ICON_SMALL); }
        if (shapes && l.id == hover && !zoomLabels) { // 풀어 쓴 땅: 글이 지형 색에 묻히지 않게 어두운 바탕
            float top = y + r.height - lineH(font()) - 4, low = layoutBottom(l, x, y, r);
            if (low < top) { sr.setColor(0, 0, 0, 0.6f); sr.rect(x, low - 3, r.width, top - low + 3); }
        }
        placeTags(l, x, y, r, shapes, batch);
        expanded = false; terse = false;
    }
    /** 표시판과 겹치지 않는 가장 큰 아이콘 크기를 고른다. 다 겹치면 마지막 크기로 두고 false */
    private boolean fit(LandView l, float x, float y, Rectangle r, float bottom, float least, float[] sizes) {
        for (float k : sizes) { icon = Math.max(least, Math.min(ICON_MAX, R * 0.33f) * k); if (layoutBottom(l, x, y, r) >= bottom && riftFits(l, r)) return true; }
        return false;
    }
    /** 침식과 얼룩이 한 줄에 들어가는지 */
    private boolean riftFits(LandView l, Rectangle r) {
        if (!routed() || expanded) return true;
        float w = 0; for (Tag t : tags(l)) if (t != null && (t.foe() || "piece_blight".equals(t.img))) w += tagWidth(t) + (compact ? 2 : 4);
        return w <= r.width + 4;
    }
    /** 이 땅의 말을 "아이콘 (이름) 숫자"로 풀어 쓰는 중 (마우스를 올렸거나 누르고 있는 땅, 또는 크게 확대) */
    private boolean expanded;
    /** 가장 작게 해도 아래 표시판과 겹치는 땅: 그림이 있는 말은 이름을 빼고 개수만 */
    private boolean terse;
    /** 충분히 확대해서 모든 땅을 풀어 쓴다 */
    private boolean zoomLabels;
    /** 배치했을 때 마지막 줄 아래 끝 y */
    private float layoutBottom(LandView l, float x, float y, Rectangle r) {
        final float[] low = {Float.MAX_VALUE};
        lowOut = low; placeTags(l, x, y, r, true, null); lowOut = null;
        return low[0];
    }
    private float[] lowOut;
    private static final float[] ICON_SIZES = { 1f, 0.85f, 0.7f }, ICON_SMALL = { 0.7f, 0.6f, 0.5f };
    private void placeTags(LandView l, float x, float y, Rectangle r, boolean shapes, Batch batch) {
        float titleH = lineH(font()) + (routed() ? 6 : 4);
        float h = iconH(), gap = compact ? 2 : 4;
        List<Tag> items = tags(l);
        float left = x, right = x + r.width;
        // 줄마다 가운데 정렬: 먼저 줄을 나눈 뒤 그린다
        List<List<Tag>> rows = new ArrayList<>(); List<Tag> cur = new ArrayList<>(); float w = 0;
        for (Tag t : items) {
            if (t == null) continue;
            float tw = tagWidth(t); // 침식은 따로 한 줄 (withFoe 만 함께)
            if (!cur.isEmpty() && (w + gap + tw > right - left || routed() && cur.get(0).foe() && !t.withFoe())) { rows.add(cur); cur = new ArrayList<>(); w = 0; }
            w += (cur.isEmpty() ? 0 : gap) + tw; cur.add(t);
        }
        if (!cur.isEmpty()) rows.add(cur);
        float yy = y + r.height - titleH - 1 - h;
        for (List<Tag> row : rows) {
            float rw = 0; for (Tag t : row) rw += tagWidth(t) + gap; rw -= gap;
            float xx = x + (r.width - rw) / 2;
            boolean foes = routed() && row.get(0).foe();
            if (shapes && lowOut == null && foes && !expanded) foeBar(l.id, x + r.width / 2, yy, h, l.plain);
            else if (shapes && lowOut == null && routed() && !expanded) { sr.setColor(0.05f, 0.03f, 0.09f, 0.55f); float pad = Math.max(1, Math.min(5, (R * SQ3 * 0.92f - rw) / 2)); bar(xx - pad, yy - 1, rw + 2 * pad, h + 2); }
            for (Tag t : row) { float tw = tagWidth(t); if (lowOut != null) lowOut[0] = Math.min(lowOut[0], yy); else drawTag(t, xx, yy, tw, h, shapes, batch); xx += tw + gap; }
            yy -= h + gap + (foes ? R * 0.06f : 0);
        }
    }

    /** 침식이 놓인 줄: 땅을 가로질러 찢긴 새까만 틈. 우리 편 말의 둥근 띠와 모양부터 다르게. 평범해진 땅에서는 연필로 칠한 자국 */
    private void foeBar(int id, float x, float y, float h, boolean pencil) {
        float w = R * SQ3 * 0.925f; int n = 26; float step = w / n;
        float e = Math.max(1, R * 0.02f);
        for (int i = 0; i < n; i++) {
            float x0 = x - w / 2 + i * step, x1 = x0 + step, up0 = y + h + jag(id, i), up1 = y + h + jag(id, i + 1), dn0 = y - jag(id + 7, i), dn1 = y - jag(id + 7, i + 1);
            sr.setColor(pencil ? LEAD : VOID); slab(x0, x1, dn0, dn1, up0, up1);
            sr.setColor(pencil ? LEAD_LINE : TORN); slab(x0, x1, up0, up1, up0 + e, up1 + e); slab(x0, x1, dn0 - e, dn1 - e, dn0, dn1);
        }
        if (pencil) { sr.setColor(LEAD_LINE); for (float a = x - w / 2; a < x + w / 2 - h * 0.6f; a += Math.max(3, R * 0.075f)) sr.rectLine(a, y, a + h * 0.6f, y + h, Math.max(0.7f, R * 0.012f)); }
    }
    /** 양옆이 곧은 네모 조각: 왼쪽은 a0~b0, 오른쪽은 a1~b1 높이 */
    private void slab(float x0, float x1, float a0, float a1, float b0, float b1) { sr.triangle(x0, a0, x1, a1, x1, b1); sr.triangle(x0, a0, x1, b1, x0, b0); }
    private static final Color TORN = Color.valueOf("cdbd9f"), VOID = Color.valueOf("0f0d16c8"), LEAD = Color.valueOf("35353aee"), LEAD_LINE = Color.valueOf("77777d");
    /** 찢긴 가장자리의 들쭉날쭉한 높이 (땅마다 늘 같다) */
    private float jag(int seed, int i) { int k = (seed * 7919 + i * 104729) * 31; k ^= k >>> 13; return R * (0.012f + 0.062f * ((k * 1274126177 >>> 24) & 255) / 255f); }

    /** 침식Ⅱ·Ⅲ 뒤에 붙는 체력 칩의 너비 (앞 간격 포함) */
    private float hpWidth(Tag t) {
        if (t.hp == 0 || expanded) return 0;
        gl.setText(theme.mapHp, String.valueOf(t.hp)); return Math.max(hpH(), gl.width + 6) + 2;
    }
    private float hpH() { return theme.mapHp.getCapHeight() + 5; }
    /** 체력 칩. 기본은 흰 바탕, 기본보다 늘었으면 금색 바탕 */
    private void hpChip(Tag t, float right, float midY, Batch batch) {
        if (hpBox == null) { hpBox = theme.box(Theme.TEXT, HP_INK, 4); hpUpBox = theme.box(SACRED, HP_INK, 4); }
        float w = hpWidth(t) - 2, h = hpH(); BitmapFont f = theme.mapHp;
        (t.hpUp ? hpUpBox : hpBox).draw(batch, right - w, midY - h / 2, w, h);
        String s = String.valueOf(t.hp); gl.setText(f, s); f.setColor(HP_INK);
        f.draw(batch, s, right - w + (w - gl.width) / 2, midY + f.getCapHeight() / 2);
    }
    private com.badlogic.gdx.scenes.scene2d.utils.Drawable hpBox, hpUpBox;
    private static final Color HP_INK = Color.valueOf("150d22");

    private void drawTag(Tag t, float x, float y, float w, float h, boolean shapes, Batch batch) {
        BitmapFont f = tagFont();
        TextureRegion img = t.img != null ? theme.image(t.img) : null;
        if (img != null) { // 그림이 있으면 그림 + 개수
            if (shapes && t.ring) { // 성지: 금색 고리
                sr.setColor(0, 0, 0, 0.6f); sr.circle(x + h / 2, y + h / 2, h / 2 + 3.5f, 20);
                sr.setColor(SACRED); sr.circle(x + h / 2, y + h / 2, h / 2 + 2.5f, 20);
            }
            if (!shapes) {
                float[] c = centers.get(drawing);
                if (c != null) drawnAt.put(drawing + t.img, new float[]{(x - getX() - panX - c[0]) / R, (y - getY() - panY - c[1]) / R, h / R});
                if ((drawing + t.img).equals(shake)) x += Math.sin(shakeT * 60) * h * 0.16f * shakeT / 0.35f;
                batch.draw(img, x, y, h, h);
                if (t.hp > 0 && !expanded) hpChip(t, x + w, y + h / 2, batch);
                String label = expanded ? t.full() : (terse ? t.count() : t.brief());
                if (label != null) { f.setColor(Theme.TEXT); f.draw(batch, label, x + h + (expanded ? 2 : 1), y + h / 2 + f.getCapHeight() / 2); }
            }
            return;
        }
        if (shapes) {
            sr.setColor(0, 0, 0, 0.6f); float ph = Math.min(h, f.getCapHeight() + 8), py = y + (h - ph) / 2; // 글자 이름표는 글자 높이만큼만
            pill(x - 1.5f, py - 1.5f, w + 3, ph + 3); // 그림자 테두리
            sr.setColor(t.bg); pill(x, py, w, ph);
        } else {
            f.setColor(t.fg);
            f.draw(batch, word(t), x + padX(), y + h / 2 + f.getCapHeight() / 2);
        }
    }

    /** 땅 아래쪽 표시판 하나: "공격 5" + 생길 일 그림(얼룩, 잃을 꿈조각) */
    private static final class Badge {
        String text; Color bg, fg; float w;
        /** 빗금 = 아예 일어나지 않음 / 체크 = 공격은 오지만 얼룩은 안 생김 */
        boolean slash, check; final List<String> icons = new ArrayList<>();
    }
    private static final Color CHECK = Color.valueOf("8ff0a8");
    /** 이 땅의 표시판들 (폭까지 계산). 그림까지 넣으면 땅보다 넓어질 때는 숫자만 */
    private List<Badge> badgesOf(LandView l) {
        List<Badge> out = new ArrayList<>();
        BitmapFont f = compact ? theme.mapTagSmall : theme.mapBadge;
        if (l.ravageNext) {
            Badge b = new Badge(); b.bg = Theme.RAVAGE; b.fg = Color.WHITE;
            b.text = l.ravageHit >= 0 ? "공격 " + l.ravageHit : "공격";
            b.slash = noAttack(l); b.check = l.ravageSafe && l.ravageHit >= 0;
            if (l.ravageDream != null) { // 얼룩이 생김
                b.icons.add("piece_blight");
                for (int i = 0; i < l.ravageDream.length; i++) if (l.ravageDream[i] == 1) b.icons.add("presence_" + i);
            }
            out.add(b);
        }
        if (l.buildNext) { Badge b = new Badge(); b.bg = Theme.BUILD; b.fg = l.skipBuild || compact ? Color.WHITE : Theme.INK; b.text = "강화"; b.slash = l.skipBuild; out.add(b); }
        for (int pass = 0; pass < 2; pass++) {
            float total = -3;
            for (Badge b : out) {
                if (pass == 1) b.icons.clear();
                gl.setText(f, b.text);
                b.w = gl.width + badgePad() * 2 + b.icons.size() * (badgeIcon() + 2) + (b.check ? badgeIcon() * 0.8f : 0); total += b.w + 3;
            }
            if (total <= R * 1.4f) break;
        }
        return out;
    }
    private float badgePad() { return compact ? 4 : 6; }
    private float badgeIcon() { return badgeH() - 3; }
    /** 표시판 아래 끝 (땅 가운데에서 얼마나 아래인지). 넓은 표시판은 육각형이 넓은 쪽으로 올린다 */
    private float badgeDrop(List<Badge> bs) {
        float total = -3; for (Badge b : bs) total += b.w + 3;
        return Math.min(R * 0.80f - 2, R - total / 2 / SQ3 + (routed() ? -2 : 3)) * tilt(); // 넓은 표시판은 조금 올려 이웃 땅에 걸치지 않게
    }

    /** 이번 라운드 공격·강화 대상 표시판 (육각형 아래쪽 가운데). */
    private void badges(LandView l, float cx, float cy, boolean shapes, Batch batch) {
        BitmapFont f = compact ? theme.mapTagSmall : theme.mapBadge;
        List<Badge> bs = badgesOf(l);
        float h = badgeH(), pad = badgePad(), gap = 3, total = -gap; for (Badge b : bs) total += b.w + gap;
        float x = cx - total / 2, y = cy - badgeDrop(bs);
        for (Badge b : bs) {
            boolean dim = b.slash || b.check;
            if (shapes) {
                sr.setColor(0, 0, 0, 0.6f); pill(x - 1.5f, y - 1.5f, b.w + 3, h + 3);
                if (dim) sr.setColor(b.bg.r * 0.45f, b.bg.g * 0.45f, b.bg.b * 0.45f, 1); else sr.setColor(b.bg);
                pill(x, y, b.w, h);
                if (b.slash) { sr.setColor(1, 1, 1, 0.95f); sr.rectLine(x + 2, y + 1, x + b.w - 2, y + h - 1, 3f); }
                if (b.check) {
                    float s = h * 0.5f, rx = x + b.w - pad - s, my = y + h * 0.28f;
                    sr.setColor(CHECK); sr.rectLine(rx, my + s * 0.45f, rx + s * 0.4f, my, 2.6f); sr.rectLine(rx + s * 0.4f, my, rx + s, my + s * 0.95f, 2.6f);
                }
            } else {
                f.setColor(b.fg);
                f.draw(batch, b.text, x + pad, y + h / 2 + f.getCapHeight() / 2);
                float ic = badgeIcon(), ix = x + b.w - pad - b.icons.size() * (ic + 2) + 4;
                for (String n : b.icons) { TextureRegion r = theme.image(n); if (r != null) batch.draw(r, ix, y + (h - ic) / 2, ic, ic); ix += ic + 2; }
            }
            x += b.w + gap;
        }
        f.setColor(Color.WHITE);
    }

    /** 성벽 칸에 벽돌 줄 (가로 두 줄 + 엇갈린 세로 줄) */
    static void bricks(ShapeRenderer sr, float cx, float cy, float r) {
        float w = r * 0.8f, t = Math.max(1.5f, r * 0.07f);
        for (int i = -1; i <= 1; i += 2) sr.rectLine(cx - w, cy + i * r * 0.28f, cx + w, cy + i * r * 0.28f, t);
        sr.rectLine(cx, cy + r * 0.28f, cx, cy + r * 0.62f, t);
        sr.rectLine(cx - r * 0.4f, cy - r * 0.28f, cx - r * 0.4f, cy + r * 0.28f, t);
        sr.rectLine(cx + r * 0.4f, cy - r * 0.28f, cx + r * 0.4f, cy + r * 0.28f, t);
        sr.rectLine(cx, cy - r * 0.62f, cx, cy - r * 0.28f, t);
    }
}
