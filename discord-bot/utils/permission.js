/* @exrn:id-exeren-core */
const { PermissionsBitField } = require('discord.js');
const config = require('../config');

/**
 * Cek apakah user memiliki izin untuk menjalankan command administratif
 * @param {import('discord.js').ChatInputCommandInteraction} interaction 
 */
function hasAdminPermission(interaction) {
    if (!interaction.member) return false;

    // Cek Administrator permission
    if (interaction.member.permissions && interaction.member.permissions.has(PermissionsBitField.Flags.Administrator)) {
        return true;
    }

    // Cek Role khusus dari .env
    if (config.adminRoleId && interaction.member.roles) {
        if (interaction.member.roles.cache.has(config.adminRoleId)) {
            return true;
        }
    }

    return false;
}

module.exports = {
    hasAdminPermission
};
