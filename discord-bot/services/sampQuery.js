/* @exrn:id-exeren-core */
const dgram = require('dgram');

/**
 * Melakukan query UDP ke server SA-MP menggunakan protokol native SA-MP
 * @param {string} host IP / hostname server
 * @param {number} port Port server (default: 7777)
 * @param {number} timeout Waktu timeout dalam ms (default: 2500)
 */
function querySampServer(host, port = 7777, timeout = 2500) {
    return new Promise((resolve, reject) => {
        const client = dgram.createSocket('udp4');
        const startTime = Date.now();

        // Pisahkan IP menjadi 4 oktet
        const octets = host.split('.').map(o => parseInt(o, 10));
        if (octets.length !== 4) {
            return reject(new Error('Format host harus berupa IPv4 (contoh: 45.127.32.249)'));
        }

        // Buat packet SAMP 'i' (Information)
        // Header: 'SAMP' (4 bytes) + IP (4 bytes) + Port (2 bytes LE) + Opcode 'i' (1 byte)
        const packet = Buffer.alloc(11);
        packet.write('SAMP', 0);
        packet.writeUInt8(octets[0], 4);
        packet.writeUInt8(octets[1], 5);
        packet.writeUInt8(octets[2], 6);
        packet.writeUInt8(octets[3], 7);
        packet.writeUInt16LE(port, 8);
        packet.write('i', 10);

        let timer = setTimeout(() => {
            try { client.close(); } catch (e) {}
            reject(new Error(`Timeout: Server ${host}:${port} tidak merespons dalam ${timeout}ms`));
        }, timeout);

        client.on('message', (msg) => {
            clearTimeout(timer);
            const ping = Date.now() - startTime;
            try {
                // Respons format:
                // [0..10]: header SAMP + IP + Port + 'i'
                // [11]: password (1 byte bool)
                // [12..13]: players (2 bytes UInt16LE)
                // [14..15]: maxplayers (2 bytes UInt16LE)
                // [16..19]: hostname len (4 bytes UInt32LE)
                // [20..]: hostname string
                if (msg.length < 20) {
                    throw new Error('Ukuran respons terlalu pendek dari server');
                }

                let offset = 11;
                const password = msg.readUInt8(offset) === 1; offset += 1;
                const players = msg.readUInt16LE(offset); offset += 2;
                const maxplayers = msg.readUInt16LE(offset); offset += 2;

                const hostLen = msg.readUInt32LE(offset); offset += 4;
                const hostname = msg.toString('latin1', offset, offset + hostLen); offset += hostLen;

                const gamemodeLen = msg.readUInt32LE(offset); offset += 4;
                const gamemode = msg.toString('latin1', offset, offset + gamemodeLen); offset += gamemodeLen;

                const mapLen = msg.readUInt32LE(offset); offset += 4;
                const mapname = msg.toString('latin1', offset, offset + mapLen);

                client.close();
                resolve({
                    online: true,
                    host,
                    port,
                    hostname,
                    gamemode,
                    mapname,
                    players,
                    maxplayers,
                    password,
                    ping
                });
            } catch (err) {
                client.close();
                reject(err);
            }
        });

        client.on('error', (err) => {
            clearTimeout(timer);
            try { client.close(); } catch (e) {}
            reject(err);
        });

        client.send(packet, 0, packet.length, port, host, (err) => {
            if (err) {
                clearTimeout(timer);
                try { client.close(); } catch (e) {}
                reject(err);
            }
        });
    });
}

module.exports = {
    querySampServer
};
