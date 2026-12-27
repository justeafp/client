/* @exrn:id-exeren-core */
// cef.cpp – Implementasi sistem CEF (Chromium Embedded Framework) mobile
// Menghubungkan packet SA-MP (dari server) ke WebView Android via JNI

#include "cef.h"
#include <android/log.h>

// RakNet headers – path sesuai include dir di CMakeLists
#include <RakNet/RakClientInterface.h>
#include <RakNet/PacketPriority.h>
#include <RakNet/BitStream.h>

#define LOG_TAG "SAMPCEF"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Forward declaration – definisi ada di NetGame.cpp
extern RakClientInterface* g_rakClient;


namespace SAMPCEF {

    static const char* ownerToString(CefOwner owner) {
        switch (owner) {
            case CefOwner::OMPCEF: return "OMPCEF";
            case CefOwner::LOCAL:  return "LOCAL";
            default:               return "FA";
        }
    }

    // Referensi global ke JVM dan Java UI object
    static JavaVM*  s_javaVM  = nullptr;
    static jobject  s_javaUI  = nullptr;  // instance of ro.exerenrzsampmobile.game.ui.UI
    static jclass   s_uiClass = nullptr;

    // Method IDs (cached supaya tidak lookup berulang)
    static jmethodID s_midShowBrowser    = nullptr;
    static jmethodID s_midShowBrowserHTML= nullptr;
    static jmethodID s_midShowBrowserOwner    = nullptr;
    static jmethodID s_midShowBrowserHTMLOwner= nullptr;
    static jmethodID s_midHideBrowser   = nullptr;
    static jmethodID s_midHideBrowserId = nullptr;
    static jmethodID s_midDestroyBrowser= nullptr;
    static jmethodID s_midDestroyByOwner= nullptr;
    static jmethodID s_midSetInteractive= nullptr;
    static jmethodID s_midSetInteractiveId = nullptr;
    static jmethodID s_midExecuteJS     = nullptr;
    static jmethodID s_midUpdateData    = nullptr;

    static std::string SafeUrlForLog(const std::string& raw) {
        std::string s = raw;
        size_t q = s.find_first_of("?#");
        if (q != std::string::npos) s.erase(q);
        size_t scheme = s.find("://");
        size_t at = s.find('@');
        if (scheme != std::string::npos && at != std::string::npos && at > scheme + 3) {
            s = s.substr(0, scheme + 3) + s.substr(at + 1);
        }
        if (s.size() > 160) s = s.substr(0, 160) + "...";
        return s;
    }

    // Helper: dapatkan JNIEnv dari current thread
    static JNIEnv* GetEnv() {
        if (!s_javaVM) return nullptr;
        JNIEnv* env = nullptr;
        jint res = s_javaVM->GetEnv((void**)&env, JNI_VERSION_1_6);
        if (res == JNI_EDETACHED) {
            s_javaVM->AttachCurrentThread(&env, nullptr);
        }
        return env;
    }

    // Helper: konversi std::string ke jstring
    static jstring ToJString(JNIEnv* env, const std::string& str) {
        return env->NewStringUTF(str.c_str());
    }

    void Initialize(JNIEnv* env, jobject javaUI) {
        if (!env || !javaUI) {
            LOGE("Initialize: env or javaUI is null!");
            return;
        }

        env->GetJavaVM(&s_javaVM);
        s_javaUI  = env->NewGlobalRef(javaUI);
        jclass localCls = env->GetObjectClass(javaUI);
        s_uiClass = (jclass)env->NewGlobalRef(localCls);
        env->DeleteLocalRef(localCls);

        // Cache method IDs dengan pengecekan aman
        s_midShowBrowser     = env->GetMethodID(s_uiClass, "cefShowBrowser",
                                                "(Ljava/lang/String;Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midShowBrowserHTML = env->GetMethodID(s_uiClass, "cefShowBrowserHTML",
                                                "(Ljava/lang/String;Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midShowBrowserOwner = env->GetMethodID(s_uiClass, "cefShowBrowserOwner",
                                                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midShowBrowserHTMLOwner = env->GetMethodID(s_uiClass, "cefShowBrowserHTMLOwner",
                                                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midHideBrowser     = env->GetMethodID(s_uiClass, "cefHideBrowser", "()V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midHideBrowserId   = env->GetMethodID(s_uiClass, "cefHideBrowserId",
                                                "(Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midDestroyBrowser  = env->GetMethodID(s_uiClass, "cefDestroyBrowser",
                                                "(Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midDestroyByOwner  = env->GetMethodID(s_uiClass, "cefDestroyByOwner",
                                                "(Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midSetInteractive  = env->GetMethodID(s_uiClass, "cefSetInteractive", "(Z)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midSetInteractiveId= env->GetMethodID(s_uiClass, "cefSetInteractiveId",
                                                "(ZLjava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midExecuteJS       = env->GetMethodID(s_uiClass, "cefExecuteJS",
                                                "(Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        s_midUpdateData      = env->GetMethodID(s_uiClass, "cefUpdateData",
                                                "(Ljava/lang/String;)V");
        if (env->ExceptionCheck()) env->ExceptionClear();

        LOGI("Initialize: CEF native initialized successfully.");
    }

    void ProcessPacket(const uint8_t* data, size_t size) {
        if (!data || size < 1) return;

        RakNet::BitStream bs(const_cast<uint8_t*>(data), size, false);
        uint8_t cmdByte;
        bs.Read(cmdByte);
        CEFCommand cmd = static_cast<CEFCommand>(cmdByte);

        switch (cmd) {
            case CEFCommand::SHOW_BROWSER: {
                // Format: [cmd:1][assetPath:str][jsonData:str]
                uint16_t pathLen = 0, dataLen = 0;
                bs.Read(pathLen);
                if (pathLen > 512) { LOGE("ProcessPacket: assetPath too long"); return; }
                std::string assetPath(pathLen, '\0');
                bs.Read(assetPath.data(), pathLen);

                bs.Read(dataLen);
                if (dataLen > 16384) { LOGE("ProcessPacket: show data too large"); return; }
                std::string jsonData(dataLen, '\0');
                if (dataLen > 0) bs.Read(jsonData.data(), dataLen);

                LOGI("CEF SHOW_BROWSER: %s", SafeUrlForLog(assetPath).c_str());
                CallJavaShowBrowser(assetPath, jsonData.empty() ? "{}" : jsonData);
                break;
            }

            case CEFCommand::SHOW_HTML: {
                // Format: [cmd:1][htmlLen:2][html:...][dataLen:2][data:...]
                uint16_t htmlLen = 0, dataLen = 0;
                bs.Read(htmlLen);
                if (htmlLen > 65000) { LOGE("ProcessPacket: HTML too large"); return; }
                std::string html(htmlLen, '\0');
                bs.Read(html.data(), htmlLen);

                bs.Read(dataLen);
                if (dataLen > 16384) { LOGE("ProcessPacket: html data too large"); return; }
                std::string jsonData(dataLen, '\0');
                if (dataLen > 0) bs.Read(jsonData.data(), dataLen);

                LOGI("CEF SHOW_HTML (inline, %d bytes)", htmlLen);
                CallJavaShowHTML(html, jsonData.empty() ? "{}" : jsonData);
                break;
            }

            case CEFCommand::HIDE_BROWSER: {
                if (bs.GetNumberOfUnreadBits() >= 16) {
                    uint16_t idLen = 0;
                    bs.Read(idLen);
                    if (idLen > 0 && idLen <= 64) {
                        std::string browserId(idLen, '\0');
                        bs.Read(browserId.data(), idLen);
                        LOGI("CEF HIDE_BROWSER id=%s", browserId.c_str());
                        CallJavaHideBrowserId(browserId);
                        break;
                    }
                }
                LOGI("CEF HIDE_BROWSER (all)");
                CallJavaHideBrowser();
                break;
            }

            case CEFCommand::SET_INTERACTIVE: {
                uint8_t flag = 0;
                bs.Read(flag);
                if (bs.GetNumberOfUnreadBits() >= 16) {
                    uint16_t idLen = 0;
                    bs.Read(idLen);
                    if (idLen > 0 && idLen <= 64) {
                        std::string browserId(idLen, '\0');
                        bs.Read(browserId.data(), idLen);
                        LOGI("CEF SET_INTERACTIVE id=%s interactive=%d", browserId.c_str(), flag);
                        CallJavaSetInteractiveId(flag != 0, browserId);
                        break;
                    }
                }
                LOGI("CEF SET_INTERACTIVE interactive=%d", flag);
                CallJavaSetInteractive(flag != 0);
                break;
            }

            case CEFCommand::DESTROY_BROWSER: {
                uint16_t idLen = 0;
                bs.Read(idLen);
                if (idLen == 0 || idLen > 64) { LOGE("ProcessPacket: bad browser_id length"); return; }
                std::string browserId(idLen, '\0');
                bs.Read(browserId.data(), idLen);
                LOGI("CEF DESTROY_BROWSER id=%s", browserId.c_str());
                CallJavaDestroyBrowser(browserId);
                break;
            }

            case CEFCommand::EXECUTE_JS: {
                // Format: [cmd:1][jsLen:2][js:...]
                uint16_t jsLen = 0;
                bs.Read(jsLen);
                if (jsLen > 16384) { LOGE("ProcessPacket: JS too large"); return; }
                std::string js(jsLen, '\0');
                bs.Read(js.data(), jsLen);

                LOGI("CEF EXECUTE_JS (%d bytes)", jsLen);
                CallJavaExecuteJS(js);
                break;
            }

            case CEFCommand::UPDATE_DATA: {
                // Format: [cmd:1][dataLen:2][data:...]
                uint16_t dataLen = 0;
                bs.Read(dataLen);
                if (dataLen > 16384) { LOGE("ProcessPacket: UpdateData too large"); return; }
                std::string jsonData(dataLen, '\0');
                bs.Read(jsonData.data(), dataLen);

                CallJavaUpdateData(jsonData);
                break;
            }

            default:
                LOGE("ProcessPacket: Unknown CEF command 0x%02X", cmdByte);
                break;
        }
    }

    void SendEventToServer(const std::string& eventName, const std::string& eventData) {
        if (!g_rakClient) {
            LOGE("SendEventToServer: RakClient not available");
            return;
        }

        // Bangun packet balik ke server
        RakNet::BitStream bs;
        uint8_t packetId = PACKET_ID_CEF;
        uint8_t cmdId    = static_cast<uint8_t>(CEFCommand::TRIGGER_EVENT);

        bs.Write(packetId);
        bs.Write(cmdId);

        uint16_t nameLen = (uint16_t)eventName.size();
        uint16_t dataLen = (uint16_t)eventData.size();

        bs.Write(nameLen);
        bs.Write(eventName.data(), nameLen);
        bs.Write(dataLen);
        bs.Write(eventData.data(), dataLen);

        g_rakClient->Send(&bs, HIGH_PRIORITY, RELIABLE_ORDERED, 0);
        LOGI("SendEventToServer: '%s' (%u bytes)", eventName.c_str(), dataLen);
    }

    void OnJSEvent(JNIEnv* env, jstring jeventName, jstring jeventData) {
        if (!env || !jeventName || !jeventData) return;
        const char* eventName = env->GetStringUTFChars(jeventName, nullptr);
        const char* eventData = env->GetStringUTFChars(jeventData, nullptr);
        if (!eventName || !eventData) {
            if (eventName) env->ReleaseStringUTFChars(jeventName, eventName);
            if (eventData) env->ReleaseStringUTFChars(jeventData, eventData);
            return;
        }

        SendEventToServer(std::string(eventName), std::string(eventData));

        env->ReleaseStringUTFChars(jeventName, eventName);
        env->ReleaseStringUTFChars(jeventData, eventData);
    }

    // ===== Helper JNI calls =====

    void CallJavaShowBrowser(const std::string& assetPath, const std::string& jsonData) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midShowBrowser) return;
        jstring jPath = ToJString(env, assetPath);
        jstring jData = ToJString(env, jsonData);
        env->CallVoidMethod(s_javaUI, s_midShowBrowser, jPath, jData);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jPath);
        env->DeleteLocalRef(jData);
    }

    void CallJavaShowBrowserOwner(const std::string& assetPath, const std::string& jsonData, CefOwner owner) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midShowBrowserOwner) return;
        jstring jPath = ToJString(env, assetPath);
        jstring jData = ToJString(env, jsonData);
        jstring jOwner = ToJString(env, ownerToString(owner));
        env->CallVoidMethod(s_javaUI, s_midShowBrowserOwner, jPath, jData, jOwner);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jPath);
        env->DeleteLocalRef(jData);
        env->DeleteLocalRef(jOwner);
    }

    void CallJavaShowHTML(const std::string& html, const std::string& jsonData) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midShowBrowserHTML) return;
        jstring jHtml = ToJString(env, html);
        jstring jData = ToJString(env, jsonData);
        env->CallVoidMethod(s_javaUI, s_midShowBrowserHTML, jHtml, jData);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jHtml);
        env->DeleteLocalRef(jData);
    }

    void CallJavaShowHTMLOwner(const std::string& html, const std::string& jsonData, CefOwner owner) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midShowBrowserHTMLOwner) return;
        jstring jHtml = ToJString(env, html);
        jstring jData = ToJString(env, jsonData);
        jstring jOwner = ToJString(env, ownerToString(owner));
        env->CallVoidMethod(s_javaUI, s_midShowBrowserHTMLOwner, jHtml, jData, jOwner);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jHtml);
        env->DeleteLocalRef(jData);
        env->DeleteLocalRef(jOwner);
    }

    void CallJavaHideBrowser() {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midHideBrowser) return;
        env->CallVoidMethod(s_javaUI, s_midHideBrowser);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }

    void CallJavaHideBrowserId(const std::string& browserId) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midHideBrowserId) return;
        jstring jId = ToJString(env, browserId);
        env->CallVoidMethod(s_javaUI, s_midHideBrowserId, jId);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jId);
    }

    void CallJavaDestroyBrowser(const std::string& browserId) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midDestroyBrowser) return;
        jstring jId = ToJString(env, browserId);
        env->CallVoidMethod(s_javaUI, s_midDestroyBrowser, jId);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jId);
    }

    void CallJavaDestroyByOwner(CefOwner owner) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midDestroyByOwner) return;
        jstring jOwner = ToJString(env, ownerToString(owner));
        env->CallVoidMethod(s_javaUI, s_midDestroyByOwner, jOwner);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jOwner);
    }

    void CallJavaSetInteractive(bool interactive) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midSetInteractive) return;
        env->CallVoidMethod(s_javaUI, s_midSetInteractive, interactive ? JNI_TRUE : JNI_FALSE);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }

    void CallJavaSetInteractiveId(bool interactive, const std::string& browserId) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midSetInteractiveId) return;
        jstring jId = ToJString(env, browserId);
        env->CallVoidMethod(s_javaUI, s_midSetInteractiveId,
                            interactive ? JNI_TRUE : JNI_FALSE, jId);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jId);
    }

    void CallJavaExecuteJS(const std::string& jsCode) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midExecuteJS) return;
        jstring jCode = ToJString(env, jsCode);
        env->CallVoidMethod(s_javaUI, s_midExecuteJS, jCode);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jCode);
    }

    void CallJavaUpdateData(const std::string& jsonData) {
        JNIEnv* env = GetEnv();
        if (!env || !s_javaUI || !s_midUpdateData) return;
        jstring jData = ToJString(env, jsonData);
        env->CallVoidMethod(s_javaUI, s_midUpdateData, jData);
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(jData);
    }

} // namespace SAMPCEF
