package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * ServerManager
 * Menyimpan alamat server ternormalisasi dan mode protokol. Nama tampil berasal dari query.
 * Data disimpan sebagai JSON di SharedPreferences ("samp_server_list").
 */
public class ServerManager {

    public static class ServerEntry {
        public String id;
        public String address;
        /* Runtime only; tidak diserialisasi. */
        public transient String name;
        public transient String password;
        public transient String hostname;
        public boolean favorite;
        /* Protocol mode per server; legacy records default to 0.3.7. */
        public boolean protocolDl;
        /* Versi klien server: ClientVersion.R5/R4/DL. */
        public int clientVersion = ClientVersion.R5;
        /* Debug-only opt-in to send FinishDownload once; never enabled in release. */
        public boolean dlDebugFinish;

        public ServerEntry() {
            this.id = String.valueOf(System.nanoTime());
            this.address = "127.0.0.1:7777";
            this.name = "";
            this.password = "";
            this.hostname = "";
            this.favorite = false;
            this.protocolDl = false;
            this.dlDebugFinish = false;
        }

        public ServerEntry(String id, String address, boolean favorite, boolean protocolDl) {
            this.id = id;
            this.address = address;
            this.name = "";
            this.password = "";
            this.hostname = "";
            this.favorite = favorite;
            this.protocolDl = protocolDl;
            this.dlDebugFinish = false;
        }

        public ServerEntry(String id, String name, String host, int port, String password, boolean favorite, boolean protocolDl) {
            this.id = id;
            this.name = "";
            this.address = ServerAddress.parse(host + ":" + port).normalized();
            this.password = "";
            this.hostname = "";
            this.favorite = favorite;
            this.protocolDl = protocolDl;
            this.dlDebugFinish = false;
        }

        public String hostPort() {
            return address;
        }

        public String host() {
            ServerAddress.Result parsed = ServerAddress.parse(address);
            return parsed.isValid() ? parsed.host : "";
        }

        public String getHostnameOrAddress() {
            return hostname == null || hostname.trim().isEmpty() ? address : hostname;
        }

        public int port() {
            ServerAddress.Result parsed = ServerAddress.parse(address);
            return parsed.isValid() ? parsed.port : ServerAddress.DEFAULT_PORT;
        }

        public JSONObject toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("id", id);
                o.put("address", address);
                o.put("favorite", favorite);
                o.put("protocol_dl", protocolDl);
                o.put("client_version", clientVersion);
                o.put("dl_debug_finish", dlDebugFinish);
                return o;
            } catch (Exception e) {
                return new JSONObject();
            }
        }

        public static ServerEntry fromJson(JSONObject o) {
            ServerEntry e = new ServerEntry();
            try {
                e.id = o.optString("id", String.valueOf(System.nanoTime()));
                /* Format baru: satu string address. Migrasi format lama hanya di memori;
                 * save berikutnya menulis format baru tanpa persist nama/password lama. */
                String oldAddress = o.optString("address", "");
                if (oldAddress.isEmpty()) {
                    String legacyHost = o.optString("host", "");
                    int legacyPort = o.optInt("port", ServerAddress.DEFAULT_PORT);
                    oldAddress = legacyHost + ":" + legacyPort;
                }
                ServerAddress.Result parsed = ServerAddress.parse(oldAddress);
                if (!parsed.isValid()) return null;
                e.address = parsed.normalized();
                e.name = "";
                e.password = "";
                e.favorite = o.optBoolean("favorite", false);
                e.protocolDl = o.optBoolean("protocol_dl", false);
                e.clientVersion = ClientVersion.clamp(o.optInt("client_version", ClientVersion.R5));
                e.dlDebugFinish = o.optBoolean("dl_debug_finish", false);
            } catch (Exception ignored) {}
            return e;
        }
    }

    private static final String PREF_NAME = "samp_server_list";
    private static final String KEY_LIST = "servers_json";
    private static final String KEY_ACTIVE = "active_server_id";

    private static List<ServerEntry> cache = null;

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /** Muat daftar server dari storage (dengan cache in-memory). */
    public static synchronized List<ServerEntry> load(Context ctx) {
        if (cache != null) return cache;
        List<ServerEntry> list = new ArrayList<>();
        try {
            String raw = prefs(ctx).getString(KEY_LIST, null);
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    ServerEntry entry = ServerEntry.fromJson(arr.getJSONObject(i));
                    if (entry != null) list.add(entry);
                    else android.util.Log.w("ServerManager", "Entri server tidak valid, dilewati (data lama tidak dihapus).");
                }
            }
        } catch (Exception e) {
            /* Jangan menimpa data lama dengan list kosong bila parsing gagal. */
            android.util.Log.e("ServerManager", "Gagal membaca daftar server: " + e.getMessage(), e);
            cache = new ArrayList<>();
            return cache;
        }
        cache = list;
        return cache;
    }

    private static synchronized void save(Context ctx) {
        if (cache == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (ServerEntry e : cache) arr.put(e.toJson());
            prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static void invalidateCache() {
        cache = null;
    }

    public static List<ServerEntry> getAll(Context ctx) {
        return new ArrayList<>(load(ctx));
    }

    /** Daftar dengan favorit di atas. */
    public static List<ServerEntry> getSorted(Context ctx) {
        List<ServerEntry> favs = new ArrayList<>();
        List<ServerEntry> rest = new ArrayList<>();
        for (ServerEntry e : load(ctx)) {
            if (e.favorite) favs.add(e); else rest.add(e);
        }
        List<ServerEntry> out = new ArrayList<>();
        out.addAll(favs);
        out.addAll(rest);
        return out;
    }

    public static ServerEntry getById(Context ctx, String id) {
        if (id == null) return null;
        for (ServerEntry e : load(ctx)) {
            if (e.id.equals(id)) return e;
        }
        return null;
    }

    public static void add(Context ctx, ServerEntry entry) {
        load(ctx).add(entry);
        save(ctx);
    }

    public static void update(Context ctx, ServerEntry entry) {
        List<ServerEntry> list = load(ctx);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(entry.id)) {
                list.set(i, entry);
                break;
            }
        }
        save(ctx);
    }

    public static void remove(Context ctx, String id) {
        List<ServerEntry> list = load(ctx);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id.equals(id)) {
                list.remove(i);
                break;
            }
        }
        save(ctx);
        if (id.equals(getActiveId(ctx))) {
            List<ServerEntry> remaining = load(ctx);
            setActiveId(ctx, remaining.isEmpty() ? null : remaining.get(0).id);
        }
    }

    public static void toggleFavorite(Context ctx, String id) {
        for (ServerEntry e : load(ctx)) {
            if (e.id.equals(id)) {
                e.favorite = !e.favorite;
                break;
            }
        }
        save(ctx);
    }

    // ===== Server aktif =====

    public static void setActiveId(Context ctx, String id) {
        prefs(ctx).edit().putString(KEY_ACTIVE, id).apply();
    }

    public static String getActiveId(Context ctx) {
        return prefs(ctx).getString(KEY_ACTIVE, null);
    }

    /** Ambil server aktif; null jika daftar kosong. */
    public static ServerEntry getActive(Context ctx) {
        String id = getActiveId(ctx);
        if (id == null) {
            List<ServerEntry> list = load(ctx);
            return list.isEmpty() ? null : list.get(0);
        }
        return getById(ctx, id);
    }

    /** Seed: jika daftar kosong, isi dengan server publik bawaan. */
    public static void ensureSeeded(Context ctx) {
        List<ServerEntry> list = load(ctx);
        if (!list.isEmpty()) return;
        ServerEntry def = new ServerEntry(
                "default_public",
                Utils.PUBLIC_SERVER_HOST + ":" + Utils.PUBLIC_SERVER_PORT,
                true,
                false
        );
        list.add(def);
        save(ctx);
        if (getActiveId(ctx) == null) {
            setActiveId(ctx, def.id);
        }
    }
}
