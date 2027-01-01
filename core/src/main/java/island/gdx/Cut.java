package island.gdx;

import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

/**
 * 오려 낸 종이 그림을 그리는 도구 (OpeningArt, OpeningSoldier 가 쓴다).
 * 좌표는 오프닝 그림의 것: 1026x2280, 왼쪽 위가 0, y 는 아래로. 회전은 시계 반대 방향(도).
 * 색은 jpg, 오린 모양은 따로 둔 흑백 png 라서 셰이더가 둘을 합친다.
 */
class Cut implements Disposable {
    static final float W = 1026, H = 2280;

    /** 2x3 변환. x' = ax+by+c, y' = dx+ey+f */
    static final class M {
        final float a, b, c, d, e, f;
        M(float a, float b, float c, float d, float e, float f) { this.a = a; this.b = b; this.c = c; this.d = d; this.e = e; this.f = f; }
        /** 먼저 o 를, 그다음 이것을 */
        M x(M o) { return new M(a * o.a + b * o.d, a * o.b + b * o.e, a * o.c + b * o.f + c, d * o.a + e * o.d, d * o.b + e * o.e, d * o.c + e * o.f + f); }
        M move(float x, float y) { return new M(a, b, a * x + b * y + c, d, e, d * x + e * y + f); }
        M scale(float x, float y) { return new M(a * x, b * y, c, d * x, e * y, f); }
        /** (px,py) 를 축으로 deg 만큼 돌린다 */
        M turn(float deg, float px, float py) { return turn(deg, px, py, 1, 1); }
        M turn(float deg, float px, float py, float sx, float sy) {
            float r = deg * 0.017453293f, k = cos(r), s = sin(r);
            return x(new M(k * sx, s * sy, px - k * sx * px - s * sy * py, -s * sx, k * sy, py + s * sx * px - k * sy * py));
        }
        float px(float x, float y) { return a * x + b * y + c; }
        float py(float x, float y) { return d * x + e * y + f; }
    }
    static final M ONE = new M(1, 0, 0, 0, 1, 0);

    static float sin(float x) { return (float) Math.sin(x); }
    static float cos(float x) { return (float) Math.cos(x); }
    static float exp(float x) { return (float) Math.exp(x); }
    static float pow(float x, float p) { return (float) Math.pow(x, p); }
    static float clamp(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }
    static float mix(float a, float b, float t) { return a + (b - a) * t; }
    /** a 에서 b 사이를 부드럽게 0→1 */
    static float ss(float a, float b, float t) { float u = clamp((t - a) / (b - a)); return u * u * (3 - 2 * u); }
    /** 천천히 출발해 빠르게 지나고 천천히 멈춤 */
    static float io(float a, float b, float t) { float u = clamp((t - a) / (b - a)), p = pow(u, 2.4f); return p / (p + pow(1 - u, 2.4f)); }
    /** 조금 넘쳤다가 돌아옴 */
    static float back(float a, float b, float t, float k) { float u = clamp((t - a) / (b - a)) - 1; return 1 + (k + 1) * u * u * u + k * u * u; }
    /** c 에서 한 번 불쑥 */
    static float bump(float t, float c, float w) { float u = (t - c) / w; return exp(-4 * u * u); }
    /** 1초에 f 칸씩 끊어 움직이는 시간 */
    static float step(float t, float f) { return (float) Math.floor(t * f + 1e-4) / f; }

    // ---------------------------------------------------------------- 그림
    static final class Spr { float u, v, u2, v2, ox, oy, w, h; }
    /** 조각 모음 한 장: 색(jpg) + 모양(png) + 자리(txt). "~이름"은 그 조각의 그림자 */
    static final class Sheet implements Disposable {
        final Texture color, mask; private final Map<String, Spr> parts = new HashMap<>();
        Sheet(String name) {
            color = texture(name + ".jpg", true); mask = texture(name + "_a.png", true);
            float w = color.getWidth(), h = color.getHeight();
            for (String l : Gdx.files.internal("images/" + name + ".txt").readString("UTF-8").split("\n")) {
                String[] p = l.trim().split(" "); if (p.length < 8) continue;
                float[] n = new float[8]; for (int i = 1; i < 8; i++) n[i] = Float.parseFloat(p[i]);
                Spr s = new Spr(); s.u = n[1] / w; s.v = n[2] / h; s.u2 = (n[1] + n[3]) / w; s.v2 = (n[2] + n[4]) / h; s.ox = n[5]; s.oy = n[6]; s.w = n[3] / n[7]; s.h = n[4] / n[7];
                parts.put(p[0], s);
            }
        }
        Spr get(String n) { return parts.get(n); }
        @Override public void dispose() { color.dispose(); mask.dispose(); }
    }
    static Texture texture(String file, boolean mip) {
        Texture t = new Texture(Gdx.files.internal("images/" + file), Pixmap.Format.RGB888, mip);
        t.setFilter(mip ? Texture.TextureFilter.MipMapLinearLinear : Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); return t;
    }

    // ---------------------------------------------------------------- 셰이더
    private static final String VERT = "attribute vec4 a_position; attribute vec4 a_color; attribute vec2 a_texCoord0; uniform mat4 u_projTrans; varying vec4 v_color; varying vec2 v_uv; varying vec2 v_pos;\n"
            + "void main() { v_color = a_color; v_color.a *= 255.0 / 254.0; v_uv = a_texCoord0; v_pos = a_position.xy; gl_Position = u_projTrans * a_position; }";
    private static final String HEAD = "#ifdef GL_ES\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n#endif\n"
            + "varying vec4 v_color; varying vec2 v_uv; varying vec2 v_pos; uniform sampler2D u_texture; uniform sampler2D u_mask;\n";
    /** 조각. u_gray: 0 그대로, 1 위에서부터 흑백으로(물건), 2 손가락 끝에서부터 굳음(병정), 3 굳은 자리에만 나타남(새 카드) */
    private static final String SPRITE = HEAD + "uniform float u_gray; uniform vec4 u_rect; uniform float u_p;\n"
            + "float far(vec2 p) { vec2 d = p - vec2(550.0, 935.0); float a = atan(d.y, d.x); return length(d) + 24.0 * sin(a * 3.0 + 1.0) + 13.0 * sin(a * 7.0 + 2.0) + 8.0 * sin(a * 13.0 + 0.5) + 4.0 * sin(a * 29.0 + 4.0); }\n"
            + "void main() { vec3 c = texture2D(u_texture, v_uv).rgb; float a = texture2D(u_mask, v_uv).r * v_color.a;\n"
            + " if (u_gray > 0.5 && u_gray < 1.5) { vec2 q = (v_uv - u_rect.xy) * u_rect.zw; float m = clamp((u_p * 1.2 - ((1.0 - q.y) * 0.8 + 0.2 * q.x + 0.05 * sin(q.x * 18.0) + 0.04 * sin(q.y * 22.0 + q.x * 9.0))) * 16.0, 0.0, 1.0);\n"
            + "  float g = pow(clamp(dot(c, vec3(0.36, 0.5, 0.14)) - 0.12, 0.0, 1.0), 1.25) * 0.86; c = mix(c, vec3(g * 0.99, g * 0.985, g * 1.01), m); }\n"
            + " else if (u_gray > 1.5) { float r = far(v_pos), g = clamp((u_p - r) * 0.25, 0.0, 1.0);\n"
            + "  if (u_gray > 2.5) a *= g; else c = mix(c, vec3(dot(c, vec3(0.299, 0.587, 0.114)) * 0.86 + 0.1), g);\n"
            + "  float e = (u_p - r - 3.0) / 4.0; e = u_p < 999.0 ? exp(-e * e) * 0.75 : 0.0; c = mix(c, vec3(0.988, 0.91, 0.804), e); }\n"
            + " gl_FragColor = vec4(c * v_color.rgb, a); }";
    /** 큰 그림에서 한 겹만 오려 그린다. u_flat = 1 이면 그 모양의 그림자(색은 정점 색). u_rim = 찢긴 가장자리의 흰 종이 */
    private static final String LAYER = HEAD + "uniform vec3 u_ch; uniform vec4 u_map; uniform float u_k; uniform float u_mid; uniform float u_inv; uniform float u_flat; uniform float u_rim;\n"
            + "void main() { vec3 t = texture2D(u_mask, v_uv * u_map.xy + u_map.zw).rgb; float m = clamp((dot(t, u_ch) - u_mid) * u_k + 0.5, 0.0, 1.0); if (u_inv > 0.5) m = 1.0 - m;\n"
            + " vec3 c = mix(texture2D(u_texture, v_uv).rgb * v_color.rgb, v_color.rgb, u_flat); float a = v_color.a;\n"
            + " if (u_rim > 0.5) { c = mix(c, vec3(0.94, 0.831, 0.69), t.g * a); a = 1.0; }\n"
            + " gl_FragColor = vec4(c, m * a); }";
    /** 굴의 고리 한 겹: 가운데를 둥글게 오리고, 그 안쪽에는 그림자만. u_wave = 흑백이 번진 가운데(x, y)와 거리 */
    private static final String RING = HEAD + "uniform vec3 u_view; uniform vec4 u_ring; uniform float u_cut; uniform vec3 u_wave;\n"
            + "void main() { vec2 p = (v_pos - u_view.xy) / u_view.z, q = p - u_ring.xy; vec3 c = texture2D(u_texture, v_uv).rgb; float al = 1.0;\n"
            + " if (u_cut > 0.5) { float a = atan(q.y, q.x), s = u_ring.z, h = u_ring.w, d = length(q) - 186.0 * s * (1.0 + 0.022 * sin(2.0 * a + h) + 0.014 * sin(3.0 * a + 2.0 * h));\n"
            + "  float w = max(1.0, 0.9 / u_view.z), e = (d / w - 1.5) / 1.8; c = mix(c, vec3(0.84, 0.549, 0.588), exp(-e * e) * 0.4 / w); al = clamp(d / (1.2 * w) + 0.5, 0.0, 1.0);\n"
            + "  float sh = d < 0.0 ? exp(d / (38.0 * s + 6.0)) * 0.55 : 0.0; float o = al + sh * (1.0 - al); c *= al / max(o, 0.001); al = o; }\n"
            + " if (u_wave.z > 0.0) { vec2 w = p - u_wave.xy; float d = length(w / vec2(0.72, 1.2)) + 14.0 * sin(atan(w.y, w.x) * 9.0), m = clamp((u_wave.z - d) / 90.0, 0.0, 1.0) * 0.5; c = mix(c, dot(c, vec3(0.3, 0.5, 0.2)) * vec3(0.99, 0.98, 1.04), m); }\n"
            + " gl_FragColor = vec4(c, al); }";
    final ShaderProgram sprite = program(SPRITE), layer = program(LAYER), ring = program(RING);
    private static ShaderProgram program(String frag) {
        ShaderProgram p = new ShaderProgram(VERT, frag);
        if (!p.isCompiled()) throw new IllegalStateException("셰이더: " + p.getLog());
        p.bind(); p.setUniformi("u_texture", 0); if (p.hasUniform("u_mask")) p.setUniformi("u_mask", 1);
        return p;
    }

    // ---------------------------------------------------------------- 그리기
    private Batch b; private final Matrix4 old = new Matrix4(), mine = new Matrix4();
    private float alpha = 1;
    /** 그림 좌표로 그리기 시작. (x, y) 는 그림 왼쪽 위가 놓일 자리, s 는 배율 */
    void begin(Batch batch, float x, float y, float s) {
        b = batch; old.set(b.getTransformMatrix()); mine.set(old).translate(x, y, 0).scale(s, -s, 1); b.setTransformMatrix(mine); b.setColor(1, 1, 1, 1);
    }
    void end() { b.setShader(null); b.setTransformMatrix(old); b.setColor(1, 1, 1, 1); }

    /** 오리지 않은 그림이나 단색 */
    void plain() { b.setShader(null); }
    private Sheet sheet;
    /** 이제부터 이 조각 모음으로 그린다 */
    void use(Sheet s) { b.setShader(sprite); sheet = s; mask(s.mask); sprite.setUniformf("u_gray", 0); alpha = 1; }
    void mask(Texture t) { b.flush(); t.bind(1); Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0); }
    /** 조각이 흑백으로 바뀌는 방식 (SPRITE 설명). p = 얼마나 */
    void gray(int mode, float p, Spr s) {
        b.flush(); sprite.setUniformf("u_gray", mode); sprite.setUniformf("u_p", p);
        if (s != null) sprite.setUniformf("u_rect", s.u, s.v, 1 / (s.u2 - s.u), 1 / (s.v2 - s.v));
    }
    void alpha(float a) { alpha = a; }

    private final float[] q = new float[20];
    private void at(int i, float x, float y, float c, float u, float v) { q[i] = x; q[i + 1] = y; q[i + 2] = c; q[i + 3] = u; q[i + 4] = v; }
    void quad(Texture t, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, float c, float u, float v, float u2, float v2) {
        at(0, x0, y0, c, u, v); at(5, x1, y1, c, u2, v); at(10, x2, y2, c, u2, v2); at(15, x3, y3, c, u, v2); b.draw(t, q, 0, 20);
    }
    static float color(float r, float g, float bl, float a) { return com.badlogic.gdx.graphics.Color.toFloatBits(clamp(r), clamp(g), clamp(bl), clamp(a)); }

    void part(Spr s, float x, float y, M m, float shade) {
        float x2 = x + s.w, y2 = y + s.h;
        quad(sheet.color, m.px(x, y), m.py(x, y), m.px(x2, y), m.py(x2, y), m.px(x2, y2), m.py(x2, y2), m.px(x, y2), m.py(x, y2), color(shade, shade, shade, alpha), s.u, s.v, s.u2, s.v2);
    }
    /** 제자리에 그리기 */
    void part(String n, M m, float shade) { Spr s = sheet.get(n); part(s, s.ox, s.oy, m, shade); }
    /** 그림자를 (dx, dy) 만큼 떨어뜨려 먼저 */
    void shadow(String n, float ox, float oy, M m, float dx, float dy, float dark) {
        Spr s = sheet.get("~" + n); float keep = alpha; alpha *= dark; part(s, s.ox + ox, s.oy + oy, new M(m.a, m.b, m.c + dx, m.d, m.e, m.f + dy), 1); alpha = keep;
    }
    /** 점마다 자리를 따로 정하는 그림판: (cols+1)x(rows+1) 개의 x, y, 색, u, v */
    void grid(Texture t, float[] g, int cols, int rows) {
        int w = (cols + 1) * 5;
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
            int i = r * w + c * 5;
            System.arraycopy(g, i, q, 0, 10); System.arraycopy(g, i + w + 5, q, 10, 5); System.arraycopy(g, i + w, q, 15, 5);
            b.draw(t, q, 0, 20);
        }
    }
    static void point(float[] g, int i, float x, float y, float c, float u, float v) { i *= 5; g[i] = x; g[i + 1] = y; g[i + 2] = c; g[i + 3] = u; g[i + 4] = v; }

    /** 한 겹 오려 그리기 시작: mask 의 ch 번째 색이 그 겹의 모양 */
    void layer(Texture mask, int ch, float k, float mid, boolean inv, boolean flat, float su, float sv, float ou, float ov) {
        if (b.getShader() != layer) b.setShader(layer);
        mask(mask);
        layer.setUniformf("u_ch", ch == 0 ? 1 : 0, ch == 1 ? 1 : 0, ch == 2 ? 1 : 0); layer.setUniformf("u_map", su, sv, ou, ov);
        layer.setUniformf("u_k", k); layer.setUniformf("u_mid", mid); layer.setUniformf("u_inv", inv ? 1 : 0); layer.setUniformf("u_flat", flat ? 1 : 0); layer.setUniformf("u_rim", 0);
    }
    void rim() { b.flush(); layer.setUniformf("u_rim", 1); }
    void ring(float vx, float vy, float vs, float cx, float cy, float s, float ph, boolean cut, float wx, float wy, float wr) {
        if (b.getShader() != ring) b.setShader(ring); else b.flush();
        ring.setUniformf("u_view", vx, vy, vs); ring.setUniformf("u_ring", cx, cy, s, ph); ring.setUniformf("u_cut", cut ? 1 : 0); ring.setUniformf("u_wave", wx, wy, wr);
    }
    @Override public void dispose() { sprite.dispose(); layer.dispose(); ring.dispose(); }
}
