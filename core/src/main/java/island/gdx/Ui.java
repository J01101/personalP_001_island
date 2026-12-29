package island.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

/**
 * 화면 조각들이 함께 쓰는 크기 값과 작은 위젯 만들기 도우미.
 * 디자인을 바꿀 때: 색·글꼴은 Theme, 크기·간격은 여기, 배치는 각 조각 클래스.
 */
final class Ui {
    private Ui() { }

    /** 세로 화면의 기준 폭(논리 픽셀). 높이는 기기 비율에 따라 늘어난다 (S21 = 1200). */
    static final float VW = 540, VH = 960;
    /** 덮개 창 안쪽 폭 */
    static final float OW = VW - 36 - 24 - 12;

    /** 화면 높이에 따른 배치 값. 16:9 처럼 짧은 화면이면 compact. */
    static final class Layout {
        final boolean compact;
        /** 아래 고정 칸(ActionPanel) 높이. 늘 같아서 지도 크기도 바뀌지 않는다 */
        final float panelH;
        Layout(float worldH) {
            compact = worldH < 1080;
            panelH = compact ? 450 : 524;
        }
    }

    /** 버튼을 누를 때마다 부르는 소리 (IslandApp 이 넣음) */
    static Runnable clickSound;

    static TextButton button(Theme t, String text, final Runnable r) { return button(t, text, "default", r); }
    static TextButton button(Theme t, String text, String style, final Runnable r) {
        TextButton b = new TextButton(text, t.skin, style);
        b.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) {
            if (((TextButton) e.getListenerActor()).isDisabled()) return;
            if (clickSound != null) clickSound.run();
            r.run();
        } });
        return b;
    }
    /** 조각의 화면 자리 (둘레 pad 만큼 넓게). 화면에 없으면 null */
    static Rectangle spot(Actor a, float pad) {
        if (a == null || a.getStage() == null) return null;
        Vector2 p = a.localToStageCoordinates(new Vector2(0, 0));
        return new Rectangle(p.x - pad, p.y - pad, a.getWidth() + 2 * pad, a.getHeight() + 2 * pad);
    }
    /** 버튼 글꼴만 바꾸기 (TextButton 은 라벨 스타일의 색을 고쳐 쓰므로 skin 의 스타일을 그대로 넣으면 안 됨) */
    static void font(TextButton b, BitmapFont f) { b.getLabel().setStyle(new Label.LabelStyle(f, b.getStyle().fontColor)); }
    /** 창 오른쪽 위 닫기 버튼 */
    static final float CLOSE = 46;
    static TextButton close(Theme t, Runnable r) { TextButton b = button(t, "×", "choice", r); font(b, t.big); return b; }
    static Label label(Theme t, String text, String style, Color c) {
        Label l = new Label(text, t.skin, style); if (c != null) l.setColor(c); return l;
    }
    static Label wrap(Theme t, String text, String style, Color c) {
        Label l = label(t, lines(text), style, c); l.setWrap(true); l.setAlignment(Align.topLeft); return l;
    }
    /** 긴 안내 글은 문장마다 줄을 바꾼다 ("~요. 다음" → 두 줄). 숫자 뒤 점(1. 2.)은 그대로 */
    static String lines(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            b.append(ch);
            boolean end = (ch == '.' || ch == '!' || ch == '?') && i > 0 && !Character.isDigit(s.charAt(i - 1)) && s.charAt(i - 1) != ' ' && s.charAt(i - 1) != '.';
            if (end && i + 1 < s.length() && s.charAt(i + 1) == ' ') {
                int j = i + 1; while (j < s.length() && s.charAt(j) == ' ') j++;
                if (j < s.length() && s.charAt(j) != '\n') { b.append('\n'); i = j - 1; }
            }
        }
        return b.toString();
    }
    /** 색 바탕의 작은 꼬리표 */
    static Table chip(Theme t, String text, Color bg, Color fg) {
        Table c = new Table(); c.setBackground(t.box(bg, null, 6)); c.setUserObject(Paper.OWN);
        c.add(label(t, text, "small", fg)).pad(1, 8, 1, 8); return c;
    }
    static Label section(Theme t, String title) { return label(t, title, "default", Theme.HIGHLIGHT); }
    static Color dark(Color c, float f) { return new Color(c.r * f, c.g * f, c.b * f, 1); }

    /** 인접은 지도에서 보이므로 글자 "인접:[1, 2]" 는 뺀다. */
    static String noAdj(String s) { return s.replaceAll(" ?인접:\\[[^\\]]*\\]", ""); }

}
