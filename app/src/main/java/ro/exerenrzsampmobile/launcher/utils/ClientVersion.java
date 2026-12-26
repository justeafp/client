package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

/**
 * Nilai numerik indeks samp_version untuk settings.json.
 *
 * Native (`Client.cpp`) membaca int ini: 0 = 0.3.7, 1 = 0.3.7-R4, 2 = 0.3.DL.
 * Sejak Fase 2, indeks ini DITENTUKAN OTOMATIS oleh ServerProtocolResolver,
 * bukan oleh pilihan pengguna.
 */
public final class ClientVersion {
    public static final int R5 = 0;
    public static final int R4 = 1;
    public static final int DL = 2;

    private ClientVersion() {
    }

    public static int clamp(int index) {
        return (index < R5 || index > DL) ? R5 : index;
    }
}
