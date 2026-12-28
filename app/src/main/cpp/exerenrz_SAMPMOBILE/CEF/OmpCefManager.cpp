#include "OmpCefManager.h"

#include <android/log.h>
#include <cstdio>
#include <cstring>
#include <map>
#include <mutex>
#include <string>
#include <vector>

#include <rapidjson/document.h>
#include <rapidjson/stringbuffer.h>
#include <rapidjson/writer.h>
#include <spdlog/spdlog.h>

#include "OmpCefCrypto.h"
#include "OmpCefProtocol.h"
#include "OmpCefTransport.h"
#include "cef.h"

#define OMPCEF_LOG_TAG "OMPCEF"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, OMPCEF_LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, OMPCEF_LOG_TAG, __VA_ARGS__)

static constexpr uint16_t kCefPortOffset = 2;

namespace OmpCef {

namespace {

struct BrowserInfo {
    std::string url;
    std::string jsonData;
};

Transport g_transport;
bool g_initialized = false;

JavaVM* g_vm = nullptr;
jobject g_ui = nullptr;
jmethodID g_midOnSessionStarted = nullptr;
jmethodID g_midOnServerConfig = nullptr;
jmethodID g_midOnFileData = nullptr;
jmethodID g_midOnSessionEnded = nullptr;
jmethodID g_midDispatchEvent = nullptr;

bool g_want_session = false;
std::string g_host;
uint16_t g_port = 0;
int g_player_id = -1;

std::mutex g_host_mutex;
std::string g_cur_host;
uint16_t g_cur_port = 0;

std::mutex g_browsers_mutex;
std::map<int, BrowserInfo> g_browsers;

JNIEnv* GetEnv() {
    if (!g_vm) return nullptr;
    JNIEnv* env = nullptr;
    jint res = g_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (res == JNI_EDETACHED) {
        g_vm->AttachCurrentThread(&env, nullptr);
    }
    return env;
}

jstring ToJString(JNIEnv* env, const std::string& s) {
    return env->NewStringUTF(s.c_str());
}

std::string FromJString(JNIEnv* env, jstring s) {
    if (!env || !s) return {};
    const char* chars = env->GetStringUTFChars(s, nullptr);
    if (!chars) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(s, chars);
    return out;
}

std::string ArgsToJson(const std::vector<Argument>& args) {
    rapidjson::StringBuffer sb;
    rapidjson::Writer<rapidjson::StringBuffer> writer(sb);
    writer.StartArray();
    for (const auto& a : args) {
        switch (a.type) {
            case ArgumentType::String:
                writer.String(a.stringValue.c_str(), static_cast<rapidjson::SizeType>(a.stringValue.size()));
                break;
            case ArgumentType::Integer:
                writer.Int(a.intValue);
                break;
            case ArgumentType::Float:
                writer.Double(static_cast<double>(a.floatValue));
                break;
            case ArgumentType::Bool:
                writer.Bool(a.boolValue);
                break;
        }
    }
    writer.EndArray();
    return std::string(sb.GetString(), sb.GetSize());
}

int arg_int(const EmitEventPacket& ev, size_t idx, int fallback = 0) {
    if (idx >= ev.args.size()) return fallback;
    const auto& a = ev.args[idx];
    if (a.type == ArgumentType::Integer) return a.intValue;
    if (a.type == ArgumentType::Float) return static_cast<int>(a.floatValue);
    if (a.type == ArgumentType::Bool) return a.boolValue ? 1 : 0;
    return fallback;
}

bool arg_bool(const EmitEventPacket& ev, size_t idx, bool fallback = false) {
    if (idx >= ev.args.size()) return fallback;
    const auto& a = ev.args[idx];
    if (a.type == ArgumentType::Bool) return a.boolValue;
    if (a.type == ArgumentType::Integer) return a.intValue != 0;
    return fallback;
}

std::string arg_string(const EmitEventPacket& ev, size_t idx) {
    if (idx >= ev.args.size()) return {};
    const auto& a = ev.args[idx];
    if (a.type == ArgumentType::String) return a.stringValue;
    return {};
}

std::string browser_key(int id) {
    return "omp." + std::to_string(id);
}

void on_session_active(bool active) {
    if (active) {
        std::lock_guard<std::mutex> lock(g_browsers_mutex);
        g_browsers.clear();
        return;
    }
    {
        std::lock_guard<std::mutex> lock(g_browsers_mutex);
        g_browsers.clear();
    }
    JNIEnv* env = GetEnv();
    if (env && g_ui && g_midOnSessionEnded) {
        env->CallVoidMethod(g_ui, g_midOnSessionEnded);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }
    SAMPCEF::CallJavaDestroyByOwner(SAMPCEF::CefOwner::OMPCEF);
}

void handle_server_event(const EmitEventPacket& ev) {
    const std::string& name = ev.name;

    if (name == "CreateBrowser") {
        if (ev.args.size() < 4) return;
        int id = arg_int(ev, 0);
        std::string url = arg_string(ev, 1);
        bool focused = arg_bool(ev, 2);
        bool controls_chat = arg_bool(ev, 3);
        rapidjson::StringBuffer sb;
        rapidjson::Writer<rapidjson::StringBuffer> w(sb);
        w.StartObject();
        w.Key("browser_id");
        std::string idStr = std::to_string(id);
        w.String(idStr.c_str(), static_cast<rapidjson::SizeType>(idStr.size()));
        w.Key("focused");
        w.Bool(focused);
        w.Key("interactive");
        w.Bool(focused);
        w.Key("controls_chat");
        w.Bool(controls_chat);
        w.EndObject();
        std::string json(sb.GetString(), sb.GetSize());
        {
            std::lock_guard<std::mutex> lock(g_browsers_mutex);
            g_browsers[id] = BrowserInfo{url, json};
        }
        spdlog::info("[EXSAMP-CEF] browser create id={} focused={} controls_chat={}", id, focused, controls_chat);
        SAMPCEF::CallJavaShowBrowserOwner(url, json, SAMPCEF::CefOwner::OMPCEF);
    } else if (name == "CreateWorldBrowser") {
        if (ev.args.size() < 5) return;
        int id = arg_int(ev, 0);
        std::string url = arg_string(ev, 1);
        std::string json = "{\"browser_id\":\"" + std::to_string(id) + "\",\"focused\":false,\"interactive\":false}";
        {
            std::lock_guard<std::mutex> lock(g_browsers_mutex);
            g_browsers[id] = BrowserInfo{url, json};
        }
        spdlog::info("[EXSAMP-CEF] browser create_world id={} (overlay fallback)", id);
        LOGI("CreateWorldBrowser id=%d dipetakan ke overlay WebView (render tekstur dunia belum didukung)", id);
        SAMPCEF::CallJavaShowBrowserOwner(url, json, SAMPCEF::CefOwner::OMPCEF);
    } else if (name == "CreateWorld2DBrowser") {
        if (ev.args.size() < 10) return;
        int id = arg_int(ev, 0);
        std::string url = arg_string(ev, 1);
        std::string json = "{\"browser_id\":\"" + std::to_string(id) + "\",\"focused\":false,\"interactive\":false}";
        {
            std::lock_guard<std::mutex> lock(g_browsers_mutex);
            g_browsers[id] = BrowserInfo{url, json};
        }
        spdlog::info("[EXSAMP-CEF] browser create_world2d id={} (overlay fallback)", id);
        LOGI("CreateWorld2DBrowser id=%d dipetakan ke overlay WebView (posisi dunia belum didukung)", id);
        SAMPCEF::CallJavaShowBrowserOwner(url, json, SAMPCEF::CefOwner::OMPCEF);
    } else if (name == "SetBrowserVisible") {
        if (ev.args.size() < 2) return;
        int id = arg_int(ev, 0);
        bool visible = arg_bool(ev, 1);
        BrowserInfo info;
        bool found = false;
        {
            std::lock_guard<std::mutex> lock(g_browsers_mutex);
            auto it = g_browsers.find(id);
            if (it != g_browsers.end()) {
                info = it->second;
                found = true;
            }
        }
        spdlog::info("[EXSAMP-CEF] browser visible id={} visible={} found={}", id, visible, found);
        if (visible) {
            if (found) SAMPCEF::CallJavaShowBrowserOwner(info.url, info.jsonData, SAMPCEF::CefOwner::OMPCEF);
        } else {
            SAMPCEF::CallJavaHideBrowserId(browser_key(id));
        }
    } else if (name == "DestroyBrowser") {
        if (ev.args.empty()) return;
        int id = arg_int(ev, 0);
        {
            std::lock_guard<std::mutex> lock(g_browsers_mutex);
            g_browsers.erase(id);
        }
        spdlog::info("[EXSAMP-CEF] browser destroy id={}", id);
        SAMPCEF::CallJavaDestroyBrowser(browser_key(id));
    } else if (name == "ReloadBrowser") {
        if (ev.args.size() < 2) return;
        int id = arg_int(ev, 0);
        BrowserInfo info;
        bool found = false;
        {
            std::lock_guard<std::mutex> lock(g_browsers_mutex);
            auto it = g_browsers.find(id);
            if (it != g_browsers.end()) {
                info = it->second;
                found = true;
            }
        }
        spdlog::info("[EXSAMP-CEF] browser reload id={} found={}", id, found);
        if (found) SAMPCEF::CallJavaShowBrowserOwner(info.url, info.jsonData, SAMPCEF::CefOwner::OMPCEF);
    } else if (name == "FocusBrowser") {
        if (ev.args.size() < 2) return;
        int id = arg_int(ev, 0);
        bool toggle = arg_bool(ev, 1);
        spdlog::info("[EXSAMP-CEF] browser focus id={} interactive={}", id, toggle);
        SAMPCEF::CallJavaSetInteractiveId(toggle, browser_key(id));
    } else if (name == "LoadUrl") {
        if (ev.args.size() < 2) return;
        int id = arg_int(ev, 0);
        std::string url = arg_string(ev, 1);
        spdlog::info("[EXSAMP-CEF] browser load_url id={}", id);
        BrowserInfo info;
        bool found = false;
        {
            std::lock_guard<std::mutex> lock(g_browsers_mutex);
            auto it = g_browsers.find(id);
            if (it != g_browsers.end()) {
                it->second.url = url;
                info = it->second;
                found = true;
            }
        }
        if (found) SAMPCEF::CallJavaShowBrowserOwner(info.url, info.jsonData, SAMPCEF::CefOwner::OMPCEF);
    } else if (name == "EmitEvent" || name == "EmitBrowserEvent") {
        // tidak umum dari server; abaikan
    } else {
        spdlog::debug("[EXSAMP-CEF] event server '{}' belum dipetakan ke renderer mobile", name);
    }
}

void on_packet(const Packet& packet) {
    switch (packet.type) {
        case PacketType::JoinResponse: {
            std::string host;
            uint16_t port = 0;
            {
                std::lock_guard<std::mutex> lock(g_host_mutex);
                host = g_cur_host;
                port = g_cur_port;
            }
            spdlog::info("[EXSAMP-CEF] handshake state=connected host={} game_port={}", host, port);
            JNIEnv* env = GetEnv();
            if (env && g_ui && g_midOnSessionStarted) {
                jstring jHost = ToJString(env, host);
                jstring jManifest = ToJString(env, packet.join_response.manifest_json);
                env->CallVoidMethod(g_ui, g_midOnSessionStarted, jHost, static_cast<jint>(port), jManifest);
                if (env->ExceptionCheck()) env->ExceptionClear();
                env->DeleteLocalRef(jHost);
                env->DeleteLocalRef(jManifest);
            }
            break;
        }
        case PacketType::ServerConfig: {
            JNIEnv* env = GetEnv();
            if (env && g_ui && g_midOnServerConfig) {
                const auto& key = packet.server_config.master_resource_key;
                jbyteArray arr = env->NewByteArray(static_cast<jsize>(key.size()));
                if (arr) {
                    if (!key.empty()) {
                        env->SetByteArrayRegion(arr, 0, static_cast<jsize>(key.size()),
                                                reinterpret_cast<const jbyte*>(key.data()));
                    }
                    env->CallVoidMethod(g_ui, g_midOnServerConfig, arr);
                    if (env->ExceptionCheck()) env->ExceptionClear();
                    env->DeleteLocalRef(arr);
                }
            }
            break;
        }
        case PacketType::FileData: {
            JNIEnv* env = GetEnv();
            if (env && g_ui && g_midOnFileData) {
                const auto& fd = packet.file_data;
                jstring jRes = ToJString(env, fd.resourceName);
                jstring jPath = ToJString(env, fd.relativePath);
                jstring jHash = ToJString(env, fd.fileHash);
                jbyteArray arr = env->NewByteArray(static_cast<jsize>(fd.data.size()));
                if (arr && !fd.data.empty()) {
                    env->SetByteArrayRegion(arr, 0, static_cast<jsize>(fd.data.size()),
                                            reinterpret_cast<const jbyte*>(fd.data.data()));
                }
                env->CallVoidMethod(g_ui, g_midOnFileData, jRes, jPath, jHash,
                                    static_cast<jint>(fd.chunkIndex), static_cast<jint>(fd.totalChunks), arr);
                if (env->ExceptionCheck()) env->ExceptionClear();
                env->DeleteLocalRef(jRes);
                env->DeleteLocalRef(jPath);
                env->DeleteLocalRef(jHash);
                if (arr) env->DeleteLocalRef(arr);
            }
            break;
        }
        case PacketType::EmitEvent:
            handle_server_event(packet.emit);
            break;
        case PacketType::EmitBrowserEvent: {
            JNIEnv* env = GetEnv();
            if (env && g_ui && g_midDispatchEvent) {
                std::string key = browser_key(packet.emit.browserId);
                std::string argsJson = ArgsToJson(packet.emit.args);
                jstring jId = ToJString(env, key);
                jstring jName = ToJString(env, packet.emit.name);
                jstring jArgs = ToJString(env, argsJson);
                env->CallVoidMethod(g_ui, g_midDispatchEvent, jId, jName, jArgs);
                if (env->ExceptionCheck()) env->ExceptionClear();
                env->DeleteLocalRef(jId);
                env->DeleteLocalRef(jName);
                env->DeleteLocalRef(jArgs);
            }
            break;
        }
        default:
            break;
    }
}

} // namespace

void Manager::Initialize(JNIEnv* env, jobject javaUI) {
    if (!env || !javaUI) return;
    if (g_initialized) return;

    if (!InitCrypto()) {
        LOGE("sodium_init gagal; OMPCEF dinonaktifkan");
        return;
    }

    env->GetJavaVM(&g_vm);
    g_ui = env->NewGlobalRef(javaUI);
    jclass cls = env->GetObjectClass(javaUI);

    g_midOnSessionStarted = env->GetMethodID(cls, "ompCefOnSessionStarted",
                                             "(Ljava/lang/String;ILjava/lang/String;)V");
    if (env->ExceptionCheck()) env->ExceptionClear();
    g_midOnServerConfig = env->GetMethodID(cls, "ompCefOnServerConfig", "([B)V");
    if (env->ExceptionCheck()) env->ExceptionClear();
    g_midOnFileData = env->GetMethodID(cls, "ompCefOnFileData",
                                       "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;II[B)V");
    if (env->ExceptionCheck()) env->ExceptionClear();
    g_midOnSessionEnded = env->GetMethodID(cls, "ompCefOnSessionEnded", "()V");
    if (env->ExceptionCheck()) env->ExceptionClear();
    g_midDispatchEvent = env->GetMethodID(cls, "cefDispatchEvent",
                                          "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    if (env->ExceptionCheck()) env->ExceptionClear();
    env->DeleteLocalRef(cls);

    if (!g_midOnSessionStarted || !g_midOnServerConfig || !g_midOnFileData ||
        !g_midOnSessionEnded || !g_midDispatchEvent) {
        LOGE("Method OMPCEF di UI tidak lengkap; OMPCEF dinonaktifkan");
        env->DeleteGlobalRef(g_ui);
        g_ui = nullptr;
        return;
    }

    g_transport.SetPacketHandler(on_packet);
    g_transport.SetSessionHandler(on_session_active);
    g_initialized = true;
    spdlog::info("[EXSAMP-CEF] family=omp-cef manager initialized");
}

void Manager::Shutdown() {
    if (!g_initialized) return;
    g_transport.Shutdown();
    g_initialized = false;
    g_want_session = false;
}

void Manager::Tick(const std::string& host, uint16_t port, int playerId, bool connected) {
    if (!g_initialized) return;

    if (!connected || playerId < 0 || port == 0 || host.empty()) {
        if (g_want_session) {
            spdlog::info("[EXSAMP-CEF] session reset (disconnected or invalid params)");
            g_want_session = false;
            g_transport.Disconnect();
        }
        g_transport.ResetNonCef();
        return;
    }

    if (port > 65533) {
        if (g_want_session) {
            g_want_session = false;
            g_transport.Disconnect();
        }
        spdlog::warn("[EXSAMP-CEF] invalid game port {} (cef port {} out of range)", port, static_cast<int>(port) + kCefPortOffset);
        return;
    }

    if (g_want_session) {
        if (host != g_host || port != g_port || playerId != g_player_id) {
            spdlog::info("[EXSAMP-CEF] session reset (server or player changed)");
            g_transport.Disconnect();
            g_want_session = false;
            g_transport.ResetNonCef();
        } else {
            return;
        }
    }

    const uint16_t cefPort = static_cast<uint16_t>(port + kCefPortOffset);
    g_host = host;
    g_port = port;
    g_player_id = playerId;
    {
        std::lock_guard<std::mutex> lock(g_host_mutex);
        g_cur_host = host;
        g_cur_port = port;
    }
    spdlog::info("[EXSAMP-CEF] family=omp-cef host={} game_port={} cef_port={} player={}", host, port, cefPort, playerId);
    g_want_session = g_transport.Connect(playerId, host, cefPort);
}

void Manager::SendClientEvent(int browserId, const std::string& name, const std::string& argsJson) {
    if (!g_initialized) return;
    Packet pkt;
    pkt.type = PacketType::ClientEmitEvent;
    pkt.emit.browserId = browserId;
    pkt.emit.name = name;

    rapidjson::Document doc;
    doc.Parse(argsJson.c_str());
    if (!doc.HasParseError() && doc.IsArray()) {
        for (const auto& v : doc.GetArray()) {
            if (v.IsBool()) {
                pkt.emit.args.emplace_back(v.GetBool());
            } else if (v.IsInt()) {
                pkt.emit.args.emplace_back(v.GetInt());
            } else if (v.IsNumber()) {
                pkt.emit.args.emplace_back(static_cast<float>(v.GetDouble()));
            } else if (v.IsString()) {
                pkt.emit.args.emplace_back(std::string(v.GetString(), v.GetStringLength()));
            }
        }
    }
    g_transport.SendPacket(pkt);
}

void Manager::RequestFiles(const std::vector<std::pair<std::string, std::string>>& files) {
    if (!g_initialized) return;
    Packet pkt;
    pkt.type = PacketType::RequestFiles;
    pkt.request_files.files = files;
    g_transport.SendPacket(pkt);
}

void Manager::SendDownloadComplete() {
    if (!g_initialized) return;
    Packet pkt;
    pkt.type = PacketType::DownloadComplete;
    g_transport.SendPacket(pkt);
}

} // namespace OmpCef

extern "C" JNIEXPORT void JNICALL
Java_ro_exerenrzsampmobile_game_ui_UI_ompCefRequestFiles(JNIEnv* env, jobject /*thiz*/,
                                                         jobjectArray jResources, jobjectArray jPaths) {
    if (!env || !jResources || !jPaths) return;
    jsize count = env->GetArrayLength(jResources);
    jsize pathCount = env->GetArrayLength(jPaths);
    if (pathCount < count) count = pathCount;

    std::vector<std::pair<std::string, std::string>> files;
    files.reserve(static_cast<size_t>(count));
    for (jsize i = 0; i < count; ++i) {
        jstring jRes = static_cast<jstring>(env->GetObjectArrayElement(jResources, i));
        jstring jPath = static_cast<jstring>(env->GetObjectArrayElement(jPaths, i));
        std::string res, path;
        if (jRes) {
            const char* c = env->GetStringUTFChars(jRes, nullptr);
            if (c) { res = c; env->ReleaseStringUTFChars(jRes, c); }
            env->DeleteLocalRef(jRes);
        }
        if (jPath) {
            const char* c = env->GetStringUTFChars(jPath, nullptr);
            if (c) { path = c; env->ReleaseStringUTFChars(jPath, c); }
            env->DeleteLocalRef(jPath);
        }
        if (!res.empty() && !path.empty()) {
            files.emplace_back(std::move(res), std::move(path));
        }
    }
    OmpCef::Manager::RequestFiles(files);
}

extern "C" JNIEXPORT void JNICALL
Java_ro_exerenrzsampmobile_game_ui_UI_ompCefSendDownloadComplete(JNIEnv* /*env*/, jobject /*thiz*/) {
    OmpCef::Manager::SendDownloadComplete();
}

extern "C" JNIEXPORT void JNICALL
Java_ro_exerenrzsampmobile_game_ui_UI_ompCefSendClientEvent(JNIEnv* env, jobject /*thiz*/,
                                                            jint browserId, jstring jName, jstring jArgs) {
    if (!env) return;
    std::string name;
    std::string args;
    if (jName) {
        const char* c = env->GetStringUTFChars(jName, nullptr);
        if (c) { name = c; env->ReleaseStringUTFChars(jName, c); }
    }
    if (jArgs) {
        const char* c = env->GetStringUTFChars(jArgs, nullptr);
        if (c) { args = c; env->ReleaseStringUTFChars(jArgs, c); }
    }
    OmpCef::Manager::SendClientEvent(static_cast<int>(browserId), name, args);
}
