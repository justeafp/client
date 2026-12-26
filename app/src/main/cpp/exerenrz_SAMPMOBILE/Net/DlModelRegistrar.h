#pragma once
/* @exrn:id-exeren-core */

/* Registrasi model custom 0.3.DL (M3): pack DFF/TXD ke satu IMG per server,
 * daftarkan ke CStreaming, lalu alokasikan model info + nama + text dictionary.
 * Dipanggil CustomModelDownloader tepat sebelum mengirim FinishDownload (184). */

#include <cstdint>

namespace dl {

/* host/port = server sesi saat ini. State IMG (path terdaftar + signature
 * terakhir per server) bertahan lintas reconnect dalam proses yang sama. */
void registerCustomModels(const char* host, int port);

} // namespace dl
