# Test Checklist (uji di HP)

Urutan: server 0.3.7 biasa dulu, lalu open.mp mode DL, lalu importer, lalu UI.
Catat hasil: OK / GAGAL + log atau screenshot.

Perintah log (PowerShell):

```powershell
adb logcat -s exerenrz_SAMPMOBILE | Select-String -Pattern '0\.3\.DL|DataImport|ServersUI'
adb logcat -d -v threadtime | Select-String -Pattern 'FATAL EXCEPTION|AndroidRuntime: java\.'
```

## A. Server 0.3.7 biasa (mode 0.3.7)

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
| A1 | Buka app, tab Servers | Daftar tampil; "Mengukur..." berubah dalam <=3 dtk | Screenshot |
| A2 | Ketuk server | Detail kanan terisi; ping baris == ping detail | Screenshot |
| A3 | Main ke server | Masuk game normal | Log `SA-MP version: 0.3.7` |
| A4 | Password server | Dialog "Password server" muncul saat Main | Screenshot |

## B. Server open.mp mode DL

| # | Aksi | Hasil diharapkan | Laporkan |
|---|---|---|---|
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

## Yang harus dilaporkan

- Baris `DataImport`, `0.3.DL`, `ServersUI` dari logcat.
- Stack trace bila ada `FATAL EXCEPTION`.
- Model HP, versi Android, dan mode GPU (DXT/ETC/PVR) bila relevan.