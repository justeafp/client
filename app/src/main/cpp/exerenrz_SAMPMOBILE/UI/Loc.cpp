/* @exrn:id-exeren-core */
#include "Loc.h"

#include "../Settings.h"
#include <spdlog/spdlog.h>
#include <cstring>

namespace {

struct Entry {
	const char* key;
	const char* id;
	const char* en;
};

/* Tabel teks UI native. Urutan: scoreboard, pesan chat sistem, dialog, chat. */
const Entry kEntries[] = {
	/* Scoreboard */
	{ "score.players",    "Pemain: %d",                        "Players: %d" },
	{ "score.id",         " id",                               " id" },
	{ "score.name",       " nama",                             " name" },
	{ "score.score",      " skor",                             " score" },
	{ "score.ping",       " ping",                             " ping" },
	{ "score.measuring",  "Mengukur...",                       "Measuring..." },
	/* Pesan chat sistem */
	{ "net.restarting",   "Server sedang restart..",           "The server is restarting.." },
	{ "net.connecting",   "Menghubungkan ke %s:%d...",         "Connecting to %s:%d..." },
	{ "net.noresponse",   "Server tidak merespons. Mencoba lagi..", "The server didn't respond. Retrying.." },
	{ "net.full",         "Server penuh. Mencoba lagi..",      "The server is full. Retrying.." },
	{ "net.clientcmds",   "-> Gunakan /clientcmds untuk perintah klien", "-> Use /clientcmds for client commands" },
	{ "hook.teleported",  "-> Teleport ke: %.2f %.2f %.2f",    "-> Teleported to: %.2f %.2f %.2f" },
	{ "net.closed",       "Server menutup koneksi.",           "Server closed the connection." },
	{ "net.connected",    "Terhubung. Bergabung ke game...",   "Connected. Joining the game..." },
	{ "net.encrypt",      "Gagal menginisialisasi enkripsi.",  "Failed to initialize encryption." },
	{ "net.banned",       "Anda diban dari server ini.",       "You are banned from this server." },
	{ "net.wrongpass",    "Password server salah.",            "Wrong server password." },
	{ "net.lostconn",     "Koneksi ke server terputus. Menyambung ulang..", "Lost connection to the server. Reconnecting.." },
	/* Dialog & widget */
	{ "dialog.title",     "Judul",                             "Title" },
	{ "chat.save",        "SIMPAN",                            "SAVE" },
	{ "chat.reset",       "RESET",                             "RESET" },
	{ "spawn.button",     "Spawn",                             "Spawn" },
	{ "dl.downloading",   "Mengunduh model %d/%d...",          "Downloading models %d/%d..." },
	{ "dl.summary",       "Selesai %d, gagal %d dari %d model", "Done %d, failed %d of %d models" },
	{ "dl.tab",           "Unduhan",                           "Downloads" },
};

const size_t kEntryCount = sizeof(kEntries) / sizeof(kEntries[0]);

int languageIndex()
{
	/* 1 = Indonesia, 2 = English (nilai sudah di-resolve dari "auto" oleh Java). */
	int lang = Settings::language();
	return lang == 2 ? 2 : 1;
}

const char* lookup(const char* key)
{
	for (size_t i = 0; i < kEntryCount; i++) {
		if (strcmp(kEntries[i].key, key) == 0)
			return languageIndex() == 2 ? kEntries[i].en : kEntries[i].id;
	}
	spdlog::warn("Loc: kunci tidak dikenal '{}'", key);
	return key;
}

} // namespace

const char* Loc::Get(const char* key)
{
	if (!key || !key[0])
		return "";
	return lookup(key);
}
