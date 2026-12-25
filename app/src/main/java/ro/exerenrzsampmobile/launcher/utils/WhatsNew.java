package ro.exerenrzsampmobile.launcher.utils;

public final class WhatsNew {

    private WhatsNew() {
    }

    public static boolean shouldShow(String lastShownVersion, String currentVersion) {
        if (currentVersion == null || currentVersion.trim().isEmpty()) return false;
        return lastShownVersion == null || !currentVersion.equals(lastShownVersion);
    }
}
