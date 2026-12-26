package island.gdx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import island.engine.Campaign;

/**
 * 캠페인 화면의 이상한 나라 전체 지도. 가운데 토끼굴, 둘레에 다섯 지역.
 * 되찾은 지역 = 지형 색, 도전 가능 = 호박색, 잠김 = 회색(현실에 잠김). 지역 경계는 굵은 검은 선, 고른 지역은 흰 선.
 * 칸을 누르면 그 지역을 고른다.
 */
class WorldMap extends Widget {
    interface Listener { void select(Campaign.Region r); }
    private static ShapeRenderer sr;
    private static final float SQ3 = (float) Math.sqrt(3);
    private final Theme theme; private final Campaign c; private final Listener listener;
    private final List<Campaign.Region> open;
    private String selected;
    /** 회차 시험판: 지금 갈 지역만 밝히고, 토끼굴 차례면 성벽을 무너진 모습으로 */
    private boolean wallDown;
    private float R, ox, oy;
    private final Map<Campaign.WorldLand, float[]> centers = new HashMap<>();
    private final GlyphLayout gl = new GlyphLayout();

    WorldMap(Theme theme, Campaign c, String selected, Listener listener) {
        this.theme = theme; this.c = c; this.selected = selected; this.listener = listener;
        this.open = new ArrayList<>(c.available()); this.wallDown = c.wallDown();
        addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                Campaign.WorldLand best = null; float bd = Float.MAX_VALUE;
                for (Map.Entry<Campaign.WorldLand, float[]> m : centers.entrySet()) {
                    float dx = m.getValue()[0] - x, dy = m.getValue()[1] - y, d = dx * dx + dy * dy;
                    if (d < bd) { bd = d; best = m.getKey(); }
                }
                if (best != null && bd < R * R * 1.1f) WorldMap.this.listener.select(WorldMap.this.c.region(best.region));
            }
        });
    }

    /** 회차 시험판의 지도: 지나온 지역은 지형 색, 지금 갈 지역은 호박색. 누르는 것은 없음 */
    static WorldMap run(Theme theme, Campaign c, String now, boolean wallDown) {
        WorldMap m = new WorldMap(theme, c, now, r -> { });
        m.open.clear(); if (now != null) m.open.add(c.region(now));
        m.wallDown = wallDown; m.runMode = true;
        return m;
    }
    private boolean runMode;

    @Override public float getPrefWidth() { return Ui.VW - 24; }
    @Override public float getPrefHeight() { float[] b = bounds(); return (Ui.VW - 24) / b[2] * b[3]; }

    /** 반지름 1 기준 지도 범위: {minX, maxY, 폭, 높이} (칸 가장자리까지 포함) */
    private float[] bounds() {
        float x0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y0 = Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (Campaign.Region r : c.regions) for (Campaign.WorldLand w : r.lands) {
            float x = SQ3 * (w.col + 0.5f * (w.row & 1)), y = 1.5f * w.row;
            x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
        }
        List<int[]> extra = new ArrayList<>(c.walls); extra.addAll(c.lakes);
        for (int[] w : extra) {
            float x = SQ3 * (w[1] + 0.5f * (w[0] & 1)), y = 1.5f * w[0];
            x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
        }
        return new float[]{x0, y0, (x1 - x0) + SQ3 * 1.05f, (y1 - y0) + 2.1f};
    }

    private void layoutHexes() {
        float[] b = bounds();
        R = Math.min(getWidth() / b[2], getHeight() / b[3]);
        ox = (getWidth() - b[2] * R) / 2 + R * SQ3 * 0.525f - b[0] * R;
        oy = getHeight() - (getHeight() - b[3] * R) / 2 - R * 1.05f + b[1] * R;
        centers.clear();
        for (Campaign.Region r : c.regions) for (Campaign.WorldLand w : r.lands)
            centers.put(w, new float[]{ox + R * SQ3 * (w.col + 0.5f * (w.row & 1)), oy - R * 1.5f * w.row});
    }

    /** 되찾음 = 지형 색, 도전 가능 = 호박색, 잠김 = 회색 */
    static final Color OPEN = Color.valueOf("c9932e"), LOCKED = Color.valueOf("332b45");
    private Color fill(Campaign.WorldLand w) {
        Color t = Theme.terrainColor(w.terrain);
        if (c.reclaimed.contains(w.region)) return t;
        boolean can = false; for (Campaign.Region r : open) if (r.id.equals(w.region)) can = true;
        return can ? OPEN.cpy().lerp(t, 0.18f) : LOCKED.cpy().lerp(t, 0.06f);
    }

    @Override public void draw(Batch batch, float parentAlpha) {
        layoutHexes();
        if (sr == null) sr = new ShapeRenderer();
        batch.end();
        sr.setProjectionMatrix(batch.getProjectionMatrix());
        sr.setTransformMatrix(batch.getTransformMatrix());
        sr.translate(getX(), getY(), 0);
        sr.begin(ShapeRenderer.ShapeType.Filled);
        for (Map.Entry<Campaign.WorldLand, float[]> m : centers.entrySet()) {
            sr.setColor(fill(m.getKey()));
            hex(m.getValue()[0], m.getValue()[1], R * 0.95f);
        }
        // 호수 (땅 아님)
        sr.setColor(Theme.LAKE);
        for (int[] w : c.lakes) hex(ox + R * SQ3 * (w[1] + 0.5f * (w[0] & 1)), oy - R * 1.5f * w[0], R * 0.95f);
        // 토끼굴을 두른 성벽 (다섯 지역을 되찾으면 무너짐)
        boolean down = wallDown;
        for (int[] w : c.walls) {
            float x = ox + R * SQ3 * (w[1] + 0.5f * (w[0] & 1)), y = oy - R * 1.5f * w[0];
            sr.setColor(down ? Theme.RUBBLE : Theme.WALL); hex(x, y, R * 0.95f);
            if (!down) { sr.setColor(Theme.WALL_LINE); MapView.bricks(sr, x, y, R); }
        }
        // 지역 경계 (진한 선), 고른 지역 (흰 선)
        for (Map.Entry<Campaign.WorldLand, float[]> m : centers.entrySet()) {
            Campaign.WorldLand w = m.getKey(); float[] p = m.getValue();
            boolean sel = w.region.equals(selected);
            for (int k = 0; k < 6; k++) {
                double a = Math.toRadians(60 * k);
                float nx = p[0] + (float) Math.cos(a) * R * SQ3, ny = p[1] + (float) Math.sin(a) * R * SQ3;
                Campaign.WorldLand nb = at(nx, ny);
                if (nb != null && nb.region.equals(w.region)) continue;
                double a1 = Math.toRadians(60 * k - 30), a2 = Math.toRadians(60 * k + 30);
                float x1 = p[0] + (float) Math.cos(a1) * R, y1 = p[1] + (float) Math.sin(a1) * R;
                float x2 = p[0] + (float) Math.cos(a2) * R, y2 = p[1] + (float) Math.sin(a2) * R;
                if (sel) sr.setColor(Color.WHITE); else sr.setColor(0.05f, 0.05f, 0.08f, 1);
                sr.rectLine(x1, y1, x2, y2, sel ? 4f : 3f);
            }
        }
        sr.end();
        batch.begin();
        // 지역 이름
        BitmapFont f = theme.small;
        for (Campaign.Region r : c.regions) {
            if (r.lands.isEmpty() || runMode && !r.id.equals(selected) && !c.reclaimed.contains(r.id)) continue;
            float sx = 0, sy = 0;
            for (Campaign.WorldLand w : r.lands) { float[] p = centers.get(w); sx += p[0]; sy += p[1]; }
            sx /= r.lands.size(); sy /= r.lands.size();
            String t = (c.reclaimed.contains(r.id) ? "★ " : "") + r.name + (!runMode && !c.reclaimed.contains(r.id) && c.pressureLevel(r) > 0 ? " ▲" + c.pressureLevel(r) : "");
            gl.setText(f, t);
            float x = getX() + sx - gl.width / 2, y = getY() + sy + gl.height / 2;
            batch.setColor(0, 0, 0, 0.65f * parentAlpha);
            batch.draw(theme.whiteRegion(), x - 4, y - gl.height - 4, gl.width + 8, gl.height + 8);
            batch.setColor(Color.WHITE);
            f.setColor(Color.WHITE);
            f.draw(batch, t, x, y);
        }
        f.setColor(Color.WHITE);
    }

    private Campaign.WorldLand at(float x, float y) {
        for (Map.Entry<Campaign.WorldLand, float[]> m : centers.entrySet()) {
            float dx = m.getValue()[0] - x, dy = m.getValue()[1] - y;
            if (dx * dx + dy * dy < R * R * 0.25f) return m.getKey();
        }
        return null;
    }

    private void hex(float cx, float cy, float r) {
        List<float[]> v = new ArrayList<>();
        for (int k = 0; k < 6; k++) { double a = Math.toRadians(60 * k + 30); v.add(new float[]{cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r}); }
        for (int k = 0; k < 6; k++) { float[] a = v.get(k), b = v.get((k + 1) % 6); sr.triangle(cx, cy, a[0], a[1], b[0], b[1]); }
    }
}
