package ro.alynsampmobile.launcher.utils;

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

    private AppCrashHandler(Context context, Thread.UncaughtExceptionHandler defaultHandler) {
        this.defaultHandler = defaultHandler;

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
            Log.e(TAG, "Crash log saved to: " + logFile.getAbsolutePath());
        } catch (Exception e) {
            Log.e(TAG, "Error saving crash log: " + e.getMessage());
        }
    }
}
