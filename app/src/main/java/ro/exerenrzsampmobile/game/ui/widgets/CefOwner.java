package ro.exerenrzsampmobile.game.ui.widgets;
/* @exrn:id-exeren-core */

/**
 * Pemilik (owner) sebuah browser CEF. Menentukan asal/perintah yang boleh
 * mengendalikan browser dan bagaimana ID di-namespace agar tidak bertabrakan.
 *
 * - FA        : jalur legacy ExSAMP, paket custom 0xFA over RakNet (WebView).
 * - OMPCEF    : jalur omp-cef/nova-cef, transport UDP+KCP+libsodium (port game+2).
 * - LOCAL     : browser yang dibuat klien sendiri (loader/downloader internal).
 */
public enum CefOwner {
    FA("fa"),
    OMPCEF("omp"),
    LOCAL("local");

    private final String prefix;

    CefOwner(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }

    /**
     * Ubah ID mentah dari server menjadi ID internal ber-namespace.
     * OMPCEF memakai prefix "omp.<id>" agar tidak bentrok dengan jalur FA.
     * FA dan LOCAL memakai ID apa adanya (sudah divalidasi).
     */
    public String namespace(String rawId) {
        String base = rawId == null ? "" : rawId.trim();
        if (this == OMPCEF) {
            return prefix + "." + base;
        }
        return base;
    }
}
