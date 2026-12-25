package ro.exerenrzsampmobile.launcher.utils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class IndonesiaServers {

    public static class Entry {
        public final String name;
        public final String address;
        public final String version;

        public Entry(String name, String address, String version) {
            this.name = name;
            this.address = address;
            this.version = version == null ? "" : version;
        }
    }

    private IndonesiaServers() {
    }

    public static List<Entry> parse(String json) {
        List<Entry> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray arr = root.optJSONArray("servers");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String address = o.optString("address", "").trim();
                if (address.isEmpty()) continue;
                if (!address.contains(":")) continue;
                String name = o.optString("name", "").trim();
                if (name.isEmpty()) name = address;
                out.add(new Entry(name, address, o.optString("version", "")));
            }
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
        return out;
    }
}
