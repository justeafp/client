/* @exrn:id-exeren-core */
const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const previewService = require('../services/previewService');
const serverService = require('../services/serverService');
const config = require('../config');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('launcher-info')
        .setDescription('Lihat ringkasan sinkronisasi Bot dengan Client Launcher APK'),

    async execute(interaction) {
        const previews = previewService.getPreviews();
        const servers = serverService.getHostedServers();
        const primary = servers[0] || { host: config.defaultServerIp, port: config.defaultServerPort };

        const embed = new EmbedBuilder()
            .setColor('#7C4DFF')
            .setTitle('🚀 Sistem Integrasi Discord Bot & Client Launcher')
            .setDescription('Bot ini bertindak sebagai jembatan langsung antara Discord dan Launcher SA-MP Mobile ExSAMP.')
            .addFields(
                { name: '🖼️ Total Banner Showcase', value: `**${previews.length} Slide** (\`previews.json\`)`, inline: true },
                { name: '🎯 Alamat SA-MP Primary', value: `\`${primary.host}:${primary.port}\` (\`hosted.json\`)`, inline: true },
                { name: '📂 Folder Sinkronisasi', value: `\`${config.dataDir}\``, inline: false },
                { name: '🌐 Built-in Web Server', value: config.enableHttpServer ? `Aktif di Port \`${config.httpPort}\`` : 'Nonaktif (Menggunakan Nginx/Apache)', inline: false }
            )
            .setFooter({ text: 'ExSAMP Roleplay • Launcher Sync Engine', iconURL: interaction.client.user.displayAvatarURL() })
            .setTimestamp();

        await interaction.reply({ embeds: [embed] });
    }
};
