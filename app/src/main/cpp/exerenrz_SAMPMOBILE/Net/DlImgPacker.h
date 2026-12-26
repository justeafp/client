#pragma once
/* @exrn:id-exeren-core */

/* Utilitas model DL 0.3: validasi RenderWare (.dff/.txd), konversi TXD PC/D3D9
 * ke native, packer/reader IMG VER2, dan signature cache .sig.
 *
 * Format IMG mengikuti CStreaming::LoadCdDirectory (Android):
 *   - Header 8 byte: "VER2" + jumlah entri (u32 LE).
 *   - Entri 32 byte (CDirectory::DirectoryInfo):
 *       +0  offset sektor (u32 LE); sektor pertama di 24 bit rendah karena
 *           byte atas dipakai engine untuk index image
 *       +4  jumlah sektor (u16 LE)
 *       +6  realSize (u16 LE, selalu 0; bila != 0 menimpa jumlah sektor)
 *       +8  nama[24] (NUL-terminated, maks 23 karakter)
 *   - Satu sektor = 2048 byte; data tiap file dipadatkan ke kelipatan sektor.
 *
 * Nama entri: "dl<slot>.dff" / "dl<slot>.txd" (slot = index internal
 * ms_modelInfoPtrs), selaras dengan SetModelName/SetTexDictionary sehingga
 * LoadCdDirectory memetakan entri ke slot via GetUppercaseKey(nama).
 */

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace dl {

/* Batas CStreamingFile::m_name (40 byte termasuk NUL). */
constexpr size_t kStreamingFileNameMax = 39;

/* Nama host aman untuk path, aturan sama dengan CustomModelDownloader.java:
 * [A-Za-z0-9._-] dipertahankan, karakter lain jadi '_'; host kosong -> "unknown". */
std::string sanitizeHostForPath(const std::string& host);

/* Path relatif dibatasi: tidak absolut, tanpa "..", tanpa komponen kosong,
 * tanpa '\\', ':' atau karakter kontrol. */
bool isSafeRelativePath(const std::string& relPath);

/* Susun "SAMP/cache/<host>_<port>/<fileName>" dan pastikan muat di
 * CStreamingFile::m_name[40]. Gagal -> outError terisi. */
bool buildCacheRelPath(const std::string& host, int port, const std::string& fileName,
		std::string& outRelPath, std::string& outError);

/* Validasi body ringan RenderWare supaya engine tidak mem-parse data rusak. */
bool validateDff(const uint8_t* data, size_t size, std::string& outError);
bool validateTxd(const uint8_t* data, size_t size, std::string& outError);

/* Konversi TXD ke format native loader Android:
 * - Tekstur D3D9 (id 9) di-decode ke RGBA8888 lalu ditulis ulang sebagai
 *   rwID_TEXTURENATIVE D3D9 A8R8G8B8 (data BGRA agar swap R/B pembaca
 *   Android menghasilkan RGBA8888).
 * - Tekstur ES2 (id 10..13) disalin apa adanya.
 * Gagal bila TXD tidak valid atau platform tidak didukung. */
bool convertTxdToNative(const uint8_t* data, size_t size, std::vector<uint8_t>& outTxd,
		std::string& outError);

/* ---- IMG VER2 ---- */

constexpr uint32_t kImgVer2MaxEntries = 4096;
constexpr uint64_t kImgVer2MaxTotalBytes = 512ull * 1024ull * 1024ull;
constexpr size_t kImgVer2MaxNameLen = 23;
constexpr size_t kImgSectorSize = 2048;
constexpr uint32_t kImgVer2MaxSector24 = 0x00FFFFFFu;
/* Batas per entri: jumlah sektor disimpan u16 (realSize != 0 menimpa ukuran). */
constexpr uint32_t kImgVer2MaxEntrySectors = 0xFFFFu;

struct ImgFileEntry {
	std::string name;
	std::vector<uint8_t> data;
};

struct ImgDirEntry {
	uint32_t offsetSectors = 0;
	uint32_t sizeSectors = 0;
	std::string name;
};

/* Nama entri IMG: 1..23 karakter, tanpa pemisah path, "..", ':' atau kontrol. */
bool imgEntryNameValid(const std::string& name, std::string& outError);

/* Tulis IMG VER2 (streaming, .tmp lalu rename). Gagal -> outError terisi. */
bool writeImgVer2(const std::string& imgAbsPath, const std::vector<ImgFileEntry>& entries,
		std::string& outError);

/* Baca direktori IMG VER2 dan validasi batasnya terhadap ukuran file. */
bool readImgVer2Directory(const std::string& imgAbsPath, std::vector<ImgDirEntry>& outEntries,
		std::string& outError);

/* Baca isi satu entri (termasuk padding sektor). */
bool readImgVer2File(const std::string& imgAbsPath, const ImgDirEntry& entry,
		std::vector<uint8_t>& outData, std::string& outError);

/* ---- Signature cache ---- */

/* SHA-256 atas set entri ter-sort (nama byte-wise): tiap entri "nama\0"
 * + ukuran (u64 LE) + CRC32 isi (u32 LE). Hex 64 karakter huruf kecil. */
std::string computeImgSignatureHex(const std::vector<ImgFileEntry>& entries);

/* Tulis <imgAbsPath>.sig (64 hex + '\n'). */
bool writeImgSignature(const std::string& imgAbsPath, const std::vector<ImgFileEntry>& entries,
		std::string& outError);

/* Cocokkan <imgAbsPath>.sig dengan set entri di memori. */
bool verifyImgSignature(const std::string& imgAbsPath, const std::vector<ImgFileEntry>& entries,
		std::string& outError);

} // namespace dl
