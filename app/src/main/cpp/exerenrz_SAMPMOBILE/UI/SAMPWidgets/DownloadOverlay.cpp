/* @exrn:id-exeren-core */
#include "../UI.h"
#include "../../Net/CustomModelDownloader.h"
#include "../Loc.h"
#include <cmath>
#include <cstdio>

DownloadOverlay::DownloadOverlay()
	: m_hidden(false), m_dragged(false)
{
}

bool DownloadOverlay::hasContent() const
{
	dl::DownloadProgress progress = dl::downloadProgress();
	return progress.active || progress.done > 0 || progress.failed > 0;
}

float DownloadOverlay::headerHeight() const
{
	return UISettings::fontSize() * 1.6f;
}

float DownloadOverlay::tabWidth() const
{
	return size().x * 0.3f;
}

bool DownloadOverlay::contains(const ImVec2& pos) const
{
	if (!hasContent()) return false;
	if (!m_hidden) return Widget::contains(pos);

	const ImVec2 a = absolutePosition();
	return pos.x >= a.x && pos.x <= a.x + tabWidth() && pos.y >= a.y && pos.y <= a.y + headerHeight();
}

void DownloadOverlay::touchPushEvent()
{
	m_dragged = false;
}

void DownloadOverlay::touchMoveEvent(const ImVec2& delta)
{
	if (std::fabs(delta.x) + std::fabs(delta.y) > 2.0f) m_dragged = true;
	if (!m_dragged) return;

	Widget* par = parent();
	ImVec2 next = position() + delta;
	if (par) {
		const float w = m_hidden ? tabWidth() : size().x;
		const float maxX = par->size().x - w;
		const float maxY = par->size().y - (m_hidden ? headerHeight() : size().y);
		if (next.x < 0.0f) next.x = 0.0f;
		if (next.y < 0.0f) next.y = 0.0f;
		if (maxX > 0.0f && next.x > maxX) next.x = maxX;
		if (maxY > 0.0f && next.y > maxY) next.y = maxY;
	}
	setPosition(next);
}

void DownloadOverlay::touchPopEvent()
{
	if (m_dragged) return;

	if (m_hidden) {
		m_hidden = false;
		return;
	}
	const ImVec2 tap = pushAbsolutePos();
	const ImVec2 origin = absolutePosition();
	if (tap.y - origin.y <= headerHeight()) m_hidden = true;
}

void DownloadOverlay::draw(ImGuiRenderer* renderer)
{
	if (!hasContent()) return;

	const ImVec2 pos = absolutePosition();
	const ImVec2 sz = size();

	if (m_hidden) {
		const ImVec2 tabEnd = pos + ImVec2(tabWidth(), headerHeight());
		renderer->drawRect(pos, tabEnd, ImColor(0.055f, 0.078f, 0.094f, 0.92f), true);
		renderer->drawText(pos + ImVec2(10.0f, 4.0f), ImColor(1.0f, 1.0f, 1.0f, 1.0f), std::string(Loc::Get("dl.tab")), false, UISettings::fontSize() * 0.7f);
		return;
	}

	renderer->drawRect(pos, pos + sz, ImColor(0.055f, 0.078f, 0.094f, 0.92f), true);

	dl::DownloadProgress progress = dl::downloadProgress();
	const float lineH = UISettings::fontSize() * 0.9f;
	float y = 8.0f;

	char header[160];
	if (progress.active) {
		snprintf(header, sizeof(header), Loc::Get("dl.downloading"), progress.done + progress.failed, progress.total);
	} else {
		snprintf(header, sizeof(header), Loc::Get("dl.summary"), progress.done, progress.failed, progress.total);
	}
	renderer->drawText(pos + ImVec2(16.0f, y), ImColor(1.0f, 1.0f, 1.0f, 1.0f), std::string(header), false, UISettings::fontSize() * 0.8f);
	y += headerHeight() - 8.0f;

	const std::vector<dl::DownloadItem> items = dl::downloadItems();
	for (const auto& item : items) {
		if (y + lineH > sz.y - 24.0f) break;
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

	const ImVec2 barPos = pos + ImVec2(16.0f, sz.y - 14.0f);
	const ImVec2 barSize = ImVec2(sz.x - 32.0f, 8.0f);
	renderer->drawRect(barPos, barPos + barSize, ImColor(0.16f, 0.20f, 0.23f, 1.0f), true);
	float fraction = progress.total > 0 ? (float) (progress.done + progress.failed) / (float) progress.total : 0.0f;
	if (fraction < 0.0f) fraction = 0.0f;
	if (fraction > 1.0f) fraction = 1.0f;
	renderer->drawRect(barPos, barPos + ImVec2(barSize.x * fraction, barSize.y), ImColor(0.184f, 0.561f, 0.710f, 1.0f), true);
}
