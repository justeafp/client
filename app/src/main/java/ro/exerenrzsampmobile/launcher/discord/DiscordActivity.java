/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.launcher.discord;

/**
 * Representasi murni sebuah Rich Presence Activity. Kelas ini tidak menyentuh
 * SDK; hasilnya dikirim sebagai JSON ke bridge native yang memanggil
 * discordpp::Client::UpdateRichPresence.
 */
public final class DiscordActivity {
    public static final int STATUS_DISPLAY_NAME = 0;
    public static final int STATUS_DISPLAY_STATE = 1;
    public static final int STATUS_DISPLAY_DETAILS = 2;

    public String details = "";
    public String state = "";
    public String detailsUrl = "";
    public String stateUrl = "";
    public long startTimestamp = 0L;
    public String largeImage = "";
    public String largeText = "";
    public String largeUrl = "";
    public String smallImage = "";
    public String smallText = "";
    public String smallUrl = "";
    public String button1Label = "";
    public String button1Url = "";
    public String button2Label = "";
    public String button2Url = "";
    public String partyId = "";
    public int partyCurrentSize = 0;
    public int partyMaxSize = 0;
    public String joinSecret = "";
    public int statusDisplayType = STATUS_DISPLAY_NAME;

    public boolean hasButton(int index) {
        String label = index == 0 ? button1Label : button2Label;
        String url = index == 0 ? button1Url : button2Url;
        return !label.isEmpty() && !url.isEmpty();
    }

    public boolean hasParty() {
        return !partyId.isEmpty() && partyCurrentSize > 0 && partyMaxSize >= partyCurrentSize;
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder(512);
        sb.append('{');
        appendString(sb, "details", details);
        appendString(sb, "state", state);
        appendString(sb, "detailsUrl", detailsUrl);
        appendString(sb, "stateUrl", stateUrl);
        appendNumber(sb, "startTimestamp", startTimestamp);
        appendString(sb, "largeImage", largeImage);
        appendString(sb, "largeText", largeText);
        appendString(sb, "largeUrl", largeUrl);
        appendString(sb, "smallImage", smallImage);
        appendString(sb, "smallText", smallText);
        appendString(sb, "smallUrl", smallUrl);
        appendString(sb, "button1Label", button1Label);
        appendString(sb, "button1Url", button1Url);
        appendString(sb, "button2Label", button2Label);
        appendString(sb, "button2Url", button2Url);
        appendString(sb, "partyId", partyId);
        appendNumber(sb, "partyCurrentSize", partyCurrentSize);
        appendNumber(sb, "partyMaxSize", partyMaxSize);
        appendString(sb, "joinSecret", joinSecret);
        appendNumber(sb, "statusDisplayType", statusDisplayType);
        sb.append('}');
        return sb.toString();
    }

    private static void appendString(StringBuilder sb, String key, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        if (sb.length() > 1) {
            sb.append(',');
        }
        sb.append('"').append(key).append("\":\"").append(escape(value)).append('"');
    }

    private static void appendNumber(StringBuilder sb, String key, long value) {
        if (sb.length() > 1) {
            sb.append(',');
        }
        sb.append('"').append(key).append("\":").append(value);
    }

    static String escape(String raw) {
        StringBuilder sb = new StringBuilder(raw.length() + 8);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }
}
