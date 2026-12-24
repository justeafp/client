# NOTICE — Inventaris pihak ketiga

Inventaris komponen pihak ketiga yang ditemukan di repositori.
Tidak ada file LICENSE utama proyek; lisensi proyek menunggu keputusan pemilik.

## Library native (jniLibs, biner di-commit kecuali libGTASA)

| Komponen | Versi | Sumber | Lisensi (per header/situs asli) |
|---|---|---|---|
| libbass.so (BASS audio) | (tidak tercatat di repo) | un4seen.com | Lisensi BASS un4seen (gratis dengan syarat; cek ulang untuk distribusi) |
| libOpenAL32.so / libOpenAL64.so | (tidak tercatat) | openal-soft | LGPL-2.1 (dengan pengecualian per kebijakan upstream) |
| libImmEmulatorJ.so (hanya armv7) | (tidak tercatat) | tidak diketahui | TIDAK TERVERIFIKASI |
| libGTASA.so | — | Rockstar Games | Proprietary; TIDAK di-commit (lihat `EXCLUDED-ASSETS.md`) |

## Dependensi Gradle (`gradle/libs.versions.toml`)

| Artifact | Versi | Lisensi (umumnya dikenal) |
|---|---|---|
| androidx.appcompat:appcompat | 1.7.0 | Apache-2.0 |
| com.google.android.material:material | 1.12.0 | Apache-2.0 |
| androidx.activity:activity | 1.10.0 | Apache-2.0 |
| androidx.constraintlayout | 2.2.0 | Apache-2.0 |
| androidx.swiperefreshlayout | 1.1.0 | Apache-2.0 |
| androidx.navigation (fragment/ui) | 2.8.6 | Apache-2.0 |
| com.github.bumptech.glide:glide | 4.16.0 | BSD, MIT & Apache-2.0 (gabungan) |
| com.intuit.sdp:sdp-android | 1.1.1 | Apache-2.0 |
| com.intuit.ssp:ssp-android | 1.1.1 | Apache-2.0 |
| com.joom.paranoid:paranoid-gradle-plugin | 0.3.14 | MIT (per repo upstream) |
| com.google.firebase:firebase-analytics | 22.2.0 | Apache-2.0 |
| com.google.firebase:firebase-crashlytics-ndk | 19.4.0 | Apache-2.0 |
| com.applovin:applovin-sdk | 13.1.0 | Proprietary (AppLovin SDK Agreement) |
| pub.devrel:easypermissions | 3.0.0 | Apache-2.0 |
| com.mindorks.android:prdownloader | 0.6.0 | Apache-2.0 |
| com.squareup.okhttp3:okhttp | 4.12.0 | Apache-2.0 |
| junit:junit | 4.13.2 | EPL-1.0 |
| androidx.test.ext:junit | 1.2.1 | Apache-2.0 |
| androidx.test.espresso:espresso-core | 3.6.1 | Apache-2.0 |

## Kode yang disertakan dalam C++ native

| Komponen | Lokasi | Lisensi |
|---|---|---|
| RapidJSON | header vendored di cpp | MIT |
| spdlog / fmt | header vendored di cpp | MIT |
| ImGui (ocornut) | header vendored di cpp | MIT |
| stb_image_write (bila ditambahkan untuk screenshot) | akan dicatat saat di-commit | MIT / public domain (per header asli) |

## Catatan

- Untuk komponen yang lisensinya ditulis "umumnya dikenal": teks lisensi asli
  perlu diverifikasi terhadap artifact saat rilis publik.
- `app/src/main/java/com/rockstargames/`, `com/wardrumstudios/`, `com/nvidia/`
  berasal dari APK GTA: SA mobile (lihat `PROVENANCE.md`); status
  distribusinya adalah pertanyaan terbuka.
