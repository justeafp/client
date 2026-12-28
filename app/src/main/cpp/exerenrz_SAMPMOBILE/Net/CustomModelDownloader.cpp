/* @exrn:id-exeren-core */
#include "CustomModelDownloader.h"
#include "DlModelRegistrar.h"
#include "../Game/Game.h"
#include "NetGame.h"
#include "../Settings.h"
#include "../ProtocolSession.h"
#include "../Java/Java.h"
#include <RakNet/BitStream.h>
#include <spdlog/spdlog.h>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <map>
#include <mutex>
#include <string>
#include <vector>

extern NetGame* pNetGame;

namespace dl {
namespace {

enum class FileState {
	Requested,
	Active,
	Done,
	Failed
};

struct DownloadFile {
	uint32_t checksum = 0;
	std::string ext;
	FileState state = FileState::Requested;
	uint64_t requestedAt = 0;
	uint64_t startedAt = 0;
	uint64_t doneBytes = 0;
	uint64_t totalBytes = 0;
	std::string reason;
};

struct Session {
	uint64_t jobId = 0;
	std::string host;
	int port = 0;
	bool listComplete = false;
	bool finishSent = false;
	int32_t announcedCount = 0;
	std::map<std::string, DownloadFile> files;
};

std::mutex g_mutex;
Session g_session;
uint64_t g_nextJobId = 1;

uint64_t nowMs()
{
	using namespace std::chrono;
	return (uint64_t) duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count();
}

std::string hex8(uint32_t checksum)
{
	char buf[16];
	snprintf(buf, sizeof(buf), "%08x", checksum & 0xFFFFFFFFu);
	return std::string(buf);
}

std::string fileKey(const char* ext, uint32_t checksum)
{
	return std::string(ext ? ext : "") + ":" + hex8(checksum);
}

std::string fileKey(const char* ext, const char* crcHex)
{
	return std::string(ext ? ext : "") + ":" + (crcHex ? crcHex : "");
}

const char* extForType(uint8_t fileType)
{
	if (fileType == 1) return "dff";
	if (fileType == 2) return "txd";
	return nullptr;
}

void sendRequestRpc(uint8_t fileType, uint32_t checksum)
{
	if (!pNetGame || !pNetGame->GetRakClient()) return;
	int rpcId = (fileType == 1) ? RPC_ID_REQUEST_DFF : RPC_ID_REQUEST_TXD;
	RakNet::BitStream bs;
	bs.Write(checksum);
	pNetGame->GetRakClient()->RPC(&rpcId, &bs, HIGH_PRIORITY, RELIABLE, 0, false, UNASSIGNED_NETWORK_ID, nullptr);
	spdlog::info("0.3.DL: Request{} (RPC {}) checksum={:08x}",
		fileType == 1 ? "DFF" : "TXD", rpcId, checksum);
}

} // namespace

void beginSession(const char* host, int port)
{
	uint64_t jobId;
	{
		std::lock_guard<std::mutex> lock(g_mutex);
		jobId = g_nextJobId++;
		g_session = Session();
		g_session.jobId = jobId;
		g_session.host = host ? host : "";
		g_session.port = port;
	}
	if (g_java) g_java->dlCancelDownloads();
	spdlog::info("0.3.DL downloader: sesi baru {}:{} job={}", host ? host : "", port, jobId);
}

void endSession()
{
	uint64_t oldJob;
	{
		std::lock_guard<std::mutex> lock(g_mutex);
		oldJob = g_session.jobId;
		g_session = Session();
		g_nextJobId++;
	}
	if (g_java) g_java->dlCancelDownloads();
	if (oldJob != 0) {
		spdlog::info("0.3.DL downloader: sesi {} dihentikan", oldJob);
	}
}

void onModelEntry(const ModelEntry& entry)
{
	if (!ProtocolSession::isDl()) return;

	struct PendingRequest {
		uint8_t fileType;
		uint32_t checksum;
	};
	std::vector<PendingRequest> requests;
	{
		std::lock_guard<std::mutex> lock(g_mutex);
		if (g_session.jobId == 0) return;

		auto add = [&](uint32_t checksum, const char* ext, uint8_t fileType) {
			if (checksum == 0) return;
			std::string key = fileKey(ext, checksum);
			if (g_session.files.find(key) != g_session.files.end()) return;
			DownloadFile file;
			file.checksum = checksum;
			file.ext = ext;
			file.state = FileState::Requested;
			file.requestedAt = nowMs();
			g_session.files.emplace(key, file);
			requests.push_back({ fileType, checksum });
			if (g_session.finishSent) g_session.finishSent = false;
		};

		add(entry.dffChecksum, "dff", 1);
		add(entry.txdChecksum, "txd", 2);
	}

	for (const auto& req : requests) {
		sendRequestRpc(req.fileType, req.checksum);
	}
}

void onModelListComplete(int32_t announcedCount)
{
	std::lock_guard<std::mutex> lock(g_mutex);
	if (g_session.jobId == 0) return;
	g_session.listComplete = true;
	g_session.announcedCount = announcedCount;
}

void onModelUrl(uint8_t fileType, uint32_t checksum, const char* url)
{
	const char* ext = extForType(fileType);
	if (!ext) {
		spdlog::warn("0.3.DL: ModelUrl fileType={} tidak dikenal, diabaikan", (int) fileType);
		return;
	}
	if (!url || url[0] == '\0') {
		spdlog::warn("0.3.DL: ModelUrl checksum={:08x} URL kosong", checksum);
		return;
	}

	uint64_t jobId = 0;
	std::string host;
	int port = 0;
	bool start = false;
	{
		std::lock_guard<std::mutex> lock(g_mutex);
		if (g_session.jobId == 0) return;
		auto it = g_session.files.find(fileKey(ext, checksum));
		if (it == g_session.files.end()) {
			spdlog::warn("0.3.DL: ModelUrl checksum={:08x} tidak diminta, diabaikan", checksum);
			return;
		}
		if (it->second.state != FileState::Requested) {
			spdlog::warn("0.3.DL: ModelUrl checksum={:08x} duplikat, diabaikan", checksum);
			return;
		}
		it->second.state = FileState::Active;
		it->second.startedAt = nowMs();
		it->second.doneBytes = 0;
		it->second.totalBytes = 0;
		jobId = g_session.jobId;
		host = g_session.host;
		port = g_session.port;
		start = true;
	}

	if (!start) return;
	std::string urlHost(url);
	const size_t schemeEnd = urlHost.find("://");
	if (schemeEnd != std::string::npos) urlHost = urlHost.substr(schemeEnd + 3);
	const size_t hostEnd = urlHost.find_first_of("/:");
	if (hostEnd != std::string::npos) urlHost = urlHost.substr(0, hostEnd);
	spdlog::info("0.3.DL: ModelUrl {} checksum={:08x} urlLen={} host={}", ext, checksum, (int) strlen(url), urlHost);
	if (g_java) {
		g_java->dlStartDownload((long long) jobId, host.c_str(), port, checksum, ext, url);
	} else {
		onDownloadFailed(jobId, hex8(checksum).c_str(), ext, "JNI belum siap");
	}
}

void onDownloadProgress(uint64_t jobId, const char* crcHex, const char* ext, uint64_t done, uint64_t total)
{
	std::lock_guard<std::mutex> lock(g_mutex);
	if (jobId == 0 || jobId != g_session.jobId) return;
	auto it = g_session.files.find(fileKey(ext, crcHex));
	if (it == g_session.files.end()) return;
	it->second.doneBytes = done;
	if (total > 0) it->second.totalBytes = total;
}

void onDownloadComplete(uint64_t jobId, const char* crcHex, const char* ext, const char* path)
{
	std::lock_guard<std::mutex> lock(g_mutex);
	if (jobId == 0 || jobId != g_session.jobId) return;
	auto it = g_session.files.find(fileKey(ext, crcHex));
	if (it == g_session.files.end()) return;
	it->second.state = FileState::Done;
	if (it->second.totalBytes > 0) it->second.doneBytes = it->second.totalBytes;
	spdlog::info("0.3.DL: unduhan selesai {} checksum={} path={}", ext ? ext : "", crcHex ? crcHex : "", path ? path : "");
}

void onDownloadFailed(uint64_t jobId, const char* crcHex, const char* ext, const char* reason)
{
	std::lock_guard<std::mutex> lock(g_mutex);
	if (jobId == 0 || jobId != g_session.jobId) return;
	auto it = g_session.files.find(fileKey(ext, crcHex));
	if (it == g_session.files.end()) return;
	it->second.state = FileState::Failed;
	it->second.reason = reason ? reason : "";
	spdlog::warn("0.3.DL: unduhan gagal {} checksum={} alasan={}", ext ? ext : "", crcHex ? crcHex : "", reason ? reason : "");
}

void processDownloads()
{
	if (!pNetGame || !pNetGame->GetRakClient()) return;

	bool sendFinish = false;
	std::string finishHost;
	int finishPort = 0;
	int total = 0;
	int failed = 0;
	{
		std::lock_guard<std::mutex> lock(g_mutex);
		if (g_session.jobId == 0) return;

		const uint64_t now = nowMs();
		for (auto& kv : g_session.files) {
			DownloadFile& file = kv.second;
			if (file.state == FileState::Requested && now - file.requestedAt > 15000) {
				file.state = FileState::Failed;
				spdlog::warn("0.3.DL: ModelUrl timeout {} checksum={:08x}", file.ext, file.checksum);
			} else if (file.state == FileState::Active && now - file.startedAt > 180000) {
				file.state = FileState::Failed;
				spdlog::warn("0.3.DL: unduhan timeout {} checksum={:08x}", file.ext, file.checksum);
			}
		}

		bool allTerminal = true;
		for (const auto& kv : g_session.files) {
			const DownloadFile& file = kv.second;
			if (file.state == FileState::Requested || file.state == FileState::Active) {
				allTerminal = false;
			} else if (file.state == FileState::Failed) {
				++failed;
			}
		}
		total = (int) g_session.files.size();

		if (g_session.listComplete && !g_session.finishSent && allTerminal) {
			g_session.finishSent = true;
			sendFinish = true;
			finishHost = g_session.host;
			finishPort = g_session.port;
		}
	}

	if (sendFinish) {
		registerCustomModels(finishHost.c_str(), finishPort);
		int* rpcId = &g_rpcFinishDownloadId;
		RakNet::BitStream bsEmpty;
		pNetGame->GetRakClient()->RPC(rpcId, &bsEmpty, HIGH_PRIORITY, RELIABLE, 0, false, UNASSIGNED_NETWORK_ID, nullptr);
		spdlog::info("0.3.DL FinishDownload (184) sent (files={}, failed={})", total, failed);
	}
}

DownloadProgress downloadProgress()
{
	DownloadProgress p;
	std::lock_guard<std::mutex> lock(g_mutex);
	if (g_session.jobId == 0) return p;
	for (const auto& kv : g_session.files) {
		const DownloadFile& file = kv.second;
		++p.total;
		if (file.state == FileState::Done) ++p.done;
		else if (file.state == FileState::Failed) ++p.failed;
		else p.active = true;
		p.bytesDone += file.doneBytes;
		p.bytesTotal += file.totalBytes;
	}
	return p;
}

std::vector<DownloadItem> downloadItems()
{
	std::vector<DownloadItem> items;
	std::lock_guard<std::mutex> lock(g_mutex);
	if (g_session.jobId == 0) return items;
	for (const auto& kv : g_session.files) {
		const DownloadFile& file = kv.second;
		DownloadItem item;
		item.name = file.ext + ":" + hex8(file.checksum);
		switch (file.state) {
			case FileState::Requested: item.state = 0; break;
			case FileState::Active: item.state = 1; break;
			case FileState::Done: item.state = 2; break;
			case FileState::Failed: item.state = 3; break;
		}
		item.doneBytes = file.doneBytes;
		item.totalBytes = file.totalBytes;
		item.reason = file.reason;
		items.push_back(item);
	}
	return items;
}

std::string downloadHost()
{
	std::lock_guard<std::mutex> lock(g_mutex);
	return g_session.host;
}

} // namespace dl
