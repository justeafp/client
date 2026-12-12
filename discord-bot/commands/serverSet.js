/* @exrn:id-exeren-core */
const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const serverService = require('../services/serverService');
const { hasAdminPermission } = require('../utils/permission');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('server-set')
        .setDescription('Ubah IP dan Port SA-MP Server yang diarahkan di Menu Play Launcher')
        .addStringOption(option =>
            option.setName('ip')
                .setDescription('IP server (contoh: 45.127.32.249)')
                .setRequired(true))
        .addIntegerOption(option =>
            option.setName('port')
                .setDescription('Port server (contoh: 7777)')
                .setRequired(true)
                .setMinValue(1)
                .setMaxValue(65535)),

    async execute(interaction) {
        if (!hasAdminPermission(interaction)) {
            return interaction.reply({
                content: '❌ **Akses Ditolak:** Kamu tidak memiliki izin administrator untuk mengelola launcher!',
                ephemeral: true
            });
        }

        const ip = interaction.options.getString('ip');
        const port = interaction.options.getInteger('port');

        try {
            const saved = serverService.setPrimaryServer(ip, port);

            const embed = new EmbedBuilder()
                .setColor('#2979FF')
                .setTitle('🎯 Alamat SA-MP Server Berhasil Diperbarui!')
                .setDescription('Seluruh pemain yang membuka menu **Play** di Launcher akan otomatis terhubung ke IP & Port baru ini.')
                .addFields(
                    { name: '🌐 IP Address', value: `\`${saved.host}\``, inline: true },
                    { name: '🔌 Port', value: `\`${saved.port}\``, inline: true },
                    { name: '📡 Endpoint File', value: '`hosted.json`', inline: true }
                )
                .setFooter({ text: 'ExSAMP Roleplay • Server Connector', iconURL: interaction.client.user.displayAvatarURL() })
                .setTimestamp();

            await interaction.reply({ embeds: [embed] });
        } catch (error) {
            console.error('Error in server-set:', error);
            await interaction.reply({
                content: `❌ Gagal menyimpan server: ${error.message}`,
                ephemeral: true
            });
        }
    }
};
