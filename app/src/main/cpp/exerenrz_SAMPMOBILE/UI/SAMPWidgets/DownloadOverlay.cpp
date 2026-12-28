/* @exrn:id-exeren-core */
#include "../UI.h"
#include "../../Net/CustomModelDownloader.h"
#include "../Loc.h"
#include <cstdio>

DownloadOverlay::DownloadOverlay()
{
}

void DownloadOverlay::draw(ImGuiRenderer* renderer)
{
	dl::DownloadProgress progress = dl::downloadProgress();
	if (!progress.active && progress.failed == 0 && progress.done == 0) return;

	const ImVec2 pos = absolutePosition();
	const ImVec2 sz = size();
	renderer->drawRect(pos, pos + sz, ImColor(0.055f, 0.078f, 0.094f, 0.92f), true);

	const float lineH = UISettings::fontSize() * 0.9f;
	float y = 12.0f;

	char header[160];
	if (progress.active) {
		snprintf(header, sizeof(header), Loc::Get("dl.downloading"), progress.done + progress.failed, progress.total);
	} else {
		snprintf(header, sizeof(header), Loc::Get("dl.summary"), progress.done, progress.failed, progress.total);
	}
	renderer->drawText(pos + ImVec2(16.0f, y), ImColor(1.0f, 1.0f, 1.0f, 1.0f), std::string(header), false, UISettings::fontSize() * 0.8f);
	y += lineH * 1.4f;

	const std::vector<dl::DownloadItem> items = dl::downloadItems();
	for (const auto& item : items) {
		if (pos.y + y > pos.y + sz.y - 12.0f) break;
		const char* status = "menunggu";
		ImColor color(0.7f, 0.7f, 0.7f, 1.0f);
		if (item.state == 1) { status = "mengunduh"; color = ImColor(0.184f, 0.561f, 0.710f, 1.0f); }
		else if (item.state == 2) { status = "selesai"; color = ImColor(0.3f, 0.85f, 0.45f, 1.0f); }
		else if (item.state == 3) { status = "gagal"; color = ImColor(0.95f, 0.35f, 0.35f, 1.0f); }

		char line[256];
		if (item.state == 3 && !item.reason.empty()) {
			snprintf(line, sizeof(line), "%s  %s  (%s)", item.name.c_str(), status, item.reason.c_str());
		} else {
			snprintf(line, sizeof(line), "%s  %s", item.name.c_str(), status);
		}
		renderer->drawText(pos + ImVec2(16.0f, y), color, std::string(line), false, UISettings::fontSize() * 0.7f);
		y += lineH;
	}

	const ImVec2 barPos = pos + ImVec2(16.0f, sz.y - 24.0f);
	const ImVec2 barSize = ImVec2(sz.x - 32.0f, 8.0f);
	renderer->drawRect(barPos, barPos + barSize, ImColor(0.16f, 0.20f, 0.23f, 1.0f), true);
	float fraction = progress.total > 0 ? (float) (progress.done + progress.failed) / (float) progress.total : 0.0f;
	if (fraction < 0.0f) fraction = 0.0f;
	if (fraction > 1.0f) fraction = 1.0f;
	renderer->drawRect(barPos, barPos + ImVec2(barSize.x * fraction, barSize.y), ImColor(0.184f, 0.561f, 0.710f, 1.0f), true);
}
