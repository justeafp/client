/* @exrn:id-exeren-core */
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const config = require('../config');

const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function randomCode(length) {
    let code = '';
    const bytes = crypto.randomBytes(length);
    for (let i = 0; i < length; i++) {
        code += ALPHABET[bytes[i] % ALPHABET.length];
    }
    return code;
}

function randomToken() {
    return crypto.randomBytes(24).toString('hex');
}

class LinkService {
    constructor(options) {
        this.linksFilePath = options.linksFilePath;
        this.pendingTtlMs = options.pendingTtlSeconds * 1000;
        this.sessionTtlMs = options.sessionTtlSeconds * 1000;
        this.pending = new Map();
        this.sessions = new Map();
        this.load();
    }

    load() {
        try {
            if (!fs.existsSync(this.linksFilePath)) return;
            const raw = JSON.parse(fs.readFileSync(this.linksFilePath, 'utf8'));
            const now = Date.now();
            for (const [token, session] of Object.entries(raw.sessions || {})) {
                if (session && session.expiresAt > now) {
                    this.sessions.set(token, session);
                }
            }
        } catch (error) {
            console.error('[Link] Gagal membaca links.json:', error.message);
        }
    }

    save() {
        try {
            const dir = path.dirname(this.linksFilePath);
            if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
            const data = { sessions: Object.fromEntries(this.sessions) };
            fs.writeFileSync(this.linksFilePath, JSON.stringify(data, null, 2));
        } catch (error) {
            console.error('[Link] Gagal menyimpan links.json:', error.message);
        }
    }

    start() {
        const now = Date.now();
        for (const [token, entry] of this.pending) {
            if (entry.expiresAt <= now) this.pending.delete(token);
        }
        const code = randomCode(8);
        const pollToken = randomToken();
        this.pending.set(pollToken, {
            code,
            pollToken,
            expiresAt: now + this.pendingTtlMs,
            discordUserId: null,
            username: ''
        });
        return {
            code,
            pollToken,
            expiresIn: Math.floor(this.pendingTtlMs / 1000),
            command: '/link ' + code
        };
    }

    status(pollToken) {
        const entry = this.pending.get(pollToken);
        if (!entry) return { status: 'expired' };
        const now = Date.now();
        if (entry.expiresAt <= now) {
            this.pending.delete(pollToken);
            return { status: 'expired' };
        }
        if (!entry.discordUserId) {
            return {
                status: 'pending',
                expiresIn: Math.max(0, Math.floor((entry.expiresAt - now) / 1000))
            };
        }
        this.pending.delete(pollToken);
        const sessionToken = randomToken();
        const expiresAt = now + this.sessionTtlMs;
        this.sessions.set(sessionToken, {
            userId: entry.discordUserId,
            username: entry.username,
            createdAt: now,
            expiresAt
        });
        this.save();
        return {
            status: 'linked',
            userId: entry.discordUserId,
            username: entry.username,
            sessionToken,
            expiresIn: Math.floor(this.sessionTtlMs / 1000)
        };
    }

    completeLink(code, userId, username) {
        const normalized = String(code || '').trim().toUpperCase();
        const now = Date.now();
        for (const [pollToken, entry] of this.pending) {
            if (entry.code !== normalized) continue;
            if (entry.expiresAt <= now) {
                this.pending.delete(pollToken);
                return { ok: false, error: 'Kode kedaluwarsa' };
            }
            if (entry.discordUserId) {
                return { ok: false, error: 'Kode sudah dipakai' };
            }
            entry.discordUserId = String(userId);
            entry.username = String(username || '');
            return { ok: true };
        }
        return { ok: false, error: 'Kode tidak ditemukan' };
    }

    unlink(sessionToken) {
        const removed = this.sessions.delete(String(sessionToken || ''));
        if (removed) this.save();
        return removed;
    }

    verify(sessionToken) {
        const session = this.sessions.get(String(sessionToken || ''));
        if (!session) return null;
        if (session.expiresAt <= Date.now()) {
            this.sessions.delete(String(sessionToken));
            this.save();
            return null;
        }
        return session;
    }
}

module.exports = new LinkService({
    linksFilePath: config.linksFilePath,
    pendingTtlSeconds: config.linkPendingTtlSeconds,
    sessionTtlSeconds: config.linkSessionTtlSeconds
});
module.exports.LinkService = LinkService;
