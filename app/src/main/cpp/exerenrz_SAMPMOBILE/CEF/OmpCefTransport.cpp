#include "OmpCefTransport.h"

#include <arpa/inet.h>
#include <cerrno>
#include <chrono>
#include <cstring>
#include <fcntl.h>
#include <netdb.h>
#include <poll.h>
#include <sys/socket.h>
#include <unistd.h>

#include <spdlog/spdlog.h>

#include <ikcp.h>

#include "OmpCefCrypto.h"

namespace OmpCef {

namespace {

uint64_t now_ms() {
    using namespace std::chrono;
    return static_cast<uint64_t>(duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count());
}

} // namespace

int Transport::KcpOutput(const char* buf, int len, IKCPCB* /*kcp*/, void* user) {
    auto* self = static_cast<Transport*>(user);
    if (!self || !buf || len <= 0) return 0;
    int fd = self->fd_.load();
    if (fd < 0) return 0;
    sendto(fd, buf, static_cast<size_t>(len), 0,
           reinterpret_cast<const struct sockaddr*>(&self->server_addr_), sizeof(self->server_addr_));
    return 0;
}

Transport::Transport() : recv_buffer_(65536) {}

Transport::~Transport() {
    Shutdown();
}

void Transport::SetPacketHandler(PacketHandler handler) {
    std::lock_guard<std::mutex> lock(handler_mutex_);
    packet_handler_ = std::move(handler);
}

void Transport::SetSessionHandler(SessionHandler handler) {
    std::lock_guard<std::mutex> lock(handler_mutex_);
    session_handler_ = std::move(handler);
}

bool Transport::Connect(int playerId, const std::string& host, uint16_t port) {
    if (!InitCrypto()) return false;

    if (thread_.joinable()) {
        if (thread_.get_id() == std::this_thread::get_id()) {
            spdlog::warn("[EXSAMP-CEF] connect rejected from transport thread");
            return false;
        }
        thread_.join();
    }
    {
        std::lock_guard<std::mutex> lock(mutex_);
        CleanupLocked();
        state_ = State::Disconnected;
    }

    if (non_cef_server_.load()) {
        return false;
    }

    struct addrinfo hints{};
    hints.ai_family = AF_INET;
    hints.ai_socktype = SOCK_DGRAM;
    struct addrinfo* res = nullptr;
    char port_str[16];
    std::snprintf(port_str, sizeof(port_str), "%u", static_cast<unsigned>(port));
    if (getaddrinfo(host.c_str(), port_str, &hints, &res) != 0 || !res) {
        spdlog::warn("[EXSAMP-CEF] handshake state=error host={} port={} error=resolve_failed", host, port);
        return false;
    }
    std::memcpy(&server_addr_, res->ai_addr, sizeof(server_addr_));
    freeaddrinfo(res);

    int fd = ::socket(AF_INET, SOCK_DGRAM, 0);
    if (fd < 0) {
        spdlog::warn("[EXSAMP-CEF] handshake state=error host={} port={} error=socket_open errno={}", host, port, errno);
        return false;
    }
    struct sockaddr_in local{};
    local.sin_family = AF_INET;
    local.sin_addr.s_addr = htonl(INADDR_ANY);
    local.sin_port = 0;
    if (::bind(fd, reinterpret_cast<struct sockaddr*>(&local), sizeof(local)) != 0) {
        spdlog::warn("[EXSAMP-CEF] handshake state=error host={} port={} error=socket_bind errno={}", host, port, errno);
        ::close(fd);
        return false;
    }
    int flags = ::fcntl(fd, F_GETFL, 0);
    if (flags >= 0) ::fcntl(fd, F_SETFL, flags | O_NONBLOCK);
    fd_.store(fd);

    client_public_key_.clear();
    client_private_key_.clear();
    if (!GenerateKeypair(client_public_key_, client_private_key_)) {
        spdlog::warn("[EXSAMP-CEF] handshake state=error host={} port={} error=keypair_failed", host, port);
        ::close(fd);
        fd_.store(-1);
        return false;
    }

    {
        std::lock_guard<std::mutex> lock(mutex_);
        rx_key_.clear();
        tx_key_.clear();
        player_id_ = playerId;
        join_attempts_ = 0;
        next_retry_ms_ = now_ms();
        non_cef_server_.store(false);
        state_ = State::SendingJoin;
    }

    spdlog::info("[EXSAMP-CEF] handshake state=sending_join host={} port={} player={}", host, port, playerId);
    stop_.store(false);
    thread_ = std::thread(&Transport::ThreadMain, this);
    return true;
}

void Transport::Disconnect() {
    stop_.store(true);
    if (thread_.joinable() && thread_.get_id() != std::this_thread::get_id()) {
        thread_.join();
    }

    State prev = State::Disconnected;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        prev = state_;
        state_ = State::Disconnected;
        CleanupLocked();
    }
    if (prev != State::Disconnected) {
        FireSessionActive(false);
    }
}

void Transport::Shutdown() {
    Disconnect();
    if (thread_.joinable()) {
        stop_.store(true);
        if (thread_.get_id() != std::this_thread::get_id()) {
            thread_.join();
        }
    }
}

bool Transport::SendPacket(const Packet& packet) {
    std::vector<uint8_t> raw = SerializePacket(packet);
    if (raw.empty()) return false;

    std::lock_guard<std::mutex> lock(mutex_);
    if (state_ == State::Disconnected) return false;

    if (state_ == State::Connected && kcp_) {
        if (tx_key_.size() != crypto_secretbox_KEYBYTES) return false;
        std::vector<uint8_t> encrypted = EncryptPacket(raw, tx_key_);
        if (encrypted.empty()) return false;
        int sent = ikcp_send(kcp_, reinterpret_cast<const char*>(encrypted.data()), static_cast<int>(encrypted.size()));
        if (sent < 0) return false;
        ikcp_flush(kcp_);
        return true;
    }

    int fd = fd_.load();
    if (fd < 0) return false;
    sendto(fd, raw.data(), raw.size(), 0,
           reinterpret_cast<const struct sockaddr*>(&server_addr_), sizeof(server_addr_));
    return true;
}

bool Transport::IsConnected() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return state_ == State::Connected;
}

bool Transport::IsNonCefServer() const {
    return non_cef_server_.load();
}

void Transport::ResetNonCef() {
    non_cef_server_.store(false);
}

void Transport::CleanupLocked() {
    if (kcp_) {
        ikcp_release(kcp_);
        kcp_ = nullptr;
    }
    int fd = fd_.exchange(-1);
    if (fd >= 0) {
        ::close(fd);
    }
    if (!client_private_key_.empty()) {
        sodium_memzero(client_private_key_.data(), client_private_key_.size());
    }
    rx_key_.clear();
    tx_key_.clear();
    client_public_key_.clear();
    client_private_key_.clear();
    join_attempts_ = 0;
    player_id_ = -1;
}

void Transport::FireSessionActive(bool active) {
    SessionHandler handler;
    {
        std::lock_guard<std::mutex> lock(handler_mutex_);
        handler = session_handler_;
    }
    if (handler) handler(active);
}

void Transport::ThreadMain() {
    std::vector<uint8_t> local_buf(65536);
    while (!stop_.load()) {
        int fd = fd_.load();
        if (fd < 0) break;

        struct pollfd pfd{};
        pfd.fd = fd;
        pfd.events = POLLIN;
        int pr = ::poll(&pfd, 1, 2);
        if (pr > 0 && (pfd.revents & POLLIN)) {
            for (;;) {
                int cur_fd = fd_.load();
                if (cur_fd < 0) break;
                struct sockaddr_in from{};
                socklen_t from_len = sizeof(from);
                ssize_t n = ::recvfrom(cur_fd, local_buf.data(), local_buf.size(), 0,
                                       reinterpret_cast<struct sockaddr*>(&from), &from_len);
                if (n <= 0) break;
                if (from.sin_addr.s_addr == server_addr_.sin_addr.s_addr && from.sin_port == server_addr_.sin_port) {
                    HandleRaw(local_buf.data(), static_cast<size_t>(n));
                }
            }
        }

        uint64_t now = now_ms();
        std::vector<uint8_t> retry_raw;
        bool new_session = false;

        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (state_ == State::Connected && kcp_) {
                ikcp_update(kcp_, static_cast<IUINT32>(now));
            } else if (state_ == State::SendingJoin && now >= next_retry_ms_) {
                if (join_attempts_ >= kMaxJoinAttempts) {
                    spdlog::warn("[EXSAMP-CEF] handshake state=non_cef attempts={} -> assuming non-CEF server", kMaxJoinAttempts);
                    non_cef_server_.store(true);
                    state_ = State::Disconnected;
                    CleanupLocked();
                    stop_.store(true);
                    new_session = true;
                } else {
                    ++join_attempts_;
                    Packet pkt;
                    pkt.type = PacketType::RequestJoin;
                    pkt.request_join.playerid = player_id_;
                    pkt.request_join.client_version = kPluginVersionU32;
                    retry_raw = SerializePacket(pkt);
                    next_retry_ms_ = now + kRetryIntervalMs;
                    int cur_fd = fd_.load();
                    if (cur_fd >= 0) {
                        sendto(cur_fd, retry_raw.data(), retry_raw.size(), 0,
                               reinterpret_cast<const struct sockaddr*>(&server_addr_), sizeof(server_addr_));
                    }
                }
            }
        }

        if (new_session) {
            FireSessionActive(false);
        }

        if (stop_.load()) break;
        (void)kKcpUpdateIntervalMs;
    }
    fd_.store(-1);
}

void Transport::HandleRaw(const uint8_t* data, size_t len) {
    std::vector<std::vector<uint8_t>> messages;
    bool handled_by_kcp = false;
    Packet raw_packet;
    bool raw_parsed = false;

    bool disconnect_now = false;
    bool session_activated = false;
    bool invoke_join_response = false;
    Packet join_response_to_invoke;

    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (kcp_) {
            handled_by_kcp = true;
            ikcp_input(kcp_, reinterpret_cast<const char*>(data), static_cast<long>(len));
            while (kcp_) {
                int peek = ikcp_peeksize(kcp_);
                if (peek <= 0) break;
                std::vector<char> buf(static_cast<size_t>(peek));
                int got = ikcp_recv(kcp_, buf.data(), peek);
                if (got <= 0) break;
                std::vector<uint8_t> decrypted = DecryptPacket(
                        std::vector<uint8_t>(buf.begin(), buf.begin() + got), rx_key_);
                if (!decrypted.empty()) messages.push_back(std::move(decrypted));
            }
        } else {
            raw_parsed = DeserializePacket(data, len, raw_packet);
        }

        if (!handled_by_kcp && raw_parsed) {
            if (raw_packet.type == PacketType::HandshakeChallenge) {
                if (state_ == State::SendingJoin) {
                    const auto& challenge = raw_packet.challenge;
                    if (challenge.server_public_key.size() != crypto_kx_PUBLICKEYBYTES) {
                        spdlog::warn("[EXSAMP-CEF] handshake state=error error=invalid_server_public_key size={}", challenge.server_public_key.size());
                        state_ = State::Disconnected;
                        CleanupLocked();
                        disconnect_now = true;
                    } else {
                        state_ = State::AwaitingAcceptance;
                        spdlog::info("[EXSAMP-CEF] handshake state=awaiting_acceptance");
                        Packet fin;
                        fin.type = PacketType::HandshakeFinalize;
                        fin.finalize.cookie = challenge.cookie;
                        fin.finalize.client_public_key = client_public_key_;
                        std::vector<uint8_t> raw = SerializePacket(fin);
                        int cur_fd = fd_.load();
                        if (cur_fd >= 0) {
                            sendto(cur_fd, raw.data(), raw.size(), 0,
                                   reinterpret_cast<const struct sockaddr*>(&server_addr_), sizeof(server_addr_));
                        }
                        std::vector<uint8_t> rx, tx;
                        if (!DeriveClientSessionKeys(rx, tx, client_public_key_, client_private_key_, challenge.server_public_key)) {
                            spdlog::warn("[EXSAMP-CEF] handshake state=error error=session_key_derivation_failed");
                            state_ = State::Disconnected;
                            CleanupLocked();
                            disconnect_now = true;
                        } else {
                            rx_key_ = std::move(rx);
                            tx_key_ = std::move(tx);
                            if (!client_private_key_.empty()) {
                                sodium_memzero(client_private_key_.data(), client_private_key_.size());
                                client_private_key_.clear();
                            }
                        }
                    }
                }
            } else if (raw_packet.type == PacketType::JoinResponse) {
                if (state_ == State::AwaitingAcceptance || state_ == State::SendingJoin) {
                    const auto& response = raw_packet.join_response;
                    if (!response.accepted) {
                        spdlog::warn("[EXSAMP-CEF] handshake state=rejected reason={}", static_cast<int>(response.reject_reason));
                        non_cef_server_.store(true);
                        state_ = State::Disconnected;
                        CleanupLocked();
                        disconnect_now = true;
                    } else {
                        non_cef_server_.store(false);
                        session_activated = true;
                        if (kcp_) {
                            ikcp_release(kcp_);
                            kcp_ = nullptr;
                        }
                        kcp_ = ikcp_create(response.kcp_conv_id, this);
                        kcp_->output = &Transport::KcpOutput;
                        ikcp_nodelay(kcp_, 1, 10, 2, 1);
                        ikcp_wndsize(kcp_, 128, 128);
                        if (rx_key_.empty() || tx_key_.empty()) {
                            spdlog::warn("[EXSAMP-CEF] handshake state=error error=session_keys_missing");
                            state_ = State::Disconnected;
                            CleanupLocked();
                            disconnect_now = true;
                            session_activated = false;
                        } else {
                            state_ = State::Connected;
                            spdlog::info("[EXSAMP-CEF] handshake state=connected kcp_conv={}", response.kcp_conv_id);
                            ikcp_update(kcp_, static_cast<IUINT32>(now_ms()));
                            invoke_join_response = true;
                            join_response_to_invoke = raw_packet;
                        }
                    }
                }
            }
        }
    }

    if (disconnect_now) {
        FireSessionActive(false);
    }
    if (session_activated) {
        FireSessionActive(true);
    }

    if (handled_by_kcp) {
        PacketHandler handler;
        {
            std::lock_guard<std::mutex> lock(handler_mutex_);
            handler = packet_handler_;
        }
        if (!handler) return;
        for (const auto& decrypted : messages) {
            Packet packet;
            if (!DeserializePacket(decrypted.data(), decrypted.size(), packet)) {
                continue;
            }
            handler(packet);
        }
        return;
    }

    if (invoke_join_response) {
        PacketHandler handler;
        {
            std::lock_guard<std::mutex> lock(handler_mutex_);
            handler = packet_handler_;
        }
        if (handler) handler(join_response_to_invoke);
    }
}

} // namespace OmpCef
