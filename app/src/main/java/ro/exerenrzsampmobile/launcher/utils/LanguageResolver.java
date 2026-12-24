package ro.exerenrzsampmobile.launcher.utils;

import java.util.Locale;

/** Resolves the launcher language preference to the native language code. */
public final class LanguageResolver {
    private LanguageResolver() {
    }

    public static String resolve(String preference, Locale deviceLocale) {
        if ("en".equals(preference)) {
            return "en";
        }
        if ("id".equals(preference)) {
            return "id";
        }
        return deviceLocale != null && "id".equals(deviceLocale.getLanguage()) ? "id" : "en";
    }
}
