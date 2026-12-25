# Protokol CEF Kustom ExSAMP

Dokumen ini mendeskripsikan protokol CEF yang benar-benar diimplementasikan klien
Android saat ini. Basisnya adalah custom packet SA-MP `PACKET_ID_CEF = 0xFA` yang sudah
dipakai `samp_cef.inc`, dengan tambahan dukungan URL remote `http(s)` dan multi-browser.
**Protokol CEF kustom ExSAMP (0xFA over RakNet) ini tidak kompatibel dengan plugin `nova-cef` asli.**

> Catatan: repositori `ndyy2/nova-cef` memakai transport KCP/UDP dan handshake/manifest
> tersendiri. Klien ini belum mengimplementasikan transport tersebut; yang tersedia adalah
> lapisan CEF di atas RakNet custom packet 0xFA. Detail yang belum ada ditandai di bagian
> Keterbatasan di akhir dokumen.

## Format Paket

Semua bilangan memakai little-endian. String adalah `uint16 length` diikuti byte UTF-8.
`browser_id` valid: `[A-Za-z0-9_.-]{1,32}`. Jika tidak dikirim, default `main`.

| Arah | Command | Format body (setelah `0xFA`) |
|---|---|---|
| Server -> Klien | `SHOW_BROWSER = 0x01` | `[0x01][path/url:str][jsonData:str]` |
| Server -> Klien | `SHOW_HTML = 0x02` | `[0x02][html:str][jsonData:str]` |
| Server -> Klien | `HIDE_BROWSER = 0x03` | `[0x03]` atau `[0x03][browser_id:str]` |
| Server -> Klien | `EXECUTE_JS = 0x04` | `[0x04][js:str]` |
| Server -> Klien | `UPDATE_DATA = 0x05` | `[0x05][jsonData:str]` |
| Server -> Klien | `SET_INTERACTIVE = 0x07` | `[0x07][flag:1]` atau `[0x07][flag:1][browser_id:str]` |
| Server -> Klien | `DESTROY_BROWSER = 0x08` | `[0x08][browser_id:str]` |
| Klien -> Server | `TRIGGER_EVENT = 0x06` | `[0x06][eventName:str][eventData:str]` |

`SHOW_BROWSER` menerima:

- URL remote `http://...` atau `https://...` (maks 2048 karakter), langsung dimuat WebView.
- Path asset lama `cef/...` atau `http://cef/...` (dipertahankan untuk kompatibilitas
  `hud.html` / `bbmusic.html`).

`jsonData` pada `SHOW_BROWSER` / `SHOW_HTML` adalah objek JSON opsional:

| Field | Tipe | Default | Arti |
|---|---|---|---|
| `browser_id` | string | `main` | ID instance WebView; banyak ID dapat aktif bersamaan |
| `focused` | bool/int/string | `false` | `true` = WebView menangkap sentuh + keyboard |
| `interactive` | bool/int/string | sama dengan `focused` | Alias lama untuk fokus |
| `hidden` | bool | `false` | Tampil tersembunyi saat dibuat/dimuat |
| `x`, `y` | int (dp) | `0` | Offset kiri/atas overlay |
| `w`, `h` | int (dp) | layar penuh | Ukuran overlay; `<= 0` berarti match parent |
| `badge_touch` | bool | `true` hanya untuk `bbmusic` | Izinkan area badge kanan-atas tetap menerima sentuh saat unfocused |

Contoh payload server:

- Buka HUD pasif: `CEF_ShowBrowser(playerid, "http://server/hud", "{\"browser_id\":\"hud\",\"focused\":false,\"hidden\":false}")`
- Buka popup fokus: `CEF_ShowBrowser(playerid, "https://server/login", "{\"browser_id\":\"login\",\"focused\":true,\"x\":20,\"y\":80,\"w\":320,\"h\":420}")`
- Ubah fokus: `[0xFA][0x07][1]["login":str]`
- Hancurkan: `[0xFA][0x08]["login":str]`

`EXECUTE_JS` dan `UPDATE_DATA` menargetkan browser aktif (terakhir ditampilkan).
`HIDE_BROWSER` tanpa ID menyembunyikan semua browser; dengan ID hanya instance tersebut.

## Jembatan JavaScript

Halaman yang dimuat mendapat objek berikut:

- `window.cef.on(name, fn)` dan `window.cef.emit(name, ...args)`
- Alias `window.cef.call(name, ...args)` dan `window.cef.send(name, ...args)`
- `window.cefSendEvent(name, data)` — `data` string dikirim apa adanya, selain itu JSON
- `window.SampCEF.triggerEvent(name, dataJson)` — mengirim `TRIGGER_EVENT` ke server
- `window.SampCEF.setInteractive(bool)` — ubah fokus instance saat ini
- `window.SampCEF.close()` — sembunyikan instance saat ini
- `window.SampCEF.getBrowserId()` dan `window.SampCEF.getInitialData()`
- Event dari native/`EXECUTE_JS` dapat dikirim ke `window.__cefDispatch(name, jsonArgs)`

Event dari JS diteruskan ke UI thread lalu ke C++ (`UI.cefSendEvent` ->
`SAMPCEF::OnJSEvent`) dan dikirim ke server sebagai paket `0x06`.

## Keamanan dan Lifecycle

- Browser remote (`http://`/`https://`) dijalankan dengan `setAllowFileAccess(false)`,
  `setAllowContentAccess(false)`, dan akses file-url dari file/web dimatikan.
- Navigasi di dalam WebView hanya mengizinkan `http://`, `https://`, dan `about:blank`;
  skema `file://`, `content://`, `javascript:`, dsb. diblokir di `shouldOverrideUrlLoading`.
  (Pemuatan awal asset `file:///android_asset/cef/...` hanya untuk kompatibilitas halaman lama.)
- Log URL menghapus query/fragment dan userinfo, dan tidak mencetak isi event/JSON.
- Overlay memakai WebView transparan dalam container `android.R.id.content` di atas view game;
  `focused=false` meneruskan seluruh sentuhan ke game (kecuali zona badge untuk `bbmusic`).
- `onPause`/`onResume` Activity diteruskan ke semua WebView; `destroyCEF()` menghancurkan semua
  instance dan melepas referensinya.
- Tombol Back: jika keyboard game terbuka, keyboard ditutup; jika ada browser fokus yang
  terlihat, Back menjalankan `goBack()` WebView atau menyembunyikannya; selain itu kembali
  ke perilaku Activity.

## Perintah Uji Klien

- `/cefurl <http/https-url>` — buka URL remote sebagai browser `live` yang fokus.
- `/cefhide` — sembunyikan semua overlay CEF.
- `/youtube` — buka `https://m.youtube.com` sebagai browser `youtube` yang fokus.
- `/yt`, `/bbmusic`, `/music` — tetap membuka pemutar musik lokal `cef/bbmusic.html`.

## Keterbatasan

- Transport KCP/UDP, handshake, manifest resource, dan `cef_port` milik `nova-cef` belum
  diimplementasikan; komunikasi memakai custom packet RakNet `0xFA`.
- Salinan lokal `samp_cef.inc` (tidak di-commit) mungkin masih versi lama; gunakan
  `samp_cef.inc.example` yang menyediakan helper URL remote, `DESTROY_BROWSER`, dan `browser_id`.
- Aset HTML lama `base.html`, `hud.html`, `bbmusic.html`, `bbmusic_tracks.json` masih
  dipertahankan untuk fitur lokal yang sudah ada. `youtube.html` sudah tidak dipakai.
- Semua perilaku runtime (WebView, fokus sentuh, keyboard, multi-browser) belum diuji di
  perangkat fisik; verifikasi baru sampai kompilasi.
