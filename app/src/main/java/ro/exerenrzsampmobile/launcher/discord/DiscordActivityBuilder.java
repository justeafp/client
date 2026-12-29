/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.launcher.discord;

import ro.exerenrzsampmobile.launcher.utils.DiscordPresenceFormatter;

/**
 * Menyusun DiscordActivity dari PresenceSnapshot sesuai konfigurasi pengguna.
 * Semua teks dibersihkan di sini; tidak ada IP, port, nickname, atau password.
 */
public final class DiscordActivityBuilder {
    public static final String ASSET_LOGO = "exsamp_logo";
    public static final String ASSET_PLAY = "samp_play";
    public static final String ASSET_LAUNCHER = "samp_launcher";
    public static final String BUTTON_DISCORD = "Gabung Discord";
    public static final String BUTTON_WEBSITE = "Website";
    public static final String APP_DISPLAY_NAME = "ExSAMP";

    private DiscordActivityBuilder() {
    }

    public static DiscordActivity build(PresenceSnapshot snapshot, boolean showButtons, boolean showParty,
                                        int statusDisplayType, String discordUrl, String websiteUrl) {
        DiscordActivity activity = new DiscordActivity();
        if (snapshot == null) {
            return activity;
        }

        activity.startTimestamp = DiscordPresenceFormatter.clampStartTimestamp(snapshot.startedAtEpochSeconds());
        activity.largeImage = ASSET_LOGO;
        activity.largeText = APP_DISPLAY_NAME;
        activity.statusDisplayType = normalizeStatusDisplay(statusDisplayType);

        switch (snapshot.mode()) {
            case LAUNCHER:
                activity.details = DiscordPresenceFormatter.MODE_LAUNCHER;
                activity.state = DiscordPresenceFormatter.buildLauncherState(snapshot.version());
                activity.smallImage = ASSET_LAUNCHER;
                activity.smallText = APP_DISPLAY_NAME;
                break;
            case CONNECTING:
                activity.details = DiscordPresenceFormatter.buildDetails(snapshot.serverName());
                activity.state = DiscordPresenceFormatter.buildConnectingState(snapshot.version());
                activity.smallImage = ASSET_PLAY;
                activity.smallText = DiscordPresenceFormatter.MODE_CONNECTING;
                break;
            case PLAYING:
            default:
                activity.details = DiscordPresenceFormatter.buildDetails(snapshot.serverName());
                activity.state = DiscordPresenceFormatter.buildPlayingState(snapshot.version());
                activity.smallImage = ASSET_PLAY;
                activity.smallText = DiscordPresenceFormatter.MODE_PLAYING;
                if (showParty && snapshot.maxPlayers() > 0 && snapshot.players() > 0
                        && snapshot.players() <= snapshot.maxPlayers()) {
                    activity.partyId = "exsamp-" + snapshot.startedAtEpochSeconds();
                    activity.partyCurrentSize = snapshot.players();
                    activity.partyMaxSize = snapshot.maxPlayers();
                }
                break;
        }

        if (showButtons) {
            addButtons(activity, discordUrl, websiteUrl);
        }
        return activity;
    }

    private static void addButtons(DiscordActivity activity, String discordUrl, String websiteUrl) {
        String url1 = DiscordPresenceFormatter.sanitizeUrl(discordUrl);
        if (!url1.isEmpty()) {
            activity.button1Label = DiscordPresenceFormatter.sanitizeButtonLabel(BUTTON_DISCORD);
            activity.button1Url = url1;
        }
        String url2 = DiscordPresenceFormatter.sanitizeUrl(websiteUrl);
        if (!url2.isEmpty()) {
            if (activity.button1Label.isEmpty()) {
                activity.button1Label = DiscordPresenceFormatter.sanitizeButtonLabel(BUTTON_WEBSITE);
                activity.button1Url = url2;
            } else {
                activity.button2Label = DiscordPresenceFormatter.sanitizeButtonLabel(BUTTON_WEBSITE);
                activity.button2Url = url2;
            }
        }
    }

    public static int normalizeStatusDisplay(int value) {
        if (value == DiscordActivity.STATUS_DISPLAY_STATE || value == DiscordActivity.STATUS_DISPLAY_DETAILS) {
            return value;
        }
        return DiscordActivity.STATUS_DISPLAY_NAME;
    }
}
