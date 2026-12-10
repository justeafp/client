-keep class com.nvidia.devtech.* { *; }
-keep class com.rockstargames.gtasa.* { *; }
-keep class com.wardrumstudios.utils.* { *; }

-keep class ro.exerenrzsampmobile.game.* { *; }
-keep class ro.exerenrzsampmobile.game.ui.* { *; }
-keep class ro.exerenrzsampmobile.game.ui.widgets.* { *; }
-keep class ro.exerenrzsampmobile.game.ui.widgets.adapter.* { *; }

-keep class ro.exerenrzsampmobile.launcher.utils.SignatureChecker { *; }

# for minify
-dontwarn javax.servlet.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**