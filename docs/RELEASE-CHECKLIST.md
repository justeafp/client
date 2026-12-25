# Release Checklist

## 1. Prasyarat Lokal

- JDK 17 tersedia (`java -version`).
- Android SDK 35, Build Tools 35.0.0, NDK **25.1.8937393**, CMake 3.22.1.
- `app/google-services.json` opsional; tanpa file ini plugin google-services tidak diterapkan.
- `app/src/main/jniLibs/**` berisi library pihak ketiga yang tidak di-commit
  (mis. `libGTASA.so`); siapkan dari sumber yang sah sebelum build APK lengkap.
- Pastikan tidak ada file rahasia (`keystore.properties`, `*.jks`, `*.keystore`,
  `local.properties`, `google-services.json`) yang ikut ter-stage.

## 2. Versi dan Changelog

1. Ubah `VERSION_NAME` dan `VERSION_CODE` (atau timpa lewat
   `-PVERSION_NAME=1.2.0 -PVERSION_CODE=12`) sesuai Semantic Versioning.
2. Perbarui `CHANGELOG.md`: pindahkan bagian `Belum dirilis` ke versi/tanggal rilis.
3. Commit perubahan kode dan dokumentasi secara eksplisit; jangan gunakan `git add -A`.

## 3. Verifikasi Otomatis

```powershell
python tools\check_jni_symbols.py
python tools\check_strings.py
.\tools\smoke_test.ps1
```

Untuk build manual dengan batas waktu shell 2 menit di Windows:

```powershell
Start-Process -FilePath "cmd.exe" -ArgumentList "/c",".\gradlew.bat :app:assembleDebug --max-workers=2 --build-cache --console=plain > build_debug.log 2>&1" -WindowStyle Hidden
```

Tunggu sampai log menampilkan `BUILD SUCCESSFUL`; periksa
`app/build/outputs/apk/debug/exsamp.apk`.

## 4. Signing Release

Build release memakai `signingConfigs.release` hanya bila salah satu sumber tersedia:

- Environment variable:
  - `EXSAMP_KEYSTORE_PATH` (path absolut atau relatif terhadap root proyek)
  - `EXSAMP_KEYSTORE_PASSWORD`
  - `EXSAMP_KEY_ALIAS`
  - `EXSAMP_KEY_PASSWORD`
- Atau isi `local.properties` (tidak di-commit):
  - `exsamp.storeFile=...`
  - `exsamp.storePassword=...`
  - `exsamp.keyAlias=...`
  - `exsamp.keyPassword=...`

Jika tidak ada, APK release dibuat tanpa signingConfig (unsigned) dan tidak boleh
diunggah sebagai rilis publik.

```powershell
$env:EXSAMP_KEYSTORE_PATH = "C:\path\release.jks"
$env:EXSAMP_KEYSTORE_PASSWORD = "..."
$env:EXSAMP_KEY_ALIAS = "..."
$env:EXSAMP_KEY_PASSWORD = "..."
.\gradlew.bat :app:assembleRelease --max-workers=2 --build-cache --console=plain
```

## 5. Uji Perangkat

- Ikuti `docs/QA-MATRIX.md` dan `docs/TEST-CHECKLIST.md`.
- Minimal: launcher, game >= 60 detik, DEFF multi-touch, lokalisasi, screenshot,
  CEF kustom ExSAMP (`/cefurl`, `/cefhide`, fokus/unfocused; 0xFA over RakNet, tidak kompatibel dengan plugin `nova-cef` asli), dan mode 0.3.7 tidak berubah.
- Catat hasil nyata beserta log/screenshot di `docs/STATUS.md` dan `docs/QA-MATRIX.md`.

## 6. Tag dan Publikasi

1. Bump `versionName`/`versionCode` sudah ter-commit.
2. Tag anotasi: `git tag -a vX.Y.Z -m "ExSAMP vX.Y.Z"`.
3. Push branch dan tag: `git push origin main` lalu `git push origin vX.Y.Z`.
4. Buat GitHub Release dari tag; unggah `exsamp.apk` (atau asset debug sesuai
   kebijakan saat ini) dan salin catatan dari `CHANGELOG.md`.
5. Cantumkan SHA-256 APK di catatan rilis.
6. Jangan pernah mengunggah `ref/`, aset Rockstar, keystore, token, atau log berisi data pribadi.

## 7. Rollback

- Jangan rewrite riwayat (`push --force`, `reset --hard` pada branch publik).
- Jika rilis bermasalah, terbitkan patch versi berikutnya dengan `versionCode` lebih tinggi
  dan catat di `CHANGELOG.md`.
