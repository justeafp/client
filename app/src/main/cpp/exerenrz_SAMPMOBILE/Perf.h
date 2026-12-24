#pragma once
/* @exrn:id-exeren-core */
/* Instrumentasi performa ringan.
 *
 * EXRN_PERF     : aktifkan pengukuran (biaya ~ beberapa ns per scope).
 * EXRN_PERF_LOG : tulis hasil akhir (akumulasi) ke log spdlog saat flush.
 *
 * Pemakaian:
 *   EXRN_PERF_SCOPE("RakNet::ProcessPacket");
 * atau pengukuran manual:
 *   EXRN_PERF_BEGIN("label"); ... EXRN_PERF_END("label");
 *
 * Tanpa EXRN_PERF semua makra menghasilkan nol biaya.
 */

#include <cstdint>

#if defined(EXRN_PERF)

#include <atomic>
#include <chrono>
#include <string>
#include <unordered_map>
#include <mutex>

#if defined(EXRN_PERF_LOG)
#include <spdlog/spdlog.h>
#endif

namespace exrn_perf {

struct Stats
{
	uint64_t calls = 0;
	uint64_t total_ns = 0;
	uint64_t max_ns = 0;
};

inline std::mutex& mutex()
{
	static std::mutex m;
	return m;
}

inline std::unordered_map<std::string, Stats>& table()
{
	static std::unordered_map<std::string, Stats> t;
	return t;
}

inline void record(const char* label, uint64_t ns)
{
	std::lock_guard<std::mutex> lock(mutex());
	Stats& s = table()[label];
	s.calls++;
	s.total_ns += ns;
	if (ns > s.max_ns)
		s.max_ns = ns;
}

inline void flush_log()
{
#if defined(EXRN_PERF_LOG)
	std::lock_guard<std::mutex> lock(mutex());
	for (auto& kv : table())
	{
		double ms = kv.second.total_ns / 1e6;
		double avg = kv.second.calls ? ms / kv.second.calls : 0.0;
		spdlog::info("[perf] {:<40} calls={:<8} total={:.3f}ms avg={:.4f}ms max={:.4f}ms",
			kv.first, kv.second.calls, ms, avg, kv.second.max_ns / 1e6);
	}
#endif
}

struct Scoped
{
	const char* label;
	std::chrono::steady_clock::time_point start;
	explicit Scoped(const char* l)
		: label(l), start(std::chrono::steady_clock::now()) {}
	~Scoped()
	{
		auto ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
			std::chrono::steady_clock::now() - start).count();
		record(label, (uint64_t) ns);
	}
};

} // namespace exrn_perf

#define EXRN_PERF_SCOPE(label) ::exrn_perf::Scoped exrn_perf_scoped_(label)
#define EXRN_PERF_BEGIN(label) auto exrn_perf_begin_ = std::chrono::steady_clock::now()
#define EXRN_PERF_END(label) \
	do { \
		auto ns = std::chrono::duration_cast<std::chrono::nanoseconds>( \
			std::chrono::steady_clock::now() - exrn_perf_begin_).count(); \
		::exrn_perf::record(label, (uint64_t) ns); \
	} while (0)
#define EXRN_PERF_FLUSH() ::exrn_perf::flush_log()

#else

#define EXRN_PERF_SCOPE(label) ((void) 0)
#define EXRN_PERF_BEGIN(label) ((void) 0)
#define EXRN_PERF_END(label) ((void) 0)
#define EXRN_PERF_FLUSH() ((void) 0)

#endif
