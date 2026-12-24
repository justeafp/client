package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;

import java.util.Locale;

import org.junit.Test;

public class LanguageResolverTest {
    @Test
    public void explicitIndonesianWinsOverDeviceLocale() {
        assertEquals("id", LanguageResolver.resolve("id", Locale.ENGLISH));
    }

    @Test
    public void explicitEnglishWinsOverDeviceLocale() {
        assertEquals("en", LanguageResolver.resolve("en", new Locale("id", "ID")));
    }

    @Test
    public void autoUsesIndonesianDeviceLocale() {
        assertEquals("id", LanguageResolver.resolve("auto", new Locale("id", "ID")));
    }

    @Test
    public void autoUsesEnglishForOtherDeviceLocale() {
        assertEquals("en", LanguageResolver.resolve("auto", Locale.GERMAN));
    }

    @Test
    public void invalidPreferenceFallsBackToDeviceLocale() {
        assertEquals("id", LanguageResolver.resolve("fr", new Locale("id", "ID")));
        assertEquals("en", LanguageResolver.resolve("fr", null));
    }
}
