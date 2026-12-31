package island.gdx;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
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
import com.badlogic.gdx.scenes.scene2d.ui.WidgetGroup;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import island.engine.Snapshot;

/**
 * 카드 한 장. 팝업북 모양: 위에 걸친 종이 리본(이름), 삽화, 물결 종이, 효과, 맨 아래 원소와 범위.
 *  - 비용은 수호자 무늬(재버워크 ♠, 여왕 ♥, 체셔 ♣, 애벌레 ◆, 공용은 동그라미) 안에. 테두리 색 = 빠름/느림
 *  - 간단히(손패, 카드 고르기 창): 효과를 그림 + 말 + 숫자로 한 줄씩. 자리가 모자라면 그림 + 숫자만 한 줄로, 조건은 띠로
 *  - 자세히(크게 보기): 효과와 원소 조건 전문
 * 삽화는 card_카드id.jpg (유산과 선천 능력은 LEND 중 하나). 리본과 무늬가 카드 밖으로 OUT 만큼 나오게 카드 몸은 그만큼 안쪽에 그린다.
 */
class CardView extends Table {
    final Snapshot.CardView card;
    private final Theme theme; private final Color edge;
    private final boolean detail, large; private final int suit;
    private final float w, h;
    /** 카드 몸의 폭과 높이 (왼쪽 OUT, 바닥 0 에서 시작), 테두리 두께, 리본 높이와 바닥, 비용 무늬 크기 */
    private final float bw, bh, fr, ribH, ribY, cs;
    /** 삽화 바닥과 높이 */
    private float artY, artH;
    private final TextureRegion art; private final float focus;
    private final Table cost, speed, pills; private final Label name; private final float nameScale;
    private Table chip, tag, where;
    private boolean right, raised, covered;

    /** 카드의 세로는 가로의 몇 배 (손패와 비슷하게) */
    static final float TALL = 1.47f;
    private static final float OUT = 7;
    /** 카드 종이, 리본 종이, 리본이 접힌 뒷면 */
    static final Color SHEET = Color.valueOf("efe2c6"), RIBBON = Color.valueOf("f8efda"), FOLD = Color.valueOf("a88f62");

    static Color speedColor(Snapshot.CardView c) { return c.fast ? Theme.CARD_FAST : Theme.CARD_SLOW; }
    /** 길 고르기의 유산·지역 도구 */
    static boolean tool(Snapshot.CardView c) { return c.id != null && c.id.startsWith("tool:"); }
    static String costText(Snapshot.CardView c) { return tool(c) ? "유" : c.cost < 0 ? "선" : String.valueOf(c.cost); }

    /** w, h: 놓일 크기 (글이 넘치지 않게 맞추는 데 씀). mark: 삽화 위 꼬리표 (null 가능) */
    CardView(Theme theme, Snapshot.CardView card, float w, float h, boolean highlight, boolean detail, String mark, Color markColor) { this(theme, card, w, h, highlight, detail, mark, markColor, Float.MAX_VALUE); }
    /** maxArt: 삽화 높이 한도 (아래쪽이 화면 밖으로 나가는 카드는 낮게 해서 효과가 보이게) */
    CardView(Theme theme, Snapshot.CardView card, float w, float h, boolean highlight, boolean detail, String mark, Color markColor, float maxArt) { this(theme, card, w, h, highlight, detail, mark, markColor, maxArt, false); }
    /** large: 카드끼리 견주는 창 (시작 카드 바꾸기). 삽화를 줄이고 효과 글을 크게. 자리가 모자라면 보통 크기로 */
    CardView(Theme theme, Snapshot.CardView card, float w, float h, boolean highlight, boolean detail, String mark, Color markColor, float maxArt, boolean large) {
        this.large = large; this.card = card; this.theme = theme; this.w = w; this.h = h; this.detail = detail; edge = speedColor(card); raised = highlight;
        bw = w - OUT * 2; bh = h - OUT; fr = detail ? 8 : bw < 170 ? 5 : 6;
        String owner = owner(card.name), own = card.name.substring(owner.length()).trim(); suit = suit(owner);
        BitmapFont nf = detail ? theme.headBig : theme.head;
        cs = detail ? 76 : bw < 170 ? large ? 42 : 48 : 58; ribH = nf.getLineHeight() * (detail ? 1.05f : 0.98f); ribY = h - OUT - 5 - ribH;
        float room = w - cs * 0.92f - 14; nameScale = Math.min(1, room / width(nf, own));
        name = Ui.label(theme, own, detail ? "headBig" : "head", Theme.INK); name.setAlignment(Align.center);
        if (nameScale < 1) name.setFontScale(nf.getScaleX() * nameScale);
        art = picture(theme, card); focus = focus(card.id);

        // 아래 줄: 원소와 범위
        float tw = bw - fr * 2 - (detail ? 22 : 8), footH = detail ? 34 : (large ? theme.smallBold : theme.tinyBold).getLineHeight() * 0.95f, footY = fr + (detail ? 6 : 2);
        Table foot = foot(tw); foot.setBounds(OUT + (bw - tw) / 2, footY, tw, footH); addActor(foot);

        // 글: 삽화를 최소한 남기면서 들어가는 가장 큰 모양을 고른다
        float top = ribY + ribH / 2, all = top - footY - footH - 2;
        Table body = null; float need = 0;
        if (detail) for (String style : new String[]{"default", "small"}) { body = full(tw, style); need = body.getPrefHeight(); if (need <= all - 130) break; }
        else {
            float[] arts = {Math.min(all * 0.5f, 104), Math.min(all * 0.4f, 74), 50};
            if (large) { body = brief(tw, false, false, true); need = body.getPrefHeight(); }
            if (!large || need > all - 40) pick: for (float least : arts) for (int look = 0; look < 4; look++) { // 0 보통, 1 보통 작게, 2 그림만, 3 그림만 작게
                body = brief(tw, look >= 2, look % 2 == 1, false); need = body.getPrefHeight();
                if (need <= all - least) break pick;
            }
        }
        float wave = waveH() * 0.55f; // 물결 종이의 크림색 아랫부분은 글 자리에 걸쳐도 된다
        artH = Math.max(0, Math.min(Math.min(maxArt, detail ? Math.max(210, Math.min(h * 0.46f, 260)) : all * 0.7f), all - need + (detail ? 0 : wave * 0.3f))); artY = top - artH;
        float textH = artY - footY - footH; body.setBounds(OUT + (bw - tw) / 2, footY + footH, tw, textH); if (detail || maxArt < all) body.top(); addActor(body);

        speed = Ui.chip(theme, card.fast ? "빠름" : "느림", edge, Color.WHITE); addActor(speed); speed.pack();
        pills = pills(); addActor(pills); pills.pack(); pills.setVisible(false);
        String only = card.only();
        if (!detail && !only.isEmpty()) { where = band(only, false); addActor(where); where.pack(); where.setVisible(false); }
        if (mark != null) { chip = Ui.chip(theme, mark, markColor, Color.WHITE); addActor(chip); chip.pack(); }
        addActor(name);
        cost = new Table(); Label l = Ui.label(theme, costText(card), detail || cs > 50 ? "headBig" : "head", Color.WHITE); l.setAlignment(Align.center);
        cost.add(l); cost.setSize(cs, cs); if (suit == 1) cost.padBottom(cs * 0.1f); addActor(cost);
        for (Actor c : getChildren()) c.setTouchable(Touchable.disabled);
        costRight(false);
    }
    private float waveH() { return detail ? 34 : bw < 170 ? 22 : 28; }

    // ---- 삽화
    /** 자기 삽화가 없는 것 (유산·도구, 선천 능력)이 빌려 쓰는 카드 삽화 */
    private static final String[] LEND = {"m_mirage", "m_spring", "M_veil", "m_deepwater", "m_flash", "m_stillness", "M_maelstrom", "m_dusk_chord"};
    private static TextureRegion picture(Theme theme, Snapshot.CardView c) {
        TextureRegion r = c.id == null ? null : theme.image("card_" + c.id.replace(':', '_'));
        return r != null ? r : theme.image("card_" + LEND[Math.abs(String.valueOf(c.name).hashCode() % LEND.length)]);
    }
    /** 삽화가 칸보다 길 때 남길 자리 (0 = 맨 위, 100 = 맨 아래). 적지 않은 카드는 30 */
    private static final String FOCUS = "ember_scorch50 ember_smoke45 ember_wildfire5 mist_echo0 M_stampede18 mist_tide50 mist_shade50 mist_sunken60 root_roar15 root_return55 root_shield35 seed_scatter5 seed_flower10 ";
    private static float focus(String id) {
        Matcher m = Pattern.compile("(?:^| )" + Pattern.quote(String.valueOf(id)) + "(\\d+) ").matcher(FOCUS); return (m.find() ? Integer.parseInt(m.group(1)) : 30) / 100f;
    }

    // ---- 자리와 상태
    void setHighlight(boolean on) { raised = on; place(); }
    /** 비용을 오른쪽 위로 (부채꼴에서 왼쪽이 가려지는 카드). 나머지도 따라서 뒤집는다 */
    void costRight(boolean r) { right = r; place(); }
    /** 다른 카드에 가려지는 카드: 효과를 비용 아래에 작은 딱지로 */
    void covered(boolean c) { covered = c; place(); }
    private void place() {
        if (cost == null) return;
        cost.setPosition(right ? w - cs : 0, h - cs);
        float in = cs * 0.92f; name.setBounds(right ? 6 : in, ribY, w - in - 6, ribH);
        float under = ribY - 4;
        speed.setPosition(right ? OUT + fr + 3 : w - OUT - fr - 3 - speed.getWidth(), under - speed.getHeight());
        boolean small = covered && !raised;
        pills.setVisible(small && artH > 40); pills.setPosition(right ? w - OUT - fr - 1 - pills.getWidth() : OUT + fr + 1, h - cs - 1 - pills.getHeight());
        if (where != null) { where.setVisible(small && artH > 40); where.setPosition(right ? OUT + fr + 3 : w - OUT - fr - 3 - where.getWidth(), under - speed.getHeight() - 4 - where.getHeight()); }
        // 꼬리표: 겹쳐 있을 때는 카드 위쪽 모서리에 걸치고, 올라온 카드는 삽화 아래쪽에
        if (tag != null) tag.setPosition(raised ? OUT + fr + 4 : right ? w - tag.getWidth() - 2 : 2, raised ? artY + waveH() * 0.7f : h - 6);
        if (chip != null) chip.setPosition(OUT + fr + 4, artY + waveH() * 0.7f);
    }
    /** 손패 꼬리표 (모자란 에너지, 공격 막기 등) */
    void tag(String text, Color bg) { tag = Ui.chip(theme, text, bg, Color.WHITE); tag.setTouchable(Touchable.disabled); addActor(tag); tag.pack(); place(); }

    /** 지금 낼 수 있는 카드: 카드 바깥에 금색 빛 테두리 */
    void ready() { ready = true; }
    private boolean ready;
    /** 0 그대로, 1 어둡게 (낼 수 없는 카드), 2 색을 빼고 어둡게 (버린 카드) */
    private int dim;
    void shade(float a) { dim = 1; }
    void gray() { dim = 2; }
    private static final ShaderProgram[] SHADERS = new ShaderProgram[3];
    private static ShaderProgram shader(int k) {
        if (SHADERS[k] == null) SHADERS[k] = new ShaderProgram(
                "attribute vec4 a_position;\nattribute vec4 a_color;\nattribute vec2 a_texCoord0;\nuniform mat4 u_projTrans;\nvarying vec4 v_color;\nvarying vec2 v_uv;\n"
                + "void main() { v_color = a_color; v_color.a = v_color.a * (255.0/254.0); v_uv = a_texCoord0; gl_Position = u_projTrans * a_position; }",
                "#ifdef GL_ES\nprecision mediump float;\n#endif\nvarying vec4 v_color;\nvarying vec2 v_uv;\nuniform sampler2D u_texture;\n"
                + "void main() { vec4 c = v_color * texture2D(u_texture, v_uv); " + (k == 2 ? "c.rgb = vec3(dot(c.rgb, vec3(0.299, 0.587, 0.114)));" : "") + " gl_FragColor = vec4(c.rgb * 0.5, c.a); }");
        return SHADERS[k];
    }
    @Override public void draw(Batch batch, float parentAlpha) {
        boolean on = dim > 0 && shader(dim).isCompiled();
        if (on) batch.setShader(shader(dim));
        super.draw(batch, parentAlpha);
        if (on) batch.setShader(null);
    }

    // ---- 카드 몸
    private Drawable body, glow, lift;
    @Override protected void drawBackground(Batch b, float a, float x, float y) {
        if (body == null) { body = theme.box(SHEET, edge, 13, fr); glow = theme.box(Theme.HIGHLIGHT, null, 16); lift = theme.box(new Color(0, 0, 0, 0.4f), null, 15); }
        float bx = x + OUT; TextureRegion white = theme.whiteRegion();
        // 리본이 카드 옆으로 나온 끝에서 접혀 카드 뒤로 들어가는 부분: 카드 몸보다 먼저 그려서 뒤에 있게
        TextureRegion fold = theme.image("card_fold");
        if (fold != null) { b.setColor(FOLD.r, FOLD.g, FOLD.b, a); float fh = ribH * 0.3f; if (right) b.draw(fold, bx + 1, y + ribY - fh, -OUT - 1, fh); else b.draw(fold, bx + bw - 1, y + ribY - fh, OUT + 1, fh); }
        b.setColor(1, 1, 1, a);
        if (raised || ready) { float g = raised ? 5 : 3.5f; glow.draw(b, bx - g, y - g, bw + g * 2, bh + g * 2); } else lift.draw(b, bx - 1, y - 2, bw + 2, bh + 2);
        body.draw(b, bx, y, bw, bh);
        float ax = bx + fr, aw = bw - fr * 2;
        if (artH > 0 && art != null) { // 칸에 꽉 차게, 넘치는 쪽은 잘라 낸다
            Texture t = art.getTexture(); float tw = t.getWidth(), th = t.getHeight(), k = Math.max(aw / tw, artH / th), sw = aw / k, sh = artH / k;
            b.draw(t, ax, y + artY, aw, artH, Math.round((tw - sw) / 2), Math.round((th - sh) * focus), Math.round(sw), Math.round(sh), false, false);
            TextureRegion wave = theme.image("card_wave"); if (wave != null) b.draw(wave, ax, y + artY - 1, aw, waveH());
        }
        // 이름 리본: 비용 무늬 뒤에서 나와 반대쪽 카드 밖까지
        float rx = right ? x : bx + cs * 0.35f, rw = right ? w - OUT - cs * 0.35f : x + w - rx;
        b.setColor(0, 0, 0, 0.35f * a); b.draw(white, right ? bx : rx, y + ribY - 2.5f, rw - OUT, 3);
        b.setColor(RIBBON.r, RIBBON.g, RIBBON.b, a); b.draw(white, rx, y + ribY, rw, ribH);
        b.setColor(FOLD.r, FOLD.g, FOLD.b, 0.45f * a); b.draw(white, rx, y + ribY + 2.5f, rw, 1); b.draw(white, rx, y + ribY + ribH - 3.5f, rw, 1);
        // 비용 무늬 (크림 테두리 + 속도 색)
        TextureRegion s = theme.image("card_suits");
        if (s != null) {
            Texture t = s.getTexture(); int c = t.getWidth() / 5; float cx = x + (right ? w - cs : 0), cy = y + h - cs;
            b.setColor(0, 0, 0, 0.4f * a); b.draw(t, cx + 1, cy - 2.5f, cs, cs, suit * c, 0, c, c, false, false);
            b.setColor(RIBBON.r, RIBBON.g, RIBBON.b, a); b.draw(t, cx, cy, cs, cs, suit * c, 0, c, c, false, false);
            b.setColor(edge.r, edge.g, edge.b, a); b.draw(t, cx, cy, cs, cs, suit * c, c, c, c, false, false);
        }
        b.setColor(Color.WHITE);
    }

    // ---- 효과 줄
    private static final Pattern NUM = Pattern.compile("^(.*?)\\s*([+-]?\\d+)$"), EL = Pattern.compile("(불꽃|눈물|체스|시간|별|그림자|버섯)(\\d)");
    private static final Color SAND = Color.valueOf("dcc791"), LILAC = Color.valueOf("d8d0dd"), LIT = Color.valueOf("b5d9a0"), BASE_INK = Color.valueOf("3d2a55"), LACK = Color.valueOf("b3261e");
    /** 넓으면 줄여서 폭에 맞추는 줄 */
    private static final class Shrink extends WidgetGroup {
        private final Table t; private final float f;
        Shrink(Table t, float max) { this.t = t; t.pack(); f = Math.min(1, max / Math.max(1, t.getWidth())); if (f < 1) { t.setTransform(true); t.setOrigin(0, 0); t.setScale(f); } addActor(t); }
        @Override public float getPrefWidth() { return t.getWidth() * f; }
        @Override public float getPrefHeight() { return t.getHeight() * f; }
        @Override public void layout() { t.setPosition(0, (getHeight() - t.getHeight() * f) / 2); }
    }
    private void img(Table t, String n, float s) { TextureRegion r = n == null ? null : theme.image(n); if (r != null) t.add(new Image(r)).size(s * r.getRegionWidth() / r.getRegionHeight(), s).padRight(2); }
    private void txt(Table t, String s, String style, Color c, float gap) { if (!s.isEmpty()) t.add(Ui.label(theme, s, style, c)).padRight(gap); }

    /** 간단히: 쓸 땅 띠, 효과, 거점 띠, 원소 조건 띠 */
    private Table brief(float tw, boolean icons, boolean tiny, boolean big) {
        String word = big ? "defaultBold" : tiny ? "tiny" : "small", side = big ? "smallBold" : "tiny", band = big ? "smallBold" : "tinyBold";
        Table t = new Table(); float rh = (big ? theme.normalBold : tiny ? theme.tiny : theme.small).getLineHeight() * (tiny ? 0.84f : 0.88f), sh = (big ? theme.smallBold : theme.tinyBold).getLineHeight() * 0.86f;
        String only = card.only(), b = card.brief == null || card.brief.isEmpty() ? card.text : card.brief;
        if (!only.isEmpty()) { Table o = new Table(); o.setBackground(theme.box(Theme.HIGHLIGHT, Theme.INK, 6, 1.5f)); o.add(Ui.label(theme, only, band, Theme.INK)).height(sh).pad(0, 8, 0, 8); t.add(new Shrink(o, tw)).padBottom(1).row(); }
        List<String> main = new ArrayList<>(), base = new ArrayList<>();
        boolean prose = tool(card); // 유산은 글이 문장이라 그대로
        for (String s : b.split("\n")) if (s.startsWith("거점: ")) base.add(s.substring(4)); else if (!s.isEmpty()) main.add(s);
        for (String s : main) if (width(theme.small, s) > tw * 1.5f) prose = true;
        if (prose) for (String s : main) t.add(ink(s, tiny || icons ? "tiny" : word, lineColor(s))).width(tw).padBottom(2).row();
        else if (icons && main.size() > 1) {
            Table r = new Table();
            for (String s : main) {
                String n = number(s), p = pic0(s), who = s.contains("주민당") ? "1명당" : s.contains("각각") ? "각각" : s.contains("동료") ? "동료" : "";
                txt(r, s.startsWith("또는 ") ? "또는" : "", "tiny", LIMIT, 3); txt(r, who, "tiny", LIMIT, 2);
                img(r, p, 25); if (p == null) txt(r, s, "tiny", Theme.INK, 2); txt(r, n, "head", Theme.INK, 0); r.add().width(8);
            }
            t.add(new Shrink(r, tw)).height(theme.head.getLineHeight()).row();
        } else for (String s : main) {
            Table r = new Table(); String x = s;
            if (x.startsWith("또는 ")) { txt(r, "또는", side, LIMIT, 4); x = x.substring(3); }
            String n = number(x); img(r, pic0(x), big ? 29 : tiny ? 20 : 24);
            txt(r, n.isEmpty() ? x : x.substring(0, x.length() - n.length()).trim(), word, Theme.INK, 5); txt(r, n, big ? "headBig" : tiny ? "smallBold" : "head", Theme.INK, 0);
            t.add(new Shrink(r, tw)).height(rh).row();
        }
        for (String s : base) { Table r = strip(LILAC); txt(r, "거점 ›", band, BASE_INK, 4); parts(r, s, BASE_INK, band); r.getCells().peek().padRight(7); t.add(new Shrink(r, tw)).height(sh).padTop(2).row(); }
        if (card.conds != null) for (int i = 0; i < card.conds.size(); i++) cond(t, i, tw, sh, band);
        t.center();
        return t;
    }
    private static String number(String s) { Matcher m = NUM.matcher(s); return m.find() ? m.group(2) : ""; }
    private Table strip(Color c) { Table r = new Table(); r.setBackground(theme.box(c, null, 8)); r.add().width(7); return r; }
    /** 조건으로 얻는 효과들: 그림 + 숫자 */
    private void parts(Table r, String s, Color c, String st) {
        for (String x : s.split(", | 추가 후 |과 (?=방어)")) {
            String p = pic0(x), all = x.contains("각각") || x.contains("모든") ? "전체" : ""; Matcher m = Pattern.compile("[+-]?\\d+").matcher(x); String n = ""; while (m.find()) n = m.group();
            txt(r, all, st, c, 1);
            if (p == null) txt(r, x, st, c, 5); else { img(r, p, st.equals("tinyBold") ? 19 : 22); txt(r, n, st, c, 5); }
        }
    }
    /** 원소 조건: "버섯3 시간2 › 효과". 채우면 초록 띠, 모자란 원소는 숫자를 붉게 */
    private void cond(Table t, int i, float tw, float sh, String st) {
        String c = card.conds.get(i), lack = lack(card, i); int k = c.indexOf(": "); String head = k < 0 ? "" : c.substring(0, k), eff = k < 0 ? c : c.substring(k + 2);
        boolean met = lack != null && lack.isEmpty(), swap = head.contains("대신") || eff.startsWith("대신 "); if (eff.startsWith("대신 ")) eff = eff.substring(3);
        Color bg = met ? LIT : SAND, fg = met ? MET : LIMIT; Table r = strip(bg); boolean any = false;
        for (Matcher m = EL.matcher(head); m.find(); any = true) { TextureRegion e = elementImage(theme, m.group(1)); if (e != null) r.add(new Image(e)).size(st.equals("tinyBold") ? 18 : 21).padRight(1); txt(r, m.group(2), st, lack != null && lack.contains(m.group(1)) ? LACK : fg, 4); }
        if (!any) txt(r, head.replace(" 대상", ""), st, fg, 4);
        txt(r, "›" + (swap ? " 대신" : ""), st, fg, 4);
        if (swap && eff.contains(", ")) { r.getCells().peek().padRight(7); t.add(new Shrink(r, tw)).height(sh).padTop(2).row(); r = strip(bg); }
        parts(r, eff, fg, st); r.getCells().peek().padRight(7); t.add(new Shrink(r, tw)).height(sh).padTop(2).row();
    }
    /** 자세히: 전문 */
    private Table full(float tw, String style) {
        Table t = new Table(); t.top().padTop(4); String only = card.only();
        if (!only.isEmpty()) { Table b = band(only, true); t.add(b).height(BAND).padBottom(5).row(); }
        for (String s : card.text.split("\n")) t.add(ink(s, limit(s) ? style + "Bold" : style, lineColor(s))).width(tw).left().row();
        if (card.conds != null) for (int i = 0; i < card.conds.size(); i++) t.add(ink(cond(card, i), style + "Bold", lineColor(cond(card, i)))).width(tw).left().padTop(6).row();
        return t;
    }
    private Table foot(float tw) {
        Table t = new Table(); float left = 0;
        if (card.elements != null && !card.elements.isEmpty() && !card.elements.equals("-")) for (String e : card.elements.split(" ")) {
            String el = e.replaceAll("\\d+$", ""), n = e.substring(el.length()); TextureRegion r = elementImage(theme, el); float s = detail ? 28 : 21;
            for (int i = 0; r != null && i < (n.isEmpty() ? 1 : Integer.parseInt(n)); i++) { t.add(new Image(r)).size(s).padRight(3); left += s + 3; }
        } else if (card.cost < 0) { String s = tool(card) ? "유산 · 도구" : "선천 능력"; t.add(Ui.label(theme, s, detail ? "small" : "tiny", LIMIT)); left = width(detail ? theme.small : theme.tiny, s); }
        t.add().growX();
        String range = card.range == null ? "" : card.range, st = detail || large ? "smallBold" : "tinyBold"; BitmapFont f = detail || large ? theme.smallBold : theme.tinyBold;
        if (!detail && width(f, range) > tw - left - 6) { st = "tinyBold"; f = theme.tinyBold; }
        if (detail && !range.isEmpty()) { String l = range + " · 대상: " + card.targetLong; if (width(f, l) <= tw - left - 6) range = l; }
        if (!range.contains("대상")) { String l = range + " · " + card.target; if (!range.isEmpty() && card.only().isEmpty() && width(f, l) <= tw - left - 6) range = l; }
        if (!range.isEmpty()) { Label l = Ui.label(theme, range, st, Theme.INK_DIM); l.setEllipsis(true); l.setAlignment(Align.right); t.add(l).minWidth(0).prefWidth(width(f, range) + 1); }
        return t;
    }
    private Table pills() {
        Table t = new Table(); t.left();
        for (String[] e : effects(card)) {
            Table p = new Table(); p.setBackground(theme.box(new Color(0.09f, 0.06f, 0.14f, 0.9f), null, 13)); p.add().width(4); img(p, e[0], 23); txt(p, e[1], "smallBold", Color.WHITE, 5); if (e[1].isEmpty()) p.add().width(2);
            t.add(p).height(27).left().padBottom(2).row();
        }
        return t;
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
            float room = bw - 60; boolean big = width(theme.smallBold, only) + pw <= room;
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

    private static final String[] ELS = {"불꽃", "el_fire", "눈물", "el_tear", "체스", "el_chess", "시간", "el_time", "별", "el_star", "그림자", "el_shadow", "버섯", "el_mushroom"};
    /** 원소 그림 (없으면 null) */
    static TextureRegion elementImage(Theme theme, String name) {
        for (int i = 0; i < ELS.length; i += 2) if (ELS[i].equals(name)) return theme.image(ELS[i + 1]);
        return null;
    }
    private Label ink(String t, String style, Color c) {
        Label l = Ui.label(theme, t, style, c); l.setWrap(true); l.setAlignment(Align.topLeft); return l;
    }

    /** 줄바꿈했을 때 라벨 높이 */
    static float height(BitmapFont f, String t, float w) {
        GlyphLayout g = new GlyphLayout(f, t, Color.WHITE, w, Align.left, true);
        return g.height - f.getCapHeight() + f.getLineHeight();
    }

    private static final String[] OWNERS = {"재버워크의 ", "0", "체셔의 ", "2", "여왕의 ", "1", "애벌레의 ", "3"};
    /** 수호자 고유 카드 이름의 앞말 ("재버워크의"), 아니면 "" */
    static String owner(String name) { for (int i = 0; i < OWNERS.length; i += 2) if (name.startsWith(OWNERS[i])) return OWNERS[i].trim(); return ""; }
    private static int suit(String owner) { for (int i = 0; i < OWNERS.length; i += 2) if (!owner.isEmpty() && OWNERS[i].startsWith(owner)) return Integer.parseInt(OWNERS[i + 1]); return 4; }

    private static final String[] PICS = {"강화 막기", "act_nobuild", "공격 막기", "act_noattack", "주민 보호", "token_defend", "방어", "token_defend",
            "병정 습격", "token_beast", "주민 반격", "piece_native", "주민 선제", "piece_native", "피해", "act_damage", "혼란", "act_fear",
            "밀기", "act_push", "끌기", "act_pull", "격하", "act_down", "빠르게", "act_fast", "에너지", "act_energy", "회수", "act_reclaim", "카드", "act_card", "원소", "el_star",
            "미로", "token_wilds", "다과회", "token_disease", "말다툼", "token_strife", "병정", "token_beast", "얼룩", "piece_blight", "주민", "piece_native", "침식", "act_remove", "꿈조각", "presence_0"};
    private static String pic0(String t) { for (int i = 0; i < PICS.length; i += 2) if (t.contains(PICS[i])) return PICS[i + 1]; return null; }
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
