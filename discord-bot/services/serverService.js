/* @exrn:id-exeren-core */
const fs = require('fs');
const config = require('../config');
const { querySampServer } = require('./sampQuery');

class ServerService {
    constructor() {
        this.filePath = config.hostedFilePath;
        this.ensureFileExists();
    }

    ensureFileExists() {
        try {
            if (!fs.existsSync(this.filePath)) {
                const initialData = {
                    servers: [
                        {
                            host: config.defaultServerIp,
                            port: config.defaultServerPort.toString()
                        }
                    ]
                };
                fs.writeFileSync(this.filePath, JSON.stringify(initialData, null, 4), 'utf8');
                console.log(`[ServerService] Inisialisasi hosted.json di ${this.filePath}`);
            }
        } catch (error) {
            console.error('[ServerService] Gagal memastikan hosted.json:', error);
        }
    }

    getHostedServers() {
        try {
            this.ensureFileExists();
            const data = fs.readFileSync(this.filePath, 'utf8');
            const parsed = JSON.parse(data);
            return parsed.servers || [];
        } catch (error) {
            console.error('[ServerService] Gagal membaca hosted.json:', error);
            return [{ host: config.defaultServerIp, port: config.defaultServerPort.toString() }];
        }
    }

    setPrimaryServer(host, port) {
        try {
            const data = {
                servers: [
                    {
                        host: host.trim(),
                        port: port.toString().trim()
                    }
                ]
            };
            fs.writeFileSync(this.filePath, JSON.stringify(data, null, 4), 'utf8');
            return data.servers[0];
        } catch (error) {
            console.error('[ServerService] Gagal menyimpan hosted.json:', error);
            throw error;
        }
    }

    async getCurrentServerStatus() {
        const servers = this.getHostedServers();
        if (servers.length === 0) {
            return { online: false, error: 'Tidak ada server terdaftar di hosted.json' };
        }
        const primary = servers[0];
        try {
            const status = await querySampServer(primary.host, parseInt(primary.port, 10));
            return status;
        } catch (error) {
            return {
                online: false,
                host: primary.host,
                port: primary.port,
                error: error.message
            };
        }
    }
}

module.exports = new ServerService();
