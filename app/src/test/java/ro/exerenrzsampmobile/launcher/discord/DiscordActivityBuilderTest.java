package ro.exerenrzsampmobile.launcher.discord;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class DiscordActivityBuilderTest {

    @Test
    public void playingBuildsDetailsStateAndParty() {
        PresenceSnapshot snapshot = PresenceSnapshot.playing("Indo RP", "0.3.7", 42, 200, 1700000000L);
        DiscordActivity activity = DiscordActivityBuilder.build(
                snapshot, true, true, DiscordActivity.STATUS_DISPLAY_NAME,
                "https://discord.gg/test", "https://github.com/rensth");

        assertEquals("Indo RP", activity.details);
        assertEquals("Bermain \u00b7 0.3.7", activity.state);
        assertEquals(1700000000L, activity.startTimestamp);
        assertEquals(DiscordActivityBuilder.ASSET_LOGO, activity.largeImage);
        assertTrue(activity.hasParty());
        assertEquals(42, activity.partyCurrentSize);
        assertEquals(200, activity.partyMaxSize);
        assertTrue(activity.hasButton(0));
        assertTrue(activity.hasButton(1));
        assertEquals(DiscordActivity.STATUS_DISPLAY_NAME, activity.statusDisplayType);
    }

    @Test
    public void partyDisabledWhenNotPlayingOrShowPartyFalse() {
        PresenceSnapshot connecting = PresenceSnapshot.connecting("Indo RP", "0.3.7", 1700000000L);
        DiscordActivity activity = DiscordActivityBuilder.build(
                connecting, false, true, DiscordActivity.STATUS_DISPLAY_STATE, "", "");
        assertFalse(activity.hasParty());
        assertFalse(activity.hasButton(0));
        assertFalse(activity.hasButton(1));
        assertEquals("Menghubungkan \u00b7 0.3.7", activity.state);
        assertEquals(DiscordActivity.STATUS_DISPLAY_STATE, activity.statusDisplayType);
    }

    @Test
    public void invalidButtonUrlIsDropped() {
        PresenceSnapshot snapshot = PresenceSnapshot.playing("Server", "0.3.7", 10, 100, 100L);
        DiscordActivity activity = DiscordActivityBuilder.build(
                snapshot, true, false, 99, "javascript:alert(1)", "ftp://example.com");
        assertFalse(activity.hasButton(0));
        assertFalse(activity.hasButton(1));
        assertEquals(DiscordActivity.STATUS_DISPLAY_NAME, activity.statusDisplayType);
    }

    @Test
    public void jsonIsValidAndEscapesSpecialCharacters() throws Exception {
        PresenceSnapshot snapshot = PresenceSnapshot.playing("Server \"A\"\nBaris", "0.3.7", 5, 10, 123L);
        DiscordActivity activity = DiscordActivityBuilder.build(
                snapshot, true, true, DiscordActivity.STATUS_DISPLAY_DETAILS,
                "https://discord.gg/test", "");
        JSONObject json = new JSONObject(activity.toJson());
        assertEquals("Server \"A\" Baris", json.getString("details"));
        assertEquals(123L, json.getLong("startTimestamp"));
        assertEquals("Gabung Discord", json.getString("button1Label"));
    }

    @Test
    public void applicationIdValidation() {
        assertTrue(DiscordRpcConfig.isValidApplicationId("1530414104823599167"));
        assertFalse(DiscordRpcConfig.isValidApplicationId("123"));
        assertFalse(DiscordRpcConfig.isValidApplicationId("abcdefghijklmnopq"));
        assertFalse(DiscordRpcConfig.isValidApplicationId(""));
        assertFalse(DiscordRpcConfig.isValidApplicationId(null));
        assertEquals(0L, DiscordRpcConfig.parseApplicationId("00000000000000000"));
    }
}
