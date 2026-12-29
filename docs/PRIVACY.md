# Kebijakan Privasi

> ExSAMP — diperbarui 27 Des 2026

## Data yang dikumpulkan

### Default (tanpa persetujuan tambahan)

ExSAMP **tidak** mengirim data pribadi ke server secara default. Yang disimpan
lokal di perangkat:

- File log (`logcat/exerenrz_SAMPMOBILE.log`) dengan rotasi otomatis
  (maks 10 file / 20 MB total).
- Preferensi pengaturan (nickname, hasil deteksi protokol server, daftar server
  favorit) di SharedPreferences.
- Cache model custom 0.3.DL per-server di `SAMP/cache/`.
- Cache resource browser CEF dari server ber-plugin omp-cef di
  `files/SAMP/cef_cache/<host>_<gamePort>/` (hanya file resource yang dikirim server;
  diverifikasi SHA-256 sebelum dipakai).

### Koneksi jaringan

- Koneksi utama game ke server SA-MP (RakNet/UDP) pada alamat dan port server
  yang dipilih pengguna.
- Untuk server ber-plugin omp-cef, klien membuka koneksi UDP tambahan ke
  alamat server yang sama pada port `gamePort + 2` (port CEF plugin omp-cef)
  untuk handshake terenkripsi dan unduhan resource CEF. Klien tidak menghubungi
  host lain untuk fitur ini dan berhenti mencoba bila server tidak merespons
  sebagai server omp-cef.
- UI browser CEF hanya memuat halaman `http`/`https` atau resource dari server
  tersebut; akses `file://`/`content://` diblokir.

### Crash report (opt-in, default MATI)

Bila pengguna menyalakan **"Kirim laporan crash"** di Pengaturan, Firebase
Crashlytics diinisialisasi dan mengirim:
- Stack trace crash.
- User ID yang diatur dari nickname (tidak otomatis dari akun).

Crash report **tidak** dikirim sebelum persetujuan.

### Discord Rich Presence (opt-in, default MATI)

Bila pengguna menyalakan **"Discord Rich Presence"** dan menyetujui dialog,
ExSAMP mengirim ke Discord:
- Nama server (sanitized).
- Status bermain / menghubungkan / di launcher.
- Versi SA-MP dan waktu mulai sesi.
- Jumlah pemain dan kapasitas server (party).
- Label dan URL tombol Discord/GitHub.
- Application ID yang diisi pengguna (bila diisi manual).

Bila pengguna memilih **Hubungkan Discord** (opsional), launcher memanggil
server bot ExSAMP dengan kunci klien untuk membuat kode tautan; akun Discord
ditautkan lewat perintah `/link <kode>`. Session token tautan disimpan lokal.
Token bot Discord tidak pernah dikirim ke APK.

**Tidak** dikirim: nickname, IP, port, password, log, data perangkat.

## Izin yang dipakai

| Izin | Tujuan |
|---|---|
| INTERNET | Koneksi server SA-MP, update, download data |
| ACCESS_NETWORK_STATE | Cek koneksi |
| ACCESS_WIFI_STATE | Cek jaringan |
| WAKE_LOCK | Layar tetap aktif saat main |
| VIBRATE | Feedback |
| RECORD_AUDIO | Voice chat (bila diaktifkan) |
| WRITE/READ_EXTERNAL_STORAGE | Akses data game (maxSdk 32) |
| FOREGROUND_SERVICE | UpdateService |
| POST_NOTIFICATIONS | Notifikasi (Android 13+) |
| CHECK_LICENSE | Verifikasi Google Play |

Izin `BLUETOOTH` dan `ACCESS_ALL_DOWNLOADS` telah dihapus (tidak dipakai).

## Backup

`android:allowBackup="false"` — data aplikasi tidak di-backup ke cloud Google.

## Hapus data

Pengguna dapat menghapus semua data aplikasi (log, cache model DL, cache
resource CEF, preferensi, daftar server) melalui **Pengaturan → Hapus Data
Saya**. Data game tidak dihapus.

## Kontak

Untuk pertanyaan privasi, hubungi melalui Discord/GitHub yang tertera di
aplikasi.
