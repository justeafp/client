/* @exrn:id-exeren-core */
const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const previewService = require('../services/previewService');
const { hasAdminPermission } = require('../utils/permission');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('preview-delete')
        .setDescription('Hapus salah satu banner showcase CDN dari Launcher')
        .addIntegerOption(option =>
            option.setName('index')
                .setDescription('Nomor slide banner yang ingin dihapus (Cek di /preview-list)')
                .setRequired(true)
                .setMinValue(1)),

    async execute(interaction) {
        if (!hasAdminPermission(interaction)) {
            return interaction.reply({
                content: '❌ **Akses Ditolak:** Kamu tidak memiliki izin administrator untuk mengelola launcher!',
                ephemeral: true
            });
        }

        const inputIndex = interaction.options.getInteger('index');
        const zeroIndex = inputIndex - 1; // Ubah ke 0-based index

        try {
            const result = previewService.deletePreview(zeroIndex);

            if (!result) {
                return interaction.reply({
                    content: `❌ **Slide #${inputIndex} tidak ditemukan!** Periksa kembali nomor urut menggunakan command \`/preview-list\`.`,
                    ephemeral: true
                });
            }

            const embed = new EmbedBuilder()
                .setColor('#FF5252')
                .setTitle('🗑️ Banner Showcase Berhasil Dihapus!')
                .setDescription(`Slide **#${inputIndex}** telah dihapus dari antrean launcher.`)
                .addFields(
                    { name: '🏷️ Judul yang Dihapus', value: result.removed.title, inline: true },
                    { name: '📊 Sisa Banner', value: `${result.remaining} banner tersisa`, inline: true }
                )
                .setFooter({ text: 'ExSAMP Roleplay • Launcher Sync', iconURL: interaction.client.user.displayAvatarURL() })
                .setTimestamp();

            await interaction.reply({ embeds: [embed] });
        } catch (error) {
            console.error('Error in preview-delete:', error);
            await interaction.reply({
                content: `❌ Gagal menghapus preview: ${error.message}`,
                ephemeral: true
            });
        }
    }
};
