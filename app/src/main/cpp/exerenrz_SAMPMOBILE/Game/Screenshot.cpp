/* @exrn:id-exeren-core */
#include "Screenshot.h"
#include "../Client.h"

#include <GLES2/gl2.h>
#include <zlib.h>
#include <spdlog/spdlog.h>

#include <atomic>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <string>
#include <thread>
#include <vector>

#include <sys/stat.h>
#include <unistd.h>

namespace {

std::atomic<bool> g_requested{false};

void putU32(std::vector<unsigned char>& out, uint32_t value)
{
	out.push_back((unsigned char) ((value >> 24) & 0xFF));
	out.push_back((unsigned char) ((value >> 16) & 0xFF));
	out.push_back((unsigned char) ((value >> 8) & 0xFF));
	out.push_back((unsigned char) (value & 0xFF));
}

bool writeChunk(FILE* file, const char type[4], const unsigned char* data, uint32_t length)
{
	unsigned char header[8];
	header[0] = (unsigned char) ((length >> 24) & 0xFF);
	header[1] = (unsigned char) ((length >> 16) & 0xFF);
	header[2] = (unsigned char) ((length >> 8) & 0xFF);
	header[3] = (unsigned char) (length & 0xFF);
	memcpy(header + 4, type, 4);
	if (fwrite(header, 1, sizeof(header), file) != sizeof(header)) {
		return false;
	}
	if (length > 0 && fwrite(data, 1, length, file) != length) {
		return false;
	}

	uLong crc = crc32(0L, Z_NULL, 0);
	crc = crc32(crc, (const Bytef*) type, 4);
	if (length > 0) {
		crc = crc32(crc, data, length);
	}
	unsigned char crcBytes[4] = {
		(unsigned char) ((crc >> 24) & 0xFF),
		(unsigned char) ((crc >> 16) & 0xFF),
		(unsigned char) ((crc >> 8) & 0xFF),
		(unsigned char) (crc & 0xFF)
	};
	return fwrite(crcBytes, 1, sizeof(crcBytes), file) == sizeof(crcBytes);
}

bool savePng(const std::string& path, int width, int height, const std::vector<unsigned char>& rgba)
{
	const size_t rowBytes = (size_t) width * 4;
	const size_t stride = rowBytes + 1;
	std::vector<unsigned char> raw((size_t) height * stride);
	if (raw.empty()) {
		return false;
	}

	for (int y = 0; y < height; y++) {
		unsigned char* dst = raw.data() + (size_t) y * stride;
		dst[0] = 0;
		const unsigned char* src = rgba.data() + (size_t) (height - 1 - y) * rowBytes;
		memcpy(dst + 1, src, rowBytes);
	}

	uLongf compressedSize = compressBound(raw.size());
	std::vector<unsigned char> compressed(compressedSize);
	if (compress2(compressed.data(), &compressedSize, raw.data(), raw.size(), Z_DEFAULT_COMPRESSION) != Z_OK) {
		return false;
	}
	compressed.resize(compressedSize);

	FILE* file = fopen(path.c_str(), "wb");
	if (!file) {
		return false;
	}

	static const unsigned char signature[8] = {0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
	bool ok = fwrite(signature, 1, sizeof(signature), file) == sizeof(signature);

	std::vector<unsigned char> ihdr;
	putU32(ihdr, (uint32_t) width);
	putU32(ihdr, (uint32_t) height);
	ihdr.push_back(8);
	ihdr.push_back(6);
	ihdr.push_back(0);
	ihdr.push_back(0);
	ihdr.push_back(0);
	if (ok) {
		ok = writeChunk(file, "IHDR", ihdr.data(), (uint32_t) ihdr.size());
	}
	if (ok) {
		ok = writeChunk(file, "IDAT", compressed.data(), (uint32_t) compressed.size());
	}
	if (ok) {
		ok = writeChunk(file, "IEND", nullptr, 0);
	}
	fclose(file);
	return ok;
}

void saveAsync(int width, int height, std::vector<unsigned char> pixels)
{
	char directory[0xFF];
	snprintf(directory, sizeof(directory), "%sSAMP/screens", Client::gameDir());
	mkdir(directory, 0777);

	char path[0xFF];
	path[0] = '\0';
	for (int index = 1; index < 10000; index++) {
		snprintf(path, sizeof(path), "%s/sa-mp-%03d.png", directory, index);
		if (access(path, F_OK) != 0) {
			break;
		}
	}
	if (path[0] == '\0') {
		return;
	}

	std::string target(path);
	std::thread([target, width, height, pixels = std::move(pixels)]() {
		if (savePng(target, width, height, pixels)) {
			spdlog::info("Screenshot saved: {}", target);
		} else {
			spdlog::error("Screenshot failed: {}", target);
		}
	}).detach();
}

}

bool Screenshot::request()
{
	g_requested.store(true);
	return true;
}

bool Screenshot::captureIfRequested()
{
	if (!g_requested.exchange(false)) {
		return false;
	}

	GLint viewport[4] = {0, 0, 0, 0};
	glGetIntegerv(GL_VIEWPORT, viewport);
	const int width = viewport[2];
	const int height = viewport[3];
	if (width <= 0 || height <= 0) {
		spdlog::error("Screenshot failed: invalid viewport {}x{}", width, height);
		return false;
	}

	std::vector<unsigned char> pixels((size_t) width * (size_t) height * 4);
	glPixelStorei(GL_PACK_ALIGNMENT, 1);
	glReadPixels(viewport[0], viewport[1], width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels.data());
	GLenum error = glGetError();
	if (error != GL_NO_ERROR) {
		spdlog::error("Screenshot glReadPixels error 0x{:X}", (unsigned int) error);
		return false;
	}

	for (size_t i = 3; i < pixels.size(); i += 4) {
		pixels[i] = 255;
	}

	saveAsync(width, height, std::move(pixels));
	return true;
}
