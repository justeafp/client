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
