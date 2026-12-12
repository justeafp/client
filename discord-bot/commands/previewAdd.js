/* @exrn:id-exeren-core */
const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const previewService = require('../services/previewService');
const { hasAdminPermission } = require('../utils/permission');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('preview-add')
        .setDescription('Tambah gambar banner showcase CDN baru ke Beranda Launcher CCRP')
        .addStringOption(option =>
            option.setName('title')
                .setDescription('Judul preview (contoh: Custom Supercars & Tuning)')
                .setRequired(true))
        .addStringOption(option =>
            option.setName('subtitle')
                .setDescription('Deskripsi singkat preview')
                .setRequired(true))
        .addStringOption(option =>
            option.setName('image_url')
                .setDescription('URL langsung gambar (CDN / Direct Link JPG/PNG)')
                .setRequired(true)),

    async execute(interaction) {
        if (!hasAdminPermission(interaction)) {
            return interaction.reply({
                content: '❌ **Akses Ditolak:** Kamu tidak memiliki izin administrator untuk mengelola launcher!',
                ephemeral: true
            });
        }

        const title = interaction.options.getString('title');
        const subtitle = interaction.options.getString('subtitle');
        const imageUrl = interaction.options.getString('image_url');

        // Validasi URL gambar sederhana
        if (!imageUrl.startsWith('http://') && !imageUrl.startsWith('https://')) {
            return interaction.reply({
                content: '❌ **URL Tidak Valid:** Link gambar harus diawali dengan `http://` atau `https://`!',
                ephemeral: true
            });
        }

        try {
            const { item, index, total } = previewService.addPreview(title, subtitle, imageUrl);

            const embed = new EmbedBuilder()
                .setColor('#E91E63')
                .setTitle('✅ Banner Showcase Berhasil Ditambahkan ke Launcher!')
                .setDescription('Banner baru ini akan langsung tampil di Beranda APK pemain tanpa perlu update aplikasi.')
                .addFields(
                    { name: '🏷️ Judul', value: item.title, inline: true },
                    { name: '🔢 Urutan Slide', value: `#${index} dari ${total}`, inline: true },
                    { name: '📝 Deskripsi', value: item.subtitle },
                    { name: '🔗 Link Gambar', value: item.imageUrl }
                )
                .setImage(item.imageUrl)
                .setFooter({ text: 'ExSAMP Roleplay • Launcher CDN Sync', iconURL: interaction.client.user.displayAvatarURL() })
                .setTimestamp();

            await interaction.reply({ embeds: [embed] });
        } catch (error) {
            console.error('Error in preview-add:', error);
            await interaction.reply({
                content: `❌ Gagal menambahkan preview: ${error.message}`,
                ephemeral: true
            });
        }
    }
};
