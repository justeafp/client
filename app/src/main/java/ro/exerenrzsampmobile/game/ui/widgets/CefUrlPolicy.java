package ro.exerenrzsampmobile.game.ui.widgets;

public final class CefUrlPolicy {
    private CefUrlPolicy() {
    }

    public static final String DEFAULT_ID = "main";
    public static final int MAX_URL_LENGTH = 2048;
    private static final String LOCAL_CEF_BASE = "file:///android_asset/cef/";

    public static boolean isHttpUrl(String value) {
        return value != null && (value.startsWith("http://") || value.startsWith("https://"));
    }

    public static boolean isCefAlias(String value) {
        return value != null && value.startsWith("http://cef/");
    }

    public static boolean isRemoteUrl(String value) {
        return isHttpUrl(value) && !isCefAlias(value);
    }

    public static boolean isSafeBrowserId(String id) {
        return id != null && id.matches("[A-Za-z0-9_.-]{1,32}");
    }

    /**
     * ID bersumber jaringan (server) wajib lebih ketat: hanya [A-Za-z0-9_.-],
     * maksimal 40 karakter, tidak boleh diawali/trailing titik-titik aneh, dan
     * tidak boleh mengandung ".." (cegah traversal). Dipakai sebelum namespace.
     */
    public static boolean isSafeRemoteBrowserId(String id) {
        if (id == null) return false;
        if (id.length() < 1 || id.length() > 40) return false;
        if (!id.matches("[A-Za-z0-9_.-]+")) return false;
        if (id.contains("..")) return false;
        if (id.startsWith(".") || id.endsWith(".")) return false;
        return true;
    }

    /**
     * Skema URL yang selalu diblokir, baik untuk navigasi maupun resource.
     * Mencegah akses file lokal, content provider Android, dan eksekusi JS URI.
     */
    public static boolean isBlockedScheme(String url) {
        if (url == null) return true;
        String lower = url.trim().toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("file:")
                || lower.startsWith("content:")
                || lower.startsWith("javascript:")
                || lower.startsWith("data:")
                || lower.startsWith("blob:");
    }

    public static boolean isSafeCefPath(String p) {
        return p != null && p.matches("[A-Za-z0-9_\\-./]{1,256}") && !p.contains("..") && !p.startsWith("/");
    }

    public static String resolveAssetUrl(String assetPath, String[] assetNames) {
        if (assetPath == null || assetPath.isEmpty()) return null;
        String resolvedPath = assetPath;
        if (resolvedPath.startsWith("http://cef/")) {
            String rest = resolvedPath.substring("http://cef/".length());
            if (!isSafeCefPath(rest)) return null;
            resolvedPath = "cef/" + rest;
        } else if (!resolvedPath.startsWith("cef/") && !resolvedPath.contains("/")) {
            if (assetNames != null) {
                for (String item : assetNames) {
                    if (item != null && item.equalsIgnoreCase(resolvedPath)) {
                        resolvedPath = "cef/" + item;
                        break;
                    }
                }
            }
        }
        if (!isSafeCefPath(resolvedPath) || !resolvedPath.startsWith("cef/")) return null;
        return LOCAL_CEF_BASE + resolvedPath.substring("cef/".length());
    }

    public static String safeUrlForLog(String raw) {
        if (raw == null) return "null";
        String s = raw;
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int hash = s.indexOf('#');
        if (hash >= 0) s = s.substring(0, hash);
        int scheme = s.indexOf("://");
        int at = s.indexOf('@');
        if (scheme >= 0 && at > scheme + 3) {
            s = s.substring(0, scheme + 3) + s.substring(at + 1);
        }
        if (s.length() > 160) s = s.substring(0, 160) + "...";
        return s;
    }
}
