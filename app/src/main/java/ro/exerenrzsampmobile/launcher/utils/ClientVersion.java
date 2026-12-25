package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

/**
 * Pemetaan pilihan versi klien server ke nilai protokol yang dibaca native.
 *
 * Native (`NetGame.cpp`) hanya membedakan 0xFD9 (4057, 0.3.7) dan
 * 0xFDE (4062, 0.3.DL). R5 dan R4 sama-sama memakai protokol 4057;
 * perbedaannya hanya string versi (`0.3.7` vs `0.3.7-R4`) yang dikirim di
 * ClientJoin dan dibaca `Client.cpp` dari `settings.samp_version`.
 */
public final class ClientVersion {
    public static final int R5 = 0;
    public static final int R4 = 1;
    public static final int DL = 2;

    public static final String[] LABELS = {"0.3.7 (R5)", "0.3.7-R4", "0.3.DL"};
    public static final String[] VERSION_STRINGS = {"0.3.7", "0.3.7-R4", "0.3.DL-R1"};

    private ClientVersion() {
    }

    public static int clamp(int index) {
        return (index < 0 || index >= LABELS.length) ? R5 : index;
    }

    public static boolean isDl(int index) {
        return clamp(index) == DL;
    }

    public static String label(int index) {
        return LABELS[clamp(index)];
    }

    public static String versionString(int index) {
        return VERSION_STRINGS[clamp(index)];
    }

    /**
     * Indeks versi efektif: mode DL per-server mengalahkan pilihan versi.
     */
    public static int effective(int selectedVersion, boolean protocolDl) {
        return protocolDl ? DL : clamp(selectedVersion);
    }
}
