# ExSAMP Client

Client SA-MP untuk **Android** yang dibangun di atas GTA: San Andreas Android **2.10**.
Terdiri dari launcher Java dan client native C++ yang meng-hook `libGTASA.so`.

- Package: `ren.exsamp.id`
- ABI: `armeabi-v7a`, `arm64-v8a`
- Versi kerja: `1.0.9-pre` (release debug terakhir: `v1.0.8-pre`)
- Asal-usul dan lisensi upstream belum terverifikasi; lihat `docs/PROJECT.md`.
  Lisensi proyek menunggu keputusan pemilik.

---

## Fitur

| Area | Isi |
|---|---|
| Launcher | Daftar server multi-IP, editor satu kolom `ip:port`, mode 0.3.7 / 0.3.DL per server, deteksi nama server otomatis |
| Status server | Ping nyata, jumlah pemain, password, grafik ping, daftar pemain (10 nama) |
| Importer data | Ambil data GTA SA dari OBB `main`/`patch` milik pemain sendiri, mode Penuh/Hemat |
| In-game | Scoreboard dua tap, chat, dialog, keyboard, voice, button panel, tombol DEFF |
| Server overlay | Aset custom per server ditimpa di atas data dasar â€” hanya aktif di mode 0.3.DL |
| Downloader model DL | Aktif (kompilasi): jembatan JNI, overlay progres, RPC 184 otomatis |
| Muat model custom ke game | **Sebagian (kompilasi)**: `DlModelRegistrar` (batch IMG `dl.img` per server + `AddImageToList` + alokasi model info/nama/TXD), tapi ID custom di luar `ms_modelInfoPtrs[20000]` sehingga `liveRegistered` belum aktif |
| Screenshot `/screenshot` | Tersedia (kompilasi): `/screenshot` & `/ss` -> `SAMP/screens/sa-mp-NNN.png` |
| CEF kustom ExSAMP | `/cefurl <url>`, `/cefhide`, `/youtube`; multi-browser + fokus sentuh; protokol CEF kustom ExSAMP (0xFA over RakNet), **tidak kompatibel** dengan plugin `nova-cef` asli (lihat `docs/DEVELOPMENT.md`) |
| Discord Rich Presence | **Tidak tersedia** (Android butuh Discord Activity + Application ID) |

---

## Arsitektur

```mermaid
flowchart LR
    subgraph Launcher["Launcher (Java)"]
        SPL[SplashActivity]
        MAIN[MainActivity]
        SRV[ServersPageFragment]
        SM[ServerManagerActivity]
        IMP[UpdateActivity / importer]
        SET[SettingsPageFragment]
    end

    subgraph Bridge["Jembatan JNI"]
        SAMP[SAMP.java]
        GAMEUI[game/ui]
    end

    subgraph Native["Client native (C++)"]
        CL[Client.cpp]
        NET[Net/NetGame + NetRPC + ScriptRPC]
        DL[CustomModelRegistry + DlImgPacker + DlModelRegistrar + OverlayIndex]
        UIW[UI/ ImGui widgets]
        HK[Game/Hooks]
        VCE[Voice]
        CEFW[CEF]
    end

    GTA[(GTA SA Android 2.10<br/>libGTASA.so)]
    DATA[(Android/data/ren.exsamp.id/files<br/>data · models · texdb · SAMP)]

    SPL --> MAIN
    MAIN --> SRV
    MAIN --> SET
    SRV --> SM
    SET --> IMP
    SAMP --> CL
    GAMEUI --> UIW
    CL --> NET
    CL --> DL
    CL --> HK
    CL --> UIW
    NET --> HK
    HK --> GTA
    DL --> DATA
    IMP --> DATA
    VCE --> NET
    CEFW --> NET
```

---

## Alur koneksi ke server

```mermaid
sequenceDiagram
    participant P as Pemain
    participant L as Launcher
    participant N as Native (NetGame)
    participant S as Server SA-MP

    P->>L: Pilih server (ip:port)
    L->>L: Tulis SAMP/settings.json<br/>(host, port, protocol_dl)
    L->>N: Buka game (SAMP.class)
    N->>N: Settings::initialize()
    N->>S: Connect
    S-->>N: ConnectionSucceeded + challenge
    alt Mode 0.3.7
        N->>S: RPC_ClientJoin (4057)
    else Mode 0.3.DL
        N->>S: RPC_ClientJoin (4062) + versi DL
        S-->>N: RPC 179 ModelRequest (per model)
        N->>N: CustomModelRegistry.upsert()
    end
    S-->>N: InitGame, spawn, objek, pemain
    N->>N: Substitusi ID model custom
    N-->>P: Game berjalan
```

---

## Alur data game dan model custom

```mermaid
flowchart TD
    OBB[OBB GTA SA milik pemain<br/>main.* + patch.*] --> IMP[Importer]
    IMP -->|mode Penuh| BASE[files/: data, models, anim, texdb, audio]
    IMP -->|mode Hemat| BASEL[files/: tanpa audio/cutscene<br/>tekstur sesuai GPU]
    BASE --> GAME[Client native]
    BASEL --> GAME

    SRVC[Server dengan model custom] -->|RPC 179 daftar model| REG[CustomModelRegistry]
    REG --> MAP{Substitusi ID}
    MAP -->|objek negatif| PH[Placeholder 18631]
    MAP -->|skin 20001-30000| BID[baseId dari registry<br/>atau 0]
    MAP -->|skin dasar| SKIN[ModelID asli]
    PH --> GAME
    BID --> GAME
    SKIN --> GAME

    SRVC -->|aset custom| OVL[servers/host_port/]
    OVL --> IDX[OverlayIndex<br/>snapshot atomik]
    GAME -->|OS_FileOpen mode DL| IDX
    IDX -->|ada| OVFILE[File dari server]
    IDX -->|tidak ada| BASE
```

---

## Alur startup launcher

```mermaid
flowchart TD
    A[App dibuka] --> B[Permintaan izin]
    B --> C{Data GTA tersedia?}
    C -->|marker .gta_data_complete| D[Main menu]
    C -->|belum| E[Pesan: GTA SA resmi / OBB dibutuhkan]
    E --> F[Importer: pilih OBB main + patch]
    F --> G{Validasi file kunci<br/>data/gta.dat, models, texdb}
    G -->|lengkap| H[Tulis marker] --> D
    G -->|tidak lengkap| E
    D --> I[Play: pilih server & nickname]
    D --> J[Settings: versi, chat, data]
```

---

## Struktur proyek

| Path | Isi |
|---|---|
| `app/src/main/java/ro/exerenrzsampmobile/launcher/` | Launcher: daftar server, importer, pengaturan, pembaruan |
| `app/src/main/java/ro/exerenrzsampmobile/game/` | Jembatan Java ke game (UI in-game, CEF, audio) |
| `app/src/main/cpp/exerenrz_SAMPMOBILE/` | Client native: `Net/`, `Game/`, `UI/`, `Voice/`, `CEF/`, `GameSA/`, `Java/` |
| `app/src/main/cpp/exerenrz_SAMPMOBILE/Deps/` | Library pihak ketiga (ImGui, RakNet, spdlog, dll.) |
| `docs/` | Protokol DL, impor data, status, test checklist, aset yang dikecualikan |

---

## Build

Prasyarat: JDK 17, Android SDK 35, NDK **25.1.8937393**, CMake.

```bat
gradlew.bat :app:assembleDebug
```

Hasil: `app/build/outputs/apk/debug/exsamp.apk`.

Firebase/Crashlytics opsional: salin `app/google-services.json.example` menjadi
`app/google-services.json`. File asli tidak di-commit; tanpa file itu plugin google-services
tidak diterapkan.

### Migrasi dari ren.candacandu.id

Package aplikasi sekarang **`ren.exsamp.id`** (aplikasi baru pada Android). Pemasangan
sebelumnya tidak akan tertimpa dan data lama tidak terbaca karena path folder berubah.
Untuk transisi: hapus aplikasi lama, impor data GTA SA ulang lewat importer, lalu
sambungkan server. Kunci/EC dan data aplikasi lama tidak dipindahkan otomatis.

---

## Aset yang tidak disertakan

Repo ini tidak menyertakan data game GTA: SA (milik Rockstar) maupun `libGTASA.so`.
Pemain harus memiliki GTA: SA resmi; data diambil lewat importer di aplikasi
(OBB main/patch milik pemain) atau ditaruh manual di `Android/data/ren.exsamp.id/files/`.
Detail: `docs/PROJECT.md` dan `docs/DEVELOPMENT.md`.

---

## Status pengembangan

Lihat `docs/PROJECT.md` dan `docs/QA-MATRIX.md`. Fitur yang belum terverifikasi di perangkat
ditandai di sana; yang sudah lolos hanya kompilasi.

## Pengembangan

Audit simbol JNI (hanya baca, tidak masuk APK): memastikan setiap `GetMethodID`/`GetFieldID`
di native benar-benar ada di sumber Java.

```bat
python tools\check_jni_symbols.py
```

## Masalah yang diketahui

| Masalah | Dampak | Status |
|---|---|---|
| DL M2 (unduh + cache model) | Downloader belum tersambung ke native; model tidak diunduh | Dalam pengembangan |
| DL M3/M5 (muat model custom ke game) | IMG `dl.img` + `AddImageToList` + alokasi model info ada; model custom real tetap NO-GO (ID di luar `ms_modelInfoPtrs[20000]`) | Belum tersedia (blocker ID) |
| Discord Rich Presence | Tidak tersedia di Android tanpa Discord Activity + Application ID | Belum tersedia |
| CEF browser | Method Java sudah mendelegasikan ke `CEFBrowser`; jalur WebView belum diuji di HP | BELUM DIUJI |
| Mode "Hemat" pada importer | Belum terbukti berjalan | BELUM DIUJI |
| Akses OBB di Android 11-14 | Perlu picker/fallback | BELUM DIUJI |
