package island.gdx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import island.engine.Campaign;
import island.engine.PlayRecord;
import island.engine.Setup;
import island.engine.Snapshot;

/** 시작 화면: 처음 메뉴(이어하기 / 새 게임 / 배우기·기록·설정), 새 게임의 수호자 고르기, 설정에서 여는 단판 대전과 불러오기, 기록. */
class StartScreen extends Table {
    interface Listener {
        void start(GameSpec spec); void resume(); void settings();
        /** 수동 저장 슬롯 (빈 칸이면 null) / 불러오기 / 지우기 */
        SaveStore.Saved slot(int i); void load(int i); void deleteSlot(int i);
        /** 캠페인 포기 (한 번 확인한 뒤 새 캠페인 화면으로) */
        void giveUpCampaign();
    }
    private final Theme theme; private final Sfx sfx; private final Listener listener; private final Setup.Catalog cat; private final Profile profile;
    private final GameSpec spec = new GameSpec();
    private String resumeInfo;
    void clearResume() { resumeInfo = null; }
    StartScreen(Theme theme, Sfx sfx, Setup.Catalog cat, Profile profile, Listener listener) {
        this.theme = theme; this.sfx = sfx; this.cat = cat; this.listener = listener; this.profile = profile;
        setFillParent(true);
        setBackground(theme.tint(Theme.BG));
        setTouchable(Touchable.enabled);
        // 기본: 첫 수호자, 보통 난이도
        if (!cat.spirits.isEmpty()) spec.spiritIds.add(cat.spirits.get(0).id);
        spec.difficulty = Math.min(1, cat.difficulties.size() - 1);
        setVisible(false);
    }

    /** 책장 하나로 보이는 화면의 안쪽 폭 */
    private static final float PAGE = Ui.VW - 60;
    private void page(Table body) { body.top().left().pad(16, 20, 20, 20); body.setBackground(theme.paper.page(1)); }

    /** 배경 그림과 움직임 (문 → 토끼굴 → 굴 속). 앱을 켜고 처음 한 번만 문부터 */
    private OpeningArt art;
    private boolean onArt() { return art != null && art.getParent() == this; }
    private void withArt() { if (art == null) art = new OpeningArt(theme, sfx); addActor(art); }
    /** 굴로 떨어지는 동안에는 판의 첫 화면을 미룬다 */
    boolean leaving() { return isVisible() && onArt() && art.diving(); }
    /** 판이 시작될 때: 굴로 떨어지며 사라진다. 그림이 없는 화면이나 문 앞에서는 바로 */
    /** fresh = 새로 시작하는 판 (이어하기가 아님) */
    void leave(boolean fresh) {
        if (!isVisible() || !onArt() || art.atDoor()) { setVisible(false); if (art != null) art.unload(); return; }
        for (Actor a : getChildren().toArray()) if (a != art) a.remove();
        setBackground((Drawable) null);
        addActor(new Caption());
        art.enter(fresh, new Runnable() { public void run() { setVisible(false); } });
    }
    /** 첫 판의 이야기 글. 그림 아래쪽에 한 줄씩 */
    private class Caption extends Table {
        private final Table slip = new Table(); private final Label text = Ui.wrap(theme, "", "default", null), skip = Ui.label(theme, "누르면 넘기기", "small", Theme.TEXT_DIM); private int shown = -1;
        Caption() {
            setFillParent(true); setTouchable(Touchable.disabled); text.setAlignment(Align.center);
            slip.setBackground(theme.paper.slip()); slip.add(text).width(Math.min(430, Ui.VW - 70)).pad(8, 12, 12, 12); theme.paper.ink(slip);
            add(skip).expandX().right().pad(14, 0, 0, 16).row(); add(slip).expand().bottom().padBottom(120); slip.getColor().a = 0; skip.setVisible(false);
        }
        @Override public void act(float dt) {
            super.act(dt); skip.setVisible(art.story()); int i = art.line(); float a = slip.getColor().a;
            if (i != shown && a > 0) { slip.getColor().a = Math.max(0, a - dt * 6); return; }
            if (i != shown) { shown = i; if (i >= 0) text.setText(OpeningArt.text(i)); }
            if (i >= 0) slip.getColor().a = Math.min(1, a + dt * 5);
        }
    }

    /** 처음 메뉴: 토끼굴 앞. 버튼은 맨 앞 덤불 위에 놓인다. resume 이 null 이 아니면 이어하기도 */
    void showMenu(String resume) {
        resumeInfo = resume;
        clear(); setBackground(theme.tint(Theme.BG));
        withArt(); art.toForest();
        TextButton fresh = Ui.button(theme, "새 게임", resume == null ? "go" : "default", new Runnable() { public void run() { dive(); } });
        final Table menu = new Table() { @Override public void act(float dt) { super.act(dt); float a = art.menu(); getColor().a = a; setTouchable(a > 0.5f ? Touchable.childrenOnly : Touchable.disabled); } };
        menu.getColor().a = 0; menu.setTouchable(Touchable.disabled);
        String info = resume != null ? resume : profile.route[0] == 0 ? "" : profile.route[0] + "판 " + profile.route[1] + "번 완주 · 최고 점수 " + profile.route[2];
        if (!info.isEmpty()) { Table slip = new Table(); slip.setBackground(theme.paper.slip()); Label il = Ui.label(theme, info, "small", null); il.setEllipsis(true); slip.add(il).maxWidth(Ui.VW - 80).pad(0, 10, 2, 10); theme.paper.ink(slip); menu.add(slip).padBottom(4).row(); }
        Table big = new Table();
        if (resume != null) big.add(Ui.button(theme, "이어하기", "go", new Runnable() { public void run() { listener.resume(); } })).size(270, 84).padRight(8);
        big.add(fresh).size(resume == null ? 330 : 150, resume == null ? 84 : 76);
        menu.add(big).row();
        Table row = new Table(); row.defaults().size(128, 58).pad(6, 4, 0, 4);
        row.add(Ui.button(theme, "배우기", new Runnable() { public void run() { listener.start(GameSpec.lesson(cat.spirits.get(0).id)); } })); // 배우는 판. 단판 대전과 불러오기는 설정 안에
        row.add(Ui.button(theme, "기록", new Runnable() { public void run() { showRecords(); } }));
        row.add(Ui.button(theme, "설정", new Runnable() { public void run() { listener.settings(); } }));
        menu.add(row);
        if (GameSpec.CAMPAIGN) menu.row().getTable().add(Ui.button(theme, CampaignStore.exists() ? "캠페인 이어가기" : "캠페인", new Runnable() { public void run() { showCampaign(""); } }));
        menu.setFillParent(true); menu.bottom().padBottom(14); addActor(menu);
        if (art.atDoor()) {
            final Table hint = new Table(); hint.setBackground(theme.paper.slip()); hint.add(Ui.label(theme, "문을 눌러 열기", "default", null)).pad(2, 14, 4, 14);
            theme.paper.ink(hint); hint.setTouchable(Touchable.disabled);
            add(hint).expandY().bottom().padBottom(134);
            final TextButton full = IslandApp.fullscreen == null ? null : Ui.button(theme, "전체화면", new Runnable() { public void run() { IslandApp.fullscreen.toggle(); } });
            Table corner = new Table() { @Override public void act(float dt) { // 문이 열리면 함께 사라진다
                super.act(dt); if (!art.atDoor()) { hint.remove(); remove(); return; }
                hint.getColor().a = art.breath(); if (full != null) full.setVisible(IslandApp.canFullscreen() && !IslandApp.fullscreen.on());
            } };
            corner.setFillParent(true); corner.setTouchable(Touchable.childrenOnly); corner.bottom().right();
            if (full != null) corner.add(full).size(124, 50).pad(12);
            addActor(corner);
        }
        setVisible(true);
        toFront();
    }
    /** 새 게임: 버튼을 치우고 토끼를 따라 굴로 뛰어든 뒤 수호자를 고른다 */
    private void dive() {
        for (Actor a : getChildren().toArray()) if (a != art) a.remove();
        art.dive(new Runnable() { public void run() { showRoute(true); } });
    }

    // ---------------------------------------------------------------- 새 게임 (길 고르기): 고를 것은 수호자뿐
    private String routeSpirit;
    private void showRoute(boolean first) {
        clear(); withArt();
        if (routeSpirit == null) routeSpirit = cat.spirits.get(0).id;
        int at = 0; for (int i = 0; i < cat.spirits.size(); i++) if (cat.spirits.get(i).id.equals(routeSpirit)) at = i;
        Setup.Catalog.Item me = cat.spirits.get(at);
        // 위: 고른 수호자 설명 (읽는 종이)
        float w = PAGE;
        Table picks = new Table(); picks.pad(0, 8, 4, 8);
        Table body = new Table(); page(body); body.padBottom(14);
        body.add(Ui.label(theme, me.name, "big", Theme.spiritColor(at))).left().row();
        int cut = me.desc.indexOf("고유 규칙"); String intro = (cut < 0 ? me.desc : me.desc.substring(0, cut)).trim();
        body.add(Ui.wrap(theme, intro.replaceFirst("\\. ?", " · "), "default", null)).width(w).left().padTop(2).row();
        if (cut >= 0) body.add(Ui.wrap(theme, me.desc.substring(cut + 5).trim(), "small", Theme.TEXT_DIM)).width(w).left().padTop(4).row();
        body.add(Ui.wrap(theme, "갈림길을 골라 토끼굴까지 6칸을 가요" + (cat.cycles > 1 ? ". 완주하면 같은 수호자로 다음 회차가 이어져요" : ""), "small", Theme.TEXT_DIM)).width(w).left().padTop(4).row();
        theme.paper.ink(body);
        add(body).growX().top().pad(12, 10, 0, 10).row();
        // 가운데: 그림책처럼 일어서는 초상
        Portrait p = new Portrait(theme.image("guardian_" + me.id), theme.image("map_book")); p.setTouchable(Touchable.disabled);
        add(p).grow().minHeight(0).row();
        // 아래: 엄지가 닿는 곳에서 고른다
        for (final Setup.Catalog.Item it : cat.spirits) {
            Table card = new Table(); card.setBackground(it == me ? theme.paper.boardOn() : theme.paper.board()); card.pad(6, 4, 12, 4);
            card.add(new Face(theme.image("guardian_" + it.id), it.id)).size(96, 84).row();
            Label n = Ui.label(theme, it.name, "small", Theme.spiritColor(cat.spirits.indexOf(it))); n.setAlignment(Align.center); n.setEllipsis(true);
            card.add(n).width(112).row();
            int dot = it.desc.indexOf('.'); if (dot > 0) card.add(Ui.label(theme, it.desc.substring(0, dot), "small", null));
            theme.paper.ink(card);
            card.setTouchable(Touchable.enabled);
            card.addListener(new ClickListener() { @Override public void clicked(InputEvent e, float x, float y) { if (it.id.equals(routeSpirit)) return; if (Ui.clickSound != null) Ui.clickSound.run(); routeSpirit = it.id; showRoute(false); } });
            picks.add(card).growX().uniformX().pad(2);
        }
        add(picks).growX().row();
        Table bottom = new Table();
        if (first) for (Actor a : new Actor[] { body, picks, bottom }) { a.getColor().a = 0; a.addAction(Actions.fadeIn(0.25f)); }
        bottom.setBackground(theme.paper.cover()); bottom.pad(Paper.FRAME + 4, 12, 6, 12);
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(66).pad(4);
        bottom.add().expandX();
        bottom.add(Ui.button(theme, "시작", "go", new Runnable() { public void run() { startOrLearn(GameSpec.route(routeSpirit, 1)); } })).width(200).height(66).pad(4);
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    /** 고른 수호자의 초상: 펼친 책 위에 접힌 종이가 펴지듯 일어선다. 그림이 없으면 비워 둔다 */
    private static class Portrait extends Actor {
        private final TextureRegion art, book; private float t;
        Portrait(TextureRegion art, TextureRegion book) { this.art = art; this.book = book; }
        @Override public void act(float dt) { super.act(dt); t += Math.min(dt, 0.05f); }
        @Override public void draw(Batch b, float pa) {
            if (art == null || book == null) return;
            // 책은 OpeningArt 가 그린다. 발밑은 책장의 가운데에서 조금 아래
            float h = getStage().getHeight(), bw = OpeningArt.bookWidth(getStage().getWidth(), h), y = OpeningArt.FLOOR + bw * book.getRegionHeight() / book.getRegionWidth() * 1.08f * 0.2f;
            float s = Math.min(getY() + getHeight() - 8 - y, Math.min(bw * 0.86f, 520)), up = Interpolation.swingOut.apply(Math.min(1, t / 0.38f)), l = 0.55f + 0.45f * Math.min(1, t / 0.3f), cx = getX() + getWidth() / 2;
            b.setColor(0.16f, 0.07f, 0.13f, 0.4f * pa); b.draw(art, cx - s / 2 + 5, y - 9, s, s * up); // 책장에 지는 그림자
            b.setColor(l, l, l, pa); b.draw(art, cx - s / 2, y, s, s * up); b.setColor(1, 1, 1, 1);
        }
    }
    /** 고르는 칸의 얼굴: 초상에서 얼굴 둘레만 오린다 (640 그림 안의 가운데와 너비) */
    private static class Face extends Actor {
        private final TextureRegion r;
        Face(TextureRegion art, String id) {
            int[] c = id.equals("ember") ? new int[] { 262, 180, 400 } : id.equals("mist") ? new int[] { 318, 250, 480 } : id.equals("root") ? new int[] { 318, 200, 420 } : new int[] { 390, 195, 370 };
            int h = c[2] * 84 / 96; r = art == null ? null : new TextureRegion(art, c[0] - c[2] / 2, Math.max(0, c[1] - h / 2), c[2], h);
        }
        @Override public void draw(Batch b, float pa) { if (r == null) return; b.setColor(1, 1, 1, getColor().a * pa); b.draw(r, getX(), getY(), getWidth(), getHeight()); }
    }

    /** 판 시작. 맨 처음 하는 판이면 배우며 할지 먼저 묻는다 */
    private void startOrLearn(final GameSpec g) {
        if (profile.games > 0) { listener.start(g); return; }
        Confirm.askLesson(getStage(), theme, new Runnable() { public void run() { listener.start(g); } },
                new Runnable() { public void run() { listener.start(GameSpec.lesson(g.spiritIds.get(0))); } });
    }

    // ---------------------------------------------------------------- 단판 대전 (설정 > 연습)
    void showSetup() {
        if (keepSetupScroll && setupScroll != null) setupScrollY = setupScroll.getScrollY();
        clear();
        Table body = new Table();
        page(body);
        float w = PAGE;
        body.add(Ui.label(theme, "단판 대전", "big", null)).left().row();

        // 정령 (누른 순서대로 1~3명)
        body.add(Ui.section(theme, "함께할 수호자 (1~3명, 누른 순서가 차례 순서)")).left().padTop(12).row();
        for (final Setup.Catalog.Item it : cat.spirits) {
            int order = spec.spiritIds.indexOf(it.id);
            int idx = cat.spirits.indexOf(it);
            Table card = new Table();
            card.setBackground(order >= 0 ? theme.paper.boardOn() : theme.paper.board());
            card.pad(7, 8, 13, 8);
            card.add(Ui.label(theme, order >= 0 ? String.valueOf(order + 1) : "", "big", Color.WHITE)).width(28).top();
            Table t = new Table();
            t.add(Ui.label(theme, it.name, "default", Theme.spiritColor(idx))).left().row();
            t.add(Ui.wrap(theme, it.desc, "small", Theme.TEXT_DIM)).width(w - 60).left();
            card.add(t).growX().left();
            card.setTouchable(Touchable.enabled);
            card.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    if (spec.spiritIds.contains(it.id)) { if (spec.spiritIds.size() > 1) spec.spiritIds.remove(it.id); }
                    else if (spec.spiritIds.size() < 3) spec.spiritIds.add(it.id);
                    refreshSetup();
                }
            });
            body.add(card).width(w).padTop(4).row();
        }

        // 탭: 기본 / 추가 (지역 특수 룰·제약)
        Table tabs = new Table();
        spec.advId = "none"; spec.scenId = "none"; // 단판 대전은 적대 세력·시나리오 대신 지역 특수 룰·제약
        int extras = (spec.region.equals("none") ? 0 : 1) + (spec.pressure > 0 ? 1 : 0) + validPerks().size();
        tabs.add(Ui.button(theme, "기본", !extraTab ? "recommended" : "choice", new Runnable() { public void run() { extraTab = false; showSetup(); } })).growX().uniformX().height(50).pad(2);
        tabs.add(Ui.button(theme, "추가: 지역 룰 · 제약 · 강화" + (extras > 0 ? " (" + extras + ")" : ""), extraTab ? "recommended" : "choice", new Runnable() { public void run() { extraTab = true; showSetup(); } })).growX().height(50).pad(2);
        body.add(tabs).width(w).padTop(12).row();
        if (extraTab) extraSetup(body, w); else basicSetup(body, w);

        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false); theme.paper.ink(body);
        sc.setFadeScrollBars(false);
        add(sc).grow().pad(12, 10, 14, 10).row();
        if (keepSetupScroll) { keepSetupScroll = false; validate(); sc.layout(); sc.setScrollY(setupScrollY); sc.updateVisualScroll(); }
        setupScroll = sc;
        Table bottom = new Table();
        bottom.setBackground(theme.paper.cover()); bottom.pad(Paper.FRAME + 4, 12, 6, 12);
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(66).pad(4);
        bottom.add().expandX();
        bottom.add(Ui.button(theme, "시작", "go", new Runnable() { public void run() {
            final GameSpec g = GameSpec.read(spec.write()); g.perks = validPerks(); startOrLearn(g); } })).width(200).height(66).pad(4);
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    /** 단판 대전 "기본" 탭: 난이도, 나라 크기, 판 변주 */
    private void basicSetup(Table body, float w) {
        // 난이도
        body.add(Ui.section(theme, "난이도")).left().padTop(12).row();
        Table diffs = new Table();
        if (!profile.difficultyUnlocked(spec.difficulty)) spec.difficulty = 1;
        for (int i = 0; i < cat.difficulties.size(); i++) {
            final int d = i;
            boolean open = profile.difficultyUnlocked(i);
            TextButton b = Ui.button(theme, cat.difficulties.get(i).name + (open ? "" : " (잠김)"), spec.difficulty == i ? "recommended" : "choice", new Runnable() { public void run() { spec.difficulty = d; refreshSetup(); } });
            b.setDisabled(!open);
            diffs.add(b).growX().uniformX().height(48).pad(2);
        }
        body.add(diffs).width(w).row();
        if (spec.difficulty < cat.difficulties.size()) body.add(Ui.wrap(theme, cat.difficulties.get(spec.difficulty).desc, "dim", null)).width(w).left().row();
        if (!profile.difficultyUnlocked(2)) body.add(Ui.wrap(theme, "어려움은 한 번 이기거나 완주하면 열려요.", "dim", null)).width(w).left().row();

        // 섬 크기
        body.add(Ui.label(theme, "나라 크기", "small", Theme.TEXT_DIM)).left().padTop(8).row();
        Table sizes = new Table();
        final String[][] sz = {{"small", "작은 나라 (6칸)"}, {"normal", "보통 (8칸)"}, {"large", "큰 나라 (11칸)"}};
        for (final String[] z : sz)
            sizes.add(Ui.button(theme, z[1], spec.mapSize.equals(z[0]) ? "recommended" : "choice", new Runnable() { public void run() { spec.mapSize = z[0]; refreshSetup(); } })).growX().uniformX().height(48).pad(2);
        body.add(sizes).width(w).row();
        if (!spec.mapSize.equals("normal")) body.add(Ui.wrap(theme, spec.mapSize.equals("small") ? "수호자 1명당 지도판 6칸. 짧은 판, 얼룩 한도 작음" : "수호자 1명당 지도판 11칸. 빈칸까지 땅, 긴 판", "dim", null)).width(w).left().row();

        // 판 변주 (난이도 옵션)
        body.add(Ui.label(theme, "판 변주", "small", Theme.TEXT_DIM)).left().padTop(8).row();
        Table vars = new Table();
        vars.add(Ui.button(theme, "끄기", spec.variant.equals("none") ? "recommended" : "choice", new Runnable() { public void run() { spec.variant = "none"; refreshSetup(); } })).growX().uniformX().height(48).pad(2);
        vars.add(Ui.button(theme, "무작위 1개", spec.variant.equals("random") ? "recommended" : "choice", new Runnable() { public void run() { spec.variant = "random"; refreshSetup(); } })).growX().uniformX().height(48).pad(2);
        body.add(vars).width(w).row();
        if (spec.variant.equals("random")) body.add(Ui.wrap(theme, "판마다 조건 1개가 붙어요 (예: 거친 첫걸음, 굳센 침식Ⅱ). 조금 더 어려워요.", "dim", null)).width(w).left().row();
    }

    /** 단판 대전 "추가" 탭: 지역 특수 룰, 제약, 강화 */
    private void extraSetup(Table body, float w) {
        // 지역 특수 룰: 캠페인 지역 하나의 지도와 규칙으로 한 판
        final Campaign wc = Campaign.load(new GdxData());
        body.add(Ui.section(theme, "지역 특수 룰 (선택)")).left().padTop(12).row();
        Table regs = new Table();
        int n = 1; // 칸 수 ("없음" 포함)
        regs.add(Ui.button(theme, "없음", spec.region.equals("none") ? "recommended" : "choice", new Runnable() { public void run() { spec.region = "none"; refreshSetup(); } })).growX().uniformX().height(48).pad(2);
        for (final Campaign.Region r : wc.regions) {
            regs.add(Ui.button(theme, r.name, spec.region.equals(r.id) ? "recommended" : "choice", new Runnable() { public void run() { spec.region = r.id; refreshSetup(); } })).growX().uniformX().height(48).pad(2);
            if (++n % 3 == 0) regs.row();
        }
        body.add(regs).width(w).row();
        final Campaign.Region selR = wc.region(spec.region);
        if (selR != null) {
            body.add(Ui.wrap(theme, selR.name + " 지도 (땅 " + selR.lands.size() + "칸) · " + selR.desc, "dim", null)).width(w).left().row();
            for (String t : selR.ruleTexts) body.add(Ui.wrap(theme, "· " + t, "small", Color.valueOf("ffb4a8"))).width(w).left().row();
            body.add(Ui.wrap(theme, "나라 크기는 이 지역 지도를 따라요.", "dim", null)).width(w).left().row();
        } else body.add(Ui.wrap(theme, "고른 지역의 지도와 규칙으로 한 판 해요.", "dim", null)).width(w).left().row();

        // 제약: 캠페인에서 질 때 받는 침식 수위 패널티를 안고 시작
        body.add(Ui.section(theme, "제약 (침식 수위 패널티를 안고 시작)")).left().padTop(12).row();
        Table lv = new Table();
        for (int l = 0; l <= wc.pressureMax(); l++) {
            final int L = l;
            lv.add(Ui.button(theme, l == 0 ? "없음" : String.valueOf(l), spec.pressure == l ? "recommended" : "choice", new Runnable() { public void run() { spec.pressure = L; refreshSetup(); } })).size(l == 0 ? 64 : 40, 36).pad(2);
        }
        body.add(lv).left().row();
        for (String t : wc.pressureNotes(spec.pressure)) body.add(Ui.wrap(theme, "· " + t, "small", Color.valueOf("ffb4a8"))).width(w).left().row();

        // 강화: 캠페인에서 지역을 되찾을 때 고르는 보상. 여러 개 고를 수 있음
        body.add(Ui.section(theme, "강화 (여러 개 선택 가능)")).left().padTop(12).row();
        for (final Campaign.Reward rw : wc.rewardPool) {
            if (!perkFits(rw)) continue;
            final boolean on = spec.perks.contains(rw.id);
            Table r = new Table();
            r.add(Ui.button(theme, on ? "켜짐" : "꺼짐", on ? "recommended" : "choice", new Runnable() { public void run() {
                if (on) spec.perks.remove(rw.id); else spec.perks.add(rw.id); refreshSetup(); } })).width(76).height(46);
            Table t = new Table();
            t.add(Ui.label(theme, rw.name, "small", null)).left().row();
            t.add(Ui.wrap(theme, rw.text, "dim", null)).width(w - 96).left();
            r.add(t).growX().left().padLeft(8);
            body.add(r).width(w).left().padTop(3).row();
        }
    }

    private boolean extraTab;
    /** 고른 것만 바꿔 다시 그릴 때 스크롤 위치 유지 */
    private void refreshSetup() { keepSetupScroll = true; showSetup(); }
    private boolean keepSetupScroll; private float setupScrollY; private ScrollPane setupScroll;

    /** 고른 수호자에게 맞는 강화인지 (수호자 전용 강화는 그 수호자를 골랐을 때만) */
    private boolean perkFits(Campaign.Reward rw) {
        if (rw.spirits.isEmpty()) return true;
        for (String id : spec.spiritIds) if (rw.spirits.contains(id)) return true;
        return false;
    }
    /** 지금 수호자에게 실제로 붙는 강화 id (시작할 때 이것만 넘김) */
    private List<String> validPerks() {
        List<String> out = new ArrayList<>();
        try {
            Campaign wc = Campaign.load(new GdxData());
            for (String id : spec.perks) { Campaign.Reward rw = wc.reward(id); if (rw != null && perkFits(rw)) out.add(id); }
        } catch (Throwable ignored) { }
        return out;
    }

    // ---------------------------------------------------------------- 기록 · 업적
    /** 판 요약: 최근 판들의 설정·시드·선택 기록. 복사해서 대화창에 붙여 넣으면 같은 판을 봇과 비교할 수 있음 (기기 안에만 저장) */
    private String playLogNote;
    private void playLogSection(Table body, float w) {
        final List<PlayRecord> logs = PlayLog.all();
        Map<String, String> names = new HashMap<>();
        for (Setup.Catalog.Item it : cat.spirits) names.put(it.id, it.name);
        try { for (Campaign.Region r : Campaign.load(new GdxData()).regions) names.put(r.id, r.name); } catch (Throwable ignored) { }
        body.add(Ui.section(theme, "판 요약 " + logs.size() + "판")).left().padTop(14).row();
        body.add(Ui.wrap(theme, playLogNote != null ? playLogNote : "최근 " + PlayLog.MAX + "판의 설정·시드·선택을 이 기기에만 남겨요. 복사해서 붙여 넣으면 같은 판을 다시 볼 수 있어요", "small", playLogNote != null ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).width(w).left().padTop(2).row();
        for (int i = logs.size() - 1; i >= Math.max(0, logs.size() - 5); i--) {
            PlayRecord r = logs.get(i);
            Table row = new Table(); row.setBackground(theme.paper.slip()); row.pad(6);
            row.add(Ui.label(theme, r.line(names), "small", r.won() ? Theme.HIGHLIGHT : null)).left().expandX();
            body.add(row).width(w).padTop(7).row();
        }
        if (logs.isEmpty()) return;
        Table b = new Table();
        b.add(Ui.button(theme, "최근 1판 복사", "choice", new Runnable() { public void run() { copyPlayLog(1); } })).growX().uniformX().height(44).pad(2);
        b.add(Ui.button(theme, "전부 복사", "choice", new Runnable() { public void run() { copyPlayLog(0); } })).growX().uniformX().height(44).pad(2);
        body.add(b).width(w).padTop(4).row();
    }
    private void copyPlayLog(int n) {
        String t = PlayLog.text(n);
        int count = PlayRecord.readAll(t).size();
        playLogNote = IslandApp.copyText(t) ? count + "판 복사했어요. 대화창에 붙여 넣으세요" : "복사가 막혔어요. 다시 눌러 보세요";
        showRecords();
    }

    /** 첫 이야기를 다시 본 뒤 처음 메뉴로 */
    private void tellAgain() {
        clear(); setBackground((Drawable) null); withArt(); addActor(new Caption());
        art.tell(new Runnable() { public void run() { showMenu(resumeInfo); } });
    }
    private void showRecords() {
        clear();
        Table body = new Table();
        page(body);
        float w = PAGE;
        body.add(Ui.label(theme, "기록 · 업적", "big", null)).left().row();
        body.add(Ui.button(theme, "이야기 다시 보기", new Runnable() { public void run() { tellAgain(); } })).size(220, 56).left().padTop(6).row();
        final int[] rt = profile.route;
        Table tot = new Table(); tot.defaults().growX().uniformX().pad(2);
        String[][] st = {{"판", rt[0] + ""}, {"완주", rt[1] + ""}, {"완주율", rt[0] == 0 ? "-" : (rt[1] * 100 / rt[0]) + "%"}, {"최고 점수", rt[2] + ""}};
        for (String[] x : st) {
            Table b = new Table(); b.setBackground(theme.paper.slip());
            b.add(Ui.label(theme, x[1], "default", null)).row(); b.add(Ui.label(theme, x[0], "dim", null));
            tot.add(b).minWidth(0);
        }
        body.add(tot).width(w).padTop(8).row();
        if (profile.games > rt[0]) body.add(Ui.wrap(theme, "단판 대전 등 다른 판까지 모두 " + profile.games + "판 " + profile.wins + "승", "small", Theme.TEXT_DIM)).width(w).left().padTop(4).row();
        if (!profile.cycles.isEmpty()) { StringBuilder t = new StringBuilder(); for (int n = 1; n <= cat.cycles; n++) { int[] c = profile.cycle(n); t.append(n > 1 ? " · " : "").append(n).append("회차 ").append(c[0]).append("판 ").append(c[1]).append("번 완주"); } body.add(Ui.wrap(theme, t.toString(), "small", Theme.TEXT_DIM)).width(w).left().padTop(4).row(); }
        playLogSection(body, w);

        body.add(Ui.section(theme, "수호자별 (모든 판)")).left().padTop(14).row();
        for (Setup.Catalog.Item it : cat.spirits) {
            int[] a = profile.spirit.get(it.id);
            int idx = cat.spirits.indexOf(it);
            Table r = new Table(); r.setBackground(theme.paper.slip()); r.pad(6);
            r.add(Ui.label(theme, it.name, "default", Theme.spiritColor(idx))).left().expandX();
            r.add(Ui.label(theme, a == null ? "아직 없음" : a[0] + "판 " + a[1] + "승", "small", null)).right();
            body.add(r).width(w).padTop(7).row();
        }

        body.add(Ui.section(theme, "업적 " + profile.achievedShown() + " / " + profile.achievements().size())).left().padTop(14).row();
        for (String[] a : profile.achievements()) {
            boolean got = profile.achieved.contains(a[0]);
            Table r = new Table(); r.setBackground(got ? theme.paper.note() : theme.paper.slip()); r.pad(6);
            r.add(Ui.label(theme, got ? "★" : "☆", "default", got ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).padRight(8).top();
            Table t = new Table();
            t.add(Ui.label(theme, a[1], "default", got ? Theme.TEXT : Theme.TEXT_DIM)).left().row();
            t.add(Ui.wrap(theme, a[2], "dim", null)).width(w - 60).left();
            r.add(t).growX().left();
            body.add(r).width(w).padTop(7).row();
        }

        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false); theme.paper.ink(body);
        sc.setFadeScrollBars(false);
        add(sc).grow().pad(12, 10, 14, 10).row();
        Table bottom = new Table();
        bottom.setBackground(theme.paper.cover()); bottom.pad(Paper.FRAME + 4, 12, 6, 12);
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(66).pad(4);
        bottom.add().expandX();
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    // ---------------------------------------------------------------- 불러오기 (설정 > 저장 으로 만든 슬롯)
    void showLoad() { showLoad(-1); }
    /** armedDelete: 지우기 확인 중인 슬롯 (-1 없음) */
    private void showLoad(final int armedDelete) {
        clear();
        Table body = new Table();
        page(body);
        float w = PAGE;
        body.add(Ui.label(theme, "불러오기", "big", null)).left().row();
        body.add(Ui.wrap(theme, "게임 중에 설정 > 저장으로 남긴 판", "dim", null)).width(w).left().padTop(4).row();
        for (int i = 0; i < SaveStore.SLOTS; i++) {
            final int idx = i;
            SaveStore.Saved sv = listener.slot(i);
            Table r = new Table(); r.setBackground(theme.paper.slip()); r.pad(8);
            Table t = new Table(); t.left();
            t.add(Ui.label(theme, "저장 " + (i + 1), "default", Theme.HIGHLIGHT)).left().row();
            t.add(Ui.wrap(theme, sv == null ? "빈 칸" : sv.info + (sv.time.isEmpty() ? "" : "\n" + sv.time + " 저장"), "small", sv == null ? Theme.TEXT_DIM : null)).width(w - 190).left();
            r.add(t).growX().left();
            if (sv != null) {
                r.add(Ui.button(theme, "불러오기", "recommended", new Runnable() { public void run() { listener.load(idx); } })).width(96).height(48).padLeft(6);
                r.add(Ui.button(theme, armedDelete == idx ? "정말?" : "지우기", "skip", new Runnable() { public void run() {
                    if (armedDelete == idx) { listener.deleteSlot(idx); showLoad(-1); } else showLoad(idx);
                } })).width(70).height(48).padLeft(4);
            }
            body.add(r).width(w).padTop(6).row();
        }
        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false); theme.paper.ink(body);
        add(sc).grow().pad(12, 10, 14, 10).row();
        Table bottom = new Table();
        bottom.setBackground(theme.paper.cover()); bottom.pad(Paper.FRAME + 4, 12, 6, 12);
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(66).pad(4);
        bottom.add().expandX();
        add(bottom).growX();
        setVisible(true);
        toFront();
    }

    // ---------------------------------------------------------------- 캠페인 (지역 지도)
    private String campSpirit, campSel, campKeepSel; private int campDiff = 1; private boolean campKeepPick, keepCampScroll; private ScrollPane campScroll;

    /** 고르기 한 줄 (제목 + 설명, 누르면 run) */
    private Table choiceRow(String title, String text, final Runnable run, float w) {
        Table r = new Table(); r.setBackground(theme.box(Theme.PANEL, Theme.LINE, 10)); r.pad(8); r.left();
        r.add(Ui.label(theme, title, "default", Theme.HIGHLIGHT)).left().row();
        r.add(Ui.wrap(theme, text, "small", null)).width(w - 16).left().padTop(2);
        r.setTouchable(Touchable.enabled);
        r.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { run.run(); }
        });
        return r;
    }

    /** 캠페인 화면. story: 방금 되찾은 지역의 장면 글 (없으면 빈 문자열) */
    void showCampaign(final String story) {
        clear();
        float scrollY = keepCampScroll && campScroll != null ? campScroll.getScrollY() : 0; keepCampScroll = false;
        Table detail = null;
        final Campaign c = CampaignStore.load(new GdxData());
        Table body = new Table();
        body.top().left().pad(12);
        float w = Ui.VW - 24;
        Table top = new Table();
        top.add(Ui.label(theme, c.name, "big", Theme.HIGHLIGHT)).expandX().left();
        if (c.spiritId != null && !c.isOver()) top.add(Ui.button(theme, "캠페인 포기", "skip", new Runnable() { public void run() { listener.giveUpCampaign(); } })).width(140).height(46);
        body.add(top).width(w).row();
        Table bottom = new Table();
        bottom.setBackground(theme.tint(Theme.PANEL));
        bottom.add(Ui.button(theme, "뒤로", new Runnable() { public void run() { showMenu(resumeInfo); } })).width(140).height(52).pad(6);
        bottom.add().expandX();

        if (c.spiritId == null) {
            // ---- 새 캠페인: 수호자 1명 + 난이도
            if (!c.prologue.isEmpty()) body.add(Ui.wrap(theme, c.prologue.replace("|", "\n"), "default", NoticePopup.SCENE)).width(w).left().padTop(6).row();
            body.add(Ui.wrap(theme, "지역 6곳을 한 판씩 되찾아요. 계절 " + c.seasonsMax + "번 안에 모두 되찾으면 승리. 지면 그 지역과 이웃 지역의 침식 수위가 올라요.", "dim", null)).width(w).left().padTop(4).row();
            body.add(Ui.section(theme, "수호자 (1명, 끝까지 함께)")).left().padTop(12).row();
            if (campSpirit == null && !cat.spirits.isEmpty()) campSpirit = cat.spirits.get(0).id;
            for (final Setup.Catalog.Item it : cat.spirits) {
                int idx = cat.spirits.indexOf(it);
                boolean on = it.id.equals(campSpirit);
                Table card = new Table();
                card.setBackground(theme.box(on ? Ui.dark(Theme.spiritColor(idx), 0.28f) : Theme.PANEL, Theme.LINE, 10));
                card.pad(6);
                Table t = new Table();
                t.add(Ui.label(theme, it.name, "default", Theme.spiritColor(idx))).left().row();
                t.add(Ui.wrap(theme, it.desc, "small", Theme.TEXT_DIM)).width(w - 24).left();
                card.add(t).growX().left();
                card.setTouchable(Touchable.enabled);
                card.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) { campSpirit = it.id; showCampaign(story); }
                });
                body.add(card).width(w).padTop(4).row();
            }
            body.add(Ui.section(theme, "난이도")).left().padTop(12).row();
            Table diffs = new Table();
            if (!profile.difficultyUnlocked(campDiff)) campDiff = 1;
            for (int i = 0; i < cat.difficulties.size(); i++) {
                final int d = i;
                boolean open = profile.difficultyUnlocked(i);
                TextButton b = Ui.button(theme, cat.difficulties.get(i).name + (open ? "" : " (잠김)"), campDiff == i ? "recommended" : "choice", new Runnable() { public void run() { campDiff = d; showCampaign(story); } });
                b.setDisabled(!open);
                diffs.add(b).growX().uniformX().height(40).pad(2);
            }
            body.add(diffs).width(w).row();
            bottom.add(Ui.button(theme, "캠페인 시작", "primary", new Runnable() { public void run() {
                c.spiritId = campSpirit; c.difficulty = campDiff; CampaignStore.save(c); showCampaign(""); } })).width(200).height(52).pad(6);
        } else {
            // ---- 지역을 되찾은 직후: 장면 + 수호자 강화 고르기
            if (c.pendingReward != null) {
                Campaign.Region done = c.region(c.pendingReward);
                Table st = new Table(); st.setBackground(theme.box(Color.valueOf("2d2147"), Theme.LINE, 10)); st.pad(10);
                st.add(Ui.label(theme, done.name + " 되찾음!", "big", Theme.HIGHLIGHT)).left().row();
                st.add(Ui.wrap(theme, done.story.replace("|", "\n"), "default", null)).width(w - 20).left().padTop(6).row();
                if (!done.unlockNames.isEmpty()) st.add(Ui.wrap(theme, "새 카드가 능력 덱에 들어와요: " + String.join(", ", done.unlockNames), "small", Color.valueOf("b4f0c8"))).width(w - 20).left().padTop(6).row();
                if (!campKeepPick) {
                    body.add(st).width(w).padTop(8).row();
                    body.add(Ui.section(theme, nameOf(cat.spirits, c.spiritId) + " 강화: 하나 고르세요")).left().padTop(14).row();
                    for (final String id : c.rewardOptions()) {
                        boolean keep = Campaign.KEEP_CARD.equals(id);
                        String title = keep ? "카드 가져가기" : c.reward(id).name;
                        String text = keep ? c.keepNote() : c.reward(id).text + " (남은 캠페인 내내)";
                        body.add(choiceRow(title, text, new Runnable() { public void run() {
                            if (Campaign.KEEP_CARD.equals(id)) { campKeepPick = true; showCampaign(story); }
                            else { c.chooseReward(id, null); CampaignStore.save(c); showCampaign(""); }
                        } }, w)).width(w).padTop(6).row();
                    }
                } else {
                    body.add(Ui.section(theme, "가져갈 카드 1장")).left().padTop(14).row();
                    body.add(Ui.wrap(theme, c.keepNote(), "small", Theme.TEXT_DIM)).width(w).left().padTop(2).row();
                    // 고른 카드의 효과 전문. 스크롤과 상관없이 보이게 버튼 줄 위에 두고, 자리는 가장 긴 글에 맞춘다
                    Label full = Ui.wrap(theme, "카드를 누르면 효과를 자세히 볼 수 있어요", "small", Theme.TEXT_DIM); float fh = 0;
                    for (String card : c.pendingCards) {
                        Snapshot.CardView v = c.cardView(card); if (v == null) continue;
                        String t = v.name + ": " + v.text; for (String x : v.conds) t += "\n★ " + x;
                        Label l = Ui.wrap(theme, t, "small", null); l.setWidth(w); fh = Math.max(fh, l.getPrefHeight());
                        if (card.equals(campKeepSel)) full = l;
                    }
                    full.setAlignment(Align.topLeft);
                    detail = new Table(); detail.setBackground(theme.tint(Theme.PANEL)); detail.add(full).width(w).height(fh).pad(8, 12, 4, 12);
                    // 능력이 보이는 카드로 두 장씩. 누르면 고르기, 한 번 더 누르면 결정
                    Table grid = new Table(); int n = 0; float cw = (w - 8) / 2 - 10, ch = 330;
                    for (final String card : new ArrayList<>(c.pendingCards)) {
                        if (c.cardView(card) == null) continue; // 카드 id 가 바뀐 예전 저장
                        final boolean on = card.equals(campKeepSel);
                        CardView cv = new CardView(theme, c.cardView(card), cw, ch, on, false, on ? "확정" : null, Theme.PRIMARY);
                        cv.setTouchable(Touchable.enabled);
                        cv.addListener(new ClickListener() {
                            @Override public void clicked(InputEvent e, float x, float y) {
                                if (Ui.clickSound != null) Ui.clickSound.run();
                                if (!on) { campKeepSel = card; keepCampScroll = true; showCampaign(story); return; }
                                campKeepPick = false; campKeepSel = null; c.chooseReward(Campaign.KEEP_CARD, card); CampaignStore.save(c); showCampaign("");
                            }
                        });
                        grid.add(cv).size(cw, ch).pad(5);
                        if (++n % 2 == 0) grid.row();
                    }
                    body.add(grid).left().padTop(6).row();
                    bottom.add(Ui.button(theme, "다른 강화 보기", "choice", new Runnable() { public void run() { campKeepPick = false; campKeepSel = null; showCampaign(story); } })).width(170).height(52).pad(6);
                }
            } else {
            // ---- 진행 상황
            Table tot = new Table(); tot.defaults().growX().uniformX().pad(2);
            String[][] stat = {{"남은 계절", c.seasonsLeft + " / " + c.seasonsMax}, {"되찾은 지역", c.reclaimed.size() + " / " + c.regions.size()}, {"최고 침식 수위", String.valueOf(c.pressureLevel())}};
            for (String[] x : stat) {
                Table b = new Table(); b.setBackground(theme.box(Theme.PANEL, Theme.LINE, 10));
                b.add(Ui.label(theme, x[1], "default", null)).row(); b.add(Ui.label(theme, x[0], "dim", null));
                tot.add(b).minWidth(0);
            }
            body.add(tot).width(w).padTop(8).row();
            body.add(Ui.label(theme, nameOf(cat.spirits, c.spiritId) + " · " + nameOf(cat.difficulties, String.valueOf(c.difficulty)), "small", Theme.TEXT_DIM)).left().padTop(4).row();

            if (c.isOver()) {
                Table st = new Table(); st.setBackground(theme.box(c.isWon() ? Color.valueOf("2d2147") : Theme.PANEL, Theme.LINE, 10)); st.pad(8);
                st.add(Ui.label(theme, c.isWon() ? "캠페인 승리!" : "캠페인 실패", "big", c.isWon() ? Theme.HIGHLIGHT : Color.valueOf("ffb4a8"))).left().row();
                st.add(Ui.wrap(theme, (c.isWon() ? c.ending : c.failText).replace("|", "\n"), "default", null)).width(w - 16).left().padTop(4).row();
                st.add(Ui.label(theme, "점수 " + c.score() + " (남은 계절 x10 + 되찾은 지역 x5)", "small", Theme.TEXT_DIM)).left().padTop(4);
                body.add(st).width(w).padTop(8).row();
                bottom.add(Ui.button(theme, "새 캠페인", "primary", new Runnable() { public void run() { CampaignStore.delete(); showCampaign(""); } })).width(200).height(52).pad(6);
            }

            // 전체 지도 + 고른 지역
            List<Campaign.Region> open = c.available();
            if (campSel == null || c.region(campSel) == null) campSel = !open.isEmpty() ? open.get(0).id : c.regions.get(c.regions.size() - 1).id;
            body.add(new WorldMap(theme, c, campSel, new WorldMap.Listener() { public void select(Campaign.Region r) { campSel = r.id; showCampaign(story); } })).width(w).padTop(10).row();
            Table legend = new Table();
            legend.add(Ui.chip(theme, "도전 가능", WorldMap.OPEN, Color.BLACK)).padRight(4);
            legend.add(Ui.chip(theme, "되찾음", Theme.terrainColor("정원"), Color.BLACK)).padRight(4);
            legend.add(Ui.chip(theme, "잠김", WorldMap.LOCKED, Color.WHITE)).padRight(4);
            legend.add(Ui.chip(theme, "성벽", Theme.WALL, Color.WHITE)).padRight(6);
            legend.add(Ui.label(theme, "지역을 누르면 자세히", "dim", null));
            body.add(legend).left().padTop(4).row();

            final Campaign.Region sel = c.region(campSel);
            boolean done = c.reclaimed.contains(sel.id), can = open.contains(sel);
            Table rp = new Table(); rp.setBackground(theme.box(done ? Color.valueOf("1f3a2a") : Theme.PANEL, Theme.LINE, 10)); rp.pad(8); rp.left();
            rp.add(Ui.label(theme, sel.name + " · 땅 " + sel.lands.size() + "칸" + (done ? "  ★ 되찾음" : can ? "  도전 가능" : "  (잠김)"), "default", done ? Color.valueOf("b4f0c8") : can ? Theme.HIGHLIGHT : Theme.TEXT_DIM)).left().row();
            if (!sel.alice.isEmpty() && !done) rp.add(Ui.wrap(theme, sel.alice.replace("|", "\n"), "small", NoticePopup.SCENE)).width(w - 16).left().padTop(4).row();
            if (sel.ruleTexts.isEmpty()) rp.add(Ui.wrap(theme, "특별한 규칙 없음", "small", null)).width(w - 16).left().padTop(4).row();
            else for (String t : sel.ruleTexts) rp.add(Ui.wrap(theme, "· " + t, "small", Color.valueOf("ffb4a8"))).width(w - 16).left().padTop(2).row();
            if (!done) rp.add(Ui.wrap(theme, "되찾으면\n· 수호자 강화 1개" + (sel.unlockNames.isEmpty() ? "" : "\n· 새 카드: " + String.join(", ", sel.unlockNames)), "small", Theme.TEXT_DIM)).width(w - 16).left().padTop(4).row();
            List<String> press = done ? new ArrayList<String>() : c.pressureNotes(sel);
            if (!press.isEmpty()) {
                rp.add(Ui.label(theme, "침식 수위 " + c.pressureLevel(sel) + " (이 지역에 붙음)", "small", Color.valueOf("ffb4a8"))).left().padTop(6).row();
                for (String t : press) rp.add(Ui.wrap(theme, "· " + t, "small", Color.valueOf("ffb4a8"))).width(w - 16).left().padTop(2).row();
            }
            body.add(rp).width(w).padTop(6).row();

            List<String> gains = c.rewardNotes();
            if (!gains.isEmpty()) {
                body.add(Ui.section(theme, nameOf(cat.spirits, c.spiritId) + " 강화 (모든 판에 붙음)")).left().padTop(12).row();
                for (String t : gains) body.add(Ui.wrap(theme, "· " + t, "small", Color.valueOf("b4f0c8"))).width(w).left().row();
            }
            if (!c.isOver()) {
                body.add(Ui.wrap(theme, "되찾은 지역과 맞닿은 곳이 열려요. 현실은 성벽 쪽 땅(경계)으로 스며들어요. 다섯 곳을 모두 되찾으면 성벽이 무너지고 토끼굴이 열려요. 판마다 계절 1이 지나가요. 하던 판을 버려도 진 것으로 쳐요. 지면 그 지역과 이웃 지역의 침식 수위가 올라요(▲).", "dim", null)).width(w).left().padTop(10).row();
                if (can) bottom.add(Ui.button(theme, "도전", "primary", new Runnable() { public void run() { startRegion(c, sel); } })).width(130).height(52).pad(6);
            }
            }
        }

        ScrollPane sc = new ScrollPane(body, theme.skin);
        sc.setScrollingDisabled(true, false);
        sc.setFadeScrollBars(false);
        add(sc).grow().row();
        if (detail != null) add(detail).growX().row();
        add(bottom).growX();
        setVisible(true);
        toFront();
        validate(); sc.layout(); sc.setScrollY(scrollY); sc.updateVisualScroll();
        campScroll = sc;
    }

    /** 도전. 새 캠페인의 첫 판이면 배우며 할지 먼저 묻는다 */
    private void startRegion(Campaign c, Campaign.Region r) {
        final GameSpec g = campaignSpec(c, r);
        if (!r.id.equals(Setup.LESSON_REGION) || !c.reclaimed.isEmpty()) { listener.start(g); return; }
        Confirm.askLesson(getStage(), theme, new Runnable() { public void run() { listener.start(g); } },
                new Runnable() { public void run() { g.teach = true; g.difficulty = 0; listener.start(g); } });
    }

    /** 캠페인 지역 한 판의 설정. 통계용으로 난이도·적대 세력 등도 채워 둔다 */
    private GameSpec campaignSpec(Campaign c, Campaign.Region r) {
        GameSpec g = new GameSpec();
        g.campaignRegion = r.id;
        g.difficulty = c.difficulty;
        g.advId = r.advId; g.advLevel = Math.max(1, r.advLevel); g.scenId = r.scenId;
        g.pressure = c.pressureLevel(r); // 업적 판정용. 규칙은 캠페인 저장의 침식 수위로 붙음
        g.spiritIds.add(c.spiritId);
        return g;
    }

    private static String nameOf(List<Setup.Catalog.Item> items, String id) {
        for (Setup.Catalog.Item it : items) if (it.id.equals(id)) return it.name;
        return id == null ? "" : id;
    }

    /** 자동 시연용 기본 설정 */
    GameSpec defaultSpec() { return GameSpec.read(spec.write()); }
}
