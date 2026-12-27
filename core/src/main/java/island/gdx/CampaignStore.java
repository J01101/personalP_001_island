package island.gdx;

import island.engine.Campaign;
import island.engine.DataSource;

/** 캠페인 진행 저장 (판 하나가 끝날 때마다). 판 도중 상태는 SaveStore 가 따로 맡는다. */
final class CampaignStore {
    private CampaignStore() { }
    static final String NAME = "island-campaign.txt";

    static boolean exists() { return LocalStore.exists(NAME); }
    /** 저장된 캠페인 (없으면 새 캠페인, 아직 수호자 없음) */
    static Campaign load(DataSource ds) { return Campaign.load(ds, LocalStore.read(NAME)); }
    /** 저장된 캠페인 글 그대로 (없으면 null) */
    static String text() { return LocalStore.read(NAME); }
    static void save(Campaign c) { write(c.save()); }
    static void write(String text) { LocalStore.write(NAME, text); }
    static void delete() { LocalStore.delete(NAME); }
}
