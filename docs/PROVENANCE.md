# Provenance (asal-usul kode)

Dokumen ini hanya mencatat fakta yang terverifikasi dari isi repositori.
Tidak ada kesimpulan hukum di sini; lihat bagian "Pertanyaan terbuka".

## Struktur komponen

| Komponen | Lokasi | Keterangan |
|---|---|---|
| Launcher Android (Java) | `app/src/main/java/ro/exerenrzsampmobile/launcher/` | UI launcher, editor server, importer, pengaturan |
| Client native (C++) | `app/src/main/cpp/exerenrz_SAMPMOBILE/` | Klien SA-MP (NetGame, RPC, HUD, hook) |
| Kode turunan APK GTA SA | `app/src/main/java/com/rockstargames/gtasa/` | Deklarasi kecil + glue ke engine (header/Activity) |
| Kode turunan APK GTA SA | `app/src/main/java/com/wardrumstudios/` | Media/Activity wrapper bawaan APK mobile |
| Kode turunan APK GTA SA | `app/src/main/java/com/nvidia/` | Wrapper NVIDIA (PowerGrid/Tegra) bawaan APK mobile |
| Library native | `app/src/main/jniLibs/{arm64-v8a,armeabi-v7a}/` | `libbass.so`, `libOpenAL32/64.so`, `libImmEmulatorJ.so`; `libGTASA.so` tidak di-commit (lihat `.gitignore` dan `docs/EXCLUDED-ASSETS.md`) |
| Referensi teknis (lokal, tidak di-commit) | `ref/` | Dekompilasi GTA SA Android untuk rujukan offset; diabaikan Git |

## Header hak cipta yang ditemukan

- Berkas di `com/rockstargames/`, `com/wardrumstudios/`, `com/nvidia/` membawa
  struktur/harness bawaan APK GTA: SA Definitive-Era mobile (Rockstar Games /
  War Drum Studios / NVIDIA). Header teks tidak selalu utuh di setiap berkas.
- Kode C++ klien dan Java launcher tidak memiliki header lisensi upstream yang
  jelas; asal-usulnya belum terverifikasi.

## Asal-usul upstream

Repositori ini merupakan lanjutan (fork/kopi internal) dari basis kode klien
SA-MP mobile yang asal-usul dan lisensinya **belum terverifikasi**.
Tidak ada berkas LICENSE upstream di dalam riwayat yang ditemukan selama audit.

## Pertanyaan terbuka (perlu keputusan pemilik)

1. Di bawah lisensi apa proyek ini dipublikasikan/didistribusikan?
2. Apakah komponen `com/rockstargames/`, `com/wardrumstudios/`, `com/nvidia/`
   diizinkan untuk didistribusikan dalam bentuk sekarang?
3. Apakah basis kode upstream (klien SA-MP mobile) memiliki izin tertulis?
4. Distribusi `libbass.so` (un4seen) memerlukan cek syarat lisensi komersial.
5. Data game Rockstar tidak boleh ikut repo; apakah pipeline distribusi sudah
   memenuhi itu (lihat `docs/EXCLUDED-ASSETS.md`)?
