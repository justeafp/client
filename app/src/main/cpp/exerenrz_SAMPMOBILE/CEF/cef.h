/* @exrn:id-exeren-core */
// cef.h – Header untuk sistem CEF (Chromium Embedded Framework) mobile
// Digunakan native engine SA-MP untuk mengirim perintah ke Android WebView
// via JNI. Packet ID: 0xFA (CEF_PACKET)

#pragma once

#include <string>
#include <jni.h>
#include <cstdint>

namespace SAMPCEF {

    static constexpr uint8_t PACKET_ID_CEF = 0xFA;

    enum class CefOwner : uint8_t {
        FA       = 0,
        OMPCEF   = 1,
        LOCAL    = 2,
    };

    enum class CEFCommand : uint8_t {
        SHOW_BROWSER    = 0x01,
        SHOW_HTML       = 0x02,
        HIDE_BROWSER    = 0x03,
        EXECUTE_JS      = 0x04,
        UPDATE_DATA     = 0x05,
        TRIGGER_EVENT   = 0x06,
        SET_INTERACTIVE = 0x07,
        DESTROY_BROWSER = 0x08,
    };

    void Initialize(JNIEnv* env, jobject javaUI);
    void ProcessPacket(const uint8_t* data, size_t size);
    void SendEventToServer(const std::string& eventName, const std::string& eventData);
    void OnJSEvent(JNIEnv* env, jstring eventName, jstring eventData);

    void CallJavaShowBrowser(const std::string& assetPath, const std::string& jsonData);
    void CallJavaShowBrowserOwner(const std::string& assetPath, const std::string& jsonData, CefOwner owner);
    void CallJavaShowHTML(const std::string& html, const std::string& jsonData);
    void CallJavaShowHTMLOwner(const std::string& html, const std::string& jsonData, CefOwner owner);
    void CallJavaHideBrowser();
    void CallJavaHideBrowserId(const std::string& browserId);
    void CallJavaDestroyBrowser(const std::string& browserId);
    void CallJavaDestroyByOwner(CefOwner owner);
    void CallJavaSetInteractive(bool interactive);
    void CallJavaSetInteractiveId(bool interactive, const std::string& browserId);
    void CallJavaExecuteJS(const std::string& jsCode);
    void CallJavaUpdateData(const std::string& jsonData);

} // namespace SAMPCEF
