# Test Checklist (uji di HP)

Urutan: server 0.3.7 biasa dulu, lalu open.mp mode DL, lalu importer, lalu UI.
Catat hasil: OK / GAGAL + log atau screenshot.

> **Status Sprint 1 (25 Des 2026): MENUNGGU PERANGKAT.** `adb devices` kosong; belum ada langkah 1-12 atau I1-I10 yang dijalankan. Jalankan ulang checklist ini setelah perangkat tersambung.

Perintah log (PowerShell):

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern '0\.3\.DL|DataImport|ServersUI'
adb logcat -d -v threadtime | Select-String -Pattern 'FATAL EXCEPTION|AndroidRuntime: java\.'
```

## A. Server 0.3.7 biasa (mode 0.3.7)

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| A0 | Buka app sampai main menu | Tidak crash (bug `openLauncher`/`SuperNotCalled` sudah diperbaiki) | Log `FATAL`/`JNI DETECTED` (harus kosong) |
| A1 | Buka app, tab Servers | Daftar tampil; "Mengukur..." berubah dalam <=3 dtk | Screenshot |
| A2 | Ketuk server | Detail kanan terisi; ping baris == ping detail | Screenshot |
| A3 | Main ke server | Masuk game normal | Log `SA-MP version: 0.3.7` |
| A4 | Password server | Dialog "Password server" muncul saat Main | Screenshot |

## B. Server open.mp mode DL

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| B0 | Di game, ketik `/launcher` (atau `/menu`) | Launcher terbuka, game tertutup rapi | Log `JNI: openLauncher` (harus kosong bila normal) |
| B1 | Editor server: aktifkan "Mode 0.3.DL", simpan | Switch tersimpan setelah app ditutup | Screenshot |
| B2 | Sambung ke server DL | Log handshake DL; ringkasan `ModelRequest` | `0.3.DL ModelRequest summary` |
| B3 | Objek custom | Muncul sebagai placeholder; tidak crash | Screenshot |
| B4 | Skin custom | Jatuh ke baseid (tidak crash) | Screenshot |

## C. Importer data

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| C1 | Data belum ada | Layar importer muncul | Log `DataImport: Startup` |
| C2 | Pilih OBB main + patch | Progres jalan, lalu "Import selesai" | Screenshot |
| C3 | Batalkan di tengah, ulang | Melanjutkan dari jurnal | Log |
| C4 | Data lama sudah ada tanpa marker | Marker dibuat; langsung ke game | Log `Existing data accepted` |
| C5 | Tombol "Impor ulang" di Pengaturan | Importer terbuka | Screenshot |
| C6 | OBB tidak bisa diakses | Pesan jelas; log `SecurityException`/`FileNotFoundException` | Log |

## D. UI

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| D1 | Tambah server `192.168.1.5:7777` | Tersimpan | Screenshot |
| D2 | Tanpa port (`192.168.1.5`) | Tersimpan sebagai `:7777` | Screenshot |
| D3 | Input salah (spasi, port 0/70000, kosong) | Error inline di kolom | Screenshot |
| D4 | Duplikat | Error "Server ini sudah ada" | Screenshot |
| D5 | Edit alamat server | Alamat baru tersimpan, riwayat ping direset | Screenshot |
| D6 | Hostname `contoh.com:7777` | Tersimpan; nama tampil dari hostname server | Screenshot |
| D7 | Install di atas versi lama | Daftar server lama tidak hilang | Screenshot |
| D8 | Server mati | Baris "Tidak merespons", nama = alamat | Screenshot |
| D9 | 3+ server | Baris berubah ke ping nyata <=3 dtk | Video/screenshot |
| D10 | Scroll cepat, rotasi, background lalu kembali | Tidak crash, posisi stabil | Log |

## E. Scoreboard (N1)

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| E1 | Buka TAB saat di server | Panel muncul dengan animasi 200 ms, latar redup | Screenshot |
| E2 | Tap baris A | Baris A ter-highlight (latar + batang kiri) | Screenshot |
| E3 | Tap baris A lagi | Dialog pemain terbuka, panel tertutup | Log |
| E4 | Scroll daftar | Tidak ada baris yang terpilih | Screenshot |
| E5 | Tap header kolom | Urutan berubah, panah di header | Screenshot |
| E6 | Tutup lalu buka lagi | Pilihan ter-reset | Screenshot |

## F. Overlay per server (N2, mode DL)

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| F1 | Hubungkan ke server tanpa folder overlay | Tidak ada penundaan tambahan (mode 0.3.7/DL tanpa data) | Log |
| F2 | Taruh file di folder overlay lalu masuk | File server dipakai | Screenshot |
| F3 | File dengan ekstensi tak diizinkan | Diabaikan, ada peringatan | `0.3.DL` log |

## G. Downloader DL (N3, sebagian)

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| G1 | Cache ada dan CRC cocok | File dipakai ulang, tidak unduh ulang | Log |
| G2 | Putus jaringan saat unduh | Retry 3x, lalu gagal tanpa crash | Log |
| G3 | File melebihi batas 64 MB | Ditolak | Log |

Catatan N3: jembatan JNI, overlay progres, dan pemicu RPC 184 otomatis sudah diimplementasikan
(kompilasi); G1-G3 siap diuji di perangkat.

## Yang harus dilaporkan

- Baris `DataImport`, `0.3.DL`, `ServersUI` dari logcat.
- Stack trace bila ada `FATAL EXCEPTION`.
- Model HP, versi Android, dan mode GPU (DXT/ETC/PVR) bila relevan.
## D. Jalur CEF (setelah perbaikan nama)

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| C0 | Setelah main, buka browser CEF melalui fitur yang memanggil cefShowBrowser | UI tidak crash; log CEF mengikuti alur pemanggilan native | Screenshot / log |

## M2 di dokumen

- `docs/dl-protocol.md`: temuan terverifikasi (183/184/185, UA, CRC, CDN) sudah tercatat; bagian jembatan/overlay ditandai belum.
- Cache: `files/SAMP/cache/<host>_<port>/<crc-hex>.dff|txd`; nama folder disanitasi `[A-Za-z0-9._-]` di Java (`CustomModelDownloader.cacheDir`).
- Uji M2 di `docs/TEST-CHECKLIST.md` bagian H (butuh server open.mp lokal).

## H. M2 (downloader) - server open.mp lokal

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| H1 | Sambung ke server DL dengan model | Log `0.3.DL` handshake + daftar model | Log |
| H2 | (setelah jembatan aktif) unduhan berjalan | File muncul di `files/SAMP/cache/<host>_<port>/` dengan nama crc-hex | `adb shell ls` |
| H3 | Selesai/lLewati | RPC 184 terkirim sekali | Log `0.3.DL FinishDownload` |
| H4 | Hapus cache server ini / semua | Folder cache hilang | Screenshot |

Catatan: H2/H3 sudah tersambung lewat jembatan JNI (kompilasi); verifikasi di HP tetap diperlukan.

## Urutan uji final

1. **A0** start app sampai menu: tidak ada `FATAL EXCEPTION` / `JNI DETECTED`.
2. **Server 0.3.7 biasa**: masuk, scoreboard, chat, ping.
3. **Daftar server & editor**: tambah `ip:port`, duplikat, edit, hapus cache DL.
4. **Scoreboard**: tap 1 pilih, tap 2 kirim, sort header, kurangi animasi.
5. **Importer data**: marker/validasi, impor ulang.
6. **Server open.mp mode DL**: log `0.3.DL` handshake, daftar model, status per model.
7. **`/launcher`**: launcher terbuka, game tertutup.
8. **Screenshot (N5)**: `/screenshot` atau `/ss` -> file di `files/SAMP/screens/sa-mp-NNN.png`, pesan chat tampil.
9. **HUD (N6)**: geser, pinch, tap dua kali untuk BlockPunch/Voice/Passenger; simpan dan muat ulang `custom_buttons.ini`; restore defaults.
10. **Sensitivitas/gyro (N6)**: ubah sensitivitas hip/scope di Pengaturan, aktifkan gyro, uji aim hip dan scope.
11. **CEF (J8)**: `/youtube` membuka `https://m.youtube.com`; jalur `cefShowBrowser` tidak crash.
12. **CEF kustom ExSAMP (D0-D1)**: protokol 0xFA over RakNet (tidak kompatibel dengan plugin `nova-cef` asli); `/cefurl https://example.com` membuka overlay fokus; `/cefhide` menyembunyikan semua overlay; sentuhan lolos saat unfocused; `file://`/`content://` diblokir; `browser_id` ganda tetap hidup bersamaan.

## I. N5/N6/J8 (perangkat)

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| I1 | Di game ketik `/ss` | Chat "-> Screenshot disimpan ke SAMP/screens"; file PNG valid di `files/SAMP/screens/` | Screenshot + `adb shell ls files/SAMP/screens` |
| I2 | Ketik `/screenshot` lagi | Nomor file increment `sa-mp-NNN.png`, tidak menimpa | `adb shell ls` |
| I3 | HUD: geser Voice/Passenger/BlockPunch, pinch, tap 2x | Posisi/skala berubah dan tersimpan setelah restart game | Video/screenshot + isi `custom_buttons.ini` |
| I4 | Restore defaults di AdjustableHUD | Semua tombol kembali ke posisi/skala default, INI terhapus | Screenshot |
| I5 | Pengaturan: sensitivitas hip 0.5 dan scope 2.0, lalu aim | Hip lebih lambat, scope lebih cepat; nilai tersimpan setelah restart app | Video + log |
| I6 | Aktifkan gyro, gerakkan HP saat aim | Kamera bergerak halus; saat gyro off sensor tidak aktif | Video |
| I7 | Di game ketik `/youtube` | Browser CEF `https://m.youtube.com` terbuka/tidak crash; `/yt` tetap musik | Screenshot/log CEF |
| I8 | Ketik `/cefurl https://example.com` lalu `/cefhide` | Overlay live terbuka fokus; `/cefhide` menyembunyikannya; URL dengan query tidak tercetak mentah di logcat | Screenshot + logcat `CEFBrowser` |
| I9 | Server mengirim HUD `focused=false` + popup `focused=true` dengan `browser_id` berbeda | HUD tetap tampil; sentuhan di area HUD lolos ke game; popup menangkap sentuhan/keyboard; `DESTROY_BROWSER` popup tidak mematikan HUD | Video/log |
| I10 | Server/klien mencoba navigasi `file://` atau `content://` | Navigasi diblokir; tidak ada akses file lokal dari browser remote | logcat |

Perintah logcat:

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern "0\.3\.DL|DataImport|JNI:"
adb logcat -d | Select-String -Pattern "FATAL EXCEPTION|JNI DETECTED"
```

Laporkan: log di atas, screenshot layar, model HP + versi Android.
