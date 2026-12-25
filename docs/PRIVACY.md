# Kebijakan Privasi

> ExSAMP — diperbarui 25 Des 2026

## Data yang dikumpulkan

### Default (tanpa persetujuan tambahan)

ExSAMP **tidak** mengirim data pribadi ke server secara default. Yang disimpan
lokal di perangkat:

- File log (`logcat/exerenrz_SAMPMOBILE.log`) dengan rotasi otomatis
  (maks 10 file / 20 MB total).
- Preferensi pengaturan (nickname, versi klien, daftar server favorit) di
  SharedPreferences.
- Cache model custom 0.3.DL per-server di `SAMP/cache/`.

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
- Status bermain / di launcher.
- Versi SA-MP.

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

Pengguna dapat menghapus semua data aplikasi (log, cache, preferensi, daftar
server) melalui **Pengaturan → Hapus Data Saya**. Data game tidak dihapus.

## Kontak

Untuk pertanyaan privasi, hubungi melalui Discord/GitHub yang tertera di
aplikasi.
