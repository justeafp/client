package ro.exerenrzsampmobile.game.ui.widgets;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CefOwnerTest {
    @Test
    public void ompcefPrefixesIdWithOmp() {
        assertEquals("omp.hud", CefOwner.OMPCEF.namespace("hud"));
        assertEquals("omp.12", CefOwner.OMPCEF.namespace("12"));
    }

    @Test
    public void faAndLocalKeepRawId() {
        assertEquals("hud", CefOwner.FA.namespace("hud"));
        assertEquals("main", CefOwner.LOCAL.namespace("main"));
    }

    @Test
    public void trimsAndHandlesNull() {
        assertEquals("omp.hud", CefOwner.OMPCEF.namespace("  hud  "));
        assertEquals("", CefOwner.FA.namespace(null));
    }

    @Test
    public void remoteBrowserIdValidation() {
        assertEquals(true, CefUrlPolicy.isSafeRemoteBrowserId("hud"));
        assertEquals(true, CefUrlPolicy.isSafeRemoteBrowserId("hud_main-2"));
        assertEquals(false, CefUrlPolicy.isSafeRemoteBrowserId("..hidden"));
        assertEquals(false, CefUrlPolicy.isSafeRemoteBrowserId("a..b"));
        assertEquals(false, CefUrlPolicy.isSafeRemoteBrowserId(".lead"));
        assertEquals(false, CefUrlPolicy.isSafeRemoteBrowserId("trail."));
        assertEquals(false, CefUrlPolicy.isSafeRemoteBrowserId("has space"));
        assertEquals(false, CefUrlPolicy.isSafeRemoteBrowserId(""));
        assertEquals(false, CefUrlPolicy.isSafeRemoteBrowserId(null));
    }

    @Test
    public void blockedSchemes() {
        assertEquals(true, CefUrlPolicy.isBlockedScheme("file:///etc/passwd"));
        assertEquals(true, CefUrlPolicy.isBlockedScheme("content://com.android.providers"));
        assertEquals(true, CefUrlPolicy.isBlockedScheme("javascript:alert(1)"));
        assertEquals(true, CefUrlPolicy.isBlockedScheme("data:text/html,x"));
        assertEquals(true, CefUrlPolicy.isBlockedScheme("blob:https://x"));
        assertEquals(false, CefUrlPolicy.isBlockedScheme("https://example.com"));
        assertEquals(false, CefUrlPolicy.isBlockedScheme("http://cef/hud.html"));
    }
}
