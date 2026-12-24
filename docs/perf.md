# Optimasi performa (varian `perf` / `perf_log`)

Dokumen ini menjelaskan cara membangun varian pengukuran, lalu dipakai untuk
membandingkan dan memilih satu optimasi yang aman dan terukur.

## Varian build

| Varian | Perintah | Isi |
|---|---|---|
| `debug` / `release` | `gradlew :app:assembleDebug` | Build biasa (tanpa instrumentasi). |
| `perf` | `gradlew :app:assemblePerf` | `PERF=ON`, minify/shrink mati; tanpa log periodik. |
| `perf_log` | `gradlew :app:assemblePerf_log` | `PERF=ON` + `PERF_LOG=ON`; flush tiap ~600 frame. |

Flag CMake didefinisikan di `src/main/cpp/CMakeLists.txt` dan diteruskan ke
`exerenrz_SAMPMOBILE` sebagai `EXRN_PERF` / `EXRN_PERF_LOG`.

## Instrumentasi

`Perf.h` menyediakan:
- `EXRN_PERF_SCOPE("label")` — ukur satu blok dengan RAII.
- `EXRN_PERF_BEGIN/END` — ukur manual.
- `EXRN_PERF_FLUSH()` — tulis akumulasi (calls / total / avg / max) ke log.

Tanpa `EXRN_PERF` semua makra jadi no-op (nol biaya).

Scope yang sudah dipasang:
- `Client::process` (loop per frame utama)
- `Pad::BlockPunch.Update`
- `Hooks::AND_TouchEvent` (dispatcher sentuh)

## Optimasi terukur #1 — cache simbol

`SymUtils::GetSymbol` sebelumnya memakai `std::unordered_map<const char*, ...>`
berbasis **identitas pointer string**, sehingga dua literal dengan isi sama
tetapi alamat berbeda di modul berbeda tidak berbagi cache, dan lookup fallback
`GlossSymbol` (dlopen-style) bisa terpanggil berulang di jalur panas.

Perubahan: kunci cache menjadi `std::unordered_map<std::string, uintptr_t>`
(berbasis isi string). Hasil: hit cache konsisten lintas TU, lookup simbol
berat (`GlossSymbol`) hanya sekali per nama.

Cara ukur: bandingkan varian `perf` sebelum/sesudah dengan
`EXRN_PERF_SCOPE` di `Client::process`; angka `calls`/`avg` untuk label fungsi
yang sebelumnya memanggil `GetSymbol` di jalur panas diharapkan turun ke satu
kali lookup per nama per proses.

## Catatan

- Pengukuran hanya valid di perangkat (bukan emulator) karena `GlossSymbol`
  bergantung pada library GTA SA yang sebenarnya.
- Jangan aktifkan `PERF_LOG` di build rilis: ia menambah flush spdlog periodik.
