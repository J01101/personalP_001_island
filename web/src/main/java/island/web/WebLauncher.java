package island.web;

import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplicationConfiguration;

import island.gdx.IslandApp;

/** 웹(브라우저) 실행기. 폰 브라우저에서 열면 화면 전체를 쓴다. */
public class WebLauncher {
    public static void main(String[] args) {
        WebApplicationConfiguration config = new WebApplicationConfiguration();
        config.width = 0;   // 0 = 브라우저 창 전체
        config.height = 0;
        config.usePhysicalPixels = true; // 폰 고해상도 화면에서 글자가 흐려지지 않게
        config.antialiasing = true;
        config.storagePrefix = "island_";
        // 글꼴(FreeType)용 스크립트를 게임 시작 전에 미리 불러온다
        config.preloadListener = assetLoader -> assetLoader.loadScript("freetype.js");
        new WebApplication(new IslandApp(), config);
    }
}
