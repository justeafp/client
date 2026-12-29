# Pengembangan & Backlog Fitur

Gabungan: `REKAP-IMPLEMENTASI.md`, `REKAP-LAPORAN.md`, `cef-protocol.md`, `discord-rpc.md`, `discord-setup.md`, `dl-protocol.md`, `dl-model-loading.md`, `dl-test.md`, `data-import.md`, `network-inventory.md`, `STATUS.md` (ringkasan), `client-versions.md` (referensi).

Status konservatif: kecuali disebut lain, verifikasi hanya sampai kompilasi/unit test, **belum diuji di perangkat**.

Ringkasan status terkini: `docs/PROJECT.md`. QA/perangkat: `docs/QA-MATRIX.md`.

## 1. Ringkasan Eksekusi FASE A-F

| Fase | Item | Status | Commit |
|---|---|---|---|
| A1-A3 | README, PROVENANCE, NOTICE | SELESAI | `0b36f90` |
| A4-A7 | Audit repo, untrack config, privacy opt-in | SELESAI | `813caea`,`8187099`,`9340cac`,`0b36f90` |
| B0 | Hardening JNI/keep-rules + `openLauncher` | SELESAI | `5aa84ac`,`c1e587e` |
| B1-B2 | DEFF/BlockPunch invariant & reset | SELESAI (kompilasi) | `dbedaa8`,`2d18a3e` |
| B3 | Perf variants, instrumen, cache simbol | SELESAI (kompilasi) | `2d18a3e` |
| C1-C3 | Lokalisasi ID/EN + token UI | SELESAI (kompilasi) | `8765be8`,`e72ecf9` |
| C4-C8 | Launcher multi-server, pengaturan, update, unit test | SELESAI (kompilasi) | `1bcbffe`,`0143be4`,`be99e8d` |
| D0-D1 | CEF kustom ExSAMP | SELESAI (kompilasi) | `6bf668f` |
| D3-D6 | Screenshot, sensitivitas/gyro, HUD kustom | SELESAI (kompilasi) | `dc48780` |
| D7 | Importer GTA + docs | SELESAI (kompilasi) | (importer) |
| E1 | DL M2 downloader JNI + overlay + RPC 184 | SELESAI (kompilasi) | `3f123da`,`9da87e1` |
| E2 | M3/M5 model store / TXD | SELESAI (kompilasi) — slot remap + `LoadCdDirectory` | `35648e9` |
| F1-F7 | CI, versioning, signing, smoke test, QA/Release docs | SELESAI (kompilasi lokal) | `6bf668f` |
| G1 | Hotfix crash startup (`BlockPunch`/`FindPlayerPed`) | SELESAI (kompilasi + test) | `d23b789` |
| G2 | Auto-detect protokol server (DL/0.3.7) | SELESAI (kompilasi + test) | `a246b26` |
| G3 | Remap slot model DL + IMG runtime | SELESAI (kompilasi + test) | `35648e9` |
| G4 | CEF owner per browser + hardening URL | SELESAI (kompilasi + test) | `1242087` |
| G5 | omp-cef UDP+KCP+libsodium + resource `.pak` OCEF2 | SELESAI (kompilasi + test) | `10ca16c` |
| Uji perangkat | S1/S2, DEFF, FPS, CEF, screenshot, gyro, DL | DITUNDA | — |

## 2. CEF

Ada dua jalur CEF yang berdampingan:

| Jalur | Transport | Kompatibel | Kode |
|---|---|---|---|
| **CEF kustom ExSAMP** | `0xFA` over RakNet | hanya server/plugin ExSAMP | `CEF/cef.{h,cpp}`, `CEFBrowser.java` |
| **omp-cef lintas platform** | UDP + KCP + libsodium, event server | plugin server `omp-cef` (versi plugin 1.4.2.0) | `CEF/OmpCef*`, `OmpCefResourceCache.java` |

Kepemilikan browser dipisah per owner: `FA` (paket 0xFA), `OMPCEF` (event server omp-cef, ID `omp.<id>`), `LOCAL` (perintah klien `/cefurl`, HUD, dll). Tiap sesi punya `generation` dan `destroyByOwner` agar browser satu owner tidak mematikan browser owner lain.

### 2.1 CEF kustom ExSAMP (0xFA over RakNet)

Basis: custom packet SA-MP `PACKET_ID_CEF = 0xFA`, plus URL remote `http(s)` + multi-browser. **Tidak kompatibel dengan plugin `nova-cef` asli** (KCP/UDP, handshake, manifest `.pak` tidak dipakai di jalur ini).

### Format paket

Little-endian. String = `uint16 length` + byte UTF-8. `browser_id` valid `[A-Za-z0-9_.-]{1,32}` (default `main`).

| Arah | Command | Body (setelah `0xFA`) |
|---|---|---|
| Server→Klien | `SHOW_BROWSER=0x01` | `[0x01][path/url:str][json:str]` |
| Server→Klien | `SHOW_HTML=0x02` | `[0x02][html:str][json:str]` |
| Server→Klien | `HIDE_BROWSER=0x03` | `[0x03]` atau `[0x03][browser_id:str]` |
| Server→Klien | `EXECUTE_JS=0x04` | `[0x04][js:str]` |
| Server→Klien | `UPDATE_DATA=0x05` | `[0x05][json:str]` |
| Server→Klien | `SET_INTERACTIVE=0x07` | `[0x07][flag:1]` atau `[0x07][flag:1][browser_id:str]` |
| Server→Klien | `DESTROY_BROWSER=0x08` | `[0x08][browser_id:str]` |
| Klien→Server | `TRIGGER_EVENT=0x06` | `[0x06][eventName:str][eventData:str]` |

`jsonData` `SHOW_BROWSER`/`SHOW_HTML`: `browser_id` (default `main`), `focused` (default `false`), `interactive` (alias fokus), `hidden` (default `false`), `x`,`y` (dp, default 0), `w`,`h` (dp, default layar penuh; `<=0` = match parent), `badge_touch` (default `true` hanya `bbmusic`).

`EXECUTE_JS`/`UPDATE_DATA` → browser aktif terakhir. `HIDE_BROWSER` tanpa ID = semua.

### JS bridge

`window.cef.on/emit`, `cef.call/send`, `cefSendEvent`, `SampCEF.triggerEvent/setInteractive/close/getBrowserId/getInitialData`, `window.__cefDispatch`, `window.ompCef`. Event JS → UI thread → `UI.cefSendEvent`/`cefDispatchEvent` → server (paket `0x06` untuk owner `FA`, `ClientEmitEvent` untuk owner `OMPCEF`). Event yang dikirim hanya dibaca dari browser pada `generation` aktif.

Hasil pembuatan browser dilaporkan ke server via `BrowserCreateResult` (`[success, code, reason]`) untuk owner `OMPCEF`.

### Keamanan & lifecycle

- Semua browser: `setAllowFileAccess(false)`, `setAllowContentAccess(false)`, `setAllowFileAccessFromFileURLs(false)`, `setAllowUniversalAccessFromFileURLs(false)`; browser remote menambah `MIXED_CONTENT_NEVER_ALLOW`.
- `browser_id` valid `[A-Za-z0-9_.-]{1,40}` tanpa `..`/titik di tepi (`CefUrlPolicy.isSafeRemoteBrowserId`).
- Navigasi hanya `http(s)`/`about:blank`; `file://`/`content://`/`javascript:`/`data:`/`blob:` diblokir di `shouldOverrideUrlLoading` (asset `file:///android_asset/cef/...` hanya untuk halaman internal).
- Log URL menyamarkan query/fragment/userinfo; isi payload event tidak dicetak.
- Overlay WebView transparan di `android.R.id.content`; `focused=false` meneruskan sentuhan ke game (kecuali badge `bbmusic`).
- `onPause`/`onResume` diteruskan; `destroyCEF()` membersihkan semua browser. Back: tutup keyboard → `goBack()`/hide browser fokus → Activity.

Perintah klien: `/cefurl <url>`, `/cefhide`, `/youtube` (`https://m.youtube.com`), `/yt`,`/bbmusic`,`/music` (pemutar lokal). `youtube.html` dihapus; `base.html`,`hud.html`,`bbmusic.html`,`bbmusic_tracks.json` dipertahankan.

Include: `samp_cef.inc.example` (helper URL remote, `DESTROY_BROWSER`, `browser_id`); `samp_cef.inc` lokal di-ignore.

### 2.2 CEF lintas platform omp-cef (UDP + KCP + libsodium)

Referensi wire format: plugin `omp-cef` (branch `main`; plugin 1.4.2.0 = `0x01040200`), file `shared/packet.hpp`, `packet-serializer.hpp`, `crypto.hpp`, `events.hpp`, `client/core/network/network_manager.cpp`, `client/core/system/resource_manager.cpp`, `client/core/browser/scheme_handler.cpp`.

#### Transport & handshake

- Klien membuka UDP ke **`host:(gamePort + 2)`** (port CEF terpisah dari port game; mengikuti `cef_port_offset_ = 2` di upstream `omp-cef` `client/core/app.hpp`), di thread network sendiri (`OmpCefTransport`). Port game `> 65533` ditolak (port CEF akan melewati 65535).
- Handshake mentah (non-KCP): `RequestJoin{int32 playerid, u32 client_version}` → `HandshakeChallenge{bytes cookie, bytes server_pubkey}` → `HandshakeFinalize{bytes cookie, bytes client_pubkey}` → `JoinResponse{bool accepted, u32 kcp_conv_id, string manifest_json, u8 reject_reason, u32 server_version, u32 client_version, string message}`.
- Retry `RequestJoin` tiap 2000 ms, maksimal 5 percobaan. Gagal/timeout/reject → dianggap server non-CEF: berhenti senyap, tidak mengganggu game.
- Kunci sesi: `crypto_kx_keypair` + `crypto_kx_client_session_keys(rx, tx, client_pk, client_sk, server_pk)` (libsodium).
- Setelah `JoinResponse.accepted`: kanal **KCP** (`ikcp_nodelay(1,10,2,1)`, `ikcp_wndsize(128,128)`, MTU 1400). Semua paket data dienkripsi `crypto_secretbox_easy` dengan layout `nonce[24] || tag||ciphertext`.
- Tipe paket: `0 RequestJoin, 1 HandshakeChallenge, 2 HandshakeFinalize, 3 JoinResponse, 4 ServerConfig, 5 RequestFiles, 6 FileData, 7 DownloadComplete, 8 PressKey, 9 EmitEvent, 10 EmitBrowserEvent, 11 ClientEmitEvent`.
- Serializer: little-endian. `string` = `u16 len` + UTF-8 (maks 4096, dipotong); `bytes` = `u32 len` + data; batas `cookie` 64, `public key` 32, `resource key` 64, chunk file 64 KiB.
- `Tick()` dipanggil dari `NetGame::Process()` saat `GAMESTATE_CONNECTED` dengan `GetLocalPlayerID()` valid; disconnect/reset saat keluar atau parameter sesi berubah. `~NetGame()` memanggil `OmpCef::Manager::Shutdown()`.

#### Event server & browser

- `ServerConfig{master_resource_key, resources_loader_ui}` → Java (`ompCefOnServerConfig`).
- `FileData{resName, relPath, fileHash, chunkIndex, totalChunks, data}` → Java (`ompCefOnFileData`); klien membalas `RequestFiles{u16 count, (resName, relPath)[]}` (`ompCefRequestFiles`) dan `DownloadComplete` (`ompCefSendDownloadComplete`).
- `EmitEvent{browserId, name, argCount, args}`: `CreateBrowser` (buka/ refresh overlay milik owner `OMPCEF`), `SetBrowserVisible`, `DestroyBrowser`, `ReloadBrowser`, `FocusBrowser`, `LoadUrl`, `CreateWorldBrowser`/`CreateWorld2DBrowser` (dipetakan ke overlay WebView; render tekstur dunia belum didukung). Event non-visual (audio, layer, attach object, key capture, HUD, exit game) dicatat debug dan diabaikan.
- `EmitBrowserEvent{browserId, name, argCount, args}` → Java `cefDispatchEvent` → `window.__cefDispatch(name, args)` pada browser `omp.<id>` bila generasi masih aktif.
- `ClientEmitEvent` dikirim saat JS `window.cef.emit(name, ...args)` pada browser owner `OMPCEF`; argumen JSON di-parse ke 4 tipe (string/int/float/bool).

#### Resource `.pak` dan cache

- URL halaman: `http://cef/<resource>/<path>` (atau `cef://`), di-`shouldInterceptRequest` → `OmpCefResourceCache.getFile` → `WebResourceResponse` dengan MIME dari whitelist ekstensi.
- Manifest (dari `JoinResponse.manifest_json`): `{ "<resource>": [ {"path","hash","size"}, ... ] }`. Hash = SHA-256 hex.
- Cache di `files/SAMP/cef_cache/<host>_<gamePort>/<path>`; file yang sudah ada diverifikasi SHA-256 + ukuran, dipakai ulang.
- Batas: ukuran file 512 MB, chunk minimum 64 byte (batas `totalChunks = size/64 + 1`), panjang path ≤ 200, wajib ekstensi `.pak`, tolak `..`, path absolut, karakter kontrol/`<>:"|?*`, nama reserved DOS (`CON`,`PRN`,`AUX`,`NUL`,`COM1-9`,`LPT1-9`), titik/spasi di akhir; verifikasi canonical path tetap di bawah folder cache.
- File `.pak` = ZIP; tiap entri punya header `OCEF2` + 1 byte flags. `FLAG_ENCRYPTED=1`: payload = IV 16 byte + AES-CBC/PKCS7; kunci = 16 byte pertama `master_resource_key` (tiny-AES-c AES-128, kompatibel dengan implementasi server). Tanpa magic `OCEF2`: format legacy IV + ciphertext. Entri terdekripsi dimuat ke VFS in-memory per resource.
- Pengelolaan cache berjalan di UI thread (`OmpCefResourceCache` semua method `synchronized`); transfer `.pak` besar belum dipindah ke worker thread.

#### Dependensi native (vendored)

`Deps/libsodium` (1.0.20, ISC), `Deps/kcp` (MIT), `Deps/tiny-aes` (MIT) — di-build oleh CMake per ABI dan di-link ke `exerenrz_SAMPMOBILE`. KCP vendored dari branch master memakai `ikcp_flush(kcp)` 1 argumen; wire KCP tidak berubah.

## 3. SA-MP 0.3.DL — Protokol Custom Model

Sumber: `ref/open.mp` (Semua klaim menyertakan file+baris; yang tak dapat diverifikasi ditandai BELUM TERVERIFIKASI).

Handshake (`legacy_network_impl.cpp:316-347`): klien DL kirim `iVersion=4062` (`0xFDE`), `uiChallenge = token ^ iVersion` (pola sama dengan 0.3.7, `Net/NetGame.cpp:536-562`). Fallback `4057` (`0xFD9`). `VersionString` resmi BELUM TERVERIFIKASI; implementasi pakai `"0.3.DL-R1"`.

### Auto-detect protokol server (Fase 2)

Pilihan versi manual dihapus dari UI; protokol ditentukan dari rules server (`ServerProtocolResolver`, Java):

- Query rules (`'r'`) → `parseRules(byte[])`: header 11 byte, `u16 LE` jumlah rule, `u8 len` + key, `u8 len` + value; validasi terhadap sisa buffer, maks 200 rule.
- `classify(Map)`: `DL` bila `artwork` ∈ {`yes`,`true`,`1`} ATAU `allowed_clients` memuat `0.3.DL` tanpa `0.3.7`; `SAMP037` bila tidak; kosong → `UNKNOWN` (diperlakukan `SAMP037`). Field `version` tidak pernah menandai DL.
- Sumber konstanta: `ref/open.mp/.../legacy_network_impl.cpp:854,856`, `models.cpp:497`.
- Hasil klasifikasi disimpan ke `ServerManager.ServerEntry.detectedProtocol` (transient) dan pref `samp_server:protocol_dl`; `Utils.saveSettings` menulis `protocol_dl` dan menurunkan `samp_version` (2=DL, 0=037). `ClientVersion.clamp`.
- Native: `ProtocolSession` (baru) melatch `isDl()` sebelum handshake dari `Settings::protocolDl()`; `ProtocolSession::initialize()` dipanggil setelah `Settings::initialize()` di `Client.cpp`. Semua konsumen runtime (`NetGame.cpp` 0xFD9/0xFDE, `NetRPC.cpp`, `ScriptRPC.cpp`, `Hooks.cpp`, `CustomModelDownloader.cpp`, `BackTrace.cpp`, `Client.cpp`) memakai `ProtocolSession::isDl()`. `Settings::protocolDl()` hanya dibaca saat init.

Fallback bad-version (ConnectionRejected RPC + reconnect otomatis) belum diimplementasikan; RPC ID dan kode bad-version belum terverifikasi.

RPC (`Shared/NetCode/custommodels.hpp`):

| RPC | ID | Channel | Arah | Fungsi |
|---|---|---|---|---|
| `ModelRequest` | 179 | SyncRPC | S→K | daftar model |
| `RequestDFF` | 181 | SyncRPC | K→S | link .dff (uint32 checksum) |
| `RequestTXD` | 182 | SyncRPC | K→S | link .txd |
| `ModelUrl` | 183 | DownloadRequest | S→K | URL unduhan |
| `FinishDownload` | 184 | SyncRPC | K→S | selesai (body kosong) |
| `DownloadCompleted` | 185 | DownloadRequest | S→K | ack |

`ModelRequest` (`custommodels.hpp:42-56`): `uint32 poolID`, `int32 Count`, `uint8 type`, `int32 virtualWorld`, `int32 baseId`, `int32 newId`, `uint32 dffChecksum`, `uint32 txdChecksum`, `uint32 dffSize`, `uint32 txdSize`, `uint8 timeOn`, `uint8 timeOff`. Satu RPC per model.

`ModelUrl` (`custommodels.hpp:72-78`): `uint8 6` (prefix), `uint8 fileType`, `uint32 fileChecksum`, `string downloadLink` (DynStr8).

Batas ID (`values.hpp:63-66`): skin `20001..30000`, objek `-30000..-1000`. Model negatif non-DL → `QUESTION_MARK_MODEL_ID = 18631` (`object.hpp:97-101`).

Endpoint HTTP (`models.cpp`): port `artwork.port` default 7777, guard 401 kecuali GET + UA tepat `"SAMP/0.3"` + path `.dff`/`.txd` + IPv4 + IP di-allowlist. Nama file URL = nama asli di folder models. CRC dihitung server dari isi file. CDN via `artwork.cdn`.

RPC pembawa model/skin: `CreateObject` 44, `SetSpawnInfo` 68, `PlayerRequestClassResponse` 128, `WorldPlayerAdd` 32, `SetPlayerSkin` 153, `ShowActorForPlayer` 171. Pemetaan client di `Net/NetRPC.cpp`/`ScriptRPC.cpp`.

### M1/M2

- M1: parser/registry + substitusi ID pada RPC 44/68/128/32/153/171. Registry upsert per `(type,newId)`, batas keselamatan 65536 entri; kosong saat disconnect. Substitusi skin: `CustomModelID==0`→pakai ModelID; `20001..30000`→ModelID bila `0..311` else `baseId` registry else `0`.
- M2: `Net/CustomModelDownloader` kirim 181/182, teruskan 183 → `CustomModelDownloader.java`, kirim `FinishDownload` (184) otomatis setelah semua selesai/gagal/timeout. Overlay `DownloadOverlay`. Cache `<host>_<port>/<crc-hex>.dff|txd`, nama folder disanitasi. UA wajib `"SAMP/0.3"`.

### M3/M5 — Batch pack + register + slot remap + `LoadCdDirectory` (kompilasi)

- Dipanggil `CustomModelDownloader::processDownloads()` tepat sebelum RPC 184
  (`registerCustomModels(host, port)`). Untuk tiap entri registry dengan
  dff+txd ada & CRC valid: `DlImgPacker` validasi+konversi TXD ke native,
  lalu pack SEMUA model dalam batch ke SATU IMG
  `SAMP/cache/<host>_<port>/dl_<hash8>.img` + `.sig`; nama entri IMG
  `dl<slot>.dff`/`dl<slot>.txd`, nama model & TXD slot `dl<slot>`.
- **Slot model internal**: `CustomModelRegistry` memesan slot kosong di
  `CModelInfo::ms_modelInfoPtrs` dengan pindai turun `18630..15000` (kriteria
  `ms_modelInfoPtrs[s]==nullptr && isSlotFree(s) && !slotConflict(...)`).
  `resolveSkinModel`/`resolveObjectModel` saat live mengembalikan slot internal
  (bukan `newId`), sehingga `GetModelInfoByID` (guard ≤20000) dan engine memakai
  model yang benar. Slot disimpan di `ModelEntry.internalSlot` + `slotKey`.
- **Registrasi engine** (`Net/DlModelRegistrar.cpp`):
  - Pre-check kapasitas store (`CStore_pedCapacity=278`, `CStore_atomicCapacity=14000`,
    `m_nextItem` di offset 0) sebelum `AddPedModel`/`AddAtomicModel`.
  - `AddImageToList(relPath, false)` + verifikasi `ms_files[idx].m_name`;
    pre-check slot kosong `ms_files[0..7]` (bila penuh `AddImageToList` menimpa slot 0).
  - Setelah semua model dipasang: `CStreaming::LoadCdDirectory(imgRel, imgIndex)`
    (symbol `_ZN10CStreaming15LoadCdDirectoryEPKci`, ada di dynamic symtab kedua ABI:
    arm64 `0x5578fc`, arm32 `0x46c0ac`). Entri IMG harus bernama `dl<slot>.*` dan
    nama model di-set SEBELUM panggilan agar `gModelInfoAccelerator` mencocokkan.
  - Verifikasi `ms_aInfoForModel[slot].m_nCdSize>0 && m_nImage==imgIndex`; baru setelah
    itu tandai `registeredPaths` + `lastSigByServer`.
  - `.sig` sama untuk `host:port` dan path sudah terdaftar → skip;
    `.sig` berubah → overwrite IMG dan re-register.
- `CustomModelRegistry` menyimpan `liveRegistered` per entri; helper
  `snapshot`/`markLiveRegistered`/`clearLiveRegistered`/`isLiveRegistered`;
  flag dibersihkan pada disconnect (`NetGame.cpp`).

### Catatan M3/M5

- `ConvertBufferToObject` (`streaming.cpp:931-1075`) tetap tidak dipakai (butuh slot streaming sah); jalur sekarang lewat IMG di disk + `LoadCdDirectory`.
- TXD PC D3D9 (`rwID_TEXTURE`) dikonversi ke native (`rwID_TEXTURENATIVE` sesuai `TxdLoad.cpp:69-152`) oleh `Net/DlImgPacker::convertTxdToNative`; konversi **belum terverifikasi di perangkat**.
- Pembaca RPC ketat (`SetSpawnInfo`, `SetPlayerSkin`, `ModelRequest`, `ModelUrl`, `RequestClass`, `ShowActor`, `WorldPlayerAdd`) membuat `BitStream` dengan `(numberOfBitsOfData + 7) / 8` (ceil byte), bukan `(bits / 8) + 1`; payload byte-aligned tidak menyisakan 8 bit palsu sehingga guard `GetNumberOfUnreadBits() >= 8` tidak membuang paket valid.
- `LoadCdDirectory` menjalankan I/O + `CLoadingScreen::Pump()` di game thread (dipanggil dari `NetGame::Process`).
- **Belum TERVERIFIKASI PERANGKAT**: perilaku penuh (model/skin tampil, TXD termuat, objek custom negatif) menunggu uji di server 0.3.DL asli.
- Simbol lain yang diverifikasi (dynamic symtab): `ms_aInfoForModel` arm64 `0x8f2184`/arm32 `0x712338`, `ms_files` arm64 `0x972bec`/arm32 `0x792d80`, `ms_modelInfoPtrs` arm64 `0xb666e0`/arm32 `0x91dcb8`; store `ms_pedModelStore`/`ms_atomicModelStore` static (alamat hardcode di `Addr.h`).

Log: prefix `[EXSAMP-03DL]` (`ProtocolSession.cpp`, `Net/NetRPC.cpp`, `Net/ScriptRPC.cpp`), tag lama `0.3.DL`, `SA-MP version:` (`Client.cpp`). Baris `[EXSAMP-03DL]` memuat nama RPC, `bits_total`/`bits_read` dan hasil (`result=`), serta `skin`/`custom_skin`/`resolved_skin` untuk skin.

```
SA-MP version: 0.3.DL-R1
[EXSAMP-03DL] negotiated protocol=0.3.DL dl=true
[EXSAMP-03DL] rpc=ModelRequest bits_total=312 bits_read=312 pool=0 count=N type=1 new_id=... base_id=... result=accepted
[EXSAMP-03DL] rpc=SetPlayerSkin bits_total=... bits_read=... player=... skin=0 custom_skin=... resolved_skin=... result=ok
```

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern '\[EXSAMP-03DL\]|0\.3\.DL|SA-MP version'
```

Material objek: `SetObjectMaterial`/`SetPlayerObjectMaterial` dengan model `-1` (wire `uint16 0xFFFF`) dinormalisasi ke `-1` di `ScriptRPC.cpp`; `CObject::SetMaterial` melewati validasi model/lookup TXD dan hanya menerapkan warna (warna `0` mempertahankan warna lama, tekstur tidak diubah). Model `0` tetap memakai tekstur kosong (`blanktex`).

## 4. Importer Data GTA: SA

Data dibaca dari `getExternalFilesDir(null)+"/"` (`SAMP.java:195`, `Client.cpp`, `Settings.cpp:46-49`): `data/`, `models/`, `anim/`, `texdb/`, `audio/`, `SAMP/`.

Sumber: GTA SA resmi terpasang (APK+split via `sourceDir`) atau OBB `main.*`/`patch.*` via `ACTION_OPEN_DOCUMENT`. Tanpa URL unduhan tambahan.

- `RandomAccessZip` (FileChannel, `ParcelFileDescriptor`) tangani STORED+data descriptor.
- Anti zip-slip (`resolveSafe`), main dulu lalu patch menimpa.
- Resume: `files/import_journal.txt` (`path|crc|ok`); pass patch selalu menulis ulang.
- Margin ruang 1,2x. Marker `.gta_data_complete`; `isDataReady()` cek `data/gta.dat`,`models/`,`texdb/`.
- Data existing tanpa marker: total >= 700 MB (`EXISTING_DATA_MIN_BYTES`) → tulis marker tanpa impor ulang. Tombol "Impor ulang data dari GTA SA / OBB".

Mode: Penuh (default) / Hemat (eksperimental, tanpa audio/cutscene, tekstur per-GPU) — keduanya BELUM terbukti di HP.

Akses OBB Android 11-14: BELUM DIUJI (fallback: salin ke Downloads + picker). Log tag `DataImport`.

## 5. Inventaris Jaringan

- HTTPS default; cleartext hanya pengecualian terdokumentasi. URL sumber: `Utils.java`.
- `Utils.vpsBaseUrl` & `Utils.web`: `http://43.173.15.219` (HTTP; sertifikat belum ada — `Utils.java:91-95`). Pengecualian di `network_security_config.xml`.
- `Utils.github`, `Utils.discord`: HTTPS. `PUBLIC_SERVER_HOST` `43.173.15.219:7777`, `TEST_SERVER_HOST` `45.127.32.249:25551` (UDP SA-MP).
- Artwork 0.3.DL: URL dari server (RPC `ModelUrl`), `CustomModelDownloader` terima `http(s)` (`CustomModelDownloader.java:119`); cleartext dibatasi config; CRC32 wajib. Domain artwork beda harus ditambah manual.
- Perubahan: manifest `usesCleartextTraffic` diganti `networkSecurityConfig`; StrictMode cleartext di debug; release `permitAll`.

## 6. Discord Rich Presence — GO (opt-in, MATI default)

Discord Social SDK Android 7.0+ (API 24+) GA, C++20. Rich Presence langsung (tanpa auth) didukung di Android sejak Social SDK 1.10+ selama aplikasi Discord terpasang dan sudah login.

Fase 1 (selesai): toggle `discord_rpc` default `false` + dialog persetujuan; `DiscordPresenceFormatter`; unit test.

Fase 2 (selesai, BUILD-ONLY + UNIT-TESTED):
1. Konfigurasi `DiscordRpcConfig`: Application ID default build (`-PDISCORD_APP_ID`) atau diisi pengguna (17-20 digit), opsi tombol dan party.
2. Model murni: `PresenceSnapshot`, `DiscordActivity`, `DiscordActivityBuilder` (details, state, assets, timestamp, party, tombol Discord/GitHub, status display type). Tidak ada nickname/IP/port/password.
3. `DiscordSdkBridge` (reflection + JNI `DiscordSdkBridge.cpp` stub/SDK opsional) dan `DiscordRpcController` (worker thread + ticker 1 dtk). Bila AAR/header SDK tidak ada, bridge menjadi no-op dan build tetap jalan.
4. Siklus hidup: `MainActivity.onResume` -> launcher; `SAMP.onCreate` -> menghubungkan; `Client.cpp` poll state koneksi + jumlah pemain tiap 300 frame -> `SAMP.onNativeServerConnected/onNativePlayersUpdated/onNativeServerDisconnected`; `SAMP.onDestroy` -> clear.
5. Auth akun (opsional): `DiscordLinkClient` + endpoint bot `/link/start`, `/link/status`, `/link/unlink` dan slash command `/link`; token bot hanya di server, APK memakai `X-Launcher-Key`.
6. SDK proprietary: AAR di `app/libs/discord_partner_sdk.aar`, header`app/libs/discord_sdk/include/discordpp.h`, lib native per ABI; semuanya gitignored. Panduan lengkap: `docs/DISCORD-RPC-SETUP.md`.

Privasi: dikirim = nama server (sanitized), mode, versi SA-MP, timestamp mulai, jumlah/maks pemain, label+URL tombol. TIDAK dikirim = nickname, IP, port, password, log, data perangkat.
