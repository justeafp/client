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
    public static final String UNKNOWN_SERVER = "Server SA-MP";

    private DiscordPresenceFormatter() {
    }

    public static String buildDetails(String serverName) {
        String clean = sanitize(serverName);
        return clean.isEmpty() ? UNKNOWN_SERVER : clean;
    }

    public static String buildState(boolean connected, String version) {
        String mode = connected ? "Bermain" : "Di launcher";
        String v = sanitize(version);
        return v.isEmpty() ? mode : mode + " \u00b7 " + v;
    }

    public static long clampStartTimestamp(long startMillis) {
        if (startMillis < 0L) {
            return 0L;
        }
        return startMillis;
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
