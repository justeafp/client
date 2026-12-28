package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resolver protokol server dari rules query 'r'.
 *
 * Sumber konstanta:
 * - artwork rule: ref/open.mp/Server/Components/LegacyNetwork/legacy_network_impl.cpp:856
 *   ("artwork", artwork ? "Yes" : "No")
 * - allowed_clients rule: ref/open.mp/Server/Components/LegacyNetwork/legacy_network_impl.cpp:854
 *   (!allow037 ? "0.3.DL" : "0.3.7, 0.3.DL")
 * - artwork.enable default true: ref/open.mp/Server/Components/CustomModels/models.cpp:497
 */
public final class ServerProtocolResolver {

    public enum Protocol { DL, SAMP037, UNKNOWN }

    private ServerProtocolResolver() {}

    /**
     * Parse balasan opcode 'r' menjadi map nama->nilai.
     * Format: header 11 byte (SAMP + ip 4 + port 2 + 'r'), u16 LE jumlah rule,
     * tiap rule: u8 len + nama, u8 len + nilai.
     * Packet rusak/terpotong -> null.
     */
    public static Map<String, String> parseRules(byte[] data) {
        if (data == null || data.length < 13) return null;
        ByteBuffer buf = ByteBuffer.wrap(data);
        buf.order(ByteOrder.LITTLE_ENDIAN);
        buf.position(11);
        int count = buf.getShort() & 0xFFFF;
        if (count > 200) return null;
        Map<String, String> rules = new LinkedHashMap<>(count);
        for (int i = 0; i < count; i++) {
            if (buf.remaining() < 1) return null;
            int kLen = buf.get() & 0xFF;
            if (buf.remaining() < kLen) return null;
            byte[] k = new byte[kLen];
            buf.get(k);
            if (buf.remaining() < 1) return null;
            int vLen = buf.get() & 0xFF;
            if (buf.remaining() < vLen) return null;
            byte[] v = new byte[vLen];
            buf.get(v);
            try {
                rules.put(new String(k, "windows-1251"), new String(v, "windows-1251"));
            } catch (Exception e) {
                rules.put(new String(k), new String(v));
            }
        }
        return rules;
    }

    /**
     * Klasifikasi protokol dari rules. Murni, case-insensitive.
     *
     * DL hanya bila:
     * - artwork ∈ {yes, true, 1}, ATAU
     * - allowed_clients memuat "0.3.DL" tanpa "0.3.7"
     * Selain itu SAMP037.
     * Rule "version" tidak pernah memilih DL.
     * Rules null/kosong -> UNKNOWN.
     */
    public static Protocol classify(Map<String, String> rules) {
        if (rules == null || rules.isEmpty()) return Protocol.UNKNOWN;

        String artwork = getCaseInsensitive(rules, "artwork");
        if (artwork != null) {
            String v = artwork.trim().toLowerCase();
            if (v.equals("yes") || v.equals("true") || v.equals("1")) {
                return Protocol.DL;
            }
        }

        String allowed = getCaseInsensitive(rules, "allowed_clients");
        if (allowed != null) {
            String v = allowed.trim().toLowerCase();
            boolean hasDl = v.contains("0.3.dl");
            boolean has037 = v.contains("0.3.7");
            if (hasDl && !has037) return Protocol.DL;
        }

        return Protocol.SAMP037;
    }

    /** Nilai override: "auto" (ikut deteksi), "dl", "037". */
    public static final String OVERRIDE_AUTO = "auto";
    public static final String OVERRIDE_DL = "dl";
    public static final String OVERRIDE_037 = "037";

    /**
     * Pilih protokol akhir. Urutan: override per-server (bukan auto), lalu override
     * global (bukan auto), lalu hasil deteksi. Nilai override tak dikenal diabaikan.
     */
    public static Protocol effective(String perServer, String global, Protocol detected) {
        Protocol fromServer = fromOverride(perServer);
        if (fromServer != null) return fromServer;
        Protocol fromGlobal = fromOverride(global);
        if (fromGlobal != null) return fromGlobal;
        return detected == null ? Protocol.UNKNOWN : detected;
    }

    private static Protocol fromOverride(String value) {
        if (value == null) return null;
        if (OVERRIDE_DL.equals(value)) return Protocol.DL;
        if (OVERRIDE_037.equals(value)) return Protocol.SAMP037;
        return null;
    }

    /**
     * Versi string untuk settings.json "samp_version".
     * DL -> "0.3.DL-R1", SAMP037/UNKNOWN -> "0.3.7"
     */
    public static String versionString(Protocol proto) {
        return proto == Protocol.DL ? "0.3.DL-R1" : "0.3.7";
    }

    /**
     * UNKNOWN diperlakukan sebagai SAMP037 untuk koneksi.
     */
    public static boolean isDl(Protocol proto) {
        return proto == Protocol.DL;
    }

    private static String getCaseInsensitive(Map<String, String> rules, String key) {
        for (Map.Entry<String, String> e : rules.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) return e.getValue();
        }
        return null;
    }
}
