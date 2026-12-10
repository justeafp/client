package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import com.joom.paranoid.Obfuscate;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;

/**
 * Importer data GTA: SA dari instalasi pemain sendiri (APK/OBB), tanpa jaringan.
 * Membaca arsip zip lewat central directory (akses acak) supaya entri STORED
 * dengan data descriptor tidak gagal seperti pada ZipInputStream.
 */
@Obfuscate
public class GtaDataImporter {

    public static final String GTA_PACKAGE = "com.rockstargames.gtasa";
    public static final String MODE_FULL = "full";
    public static final String MODE_LITE = "lite";

    /* Versi GTA SA Android yang diandalkan libGTASA client ini. */
    public static final String EXPECTED_VERSION_CODE = "8";
    /* Ambang konservatif untuk data lama tanpa marker; paket lite yang dibuat dari OBB sekitar 888 MB. */
    public static final long EXISTING_DATA_MIN_BYTES = 700L * 1024L * 1024L;

    public interface Progress {
        /* @return false untuk membatalkan. */
        boolean onProgress(String name, long doneBytes, long totalBytes);
        void onFinished(boolean ok, String message);
    }

    private final Context mContext;
    private volatile boolean mCancelled;
    private final Set<String> mWrittenThisRun = new HashSet<>();

    public GtaDataImporter(Context context) {
        mContext = context.getApplicationContext();
    }

    public void cancel() {
        mCancelled = true;
    }

    /* ===== Deteksi GTA SA terpasang ===== */

    public PackageInfo getGtaPackageInfo() {
        try {
            return mContext.getPackageManager().getPackageInfo(GTA_PACKAGE, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    public boolean isGtaInstalled() {
        return getGtaPackageInfo() != null;
    }

    public String getGtaVersionWarning() {
        PackageInfo pi = getGtaPackageInfo();
        if (pi == null) return null;
        String code = String.valueOf(pi.versionCode);
        if (!EXPECTED_VERSION_CODE.equals(code)) {
            return "GTA SA terpasang versi " + pi.versionName + " (" + code + "). "
                    + "ExSAMP dirancang untuk versi 2.10; bila game tidak stabil, gunakan OBB file yang sesuai.";
        }
        return null;
    }

    public List<Uri> getGtaSourceUris() {
        List<Uri> uris = new ArrayList<>();
        PackageInfo pi = getGtaPackageInfo();
        if (pi == null) return uris;
        try {
            ApplicationInfo ai = mContext.getPackageManager().getApplicationInfo(GTA_PACKAGE, 0);
            if (ai.sourceDir != null) uris.add(Uri.fromFile(new File(ai.sourceDir)));
            if (ai.splitSourceDirs != null) {
                for (String s : ai.splitSourceDirs) {
                    if (s != null) uris.add(Uri.fromFile(new File(s)));
                }
            }
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        return uris;
    }

    /* ===== Import main/patch OBB (urutan caller: main dahulu, patch sesudahnya) ===== */

    public void importArchives(List<Uri> mainArchives, List<Uri> patchArchives,
                               String mode, Progress progress) {
        mCancelled = false;
        mWrittenThisRun.clear();
        File oldMarker = getCompleteMarker(mContext);
        if (oldMarker != null) oldMarker.delete();
        new Thread(() -> {
            try {
                List<Uri> all = new ArrayList<>();
                if (mainArchives != null) all.addAll(mainArchives);
                if (patchArchives != null) all.addAll(patchArchives);
                if (all.isEmpty()) throw new IOException("Pilih file OBB main dan patch.");

                File target = getTargetDirectory();
                if (target == null) throw new IOException("Penyimpanan data aplikasi tidak tersedia.");
                if (!target.exists() && !target.mkdirs()) throw new IOException("Gagal membuat folder data.");

                long archiveBytes = 0;
                for (Uri u : all) archiveBytes += querySize(u);
                long usable = target.getUsableSpace();
                long needed = (long) (archiveBytes * 1.2d);
                if (usable < needed) {
                    throw new IOException("Ruang kosong kurang: butuh sekitar "
                            + Utils.convertBytesToString(needed) + ", tersedia "
                            + Utils.convertBytesToString(usable) + ".");
                }

                int archiveIndex = 0;
                int mainCount = mainArchives == null ? 0 : mainArchives.size();
                for (Uri uri : all) {
                    if (mCancelled) throw new ImportCancelledException();
                    /* Patch selalu menimpa file main: ZipFile diproses berurutan. */
                    boolean isPatchPass = archiveIndex >= mainCount;
                    extractArchive(uri, target, mode, archiveIndex++, all.size(), isPatchPass, progress);
                }

                if (mCancelled) throw new ImportCancelledException();
                ZipExtractor.fixGpuTextures(target);
                validateRequiredFiles(target);
                writeCompleteMarker(target, mode);
                android.util.Log.i("DataImport", "Import complete: mode=" + mode + " target=" + target);
                if (progress != null) progress.onFinished(true, "Data GTA SA siap digunakan.");
            } catch (ImportCancelledException e) {
                android.util.Log.i("DataImport", "Import dibatalkan pengguna");
                if (progress != null) progress.onFinished(false, "Import dibatalkan.");
            } catch (Exception e) {
                android.util.Log.e("DataImport", "Import gagal: " + e.getClass().getSimpleName(), e);
                if (progress != null) progress.onFinished(false, e.getMessage() == null ? "Import gagal." : e.getMessage());
            }
        }, "gta-data-import").start();
    }

    private File getTargetDirectory() {
        File existing = findExistingDataRoot(mContext);
        if (existing != null) return existing;
        File ext = mContext.getExternalFilesDir(null);
        return ext == null ? null : new File(ext, "");
    }

    private long querySize(Uri uri) {
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return new File(uri.getPath()).length();
        }
        android.database.Cursor c = null;
        try {
            c = mContext.getContentResolver().query(uri, new String[]{"_size"}, null, null, null);
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex("_size");
                if (i >= 0) return Math.max(0, c.getLong(i));
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return 0;
    }

    private void extractArchive(Uri uri, File target, String mode, int archiveIndex,
                                int archiveCount, boolean patchPass, Progress progress) throws Exception {
        try (RandomAccessZip zip = new RandomAccessZip(mContext, uri)) {
            byte[] buffer = new byte[64 * 1024];
            for (RandomAccessZip.Entry entry : zip.entries()) {
                if (mCancelled) throw new ImportCancelledException();
                String raw = entry.name;
                String relative = normalizeEntryPath(raw);
                if (relative.isEmpty() || raw.endsWith("/")) continue;
                if (MODE_LITE.equals(mode) && skipInLite(relative)) continue;

                File output = resolveSafe(target, relative);
                if (output == null) {
                    android.util.Log.e("GtaDataImporter", "Reject path outside target: " + raw);
                    continue;
                }
                File parent = output.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw new IOException("Gagal membuat folder " + parent.getName());
                }

                long crc = entry.crc; // CRC dari central directory
                String journalKey = relative.toLowerCase(java.util.Locale.ROOT);
                if (!patchPass && canSkipResume(output, journalKey, crc)) continue;

                File tmp = new File(output.getPath() + ".importing");
                try (InputStream in = zip.openEntry(entry);
                     FileOutputStream out = new FileOutputStream(tmp, false)) {
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        if (mCancelled) throw new ImportCancelledException();
                        out.write(buffer, 0, n);
                    }
                    out.getFD().sync();
                }

                /* Pastikan CRC isi sama dengan central directory sebelum file final. */
                /* RandomAccessZip menghitung/verifikasi CRC central-directory saat dibaca. */
                if (crc >= 0 && crcFile(tmp) != crc) {
                    tmp.delete();
                    journal(journalKey, crc, false);
                    throw new IOException("CRC tidak cocok: " + relative);
                }
                if (output.exists() && !output.delete()) throw new IOException("Gagal mengganti " + relative);
                if (!tmp.renameTo(output)) throw new IOException("Gagal menyimpan " + relative);
                journal(journalKey, crc, true);
                mWrittenThisRun.add(journalKey);

                if (progress != null && !progress.onProgress(relative, output.length(), entry.size)) {
                    mCancelled = true;
                    throw new ImportCancelledException();
                }
            }
        }
    }

    /* Buang prefix folder pembungkus dan normalisasi separator. */
    static String normalizeEntryPath(String raw) {
        if (raw == null) return "";
        String path = raw.replace('\\', '/');
        while (path.startsWith("/")) path = path.substring(1);
        int filesIndex = path.indexOf("/files/");
        if (filesIndex != -1) {
            path = path.substring(filesIndex + "/files/".length());
        } else if (path.startsWith("files/")) {
            path = path.substring("files/".length());
        }
        if (path.contains("..")) return "";
        return path;
    }

    /* Canonical path wajib di dalam target (anti zip-slip). */
    static File resolveSafe(File target, String relative) {
        try {
            String base = target.getCanonicalPath();
            File candidate = new File(target, relative);
            String canonical = candidate.getCanonicalPath();
            if (!canonical.equals(base) && !canonical.startsWith(base + File.separator)) return null;
            return candidate;
        } catch (IOException e) {
            return null;
        }
    }

    private boolean skipInLite(String relative) {
        String lower = relative.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("audio/")) return true;
        if (lower.contains("cutscene")) return true;
        /* Hanya format tekstur yang cocok GPU perangkat (fixGpuTextures menangani sisanya). */
        Utils.GPUType gpu = Utils.GPU_TYPE;
        if (gpu == Utils.GPUType.DXT && lower.matches(".*\\.(etc|pvr)\\.(dat|tmb|toc)$")) return true;
        if (gpu == Utils.GPUType.PVR && lower.matches(".*\\.(etc|dxt)\\.(dat|tmb|toc)$")) return true;
        if (gpu == Utils.GPUType.ETC && lower.matches(".*\\.(dxt|pvr)\\.(dat|tmb|toc)$")) return true;
        return false;
    }

    private long crcFile(File f) throws IOException {
        CRC32 crc = new CRC32();
        try (InputStream in = new FileInputStream(f)) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) crc.update(buffer, 0, n);
        }
        return crc.getValue();
    }

    /* Jurnal per entri: <name>|<crc>|<ok/gagal>. Dipakai untuk resume antar sesi. */
    private File journalFile() {
        File dir = mContext.getFilesDir();
        return new File(dir, "import_journal.txt");
    }

    private void journal(String key, long crc, boolean ok) {
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(journalFile(), true)) {
            String line = key + "|" + crc + "|" + (ok ? "ok" : "fail") + System.lineSeparator();
            out.write(line.getBytes("UTF-8"));
        } catch (Exception ignored) {
        }
    }

    private boolean canSkipResume(File output, String key, long crc) {
        if (!output.exists()) return false;
        if (mWrittenThisRun.contains(key)) return false;
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(new FileInputStream(journalFile()), "UTF-8"))) {
            String line;
            String prefix = key + "|" + crc + "|ok";
            while ((line = reader.readLine()) != null) {
                if (line.equals(prefix)) return true;
                if (line.startsWith(key + "|") && !line.equals(prefix)) return false;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static File getCompleteMarker(Context context) {
        File ext = context.getExternalFilesDir(null);
        return ext == null ? null : new File(ext, ".gta_data_complete");
    }

    private void writeCompleteMarker(File target, String mode) throws IOException {
        File marker = new File(target, ".gta_data_complete");
        try (FileOutputStream out = new FileOutputStream(marker, false)) {
            out.write((mode + System.lineSeparator() + System.currentTimeMillis()).getBytes("UTF-8"));
        }
    }

    /* Data dianggap siap hanya bila marker ada DAN file kunci ada. */
    public static boolean isDataReady(Context context) {
        return findReadyDataRoot(context) != null;
    }

    public static File findReadyDataRoot(Context context) {
        for (File root : Utils.getGameDataRoots(context)) {
            File marker = new File(root, ".gta_data_complete");
            if (hasRequiredFiles(root) && marker.isFile()) return root;
        }
        return null;
    }

    /** Migrasi data lama: marker absent, tapi struktur/file dan ukuran masuk akal. */
    public static File migrateExistingData(Context context) {
        for (File root : Utils.getGameDataRoots(context)) {
            if (!hasRequiredFiles(root) || totalSize(root) < EXISTING_DATA_MIN_BYTES) continue;
            try {
                File marker = new File(root, ".gta_data_complete");
                try (FileOutputStream out = new FileOutputStream(marker, false)) {
                    out.write(("full\nlegacy-migrated\n" + System.currentTimeMillis()).getBytes("UTF-8"));
                }
                android.util.Log.i("DataImport", "Existing data accepted: " + root + " bytes=" + totalSize(root));
                return root;
            } catch (Exception e) {
                android.util.Log.e("DataImport", "Could not write legacy marker at " + root, e);
            }
        }
        return null;
    }

    private static boolean hasRequiredFiles(File root) {
        if (root == null) return false;
        return new File(root, "data/gta.dat").isFile()
                && new File(root, "models").isDirectory()
                && new File(root, "texdb").isDirectory();
    }

    private static long totalSize(File root) {
        if (root == null || !root.isDirectory()) return 0;
        long sum = 0;
        java.util.ArrayDeque<File> queue = new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            File f = queue.removeFirst();
            File[] children = f.listFiles();
            if (children == null) continue;
            for (File child : children) {
                if (child.isDirectory()) queue.addLast(child);
                else sum += child.length();
            }
        }
        return sum;
    }

    public static File findExistingDataRoot(Context context) {
        for (File root : Utils.getGameDataRoots(context)) {
            if (root != null && new File(root, "data/gta.dat").isFile()
                    && new File(root, "models").isDirectory() && new File(root, "texdb").isDirectory()) return root;
        }
        return null;
    }

    private void validateRequiredFiles(File target) throws IOException {
        File[] required = new File[]{
                new File(target, "data/gta.dat"),
                new File(target, "models"),
                new File(target, "texdb")
        };
        for (File f : required) {
            if (!f.exists()) {
                throw new IOException("Data tidak lengkap: " + f.getName()
                        + " tidak ditemukan. Pilih OBB main dan patch yang benar.");
            }
        }
    }

    public static class ImportCancelledException extends IOException {
        ImportCancelledException() {
            super("Import dibatalkan.");
        }
    }
}