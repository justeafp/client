# Audit Kompatibilitas Android 14/15 (targetSdk 35)

> Backlog v3 Sprint 2.4

## Ringkasan

Audit statis komponen manifest, izin, dan native build untuk targetSdk 35.

## `exported` atribut

| Komponen | `exported` | Catatan |
|---|---|---|
| `SplashActivity` | `true` (wajib, launcher intent-filter) | OK |
| `MainActivity` | `false` (ditambah eksplisit) | Dibuka internal |
| `UpdateActivity` | `false` (ditambah eksplisit) | Dibuka internal |
| `ServerManagerActivity` | `false` (ditambah eksplisit) | Dibuka internal |
| `SAMP` | `false` (diubah dari `true`) | Dibuka internal via Intent extra_check |
| `UpdateService` | `false` (sudah) | OK |
| `FileProvider` | `false` (sudah) | OK |

## Izin yang dihapus

| Izin | Alasan |
|---|---|
| `android.permission.ACCESS_ALL_DOWNLOADS` | Tidak dipakai di kode Java |
| `android.permission.BLUETOOTH` | Tidak dipakai; `uses-feature bluetooth` juga dihapus |

## Izin yang dipertahankan

| Izin | Alasan |
|---|---|
| `com.google.android.gms.permission.AD_ID` | AppLovin SDK (placeholder) deklarasinya di manifest merger; hapus bila iklan dinonaktifkan permanen |
| `RECORD_AUDIO` | Dipakai di `SplashActivity.java:48` (voice chat) |
| `WRITE/READ_EXTERNAL_STORAGE` (maxSdk 32) | Kompatibilitas lama |
| `FOREGROUND_SERVICE` | `UpdateService` (bukan foreground, tapi izin aman) |

## PendingIntent & BroadcastReceiver

- **Tidak ada** penggunaan `PendingIntent` di kode proyek.
- **Tidak ada** `registerReceiver` dinamis di kode proyek.
- Tidak ada `RECEIVER_NOT_EXPORTED` yang perlu ditambahkan.

## Foreground service type

`UpdateService` tidak memanggil `startForeground()`, sehingga tidak perlu
`foregroundServiceType`. Bila kelak menjadi foreground download, tambahkan
`foregroundServiceType="dataSync"` dan `FOREGROUND_SERVICE_DATA_SYNC` (API 34+).

## Edge-to-edge / WindowInsets

- `MainActivity` memakai `Utils.setFullscreen()` yang menyembunyikan system UI.
- Tidak ada `WindowInsets` API yang dipakai secara eksplisit; UI game memakai
  OpenGL fullscreen. Tidak ada regresi edge-to-edge yang terdeteksi statis.

## 16 KB page size

 Ditambahkan di `app/src/main/cpp/exerenrz_SAMPMOBILE/CMakeLists.txt`:

```cmake
target_link_options(${PROJECT_NAME} PRIVATE
        "-Wl,-z,max-page-size=16384")
```

Ini memastikan `.so` proyek compatible dengan Android 15 perangkat yang memakai
16 KB page size. `libGTASA.so` (pihak ketiga) tidak bisa di-flag ulang tanpa
rebuild source; verifikasi di perangkat tetap perlu (Sprint 1).

## `allowBackup`

Diubah ke `false` untuk mencegah data sensitif (settings, log, cache server)
ter-backup ke cloud perangkat.

## Lint

`./gradlew :app:lintDebug` belum selesai dalam batas waktu shell (2 menit).
Rekomendasi: jalankan manual di lokal atau via CI dengan timeout lebih besar.
Prioritas: perbaiki severity **Error** dan **Fatal** bila ada.

## Status

| Item | Status |
|---|---|
| `exported` eksplisit | Selesai |
| Hapus izin tak terpakai | Selesai |
| 16 KB page size flag | Selesai |
| `allowBackup=false` | Selesai |
| Lint severity tinggi | Manual (timeout) |
| Uji perangkat (16KB, Android 14/15) | MENUNGGU PERANGKAT |
