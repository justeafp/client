# Changelog

Semua perubahan penting proyek ExSAMP dicatat di sini.

Format mengikuti Keep a Changelog; versi mengikuti Semantic Versioning
(`MAJOR.MINOR.PATCH`, dengan sufiks `-pre` untuk pra-rilis). `versionCode`
adalah bilangan bulat yang selalu naik untuk setiap unggahan APK.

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
