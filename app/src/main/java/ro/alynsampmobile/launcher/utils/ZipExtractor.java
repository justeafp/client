package ro.alynsampmobile.launcher.utils;

import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ZipExtractor {
    private static final String TAG = "ZipExtractor";
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB buffer

    public interface ExtractCallback {
        void onProgress(String currentFileName, long extractedBytes, int percent);
        void onCompleted();
        void onError(Exception e);
    }

    public static void extract(File zipFile, File targetDir, ExtractCallback callback) {
        new Thread(() -> {
            ZipInputStream zis = null;
            try {
                if (!targetDir.exists()) {
                    targetDir.mkdirs();
                }

                long totalZipSize = zipFile.length();
                long extractedBytes = 0;

                FileInputStream fis = new FileInputStream(zipFile);
                BufferedInputStream bis = new BufferedInputStream(fis, BUFFER_SIZE);
                zis = new ZipInputStream(bis);

                ZipEntry entry;
                byte[] buffer = new byte[BUFFER_SIZE];

                String targetCanonicalPath = targetDir.getCanonicalPath();

                while ((entry = zis.getNextEntry()) != null) {
                    String rawName = entry.getName();

                    // Abaikan metadata MacOS / thumbnail cache
                    if (rawName.startsWith("__MACOSX") || rawName.contains(".DS_Store")) {
                        zis.closeEntry();
                        continue;
                    }

                    // Sanitasi path agar langsung masuk ke target files/
                    String normalizedPath = sanitizeEntryPath(rawName);
                    if (normalizedPath.isEmpty()) {
                        zis.closeEntry();
                        continue;
                    }

                    File outputFile = new File(targetDir, normalizedPath);

                    // Proteksi keamanan Zip Slip
                    String outputCanonicalPath = outputFile.getCanonicalPath();
                    if (!outputCanonicalPath.startsWith(targetCanonicalPath)) {
                        throw new SecurityException("Zip Slip exploit detected: " + rawName);
                    }

                    if (entry.isDirectory()) {
                        outputFile.mkdirs();
                    } else {
                        File parent = outputFile.getParentFile();
                        if (parent != null && !parent.exists()) {
                            parent.mkdirs();
                        }

                        FileOutputStream fos = new FileOutputStream(outputFile);
                        BufferedOutputStream bos = new BufferedOutputStream(fos, BUFFER_SIZE);
                        int count;
                        while ((count = zis.read(buffer)) != -1) {
                            bos.write(buffer, 0, count);
                            extractedBytes += count;
                        }
                        bos.flush();
                        bos.close();
                    }

                    zis.closeEntry();

                    if (callback != null) {
                        int percent = totalZipSize > 0 ? (int) Math.min(100, (extractedBytes * 100) / (totalZipSize * 2)) : 0;
                        callback.onProgress(normalizedPath, extractedBytes, percent);
                    }
                }

                // Buat file .nomedia agar galeri Android bersih
                try {
                    File noMedia = new File(targetDir, ".nomedia");
                    if (!noMedia.exists()) {
                        noMedia.createNewFile();
                    }
                } catch (Exception ignored) {}

                if (callback != null) {
                    callback.onCompleted();
                }

            } catch (Exception e) {
                Log.e(TAG, "Extraction failed: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e);
                }
            } finally {
                if (zis != null) {
                    try {
                        zis.close();
                    } catch (IOException ignored) {}
                }
            }
        }).start();
    }

    public static String sanitizeEntryPath(String entryName) {
        String path = entryName.replace('\\', '/');
        while (path.startsWith("/")) {
            path = path.substring(1);
        }

        // Jika arsip zip dibungkus folder "files/" atau ".../files/"
        int filesIndex = path.indexOf("/files/");
        if (filesIndex != -1) {
            path = path.substring(filesIndex + "/files/".length());
        } else if (path.startsWith("files/")) {
            path = path.substring("files/".length());
        }

        return path;
    }
}
