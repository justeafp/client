# Delta: repo referensi `Kallzxa/SA-MP-Mobile-Launcher`

Dokumen ini mencatat hasil audit repo referensi pihak ketiga
(`Kallzxa/SA-MP-Mobile-Launcher`, di bawah ini **"XYvern"**) terhadap kodebase ExSAMP.
Tujuannya menjawab empat pertanyaan teknis dan menilai apa yang layak/tidak layak
diadopsi. **Dokumen ini awalnya audit baca-saja; status tindak lanjutnya diperbarui
di bagian "Status implementasi" di bawah.**

Referensi adalah repo publik berisi klien SA-MP mobile buatan komunitas; lisensi
komponen yang dibaca ditandai MIT di header file. Audit hanya membaca, tidak menyalin
kode ke tree ExSAMP.

---

## Ringkasan jawaban

| # | Pertanyaan | Jawaban | Layak diadopsi? |
|---|-----------|---------|-----------------|
| Q1 | Bagaimana XYvern melakukan injeksi model DL (M3/M5)? | IMG VER2 pack + `CStreaming::AddImageToList` + `CModelInfo::AddPed/AddAtomicModel` | **Ya** — pola berbeda, kompatibel dengan NO-GO kita |
| Q2 | Bug/kelemahan di jalur DL XYvern? | Beberapa celah hardening | Sebagian sebagai checklist |
| Q3 | Transport CEF XYvern? | UDP + KCP + libsodium secretbox (nova-cef/omp), port `gamePort+2` | **Tidak** — protokol berbeda dari 0xFA kita |
| Q4 | Nilai tambah lain? | Validasi RenderWare pre-register, cache signature IMG, marshalling chat | **Ya** — beberapa ide ringan |

## Status implementasi (diperbarui 27 Des 2026)

| Rekomendasi | Status | Bukti |
|---|---|---|
| Q1 Pola IMG VER2 + `AddImageToList` + `Add*Model` | **DIADOPSI** | Fase 3, commit `35648e9`: `Net/DlImgPacker.{h,cpp}`, `Net/DlModelRegistrar.{h,cpp}`, `Addr.h` (store capacity), slot internal + `LoadCdDirectory`; `TERKOMPILASI` + `UNIT TEST`, belum uji perangkat |
| Q2 Hardening validasi RenderWare pre-register | Sudah ada di `DlImgPacker` (validasi RW sebelum pack) | `Net/DlImgPacker.{h,cpp}` |
| Q2 Cache `.sig` berbasis set ter-sort | Sudah ada (nama IMG `dl_<hash8>.img`, `.sig` per batch) | `Net/DlModelRegistrar.cpp` |
| Q3 Tidak mengadopsi transport CEF XYvern | **DIREVISI** setelah keputusan pengguna: transport omp-cef (UDP+KCP+libsodium, `.pak` OCEF2) diimplementasikan sebagai jalur kedua di samping 0xFA | Fase 4B+4C, commit `10ca16c`: `CEF/OmpCef*`, `OmpCefResourceCache.java`; wire format diambil dari clone `omp-cef` (bukan kode XYvern) |
| Q4 Validasi header RenderWare + cache signature | Sudah tercakup di Q2 | — |
| Q2 Drop-policy chat queue | Belum dikerjakan | — |

Catatan: keputusan adopsi transport omp-cef diambil pengguna pada sesi Fase 4
(referensi wire format dari upstream `omp-cef` versi plugin 1.4.2.0). Jalur CEF
kustom `0xFA` tetap dipertahankan; keduanya berjalan berdampingan dengan owner
browser terpisah (`FA` vs `OMPCEF`). Status keduanya belum TERVERIFIKASI PERANGKAT.

---

## Q1 — Injeksi model DL (0.3.DL) di XYvern

### Yang mereka lakukan (`dlmanager.cpp` → `RegisterCustomModels()`)

1. Kumpulkan model yang **DFF + TXD sama-sama ada di disk**, dengan `virtualModelId`
   dalam rentang `DL_VIRT_MIN..MAX`.
2. **Validasi header RenderWare** per file (`ValidateRenderWareFile`): cek tipe chunk
   (`0x10` DFF clump / `0x16` TXD texture dictionary), versi RenderWare dikenal,
   ukuran chunk ≤ ukuran file. File yang gagal → di-skip + log, engine tidak pernah
   mem-parse file rusak.
3. **Pack ke IMG VER2** (`DLImgPack::PackImgV2`):
   - Layout: `"VER2"` (4B) + `entryCount` (u32 LE) + entri 32B masing-masing
     `{offset_sectors u32, size_sectors u32, name[24]}`.
   - Data mulai di sektor setelah direktori, **align 2048 byte**, entri pertama di
     sektor 2.
   - Nama arsip = `0x<CRC32-8hex>.dff` / `0x<CRC32-8hex>.txd` — sehingga hash
     direktori IMG selaras dengan nama streaming.
   - Cap: ≤4096 entri, total ≤512 MB, nama ≤23 char + NUL, tolak path traversal/`..`.
4. **Optimasi cache IMG**: hitung FNV-1a dari `(nama arsip + ukuran tiap file)`,
   simpan ke `<img>.sig`. Bila `.sig` cocok dan IMG ada, **sama sekali tidak
   re-pack** (mencegah salin ratusan MB tiap masuk server — penyebab freeze).
5. **Daftarkan IMG ke streaming** via `CStreaming::AddImageToList(relImgPath, false)`.
   Path **harus relatif** (`SAMP/cache/custom_dl.img`) karena `OS_FileOpen`
   menambahkan `g_pszStorage` sendiri dan `ms_files[i].m_szName` hanya buffer 40 byte.
   Setelah itu verifikasi slot: `ms_files[imgIndex].m_szName` benar-benar berisi path.
6. **Alokasi slot model** via `CModelInfo::GetModelInfo(id)`; bila null →
   `AddPedModel` (skin) atau `AddAtomicModel` (objek). Set nama model (DFF base
   tanpa ekstensi) dan `SetTexDictionary(txdBase, "custom_dl")` agar lookup
   TXD mengarah ke IMG yang sama. Bila store penuh → skip + warning, tidak crash.

### Dampak bagi kita

Kita **NO-GO** di jalur `ConvertBufferToObject` (butuh slot streaming sah; TXD PC
`rwID_TEXTURE` vs native `rwID_TEXTURENATIVE`). XYvern **menghindari masalah itu
sepenuhnya**: mereka tidak mengonversi buffer in-memory, melainkan **menulis file
RenderWare yang sudah jadi ke IMG di disk** lalu membiarkan streaming engine normal
yang memuatnya. Karena data sudah berbentuk IMG asli, engine memakai jalur load
standar — tidak ada mismatch format native/PC di permukaan API.

**Kesimpulan Q1:** pendekatan IMG VER2 ini adalah kandidat kuat untuk memenuhi M3/M5
dan menutup blocker NO-GO kita. Butuh: (a) packer IMG VER2, (b) wrapper
`CStreaming::AddImageToList` + akses `ms_files` (offset sudah ada di `Addr.h`),
(c) `CModelInfo::AddPedModel/AddAtomicModel`, (d) set model name + tex dict.

---

## Q2 — Kelemahan/bug di jalur DL XYvern

Dicatat sebagai checklist; bukan berarti bug fatal, tetapi celah hardening yang
**jangan** ikut kita bawa bila mengadopsi pola IMG.

- **Validasi hanya level header.** `ValidateRenderWareFile` cek magic/versi/ukuran
  chunk, **tidak** memvalidasi struktur di dalam chunk (vertex count, texture count,
  dsb.). DFF yang header-nya valid tetapi body rusak tetap lolos ke engine.
- **`m_bModelsRegistered` menandai selesai walau nol model** terdaftar; manifest
  yang datang belakangan tidak memicu ulang registrasi otomatis di fungsi ini
  (di jalur manifest ada re-arm `m_bFinishSent`, tapi IMG tidak dibangun ulang
  kecuali `.sig` berubah).
- **Nama arsip berorientasi CRC**, bukan network ID — replikasi model identik
  hemat ruang, tetapi dua server berbeda yang berbagi CRC sama akan bertabrakan
  di cache; tidak ada namespacing per-server di dalam nama entri IMG.
- **`AddImageToList` gagal karena slot penuh** → seluruh batch batal; tidak ada
  fallback parsial (padahal model sudah tervalidasi).
- **Signatur `.sig` rapuh terhadap urutan**: FNV peka urutan `entries`, dan urutan
  berasal dari iterasi container — perubahan urutan kontainer memicu re-pack penuh
  walau isi set identik.
- **Chat marshalling** (`PushChat`/`FlushChatQueue`) benar (queue ber-mutex, drain
  di tick game), tetapi **cap 256 baris tanpa drop-policy eksplisit** — saat flood,
  baris baru dibuang diam-diam.

Tindakan kita: bila adopsi IMG, tambahkan (1) validasi body RenderWare ringan,
(2) namespacing cache per-server, (3) fallback parsial per-model, (4) signatur
berbasis set ter-sort, bukan urutan mentah.

---

## Q3 — Transport CEF XYvern (tidak kompatibel)

### Protokolnya

- **UDP mentah** ke `gamePort + 2` (plugin omp-cef server; game 7777 → CEF 7779).
- Handshake **non-KCP**: `RequestJoin` (playerId + clientVersion `1.3.0.0`) →
  `HandshakeChallenge` (cookie + serverPubKey) → `HandshakeFinalize`
  (cookie + clientPubKey). Kunci sesi: `rx||tx = BLAKE2b-512(X25519(sh, clientPk,
  serverPk))` — persis `crypto_kx_client_session_keys` libsodium.
- `JoinResponse` (accepted, `kcpConvId`, `manifestJson`) → buat **KCP**
  (`nodelay 1,10,2,1`, window 128/128, MTU 1400).
- Setelah itu semua paket lewat KCP, terenkripsi **secretbox** XSalsa20-Poly1305
  (`nonce[24] || tag||ciphertext`), format `crypto_secretbox_easy`.
- Tipe paket bit-level: `0 RequestJoin, 1 HandshakeChallenge, 2 HandshakeFinalize,
  3 JoinResponse, 4 ServerConfig, 5 RequestFiles, 6 FileData, 7 DownloadComplete,
  8 PressKey, 9 EmitEvent, 10 EmitBrowserEvent, 11 ClientEmitEvent`.
- Resource: `.pak` (ZIP) berisi entri `OCEF2` + flag; flag 1 = AES-CBC(PKCS7) dengan
  `masterResourceKey` dari ServerConfig. Verifikasi integritas via SHA-256 vs manifest.
- Fallback: 5× join attempt × 2s gagal → `onFailed("non-cef server")`, agar server
  MobileCEF legacy (RakNet 252) tetap jalan.

### Kenapa tidak kita adopsi

Protokol CEF ExSAMP kita adalah **kustom 0xFA over RakNet**, sedangkan XYvern
memakai **UDP+KCP+libsodium (nova-cef/omp)**. Keduanya **tidak sepakat di lapisan
transport maupun kriptografi** — tidak ada titik interoperasi. Mengadopsi transport
XYvern berarti mengganti transport CEF kita secara total (bukan penambahan), dan
server-side plugin pun berbeda. Ini keputusan arsitektur besar, bukan drop-in.

**Kesimpulan Q3:** **jangan** adopsi sebagai pengganti. Nilai satu-satunya adalah
referensi ide: struktur paket versioned, pemisahan handshake non-KCP vs data KCP,
dan verifikasi SHA-256 per-resource — bisa jadi inspirasi untuk hardening internal
tanpa mengubah protokol wire kita.

---

## Q4 — Nilai tambah lain yang layak

- **Pre-register RenderWare validation** (header check) — murah, mencegah engine
  crash karena file junk/HTML hasil unduhan. Layak masuk jalur DL kita.
- **Cache signature IMG (`.sig`)** — ide bagus untuk menghindari re-pack besar;
  implementasi kita harus pakai hash set ter-sort agar tidak rapuh urutan.
- **Path IMG relatif + verifikasi slot `ms_files[imgIndex].m_szName`** — detail
  penting yang sudah kita dokumentasikan di `docs/DEVELOPMENT.md`; konfirmasi
  bahwa asumsi buffer 40 byte benar.
- **Marshalling chat ber-mutex + drain di game tick** — kita sudah punya pola
  serupa (audit B14); cocok sebagai cross-check, dengan tambahan drop-policy.

Tidak layak: transport KCP/libsodium, format `.pak` OCEF2 (khusus server mereka),
port `gamePort+2` hardcoded (kita pakai protokol sendiri).

---

## Rekomendasi tindak lanjut (status 27 Des 2026)

1. ~~**Spike M3/M5 via IMG VER2**~~ — **SELESAI diimplementasi** (Fase 3, `35648e9`);
   sisa: uji perangkat saat `adb` tersedia (model/skin tampil, TXD, objek negatif).
2. **Hardening DL kita**: validasi header RenderWare sudah ada; drop-policy chat
   queue **belum** dikerjakan.
3. ~~**Tidak** mengadopsi transport CEF XYvern~~ — **DIREVISI**: transport omp-cef
   diadopsi sebagai jalur CEF kedua (Fase 4B+4C, `10ca16c`) berdasarkan wire format
   upstream `omp-cef`; uji perangkat belum dilakukan.

---

*Sumber referensi (MIT, sudah diperiksa): `dlmanager.cpp`, `dl_imgpack.{h,cpp}`,
`samp/cef/OmpCefGlue.{h,cpp}`, `cef/omp/{Kcp,OmpClient,OmpCrypto,OmpPacket,OmpResourceManager}.java`.
Repo referensi hanya dibaca untuk audit; tidak ada kode yang disalin ke proyek ini.*
