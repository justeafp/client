# Changelog

Semua perubahan penting proyek ExSAMP dicatat di sini.

Format mengikuti Keep a Changelog; versi mengikuti Semantic Versioning
(`MAJOR.MINOR.PATCH`, dengan sufiks `-pre` untuk pra-rilis). `versionCode`
adalah bilangan bulat yang selalu naik untuk setiap unggahan APK.

## [1.0.13.3-pre] - 2026-12-29

### Diubah
- **UI modern diterapkan ke produksi** (porting dari `prototype/launcher-modern/`):
  - Shell `activity_main.xml`: sidebar baru dengan brand, label menu, indikator
    navigasi bergeser, dan footer status. Sidebar otomatis menjadi rail ikon pada
    layar `<960dp` (`values/ui_bools.xml`) dan sidebar berlabel pada `>=960dp`
    (`values-w960dp/`).
  - Beranda: panel hero gradien, visual pulse animatif (dua ring `ObjectAnimator`,
    dihentikan saat `onPause`, menghormati preferensi "kurangi animasi"), dan tiga
    kartu cepat. Kartu "Terakhir dimainkan" membaca server aktif dari `ServerManager`.
  - Main/Servers: panel master-detail, toolbar pencarian, chip Semua/Indonesia/Favorit,
    titik status berwarna per server, dan penanda server terpilih. Query UDP nyata,
    batas `compactMode <600dp`, payload `"status"`, dan `PingGraphView` tidak berubah.
  - Dukungan: kotak pencarian aktif, chip kategori dinamis dari FAQ aset dan panduan,
    kartu akordeon baru, serta footer Discord. Seluruh 12 FAQ dan 12 tutorial lama
    tetap tersedia.
  - Pengaturan dan layar kelola server di-restyle memakai token `ui_*`; seluruh ID
    dan logika preferensi dipertahankan.

### Ditambahkan
- Token UI baru: `values/ui_colors.xml`, `values/ui_dimens.xml`
  (+`values-w960dp/ui_dimens.xml`), `values/ui_bools.xml`, `values-w960dp/ui_bools.xml`,
  `values/styles_ui.xml`, `res/color/ui_switch_*`.
- Drawable `bg_ui_*` (panel, sidebar, pil, chip, badge, stat, input, rail, pulse)
  dan ikon `ic_ui_*` (navigasi, aksi, status).
- Ukuran memakai `sdp`/`ssp` plus kualifikasi resource agar tata letak sinkron
  lintas resolusi.

Status: BUILD-ONLY; 91 unit test lulus, `check_strings.py` 70 kunci,
`check_jni_symbols.py` 40 simbol. Verifikasi tampilan di perangkat: NO-EVIDENCE
(`docs/PENDING-EVIDENCE.md` UI-1..UI-4).

## [1.0.13.2-pre] - 2026-12-29

### Ditambahkan
- **Discord Rich Presence (opt-in, default MATI)**: sub-fase baru Phase 2.
  - Konfigurasi Application ID default build (`-PDISCORD_APP_ID`) atau diisi
    pengguna di Pengaturan (validasi 17-20 digit).
  - Activity lengkap: details/state, aset `exsamp_logo`/`samp_play`/
    `samp_launcher`, timestamp mulai, party jumlah pemain, tombol Discord dan
    GitHub, status display type.
  - Siklus hidup otomatis: launcher -> menghubungkan server -> bermain;
    jumlah pemain diperbarui dari native; presence dibersihkan saat keluar game.
  - Bridge native JNI opsional (`DiscordSdkBridge.cpp`): menjadi stub no-op bila
    AAR/header Discord Social SDK proprietary belum dipasang.
  - Auth akun Discord lewat bot: slash command `/link`, endpoint
    `/link/start`, `/link/status`, `/link/unlink` dengan header
    `X-Launcher-Key`; token bot tetap hanya di server.
  - Panduan Developer Portal dan build: `docs/DISCORD-RPC-SETUP.md`.
- Unit test `DiscordActivityBuilderTest` dan manifest `<queries>` untuk
  `com.discord` / `com.discord.socialsdk.rpc.IDiscordRpcService`.

Status: BUILD-ONLY (stub SDK) + UNIT-TESTED; jalur C++ SDK dan tampilan di
perangkat: NO-EVIDENCE (`docs/PENDING-EVIDENCE.md` DRPC-1..3).

## [1.0.12-beta] - 2026-12-28

### Diperbaiki
- **CEF omp-cef tidak pernah handshake (INS-EXSAMP-20261227-01 #1)**:
  `OmpCefManager` kini konek ke `gamePort + 2` (port CEF terpisah, bukan port
  game), menolak port `> 65533`, dan tetap memakai game port untuk cache
  `<host>_<gamePort>`. Dikonfirmasi dari sumber omp-cef (`cef_port_offset_ = 2`)
  dan `docs/REF_KALLZXA_DELTA.md`; dokumentasi port yang salah dikoreksi.
- **0.3.DL: paket dibuang / sisa bit tak dikenal (#2)**: pembaca RPC ketat
  (`SetSpawnInfo`, `SetPlayerSkin`, `ModelRequest`, `ModelUrl`, `RequestClass`,
  `ShowActor`, `WorldPlayerAdd`) memakai ukuran BitStream
  `(bits + 7) / 8`, bukan `(bits / 8) + 1`, sehingga tidak ada 8 bit palsu yang
  memicu drop; batas ketat tetap dipertahankan.
- **Material objek `Invalid model ID: 65535` (#3)**: `SetObjectMaterial` /
  `SetPlayerObjectMaterial` model `-1` (wire `0xFFFF`) dinormalisasi ke `-1`;
  material hanya mengubah warna, tekstur dipertahankan, warna `0` tidak mengubah
  warna lama, model `0` tetap alpha; bounds RPC diperketat (`>= sizeof`).
- **Editor kontrol (#4)**: lingkaran penuh tanpa wedge (60/36 segmen karena
  `DrawCircleAtNearClip` memakai `360 / segments` integer), label `MIC`/`ON`/
  `OFF` diskalakan dari radius dan ukuran layar, tombol memakai tekstur in-game
  (blockpunch, voice active/passive, gtexture) dengan bayangan + fallback
  outline putih; toggle ON hijau/OFF gelap. Kedua tombol tembak stock tidak
  diubah.

### Ditambahkan
- Log diagnostik `[EXSAMP-CEF]` (family, host, game/CEF port, handshake state,
  lifecycle browser; URL tidak dicetak) dan `[EXSAMP-03DL]` (protokol, nama
  RPC, bits total/read, skin, resolved slot, hasil).
- Post-mortem `docs/incidents/INC-EXSAMP-20261227-01.md` dan baris uji regresi
  L1–L4 di `docs/QA-MATRIX.md`.

### Diketahui (blocked / belum terverifikasi)
- Rilis ini **belum diverifikasi perangkat** (`NOT DEVICE-VERIFIED`); `ref/incident/`
  tidak tersedia dan `adb devices` kosong saat perbaikan.
- Keluarga plugin CEF server belum terbukti dari traffic; implementasi mengikuti
  omp-cef. Jika server memakai samp-cef/QUIC, perlu persetujuan pemilik.
- `shelf_glas` / `darkgrey_carpet_256`: nama TXD dan data game belum tersedia;
  tetap BLOCKED.
- Gejala mesh/torso 0.3.DL perlu konfirmasi visual di perangkat (di kaki dan di motor).

## [1.0.11-beta] - 2026-12-27

### Ditambahkan
- **Auto-detect protokol server**: `ServerProtocolResolver` membaca rules SAMP
  (`artwork`/`allowed_clients`) dan menentukan 0.3.7 vs 0.3.DL; `ProtocolSession`
  (native) melatch hasilnya sebelum handshake (`0xFD9`/`0xFDE`). Spinner versi
  dihapus dari editor server dan pengaturan.
- **0.3.DL M3/M5**: `DlModelRegistrar` memesan slot model internal di
  `ms_modelInfoPtrs` (15000..18630), mem-pack IMG `dl_<hash8>.img` dengan nama
  entri `dl<slot>.dff/.txd`, memanggil `CStreaming::AddImageToList` +
  `CStreaming::LoadCdDirectory`, dan memverifikasi `ms_aInfoForModel`.
  `CustomModelRegistry` mengembalikan slot internal untuk model live.
- **CEF lintas platform omp-cef** (plugin 1.4.2.0): transport UDP + KCP +
  libsodium (handshake `crypto_kx`, `crypto_secretbox_easy`, retry 5×2 dtk lalu
  berhenti senyap untuk server non-CEF), event server `EmitEvent`/`EmitBrowserEvent`,
  `ClientEmitEvent`, `RequestFiles`/`FileData`/`DownloadComplete`, JS bridge
  `window.cef`/`window.__cefDispatch`/`window.ompCef`.
- **Resource `.pak` OCEF2**: `OmpCefResourceCache` mengelola manifest JSON, cache
  `files/SAMP/cef_cache/<host>_<port>/`, verifikasi SHA-256/ukuran, reassembly
  chunk, dekripsi AES-CBC (OCEF2 flag / legacy), VFS, MIME whitelist, URL
  `http://cef/<resource>/<path>` via `shouldInterceptRequest`.
- **CEF owner per browser**: `CefOwner` (`FA`/`OMPCEF`/`LOCAL`), `CefUrlPolicy`,
  ID `omp.<id>`, `browser_id` valid `[A-Za-z0-9_.-]{1,40}`, `BrowserCreateResult`,
  generasi per sesi, `destroyByOwner`/`destroyCEFBrowser`.
- Native vendored: `Deps/libsodium` (1.0.20), `Deps/kcp`, `Deps/tiny-aes`.
- Unit test: `CefOwnerTest`, `OmpCefResourceCacheTest` (total 86 test).

### Diubah
- Default versi: `versionCode=10`, `versionName=1.0.10-pre`.
- `ServerEntry`: hapus field versi manual (`protocolDl`/`clientVersion`);
  tambah `detectedProtocol` transient. `samp_server:protocol_dl` dan
  `samp_version` diturunkan dari hasil auto-detect.
- CEF 0xFA: routing event per owner, sesi/generasi per browser, dukungan
  `browser_id` 1..40, `BrowserCreateResult` untuk owner `OMPCEF`.
- CI/smoke test: `tools/smoke_test.ps1` dan dokumentasi diperbarui untuk Fase 1–4.

### Diperbaiki
- Crash startup saat `BlockPunchController`/`CPed_ProcessControl` memicu
  `FindPlayerPed()` sebelum `gst` siap: controller memakai ped dari hook,
  `ScriptCommand` diberi guard `gst==nullptr`, `CPlayerPed` meng-guard
  `ScriptCommand` sampai ped terdaftar.
- `LoadCdDirectory` runtime dipanggil setelah registrasi IMG DL sehingga entri
  IMG dinamis terbaca streaming engine.

### Keamanan
- Semua WebView CEF: `setAllowFileAccess(false)`, `setAllowContentAccess(false)`,
  `setAllowFileAccessFromFileURLs(false)`, `setAllowUniversalAccessFromFileURLs(false)`;
  skema `file:`/`content:`/`javascript:`/`data:`/`blob:` diblokir.
- Resource omp-cef: tolak traversal `..`, path absolut, karakter ilegal, nama
  reserved DOS, ekstensi non-`.pak`, path >200; verifikasi canonical path di
  bawah folder cache; SHA-256 vs manifest; batas 512 MB.
- Handshake omp-cef terenkripsi (`crypto_kx` + `crypto_secretbox_easy`); log
  URL tidak mencetak query/fragment/userinfo.

### Diketahui (blocked / belum terverifikasi)
- **4D sub-paket `0xDC` (220): BLOCKED** — belum ada sumber definisi format.
- Semua fitur baru berstatus `TERKOMPILASI` + `UNIT TEST`; uji perangkat belum.
- Render CEF ke tekstur dunia, audio, attach-to-object, key capture belum didukung
  di renderer WebView; cache resource diproses di UI thread.

## [1.0.10-pre] - 2026-12-27

### Diperbaiki
- Hotfix crash startup saat `BlockPunchController`/`CPed_ProcessControl` memicu
  `FindPlayerPed()` sebelum `gst` siap: controller memakai ped dari hook,
  `ScriptCommand` diberi guard `gst==nullptr`, `CPlayerPed` meng-guard
  `ScriptCommand` sampai ped terdaftar di pool.
- Default versi: `versionCode=10`, `versionName=1.0.10-pre`.

## [1.0.9-pre] - 2026-12-26

### Ditambahkan
- `Net/DlModelRegistrar.{h,cpp}`: saat `CustomModelDownloader` menandai selesai
  semua file (sebelum RPC 184), batch model valid (dff+txd ada, CRC valid,
  RW valid, TXD D3D9 konvert ke native) dipack ke SATU IMG
  `SAMP/cache/<host>_<port>/dl.img` + signature `.sig`; daftarkan IMG ke
  `CStreaming::AddImageToList` (verifikasi `ms_files[idx].m_name`); per model
  cek `GetModelInfo(newId)`, alokasi via `AddPedModel` (skin) /
  `AddAtomicModel` (objek), set nama dari basename dff, `SetTexDictionary`
  (txdBase, db `custom_dl`), dan tandai `liveRegistered=true`. State proses:
  path IMG terdaftar + `.sig` terakhir per `host:port`; skip `AddImageToList`
  bila path sudah terdaftar & `.sig` tidak berubah; bila `.sig` berubah log
  peringatan eksplisit dan re-register tetap dilakukan.
- Registry model custom: field `liveRegistered` + helper `snapshot()`,
  `markLiveRegistered()`, `clearLiveRegistered()`, `isLiveRegistered()`.

### Diubah
- `resolveSkinModel`/`resolveObjectModel` memakai `newId` langsung bila model
  sudah `liveRegistered` (substitusi RPC 44/32/68/128/153/171), clamp 0..311
  dilewari untuk model live.
- `CustomModelDownloader` memanggil `registerCustomModels()` sebelum
  mengirim FinishDownload (184).
- Default versi: `versionCode=9`, `versionName=1.0.9-pre`.

### Diketahui (blocker)
- ID custom DL (skin `20001..30000`, objek `-30000..-1000`) berada di luar
  `ms_modelInfoPtrs[20000]`; alokasi model custom real tidak dapat dilakukan
  tanpa ekspansi array/di-remap. Build hijau untuk arm64-v8a + armeabi-v7a.

## [1.0.7-pre] - Belum dirilis

### Ditambahkan
- CEF kustom ExSAMP (0xFA over RakNet, tidak kompatibel dengan plugin `nova-cef` asli): dukungan URL `http://`/`https://` langsung di `CEFBrowser`, multi-browser
  berdasarkan `browser_id`, opsi `hidden`/`focused`/`x`/`y`/`w`/`h`.
- Perintah klien `/cefurl <url>` dan `/cefhide`; `/youtube` kini membuka
  `https://m.youtube.com` tanpa aset HTML lokal.
- Command CEF native `SET_INTERACTIVE (0x07)` dengan `browser_id` opsional dan
  `DESTROY_BROWSER (0x08)`; `HIDE_BROWSER` dapat menargetkan satu browser.
- Dokumentasi `docs/DEVELOPMENT.md`, `docs/ARCHITECTURE.md`, `docs/PROJECT.md`,
  dan `docs/QA-MATRIX.md`.
- Workflow CI `.github/workflows/build.yml`, skrip `tools/smoke_test.ps1`.
- Signing release berbasis env/local.properties
  (`EXSAMP_KEYSTORE_PATH`, `EXSAMP_KEYSTORE_PASSWORD`, `EXSAMP_KEY_ALIAS`,
  `EXSAMP_KEY_PASSWORD`).

### Diubah
- `versionCode` menjadi 7 dan `versionName` menjadi `1.0.7-pre` (dapat di-override
  dengan `-PVERSION_CODE=` dan `-PVERSION_NAME=`).
- Keep-rules ProGuard ditambah untuk method CEF baru yang dipanggil via JNI.
- Log CEF menyamarkan query/fragment/userinfo URL dan tidak mencetak isi payload event.
- `assets/cef/youtube.html` dihapus.

### Keamanan
- Browser remote memakai `setAllowFileAccess(false)`, `setAllowContentAccess(false)`,
  dan menolak navigasi selain `http://`, `https://`, dan `about:blank`.

## [1.0.6-pre] - 2026-12-10

### Ditambahkan
- N5 screenshot `/screenshot` & `/ss` (PNG via `glReadPixels` + zlib).
- N6 sensitivitas kamera hip/scope terpisah dan gyro aim opsional.
- Generalisasi `AdjustableHUDHook` untuk tombol BlockPunch, Voice, dan Passenger.
- J8 `/youtube` dan `/yt` music player.
- M2 downloader 0.3.DL: jembatan JNI, overlay progres, RPC 184 otomatis.
- Lokalisasi Indonesia/English, varian build `perf`/`perf_log`, dan unit test awal.

## [1.0.5]

### Ditambahkan
- Perbaikan DEFF/BlockPunch, reset saat pause, dan instrumentasi performa.
- Audit simbol JNI dan keep-rules release.

## [1.0.4]

### Diubah
- Rebrand ke ExSAMP, palet biru laut `#2F8FB5`, logo monogram EX, dan halaman
  server dengan grafik ping nyata.

## [1.0.3]

### Ditambahkan
- Manajemen multi-server, editor alamat satu kolom, dan importer data GTA.

## [1.0.2-pre]

### Ditambahkan
- Basis klien native SA-MP Android, launcher, dan dukungan server 0.3.7/0.3.DL.
