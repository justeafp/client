package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DiscordPresenceFormatterTest {

    @Test
    public void emptyServerNameReturnsDefault() {
        assertEquals(DiscordPresenceFormatter.UNKNOWN_SERVER, DiscordPresenceFormatter.buildDetails(""));
        assertEquals(DiscordPresenceFormatter.UNKNOWN_SERVER, DiscordPresenceFormatter.buildDetails(null));
        assertEquals(DiscordPresenceFormatter.UNKNOWN_SERVER, DiscordPresenceFormatter.buildDetails("   "));
    }

    @Test
    public void serverNamePreserved() {
        assertEquals("Indo RP", DiscordPresenceFormatter.buildDetails("Indo RP"));
    }

    @Test
    public void controlCharsReplacedWithSpace() {
        assertEquals("a b c", DiscordPresenceFormatter.buildDetails("a\nb\rc"));
    }

    @Test
    public void longNameTruncatedToMax() {
        String longName = "x".repeat(300);
        String result = DiscordPresenceFormatter.buildDetails(longName);
        assertEquals(DiscordPresenceFormatter.MAX_ACTIVITY_LENGTH, result.length());
    }

    @Test
    public void stateWhenConnectedWithVersion() {
        assertEquals("Bermain \u00b7 0.3.7", DiscordPresenceFormatter.buildState(true, "0.3.7"));
    }

    @Test
    public void stateWhenDisconnectedWithoutVersion() {
        assertEquals("Di launcher", DiscordPresenceFormatter.buildState(false, ""));
        assertEquals("Di launcher", DiscordPresenceFormatter.buildState(false, null));
    }

    @Test
    public void negativeTimestampClampedToZero() {
        assertEquals(0L, DiscordPresenceFormatter.clampStartTimestamp(-5L));
    }

    @Test
    public void validTimestampPreserved() {
        assertEquals(1234567890L, DiscordPresenceFormatter.clampStartTimestamp(1234567890L));
    }

    @Test
    public void noSensitiveDataInOutput() {
        String details = DiscordPresenceFormatter.buildDetails("My Server");
        String state = DiscordPresenceFormatter.buildState(true, "0.3.7");
        assertTrue(!details.contains("password"));
        assertTrue(!state.contains("192."));
        assertTrue(!state.contains("nick"));
    }
}
