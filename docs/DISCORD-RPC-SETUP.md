# Panduan Setup Discord Rich Presence (ExSAMP)

Panduan ini mencakup pembuatan aplikasi Discord, pengaturan Developer Portal,
build APK dengan Discord Social SDK, dan auth akun lewat bot ExSAMP.

## 1. Ringkasan arsitektur

- **Rich Presence langsung (tanpa login)** memakai Discord Social SDK Android
  (C++ `discordpp::Client::SetApplicationId` + `UpdateRichPresence`).
  Syarat: aplikasi Discord terpasang dan sudah login di HP, Social SDK 1.10+.
- **Auth akun lewat bot** bersifat opsional:
  - Launcher memanggil `POST /link/start` ke server bot dengan header
    `X-Launcher-Key`.
  - Bot membuat kode 8 karakter; pengguna menjalankan `/link <kode>` di Discord.
  - Launcher mem-poll `GET /link/status?token=...` sampai `linked` dan
    menyimpan session token di SharedPreferences lokal.
  - Token bot Discord **tidak pernah** dikirim ke APK; hanya disimpan di server.
- Semua fitur **opt-in dan default MATI**. Tidak ada data sensitif
  (nickname, IP, port, password) yang dikirim ke Discord.

## 2. Discord Developer Portal

1. Buka <https://discord.com/developers/applications> lalu **New Application**.
   Beri nama `ExSAMP` (nama ini muncul sebagai "Playing ExSAMP").
2. Tab **General Information**: salin **Application ID** (17-20 digit).
   ID inilah yang dipakai sebagai `DISCORD_APP_ID` / diisi di menu Pengaturan.
3. Buka bagian **Social SDK** (Getting Started) dan aktifkan Social SDK untuk
   aplikasi tersebut.
4. Unduh SDK Android dari halaman Downloads Social SDK:
   - AAR: `discord_partner_sdk.aar` (berisi Java `com.discord.socialsdk.*`
     dan `libdiscord_partner_sdk.so`) -> letakkan di
     `app/libs/discord_partner_sdk.aar`.
   - Header C++ `discordpp.h` -> `app/libs/discord_sdk/include/discordpp.h`.
   - Library native `libdiscord_partner_sdk.so` per ABI ->
     `app/libs/discord_sdk/arm64-v8a/` dan
     `app/libs/discord_sdk/armeabi-v7a/`.
   Semua file proprietary tersebut sudah masuk `.gitignore` dan tidak boleh
   di-commit.
5. Tab **Rich Presence -> Art Assets**: unggah aset berikut dengan nama persis:
   - `exsamp_logo` (logo besar)
   - `samp_play` (ikon kecil saat bermain)
   - `samp_launcher` (ikon kecil saat di launcher)
6. (Opsional, untuk game invites) Tab **General -> URL Mapping** / deep link
   Social SDK: tambahkan URL deep link bila ingin tombol Join di Discord.
   `AndroidManifest.xml` sudah menambahkan `<queries>` untuk
   `com.discord` dan `com.discord.socialsdk.rpc.IDiscordRpcService`.
7. (Opsional, bila memakai OAuth2 account linking Discord) Tab **OAuth2**:
   aktifkan **Public Client** dan tambahkan redirect
   `discord-<APP_ID>:/authorize/callback`. Alur bot (/link) pada panduan ini
   **tidak** memerlukan OAuth2; bot hanya memakai token bot server-side.

## 3. Build APK

Tanpa AAR/header SDK, build tetap berhasil dan bridge native menjadi **no-op
stub** (status SDK di dialog Pengaturan: belum terpasang).

Dengan SDK terpasang:

```powershell
.\gradlew.bat :app:assembleDebug --max-workers=2 --build-cache --console=plain ^
  -PDISCORD_APP_ID=1234567890123456789 ^
  -PDISCORD_LINK_BASE_URL=http://43.173.15.219 ^
  -PDISCORD_LINK_KEY=<kunci-acak-sama-dengan-LAUNCHER_API_KEY>
```

Catatan:
- `DISCORD_APP_ID` boleh dikosongkan bila pengguna mengisi Application ID
  sendiri di menu **Pengaturan -> Pengaturan Discord RPC**.
- `DISCORD_LINK_BASE_URL` default `http://43.173.15.219`. Host tersebut
  sudah ada di whitelist cleartext `network_security_config.xml`; sangat
  disarankan HTTPS/reverse proxy di server produksi.
- `DISCORD_LINK_KEY` harus sama dengan `LAUNCHER_API_KEY` di `.env` bot.
  Ini kunci klien (bukan token bot); token bot tetap hanya di server.

## 4. Bot Discord (auth akun)

Di folder `discord-bot`, isi `.env`:

```env
DISCORD_TOKEN=...
CLIENT_ID=...
GUILD_ID=...
ENABLE_HTTP_SERVER=true
HTTP_PORT=3000
LAUNCHER_API_KEY=<kunci-acak-panjang>
```

Lalu:

```bash
npm install
npm run deploy   # daftarkan slash command /link dan command lain
npm start
```

Undang bot ke server dengan scope `bot` + `applications.commands`.
Endpoint HTTP yang disediakan (wajib header `X-Launcher-Key`):

| Method | Path | Fungsi |
|---|---|---|
| POST | `/link/start` | Membuat kode 8 karakter + poll token (berlaku 300 dtk) |
| GET | `/link/status?token=...` | Status `pending`/`linked`/`expired` + session token |
| POST | `/link/unlink` | Menghapus session token |

Session disimpan di `data/links.json` (gitignored, default kedaluwarsa 30 hari
via `LINK_SESSION_TTL_SECONDS`).

## 5. Pemakaian di aplikasi

1. **Pengaturan -> Discord Rich Presence** -> nyalakan dan setujui dialog.
2. Tombol **Pengaturan Discord RPC**:
   - Isi Application ID (kosong = default build).
   - Atur tombol Discord/GitHub dan tampilan jumlah pemain (party).
   - **Hubungkan Discord** menampilkan kode; jalankan `/link <kode>` di
     Discord, launcher otomatis menyimpan status tertaut.
3. Presence otomatis berganti: launcher -> menghubungkan server -> bermain
   (nama server, versi SA-MP, waktu mulai, jumlah pemain).

## 6. Data yang dikirim

Dikirim ke Discord: nama server (sanitized), mode (launcher/menghubungkan/
bermain), versi SA-MP, timestamp mulai, jumlah/maks pemain, label+URL tombol.
TIDAK dikirim: nickname, IP, port, password, token bot, log, data perangkat.
