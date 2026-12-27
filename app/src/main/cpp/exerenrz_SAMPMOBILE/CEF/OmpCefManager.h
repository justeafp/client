#pragma once

#include <jni.h>

#include <cstdint>
#include <string>
#include <utility>
#include <vector>

namespace OmpCef {

class Manager {
public:
    static void Initialize(JNIEnv* env, jobject javaUI);
    static void Shutdown();

    // Dipanggil dari NetGame::Process() (game thread) setiap frame.
    static void Tick(const std::string& host, uint16_t port, int playerId, bool connected);

    static void SendClientEvent(int browserId, const std::string& name, const std::string& argsJson);
    static void RequestFiles(const std::vector<std::pair<std::string, std::string>>& files);
    static void SendDownloadComplete();
};

} // namespace OmpCef
