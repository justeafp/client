#pragma once
/* @exrn:id-exeren-core */

/* Indeks overlay aset per server.
 * - Key = path relatif lowercase, value = path asli (relatif).
 * - Dibaca sebagai snapshot atomik; penulisan membuat snapshot baru.
 * - Hanya ekstensi data yang diizinkan.
 */

#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>

namespace dl {

typedef std::unordered_map<std::string, std::string> OverlayEntries;
typedef std::shared_ptr<const OverlayEntries> OverlaySnapshot;

/* Ekstensi yang boleh diambil dari overlay server. */
bool isAllowedOverlayExtension(const std::string& path);

/* Normalisasi path relatif; mengembalikan string kosong bila ditolak
 * (absolut, mengandung "..", atau kosong). */
std::string sanitizeRelativePath(const std::string& path);

class OverlayIndex {
public:
	OverlaySnapshot snapshot() const;

	/* Bangun ulang dari disk: realpath tiap file harus di bawah akar. */
	void rebuildFromDirectory(const std::string& rootDir);

	/* Tambah entri bertahap (mis. setelah unduhan DL selesai). */
	void addEntry(const std::string& rootDir, const std::string& relativePath);

	void clear();

private:
	void storeLocked(OverlayEntries* next);
	void collectDirectory(const std::string& root, const std::string& relative, OverlayEntries& out);

	std::shared_ptr<const OverlayEntries> m_snapshot;
	mutable std::mutex m_mutex;
};

/* Instance global yang dibaca hook OS_FileOpen. */
OverlayIndex& globalOverlayIndex();

} // namespace dl