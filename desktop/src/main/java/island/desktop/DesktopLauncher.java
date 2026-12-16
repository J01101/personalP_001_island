package island.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

import island.gdx.IslandApp;

/** PC 실행기. 작업 폴더는 assets 여야 한다 (gradlew desktop:run 이 알아서 맞춤). */
public class DesktopLauncher {
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("섬의 수호령 (시각 프로토타입)");
        // 기준 기기: 갤럭시 S21 (1080x2400, 9:20). 창은 같은 비율로, 모니터 높이에 맞춰 줄인다.
        int h = 960;
        try {
            int screenH = Lwjgl3ApplicationConfiguration.getDisplayMode().height;
            h = Math.min(1200, screenH - 120);           // 작업 표시줄·제목 표시줄 자리
        } catch (Throwable ignored) { }
        h = Math.max(640, h);
        config.setWindowedMode(Math.round(h * 9f / 20f), h);
        config.setWindowSizeLimits(288, 640, -1, -1);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.setBackBufferConfig(8, 8, 8, 8, 16, 0, 4);
        IslandApp app = new IslandApp();
        for (String a : args) {
            if (a.startsWith("--size=")) { String[] p = a.substring(7).split("x"); config.setWindowedMode(Integer.parseInt(p[0]), Integer.parseInt(p[1])); }
            if (a.startsWith("--seed=")) app.seed = Long.parseLong(a.substring(7));
            if (a.startsWith("--delay=")) app.autoDelay = Float.parseFloat(a.substring(8));
            if (a.startsWith("--spec=")) app.autoSpec = a.substring(7);
            if (a.startsWith("--auto")) { app.startAuto = true; if (a.startsWith("--auto=")) app.autoDelay = Float.parseFloat(a.substring(7)); }
        }
        new Lwjgl3Application(app, config);
    }
}
