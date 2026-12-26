#pragma once
/* @exrn:id-exeren-core */

/* Registry model custom 0.3.DL (M1: hanya data, belum dipakai game). */

#include <cstdint>
#include <cstring>
#include <string>
#include <vector>
#include <mutex>
#include <algorithm>

namespace dl {

/* Rentang ID terverifikasi: ref/open.mp/SDK/include/values.hpp:63-66 */
static const int MIN_CUSTOM_SKIN_ID = 20001;
static const int MAX_CUSTOM_SKIN_ID = 30000;
static const int MIN_CUSTOM_OBJECT_ID = -30000;
static const int MAX_CUSTOM_OBJECT_ID = -1000;
/* ref/open.mp/SDK/include/values.hpp:102 */
static const int32_t QUESTION_MARK_MODEL_ID = 18631;

/* Nomor RPC DL: Shared/NetCode/custommodels.hpp */
static const int RPC_ID_MODEL_REQUEST = 179;   /* server -> client */
static const int RPC_ID_REQUEST_DFF = 181;     /* client -> server (M2) */
static const int RPC_ID_REQUEST_TXD = 182;     /* client -> server (M2) */
static const int RPC_ID_MODEL_URL = 183;       /* server -> client (M2) */
static const int RPC_ID_FINISH_DOWNLOAD = 184; /* client -> server (M2) */
static const int RPC_ID_DOWNLOAD_COMPLETED = 185; /* server -> client (M2) */
extern int g_rpcFinishDownloadId;

/* ModelType: SDK/include/Server/Components/CustomModels/custommodels.hpp:7-11 */
static const uint8_t MODEL_TYPE_SKIN = 1;
static const uint8_t MODEL_TYPE_OBJECT = 2;

	/* Batas total hanya untuk keselamatan klien; open.mp tidak menetapkan limit
	 * server-side (storage adalah std::vector<ModelInfo*>). */
	static const size_t MAX_REGISTRY_ENTRIES = 65536;

/* Rentang slot ms_modelInfoPtrs yang dipakai untuk menampung model DL.
 * Bagian atas (<18631, kueri tanda tanya) tidak aman; pindai dari 18630 turun. */
static const int INTERNAL_SLOT_SCAN_HIGH = 18630;
static const int INTERNAL_SLOT_SCAN_LOW = 15000;

struct ModelEntry {
	uint8_t type;
	int32_t newId;
	int32_t baseId;
	int32_t virtualWorld;
	uint32_t dffChecksum;
	uint32_t txdChecksum;
	uint32_t dffSize;
	uint32_t txdSize;
	uint8_t timeOn;
	uint8_t timeOff;
	bool liveRegistered = false;
	/* Slot ms_modelInfoPtrs < 20000 tempat model DL benar-benar terpasang.
	 * -1 = belum dialokasikan. Saat liveRegistered, resolve* mengembalikan ini. */
	int32_t internalSlot = -1;
	/* Kunci kepemilikan slot: (type, dffCrc, txdCrc, baseId). Slot hanya boleh
	 * dipakai ulang bila kuncinya identik; bila berbeda, slot dianggap milik
	 * model lain dan tidak disentuh. */
	bool slotKeyValid = false;
	uint8_t slotKey_type = 0;
	uint32_t slotKey_dff = 0;
	uint32_t slotKey_txd = 0;
	int32_t slotKey_base = 0;
};

class CustomModelRegistry {
public:
	struct Stats {
		uint32_t accepted;
		uint32_t rejected;
	};

	void clear()
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		m_entries.clear();
		m_accepted = 0;
		m_rejected = 0;
		m_debugFinishSent = false;
	}

	bool markDebugFinishSent()
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		if (m_debugFinishSent) return false;
		m_debugFinishSent = true;
		return true;
	}

	void noteRejected()
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		++m_rejected;
	}

	Stats stats() const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		Stats s = { m_accepted, m_rejected };
		return s;
	}

	/* Validasi rentang terverifikasi. */
	static bool isValidId(uint8_t type, int32_t id)
	{
		if (type == MODEL_TYPE_SKIN) return id >= MIN_CUSTOM_SKIN_ID && id <= MAX_CUSTOM_SKIN_ID;
		if (type == MODEL_TYPE_OBJECT) return id >= MIN_CUSTOM_OBJECT_ID && id <= MAX_CUSTOM_OBJECT_ID;
		return false;
	}

	/* true bila ditambahkan, false bila ditolak / penuh. Entri dengan newId sama
	 * digantikan (server bisa mengirim ulang). */
	bool upsert(const ModelEntry& entry)
	{
		if (!isValidId(entry.type, entry.newId)) {
			std::lock_guard<std::mutex> lock(m_mutex);
			++m_rejected;
			return false;
		}

		std::lock_guard<std::mutex> lock(m_mutex);
		for (auto& e : m_entries) {
			if (e.type == entry.type && e.newId == entry.newId) {
				e = entry;
				++m_accepted;
				return true;
			}
		}
		if (m_entries.size() >= MAX_REGISTRY_ENTRIES) { ++m_rejected; return false; }
		m_entries.push_back(entry);
		++m_accepted;
		return true;
	}

	size_t size() const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		return m_entries.size();
	}

	/* Salinan baca-only untuk pemanggil. */
	bool find(uint8_t type, int32_t newId, ModelEntry& out) const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (const auto& e : m_entries) {
			if (e.type == type && e.newId == newId) {
				out = e;
				return true;
			}
		}
		return false;
	}

	/* baseId untuk skin custom; fallback 0 bila belum ada. */
	int32_t skinBaseId(int32_t customSkin) const
	{
		ModelEntry e;
		if (find(MODEL_TYPE_SKIN, customSkin, e)) return e.baseId;
		return 0;
	}

	/* Salinan semua entri untuk registrar M3. */
	std::vector<ModelEntry> snapshot() const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		return m_entries;
	}

	bool markLiveRegistered(uint8_t type, int32_t newId)
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (auto& e : m_entries) {
			if (e.type == type && e.newId == newId) {
				e.liveRegistered = true;
				return true;
			}
		}
		return false;
	}

	/* Tetapkan slot internal + kunci kepemilikan untuk sebuah entri. */
	bool assignSlot(uint8_t type, int32_t newId, int32_t internalSlot)
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (auto& e : m_entries) {
			if (e.type == type && e.newId == newId) {
				e.internalSlot = internalSlot;
				e.slotKeyValid = true;
				e.slotKey_type = e.type;
				e.slotKey_dff = e.dffChecksum;
				e.slotKey_txd = e.txdChecksum;
				e.slotKey_base = e.baseId;
				return true;
			}
		}
		return false;
	}

	/* true bila slot internal sudah dipegang entri lain dengan kunci berbeda. */
	bool slotConflict(int32_t internalSlot, uint8_t type, uint32_t dffCrc, uint32_t txdCrc, int32_t baseId) const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (const auto& e : m_entries) {
			if (e.internalSlot != internalSlot || !e.slotKeyValid) continue;
			if (e.slotKey_type == type && e.slotKey_dff == dffCrc &&
					e.slotKey_txd == txdCrc && e.slotKey_base == baseId) {
				return false;
			}
			return true;
		}
		return false;
	}

	/* Slot internal untuk entri (>=0 bila sudah dipetakan). */
	int32_t internalSlot(uint8_t type, int32_t newId) const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (const auto& e : m_entries) {
			if (e.type == type && e.newId == newId) return e.internalSlot;
		}
		return -1;
	}

	/* true bila slot internal tidak dipegang entri mana pun. */
	bool isSlotFree(int32_t internalSlot) const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (const auto& e : m_entries) {
			if (e.internalSlot == internalSlot) return false;
		}
		return true;
	}

	void clearLiveRegistered()
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (auto& e : m_entries) {
			e.liveRegistered = false;
			e.internalSlot = -1;
			e.slotKeyValid = false;
		}
	}

	bool isLiveRegistered(uint8_t type, int32_t newId) const
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		for (const auto& e : m_entries) {
			if (e.type == type && e.newId == newId) return e.liveRegistered;
		}
		return false;
	}

private:
	mutable std::mutex m_mutex;
	std::vector<ModelEntry> m_entries;
	uint32_t m_accepted = 0;
	uint32_t m_rejected = 0;
	bool m_debugFinishSent = false;
};

/* Substitusi skin sesuai aturan M3:
 * - CustomModelID == 0          -> ModelID paket apa adanya (skin 0 valid)
 * - CustomModelID 20001..30000  -> bila live & punya slot internal -> slot
 *                                  (index ms_modelInfoPtrs yang valid);
 *                                  else ModelID bila 0..311; else baseId; else 0
 * Mengembalikan nilai yang aman diteruskan ke game. */
inline int32_t resolveSkinModel(int32_t modelId, int32_t customModelId, const CustomModelRegistry& registry)
{
	if (customModelId == 0) return modelId;
	if (customModelId >= MIN_CUSTOM_SKIN_ID && customModelId <= MAX_CUSTOM_SKIN_ID) {
		if (registry.isLiveRegistered(MODEL_TYPE_SKIN, customModelId)) {
			int32_t slot = registry.internalSlot(MODEL_TYPE_SKIN, customModelId);
			if (slot >= 0) return slot;
			return customModelId;
		}
		if (modelId >= 0 && modelId <= 311) return modelId;
		return registry.skinBaseId(customModelId);
	}
	return modelId;
}

/* Substitusi objek: ID negatif (custom) di luar placeholder -> slot internal
 * bila sudah live (M3); else 18631 placeholder. */
inline int32_t resolveObjectModel(int32_t modelId, const CustomModelRegistry& registry)
{
	if (modelId >= MIN_CUSTOM_OBJECT_ID && modelId <= MAX_CUSTOM_OBJECT_ID) {
		if (registry.isLiveRegistered(MODEL_TYPE_OBJECT, modelId)) {
			int32_t slot = registry.internalSlot(MODEL_TYPE_OBJECT, modelId);
			if (slot >= 0) return slot;
			return modelId;
		}
		return QUESTION_MARK_MODEL_ID;
	}
	if (modelId < 0 && modelId != QUESTION_MARK_MODEL_ID) return QUESTION_MARK_MODEL_ID;
	return modelId;
}

extern CustomModelRegistry g_customModels;

/* Overlay aset per server (seperti FiveM): file dari folder server didahulukan,
 * lalu jatuh ke data dasar. Dipakai hook OS_FileOpen. */
void setServerOverlayPath(const std::string& absoluteDir);
std::string getServerOverlayPath();

} // namespace dl

/* Parser RPC 179 (ModelRequest). Dideklarasikan di luar namespace agar bisa
 * diimplementasikan di NetRPC.cpp tanpa mengubah arsitektur.
 * Format: ref/open.mp/Shared/NetCode/custommodels.hpp:42-56
 * Mengembalikan false bila paket harus dibuang. */
struct RPCParameters;
namespace dl {
void ModelRequestRPC(RPCParameters* rpcParams);
void ModelUrlRPC(RPCParameters* rpcParams);
void DownloadCompletedRPC(RPCParameters* rpcParams);
void UnexpectedModelDownloadRPC(RPCParameters* rpcParams);
}