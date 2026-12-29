/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.launcher.discord;

import android.content.SharedPreferences;

/**
 * Konfigurasi Discord RPC yang disimpan di SharedPreferences "samp_settings".
 * Default: MATI. Application ID memakai BuildConfig.DISCORD_APP_ID bila
 * pengguna belum mengisi nilai sendiri.
 */
public final class DiscordRpcConfig {
    public static final String KEY_ENABLED = "discord_rpc";
    public static final String KEY_APP_ID = "discord_rpc_app_id";
    public static final String KEY_SHOW_BUTTONS = "discord_rpc_buttons";
    public static final String KEY_SHOW_PARTY = "discord_rpc_party";
    public static final String KEY_STATUS_DISPLAY = "discord_rpc_status_display";
    public static final String KEY_LINK_TOKEN = "discord_link_token";
    public static final String KEY_LINK_USER_ID = "discord_link_user_id";
    public static final String KEY_LINK_USERNAME = "discord_link_username";
    public static final String KEY_LINK_LINKED_AT = "discord_link_linked_at";

    public static final int MIN_APP_ID_LENGTH = 17;
    public static final int MAX_APP_ID_LENGTH = 20;

    public final boolean enabled;
    public final long applicationId;
    public final boolean showButtons;
    public final boolean showParty;
    public final int statusDisplay;

    public DiscordRpcConfig(boolean enabled, long applicationId, boolean showButtons,
                            boolean showParty, int statusDisplay) {
        this.enabled = enabled;
        this.applicationId = applicationId;
        this.showButtons = showButtons;
        this.showParty = showParty;
        this.statusDisplay = DiscordActivityBuilder.normalizeStatusDisplay(statusDisplay);
    }

    public static DiscordRpcConfig load(SharedPreferences prefs, String buildDefaultAppId) {
        boolean enabled = prefs.getBoolean(KEY_ENABLED, false);
        long appId = resolveApplicationId(prefs, buildDefaultAppId);
        boolean showButtons = prefs.getBoolean(KEY_SHOW_BUTTONS, true);
        boolean showParty = prefs.getBoolean(KEY_SHOW_PARTY, true);
        int statusDisplay = prefs.getInt(KEY_STATUS_DISPLAY, DiscordActivity.STATUS_DISPLAY_NAME);
        return new DiscordRpcConfig(enabled, appId, showButtons, showParty, statusDisplay);
    }

    public static long resolveApplicationId(SharedPreferences prefs, String buildDefaultAppId) {
        String saved = prefs.getString(KEY_APP_ID, "");
        long fromPrefs = parseApplicationId(saved);
        if (fromPrefs > 0L) {
            return fromPrefs;
        }
        return parseApplicationId(buildDefaultAppId);
    }

    /** Mengembalikan true hanya untuk deretan digit sepanjang 17-20 dan bukan nol. */
    public static boolean isValidApplicationId(String raw) {
        return parseApplicationId(raw) > 0L;
    }

    /** Mengembalikan 0 bila tidak valid. */
    public static long parseApplicationId(String raw) {
        if (raw == null) {
            return 0L;
        }
        String s = raw.trim();
        if (s.length() < MIN_APP_ID_LENGTH || s.length() > MAX_APP_ID_LENGTH) {
            return 0L;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return 0L;
            }
        }
        try {
            long value = Long.parseLong(s);
            return value > 0L ? value : 0L;
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    public static boolean isLinked(SharedPreferences prefs) {
        String token = prefs.getString(KEY_LINK_TOKEN, "");
        return token != null && !token.isEmpty();
    }

    public static String linkedUsername(SharedPreferences prefs) {
        String name = prefs.getString(KEY_LINK_USERNAME, "");
        return name == null ? "" : name;
    }

    public static String linkedToken(SharedPreferences prefs) {
        String token = prefs.getString(KEY_LINK_TOKEN, "");
        return token == null ? "" : token;
    }

    public static String linkedUserId(SharedPreferences prefs) {
        String id = prefs.getString(KEY_LINK_USER_ID, "");
        return id == null ? "" : id;
    }

    public static void saveLink(SharedPreferences prefs, String userId, String username, String token) {
        prefs.edit()
                .putString(KEY_LINK_USER_ID, userId == null ? "" : userId)
                .putString(KEY_LINK_USERNAME, username == null ? "" : username)
                .putString(KEY_LINK_TOKEN, token == null ? "" : token)
                .putLong(KEY_LINK_LINKED_AT, System.currentTimeMillis())
                .apply();
    }

    public static void clearLink(SharedPreferences prefs) {
        prefs.edit()
                .remove(KEY_LINK_USER_ID)
                .remove(KEY_LINK_USERNAME)
                .remove(KEY_LINK_TOKEN)
                .remove(KEY_LINK_LINKED_AT)
                .apply();
    }
}
