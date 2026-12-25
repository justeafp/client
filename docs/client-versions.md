# Versi Klien & Kompatibilitas open.mp

> Backlog v3 Sprint 2.2

## Revisi klien SA-MP yang didukung

| Indeks | Label UI | String protokol | Network version | Keterangan |
|---|---|---|---|---|
| 0 | 0.3.7 (R5) | `0.3.7` | 4057 (`0xFD9`) | Default, paling umum |
| 1 | 0.3.7-R4 | `0.3.7-R4` | 4057 (`0xFD9`) | Server lama yang belum update R5 |
| 2 | 0.3.DL | `0.3.DL-R1` | 4062 (`0xFDE`) | Model custom / artwork |

## Sumber referensi

- `ref/open.mp/Server/Components/LegacyNetwork/legacy_network_impl.cpp:318-319`:
  ```cpp
  LegacyClientVersion_037 = 4057,
  LegacyClientVersion_03DL = 4062
  ```
- `ref/open.mp/Server/Components/LegacyNetwork/legacy_network_impl.cpp:340-347`:
  server menerima klien bila `version == 4057` atau `version == 4062` dan
  `challenge ^ version == SAMPRakNet::GetToken()`.
- `ref/open.mp/Server/Source/core_impl.hpp:126`:
  ```cpp
  { "network.allow_037_clients", true },
  ```
- `ref/open.mp/Server/Components/LegacyNetwork/legacy_network_impl.cpp:854`:
  ```cpp
  query.setRuleValue<false>("allowed_clients", !allow037 ? "0.3.DL" : "0.3.7, 0.3.DL");
  ```

## Implementasi native proyek

- `app/src/main/cpp/exerenrz_SAMPMOBILE/Net/NetGame.cpp:545`:
  ```cpp
  int iVersion = Settings::protocolDl() ? 0xFDE : 0xFD9;
  ```
- `app/src/main/cpp/exerenrz_SAMPMOBILE/Client.cpp:134-145`: string versi dipilih dari
  `Settings::sampversion()` (0 → `0.3.7`, 1 → `0.3.7-R4`, DL → `0.3.DL-R1`).
- `app/src/main/cpp/exerenrz_SAMPMOBILE/Settings.cpp:84`: `samp_version` dibaca dari
  `settings.json` → `client.settings.samp_version`.

## Pilihan "Versi klien" di editor server

Dialog editor (`dialog_server_editor.xml`) kini memiliki Spinner **Versi klien** dengan
tiga pilihan di atas. Nilai disimpan per-server (`ServerManager.ServerEntry.clientVersion`)
dan diteruskan ke `settings.json` saat server aktif dipilih:

1. `ServersPageFragment.launchGameWithPassword` menulis `client_version` ke
   `SharedPreferences("samp_server")`.
2. `Utils.saveSettings` membaca `client_version` dan menulisnya ke
   `settings.json` → `client.settings.samp_version`.
3. Native membaca `samp_version` dan memilih string + network version yang sesuai.

Mode **0.3.DL** (toggle per-server) mengalahkan pilihan Spinner: bila DL aktif,
`ClientVersion.effective()` selalu mengembalikan indeks DL.

## Aturan `allow_037_clients` (sisi server)

| `allow_037_clients` | `allowed_clients` (query) | Klien yang diterima |
|---|---|---|
| `true` (default) | `0.3.7, 0.3.DL` | R5, R4, 0.3.DL |
| `false` | `0.3.DL` | Hanya 0.3.DL |

Pemain dapat melihat `allowed_clients` di info server (query rule) untuk mengetahui
versi mana yang diterima sebelum mencoba connect.

## Status build & uji

| Item | Status |
|---|---|
| Helper `ClientVersion` + unit test | Selesai |
| Spinner di editor server | Selesai |
| Penulisan `client_version` ke settings.json | Selesai |
| Uji perangkat (connect R5/R4/DL) | MENUNGGU PERANGKAT |
