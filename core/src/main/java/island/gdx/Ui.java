package island.gdx;

import com.badlogic.gdx.graphics.Color;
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
    /** 줄바꿈 글자의 폭 (좌우 여백 8씩) */
    static final float CW = VW - 16;
    /** 덮개 창 안쪽 폭 */
    static final float OW = VW - 48;

    /** 화면 높이에 따른 배치 값. 16:9 처럼 짧은 화면이면 compact. */
    static final class Layout {
        final boolean compact;
        final float midH, infoH, recentH;
        Layout(float worldH) {
            compact = worldH < 1080;
            midH = compact ? 206 : 236;
            infoH = compact ? 24 : 46;
            recentH = compact ? 44 : 58;
        }
    }

    static TextButton button(Theme t, String text, final Runnable r) { return button(t, text, "default", r); }
    static TextButton button(Theme t, String text, String style, final Runnable r) {
        TextButton b = new TextButton(text, t.skin, style);
        b.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (!((TextButton) e.getListenerActor()).isDisabled()) r.run(); } });
        return b;
    }
    static Label label(Theme t, String text, String style, Color c) {
        Label l = new Label(text, t.skin, style); if (c != null) l.setColor(c); return l;
    }
    static Label wrap(Theme t, String text, String style, Color c) {
        Label l = label(t, text, style, c); l.setWrap(true); l.setAlignment(Align.topLeft); return l;
    }
    /** 색 바탕의 작은 꼬리표 */
    static Table chip(Theme t, String text, Color bg, Color fg) {
        Table c = new Table(); c.setBackground(t.tint(bg));
        c.add(label(t, text, "small", fg)).pad(1, 6, 1, 6); return c;
    }
    static Label section(Theme t, String title) { return label(t, title, "default", Theme.HIGHLIGHT); }
    static Color dark(Color c, float f) { return new Color(c.r * f, c.g * f, c.b * f, 1); }

    /** 인접은 지도에서 보이므로 글자 "인접:[1, 2]" 는 뺀다. */
    static String noAdj(String s) { return s.replaceAll(" ?인접:\\[[^\\]]*\\]", ""); }

    static final String LEGEND = "흰 원 정찰대 · 집 마을 · 붉은 성 요새 · 노란 삼각 원주민 · 검은 육각 황폐 · 색 원 정령 존재 · 맞닿은 땅 = 인접 · 회색 = 황무지(땅 아님) · 아래 빨강/주황 띠 = 약탈/건설";
    static final String LEGEND_SHORT = "원 정찰대 · 집 마을 · 성 요새 · 삼각 원주민 · 육각 황폐 · 띠 빨강 약탈/주황 건설";
}
