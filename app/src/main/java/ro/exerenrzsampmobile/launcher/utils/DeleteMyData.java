package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

/**
 * Menghapus data yang dibuat aplikasi (log, cache download/CEF, daftar server,
 * preferensi). TIDAK menyentuh data game (folder files/ GTASA) agar permainan
 * tetap bisa dijalankan.
 */
public final class DeleteMyData {
    private DeleteMyData() {
    }

    public static final class Result {
        public final int filesDeleted;
        public final int prefsCleared;

        Result(int filesDeleted, int prefsCleared) {
            this.filesDeleted = filesDeleted;
            this.prefsCleared = prefsCleared;
        }
    }

    public static Result deleteAll(Context ctx) {
        int files = 0;
        int prefs = 0;

        File ext = ctx.getExternalFilesDir(null);
        if (ext != null) {
            files += deleteTree(new File(ext, "logcat"));
            files += deleteTree(new File(ext, "SAMP/cache"));
            files += deleteTree(new File(ext, "SAMP/cef"));
            files += deleteFile(new File(ext, "servers.json"));
            files += deleteFile(new File(ext, "SAMP/settings.json"));
        }

        files += deleteTree(new File(ctx.getCacheDir(), "cef"));
        files += deleteTree(new File(ctx.getFilesDir(), "SAMP/cef_cache"));

        for (String name : new String[]{"samp_settings", "samp_server", "samp_server_list", "exsamp_tester"}) {
            prefs += clear(ctx.getSharedPreferences(name, Context.MODE_PRIVATE));
        }
        return new Result(files, prefs);
    }

    private static int deleteTree(File file) {
        if (file == null || !file.exists()) return 0;
        int count = 0;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) count += deleteTree(child);
            }
        }
        if (file.delete()) count++;
        return count;
    }

    private static int deleteFile(File file) {
        return file != null && file.exists() && file.delete() ? 1 : 0;
    }

    private static int clear(SharedPreferences prefs) {
        if (prefs == null) return 0;
        boolean had = !prefs.getAll().isEmpty();
        prefs.edit().clear().apply();
        return had ? 1 : 0;
    }
}
