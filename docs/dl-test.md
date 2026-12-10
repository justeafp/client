# SA-MP 0.3.DL — Rencana Pengujian (M0)

Dokumen ini adalah **rencana uji**, bukan hasil uji. Tidak ada satu pun skenario di
bawah yang sudah dijalankan. Semua fakta konfigurasi bersumber dari
`ref/open.mp` (file + baris dicantumkan).

Tujuan: menyiapkan lingkungan uji lokal yang bisa membuktikan apakah implementasi
DL di client (M1–M6) benar, tanpa server publik dan tanpa data palsu.

---

## 1. Prasyarat

| Kebutuhan | Keterangan |
|-----------|-----------|
| Server open.mp | build dari `ref/open.mp` (submodule sudah diinisialisasi) |
| Client pembanding | SA-MP 0.3.DL PC (resmi) — untuk melihat perilaku acuan |
| Client uji | ExSAMP Android (APK debug dari repo ini) |
| Jaringan | server + PC + HP di LAN yang sama |

**Catatan:** versi server yang dipakai harus menuliskan hash commit-nya di laporan
hasil uji, karena perilaku `artwork` bisa berubah antar versi.

---

## 2. Konfigurasi server uji

### 2.1 `config.json` (bagian artwork)

Nama opsi **TERVERIFIKASI** dari `Server/Components/CustomModels/models.cpp:444-450`
dan nilai default dari `models.cpp:326-333`:

```json
{
  "artwork": {
    "enable": true,
    "models_path": "models",
    "port": 7777,
    "web_server_bind": "",
    "cdn": "",
    "show_crc_logs": true
  },
  "network": {
    "http_threads": 50,
    "allow_037_clients": true
  }
}
```

- `artwork.enable` default `true` (`models.cpp:326`), tapi **set eksplisit** agar
  tidak bergantung default.
- `artwork.port` default `7777` (`models.cpp:327`) — **jangan** sama dengan port
  game server bila memakai satu IP tanpa NAT.
- `artwork.show_crc_logs = true` sangat membantu: server mencetak CRC tiap file
  sehingga bisa dibandingkan dengan CRC yang dihitung client.
- `artwork.cdn` dikosongkan → server memakai web server internalnya sendiri
  (`models.cpp:623-626`).
- `network.allow_037_clients: true` supaya client 0.3.7 biasa tetap bisa masuk
  (dipakai di skenario S5).

### 2.2 Struktur folder

```
server/
  omp-server.exe
  config.json
  models/
    artwork.dff        <- 1 file DFF
    artwork.txd        <- 1 file TXD
    artconfig.txt      <- opsional (models.cpp:543-568)
  gamemodes/
    dltest.amx
```

File `.dff`/`.txd` harus berukuran kecil (mis. satu objek sederhana) agar unduhan
cepat dan mudah dibandingkan byte-per-byte.

### 2.3 Skrip gamemode uji

```pawn
#include <open.mp>

new gModelObject;

public OnGameModeInit()
{
    // 1 objek custom: baseid 1337 (garbage), newid -1000 (batas MAX_CUSTOM_OBJECT_ID)
    AddSimpleModel(-1, 1337, -1000, "artwork.dff", "artwork.txd");

    // 1 skin custom: baseid 0 (CJ), newid 20001 (batas MIN_CUSTOM_SKIN_ID)
    AddCharModel(0, 20001, "artwork.dff", "artwork.txd");

    // Objek yang memakai model custom
    gModelObject = CreateObject(-1000, 0.0, 0.0, 5.0, 0.0, 0.0, 0.0);
    return 1;
}

public OnPlayerSpawn(playerid)
{
    SetPlayerSkin(playerid, 20001);
    return 1;
}
```

**Dasar pemilihan ID** (**TERVERIFIKASI**, `ref/open.mp/SDK/include/values.hpp:63-66`):

| Model | baseid | newid | Alasan |
|-------|--------|-------|--------|
| Objek | `1337` | `-1000` | `MAX_CUSTOM_OBJECT_ID = -1000` — batas atas rentang objek |
| Skin | `0` | `20001` | `MIN_CUSTOM_SKIN_ID = 20001` — batas bawah rentang skin |

Menguji tepat di batas membuat kesalahan off-by-one langsung terlihat.

---

## 3. Skenario uji

Setiap skenario mencatat: **hasil PC**, **hasil Android**, dan **kesimpulan**
(SAMA / BEDA / GAGAL). Tanpa perbandingan PC, hasil Android tidak bisa dinilai.

### S1 — PC vs Android berdampingan

1. Jalankan server, sambungkan client PC 0.3.DL dan ExSAMP Android **bersamaan**.
2. Keduanya spawn; objek `-1000` dan skin `20001` harus tampil.
3. Bandingkan: bentuk objek, tekstur, posisi, dan skin pemain lain.

**Diharapkan:** keduanya identik. **Yang dibuktikan:** jalur unduh + pemasangan
model tidak bergantung pada satu klien saja, dan tidak ada tabrakan cache.

### S2 — Hapus cache

1. Setelah S1 berhasil, tutup aplikasi.
2. Hapus folder cache model di perangkat (lokasi ditentukan di M2, mis.
   `<externalFilesDir>/models/<ip>_<port>/`).
3. Buka lagi dan sambung ke server yang sama.

**Diharapkan:** client mengunduh ulang lalu menampilkan model dengan benar.
**Yang dibuktikan:** tidak ada ketergantungan pada state sisa; CRC dihitung ulang.

### S3 — Putus koneksi saat unduh

1. Hapus cache, mulai sambung, lalu **matikan Wi-Fi/data** saat progres unduh
   berada di tengah (mis. 30–70%).
2. Nyalakan jaringan lagi, sambung ulang.

**Diharapkan:** tidak crash, tidak ada file parsial yang dipakai; unduhan diulang
dan akhirnya berhasil. **Yang dibuktikan:** penanganan file parsial + retry.

### S4 — CRC salah

1. Setelah cache terisi, **ubah 1 byte** pada file `.dff` di cache perangkat
   (atau ganti dengan file lain berukuran sama).
2. Sambung ulang ke server.

**Diharapkan:** client mendeteksi CRC tidak cocok, menghapus file rusak, mengunduh
ulang, lalu menampilkan model benar. **Yang dibuktikan:** verifikasi CRC benar-benar
dijalankan, bukan hanya dicatat.

### S5 — Server 0.3.7 biasa

1. Jalankan server **tanpa** artwork (`artwork.enable: false`), atau server SA-MP
   0.3.7 asli.
2. Sambung dengan ExSAMP Android.

**Diharapkan:** masuk normal, tidak ada permintaan model, objek custom tidak ada
(tidak crash). **Yang dibuktikan:** fallback ke perilaku 0.3.7 dan handshake versi
tidak merusak server lama.

### S6 — 100+ model

1. Tambahkan 100+ `AddSimpleModel` (ID `-1000` s/d `-1100`) dan 20+ `AddCharModel`.
2. Sambung dari cache kosong.

**Diharapkan:** semua model terpasang, tidak ada crash/OOM, waktu unduh wajar,
`CStore` tidak meluap. **Yang dibuktikan:** batas kapasitas store
(`AtomicModelStore` 14000, `PedModelStore` 278 — `Game/Hooks.cpp:464,482`) dan
manajemen memori.

### S7 — Ganti virtual world

1. Punya 2 model dengan `newid` sama tetapi `virtualWorld` berbeda
   (`AddSimpleModel(0, ...)` dan `AddSimpleModel(5, ...)`).
2. Pindahkan pemain antara VW 0 dan VW 5, buat objek di masing-masing VW.

**Diharapkan:** model yang tampil mengikuti VW aktif; tidak tertukar.
**Yang dibuktikan:** field `virtualWorld` pada `ModelRequest` benar-benar dihormati
(bukan hanya disimpan).

---

## 4. Format laporan hasil uji

Untuk setiap skenario, isi tabel berikut di laporan terpisah (bukan di dokumen ini):

| Skenario | Hasil PC | Hasil Android | Kesimpulan | Catatan / log |
|----------|----------|---------------|------------|----------------|
| S1 | | | | |
| S2 | | | | |
| S3 | | | | |
| S4 | | | | |
| S5 | | | | |
| S6 | | | | |
| S7 | | | | |

Sertakan juga: commit hash server, versi APK, model HP + GPU, dan potongan log
`artwork` dari server (dengan `show_crc_logs: true`).

---

## 5. Yang belum bisa diuji sebelum M1–M6 selesai

- Skenario di atas bergantung pada implementasi client. Pada M0 **belum ada kode
  client** yang mengirim `iVersion = 4062`, meminta `RequestDFF`/`RequestTXD`,
  atau memasang model ke `CModelInfo`.
- Karena itu dokumen ini adalah **rencana**, dan seluruh tabel hasil uji masih kosong.
