# QA Matrix

Status di bawah ini konservatif: "TERVERIFIKASI KOMPILASI" berarti lolos build/test
tetapi belum diuji di perangkat fisik. Isi kolom perangkat saat pengujian nyata dilakukan.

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
| S1 | Launcher | Buka aplikasi sampai menu utama | Tidak crash; splash dan menu tampil | BELUM DIUJI | |
| S2 | Game | Masuk server dan berjalan >= 60 detik | Tidak crash; fallback aset aman | BELUM DIUJI | |
| A1 | Server | Tambah/edit/hapus server, sort, favorit | Data tersimpan dan tampil benar | BELUM DIUJI | |
| A2 | Importer | Impor data mode Penuh/Hemat dari OBB | Data valid; reimport aman | BELUM DIUJI | |
| A3 | Update | Cek pembaruan manifest HTTPS + verifikasi SHA-256 | Unduhan ditolak bila hash salah | BELUM DIUJI | |
| B1 | DEFF | Tahan DEFF lalu lari multi-touch | Tidak ada suppression tertinggal | BELUM DIUJI | |
| B2 | DEFF | Masuk kendaraan/mati/ganti senjata saat DEFF | State BlockPunch reset | BELUM DIUJI | |
| B3 | Perf | Jalankan build `perf` dan ukur FPS | Tidak ada penurunan FPS pada jalur render | BELUM DIUJI | |
| C1 | Lokalisasi | Ganti bahasa ID/EN | Semua label mengikuti bahasa | BELUM DIUJI | |
| C2 | Setting | Sakelar reduce motion | Animasi scoreboard instan | BELUM DIUJI | |
| D1 | CEF kustom ExSAMP | `/cefurl https://example.com` | Overlay fokus terbuka, tidak crash | TERVERIFIKASI KOMPILASI | |
| D2 | CEF kustom ExSAMP | `/cefhide` | Semua overlay CEF tersembunyi | TERVERIFIKASI KOMPILASI | |
| D3 | CEF kustom ExSAMP | HUD `focused=false` + popup `focused=true` | Sentuhan HUD lolos ke game; popup menangkap input | TERVERIFIKASI KOMPILASI | |
| D4 | CEF kustom ExSAMP | Navigasi `file://`/`content://` dari browser remote | Diblokir; tidak ada akses file lokal | TERVERIFIKASI KOMPILASI | |
| D5 | YouTube | `/youtube` | Membuka `https://m.youtube.com`; `/yt` tetap musik | TERVERIFIKASI KOMPILASI | |
| D6 | CEF event | JS `cef.emit` / `cefSendEvent` | Event diterima server sebagai paket 0x06 | TERVERIFIKASI KOMPILASI | |
| E1 | Screenshot | `/ss` dan `/screenshot` | File `SAMP/screens/sa-mp-NNN.png` valid | TERVERIFIKASI KOMPILASI | |
| E2 | Kamera | Sensitivitas hip/scope + gyro | Nilai tersimpan; aim berubah sesuai | TERVERIFIKASI KOMPILASI | |
| E3 | HUD kustom | Geser/pinch/tap 2x Voice/Passenger/BlockPunch | Tersimpan di `custom_buttons.ini`; restore default | TERVERIFIKASI KOMPILASI | |
| E4 | DL M2 | Server 0.3.DL mengirim request model | Downloader mengunduh, overlay tampil, RPC 184 terkirim | TERVERIFIKASI KOMPILASI | |
| E5 | DL M3/M5 | Muat model/skin custom | NO-GO: menunggu konverter TXD native/uji perangkat | DITUNDA | |
| F1 | CI | Workflow GitHub Actions | Audit statis, unit test, build debug, artefak terunggah | BELUM DIVERIFIKASI DI CI | |
| F2 | Release | Build release bertanda tangan | APK release terpasang dan crash-free | BELUM DIUJI | |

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
