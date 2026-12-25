# SA-MP 0.3.DL — Protokol Custom Model (M0 Riset)

Sumber: `ref/open.mp` (clone https://github.com/openmultiplayer/open.mp, depth 1).
Semua klaim di bawah menyertakan **file + baris** sumber. Hal yang tidak bisa
diverifikasi dari open.mp ditandai **BELUM TERVERIFIKASI**.

---

## a. Handshake / versi klien DL

Server menentukan versi klien dari RPC `RPC_ClientJoin` yang dikirim klien pada
`Packet_ConnectionSucceeded`.

- `Server/Components/LegacyNetwork/legacy_network_impl.cpp:316-320`
  ```cpp
  enum LegacyClientVersion
  {
      LegacyClientVersion_037  = 4057,   // = 0xFD9
      LegacyClientVersion_03DL = 4062    // = 0xFDE
  };
  ```
- `legacy_network_impl.cpp:340` — validasi DL:
  ```cpp
  const bool isDL = version == LegacyClientVersion_03DL
                 && (SAMPRakNet::GetToken() == (challenge ^ LegacyClientVersion_03DL));
  ```
- `legacy_network_impl.cpp:344` — server 0.3.7 biasa tetap diterima bila
  `artwork.enable` mati ATAU `network.allow_037_clients` aktif.
- `legacy_network_impl.cpp:347` — dipetakan ke `ClientVersion_SAMP_037` / `_03DL`.

**Kesimpulan handshake (untuk client):**
- Klien DL mengirim `iVersion = 4062` (0xFDE) pada `RPC_ClientJoin`.
- `uiChallenge` yang dikirim = `token ^ iVersion`; klien cukup XOR challenge dari
  server dengan `iVersion` yang dipakai — persis pola 0.3.7 sekarang
  (`Net/NetGame.cpp:536,545,558,562`).
- **BELUM TERVERIFIKASI**: nilai `SAMPRakNet::GetToken()` (dari AUTH_BS / enkripsi
  RakNet). Kita tidak menghitungnya sendiri.
- **Fallback aman**: kirim `4057` (0xFD9) = perilaku 0.3.7 hari ini.
- **String versi**: server menerima `VersionString` (DynStr8, maks 24 karakter;
  `legacy_network_impl.cpp:419`, `Shared/NetCode/core.hpp:25-69`). Isi persis klien
  resmi **BELUM TERVERIFIKASI**; implementasi memakai konstanta `"0.3.DL-R1"` (mudah diubah).

---

## b. RPC/paket yang mengirim daftar model

Sumber: `Shared/NetCode/custommodels.hpp` (semua RPC, channel, layout bit).

| RPC | ID | Channel | Arah | Fungsi |
|-----|----|---------|------|--------|
| `ModelRequest` | **179** | SyncRPC | server→klien | daftar model |
| `RequestDFF` | **181** | SyncRPC | klien→server | minta link .dff (uint32 checksum) |
| `RequestTXD` | **182** | SyncRPC | klien→server | minta link .txd (uint32 checksum) |
| `ModelUrl` | **183** | DownloadRequest | server→klien | URL unduhan |
| `FinishDownload` | **184** | SyncRPC | klien→server | klien selesai (body kosong) |
| `DownloadCompleted` | **185** | DownloadRequest | server→klien | ack selesai |

`ModelRequest::write` (`custommodels.hpp:42-56`) — urutan field persis:
```
uint32 poolID        // index model di storage server
int32  Count         // jumlah total model
uint8  type          // ModelType (Skin / Object)
int32  virtualWorld
int32  baseId
int32  newId
uint32 dffChecksum
uint32 txdChecksum
uint32 dffSize
uint32 txdSize
uint8  timeOn
uint8  timeOff
```
Server kirim satu `ModelRequest` **per model** saat `onPlayerClientInit`
(`models.cpp:726-737`) dan saat model baru ditambah (`models.cpp:672-682`).

`ModelUrl::write` (`custommodels.hpp:72-78`):
```
uint8  6                  // konstanta prefix (bukan fileType!)
uint8  fileType           // ModelDownloadType
uint32 fileChecksum
string downloadLink       // DynStr8 (uint8 len + bytes)
```

---

## c. Format & tipe ID model negatif

- `AddSimpleModel(virtualWorld, baseid, newid, dff, txd)` — regex `models.cpp:23`:
  `virtualWorld` boleh negatif, `newid` **wajib negatif** (`(-\d+)`).
- `AddSimpleModelTimed(..., timeOn, timeOff)` — regex `models.cpp:24`.
- `AddCharModel(baseid, newid, dff, txd)` — regex `models.cpp:22`: `baseid`/`newid`
  **positif** (`(\d+)`) — skin custom pakai rentang ID positif khusus, bukan negatif.
- Batas ID (dipakai `models.cpp:635-637`):
  ```cpp
  Skin  : MIN_CUSTOM_SKIN_ID   .. MAX_CUSTOM_SKIN_ID
  Object: MIN_CUSTOM_OBJECT_ID .. MAX_CUSTOM_OBJECT_ID
  ```
  **TERVERIFIKASI** via `ref/open.mp/SDK/include/values.hpp:63-66`:
  - `MIN_CUSTOM_SKIN_ID = 20001`
  - `MAX_CUSTOM_SKIN_ID = 30000`
  - `MIN_CUSTOM_OBJECT_ID = -30000`
  - `MAX_CUSTOM_OBJECT_ID = -1000`
  Rentang objek memang `-30000..-1000` (seperti yang diduga publik).
- `getBaseModel` (`models.cpp:693-712`): `id >= 0 && id < MIN_CUSTOM_SKIN_ID` dianggap
  model dasar; selain itu dicari di peta `baseModels`.
- **ID model di RPC objek dikirim signed 32-bit** (`Shared/NetCode/object.hpp:97,101`):
  ```cpp
  bs.writeINT32(ModelID < 0 ? QUESTION_MARK_MODEL_ID : ModelID); // varian non-DL
  bs.writeINT32(ModelID);                                        // varian DL
  ```
  → klien DL terima `newId` negatif apa adanya; non-DL terima `QUESTION_MARK_MODEL_ID`.
  **TERVERIFIKASI**: `QUESTION_MARK_MODEL_ID = 18631`
  (`ref/open.mp/SDK/include/values.hpp:102`).
- Skin custom: `Server/Components/Classes/classes_main.cpp:208-229` kirim `custom_skin`
  terpisah pada `PlayerRequestClassResponse` (flag `IsDL`).

---

## d. Endpoint HTTP & format nama (CRC)

- Web server open.mp pakai `httplib`, mount folder `models` di root (`models.cpp:174`),
  port dari `artwork.port` (default **7777**, `models.cpp:327`).
- URL publik: `http://<public_addr|bind>:<port>/` (`models.cpp:109`).
- **Pre-routing guard** (`models.cpp:133-172`) — request ditolak 401 kecuali:
  - metode `GET`,
  - header `User-Agent` **tepat** `"SAMP/0.3"`,
  - path berakhiran `.dff` atau `.txd`,
  - IPv4,
  - IP klien sudah di-allowlist (`allowIPAddress`, dipanggil `onPlayerConnect`
    `models.cpp:752-762`; dihapus saat disconnect `models.cpp:764-772`).
- Nama file di URL = **nama file asli** di folder models server
  (`models.cpp:373`: `getWebUrl() + file.name`), di-`httplib::encode_uri`.
- CRC dihitung server dari isi file (`crc32.hpp`, dipakai `models.cpp:37`) dan dikirim
  ke klien di `ModelRequest` (`dffChecksum`/`txdChecksum`). Klien pakai checksum ini
  untuk minta file (`RequestDFF`/`RequestTXD`) dan **verifikasi isi**.
- CDN: bila `artwork.cdn` diisi, `getWebUrl()` kembalikan CDN, bukan web server
  (`models.cpp:623-626`); web server tak dinyalakan (`models.cpp:570-575`).
- `artconfig.txt` di folder models diparse server (`models.cpp:543-568`).

**Kesimpulan unduhan (untuk client):**
- `User-Agent` **wajib** `"SAMP/0.3"` (persis) — UA `CEFBrowser` berbeda, jangan dipakai.
- URL file = `<ModelUrl.downloadLink>` (sudah absolute dari server/CDN).
- Nama file cache lokal **hanya** dari CRC heksadesimal (anti path traversal); nama dari
  server hanya untuk tampilan/log, tidak untuk path.

---

## e. RPC "selesai mengunduh"

- Klien kirim `FinishDownload` (RPC **184**, body kosong) setelah semua file selesai
  (`custommodels.hpp:86-92`; handler `models.cpp:384-403`).
- Server picu `onPlayerFinishedDownloading` lalu balas `DownloadCompleted`
  (RPC **185**, body kosong) (`models.cpp:395-400`).
- Klien minta link per-file dengan `RequestDFF`/`RequestTXD` (body `uint32 checksum`),
  server balas `ModelUrl`.

## f. Matriks RPC / paket yang membawa model atau skin

Semua bentuk berikut dicocokkan dari `ref/open.mp/Shared/NetCode/*` dan dikonfirmasi
dengan arah pemakaian di `Server/Components/*`. **TERVERIFIKASI** berarti format
serialisasi sumber terbaca; bukan klaim bahwa Android M1 sudah menanganinya.

| RPC/paket | ID | Arah | 0.3.7 vs DL | Status/sumber |
|---|---:|---|---|---|
| `ModelRequest` | 179 | server→client | DL-only; satu record per RPC: poolID U32, count I32, type U8, virtualWorld/baseId/newId I32, checksum/size DFF+TXD U32, timeOn/timeOff U8 | **TERVERIFIKASI** `custommodels.hpp:20-56`, handler server `models.cpp:726-737` |
| `RequestDFF` | 181 | client→server | checksum U32; DL-only | **TERVERIFIKASI** `custommodels.hpp:103-110` |
| `RequestTXD` | 182 | client→server | checksum U32; DL-only | **TERVERIFIKASI** `custommodels.hpp:94-101` |
| `ModelUrl` | 183 | server→client | DL-only; prefix U8=6, fileType U8, checksum U32, DynStr8 URL | **TERVERIFIKASI** `custommodels.hpp:59-78` |
| `FinishDownload` | 184 | client→server | DL-only; body kosong | **TERVERIFIKASI** `custommodels.hpp:86-92` |
| `DownloadCompleted` | 185 | server→client | DL-only; body kosong | **TERVERIFIKASI** `custommodels.hpp:81-84` |
| `CreateObject` | 44 | server→client | ID model signed I32 di keduanya; DL mengirim negative `newId`, non-DL mengganti model negatif dengan `QUESTION_MARK_MODEL_ID` | **TERVERIFIKASI** `object.hpp:65-102` |
| `SetSpawnInfo` | 68 | server→client | Team U8, Model U32; DL menambah CustomModelID U32 sebelum Unknown1 U8 | **TERVERIFIKASI** `class.hpp:95-130`; dipakai `classes_main.cpp:64-82` |
| `PlayerRequestClassResponse` | 128 | server→client | Selectable/Team U8, Model U32; DL menambah CustomModelID U32 sebelum Unknown1 U8 | **TERVERIFIKASI** `class.hpp:34-92`; dikirim `classes_main.cpp:228-234` |
| `PlayerStreamIn` (`RPC_WorldPlayerAdd`) | 32 | server→client | PlayerID U16, Team U8, Skin U32; DL menambah CustomSkin U32 sebelum posisi | **TERVERIFIKASI** `core.hpp:299-336` |
| `SetPlayerSkin` (`RPC_ScrSetPlayerSkin`) | 153 | server→client | non-DL: PlayerID U32 + Skin U32; DL: PlayerID U16 + Skin U32 + CustomSkin U32 | **TERVERIFIKASI** `core.hpp:730-756`; server menetapkan `isDL` di `classes_main.cpp:239-244` |
| `ShowActorForPlayer` | 171 | server→client | ActorID U16, SkinID U32; DL menambah CustomSkin U32 sebelum posisi | **TERVERIFIKASI** `actor.hpp:21-49` |
| `SetPlayerAttachedObject` | 113 | server→client | Tidak ada cabang DL di serializer; model U32 dalam payload attachment | **TERVERIFIKASI format umum** `object.hpp:258-285`; validasi rentang custom **BELUM TERVERIFIKASI** |
| `PlayerCreatePickup` | 95 | server→client | Tidak ada cabang DL di serializer; Model ditulis signed I32 | **TERVERIFIKASI format umum** `pickup.hpp:19-37`; semantics custom ID **BELUM TERVERIFIKASI** |
| `PlayerShowTextDraw` (preview model) | 134 | server→client | Tidak ada cabang DL di serializer; preview `Model` ditulis U16 | **TERVERIFIKASI format umum** `textdraw.hpp:19-70`; custom model preview **BELUM TERVERIFIKASI** |
| `SetPlayerObjectMaterial` | 84 | server→client | Tidak ada cabang DL; model dasar material U16 | **TERVERIFIKASI format umum** `object.hpp:22-63`; custom material model **BELUM TERVERIFIKASI** |
| `StreamInVehicle` | 164 | server→client | Model U32; tidak ada flag/cabang DL di serializer | **TERVERIFIKASI format umum** `vehicle.hpp:105-150`; custom vehicle ID **BELUM TERVERIFIKASI** (di luar cakupan model object/skin M1) |

Nama RPC client yang memetakan paket penting diperiksa di `Net/NetRPC.cpp` dan
`Net/ScriptRPC.cpp`: `WorldPlayerAdd` = ID 32, `ShowActor` = 171,
`ScrCreateObject` = 44, `ScrSetSpawnInfo` = 68, `ScrSetPlayerSkin` = 153.
Dengan demikian istilah "world player add", "spawn", dan "player object" di rencana
awal masing-masing dipetakan ke 32, 68/128, dan 44; bukan RPC tambahan.

### Batas perilaku M1/M2

- M1: parser/registry data dan substitusi ID pada enam RPC terverifikasi (44, 68,
  128, 32, 153, 171).
- M2: `Net/CustomModelDownloader` mengirim `RequestDFF`/`RequestTXD` (181/182),
  meneruskan `ModelUrl` (183) ke `CustomModelDownloader.java`, dan mengirim
  `FinishDownload` (184) otomatis setelah semua file selesai/gagal. Load DFF/TXD ke
  game tetap belum (M3/M4).
- open.mp memanggil `onPlayerFinishedDownloading` untuk RPC 184
  (`models.cpp:384-401`); `Objects::onPlayerFinishedDownloading` mulai stream objek
  global (`objects_main.cpp:54-68`). Karena itu objek global mungkin belum muncul bila
  RPC 184 tidak dikirim. Ini **risiko BELUM TERVERIFIKASI pada runtime**; M1 tidak
  menambah workaround debug sebelum hasil uji.
- `VersionString` resmi 0.3.DL tidak ditemukan; M1 memakai konstanta bernama
  `"0.3.DL-R1"`, **BELUM TERVERIFIKASI**.

### Batas jumlah model & pengiriman berulang

- **Tidak ada batas jumlah model di server**: `storage` adalah `std::vector<ModelInfo*>`
  (`models.cpp:322`) dan tiap `AddSimpleModel`/`AddCharModel` langsung
  `storage.emplace_back` (`models.cpp:667`) tanpa cek kapasitas.
  Registry client karena itu memakai batas keselamatan sendiri **65536 entri** (bukan
  batas protokol).
- **Satu ModelRequest per model**, bukan per batch: saat client init server mengirim
  satu RPC untuk setiap index `storage` (`models.cpp:731-737`), dan saat model baru
  ditambahkan satu RPC lagi (`models.cpp:672-682`).
- `Count` di setiap RPC = `storage.size()` (jumlah total model terdaftar), bukan
  jumlah paket dalam satu batch.
- `virtualWorld` hanya field data di tiap entri (`models.cpp:70-82`); pengiriman tidak
  dikelompokkan per virtual world.
- Karena itu registry client **upsert per `(type, newId)`** (tanpa duplikat) dan hanya
  dikosongkan saat disconnect.

### Substitusi skin (M1)

Aturan (implementasi di `Net/CustomModelRegistry.h`, fungsi `resolveSkinModel`):
1. `CustomModelID == 0` → pakai `ModelID` dari paket apa adanya.
2. `CustomModelID` di `20001..30000` → pakai `ModelID` bila `0..311`; selain itu
   `baseId` dari registry; bila belum ada → `0`.
3. Selain itu → `ModelID` apa adanya.

Server mengisi `baseId` dari `getBaseModel` (`models.cpp:693-712`): untuk ID custom yang
terdaftar, `ModelID` di paket diganti baseid server-side. Klien tetap memvalidasi
ulang sesuai aturan di atas.

### RPC 184 di M1 (debug-only)

`FinishDownload` (184) **hanya** dikirim otomatis pada build debug bila:
mode DL aktif, opsi debug dinyalakan, dan jumlah entri unik yang diterima mencapai
`Count` yang diumumkan server. Body kosong (`custommodels.hpp:86-92`); tidak ada RPC
keluar lain dan tidak ada unduhan. Build release tidak pernah mengirimnya.
Virtual world tidak dikirim di paket ini (body kosong), jadi tidak ada tebakan.

### Logging M1

Tag log: **`0.3.DL`** (spdlog `warn`/`info` dari `Net/NetRPC.cpp`), plus
`SA-MP version:` dari `Client.cpp` saat init. Baris yang dicari saat uji:

```
SA-MP version: 0.3.DL-R1
0.3.DL: registered handlers for RPC 179/181-185; FinishDownload is NOT sent in M1
0.3.DL ModelRequest summary: entries=N, accepted=N, rejected=0, announcedCount=N, pool=0
0.3.DL: ModelRequest: Count di luar batas, paket dibuang        (bila ada data aneh)
0.3.DL downloader: sesi baru <host>:<port> job=<id>
0.3.DL: RequestDFF (RPC 181) checksum=<hex>
0.3.DL: ModelUrl diterima (fileType=..., checksum=<hex>)
0.3.DL: unduhan selesai <dff|txd> checksum=<hex> path=<path>
0.3.DL FinishDownload (184) sent (files=N, failed=0)
```

Filter logcat di Windows:

```bat
adb logcat -s exerenrz_SAMPMOBILE | findstr /C:"0.3.DL" /C:"SA-MP version"
```

atau PowerShell:

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern '0\\.3\\.DL|SA-MP version'
```

---

## Peta kode client yang akan diubah

| File | Perubahan |
|------|-----------|
| `Net/NetGame.cpp` (`Packet_ConnectionSucceeded`) | pilih `iVersion` 4057/4062 + challenge sesuai |
| `Net/NetGame.h` | deklarasi handler RPC DL + state DL |
| `Net/NetRPC.cpp` / `ScriptRPC.cpp` | registrasi handler RPC 179/181/182/183/184/185 |
| `CustomModelRegistry` (baru, header-only) | simpan daftar model (newid/baseid/vw/crc/size/type/time) |
| `CustomModelDownloader` (baru) | orkestrasi unduh + kirim RPC selesai |
| `Java/` + `game/` (Java) | downloader OkHttp + CRC32, dipanggil via JNI |
| `Game/Game.cpp`, `Game/Object.cpp`, `Net/ObjectPool.cpp` | pemetaan ID negatif → slot (M3) |
| `Net/RemotePlayer.cpp`, `Net/LocalPlayer.cpp`, `Game/PlayerPed.cpp` | skin custom (M5) |
| `Addr.h` | offset arm32/arm64 model store (M3) — TODO yang belum ketemu ditandai |

## Offset model store di client (M3) — hasil audit kode

Telah dicek: `Addr.h`, `Game/Hooks.cpp`, `GameSA/include/Model/*`, `GameSA/include/SA.h`.

**TERVERIFIKASI — sudah ada di client:**

| Konstanta | arm64 (`!VER_x32`) | arm32 (`VER_x32`) | Sumber |
|-----------|--------------------|-------------------|--------|
| `CModelInfo_ms_modelInfoPtrs` | `0xB666E0` | `0x91DCB8` | `Addr.h:8` |
| `ms_atomicModelStore` | `0xA06668` | `0x820738` | `Addr.h:9` |
| `ms_pedModelStore` | `0xB5CB80` | `0x915FC8` | `Addr.h:10` |

Hook pendukung sudah ada:
- `Game/Hooks.cpp:458-474` `CModelInfo_AddPedModel(int id)` — buat `CPedModelInfo`,
  `ms_pedModelStore->AddItem()`, `model->Init()`, lalu `ms_modelInfoPtrs[id] = model`.
- `Game/Hooks.cpp:476-493` `CModelInfo_AddAtomicModel(int id)` — buat
  `CAtomicModelInfo`, `ms_atomicModelStore->AddItem()`, `model->Init()`, lalu
  `ms_modelInfoPtrs[id] = model`.
- `Game/Hooks.cpp:495+` `CTxdStore_TxdStoreFindCB` — fallback pencarian tekstur.
- Layout struct: `CBaseModelInfo` (`GameSA/include/Model/BaseModelInfo.h:11-32`,
  `0x38`/`0x48`), `CClumpModelInfo` (`ClumpModelInfo.h:12-16`, `0x3C`/`0x50`),
  `CPedModelInfo` (`PedModelInfo.h:14-40`, `0x5C`/`0x78`), `CAtomicModelInfo`
  (`AtomicModelInfo.h:12-18`, hanya `Init()` via vtable slot 7).

**BELUM — harus dicari/dikerjakan di M3/M4 (tidak ada alamat tebakan):**
- Cara mengalokasikan/menambah **atomic & ped model info** untuk ID custom secara aman:
  hook di atas sudah ada, tapi belum dipanggil dari jalur DL; perlu verifikasi kapasitas
  `CStore` (14000/278) dan apakah `AddItem()` mengembalikan slot yang dipakai.
- Cara **memuat Clump/RwObject** (`.dff`) dari cache ke `m_pRwObject` pada
  `CBaseModelInfo` (`BaseModelInfo.h:30`) — belum ada wrapper `RwStream`/`RpClumpRead`.
- Cara **memuat/register TXD** (`.txd`) dan menetapkan `m_txdIndex`
  (`BaseModelInfo.h:18`) — belum ada wrapper `CTxdStore`/`RwTextureRead`.
- Offset/API untuk konversi tekstur D3D9 PC → format Android (M4), bila diperlukan.
- Validasi apakah `m_pRwObject` langsung dipakai `CAtomicModelInfo` pada perender
  Android, atau perlu hook tambahan.

Semua entri "BELUM" di atas **sengaja dikosongkan** — tidak ada alamat tebakan.

---

## Rencana milestone

- **M1**: handshake versi DL + parse `ModelRequest` → `CustomModelRegistry` (log/chat saja).
- **M2**: downloader Java (OkHttp) + CRC32 + cache `<ip>_<port>/<crc>.<dff|txd>` + RPC
  `FinishDownload`; overlay ImGui progres.
- **M3**: pemetaan ID negatif objek → slot `CModelInfo`; muat DFF/TXD dari cache.
- **M4**: konversi tekstur D3D9 → format Android bila perlu.
- **M5**: skin custom (spawn, remote player, class selection).
- **M6**: timed model, virtual world, reconnect, bersihkan cache, leak/crash.

## Risiko utama

- Offset arm64/arm32 untuk **memasang** model ke `CModelInfo` sudah ada (`Addr.h:8-10`),
  tapi jalur DL belum memanggil hook yang tersedia — lihat tabel "Offset model store" di atas.
- Batas ID custom & `QUESTION_MARK_MODEL_ID` **TERVERIFIKASI** (`SDK/include/values.hpp:63-66,102`).
- Memuat DFF/TXD PC (D3D9) di GPU Android (M4) berisiko — mulai dari jalur paling
  sederhana dan fallback ke baseid.


