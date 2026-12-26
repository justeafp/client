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
| Server overlay | Aset custom per server ditimpa di atas data dasar — hanya aktif di mode 0.3.DL |
| Downloader model DL | Aktif (kompilasi): jembatan JNI, overlay progres, RPC 184 otomatis |
| Muat model custom ke game | **Sebagian (kompilasi)**: `DlModelRegistrar` (batch IMG `dl.img` per server + `AddImageToList` + alokasi model info/nama/TXD), tapi ID custom di luar `ms_modelInfoPtrs[20000]` sehingga `liveRegistered` belum aktif |
| Screenshot `/screenshot` | Tersedia (kompilasi): `/screenshot` & `/ss` -> `SAMP/screens/sa-mp-NNN.png` |
| CEF kustom ExSAMP | `/cefurl <url>`, `/cefhide`, `/youtube`; multi-browser + fokus sentuh; protokol CEF kustom ExSAMP (0xFA over RakNet), **tidak kompatibel** dengan plugin `nova-cef` asli (lihat `docs/DEVELOPMENT.md`) |
| Discord Rich Presence | **Tidak tersedia** (Android butuh Discord Activity + Application ID) |

---

## Arsitektur

```mermaid
flowchart LR
    subgraph LAUNCHER["Launcher Java (ren.exsamp.id)"]
        SPL["SplashActivity<br/>izin + cek versi"]
        MAIN["MainActivity<br/>menu utama"]
        SRV["ServersPageFragment<br/>ping, status, favorit"]
        SM["ServerManagerActivity<br/>editor ip:port + mode DL"]
        IMP["UpdateActivity / GtaDataImporter<br/>OBB main + patch"]
        SET["SettingsPageFragment<br/>versi klien, chat, data"]
        DLJ["CustomModelDownloader.java<br/>OkHttp + CRC32 + cache"]
        CEFJ["CEFBrowser / SAMPCEF<br/>WebView remote"]
    end

    subgraph BRIDGE["Jembatan JNI"]
        SAMP["SAMP.java<br/>nativeOnDlComplete / nativeOnAppPause"]
        GAMEUI["game/ui + game/CEF"]
    end

    subgraph NATIVE["Client native C++ (exerenrz_SAMPMOBILE)"]
        CL["Client.cpp<br/>gameDir + lifecycle"]
        NETG["Net/NetGame + NetRPC + ScriptRPC<br/>handshake, RPC 179/181/182/184, substitusi ID"]
        REG["CustomModelRegistry<br/>upsert + liveRegistered"]
        PACK["Net/DlImgPacker<br/>validasi RW, TXD native, IMG VER2, SHA-256"]
        REG3["Net/DlModelRegistrar<br/>batch IMG + AddImageToList + alokasi model"]
        OVL["Net/OverlayIndex<br/>snapshot atomik"]
        HK["Game/Hooks<br/>AddPedModel, AddAtomicModel, OS_FileOpen, BlockPunch"]
        UIW["UI ImGui<br/>scoreboard, chat, download overlay"]
        CEFN["CEF 0xFA over RakNet"]
        VCE["Voice"]
    end

    subgraph ENGINE["GTA SA Android 2.10"]
        GTA["libGTASA.so<br/>CStreaming, CModelInfo, CTxdStore"]
    end

    subgraph FS["Penyimpanan external files"]
        DATA["files/: data, models, anim, texdb, audio"]
        CACHE["SAMP/cache/host_port/<br/>crc.dff, crc.txd, dl.img, dl.img.sig"]
        OVLF["servers/host_port/<br/>overlay aset"]
    end

    SPL --> MAIN
    MAIN --> SRV
    MAIN --> SET
    MAIN --> IMP
    SRV --> SM
    SET --> IMP
    SAMP --> CL
    GAMEUI --> UIW
    GAMEUI --> CEFN
    DLJ -->|JNI| SAMP
    CL --> NETG
    CL --> HK
    CL --> UIW
    NETG --> REG
    NETG -->|"RPC 183 ModelUrl"| DLJ
    SAMP -->|"onDownloadComplete / Failed"| NETG
    NETG -->|"trigger FinishDownload"| REG3
    REG3 --> REG
    REG3 --> PACK
    REG3 -->|"AddImageToList"| HK
    PACK --> CACHE
    REG --> OVL
    NETG --> OVL
    OVL --> OVLF
    HK --> GTA
    REG3 --> GTA
    IMP --> DATA
    PACK --> DATA
    CEFN --> NETG
    VCE --> NETG
    CEFJ --> GAMEUI
```

---

## Alur koneksi ke server

```mermaid
sequenceDiagram
    participant P as Pemain
    participant L as Launcher
    participant N as Native NetGame
    participant R as CustomModelRegistry
    participant D as Downloader C++ dan Java
    participant S as Server SA-MP / open.mp

    P->>L: Pilih server (ip:port)
    L->>L: Tulis SAMP/settings.json (host, port, protocol_dl)
    L->>N: Buka game SAMP.class
    N->>N: Settings::initialize()
    N->>S: Connect + challenge
    S-->>N: ConnectionSucceeded + token
    alt Mode 0.3.7
        N->>S: RPC_ClientJoin 4057 (0xFD9), token XOR 4057
    else Mode 0.3.DL
        N->>S: RPC_ClientJoin 4062 (0xFDE), token XOR 4062
        loop per model (RPC 179 ModelRequest)
            S-->>N: type, newId, baseId, dff/txd checksum + size
            N->>R: isValidId + upsert(type,newId), batas 65536
        end
        S-->>N: ModelListComplete
        N->>S: RPC 181/182 RequestDFF + RequestTXD
        loop per file (RPC 183 ModelUrl)
            S-->>N: fileType, checksum, URL
            N->>D: dlStartDownload(jobId, host, port, checksum, ext, url)
            D->>D: OkHttp GET, UA SAMP/0.3, batas 64MB, verifikasi CRC32
            D-->>N: nativeOnDlComplete / Failed
        end
        N->>N: processDownloads: timeout 15s URL / 180s aktif, allTerminal
        N->>N: registerCustomModels(host, port) lalu IMG + AddImageToList
        N->>S: RPC 184 FinishDownload
        S-->>N: RPC 185 DownloadCompleted
    end
    S-->>N: InitGame, spawn, objek, pemain
    N->>N: Substitusi ID via liveRegistered (RPC 44/68/128/32/153/171)
    N-->>P: Game berjalan
```

---

## Algoritma registrasi model custom (M3: `DlModelRegistrar`)

```mermaid
flowchart TD
    START["CustomModelDownloader::processDownloads<br/>listComplete = true dan semua file terminal"] --> REG["DlModelRegistrar::registerCustomModels(host, port)"]
    REG --> SNAP["CustomModelRegistry.snapshot()"]
    SNAP --> EACH{"Untuk tiap entri registry"}
    EACH -->|"dff+txd ada, CRC32 + ukuran cocok"| VAL["validateDff + validateTxd<br/>convertTxdToNative (D3D9 ke RGBA8888)"]
    EACH -->|"tidak ada / CRC salah"| SKIPF["log + skip entri ini"]
    VAL --> DEDUP["Dedup entri IMG: crc.dff / crc.txd"]
    DEDUP --> EMPTY{"Ada model valid?"}
    EMPTY -->|tidak| DONE["Selesai: IMG tidak dijalankan"]
    EMPTY -->|ya| SIG["computeImgSignatureHex (SHA-256)"]
    SIG --> STATE{"Path IMG pernah AddImageToList<br/>dan .sig sama untuk host:port?"}
    STATE -->|ya| DONE
    STATE -->|"path sama, .sig berubah"| WARN["log: .sig berubah, overwrite dl.img<br/>re-register belum terverifikasi"]
    STATE -->|"path belum terdaftar"| LOCAL{"dl.img ada dan verifyImgSignature cocok?"}
    WARN --> LOCAL
    LOCAL -->|ya| ADD
    LOCAL -->|tidak| WRITE["writeImgVer2 (tmp lalu rename) + writeImgSignature"]
    WRITE --> ADD["CStreaming::AddImageToList(relPath, false)"]
    ADD --> CHECK{"idx 0 s.d. 7 dan<br/>ms_files[idx].m_name == relPath?"}
    CHECK -->|tidak| ERR["log error, state tidak disimpan"]
    CHECK -->|ya| SAVE["Simpan state proses:<br/>registeredPaths + lastSigByServer"]
    SAVE --> MODEL{"Untuk tiap model valid"}
    MODEL --> BOUNDS{"newId 0 s.d. 19999?"}
    BOUNDS -->|tidak| OOB["log: di luar ms_modelInfoPtrs[20000]<br/>skip model ini"]
    BOUNDS -->|ya| GET{"GetModelInfo(newId) ada?"}
    GET -->|tidak| ALLOC["skin: AddPedModel(newId)<br/>objek: AddAtomicModel(newId)"]
    GET -->|ya| NAME
    ALLOC --> ALLOC_OK{"pointer model tidak null?"}
    ALLOC_OK -->|tidak| FAIL["log + skip model ini"]
    ALLOC_OK -->|ya| NAME["SetModelName: hash CRC32 uppercase<br/>+ salin basename dff"]
    NAME --> TXD["SetTexDictionary(txdBase, custom_dl)<br/>FindTxdSlot / AddTxdSlot"]
    TXD --> MARK["markLiveRegistered(type, newId)<br/>log info sukses"]
    OOB --> MODEL
    FAIL --> MODEL
    MARK --> MODEL
    MODEL -->|"semua model selesai"| DONE
```

## Algoritma substitusi ID model (M1 + liveRegistered M3)

```mermaid
flowchart TD
    RPC["RPC pembawa model:<br/>44 CreateObject, 68 SetSpawnInfo, 128 RequestClass,<br/>32 WorldPlayerAdd, 153 SetPlayerSkin, 171 ShowActorForPlayer"] --> TYPE{"Jenis field model?"}
    TYPE -->|"skin + customModelID"| SK{"customModelID == 0?"}
    SK -->|ya| RAW["Pakai ModelID paket apa adanya"]
    SK -->|tidak| LIVES{"20001 s.d. 30000 dan<br/>liveRegistered skin?"}
    LIVES -->|ya| NEWID["Pakai newId langsung<br/>clamp 0 s.d. 311 dilewari"]
    LIVES -->|tidak| BASE{"ModelID 0 s.d. 311?"}
    BASE -->|ya| RAW
    BASE -->|tidak| BID["baseId registry, else 0"]
    TYPE -->|"objek / model negatif"| OBJ{"-30000 s.d. -1000 dan<br/>liveRegistered objek?"}
    OBJ -->|ya| NEWID
    OBJ -->|tidak| NEG{"ModelID negatif selain 18631?"}
    NEG -->|ya| PH["Placeholder 18631"]
    NEG -->|tidak| RAW
    TYPE -->|"skin dasar / model positif"| RAW
    NEWID --> GAME["Diteruskan ke game"]
    RAW --> GAME
    BID --> GAME
    PH --> GAME
```

## Alur data runtime, overlay & CEF

```mermaid
flowchart TD
    OBB["OBB GTA SA milik pemain<br/>main.* + patch.*"] --> IMP["Importer"]
    IMP -->|"mode Penuh"| BASE["files/: data, models, anim, texdb, audio"]
    IMP -->|"mode Hemat"| BASEL["files/: tanpa audio/cutscene<br/>tekstur sesuai GPU"]
    BASE --> OPEN["OS_FileOpen hook (mode DL)"]
    BASEL --> OPEN
    START["Game berjalan"] --> OPEN
    OPEN --> OVL{"OverlayIndex aktif<br/>untuk host:port?"}
    OVL -->|ya| SNAP["Snapshot atomik servers/host_port"]
    SNAP --> FOUND{"File ada di overlay?"}
    FOUND -->|ya| USEOVL["Baca file server"]
    FOUND -->|tidak| BASE
    OVL -->|tidak| BASE
    USEOVL --> GTA["GTA SA engine"]
    BASE --> GTA
    GTA --> STREAM["CStreaming: ms_files + LoadCdDirectory saat init<br/>+ dl.img dari AddImageToList saat runtime"]
    STREAM --> MODELS["CModelInfo / CTxdStore<br/>model info + TXD slot"]
    START --> CEF["Paket 0xFA over RakNet"]
    CEF --> CMD{"Command"}
    CMD -->|"0x01 SHOW_BROWSER / 0x02 SHOW_HTML"| SHOW["CEFBrowser: http(s) + about:blank saja<br/>setAllowFileAccess false"]
    CMD -->|"0x04 EXECUTE_JS / 0x05 UPDATE_DATA"| JS["Browser aktif terakhir"]
    CMD -->|"0x03 HIDE / 0x07 SET_INTERACTIVE / 0x08 DESTROY"| LIFECYCLE["Target browser_id atau semua"]
    SHOW --> EVENT["JS bridge lalu 0x06 TRIGGER_EVENT ke server<br/>URL di-log tersamarkan"]
    JS --> EVENT
```

---

## Alur startup launcher

```mermaid
flowchart TD
    A["App dibuka"] --> B["SplashActivity: izin + cek versi"]
    B --> C{"Marker .gta_data_complete<br/>dan isDataReady?"}
    C -->|ya| D["Main menu"]
    C -->|"data existing lebih dari 700 MB"| L["Terima data tanpa impor ulang<br/>tulis marker"]
    L --> D
    C -->|belum| E["Pesan: butuh GTA SA resmi / OBB"]
    E --> F["Importer: pilih OBB main + patch"]
    F --> G["RandomAccessZip: STORED + data descriptor"]
    G --> H["resolveSafe anti zip-slip<br/>main dulu, patch menimpa"]
    H --> I{"Validasi kunci:<br/>data/gta.dat, models/, texdb/?"}
    I -->|lengkap| J["Jurnal import_journal.txt<br/>path + crc + ok"]
    J --> K["Margin ruang 1,2x + tulis marker"]
    K --> D
    I -->|tidak lengkap| E
    D --> M["Play: pilih server + nickname"]
    D --> N["Settings: versi klien, chat, data"]
    N -->|"Mode Hemat / Impor ulang"| F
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
