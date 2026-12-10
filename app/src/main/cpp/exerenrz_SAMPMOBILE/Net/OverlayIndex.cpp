/* @exrn:id-exeren-core */
#include "OverlayIndex.h"

#include <spdlog/spdlog.h>

#include <dirent.h>
#include <sys/stat.h>
#include <limits.h>
#include <stdlib.h>
#include <algorithm>
#include <cctype>

namespace dl {

static const char* kAllowedExtensions[] = {
	// data game
	".dat", ".img", ".ide", ".ipl", ".txd", ".dff", ".col", ".ifp", ".gxt", ".scm",
	".tmb", ".toc", ".cfg", ".txt", ".ini", ".xml", ".json", ".osw", ".stream",
	// model custom DL
	".dff", ".txd"
};

bool isAllowedOverlayExtension(const std::string& path)
{
	std::string lower = path;
	std::transform(lower.begin(), lower.end(), lower.begin(),
			[](unsigned char c) { return (char) std::tolower(c); });
	for (const char* ext : kAllowedExtensions) {
		size_t n = strlen(ext);
		if (lower.size() > n && lower.compare(lower.size() - n, n, ext) == 0) return true;
	}
	return false;
}

std::string sanitizeRelativePath(const std::string& path)
{
	if (path.empty()) return "";
	std::string p = path;
	std::replace(p.begin(), p.end(), '\\', '/');
	if (p[0] == '/') return "";
	/* tolak komponen ".." */
	size_t start = 0;
	while (start <= p.size()) {
		size_t end = p.find('/', start);
		if (end == std::string::npos) end = p.size();
		std::string part = p.substr(start, end - start);
		if (part == "..") return "";
		start = end + 1;
	}
	return p;
}

OverlaySnapshot OverlayIndex::snapshot() const
{
	std::lock_guard<std::mutex> lock(m_mutex);
	return m_snapshot;
}

/* Dipanggil dengan m_mutex sudah dipegang. */
void OverlayIndex::storeLocked(OverlayEntries* next)
{
	m_snapshot = OverlaySnapshot(next);
}

void OverlayIndex::rebuildFromDirectory(const std::string& rootDir)
{
	OverlayEntries* next = new OverlayEntries();
	if (!rootDir.empty()) {
		char realRoot[PATH_MAX];
		if (realpath(rootDir.c_str(), realRoot) == nullptr) {
			spdlog::warn("Overlay: root tidak valid: {}", rootDir);
		}
		else {
			collectDirectory(realRoot, "", *next);
		}
	}
	spdlog::info("Overlay: {} entri dari {}", next->size(), rootDir);
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		storeLocked(next);
	}
}

void OverlayIndex::collectDirectory(const std::string& root, const std::string& relative, OverlayEntries& out)
{
	std::string dirPath = relative.empty() ? root : root + "/" + relative;
	DIR* dir = opendir(dirPath.c_str());
	if (dir == nullptr) return;
	struct dirent* item;
	while ((item = readdir(dir)) != nullptr) {
		if (strcmp(item->d_name, ".") == 0 || strcmp(item->d_name, "..") == 0) continue;
		std::string relChild = relative.empty() ? item->d_name : relative + "/" + item->d_name;
		std::string full = root + "/" + relChild;
		struct stat st;
		if (stat(full.c_str(), &st) != 0) continue;
		if (S_ISDIR(st.st_mode)) {
			collectDirectory(root, relChild, out);
		}
		else if (S_ISREG(st.st_mode) && isAllowedOverlayExtension(relChild)) {
			char real[PATH_MAX];
			if (realpath(full.c_str(), real) == nullptr) continue;
			/* realpath harus tetap di bawah akar (anti symlink keluar). */
			std::string realStr(real);
			std::string rootStr(root);
			if (realStr.compare(0, rootStr.size() + 1, rootStr + "/") != 0) continue;
			std::string lower = relChild;
			std::transform(lower.begin(), lower.end(), lower.begin(),
					[](unsigned char c) { return (char) std::tolower(c); });
			out[lower] = relChild;
		}
	}
	closedir(dir);
}

void OverlayIndex::addEntry(const std::string& rootDir, const std::string& relativePath)
{
	std::string safe = sanitizeRelativePath(relativePath);
	if (safe.empty() || !isAllowedOverlayExtension(safe)) {
		spdlog::warn("Overlay: entri ditolak: {}", relativePath);
		return;
	}
	char realRoot[PATH_MAX], realFile[PATH_MAX];
	if (realpath(rootDir.c_str(), realRoot) == nullptr) return;
	std::string full = std::string(realRoot) + "/" + safe;
	if (realpath(full.c_str(), realFile) == nullptr) return;
	std::string rootStr(realRoot);
	std::string fileStr(realFile);
	if (fileStr.compare(0, rootStr.size() + 1, rootStr + "/") != 0) {
		spdlog::warn("Overlay: path di luar akar ditolak: {}", relativePath);
		return;
	}

	std::string lower = safe;
	std::transform(lower.begin(), lower.end(), lower.begin(),
			[](unsigned char c) { return (char) std::tolower(c); });
	{
		std::lock_guard<std::mutex> lock(m_mutex);
		OverlayEntries* next = m_snapshot ? new OverlayEntries(*m_snapshot) : new OverlayEntries();
		(*next)[lower] = safe;
		storeLocked(next);
	}
}

void OverlayIndex::clear()
{
	std::lock_guard<std::mutex> lock(m_mutex);
	storeLocked(new OverlayEntries());
}

OverlayIndex& globalOverlayIndex()
{
	static OverlayIndex index;
	return index;
}

} // namespace dl