package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import android.content.Context;
import android.util.Log;

import com.joom.paranoid.Obfuscate;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Global uncaught exception handler that writes crash stack traces to a file.
 *
 * Usage — call AppCrashHandler.setup(context) once in Application or Activity onCreate.
 *
 * Log files are stored at:
 *   <externalFilesDir>/logcat/crashes/crash_<timestamp>.log
 */
@Obfuscate
public class AppCrashHandler implements Thread.UncaughtExceptionHandler {

    private static final String TAG = "AppCrashHandler";

    private final Thread.UncaughtExceptionHandler defaultHandler;
    private final File crashDir;
    private final Context appContext;

    private AppCrashHandler(Context context, Thread.UncaughtExceptionHandler defaultHandler) {
        this.defaultHandler = defaultHandler;
        this.appContext = context.getApplicationContext();

        File logcatDir = new File(context.getExternalFilesDir(null), "logcat");
        this.crashDir = new File(logcatDir, "crashes");
        if (!this.crashDir.exists()) {
            this.crashDir.mkdirs();
        }
    }

    /**
     * Install this handler as the global uncaught exception handler.
     * Must be called from the main thread (e.g., Application.onCreate or Activity.onCreate).
     */
    public static void setup(Context context) {
        Thread.UncaughtExceptionHandler current = Thread.getDefaultUncaughtExceptionHandler();
        // Avoid double-wrapping
        if (current instanceof AppCrashHandler) return;
        Thread.setDefaultUncaughtExceptionHandler(new AppCrashHandler(context.getApplicationContext(), current));
        Log.i(TAG, "AppCrashHandler installed. Crash logs -> <externalFilesDir>/logcat/crashes/");
    }

    @Override
    public void uncaughtException(Thread thread, Throwable throwable) {
        try {
            writeCrashLog(thread, throwable);
        } catch (Exception e) {
            Log.e(TAG, "Failed to write crash log", e);
        } finally {
            // Always delegate to the original handler so the system dialog still shows
            if (defaultHandler != null) {
                defaultHandler.uncaughtException(thread, throwable);
            }
        }
    }

    private void writeCrashLog(Thread thread, Throwable throwable) {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
                .format(new Date());

        File logFile = new File(crashDir, "crash_" + timestamp + ".log");

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);

        pw.println("=== CRASH REPORT ===");
        pw.println("Timestamp : " + timestamp);
        pw.println("Thread    : " + thread.getName() + " (id=" + thread.getId() + ")");
        pw.println("Device    : " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " | Android " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")"
                + " | " + android.os.Build.SUPPORTED_ABIS[0]);
        pw.println("App       : versionCode=" + getVersionCode() + " versionName=" + getVersionName());
        pw.println("Protocol  : protocol_dl=" + getProtocolDl());
        pw.println("Exception : " + throwable.getClass().getName());
        pw.println("Message   : " + throwable.getMessage());
        pw.println("------- Stack Trace -------");
        throwable.printStackTrace(pw);

        Throwable cause = throwable.getCause();
        while (cause != null) {
            pw.println("------- Caused by -------");
            cause.printStackTrace(pw);
            cause = cause.getCause();
        }

        pw.println("=== END OF REPORT ===");
        pw.flush();

        try (FileWriter fw = new FileWriter(logFile, false)) {
            fw.write(sw.toString());
            if (throwable instanceof UnsatisfiedLinkError) {
                fw.write("\nCatatan: UnsatisfiedLinkError -> cek ABI APK vs ABI perangkat dan library native.\n");
            }
            fw.write("\n------- Logcat sekitar crash (200 baris terakhir) -------\n");
            fw.write(tailLogcat(200));
            Log.e(TAG, "Crash log saved to: " + logFile.getAbsolutePath());
        } catch (Exception e) {
            Log.e(TAG, "Error saving crash log: " + e.getMessage());
        }
    }

    private String tailLogcat(int maxLines) {
        StringBuilder sb = new StringBuilder();
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[] { "logcat", "-d", "-v", "brief", "-t", String.valueOf(maxLines) });
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(process.getInputStream()));
            String line;
            int written = 0;
            while ((line = reader.readLine()) != null && written < maxLines) {
                sb.append(line).append('\n');
                written++;
            }
            reader.close();
        } catch (Exception e) {
            sb.append("(gagal membaca logcat: ").append(e.getMessage()).append(")\n");
        } finally {
            if (process != null) process.destroy();
        }
        return sb.toString();
    }

    private String getVersionName() {
        try {
            Context ctx = getContext();
            if (ctx == null) return "?";
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private long getVersionCode() {
        try {
            Context ctx = getContext();
            if (ctx == null) return -1;
            android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) return pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Exception e) {
            return -1;
        }
    }

    private String getProtocolDl() {
        try {
            Context ctx = getContext();
            if (ctx == null) return "?";
            return String.valueOf(ctx.getSharedPreferences("samp_server", Context.MODE_PRIVATE).getBoolean("protocol_dl", false));
        } catch (Exception e) {
            return "?";
        }
    }

    private Context getContext() {
        return appContext;
    }
}
