# Inventaris Jaringan

> Backlog v3 Sprint 2.3

## Prinsip

- **HTTPS default.** Semua koneksi proyek harus TLS.
- **Cleartext hanya untuk pengecualian terdokumentasi**: artwork 0.3.DL dari
  server pihak ketiga dan public server proyek yang belum punya sertifikat.
- URL tidak boleh hardcoded di banyak tempat; sumbernya di `Utils.java`.

## Endpoint proyek

| Variabel | Nilai | Skema | Penggunaan |
|---|---|---|---|
| `Utils.vpsBaseUrl` | `http://43.173.15.219` | HTTP | Info update, changelog, hosted/banned servers, FAQ, previews, zip data |
| `Utils.web` | `http://43.173.15.219/` | HTTP | Webview/dukungan |
| `Utils.github` | `https://github.com/rensth` | HTTPS | Dukungan |
| `Utils.discord` | `https://discord.gg/Tdt7XGGJn` | HTTPS | Dukungan |
| `Utils.PUBLIC_SERVER_HOST` | `43.173.15.219:7777` | UDP (SA-MP) | Server publik |
| `Utils.TEST_SERVER_HOST` | `45.127.32.249:25551` | UDP (SA-MP) | Server tester |

Catatan: `43.173.15.219` masih HTTP karena sertifikat belum tersedia (lihat
komentar di `Utils.java:91-95`). Pengecualian ini didaftarkan di
`network_security_config.xml` agar hanya host tersebut yang diizinkan cleartext.

## Artwork 0.3.DL

URL model dikirim **server SA-MP** lewat RPC `ModelUrl` dan tidak bisa dijamin
TLS. `CustomModelDownloader` menerima `http://` dan `https://`
(`CustomModelDownloader.java:119`) karena domain tujuan tidak diketahui saat
build. Network security config membatasi cleartext ke host yang terdaftar; host
artiwork tambahan harus ditambahkan manual bila server memakai domain berbeda.
Validasi CRC32 per file tetap wajib.

## Perubahan

1. `AndroidManifest.xml`: `android:usesCleartextTraffic="true"` dihapus, diganti
   `android:networkSecurityConfig="@xml/network_security_config"`.
2. `res/xml/network_security_config.xml`: cleartext dilarang secara default,
   kecuali host proyek di atas.
3. `MainActivity`: `StrictMode.setThreadPolicy(...detectCleartextNetwork...)`
   di build **debug**; release tetap `permitAll` agar kompatibilitas tidak
   berubah.

## Status

| Item | Status |
|---|---|
| network_security_config | Selesai |
| Manifest cleartext dihapus | Selesai |
| StrictMode debug | Selesai |
| Uji perangkat (launcher update, server list, DL, artwork) | MENUNGGU PERANGKAT |
