package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WhatsNewTest {

    @Test
    public void showsWhenNeverShown() {
        assertTrue(WhatsNew.shouldShow(null, "1.0.7-pre"));
    }

    @Test
    public void showsWhenVersionChanged() {
        assertTrue(WhatsNew.shouldShow("1.0.6-pre", "1.0.7-pre"));
    }

    @Test
    public void hidesWhenSameVersion() {
        assertFalse(WhatsNew.shouldShow("1.0.7-pre", "1.0.7-pre"));
    }

    @Test
    public void hidesWhenCurrentEmpty() {
        assertFalse(WhatsNew.shouldShow("1.0.7-pre", ""));
        assertFalse(WhatsNew.shouldShow("1.0.7-pre", null));
    }
}
