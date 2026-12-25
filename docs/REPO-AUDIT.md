# REPO-AUDIT — Hasil audit riwayat Git

Tanggal audit: 2026-12-24. Metode: `git log -G` untuk pola kredensial,
`git log --name-only` untuk ekstensi terlarang, `git count-objects` untuk ukuran.
Nilai rahasia **sengaja tidak dicetak** di dokumen ini.

## Ringkasan

- Total commit (`--all`): 338.
- Pola kredensial (`ghp_`, `github_pat_`, `gho_`, `x-access-token`) pada 200
  commit terakhir: **0 temuan**.
- Pola luas (`ghp_`, `github_pat_`, `gho_`, `api_key`, `current_key`,
  `BEGIN (RSA |EC )?PRIVATE KEY`) pada seluruh riwayat: **4 commit**, semua
  menyangkut `google-services.json` (berisi `api_key`/`current_key` Firebase).

## Temuan kredensial

| Hash commit | Tanggal | Berkas | Jenis temuan |
|---|---|---|---|
| e273b96 | 2026-09-29 | `google-services.json`, `app/google-services.json` | api_key/current_key Firebase |
| 519e49c | 2026-10-12 | `google-services.json`, `app/google-services.json` | api_key/current_key Firebase |
| 2225791 | 2026-12-10 | `app/google-services.json.example` | berisi api_key asli (bukan templat) |
| 34e2259 | 2026-12-10 | `app/google-services.json` | api_key/current_key Firebase |

**Status perbaikan (2026-12-25, `6d24764`):** `app/google-services.json.example` kini hanya berisi placeholder `REPLACE_ME` (diverifikasi grep pola `AIza` kosong); tidak ada key asli di working tree. Temuan riwayat di atas tetap dipertahankan sebagai fakta historis karena rotasi key oleh pemilik tetap wajib.

### Kredensial yang wajib dirotasi pemilik

1. **Firebase Web API key** (`api_key`/`current_key` pada `google-services.json`)
   — masuk riwayat Git di 4 commit di atas. Rotasi/kunci-restrict di console
   Firebase (Project settings > API keys) dan replace `google-services.json`.
2. **Token GitHub yang pernah ada di URL remote** — tercatat di `STATUS.md`
   lama: remote `origin` dulunya memuat kredensial di URL. Token tersebut
   sebaiknya dicabut di GitHub (Settings > Developer settings > Tokens).

Catatan: menghapus berkas di commit baru TIDAK menghapus dari riwayat. Pembersihan
riwayat (git filter-repo / BFG) memerlukan keputusan pemilik karena mengubah
hash semua commit setelahnya; dicatat sebagai tindakan terbuka.

## Temuan berkas besar / terlarang di riwayat

- Ekstensi dipindai: `.so`, `.apk`, `.zip`, `.obb`, `Arial`,
  `google-services.json`, `.jks`, `.keystore`.
- `libGTASA.so` pernah masuk `jniLibs` lama namun kini diabaikan dan tidak lagi
  di-commit (lihat `.gitignore`, `docs/EXCLUDED-ASSETS.md`). Riwayat lama tetap
  memuat pack ~110 MiB (terutama binary); masuk daftar pembersihan opsional.
- `google-services.json` asli: kini untracked (`**/google-services.json`).
- Tidak ditemukan `.apk`/`.zip`/`.obb`/`.jks`/`.keystore` yang masih terlacak
  saat audit ini dijalankan (`git ls-files` kosong untuk pola tersebut).

## Status `.gitignore` (A7)

Sudah mencakup: `ref/`, `build/`, `.gradle/`, `.cxx/`, `*.apk`, `*.zip`,
`*.obb`, `*.jks`, `*.keystore`, `local.properties`, `**/google-services.json`,
`.env`, `*.log`, `settings.json`, `samp_server.xml`, `tracks_clean.json`,
`samp_cef.inc`, `data_full/`, `data_lite/`.
