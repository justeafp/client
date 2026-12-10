package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Pembaca ZIP akses-acak berbasis central directory.
 *
 * Alasan: ZipInputStream harus membaca entri secara berurutan dan gagal pada
 * entri STORED yang memakai data descriptor (ukuran/CRC di belakang data) -
 * pola yang umum di file OBB. Dengan membaca central directory lewat
 * FileChannel (file:// atau content:// via ParcelFileDescriptor) semua ukuran,
 * CRC, dan offset entri sudah diketahui, sehingga entri STORED maupun DEFLATED
 * bisa dibaca langsung dan file tidak perlu disalin lebih dulu.
 */
public class RandomAccessZip implements Closeable {

    public static class Entry {
        public String name;
        public long crc;
        public long compressedSize;
        public long size;
        public int method;
        public long localHeaderOffset;
    }

    private static final int EOCD_SIG = 0x06054b50;
    private static final int CEN_SIG = 0x02014b50;
    private static final int LOC_SIG = 0x04034b50;

    private final ParcelFileDescriptor pfd;
    private final FileChannel channel;
    private final long length;
    private final List<Entry> entries = new ArrayList<>();

    public RandomAccessZip(Context context, Uri uri) throws IOException {
        ParcelFileDescriptor localPfd = null;
        FileChannel localChannel;
        try {
            if ("file".equalsIgnoreCase(uri.getScheme())) {
                localChannel = FileChannel.open(new java.io.File(uri.getPath()).toPath(), java.nio.file.StandardOpenOption.READ);
            } else {
                localPfd = context.getContentResolver().openFileDescriptor(uri, "r");
                if (localPfd == null) throw new IOException("Tidak bisa membuka file yang dipilih.");
                localChannel = new java.io.FileInputStream(localPfd.getFileDescriptor()).getChannel();
            }
        } catch (SecurityException e) {
            android.util.Log.e("DataImport", "OBB access denied (SecurityException) for " + uri, e);
            throw new IOException("Akses file ditolak. Salin OBB ke Downloads lalu pilih lagi.", e);
        } catch (java.io.FileNotFoundException e) {
            android.util.Log.e("DataImport", "OBB file not found (FileNotFoundException) for " + uri, e);
            throw new IOException("File OBB tidak ditemukan. Pilih ulang filenya.", e);
        } catch (IOException e) {
            android.util.Log.e("DataImport", "OBB open failed for " + uri + ": " + e.getClass().getSimpleName(), e);
            throw e;
        }
        pfd = localPfd;
        channel = localChannel;
        length = channel.size();
        readCentralDirectory();
    }

    public List<Entry> entries() {
        return entries;
    }

    private void readExactly(long pos, byte[] dst, int off, int len) throws IOException {
        ByteBuffer bb = ByteBuffer.wrap(dst, off, len);
        channel.position(pos);
        while (bb.hasRemaining()) {
            if (channel.read(bb) < 0) throw new EOFException();
        }
    }

    private void readCentralDirectory() throws IOException {
        int tailLen = (int) Math.min(length, 22 + 65535);
        byte[] tail = new byte[tailLen];
        readExactly(length - tailLen, tail, 0, tailLen);
        ByteBuffer tb = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN);
        int eocd = -1;
        for (int i = tailLen - 22; i >= 0; i--) {
            if (tb.getInt(i) == EOCD_SIG) { eocd = i; break; }
        }
        if (eocd < 0) throw new IOException("Bukan file ZIP/OBB yang valid (EOCD tidak ditemukan).");

        int count = Short.toUnsignedInt(tb.getShort(eocd + 10));
        long cdSize = Integer.toUnsignedLong(tb.getInt(eocd + 12));
        long cdOffset = Integer.toUnsignedLong(tb.getInt(eocd + 16));
        if (cdOffset + cdSize > length) throw new IOException("Central directory rusak.");

        byte[] cd = new byte[(int) cdSize];
        readExactly(cdOffset, cd, 0, cd.length);
        ByteBuffer cb = ByteBuffer.wrap(cd).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 0;
        for (int i = 0; i < count; i++) {
            if (pos + 46 > cd.length || cb.getInt(pos) != CEN_SIG) throw new IOException("Entri central directory rusak.");
            Entry e = new Entry();
            e.method = Short.toUnsignedInt(cb.getShort(pos + 10));
            e.crc = Integer.toUnsignedLong(cb.getInt(pos + 16));
            e.compressedSize = Integer.toUnsignedLong(cb.getInt(pos + 20));
            e.size = Integer.toUnsignedLong(cb.getInt(pos + 24));
            int nameLen = Short.toUnsignedInt(cb.getShort(pos + 28));
            int extraLen = Short.toUnsignedInt(cb.getShort(pos + 30));
            int commentLen = Short.toUnsignedInt(cb.getShort(pos + 32));
            e.localHeaderOffset = Integer.toUnsignedLong(cb.getInt(pos + 42));
            byte[] nameBytes = new byte[nameLen];
            cb.position(pos + 46);
            cb.get(nameBytes);
            e.name = new String(nameBytes, java.nio.charset.StandardCharsets.UTF_8);
            entries.add(e);
            pos += 46 + nameLen + extraLen + commentLen;
        }
    }

    /** Buka stream isi entri (didekompresi bila DEFLATED), diverifikasi CRC saat ditutup. */
    public InputStream openEntry(Entry e) throws IOException {
        byte[] header = new byte[30];
        readExactly(e.localHeaderOffset, header, 0, header.length);
        ByteBuffer hb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        if (hb.getInt(0) != LOC_SIG) throw new IOException("Local header rusak: " + e.name);
        int nameLen = Short.toUnsignedInt(hb.getShort(26));
        int extraLen = Short.toUnsignedInt(hb.getShort(28));
        long dataStart = e.localHeaderOffset + 30 + nameLen + extraLen;
        return new EntryInputStream(e, dataStart);
    }

    @Override
    public void close() throws IOException {
        try {
            channel.close();
        } finally {
            if (pfd != null) pfd.close();
        }
    }

    private class EntryInputStream extends InputStream {
        private final Entry entry;
        private final long dataStart;
        private long rawRead;
        private final CRC32 crc = new CRC32();
        private final Inflater inflater;
        private final byte[] rawBuf = new byte[64 * 1024];
        private int rawBufPos, rawBufLen;
        private boolean inflaterFinished;
        private boolean closed;
        private long produced;

        EntryInputStream(Entry entry, long dataStart) {
            this.entry = entry;
            this.dataStart = dataStart;
            this.inflater = entry.method == 8 ? new Inflater(true) : null;
        }

        private boolean fillRaw() throws IOException {
            if (rawRead >= entry.compressedSize) return false;
            int want = (int) Math.min(rawBuf.length, entry.compressedSize - rawRead);
            readExactly(dataStart + rawRead, rawBuf, 0, want);
            rawRead += want;
            rawBufPos = 0;
            rawBufLen = want;
            return true;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n <= 0 ? -1 : (one[0] & 0xFF);
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (closed) throw new IOException("Stream sudah ditutup");
            if (produced >= entry.size) {
                verifyAndFinish();
                return -1;
            }
            int want = (int) Math.min(len, entry.size - produced);
            int got;
            if (inflater == null) {
                if (rawBufPos >= rawBufLen && !fillRaw()) return -1;
                got = Math.min(want, rawBufLen - rawBufPos);
                System.arraycopy(rawBuf, rawBufPos, b, off, got);
                rawBufPos += got;
            } else {
                try {
                    got = inflater.inflate(b, off, want);
                    if (got == 0) {
                        if (inflater.finished()) { verifyAndFinish(); return -1; }
                        if (inflater.needsInput()) {
                            if (!fillRaw()) { verifyAndFinish(); return -1; }
                            inflater.setInput(rawBuf, 0, rawBufLen);
                        }
                        return read(b, off, len);
                    }
                } catch (DataFormatException ex) {
                    throw new IOException("Data terkompresi rusak: " + entry.name, ex);
                }
            }
            crc.update(b, off, got);
            produced += got;
            return got;
        }

        private void verifyAndFinish() throws IOException {
            if (closed) return;
            closed = true;
            if (inflater != null) inflater.end();
            if (produced != entry.size) {
                throw new IOException("Ukuran tidak cocok: " + entry.name + " (" + produced + "/" + entry.size + ")");
            }
            if (entry.crc != 0 && crc.getValue() != entry.crc) {
                throw new IOException("CRC tidak cocok: " + entry.name);
            }
        }

        @Override
        public void close() throws IOException {
            if (!closed) {
                closed = true;
                if (inflater != null) inflater.end();
            }
        }
    }
}