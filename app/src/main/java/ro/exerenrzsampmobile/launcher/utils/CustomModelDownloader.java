package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import android.content.Context;
import android.util.Log;

import com.joom.paranoid.Obfuscate;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Downloader model custom 0.3.DL (M2).
 * - Cache: files/SAMP/cache/<ip>_<port>/<crc-hex>.dff|txd (nama dari CRC saja).
 * - Tulis .part lalu rename setelah CRC cocok.
 * - Retry 3x dengan backoff; hanya http(s); batas ukuran per file dan kuota total (LRU).
 */
@Obfuscate
public class CustomModelDownloader {

    private static final String TAG = "0.3.DL";

    public static final long MAX_FILE_BYTES = 64L * 1024L * 1024L;   // 64 MB per file
    public static final long MAX_TOTAL_BYTES = 2L * 1024L * 1024L * 1024L; // 2 GB kuota
    private static final int MAX_RETRIES = 3;
    private static final int MAX_PARALLEL = 3;
    private static final String USER_AGENT = "SAMP/0.3"; // wajib persis (models.cpp:133-172)

    public interface Callback {
        void onProgress(String crcHex, long done, long total);
        void onComplete(String crcHex, File file);
        void onFailed(String crcHex, String reason);
    }

    private static volatile OkHttpClient sClient;
    private final Context mContext;
    private final ExecutorService mExecutor = Executors.newFixedThreadPool(MAX_PARALLEL);
    private final AtomicBoolean mCancelled = new AtomicBoolean(false);

    public CustomModelDownloader(Context context) {
        mContext = context.getApplicationContext();
    }

    private static OkHttpClient client() {
        OkHttpClient c = sClient;
        if (c == null) {
            synchronized (CustomModelDownloader.class) {
                c = sClient;
                if (c == null) {
                    c = new OkHttpClient.Builder()
                            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                            .followRedirects(true)
                            .build();
                    sClient = c;
                }
            }
        }
        return c;
    }

    public void cancel() {
        mCancelled.set(true);
    }

    public void shutdown() {
        mCancelled.set(true);
        mExecutor.shutdownNow();
    }

    private static String sanitizeHost(String host) {
        if (host == null || host.isEmpty()) return "unknown";
        StringBuilder sb = new StringBuilder(host.length());
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
            sb.append(ok ? c : '_');
        }
        return sb.toString();
    }

    public static File cacheDir(Context context, String host, int port) {
        File base = new File(context.getExternalFilesDir(null), "SAMP/cache");
        return new File(base, sanitizeHost(host) + "_" + port);
    }

    public static File cacheFile(Context context, String host, int port, long crc, String ext) {
        return new File(cacheDir(context, host, port), String.format("%08x.%s", crc & 0xFFFFFFFFL, ext));
    }

    /** Unduh satu model; mengembalikan file via callback di thread pekerja. */
    public void download(final String host, final int port, final long crc, final String ext,
                         final String url, final Callback callback) {
        mExecutor.execute(() -> downloadBlocking(host, port, crc, ext, url, callback));
    }

    private void downloadBlocking(String host, int port, long crc, String ext, String url, Callback callback) {
        String crcHex = String.format("%08x", crc & 0xFFFFFFFFL);
        if (mCancelled.get()) {
            callback.onFailed(crcHex, "dibatalkan");
            return;
        }
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            callback.onFailed(crcHex, "URL bukan http(s)");
            return;
        }

        File dir = cacheDir(mContext, host, port);
        if (!dir.exists() && !dir.mkdirs()) {
            callback.onFailed(crcHex, "gagal membuat folder cache");
            return;
        }
        File finalFile = new File(dir, crcHex + "." + ext);
        if (finalFile.exists() && finalFile.length() > 0) {
            finalFile.setLastModified(System.currentTimeMillis()); // sentuh untuk LRU
            callback.onComplete(crcHex, finalFile);
            return;
        }

        File part = new File(dir, crcHex + "." + ext + ".part");
        String lastReason = "gagal";
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            if (mCancelled.get()) break;
            try {
                if (downloadOnce(url, part, crc, callback, crcHex)) {
                    if (part.renameTo(finalFile)) {
                        enforceQuota();
                        callback.onComplete(crcHex, finalFile);
                        return;
                    }
                    lastReason = "rename gagal";
                } else {
                    lastReason = "CRC tidak cocok";
                }
            } catch (IOException e) {
                lastReason = e.getClass().getSimpleName();
            }
            part.delete();
            try {
                Thread.sleep(500L * (1 << attempt)); // backoff 0.5s, 1s, 2s
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        callback.onFailed(crcHex, mCancelled.get() ? "dibatalkan" : lastReason);
    }

    private boolean downloadOnce(String url, File part, long expectedCrc, Callback callback, String crcHex) throws IOException {
        Request request = new Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build();
        Response response = client().newCall(request).execute();
        try {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            ResponseBody body = response.body();
            if (body == null) throw new IOException("body kosong");
            long total = body.contentLength();
            if (total > MAX_FILE_BYTES) throw new IOException("file terlalu besar");

            CRC32 crc = new CRC32();
            long done = 0;
            byte[] buffer = new byte[64 * 1024];
            try (InputStream in = body.byteStream();
                 FileOutputStream out = new FileOutputStream(part, false)) {
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (mCancelled.get()) return false;
                    out.write(buffer, 0, n);
                    crc.update(buffer, 0, n);
                    done += n;
                    if (done > MAX_FILE_BYTES) throw new IOException("file melebihi batas");
                    callback.onProgress(crcHex, done, total);
                }
                out.getFD().sync();
            }
            long actual = crc.getValue();
            if (expectedCrc != 0 && actual != (expectedCrc & 0xFFFFFFFFL)) {
                Log.w(TAG, "CRC mismatch " + crcHex + " expected=" + crcHex + " actual=" + String.format("%08x", actual));
                return false;
            }
            return true;
        } finally {
            response.close();
        }
    }

    /** Hapus file cache paling lama (LRU) bila melebihi kuota total. */
    private void enforceQuota() {
        File base = new File(mContext.getExternalFilesDir(null), "SAMP/cache");
        List<File> all = new ArrayList<>();
        collectFiles(base, all);
        long total = 0;
        for (File f : all) total += f.length();
        if (total <= MAX_TOTAL_BYTES) return;
        all.sort(Comparator.comparingLong(File::lastModified));
        for (File f : all) {
            if (total <= MAX_TOTAL_BYTES) break;
            long len = f.length();
            if (f.delete()) total -= len;
        }
    }

    private void collectFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) collectFiles(child, out);
            else out.add(child);
        }
    }

    public static void clearCache(Context context, String host, int port) {
        deleteRecursive(cacheDir(context, host, port));
    }

    public static void clearAllCache(Context context) {
        deleteRecursive(new File(context.getExternalFilesDir(null), "SAMP/cache"));
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursive(child);
        }
        file.delete();
    }
}