/* @exrn:id-exeren-core */
const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const previewService = require('../services/previewService');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('preview-list')
        .setDescription('Lihat daftar seluruh banner showcase CDN yang sedang aktif di Launcher'),

    async execute(interaction) {
        const previews = previewService.getPreviews();

        if (!previews || previews.length === 0) {
            return interaction.reply({
                content: 'ℹ️ Belum ada banner showcase di launcher. Gunakan `/preview-add` untuk menambahkan.',
                ephemeral: true
            });
        }

        const embed = new EmbedBuilder()
            .setColor('#E91E63')
            .setTitle('📱 Daftar Banner Showcase di Launcher ExSAMP')
            .setDescription(`Total terdapat **${previews.length} banner** yang berputar secara otomatis di Beranda Launcher.`)
            .setFooter({ text: 'ExSAMP Roleplay • Gunakan /preview-delete untuk menghapus', iconURL: interaction.client.user.displayAvatarURL() })
            .setTimestamp();

        previews.forEach((item, idx) => {
            embed.addFields({
                name: `📌 Slide #${idx + 1}: ${item.title}`,
                value: `**Deskripsi:** ${item.subtitle}\n**Gambar:** [Klik Disini](${item.imageUrl})`
            });
        });

        // Set gambar preview dari slide pertama sebagai showcase embed
        if (previews[0] && previews[0].imageUrl) {
            embed.setThumbnail(previews[0].imageUrl);
        }

        await interaction.reply({ embeds: [embed] });
    }
};
