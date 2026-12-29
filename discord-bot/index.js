/* @exrn:id-exeren-core */
const { Client, Collection, GatewayIntentBits, ActivityType } = require('discord.js');
const fs = require('fs');
const path = require('path');
const express = require('express');
const cors = require('cors');
const config = require('./config');
const linkService = require('./services/linkService');

// Inisialisasi Discord Client
const client = new Client({
    intents: [
        GatewayIntentBits.Guilds,
        GatewayIntentBits.GuildMessages
    ]
});

// Koleksi Command
client.commands = new Collection();
const commandsPath = path.join(__dirname, 'commands');
const commandFiles = fs.readdirSync(commandsPath).filter(file => file.endsWith('.js'));

for (const file of commandFiles) {
    const filePath = path.join(commandsPath, file);
    const command = require(filePath);
    if ('data' in command && 'execute' in command) {
        client.commands.set(command.data.name, command);
        console.log(`[Bot] Command terdaftar: ${command.data.name}`);
    } else {
        console.warn(`[Bot] File ${filePath} tidak memiliki format command yang valid.`);
    }
}

// Event: Bot Siap (Ready)
client.once('ready', () => {
    console.log(`===============================================`);
    console.log(`🤖 Bot Berhasil Login sebagai: ${client.user.tag}`);
    console.log(`📁 Data Directory: ${config.dataDir}`);
    console.log(`===============================================`);

    // Set Discord Activity Status
    client.user.setPresence({
        activities: [{
            name: 'Launcher ExSAMP RP | /preview-list',
            type: ActivityType.Watching
        }],
        status: 'online'
    });
});

// Event: Interaksi Slash Command
client.on('interactionCreate', async interaction => {
    if (!interaction.isChatInputCommand()) return;

    const command = client.commands.get(interaction.commandName);
    if (!command) {
        console.error(`Command tidak ditemukan: ${interaction.commandName}`);
        return;
    }

    try {
        await command.execute(interaction);
    } catch (error) {
        console.error(`Error saat menjalankan ${interaction.commandName}:`, error);
        const replyPayload = {
            content: '❌ Terjadi kesalahan saat memproses perintah ini!',
            ephemeral: true
        };
        if (interaction.replied || interaction.deferred) {
            await interaction.followUp(replyPayload);
        } else {
            await interaction.reply(replyPayload);
        }
    }
});

// Optional: Built-in Express Static Server
if (config.enableHttpServer) {
    const app = express();
    app.use(cors());
    app.use(express.json({ limit: '16kb' }));

    const checkLauncherKey = (req, res) => {
        if (!config.launcherApiKey) {
            res.status(503).json({ error: 'Link API belum dikonfigurasi (LAUNCHER_API_KEY)' });
            return false;
        }
        if (req.get('X-Launcher-Key') !== config.launcherApiKey) {
            res.status(401).json({ error: 'Unauthorized' });
            return false;
        }
        return true;
    };

    // Auth akun Discord lewat bot: mulai tautan, cek status, dan putuskan tautan.
    app.post('/link/start', (req, res) => {
        if (!checkLauncherKey(req, res)) return;
        res.json(linkService.start());
    });

    app.get('/link/status', (req, res) => {
        if (!checkLauncherKey(req, res)) return;
        const token = String(req.query.token || '');
        if (!token) {
            res.status(400).json({ error: 'token wajib diisi' });
            return;
        }
        res.json(linkService.status(token));
    });

    app.post('/link/unlink', (req, res) => {
        if (!checkLauncherKey(req, res)) return;
        const removed = linkService.unlink(req.body && req.body.sessionToken);
        res.json({ ok: removed });
    });

    // Layani file statis (previews.json, hosted.json, dll) langsung dari dataDir
    app.use(express.static(config.dataDir));

    // Endpoint status health-check
    app.get('/status', (req, res) => {
        res.json({
            status: 'online',
            bot: client.user ? client.user.tag : 'connecting',
            uptime: process.uptime(),
            timestamp: new Date().toISOString()
        });
    });

    app.listen(config.httpPort, () => {
        console.log(`🌐 Built-in Web Server berjalan di port ${config.httpPort}`);
        console.log(`🔗 Akses CDN Previews: http://localhost:${config.httpPort}/previews.json`);
        console.log(`🔗 Akses Hosted Servers: http://localhost:${config.httpPort}/hosted.json`);
    });
}

// Login ke Discord
if (config.token && config.token !== 'MASUKKAN_TOKEN_BOT_DISINI') {
    client.login(config.token).catch(err => {
        console.error('❌ Gagal login ke Discord:', err.message);
    });
} else {
    console.warn('⚠️ Token Discord belum diisi di file .env.');
    console.warn('   Silakan isi DISCORD_TOKEN, CLIENT_ID, dan GUILD_ID sebelum menjalankan bot.');
}
