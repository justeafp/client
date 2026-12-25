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
	if (!progress.active) return;

	const ImVec2 pos = absolutePosition();
	const ImVec2 sz = size();
	renderer->drawRect(pos, pos + sz, ImColor(0.055f, 0.078f, 0.094f, 0.92f), true);

	char text[128];
	snprintf(text, sizeof(text), Loc::Get("dl.downloading"), progress.done + progress.failed, progress.total);
	renderer->drawText(pos + ImVec2(16.0f, 12.0f), ImColor(1.0f, 1.0f, 1.0f, 1.0f), std::string(text), false, UISettings::fontSize() * 0.8f);

	const ImVec2 barPos = pos + ImVec2(16.0f, sz.y - 24.0f);
	const ImVec2 barSize = ImVec2(sz.x - 32.0f, 8.0f);
	renderer->drawRect(barPos, barPos + barSize, ImColor(0.16f, 0.20f, 0.23f, 1.0f), true);
	float fraction = progress.total > 0 ? (float) (progress.done + progress.failed) / (float) progress.total : 0.0f;
	if (fraction < 0.0f) fraction = 0.0f;
	if (fraction > 1.0f) fraction = 1.0f;
	renderer->drawRect(barPos, barPos + ImVec2(barSize.x * fraction, barSize.y), ImColor(0.184f, 0.561f, 0.710f, 1.0f), true);
}
