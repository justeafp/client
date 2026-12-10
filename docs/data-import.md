# Impor Data GTA: SA Milik Pemain (M0/awal)

Dokumen ini menjelaskan dari mana data game berasal, ke mana diekstrak, dan mana
yang **sudah terbukti** vs **BELUM** diuji.

## 1. Lokasi data yang dibaca native

**TERVERIFIKASI** dari kode:
- `SAMP.java:195` menetapkan `gameDir = getExternalFilesDir(null) + "/"`.
- `Client::initialize(gameDir, ...)` (`Client.cpp`) menyimpan `game_dir`, lalu `Settings::initialize()`
  membaca `<gameDir>/SAMP/settings.json` (`Settings.cpp:46-49`).

Jadi data game dibaca dari **`/sdcard/Android/data/<package>/files/`** dengan struktur:

```
files/
  data/        (gta.dat, dll)
  models/
  anim/
  texdb/       (gta3/..., gta_int/..., mobile/..., player/..., txd/..., menu/..., samp/...)
  audio/       (opsional)
  SAMP/
```

## 2. Sumber data (hanya milik pemain)

1. **GTA: SA resmi terpasang** (`com.rockstargames.gtasa`): dibaca APK dan split-nya dari `sourceDir`.
2. **File OBB** `main.*` dan `patch.*` milik pemain: dipilih lewat pemilih file sistem
   (`ACTION_OPEN_DOCUMENT`) bila tidak bisa diakses langsung.

Tidak ada URL unduhan yang ditambahkan, dan data game tidak disertakan di repo.

## 3. Cara importer bekerja

- Pembaca ZIP akses-acak (`RandomAccessZip`): central directory dibaca lewat `FileChannel`
  (`ParcelFileDescriptor` untuk `content://`), sehingga entri **STORED dengan data descriptor**
  tetap benar. `ZipInputStream` tidak dipakai karena bisa gagal pada kasus itu.
- Anti zip-slip: canonical path wajib di dalam folder target (`resolveSafe`).
- Urutan: arsip main dulu, lalu patch menimpa entri yang sama.
- Resume: jurnal `files/import_journal.txt` menyimpan `path|crc|ok`; file yang sudah selesai
  dengan CRC sama dilewati. Pass patch selalu menulis ulang.
- Ruang kosong dicek dengan margin **1,2x** sebelum mulai.
- Penanda `.gta_data_complete` ditulis setelah selesai. `isDataReady()` juga memeriksa
  `data/gta.dat`, `models/`, dan `texdb/`. Data setengah jadi tidak dianggap siap.

## 4. Mode

| Mode | Isi | Status |
|---|---|---|
| Penuh (default) | semua entri main + patch | **BELUM terbukti** di HP |
| Hemat (eksperimental) | tanpa `audio/`, tanpa cutscene, hanya tekstur GPU perangkat | **BELUM terbukti** di HP |

## 5. Akses OBB per versi Android

Semua entri di bawah **BELUM DIUJI** sampai ada hasil nyata dari perangkat.

| Android | Dugaan pembatasan `Android/obb` | Status | Tanggal uji | Perangkat |
|---|---|---|---|---|
| 11 | Dibatasi untuk app lain (`MANAGE_EXTERNAL_STORAGE` dibutuhkan) | **BELUM DIUJI** | - | - |
| 12 | Dibatasi seperti 11 | **BELUM DIUJI** | - | - |
| 13 | Dibatasi; READ_MEDIA tidak mencakup obb | **BELUM DIUJI** | - | - |
| 14 | Dibatasi | **BELUM DIUJI** | - | - |

Fallback yang disediakan: salin OBB ke `Downloads`, lalu pilih lewat `ACTION_OPEN_DOCUMENT`.
Apakah picker menampilkan folder `Android/obb` pada tiap versi **BELUM diuji**.

Kegagalan akses dicatat dengan tag log `DataImport` (SecurityException, FileNotFoundException,
atau IOException lain) agar penyebabnya terbaca dari logcat.

## 5b. Data existing tanpa marker

Jika `.gta_data_complete` belum ada tetapi `data/gta.dat`, `models/`, dan `texdb/` ada dengan
total ukuran >= **700 MB** (ambang `EXISTING_DATA_MIN_BYTES`), splash menulis marker lalu masuk
game tanpa memaksa impor ulang. Bila di bawah ambang, layar importer ditampilkan.
Tombol **"Impor ulang data dari GTA SA / OBB"** di Pengaturan memaksa impor.

## 6. Langkah uji di HP

1. Pastikan GTA SA asli terpasang atau OBB tersedia.
2. Buka app → layar importer muncul bila data belum siap.
3. Pilih OBB main → pilih patch → tunggu sampai "Import selesai".
4. Cek `files/data/gta.dat`, `files/models/`, `files/texdb/`, dan `.gta_data_complete` ada.
5. Batalkan di tengah → jalankan ulang → harus melanjutkan, bukan mulai dari nol.
6. Setelah selesai → masuk game tanpa layar importer.