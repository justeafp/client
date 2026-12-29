# Bukti yang Belum Tersedia

Catatan ini mencatat klaim yang belum bisa diverifikasi. Status yang dipakai:
`BUILD-ONLY`, `UNIT-TESTED`, `DEVICE-VERIFIED`, `NO-EVIDENCE`.
`DEVICE-VERIFIED` hanya dipakai bila ada perangkat Android tersambung.

| ID | Klaim | Status | Alasan | Yang dibutuhkan |
|----|-------|--------|--------|-----------------|
| 2F-1 | Model/TXD `shelf_glas` dan `darkgrey_carpet_256` tersedia atau sengaja dihilangkan | NO-EVIDENCE | Tidak ada perangkat dan tidak ada data game di workspace | Nama TXD dari RPC, file `models/` pengguna, dan log setelah impor mode Hemat |
| 2F-2 | Fallback material asli dengan log sekali saat TXD tidak ada | NO-EVIDENCE | Belum diimplementasikan; kode saat ini masih mencatat peringatan per kegagalan `LoadTextureFromTxd` | Konfirmasi nama TXD yang hilang, lalu implementasi fallback dan verifikasi di perangkat |
| 2A-1 | Kueri protokol `r` sebelum launch mencegah salah versi | BUILD-ONLY | Kompilasi berhasil, belum diuji di perangkat | Uji di perangkat dengan server DL dan 0.3.7 |
| 2C-1 | Override protokol per-server dan global berlaku saat launch | BUILD-ONLY | Kompilasi berhasil, belum diuji di perangkat | Uji dengan kombinasi Auto, DL, 0.3.7 |
| 2D-1 | Fallback BAD_VERSION mencoba protokol lain sekali saat Auto | BUILD-ONLY | Kompilasi berhasil; server yang menolak versi belum diuji | Server yang menolak versi, lalu periksa log `BAD_VERSION` dan keberhasilan reconnect |
| 2E-1 | Slot, registrasi, dan verifikasi CdSize/imgId tercatat di log | BUILD-ONLY | Log sudah ada di `DlModelRegistrar.cpp`; belum dilihat di perangkat | Logcat `0.3.DL M3` dari sesi nyata |
| 5A-1 | Opcode 0xDC | NO-EVIDENCE | Tidak ada bukti protokol | Capture paket dari server nyata |
| BP-1 | Block punch | NO-EVIDENCE | Sengaja dinonaktifkan sampai dikerjakan ulang oleh pihak lain | Skrip dan spesifikasi dari pemilik |
| DRPC-1 | Rich Presence Discord (Application ID, details/state, party, tombol) tampil di profil Discord | BUILD-ONLY | Kompilasi debug + unit test lulus; AAR/header SDK proprietary belum tersedia dan belum ada uji perangkat | AAR `discord_partner_sdk.aar` + header/lib C++ SDK di `app/libs`, Application ID nyata, lalu uji di HP dengan Discord terpasang |
| DRPC-2 | Compile path C++ SDK (`EXSAMP_HAS_DISCORD_SDK`) | NO-EVIDENCE | Belum pernah dikompilasi karena header SDK tidak ada di workspace; hanya stub no-op yang terverifikasi build | Header `discordpp.h` + `libdiscord_partner_sdk.so` per ABI dari Developer Portal |
| DRPC-3 | Auth akun Discord via bot (`/link`, `/link/start`, `/link/status`, `/link/unlink`) | UNIT-TESTED | Logika service diuji lewat Node ad-hoc; belum diuji terhadap bot Discord nyata/HP | Token bot, `LAUNCHER_API_KEY`, server HTTP bot aktif, lalu uji tautan dari menu Pengaturan |
| UI-1 | Shell sidebar modern: rail ikon di layar `<960dp`, sidebar berlabel + brand di `>=960dp`, indikator navigasi bergeser | BUILD-ONLY | `assembleDebug` + 91 unit test lulus; belum ada uji perangkat/emulator | Uji di HP landscape dengan lebar <960dp dan tablet/HP lebar >=960dp |
| UI-2 | Ukuran dan tata letak sinkron lintas resolusi (sdp/ssp + kualifikasi `values-w960dp`, `values/ui_bools.xml`) | BUILD-ONLY | Resource terkompilasi; sinkronisasi visual belum diverifikasi di perangkat | Bandingkan tampilan di 2-3 resolusi HP/tablet landscape |
| UI-3 | Porting Beranda, Main/Servers (pencarian, chip Semua/Indonesia/Favorit, titik status), Dukungan (pencarian + chip kategori dinamis dari FAQ/tutorial), Pengaturan, dan kelola server | BUILD-ONLY | Semua ID lama dipertahankan dan build lulus; perilaku runtime belum diuji di perangkat | Uji tiap tab, pencarian, filter, buka-tutup FAQ, dan alur kelola server |
| UI-4 | Animasi pulse Beranda dan indikator navigasi menghormati `reduce_motion` | BUILD-ONLY | Kode animasi ada di `InformationPageFragment` dan `MainActivity`; belum diamati di perangkat | Nyalakan/matikan "Kurangi animasi" di Pengaturan lalu amati Beranda & sidebar |

Catatan:
- Tidak ada hasil uji perangkat yang diklaim dalam dokumen ini.
- Sumber: `docs/incidents/INC-EXSAMP-20261227-01.md`, `CHANGELOG.md`.

## Analisis log perangkat 2026-12-28 (sesi 0.3.DL, 45.127.32.249:25577)

- Sumber: client_2026-12-28_23-34-54.log (44.414 baris) dan exerenrz_SAMPMOBILE(1).log (logcat). Analisis sebelumnya hanya membaca bagian awal log dan keliru menyebut tidak ada unduhan; sesi ini sebenarnya berjalan.
- Sesi job=1 dimulai 23:35:00. Permintaan 215 DFF dan 213 TXD, 428 ModelUrl diterima.
- Hasil: 0 selesai, 265 gagal (264 karena UnknownServiceException, 1 karena gagal membuat folder cache), 274 timeout (ModelUrl 15 dtk, unduhan 180 dtk).
- FinishDownload terkirim 23:38:01 dengan files=428 failed=428.
- Dugaan penyebab (BELUM TERBUKTI): network_security_config.xml hanya mengizinkan cleartext untuk 43.173.15.219. URL model dari server berskema http:// dan kemungkinan berhost lain, sehingga Android memblokirnya. Perlu dibuktikan dengan mencatat host URL model di log.
- Status: NO-EVIDENCE untuk penyebab pasti. Jangan tambah whitelist domain tanpa keputusan pemilik.
- Log menulis "FinishDownload is NOT sent in M1" pada registrasi handler. Teks ini usang dan menyesatkan; perlu diperbarui.
- Crashlytics: "Please set a valid API key" dan "Settings request failed". Crash report tidak terkirim. Perlu konfigurasi google-services.json.
- StrictMode CleartextNetworkViolation ke 43.173.15.219 (GET /preview.json), 45.127.32.249 dan 94.23.145.137 (paket SAMP UDP).
- Tekstur tidak ditemukan (blockpunch, shelf_glas, darkgrey_carpet_256, walp45S, ah_skylight): terkait 2F dan NO-EVIDENCE sebelumnya.
