package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ClientVersionTest {

    @Test
    public void r5IsDefaultAndNotDl() {
        assertEquals("0.3.7", ClientVersion.versionString(ClientVersion.R5));
        assertEquals("0.3.7 (R5)", ClientVersion.label(ClientVersion.R5));
        assertFalse(ClientVersion.isDl(ClientVersion.R5));
    }

    @Test
    public void r4HasDifferentVersionString() {
        assertEquals("0.3.7-R4", ClientVersion.versionString(ClientVersion.R4));
        assertEquals("0.3.7-R4", ClientVersion.label(ClientVersion.R4));
        assertFalse(ClientVersion.isDl(ClientVersion.R4));
    }

    @Test
    public void dlIsDl() {
        assertEquals("0.3.DL-R1", ClientVersion.versionString(ClientVersion.DL));
        assertTrue(ClientVersion.isDl(ClientVersion.DL));
    }

    @Test
    public void clampHandlesOutOfRange() {
        assertEquals(ClientVersion.R5, ClientVersion.clamp(-1));
        assertEquals(ClientVersion.R5, ClientVersion.clamp(99));
    }

    @Test
    public void effectiveDlOverridesSelected() {
        assertEquals(ClientVersion.DL, ClientVersion.effective(ClientVersion.R5, true));
        assertEquals(ClientVersion.DL, ClientVersion.effective(ClientVersion.R4, true));
        assertEquals(ClientVersion.DL, ClientVersion.effective(ClientVersion.DL, true));
    }

    @Test
    public void effectiveWithoutDlKeepsSelected() {
        assertEquals(ClientVersion.R5, ClientVersion.effective(ClientVersion.R5, false));
        assertEquals(ClientVersion.R4, ClientVersion.effective(ClientVersion.R4, false));
    }

    @Test
    public void labelsCountIsThree() {
        assertEquals(3, ClientVersion.LABELS.length);
        assertEquals(3, ClientVersion.VERSION_STRINGS.length);
    }
}
