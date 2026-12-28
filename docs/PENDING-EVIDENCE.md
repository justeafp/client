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

Catatan:
- Tidak ada hasil uji perangkat yang diklaim dalam dokumen ini.
- Sumber: `docs/incidents/INC-EXSAMP-20261227-01.md`, `CHANGELOG.md`.
