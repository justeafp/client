#pragma once

#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

#include <sodium.h>

namespace OmpCef {

namespace detail {
inline std::once_flag& crypto_once_flag() {
    static std::once_flag flag;
    return flag;
}
inline int& crypto_init_result() {
    static int result = -1;
    return result;
}
} // namespace detail

inline bool InitCrypto() {
    std::call_once(detail::crypto_once_flag(), []() {
        detail::crypto_init_result() = sodium_init();
    });
    return detail::crypto_init_result() >= 0;
}

inline bool GenerateKeypair(std::vector<uint8_t>& public_key, std::vector<uint8_t>& private_key) {
    if (!InitCrypto()) return false;
    public_key.resize(crypto_kx_PUBLICKEYBYTES);
    private_key.resize(crypto_kx_SECRETKEYBYTES);
    if (crypto_kx_keypair(public_key.data(), private_key.data()) != 0) {
        public_key.clear();
        private_key.clear();
        return false;
    }
    return true;
}

inline bool DeriveClientSessionKeys(std::vector<uint8_t>& rx, std::vector<uint8_t>& tx,
                                    const std::vector<uint8_t>& client_pk, const std::vector<uint8_t>& client_sk,
                                    const std::vector<uint8_t>& server_pk) {
    if (!InitCrypto()) return false;
    if (client_pk.size() != crypto_kx_PUBLICKEYBYTES || client_sk.size() != crypto_kx_SECRETKEYBYTES ||
        server_pk.size() != crypto_kx_PUBLICKEYBYTES) {
        return false;
    }
    rx.resize(crypto_kx_SESSIONKEYBYTES);
    tx.resize(crypto_kx_SESSIONKEYBYTES);
    return crypto_kx_client_session_keys(rx.data(), tx.data(),
                                          client_pk.data(), client_sk.data(), server_pk.data()) == 0;
}

inline std::vector<uint8_t> EncryptPacket(const std::vector<uint8_t>& plaintext, const std::vector<uint8_t>& key) {
    if (key.size() != crypto_secretbox_KEYBYTES) return {};
    std::vector<uint8_t> nonce(crypto_secretbox_NONCEBYTES);
    randombytes_buf(nonce.data(), nonce.size());
    std::vector<uint8_t> out(nonce.size() + crypto_secretbox_MACBYTES + plaintext.size());
    crypto_secretbox_easy(out.data() + nonce.size(), plaintext.data(), plaintext.size(), nonce.data(), key.data());
    std::copy(nonce.begin(), nonce.end(), out.begin());
    return out;
}

inline std::vector<uint8_t> DecryptPacket(const std::vector<uint8_t>& ciphertext_with_nonce, const std::vector<uint8_t>& key) {
    if (key.size() != crypto_secretbox_KEYBYTES) return {};
    if (ciphertext_with_nonce.size() < crypto_secretbox_NONCEBYTES + crypto_secretbox_MACBYTES) return {};
    const uint8_t* nonce = ciphertext_with_nonce.data();
    const uint8_t* ciphertext = ciphertext_with_nonce.data() + crypto_secretbox_NONCEBYTES;
    size_t ciphertext_len = ciphertext_with_nonce.size() - crypto_secretbox_NONCEBYTES;
    std::vector<uint8_t> out(ciphertext_len - crypto_secretbox_MACBYTES);
    if (crypto_secretbox_open_easy(out.data(), ciphertext, ciphertext_len, nonce, key.data()) != 0) return {};
    return out;
}

} // namespace OmpCef
