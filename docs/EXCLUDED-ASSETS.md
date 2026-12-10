# Aset yang Dikecualikan dari Repo

Repo ini **tidak menyertakan data game GTA: SA** milik Rockstar. Data game harus disediakan
sendiri oleh pemilik salinan GTA SA yang sah, lewat importer di aplikasi.

## Tidak boleh di-commit

| Path | Alasan |
|---|---|
| `app/src/main/jniLibs/**/libGTASA*.so` (47.5-59.7 MB) | Biner game Rockstar, bukan buatan proyek |
| `app/src/main/assets/data/`, `assets/Text/`, `assets/Textures/`, `assets/audio/`, `assets/xml/`, `assets/Fonts/`, `assets/images/`, `assets/social*` | Data/aset game Rockstar (gxt, scm, txd, font, audio, dll) |
| `app/src/main/assets/audio/audio_data.xml`, `app/src/main/assets/xml/*.xml` | Metadata aset game Rockstar |
| `data_full/`, `data_lite/` | Hasil ekstraksi OBB (Rockstar) |
| `app/src/main/jniLibs_backup/` | Salinan biner native lama |
| `ref/open.mp/` | Clone repo pihak lain (open.mp) |
| `*.apk`, `*.aab`, `*.zip` | Artefak build/paket data |

## Boleh di-commit (hasil klasifikasi)

| Path | Alasan |
|---|---|
| `app/src/main/assets/cef/*.html`, `hud.html`, `bbmusic.html` | Halaman HTML buatan proyek |
| `app/src/main/assets/json/`, `assets/social club/` (file konfigurasi kecil) | Konfigurasi buatan proyek, bukan data game |
| `app/src/main/jniLibs/**/libbass.so`, `libOpenAL*.so`, `libImmEmulatorJ.so` | Library pihak ketiga (BASS/OpenAL/ImmEmulatorJ) yang dapat diredistribusikan |

File >50 MB tidak dimasukkan; `libGTASA*.so` juga berstatus biner Rockstar sehingga dikecualikan
meskipun di bawah 50 MB pada arm64.

## Cara menyediakan data game

1. Instal GTA: SA resmi di perangkat, atau siapkan file OBB `main.*` dan `patch.*`.
2. Buka ExSAMP: layar importer akan meminta OBB tersebut dan mengekstrak ke
   `Android/data/<package>/files/`.
3. Detail teknis: `docs/data-import.md`.