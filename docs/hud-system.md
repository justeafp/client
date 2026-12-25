# Peta sistem tombol HUD (Android 2.10)


Referensi: `ref/gtasa-android/src/Code/FrontEnd/{TouchInterface,Widget,AdjustableHUD}.h` dan `Game/AdjustableHUDHook.cpp`. Alamat dari tabel simbol `libGTASA.so` (`docs/offsets-2.10.md`).

## 1. Widget dan penyimpanan posisi

- `CTouchInterface::m_pWidgets[190]` dan `GetWidget(WidgetID)` (index = `WidgetIDs`); `RepositionAdjustableWidgets()` memindahkan widget adjustable.

- `CAdjustableHUD` punya `static m_pInstance`, `CRect m_RectRestoreDefaults` (offset 0x44), `RestoreDefaults()`, `SaveToDisk()`.

- Posisi/ukuran tombol disimpan di file `SAMP/custom_buttons.ini` (sampai 1 baris: posisi, ukuran, state) dan dimuat saat dimulai.

## 2. Simbol kunci

- `CAdjustableHUD::m_pInstance` (`_ZN14CAdjustableHUD11m_pInstanceE`) - GLOBAL, `GetSymbol`.
- `CTouchInterface::RepositionAdjustableWidgets` (`_ZN15CTouchInterface27RepositionAdjustableWidgetsEv`) - GLOBAL, `GetSymbol`.
- `CWidget::setEnabled` (`_ZN6CWidget12setEnabledEi`/var) - `addr::CWidget_setEnabled` (alamat tetap per ABI).

## 3. Apa yang sudah di-hook (`Game/AdjustableHUDHook.cpp`)

- Hook `CAdjustableHUD::Draw`, `SaveToDisk`, `RestoreDefaults`.
- Input sentuh: geser, tap dua kali = ubah skala (0.8/1.0/1.25/1.5), tap toggle ON/OFF (BlockPunch), pinch = skala; diterapkan ke `Widget` lewat `ApplyLayout()`.
- Hanya aktif saat tab jalan kaki (`isOnFootTab`: mode != 2).
- **Implementasi ADA, tetapi hardcoded 3 target tetap**: `TARGET_BLOCK_PUNCH` (`DEF`), `TARGET_VOICE` (`VOICE`), dan `TARGET_PASSENGER` (`PASSENGER`) dengan `TARGET_COUNT = 3` (`HudTarget`). Bukan daftar widget generik/data-driven.

## 4. Implementasi 3 target hardcoded (bukan daftar generik)

- Data: enum statis `TARGET_BLOCK_PUNCH`, `TARGET_VOICE`, `TARGET_PASSENGER`; widget diambil dari `pUI->blockPunchButton()`, `pUI->voicebutton()`, `pUI->passengerButton()`.
- Konfigurasi: section INI tetap `[BlockPunch]`, `[Voice]`, `[Passenger]` (`pos_x`, `pos_y`, `scale`, `custom`; `enabled` untuk BlockPunch).
- Hook: `SaveToDisk`/`RestoreDefaults` menyimpan/menghapus layout ketiga target; `ApplyLayout()` menerapkan posisi dan skala ke widget terkait.
- Batasan: menambah tombol keempat atau memilih widget ID lain tidak didukung tanpa mengubah kode; tabel widget generik belum ada.

## 5. Keterbatasan / DITUNDA / belum terverifikasi

- Implementasi generik/data-driven untuk widget di luar 3 target (BlockPunch/Voice/Passenger): DITUNDA (batasan desain saat ini, bukan klaim implementasi).
- Daftar lengkap widget ID 0x00-0xBE dan pemetaan ke tombol game: DITUNDA (butuh `WidgetIDs.h` lengkap & verifikasi di HP).
- Format `custom_buttons.ini` dan offset `m_RectRestoreDefaults` per build: belum terverifikasi dengan hexdump/perangkat.
