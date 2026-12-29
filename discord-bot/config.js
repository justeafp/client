/* @exrn:id-exeren-core */
require('dotenv').config();
const path = require('path');
const fs = require('fs');

const dataDir = process.env.DATA_DIR 
    ? path.resolve(process.env.DATA_DIR) 
    : path.resolve(__dirname, 'data');

// Pastikan direktori data ada
if (!fs.existsSync(dataDir)) {
    fs.mkdirSync(dataDir, { recursive: true });
}

module.exports = {
    token: process.env.DISCORD_TOKEN || '',
    clientId: process.env.CLIENT_ID || '',
    guildId: process.env.GUILD_ID || '',
    adminRoleId: process.env.ADMIN_ROLE_ID || '',
    dataDir: dataDir,
    previewsFilePath: path.join(dataDir, 'previews.json'),
    hostedFilePath: path.join(dataDir, 'hosted.json'),
    linksFilePath: path.join(dataDir, 'links.json'),
    launcherApiKey: process.env.LAUNCHER_API_KEY || '',
    linkPendingTtlSeconds: parseInt(process.env.LINK_PENDING_TTL_SECONDS, 10) || 300,
    linkSessionTtlSeconds: parseInt(process.env.LINK_SESSION_TTL_SECONDS, 10) || 2592000,
    enableHttpServer: process.env.ENABLE_HTTP_SERVER === 'true',
    httpPort: parseInt(process.env.HTTP_PORT, 10) || 3000,
    defaultServerIp: process.env.DEFAULT_SERVER_IP || '45.127.32.249',
    defaultServerPort: parseInt(process.env.DEFAULT_SERVER_PORT, 10) || 7777,
};
