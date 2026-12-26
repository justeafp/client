# Arsitektur & Sistem Klien

Gabungan: `block-punch.md`, `perf.md`, `hud-system.md`, `client-versions.md`, `offsets-2.10.md`, `android-compat.md`.

Referensi simbol: `libGTASA.so` Android 2.10 (`llvm-readelf` NDK 25.1.8937393). `ref/gtasa-android/` (decompile) tidak ada di mesin ini.

## 1. Versi Klien & Kompatibilitas open.mp

| Indeks | Label UI | String protokol | Network version | Keterangan |
|---|---|---|---|---|
| 0 | 0.3.7 (R5) | `0.3.7` | 4057 (`0xFD9`) | Default |
| 1 | 0.3.7-R4 | `0.3.7-R4` | 4057 (`0xFD9`) | Server lama |
| 2 | 0.3.DL | `0.3.DL-R1` | 4062 (`0xFDE`) | Model custom |

Sumber: `ref/open.mp/Server/Components/LegacyNetwork/legacy_network_impl.cpp:318-347`, `Server/Source/core_impl.hpp:126`.

Implementasi:
- `Net/NetGame.cpp:545` → `int iVersion = Settings::protocolDl() ? 0xFDE : 0xFD9;`
- `Client.cpp:134-145` → string versi dari `Settings::sampversion()`.
- `Settings.cpp:84` → `samp_version` dari `settings.json`.
- Editor server (`dialog_server_editor.xml`) punya Spinner versi; disimpan per-server di `ServerManager.ServerEntry.clientVersion`, ditulis ke `client_version` pref lalu `settings.json`. Mode DL mengalahkan Spinner (`ClientVersion.effective()`).

Aturan server `allow_037_clients`: `true` → `0.3.7, 0.3.DL`; `false` → hanya `0.3.DL`.

## 2. Block Punch (DEFF button)

Block aktif saat RMB (aim/HANDBRAKE) + LSHIFT (JUMP). Sumber kebenaran: `Game/BlockPunchController.{h,cpp}`.

- `BlockPunchController::Update()` dipanggil tiap frame dari hook `CPed_ProcessControl` (`Pad.cpp`) sebelum `orig` baca pad.
- UI (DEFF) hanya `RequestBlock()`/`ReleaseBlock()`; tidak menyentuh key.
- Hook `CPad_GetTarget`, `CPad_GetEnterTargeting`, `CCamera_IsTargetingActive` menambah `1` saat tombol aktif.

Komponen pengaman:

| Mekanisme | Fungsi |
|---|---|
| Hysteresis (`BLOCK_GRACE_FRAMES`) | Tahan saat `canBlock()` flicker |
| Aim-first (`BLOCK_ENGAGE_DELAY`) | HANDBRAKE 2 frame dulu, JUMP menyusul |
| Re-arm (`BLOCK_REARM_DELAY`) | 5 frame sebelum engage lagi |
| Suppression | Tahan `KEY_JUMP` saat block belum aktif |
| Atomic release | `ClearKeys()` lepas HANDBRAKE+JUMP bersamaan |
| `CheckInvariant()` | Paksa `ResetAll` bila key tertinggal > 10 frame |
| Reset konteks | Kendaraan/mati/non-melee/input off |
| Reset on pause | `nativeOnAppPause()` dari `SAMP.onPause()` & `onWindowFocusChanged(false)` |

Belum terverifikasi di perangkat: spam DEFF, jump saat DEFF dilepas, targeting kamera, state setelah pause.

## 3. HUD Kustom (AdjustableHUD)

Referensi: `ref/gtasa-android/src/Code/FrontEnd/{TouchInterface,Widget,AdjustableHUD}.h`, `Game/AdjustableHUDHook.cpp`.

- `CTouchInterface::m_pWidgets[190]`, `GetWidget(WidgetID)`, `RepositionAdjustableWidgets()`.
- `CAdjustableHUD`: `static m_pInstance`, `CRect m_RectRestoreDefaults` (0x44), `RestoreDefaults()`, `SaveToDisk()`.
- Posisi disimpan di `SAMP/custom_buttons.ini` (posisi/ukuran/state).

Simbol kunci:
- `CAdjustableHUD::m_pInstance` (`_ZN14CAdjustableHUD11m_pInstanceE`) — GLOBAL.
- `CTouchInterface::RepositionAdjustableWidgets` (`_ZN15CTouchInterface27RepositionAdjustableWidgetsEv`) — GLOBAL.
- `CWidget::setEnabled` — alamat tetap per ABI.

Implementasi hook (`AdjustableHUDHook.cpp`): `Draw`, `SaveToDisk`, `RestoreDefaults`. Input: geser, tap-2x skala (0.8/1.0/1.25/1.5), tap toggle (BlockPunch), pinch skala. Hanya aktif saat `isOnFootTab` (mode != 2).

3 target hardcoded (`TARGET_COUNT = 3`): `TARGET_BLOCK_PUNCH` (`DEF`), `TARGET_VOICE`, `TARGET_PASSENGER`. INI section `[BlockPunch]`, `[Voice]`, `[Passenger]` (`pos_x`, `pos_y`, `scale`, `custom`, `enabled` untuk BlockPunch).

DITUNDA: daftar widget generik/data-driven di luar 3 target; daftar lengkap WidgetID 0x00-0xBE; verifikasi offset `m_RectRestoreDefaults`.

## 4. Penyimpanan Simbol & Struktur Engine (Android 2.10)

`.symtab`/`.strtab` ada di kedua ABI (OK).

Simbol penting:

| Simbol | arm64 | arm32 | Bind/Akses |
|---|---|---|---|
| `CModelInfo::ms_modelInfoPtrs` | `0xb666e0` | `0x91dcb8` | GLOBAL/GetSymbol |
| `CModelInfo::AddAtomicModel` | `0x45c2ac` | `0x385a39` (Thumb) | GLOBAL |
| `CModelInfo::AddPedModel` | `0x45cc18` | `0x386115` (Thumb) | GLOBAL |
| `ms_atomicModelStore` | `0xa06668` | `0x820738` | LOCAL (alamat tetap) |
| `ms_pedModelStore` | `0xb5cb80` | `0x915fc8` | LOCAL |
| `CStreaming::ms_files` | `0x972bec` | `0x792d80` | GLOBAL |
| `CStreaming::AddImageToList` | `0x39155c` | `0x2cf7d1` (Thumb) | GLOBAL |

`Addr.h:8-12` **COCOK** untuk kedua ABI.

`CStreaming::ms_files` = `CStreamingFile[8]`, `sizeof(CStreamingFile)=48` (`char m_name[40]; bool m_bRegister; int32 m_lsn;`), total 384 bytes — sesuai ukuran simbol. `m_name[40]` = batas nama arsip IMG (termasuk NUL; nama modul DL harus <40 karakter). `AddImageToList(const char*, bool)` = mangled `_ZN10CStreaming14AddImageToListEPKcb`.

Validasi struct (x32/x64 vs decompile): `CBaseModelInfo` 0x38/0x48, `CClumpModelInfo` 0x3C/0x50, `CPedModelInfo` 0x5C/0x78, `CStreamingInfo` 0x14 — semua **COCOK**.

Fungsi M3 (akses GetSymbol):

| Fungsi | arm64 | arm32 |
|---|---|---|
| `CStreaming::ConvertBufferToObject` | 0x395114 | 0x2d2fd1 |
| `CTxdStore::AddTxdSlot` | 0x6f8a68 | 0x5d3b85 |
| `CTxdStore::LoadTxd(int,const char*)` | 0x6f8fdc | 0x5d3fb5 |
| `CTxdStore::LoadTxd(int,RwStream*)` | 0x6f9090 | 0x5d4061 |
| `CTxdStore::StartLoadTxd` | 0x6f9098 | 0x5d4065 |
| `CTxdStore::RemoveTxd` | 0x6f9130 | 0x5d40b9 |
| `CTxdStore::RemoveTxdSlot` | 0x6f8e14 | 0x5d3e51 |
| `CTxdStore::FindTxdSlot` | 0x6f8ea0 | 0x5d3eb1 |
| `CTxdStore::FindTxdSlotFromHashKey` | 0x6f8f78 | 0x5d3f6d |
| `CTxdStore::SetCurrentTxd` | 0x6f91ec | 0x5d4145 |
| `CClumpModelInfo::SetClump` | 0x45b7f8 | 0x385295 |
| `CAtomicModelInfo::SetAtomic` | 0x45aa6c | 0x38490d |
| `CBaseModelInfo::SetTexDictionary` | 0x45b4b4 | 0x38507b |
| `CBaseModelInfo::AddTexDictionaryRef` | 0x45b518 | 0x3850b5 |
| `RwStreamOpen` | 0x280e44 | 0x1e59f1 |
| `RpClumpStreamRead` | 0x2bba10 | 0x215109 |

`CModelInfo::SetModelInfo` = inline, tulis `ms_modelInfoPtrs[index]` (`Addr.h:8`).

Modul 0.3.DL M3: `Net/DlImgPacker.{h,cpp}` (validasi RW, konversi TXD, IMG VER2, `.sig`) dan `Net/DlModelRegistrar.{h,cpp}` (batch IMG + `AddImageToList` + alokasi model info/`liveRegistered`). Detail & blocker (ID custom di luar `ms_modelInfoPtrs[20000]`) ada di `docs/DEVELOPMENT.md` bagian protokol DL.

## 5. Perf (varian `perf`/`perf_log`)

| Varian | Perintah | Isi |
|---|---|---|
| `debug`/`release` | `assembleDebug` | Tanpa instrumentasi |
| `perf` | `assemblePerf` | `PERF=ON`, tanpa log periodik |
| `perf_log` | `assemblePerf_log` | `PERF=ON` + `PERF_LOG=ON`, flush ~600 frame |

`Perf.h`: `EXRN_PERF_SCOPE`, `EXRN_PERF_BEGIN/END`, `EXRN_PERF_FLUSH`. Tanpa `EXRN_PERF` → no-op. Scope: `Client::process`, `Pad::BlockPunch.Update`, `Hooks::AND_TouchEvent`.

Optimasi #1 — cache simbol: `SymUtils::GetSymbol` kunci `unordered_map<std::string,uintptr_t>` (isi string) agar lookup `GlossSymbol` hanya sekali per nama per proses.

Jangan aktifkan `PERF_LOG` di build rilis.

## 6. Kompatibilitas Android 14/15 (targetSdk 35)

`exported`: `SplashActivity=true` (launcher); `MainActivity`/`UpdateActivity`/`ServerManagerActivity`/`SAMP`/`UpdateService`/`FileProvider=false`.

Izin dihapus: `ACCESS_ALL_DOWNLOADS`, `BLUETOOTH`. Dipertahankan: `AD_ID` (AppLovin placeholder), `RECORD_AUDIO`, `WRITE/READ_EXTERNAL_STORAGE` (maxSdk 32), `FOREGROUND_SERVICE`.

Tidak ada `PendingIntent`/`registerReceiver` dinamis. `UpdateService` tidak `startForeground()`. Fullscreen via `Utils.setFullscreen()`; tanpa WindowInsets eksplisit.

16 KB page size: `-Wl,-z,max-page-size=16384` di `CMakeLists.txt` (proyek `.so`; `libGTASA.so` perlu verifikasi perangkat). `allowBackup=false`.

Lint `:app:lintDebug` belum selesai dalam batas shell; jalankan manual/CI dengan timeout besar. Uji Android 14/15: MENUNGGU PERANGKAT.
