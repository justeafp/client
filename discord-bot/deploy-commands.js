/* @exrn:id-exeren-core */
const { REST, Routes } = require('discord.js');
const fs = require('fs');
const path = require('path');
const config = require('./config');

const commands = [];
const commandsPath = path.join(__dirname, 'commands');
const commandFiles = fs.readdirSync(commandsPath).filter(file => file.endsWith('.js'));

for (const file of commandFiles) {
    const filePath = path.join(commandsPath, file);
    const command = require(filePath);
    if ('data' in command && 'execute' in command) {
        commands.push(command.data.toJSON());
        console.log(`[Deploy] Memuat command: ${command.data.name}`);
    } else {
        console.warn(`[Deploy] File ${filePath} tidak memiliki properti data atau execute yang valid.`);
    }
}

const rest = new REST().setToken(config.token);

(async () => {
    try {
        if (!config.token || !config.clientId) {
            console.error('❌ DISCORD_TOKEN atau CLIENT_ID belum disetel di file .env!');
            process.exit(1);
        }

        console.log(`[Deploy] Memulai pendaftaran ${commands.length} application (/) commands...`);

        let data;
        if (config.guildId) {
            // Pendaftaran spesifik Guild (Instant update)
            data = await rest.put(
                Routes.applicationGuildCommands(config.clientId, config.guildId),
                { body: commands }
            );
            console.log(`✅ Berhasil mendaftarkan ${data.length} command ke Guild ID: ${config.guildId}`);
        } else {
            // Pendaftaran Global (Bisa memakan waktu hingga 1 jam di Discord)
            data = await rest.put(
                Routes.applicationCommands(config.clientId),
                { body: commands }
            );
            console.log(`✅ Berhasil mendaftarkan ${data.length} global application commands.`);
        }
    } catch (error) {
        console.error('❌ Terjadi kesalahan saat mendaftarkan command:', error);
    }
})();
