# Block Punch (DEFF button)

Tombol "Block Punch" mensimulasikan mekanik block GTA SA PC: block aktif saat
RMB (aim / HANDBRAKE) + LSHIFT (JUMP) ditekan bersamaan.

## Arsitektur saat ini

Single source of truth: `Game/BlockPunchController.{h,cpp}`.

- `BlockPunchController::Update()` dipanggil sekali per frame dari hook
  `CPed_ProcessControl` di `Pad.cpp`, **sebelum** `orig` membaca pad keys.
- UI (tombol DEFF) hanya memanggil `RequestBlock()` / `ReleaseBlock()` saat
  touch push/pop dan merender visual; UI tidak menyentuh key langsung.
- Hook `CPad_GetTarget`, `CPad_GetEnterTargeting`, `CCamera_IsTargetingActive`
  menambahkan `1` saat tombol aktif agar kamera masuk mode targeting.

## Komponen pengaman

| Mekanisme | Fungsi |
|---|---|
| Hysteresis (`BLOCK_GRACE_FRAMES`) | Block tidak drop saat `canBlock()` flicker sesaat (animasi ganti senjata). |
| Aim-first (`BLOCK_ENGAGE_DELAY`) | HANDBRAKE di-set 2 frame lebih dulu, JUMP menyusul -> mencegah jump-leak. |
| Re-arm delay (`BLOCK_REARM_DELAY`) | Setelah lepas, tunggu 5 frame sebelum engage lagi -> mencegah double-jump. |
| Suppression | Saat jari menahan tetapi block tidak aktif, `KEY_JUMP` ditahan agar lepas jari tidak memicu lompatan. |
| Atomic release | `ClearKeys()` melepaskan HANDBRAKE + JUMP bersamaan. |
| `CheckInvariant()` | Bila tombol tidak ditekan tetapi key/claim masih aktif > 10 frame, paksa `ResetAll`. |
| Reset konteks | Reset penuh saat masuk/keluar kendaraan, mati, ganti ke senjata non-melee, input off. |
| Reset on pause | `nativeOnAppPause()` (dipanggil `SAMP.onPause()` dan `onWindowFocusChanged(false)`) memanggil `ResetAll("app-pause")`. |

## Reset penuh (B2)

- onPause / kehilangan fokus jendela: `ResetAll` dari JNI bridge
  `Java_ro_exerenrzsampmobile_game_SAMP_nativeOnAppPause`.
- Pause/stop pada engine (dialog, scoreboard, TextDraw) sudah dicek
  lewat `IsBlockForbidden()` per frame.
- Touch-up yang hilang (pointer hilang) ditangkap `CheckInvariant`.

## Yang masih perlu diverifikasi di perangkat

1. Block tetap tidak bocor saat spam cepat DEFF.
2. Tidak ada lompatan tak sengaja saat DEFF dilepas di tengah.
3. Kamera targeting masuk/keluar sesuai mode senjata.
4. Setelah onPause/resume, tombol block tidak stuck.
