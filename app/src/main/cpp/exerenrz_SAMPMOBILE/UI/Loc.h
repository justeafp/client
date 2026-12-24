#pragma once
/* @exrn:id-exeren-core */

/* Lokalisasi teks UI native (scoreboard, pesan chat sistem, dialog).
 *
 * Bahasa disimpan di settings.json: client.settings.language = "id"|"en".
 * Java menuliskan nilai yang sudah di-resolve ("auto" -> id/en mengikuti
 * locale perangkat) lewat Utils.saveSettings, jadi native tidak perlu JNI.
 * Default bila kunci tidak ada: "id" (Indonesia).
 */
namespace Loc {
/* Ambil string untuk kunci tertentu sesuai bahasa aktif.
 * Mengembalikan pointer ke tabel statis; bila kunci tidak dikenal,
 * kuncinya sendiri dikembalikan agar bug terlihat, bukan teks kosong. */
const char* Get(const char* key);
}
