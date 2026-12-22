package island.gdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

/**
 * 화면 가운데 크게 뜨는 안내 창 (게임 시작, 튜토리얼 설명, 침략자 단계 결과, 라운드 성과 등).
 * 뒤 게임 화면은 어둡게 덮고, 아무 곳이나 누르면 닫힌다. 저절로 닫히지 않는다.
 * 읽기 멈춤(pause)에서 띄운 창이면 닫을 때 게임이 다음으로 넘어간다.
 */
class NoticePopup extends Table {
    private final Theme theme;
    private final Label title;
    private final Table body = new Table();
    private final ScrollPane scroll;
    private Runnable onClose;

    NoticePopup(Theme theme) {
        this.theme = theme;
        setFillParent(true);
        setBackground(theme.tint(new Color(0, 0, 0, 0.62f)));
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { dismiss(); } });
        Table win = new Table();
        win.setBackground(theme.box(new Color(0.106f, 0.051f, 0.063f, 0.98f), Theme.GOLD, 14));
        win.pad(14);
        title = new Label("", theme.skin, "big");
        win.add(title).left().row();
        body.top().left();
        scroll = new ScrollPane(body, theme.skin);
        scroll.setScrollingDisabled(true, false);
        scroll.setFadeScrollBars(false);
        win.add(scroll).width(W).maxHeight(Ui.VH * 0.62f).padTop(8).row();
        win.add(Ui.label(theme, "화면을 누르면 계속", "dim", null)).right().padTop(10);
        add(win).width(W + 28 + 12);
        setVisible(false);
    }

    /** 본문 폭 */
    static final float W = Ui.VW - 76;

    /** onClose: 닫힐 때 할 일 (읽기 멈춤이면 '계속' 답). null 이면 그냥 닫기만. */
    void show(String head, Color headColor, List<String> lines, Runnable onClose) {
        this.onClose = onClose;
        title.setText(head);
        title.setColor(headColor != null ? headColor : Theme.HIGHLIGHT);
        body.clear();
        if ("게임 시작".equals(head)) { // 제목과 같은 말은 본문에서 뺀다
            lines = new ArrayList<>(lines);
            for (int i = 0; i < lines.size(); i++) lines.set(i, lines.get(i).replace("게임 시작! ", ""));
        }
        styled(theme, body, lines, W, head);
        setVisible(true);
        toFront();
        scroll.layout();
        scroll.setScrollPercentY(0);
        scroll.updateVisualScroll();
    }

    /**
     * 뽑은 카드를 보여 주는 창 (이벤트, 공포 카드, 황폐 카드): 왼쪽에 방금 뽑기 연출과 같은 모양의 카드 앞면,
     * 오른쪽에 효과 설명. 연출에서 뽑힌 그 카드라는 게 바로 보이게.
     */
    void showCard(String head, Color color, String kind, String cardName, List<String> lines, Runnable onClose) {
        this.onClose = onClose;
        title.setText(head);
        title.setColor(color.cpy().lerp(Color.WHITE, 0.35f));
        body.clear();
        Table row = new Table();
        row.add(cardFace(theme, color, kind, cardName)).size(CARD_W, CARD_H).top().left();
        Table text = new Table(); text.top().left();
        styled(theme, text, lines, W - CARD_W - 12, null);
        row.add(text).width(W - CARD_W - 12).top().left().padLeft(12);
        body.add(row).width(W).left();
        setVisible(true);
        toFront();
        scroll.layout();
        scroll.setScrollPercentY(0);
        scroll.updateVisualScroll();
    }
    static final float CARD_W = 104, CARD_H = 146;

    /** 라운드 결과: 칸 네 개 (처치 / 침략자 수 / 황폐 / 공포) + 잃은 것 + 승리까지 남은 것 */
    void showSummary(String data, Runnable onClose) {
        java.util.Map<String, String> d = new java.util.HashMap<>();
        for (String kv : data.split(";")) { int i = kv.indexOf('='); if (i > 0) d.put(kv.substring(0, i), kv.substring(i + 1)); }
        this.onClose = onClose;
        title.setText("라운드 " + d.get("round") + " 결과");
        title.setColor(Theme.HIGHLIGHT);
        body.clear();
        int invFrom = num(d, "invFrom"), invTo = num(d, "invTo"), blight = num(d, "blight"), bUsed = num(d, "bUsed"), bCap = Math.max(1, num(d, "bCap"));
        Color good = Color.valueOf("7fe08a"), bad = Color.valueOf("ff8a7a"), mid = Theme.TEXT;
        float tw = (W - 8) / 2;
        Table grid = new Table();
        grid.add(tile("처치", d.get("killed"), d.get("kp").isEmpty() ? "없음" : d.get("kp"), num(d, "killed") > 0 ? good : mid)).width(tw).uniformY().fillY().pad(2);
        grid.add(tile("침식", invFrom + " → " + invTo, invTo < invFrom ? "줄었어요" : invTo > invFrom ? "늘었어요" : "그대로", invTo < invFrom ? good : invTo > invFrom ? bad : mid)).width(tw).uniformY().fillY().pad(2).row();
        String bsub = (num(d, "prevented") > 0 ? "막음 " + d.get("prevented") + " · " : "") + "얼룩 " + bUsed + "/" + bCap;
        grid.add(tile("얼룩", "+" + blight, bsub, blight > 0 ? bad : good, bUsed / (float) bCap, bUsed * 3 >= bCap * 2 ? bad : Theme.BUILD)).width(tw).uniformY().fillY().pad(2);
        String fsub = num(d, "terror") > 0 ? "혼란 카드 " + d.get("terror") + "장!" : "다음 카드까지 " + d.get("fearLeft");
        grid.add(tile("혼란", "+" + d.get("fear"), fsub, num(d, "terror") > 0 ? Theme.FEAR : mid)).width(tw).uniformY().fillY().pad(2).row();
        body.add(grid).width(W).row();
        if (num(d, "natLost") + num(d, "preLost") > 0) {
            String lost = (num(d, "natLost") > 0 ? "주민 " + d.get("natLost") : "") + (num(d, "natLost") > 0 && num(d, "preLost") > 0 ? ", " : "") + (num(d, "preLost") > 0 ? "꿈조각 " + d.get("preLost") : "");
            Label l = new Label("잃음: " + lost, theme.skin, "default"); l.setColor(bad);
            body.add(l).left().padTop(6).row();
        }
        Table goal = new Table(); goal.setBackground(theme.box(new Color(0.29f, 0.09f, 0.125f, 1), Theme.HIGHLIGHT, 10));
        Label g1 = new Label("승리까지: " + d.get("goal") + " " + d.get("remain") + "개", theme.skin, "default"); g1.setColor(Theme.HIGHLIGHT);
        Label g2 = new Label("혼란 단계 " + d.get("level") + " · 남은 라운드 약 " + d.get("rounds"), theme.skin, "small"); g2.setColor(Theme.TEXT_DIM);
        goal.add(g1).left().pad(6, 10, 0, 10).row();
        goal.add(g2).left().pad(2, 10, 6, 10);
        body.add(goal).width(W).padTop(8).row();
        setVisible(true);
        toFront();
        scroll.layout();
        scroll.setScrollPercentY(0);
        scroll.updateVisualScroll();
    }
    private static int num(java.util.Map<String, String> d, String k) { try { return Integer.parseInt(d.get(k).trim()); } catch (Exception e) { return 0; } }
    private Table tile(String head, String big, String sub, Color c) { return tile(head, big, sub, c, -1, null); }
    /** 결과 칸 하나: 작은 제목, 큰 숫자, 한 줄 설명 (+ bar 0~1 이면 아래 막대) */
    private Table tile(String head, String big, String sub, Color c, float bar, Color barColor) {
        Table t = new Table(); t.setBackground(theme.box(new Color(0.18f, 0.10f, 0.114f, 1), Theme.LINE, 10)); t.pad(4, 8, 4, 8).top().left();
        t.add(Ui.label(theme, head, "small", Theme.TEXT_DIM)).left().row();
        Label b = new Label(big, theme.skin, "big"); b.setColor(c);
        t.add(b).left().row();
        Label s = new Label(sub, theme.skin, "small"); s.setColor(Theme.TEXT); s.setEllipsis(true);
        t.add(s).left().growX().minWidth(0).row();
        if (bar >= 0) {
            Table track = new Table(); track.setBackground(theme.tint(new Color(0, 0, 0, 0.4f)));
            Table fill = new Table(); fill.setBackground(theme.tint(barColor));
            track.add(fill).width(Math.max(2, (W / 2 - 30) * Math.min(1, bar))).height(5).left(); track.add().growX();
            t.add(track).growX().height(5).padTop(3).row();
        }
        return t;
    }

    /** 뽑기 연출(TerrorShuffle.front)과 같은 카드 앞면: 색 테두리 + 밝은 바탕 + 이름 */
    static Table cardFace(Theme theme, Color color, String kind, String name) {
        Table outer = new Table(); outer.setBackground(theme.tint(color)); outer.pad(3);
        Table inner = new Table(); inner.setBackground(theme.tint(new Color(0.95f, 0.93f, 0.88f, 1)));
        inner.pad(6).top();
        Label k = new Label(kind, theme.skin, "small"); k.setColor(Ui.dark(color, 0.55f)); k.setAlignment(Align.center);
        Label n = new Label(name, theme.skin, "default"); n.setColor(new Color(0.1f, 0.1f, 0.12f, 1)); n.setWrap(true); n.setAlignment(Align.center);
        inner.add(k).growX().row();
        inner.add(n).growX().expandY().center();
        outer.add(inner).grow();
        return outer;
    }

    /** 닫기 (화면 터치, Enter/Esc, 시험용 자동 진행). */
    void dismiss() {
        if (!isVisible()) return;
        setVisible(false);
        Runnable r = onClose; onClose = null;
        Runnable t = then; then = null;
        if (t != null) t.run();
        if (r != null) r.run();
    }
    private Runnable then;
    /** 이 창이 닫힌 뒤에 할 일 (예: 승패 장면). 창이 안 떠 있으면 바로 한다. */
    void then(Runnable r) { if (isVisible()) then = r; else r.run(); }

    /** 새 요청이 와서 이 창이 더 필요 없을 때 (답은 하지 않음) */
    void hideSilently() { onClose = null; then = null; setVisible(false); }

    /** 땅 번호만 다르고 내용이 같은 줄이 이어지면 한 줄로 묶는다: "[3] 다음 약탈 무효" x3 -> "[3] [5] [7] 다음 약탈 무효" */
    static List<String> compress(List<String> lines) {
        List<String> out = new ArrayList<>();
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("^(\\s*)\\[(\\d+)\\] (.+)$");
        String curText = null, curIndent = null; StringBuilder ids = null; int n = 0;
        for (String raw : lines) {
            java.util.regex.Matcher m = p.matcher(raw);
            if (m.matches() && m.group(3).equals(curText) && m.group(1).equals(curIndent)) { ids.append(" [").append(m.group(2)).append("]"); n++; continue; }
            if (curText != null) out.add(curIndent + ids + " " + curText);
            curText = null;
            if (m.matches()) { curText = m.group(3); curIndent = m.group(1); ids = new StringBuilder("[" + m.group(2) + "]"); n = 1; }
            else out.add(raw);
        }
        if (curText != null) out.add(curIndent + ids + " " + curText);
        return out;
    }

    // ---------------------------------------------------------------- 제목 정하기
    static List<String> split(String text) {
        List<String> l = new ArrayList<>();
        if (text == null) return l;
        for (String s : text.split("\n", -1)) l.add(s);
        return l;
    }

    /** 진행 글에서 창 제목을 고른다. */
    static String titleFor(String text) {
        if (text.contains("게임 시작!")) return "게임 시작";
        for (String raw : text.split("\n")) {
            String t = raw.trim();
            if (t.startsWith("####") && t.replace("#", "").trim().length() > 0) return t.replace("#", "").trim();
            if (t.startsWith("== 이벤트")) return "이벤트";
        }
        String phase = null;
        for (String raw : text.split("\n")) {
            String t = raw.trim();
            if (t.startsWith("=====") && t.replace("=", "").trim().length() > 0) phase = t.replace("=", "").trim();
            else if (phase == null && t.startsWith("-----") && t.replace("-", "").trim().length() > 0) phase = t.replace("-", " ").trim().replaceAll(" +", " ");
        }
        if (phase != null) return phase;
        if (text.contains("[튜토리얼]")) return "튜토리얼";
        return "진행";
    }

    /** 색 꼬리표. 글이 길면 폭 안에서 줄바꿈. */
    private static Table chip(Theme theme, String text, Color bg, float width) {
        com.badlogic.gdx.graphics.g2d.GlyphLayout gl = new com.badlogic.gdx.graphics.g2d.GlyphLayout(theme.small, text);
        if (gl.width + 12 <= width) return Ui.chip(theme, text, bg, Color.WHITE);
        Table c = new Table(); c.setBackground(theme.box(bg, null, 6));
        c.add(Ui.wrap(theme, text, "small", Color.WHITE)).width(width - 12).pad(1, 6, 1, 6);
        return c;
    }

    // ---------------------------------------------------------------- 줄 꾸미기 (기록 창과 함께 씀)
    /** 콘솔식 진행 글을 머리표/색 꼬리표가 있는 줄들로 바꿔 table 에 넣는다. */
    static void styled(Theme theme, Table t, List<String> lines, float width) { styled(theme, t, lines, width, null); }
    /** 캠페인 장면 글 색 (앨리스 보라를 밝게) */
    static final Color SCENE = Theme.ENEMY.cpy().lerp(Color.WHITE, 0.55f);
    /** skipHead: 창 제목과 같은 머리줄은 다시 그리지 않는다 */
    static void styled(Theme theme, Table t, List<String> lines, float width, String skipHead) {
        boolean inTut = false;
        Table tutBox = null;
        for (String raw : lines) {
            String s = raw.trim();
            int indent = raw.length() - raw.replaceAll("^\\s+", "").length();
            if (s.isEmpty()) { inTut = false; tutBox = null; continue; }
            if (s.matches("#+")) continue;
            Color c = null; String head = null;
            if (s.startsWith("-- 등장")) { c = Theme.EXPLORE; head = s.substring(3).trim(); }
            else if (s.startsWith("-- 강화")) { c = Theme.BUILD; head = s.substring(3).trim(); }
            else if (s.startsWith("-- 공격")) { c = Theme.RAVAGE; head = s.substring(3).trim(); }
            else if (s.startsWith("-- ") && s.endsWith("--")) { c = Theme.PANEL_LIGHT; head = s.replace("--", "").trim(); }
            else if (s.startsWith("-- 현실 확대")) { c = Theme.RAVAGE; head = s.substring(3).trim(); }
            else if (s.startsWith("== ")) { c = Theme.EVENT; head = s.replace("==", "").trim(); }
            else if (s.startsWith("혼란 카드")) { c = Theme.FEAR; head = s; }
            else if (s.startsWith("####")) { c = Theme.FEAR; head = s.replace("#", "").trim(); }
            else if (s.startsWith("=====")) { String h = s.replace("=", "").trim(); c = h.contains("앨리스") ? Theme.ENEMY : Color.valueOf("8a6a4a"); head = h; }
            else if (s.startsWith("-----")) { c = Color.valueOf("8a6a4a"); head = s.replace("-", " ").trim().replaceAll(" +", " "); }
            if (head != null) {
                inTut = false; tutBox = null;
                if (head.equals(skipHead)) { skipHead = null; continue; }
                t.add(chip(theme, head, Ui.dark(c, 0.6f), width)).left().padTop(t.getChildren().size > 0 ? 10 : 2).row();
                continue;
            }
            if (s.equals("[튜토리얼]")) {
                inTut = true;
                tutBox = new Table(); tutBox.setBackground(theme.tint(Color.valueOf("34203f"))); tutBox.pad(6, 8, 8, 8);
                tutBox.add(Ui.label(theme, "튜토리얼", "small", Theme.HIGHLIGHT)).left().row();
                t.add(tutBox).width(width).left().padTop(t.getChildren().size > 0 ? 10 : 2).row();
                continue;
            }
            if (s.startsWith("[오류]")) { t.add(Ui.wrap(theme, s, "small", Theme.RAVAGE)).width(width).left().padTop(4).row(); continue; }
            if (inTut && tutBox != null) {
                boolean sub = indent >= 2;
                tutBox.add(Ui.wrap(theme, s, "small", sub ? Theme.TEXT_DIM : Theme.TEXT)).width(width - 16 - (sub ? 12 : 0)).left().padLeft(sub ? 12 : 0).padTop(3).row();
                continue;
            }
            if (s.startsWith(GdxIo.CHOICE_MARK.trim())) {
                t.add(Ui.wrap(theme, s, "small", Color.valueOf("d0ae76"))).width(width).left().padTop(4).row();
                continue;
            }
            if (s.startsWith("> ")) { // 캠페인 장면: 규칙 앞의 짧은 묘사
                t.add(Ui.wrap(theme, s.substring(2).trim(), "default", SCENE)).width(width).left().padTop(t.getChildren().size > 0 ? 4 : 2).row();
                continue;
            }
            if (s.startsWith("## ")) { // 지역 특수 룰 머리줄: 큰 글씨 + 구분선
                t.add(Ui.wrap(theme, s.substring(3).trim(), "big", Theme.HIGHLIGHT)).width(width).left().padTop(t.getChildren().size > 0 ? 16 : 2).row();
                Table line = new Table(); line.setBackground(theme.tint(Theme.HIGHLIGHT.cpy().lerp(Color.BLACK, 0.45f)));
                t.add(line).width(width).height(2).left().padTop(4).padBottom(4).row();
                continue;
            }
            if (s.startsWith("게임 시작!")) {
                t.add(Ui.wrap(theme, s, "big", Theme.HIGHLIGHT)).width(width).left().padTop(4).row();
                continue;
            }
            boolean sub = indent >= 4;
            Color fg = s.startsWith("**") ? Theme.HIGHLIGHT : sub ? Theme.TEXT_DIM : Theme.TEXT;
            Label l = Ui.wrap(theme, Ui.noAdj(s), sub ? "dim" : "small", fg);
            t.add(l).width(width - (sub ? 14 : 0)).left().padLeft(sub ? 14 : 0).padTop(2).row();
        }
    }
}
