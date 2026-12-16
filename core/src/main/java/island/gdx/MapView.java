package island.gdx;

import java.util.*;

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

import island.engine.Snapshot;
import island.engine.Snapshot.LandView;

/**
 * 섬 지도. 땅 = 사각형, 인접 = 선, 침략자/원주민/황폐/존재 = 작은 도형 + 숫자.
 * 선택 가능한 땅은 노란 테두리로 표시되고 누르면 listener 로 알린다.
 */
public class MapView extends Actor {
    public interface Listener { void landTapped(int id); void landInfo(LandView land); }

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
    private float zoom = 1f, panX, panY;      // panX/panY: 내용 왼쪽 아래 모서리의 위치 (0 이하)
    private float pinchStartZoom, pinchStartDist = -1;
    private int lastBoards = -1;

    public MapView(Theme theme, ShapeRenderer sr) {
        this.theme = theme; this.sr = sr;
        setTouchable(Touchable.enabled);
        addListener(new InputListener() {
            @Override public boolean mouseMoved(InputEvent e, float x, float y) { setHover(hit(x, y)); return false; }
            @Override public void exit(InputEvent e, float x, float y, int pointer, Actor to) { if (pointer == -1) setHover(-1); }
            @Override public boolean scrolled(InputEvent e, float x, float y, float amountX, float amountY) {
                zoomAt(zoom * (amountY > 0 ? 0.85f : 1.18f), x, y); return true;
            }
        });
        addListener(new ActorGestureListener(14, 0.4f, 1.1f, Integer.MAX_VALUE) {
            @Override public void tap(InputEvent e, float x, float y, int count, int button) {
                if (count >= 2) { // 두 번 탭: 전체 보기 <-> 확대
                    if (zoom > 1.05f) zoomAt(1f, x, y); else zoomAt(defaultZoom, x, y);
                    return;
                }
                int id = hit(x, y);
                if (id < 0 || listener == null) return;
                if (selectable.contains(id)) listener.landTapped(id);
                else { hover = id; listener.landInfo(byId.get(id)); }
            }
            @Override public void pan(InputEvent e, float x, float y, float dx, float dy) {
                panX += dx; panY += dy; clampPan();
            }
            @Override public void zoom(InputEvent e, float initialDistance, float distance) {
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
        panY = Math.max(getHeight() - getHeight() * zoom, Math.min(0, panY));
    }
    /** 땅들이 화면 가운데 오도록 이동 (모두 이미 보이면 그대로). */
    public void focus(Collection<Integer> ids) {
        if (ids == null || ids.isEmpty()) return;
        layout();
        float minX = 1e9f, minY = 1e9f, maxX = -1e9f, maxY = -1e9f;
        for (int id : ids) {
            Rectangle r = rects.get(id); if (r == null) continue;
            minX = Math.min(minX, r.x); minY = Math.min(minY, r.y); maxX = Math.max(maxX, r.x + r.width); maxY = Math.max(maxY, r.y + r.height);
        }
        if (minX > maxX) return;
        boolean visible = minX + panX >= 0 && maxX + panX <= getWidth() && minY + panY >= 0 && maxY + panY <= getHeight();
        if (visible) return;
        panX = getWidth() / 2 - (minX + maxX) / 2; panY = getHeight() / 2 - (minY + maxY) / 2;
        clampPan();
    }
    public float getZoom() { return zoom; }

    public void setListener(Listener l) { listener = l; }
    public void setSnapshot(Snapshot s) {
        snap = s; byId.clear();
        if (s != null) for (LandView l : s.lands) byId.put(l.id, l);
        // 새 판(섬판 수가 바뀜)이면 기본 배율로
        int boards = 0;
        if (s != null) { Set<Integer> b = new HashSet<>(); for (LandView l : s.lands) b.add(l.board); boards = b.size(); }
        if (boards != lastBoards) {
            lastBoards = boards;
            zoom = boards > 1 ? defaultZoom : 1f; panX = (getWidth() - getWidth() * zoom) / 2; panY = getHeight() - getHeight() * zoom; // 섬 위쪽 가운데부터
            clampPan();
        }
    }
    public void setSelectable(Collection<Integer> ids) { selectable.clear(); if (ids != null) selectable.addAll(ids); recommended = -1; }
    /** 추천 버튼: 추천 땅을 흰 테두리로 강조 (-1 이면 없음). */
    private int recommended = -1;
    public void setRecommended(int id) { recommended = id; if (id >= 0) focus(java.util.Collections.singletonList(id)); }

    private void setHover(int id) {
        if (id == hover) return;
        hover = id;
        if (listener != null) listener.landInfo(id < 0 ? null : byId.get(id));
    }

    private int hit(float x, float y) {
        float px = x - panX, py = y - panY; int best = -1; float bd = Float.MAX_VALUE;
        for (Map.Entry<Integer, float[]> e : centers.entrySet()) {
            float dx = e.getValue()[0] - px, dy = e.getValue()[1] - py, d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = e.getKey(); }
        }
        return bd <= R * R ? best : -1; // 육각형 = 가장 가까운 중심 영역
    }

    @Override public void act(float delta) { super.act(delta); time += delta; }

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
    private float R; // 육각형 반지름 (중심~꼭짓점)
    private String geomWarning;

    static int hq(LandView l) { return l.col - (l.board - 1); }
    static int hr(LandView l) { return l.row + 3 * (l.board - 1); }
    static long key(int q, int r) { return ((long) q << 32) ^ (r & 0xffffffffL); }

    private void layout() {
        if (snap == null) return;
        if (laidFor == snap && laidW == getWidth() && laidH == getHeight() && laidZoom == zoom) return;
        laidFor = snap; laidW = getWidth(); laidH = getHeight(); laidZoom = zoom;
        float aw = getWidth() * zoom, ah = getHeight() * zoom; // 확대된 내용 크기
        rects.clear(); centers.clear(); cellLand.clear(); wild.clear();
        for (LandView l : snap.lands) cellLand.put(key(hq(l), hr(l)), l.id);
        // 황무지 칸 (해안이 아닌 땅의 빈 이웃)
        Set<Long> wildCells = new LinkedHashSet<>();
        for (LandView l : snap.lands) if (!l.coastal)
            for (int[] d : DIRS) { long k = key(hq(l) + d[0], hr(l) + d[1]); if (!cellLand.containsKey(k)) wildCells.add(k); }
        // 범위 (단위 반지름 1 기준), 바깥 한 줄 여유
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
        for (LandView l : snap.lands) {
            float x = SQ3 * (hq(l) + hr(l) / 2f), y = -1.5f * hr(l);
            minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
        }
        float uw = maxX - minX + SQ3 * 1.6f, uh = maxY - minY + 2.6f;
        R = Math.min((aw - 16) / uw, (ah - 16) / uh);
        float cx = aw / 2 - R * (minX + maxX) / 2, cy = ah / 2 - R * (minY + maxY) / 2;
        for (LandView l : snap.lands) {
            float x = cx + R * SQ3 * (hq(l) + hr(l) / 2f), y = cy - R * 1.5f * hr(l);
            centers.put(l.id, new float[]{x, y});
            float w = R * SQ3 * 0.86f, h = R * 1.25f; // 육각형 안에 들어가는 내용 상자
            rects.put(l.id, new Rectangle(x - w / 2, y - h / 2, w, h));
        }
        for (long k : wildCells) {
            int q = (int) (k >> 32), r = (int) k;
            wild.add(new float[]{cx + R * SQ3 * (q + r / 2f), cy - R * 1.5f * r});
        }
        compact = R * SQ3 * 0.86f < 120;
        // 그림과 데이터의 인접이 같은지 검사 (다르면 로그로 알림)
        StringBuilder bad = new StringBuilder();
        for (LandView l : snap.lands) {
            Set<Integer> geo = new TreeSet<>(), data = new TreeSet<>();
            for (int[] d : DIRS) { Integer o = cellLand.get(key(hq(l) + d[0], hr(l) + d[1])); if (o != null) geo.add(o); }
            for (int a : l.adj) data.add(a);
            if (!geo.equals(data)) bad.append(l.id).append(": 그림 ").append(geo).append(" / 데이터 ").append(data).append("; ");
        }
        String w = bad.length() == 0 ? null : bad.toString();
        if (w != null && !w.equals(geomWarning)) Gdx.app.error("map", "지도 그림과 인접 데이터가 다릅니다: " + w);
        geomWarning = w;
    }

    private void hex(float x, float y, float rad) {
        for (int i = 0; i < 6; i++) {
            double a1 = Math.toRadians(60 * i - 30), a2 = Math.toRadians(60 * (i + 1) - 30);
            sr.triangle(x, y, x + rad * (float) Math.cos(a1), y + rad * (float) Math.sin(a1), x + rad * (float) Math.cos(a2), y + rad * (float) Math.sin(a2));
        }
    }
    private void hexOutline(float x, float y, float rad, float width) {
        for (int i = 0; i < 6; i++) {
            double a1 = Math.toRadians(60 * i - 30), a2 = Math.toRadians(60 * (i + 1) - 30);
            sr.rectLine(x + rad * (float) Math.cos(a1), y + rad * (float) Math.sin(a1), x + rad * (float) Math.cos(a2), y + rad * (float) Math.sin(a2), width);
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
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        sr.setProjectionMatrix(batch.getProjectionMatrix());
        sr.setTransformMatrix(batch.getTransformMatrix());
        sr.begin(ShapeRenderer.ShapeType.Filled);
        sr.setColor(Theme.SEA); sr.rect(getX(), getY(), getWidth(), getHeight());
        // 해안 물결 (해안 땅 둘레를 옅은 파랑으로)
        sr.setColor(Theme.SHALLOW);
        for (LandView l : snap.lands) if (l.coastal) { float[] c = centers.get(l.id); hex(ox + c[0], oy + c[1], R * 1.18f); }
        // 내륙 황무지
        sr.setColor(Theme.WILD);
        for (float[] c : wild) hex(ox + c[0], oy + c[1], R);
        // 땅
        for (LandView l : snap.lands) {
            float[] c = centers.get(l.id);
            if (theme.image("terrain_" + Theme.terrainKey(l.terrain)) == null) {
                sr.setColor(Theme.terrainColor(l.terrain)); hex(ox + c[0], oy + c[1], R);
            }
        }
        // 경계선 (모든 땅 테두리 = 이웃 땅과의 경계)
        sr.setColor(0.08f, 0.1f, 0.12f, 0.9f);
        for (LandView l : snap.lands) { float[] c = centers.get(l.id); hexOutline(ox + c[0], oy + c[1], R, Math.max(1.5f, R * 0.04f)); }
        sr.setColor(0.08f, 0.1f, 0.12f, 0.5f);
        for (float[] c : wild) hexOutline(ox + c[0], oy + c[1], R, 1);
        // 선택 가능 / 마우스 / 약탈·건설
        float pulse = 0.55f + 0.45f * (float) Math.sin(time * 5);
        for (LandView l : snap.lands) {
            float[] c = centers.get(l.id); float x = ox + c[0], y = oy + c[1];
            if (selectable.contains(l.id)) { sr.setColor(Theme.HIGHLIGHT.r, Theme.HIGHLIGHT.g, Theme.HIGHLIGHT.b, pulse); hexOutline(x, y, R * 0.93f, Math.max(3, R * 0.09f)); }
            if (l.id == recommended) { sr.setColor(1, 1, 1, 0.6f + 0.4f * pulse); hexOutline(x, y, R * 0.80f, Math.max(4, R * 0.11f)); }
            if (selectable.contains(l.id)) { }
            else if (l.id == hover) { sr.setColor(1, 1, 1, 0.7f); hexOutline(x, y, R * 0.94f, Math.max(2, R * 0.05f)); }
            Rectangle r = rects.get(l.id);
            // 제목 띠
            sr.setColor(0, 0, 0, 0.35f); sr.rect(ox + r.x, oy + r.y + r.height - lineH(font()) - 4, r.width, lineH(font()) + 4);
            // 약탈/건설 표시: 육각형 아래쪽 꼭짓점 근처 작은 띠
            float bw = r.width * 0.3f, bh = Math.max(4, R * 0.08f), by = y - R * 0.73f; // 육각형 안쪽 아래
            if (l.ravageNext) { sr.setColor(Theme.RAVAGE); sr.rect(x - bw - 1, by, bw, bh); }
            if (l.buildNext) { sr.setColor(Theme.BUILD); sr.rect(x + 1, by, bw, bh); }
        }
        // 말 도형
        for (LandView l : snap.lands) {
            Rectangle r = rects.get(l.id);
            pieces(l, ox + r.x, oy + r.y, r, true, batch);
        }
        sr.end();
        batch.begin();
        // 이미지가 있으면 도형 대신 이미지 (육각형을 감싸는 사각형에 그림 - 투명 배경 PNG 권장)
        for (LandView l : snap.lands) {
            TextureRegion img = theme.image("terrain_" + Theme.terrainKey(l.terrain));
            float[] c = centers.get(l.id);
            if (img != null) batch.draw(img, ox + c[0] - R * SQ3 / 2, oy + c[1] - R, R * SQ3, R * 2);
        }
        // 글자
        BitmapFont f = font();
        for (LandView l : snap.lands) {
            Rectangle r = rects.get(l.id);
            float x = ox + r.x, y = oy + r.y;
            String title = l.id + " " + l.name + (l.grove ? " (성소)" : "");
            f.setColor(Theme.TEXT);
            gl.setText(f, title, Theme.TEXT, r.width - 8, Align.center, false);
            if (gl.width > r.width - 8) gl.setText(f, title, 0, title.length(), Theme.TEXT, r.width - 8, Align.center, false, "..");
            f.draw(batch, gl, x + 4, y + r.height - 3);
            pieces(l, x, y, r, false, batch);
        }
        f.setColor(Color.WHITE);
        // 배율 표시
        BitmapFont t = theme.tiny;
        t.setColor(Theme.TEXT_DIM);
        t.draw(batch, zoom > 1.05f ? String.format("x%.1f  끌어서 이동 · 두 번 탭 = 전체", zoom) : "두 번 탭 = 확대", getX() + 6, getY() + 6 + t.getCapHeight());
        t.setColor(Color.WHITE);
        batch.flush();
        clipEnd();
    }

    /** 칸이 작으면 작은 글꼴. */
    private BitmapFont font() { return compact ? theme.tiny : theme.small; }
    private boolean compact;

    private static float lineH(BitmapFont f) { return f.getCapHeight() + 6; }

    /** shapes=true 이면 도형, false 이면 숫자 글자를 그린다 (같은 배치를 두 번 계산). */
    private void pieces(LandView l, float x, float y, Rectangle r, boolean shapes, Batch batch) {
        float titleH = lineH(font()) + 4;
        float s = compact ? 10 : Math.max(10, Math.min(20, (r.height - titleH) * 0.3f)); // 아이콘 크기
        float rowGap = compact ? s + 3 : s + 5;
        // 침략자 -> 원주민/황폐/토큰 -> 정령 존재 순서로 흘려 배치 (칸이 작으면 자동 줄바꿈)
        List<Object[]> items = new ArrayList<>();
        if (l.explorers > 0) items.add(new Object[]{"explorer", l.explorers});
        if (l.towns > 0) items.add(new Object[]{"town", l.towns});
        if (l.forts > 0) items.add(new Object[]{"fort", l.forts});
        items.add(null); // 줄 나눔 후보
        if (l.natives > 0) items.add(new Object[]{"native", l.natives});
        if (l.blight > 0) items.add(new Object[]{"blight", l.blight});
        if (l.beasts > 0) items.add(new Object[]{"t:짐", l.beasts});
        if (l.wilds > 0) items.add(new Object[]{"t:덤", l.wilds});
        if (l.disease > 0) items.add(new Object[]{"t:열", l.disease});
        if (l.strife > 0) items.add(new Object[]{"t:분", l.strife});
        if (l.defend > 0) items.add(new Object[]{"t:방", l.defend});
        items.add(null);
        for (int i = 0; i < l.presence.length; i++) if (l.presence[i] > 0) items.add(new Object[]{"presence" + i, l.presence[i]});
        // 칸이 넉넉하면 종류별로 줄을 나누고, 좁으면 이어서 배치
        int groups = 0; boolean any = false;
        for (Object[] it : items) { if (it == null) { if (any) groups++; any = false; } else any = true; }
        if (any) groups++;
        boolean roomy = groups * rowGap <= r.height - titleH - 4;
        float left = x + (compact ? 4 : 8), right = x + r.width - 3;
        float xx = left, yy = y + r.height - titleH - 3 - s;
        boolean rowHasItem = false;
        for (Object[] p : items) {
            if (p == null) { if (roomy && rowHasItem) { xx = left; yy -= rowGap; rowHasItem = false; } continue; }
            String kind = (String) p[0]; int n = (Integer) p[1];
            float w = pieceWidth(kind, n, s);
            if (rowHasItem && xx + w > right) { xx = left; yy -= rowGap; }
            drawPiece(kind, n, xx, yy, s, shapes, batch);
            xx += w + (compact ? 4 : 7); rowHasItem = true;
        }
        if (!shapes) {
            BitmapFont f = font();
            String tag = (l.ravageNext ? "약탈 " : "") + (l.buildNext ? "건설" : "");
            if (false) {
                f.setColor(l.ravageNext ? Theme.RAVAGE : Theme.BUILD);
                gl.setText(f, tag.trim());
                f.draw(batch, gl, x + r.width - gl.width - 5, y + gl.height + 5);
                f.setColor(Theme.TEXT);
            }
        }
    }

    private float pieceWidth(String kind, int n, float s) {
        if (kind.startsWith("t:")) { gl.setText(font(), kind.substring(2) + n); return gl.width + 8; }
        gl.setText(font(), "x" + n);
        return s + 3 + gl.width;
    }

    /** 아이콘 하나와 개수. 그린 폭을 돌려준다. */
    private float drawPiece(String kind, int n, float x, float y, float s, boolean shapes, Batch batch) {
        BitmapFont f = font();
        String count = "x" + n;
        if (kind.startsWith("t:")) { // 토큰은 글자 상자로
            String t = kind.substring(2) + n;
            gl.setText(f, t);
            float w = gl.width + 8;
            if (shapes) { sr.setColor(0, 0, 0, 0.45f); sr.rect(x, y, w, s); }
            else { f.setColor(Theme.TEXT); f.draw(batch, t, x + 4, y + s / 2 + f.getCapHeight() / 2); }
            return w;
        }
        gl.setText(f, count);
        float w = s + 3 + gl.width;
        TextureRegion img = theme.image(kind.startsWith("presence") ? "presence_" + kind.substring(8) : "piece_" + kind);
        if (shapes) {
            if (img != null) return w;
            if (kind.equals("explorer")) { sr.setColor(Theme.INVADER); sr.circle(x + s / 2, y + s / 2, s / 2.2f, 16); }
            else if (kind.equals("town")) { sr.setColor(Theme.INVADER); sr.rect(x + 1, y + 1, s - 2, s * 0.7f); sr.triangle(x, y + s * 0.7f, x + s, y + s * 0.7f, x + s / 2, y + s); }
            else if (kind.equals("fort")) { sr.setColor(Theme.RAVAGE); sr.rect(x, y, s, s * 0.8f); sr.rect(x, y + s * 0.8f, s * 0.25f, s * 0.2f); sr.rect(x + s * 0.75f, y + s * 0.8f, s * 0.25f, s * 0.2f); }
            else if (kind.equals("native")) { sr.setColor(Theme.NATIVE); sr.triangle(x, y, x + s, y, x + s / 2, y + s); }
            else if (kind.equals("blight")) { sr.setColor(Theme.BLIGHT); sr.circle(x + s / 2, y + s / 2, s / 2, 6); sr.setColor(0, 0, 0, 0.6f); sr.circle(x + s / 2, y + s / 2, s / 4, 6); }
            else if (kind.startsWith("presence")) {
                int idx = Integer.parseInt(kind.substring(8));
                sr.setColor(Color.BLACK); sr.circle(x + s / 2, y + s / 2, s / 2 + 1.5f, 20);
                sr.setColor(Theme.spiritColor(idx)); sr.circle(x + s / 2, y + s / 2, s / 2, 20);
            }
        } else {
            if (img != null) batch.draw(img, x, y, s, s);
            f.setColor(Theme.TEXT);
            f.draw(batch, count, x + s + 3, y + s / 2 + f.getCapHeight() / 2);
        }
        return w;
    }

    /** 화면 좌표 -> 이 액터 좌표 변환용 (테스트에서 사용). */
    public Vector2 landCenter(int id) {
        layout();
        Rectangle r = rects.get(id);
        return r == null ? null : new Vector2(r.x + r.width / 2, r.y + r.height / 2);
    }
}
