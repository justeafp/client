/* @exrn:id-exeren-core */
const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const previewService = require('../services/previewService');
const { hasAdminPermission } = require('../utils/permission');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('preview-edit')
        .setDescription('Ubah isi banner showcase CDN yang sudah ada di Launcher')
        .addIntegerOption(option =>
            option.setName('index')
                .setDescription('Nomor urut slide yang ingin diubah (Cek di /preview-list)')
                .setRequired(true)
                .setMinValue(1))
        .addStringOption(option =>
            option.setName('title')
                .setDescription('Judul baru (Opsional)')
                .setRequired(false))
        .addStringOption(option =>
            option.setName('subtitle')
                .setDescription('Deskripsi baru (Opsional)')
                .setRequired(false))
        .addStringOption(option =>
            option.setName('image_url')
                .setDescription('URL gambar baru (Opsional)')
                .setRequired(false)),

    async execute(interaction) {
        if (!hasAdminPermission(interaction)) {
            return interaction.reply({
                content: '❌ **Akses Ditolak:** Kamu tidak memiliki izin administrator untuk mengelola launcher!',
                ephemeral: true
            });
        }

        const inputIndex = interaction.options.getInteger('index');
        const zeroIndex = inputIndex - 1;
        const newTitle = interaction.options.getString('title');
        const newSubtitle = interaction.options.getString('subtitle');
        const newImageUrl = interaction.options.getString('image_url');

        if (!newTitle && !newSubtitle && !newImageUrl) {
            return interaction.reply({
                content: '⚠️ Harap masukkan setidaknya satu data yang ingin diubah (`title`, `subtitle`, atau `image_url`)!',
                ephemeral: true
            });
        }

        if (newImageUrl && !newImageUrl.startsWith('http://') && !newImageUrl.startsWith('https://')) {
            return interaction.reply({
                content: '❌ **URL Tidak Valid:** Link gambar harus diawali dengan `http://` atau `https://`!',
                ephemeral: true
            });
        }

        try {
            const updated = previewService.editPreview(zeroIndex, newTitle, newSubtitle, newImageUrl);

            if (!updated) {
                return interaction.reply({
                    content: `❌ **Slide #${inputIndex} tidak ditemukan!** Cek daftar dengan \`/preview-list\`.`,
                    ephemeral: true
                });
            }

            const embed = new EmbedBuilder()
                .setColor('#00E676')
                .setTitle(`✏️ Banner Slide #${inputIndex} Berhasil Diperbarui!`)
                .setDescription('Perubahan langsung tersinkronisasi ke Beranda Launcher pemain.')
                .addFields(
                    { name: '🏷️ Judul Baru', value: updated.title, inline: true },
                    { name: '📝 Deskripsi Baru', value: updated.subtitle },
                    { name: '🔗 Link Gambar', value: updated.imageUrl }
                )
                .setImage(updated.imageUrl)
                .setFooter({ text: 'ExSAMP Roleplay • Launcher Sync', iconURL: interaction.client.user.displayAvatarURL() })
                .setTimestamp();

            await interaction.reply({ embeds: [embed] });
        } catch (error) {
            console.error('Error in preview-edit:', error);
            await interaction.reply({
                content: `❌ Gagal mengedit preview: ${error.message}`,
                ephemeral: true
            });
        }
    }
};
