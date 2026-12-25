package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Strategi rotasi log: maksimum {@value #MAX_FILES} file dan
 * {@value #MAX_TOTAL_BYTES} byte total. File tertua dihapus lebih dulu.
 */
public final class LogRotation {
    public static final int MAX_FILES = 10;
    public static final long MAX_TOTAL_BYTES = 20L * 1024 * 1024;

    private LogRotation() {
    }

    /**
     * Mengembalikan daftar file yang harus dihapus agar memenuhi batas.
     */
    public static List<File> filesToDelete(List<File> files) {
        List<File> result = new ArrayList<>();
        if (files == null || files.isEmpty()) return result;

        List<File> sorted = new ArrayList<>(files);
        Collections.sort(sorted, Comparator.comparingLong(File::lastModified));

        long total = 0;
        for (File f : sorted) total += f.length();

        int idx = 0;
        while (idx < sorted.size() && (sorted.size() - idx > MAX_FILES || total > MAX_TOTAL_BYTES)) {
            File oldest = sorted.get(idx);
            total -= oldest.length();
            result.add(oldest);
            idx++;
        }
        return result;
    }

    /**
     * Menghapus file yang melampaui batas. Mengembalikan jumlah file dihapus.
     */
    public static int enforce(File dir, String suffix) {
        if (dir == null || !dir.isDirectory()) return 0;
        File[] arr = dir.listFiles((d, name) -> suffix == null || name.endsWith(suffix));
        if (arr == null || arr.length == 0) return 0;
        List<File> toDelete = filesToDelete(Arrays.asList(arr));
        int deleted = 0;
        for (File f : toDelete) {
            if (f.delete()) deleted++;
        }
        return deleted;
    }
}
