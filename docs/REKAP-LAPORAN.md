# REKAP LAPORAN PENGEMBANGAN ExSAMP

**Proyek:** ExSAMP (SA-MP Mobile Android)
**Package:** `ren.exsamp.id`
**Platform:** Windows (win32)
**Lokasi proyek:** `C:\Users\Administrator\Downloads\samp-project-client`
**Tanggal rekap:** 25 Desember 2026
**Rujukan commit:** `6bf668f` (D0-D1 + FASE F); commit Sprint 0 lanjutan lihat `git log`
**Status protokol CEF:** protokol CEF kustom ExSAMP (0xFA over RakNet, tidak kompatibel dengan plugin `nova-cef` asli)

> Semua status di sini konservatif: kecuali disebut lain, verifikasi hanya sampai
> kompilasi/unit test dan belum diuji di perangkat fisik. Perangkat ADB tidak tersambung.

---

## 1. Ringkasan Eksekusi & Hash Commit

| Fase | Item | Status | File utama yang diubah/dibuat | Commit |
|---|---|---|---|---|
| A1-A3 | README, PROVENANCE, NOTICE | SELESAI | `README.md`, `docs/PROVENANCE.md`, `NOTICE.md`, `docs/EXCLUDED-ASSETS.md` | `0b36f90` |
| A4-A7 | Audit repo, untrack config pribadi, privacy opt-in | SELESAI | `.gitignore`, `docs/REPO-AUDIT.md`, `settings.json.example`, `app/build.gradle` | `813caea`, `8187099`, `9340cac`, `0b36f90` |
| B0 | Hardening JNI/keep-rules + `openLauncher` | SELESAI | `Java/Java.cpp`, `UI.java`, `proguard-rules.pro`, `tools/check_jni_symbols.py` | `5aa84ac`, `c1e587e` |
| B1-B2 | DEFF/BlockPunch invariant & reset | SELESAI (kompilasi) | `Game/BlockPunchController.*`, `Game/Pad.cpp`, `Game/Hooks.cpp`, `docs/block-punch.md` | `dbedaa8`, `2d18a3e` |
| B3 | Varian `perf`/`perf_log`, instrumen, cache simbol | SELESAI (kompilasi) | `app/build.gradle`, `Game/Perf.h`, `Game/SymUtils.h`, `docs/perf.md` | `2d18a3e` |
| C1-C3 | Lokalisasi ID/EN + token UI | SELESAI (kompilasi) | `UI/Loc.*`, `values/strings.xml`, `values-en/strings.xml`, `tools/check_strings.py` | `8765be8`, `e72ecf9` |
| C4-C8 | Launcher multi-server, pengaturan, update, unit test | SELESAI (kompilasi) | `ServerAddress.java`, `ServerManager*.java`, `SettingsPageFragment.java`, `*Test.java` | `1bcbffe`, `0143be4`, `be99e8d` |
| D0-D1 | CEF kustom ExSAMP: URL remote, multi-browser, fokus, keamanan, lifecycle | SELESAI (kompilasi) | `CEFBrowser.java`, `CefUrlPolicy.java`, `CEF/cef.*`, `ClientCmds.cpp`, `UI.java`, `SAMP.java`, `docs/cef-protocol.md`, `samp_cef.inc.example` | `6bf668f` |
| D3-D6 | Screenshot, sensitivitas/gyro, HUD kustom | SELESAI (kompilasi) | `Game/Screenshot.*`, `Game/Pad.cpp`, `Settings.*`, `AdjustableHUDHook.*`, `SettingsPageFragment.java` | `dc48780` |
| D7 | Importer GTA + dokumentasi | SELESAI (kompilasi) | `GtaDataImporter`, `RandomAccessZip`, `SplashActivity`, `docs/data-import.md` | commit importer sebelumnya |
| E1 | DL M2 downloader JNI + overlay + RPC 184 | SELESAI (kompilasi) | `Net/CustomModelDownloader.*`, `CustomModelDownloader.java`, `DownloadOverlay.*`, `SAMP.java` | `3f123da`, `9da87e1` |
| E2 | M3/M5 model store / TXD | DITUNDA (NO-GO) | `docs/dl-model-loading.md`, `docs/offsets-2.10.md` | `e6fe85d` |
| F1-F7 | CI, versioning, signing, smoke test, QA/Release docs | SELESAI (kompilasi lokal) | `.github/workflows/build.yml`, `CHANGELOG.md`, `app/build.gradle`, `app/proguard-rules.pro`, `tools/smoke_test.ps1`, `docs/QA-MATRIX.md`, `docs/RELEASE-CHECKLIST.md`, `docs/REKAP-IMPLEMENTASI.md` | `6bf668f` |
| Uji perangkat | S1/S2, DEFF, FPS, CEF, screenshot, gyro, DL | DITUNDA | `docs/TEST-CHECKLIST.md`, `docs/QA-MATRIX.md` | — |

Catatan commit: D0-D1 dan FASE F sudah di-commit pada `6bf668f`, termasuk penghapusan
`app/src/main/assets/cef/youtube.html`. Commit Sprint 0 lanjutan tercatat di `git log`.

---

## 2. Detail Teknis CEF kustom ExSAMP

- Transport aktual: custom packet RakNet `0xFA` (`SAMPCEF::PACKET_ID_CEF`).
  **Protokol CEF kustom ExSAMP (0xFA over RakNet) tidak kompatibel dengan plugin `nova-cef`
  asli** (KCP/UDP, handshake, manifest `.pak`); detail ada di `docs/cef-protocol.md`.
- Alur native: `NetGame.cpp` meneruskan body packet ke `SAMPCEF::ProcessPacket` -> helper
  `CallJava*` (JNI `GetMethodID` ke `UI.java`) -> `CEFBrowser.java` di UI thread.
- Alur balik: halaman JS memanggil `window.cef.emit` / `window.cefSendEvent` /
  `SampCEF.triggerEvent` -> `UI.cefSendEvent` (native) -> `SAMPCEF::OnJSEvent` ->
  `RakClient::Send` packet `0xFA 0x06` berisi nama dan data event.
- Browser: `CEFBrowser` menyimpan map `browser_id -> BrowserInstance`; setiap instance adalah
  `CEFWebView` transparan di `android.R.id.content`. `SHOW_BROWSER` menerima URL `http(s)`
  atau asset legacy, plus JSON opsi `browser_id`, `focused`/`interactive`, `hidden`,
  `x/y/w/h` (dp), `badge_touch`.
- Fokus sentuh: `focused=false` membuat `dispatchTouchEvent`/`onTouchEvent` mengembalikan
  `false` sehingga sentuhan jatuh ke game; `focused=true` meminta fokus WebView + IME.
  Command `SET_INTERACTIVE (0x07)` dapat menyertakan `browser_id`; `DESTROY_BROWSER (0x08)`
  menghancurkan instance; `HIDE_BROWSER (0x03)` tanpa ID menyembunyikan semua.
- Keamanan: browser remote mematikan akses file/content, `shouldOverrideUrlLoading`
  memblokir skema selain `http(s)`/`about:blank`, log URL menyamarkan query/fragment/userinfo.
- Policy URL: `CefUrlPolicy.java` memisahkan validasi `browser_id`, klasifikasi URL remote vs
  alias `http://cef/`, resolusi path asset `cef/`, dan sanitasi log; diuji `CefUrlPolicyTest`.
- Perintah klien: `/cefurl <url>`, `/cefhide`; `/youtube` membuka `https://m.youtube.com`;
  `assets/cef/youtube.html` sudah dihapus.
- Include server contoh: `samp_cef.inc.example` (helper URL remote, hide/destroy/interactive per
  `browser_id`); salinan lokal `samp_cef.inc` tetap di-ignore.

---

## 3. Detail Teknis 0.3.DL & Engine Hooks (`ref/gtasa-android`)

- Validasi struct `CClumpModelInfo`, `CPedModelInfo`, `CStreamingInfo` cocok untuk kedua ABI
  (`docs/offsets-2.10.md` bagian 3b).
- `CStreaming::ConvertBufferToObject` membutuhkan `CStreamingInfo`/slot model sah
  (`index < 20000`, ukuran dari `GetCdSize()`), sehingga buffer tidak bisa dimuat langsung.
- TXD PC memakai `rwID_TEXTURE` sedangkan loader Android membaca `rwID_TEXTURENATIVE`;
  belum ada konverter PC->native terverifikasi. Keputusan M3/M5: **NO-GO**
  (`docs/dl-model-loading.md`).
- M2 downloader selesai (kompilasi): JNI `CustomModelDownloader`, cache per-server, overlay
  progres ImGui, pengiriman otomatis RPC 184 setelah selesai/dilewati, cancel saat disconnect.
- Perbaikan DEFF memakai `BlockPunchController` sebagai sumber kebenaran dengan invariant
  pemulihan, reset saat pause/kendaraan/mati/senjata; FPS ditingkatkan dengan cache simbol
  statis `SymUtils::GetSymbol`, varian `perf`/`perf_log`, dan instrumen `Perf.h`.
- HUD kustom memakai `AdjustableHUDHook` untuk tiga target (BlockPunch/Voice/Passenger)
  dengan INI `SAMP/custom_buttons.ini`.

---

## 4. Hasil Build & Pengujian Perangkat

| Pemeriksaan | Hasil |
|---|---|
| `python tools/check_jni_symbols.py` | OK, 29 simbol ditemukan |
| `python tools/check_strings.py` | OK, parity 68 key ID/EN |
| `:app:testDebugUnitTest --max-workers=2 --build-cache --console=plain` | BUILD SUCCESSFUL (17 test, termasuk `CefUrlPolicyTest` 5 test) |
| `:app:assembleDebug --max-workers=2 --build-cache --console=plain` | BUILD SUCCESSFUL (arm64-v8a + armeabi-v7a, 28s) |
| `tools/smoke_test.ps1 -SkipTests -SkipBuild` | OK (APK + SHA-256) |
| Uji perangkat ADB | BELUM — tidak ada perangkat tersambung |
| Pengukuran FPS/simpleperf | BELUM — menunggu perangkat |
| Uji CEF kustom ExSAMP di HP | BELUM — checklist ada di `docs/TEST-CHECKLIST.md` bagian I |
| Workflow GitHub Actions | BELUM dijalankan di GitHub |

Daftar uji manual prioritas: S1/S2 launcher & game 60 detik, DEFF multi-touch, `/ss`,
`/youtube`, `/cefurl` + `/cefhide`, fokus/unfocused HUD, importer OBB, dan DL M2 pada
server open.mp 0.3.DL.

---

## 5. Tindakan yang Dibutuhkan Pemilik

- Putuskan lisensi/asal-usul kode upstream (`docs/PROVENANCE.md`); jangan menerbitkan
  lisensi baru sebelum keputusan ini.
- Rotasi kredensial yang pernah terekspos di riwayat Git (lihat `docs/REPO-AUDIT.md`
  dan catatan remote di `docs/STATUS.md`); jangan cetak nilai token di dokumen.
- Sediakan library pihak ketiga yang tidak di-commit (mis. `libGTASA.so`) untuk build APK lengkap.
- Siapkan keystore rilis dan isi env/local.properties signing sebelum `assembleRelease`.
- Lokasi APK debug terbaru: `app/build/outputs/apk/debug/exsamp.apk`
  (salinan rilis sebelumnya: `C:\Users\Administrator\Downloads\exsamp.apk`).
- Putuskan apakah transport penuh `nova-cef` (KCP/UDP + manifest) diperlukan; saat ini
  CEF kustom ExSAMP berjalan di atas custom packet RakNet `0xFA` dan tidak kompatibel dengan plugin `nova-cef` asli.
- Putuskan langkah lanjutan setelah Sprint 0 (Sprint 1 menunggu perangkat fisik).

---

## 6. Yang Masih Tertunda

- Uji runtime di perangkat fisik untuk seluruh fitur (lihat `docs/QA-MATRIX.md` dan
  `docs/TEST-CHECKLIST.md`).
- Transport penuh `nova-cef` (KCP/UDP, handshake, manifest, `cef_port`).
- M3/M5 0.3.DL: konverter TXD PC->native dan validasi slot `CStreamingInfo` di perangkat.
- Aset HTML legacy `base.html`, `hud.html`, `bbmusic.html`, `bbmusic_tracks.json` masih
  dipertahankan untuk fitur lokal lama; `youtube.html` sudah dihapus.
- Verifikasi workflow CI di GitHub dan uji `assembleRelease` bertanda tangan.
