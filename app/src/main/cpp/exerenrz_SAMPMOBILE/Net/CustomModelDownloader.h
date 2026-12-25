#pragma once
/* @exrn:id-exeren-core */

#include <cstdint>
#include "CustomModelRegistry.h"

namespace dl {

/* Sesi unduhan model custom 0.3.DL (M2).
 * State dilindungi mutex; callback Java hanya memperbarui state, sedangkan
 * pengiriman RPC dilakukan dari thread game lewat processDownloads(). */
void beginSession(const char* host, int port);
void endSession();

void onModelEntry(const ModelEntry& entry);
void onModelListComplete(int32_t announcedCount);
void onModelUrl(uint8_t fileType, uint32_t checksum, const char* url);

void onDownloadProgress(uint64_t jobId, const char* crcHex, const char* ext, uint64_t done, uint64_t total);
void onDownloadComplete(uint64_t jobId, const char* crcHex, const char* ext, const char* path);
void onDownloadFailed(uint64_t jobId, const char* crcHex, const char* ext, const char* reason);

void processDownloads();

struct DownloadProgress {
	bool active = false;
	int total = 0;
	int done = 0;
	int failed = 0;
	uint64_t bytesDone = 0;
	uint64_t bytesTotal = 0;
};

DownloadProgress downloadProgress();

} // namespace dl
