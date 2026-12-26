/* @exrn:id-exeren-core */
#include "DlModelRegistrar.h"
#include "CustomModelRegistry.h"
#include "DlImgPacker.h"
#include "../Client.h"
#include "../Game/Game.h"
#include "../GameSA/include/TxdStore.h"
#include "../GameSA/include/Model/BaseModelInfo.h"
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
};

bool loadModelFiles(const std::string& host, int port, const ModelEntry& entry, ModelFiles& out, std::string& err)
{
	if (entry.dffChecksum == 0 || entry.txdChecksum == 0) {
		err = "checksum dff/txd kosong";
		return false;
	}
	out.entry = entry;
	out.dffBase = crcBaseName(entry.dffChecksum);
	out.txdBase = crcBaseName(entry.txdChecksum);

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

	std::vector<ModelFiles> models;
	std::vector<ImgFileEntry> imgEntries;
	std::set<std::string> seenNames;
	int skippedFiles = 0;

	for (const ModelEntry& entry : entries) {
		ModelFiles files;
		std::string err;
		if (!loadModelFiles(hostStr, port, entry, files, err)) {
			++skippedFiles;
			spdlog::warn("0.3.DL M3: model {} newId={} dilewati: {}",
				entry.type == MODEL_TYPE_SKIN ? "skin" : "objek", entry.newId, err);
			continue;
		}
		const std::string dffName = files.dffBase + ".dff";
		const std::string txdName = files.txdBase + ".txd";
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
		models.push_back(std::move(files));
	}

	if (models.empty()) {
		spdlog::info("0.3.DL M3: tidak ada model valid di batch {} (entri={}, dilewati={}) -- IMG tidak dijalankan",
			key, entries.size(), skippedFiles);
		return;
	}

	const std::string signature = computeImgSignatureHex(imgEntries);
	std::string imgRel, imgErr;
	if (!buildCacheRelPath(hostStr, port, "dl.img", imgRel, imgErr)) {
		spdlog::error("0.3.DL M3: gagal menyusun path dl.img: {}", imgErr);
		return;
	}
	const std::string imgAbs = absPathForRel(imgRel);

	bool alreadyRegistered = false;
	bool sigChangedOnRegisteredPath = false;
	{
		std::lock_guard<std::mutex> lock(processState().mutex);
		alreadyRegistered = processState().registeredPaths.count(imgRel) > 0;
		auto it = processState().lastSigByServer.find(key);
		bool sameSig = (it != processState().lastSigByServer.end() && it->second == signature);
		if (alreadyRegistered && sameSig) {
			spdlog::info("0.3.DL M3: dl.img {} sudah terdaftar dan .sig tidak berubah untuk {} -- skip", imgRel, key);
			return;
		}
		if (alreadyRegistered && !sameSig) sigChangedOnRegisteredPath = true;
	}
	if (sigChangedOnRegisteredPath) {
		spdlog::warn("0.3.DL M3: .sig berubah untuk {}, overwrite dl.img -- re-register belum terverifikasi di perangkat", key);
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
			spdlog::error("0.3.DL M3: gagal menulis dl.img: {}", imgErr);
			return;
		}
		if (!writeImgSignature(imgAbs, imgEntries, sigErr)) {
			spdlog::error("0.3.DL M3: gagal menulis dl.img.sig: {}", sigErr);
			return;
		}
		spdlog::info("0.3.DL M3: dl.img ditulis ({} entri, sig={})", imgEntries.size(), signature);
	}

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

	{
		std::lock_guard<std::mutex> lock(processState().mutex);
		processState().registeredPaths.insert(imgRel);
		processState().lastSigByServer[key] = signature;
	}
	spdlog::info("0.3.DL M3: dl.img terdaftar di ms_files[{}] path={}", imgIndex, imgRel);

	auto modelInfoPtrs = g_saSym->GetSymbol<sa::CBaseModelInfo**>("_ZN10CModelInfo16ms_modelInfoPtrsE");
	if (!modelInfoPtrs) {
		spdlog::error("0.3.DL M3: simbol ms_modelInfoPtrs tidak ditemukan");
		return;
	}

	int registered = 0;
	int failed = 0;
	for (const ModelFiles& files : models) {
		const ModelEntry& entry = files.entry;
		const bool isSkin = entry.type == MODEL_TYPE_SKIN;
		const char* kind = isSkin ? "skin" : "objek";

		if (entry.newId < 0 || entry.newId >= kModelInfoCount) {
			spdlog::warn("0.3.DL M3: alokasi {} newId={} gagal: di luar jangkauan ms_modelInfoPtrs[{}] -- model dilewati",
				kind, entry.newId, kModelInfoCount);
			++failed;
			continue;
		}

		sa::CBaseModelInfo* model = modelInfoPtrs[entry.newId];
		if (!model) {
			const char* addSymbol = isSkin ? "_ZN10CModelInfo11AddPedModelEi" : "_ZN10CModelInfo14AddAtomicModelEi";
			model = Memory::callFunction<sa::CBaseModelInfo*>(addSymbol, entry.newId);
		}
		if (!model) {
			spdlog::warn("0.3.DL M3: alokasi {} newId={} gagal (store penuh / Add*Model null) -- model dilewati",
				kind, entry.newId);
			++failed;
			continue;
		}

		applyModelName(model, files.dffBase);
		std::string txdErr;
		if (!applyTexDictionary(model, files.txdBase, txdErr)) {
			spdlog::warn("0.3.DL M3: SetTexDictionary newId={} gagal: {} -- model dilewati", entry.newId, txdErr);
			++failed;
			continue;
		}
		if (!g_customModels.markLiveRegistered(entry.type, entry.newId)) {
			spdlog::warn("0.3.DL M3: markLiveRegistered newId={} gagal (entri hilang)", entry.newId);
			++failed;
			continue;
		}

		++registered;
		spdlog::info("0.3.DL M3: {} newId={} terdaftar (dff={}, txd={})", kind, entry.newId, files.dffBase, files.txdBase);
	}

	spdlog::info("0.3.DL M3: batch selesai {}: {} model terdaftar, {} gagal, {} dilewati (entri registry={})",
		key, registered, failed, skippedFiles, entries.size());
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
