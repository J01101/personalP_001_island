package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 카드 한 장: 종이 바탕, 속도 색 테두리, 위쪽 그림칸(비용·빠름/느림), 이름, 효과, 원소, 범위·대상.
 *  - 간단히(손패, 카드 고르기 창): 핵심 효과만
 *  - 자세히(크게 보기): 효과 전문, 원소 조건까지
 * 그림칸에는 카드가 하는 일(효과 그림 + 숫자)을 크게, 수호자 고유 카드는 그 수호자 문양을 구석에 작게.
 * 겹친 손패에서도 구분되게 효과 그림은 보이는 쪽(왼쪽, 고른 카드 오른쪽에서는 오른쪽)에 붙인다.
 */
class CardView extends Table {
    final Snapshot.CardView card;
    private final Theme theme; private final Color edge;
    private final Table cost, speed; private Table chip, where;
    private final float w, h, pad;
    /** 그림칸 높이 (자리가 없으면 0: 비용과 속도만 한 줄로) */
    private float artH;
    private Art art;

    static Color speedColor(Snapshot.CardView c) { return c.fast ? Theme.CARD_FAST : Theme.CARD_SLOW; }
    /** 길 고르기의 유산·지역 도구 */
    static boolean tool(Snapshot.CardView c) { return c.id != null && c.id.startsWith("tool:"); }
    static String costText(Snapshot.CardView c) { return tool(c) ? "유" : c.cost < 0 ? "선" : String.valueOf(c.cost); }
    /** 비용 동그라미 */
    static Table cost(Theme theme, Snapshot.CardView c, int size) {
        Table t = new Table(); t.setBackground(theme.box(speedColor(c), Theme.GOLD, size / 2, 2));
        Label l = Ui.label(theme, costText(c), size >= 40 ? "head" : "default", Color.WHITE); l.setAlignment(Align.center);
        t.add(l).size(size); return t;
    }

    /** w, h: 놓일 크기 (글이 넘치지 않게 맞추는 데 씀). mark: 그림칸 위 꼬리표 (null 가능) */
    CardView(Theme theme, Snapshot.CardView card, float w, float h, boolean highlight, boolean detail, String mark, Color markColor) { this(theme, card, w, h, highlight, detail, mark, markColor, detail ? 170 : h * 0.42f); }
    /** maxArt: 그림칸 높이 한도 (윗부분만 내미는 카드는 낮게 해서 이름이 보이게) */
    CardView(Theme theme, Snapshot.CardView card, float w, float h, boolean highlight, boolean detail, String mark, Color markColor, float maxArt) {
        this.card = card; this.theme = theme; this.w = w; this.h = h; edge = speedColor(card);
        setHighlight(highlight);
        pad = detail ? 22 : 15;
        float tw = w - pad * 2;
        pad(pad).top().left();

        // 글: 먼저 필요한 높이를 재고, 남는 만큼 그림칸을 키운다
        String nameStyle = detail ? "headBig" : "head"; BitmapFont nf = detail ? theme.headBig : theme.head;
        // 수호자 고유 카드: "재버워크의"는 작게 윗줄에, 카드마다 다른 뒷말을 크게
        String owner = owner(card.name), own = card.name.substring(owner.length()).trim();
        float nameH = height(nf, own, tw) + (owner.isEmpty() ? 0 : height(theme.tiny, owner, tw)), foot = 0;
        boolean els = !card.elements.isEmpty() && !card.elements.equals("-");
        // 쓸 땅이 정해진 카드: 그림칸 바로 아래에 띠로. 윗부분만 보이는 낮은 카드는 이름이 밀리지 않게 띠는 맨 아래, 위에는 그림 꼬리표만
        String only = card.only(); boolean low = !detail && maxArt <= 60, band = !only.isEmpty() && !low;
        String range = card.range == null || card.range.isEmpty() ? "" : !only.isEmpty() && !detail ? card.range : detail ? card.range + " · 대상: " + card.targetLong
                : card.range.equals("수호자 대상") ? card.range : card.range + " · " + card.target;
        if (els || card.cost < 0) foot += 24;
        if (!range.isEmpty()) foot += height(theme.smallBold, range, tw);
        if (!only.isEmpty()) foot += BAND + 5;
        float room = h - pad * 2 - nameH - foot - 14; // 그림칸을 뺀 글 자리
        Fit fit;
        if (detail) fit = new Fit(card.text, "default");
        else {
            fit = h < 215 ? null : fit(card, tw, room - 54); // 그림칸(최소 48)을 두고 맞춰 보고
            if (fit == null || fit.cut) fit = fit(card, tw, room - 38); // 안 되면 그림 없이 비용 줄만
        }
        String body = fit.text, style = fit.style;
        float textH = textHeight(style, body, tw);
        if (detail && card.conds != null) for (int i = 0; i < card.conds.size(); i++) textH += height(theme.normalBold, cond(card, i), tw) + 6;
        artH = Math.min(maxArt, room - textH - 6);
        if (artH < 44) artH = 0;

        int cs = detail ? 50 : 40;
        cost = cost(theme, card, cs); cost.setSize(cs, cs); cost.setTouchable(Touchable.disabled);
        speed = Ui.chip(theme, card.fast ? "빠름" : "느림", edge, Color.WHITE);
        if (artH > 0) {
            art = new Art(theme, card, detail);
            add(art).size(tw, artH).padBottom(6).row();
            addActor(speed); speed.pack();
        } else { add().height(cs - 6).padBottom(4).row(); addActor(speed); speed.pack(); }

        if (band) add(band(only, true)).width(tw).height(BAND).padBottom(5).row();
        if (!owner.isEmpty()) add(Ui.label(theme, owner, "tiny", Theme.INK_DIM)).left().row();
        Label name = Ui.label(theme, own, nameStyle, Theme.INK);
        name.setWrap(true); name.setAlignment(Align.left);
        add(name).width(tw).left().row();
        Table line = new Table(); line.setBackground(theme.tint(Theme.GOLD));
        add(line).width(tw).height(1.5f).padTop(3).padBottom(3).row();
        for (String t : body.split("\n")) add(ink(t, limit(t) ? style + "Bold" : style, lineColor(t))).width(tw).left().row();
        if (detail && card.conds != null) for (int i = 0; i < card.conds.size(); i++) add(ink(cond(card, i), "defaultBold", lineColor(cond(card, i)))).width(tw).left().padTop(6).row();
        add().expandY().row();
        if (els) add(elements(tw)).height(24).left().row();
        else if (card.cost < 0) add(ink(tool(card) ? "유산 · 도구" : "선천 능력", "small", Color.valueOf("7a4f10"))).width(tw).height(24).left().row();
        if (!range.isEmpty()) add(ink(range, "smallBold", Theme.INK)).width(tw).left().row();

        if (!only.isEmpty() && low) {
            add(band(only, true)).width(tw).height(BAND).padTop(5).row();
            where = band(only, false); addActor(where); where.pack();
        }

        if (mark != null) { chip = Ui.chip(theme, mark, markColor, Color.WHITE); addActor(chip); chip.pack(); chip.setTouchable(Touchable.disabled); }
        addActor(cost);
        costRight(false);
    }

    private static final float BAND = 26;
    /** 띠에 넣는 그림의 폭 (높이 20) */
    private float pic(String name) { TextureRegion r = theme.image(name); return r == null ? 0 : 20f * r.getRegionWidth() / r.getRegionHeight(); }
    /** 띠에 넣는 그림. 말은 크림색 테두리라 노란 띠에 묻히므로 어두운 바탕을 깐다 */
    private Actor bandPic(String name) {
        Image i = new Image(theme.image(name)); if (!name.startsWith("piece_")) return i;
        Table b = new Table(); b.setBackground(theme.box(Theme.INK, Theme.INK, 4, 0)); b.add(i).size(pic(name) - 2, 18); return b;
    }
    private static float width(BitmapFont f, String s) { return new GlyphLayout(f, s).width; }
    /** 쓸 수 있는 땅 띠: 땅·말 그림 + "버섯숲·웅덩이만". 노란 띠 = 지도에 켜지는 노란 땅. text 가 false 면 그림만 (그림이 없으면 글) */
    private Table band(String only, boolean text) {
        Table t = new Table(); t.setBackground(theme.box(Theme.HIGHLIGHT, Theme.INK, 6, 2)); t.left().pad(0, 6, 0, 6); t.setTouchable(Touchable.disabled);
        List<String> pics = new ArrayList<>();
        for (String s : card.target.split("/")) {
            String k = Theme.terrainKey(s);
            if (k != null && theme.image("terrain_" + k) != null) pics.add("terrain_" + k);
            else if (s.startsWith("주민")) pics.add("piece_native");
            else if (s.startsWith("침식Ⅱ")) { pics.add("piece_town"); pics.add("piece_fort"); }
            else if (s.equals("얼룩 땅")) pics.add("piece_blight");
        }
        for (int i = pics.size() - 1; i >= 0; i--) if (theme.image(pics.get(i)) == null) pics.remove(i);
        float pw = 0; for (String s : pics) pw += pic(s) + 3;
        if (text) { // 좁은 카드: 글을 조금 작게, 그래도 넘치면 그림을 빼서 띠 안에 글이 다 들어가게
            float room = w - pad * 2 - 12; boolean big = width(theme.smallBold, only) + pw <= room;
            if (!big && width(theme.tinyBold, only) + pw > room) { pics.clear(); big = width(theme.smallBold, only) <= room; }
            for (String s : pics) t.add(bandPic(s)).size(pic(s), 20).padRight(3);
            Label l = Ui.label(theme, only, big ? "smallBold" : "tinyBold", Theme.INK); l.setEllipsis(true);
            t.add(l).minWidth(0).growX().left();
            return t;
        }
        for (String s : pics) t.add(bandPic(s)).size(pic(s), 20).padRight(3);
        if (pics.isEmpty()) t.add(Ui.label(theme, only, "smallBold", Theme.INK)).left();
        return t;
    }

    /** 제약 조건 줄 (★ 원소 조건, 거점에서만): 굵게, 갈색으로 */
    private static final Color LIMIT = Color.valueOf("7a4f10");
    private static boolean limit(String line) { return line.startsWith("★") || line.startsWith("거점"); }
    private static final Color MET = Color.valueOf("1f6b35"); private static final String ON = "★켜짐 ";
    private static Color lineColor(String line) { return line.startsWith(ON) ? MET : limit(line) ? LIMIT : Theme.INK; }
    /** 모자란 원소. "" = 채움, null = 셈할 수 없거나 원소 조건이 아님 */
    private static String lack(Snapshot.CardView c, int i) { return i < c.condLack.size() ? c.condLack.get(i) : null; }
    /** 크게 보기의 조건 줄 */
    private static String cond(Snapshot.CardView c, int i) {
        String l = lack(c, i); return l == null ? "★ " + c.conds.get(i) : l.isEmpty() ? ON + c.conds.get(i) : "★ " + c.conds.get(i) + " (" + l + " 부족)";
    }
    private float textHeight(String style, String body, float tw) {
        boolean n = style.equals("default"), s = style.equals("small"); float h = 0;
        for (String t : body.split("\n")) h += height(limit(t) ? n ? theme.normalBold : s ? theme.smallBold : theme.tinyBold : n ? theme.normal : s ? theme.small : theme.tiny, t, tw);
        return h;
    }

    /** 카드에 넣을 효과 글과 글꼴. cut = 뒤가 잘렸음 */
    private static final class Fit {
        String text, style; boolean cut;
        Fit(String t, String s) { text = t; style = s; }
    }
    /** 짧은 효과를 높이 left 에 맞춘다: 작은 글꼴 → 조건은 "★ 추가 효과"(채웠으면 "★켜짐 추가 효과", 모자라면 "★ 체스1 부족")로 → 한 줄로 잇기 → 아주 작은 글꼴 → 뒤 줄 "…" (전문은 한 번 더 누르면) */
    private Fit fit(Snapshot.CardView card, float tw, float left) {
        String main = card.brief == null || card.brief.isEmpty() ? card.text : card.brief, all = main, brief = main;
        if (card.conds != null && !card.conds.isEmpty()) { 
            String s = "★ 추가 효과";
            for (int i = 0; i < card.conds.size(); i++) {
                String l = lack(card, i); all += "\n" + (l != null && l.isEmpty() ? ON : "★") + card.conds.get(i);
                if (l != null) s = l.isEmpty() ? ON + "추가 효과" : "★ " + l + " 부족";
            }
            brief = main + "\n" + s;
        }
        // 줄을 잇되 조건과 거점은 새 줄에
        String joined = brief.replace("\n★", "\u0001").replace("\n거점", "\u0002").replace("\n또는", " 또는").replace("\n", ", ").replace("\u0001", "\n★").replace("\u0002", "\n거점");
        String[][] tries = {{all, "default"}, {all, "small"}, {brief, "default"}, {brief, "small"}, {joined, "small"}, {joined, "tiny"}};
        for (String[] t : tries) if (textHeight(t[1], t[0], tw) <= left) return new Fit(t[0], t[1]);
        String[] ls = joined.split("\n"); String body = joined;
        for (int keep = ls.length - 1; keep >= 1 && textHeight("tiny", body, tw) > left; keep--) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < keep; i++) sb.append(ls[i]).append('\n');
            body = sb.append("…").toString();
        }
        Fit f = new Fit(body, "tiny"); f.cut = true;
        return f;
    }

    private boolean raised;
    void setHighlight(boolean on) { raised = on; setBackground(theme.box(Theme.PAPER.cpy().lerp(edge, 0.12f), on ? Theme.HIGHLIGHT : edge, 13, on ? 5 : 4)); }

    /** 비용 동그라미를 오른쪽 위로 (부채꼴에서 왼쪽이 가려지는 카드). 꼬리표와 빠름·느림은 반대쪽 */
    void costRight(boolean r) {
        if (art != null) art.right = r;
        float o = 5, cy = h - o - cost.getHeight();
        cost.setPosition(r ? w - o - cost.getWidth() : o, cy);
        speed.setPosition(r ? pad + 4 : w - pad - speed.getWidth() - 4, artH > 0 ? h - pad - artH + 4 : cy + 4);
        if (where != null) where.setPosition(artH > 0 ? r ? pad + 4 : w - pad - where.getWidth() - 4 : r ? pad + speed.getWidth() + 8 : w - pad - speed.getWidth() - where.getWidth() - 8, artH > 0 ? h - pad - where.getHeight() - 3 : cy + 4);
        // 꼬리표: 겹쳐 있을 때는 카드 위쪽 모서리에 걸치고, 올라온 카드는 비용 옆에. 어느 쪽도 그림과 이름을 가리지 않는다
        if (tag != null) tag.setPosition(raised ? o + cost.getWidth() + 5 : r ? w - tag.getWidth() - 2 : 2, raised ? h - 5 - tag.getHeight() : h - 6);
        if (chip != null) chip.setPosition(r ? o + 6 : w - 11 - chip.getWidth(), h - 5 - chip.getHeight());
    }

    private Table tag;
    /** 손패 꼬리표 (모자란 에너지, 공격 막기 등). 자리는 costRight 가 정한다 */
    void tag(String text, Color bg) {
        tag = Ui.chip(theme, text, bg, Color.WHITE); tag.setTouchable(Touchable.disabled);
        addActor(tag); tag.pack(); costRight(false);
    }

    /** 지금 낼 수 있는 카드: 속도 색 테두리 바깥에 금색 빛 테두리를 하나 더 */
    void ready() { ready = theme.box(Theme.HIGHLIGHT, null, 16); }
    private Drawable ready;

    /** 낼 수 없는 카드: 뒤 카드가 비치지 않게 어두운 막을 덮는다 */
    void shade(float a) {
        Table s = new Table(); s.setBackground(theme.box(new Color(0.05f, 0.03f, 0.1f, a), null, 13));
        s.setBounds(0, 0, w, h); s.setTouchable(Touchable.disabled); addActor(s);
    }

    private boolean gray;
    /** 버린 카드: 색을 빼고 어둡게 */
    void gray() { gray = true; }
    private static ShaderProgram grayShader;
    private static ShaderProgram grayShader() {
        if (grayShader == null) grayShader = new ShaderProgram(
                "attribute vec4 a_position;\nattribute vec4 a_color;\nattribute vec2 a_texCoord0;\nuniform mat4 u_projTrans;\nvarying vec4 v_color;\nvarying vec2 v_uv;\n"
                + "void main() { v_color = a_color; v_color.a = v_color.a * (255.0/254.0); v_uv = a_texCoord0; gl_Position = u_projTrans * a_position; }",
                "#ifdef GL_ES\nprecision mediump float;\n#endif\nvarying vec4 v_color;\nvarying vec2 v_uv;\nuniform sampler2D u_texture;\n"
                + "void main() { vec4 c = v_color * texture2D(u_texture, v_uv); float g = dot(c.rgb, vec3(0.299, 0.587, 0.114)); gl_FragColor = vec4(vec3(g * 0.5), c.a); }");
        return grayShader;
    }
    @Override public void draw(Batch batch, float parentAlpha) {
        boolean on = gray && grayShader().isCompiled();
        if (on) batch.setShader(grayShader());
        super.draw(batch, parentAlpha);
        if (on) batch.setShader(null);
    }

    @Override protected void drawBackground(Batch batch, float parentAlpha, float x, float y) {
        if (ready != null && !raised) { batch.setColor(1, 1, 1, parentAlpha); ready.draw(batch, x - 4, y - 4, w + 8, h + 8); }
        super.drawBackground(batch, parentAlpha, x, y);
        // 안쪽 가는 금색 틀
        batch.setColor(Theme.GOLD.r, Theme.GOLD.g, Theme.GOLD.b, 0.75f * parentAlpha);
        TextureRegion p = theme.whiteRegion(); float o = 7, t = 1.5f;
        batch.draw(p, x + o, y + o, w - o * 2, t); batch.draw(p, x + o, y + h - o - t, w - o * 2, t);
        batch.draw(p, x + o, y + o, t, h - o * 2); batch.draw(p, x + w - o - t, y + o, t, h - o * 2);
        batch.setColor(Color.WHITE);
    }

    private static final String[] ELS = {"불꽃", "el_fire", "눈물", "el_tear", "체스", "el_chess", "시간", "el_time", "별", "el_star", "그림자", "el_shadow", "버섯", "el_mushroom"};
    /** 원소 그림 (없으면 null) */
    static TextureRegion elementImage(Theme theme, String name) {
        for (int i = 0; i < ELS.length; i += 2) if (ELS[i].equals(name)) return theme.image(ELS[i + 1]);
        return null;
    }
    /** 원소: 그림 + 이름 (2개부터 숫자). 자리가 모자라면 이름을 뺀다 */
    private Table elements(float tw) {
        String[] parts = card.elements.split(" ");
        Table t = new Table(); t.left();
        for (int pass = 0; pass < 2; pass++) {
            t.clearChildren();
            for (String e : parts) {
                String name = e.replaceAll("\\d+$", ""), n = e.substring(name.length());
                if (n.equals("1")) n = "";
                TextureRegion r = elementImage(theme, name);
                if (r != null) t.add(new Image(r)).size(18).padRight(3);
                t.add(Ui.label(theme, r != null && pass == 1 ? n : name + n, "small", Theme.INK)).padRight(8);
            }
            if (t.getPrefWidth() <= tw + 8) break;
        }
        return t;
    }

    private Label ink(String t, String style, Color c) {
        Label l = Ui.label(theme, t, style, c); l.setWrap(true); l.setAlignment(Align.topLeft); return l;
    }

    /** 줄바꿈했을 때 라벨 높이 */
    static float height(BitmapFont f, String t, float w) {
        GlyphLayout g = new GlyphLayout(f, t, Color.WHITE, w, Align.left, true);
        return g.height - f.getCapHeight() + f.getLineHeight();
    }

    /** 그림칸: 빛살 바탕 + 효과 그림(숫자) 최대 2개 + 구석의 수호자 문양 */
    private static final class Art extends Actor {
        private final Theme theme; private final TextureRegion bg, emblem; private final Color tint; private final boolean detail;
        private final List<String[]> effects;
        /** 오른쪽에 붙여 그리기 (왼쪽이 가려지는 카드) */
        boolean right;
        Art(Theme theme, Snapshot.CardView c, boolean detail) {
            this.theme = theme; this.detail = detail; setTouchable(Touchable.disabled);
            TextureRegion b = theme.image("card_art_bg"); bg = b == null ? null : new TextureRegion(b);
            effects = effects(c); tint = speedColor(c);
            String em = emblem(c.name); emblem = em == null ? null : theme.image(em);
            if (effects.isEmpty()) effects.add(new String[]{em == null ? "card_art_power" : em, ""});
        }
        @Override public void draw(Batch batch, float a) {
            float x = getX(), y = getY(), w = getWidth(), h = getHeight();
            batch.setColor(Theme.GOLD.r, Theme.GOLD.g, Theme.GOLD.b, a); batch.draw(theme.whiteRegion(), x, y, w, h);
            batch.setColor(1, 1, 1, a);
            if (bg != null) { // 비율을 지키며 가운데를 잘라 쓴다
                int tw = bg.getTexture().getWidth(), th = Math.max(1, Math.round(tw * (h - 4) / (w - 4)));
                bg.setRegion(0, (bg.getTexture().getHeight() - th) / 2, tw, th);
                batch.setColor(tint.r, tint.g, tint.b, a); // 바탕은 회색 그림에 속도 색을 입힌다
                batch.draw(bg, x + 2, y + 2, w - 4, h - 4);
                batch.setColor(1, 1, 1, a);
            }
            // 큰 그림칸은 비용 동그라미 아래에, 낮은 그림칸은 비용 옆에
            boolean low = h < 96;
            float s = detail ? h * 0.6f : low ? h * 0.62f : Math.min(h * 0.62f, 78), s2 = s * 0.74f, gap = s * 0.12f;
            float total = s + (effects.size() > 1 ? gap + s2 : 0), at = detail ? (w - total) / 2 : low ? 34 : 7;
            float iy = y + (detail || low ? (h - s) / 2 : 7);
            float ix = right ? x + w - at - s : x + at;
            icon(batch, effects.get(0), ix, iy, s, a);
            if (effects.size() > 1) icon(batch, effects.get(1), right ? ix - gap - s2 : ix + s + gap, detail ? iy : y + Math.min(32, h - s2 - 4), s2, a); // 속도 칩 위로 올린다
            if (emblem != null && h >= 62) { // 수호자 문양: 비용의 반대쪽 위 구석에 작게
                float e = detail ? 44 : low ? 26 : 32; batch.setColor(1, 1, 1, a); batch.draw(emblem, right ? x + 6 : x + w - e - 6, y + h - e - 6, e, e);
            }
            batch.setColor(Color.WHITE);
        }
        private void icon(Batch batch, String[] ef, float x, float y, float s, float a) {
            TextureRegion r = theme.image(ef[0]);
            batch.setColor(1, 1, 1, a);
            if (r != null) batch.draw(r, x, y, s, s);
            if (ef[1].isEmpty()) return;
            BitmapFont f = theme.mapFx; GlyphLayout g = new GlyphLayout(f, ef[1]);
            f.setColor(1, 1, 1, a); f.draw(batch, ef[1], x + s - g.width + s * 0.08f, y + g.height + 1); f.setColor(Color.WHITE);
        }
    }

    private static final String[] OWNERS = {"재버워크의 ", "card_art_jabber", "체셔의 ", "card_art_cheshire", "여왕의 ", "card_art_queen", "애벌레의 ", "card_art_caterpillar"};
    /** 수호자 고유 카드 이름의 앞말 ("재버워크의"), 아니면 "" */
    static String owner(String name) { for (int i = 0; i < OWNERS.length; i += 2) if (name.startsWith(OWNERS[i])) return OWNERS[i].trim(); return ""; }
    private static String emblem(String name) { for (int i = 0; i < OWNERS.length; i += 2) if (name.startsWith(OWNERS[i])) return OWNERS[i + 1]; return null; }

    /** 짧은 효과 줄에서 찾는 말 -> 그림. 위에서부터 먼저 맞는 것 */
    private static final String[] PICS = {"강화 막기", "act_nobuild", "공격 막기", "act_noattack", "주민 보호", "token_defend", "방어", "token_defend",
            "병정 습격", "token_beast", "주민 반격", "piece_native", "주민 선제", "piece_native", "피해", "act_damage", "혼란", "act_fear",
            "밀기", "act_push", "끌기", "act_pull", "격하", "act_down", "빠르게", "act_fast", "에너지", "act_energy", "회수", "act_reclaim", "카드", "act_card", "원소", "el_star",
            "미로", "token_wilds", "다과회", "token_disease", "말다툼", "token_strife", "병정", "token_beast", "얼룩", "piece_blight", "주민", "piece_native", "침식", "act_remove"};
    /** 카드가 하는 일을 앞에서부터 최대 2개: {그림 이름, 숫자}. "거점:" 과 "★" 줄은 조건이라 뺀다 */
    static List<String[]> effects(Snapshot.CardView c) {
        List<String[]> out = new ArrayList<>();
        String b = c.brief == null ? "" : c.brief;
        if (b.isEmpty() && c.text.contains("꿈조각")) out.add(new String[]{"presence_0", "+1"});
        for (String line : b.replace(", ", "\n").split("\n")) {
            String t = line.startsWith("또는 ") ? line.substring(3) : line;
            if (t.startsWith("거점") || t.startsWith("★")) break;
            for (int i = 0; i < PICS.length && out.size() < 2; i += 2) if (t.contains(PICS[i])) {
                String n = t.replaceAll("^.*?([+-]?\\d+)$", "$1");
                out.add(new String[]{PICS[i + 1], n.equals(t) ? "" : PICS[i + 1].equals("act_remove") ? n.replace("-", "") : n});
                break;
            }
        }
        return out;
    }
}
