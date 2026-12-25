-keep class com.nvidia.devtech.* { *; }
-keep class com.rockstargames.gtasa.* { *; }
-keep class com.wardrumstudios.utils.* { *; }

-keep class ro.exerenrzsampmobile.game.* { *; }
-keep class ro.exerenrzsampmobile.game.ui.* { *; }
-keep class ro.exerenrzsampmobile.game.ui.widgets.* { *; }
-keep class ro.exerenrzsampmobile.game.ui.widgets.adapter.* { *; }

-keep class ro.exerenrzsampmobile.launcher.utils.SignatureChecker { *; }

# ===== JNI: kelas & method yang dipanggil dari native (libexerenrz_SAMPMOBILE) =====
# Spesifik per kelas/method, bukan wildcard paket. Diverifikasi dengan
# tools/check_jni_symbols.py dan pencarian export Java_ro_exerenrzsampmobile_*.

# Kelas yang dipegang obj/jclass JNI + native declaration-nya.
-keep class ro.exerenrzsampmobile.game.SAMP { *; }
-keep class ro.exerenrzsampmobile.game.ui.UI { *; }
-keep class ro.exerenrzsampmobile.game.ui.widgets.EditObject { *; }
-keep class ro.exerenrzsampmobile.launcher.utils.SignatureChecker { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Method Java yang dicari native lewat GetMethodID (tidak memakai kata "native").
-keepclassmembers class ro.exerenrzsampmobile.game.ui.UI {
    void setPauseState(boolean);
    void showLoadingScreen(boolean);
    void showKeyboard(boolean);
    void showDialog(int, int, java.lang.String, java.lang.String, java.lang.String, java.lang.String);
    void showEditObject(boolean);
    void showWantedLevel(boolean);
    void setWantedLevel(int);
    void exitGame();
    void openLauncher();
    void setTextDrawSelectState(boolean);
    void cefShowBrowser(java.lang.String, java.lang.String);
    void cefShowBrowserHTML(java.lang.String, java.lang.String);
    void cefHideBrowser();
    void cefHideBrowserId(java.lang.String);
    void cefDestroyBrowser(java.lang.String);
    void cefSetInteractive(boolean);
    void cefSetInteractiveId(boolean, java.lang.String);
    void cefExecuteJS(java.lang.String);
    void cefUpdateData(java.lang.String);
}

# for minify
-dontwarn javax.servlet.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**