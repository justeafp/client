package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

import com.joom.paranoid.Obfuscate;

@Obfuscate
public class FileData {
    private final String name;
    private final String path;
    private final long size;
    private final String url;
    private final String gpu;
    /* Opsional: bila server menyediakan, file diverifikasi setelah unduh. */
    private final String sha256;

    public FileData(String name, String path, long size, String url, String gpu) {
        this(name, path, size, url, gpu, null);
    }

    public FileData(String name, String path, long size, String url, String gpu, String sha256) {
        this.name = name;
        this.path = path;
        this.size = size;
        this.url = url;
        this.gpu = gpu;
        this.sha256 = sha256;
    }

    public String getName() {
        return name;
    }

    public String getPath() {
        return path;
    }

    public long getSize() {
        return size;
    }

    public String getUrl() {
        return url;
    }

    public String getGpu() {
        return gpu;
    }

    public String getSha256() {
        return sha256;
    }

    public static ArrayList<FileData> getListByJson(JSONObject json) throws JSONException {
        ArrayList<FileData> list = new ArrayList<>();
        JSONArray arr = json.getJSONArray("files");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String sha = null;
            try { sha = o.optString("sha256", null); } catch (Exception ignored) {}
            if (sha != null && sha.trim().isEmpty()) sha = null;
            list.add(new FileData(o.getString("name"),
                    o.getString("path"),
                    o.getLong("size"),
                    o.getString("url"),
                    o.getString("gpu"),
                    sha));
        }
        return list;
    }
}
