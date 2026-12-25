# Discord Social SDK — Panduan Integrasi (Fase 2)

> Dokumen ini menjelaskan langkah integrasi setelah binary Discord Social SDK tersedia.
> Fase 1 (toggle + formatter + unit test) sudah selesai, lihat `docs/discord-rpc.md`.

## Prasyarat

1. Buat aplikasi di <https://discord.com/developers/applications> dan aktifkan Social SDK.
2. Catat **Application ID** (angka).
3. Download SDK Android (`.aar` atau native `.so` + header C++) dari Developer Portal.

## Langkah integrasi

### 1. Tambahkan SDK ke proyek

- Letakkan binary di `app/src/main/cpp/discord-sdk/` (header) dan
  `app/libs/discord-sdk.aar` (jika pakai wrapper Java) atau
  `app/src/main/jniLibs/<abi>/libdiscord_sdk.so` (native only).
- Tambahkan dependency di `app/build.gradle` sesuai format yang diberikan Discord.

### 2. CMake

Tambahkan di `app/src/main/cpp/exerenrz_SAMPMOBILE/CMakeLists.txt`:

```cmake
# Discord Social SDK (fase 2)
# target_link_libraries(${PROJECT_NAME} discord_sdk)
```

Hapus komentar setelah path SDK dikonfigurasi.

### 3. Native bridge

Buat `app/src/main/cpp/exerenrz_SAMPMOBILE/Discord/DiscordRpc.cpp` yang:

- Membaca `discord_rpc` dari `settings.json` (sudah ditulis `Utils.saveSettings`).
- Memanggil `discordpp::Client` + `discordpp::Activity` untuk update presence.
- Memakai `DiscordPresenceFormatter` output (diteruskan via JNI string).
- Hanya aktif bila `discord_rpc == true`.

### 4. Deep link (untuk account linking — opsional)

Tambahkan di `AndroidManifest.xml`:

```xml
<intent-filter>
    <action android:name="android.intent.action.VIEW" />
    <category android:name="android.intent.category.DEFAULT" />
    <category android:name="android.intent.category.BROWSABLE" />
    <data android:scheme="discord-REPLACE_APP_ID" />
</intent-filter>
```

Ganti `REPLACE_APP_ID` dengan Application ID Discord Anda.

### 5. Privacy

- Pastikan `discord_rpc` tetap default `false`.
- Jangan kirim nickname/IP/port/password.
- Tambahkan ke `docs/PRIVACY.md` bagian "Discord Rich Presence".

## Status

- **NO-GO** sampai binary SDK tersedia dan akun developer disetujui.
- Setelah integrasi, uji perangkat wajib (Sprint 1).
