#pragma once

#include <atomic>
#include <cstdint>
#include <functional>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include <netinet/in.h>

#include "OmpCefProtocol.h"

struct IKCPCB;

namespace OmpCef {

class Transport {
public:
    using PacketHandler = std::function<void(const Packet&)>;
    using SessionHandler = std::function<void(bool active)>;

    Transport();
    ~Transport();

    void SetPacketHandler(PacketHandler handler);
    void SetSessionHandler(SessionHandler handler);

    bool Connect(int playerId, const std::string& host, uint16_t port);
    void Disconnect();
    void Shutdown();

    bool SendPacket(const Packet& packet);
    bool IsConnected() const;
    bool IsNonCefServer() const;
    void ResetNonCef();

private:
    enum class State { Disconnected, SendingJoin, AwaitingAcceptance, Connected };

    static constexpr int kMaxJoinAttempts = 5;
    static constexpr int kRetryIntervalMs = 2000;
    static constexpr int kKcpUpdateIntervalMs = 10;

    static int KcpOutput(const char* buf, int len, IKCPCB* kcp, void* user);

    void ThreadMain();
    void HandleRaw(const uint8_t* data, size_t len);
    void CleanupLocked();
    void FireSessionActive(bool active);

    std::atomic<bool> stop_{false};
    std::thread thread_;
    std::atomic<int> fd_{-1};
    struct sockaddr_in server_addr_{};
    std::vector<uint8_t> recv_buffer_;

    mutable std::mutex mutex_;
    State state_ = State::Disconnected;
    IKCPCB* kcp_ = nullptr;
    std::vector<uint8_t> rx_key_;
    std::vector<uint8_t> tx_key_;
    std::vector<uint8_t> client_public_key_;
    std::vector<uint8_t> client_private_key_;
    int player_id_ = -1;
    int join_attempts_ = 0;
    uint64_t next_retry_ms_ = 0;
    std::atomic<bool> non_cef_server_{false};

    std::mutex handler_mutex_;
    PacketHandler packet_handler_;
    SessionHandler session_handler_;
};

} // namespace OmpCef
