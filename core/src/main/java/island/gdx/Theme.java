package island.gdx;

import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Disposable;

/**
 * 색, 글꼴, 이미지를 한곳에 모은 곳. 나중에 디자인을 입힐 때 여기만 바꾸면 된다.
 *
 * 이미지 교체: assets/images/ 에 아래 이름의 PNG 를 넣으면 도형 대신 그 이미지를 그린다.
 *   terrain_hill.png, terrain_wetland.png, terrain_grass.png, terrain_forest.png  (땅 배경)
 *   piece_explorer.png, piece_town.png, piece_fort.png, piece_native.png, piece_blight.png, presence_0.png ~ presence_2.png, title_bg.png (처음 화면)
 *   card_<카드id>.jpg (카드 삽화), card_suits.png, card_wave.png, card_fold.png (카드 틀), el_*.png (원소)
 */
public final class Theme implements Disposable {
    // ---- 색 (도형으로 그릴 때)
    public static final Color BG = Color.valueOf("0e0a18");
    public static final Color PANEL = Color.valueOf("171025");
    public static final Color PANEL_LIGHT = Color.valueOf("251b3a");
    /** 뜨는 창 바탕 / 고른 칸 바탕 / 비어 있는 막대 칸·꺼진 별 */
    public static final Color POPUP = Color.valueOf("171025fa"), SELECTED = Color.valueOf("40297a"), OFF = Color.valueOf("362a50");
    public static final Color SEA = Color.valueOf("0e0a18");
    public static final Color SHALLOW = Color.valueOf("6b57a0");
    public static final Color WILD = Color.valueOf("1b1528");
    public static final Color TEXT = Color.valueOf("efe7d8");
    /** 보조 글자: 너무 흐리면 안 읽히므로 바탕과 대비 4.5:1 이상 */
    public static final Color TEXT_DIM = Color.valueOf("cfc4e4");
    public static final Color HIGHLIGHT = Color.valueOf("ffe08a");
    public static final Color RAVAGE = Color.valueOf("d8303f");
    /** 앨리스(침식) 쪽 카드·단계 색: 보라 말 (밝은 테두리로 주 버튼과 구분) */
    public static final Color ENEMY = Color.valueOf("5b3796"), ENEMY_EDGE = Color.valueOf("8257cc");
    /** 캠페인 지도: 토끼굴을 두른 성벽 / 무너진 성벽 / 벽돌 줄 */
    public static final Color WALL = Color.valueOf("3a2160"), RUBBLE = Color.valueOf("332b45"), WALL_LINE = Color.valueOf("1d1033");
    /** 캠페인 지도의 호수 (땅 아님, 지도 모양용) */
    public static final Color LAKE = Color.valueOf("17304a");
    /** 이벤트 카드 색: 앨리스 쪽과 구분되는 청록 (좋은 일도 섞여 있음) */
    /** 되찾아 침식이 없는 지역 (길 고르기) */
    public static final Color CALM = Color.valueOf("7fe08a");
    public static final Color EVENT = Color.valueOf("3fae9a");
    public static final Color BUILD = Color.valueOf("f2a33c");
    public static final Color EXPLORE = Color.valueOf("9cc4e8");
    public static final Color FEAR = Color.valueOf("b794f6");
    public static final Color NATIVE = Color.valueOf("f2c94c");
    /** 카드 속도: 빠름 = 주황, 느림 = 파랑 (테두리·비용·그림칸·종이 색에 모두 씀. 보라는 버튼·침식과 겹쳐서 쓰지 않음) */
    public static final Color CARD_FAST = Color.valueOf("c2502a");
    public static final Color CARD_SLOW = Color.valueOf("2f66a3");
    /** 포인트 색: 금(지금 단계·숫자), 보라 주 버튼, 카드 종이와 그 위 글자 */
    public static final Color GOLD = Color.valueOf("d0ae76"), PRIMARY = Color.valueOf("6d49c2"), PAPER = Color.valueOf("efe7d8"),
            INK = Color.valueOf("1e1630"), INK_DIM = Color.valueOf("544a68"), GOOD = Color.valueOf("8fd6a0"), LINE = Color.valueOf("3d3058");
    /** 트랙 색: 에너지 / 카드 수 */
    public static final Color ENERGY = GOLD, PLAYS = Color.valueOf("8cc4f2");
    public static final Color[] SPIRIT = { Color.valueOf("f0809c"), Color.valueOf("8fe3ff"), Color.valueOf("ffc95c"), Color.valueOf("b9e07a") };

    public static Color terrainColor(String terrain) {
        if ("체스판".equals(terrain)) return Color.valueOf("7a5a66");
        if ("웅덩이".equals(terrain)) return Color.valueOf("285b75");
        if ("정원".equals(terrain)) return Color.valueOf("5c6a42");
        if ("버섯숲".equals(terrain)) return Color.valueOf("2a4a40");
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
    /** 본문과 같은 크기의 굵은 글꼴: 카드의 제약 조건 (범위·대상, ★ 조건, 거점) */
    public final BitmapFont tinyBold, smallBold, normalBold;
    /** 제목용 명조: 목표·땅 이름·카드 이름·주 버튼 / 처음 화면 게임 이름 */
    public final BitmapFont headSmall, head, headBig, title;
    /** 지도 위 글자: 굵은 글꼴 + 어두운 테두리 (색 바탕 위에서도 읽히게) */
    public final BitmapFont mapTitle, mapTag, mapTagSmall, mapBadge, mapFx, mapHp;
    public final Skin skin = new Skin();
    private final FreeTypeFontGenerator generator, bold, serif;
    /** 글자 크기 배율 (설정: 보통 1 / 크게 1.12 / 아주 크게 1.25) */
    private final float textScale;
    private final Texture white;
    private final Map<String, TextureRegion> images = new HashMap<>();

    private final float scale;
    /** 종이, 책갈피, 판지 버튼, 책 표지 */
    final Paper paper;

    /** scale: 실제 화면 픽셀 / 논리 픽셀. 글꼴을 scale 배 크기로 만들고 1/scale 로 줄여 그려 선명하게 한다. */
    public Theme(float scale, float textScale) {
        this.scale = scale; this.textScale = textScale;
        // 본문은 Medium(Regular 는 가늘어 작은 화면에서 흐림), 제목·지도는 Bold
        generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/NotoSansKR-Medium.ttf"));
        bold = new FreeTypeFontGenerator(Gdx.files.internal("fonts/NotoSansKR-Bold.ttf"));
        serif = new FreeTypeFontGenerator(Gdx.files.internal("fonts/Hahmlet-Bold.ttf"));
        paper = new Paper(this, scale);
        headSmall = font(serif, 19, 0); head = font(serif, 23, 0); headBig = font(serif, 29, 0); title = font(serif, 72, 0);
        tiny = font(generator, 16, 0); small = font(generator, 18, 0); normal = font(generator, 21, 0); big = font(serif, 27, 0);
        tinyBold = font(bold, 16, 0); smallBold = font(bold, 18, 0); normalBold = font(bold, 21, 0);
        mapTitle = font(bold, 16, 1.5f); mapTag = font(bold, 16, 1.5f); mapTagSmall = font(bold, 14, 1.2f); mapHp = font(bold, 14, 0);
        mapBadge = font(bold, 15, 0); mapFx = font(bold, 24, 2.2f);

        Pixmap p = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        p.setColor(Color.WHITE); p.fill();
        white = new Texture(p); p.dispose();
        skin.add("white", new TextureRegion(white));

        skin.add("default", new Label.LabelStyle(normal, TEXT));
        skin.add("small", new Label.LabelStyle(small, TEXT));
        skin.add("tiny", new Label.LabelStyle(tiny, TEXT));
        skin.add("defaultBold", new Label.LabelStyle(normalBold, TEXT));
        skin.add("smallBold", new Label.LabelStyle(smallBold, TEXT));
        skin.add("tinyBold", new Label.LabelStyle(tinyBold, TEXT));
        skin.add("dim", new Label.LabelStyle(small, TEXT_DIM));
        skin.add("big", new Label.LabelStyle(big, TEXT));
        skin.add("head", new Label.LabelStyle(head, TEXT));
        skin.add("headBig", new Label.LabelStyle(headBig, TEXT));
        skin.add("title", new Label.LabelStyle(title, TEXT));
        skin.add("default", button(small, "251b3a", "362a50", "40297a", LINE));
        skin.add("choice", button(small, "251b3a", "362a50", "40297a", LINE));
        skin.add("recommended", button(small, "40297a", "4b338c", "573c9e", HIGHLIGHT));
        skin.add("skip", button(small, "1d1530", "2b2142", "3a2d56", LINE));
        skin.add("menu", button(head, "251b3a", "362a50", "40297a", GOLD));
        // 화면에 하나뿐인 큰 버튼
        skin.add("primary", button(headBig, "6d49c2", "7c58d2", "553699", null));
        // 플레이 화면의 판지 버튼: 보통 / 고른 것 / 주 버튼
        skin.add("board", paper.button(headSmall, Paper.SHEET, null, Paper.THIN));
        skin.add("boardOn", paper.button(headSmall, Paper.YELLOW, null, Paper.THIN));
        skin.add("boardMain", paper.button(headBig, Paper.SHEET, Paper.GREEN, Paper.THICK));
        // 스크롤 막대: 1px 이 아니라 눈에 보이는 두께 + 바탕 홈
        ScrollPane.ScrollPaneStyle sp = new ScrollPane.ScrollPaneStyle();
        sp.vScrollKnob = sized(tint("75639c"), 7); sp.vScroll = sized(tint("080510"), 7);
        sp.hScrollKnob = sized(tint("75639c"), 7);
        skin.add("default", sp);
        // 선택지 목록용: 더 굵고 밝은 막대
        ScrollPane.ScrollPaneStyle bar = new ScrollPane.ScrollPaneStyle();
        bar.vScrollKnob = sized(tint(HIGHLIGHT), 10); bar.vScroll = sized(tint("080510"), 10);
        skin.add("bar", bar);
        Slider.SliderStyle sl = new Slider.SliderStyle();
        sl.background = sized(tint("080510"), 8); sl.background.setMinHeight(8);
        sl.knobBefore = sized(tint(HIGHLIGHT), 8); sl.knobBefore.setMinHeight(8);
        sl.knob = sized(tint("efe7d8"), 22); sl.knob.setMinHeight(28);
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
        f.getData().setLineHeight(f.getData().lineHeight / f.getData().scaleY * (gen == serif ? 0.94f : 1.12f)); // 본문은 줄 사이를 조금 띄워 읽기 쉽게, 명조는 원래 넓어서 좁힌다
        f.setUseIntegerPositions(scale == 1f);
        return f;
    }

    private TextButton.TextButtonStyle button(BitmapFont f, String up, String over, String down, Color line) {
        TextButton.TextButtonStyle s = new TextButton.TextButtonStyle();
        s.font = f; s.fontColor = TEXT;
        s.up = box(Color.valueOf(up), line, 9); s.over = box(Color.valueOf(over), line, 9); s.down = box(Color.valueOf(down), line, 9);
        s.disabled = box(Color.valueOf("1a132a"), LINE, 9); s.disabledFontColor = Color.valueOf("8478a0");
        return s;
    }

    private static Drawable sized(Drawable d, float w) { d.setMinWidth(w); d.setMinHeight(w); return d; }

    public Drawable tint(String hex) { return tint(Color.valueOf(hex)); }
    public Drawable tint(Color c) { return skin.newDrawable("white", c); }
    // ---- 둥근 상자: 흰 둥근 사각형 하나를 9조각으로 늘려 색을 입혀 쓴다
    private final Map<Integer, Texture> corners = new HashMap<>();
    private NinePatch patch(int radius) {
        Texture t = corners.get(radius);
        int r = Math.max(1, Math.round(radius * scale));
        if (t == null) {
            int n = 2 * r + 2;
            Pixmap p = new Pixmap(n, n, Pixmap.Format.RGBA8888);
            p.setBlending(Pixmap.Blending.None);
            for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                float dx = Math.max(0, Math.max(r - (x + 0.5f), x + 0.5f - (n - r))), dy = Math.max(0, Math.max(r - (y + 0.5f), y + 0.5f - (n - r)));
                float a = Math.max(0, Math.min(1, r - (float) Math.sqrt(dx * dx + dy * dy) + 0.5f));
                p.setColor(1, 1, 1, a); p.drawPixel(x, y);
            }
            t = new Texture(p); p.dispose();
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            corners.put(radius, t);
        }
        NinePatch np = new NinePatch(t, r, r, r, r);
        np.scale(1f / scale, 1f / scale);
        np.setPadding(0, 0, 0, 0);
        return np;
    }
    /** 둥근 상자. line 이 null 이면 테두리 없음 */
    public Drawable box(Color fill, Color line, int radius) { return box(fill, line, radius, 1.5f); }
    public Drawable box(final Color fill, final Color line, int radius, final float width) {
        final NinePatch outer = patch(radius), inner = line == null ? outer : patch(Math.max(1, Math.round(radius - width)));
        return new BaseDrawable() {
            @Override public void draw(Batch b, float x, float y, float w, float h) {
                float pc = b.getPackedColor(); Color c = b.getColor(); float r = c.r, g = c.g, bl = c.b, a = c.a;
                if (line != null) {
                    b.setColor(line.r * r, line.g * g, line.b * bl, line.a * a); outer.draw(b, x, y, w, h);
                    b.setColor(fill.r * r, fill.g * g, fill.b * bl, fill.a * a); inner.draw(b, x + width, y + width, w - width * 2, h - width * 2);
                } else { b.setColor(fill.r * r, fill.g * g, fill.b * bl, fill.a * a); outer.draw(b, x, y, w, h); }
                b.setPackedColor(pc);
            }
        };
    }
    public TextureRegion whiteRegion() { return skin.getRegion("white"); }

    /** assets/images/name.png 가 있으면 그 이미지, 없으면 null (도형으로 그림). */
    public TextureRegion image(String name) {
        if (images.containsKey(name)) return images.get(name);
        TextureRegion r = null;
        FileHandle f = Gdx.files.internal("images/" + name + (name.startsWith("card_") && !name.startsWith("card_art") ? ".jpg" : ".png")); // 카드 삽화는 용량을 줄이려고 jpg
        if (!f.exists()) f = Gdx.files.internal("images/" + name + ".png");
        if (f.exists()) {
            Texture t = new Texture(f, true);
            t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            r = new TextureRegion(t);
        }
        images.put(name, r);
        return r;
    }

    @Override public void dispose() {
        skin.dispose(); paper.dispose(); headSmall.dispose();
        for (Texture t : corners.values()) t.dispose();
        head.dispose(); headBig.dispose(); title.dispose(); serif.dispose();
        tiny.dispose(); small.dispose(); normal.dispose(); big.dispose();
        tinyBold.dispose(); smallBold.dispose(); normalBold.dispose();
        mapTitle.dispose(); mapTag.dispose(); mapTagSmall.dispose(); mapBadge.dispose(); mapFx.dispose(); mapHp.dispose();
        generator.dispose(); bold.dispose();
        white.dispose();
        for (TextureRegion r : images.values()) if (r != null) r.getTexture().dispose();
    }
}
