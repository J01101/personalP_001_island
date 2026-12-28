package island.web;

import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplicationConfiguration;

import island.gdx.IslandApp;
import island.gdx.LogUpload;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/** 웹(브라우저) 실행기. 폰 브라우저에서 열면 화면 전체를 쓴다. */
public class WebLauncher {
    public static void main(String[] args) {
        // 웹에서는 시간대를 몰라 세계 표준시로 찍힌다: 기록과 저장 시각이 폰 시계와 같게 브라우저의 시간대를 쓴다
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zoneName()));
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
        IslandApp.logNet = new LogUpload.Net() {
            @Override public void askToken(LogUpload.Reply r) { tokenBox(r::done); }
            @Override public void put(String repo, String path, String token, String message, String text, LogUpload.Reply r) { putFile(repo, path, token, message, text, r::done); }
            @Override public String build() { return buildStamp(); }
        };
        IslandApp.fullscreen = new IslandApp.Fullscreen() {
            @Override public boolean available() { return canFullscreen(); }
            @Override public boolean on() { return isFullscreen(); }
            @Override public void toggle() { toggleFullscreen(); }
        };
        new WebApplication(new IslandApp(), config);
    }

    /** 전체화면 API 가 있고(아이폰 브라우저는 없음), 홈 화면 아이콘으로 열어 이미 전체화면인 경우가 아닐 때 */
    @JSBody(script =
            "var d = document;"
          + "if (!d.fullscreenEnabled || !d.documentElement.requestFullscreen) return false;"
          + "return !!d.fullscreenElement || !window.matchMedia('(display-mode: fullscreen)').matches;")
    private static native boolean canFullscreen();

    @JSBody(script = "return !!document.fullscreenElement;")
    private static native boolean isFullscreen();

    /** 누르기 이벤트 안에서 불러야 브라우저가 허락한다 (libGDX 는 touchend 안에서 바로 clicked 를 부름) */
    @JSBody(script =
            "try {"
          + "  var p = document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen({ navigationUI: 'hide' });"
          + "  if (p && p.catch) p.catch(function (e) { console.log('fullscreen: ' + e); });"
          + "} catch (e) { console.log('fullscreen: ' + e); }")
    private static native void toggleFullscreen();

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

    /** 이 브라우저의 시간대를 자바가 읽는 이름으로 (한국은 GMT+09:00) */
    @JSBody(script =
            "var mins = -new Date().getTimezoneOffset(), size = Math.abs(mins);"
          + "var pad = function (num) { return (num < 10 ? '0' : '') + num; };"
          + "return 'GMT' + (mins < 0 ? '-' : '+') + pad(Math.floor(size / 60)) + ':' + pad(size % 60);")
    private static native String zoneName();

    @JSFunctor
    interface TextBack extends JSObject { void call(String s); }

    @JSBody(script = "var b = document.getElementById('build'); return b ? b.textContent : '';")
    private static native String buildStamp();

    // 아래 두 글의 변수는 두 글자 이상으로: TeaVM 이 매개변수를 한 글자(b, c, ...)로 바꾸면서 한 글자 변수와 겹친다

    /** 토큰을 붙여 넣는 창. 게임 화면이 누르기와 글쇠를 가로채지 않게 이 창 안에서 멈춘다. 취소하면 빈 글 */
    @JSBody(params = {"back"}, script =
            "var old = document.getElementById('tokenBox'); if (old) old.remove();"
          + "var box = document.createElement('div'); box.id = 'tokenBox';"
          + "box.style.cssText = 'position:fixed;inset:0;z-index:10;background:rgba(8,5,16,.85);display:flex;align-items:center;justify-content:center;touch-action:auto;font:16px sans-serif;color:#eee';"
          + "['touchstart','touchmove','touchend','touchcancel','mousedown','mouseup','mousemove','click','pointerdown','pointerup','pointermove','wheel','keydown','keyup','keypress','contextmenu'].forEach(function (type) { box.addEventListener(type, function (ev) { ev.stopPropagation(); }); });"
          + "var form = document.createElement('form'); form.autocomplete = 'off'; form.style.cssText = 'width:min(320px,86vw);background:#1c1430;border:1px solid #8a7444;border-radius:10px;padding:16px;box-sizing:border-box';"
          + "var hint = document.createElement('div'); hint.textContent = '기록 저장소에만 쓸 수 있는 GitHub 토큰을 붙여 넣으세요. 이 브라우저에만 저장돼요.'; hint.style.marginBottom = '10px';"
          + "var field = document.createElement('input'); field.type = 'password'; field.autocomplete = 'off'; field.style.cssText = 'width:100%;box-sizing:border-box;font-size:16px;padding:10px;-webkit-user-select:text;user-select:text;touch-action:auto';"
          + "var row = document.createElement('div'); row.style.cssText = 'display:flex;gap:8px;margin-top:12px';"
          + "function button(label, type) { var el = document.createElement('button'); el.type = type; el.textContent = label; el.style.cssText = 'flex:1;height:44px;font-size:16px;border-radius:8px;border:1px solid #8a7444;background:#2d2148;color:#eee'; row.appendChild(el); return el; }"
          + "function end(value) { box.remove(); var cv = document.querySelector('canvas'); if (cv) cv.focus(); back(value); }"
          + "button('취소', 'button').onclick = function () { end(''); }; button('저장', 'submit');"
          + "form.onsubmit = function (ev) { ev.preventDefault(); end(field.value.trim()); };"
          + "form.appendChild(hint); form.appendChild(field); form.appendChild(row); box.appendChild(form); document.body.appendChild(box); field.focus();")
    private static native void tokenBox(TextBack back);

    /** 파일 하나 만들기 (GitHub contents API). 답: "201" 같은 상태 번호, 연결되지 않으면 "0" */
    @JSBody(params = {"repo", "path", "token", "message", "text", "back"}, script =
            "var bytes = new TextEncoder().encode(text), bin = ''; for (var at = 0; at < bytes.length; at += 8192) bin += String.fromCharCode.apply(null, bytes.subarray(at, at + 8192));"
          + "var stop = new AbortController(), timer = setTimeout(function () { stop.abort(); }, 20000);"
          + "fetch('https://api.github.com/repos/' + repo + '/contents/' + path.split('/').map(encodeURIComponent).join('/'), { method: 'PUT', signal: stop.signal, cache: 'no-store', referrerPolicy: 'no-referrer',"
          + "  headers: { 'Authorization': 'Bearer ' + token, 'Accept': 'application/vnd.github+json', 'X-GitHub-Api-Version': '2022-11-28' }, body: JSON.stringify({ message: message, content: btoa(bin) }) })"
          + ".then(function (res) { clearTimeout(timer); back(String(res.status)); }, function () { clearTimeout(timer); back('0'); });")
    private static native void putFile(String repo, String path, String token, String message, String text, TextBack back);
}
