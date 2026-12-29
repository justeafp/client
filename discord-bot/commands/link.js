/* @exrn:id-exeren-core */
const { SlashCommandBuilder } = require('discord.js');
const linkService = require('../services/linkService');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('link')
        .setDescription('Tautkan akun Discord Anda dengan launcher ExSAMP')
        .addStringOption(option =>
            option.setName('kode')
                .setDescription('Kode tautan dari menu Pengaturan Discord RPC')
                .setRequired(true)),
    async execute(interaction) {
        const code = interaction.options.getString('kode');
        const result = linkService.completeLink(code, interaction.user.id, interaction.user.username);
        if (!result.ok) {
            await interaction.reply({ content: 'Gagal menautkan: ' + result.error, ephemeral: true });
            return;
        }
        await interaction.reply({
            content: 'Berhasil! Akun Discord **' + interaction.user.username + '** tertaut ke launcher ExSAMP. Kembali ke launcher untuk menyelesaikan proses.',
            ephemeral: true
        });
    }
};
