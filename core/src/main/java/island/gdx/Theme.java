package island.gdx;

import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Disposable;

/**
 * 색, 글꼴, 이미지를 한곳에 모은 곳. 나중에 디자인을 입힐 때 여기만 바꾸면 된다.
 *
 * 이미지 교체: assets/images/ 에 아래 이름의 PNG 를 넣으면 도형 대신 그 이미지를 그린다.
 *   terrain_hill.png, terrain_wetland.png, terrain_grass.png, terrain_forest.png  (땅 배경)
 *   piece_explorer.png, piece_town.png, piece_fort.png, piece_native.png, piece_blight.png, presence_0.png ~ presence_2.png
 *   card_fast.png, card_slow.png (카드 배경, 9-patch 아님 - 늘려서 그림)
 */
public final class Theme implements Disposable {
    // ---- 색 (도형으로 그릴 때)
    public static final Color BG = Color.valueOf("141b26");
    public static final Color PANEL = Color.valueOf("1e2736");
    public static final Color PANEL_LIGHT = Color.valueOf("2a3549");
    public static final Color SEA = Color.valueOf("16314a");
    public static final Color COAST = Color.valueOf("5fb4e6");
    public static final Color SHALLOW = Color.valueOf("2b5f86");
    public static final Color WILD = Color.valueOf("4d4a42");
    public static final Color TEXT = Color.valueOf("f3f6fa");
    /** 보조 글자: 너무 흐리면 안 읽히므로 바탕과 대비 4.5:1 이상 */
    public static final Color TEXT_DIM = Color.valueOf("bcc6d6");
    public static final Color HIGHLIGHT = Color.valueOf("ffd84a");
    public static final Color RAVAGE = Color.valueOf("e0483e");
    /** 앨리스(침식) 쪽 카드·단계 색: 짙은 보라 */
    public static final Color ENEMY = Color.valueOf("7b48c4");
    /** 캠페인 지도: 토끼굴을 두른 성벽 / 무너진 성벽 / 벽돌 줄 */
    public static final Color WALL = Color.valueOf("4e3d66"), RUBBLE = Color.valueOf("57525e"), WALL_LINE = Color.valueOf("2a2038");
    /** 캠페인 지도의 호수 (원작의 바다): 호수와 맞닿은 땅이 경계 */
    public static final Color LAKE = Color.valueOf("3f7fb0");
    /** 이벤트 카드 색: 앨리스 쪽과 구분되는 청록 (좋은 일도 섞여 있음) */
    public static final Color EVENT = Color.valueOf("3fae9a");
    public static final Color BUILD = Color.valueOf("f0a03c");
    public static final Color EXPLORE = Color.valueOf("8fc7ff");
    public static final Color FEAR = Color.valueOf("b07ee8");
    public static final Color BLIGHT = Color.valueOf("4a3b2f");
    public static final Color INVADER = Color.valueOf("d8d2c4");
    public static final Color NATIVE = Color.valueOf("f2c94c");
    public static final Color CARD_FAST = Color.valueOf("7a3a22");
    public static final Color CARD_SLOW = Color.valueOf("24456e");
    public static final Color[] SPIRIT = { Color.valueOf("ff8a3d"), Color.valueOf("8fe3ff"), Color.valueOf("b9e07a"), Color.valueOf("ffd24a") };

    public static Color terrainColor(String terrain) {
        if ("체스판".equals(terrain)) return Color.valueOf("9a7650");
        if ("웅덩이".equals(terrain)) return Color.valueOf("4b8a80");
        if ("정원".equals(terrain)) return Color.valueOf("93b85f");
        if ("버섯숲".equals(terrain)) return Color.valueOf("3d7a45");
        return Color.GRAY;
    }
    public static String terrainKey(String terrain) {
        if ("체스판".equals(terrain)) return "hill";
        if ("웅덩이".equals(terrain)) return "wetland";
        if ("정원".equals(terrain)) return "grass";
        if ("버섯숲".equals(terrain)) return "forest";
        return "other";
    }
    public static Color spiritColor(int idx) { return SPIRIT[idx % SPIRIT.length]; }

    // ---- 글꼴
    public final BitmapFont tiny, small, normal, big;
    /** 지도 위 글자: 굵은 글꼴 + 어두운 테두리 (색 바탕 위에서도 읽히게) */
    public final BitmapFont mapTitle, mapTag, mapTagSmall, mapBadge, mapFx;
    public final Skin skin = new Skin();
    private final FreeTypeFontGenerator generator, bold;
    /** 글자 크기 배율 (설정: 보통 1.0 / 크게 1.15) */
    private final float textScale;
    private final Texture white;
    private final Map<String, TextureRegion> images = new HashMap<>();

    private final float scale;

    /** scale: 실제 화면 픽셀 / 논리 픽셀. 글꼴을 scale 배 크기로 만들고 1/scale 로 줄여 그려 선명하게 한다. */
    public Theme(float scale) { this(scale, 1f); }
    public Theme(float scale, float textScale) {
        this.scale = scale; this.textScale = textScale;
        // 본문은 Medium(가는 Regular 보다 작은 화면에서 또렷함), 제목·지도는 Bold
        generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/NotoSansKR-Medium.ttf"));
        bold = new FreeTypeFontGenerator(Gdx.files.internal("fonts/NotoSansKR-Bold.ttf"));
        tiny = font(generator, 14, 0); small = font(generator, 18, 0); normal = font(generator, 21, 0); big = font(bold, 27, 0);
        mapTitle = font(bold, 14, 0.9f); mapTag = font(bold, 14, 1f); mapTagSmall = font(bold, 12, 0.8f);
        mapBadge = font(bold, 14, 1f); mapFx = font(bold, 24, 2.2f);

        Pixmap p = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        p.setColor(Color.WHITE); p.fill();
        white = new Texture(p); p.dispose();
        skin.add("white", new TextureRegion(white));

        skin.add("default", new Label.LabelStyle(normal, TEXT));
        skin.add("small", new Label.LabelStyle(small, TEXT));
        skin.add("tiny", new Label.LabelStyle(tiny, TEXT));
        skin.add("dim", new Label.LabelStyle(small, TEXT_DIM));
        skin.add("big", new Label.LabelStyle(big, TEXT));
        skin.add("default", button(small, "33415a", "41526f", "5a6f94"));
        skin.add("choice", button(small, "2c3a52", "3a4c6b", "56709a"));
        skin.add("recommended", button(small, "6a5a1c", "806c22", "9c852b"));
        skin.add("skip", button(small, "3a2f3a", "4a3d4a", "5e4f5e"));
        // 스크롤 막대: 1px 이 아니라 눈에 보이는 두께 + 바탕 홈
        ScrollPane.ScrollPaneStyle sp = new ScrollPane.ScrollPaneStyle();
        sp.vScrollKnob = sized(tint("8a9ab8"), 7); sp.vScroll = sized(tint("10151e"), 7);
        sp.hScrollKnob = sized(tint("8a9ab8"), 7);
        skin.add("default", sp);
        // 선택지 목록용: 더 굵고 밝은 막대
        ScrollPane.ScrollPaneStyle bar = new ScrollPane.ScrollPaneStyle();
        bar.vScrollKnob = sized(tint(HIGHLIGHT), 10); bar.vScroll = sized(tint("0e131b"), 10);
        skin.add("bar", bar);
        com.badlogic.gdx.scenes.scene2d.ui.Slider.SliderStyle sl = new com.badlogic.gdx.scenes.scene2d.ui.Slider.SliderStyle();
        sl.background = sized(tint("10151e"), 8); sl.background.setMinHeight(8);
        sl.knobBefore = sized(tint(HIGHLIGHT), 8); sl.knobBefore.setMinHeight(8);
        sl.knob = sized(tint("f3f6fa"), 22); sl.knob.setMinHeight(28);
        skin.add("default-horizontal", sl);
    }

    private BitmapFont font(FreeTypeFontGenerator gen, int size, float border) {
        FreeTypeFontGenerator.FreeTypeFontParameter fp = new FreeTypeFontGenerator.FreeTypeFontParameter();
        fp.size = Math.round(size * textScale * scale);
        if (border > 0) { fp.borderWidth = border * scale; fp.borderColor = new Color(0.04f, 0.05f, 0.07f, 0.9f); }
        fp.incremental = true;      // 한글은 글자가 많으므로 쓰는 글자만 그때그때 만든다
        fp.characters = "";
        fp.minFilter = Texture.TextureFilter.Linear;
        fp.magFilter = Texture.TextureFilter.Linear;
        fp.hinting = FreeTypeFontGenerator.Hinting.Slight;
        BitmapFont f = gen.generateFont(fp);
        f.getData().setScale(1f / scale);
        f.getData().setLineHeight(f.getData().lineHeight / f.getData().scaleY * 1.12f); // 줄 사이를 조금 띄워 여러 줄 글을 읽기 쉽게
        f.setUseIntegerPositions(scale == 1f);
        return f;
    }

    private TextButton.TextButtonStyle button(BitmapFont f, String up, String over, String down) {
        TextButton.TextButtonStyle s = new TextButton.TextButtonStyle();
        s.font = f; s.fontColor = TEXT;
        s.up = tint(up); s.over = tint(over); s.down = tint(down);
        s.disabled = tint("252c38"); s.disabledFontColor = TEXT_DIM;
        return s;
    }

    private static Drawable sized(Drawable d, float w) { d.setMinWidth(w); d.setMinHeight(w); return d; }

    public Drawable tint(String hex) { return tint(Color.valueOf(hex)); }
    public Drawable tint(Color c) { return skin.newDrawable("white", c); }
    public TextureRegion whiteRegion() { return skin.getRegion("white"); }

    /** assets/images/name.png 가 있으면 그 이미지, 없으면 null (도형으로 그림). */
    public TextureRegion image(String name) {
        if (images.containsKey(name)) return images.get(name);
        TextureRegion r = null;
        FileHandle f = Gdx.files.internal("images/" + name + ".png");
        if (f.exists()) {
            Texture t = new Texture(f, true);
            t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            r = new TextureRegion(t);
        }
        images.put(name, r);
        return r;
    }

    @Override public void dispose() {
        skin.dispose();
        tiny.dispose(); small.dispose(); normal.dispose(); big.dispose();
        mapTitle.dispose(); mapTag.dispose(); mapTagSmall.dispose(); mapBadge.dispose(); mapFx.dispose();
        generator.dispose(); bold.dispose();
        white.dispose();
        for (TextureRegion r : images.values()) if (r != null) r.getTexture().dispose();
    }
}
