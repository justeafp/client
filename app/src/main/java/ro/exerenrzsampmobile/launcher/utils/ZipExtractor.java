package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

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

                    // Proteksi keamanan Zip Slip (separator-aware agar "/files_evil" tidak lolos)
                    String outputCanonicalPath = outputFile.getCanonicalPath();
                    String baseWithSep = targetCanonicalPath + File.separator;
                    if (!outputCanonicalPath.equals(targetCanonicalPath) && !outputCanonicalPath.startsWith(baseWithSep)) {
                        Log.e(TAG, "Zip Slip exploit detected, entry ditolak: " + rawName);
                        zis.closeEntry();
                        continue;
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

                // Auto-fix GPU textures (Adreno / Mali / PowerVR) agar tidak crash
                try {
                    fixGpuTextures(targetDir);
                } catch (Exception e) {
                    Log.w(TAG, "fixGpuTextures error: " + e.getMessage());
                }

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

    public static void fixGpuTextures(File gameFilesDir) {
        if (gameFilesDir == null || !gameFilesDir.exists()) return;
        File texdbDir = new File(gameFilesDir, "texdb");
        if (!texdbDir.exists() || !texdbDir.isDirectory()) return;

        String[] subdirs = new String[] { "gta3", "gta_int", "mobile", "player", "txd", "menu", "samp" };
        String[] exts = new String[] { "dat", "tmb", "toc" };
        String[] gpuTypes = new String[] { "dxt", "etc", "pvr" };

        for (String sub : subdirs) {
            File subDir = new File(texdbDir, sub);
            if (!subDir.exists() || !subDir.isDirectory()) continue;

            // Cari format GPU mana yang ada di folder ini (misal dxt atau pvr)
            String foundGpu = null;
            for (String gpu : gpuTypes) {
                File check = new File(subDir, sub + "." + gpu + ".dat");
                if (check.exists() && check.length() > 0) {
                    foundGpu = gpu;
                    break;
                }
            }

            if (foundGpu != null) {
                // Duplikasikan untuk format GPU yang belum ada agar Adreno/Mali/PVR tidak crash!
                for (String targetGpu : gpuTypes) {
                    if (targetGpu.equalsIgnoreCase(foundGpu)) continue;
                    for (String ext : exts) {
                        File src = new File(subDir, sub + "." + foundGpu + "." + ext);
                        File dst = new File(subDir, sub + "." + targetGpu + "." + ext);
                        if (src.exists() && (!dst.exists() || dst.length() == 0)) {
                            copyOrLinkFile(src, dst);
                        }
                    }
                }
            }
        }
    }

    private static void copyOrLinkFile(File src, File dst) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                try {
                    android.system.Os.link(src.getAbsolutePath(), dst.getAbsolutePath());
                    return;
                } catch (Throwable ignored) {}
            }

            FileInputStream fis = new FileInputStream(src);
            FileOutputStream fos = new FileOutputStream(dst);
            byte[] buf = new byte[32 * 1024];
            int len;
            while ((len = fis.read(buf)) > 0) {
                fos.write(buf, 0, len);
            }
            fos.flush();
            fos.close();
            fis.close();
        } catch (Exception e) {
            Log.w(TAG, "copyOrLinkFile error: " + e.getMessage());
        }
    }
}
