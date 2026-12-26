/* @exrn:id-exeren-core */
#include "DlModelRegistrar.h"
#include "CustomModelRegistry.h"
#include "DlImgPacker.h"
#include "../Client.h"
#include "../Game/Game.h"
#include "../GameSA/include/TxdStore.h"
#include "../GameSA/include/Model/BaseModelInfo.h"
#include "../GameSA/include/StreamingInfo.h"
#include "../Memory/include/Memory.h"
#include "../Addr.h"
#include <spdlog/spdlog.h>
#include <zlib.h>
#include <algorithm>
#include <cstdio>
#include <cstring>
#include <exception>
#include <filesystem>
#include <map>
#include <mutex>
#include <set>
#include <string>
#include <utility>
#include <vector>

namespace dl {
namespace {

/* Jumlah slot CModelInfo::ms_modelInfoPtrs (ref/gtasa-android/src/Code/ModelInfo/ModelInfo.h:34). */
constexpr int32_t kModelInfoCount = 20000;
constexpr uint64_t kMaxCachedFileBytes = 64ull * 1024ull * 1024ull;
constexpr int kMaxImageLists = 8;

struct CStreamingFileLayout {
	unsigned char m_name[40];
	bool m_bRegister;
	uint8_t m_padding[3];
	int32_t m_lsn;
};
static_assert(sizeof(CStreamingFileLayout) == 0x30, "CStreamingFile layout");

struct ProcessState {
	std::mutex mutex;
	std::set<std::string> registeredPaths;
	std::map<std::string, std::string> lastSigByServer;
};

ProcessState& processState()
{
	static ProcessState state;
	return state;
}

std::string serverKey(const char* host, int port)
{
	return std::string(host ? host : "") + ":" + std::to_string(port);
}

std::string absPathForRel(const std::string& relPath)
{
	const char* dir = Client::gameDir();
	std::string base = dir ? dir : "";
	if (!base.empty() && base.back() != '/' && base.back() != '\\') base.push_back('/');
	return base + relPath;
}

std::string crcBaseName(uint32_t crc)
{
	char buf[16];
	std::snprintf(buf, sizeof(buf), "0x%08x", crc);
	return std::string(buf);
}

std::string cacheFileName(uint32_t crc, const char* ext)
{
	char buf[24];
	std::snprintf(buf, sizeof(buf), "%08x.%s", crc, ext);
	return std::string(buf);
}

/* Nama model/entri IMG berdasarkan slot internal: "dl<slot>" (<= 8 char). */
std::string slotModelName(int32_t internalSlot)
{
	char buf[16];
	std::snprintf(buf, sizeof(buf), "dl%d", internalSlot);
	return std::string(buf);
}

/* Baca m_nextItem dari CStore (offset 0, int32) untuk pre-check kapasitas.
 * Store bersifat static (tidak di dynamic symtab), jadi pakai Addr.h. */
int32_t storeItemsUsed(uintptr_t storeAddr)
{
	if (!storeAddr) return -1;
	uintptr_t lib = g_saSym->GetLibAddr();
	if (!lib) return -1;
	return *reinterpret_cast<int32_t*>(lib + storeAddr);
}

bool storeHasCapacity(bool isSkin)
{
	uintptr_t storeAddr = isSkin ? addr::ms_pedModelStore : addr::ms_atomicModelStore;
	int capacity = isSkin ? addr::CStore_pedCapacity : addr::CStore_atomicCapacity;
	int32_t used = storeItemsUsed(storeAddr);
	if (used < 0) return false;
	return used < capacity;
}

bool readFileBytes(const std::string& absPath, std::vector<uint8_t>& out, std::string& err)
{
	out.clear();
	FILE* f = std::fopen(absPath.c_str(), "rb");
	if (!f) {
		err = "gagal membuka " + absPath;
		return false;
	}
	bool ok = false;
	do {
		if (std::fseek(f, 0, SEEK_END) != 0) {
			err = "fseek gagal: " + absPath;
			break;
		}
		long size = std::ftell(f);
		if (size <= 0) {
			err = "ukuran file tidak valid: " + absPath;
			break;
		}
		if ((uint64_t) size > kMaxCachedFileBytes) {
			err = "file terlalu besar: " + absPath;
			break;
		}
		if (std::fseek(f, 0, SEEK_SET) != 0) {
			err = "fseek gagal: " + absPath;
			break;
		}
		out.resize((size_t) size);
		if (std::fread(out.data(), 1, out.size(), f) != out.size()) {
			err = "baca file gagal: " + absPath;
			break;
		}
		ok = true;
	} while (false);
	std::fclose(f);
	return ok;
}

bool crcMatches(const std::vector<uint8_t>& data, uint32_t expected)
{
	uLong crc = crc32(0L, Z_NULL, 0);
	size_t offset = 0;
	while (offset < data.size()) {
		uInt chunk = (uInt) std::min<size_t>(data.size() - offset, 1u << 30);
		crc = crc32(crc, data.data() + offset, chunk);
		offset += chunk;
	}
	return (uint32_t) crc == expected;
}

uint32_t uppercaseKey(const char* text)
{
	uint32_t crc = 0xFFFFFFFFu;
	for (const unsigned char* p = (const unsigned char*) text; *p; ++p) {
		unsigned char c = *p;
		if (c >= 'a' && c <= 'z') c = (unsigned char) (c - 'a' + 'A');
		crc ^= c;
		for (int i = 0; i < 8; ++i) {
			crc = (crc >> 1) ^ (0xEDB88320u & (uint32_t) (-(int32_t) (crc & 1u)));
		}
	}
	return crc;
}

void applyModelName(sa::CBaseModelInfo* model, const std::string& name)
{
	/* Setara CBaseModelInfo::SetModelName (inline di engine). */
	model->m_hashKey = uppercaseKey(name.c_str());
	std::memset(model->m_modelName, 0, sizeof(model->m_modelName));
	size_t len = std::min<size_t>(name.size(), sizeof(model->m_modelName) - 1);
	if (len > 0) std::memcpy(model->m_modelName, name.data(), len);
}

bool applyTexDictionary(sa::CBaseModelInfo* model, const std::string& txdName, std::string& err)
{
	/* Setara CBaseModelInfo::SetTexDictionary(txdName, "custom_dl"). */
	int32_t slot = sa::CTxdStore::FindTxdSlot(txdName.c_str());
	if (slot == -1) slot = sa::CTxdStore::AddTxdSlot(txdName.c_str(), "custom_dl", false);
	if (slot < 0) {
		err = "AddTxdSlot gagal untuk " + txdName;
		return false;
	}
	model->m_txdIndex = (int16_t) slot;
	return true;
}

struct ModelFiles {
	ModelEntry entry;
	std::vector<uint8_t> dff;
	std::vector<uint8_t> txd;
	std::string dffBase;
	std::string txdBase;
	int32_t slot = -1;
};

bool loadModelFiles(const std::string& host, int port, const ModelEntry& entry, ModelFiles& out, std::string& err)
{
	if (entry.dffChecksum == 0 || entry.txdChecksum == 0) {
		err = "checksum dff/txd kosong";
		return false;
	}
	out.entry = entry;

	std::string rel, abs, perr;
	if (!buildCacheRelPath(host, port, cacheFileName(entry.dffChecksum, "dff"), rel, perr)) {
		err = "path dff: " + perr;
		return false;
	}
	abs = absPathForRel(rel);
	if (!readFileBytes(abs, out.dff, err)) return false;
	if (!crcMatches(out.dff, entry.dffChecksum)) {
		err = "CRC32 dff tidak cocok: " + rel;
		return false;
	}
	if (entry.dffSize != 0 && out.dff.size() != entry.dffSize) {
		err = "ukuran dff tidak cocok: " + rel;
		return false;
	}
	if (!validateDff(out.dff.data(), out.dff.size(), err)) return false;

	if (!buildCacheRelPath(host, port, cacheFileName(entry.txdChecksum, "txd"), rel, perr)) {
		err = "path txd: " + perr;
		return false;
	}
	abs = absPathForRel(rel);
	std::vector<uint8_t> rawTxd;
	if (!readFileBytes(abs, rawTxd, err)) return false;
	if (!crcMatches(rawTxd, entry.txdChecksum)) {
		err = "CRC32 txd tidak cocok: " + rel;
		return false;
	}
	if (entry.txdSize != 0 && rawTxd.size() != entry.txdSize) {
		err = "ukuran txd tidak cocok: " + rel;
		return false;
	}
	if (!validateTxd(rawTxd.data(), rawTxd.size(), err)) return false;
	if (!convertTxdToNative(rawTxd.data(), rawTxd.size(), out.txd, err)) return false;
	return true;
}

void registerCustomModelsImpl(const char* host, int port)
{
	const std::string hostStr = host ? host : "";
	const std::string key = serverKey(host, port);
	const std::vector<ModelEntry> entries = g_customModels.snapshot();

	/* Fase 1: muat file & tentukan slot internal tiap model.
	 * Nama model/entri bergantung pada slot, jadi alokasi slot harus lebih dulu. */
	auto modelInfoPtrs = g_saSym->GetSymbol<sa::CBaseModelInfo**>("_ZN10CModelInfo16ms_modelInfoPtrsE");
	if (!modelInfoPtrs) {
		spdlog::error("0.3.DL M3: simbol ms_modelInfoPtrs tidak ditemukan");
		return;
	}
	std::vector<ModelFiles> models;
	int skippedFiles = 0;
	int32_t nextSlot = INTERNAL_SLOT_SCAN_HIGH;
	int slotExhausted = 0;

	for (const ModelEntry& entry : entries) {
		ModelFiles files;
		std::string err;
		if (!loadModelFiles(hostStr, port, entry, files, err)) {
			++skippedFiles;
			spdlog::warn("0.3.DL M3: model {} newId={} dilewati: {}",
				entry.type == MODEL_TYPE_SKIN ? "skin" : "objek", entry.newId, err);
			continue;
		}
		files.dffBase = crcBaseName(entry.dffChecksum);
		files.txdBase = crcBaseName(entry.txdChecksum);

		int32_t slot = entry.internalSlot;
		if (slot < 0) {
			/* Pindai turun dari 18630 ke 15000 untuk slot kosong.
			 * Slot dianggap bebas bila: tidak dipegang entri registry lain,
			 * tidak konflik kunci kepemilikan, dan modelInfoPtrs[slot]==nullptr
			 * (slot engine benar-benar belum dipakai). */
			while (nextSlot >= INTERNAL_SLOT_SCAN_LOW) {
				int32_t s = nextSlot--;
				if (modelInfoPtrs[s] != nullptr) continue;
				if (!g_customModels.isSlotFree(s)) continue;
				if (g_customModels.slotConflict(s, entry.type, entry.dffChecksum,
						entry.txdChecksum, entry.baseId)) continue;
				slot = s;
				break;
			}
		}
		if (slot < 0) {
			++slotExhausted;
			spdlog::warn("0.3.DL M3: slot internal habis untuk {} newId={} (rentang {}-{}) -- model dilewati",
				entry.type == MODEL_TYPE_SKIN ? "skin" : "objek", entry.newId,
				INTERNAL_SLOT_SCAN_LOW, INTERNAL_SLOT_SCAN_HIGH);
			continue;
		}
		files.slot = slot;
		models.push_back(std::move(files));
	}

	if (models.empty()) {
		spdlog::info("0.3.DL M3: tidak ada model valid di batch {} (entri={}, dilewati={}, slot habis={}) -- IMG tidak dijalankan",
			key, entries.size(), skippedFiles, slotExhausted);
		return;
	}

	/* Fase 2: bangun entri IMG dengan nama dl<slot>.dff / dl<slot>.txd. */
	std::vector<ImgFileEntry> imgEntries;
	std::set<std::string> seenNames;
	for (const ModelFiles& files : models) {
		const std::string base = slotModelName(files.slot);
		const std::string dffName = base + ".dff";
		const std::string txdName = base + ".txd";
		if (seenNames.insert(dffName).second) {
			ImgFileEntry imgEntry;
			imgEntry.name = dffName;
			imgEntry.data = files.dff;
			imgEntries.push_back(std::move(imgEntry));
		}
		if (seenNames.insert(txdName).second) {
			ImgFileEntry imgEntry;
			imgEntry.name = txdName;
			imgEntry.data = files.txd;
			imgEntries.push_back(std::move(imgEntry));
		}
	}

	/* Nama IMG dari hash batch ter-sort agar unik per batch: dl_<hash8>.img. */
	const std::string signature = computeImgSignatureHex(imgEntries);
	const std::string imgName = "dl_" + signature.substr(0, 8) + ".img";

	std::string imgRel, imgErr;
	if (!buildCacheRelPath(hostStr, port, imgName, imgRel, imgErr)) {
		spdlog::error("0.3.DL M3: gagal menyusun path {}: {}", imgName, imgErr);
		return;
	}
	const std::string imgAbs = absPathForRel(imgRel);

	{
		std::lock_guard<std::mutex> lock(processState().mutex);
		auto it = processState().lastSigByServer.find(key);
		bool sameSig = (it != processState().lastSigByServer.end() && it->second == signature);
		if (sameSig && processState().registeredPaths.count(imgRel) > 0) {
			spdlog::info("0.3.DL M3: {} sudah terdaftar dan sig tidak berubah untuk {} -- skip", imgRel, key);
			return;
		}
	}

	std::error_code ec;
	std::filesystem::path imgPath(imgAbs);
	if (imgPath.has_parent_path()) {
		std::filesystem::create_directories(imgPath.parent_path(), ec);
		if (ec) {
			spdlog::error("0.3.DL M3: gagal membuat folder cache {}: {}", imgPath.parent_path().string(), ec.message());
			return;
		}
	}

	std::string sigErr;
	bool reuseImg = std::filesystem::exists(imgAbs, ec) && !ec &&
		verifyImgSignature(imgAbs, imgEntries, sigErr);
	if (!reuseImg) {
		if (!writeImgVer2(imgAbs, imgEntries, imgErr)) {
			spdlog::error("0.3.DL M3: gagal menulis {}: {}", imgName, imgErr);
			return;
		}
		if (!writeImgSignature(imgAbs, imgEntries, sigErr)) {
			spdlog::error("0.3.DL M3: gagal menulis {}.sig: {}", imgName, sigErr);
			return;
		}
		spdlog::info("0.3.DL M3: {} ditulis ({} entri, sig={})", imgName, imgEntries.size(), signature);
	}

	/* Daftarkan IMG. bRegisterFiles=false: AddImageToList tidak memanggil
	 * LoadCdDirectory, jadi direktori dimuat manual di langkah berikut. */
	const int32_t imgIndex = Memory::callFunction<int32_t>("_ZN10CStreaming14AddImageToListEPKcb", imgRel.c_str(), false);
	if (imgIndex < 0 || imgIndex >= kMaxImageLists) {
		spdlog::error("0.3.DL M3: AddImageToList({}) gagal (index={})", imgRel, imgIndex);
		return;
	}
	auto msFiles = g_saSym->GetSymbol<CStreamingFileLayout*>("_ZN10CStreaming8ms_filesE");
	if (!msFiles) {
		spdlog::error("0.3.DL M3: simbol ms_files tidak ditemukan");
		return;
	}
	if (std::strcmp((const char*) msFiles[imgIndex].m_name, imgRel.c_str()) != 0) {
		spdlog::error("0.3.DL M3: verifikasi ms_files[{}].m_name gagal (isi='{}', harusnya='{}')",
			imgIndex, (const char*) msFiles[imgIndex].m_name, imgRel);
		return;
	}

	/* Pasang model info + nama + txd SEBELUM LoadCdDirectory, karena
	 * LoadCdDirectory memetakan .dff ke slot lewat nama (GetUppercaseKey). */
	int registered = 0;
	int failed = 0;
	for (const ModelFiles& files : models) {
		const ModelEntry& entry = files.entry;
		const bool isSkin = entry.type == MODEL_TYPE_SKIN;
		const char* kind = isSkin ? "skin" : "objek";
		const int32_t slot = files.slot;
		const std::string base = slotModelName(slot);

		if (slot < 0 || slot >= kModelInfoCount) {
			spdlog::warn("0.3.DL M3: slot {} di luar jangkauan ms_modelInfoPtrs[{}] -- model dilewati",
				slot, kModelInfoCount);
			++failed;
			continue;
		}

		/* Pre-check kapasitas store: GetNextItem tidak memeriksa batas, jadi
		 * Add*Model pada store penuh akan menulis melewati array (korupsi heap). */
		bool modelExisted = modelInfoPtrs[slot] != nullptr;
		if (!modelExisted && !storeHasCapacity(isSkin)) {
			spdlog::warn("0.3.DL M3: store {} penuh, slot {} tidak bisa dialokasikan -- model dilewati",
				kind, slot);
			++failed;
			continue;
		}

		sa::CBaseModelInfo* model = modelInfoPtrs[slot];
		if (!model) {
			const char* addSymbol = isSkin ? "_ZN10CModelInfo11AddPedModelEi" : "_ZN10CModelInfo14AddAtomicModelEi";
			model = Memory::callFunction<sa::CBaseModelInfo*>(addSymbol, slot);
		}
		if (!model) {
			spdlog::warn("0.3.DL M3: alokasi {} slot={} gagal (Add*Model null) -- model dilewati", kind, slot);
			++failed;
			continue;
		}

		applyModelName(model, base);
		std::string txdErr;
		if (!applyTexDictionary(model, base, txdErr)) {
			spdlog::warn("0.3.DL M3: SetTexDictionary slot={} gagal: {} -- model dilewati", slot, txdErr);
			++failed;
			continue;
		}

		if (!g_customModels.assignSlot(entry.type, entry.newId, slot)) {
			spdlog::warn("0.3.DL M3: assignSlot newId={} gagal (entri hilang)", entry.newId);
			++failed;
			continue;
		}
		if (!g_customModels.markLiveRegistered(entry.type, entry.newId)) {
			spdlog::warn("0.3.DL M3: markLiveRegistered newId={} gagal (entri hilang)", entry.newId);
			++failed;
			continue;
		}

		++registered;
		spdlog::info("0.3.DL M3: {} newId={} -> slot={} terdaftar (model={})", kind, entry.newId, slot, base);
	}

	/* Muat direktori IMG sekarang: memetakan dl<slot>.dff/.txd ke CdPosn/CdSize
	 * pada ms_aInfoForModel[slot] dan ms_aInfoForModel[RESOURCE_ID_TXD+tid]. */
	Memory::callFunction("_ZN10CStreaming15LoadCdDirectoryEPKci", imgRel.c_str(), (int32_t) imgIndex);

	/* Verifikasi: setiap slot terdaftar harus punya CdSize>0 dan imgId==imgIndex. */
	auto infoForModel = g_saSym->GetSymbol<sa::CStreamingInfo*>("_ZN10CStreaming16ms_aInfoForModelE");
	int verified = 0;
	if (infoForModel) {
		for (const ModelFiles& files : models) {
			const ModelEntry& entry = files.entry;
			if (!g_customModels.isLiveRegistered(entry.type, entry.newId)) continue;
			int32_t slot = g_customModels.internalSlot(entry.type, entry.newId);
			if (slot < 0 || slot >= kModelInfoCount) continue;
			const sa::CStreamingInfo& info = infoForModel[slot];
			if (info.m_nCdSize > 0 && info.m_nImage == (uint8_t) imgIndex) {
				++verified;
			} else {
				spdlog::warn("0.3.DL M3: verifikasi CdSize/imgId gagal untuk slot={} (size={}, img={}, harus img={})",
					slot, info.m_nCdSize, (int) info.m_nImage, imgIndex);
			}
		}
	} else {
		spdlog::warn("0.3.DL M3: simbol ms_aInfoForModel tidak ditemukan -- verifikasi CdSize dilewati");
	}

	{
		std::lock_guard<std::mutex> lock(processState().mutex);
		processState().registeredPaths.insert(imgRel);
		processState().lastSigByServer[key] = signature;
	}

	spdlog::info("0.3.DL M3: batch selesai {}: {} terdaftar, {} terverifikasi, {} gagal, {} dilewati, {} slot habis (ms_files[{}], entri registry={})",
		key, registered, verified, failed, skippedFiles, slotExhausted, imgIndex, entries.size());
}

} // namespace

void registerCustomModels(const char* host, int port)
{
	try {
		registerCustomModelsImpl(host, port);
	} catch (const std::exception& e) {
		spdlog::error("0.3.DL M3: exception saat registrasi: {}", e.what());
	} catch (...) {
		spdlog::error("0.3.DL M3: exception tidak dikenal saat registrasi");
	}
}

} // namespace dl
