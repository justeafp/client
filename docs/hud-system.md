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

- Hook `CAdjustableHUD::Draw` (gambar tombol DEFF/block punch), `SaveToDisk`, `RestoreDefaults`.
- Input sentuh: geser, tap dua kali = ubah skala (0.8/1.0/1.25/1.5), tap toggle ON/OFF, pinch = skala.
- Hanya aktif saat tab jalan kaki (`isOnFootTab`: mode != 2).
- Hanya tombol block punch (bukan daftar tombol umum).

## 4. Rancangan daftar tombol kustom (tanpa implementasi)

- Data: ID widget (`WIDGET_HANDBRAKE`=0x4, `WIDGET_FIRE`/tombol kendaraan, dsb.), nama, tekstur, posisi/skala default, tab (on foot/vehicle).
- Generalisasi hook: satu fungsi input per tombol, tabel konfigurasi dari `custom_buttons.ini`, draw dari tabel.
- Titik aman: `CAdjustableHUD::Draw` untuk gambar, input widget (`CTouchInterface`/widget hit) untuk sentuh, `SaveToDisk`/`RestoreDefaults` untuk simpan/reset.

## 5. DITUNDA / belum terverifikasi

- Daftar lengkap widget ID 0x00-0xBE dan pemetaan ke tombol game: DITUNDA (butuh `WidgetIDs.h` lengkap & verifikasi di HP).
- Implementasi daftar tombol kustom: DITUNDA.
- Format `custom_buttons.ini` dan offset `m_RectRestoreDefaults` per build: DITUNDA (belum diverifikasi dengan hexdump).
