# Discord Rich Presence — Riset & Status Implementasi

> Backlog v3 Sprint 2.1

## Ringkasan keputusan: **GO (bertahap, opt-in, default MATI)**

Discord Social SDK mendukung Android 7.0+ (API 24+) sebagai **Generally Available**,
sesuai dengan `minSdk 24` proyek ini. SDK adalah pustaka C++ (standalone) yang dapat
diintegrasikan ke dalam native code yang sudah ada.

## Temuan riset (25 Des 2026)

### Platform & SDK

| Aspek | Detail |
|---|---|
| Platform | Android 7.0+ — GA |
| Bahasa | C++20 (sudah dipakai: `CMAKE_CXX_STANDARD 20` di `app/src/main/cpp/exerenrz_SAMPMOBILE/CMakeLists.txt:3`) |
| Fitur mobile | Rich Presence bisa dipublikasikan **tanpa account linking** di Android bila aplikasi Discord terpasang dan signed-in |
| Redirect URI | `discord-<APP_ID>:/authorize/callback` (deep link) — hanya wajib untuk account linking, tidak untuk presence tanpa auth |
| Akses SDK | Download dari Discord Developer Portal (perlu aplikasi + tim) |

### Sumber resmi

- Platform compatibility: <https://docs.discord.com/developers/discord-social-sdk/core-concepts/platform-compatibility>
- Mobile guide: <https://docs.discord.com/developers/discord-social-sdk/core-concepts/mobile>
- Getting started: <https://docs.discord.com/developers/discord-social-sdk/getting-started>
- API reference (C++): <https://discord.com/developers/docs/social-sdk/index.html>

## Cakupan implementasi (fase 1 — tanpa SDK binary)

Karena SDK binary belum tersedia di repo (perlu akun developer), fase 1 berisi:

1. **Toggle opt-in** di Settings (`discord_rpc`, default `false`) dengan dialog persetujuan.
2. **Formatter pure-Java** (`DiscordPresenceFormatter`) yang menyusun `details`/`state`
   tanpa data sensitif (nickname, IP, port, password tidak pernah dikirim).
3. **Unit test** memverifikasi formatter.

## Cakupan implementasi (fase 2 — setelah SDK binary tersedia)

Lihat `docs/discord-setup.md` untuk langkah integrasi SDK.

## Privasi

- Default **MATI**; pengguna harus menyetujui dialog sebelum aktif.
- Data yang dikirim: nama server (sanitized), mode (bermain/launcher), versi SA-MP,
  dan timestamp mulai.
- Data yang TIDAK dikirim: nickname, IP, port, password, log, data perangkat.
- Dapat dimatikan kapan saja dari Settings → "Discord Rich Presence".

## Status build & uji

| Item | Status |
|---|---|
| Toggle Settings (layout + Java) | Selesai |
| Formatter + unit test | Selesai |
| Integrasi SDK binary native | Belum (butuh akun developer) |
| Uji perangkat | MENUNGGU PERANGKAT |
