# Arsitektur & Sistem Klien

Gabungan: `block-punch.md`, `perf.md`, `hud-system.md`, `client-versions.md`, `offsets-2.10.md`, `android-compat.md`.

Referensi simbol: `libGTASA.so` Android 2.10 (`llvm-readelf` NDK 25.1.8937393). `ref/gtasa-android/` (decompile) tidak ada di mesin ini.

## 1. Versi Klien & Kompatibilitas open.mp

Pilihan versi manual sudah dihapus (Fase 2, commit `a246b26`). Protokol per server dideteksi otomatis dari rules SAMP (`ServerProtocolResolver` di Java; query opcode `'r'`):

| Hasil | String protokol | Network version | Keterangan |
|---|---|---|---|
| `SAMP037` (default) | `0.3.7` | 4057 (`0xFD9`) | Server 0.3.7/R4 |
| `DL` | `0.3.DL-R1` | 4062 (`0xFDE`) | Model custom |
| `UNKNOWN` | diperlakukan `0.3.7` | `0xFD9` | Rules kosong/tak terbaca |

- `ServerProtocolResolver.parseRules(byte[])`: header 11 byte, `u16 LE` jumlah rule, `u8 len` + key, `u8 len` + value; maks 200 rule.
- `classify(Map)`: `DL` bila `artwork` ∈ {`yes`,`true`,`1`} ATAU `allowed_clients` memuat `0.3.DL` tanpa `0.3.7`; `version` tidak pernah menandai DL. Sumber: `ref/open.mp/.../legacy_network_impl.cpp:854,856`, `models.cpp:497`.
- Hasil disimpan ke `ServerManager.ServerEntry.detectedProtocol` dan pref `samp_server:protocol_dl`; `Utils.saveSettings` menulis `protocol_dl` dan menurunkan `samp_version` (2=DL, 0=037).
- Native: `ProtocolSession` melatch `isDl()` sebelum handshake (dari `Settings::protocolDl()`), diinisialisasi setelah `Settings::initialize()` di `Client.cpp`; semua konsumen runtime memakai `ProtocolSession::isDl()`. `NetGame.cpp` mengirim `iVersion = ProtocolSession::isDl() ? 0xFDE : 0xFD9`.
- String versi (`Client.cpp`) dari `Settings::sampversion()`.
- Spinner versi di `dialog_server_editor.xml`/`fragment_settings_page.xml` dan field `ServerEntry.clientVersion/protocolDl` sudah dihapus; entry lama tetap terbaca.

Aturan server `allow_037_clients`: `true` → `0.3.7, 0.3.DL`; `false` → hanya `0.3.DL`. Fallback bad-version (ConnectionRejected + reconnect otomatis) ditunda.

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

Perbaikan startup (Fase 1, `d23b789`): `BlockPunchController::Update(sa::CPed*)` tidak lagi memanggil `FindPlayerPed()` (yang bisa mengonstruksi `CPlayerPed` sebelum `gst` siap); hook `CPed_ProcessControl` meneruskan ped yang sama dengan `GamePool_FindPlayerPed()`; `ScriptCommand` diberi guard `gst == nullptr`; `CPlayerPed::CPlayerPed()` meng-guard `ScriptCommand` sampai ped terdaftar di pool.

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

Render editor: menggambar tekstur tombol yang sama dengan in-game (`blockpunch.png`, `samp:voiceactive`/`voicepassive`, `samp:gtexture`) dengan bayangan hitam +2 px dan tint putih/kuning; fallback cincin putih + label. Lingkaran memakai 60 segmen (tombol) dan 36 segmen (toggle ON/OFF) karena `CSprite2d::DrawCircleAtNearClip` memakai pembagian integer `360 / segments` sehingga 48/32 menyisakan wedge. Ukuran label diturunkan dari radius (`fontHeight / 18`) dengan skala-X `0.54`, bukan konstanta kecil. Kedua tombol tembak stock (`AB_VC_SHOOT`, `AB_VC_SHOOT_ALT`) tidak disentuh.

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
| `CStreaming::LoadCdDirectory(const char*, int)` | `0x5578fc` | `0x46c0ac` | GLOBAL |
| `CStreaming::ms_aInfoForModel` | `0x8f2184` | `0x712338` | GLOBAL |
| `CModelInfo::AddPedModel` store | `0xb5cb80` | `0x915fc8` | LOCAL (alamat tetap) |
| `CModelInfo::AddAtomicModel` store | `0xa06668` | `0x820738` | LOCAL (alamat tetap) |

`Addr.h:8-12` **COCOK** untuk kedua ABI. Konstanta store: `CStore_pedCapacity=278`, `CStore_atomicCapacity=14000`, `CStore_nextItemOffset=0` (ukuran simbol store ped `0x8258`/`0x63EC`, atomic `0xF6188`/`0xBF684` → `sizeof(entry)` 280/92 dan 14008/56). `AddPedModel`/`AddAtomicModel` menulis `&store[m_nextItem++]` tanpa cek batas → pre-check kapasitas wajib.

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

Modul 0.3.DL M3/M5 (Fase 3, `35648e9`): `Net/DlImgPacker.{h,cpp}` (validasi RW, konversi TXD, IMG VER2, `.sig`) dan `Net/DlModelRegistrar.{h,cpp}`:

- Alokasi slot model internal via pindai turun `ms_modelInfoPtrs` 18630→15000 (slot kosong, tidak bentrok), lalu model di-set nama `dl<slot>` dan entri IMG memakai `dl<slot>.dff/.txd`. Substitusi RPC mengembalikan slot internal (bukan `newId`), sehingga guard `GetModelInfoByID` ≤20000 lolos.
- Setelah `AddImageToList` + verifikasi `ms_files[idx].m_name`, panggil `CStreaming::LoadCdDirectory(imgRel, imgIndex)` agar `ms_aInfoForModel[slot]` menunjuk image/size CD yang benar; verifikasi `m_nCdSize>0 && m_nImage==imgIndex` sebelum menandai terdaftar.
- Detail (urutan fase, `.sig`, catatan verifikasi perangkat) ada di `docs/DEVELOPMENT.md` bagian protokol DL.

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

## 7. CEF lintas platform (omp-cef)

- **Transport** (`CEF/OmpCefTransport.{h,cpp}`): UDP ke `host:(gamePort + 2)` (port CEF terpisah dari port game; `gamePort > 65533` ditolak), thread network sendiri (poll 2 ms), handshake non-KCP (`RequestJoin`→`HandshakeChallenge`→`HandshakeFinalize`→`JoinResponse`), retry 5×2000 ms lalu berhenti senyap untuk server non-CEF. Setelah `accepted`, kanal KCP (`nodelay(1,10,2,1)`, window 128/128, MTU 1400) + `crypto_secretbox_easy` (`nonce[24] || tag||ciphertext`). Kunci sesi via `crypto_kx_client_session_keys` (libsodium).
- **Protokol** (`CEF/OmpCefProtocol.h`, `CEF/OmpCefCrypto.h`): 12 tipe paket, serializer little-endian dengan batas eksplisit, versi plugin `0x01040200` (1.4.2.0).
- **Glue** (`CEF/OmpCefManager.{h,cpp}`): dipanggil dari `NetGame::Process()` (`Tick`) dan `~NetGame()` (`Shutdown`); meneruskan `JoinResponse`/`ServerConfig`/`FileData` ke Java via JNI (`UI.ompCefOn*`), memetakan `EmitEvent` server ke operasi browser owner `OMPCEF` (`omp.<id>`), meneruskan `EmitBrowserEvent` ke `UI.cefDispatchEvent`, dan mengirim `ClientEmitEvent`/`RequestFiles`/`DownloadComplete`.
- **Browser** (`CEFBrowser.java`): `shouldInterceptRequest` melayani `http://cef/<resource>/<path>` dan `cef://` dari VFS (`OmpCefResourceCache`), dengan whitelist MIME dan penolakan traversal.
- **Resource** (`OmpCefResourceCache.java`): manifest JSON per resource, cache `files/SAMP/cef_cache/<host>_<gamePort>/`, SHA-256/ukuran, batas 512 MB, chunk min 64 byte, aturan path aman (`.pak`, tanpa traversal/reserved DOS), ZIP `.pak` dengan entri `OCEF2` (+ flag AES-CBC/IV16; legacy IV+ciphertext), dekripsi dengan 16 byte pertama `master_resource_key`.
- **Owner & generasi** (4A): `CefOwner` `FA`/`OMPCEF`/`LOCAL`, `generation` per sesi, `destroyByOwner`, `CefUrlPolicy` memvalidasi `browser_id` dan skema terlarang; WebView selalu `setAllowFileAccess(false)`/`setAllowContentAccess(false)`/file-URL off.
- **Belum didukung**: render CEF ke tekstur dunia (`CreateWorldBrowser` dipetakan ke overlay), audio, attach-to-object, key capture; cache resource diproses di UI thread. Detail wire: `docs/DEVELOPMENT.md` bagian 2.2.
