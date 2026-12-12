/* @exrn:id-exeren-core */
const fs = require('fs');
const config = require('../config');

// Default previews jika file belum ada
const defaultPreviews = [
    {
        imageUrl: "https://images.unsplash.com/photo-1542282088-72c9c27ed0cd?auto=format&fit=crop&w=800&q=80",
        title: "Los Santos Downtown",
        subtitle: "Nikmati roleplay kota metropolitan modern bersama ratusan warga aktif setiap harinya."
    },
    {
        imageUrl: "https://images.unsplash.com/photo-1511919884226-fd3cad34687c?auto=format&fit=crop&w=800&q=80",
        title: "Custom Supercars & Tuning",
        subtitle: "Koleksi puluhan kendaraan eksklusif dengan handling realistis dan audio memukau."
    },
    {
        imageUrl: "https://images.unsplash.com/photo-1503376780353-7e6692767b70?auto=format&fit=crop&w=800&q=80",
        title: "Komunitas Ramah & Seru",
        subtitle: "Bergabung bersama teman-teman baru dan rasakan keseruan bermain di ExSAMP Roleplay!"
    }
];

class PreviewService {
    constructor() {
        this.filePath = config.previewsFilePath;
        this.ensureFileExists();
    }

    ensureFileExists() {
        try {
            if (!fs.existsSync(this.filePath)) {
                fs.writeFileSync(this.filePath, JSON.stringify(defaultPreviews, null, 4), 'utf8');
                console.log(`[PreviewService] Inisialisasi previews.json dengan template default di ${this.filePath}`);
            }
        } catch (error) {
            console.error('[PreviewService] Gagal memastikan keberadaan previews.json:', error);
        }
    }

    getPreviews() {
        try {
            this.ensureFileExists();
            const data = fs.readFileSync(this.filePath, 'utf8');
            const parsed = JSON.parse(data);
            return Array.isArray(parsed) ? parsed : defaultPreviews;
        } catch (error) {
            console.error('[PreviewService] Gagal membaca previews.json:', error);
            return defaultPreviews;
        }
    }

    savePreviews(previews) {
        try {
            fs.writeFileSync(this.filePath, JSON.stringify(previews, null, 4), 'utf8');
            return true;
        } catch (error) {
            console.error('[PreviewService] Gagal menyimpan previews.json:', error);
            throw error;
        }
    }

    addPreview(title, subtitle, imageUrl) {
        const previews = this.getPreviews();
        const newItem = {
            imageUrl: imageUrl.trim(),
            title: title.trim(),
            subtitle: subtitle.trim()
        };
        previews.push(newItem);
        this.savePreviews(previews);
        return { item: newItem, index: previews.length, total: previews.length };
    }

    deletePreview(index) {
        const previews = this.getPreviews();
        if (index < 0 || index >= previews.length) {
            return null;
        }
        const removed = previews.splice(index, 1)[0];
        this.savePreviews(previews);
        return { removed, remaining: previews.length };
    }

    editPreview(index, newTitle, newSubtitle, newImageUrl) {
        const previews = this.getPreviews();
        if (index < 0 || index >= previews.length) {
            return null;
        }
        const item = previews[index];
        if (newTitle) item.title = newTitle.trim();
        if (newSubtitle) item.subtitle = newSubtitle.trim();
        if (newImageUrl) item.imageUrl = newImageUrl.trim();

        previews[index] = item;
        this.savePreviews(previews);
        return item;
    }
}

module.exports = new PreviewService();
