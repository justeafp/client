# QA Matrix & Test Checklist (uji di HP)

Gabungan: `QA-MATRIX.md`, `TEST-CHECKLIST.md`.

Status konservatif: "TERVERIFIKASI KOMPILASI" = lolos build/test, belum diuji perangkat. Isi kolom bukti saat uji nyata.

> **Status Sprint 1 (25 Des 2026):** `adb devices` kosong → semua item perangkat **MENUNGGU PERANGKAT**.

> **Protokol CEF:** D1-D6 memakai **CEF kustom ExSAMP (0xFA over RakNet, tidak kompatibel `nova-cef` asli)**. Detail: `docs/DEVELOPMENT.md` bagian CEF.

## Lingkungan Acuan

| Komponen | Nilai |
|---|---|
| Package | `ren.exsamp.id` |
| minSdk / targetSdk / compileSdk | 24 / 35 / 35 |
| ABI | `armeabi-v7a`, `arm64-v8a` |
| JDK / NDK / CMake / Gradle | 17 / 25.1.8937393 / 3.22.1 / 8.10.2 |

## Matriks Fitur

| ID | Area | Skenario | Hasil Diharapkan | Status |
|---|---|---|---|---|
| S1 | Launcher | Buka app sampai menu | Tidak crash | MENUNGGU PERANGKAT |
| S2 | Game | Masuk server ≥60 dtk | Tidak crash | MENUNGGU PERANGKAT |
| A1 | Server | Tambah/edit/hapus/sort/favorit | Tersimpan benar | MENUNGGU PERANGKAT |
| A2 | Importer | Impor Penuh/Hemat dari OBB | Data valid, reimport aman | MENUNGGU PERANGKAT |
| A3 | Update | Cek manifest HTTPS + SHA-256 | Tolak bila hash salah | MENUNGGU PERANGKAT |
| B1 | DEFF | Tahan DEFF lalu lari multi-touch | Tidak ada suppression tertinggal | MENUNGGU PERANGKAT |
| B2 | DEFF | Kendaraan/mati/ganti senjata saat DEFF | State reset | MENUNGGU PERANGKAT |
| B3 | Perf | Build `perf`, ukur FPS | Tidak turun | MENUNGGU PERANGKAT |
| C1 | Lokalisasi | Ganti ID/EN | Label mengikuti | MENUNGGU PERANGKAT |
| C2 | Setting | Reduce motion | Animasi instan | MENUNGGU PERANGKAT |
| D1 | CEF | `/cefurl https://example.com` | Overlay fokus, tidak crash | MENUNGGU PERANGKAT |
| D2 | CEF | `/cefhide` | Semua overlay tersembunyi | MENUNGGU PERANGKAT |
| D3 | CEF | HUD `focused=false` + popup `focused=true` | Sentuhan HUD lolos; popup tangkap | MENUNGGU PERANGKAT |
| D4 | CEF | Navigasi `file://`/`content://` | Diblokir | MENUNGGU PERANGKAT |
| D5 | YouTube | `/youtube` | Buka `https://m.youtube.com` | MENUNGGU PERANGKAT |
| D6 | CEF event | JS `cef.emit`/`cefSendEvent` | Server terima 0x06 | MENUNGGU PERANGKAT |
| E1 | Screenshot | `/ss`/`/screenshot` | PNG valid di `SAMP/screens/` | MENUNGGU PERANGKAT |
| E2 | Kamera | Sensitivitas hip/scope + gyro | Tersimpan, aim berubah | MENUNGGU PERANGKAT |
| E3 | HUD kustom | Geser/pinch/tap-2x | Tersimpan `custom_buttons.ini` | MENUNGGU PERANGKAT |
| E4 | DL M2 | Server 0.3.DL kirim model | Unduh, overlay, RPC 184 | MENUNGGU PERANGKAT |
| E5 | DL M3/M5 | Muat model/skin custom | Batch IMG `dl.img` + `AddImageToList` + alokasi model info; blocker ID di luar `ms_modelInfoPtrs[20000]` | SELESAI (kompilasi) + BLOCKER ID |
| F1 | CI | GitHub Actions | Audit, test, build, artefak | ✅ HIJAU |
| F2 | Release | APK bertanda tangan | Crash-free | MENUNGGU PERANGKAT |

## Perintah

```powershell
# verifikasi lokal
python tools\check_jni_symbols.py
python tools\check_strings.py
.\tools\smoke_test.ps1

# uji perangkat
adb devices
adb install -r app\build\outputs\apk\debug\exsamp.apk
adb logcat -c
adb logcat -s exerenrz_SAMPMOBILE CEFBrowser SAMPCEF
```

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern '0\.3\.DL|DataImport|ServersUI'
adb logcat -d -v threadtime | Select-String -Pattern 'FATAL EXCEPTION|AndroidRuntime: java\.'
```

---

## Test Checklist Detail

Urutan: server 0.3.7 biasa → open.mp DL → importer → UI. Catat: OK / GAGAL + log/screenshot.

### A. Server 0.3.7 biasa

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| A0 | Buka app sampai main menu | Tidak crash | `FATAL`/`JNI DETECTED` kosong |
| A1 | Tab Servers | Daftar tampil; "Mengukur..." ≤3 dtk | Screenshot |
| A2 | Ketuk server | Detail terisi; ping baris == ping detail | Screenshot |
| A3 | Main | Masuk normal | `SA-MP version: 0.3.7` |
| A4 | Password server | Dialog muncul | Screenshot |

### B. Server open.mp mode DL

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| B0 | `/launcher` (atau `/menu`) | Launcher terbuka, game tertutup | Log |
| B1 | Editor: aktifkan "Mode 0.3.DL" | Tersimpan setelah tutup app | Screenshot |
| B2 | Sambung DL | Log handshake DL; ringkasan ModelRequest | `0.3.DL ModelRequest summary` |
| B3 | Objek custom | Placeholder; tidak crash | Screenshot |
| B4 | Skin custom | Fallback baseid | Screenshot |

### C. Importer data

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| C1 | Data belum ada | Layar importer muncul | `DataImport: Startup` |
| C2 | Pilih OBB main+patch | Progres → "Import selesai" | Screenshot |
| C3 | Batalkan di tengah, ulang | Lanjut dari jurnal | Log |
| C4 | Data lama tanpa marker | Marker dibuat | `Existing data accepted` |
| C5 | "Impor ulang" di Pengaturan | Importer terbuka | Screenshot |
| C6 | OBB tak bisa diakses | Pesan jelas; log exception | Log |

### D. UI server

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| D1 | Tambah `192.168.1.5:7777` | Tersimpan | Screenshot |
| D2 | Tanpa port | Tersimpan `:7777` | Screenshot |
| D3 | Input salah | Error inline | Screenshot |
| D4 | Duplikat | "Server ini sudah ada" | Screenshot |
| D5 | Edit alamat | Tersimpan, ping reset | Screenshot |
| D6 | Hostname | Nama dari hostname | Screenshot |
| D7 | Install atas versi lama | Daftar tidak hilang | Screenshot |
| D8 | Server mati | "Tidak merespons" | Screenshot |
| D9 | 3+ server | Ping ≤3 dtk | Video |
| D10 | Scroll/rotasi/background | Tidak crash | Log |

### E. Scoreboard (N1)

| # | Aksi | Diharapkan |
|---|---|---|
| E1 | Buka TAB | Panel animasi 200ms, latar redup |
| E2 | Tap baris A | Highlight |
| E3 | Tap baris A lagi | Dialog pemain, panel tutup |
| E4 | Scroll | Tidak ada terpilih |
| E5 | Tap header | Urutan berubah, panah |
| E6 | Tutup-buka | Pilihan reset |

### F. Overlay per server (N2, mode DL)

| # | Aksi | Diharapkan |
|---|---|---|
| F1 | Server tanpa overlay | Tanpa penundaan |
| F2 | File di folder overlay | File server dipakai |
| F3 | Ekstensi tak diizinkan | Diabaikan + peringatan |

### G. Downloader DL (N3)

| # | Aksi | Diharapkan |
|---|---|---|
| G1 | Cache CRC cocok | Pakai ulang |
| G2 | Putus jaringan | Retry 3x, gagal tanpa crash |
| G3 | File >64 MB | Ditolak |

### H. M2 (server open.mp lokal)

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| H1 | Sambung DL dengan model | Log handshake + daftar | Log |
| H2 | Unduhan berjalan | File di `files/SAMP/cache/<host>_<port>/` crc-hex | `adb shell ls` |
| H3 | Selesai/lewati | RPC 184 sekali | `0.3.DL FinishDownload` |
| H4 | Hapus cache server/semua | Folder hilang | Screenshot |

### I. N5/N6/J8 (perangkat)

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| I1 | `/ss` | PNG valid di `files/SAMP/screens/` | `adb shell ls` |
| I2 | `/screenshot` lagi | Nomor increment | `adb shell ls` |
| I3 | HUD geser/pinch/tap-2x | Tersimpan setelah restart | Video + INI |
| I4 | Restore defaults | Reset, INI terhapus | Screenshot |
| I5 | Hip 0.5 scope 2.0 | Aim berubah, tersimpan | Video |
| I6 | Gyro on, gerak | Kamera halus; off → sensor mati | Video |
| I7 | `/youtube` | CEF terbuka; `/yt` musik | Screenshot/log |
| I8 | `/cefurl`+`/cefhide` | Overlay buka/hide; URL tak tercetak mentah | Screenshot+log |
| I9 | HUD `focused=false`+popup `focused=true` beda `browser_id` | HUD lolos sentuh; popup tangkap; DESTROY popup tak matikan HUD | Video/log |
| I10 | Navigasi `file://`/`content://` | Diblokir | logcat |

### Urutan uji final

1. A0 start app: tidak ada `FATAL`/`JNI DETECTED`.
2. Server 0.3.7: masuk, scoreboard, chat, ping.
3. Daftar server & editor: tambah/duplikat/edit/hapus cache DL.
4. Scoreboard: tap pilih/kirim, sort, reduce motion.
5. Importer: marker/validasi, impor ulang.
6. Server DL: handshake, daftar model, status.
7. `/launcher`: buka, game tutup.
8. Screenshot: `/screenshot`,`/ss`.
9. HUD: drag/pinch/tap-2x, save/reload INI, restore.
10. Sensitivitas/gyro.
11. CEF: `/youtube`, `/cefurl`, `/cefhide`, blokir skema, multi `browser_id`.

### Yang harus dilaporkan

- Baris log `DataImport`, `0.3.DL`, `ServersUI`, `CEFBrowser`.
- Stack trace `FATAL EXCEPTION`.
- Model HP, versi Android, mode GPU (DXT/ETC/PVR).
