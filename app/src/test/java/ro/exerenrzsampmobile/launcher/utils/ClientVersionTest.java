package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ClientVersionTest {

    @Test
    public void constantsAreOrdered() {
        assertEquals(0, ClientVersion.R5);
        assertEquals(1, ClientVersion.R4);
        assertEquals(2, ClientVersion.DL);
    }

    @Test
    public void clampHandlesOutOfRange() {
        assertEquals(ClientVersion.R5, ClientVersion.clamp(-1));
        assertEquals(ClientVersion.R5, ClientVersion.clamp(99));
    }

    @Test
    public void clampPassesValidValues() {
        assertEquals(ClientVersion.R5, ClientVersion.clamp(ClientVersion.R5));
        assertEquals(ClientVersion.R4, ClientVersion.clamp(ClientVersion.R4));
        assertEquals(ClientVersion.DL, ClientVersion.clamp(ClientVersion.DL));
    }
}
