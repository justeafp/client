# QA Matrix & Test Checklist (uji di HP)

Gabungan: `QA-MATRIX.md`, `TEST-CHECKLIST.md`.

Status konservatif: "TERVERIFIKASI KOMPILASI" = lolos build/test, belum diuji perangkat. Isi kolom bukti saat uji nyata.

> **Status perangkat:** `adb devices` kosong → semua item perangkat **MENUNGGU PERANGKAT**. Status fitur hanya TERKOMPILASI + UNIT TEST (86 test).

> **Protokol CEF:** dua jalur — **CEF kustom ExSAMP (0xFA over RakNet)** untuk D1-D6 dan **omp-cef lintas platform (UDP+KCP+libsodium + `.pak` OCEF2)** untuk D7-D12. Detail: `docs/DEVELOPMENT.md` bagian CEF.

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
| D7 | omp-cef non-CEF | Connect ke server tanpa plugin omp-cef | Setelah ±5×2 dtk berhenti senyap; game jalan normal; log `[EXSAMP-CEF] handshake state=non_cef` | MENUNGGU PERANGKAT |
| D8 | omp-cef handshake | Connect ke server plugin omp-cef | JoinResponse diterima; log `[EXSAMP-CEF] family=omp-cef host=... game_port=... cef_port=game_port+2` dan `handshake state=connected` | MENUNGGU PERANGKAT |
| D9 | omp-cef resource | Server kirim manifest + `.pak` | File terverifikasi SHA-256, cache di `files/SAMP/cef_cache/<host>_<gamePort>/` | MENUNGGU PERANGKAT |
| D10 | omp-cef browser | `CreateBrowser http://cef/<resource>/index.html` | Halaman VFS tampil; `cef.emit` sampai server sebagai `ClientEmitEvent` | MENUNGGU PERANGKAT |
| D11 | omp-cef hardening | Path `../`, karakter ilegal, ekstensi non-`.pak` di manifest/URL | Ditolak, tidak ada file di luar folder cache | MENUNGGU PERANGKAT |
| D12 | CEF owner | Browser `OMPCEF` vs `FA`/`LOCAL` | `DestroyBrowser` satu owner tidak mematikan owner lain; result `BrowserCreateResult` diterima | MENUNGGU PERANGKAT |
| E1 | Screenshot | `/ss`/`/screenshot` | PNG valid di `SAMP/screens/` | MENUNGGU PERANGKAT |
| E2 | Kamera | Sensitivitas hip/scope + gyro | Tersimpan, aim berubah | MENUNGGU PERANGKAT |
| E3 | HUD kustom | Geser/pinch/tap-2x | Tersimpan `custom_buttons.ini` | MENUNGGU PERANGKAT |
| E4 | DL M2 | Server 0.3.DL kirim model | Unduh, overlay, RPC 184 | MENUNGGU PERANGKAT |
| E5 | DL M3/M5 | Muat model/skin custom | Slot internal 15000..18630, IMG `dl_<hash8>.img`, `AddImageToList`, `LoadCdDirectory`, verifikasi `ms_aInfoForModel` | TERKOMPILASI + UNIT TEST |
| F1 | CI | GitHub Actions | Audit, test, build, artefak | cek tab Actions |
| F2 | Release | APK bertanda tangan | Crash-free | MENUNGGU PERANGKAT |
| G0 | Auto-detect | Tambah server 0.3.7 vs open.mp DL | Tanpa spinner versi; rules dibaca; handshake 0xFD9/0xFDE sesuai hasil | MENUNGGU PERANGKAT |
| G1 | Startup | Buka game, peds spawn, DEFF | Tidak crash sebelum `gst` siap | MENUNGGU PERANGKAT |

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
adb logcat -s exerenrz_SAMPMOBILE CEFBrowser SAMPCEF OMPCEF OmpCefResource | Select-String -Pattern '\[EXSAMP-CEF\]'
```

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern '\[EXSAMP-03DL\]|0\.3\.DL|DataImport|ServersUI|ProtocolSession|\[EXSAMP-CEF\]'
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
| B1 | Tambah server DL (tanpa pilihan versi) | Rules dibaca; status DL terdeteksi otomatis | Screenshot |
| B2 | Sambung DL | Handshake `0xFDE`; ringkasan ModelRequest | `SA-MP version: 0.3.DL-R1`, `0.3.DL ModelRequest summary` |
| B3 | Objek custom | Model/skin dari IMG `dl_<hash8>.img` tampil (slot internal) | Screenshot + `LoadCdDirectory` di log |
| B4 | Skin custom | Slot internal dipakai; tidak fallback baseId | Screenshot |
| B5 | Cache `.sig` sama | Reconnect tidak re-pack IMG | Log |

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

### J. Auto-detect protokol server (Fase 2)

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| J1 | Tambah server 0.3.7 | Rules `artwork` tidak ada/`no`; `protocol_dl=false`; handshake `0xFD9` | Pref `samp_server:protocol_dl` |
| J2 | Tambah server open.mp DL | Rules `artwork=yes`/`allowed_clients` DL; `protocol_dl=true`; handshake `0xFDE` | Pref + log |
| J3 | Server rules kosong/tak terbaca | Diperlakukan 0.3.7, tidak crash | Log |
| J4 | Editor server | Tidak ada Spinner versi; entry lama tetap tampil | Screenshot |
| J5 | Reconnect setelah ganti server | `ProtocolSession` memakai hasil terbaru | Log |

### K. CEF lintas platform omp-cef (Fase 4)

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| K1 | Connect ke server tanpa plugin omp-cef | Tanpa crash; setelah ±10 dtk berhenti mencoba (log `[EXSAMP-CEF] handshake state=non_cef`) | `adb logcat` tag OMPCEF |
| K2 | Connect ke server omp-cef | Handshake selesai (`family=omp-cef`, `cef_port=game_port+2`, `handshake state=connected`); sesi aktif dengan manifest | Log `[EXSAMP-CEF]` |
| K3 | Server kirim file `.pak` | Unduhan lengkap, SHA-256 cocok, cache di `files/SAMP/cef_cache/<host>_<gamePort>/` | `adb shell ls` |
| K4 | `CreateBrowser http://cef/<resource>/...` | Overlay tampil; aset dari VFS; MIME benar | Screenshot |
| K5 | JS `window.cef.emit` | Server terima `ClientEmitEvent` dengan argumen benar | Log server |
| K6 | `EmitBrowserEvent` server | `window.__cefDispatch` terpanggil di browser `omp.<id>` | Screenshot/log |
| K7 | Manifest/URL traversal `../`, reserved DOS, non-`.pak` | Ditolak; tidak ada file keluar cache | Log |
| K8 | Cache sudah ada & SHA-256 cocok | Tidak unduh ulang; langsung pakai | Log |
| K9 | `DestroyBrowser` owner `OMPCEF` | Hanya browser OMPCEF hilang; browser `FA`/`LOCAL` tetap | Video |
| K10 | Putus koneksi/server keluar | Sesi berakhir; browser OMPCEF dihancurkan; tidak crash | Log |

### L. Regresi insiden INC-EXSAMP-20261227-01

| # | Aksi | Diharapkan | Laporkan |
|---|---|---|---|
| L1 | Server omp-cef (port game G) | Klien handshake ke `G+2`; log `[EXSAMP-CEF] family=omp-cef host=... game_port=G cef_port=G+2` lalu `handshake state=connected`; overlay tampil | Log `[EXSAMP-CEF]`, screenshot |
| L2 | Server 0.3.DL: spawn, skin custom, actor | Tidak ada `malformed / trailing bits`; log `[EXSAMP-03DL] rpc=SetPlayerSkin ... result=ok` dengan `resolved_skin`; torso/lengan terlihat | Log `[EXSAMP-03DL]`, screenshot |
| L3 | `SetObjectMaterial` model `-1` (objek biasa & DL) | Tidak ada `Invalid model ID: 65535`; warna material berubah, tekstur tetap; warna `0` mempertahankan warna lama | Log, screenshot |
| L4 | Editor kontrol (on-foot): DEF, MIC, G, toggle | Lingkaran penuh tanpa wedge; label `MIC`/`ON`/`OFF` terbaca; gaya ikon/outline putih seperti tombol stock; fire kiri/kanan tetap stock | Screenshot 2 resolusi |

### Urutan uji final

1. A0 start app: tidak ada `FATAL`/`JNI DETECTED`.
2. Server 0.3.7: masuk, scoreboard, chat, ping.
3. Auto-detect: J1–J5 (server 0.3.7 dan open.mp DL).
4. Daftar server & editor: tambah/duplikat/edit/hapus cache DL.
5. Scoreboard: tap pilih/kirim, sort, reduce motion.
6. Importer: marker/validasi, impor ulang.
7. Server DL: handshake, daftar model, `LoadCdDirectory`, model/skin custom.
8. `/launcher`: buka, game tutup.
9. Screenshot: `/screenshot`,`/ss`.
10. HUD: drag/pinch/tap-2x, save/reload INI, restore.
11. Sensitivitas/gyro.
12. CEF 0xFA: `/youtube`, `/cefurl`, `/cefhide`, blokir skema, multi `browser_id`, owner.
13. CEF omp-cef: K1–K10.

### Yang harus dilaporkan

- Baris log `DataImport`, `[EXSAMP-03DL]`, `0.3.DL`, `[EXSAMP-CEF]`, `ServersUI`, `CEFBrowser`, `OMPCEF`, `ProtocolSession`.
- Stack trace `FATAL EXCEPTION`.
- Model HP, versi Android, mode GPU (DXT/ETC/PVR).
