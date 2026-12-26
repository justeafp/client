/* @exrn:id-exeren-core */
#include "DlImgPacker.h"

#include <zlib.h>

#include <algorithm>
#include <cctype>
#include <cstdio>
#include <cstring>
#include <utility>

namespace dl {

namespace {

/* ---- RenderWare ---- */

constexpr uint32_t kRwChunkStruct = 0x01;
constexpr uint32_t kRwChunkExtension = 0x03;
constexpr uint32_t kRwChunkCamera = 0x05;
constexpr uint32_t kRwChunkFrameList = 0x0E;
constexpr uint32_t kRwChunkGeometry = 0x0F;
constexpr uint32_t kRwChunkClump = 0x10;
constexpr uint32_t kRwChunkLight = 0x12;
constexpr uint32_t kRwChunkAtomic = 0x14;
constexpr uint32_t kRwChunkTextureNative = 0x15;
constexpr uint32_t kRwChunkTexDictionary = 0x16;
constexpr uint32_t kRwChunkGeometryList = 0x1A;
constexpr size_t kRwChunkHeaderSize = 12;

constexpr uint32_t kRwLibraryBaseVersion = 0x34000;
constexpr uint32_t kRwLibraryCurrentVersion = 0x36003;
/* RWLIBRARYIDPACK(0x36003, 0xFFFF). */
constexpr uint32_t kRwLibraryIdV36003 = 0x1803FFFF;

constexpr int32_t kRwPlatformD3d9 = 9;
constexpr int32_t kRwPlatformEs2Dxt = 10;
constexpr int32_t kRwPlatformEs2Unc = 13;

constexpr uint32_t kD3dFmtA8R8G8B8 = 21;
constexpr uint32_t kD3dFmtX8R8G8B8 = 22;
constexpr uint32_t kD3dFmtDxt1 = 0x31545844;
constexpr uint32_t kD3dFmtDxt3 = 0x33545844;
constexpr uint32_t kD3dFmtDxt5 = 0x35545844;

constexpr uint32_t kRwRasterTypeTexture = 4;
constexpr uint32_t kRwRasterFormat8888 = 0x500;
constexpr uint32_t kRwRasterFormatMipmap = 0x8000;

constexpr uint32_t kGeometryFlagNative = 0x01000000;

constexpr uint32_t kMaxTextureDim = 8192;
constexpr uint32_t kMaxTexturePixels = 16u * 1024u * 1024u;
constexpr uint32_t kMaxDffFrames = 4096;
constexpr uint32_t kMaxDffGeometries = 4096;
constexpr uint32_t kMaxDffAtomics = 4096;
constexpr uint32_t kMaxDffLights = 1024;
constexpr uint32_t kMaxDffCameras = 256;
constexpr uint32_t kMaxGeometryTriangles = 2000000u;
constexpr uint32_t kMaxGeometryVertices = 2000000u;
constexpr uint32_t kMaxGeometryMorphTargets = 8u;

struct RwChunk {
	uint32_t type = 0;
	uint32_t length = 0;
	uint32_t libraryId = 0;
	uint32_t version = 0;
	size_t headerOffset = 0;
	size_t payloadOffset = 0;
	size_t nextOffset = 0;
};

uint16_t readU16(const uint8_t* p)
{
	return (uint16_t) ((uint32_t) p[0] | ((uint32_t) p[1] << 8));
}

uint32_t readU32(const uint8_t* p)
{
	return (uint32_t) p[0] | ((uint32_t) p[1] << 8) | ((uint32_t) p[2] << 16) |
			((uint32_t) p[3] << 24);
}

int32_t readI32(const uint8_t* p)
{
	return (int32_t) readU32(p);
}

void writeU16(std::vector<uint8_t>& out, uint16_t v)
{
	out.push_back((uint8_t) (v & 0xFF));
	out.push_back((uint8_t) (v >> 8));
}

void writeU32(std::vector<uint8_t>& out, uint32_t v)
{
	out.push_back((uint8_t) (v & 0xFF));
	out.push_back((uint8_t) ((v >> 8) & 0xFF));
	out.push_back((uint8_t) ((v >> 16) & 0xFF));
	out.push_back((uint8_t) ((v >> 24) & 0xFF));
}

std::string hex32(uint32_t v)
{
	char buf[16];
	std::snprintf(buf, sizeof(buf), "0x%08x", v);
	return std::string(buf);
}

uint32_t decodeRwVersion(uint32_t libraryId)
{
	/* Stream lama menyimpan versi polos; stream baru RWLIBRARYIDPACK(versi, build). */
	if ((libraryId & 0xFFFF0000u) == 0) {
		return libraryId << 8;
	}
	return (((libraryId >> 14) & 0x3FF00u) + 0x30000u) | ((libraryId >> 16) & 0x3Fu);
}

bool isKnownRwVersion(uint32_t version)
{
	return version >= kRwLibraryBaseVersion && version <= kRwLibraryCurrentVersion;
}

bool readChunkAt(const uint8_t* data, size_t limit, size_t offset, RwChunk& out, std::string& err)
{
	if (offset > limit || limit - offset < kRwChunkHeaderSize) {
		err = "chunk RenderWare terpotong (header < 12 byte)";
		return false;
	}
	out.headerOffset = offset;
	out.type = readU32(data + offset);
	out.length = readU32(data + offset + 4);
	out.libraryId = readU32(data + offset + 8);
	out.version = decodeRwVersion(out.libraryId);
	out.payloadOffset = offset + kRwChunkHeaderSize;
	if ((uint64_t) out.length > (uint64_t) (limit - out.payloadOffset)) {
		err = "ukuran chunk RenderWare " + hex32(out.type) + " (" + std::to_string(out.length) +
				" byte) melebihi data yang tersedia";
		return false;
	}
	out.nextOffset = out.payloadOffset + out.length;
	return true;
}

/* Meniru RwStreamFindChunk: chunk core (<= 0x14) atau 0x2b boleh dilewati,
 * chunk plugin (kecuali 0x2b) menghentikan pencarian. */
bool findSubChunk(const uint8_t* data, size_t start, size_t end, uint32_t wantedType,
		RwChunk& out, std::string& err)
{
	size_t pos = start;
	while (pos < end) {
		RwChunk ch;
		if (!readChunkAt(data, end, pos, ch, err)) {
			return false;
		}
		if (ch.type == wantedType) {
			out = ch;
			return true;
		}
		if (ch.type != 0x2Bu && ch.type > 0x14u) {
			err = "chunk tak terduga " + hex32(ch.type) + " saat mencari chunk " + hex32(wantedType);
			return false;
		}
		pos = ch.nextOffset;
	}
	err = "chunk " + hex32(wantedType) + " tidak ditemukan";
	return false;
}

bool nulWithin(const uint8_t* p, size_t n)
{
	return std::memchr(p, 0, n) != nullptr;
}

/* ---- SHA-256 ---- */

inline uint32_t rotr32(uint32_t v, uint32_t n)
{
	return (v >> n) | (v << (32u - n));
}

class Sha256 {
public:
	void update(const uint8_t* data, size_t len)
	{
		m_totalBytes += len;
		while (len > 0) {
			size_t take = 64u - m_bufLen;
			if (take > len) {
				take = len;
			}
			std::memcpy(m_buffer + m_bufLen, data, take);
			m_bufLen += take;
			data += take;
			len -= take;
			if (m_bufLen == 64u) {
				transform(m_buffer);
				m_bufLen = 0;
			}
		}
	}

	void finish(uint8_t out[32])
	{
		const uint64_t totalBits = m_totalBytes * 8u;
		uint8_t padByte = 0x80;
		update(&padByte, 1);
		static const uint8_t zeros[64] = { 0 };
		while (m_bufLen != 56u) {
			update(zeros, 1);
		}
		uint8_t lenBytes[8];
		for (int i = 0; i < 8; i++) {
			lenBytes[i] = (uint8_t) ((totalBits >> (56 - i * 8)) & 0xFFu);
		}
		update(lenBytes, 8);
		for (int i = 0; i < 8; i++) {
			out[i * 4 + 0] = (uint8_t) ((m_state[i] >> 24) & 0xFFu);
			out[i * 4 + 1] = (uint8_t) ((m_state[i] >> 16) & 0xFFu);
			out[i * 4 + 2] = (uint8_t) ((m_state[i] >> 8) & 0xFFu);
			out[i * 4 + 3] = (uint8_t) (m_state[i] & 0xFFu);
		}
	}

private:
	void transform(const uint8_t block[64])
	{
		static const uint32_t k[64] = {
			0x428a2f98u, 0x71374491u, 0xb5c0fbcfu, 0xe9b5dba5u, 0x3956c25bu, 0x59f111f1u,
			0x923f82a4u, 0xab1c5ed5u, 0xd807aa98u, 0x12835b01u, 0x243185beu, 0x550c7dc3u,
			0x72be5d74u, 0x80deb1feu, 0x9bdc06a7u, 0xc19bf174u, 0xe49b69c1u, 0xefbe4786u,
			0x0fc19dc6u, 0x240ca1ccu, 0x2de92c6fu, 0x4a7484aau, 0x5cb0a9dcu, 0x76f988dau,
			0x983e5152u, 0xa831c66du, 0xb00327c8u, 0xbf597fc7u, 0xc6e00bf3u, 0xd5a79147u,
			0x06ca6351u, 0x14292967u, 0x27b70a85u, 0x2e1b2138u, 0x4d2c6dfcu, 0x53380d13u,
			0x650a7354u, 0x766a0abbu, 0x81c2c92eu, 0x92722c85u, 0xa2bfe8a1u, 0xa81a664bu,
			0xc24b8b70u, 0xc76c51a3u, 0xd192e819u, 0xd6990624u, 0xf40e3585u, 0x106aa070u,
			0x19a4c116u, 0x1e376c08u, 0x2748774cu, 0x34b0bcb5u, 0x391c0cb3u, 0x4ed8aa4au,
			0x5b9cca4fu, 0x682e6ff3u, 0x748f82eeu, 0x78a5636fu, 0x84c87814u, 0x8cc70208u,
			0x90befffau, 0xa4506cebu, 0xbef9a3f7u, 0xc67178f2u
		};
		uint32_t w[64];
		for (int i = 0; i < 16; i++) {
			w[i] = readU32(block + i * 4);
		}
		for (int i = 16; i < 64; i++) {
			const uint32_t s0 = rotr32(w[i - 15], 7) ^ rotr32(w[i - 15], 18) ^ (w[i - 15] >> 3);
			const uint32_t s1 = rotr32(w[i - 2], 17) ^ rotr32(w[i - 2], 19) ^ (w[i - 2] >> 10);
			w[i] = w[i - 16] + s0 + w[i - 7] + s1;
		}
		uint32_t a = m_state[0];
		uint32_t b = m_state[1];
		uint32_t c = m_state[2];
		uint32_t d = m_state[3];
		uint32_t e = m_state[4];
		uint32_t f = m_state[5];
		uint32_t g = m_state[6];
		uint32_t h = m_state[7];
		for (int i = 0; i < 64; i++) {
			const uint32_t s1 = rotr32(e, 6) ^ rotr32(e, 11) ^ rotr32(e, 25);
			const uint32_t ch = (e & f) ^ (~e & g);
			const uint32_t temp1 = h + s1 + ch + k[i] + w[i];
			const uint32_t s0 = rotr32(a, 2) ^ rotr32(a, 13) ^ rotr32(a, 22);
			const uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
			const uint32_t temp2 = s0 + maj;
			h = g;
			g = f;
			f = e;
			e = d + temp1;
			d = c;
			c = b;
			b = a;
			a = temp1 + temp2;
		}
		m_state[0] += a;
		m_state[1] += b;
		m_state[2] += c;
		m_state[3] += d;
		m_state[4] += e;
		m_state[5] += f;
		m_state[6] += g;
		m_state[7] += h;
	}

	uint32_t m_state[8] = { 0x6a09e667u, 0xbb67ae85u, 0x3c6ef372u, 0xa54ff53au,
			0x510e527fu, 0x9b05688cu, 0x1f83d9abu, 0x5be0cd19u };
	uint64_t m_totalBytes = 0;
	uint8_t m_buffer[64];
	size_t m_bufLen = 0;
};

/* ---- DFF ---- */

bool validateGeometryChunk(const uint8_t* data, const RwChunk& geometryChunk, std::string& err)
{
	RwChunk geomStruct;
	if (!findSubChunk(data, geometryChunk.payloadOffset, geometryChunk.nextOffset, kRwChunkStruct,
				geomStruct, err)) {
		return false;
	}
	if (geomStruct.length < 16) {
		err = "rwID_STRUCT geometri kurang dari 16 byte";
		return false;
	}
	const uint8_t* p = data + geomStruct.payloadOffset;
	const uint32_t format = readU32(p);
	const uint32_t numTriangles = readU32(p + 4);
	const uint32_t numVertices = readU32(p + 8);
	const uint32_t numMorphTargets = readU32(p + 12);
	if (numTriangles > kMaxGeometryTriangles || numVertices > kMaxGeometryVertices) {
		err = "jumlah triangle/vertex geometri DFF tidak wajar";
		return false;
	}
	if (numMorphTargets == 0 || numMorphTargets > kMaxGeometryMorphTargets) {
		err = "jumlah morph target geometri DFF tidak wajar";
		return false;
	}
	if (!(format & kGeometryFlagNative)) {
		/* Batas bawah isi: header struct + triangles + sphere milik tiap morph
		 * target + posisi vertex. */
		const uint64_t consumed = (uint64_t) (geomStruct.nextOffset - geometryChunk.payloadOffset);
		const uint64_t need = consumed + (uint64_t) numTriangles * 8u +
				(uint64_t) numMorphTargets * 24u + (uint64_t) numVertices * 12u;
		if (need > (uint64_t) geometryChunk.length) {
			err = "isi chunk geometri DFF terpotong";
			return false;
		}
	}
	return true;
}

bool validateFrameListChunk(const uint8_t* data, const RwChunk& frameList, uint32_t& outNumFrames,
		std::string& err)
{
	RwChunk st;
	if (!findSubChunk(data, frameList.payloadOffset, frameList.nextOffset, kRwChunkStruct, st, err)) {
		return false;
	}
	if (st.length < 4) {
		err = "rwID_STRUCT framelist kurang dari 4 byte";
		return false;
	}
	const int32_t numFrames = readI32(data + st.payloadOffset);
	if (numFrames < 1) {
		err = "jumlah frame DFF kurang dari 1";
		return false;
	}
	if (numFrames > (int32_t) kMaxDffFrames) {
		err = "jumlah frame DFF tidak wajar";
		return false;
	}
	/* _rwFrameListStreamRead membaca 4 byte jumlah frame lalu numFrames * 56 byte. */
	if ((uint64_t) 4u + (uint64_t) numFrames * 56u != (uint64_t) st.length) {
		err = "ukuran rwID_STRUCT framelist tidak sesuai jumlah frame";
		return false;
	}
	outNumFrames = (uint32_t) numFrames;
	return true;
}

bool validateGeometryListChunk(const uint8_t* data, const RwChunk& geoList,
		uint32_t& outNumGeometries, std::string& err)
{
	RwChunk st;
	if (!findSubChunk(data, geoList.payloadOffset, geoList.nextOffset, kRwChunkStruct, st, err)) {
		return false;
	}
	if (st.length != 4) {
		err = "rwID_STRUCT geometrylist harus 4 byte";
		return false;
	}
	const int32_t numGeoms = readI32(data + st.payloadOffset);
	if (numGeoms < 0) {
		err = "numGeoms DFF negatif";
		return false;
	}
	if (numGeoms > (int32_t) kMaxDffGeometries) {
		err = "jumlah geometri DFF tidak wajar";
		return false;
	}
	uint32_t count = 0;
	size_t pos = st.nextOffset;
	while (pos < geoList.nextOffset) {
		RwChunk ch;
		if (!readChunkAt(data, geoList.nextOffset, pos, ch, err)) {
			return false;
		}
		if (ch.type == kRwChunkGeometry) {
			++count;
			if (!validateGeometryChunk(data, ch, err)) {
				return false;
			}
		}
		pos = ch.nextOffset;
	}
	if ((uint32_t) numGeoms != count) {
		err = "jumlah chunk GEOMETRY (" + std::to_string(count) + ") tidak sama dengan numGeoms (" +
				std::to_string(numGeoms) + ")";
		return false;
	}
	outNumGeometries = (uint32_t) numGeoms;
	return true;
}

bool validateAtomicChunk(const uint8_t* data, const RwChunk& atomic, uint32_t numFrames,
		uint32_t numGeometries, std::string& err)
{
	RwChunk st;
	if (!findSubChunk(data, atomic.payloadOffset, atomic.nextOffset, kRwChunkStruct, st, err)) {
		return false;
	}
	/* ClumpAtomicGtaStreamRead membaca `size` byte ke _rpAtomicBinary 16 byte;
	 * size > 16 akan menimpa stack. */
	if (st.length != 16) {
		err = "rwID_STRUCT atomic harus 16 byte (ditemukan " + std::to_string(st.length) + " byte)";
		return false;
	}
	const uint8_t* p = data + st.payloadOffset;
	const int32_t frameIndex = readI32(p);
	const int32_t geomIndex = readI32(p + 4);
	if (frameIndex < 0 || (uint32_t) frameIndex >= numFrames) {
		err = "frameIndex atomic " + std::to_string(frameIndex) + " di luar jangkauan (" +
				std::to_string(numFrames) + " frame)";
		return false;
	}
	if (numGeometries > 0) {
		if (geomIndex < 0 || (uint32_t) geomIndex >= numGeometries) {
			err = "geomIndex atomic " + std::to_string(geomIndex) + " di luar jangkauan (" +
					std::to_string(numGeometries) + " geometri)";
			return false;
		}
	}
	else {
		/* Tanpa geometri di clump, geometri tertanam langsung di dalam atomic. */
		RwChunk geom;
		if (!findSubChunk(data, st.nextOffset, atomic.nextOffset, kRwChunkGeometry, geom, err)) {
			return false;
		}
		if (!validateGeometryChunk(data, geom, err)) {
			return false;
		}
	}
	return true;
}

/* ---- TXD ---- */

enum class D3dFormat {
	Rgba8888,
	Rgb888,
	Dxt1,
	Dxt3,
	Dxt5,
	Unsupported
};

D3dFormat classifyD3dFormat(uint32_t d3dFormat)
{
	switch (d3dFormat) {
	case kD3dFmtA8R8G8B8:
		return D3dFormat::Rgba8888;
	case kD3dFmtX8R8G8B8:
		return D3dFormat::Rgb888;
	case kD3dFmtDxt1:
		return D3dFormat::Dxt1;
	case kD3dFmtDxt3:
		return D3dFormat::Dxt3;
	case kD3dFmtDxt5:
		return D3dFormat::Dxt5;
	default:
		return D3dFormat::Unsupported;
	}
}

uint64_t d3d9MipSizeBytes(D3dFormat fmt, uint32_t w, uint32_t h)
{
	switch (fmt) {
	case D3dFormat::Rgba8888:
	case D3dFormat::Rgb888:
		return (uint64_t) w * h * 4u;
	case D3dFormat::Dxt1: {
		const uint64_t bw = (w + 3u) / 4u;
		const uint64_t bh = (h + 3u) / 4u;
		return bw * bh * 8u;
	}
	case D3dFormat::Dxt3:
	case D3dFormat::Dxt5: {
		const uint64_t bw = (w + 3u) / 4u;
		const uint64_t bh = (h + 3u) / 4u;
		return bw * bh * 16u;
	}
	default:
		return 0;
	}
}

uint32_t fullChainMipCount(uint32_t width, uint32_t height)
{
	uint32_t n = 1;
	uint32_t w = width;
	uint32_t h = height;
	while (w != 1 || h != 1) {
		++n;
		w = w > 1 ? (w >> 1) : 1;
		h = h > 1 ? (h >> 1) : 1;
	}
	return n;
}

struct D3d9NativeInfo {
	uint32_t filterAndAddress = 0;
	uint32_t d3dFormat = 0;
	uint32_t width = 0;
	uint32_t height = 0;
	uint32_t numMipLevels = 0;
	uint32_t type = 0;
	uint32_t flags = 0;
	const uint8_t* name = nullptr;
	const uint8_t* mask = nullptr;
};

bool parseD3d9Native(const uint8_t* p, size_t len, D3d9NativeInfo& out, std::string& err)
{
	/* id(4) + filterAndAddress(4) + name(32) + mask(32) + raster(16). */
	if (len < 88) {
		err = "data tekstur D3D9 terlalu pendek (< 88 byte)";
		return false;
	}
	out.filterAndAddress = readU32(p + 4);
	out.name = p + 8;
	out.mask = p + 40;
	out.d3dFormat = readU32(p + 76);
	out.width = readU16(p + 80);
	out.height = readU16(p + 82);
	out.type = p[86];
	out.numMipLevels = p[85];
	out.flags = p[87];
	if (out.width == 0 || out.height == 0 || out.width > kMaxTextureDim ||
			out.height > kMaxTextureDim ||
			(uint64_t) out.width * out.height > (uint64_t) kMaxTexturePixels) {
		err = "dimensi tekstur D3D9 tidak wajar (" + std::to_string(out.width) + "x" +
				std::to_string(out.height) + ")";
		return false;
	}
	if (out.flags & 2u) {
		err = "tekstur D3D9 cube map belum didukung";
		return false;
	}
	if (out.numMipLevels == 0) {
		err = "numMipLevels tekstur D3D9 0";
		return false;
	}
	if (!nulWithin(out.name, 32) || !nulWithin(out.mask, 32)) {
		err = "nama/mask tekstur D3D9 tidak di-NUL-terminate dalam 32 byte";
		return false;
	}
	if (classifyD3dFormat(out.d3dFormat) == D3dFormat::Unsupported) {
		err = "d3dFormat tekstur D3D9 tidak didukung: " + hex32(out.d3dFormat);
		return false;
	}
	return true;
}

/* Mengikuti loop _rwOpenGLNativeTextureReadD3D9: numMipLevels == 1 -> satu mip,
 * selain itu membaca sampai 1x1. */
bool validateD3d9Mips(const uint8_t* p, size_t len, const D3d9NativeInfo& info, std::string& err)
{
	const D3dFormat fmt = classifyD3dFormat(info.d3dFormat);
	size_t pos = 88;
	uint32_t curW = info.width;
	uint32_t curH = info.height;
	for (;;) {
		if (len - pos < 4) {
			err = "data mip tekstur D3D9 terpotong (field ukuran)";
			return false;
		}
		const uint32_t mipSize = readU32(p + pos);
		pos += 4;
		const uint64_t expect = d3d9MipSizeBytes(fmt, curW, curH);
		if ((uint64_t) mipSize != expect) {
			err = "ukuran mip tekstur D3D9 tidak sesuai format (" + std::to_string(mipSize) +
					" != " + std::to_string(expect) + ")";
			return false;
		}
		if ((uint64_t) mipSize > (uint64_t) (len - pos)) {
			err = "data mip tekstur D3D9 terpotong";
			return false;
		}
		pos += mipSize;
		if (curW == 1 && curH == 1) {
			break;
		}
		if (info.numMipLevels == 1) {
			break;
		}
		curH = curH > 2 ? (curH >> 1) : 1;
		curW = curW > 2 ? (curW >> 1) : 1;
	}
	return true;
}

/* Jalur generik ES2: _rwOpenGLNativeTexture + names + NativeTextureInfo 20 byte + data. */
bool validateEs2Native(const uint8_t* p, size_t len, std::string& err)
{
	if (len < 116) {
		err = "data tekstur ES2 terlalu pendek (< 116 byte)";
		return false;
	}
	if (!nulWithin(p + 32, 32) || !nulWithin(p + 64, 32)) {
		err = "nama/mask tekstur ES2 tidak di-NUL-terminate dalam 32 byte";
		return false;
	}
	const uint8_t* info = p + 96;
	const uint8_t* dataPtr = p + 116;
	const uint32_t numLevels = info[0];
	const uint32_t width = readU16(info + 4);
	const uint32_t height = readU16(info + 6);
	const uint32_t format = readU32(info + 8);
	const uint32_t allPixelSize = readU32(info + 12);
	if (width == 0 || height == 0 || width > kMaxTextureDim || height > kMaxTextureDim ||
			(uint64_t) width * height > (uint64_t) kMaxTexturePixels) {
		err = "dimensi tekstur ES2 tidak wajar (" + std::to_string(width) + "x" +
				std::to_string(height) + ")";
		return false;
	}
	if (numLevels == 0) {
		err = "numLevels tekstur ES2 0";
		return false;
	}
	if ((uint64_t) allPixelSize > (uint64_t) (len - 116)) {
		err = "data piksel tekstur ES2 melebihi rwID_STRUCT";
		return false;
	}
	if (format == 0) {
		/* Tidak terkompresi: 16 bit per texel; engine membaca sampai 1x1 bila numLevels != 1. */
		uint64_t expected = 0;
		uint32_t w = width;
		uint32_t h = height;
		for (;;) {
			expected += (uint64_t) w * h * 2u;
			if (w == 1 && h == 1) {
				break;
			}
			if (numLevels == 1) {
				break;
			}
			w = w > 2 ? (w >> 1) : 1;
			h = h > 2 ? (h >> 1) : 1;
		}
		if ((uint64_t) allPixelSize < expected) {
			err = "data piksel tekstur ES2 tidak lengkap";
			return false;
		}
		return true;
	}
	/* Terkompresi: diawali tabel numLevels ukuran mip. Bila numLevels > 1, engine
	 * membaca mip sampai 1x1 sambil mengindeks mipSizes[curMip], jadi numLevels
	 * harus sama dengan panjang rantai mip penuh. */
	const uint32_t chain = fullChainMipCount(width, height);
	if (numLevels > 1 && numLevels != chain) {
		err = "numLevels tekstur ES2 terkompresi tidak sesuai rantai mip (" +
				std::to_string(numLevels) + " != " + std::to_string(chain) + ")";
		return false;
	}
	if ((uint64_t) numLevels * 4u > (uint64_t) allPixelSize) {
		err = "tabel ukuran mip tekstur ES2 terpotong";
		return false;
	}
	const uint32_t mipsRead = numLevels == 1 ? 1u : chain;
	uint64_t sum = (uint64_t) numLevels * 4u;
	for (uint32_t i = 0; i < mipsRead; i++) {
		sum += readU32(dataPtr + i * 4u);
	}
	if (sum > (uint64_t) allPixelSize) {
		err = "data mip tekstur ES2 terkompresi tidak lengkap";
		return false;
	}
	return true;
}

bool validateNativeTextureChunk(const uint8_t* data, const RwChunk& texNative, std::string& err)
{
	RwChunk st;
	if (!findSubChunk(data, texNative.payloadOffset, texNative.nextOffset, kRwChunkStruct, st, err)) {
		return false;
	}
	if (st.length < 4) {
		err = "rwID_STRUCT native texture kurang dari 4 byte";
		return false;
	}
	const uint8_t* p = data + st.payloadOffset;
	const int32_t platform = readI32(p);
	if (platform == kRwPlatformD3d9) {
		D3d9NativeInfo info;
		if (!parseD3d9Native(p, st.length, info, err)) {
			return false;
		}
		return validateD3d9Mips(p, st.length, info, err);
	}
	if (platform >= kRwPlatformEs2Dxt && platform <= kRwPlatformEs2Unc) {
		return validateEs2Native(p, st.length, err);
	}
	err = "platform native texture " + std::to_string(platform) +
			" belum didukung (hanya PCD3D9/ES2)";
	return false;
}

bool parseTxdHeader(const uint8_t* data, size_t size, RwChunk& outTop, RwChunk& outStruct,
		uint32_t& outNumTextures, std::string& err)
{
	if (size < kRwChunkHeaderSize) {
		err = "TXD terlalu kecil untuk header RenderWare";
		return false;
	}
	if (!readChunkAt(data, size, 0, outTop, err)) {
		return false;
	}
	if (outTop.type != kRwChunkTexDictionary) {
		err = "chunk teratas TXD bukan rwID_TEXDICTIONARY (0x16): " + hex32(outTop.type);
		return false;
	}
	if (!isKnownRwVersion(outTop.version)) {
		err = "versi RenderWare TXD tidak dikenal: " + hex32(outTop.version);
		return false;
	}
	if (!readChunkAt(data, outTop.nextOffset, outTop.payloadOffset, outStruct, err)) {
		return false;
	}
	if (outStruct.type != kRwChunkStruct) {
		err = "TEXDICTIONARY harus diawali rwID_STRUCT (0x01)";
		return false;
	}
	/* RwTexDictionaryGtaStreamRead membaca `size` byte ke rwStreamTexDictionary 4 byte. */
	if (outStruct.length != 4) {
		err = "rwID_STRUCT TEXDICTIONARY harus 4 byte (ditemukan " +
				std::to_string(outStruct.length) + " byte)";
		return false;
	}
	outNumTextures = readU16(data + outStruct.payloadOffset);
	return true;
}

/* ---- Decoder piksel DXT ---- */

void rgb565ToRgb(uint16_t c, uint8_t out[3])
{
	const uint32_t r = (c >> 11) & 0x1Fu;
	const uint32_t g = (c >> 5) & 0x3Fu;
	const uint32_t b = c & 0x1Fu;
	out[0] = (uint8_t) ((r << 3) | (r >> 2));
	out[1] = (uint8_t) ((g << 2) | (g >> 4));
	out[2] = (uint8_t) ((b << 3) | (b >> 2));
}

void decodeBc1Colors(const uint8_t* block, bool allowTransparent, uint8_t out[16 * 4])
{
	const uint16_t c0 = readU16(block);
	const uint16_t c1 = readU16(block + 2);
	uint8_t col[4][4];
	rgb565ToRgb(c0, col[0]);
	rgb565ToRgb(c1, col[1]);
	col[0][3] = 0xFF;
	col[1][3] = 0xFF;
	if (c0 > c1 || !allowTransparent) {
		for (int i = 0; i < 3; i++) {
			col[2][i] = (uint8_t) ((2 * col[0][i] + col[1][i] + 1) / 3);
			col[3][i] = (uint8_t) ((col[0][i] + 2 * col[1][i] + 1) / 3);
		}
		col[2][3] = 0xFF;
		col[3][3] = 0xFF;
	}
	else {
		for (int i = 0; i < 3; i++) {
			col[2][i] = (uint8_t) ((col[0][i] + col[1][i]) / 2);
		}
		col[2][3] = 0xFF;
		col[3][0] = 0;
		col[3][1] = 0;
		col[3][2] = 0;
		col[3][3] = 0;
	}
	const uint32_t bits = readU32(block + 4);
	for (int p = 0; p < 16; p++) {
		const uint32_t code = (bits >> (2 * p)) & 3u;
		std::memcpy(&out[p * 4], col[code], 4);
	}
}

void decodeBc3Alpha(const uint8_t* blk, uint8_t blockRgba[16 * 4])
{
	const uint8_t a0 = blk[0];
	const uint8_t a1 = blk[1];
	uint8_t table[8];
	table[0] = a0;
	table[1] = a1;
	if (a0 > a1) {
		for (int j = 1; j <= 6; j++) {
			table[j + 1] = (uint8_t) (((7 - j) * a0 + j * a1 + 3) / 7);
		}
	}
	else {
		for (int j = 1; j <= 4; j++) {
			table[j + 1] = (uint8_t) (((5 - j) * a0 + j * a1 + 2) / 5);
		}
		table[6] = 0;
		table[7] = 255;
	}
	uint64_t bits = 0;
	for (int i = 0; i < 6; i++) {
		bits |= (uint64_t) blk[2 + i] << (i * 8);
	}
	for (int p = 0; p < 16; p++) {
		blockRgba[p * 4 + 3] = table[(bits >> (3 * p)) & 7u];
	}
}

void decodeDxtBlocks(int variant, const uint8_t* src, uint32_t w, uint32_t h,
		std::vector<uint8_t>& outRgba)
{
	const uint32_t blockBytes = (variant == 1) ? 8u : 16u;
	const uint32_t bw = (w + 3u) / 4u;
	const uint32_t bh = (h + 3u) / 4u;
	uint8_t blockRgba[16 * 4];
	for (uint32_t by = 0; by < bh; by++) {
		for (uint32_t bx = 0; bx < bw; bx++) {
			const uint8_t* blk = src + ((size_t) by * bw + bx) * blockBytes;
			if (variant == 1) {
				decodeBc1Colors(blk, true, blockRgba);
			}
			else {
				decodeBc1Colors(blk + 8, false, blockRgba);
				if (variant == 3) {
					for (uint32_t p = 0; p < 16; p++) {
						const uint8_t a = blk[p / 2];
						const uint8_t nibble = (p & 1) ? (uint8_t) (a >> 4) : (uint8_t) (a & 0x0F);
						blockRgba[p * 4 + 3] = (uint8_t) (nibble * 17);
					}
				}
				else {
					decodeBc3Alpha(blk, blockRgba);
				}
			}
			for (uint32_t py = 0; py < 4; py++) {
				const uint32_t y = by * 4 + py;
				if (y >= h) {
					break;
				}
				for (uint32_t px = 0; px < 4; px++) {
					const uint32_t x = bx * 4 + px;
					if (x >= w) {
						break;
					}
					std::memcpy(&outRgba[(y * (size_t) w + x) * 4], &blockRgba[(py * 4 + px) * 4], 4);
				}
			}
		}
	}
}

bool decodeD3d9Mip(D3dFormat fmt, const uint8_t* src, uint32_t srcSize, uint32_t w, uint32_t h,
		std::vector<uint8_t>& outRgba, std::string& err)
{
	const uint64_t need = d3d9MipSizeBytes(fmt, w, h);
	if ((uint64_t) srcSize != need) {
		err = "ukuran mip tidak sesuai format (diharapkan " + std::to_string(need) + " byte)";
		return false;
	}
	const size_t pixels = (size_t) w * h;
	outRgba.assign(pixels * 4, 0xFF);
	switch (fmt) {
	case D3dFormat::Rgba8888:
	case D3dFormat::Rgb888: {
		/* Memori D3D9 A8R8G8B8/X8R8G8B8 = byte B,G,R,A. */
		const bool opaque = fmt == D3dFormat::Rgb888;
		for (size_t i = 0; i < pixels; i++) {
			outRgba[i * 4 + 0] = src[i * 4 + 2];
			outRgba[i * 4 + 1] = src[i * 4 + 1];
			outRgba[i * 4 + 2] = src[i * 4 + 0];
			outRgba[i * 4 + 3] = opaque ? 0xFF : src[i * 4 + 3];
		}
		return true;
	}
	case D3dFormat::Dxt1:
		decodeDxtBlocks(1, src, w, h, outRgba);
		return true;
	case D3dFormat::Dxt3:
		decodeDxtBlocks(3, src, w, h, outRgba);
		return true;
	case D3dFormat::Dxt5:
		decodeDxtBlocks(5, src, w, h, outRgba);
		return true;
	default:
		err = "format tekstur D3D9 tidak didukung";
		return false;
	}
}

bool convertD3d9TextureToNative(const uint8_t* p, size_t len, const D3d9NativeInfo& info,
		std::vector<uint8_t>& outChunk, std::string& err)
{
	const D3dFormat fmt = classifyD3dFormat(info.d3dFormat);
	struct MipInfo {
		uint32_t w = 0;
		uint32_t h = 0;
		size_t offset = 0;
	};
	std::vector<MipInfo> mips;
	std::vector<uint8_t> decoded;
	std::vector<uint8_t> rgba;

	size_t pos = 88;
	uint32_t curW = info.width;
	uint32_t curH = info.height;
	for (;;) {
		if (len - pos < 4) {
			err = "data mip tekstur D3D9 terpotong";
			return false;
		}
		const uint32_t mipSize = readU32(p + pos);
		pos += 4;
		if ((uint64_t) mipSize > (uint64_t) (len - pos)) {
			err = "data mip tekstur D3D9 terpotong";
			return false;
		}
		if (!decodeD3d9Mip(fmt, p + pos, mipSize, curW, curH, rgba, err)) {
			return false;
		}
		MipInfo m;
		m.w = curW;
		m.h = curH;
		m.offset = decoded.size();
		mips.push_back(m);
		decoded.insert(decoded.end(), rgba.begin(), rgba.end());
		pos += mipSize;
		if (curW == 1 && curH == 1) {
			break;
		}
		if (info.numMipLevels == 1) {
			break;
		}
		curH = curH > 2 ? (curH >> 1) : 1;
		curW = curW > 2 ? (curW >> 1) : 1;
	}

	bool hasAlpha = false;
	for (size_t i = 3; i < decoded.size(); i += 4) {
		if (decoded[i] != 0xFF) {
			hasAlpha = true;
			break;
		}
	}

	const uint32_t numLevels = (uint32_t) mips.size();
	uint64_t structPayload = 88;
	for (const MipInfo& m : mips) {
		structPayload += 4u + (uint64_t) m.w * m.h * 4u;
	}
	if (structPayload > 0xFFFFFF00ull) {
		err = "tekstur terlalu besar untuk dikonversi";
		return false;
	}
	const uint64_t texLength = kRwChunkHeaderSize + structPayload + kRwChunkHeaderSize;

	outChunk.clear();
	outChunk.reserve((size_t) (kRwChunkHeaderSize + texLength));
	writeU32(outChunk, kRwChunkTextureNative);
	writeU32(outChunk, (uint32_t) texLength);
	writeU32(outChunk, kRwLibraryIdV36003);
	writeU32(outChunk, kRwChunkStruct);
	writeU32(outChunk, (uint32_t) structPayload);
	writeU32(outChunk, kRwLibraryIdV36003);
	writeU32(outChunk, (uint32_t) kRwPlatformD3d9);
	writeU32(outChunk, info.filterAndAddress);
	outChunk.insert(outChunk.end(), info.name, info.name + 32);
	outChunk.insert(outChunk.end(), info.mask, info.mask + 32);
	writeU32(outChunk,
			kRwRasterFormat8888 | (numLevels > 1 ? kRwRasterFormatMipmap : 0u));
	writeU32(outChunk, kD3dFmtA8R8G8B8);
	writeU16(outChunk, (uint16_t) info.width);
	writeU16(outChunk, (uint16_t) info.height);
	outChunk.push_back(32);
	outChunk.push_back((uint8_t) numLevels);
	outChunk.push_back((uint8_t) kRwRasterTypeTexture);
	outChunk.push_back(hasAlpha ? 1 : 0);
	for (const MipInfo& m : mips) {
		const size_t n = (size_t) m.w * m.h;
		writeU32(outChunk, (uint32_t) (n * 4));
		const uint8_t* src = decoded.data() + m.offset;
		/* Pembaca D3D9 Android menukar R/B untuk A8R8G8B8; simpan BGRA agar hasil
		 * akhirnya RGBA8888. */
		for (size_t i = 0; i < n; i++) {
			outChunk.push_back(src[i * 4 + 2]);
			outChunk.push_back(src[i * 4 + 1]);
			outChunk.push_back(src[i * 4 + 0]);
			outChunk.push_back(src[i * 4 + 3]);
		}
	}
	writeU32(outChunk, kRwChunkExtension);
	writeU32(outChunk, 0);
	writeU32(outChunk, kRwLibraryIdV36003);
	return true;
}

} // namespace

/* ---- API path & validator ---- */

std::string sanitizeHostForPath(const std::string& host)
{
	if (host.empty()) {
		return "unknown";
	}
	std::string out;
	out.reserve(host.size());
	for (unsigned char c : host) {
		const bool ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
				(c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
		out.push_back(ok ? (char) c : '_');
	}
	return out;
}

bool isSafeRelativePath(const std::string& relPath)
{
	if (relPath.empty() || relPath.size() > 512) {
		return false;
	}
	if (relPath.front() == '/' || relPath.front() == '\\') {
		return false;
	}
	size_t start = 0;
	for (;;) {
		size_t end = relPath.find('/', start);
		if (end == std::string::npos) {
			end = relPath.size();
		}
		if (end == start) {
			return false;
		}
		const std::string part = relPath.substr(start, end - start);
		if (part == "." || part == "..") {
			return false;
		}
		for (unsigned char c : part) {
			if (c < 0x20 || c == 0x7F || c == '\\' || c == ':') {
				return false;
			}
		}
		if (end == relPath.size()) {
			break;
		}
		start = end + 1;
	}
	return true;
}

bool buildCacheRelPath(const std::string& host, int port, const std::string& fileName,
		std::string& outRelPath, std::string& outError)
{
	outRelPath.clear();
	outError.clear();
	if (port <= 0 || port > 65535) {
		outError = "port tidak valid: " + std::to_string(port);
		return false;
	}
	if (fileName.empty()) {
		outError = "nama file IMG kosong";
		return false;
	}
	if (fileName == "." || fileName == ".." || fileName.find('/') != std::string::npos ||
			fileName.find('\\') != std::string::npos || fileName.find(':') != std::string::npos) {
		outError = "nama file IMG tidak valid: " + fileName;
		return false;
	}
	for (unsigned char c : fileName) {
		if (c < 0x20 || c == 0x7F) {
			outError = "nama file IMG memuat karakter kontrol";
			return false;
		}
	}
	const std::string rel = "SAMP/cache/" + sanitizeHostForPath(host) + "_" +
			std::to_string(port) + "/" + fileName;
	if (rel.size() > kStreamingFileNameMax) {
		outError = "path IMG relatif '" + rel + "' (" + std::to_string(rel.size()) +
				" karakter) melebihi CStreamingFile::m_name[40]";
		return false;
	}
	if (!isSafeRelativePath(rel)) {
		outError = "path relatif tidak aman: " + rel;
		return false;
	}
	outRelPath = rel;
	return true;
}

bool validateDff(const uint8_t* data, size_t size, std::string& outError)
{
	outError.clear();
	if (data == nullptr || size < kRwChunkHeaderSize) {
		outError = "DFF terlalu kecil untuk header RenderWare";
		return false;
	}
	RwChunk top;
	if (!readChunkAt(data, size, 0, top, outError)) {
		return false;
	}
	if (top.type != kRwChunkClump) {
		outError = "chunk teratas DFF bukan rwID_CLUMP (0x10): " + hex32(top.type);
		return false;
	}
	if (!isKnownRwVersion(top.version)) {
		outError = "versi RenderWare DFF tidak dikenal: " + hex32(top.version);
		return false;
	}

	RwChunk clumpStruct;
	if (!readChunkAt(data, top.nextOffset, top.payloadOffset, clumpStruct, outError)) {
		return false;
	}
	if (clumpStruct.type != kRwChunkStruct) {
		outError = "clump DFF harus diawali rwID_STRUCT (0x01)";
		return false;
	}
	if (clumpStruct.length < 12) {
		outError = "rwID_STRUCT clump kurang dari 12 byte";
		return false;
	}
	const uint8_t* cs = data + clumpStruct.payloadOffset;
	const uint32_t numAtomics = readU32(cs);
	const uint32_t numLights = readU32(cs + 4);
	const uint32_t numCameras = readU32(cs + 8);
	if (numAtomics > kMaxDffAtomics || numLights > kMaxDffLights ||
			numCameras > kMaxDffCameras) {
		outError = "jumlah atomic/light/camera clump DFF tidak wajar";
		return false;
	}

	bool hasFrameList = false;
	uint32_t numFrames = 0;
	bool hasGeometryList = false;
	uint32_t numGeometries = 0;
	std::vector<size_t> atomicOffsets;
	std::vector<int32_t> lightCameraFrames;
	uint32_t lights = 0;
	uint32_t cameras = 0;
	bool hasPendingFrame = false;
	int32_t pendingFrame = -1;

	size_t pos = clumpStruct.nextOffset;
	while (pos < top.nextOffset) {
		RwChunk ch;
		if (!readChunkAt(data, top.nextOffset, pos, ch, outError)) {
			return false;
		}
		switch (ch.type) {
		case kRwChunkFrameList:
			if (hasFrameList) {
				outError = "DFF memiliki lebih dari satu rwID_FRAMELIST";
				return false;
			}
			if (!validateFrameListChunk(data, ch, numFrames, outError)) {
				return false;
			}
			hasFrameList = true;
			hasPendingFrame = false;
			break;
		case kRwChunkGeometryList:
			if (hasGeometryList) {
				outError = "DFF memiliki lebih dari satu rwID_GEOMETRYLIST";
				return false;
			}
			if (!validateGeometryListChunk(data, ch, numGeometries, outError)) {
				return false;
			}
			hasGeometryList = true;
			hasPendingFrame = false;
			break;
		case kRwChunkAtomic:
			atomicOffsets.push_back(pos);
			hasPendingFrame = false;
			break;
		case kRwChunkLight:
		case kRwChunkCamera:
			if (ch.type == kRwChunkLight) {
				++lights;
			}
			else {
				++cameras;
			}
			if (hasPendingFrame) {
				lightCameraFrames.push_back(pendingFrame);
			}
			hasPendingFrame = false;
			break;
		case kRwChunkStruct:
			/* Pasangan rwID_STRUCT(4 byte frameIndex) sebelum LIGHT/CAMERA. */
			if (ch.length < 4) {
				outError = "rwID_STRUCT pasangan light/camera kurang dari 4 byte";
				return false;
			}
			pendingFrame = readI32(data + ch.payloadOffset);
			hasPendingFrame = true;
			break;
		default:
			hasPendingFrame = false;
			break;
		}
		pos = ch.nextOffset;
	}

	if (!hasFrameList) {
		outError = "DFF tidak memiliki rwID_FRAMELIST";
		return false;
	}
	if (!hasGeometryList) {
		outError = "DFF tidak memiliki rwID_GEOMETRYLIST";
		return false;
	}
	if (atomicOffsets.size() != (size_t) numAtomics) {
		outError = "jumlah chunk ATOMIC (" + std::to_string(atomicOffsets.size()) +
				") tidak sama dengan numAtomics (" + std::to_string(numAtomics) + ")";
		return false;
	}
	if (lights != numLights || cameras != numCameras) {
		outError = "jumlah chunk LIGHT/CAMERA tidak sama dengan header clump";
		return false;
	}
	for (int32_t frameIdx : lightCameraFrames) {
		if (frameIdx < 0 || (uint32_t) frameIdx >= numFrames) {
			outError = "frameIndex light/camera di luar jangkauan";
			return false;
		}
	}
	for (size_t off : atomicOffsets) {
		RwChunk ch;
		if (!readChunkAt(data, top.nextOffset, off, ch, outError)) {
			return false;
		}
		if (!validateAtomicChunk(data, ch, numFrames, numGeometries, outError)) {
			return false;
		}
	}
	return true;
}

bool validateTxd(const uint8_t* data, size_t size, std::string& outError)
{
	outError.clear();
	if (data == nullptr || size < kRwChunkHeaderSize) {
		outError = "TXD terlalu kecil untuk header RenderWare";
		return false;
	}
	RwChunk top;
	RwChunk dictStruct;
	uint32_t numTextures = 0;
	if (!parseTxdHeader(data, size, top, dictStruct, numTextures, outError)) {
		return false;
	}
	size_t pos = dictStruct.nextOffset;
	for (uint32_t i = 0; i < numTextures; i++) {
		if (pos >= top.nextOffset) {
			outError = "jumlah tekstur TXD melebihi isi chunk";
			return false;
		}
		RwChunk tex;
		if (!readChunkAt(data, top.nextOffset, pos, tex, outError)) {
			return false;
		}
		if (tex.type == 0x06u) {
			outError = "chunk rwID_TEXTURE (0x06) belum didukung; TXD harus memakai "
					   "rwID_TEXTURENATIVE (0x15)";
			return false;
		}
		if (tex.type != kRwChunkTextureNative) {
			outError = "chunk tekstur TXD bukan rwID_TEXTURENATIVE (0x15): " + hex32(tex.type);
			return false;
		}
		if (!validateNativeTextureChunk(data, tex, outError)) {
			return false;
		}
		pos = tex.nextOffset;
	}
	return true;
}

bool convertTxdToNative(const uint8_t* data, size_t size, std::vector<uint8_t>& outTxd,
		std::string& outError)
{
	outTxd.clear();
	outError.clear();
	if (!validateTxd(data, size, outError)) {
		return false;
	}
	RwChunk top;
	RwChunk dictStruct;
	uint32_t numTextures = 0;
	if (!parseTxdHeader(data, size, top, dictStruct, numTextures, outError)) {
		return false;
	}
	const uint16_t srcDeviceId = readU16(data + dictStruct.payloadOffset + 2);

	std::vector<uint8_t> body;
	bool convertedAny = false;
	size_t pos = dictStruct.nextOffset;
	for (uint32_t i = 0; i < numTextures; i++) {
		RwChunk tex;
		if (!readChunkAt(data, top.nextOffset, pos, tex, outError)) {
			return false;
		}
		pos = tex.nextOffset;
		RwChunk st;
		if (!findSubChunk(data, tex.payloadOffset, tex.nextOffset, kRwChunkStruct, st, outError)) {
			return false;
		}
		const uint8_t* p = data + st.payloadOffset;
		const int32_t platform = readI32(p);
		if (platform == kRwPlatformD3d9) {
			D3d9NativeInfo info;
			if (!parseD3d9Native(p, st.length, info, outError)) {
				return false;
			}
			std::vector<uint8_t> chunkBytes;
			if (!convertD3d9TextureToNative(p, st.length, info, chunkBytes, outError)) {
				return false;
			}
			body.insert(body.end(), chunkBytes.begin(), chunkBytes.end());
			convertedAny = true;
		}
		else {
			/* Tekstur ES2 sudah native: salin chunk apa adanya. */
			body.insert(body.end(), data + tex.headerOffset, data + tex.nextOffset);
		}
	}

	const size_t dictPayload = kRwChunkHeaderSize + 4 + body.size() + kRwChunkHeaderSize;
	outTxd.reserve(kRwChunkHeaderSize + dictPayload);
	writeU32(outTxd, kRwChunkTexDictionary);
	writeU32(outTxd, (uint32_t) dictPayload);
	writeU32(outTxd, kRwLibraryIdV36003);
	writeU32(outTxd, kRwChunkStruct);
	writeU32(outTxd, 4);
	writeU32(outTxd, kRwLibraryIdV36003);
	writeU16(outTxd, (uint16_t) numTextures);
	writeU16(outTxd, convertedAny ? (uint16_t) kRwPlatformD3d9 : srcDeviceId);
	outTxd.insert(outTxd.end(), body.begin(), body.end());
	writeU32(outTxd, kRwChunkExtension);
	writeU32(outTxd, 0);
	writeU32(outTxd, kRwLibraryIdV36003);
	return true;
}

/* ---- IMG VER2 ---- */

bool imgEntryNameValid(const std::string& name, std::string& outError)
{
	outError.clear();
	if (name.empty()) {
		outError = "nama kosong";
		return false;
	}
	if (name.size() > kImgVer2MaxNameLen) {
		outError = "nama lebih dari 23 karakter (" + std::to_string(name.size()) + ")";
		return false;
	}
	if (name.front() == '.') {
		outError = "nama tidak boleh diawali '.'";
		return false;
	}
	if (name.find("..") != std::string::npos) {
		outError = "nama memuat '..'";
		return false;
	}
	for (unsigned char c : name) {
		if (c < 0x20 || c == 0x7F) {
			outError = "nama memuat karakter kontrol";
			return false;
		}
		if (c == '/' || c == '\\' || c == ':') {
			outError = "nama memuat pemisah path";
			return false;
		}
	}
	return true;
}

bool writeImgVer2(const std::string& imgAbsPath, const std::vector<ImgFileEntry>& entries,
		std::string& outError)
{
	outError.clear();
	if (imgAbsPath.empty()) {
		outError = "path IMG kosong";
		return false;
	}
	if (entries.empty()) {
		outError = "IMG tidak boleh kosong";
		return false;
	}
	if (entries.size() > kImgVer2MaxEntries) {
		outError = "jumlah entri IMG " + std::to_string(entries.size()) + " melebihi batas " +
				std::to_string(kImgVer2MaxEntries);
		return false;
	}

	std::vector<uint32_t> sizeSectors(entries.size(), 0);
	std::vector<uint32_t> offsetSectors(entries.size(), 0);
	std::vector<std::string> lowerNames;
	lowerNames.reserve(entries.size());
	uint64_t totalBytes = 0;
	for (size_t i = 0; i < entries.size(); i++) {
		const ImgFileEntry& e = entries[i];
		std::string nameErr;
		if (!imgEntryNameValid(e.name, nameErr)) {
			outError = "nama entri IMG[" + std::to_string(i) + "] tidak valid: " + nameErr;
			return false;
		}
		if (e.data.empty()) {
			outError = "entri IMG '" + e.name + "' kosong";
			return false;
		}
		std::string lower = e.name;
		for (char& c : lower) {
			c = (char) std::tolower((unsigned char) c);
		}
		for (const std::string& other : lowerNames) {
			if (other == lower) {
				outError = "nama entri IMG duplikat (tanpa beda huruf): " + e.name;
				return false;
			}
		}
		lowerNames.push_back(lower);
		totalBytes += (uint64_t) e.data.size();
		if (totalBytes > kImgVer2MaxTotalBytes) {
			outError = "total ukuran IMG melebihi batas 512 MB";
			return false;
		}
		const uint64_t sectors =
				((uint64_t) e.data.size() + kImgSectorSize - 1) / kImgSectorSize;
		if (sectors > kImgVer2MaxEntrySectors) {
			outError = "entri IMG '" + e.name + "' melebihi batas " +
					std::to_string(kImgVer2MaxEntrySectors) + " sektor per entri";
			return false;
		}
		sizeSectors[i] = (uint32_t) sectors;
	}

	const uint64_t headerBytes = 8ull + (uint64_t) entries.size() * 32ull;
	uint64_t firstSector = (headerBytes + kImgSectorSize - 1) / kImgSectorSize;
	if (firstSector < 2) {
		firstSector = 2;
	}
	uint64_t cursor = firstSector;
	for (size_t i = 0; i < entries.size(); i++) {
		offsetSectors[i] = (uint32_t) cursor;
		cursor += sizeSectors[i];
	}
	if (cursor > (uint64_t) kImgVer2MaxSector24 + 1u) {
		outError = "IMG melebihi batas offset sektor 24-bit engine";
		return false;
	}

	const std::string tmpPath = imgAbsPath + ".tmp";
	std::FILE* f = std::fopen(tmpPath.c_str(), "wb");
	if (f == nullptr) {
		outError = "tidak bisa membuat file sementara IMG: " + tmpPath;
		return false;
	}
	auto writeAll = [f](const void* buf, size_t n) -> bool {
		return n == 0 || std::fwrite(buf, 1, n, f) == n;
	};
	auto writeZeros = [&writeAll](uint64_t n) -> bool {
		static const uint8_t zeros[4096] = { 0 };
		while (n > 0) {
			const size_t take = n > sizeof(zeros) ? sizeof(zeros) : (size_t) n;
			if (!writeAll(zeros, take)) {
				return false;
			}
			n -= take;
		}
		return true;
	};

	bool ok = true;
	uint8_t header[8];
	std::memcpy(header, "VER2", 4);
	header[4] = (uint8_t) (entries.size() & 0xFF);
	header[5] = (uint8_t) ((entries.size() >> 8) & 0xFF);
	header[6] = (uint8_t) ((entries.size() >> 16) & 0xFF);
	header[7] = (uint8_t) ((entries.size() >> 24) & 0xFF);
	ok = writeAll(header, 8);
	for (size_t i = 0; i < entries.size() && ok; i++) {
		uint8_t dir[32];
		std::memset(dir, 0, sizeof(dir));
		dir[0] = (uint8_t) (offsetSectors[i] & 0xFF);
		dir[1] = (uint8_t) ((offsetSectors[i] >> 8) & 0xFF);
		dir[2] = (uint8_t) ((offsetSectors[i] >> 16) & 0xFF);
		dir[3] = (uint8_t) ((offsetSectors[i] >> 24) & 0xFF);
		/* +4 u16 jumlah sektor, +6 u16 realSize (0). */
		dir[4] = (uint8_t) (sizeSectors[i] & 0xFF);
		dir[5] = (uint8_t) ((sizeSectors[i] >> 8) & 0xFF);
		std::memcpy(dir + 8, entries[i].name.data(), entries[i].name.size());
		ok = writeAll(dir, sizeof(dir));
	}
	if (ok && firstSector * kImgSectorSize > headerBytes) {
		ok = writeZeros(firstSector * kImgSectorSize - headerBytes);
	}
	for (size_t i = 0; i < entries.size() && ok; i++) {
		const std::vector<uint8_t>& d = entries[i].data;
		ok = writeAll(d.data(), d.size());
		if (ok) {
			const uint64_t padded = (uint64_t) sizeSectors[i] * kImgSectorSize;
			if (padded > (uint64_t) d.size()) {
				ok = writeZeros(padded - (uint64_t) d.size());
			}
		}
	}
	if (ok && std::fflush(f) != 0) {
		ok = false;
	}
	if (std::fclose(f) != 0) {
		ok = false;
	}
	if (!ok) {
		std::remove(tmpPath.c_str());
		outError = "gagal menulis file IMG: " + tmpPath;
		return false;
	}
	if (std::rename(tmpPath.c_str(), imgAbsPath.c_str()) != 0) {
		std::remove(imgAbsPath.c_str());
		if (std::rename(tmpPath.c_str(), imgAbsPath.c_str()) != 0) {
			std::remove(tmpPath.c_str());
			outError = "gagal memindahkan IMG sementara ke " + imgAbsPath;
			return false;
		}
	}
	return true;
}

bool readImgVer2Directory(const std::string& imgAbsPath, std::vector<ImgDirEntry>& outEntries,
		std::string& outError)
{
	outEntries.clear();
	outError.clear();
	std::FILE* f = std::fopen(imgAbsPath.c_str(), "rb");
	if (f == nullptr) {
		outError = "tidak bisa membuka IMG: " + imgAbsPath;
		return false;
	}
	uint8_t header[8];
	if (std::fread(header, 1, 8, f) != 8) {
		std::fclose(f);
		outError = "IMG terlalu pendek (header < 8 byte)";
		return false;
	}
	if (std::memcmp(header, "VER2", 4) != 0) {
		std::fclose(f);
		outError = "header IMG bukan VER2";
		return false;
	}
	const uint32_t count = readU32(header + 4);
	if (count > kImgVer2MaxEntries) {
		std::fclose(f);
		outError = "jumlah entri IMG " + std::to_string(count) + " melebihi batas " +
				std::to_string(kImgVer2MaxEntries);
		return false;
	}
	if (std::fseek(f, 0, SEEK_END) != 0) {
		std::fclose(f);
		outError = "gagal membaca ukuran IMG";
		return false;
	}
	const long fileSize = std::ftell(f);
	if (fileSize < 0) {
		std::fclose(f);
		outError = "gagal membaca ukuran IMG";
		return false;
	}
	const uint64_t dirEnd = 8ull + (uint64_t) count * 32ull;
	if ((uint64_t) fileSize < dirEnd) {
		std::fclose(f);
		outError = "direktori IMG terpotong";
		return false;
	}
	std::vector<uint8_t> raw(count * 32u);
	if (count > 0) {
		if (std::fseek(f, 8, SEEK_SET) != 0 ||
				std::fread(raw.data(), 1, raw.size(), f) != raw.size()) {
			std::fclose(f);
			outError = "direktori IMG terpotong";
			return false;
		}
	}
	std::fclose(f);

	std::vector<ImgDirEntry> result;
	result.reserve(count);
	for (uint32_t i = 0; i < count; i++) {
		const uint8_t* e = raw.data() + (size_t) i * 32u;
		ImgDirEntry entry;
		entry.offsetSectors = readU32(e);
		uint32_t sectors = readU16(e + 4);
		const uint32_t realSize = readU16(e + 6);
		if (realSize != 0) {
			sectors = realSize;
		}
		size_t nameLen = 0;
		while (nameLen < 24 && e[8 + nameLen] != 0) {
			++nameLen;
		}
		const std::string name((const char*) (e + 8), nameLen);
		std::string nameErr;
		if (!imgEntryNameValid(name, nameErr)) {
			outError = "nama entri IMG[" + std::to_string(i) + "] tidak valid: " + nameErr;
			return false;
		}
		if (entry.offsetSectors > kImgVer2MaxSector24) {
			outError = "offset entri IMG '" + name + "' melebihi 24 bit";
			return false;
		}
		if (sectors > kImgVer2MaxEntrySectors) {
			outError = "ukuran entri IMG '" + name + "' tidak wajar";
			return false;
		}
		const uint64_t endByte = ((uint64_t) entry.offsetSectors + sectors) * kImgSectorSize;
		if (endByte > (uint64_t) fileSize) {
			outError = "entri IMG '" + name + "' menunjuk di luar ukuran file";
			return false;
		}
		entry.sizeSectors = sectors;
		entry.name = name;
		result.push_back(entry);
	}
	outEntries = std::move(result);
	return true;
}

bool readImgVer2File(const std::string& imgAbsPath, const ImgDirEntry& entry,
		std::vector<uint8_t>& outData, std::string& outError)
{
	outData.clear();
	outError.clear();
	if (entry.offsetSectors > kImgVer2MaxSector24) {
		outError = "offset entri IMG tidak valid";
		return false;
	}
	if (entry.sizeSectors > kImgVer2MaxEntrySectors) {
		outError = "ukuran entri IMG tidak valid";
		return false;
	}
	const uint64_t byteOffset = (uint64_t) entry.offsetSectors * kImgSectorSize;
	const uint64_t byteSize = (uint64_t) entry.sizeSectors * kImgSectorSize;
	if (byteOffset + byteSize > 0x7FFFFFFFull) {
		outError = "offset IMG terlalu besar untuk platform ini";
		return false;
	}
	std::FILE* f = std::fopen(imgAbsPath.c_str(), "rb");
	if (f == nullptr) {
		outError = "tidak bisa membuka IMG: " + imgAbsPath;
		return false;
	}
	if (std::fseek(f, (long) byteOffset, SEEK_SET) != 0) {
		std::fclose(f);
		outError = "gagal seek IMG";
		return false;
	}
	std::vector<uint8_t> data((size_t) byteSize);
	if (byteSize > 0 && std::fread(data.data(), 1, data.size(), f) != data.size()) {
		std::fclose(f);
		outError = "file IMG terpotong saat membaca entri '" + entry.name + "'";
		return false;
	}
	std::fclose(f);
	outData = std::move(data);
	return true;
}

/* ---- Signature ---- */

std::string computeImgSignatureHex(const std::vector<ImgFileEntry>& entries)
{
	std::vector<size_t> order(entries.size());
	for (size_t i = 0; i < order.size(); i++) {
		order[i] = i;
	}
	std::sort(order.begin(), order.end(), [&entries](size_t a, size_t b) {
		return entries[a].name < entries[b].name;
	});
	Sha256 sha;
	for (size_t idx : order) {
		const ImgFileEntry& e = entries[idx];
		sha.update((const uint8_t*) e.name.data(), e.name.size());
		const uint8_t zero = 0;
		sha.update(&zero, 1);
		const uint64_t sz = (uint64_t) e.data.size();
		uint8_t sizeLe[8];
		for (int i = 0; i < 8; i++) {
			sizeLe[i] = (uint8_t) ((sz >> (i * 8)) & 0xFFu);
		}
		sha.update(sizeLe, 8);
		uLong crc = crc32(0L, Z_NULL, 0);
		size_t off = 0;
		while (off < e.data.size()) {
			const uInt chunk = (uInt) std::min<size_t>(e.data.size() - off, 1u << 30);
			crc = crc32(crc, (const Bytef*) (e.data.data() + off), chunk);
			off += chunk;
		}
		const uint32_t c = (uint32_t) crc;
		uint8_t crcLe[4];
		for (int i = 0; i < 4; i++) {
			crcLe[i] = (uint8_t) ((c >> (i * 8)) & 0xFFu);
		}
		sha.update(crcLe, 4);
	}
	uint8_t digest[32];
	sha.finish(digest);
	static const char kHex[] = "0123456789abcdef";
	std::string out;
	out.reserve(64);
	for (int i = 0; i < 32; i++) {
		out.push_back(kHex[digest[i] >> 4]);
		out.push_back(kHex[digest[i] & 0x0F]);
	}
	return out;
}

bool writeImgSignature(const std::string& imgAbsPath, const std::vector<ImgFileEntry>& entries,
		std::string& outError)
{
	outError.clear();
	if (imgAbsPath.empty()) {
		outError = "path IMG kosong";
		return false;
	}
	const std::string hex = computeImgSignatureHex(entries);
	const std::string sigPath = imgAbsPath + ".sig";
	const std::string tmpPath = sigPath + ".tmp";
	std::FILE* f = std::fopen(tmpPath.c_str(), "wb");
	if (f == nullptr) {
		outError = "tidak bisa menulis signature: " + sigPath;
		return false;
	}
	const std::string content = hex + "\n";
	bool ok = std::fwrite(content.data(), 1, content.size(), f) == content.size();
	if (std::fflush(f) != 0) {
		ok = false;
	}
	if (std::fclose(f) != 0) {
		ok = false;
	}
	if (!ok) {
		std::remove(tmpPath.c_str());
		outError = "gagal menulis signature: " + sigPath;
		return false;
	}
	if (std::rename(tmpPath.c_str(), sigPath.c_str()) != 0) {
		std::remove(sigPath.c_str());
		if (std::rename(tmpPath.c_str(), sigPath.c_str()) != 0) {
			std::remove(tmpPath.c_str());
			outError = "gagal memindahkan signature ke " + sigPath;
			return false;
		}
	}
	return true;
}

bool verifyImgSignature(const std::string& imgAbsPath, const std::vector<ImgFileEntry>& entries,
		std::string& outError)
{
	outError.clear();
	const std::string sigPath = imgAbsPath + ".sig";
	std::FILE* f = std::fopen(sigPath.c_str(), "rb");
	if (f == nullptr) {
		outError = "signature IMG tidak ada: " + sigPath;
		return false;
	}
	char buf[256];
	const size_t n = std::fread(buf, 1, sizeof(buf), f);
	std::fclose(f);
	std::string got(buf, n);
	size_t start = 0;
	while (start < got.size() && (got[start] == ' ' || got[start] == '\t' ||
										  got[start] == '\r' || got[start] == '\n')) {
		++start;
	}
	size_t end = got.size();
	while (end > start && (got[end - 1] == ' ' || got[end - 1] == '\t' ||
								  got[end - 1] == '\r' || got[end - 1] == '\n')) {
		--end;
	}
	got = got.substr(start, end - start);
	if (got.size() != 64) {
		outError = "signature IMG tidak valid (panjang " + std::to_string(got.size()) + ")";
		return false;
	}
	for (char& c : got) {
		c = (char) std::tolower((unsigned char) c);
	}
	const std::string want = computeImgSignatureHex(entries);
	if (got != want) {
		outError = "signature IMG tidak cocok (isi entri berubah)";
		return false;
	}
	return true;
}

} // namespace dl
