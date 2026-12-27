#pragma once

#include <cstdint>
#include <cstring>
#include <string>
#include <utility>
#include <vector>

namespace OmpCef {

// Wire protocol omp-cef (src/shared/packet.hpp, packet-serializer.hpp, version.hpp).
static constexpr uint32_t kMaxCookieBytes = 64;
static constexpr uint32_t kMaxPublicKeyBytes = 32;
static constexpr uint32_t kMaxResourceKeyBytes = 64;
static constexpr uint32_t kMaxFileChunkBytes = 64 * 1024;
static constexpr uint16_t kMaxStringBytes = 4096;
static constexpr uint32_t kPluginVersionU32 = (uint32_t(1) << 24) | (uint32_t(4) << 16) | (uint32_t(2) << 8) | 0u;

enum class PacketType : uint8_t {
    RequestJoin = 0,
    HandshakeChallenge = 1,
    HandshakeFinalize = 2,
    JoinResponse = 3,
    ServerConfig = 4,
    RequestFiles = 5,
    FileData = 6,
    DownloadComplete = 7,
    PressKey = 8,
    EmitEvent = 9,
    EmitBrowserEvent = 10,
    ClientEmitEvent = 11,
};

enum class ArgumentType : uint8_t {
    String = 0,
    Integer = 1,
    Float = 2,
    Bool = 3,
};

struct Argument {
    ArgumentType type = ArgumentType::Integer;
    std::string stringValue;
    int intValue = 0;
    float floatValue = 0.0f;
    bool boolValue = false;

    Argument() = default;
    explicit Argument(const std::string& v) : type(ArgumentType::String), stringValue(v) {}
    explicit Argument(const char* v) : type(ArgumentType::String), stringValue(v ? v : "") {}
    explicit Argument(int v) : type(ArgumentType::Integer), intValue(v) {}
    explicit Argument(float v) : type(ArgumentType::Float), floatValue(v) {}
    explicit Argument(bool v) : type(ArgumentType::Bool), boolValue(v) {}
};

struct RequestJoinPacket {
    int32_t playerid = -1;
    uint32_t client_version = 0;
};

struct HandshakeChallengePacket {
    std::vector<uint8_t> cookie;
    std::vector<uint8_t> server_public_key;
};

struct HandshakeFinalizePacket {
    std::vector<uint8_t> cookie;
    std::vector<uint8_t> client_public_key;
};

struct JoinResponsePacket {
    bool accepted = false;
    uint32_t kcp_conv_id = 0;
    std::string manifest_json;
    uint8_t reject_reason = 0;
    uint32_t server_version = 0;
    uint32_t client_version = 0;
    std::string message;
};

struct ServerConfigPacket {
    std::vector<uint8_t> master_resource_key;
    bool resources_loader_ui = false;
};

struct RequestFilesPacket {
    std::vector<std::pair<std::string, std::string>> files;
};

struct FileDataPacket {
    std::string resourceName;
    std::string relativePath;
    std::string fileHash;
    uint32_t chunkIndex = 0;
    uint32_t totalChunks = 0;
    std::vector<uint8_t> data;
};

struct EmitEventPacket {
    int32_t browserId = 0;
    std::string name;
    std::vector<Argument> args;
};

struct Packet {
    PacketType type = PacketType::RequestJoin;
    RequestJoinPacket request_join;
    HandshakeChallengePacket challenge;
    HandshakeFinalizePacket finalize;
    JoinResponsePacket join_response;
    ServerConfigPacket server_config;
    RequestFilesPacket request_files;
    FileDataPacket file_data;
    EmitEventPacket emit;
};

class Writer {
public:
    std::vector<uint8_t> data;

    void put_u8(uint8_t v) { data.push_back(v); }

    void put_u16(uint16_t v) {
        uint8_t b[2] = { uint8_t(v & 0xFF), uint8_t((v >> 8) & 0xFF) };
        data.insert(data.end(), b, b + 2);
    }

    void put_u32(uint32_t v) {
        uint8_t b[4] = { uint8_t(v & 0xFF), uint8_t((v >> 8) & 0xFF), uint8_t((v >> 16) & 0xFF), uint8_t((v >> 24) & 0xFF) };
        data.insert(data.end(), b, b + 4);
    }

    void put_i32(int32_t v) { put_u32(static_cast<uint32_t>(v)); }

    void put_f32(float v) {
        uint32_t bits = 0;
        std::memcpy(&bits, &v, sizeof(bits));
        put_u32(bits);
    }

    void put_string(const std::string& s) {
        uint16_t length = static_cast<uint16_t>(s.size() > kMaxStringBytes ? kMaxStringBytes : s.size());
        put_u16(length);
        data.insert(data.end(), s.begin(), s.begin() + length);
    }

    void put_bytes(const std::vector<uint8_t>& b) {
        put_u32(static_cast<uint32_t>(b.size()));
        data.insert(data.end(), b.begin(), b.end());
    }
};

class Reader {
public:
    const uint8_t* ptr = nullptr;
    size_t size = 0;
    size_t pos = 0;

    Reader(const uint8_t* p, size_t n) : ptr(p), size(n) {}

    size_t remaining() const { return pos <= size ? size - pos : 0; }

    bool get_u8(uint8_t& v) {
        if (remaining() < 1) return false;
        v = ptr[pos++];
        return true;
    }

    bool get_u16(uint16_t& v) {
        if (remaining() < 2) return false;
        v = uint16_t(ptr[pos]) | (uint16_t(ptr[pos + 1]) << 8);
        pos += 2;
        return true;
    }

    bool get_u32(uint32_t& v) {
        if (remaining() < 4) return false;
        v = uint32_t(ptr[pos]) | (uint32_t(ptr[pos + 1]) << 8) | (uint32_t(ptr[pos + 2]) << 16) | (uint32_t(ptr[pos + 3]) << 24);
        pos += 4;
        return true;
    }

    bool get_i32(int32_t& v) {
        uint32_t u = 0;
        if (!get_u32(u)) return false;
        v = static_cast<int32_t>(u);
        return true;
    }

    bool get_f32(float& v) {
        uint32_t u = 0;
        if (!get_u32(u)) return false;
        std::memcpy(&v, &u, sizeof(v));
        return true;
    }

    bool get_string(std::string& out) {
        uint16_t length = 0;
        if (!get_u16(length)) return false;
        if (length > remaining()) return false;
        out.assign(reinterpret_cast<const char*>(ptr + pos), length);
        pos += length;
        return true;
    }

    bool get_bytes(std::vector<uint8_t>& out, uint32_t maxLength) {
        uint32_t length = 0;
        if (!get_u32(length)) return false;
        if (length > maxLength || length > remaining()) return false;
        out.assign(ptr + pos, ptr + pos + length);
        pos += length;
        return true;
    }
};

inline void write_emit(Writer& w, const EmitEventPacket& arg) {
    w.put_i32(arg.browserId);
    w.put_string(arg.name);
    uint8_t count = static_cast<uint8_t>(arg.args.size() > 255 ? 255 : arg.args.size());
    w.put_u8(count);
    for (uint8_t i = 0; i < count; ++i) {
        const Argument& a = arg.args[i];
        w.put_u8(static_cast<uint8_t>(a.type));
        switch (a.type) {
            case ArgumentType::String: w.put_string(a.stringValue); break;
            case ArgumentType::Integer: w.put_i32(a.intValue); break;
            case ArgumentType::Float: w.put_f32(a.floatValue); break;
            case ArgumentType::Bool: w.put_u8(a.boolValue ? 1 : 0); break;
        }
    }
}

inline bool read_emit(Reader& r, EmitEventPacket& out) {
    if (!r.get_i32(out.browserId)) return false;
    if (!r.get_string(out.name)) return false;
    uint8_t count = 0;
    if (!r.get_u8(count)) return false;
    out.args.clear();
    out.args.reserve(count);
    for (uint8_t i = 0; i < count; ++i) {
        uint8_t type = 0;
        if (!r.get_u8(type)) return false;
        Argument a;
        a.type = static_cast<ArgumentType>(type);
        switch (a.type) {
            case ArgumentType::String:
                if (!r.get_string(a.stringValue)) return false;
                break;
            case ArgumentType::Integer:
                if (!r.get_i32(a.intValue)) return false;
                break;
            case ArgumentType::Float:
                if (!r.get_f32(a.floatValue)) return false;
                break;
            case ArgumentType::Bool: {
                uint8_t b = 0;
                if (!r.get_u8(b)) return false;
                a.boolValue = b != 0;
                break;
            }
            default:
                return false;
        }
        out.args.push_back(std::move(a));
    }
    return true;
}

inline std::vector<uint8_t> SerializePacket(const Packet& packet) {
    Writer w;
    w.put_u8(static_cast<uint8_t>(packet.type));
    switch (packet.type) {
        case PacketType::RequestJoin:
            w.put_i32(packet.request_join.playerid);
            w.put_u32(packet.request_join.client_version);
            break;
        case PacketType::HandshakeChallenge:
            w.put_bytes(packet.challenge.cookie);
            w.put_bytes(packet.challenge.server_public_key);
            break;
        case PacketType::HandshakeFinalize:
            w.put_bytes(packet.finalize.cookie);
            w.put_bytes(packet.finalize.client_public_key);
            break;
        case PacketType::JoinResponse: {
            const auto& p = packet.join_response;
            w.put_u8(p.accepted ? 1 : 0);
            w.put_u32(p.kcp_conv_id);
            w.put_string(p.manifest_json);
            w.put_u8(p.reject_reason);
            w.put_u32(p.server_version);
            w.put_u32(p.client_version);
            w.put_string(p.message);
            break;
        }
        case PacketType::ServerConfig:
            w.put_bytes(packet.server_config.master_resource_key);
            w.put_u8(packet.server_config.resources_loader_ui ? 1 : 0);
            break;
        case PacketType::RequestFiles: {
            const auto& p = packet.request_files;
            uint16_t count = static_cast<uint16_t>(p.files.size());
            w.put_u16(count);
            for (uint16_t i = 0; i < count; ++i) {
                w.put_string(p.files[i].first);
                w.put_string(p.files[i].second);
            }
            break;
        }
        case PacketType::FileData: {
            const auto& p = packet.file_data;
            w.put_string(p.resourceName);
            w.put_string(p.relativePath);
            w.put_string(p.fileHash);
            w.put_u32(p.chunkIndex);
            w.put_u32(p.totalChunks);
            w.put_bytes(p.data);
            break;
        }
        case PacketType::DownloadComplete:
            break;
        case PacketType::PressKey:
            break;
        case PacketType::EmitEvent:
        case PacketType::EmitBrowserEvent:
        case PacketType::ClientEmitEvent:
            write_emit(w, packet.emit);
            break;
    }
    return w.data;
}

inline bool DeserializePacket(const uint8_t* data, size_t size, Packet& out) {
    if (!data || size == 0) return false;
    Reader r(data, size);
    uint8_t type = 0;
    if (!r.get_u8(type)) return false;
    if (type > static_cast<uint8_t>(PacketType::ClientEmitEvent)) return false;
    out = Packet{};
    out.type = static_cast<PacketType>(type);

    switch (out.type) {
        case PacketType::RequestJoin: {
            int32_t pid = -1;
            if (!r.get_i32(pid)) return false;
            out.request_join.playerid = pid;
            uint32_t ver = 0;
            if (r.remaining() >= 4) r.get_u32(ver);
            out.request_join.client_version = ver;
            return true;
        }
        case PacketType::HandshakeChallenge:
            if (!r.get_bytes(out.challenge.cookie, kMaxCookieBytes)) return false;
            if (!r.get_bytes(out.challenge.server_public_key, kMaxPublicKeyBytes)) return false;
            return true;
        case PacketType::HandshakeFinalize:
            if (!r.get_bytes(out.finalize.cookie, kMaxCookieBytes)) return false;
            if (!r.get_bytes(out.finalize.client_public_key, kMaxPublicKeyBytes)) return false;
            return true;
        case PacketType::JoinResponse: {
            auto& p = out.join_response;
            uint8_t accepted = 0;
            if (!r.get_u8(accepted)) return false;
            p.accepted = accepted != 0;
            if (!r.get_u32(p.kcp_conv_id)) return false;
            if (!r.get_string(p.manifest_json)) return false;
            p.reject_reason = 0;
            p.server_version = 0;
            p.client_version = 0;
            p.message.clear();
            if (r.remaining() > 0) {
                uint8_t reason = 0;
                if (r.get_u8(reason)) {
                    p.reject_reason = reason;
                    r.get_u32(p.server_version);
                    r.get_u32(p.client_version);
                    if (r.remaining() >= 2) r.get_string(p.message);
                }
            }
            return true;
        }
        case PacketType::ServerConfig: {
            auto& p = out.server_config;
            if (!r.get_bytes(p.master_resource_key, kMaxResourceKeyBytes)) return false;
            uint8_t ui = 0;
            if (!r.get_u8(ui)) return false;
            p.resources_loader_ui = ui != 0;
            return true;
        }
        case PacketType::RequestFiles: {
            uint16_t count = 0;
            if (!r.get_u16(count)) return false;
            for (uint16_t i = 0; i < count; ++i) {
                std::string res;
                std::string path;
                if (!r.get_string(res) || !r.get_string(path)) return false;
                out.request_files.files.emplace_back(std::move(res), std::move(path));
            }
            return true;
        }
        case PacketType::FileData: {
            auto& p = out.file_data;
            if (!r.get_string(p.resourceName)) return false;
            if (!r.get_string(p.relativePath)) return false;
            if (!r.get_string(p.fileHash)) return false;
            if (!r.get_u32(p.chunkIndex)) return false;
            if (!r.get_u32(p.totalChunks)) return false;
            if (!r.get_bytes(p.data, kMaxFileChunkBytes)) return false;
            return true;
        }
        case PacketType::DownloadComplete:
            return true;
        case PacketType::PressKey:
            return false;
        case PacketType::EmitEvent:
        case PacketType::EmitBrowserEvent:
        case PacketType::ClientEmitEvent:
            return read_emit(r, out.emit);
    }
    return false;
}

} // namespace OmpCef
