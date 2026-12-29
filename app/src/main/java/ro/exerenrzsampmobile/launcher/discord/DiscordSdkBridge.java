/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.launcher.discord;

import android.app.Activity;
import android.util.Log;

import java.lang.reflect.Method;

/**
 * Jembatan ke Discord Social SDK. AAR SDK bersifat proprietary dan tidak ikut
 * di-commit, jadi kelas ini memuat simbol secara defensif: bila library native
 * atau SDK belum ada, semua panggilan menjadi no-op dan build tetap jalan.

 * Library native exerenrz_SAMPMOBILE sengaja TIDAK dimuat di sini karena baru
 * aman dipanggil setelah SAMP memuat GTASA + exerenrz_SAMPMOBILE.
 */
public final class DiscordSdkBridge {
    private static final String TAG = "ExSampDiscord";
    private static final String SDK_INIT_CLASS = "com.discord.socialsdk.DiscordSocialSdkInit";

    private static boolean sdkClassesReady;
    private static boolean nativeReady;
    private static boolean nativeChecked;

    private DiscordSdkBridge() {
    }

    /**
     * Daftarkan Activity untuk SDK (bila AAR tersedia). Aman dipanggil berulang
     * dan aman dipanggil sebelum library native game dimuat.
     */
    public static synchronized boolean attach(Activity activity) {
        if (!sdkClassesReady && activity != null) {
            try {
                Class<?> initClass = Class.forName(SDK_INIT_CLASS);
                Method setEngineActivity = initClass.getMethod("setEngineActivity", Activity.class);
                setEngineActivity.invoke(null, activity);
                sdkClassesReady = true;
            } catch (Throwable t) {
                Log.w(TAG, "Discord Social SDK belum tersedia: " + t.getClass().getSimpleName());
            }
        }
        return available();
    }

    public static synchronized boolean available() {
        if (!sdkClassesReady) {
            return false;
        }
        if (!nativeChecked) {
            nativeChecked = true;
            try {
                nativeReady = nativeAvailable();
            } catch (Throwable t) {
                nativeReady = false;
                Log.w(TAG, "Bridge native Discord belum siap: " + t.getClass().getSimpleName());
            }
        }
        return nativeReady;
    }

    public static synchronized boolean setApplicationId(long applicationId) {
        if (!available() || applicationId <= 0L) {
            return false;
        }
        try {
            nativeSetApplicationId(applicationId);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "nativeSetApplicationId gagal: " + t.getClass().getSimpleName());
            return false;
        }
    }

    public static synchronized boolean update(long applicationId, String activityJson) {
        if (!available() || applicationId <= 0L || activityJson == null) {
            return false;
        }
        try {
            return nativeUpdate(activityJson, applicationId);
        } catch (Throwable t) {
            Log.w(TAG, "nativeUpdate gagal: " + t.getClass().getSimpleName());
            return false;
        }
    }

    public static synchronized void clear() {
        if (!available()) {
            return;
        }
        try {
            nativeClear();
        } catch (Throwable t) {
            Log.w(TAG, "nativeClear gagal: " + t.getClass().getSimpleName());
        }
    }

    public static synchronized void tick() {
        if (!available()) {
            return;
        }
        try {
            nativeTick();
        } catch (Throwable ignored) {
        }
    }

    public static synchronized String status() {
        if (!available()) {
            return "";
        }
        try {
            String value = nativeStatus();
            return value == null ? "" : value;
        } catch (Throwable t) {
            return "";
        }
    }

    public static synchronized String sdkVersion() {
        if (!available()) {
            return "";
        }
        try {
            String value = nativeVersion();
            return value == null ? "" : value;
        } catch (Throwable t) {
            return "";
        }
    }

    public static synchronized void resetNativeProbe() {
        nativeChecked = false;
        nativeReady = false;
    }

    private static native boolean nativeAvailable();
    private static native void nativeSetApplicationId(long applicationId);
    private static native boolean nativeUpdate(String activityJson, long applicationId);
    private static native void nativeClear();
    private static native void nativeTick();
    private static native String nativeStatus();
    private static native String nativeVersion();
}
