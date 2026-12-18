package island.web;

import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplicationConfiguration;

import island.gdx.IslandApp;
import org.teavm.jso.JSBody;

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
        // 로그 복사: libGDX 클립보드 내용을 먼저 맞춘 뒤(복사 이벤트가 그 내용을 씀) 브라우저 복사 실행
        IslandApp.copier = t -> { try { com.badlogic.gdx.Gdx.app.getClipboard().setContents(t); } catch (Throwable e) { } return copyText(t); };
        new WebApplication(new IslandApp(), config);
    }

    /** 숨은 글상자로 복사(execCommand) 시도, 안 되면 navigator.clipboard 로 */
    @JSBody(params = {"t"}, script =
            "var ok = false;"
          + "try { var a = document.createElement('textarea'); a.value = t; a.setAttribute('readonly', '');"
          + "  a.style.position = 'fixed'; a.style.top = '0'; a.style.left = '0'; a.style.opacity = '0';"
          + "  document.body.appendChild(a); a.focus(); a.select(); a.setSelectionRange(0, t.length);"
          + "  ok = document.execCommand('copy'); document.body.removeChild(a); } catch (e) { }"
          + "if (!ok) { try { if (navigator.clipboard && navigator.clipboard.writeText) { navigator.clipboard.writeText(t); ok = true; } } catch (e) { } }"
          + "try { var c = document.querySelector('canvas'); if (c) c.focus(); } catch (e) { }"
          + "return ok;")
    private static native boolean copyText(String t);
}
