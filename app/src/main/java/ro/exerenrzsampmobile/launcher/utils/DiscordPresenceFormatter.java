package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

/**
 * Membentuk payload Rich Presence yang dikirim ke Discord Social SDK.
 *
 * Dipisah dari kode SDK agar bisa diuji unit dan agar tidak ada data sensitif
 * yang ikut terkirim. Hanya nama server, mode koneksi, dan waktu mulai yang
 * dipakai. Nickname, IP, port, dan password TIDAK PERNAH dimasukkan.
 */
public final class DiscordPresenceFormatter {
    public static final int MAX_ACTIVITY_LENGTH = 128;
    public static final int MAX_BUTTON_LABEL_LENGTH = 32;
    public static final int MAX_URL_LENGTH = 512;
    public static final String UNKNOWN_SERVER = "Server SA-MP";
    public static final String MODE_LAUNCHER = "Di launcher";
    public static final String MODE_CONNECTING = "Menghubungkan";
    public static final String MODE_PLAYING = "Bermain";

    private DiscordPresenceFormatter() {
    }

    public static String buildDetails(String serverName) {
        String clean = sanitize(serverName);
        return clean.isEmpty() ? UNKNOWN_SERVER : clean;
    }

    public static String buildState(boolean connected, String version) {
        String mode = connected ? MODE_PLAYING : MODE_LAUNCHER;
        String v = sanitize(version);
        return v.isEmpty() ? mode : mode + " \u00b7 " + v;
    }

    public static String buildLauncherState(String version) {
        return withVersion(MODE_LAUNCHER, version);
    }

    public static String buildConnectingState(String version) {
        return withVersion(MODE_CONNECTING, version);
    }

    public static String buildPlayingState(String version) {
        return withVersion(MODE_PLAYING, version);
    }

    public static long clampStartTimestamp(long startMillis) {
        if (startMillis < 0L) {
            return 0L;
        }
        return startMillis;
    }

    public static String sanitizeUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (!s.startsWith("https://") && !s.startsWith("http://")) {
            return "";
        }
        if (s.length() > MAX_URL_LENGTH) {
            return "";
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c <= 0x20 || c == 0x7F) {
                return "";
            }
        }
        return s;
    }

    public static String sanitizeButtonLabel(String raw) {
        String clean = sanitize(raw);
        if (clean.length() > MAX_BUTTON_LABEL_LENGTH) {
            return clean.substring(0, MAX_BUTTON_LABEL_LENGTH);
        }
        return clean;
    }

    private static String withVersion(String mode, String version) {
        String v = sanitize(version);
        return v.isEmpty() ? mode : mode + " \u00b7 " + v;
    }

    static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        String trimmed = sb.toString().trim();
        if (trimmed.length() > MAX_ACTIVITY_LENGTH) {
            return trimmed.substring(0, MAX_ACTIVITY_LENGTH);
        }
        return trimmed;
    }
}
