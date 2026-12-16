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
    public static final Color TEXT = Color.valueOf("e8ecf2");
    public static final Color TEXT_DIM = Color.valueOf("9aa6b8");
    public static final Color HIGHLIGHT = Color.valueOf("ffd84a");
    public static final Color RAVAGE = Color.valueOf("e0483e");
    public static final Color BUILD = Color.valueOf("f0a03c");
    public static final Color EXPLORE = Color.valueOf("8fc7ff");
    public static final Color FEAR = Color.valueOf("b07ee8");
    public static final Color BLIGHT = Color.valueOf("4a3b2f");
    public static final Color INVADER = Color.valueOf("d8d2c4");
    public static final Color NATIVE = Color.valueOf("f2c94c");
    public static final Color CARD_FAST = Color.valueOf("7a3a22");
    public static final Color CARD_SLOW = Color.valueOf("24456e");
    public static final Color[] SPIRIT = { Color.valueOf("ff8a3d"), Color.valueOf("8fe3ff"), Color.valueOf("b9e07a") };

    public static Color terrainColor(String terrain) {
        if ("언덕".equals(terrain)) return Color.valueOf("9a7650");
        if ("늪".equals(terrain)) return Color.valueOf("4b8a80");
        if ("초원".equals(terrain)) return Color.valueOf("93b85f");
        if ("숲".equals(terrain)) return Color.valueOf("3d7a45");
        return Color.GRAY;
    }
    public static String terrainKey(String terrain) {
        if ("언덕".equals(terrain)) return "hill";
        if ("늪".equals(terrain)) return "wetland";
        if ("초원".equals(terrain)) return "grass";
        if ("숲".equals(terrain)) return "forest";
        return "other";
    }
    public static Color spiritColor(int idx) { return SPIRIT[idx % SPIRIT.length]; }

    // ---- 글꼴
    public final BitmapFont tiny, small, normal, big;
    public final Skin skin = new Skin();
    private final FreeTypeFontGenerator generator;
    private final Texture white;
    private final Map<String, TextureRegion> images = new HashMap<>();

    private final float scale;

    /** scale: 실제 화면 픽셀 / 논리 픽셀. 글꼴을 scale 배 크기로 만들고 1/scale 로 줄여 그려 선명하게 한다. */
    public Theme(float scale) {
        this.scale = scale;
        generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/NotoSansKR-Regular.ttf"));
        tiny = font(12); small = font(15); normal = font(18); big = font(24);

        Pixmap p = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        p.setColor(Color.WHITE); p.fill();
        white = new Texture(p); p.dispose();
        skin.add("white", new TextureRegion(white));

        skin.add("default", new Label.LabelStyle(normal, TEXT));
        skin.add("small", new Label.LabelStyle(small, TEXT));
        skin.add("dim", new Label.LabelStyle(small, TEXT_DIM));
        skin.add("big", new Label.LabelStyle(big, TEXT));
        skin.add("default", button(small, "33415a", "41526f", "5a6f94"));
        skin.add("choice", button(small, "2c3a52", "3a4c6b", "56709a"));
        skin.add("recommended", button(small, "6a5a1c", "806c22", "9c852b"));
        skin.add("skip", button(small, "3a2f3a", "4a3d4a", "5e4f5e"));
        ScrollPane.ScrollPaneStyle sp = new ScrollPane.ScrollPaneStyle();
        sp.vScrollKnob = tint("6b7a94"); sp.hScrollKnob = tint("6b7a94");
        skin.add("default", sp);
    }

    private BitmapFont font(int size) {
        FreeTypeFontGenerator.FreeTypeFontParameter fp = new FreeTypeFontGenerator.FreeTypeFontParameter();
        fp.size = Math.round(size * scale);
        fp.incremental = true;      // 한글은 글자가 많으므로 쓰는 글자만 그때그때 만든다
        fp.characters = "";
        fp.minFilter = Texture.TextureFilter.Linear;
        fp.magFilter = Texture.TextureFilter.Linear;
        fp.hinting = FreeTypeFontGenerator.Hinting.Slight;
        BitmapFont f = generator.generateFont(fp);
        f.getData().setScale(1f / scale);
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
        generator.dispose();
        white.dispose();
        for (TextureRegion r : images.values()) if (r != null) r.getTexture().dispose();
    }
}
