# QA Matrix

Status di bawah ini konservatif: "TERVERIFIKASI KOMPILASI" berarti lolos build/test
tetapi belum diuji di perangkat fisik. Isi kolom perangkat saat pengujian nyata dilakukan.

> **Status Sprint 1 (25 Des 2026):** `adb devices` kosong (tidak ada perangkat tersambung), sehingga seluruh item uji perangkat berstatus **MENUNGGU PERANGKAT** dan belum ada bukti runtime.

> **Protokol CEF:** fitur D1-D6 memakai **protokol CEF kustom ExSAMP (0xFA over RakNet, tidak kompatibel dengan plugin `nova-cef` asli)**. Klien ini tidak mengimplementasikan transport KCP/UDP, handshake, atau manifest `.pak` milik `nova-cef`; detail di `docs/cef-protocol.md`.

## Lingkungan Acuan

| Komponen | Nilai |
|---|---|
| Package | `ren.exsamp.id` |
| minSdk / targetSdk / compileSdk | 24 / 35 / 35 |
| ABI | `armeabi-v7a`, `arm64-v8a` |
| JDK | 17 |
| NDK | 25.1.8937393 |
| CMake | 3.22.1 |
| Gradle wrapper | 8.10.2 |

## Matriks Fitur

| ID | Area | Skenario | Hasil Diharapkan | Status | Perangkat / Bukti |
|---|---|---|---|---|---|
| S1 | Launcher | Buka aplikasi sampai menu utama | Tidak crash; splash dan menu tampil | MENUNGGU PERANGKAT | |
| S2 | Game | Masuk server dan berjalan >= 60 detik | Tidak crash; fallback aset aman | MENUNGGU PERANGKAT | |
| A1 | Server | Tambah/edit/hapus server, sort, favorit | Data tersimpan dan tampil benar | MENUNGGU PERANGKAT | |
| A2 | Importer | Impor data mode Penuh/Hemat dari OBB | Data valid; reimport aman | MENUNGGU PERANGKAT | |
| A3 | Update | Cek pembaruan manifest HTTPS + verifikasi SHA-256 | Unduhan ditolak bila hash salah | MENUNGGU PERANGKAT | |
| B1 | DEFF | Tahan DEFF lalu lari multi-touch | Tidak ada suppression tertinggal | MENUNGGU PERANGKAT | |
| B2 | DEFF | Masuk kendaraan/mati/ganti senjata saat DEFF | State BlockPunch reset | MENUNGGU PERANGKAT | |
| B3 | Perf | Jalankan build `perf` dan ukur FPS | Tidak ada penurunan FPS pada jalur render | MENUNGGU PERANGKAT | |
| C1 | Lokalisasi | Ganti bahasa ID/EN | Semua label mengikuti bahasa | MENUNGGU PERANGKAT | |
| C2 | Setting | Sakelar reduce motion | Animasi scoreboard instan | MENUNGGU PERANGKAT | |
| D1 | CEF kustom ExSAMP | `/cefurl https://example.com` | Overlay fokus terbuka, tidak crash | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| D2 | CEF kustom ExSAMP | `/cefhide` | Semua overlay CEF tersembunyi | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| D3 | CEF kustom ExSAMP | HUD `focused=false` + popup `focused=true` | Sentuhan HUD lolos ke game; popup menangkap input | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| D4 | CEF kustom ExSAMP | Navigasi `file://`/`content://` dari browser remote | Diblokir; tidak ada akses file lokal | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| D5 | YouTube | `/youtube` | Membuka `https://m.youtube.com`; `/yt` tetap musik | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| D6 | CEF event | JS `cef.emit` / `cefSendEvent` | Event diterima server sebagai paket 0x06 | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| E1 | Screenshot | `/ss` dan `/screenshot` | File `SAMP/screens/sa-mp-NNN.png` valid | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| E2 | Kamera | Sensitivitas hip/scope + gyro | Nilai tersimpan; aim berubah sesuai | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| E3 | HUD kustom | Geser/pinch/tap 2x Voice/Passenger/BlockPunch | Tersimpan di `custom_buttons.ini`; restore default | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| E4 | DL M2 | Server 0.3.DL mengirim request model | Downloader mengunduh, overlay tampil, RPC 184 terkirim | MENUNGGU PERANGKAT | lolos kompilasi; belum uji perangkat |
| E5 | DL M3/M5 | Muat model/skin custom | NO-GO: menunggu konverter TXD native/uji perangkat | DITUNDA | |
| F1 | CI | Workflow GitHub Actions | Audit statis, unit test, build debug, artefak terunggah | BELUM DIVERIFIKASI DI CI | |
| F2 | Release | Build release bertanda tangan | APK release terpasang dan crash-free | MENUNGGU PERANGKAT | |

## Perintah Verifikasi Lokal

```powershell
python tools\check_jni_symbols.py
python tools\check_strings.py
.\tools\smoke_test.ps1
```

## Perintah Pengujian Perangkat

```powershell
adb devices
adb install -r app\build\outputs\apk\debug\exsamp.apk
adb logcat -c
adb logcat -s exerenrz_SAMPMOBILE CEFBrowser SAMPCEF
```

Catat model perangkat, versi Android, ABI, screenshot, dan log pada kolom bukti.
