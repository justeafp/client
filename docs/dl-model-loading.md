# Riset M3-M6: Model Custom ke Game GTA SA Android

**Status:** persiapan analisis. Alamat yang dipakai di tabel bersumber dari `.symtab` milik `app/src/main/jniLibs/{abi}/libGTASA.so` (lihat `docs/offsets-2.10.md`). Signature di bawah **BELUM TERVERIFIKASI dari decompile**, karena `ref/gtasa-android/` tidak tersedia di checkout ini. Jangan implementasikan pemanggilan berdasar dugaan signature.

## 1. Jalur request model

**TERVERIFIKASI dari kode client:** `Game/Game.cpp` menyediakan `RequestModel` dan `IsModelLoaded`; hook `Game/Hooks.cpp` sudah dapat menambah record atomic/ped model lewat `CModelInfo_AddAtomicModel` dan `CModelInfo_AddPedModel` serta store model info. `Addr.h:8-10` menyediakan pointer table dan store address.

**BELUM TERVERIFIKASI:** apakah `CStreaming::RequestModel -> LoadAllRequestedModels -> ConvertBufferToObject` dapat memuat resource dari buffer/file cache tanpa slot streaming yang sah. Perlu cocokkan control flow dan signature pada decompile.

## 2. Strategi kandidat

### A — Parse langsung, pasang ke CModelInfo

Baca DFF/TXD, buat clump/atomic, isi `CBaseModelInfo`/`CAtomicModelInfo` atau `CPedModelInfo`, simpan di `ms_modelInfoPtrs[id]`.

- Kelebihan: memakai hook AddAtomic/AddPed yang sudah ada.
- Risiko: cleanup dan reference-count RenderWare; daftar engine lain mungkin mengharapkan entry streaming; urutan TXD/model bisa krusial.
- **Status: BELUM TERVERIFIKASI** sampai signature dan layout dari decompile diketahui.

### B — Entri streaming virtual

Tambahkan `CStreamingInfo` dan pembaca file yang dapat memasok DFF/TXD dari cache.

- Kelebihan: mengikuti jalur streaming normal dan potensi lifetime/eviction engine.
- Risiko: kapasitas, ID di luar tabel model standar, serta mapping signed ID custom ke slot internal.
- **Status: BELUM TERVERIFIKASI**.

**Rekomendasi sementara:** evaluasi A lebih dulu karena model info hooks/store telah tersedia; pilih A hanya bila decompile membuktikan jalur `RwStream`/`RpClump` dan cleanup aman. Bila engine memerlukan slot `CStreamingInfo`, beralih ke B. Belum memilih implementasi final.

## 3. Alokasi ID dan kapasitas

- Rentang custom terverifikasi: object `-30000..-1000`, skin `20001..30000` (`values.hpp:63-66`).
- Tabel `CModelInfo::ms_modelInfoPtrs` yang terlihat sekarang berukuran `0x28000` byte pada arm64 dan `0x13880` byte pada arm32; ukuran entry pointer masing-masing 8/4 byte memberi 20000 slot pada keduanya. Tabel alamat ada di `docs/offsets-2.10.md`.
- Store saat ini: atomic 14000 item, ped 278 item (template di `Game/Hooks.cpp:486,504`). Ini kapasitas store client yang dideklarasikan; ketersediaan slot runtime BELUM diukur.
- Strategi M3 yang perlu diverifikasi: jangan indeks `ms_modelInfoPtrs` langsung dengan ID negatif; buat mapping `custom ID -> slot internal kosong`, cek batas 20000, cek alokasi store per tipe. Bila habis: tolak record dengan log satu kali/batch dan pakai placeholder object / base skin. Jangan menulis di luar tabel.

## 4. RenderWare dan tekstur

**TERVERIFIKASI dari struktur client:** `CBaseModelInfo` punya `m_txdIndex` dan `m_pRwObject` (`GameSA/include/Model/BaseModelInfo.h`); `CClumpModelInfo`, `CAtomicModelInfo`, `CPedModelInfo` tersedia. `CTxdStore_TxdStoreFindCB` hook ada (`Hooks.cpp:...`).

**BELUM TERVERIFIKASI:**
- API stream yang benar untuk `RwStreamOpen` + `RpClumpStreamRead` dari buffer/file.
- API `CTxdStore::AddTxdSlot`, `LoadTxd`, `RemoveTxd`, `FindTxdSlot`, `SetCurrentTxd` serta urutan reference-count.
- Apakah texture database Android menerima TXD PC (D3D9) secara langsung atau memerlukan konversi.
- Cara melepas clump/txd dengan aman saat disconnect, reload, atau ID dipakai ulang.

## 5. Pekerjaan M3

1. Sediakan decompile GTA SA Android 2.10 di `ref/gtasa-android/` (lokal, tidak di-commit).
2. Cocokkan signature dan field offset fungsi `CStreaming::ConvertBufferToObject`, `CTxdStore::*`, `CClumpModelInfo::SetClump`, `CAtomicModelInfo::SetAtomic`, `CBaseModelInfo::SetTexDictionary/AddTexDictionaryRef`, `RwStreamOpen`, `RpClumpStreamRead`.
3. Uji layout struct arm32 dan arm64 terhadap decompile; jangan pakai layout yang belum cocok.
4. Implementasikan satu objek DFF/ TXD kecil, disconnect/reconnect, cek leak/crash.
5. Baru perluas ke skin; tetapkan mapping slot internal dan fallback yang aman.

Semua alamat fungsi global sebaiknya diambil dari `GetSymbol` bila GLOBAL. Simbol LOCAL memerlukan validasi alamat per ABI dari `.symtab`; tidak boleh menebak alamat.


## 6. Tinjauan ulang dengan data decompile (final)

| Butir | Jawaban | Status |
|---|---|---|
| (a) Model tanpa slot streaming bisa dimuat lewat ConvertBufferToObject? | **TIDAK langsung.** `streaming.cpp:931-1075`: fungsi membaca `ms_aInfoForModel[index]`, ukuran buffer dihitung dari `pHasLoaded->GetCdSize() * CDSTREAM_SECTOR_SIZE`, memanggil `CTxdStore::SetCurrentTxd(pModelInfo->GetTexDictionary(), ...)`, lalu `CFileLoader::LoadAtomicFile`/`LoadClumpFile`, dan mengubah `ms_aInfoForModel[index]` + loaded list. `index` juga harus `< RESOURCE_ID_TXD` (20000). Jadi buffer tanpa `CStreamingInfo`/model slot sah tidak bisa lewat jalur ini. Kandidat A harus memanggil `CFileLoader`/`RpClumpStreamRead` sendiri dengan slot model valid (bukan `ConvertBufferToObject`). | **TERVERIFIKASI (butuh slot)** |
| (b) Arti TXD PC (D3D9) di texture database Android | **Tidak kompatibel langsung.** `TxdLoad.cpp:69-112` (`RwTextureGtaStreamRead`) memakai `RwStreamFindChunk(stream, rwID_TEXTURENATIVE, ...)` dan `rwSTANDARDNATIVETEXTUREREAD`; `TxdLoad.cpp:112-152` (`RwTexDictionaryGtaStreamRead`) membaca chunk `rwID_STRUCT` lalu texture native. TXD PC memakai texture D3D9 (`rwID_TEXTURE`), bukan `rwID_TEXTURENATIVE`; tidak ada konverter di `ref/` (fungsi konversi hanya stub). Perlu konversi PC TXD -> native Android sebelum bisa dimuat. | **TERVERIFIKASI (butuh konversi)** |
| (c) Rekomendasi A vs B | **NO-GO untuk keduanya saat ini.** B bergantung pada mapping slot internal + `CStreamingInfo` + file reader; A tetap butuh konversi TXD ke format native Android serta validasi lifetime RW/cleanup. Tidak boleh menebak texture API. | **NO-GO** |

Konsekuensi: M3/M5 tetap NO-GO sampai tersedia konverter TXD PC -> native Android yang terverifikasi atau sumber TXD native Android. Validasi layout struct sudah selesai (lihat `docs/offsets-2.10.md` bagian 3b).

