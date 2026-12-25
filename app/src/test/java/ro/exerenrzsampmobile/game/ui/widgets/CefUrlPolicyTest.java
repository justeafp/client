package ro.exerenrzsampmobile.game.ui.widgets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CefUrlPolicyTest {
    @Test
    public void remoteUrlClassification() {
        assertTrue(CefUrlPolicy.isRemoteUrl("https://example.com/hud?token=abc"));
        assertTrue(CefUrlPolicy.isRemoteUrl("http://192.168.1.5:8080"));
        assertFalse(CefUrlPolicy.isRemoteUrl("http://cef/hud.html"));
        assertFalse(CefUrlPolicy.isRemoteUrl("file:///android_asset/cef/hud.html"));
        assertFalse(CefUrlPolicy.isRemoteUrl("javascript:alert(1)"));
        assertFalse(CefUrlPolicy.isRemoteUrl(null));
    }

    @Test
    public void browserIdValidation() {
        assertTrue(CefUrlPolicy.isSafeBrowserId("hud"));
        assertTrue(CefUrlPolicy.isSafeBrowserId("hud_main-2"));
        assertFalse(CefUrlPolicy.isSafeBrowserId(""));
        assertFalse(CefUrlPolicy.isSafeBrowserId("bad id"));
        assertFalse(CefUrlPolicy.isSafeBrowserId("../hud"));
        assertFalse(CefUrlPolicy.isSafeBrowserId("0123456789012345678901234567890123"));
        assertFalse(CefUrlPolicy.isSafeBrowserId(null));
    }

    @Test
    public void cefAssetUrlResolution() {
        assertEquals(
                "file:///android_asset/cef/hud.html",
                CefUrlPolicy.resolveAssetUrl("http://cef/hud.html", new String[0])
        );
        assertEquals(
                "file:///android_asset/cef/hud.html",
                CefUrlPolicy.resolveAssetUrl("cef/hud.html", new String[0])
        );
        assertEquals(
                "file:///android_asset/cef/hud.html",
                CefUrlPolicy.resolveAssetUrl("HUD.HTML", new String[]{"hud.html", "base.html"})
        );
        assertNull(CefUrlPolicy.resolveAssetUrl("missing.html", new String[]{"hud.html"}));
        assertNull(CefUrlPolicy.resolveAssetUrl("http://cef/../secret.txt", new String[0]));
        assertNull(CefUrlPolicy.resolveAssetUrl("cef/../secret.txt", new String[0]));
        assertNull(CefUrlPolicy.resolveAssetUrl("/etc/passwd", new String[0]));
        assertNull(CefUrlPolicy.resolveAssetUrl("file:///android_asset/cef/hud.html", new String[0]));
        assertNull(CefUrlPolicy.resolveAssetUrl("", new String[0]));
    }

    @Test
    public void logSanitizationRemovesSecrets() {
        assertEquals(
                "https://example.com/path",
                CefUrlPolicy.safeUrlForLog("https://user:pass@example.com/path?token=abc#frag")
        );
        assertEquals(
                "http://server/login",
                CefUrlPolicy.safeUrlForLog("http://server/login?password=rahasia")
        );
        assertEquals("null", CefUrlPolicy.safeUrlForLog(null));
    }

    @Test
    public void longUrlIsTruncatedForLog() {
        StringBuilder builder = new StringBuilder("https://example.com/");
        for (int i = 0; i < 200; i++) builder.append('a');
        String sanitized = CefUrlPolicy.safeUrlForLog(builder.toString());
        assertEquals(163, sanitized.length());
        assertTrue(sanitized.endsWith("..."));
    }
}
