# Project ExSAMP — Status & Repo Audit

Gabungan: `STATUS.md`, `REPO-AUDIT.md`, `RELEASE-CHECKLIST.md`, `PROVENANCE.md`, `NOTICE.md`, `EXCLUDED-ASSETS.md`, `REKAP-LAPORAN.md` (ringkasan).

Detail teknis fitur: `docs/DEVELOPMENT.md` (CEF, DL, Discord, importer, jaringan). Arsitektur & engine: `docs/ARCHITECTURE.md`. QA/perangkat: `docs/QA-MATRIX.md`. Legal: `docs/PRIVACY.md`, `docs/TERMS.md`, `docs/faq-id.md`.

## 1. Identitas Proyek

- **Nama:** ExSAMP (SA-MP Mobile Android)
- **Package:** `ren.exsamp.id` (`app/build.gradle`, `AndroidManifest.xml:32,71`)
- **Repository:** `https://github.com/justeafp/client.git` (branch `main`)
- **Lokasi:** `C:\Users\Administrator\Downloads\samp-project-client`
- **Platform build:** Windows (win32)
- **Build:** `compileSdk 35`, `minSdk 24`, `targetSdk 35`, JDK 17, NDK `25.1.8937393`, CMake `3.22.1`, Gradle `8.10.2`, C++20
- **Build cmd:** `.\gradlew.bat :app:assembleDebug --max-workers=2 --build-cache --console=plain`
- **APK debug:** `app/build/outputs/apk/debug/exsamp.apk`
- **Versi:** default build `versionCode=12`, `versionName=1.0.12-beta`; rilis
  terakhir di-build dengan `-PVERSION_CODE=13 -PVERSION_NAME=1.0.13.3-pre`
- **CI:** GitHub Actions `build.yml` (status terbaru lihat tab Actions)
- **Unit test:** 91 test lulus (`:app:testDebugUnitTest`)
- **Pre-release:** https://github.com/justeafp/client/releases/tag/v1.0.13.3-pre
- **Protokol CEF:** dua jalur — kustom ExSAMP `0xFA` over RakNet + lintas platform omp-cef (UDP+KCP+libsodium, resource `.pak` OCEF2)

## 2. Status Fitur

### FASE 1 (Java/XML)

| Item | Status | Bukti |
|---|---|---|
| J1 editor `ip:port` | SELESAI | `ServerAddress.java` |
| J2 ServerStatus + poller | SELESAI | `ServersPageFragment.scheduleVisibleQueries` |
| J3 hapus stagger/overshoot | SELESAI | `ServerManagerActivity.reload()` |
| J4 hapus kode mati | SELESAI | Fragment/adapter lama dihapus |
| J5 hardening update | SELESAI | `UpdateService` exported=false, sha256, singleton OkHttp |
| J6 importer + queries | SELESAI | `GtaDataImporter`, `<queries>` manifest |
| J7 VoiceButton visible override | SELESAI | `UI/SAMPWidgets/VoiceButton.h` |
| J8 CEF YouTube | SELESAI | `/youtube` → `https://m.youtube.com` |

### FASE 2 (C++)

| Item | Status | Bukti |
|---|---|---|
| N1 Scoreboard | SELESAI | Dua tap, animasi, latar redup, sort, ping berwarna |
| N2 overlay per-server | SELESAI | `Net/OverlayIndex.h/.cpp` snapshot atomik |
| N3 DL M2 downloader | SELESAI | `Net/CustomModelDownloader` + JNI + overlay + RPC 184 |
| N4 DL M3/M5 | SELESAI (kompilasi) | `Net/DlImgPacker`, `Net/DlModelRegistrar` (slot remap + `LoadCdDirectory`), substitusi slot internal (lihat `DEVELOPMENT.md`) |
| N5 Screenshot F8 | SELESAI | `Game/Screenshot.h/.cpp`, `/screenshot`/`/ss` |
| N6 Gyro + sensitivitas | SELESAI | `Settings.h/.cpp`, `Pad.cpp`, `SAMP.java` |

### Fase terpadu 1–4 (Fase 4D BLOCKED)

| Fase | Item | Status | Commit |
|---|---|---|---|
| 1 | Hotfix crash startup (`BlockPunch`/`FindPlayerPed`/`ScriptCommand`) | TERKOMPILASI + UNIT TEST | `d23b789` |
| 2 | Auto-detect protokol server (DL/0.3.7), hapus spinner versi | TERKOMPILASI + UNIT TEST | `a246b26` |
| 3 | Remap slot model DL + muat direktori IMG runtime | TERKOMPILASI + UNIT TEST | `35648e9` |
| 4A | Renderer CEF owner per browser + hardening skema URL | TERKOMPILASI + UNIT TEST | `1242087` |
| 4B+4C | Transport omp-cef UDP+KCP+libsodium + resource `.pak` OCEF2 | TERKOMPILASI + UNIT TEST | `10ca16c` |
| 4D | Sub-paket `0xDC` (220) | BLOCKED (tidak ada sumber definisi) | — |

### Sprint 2.1–2.6

| Sprint | Item | Status | Commit |
|---|---|---|---|
| 2.1 | Discord RPC fase 1 (toggle + formatter + test) | SELESAI | — |
| 2.2 | Versi klien R5/R4/DL + Spinner | DIGANTI auto-detect (Fase 2, `a246b26`) | — |
| 2.3 | HTTPS default + network security config | SELESAI | — |
| 2.4 | Android 14/15 compat (exported, 16KB page) | SELESAI | — |
| 2.5 | Consent, log rotation, delete my data, privacy/terms | SELESAI | `a2943b4` |
| 2.6a | servers-id.json + IndonesiaServers + tab | SELESAI | `a804fea` |
| 2.6b-d | FAQ, GraphicsPreset, WhatsNew | SELESAI | `06c5238` |

### Bug fix terbaru

| Item | Commit |
|---|---|
| Crash `ServersPageFragment` (listAdapter null) | `c21c19e` |
| C++ case-sensitivity CI: `encoding.h` | `7aa7bd3` |
| C++ case-sensitivity CI: `bass.h` | `c893cca` |
| C++ case-sensitivity CI: `Game/`/`Net/` dirs | `2991483` |

## 3. Yang Masih Tertunda

- **Uji runtime di perangkat fisik** — semua item. `adb devices` kosong; status fitur hanya TERKOMPILASI + UNIT TEST.
- **CEF omp-cef** — uji perangkat handshake UDP+KCP+libsodium, unduhan `.pak` OCEF2, cache, event/browser; belum ada server uji yang tersedia.
- **4D sub-paket `0xDC` (220)** — `BLOCKED` sampai ada sumber server yang mendefinisikan formatnya.
- **M3/M5 0.3.DL** — uji `DlImgPacker` + `DlModelRegistrar` di perangkat (slot remap, `LoadCdDirectory`, TXD native).
- **Fallback bad-version** auto-detect (ConnectionRejected RPC + reconnect) — RPC ID belum terverifikasi.
- **CEF render tekstur dunia / audio / key capture** — belum didukung di renderer WebView.
- **Binary Discord Social SDK** (fase 2) — butuh akun developer + Application ID.
- **Lint** `:app:lintDebug` belum selesai dalam batas shell.
- **Build release bertanda tangan** — butuh keystore.

## 4. Audit Repo Git

Tanggal: 2026-12-24. Metode: `git log -G` kredensial, `git log --name-only` ekstensi terlarang, `git count-objects` ukuran. Nilai rahasia tidak dicetak.

- Total commit (`--all`): 338.
- Pola kredensial (`ghp_`, `github_pat_`, `gho_`, `x-access-token`) 200 commit terakhir: **0 temuan**.
- Pola luas seluruh riwayat: **4 commit** menyangkut `google-services.json` (`api_key`/`current_key` Firebase).

| Hash | Tanggal | Berkas | Jenis |
|---|---|---|---|
| `e273b96` | 2026-09-29 | `google-services.json` | Firebase api_key |
| `519e49c` | 2026-10-12 | `google-services.json` | Firebase api_key |
| `2225791` | 2026-12-10 | `google-services.json.example` | api_key asli (bukan templat) |
| `34e2259` | 2026-12-10 | `google-services.json` | Firebase api_key |

**Perbaikan (2026-12-25, `6d24764`):** `google-services.json.example` kini placeholder `REPLACE_ME`; tidak ada key asli di working tree.

Wajib dirotasi pemilik:
1. Firebase Web API key (rotasi/restrict di console Firebase).
2. Token GitHub yang pernah ada di URL remote (dicabut di GitHub Settings > Developer settings > Tokens).

`libGTASA.so` pernah masuk jniLibs lama (~110 MiB); kini di-ignore. Tidak ada `.apk`/`.zip`/`.obb`/`.jks`/`.keystore` terlacak saat audit.

`.gitignore` mencakup: `ref/`, `build/`, `.gradle/`, `.cxx/`, `*.apk`, `*.zip`, `*.obb`, `*.jks`, `*.keystore`, `local.properties`, `**/google-services.json`, `.env`, `*.log`, `settings.json`, `samp_server.xml`, `tracks_clean.json`, `samp_cef.inc`, `data_full/`, `data_lite/`.

## 5. Provenance (asal-usul kode)

| Komponen | Lokasi | Keterangan |
|---|---|---|
| Launcher Android (Java) | `app/src/main/java/ro/exerenrzsampmobile/launcher/` | UI, editor, importer, settings |
| Client native (C++) | `app/src/main/cpp/exerenrz_SAMPMOBILE/` | Klien SA-MP (NetGame, RPC, HUD, hook) |
| Turunan APK GTA SA | `app/src/main/java/com/rockstargames/gtasa/` | Glue engine |
| Turunan APK GTA SA | `app/src/main/java/com/wardrumstudios/` | Media/Activity wrapper |
| Turunan APK GTA SA | `app/src/main/java/com/nvidia/` | Wrapper Tegra |
| Library native | `app/src/main/jniLibs/{arm64,arm32}/` | `libbass.so`, `libOpenAL*.so`, `libImmEmulatorJ.so`; `libGTASA.so` tidak di-commit |
| Referensi teknis | `ref/` | Dekompilasi GTA SA; tidak di-commit |

Header hak cipta: `com/rockstargames/`, `com/wardrumstudios/`, `com/nvidia/` bawaan APK GTA SA (Rockstar/War Drum/NVIDIA). Kode C++ dan Java launcher tidak punya header lisensi upstream yang jelas; asal-usul **belum terverifikasi**.

Repo adalah lanjutan (fork/kopi internal) basis kode klien SA-MP mobile yang asal-usul dan lisensinya **belum terverifikasi**. Tidak ada `LICENSE` upstream di riwayat.

Pertanyaan terbuka (perlu keputusan pemilik):
1. Lisensi distribusi proyek?
2. Distribusi komponen `com/rockstargames/` dll. diizinkan?
3. Basis kode upstream punya izin tertulis?
4. `libbass.so` (un4seen) perlu cek lisensi komersial.
5. Pipeline distribusi data game Rockstar (lihat bagian "Aset Dikecualikan").

## 6. Aset yang Dikecualikan dari Repo

Repo tidak menyertakan data game GTA: SA. Pemilik salinan sah menyediakan via importer.

Tidak boleh di-commit: `jniLibs/**/libGTASA*.so`, `assets/data/`, `assets/Text/`, `assets/Textures/`, `assets/audio/`, `assets/xml/`, `assets/Fonts/`, `assets/images/`, `assets/social*`, `data_full/`, `data_lite/`, `ref/open.mp/`, `*.apk`/`*.aab`/`*.zip`, `jniLibs_backup/`.

Boleh di-commit: `assets/cef/*.html` (karya proyek), `assets/json/`, `assets/social club/`, `libbass.so`, `libOpenAL*.so`, `libImmEmulatorJ.so`.

## 7. NOTICE — Pihak Ketiga

### Library native

| Komponen | Sumber | Lisensi |
|---|---|---|
| libbass.so | un4seen.com | Lisensi BASS (cek untuk distribusi) |
| libOpenAL32/64.so | openal-soft | LGPL-2.1 |
| libImmEmulatorJ.so (armv7) | tidak diketahui | TIDAK TERVERIFIKASI |
| libGTASA.so | Rockstar Games | Proprietary; tidak di-commit |

### Dependensi Gradle

`androidx.*` (appcompat, material, activity, constraintlayout, swiperefresh, navigation) — Apache-2.0. Glide — BSD/MIT/Apache. SDP/SSP — Apache-2.0. Paranoid — MIT. Firebase analytics/crashlytics-ndk — Apache-2.0. AppLovin — Proprietary. easypermissions, PRDownloader, OkHttp — Apache-2.0. junit — EPL-1.0.

### C++ vendored

RapidJSON, spdlog/fmt, ImGui, stb_image_write — MIT/public domain. libsodium 1.0.20 (vendored di `Deps/libsodium`) — ISC. KCP (`Deps/kcp`) — MIT. tiny-AES-c (`Deps/tiny-aes`) — MIT. Wire format transport omp-cef mengacu pada plugin `omp-cef`; hanya format/konstanta yang diadopsi, tidak ada kode yang disalin.

## 8. Release Checklist

### Prasyarat lokal

- JDK 17, SDK 35, Build Tools 35.0.0, NDK 25.1.8937393, CMake 3.22.1.
- `app/google-services.json` opsional; `jniLibs/**` berisi `libGTASA.so` dari sumber sah.
- Tidak ada file rahasia ter-stage.

### Versi & changelog

1. Ubah `VERSION_NAME`/`VERSION_CODE` (atau `-PVERSION_NAME=... -PVERSION_CODE=...`).
2. Perbarui `CHANGELOG.md`.
3. Commit eksplisit (jangan `git add -A`).

### Verifikasi otomatis

```powershell
python tools\check_jni_symbols.py
python tools\check_strings.py
.\tools\smoke_test.ps1
```

### Signing release

Env: `EXSAMP_KEYSTORE_PATH`, `EXSAMP_KEYSTORE_PASSWORD`, `EXSAMP_KEY_ALIAS`, `EXSAMP_KEY_PASSWORD`. Atau `local.properties`: `exsamp.storeFile`, `exsamp.storePassword`, `exsamp.keyAlias`, `exsamp.keyPassword`. Tanpa kredensial → APK unsigned.

```powershell
$env:EXSAMP_KEYSTORE_PATH = "C:\path\release.jks"
$env:EXSAMP_KEYSTORE_PASSWORD = "..."
$env:EXSAMP_KEY_ALIAS = "..."
$env:EXSAMP_KEY_PASSWORD = "..."
.\gradlew.bat :app:assembleRelease --max-workers=2 --build-cache --console=plain
```

### Uji perangkat

Ikuti `docs/QA-MATRIX.md`. Minimal: launcher, game ≥60 dtk, DEFF multi-touch, lokalisasi, screenshot, CEF, mode 0.3.7.

### Tag & publikasi

1. Bump versi ter-commit.
2. `git tag -a vX.Y.Z -m "ExSAMP vX.Y.Z"`.
3. `git push origin main` lalu `git push origin vX.Y.Z`.
4. Buat GitHub Release, upload `exsamp.apk`, salin `CHANGELOG.md`.
5. Cantumkan SHA-256 APK.
6. Jangan upload `ref/`, aset Rockstar, keystore, token, log pribadi.

### Rollback

Jangan `push --force`/`reset --hard` pada branch publik. Terbitkan patch versi berikutnya.
