# FAQ (Frequently Asked Questions) — ExSAMP

> Sumber: `assets/faq-id.json` — ditampilkan in-app di halaman Support/FAQ.
> Diperbarui: 27 Des 2026

---

## Umum

### Apakah ExSAMP gratis?
Ya, ExSAMP gratis. Anda hanya perlu data game GTA: San Andreas yang sah.

### Apakah ExSAMP terafiliasi dengan Rockstar atau SA-MP?
Tidak. ExSAMP adalah klien tidak resmi dan tidak berafiliasi dengan Rockstar Games, Take-Two Interactive, atau SA-MP.

---

## Install

### Mengapa game crash saat dibuka?
Pastikan data game (GTA: San Andreas) terpasang lengkap dan sah. Periksa ruang penyimpanan minimal 2 GB. Jika masalah berlanjut, aktifkan crash report di Pengaturan dan hubungi Discord.

### Bagaimana cara menambah server?
Buka tab Servers, ketuk ikon + di pojok kanan atas. Cukup masukkan nama dan alamat (IP:port). Versi klien (0.3.7 atau 0.3.DL) dideteksi otomatis dari aturan server saat terhubung.

---

## Server

### Apa beda R5, R4, dan DL?
- **0.3.7 (R5/R4)** = protokol standar, paling umum
- **0.3.DL** = 0.3.DL-R1 (download model custom)

Anda tidak perlu memilih versi secara manual: ExSAMP membaca aturan server (`artwork`/`allowed_clients`) untuk menentukan apakah server memakai mode DL. Server tanpa aturan tersebut dianggap 0.3.7.

### Mengapa ping tinggi?
Ping bergantung jarak server dan koneksi internet Anda. Gunakan tab Indonesia untuk server terdekat. Hindari WiFi publik.

---

## Privasi

### Apakah ExSAMP mengirim data tanpa izin?
Tidak. Crash report dan Discord Rich Presence default **MATI**. Log disimpan lokal di perangkat dengan rotasi otomatis (maks 10 file / 20 MB).

### Bagaimana menghapus semua data ExSAMP?
Buka Pengaturan → ketuk tombol **HAPUS DATA SAYA**. Log, cache, preferensi, dan daftar server dihapus. Data game tidak dihapus.

---

## Discord

### Apa itu Discord Rich Presence?
Menampilkan status bermain ExSAMP di profil Discord Anda. Default MATI dan hanya aktif bila Anda menyalakannya di Pengaturan.

---

## Model

### Apa itu model custom (DL)?
Server 0.3.DL dapat mengirim model custom (pakaian, kendaraan, peta). ExSAMP mengunduhnya otomatis ke `SAMP/cache`, mem-pack-nya menjadi arsitektur IMG, lalu memuatnya ke engine saat akan bergabung. Versi DL terdeteksi otomatis dari aturan server.

---

## Browser (CEF)

### Apa itu browser CEF di ExSAMP?
Beberapa server menyediakan UI in-game lewat browser. ExSAMP mendukung dua jenis: CEF kustom ExSAMP (paket 0xFA) dan server ber-plugin omp-cef (unduhan resource `.pak` terenkripsi). Browser hanya dapat membuka halaman `http`/`https` atau resource dari server; akses `file://`, `content://`, dan `javascript:` diblokir, dan file resource diverifikasi SHA-256 sebelum dipakai.

### Di mana cache browser disimpan?
Resource browser dari server omp-cef disimpan di `files/SAMP/cef_cache/<host>_<port>/` di penyimpanan internal aplikasi dan ikut terhapus lewat **Pengaturan → HAPUS DATA SAYA**.
