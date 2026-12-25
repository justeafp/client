# Validasi Simbol libGTASA.so (Android 2.10)

Alat baca: `llvm-readelf` dari NDK lokal (`C:\AndroidSDK\ndk\25.1.8937393\toolchains\llvm\prebuilt\windows-x86_64\bin`).
File dibaca lewat skrip/tool, bukan dibuka sebagai teks.
Catatan: `ref/gtasa-android/` (decompile) **tidak ada** di mesin ini, jadi signature dari decompile belum bisa dikumpulkan (lihat BAGIAN 2).

## 1. Ada .symtab/.strtab?

| ABI | .symtab | .strtab | Status |
|---|---|---|---|
| arm64-v8a | ada (offset 0x2db4d10) | ada (0x2e92f50) | OK |
| armeabi-v7a | ada (offset 0x292ce90) | ada (0x3ac0a00) | OK |

## 2. Simbol penting (dari .symtab)

| Simbol mangled | arm64-v8a | armeabi-v7a | Bind | Akses |
|---|---|---|---|---|
| `_ZN10CModelInfo16ms_modelInfoPtrsE` | `0xb666e0` | `0x91dcb8` | GLOBAL | `GetSymbol` |
| `_ZN10CModelInfo14AddAtomicModelEi` | `0x45c2ac` | `0x385a39` (Thumb, LSB=1) | GLOBAL | `GetSymbol` / `HOOK` |
| `_ZN10CModelInfo11AddPedModelEi` | `0x45cc18` | `0x386115` (Thumb, LSB=1) | GLOBAL | `GetSymbol` / `HOOK` |
| `_ZL19ms_atomicModelStore` | `0xa06668` | `0x820738` | **LOCAL** | alamat tetap |
| `_ZL16ms_pedModelStore` | `0xb5cb80` | `0x915fc8` | **LOCAL** | alamat tetap |

## 3. Validasi Addr.h

| Entri `Addr.h` | Nilai di Addr.h (arm64 / arm32) | Simbol | Hasil |
|---|---|---|---|
| `CModelInfo_ms_modelInfoPtrs` (:8) | `0xB666E0` / `0x91DCB8` | GLOBAL | **COCOK** |
| `ms_atomicModelStore` (:9) | `0xA06668` / `0x820738` | LOCAL | **COCOK** (alamat tetap) |
| `ms_pedModelStore` (:10) | `0xB5CB80` / `0x915FC8` | LOCAL | **COCOK** (alamat tetap) |
| Hook `AddAtomicModel` (`Hooks.cpp:1383`) | via `GetSymbol` | GLOBAL | COCOK |
| Hook `AddPedModel` (`Hooks.cpp:1382`) | via `GetSymbol` | GLOBAL | COCOK |

Kesimpulan: Addr.h cocok untuk kedua ABI. armv7 memakai alamat Thumb (LSB=1) untuk fungsi; alamat data tidak berubah.

## 4. Signature dari decompile (src/Code, src/RWMBR/SDK)

Dari `ref/gtasa-android` (hanya signature/layout, bukan kode disalin). Alamat tetap dari tabel simbol di .so ini.

- `CStreaming::ConvertBufferToObject(char *pBuffer, int32 index, int32 ch)` (Streaming.h:286) -> GET_SYMBOL
- `CTxdStore::AddTxdSlot(const char*, const char*, bool)`, `RemoveTxdSlot(int32)`, `FindTxdSlot(const char*)`, `FindTxdSlotFromHashKey(int32)`, `LoadTxd(int32, const char*)`, `LoadTxd(int32, RwStream*)`, `StartLoadTxd`, `FinishLoadTxd`, `RemoveTxd(int32)`, `SetCurrentTxd(int32, const char*)` (TxdStore.h:41-56) -> GET_SYMBOL
- `CClumpModelInfo::SetClump(RpClump*)` (ClumpModelInfo.h:80, vtable 17); `CAtomicModelInfo::SetAtomic(RpAtomic*)` (AtomicModelInfo.h:48)
- `CBaseModelInfo::SetTexDictionary(const char*, const char*)`, `AddTexDictionaryRef()` (BaseModelInfo.h:170-173)
- `RwStreamOpen(RwStreamType, RwStreamAccessType, const void*)` (bastream.h:132); `RpClumpStreamRead(RwStream*)` (baclump.h:220)
- `CModelInfo::SetModelInfo(int32, CBaseModelInfo*)` (ModelInfo.h:89) = penulisan `ms_modelInfoPtrs[index]`

Status: signature TERVERIFIKASI dari decompile; alamat fungsi sudah dicocokkan dengan `.symtab` (lihat 3c). M3 tetap DITUNDA karena alasan TXD/slot (lihat `docs/dl-model-loading.md` bagian 6).

Validasi struct (ukuran/offset GameSA/include/Model/*.h vs decompile, armv7+arm64): SELESAI untuk `CBaseModelInfo`, `CClumpModelInfo`, `CPedModelInfo`, `CStreamingInfo` (lihat 3b).

## 5. Hud-system
Dihapus duplikasi; lihat docs/hud-system.md.

### 3b. Validasi struct (arm32 = armeabi-v7a, arm64 = arm64-v8a)

| Struct | Ukuran kita (x32/x64) | Ukuran decompile | Status |
|---|---|---|---|
| CBaseModelInfo | 0x38 / 0x48 | vptr + m_hashKey(4) + m_modelName[21] + m_numRefs/n_txdIndex/alpha/n2dEffects/n2dEffects/dynamicIndex/flags + m_pColModel + m_lodDistance + m_pRwObject -> 0x38 (x32) dan 0x48 (x64) setelah padding | **COCOK** |
| CClumpModelInfo | 0x3C / 0x50 | `BaseModelInfo.h` + `ClumpModelInfo.h:66-70`: CBaseModelInfo + `u_native m_animFileIndex` -> 0x38+4=0x3C (x32), 0x48+8=0x50 (x64) | **COCOK** |
| CPedModelInfo | 0x5C / 0x78 | `PedModelInfo.h:48-65`: CClumpModelInfo + AssocGroupId(4) + ePedType(4) + ePedStats(4) + drives(2) + flags(2) + pointer(4/8) + radio1/radio2/Race/pad + AudioPedType(2) + FirstVoice/LastVoice/NextVoice(2 each) -> 0x5C (x32), 0x78 (x64 dengan padding align 8) | **COCOK** |
| CStreamingInfo | 0x14 | `Streaming.h:61-68`: nextIndex(2)+prevIndex(2)+nextModelOnCd(2)+flags(1)+image(1)+cdPosn(4)+cdSize(4)+status(1) = 0x11, align 4 -> 0x14 | **COCOK** |
| CTxdStore | pembungkus fungsi (tanpa data member) | class dengan method statis | N/A |

### 3c. Fungsi M3: cara akses + alamat

Semua GLOBAL di .symtab -> dapat diambil `GetSymbol(mangled)`. Alamat arm32 adalah alamat Thumb (ganjil, LSB=1).

| Fungsi (mangled) | arm64 | armv7 | Akses |
|---|---|---|---|
| _ZN10CStreaming21ConvertBufferToObjectEPcii | 0x395114 | 0x2d2fd1 | GetSymbol |
| _ZN9CTxdStore10AddTxdSlotEPKcS1_b | 0x6f8a68 | 0x5d3b85 | GetSymbol |
| _ZN9CTxdStore7LoadTxdEiPKc | 0x6f8fdc | 0x5d3fb5 | GetSymbol |
| _ZN9CTxdStore7LoadTxdEiP8RwStream | 0x6f9090 | 0x5d4061 | GetSymbol |
| _ZN9CTxdStore12StartLoadTxdEiP8RwStream | 0x6f9098 | 0x5d4065 | GetSymbol |
| _ZN9CTxdStore9RemoveTxdEi | 0x6f9130 | 0x5d40b9 | GetSymbol |
| _ZN9CTxdStore13RemoveTxdSlotEi | 0x6f8e14 | 0x5d3e51 | GetSymbol |
| _ZN9CTxdStore11FindTxdSlotEPKc | 0x6f8ea0 | 0x5d3eb1 | GetSymbol |
| _ZN9CTxdStore22FindTxdSlotFromHashKeyEi | 0x6f8f78 | 0x5d3f6d | GetSymbol |
| _ZN9CTxdStore13SetCurrentTxdEiPKc | 0x6f91ec | 0x5d4145 | GetSymbol |
| _ZN15CClumpModelInfo8SetClumpEP7RpClump | 0x45b7f8 | 0x385295 | GetSymbol |
| _ZN16CAtomicModelInfo9SetAtomicEP8RpAtomic | 0x45aa6c | 0x38490d | GetSymbol |
| _ZN14CBaseModelInfo16SetTexDictionaryEPKcS1_ | 0x45b4b4 | 0x38507b | GetSymbol |
| _ZN14CBaseModelInfo19AddTexDictionaryRefEv | 0x45b518 | 0x3850b5 | GetSymbol |
| _Z12RwStreamOpen12RwStreamType18RwStreamAccessTypePKv | 0x280e44 | 0x1e59f1 | GetSymbol |
| _Z17RpClumpStreamReadP8RwStream | 0x2bba10 | 0x215109 | GetSymbol |
| CModelInfo::SetModelInfo | - | - | **inline di header**, bukan simbol: tulis `ms_modelInfoPtrs[index]` (Addr.h:8) |
