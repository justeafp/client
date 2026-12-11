# STATUS Proyek (inventaris nyata)

Diperbarui dari kode dan git, bukan laporan lama. Terakhir: build debug **SUCCESSFUL** setelah perubahan Java/XML sesi ini.

## Catatan penting

- `applicationId` sekarang **`ren.exsamp.id`** (diminta eksplisit oleh pemilik proyek;
  `app/build.gradle`, `AndroidManifest.xml:32,71`, `app/google-services.json:12`,
  `ButtonPanel.cpp:269`). Aturan lama "jangan diubah" digantikan permintaan ini.
- Remote `origin` berisi kredensial di URL; sudah diganti ke `https://github.com/justeafp/client.git`.
  Token yang terekspos sebaiknya dicabut di GitHub.
- Tidak ada uji perangkat pada sesi ini (diminta tidak memakai adb).
- Redesign tampilan launcher (anti-slop): backdrop opsional `drawable/launcher_backdrop` +
  scrim, warna sidebar memakai token `srv_*` (`activity_main.xml`, `MainActivity.java`).
  Referensi gaya: `Kallzzxa/samp-mobile-pchud` (fork `siwode1/samp-mobile`) — hanya ide,
  tanpa menyalin aset atau kode.

## FASE 1 (Java/XML)

| Item | Status | Bukti |
|---|---|---|
| J1 editor satu kolom `ip:port` | SELESAI (kompilasi) | `ServerAddress.java`; `dialog_server_editor.xml` (`et_address`); `ServerManagerActivity.showEditorDialog` |
| J2 satu `ServerStatus` + poller | SELESAI (kompilasi) | `ServerListAdapter.ServerStatus`; `ServersPageFragment.scheduleVisibleQueries/queryServer` |
| J2 layar sempit satu panel | SELESAI (kompilasi) | `ServersPageFragment.setupCompactMode/showDetailPane/showListPane` |
| J3 hapus stagger/overshoot | SELESAI (kompilasi) | `ServerManagerActivity.reload()` (180 ms, serentak), FAB 200 ms decelerate, `isAnimationsEnabled()` |
| J4 hapus kode mati | SELESAI | Dihapus: `FavoriteServersFragment`, `HostedServersFragment`, `ServerAdapter` (lama), `ServerPickerAdapter`, `layout_servers.xml`, `layout_server_item.xml`, `layout_server_info.xml`, `layout_server_add.xml`, `servers_nav.xml`, drawable `favorite`+`ic_unlocked`. Bukti: cluster hanya saling merujuk; `servers_nav` dirujuk hanya oleh dirinya sendiri; build SUCCESSFUL |
| J5 hardening update | SELESAI (kompilasi) | `UpdateService` exported=false, `safeResolve`, sha256 opsional, singleton OkHttp, latch, `DATA_DOWNLOAD_ENABLED` |
| J6 importer + `<queries>` + log + reimport | SELESAI (kompilasi) | `AndroidManifest.xml:116-118`; `GtaDataImporter`; `SplashActivity` (`DataImport`); `SettingsPageFragment` (`data_reimport`) |
| J7 VoiceButton `visible() override` | SELESAI (kompilasi) | `UI/SAMPWidgets/VoiceButton.h` |
| J8 CEF YouTube | DITUNDA - SPESIFIKASI HILANG | tidak ada spesifikasi pemicu di docs/ |

## FASE 2 (C++)

| Item | Status | Bukti |
|---|---|---|
| N1 Scoreboard | SELESAI (kompilasi) | dua tap + seleksi berbasis ID; animasi buka/tutup, `isOpen`/`visible`, latar redup 0-0.35 (`UITheme::DimMaxAlpha`), token `UITheme.h`, sort header, ping berwarna, penanda lokal |
| N2 overlay per-server aman | SELESAI (kompilasi) | `Net/OverlayIndex.h/.cpp`: snapshot atomik (`shared_ptr<const>`), realpath, whitelist ekstensi, tambah-entri bertahap; hook hanya mode DL dan hanya lookup memori (`Game/Hooks.cpp:OS_FileOpen`) |
| N3 DL M2 downloader | SEBAGIAN | `launcher/utils/CustomModelDownloader.java`: CRC cache, `.part`+rename, retry backoff, LRU, UA `SAMP/0.3`, http(s) saja. **BELUM**: jembatan JNI native, progres overlay ImGui, pemicu RPC 184 otomatis, menu hapus cache |
| N4 DL M3-M6 model store | DITUNDA | offset model store ada (`Addr.h:8-10`), wrapper clump/txd belum ada |
| N5 Screenshot F8 + chat PC | DITUNDA - SPESIFIKASI HILANG | - |
| N6 Gyro + sensitivitas terpisah | DITUNDA - SPESIFIKASI HILANG | - |

## BELUM TERVERIFIKASI

- Semua perilaku runtime di HP (importer, OBB per versi Android, mode Hemat, daftar server, handshake DL).
- Akses OBB di Android 11-14: BELUM DIUJI (lihat `docs/data-import.md`).
- String versi DL `"0.3.DL-R1"` tidak bersumber resmi.

## Audit simbol JNI (native vs Java)

Dijalankan dengan `python tools/check_jni_symbols.py` (23 simbol, semua cocok setelah perbaikan).

| Native | Kelas | Simbol | Status |
|---|---|---|---|
| Java.cpp | UI | setPauseState, showLoadingScreen, showKeyboard, showDialog, showEditObject, showWantedLevel, setWantedLevel, exitGame, setTextDrawSelectState | cocok (sebagian private, tetap bisa di-JNI) |
| Java.cpp | UI | openLauncher | **diperbaiki** (sebelumnya tidak ada; penyebab crash) |
| Java.cpp | String | `<init>` | cocok (kelas platform) |
| CEF/cef.cpp | UI | cefShowBrowser, cefShowBrowserHTML, cefHideBrowser, cefExecuteJS, cefUpdateData | **diperbaiki** (ditambahkan di UI.java) |
| Java/MultiTouch.cpp | MotionEvent | ACTION_* (8 field statis) | cocok (kelas framework) |

Pengerasan: `Java/Java.cpp` memakai `safeGetMethodID`, `safeGetFieldID`, `safeFindClass`, dan
`callVoid` yang membersihkan exception menggantung agar tidak memicu abort JNI.

## Discord Rich Presence

DITUNDA. Di Android tidak ada IPC Discord seperti di desktop (plugin `.asi` PC cukup pakai
ClientID karena Discord desktop mendengarkan IPC). Rich Presence di Android memerlukan
Discord Activity (web app) dengan Application ID + OAuth. Tanpa Application ID milik pemilik
proyek, fitur tidak bisa dibuat. Referensi: docs Discord Activities Overview.
