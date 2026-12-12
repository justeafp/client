/* @exrn:id-exeren-core */
const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const serverService = require('../services/serverService');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('server-status')
        .setDescription('Cek status realtime server SA-MP (Pemain online, ping, gamemode)'),

    async execute(interaction) {
        await interaction.deferReply();

        try {
            const status = await serverService.getCurrentServerStatus();

            if (!status.online) {
                const embedOffline = new EmbedBuilder()
                    .setColor('#D50000')
                    .setTitle('🔴 Server SA-MP Sedang Offline / Tidak Merespons')
                    .setDescription(`Tidak dapat menghubungi server di \`${status.host}:${status.port}\`\n*Error: ${status.error}*`)
                    .setFooter({ text: 'ExSAMP Roleplay • Realtime Query', iconURL: interaction.client.user.displayAvatarURL() })
                    .setTimestamp();

                return interaction.editReply({ embeds: [embedOffline] });
            }

            const embedOnline = new EmbedBuilder()
                .setColor('#00E676')
                .setTitle(`🟢 ${status.hostname}`)
                .setDescription('Status realtime server yang saat ini terhubung ke Client Launcher:')
                .addFields(
                    { name: '👥 Pemain Online', value: `**${status.players} / ${status.maxplayers}**`, inline: true },
                    { name: '⚡ Latensi / Ping', value: `\`${status.ping} ms\``, inline: true },
                    { name: '🔒 Password', value: status.password ? 'Ya (Terkunci)' : 'Tidak (Terbuka)', inline: true },
                    { name: '🎮 Mode Game', value: status.gamemode || 'ExSAMP RP', inline: true },
                    { name: '🗺️ Map', value: status.mapname || 'San Andreas', inline: true },
                    { name: '🌐 Alamat Host', value: `\`${status.host}:${status.port}\``, inline: true }
                )
                .setFooter({ text: 'ExSAMP Roleplay • Realtime Status', iconURL: interaction.client.user.displayAvatarURL() })
                .setTimestamp();

            await interaction.editReply({ embeds: [embedOnline] });
        } catch (error) {
            console.error('Error in server-status:', error);
            await interaction.editReply({
                content: `❌ Gagal mengambil status server: ${error.message}`
            });
        }
    }
};
