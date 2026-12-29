# 🤖 Bot Discord Pengelola Launcher SA-MP (ExSAMP Roleplay)

Bot ini berfungsi sebagai jembatan langsung antara **Discord** dan **Client Launcher Android** ExSAMP Roleplay. 
Melalui bot ini, Admin / Staf dapat mengelola:
- 🖼️ **Showcase Preview CDN** (`previews.json`) yang berputar di Beranda Launcher.
- 🎯 **Alamat IP & Port SA-MP Server** (`hosted.json`) yang dihubungkan di menu Play.
- 👥 **Realtime Server Status** (Monitoring jumlah player & ping server dari Discord).

---

## 📋 Fitur Utama (Slash Commands)

| Command | Penjelasan | Permission |
|---|---|---|
| `/preview-add` | Menambahkan banner gambar showcase baru ke Beranda Launcher | Admin / Staff |
| `/preview-list` | Melihat semua daftar banner gambar yang sedang aktif di Launcher | Semua Pengguna |
| `/preview-delete` | Menghapus salah satu banner berdasarkan nomor slide | Admin / Staff |
| `/preview-edit` | Mengubah judul, deskripsi, atau gambar slide yang ada | Admin / Staff |
| `/server-set` | Mengubah IP & Port SA-MP Server yang dibaca Launcher | Admin / Staff |
| `/server-status` | Cek status realtime server SA-MP (Pemain, Ping, Gamemode) | Semua Pengguna |
| `/launcher-info` | Melihat informasi sinkronisasi bot dengan launcher | Semua Pengguna |
| `/link` | Menautkan akun Discord dengan launcher memakai kode dari menu Pengaturan Discord RPC | Semua Pengguna |

---

## 🛠️ Persiapan & Pembuatan Bot Discord

1. Buka [Discord Developer Portal](https://discord.com/developers/applications).
2. Klik tombol **New Application**, beri nama (misal: `CCRP Launcher Bot`), lalu klik **Create**.
3. Masuk ke tab **Bot**:
   - Klik **Reset Token** dan simpan token bot (ini adalah `DISCORD_TOKEN`).
   - Aktifkan **Message Content Intent** dan **Server Members Intent** di bagian *Privileged Gateway Intents*.
4. Masuk ke tab **OAuth2** -> **URL Generator**:
   - Centang scopes: `bot` dan `applications.commands`.
   - Centang permissions: `Send Messages`, `Embed Links`, `Attach Files`, `Use Slash Commands`.
   - Copy URL yang dihasilkan dan buka di browser untuk mengundang bot ke server Discord kamu.
5. Salin **Application ID** di tab *General Information* (ini adalah `CLIENT_ID`).
6. Di Discord, klik kanan nama server kamu lalu klik **Copy Server ID** (ini adalah `GUILD_ID`).

---

## ⚙️ Konfigurasi `.env`

Salin atau buka file `.env` di folder bot, lalu sesuaikan:

```env
DISCORD_TOKEN=MTE5OD... (Token bot kamu)
CLIENT_ID=123456789... (Application ID bot)
GUILD_ID=987654321... (ID server Discord kamu)

# Role khusus admin (opsional, kosongkan jika cukup cek izin Administrator)
ADMIN_ROLE_ID=

# Lokasi penyimpanan file JSON launcher
# Di VPS (jika berdampingan dengan Nginx / Apache):
# DATA_DIR=/var/www/html
# Jika ingin disimpan di dalam folder bot sendiri:
DATA_DIR=./data

# Built-in HTTP server bawaan bot (jika belum pasang Nginx)
ENABLE_HTTP_SERVER=true
HTTP_PORT=3000

# Default SA-MP Server
DEFAULT_SERVER_IP=45.127.32.249
DEFAULT_SERVER_PORT=7777

# Auth akun Discord launcher (harus sama dengan DISCORD_LINK_KEY saat build APK)
LAUNCHER_API_KEY=MASUKKAN_KUNCI_ACAK_PANJANG
LINK_PENDING_TTL_SECONDS=300
LINK_SESSION_TTL_SECONDS=2592000
```

Endpoint HTTP auth akun (wajib header `X-Launcher-Key`): `POST /link/start`,
`GET /link/status?token=...`, `POST /link/unlink`. Panduan lengkap ada di
`docs/DISCORD-RPC-SETUP.md`.

---

## 🚀 Cara Menjalankan Bot

### 1. Di Komputer Lokal / Windows:
```bash
# 1. Masuk ke folder bot
cd discord-bot

# 2. Pasang dependencies
npm install

# 3. Daftarkan slash commands ke Discord
npm run deploy

# 4. Jalankan bot
npm start
```

---

### 2. Di VPS (Linux Ubuntu / Debian):

#### Langkah A: Upload Folder Bot ke VPS
Upload folder `discord-bot` ke VPS (misalnya di `/home/ccrp-bot`):
```bash
# Di terminal VPS:
cd /home/ccrp-bot
npm install
npm run deploy
```

#### Langkah B: Hubungkan dengan Nginx (Web Server)
Agar saat kamu ketik `/preview-add` file `previews.json` langsung tersimpan di folder web server VPS:
Di file `.env` di VPS, atur:
```env
DATA_DIR=/var/www/html
ENABLE_HTTP_SERVER=false
```
Pastikan folder `/var/www/html` memiliki izin tulis:
```bash
sudo chmod -R 775 /var/www/html
```

#### Langkah C: Jalankan Bot 24 Jam dengan PM2
```bash
# Pasang PM2 jika belum ada
sudo npm install -g pm2

# Jalankan bot di background
pm2 start index.js --name "ccrp-launcher-bot"

# Simpan agar otomatis berjalan saat VPS restart
pm2 save
pm2 startup
```

---

## 📱 Alur Kerja Otomatis ke Launcher Pemain

```
[ Admin Discord ]
       │
       ▼ (/preview-add)
[ Discord Bot JS ]
       │
       ▼ (Menulis file)
[ /var/www/html/previews.json di VPS ]
       │
       ▼ (HTTP GET)
[ Launcher APK di HP Pemain ]
       │
       ▼
[ Slider Showcase Berputar Mulus & Realtime! ✨ ]
```
Pemain cukup membuka launcher, dan gambar showcase terbaru langsung muncul tanpa perlu update atau download APK baru!
