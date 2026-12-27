package ro.exerenrzsampmobile.game.ui.widgets;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cache + VFS resource omp-cef (.pak OCEF2) untuk WebView.
 * Aturan path/hash mengikuti omp-cef resource_manager.cpp (path_utils, 512MB limit, chunk minimum 64 byte).
 */
public class OmpCefResourceCache {
    private static final String TAG = "OmpCefResource";

    public interface Native {
        void requestFiles(String[] resources, String[] paths);
        void sendDownloadComplete();
    }

    private static final long MAX_FILE_SIZE = 512L * 1024L * 1024L;
    private static final long MIN_CHUNK_BYTES = 64L;
    private static final int MAX_PATH_LENGTH = 200;
    private static final byte[] MAGIC = new byte[] { 'O', 'C', 'E', 'F', '2' };
    private static final int FLAG_ENCRYPTED = 1 << 0;
    private static final int IV_LENGTH = 16;
    private static final int AES_KEY_LENGTH = 16; // tiny-AES-c AES128 (AES_KEYLEN 16)
    private static final Map<String, String> MIME = new HashMap<>();

    static {
        String[][] table = {
                {".html", "text/html"}, {".htm", "text/html"}, {".css", "text/css"},
                {".js", "application/javascript"}, {".mjs", "application/javascript"},
                {".json", "application/json"}, {".xml", "application/xml"},
                {".png", "image/png"}, {".jpg", "image/jpeg"}, {".jpeg", "image/jpeg"},
                {".gif", "image/gif"}, {".svg", "image/svg+xml"}, {".ico", "image/x-icon"},
                {".webp", "image/webp"}, {".bmp", "image/bmp"}, {".mp3", "audio/mpeg"},
                {".ogg", "audio/ogg"}, {".wav", "audio/wav"}, {".m4a", "audio/mp4"},
                {".aac", "audio/aac"}, {".flac", "audio/flac"}, {".mp4", "video/mp4"},
                {".webm", "video/webm"}, {".ogv", "video/ogg"}, {".avi", "video/x-msvideo"},
                {".woff", "font/woff"}, {".woff2", "font/woff2"}, {".ttf", "font/ttf"},
                {".otf", "font/otf"}, {".eot", "application/vnd.ms-fontobject"},
                {".pdf", "application/pdf"}, {".txt", "text/plain"}, {".md", "text/markdown"}
        };
        for (String[] row : table) {
            MIME.put(row[0], row[1]);
        }
    }

    private static final class Expected {
        String resourceName;
        String relativePath;
        String hash;
        long size;
        File savePath;
        boolean complete;
    }

    private static final class Assembly {
        int totalChunks;
        byte[][] chunks;
        int receivedChunks;
        long receivedBytes;
    }

    private final File baseDir;
    private final Native nativeBridge;
    private final Map<String, Map<String, byte[]>> vfs = new HashMap<>();
    private final Map<String, Expected> expected = new HashMap<>();
    private final Map<String, Assembly> assemblies = new HashMap<>();
    private byte[] masterKey = null;
    private String manifestJson = null;
    private File serverDir = null;
    private boolean downloading = false;
    private boolean completed = false;
    private boolean downloadCompleteSent = false;

    public OmpCefResourceCache(File filesDir, Native nativeBridge) {
        this.baseDir = new File(filesDir, "SAMP/cef_cache");
        this.nativeBridge = nativeBridge;
    }

    public static String mimeType(String path) {
        if (path == null) return null;
        int dot = path.lastIndexOf('.');
        if (dot < 0) return null;
        return MIME.get(path.substring(dot).toLowerCase(Locale.ROOT));
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static String sha256Hex(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static boolean isReservedDosName(String component) {
        String stem = component;
        int dot = stem.indexOf('.');
        if (dot >= 0) stem = stem.substring(0, dot);
        stem = stem.toUpperCase(Locale.ROOT);
        if (stem.equals("CON") || stem.equals("PRN") || stem.equals("AUX") || stem.equals("NUL")) {
            return true;
        }
        return stem.length() == 4
                && (stem.startsWith("COM") || stem.startsWith("LPT"))
                && stem.charAt(3) >= '1' && stem.charAt(3) <= '9';
    }

    private static boolean isSafePathComponent(String component) {
        if (component == null || component.isEmpty() || component.equals(".") || component.equals("..")) {
            return false;
        }
        char last = component.charAt(component.length() - 1);
        if (last == '.' || last == ' ') return false;
        for (int i = 0; i < component.length(); i++) {
            char ch = component.charAt(i);
            if (ch < 0x20 || ch == 0x7F) return false;
            switch (ch) {
                case '<': case '>': case ':': case '"': case '|': case '?': case '*':
                    return false;
                default:
                    break;
            }
        }
        return !isReservedDosName(component);
    }

    public static boolean isSafeResourcePath(String path) {
        if (path == null || path.isEmpty() || path.length() > MAX_PATH_LENGTH) return false;
        char first = path.charAt(0);
        if (first == '/' || first == '\\') return false;

        int start = 0;
        while (true) {
            int end = -1;
            for (int i = start; i < path.length(); i++) {
                char c = path.charAt(i);
                if (c == '/' || c == '\\') {
                    end = i;
                    break;
                }
            }
            String component = end < 0 ? path.substring(start) : path.substring(start, end);
            if (!isSafePathComponent(component)) return false;
            if (end < 0) break;
            start = end + 1;
        }

        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".pak") && lower.length() > 4;
    }

    public static File resolveUnder(File base, String relativePath) {
        if (base == null || !isSafeResourcePath(relativePath)) return null;
        try {
            File baseCanonical = base.getCanonicalFile();
            File candidate = new File(baseCanonical, relativePath.replace('\\', '/')).getCanonicalFile();
            String prefix = baseCanonical.getPath();
            if (!prefix.endsWith(File.separator)) prefix += File.separator;
            if (!candidate.getPath().startsWith(prefix)) return null;
            return candidate;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] aesCbcDecrypt(byte[] ciphertext, byte[] key, byte[] iv) {
        if (ciphertext == null || ciphertext.length == 0 || ciphertext.length % 16 != 0) return null;
        if (key == null || key.length < AES_KEY_LENGTH || iv == null || iv.length != IV_LENGTH) return null;
        try {
            SecretKeySpec keySpec = new SecretKeySpec(Arrays.copyOf(key, AES_KEY_LENGTH), "AES");
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new IvParameterSpec(iv));
            return cipher.doFinal(ciphertext);
        } catch (Exception e) {
            return null;
        }
    }

    public static byte[] decodeResourceEntry(byte[] input, byte[] masterKey) {
        if (input == null) return null;
        boolean hasMagic = input.length >= MAGIC.length + 1;
        if (hasMagic) {
            for (int i = 0; i < MAGIC.length; i++) {
                if (input[i] != MAGIC[i]) {
                    hasMagic = false;
                    break;
                }
            }
        }
        if (!hasMagic) {
            if (input.length < IV_LENGTH) return null;
            byte[] iv = Arrays.copyOfRange(input, 0, IV_LENGTH);
            byte[] ciphertext = Arrays.copyOfRange(input, IV_LENGTH, input.length);
            return aesCbcDecrypt(ciphertext, masterKey, iv);
        }

        int flags = input[MAGIC.length] & 0xFF;
        int payloadOffset = MAGIC.length + 1;
        if ((flags & FLAG_ENCRYPTED) == 0) {
            return Arrays.copyOfRange(input, payloadOffset, input.length);
        }
        if (input.length < payloadOffset + IV_LENGTH) return null;
        byte[] iv = Arrays.copyOfRange(input, payloadOffset, payloadOffset + IV_LENGTH);
        byte[] ciphertext = Arrays.copyOfRange(input, payloadOffset + IV_LENGTH, input.length);
        return aesCbcDecrypt(ciphertext, masterKey, iv);
    }

    private void loadPak(String resourceName, File pakFile) {
        if (masterKey == null) return;
        Map<String, byte[]> target = vfs.computeIfAbsent(resourceName, k -> new HashMap<>());
        try (ZipFile zip = new ZipFile(pakFile)) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (name == null || name.isEmpty() || name.length() > MAX_PATH_LENGTH) continue;
                byte[] raw;
                try (InputStream in = zip.getInputStream(entry)) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    long total = 0;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > MAX_FILE_SIZE) {
                            raw = null;
                            break;
                        }
                        out.write(buf, 0, n);
                    }
                    raw = out.toByteArray();
                } catch (Exception e) {
                    Log.w(TAG, "Gagal ekstrak entry pak: " + entry.getName());
                    continue;
                }
                if (raw == null) continue;
                byte[] decoded = decodeResourceEntry(raw, masterKey);
                if (decoded == null) {
                    Log.w(TAG, "Gagal decode entry pak: " + entry.getName());
                    continue;
                }
                target.put(name, decoded);
            }
            Log.i(TAG, "Pak dimuat resource=" + resourceName + " file=" + pakFile.getName()
                    + " entries=" + target.size());
        } catch (Exception e) {
            Log.w(TAG, "Gagal membuka pak: " + e.getMessage());
        }
    }

    public synchronized byte[] getFile(String resource, String internalPath) {
        Map<String, byte[]> map = vfs.get(resource);
        if (map == null) return null;
        return map.get(internalPath);
    }

    public synchronized void resetForSession(String host, int port, String manifestJson) {
        vfs.clear();
        expected.clear();
        assemblies.clear();
        masterKey = null;
        manifestJson = manifestJson;
        downloading = false;
        completed = false;
        downloadCompleteSent = false;
        serverDir = new File(baseDir, host + "_" + port);
    }

    public synchronized void onSessionEnded() {
        vfs.clear();
        expected.clear();
        assemblies.clear();
        masterKey = null;
        manifestJson = null;
        downloading = false;
        completed = false;
        downloadCompleteSent = false;
    }

    public synchronized void onServerConfig(byte[] key) {
        masterKey = key == null ? null : Arrays.copyOf(key, key.length);
        if (manifestJson != null) {
            triggerDownload();
        }
    }

    private void triggerDownload() {
        if (downloading || completed) return;
        if (masterKey == null || masterKey.length < AES_KEY_LENGTH) {
            Log.w(TAG, "Master key belum diterima / tidak valid");
            return;
        }
        if (serverDir == null) return;
        if (!serverDir.exists() && !serverDir.mkdirs()) {
            Log.w(TAG, "Gagal membuat direktori cache: " + serverDir.getAbsolutePath());
        }

        expected.clear();
        assemblies.clear();

        List<String> resources = new ArrayList<>();
        List<String> paths = new ArrayList<>();
        try {
            JSONObject manifest = new JSONObject(manifestJson);
            JSONArray names = manifest.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String resourceName = names.optString(i, "");
                    JSONArray files = manifest.optJSONArray(resourceName);
                    if (files == null) continue;
                    for (int j = 0; j < files.length(); j++) {
                        JSONObject entry = files.optJSONObject(j);
                        if (entry == null) continue;
                        String path = entry.optString("path", "");
                        String hash = entry.optString("hash", "");
                        long size = entry.optLong("size", -1);
                        File savePath = resolveUnder(serverDir, path);
                        if (savePath == null) {
                            Log.e(TAG, "Menolak path resource tidak aman: " + path);
                            continue;
                        }
                        if (size <= 0 || size > MAX_FILE_SIZE) {
                            Log.e(TAG, "Menolak ukuran resource tidak valid: " + path + " size=" + size);
                            continue;
                        }
                        if (savePath.isFile() && savePath.length() == size
                                && sha256Hex(savePath).equalsIgnoreCase(hash)) {
                            loadPak(resourceName, savePath);
                            continue;
                        }
                        Expected exp = new Expected();
                        exp.resourceName = resourceName;
                        exp.relativePath = path;
                        exp.hash = hash;
                        exp.size = size;
                        exp.savePath = savePath;
                        expected.put(resourceName + "/" + path, exp);
                        resources.add(resourceName);
                        paths.add(path);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Manifest tidak valid: " + e.getMessage());
            return;
        }

        if (!expected.isEmpty()) {
            downloading = true;
            Log.i(TAG, "Meminta " + expected.size() + " file resource via KCP");
            if (nativeBridge != null) {
                nativeBridge.requestFiles(resources.toArray(new String[0]), paths.toArray(new String[0]));
            }
        } else {
            completed = true;
            sendingDownloadCompleteOnce();
        }
    }

    private void sendingDownloadCompleteOnce() {
        if (downloadCompleteSent) return;
        downloadCompleteSent = true;
        if (nativeBridge != null) {
            nativeBridge.sendDownloadComplete();
        }
    }

    public synchronized void onFileData(String resourceName, String relativePath, String fileHash,
                                        int chunkIndex, int totalChunks, byte[] data) {
        if (!downloading) {
            Log.w(TAG, "FileData di luar state download diabaikan");
            return;
        }
        if (resourceName == null || relativePath == null || data == null || data.length == 0) return;

        String key = resourceName + "/" + relativePath;
        Expected exp = expected.get(key);
        if (exp == null) {
            Log.w(TAG, "Menolak FileData untuk file yang tidak diminta: " + key);
            return;
        }
        if (!isSafeResourcePath(relativePath)) {
            Log.w(TAG, "Menolak FileData dengan path tidak aman: " + relativePath);
            return;
        }

        long maxChunks = exp.size / MIN_CHUNK_BYTES + 1;
        if (totalChunks <= 0 || totalChunks > maxChunks) {
            Log.w(TAG, "Layout chunk tidak valid untuk " + key + " totalChunks=" + totalChunks);
            return;
        }

        Assembly assembly = assemblies.get(key);
        if (assembly == null) {
            assembly = new Assembly();
            assembly.totalChunks = totalChunks;
            assembly.chunks = new byte[totalChunks][];
            assemblies.put(key, assembly);
        }
        if (assembly.totalChunks != totalChunks) {
            Log.w(TAG, "Jumlah chunk berubah untuk " + key);
            return;
        }
        if (chunkIndex < 0 || chunkIndex >= totalChunks) return;

        if (assembly.chunks[chunkIndex] == null) {
            if (assembly.receivedBytes + data.length > exp.size) {
                Log.e(TAG, "Data melebihi ukuran yang diumumkan untuk " + key);
                assemblies.remove(key);
                return;
            }
            assembly.chunks[chunkIndex] = data;
            assembly.receivedChunks++;
            assembly.receivedBytes += data.length;
        }

        if (assembly.receivedChunks == assembly.totalChunks) {
            assemblies.remove(key);
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(exp.size, Integer.MAX_VALUE));
            for (byte[] chunk : assembly.chunks) {
                if (chunk == null) {
                    out = null;
                    break;
                }
                out.write(chunk, 0, chunk.length);
            }
            if (out == null) return;
            byte[] complete = out.toByteArray();
            if (complete.length != exp.size || !sha256Hex(complete).equalsIgnoreCase(exp.hash)) {
                Log.e(TAG, "Verifikasi SHA-256/ukuran gagal untuk " + key
                        + " expected=" + exp.hash + " size=" + exp.size + " gotSize=" + complete.length);
                return;
            }
            try {
                File parent = exp.savePath.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(exp.savePath, false)) {
                    fos.write(complete);
                }
                loadPak(resourceName, exp.savePath);
                exp.complete = true;
            } catch (Exception e) {
                Log.e(TAG, "Gagal menyimpan pak " + key + ": " + e.getMessage());
                return;
            }

            boolean allComplete = true;
            for (Expected e : expected.values()) {
                if (!e.complete) {
                    allComplete = false;
                    break;
                }
            }
            if (allComplete) {
                downloading = false;
                completed = true;
                Log.i(TAG, "Semua resource selesai diunduh");
                sendingDownloadCompleteOnce();
            }
        }
    }
}
