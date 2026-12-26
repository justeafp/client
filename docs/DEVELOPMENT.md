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
| E2 | M3/M5 model store / TXD | DITUNDA (NO-GO) | `e6fe85d` |
| F1-F7 | CI, versioning, signing, smoke test, QA/Release docs | SELESAI (kompilasi lokal) | `6bf668f` |
| Uji perangkat | S1/S2, DEFF, FPS, CEF, screenshot, gyro, DL | DITUNDA | — |

## 2. CEF Kustom ExSAMP (0xFA over RakNet)

Basis: custom packet SA-MP `PACKET_ID_CEF = 0xFA`, plus URL remote `http(s)` + multi-browser. **Tidak kompatibel dengan plugin `nova-cef` asli** (KCP/UDP, handshake, manifest `.pak` belum diimplementasikan).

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

`window.cef.on/emit`, `cef.call/send`, `cefSendEvent`, `SampCEF.triggerEvent/setInteractive/close/getBrowserId/getInitialData`, `window.__cefDispatch`. Event JS → UI thread → `UI.cefSendEvent` → `SAMPCEF::OnJSEvent` → server (paket `0x06`).

### Keamanan & lifecycle

- Remote: `setAllowFileAccess(false)`, `setAllowContentAccess(false)`.
- Navigasi hanya `http(s)`/`about:blank`; `file://`/`content://`/`javascript:` diblokir di `shouldOverrideUrlLoading` (asset `file:///android_asset/cef/...` hanya untuk halaman lama).
- Log URL menyamarkan query/fragment/userinfo.
- Overlay WebView transparan di `android.R.id.content`; `focused=false` meneruskan sentuhan ke game (kecuali badge `bbmusic`).
- `onPause`/`onResume` diteruskan; `destroyCEF()` bersihkan semua. Back: tutup keyboard → `goBack()`/hide browser fokus → Activity.

Perintah klien: `/cefurl <url>`, `/cefhide`, `/youtube` (`https://m.youtube.com`), `/yt`,`/bbmusic`,`/music` (pemutar lokal). `youtube.html` dihapus; `base.html`,`hud.html`,`bbmusic.html`,`bbmusic_tracks.json` dipertahankan.

Include: `samp_cef.inc.example` (helper URL remote, `DESTROY_BROWSER`, `browser_id`); `samp_cef.inc` lokal di-ignore.

## 3. SA-MP 0.3.DL — Protokol Custom Model

Sumber: `ref/open.mp` (Semua klaim menyertakan file+baris; yang tak dapat diverifikasi ditandai BELUM TERVERIFIKASI).

Handshake (`legacy_network_impl.cpp:316-347`): klien DL kirim `iVersion=4062` (`0xFDE`), `uiChallenge = token ^ iVersion` (pola sama dengan 0.3.7, `Net/NetGame.cpp:536-562`). Fallback `4057` (`0xFD9`). `VersionString` resmi BELUM TERVERIFIKASI; implementasi pakai `"0.3.DL-R1"`.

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

### M3 — Batch pack + register (`Net/DlModelRegistrar`, kompilasi)

- Dipanggil `CustomModelDownloader::processDownloads()` tepat sebelum RPC 184
  (`registerCustomModels(host, port)`). Untuk tiap entri registry dengan
  dff+txd ada & CRC valid: `DlImgPacker` validasi+konversi TXD ke native,
  lalu pack SEMUA model dalam batch ke SATU IMG
  `SAMP/cache/<host>_<port>/dl.img` + `.sig` (nama entri `0x%08x.dff/.txd`).
- State proses (bukan per-koneksi): set path IMG pernah di-`AddImageToList`
  dan map `<host:port>` → `.sig` terakhir terdaftar. Path sudah terdaftar dan
  `.sig` sama → skip; `.sig` berubah → log
  `0.3.DL M3: .sig berubah untuk <host:port>, overwrite dl.img -- re-register belum terverifikasi di perangkat`,
  overwrite IMG, dan tetap re-register.
- `CStreaming::AddImageToList(relPath, false)` + verifikasi
  `ms_files[idx].m_name`; per model cek `GetModelInfo(newId)`, bila kosong
  `AddPedModel`/`AddAtomicModel`, set nama = basename dff (hash CRC32
  uppercase), `SetTexDictionary(txdBase, "custom_dl")`, lalu
  `liveRegistered=true`. Gagal satu model → log + skip model itu saja.
- `CustomModelRegistry` menyimpan `liveRegistered` per entri; helper
  `snapshot`/`markLiveRegistered`/`clearLiveRegistered`/`isLiveRegistered`.
  `resolveSkinModel`/`resolveObjectModel` memakai `newId` langsung bila live
  (RPC 44/32/68/128/153/171); clamp 0..311 dilewari untuk model live; flag
  dibersihkan pada disconnect (`NetGame.cpp`).
- **Blocker:** ID custom DL (skin `20001..30000`, objek `-30000..-1000`)
  berada di luar `ms_modelInfoPtrs[20000]`; guard rentang membuat alokasi
  model custom real dilewati sampai array diperluas/di-remap.

### M3/M5 — Belum GO (buffer langsung)

- `ConvertBufferToObject` (`streaming.cpp:931-1075`) butuh `CStreamingInfo`/slot model sah (`index < 20000`, ukuran dari `GetCdSize()`); tidak bisa load buffer langsung.
- TXD PC D3D9 (`rwID_TEXTURE`) dikonversi ke native (`rwID_TEXTURENATIVE` sesuai `TxdLoad.cpp:69-152`) oleh `Net/DlImgPacker::convertTxdToNative`; konversi **belum terverifikasi di perangkat**.
- `AddImageToList` saat runtime tidak memanggil `LoadCdDirectory` (hanya saat init), jadi pembacaan entri IMG dinamis oleh streaming **BELUM TERVERIFIKASI**.

Syarat GO: verifikasi konverter TXD + IMG dinamis di perangkat, dan selesaikan blocker rentang ID di atas.

Log: tag `0.3.DL` (`Net/NetRPC.cpp`), `SA-MP version:` (`Client.cpp`).

```
SA-MP version: 0.3.DL-R1
0.3.DL ModelRequest summary: entries=N, accepted=N, rejected=0, announcedCount=N, pool=0
0.3.DL FinishDownload (184) sent (files=N, failed=0)
```

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern '0\.3\.DL|SA-MP version'
```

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

## 6. Discord Rich Presence — GO (bertahap, opt-in, MATI default)

Discord Social SDK Android 7.0+ (API 24+) GA, C++20. Rich Presence tanpa account linking bila app Discord terpasang.

Fase 1 (selesai): toggle `discord_rpc` default `false` + dialog persetujuan; `DiscordPresenceFormatter` (tanpa nickname/IP/port/password); unit test.

Fase 2 (belum): butuh akun developer + Application ID. Langkah:
1. Buat app di `discord.com/developers/applications`, aktifkan Social SDK, catat Application ID.
2. Binary: `app/src/main/cpp/discord-sdk/` (header) + `app/libs/discord-sdk.aar` atau `jniLibs/<abi>/libdiscord_sdk.so`.
3. CMake: `target_link_libraries(${PROJECT_NAME} discord_sdk)`.
4. Native `Discord/DiscordRpc.cpp`: baca `discord_rpc` dari `settings.json`, `discordpp::Client`+`Activity`, format dari `DiscordPresenceFormatter` via JNI, aktif hanya bila `true`.
5. Deep link (opsional): `<data android:scheme="discord-<APP_ID>"/>`.
6. Privacy: default `false`, jangan kirim data sensitif, update `PRIVACY.md`.

Privasi: dikirim = nama server (sanitized), mode, versi SA-MP, timestamp mulai. TIDAK dikirim = nickname, IP, port, password, log, data perangkat.
