package island.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

import island.gdx.IslandApp;

/** PC 실행기. 작업 폴더는 assets 여야 한다 (gradlew desktop:run 이 알아서 맞춤). */
public class DesktopLauncher {
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Wake up Alice (시각 프로토타입)");
        // 기준 기기: 갤럭시 S21 (1080x2400, 9:20). 처음 창은 S21 의 화면 크기(논리 해상도 360x800 dp)와 같게.
        // 1920x1200 모니터에서 폰을 옆에 둔 것과 비슷한 크기. 창 모서리를 끌어 키울 수 있고, --size=WxH 로 바꿀 수 있다.
        config.setWindowedMode(360, 800);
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
