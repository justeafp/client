/* @exrn:id-exeren-core */
// cef.h – Header untuk sistem CEF (Chromium Embedded Framework) mobile
// Digunakan native engine SA-MP untuk mengirim perintah ke Android WebView
// via JNI. Packet ID: 0xFA (CEF_PACKET)

#pragma once

#include <string>
#include <jni.h>

namespace SAMPCEF {

    // ID packet custom yang digunakan untuk komunikasi server <-> klien
    // Harus sama dengan yang di samp_cef.inc (server side)
    static constexpr uint8_t PACKET_ID_CEF = 0xFA;

    // Sub-command di dalam packet CEF
    enum class CEFCommand : uint8_t {
        SHOW_BROWSER    = 0x01, // Tampilkan browser dari URL http(s) atau asset lama
        SHOW_HTML       = 0x02, // Tampilkan browser dari HTML string langsung
        HIDE_BROWSER    = 0x03, // Sembunyikan browser (opsional diikuti browser_id)
        EXECUTE_JS      = 0x04, // Eksekusi JS di browser aktif
        UPDATE_DATA     = 0x05, // Update window.sampData tanpa reload
        TRIGGER_EVENT   = 0x06, // Event dari klien ke server (response)
        SET_INTERACTIVE = 0x07, // Atur fokus/input (opsional diikuti browser_id)
        DESTROY_BROWSER = 0x08, // Hancurkan browser berdasarkan browser_id
    };

    /**
     * Inisialisasi sistem CEF - simpan referensi JVM dan class CEFManager
     * Dipanggil sekali saat library dimuat
     */
    void Initialize(JNIEnv* env, jobject javaUI);

    /**
     * Proses packet CEF yang diterima dari server
     * @param data  pointer ke data packet (setelah packet ID)
     * @param size  ukuran data dalam byte
     */
    void ProcessPacket(const uint8_t* data, size_t size);

    /**
     * Kirim event dari JS browser ke server SA-MP
     * Dipanggil dari JNI ketika JS memanggil window.SampCEF.triggerEvent()
     */
    void SendEventToServer(const std::string& eventName, const std::string& eventData);

    /**
     * Dipanggil dari UI.java via JNI saat browser trigger event
     * (callback dari CEFBrowser.Listener.onCEFEvent)
     */
    void OnJSEvent(JNIEnv* env, jstring eventName, jstring eventData);

    // --- Helper untuk panggil method Java dari native ---
    void CallJavaShowBrowser(const std::string& assetPath, const std::string& jsonData);
    void CallJavaShowHTML(const std::string& html, const std::string& jsonData);
    void CallJavaHideBrowser();
    void CallJavaHideBrowserId(const std::string& browserId);
    void CallJavaDestroyBrowser(const std::string& browserId);
    void CallJavaSetInteractive(bool interactive);
    void CallJavaSetInteractiveId(bool interactive, const std::string& browserId);
    void CallJavaExecuteJS(const std::string& jsCode);
    void CallJavaUpdateData(const std::string& jsonData);

} // namespace SAMPCEF
