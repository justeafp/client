package ro.exerenrzsampmobile.game.ui.widgets;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class OmpCefResourceCacheTest {

    private static byte[] encryptCbc(byte[] plaintext, byte[] key16, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key16, "AES"), new IvParameterSpec(iv));
        return cipher.doFinal(plaintext);
    }

    private static void write(ByteArrayOutputStream out, byte[] bytes) {
        out.write(bytes, 0, bytes.length);
    }

    @Test
    public void safeResourcePathRejectsTraversalAndReservedNames() {
        assertTrue(OmpCefResourceCache.isSafeResourcePath("res/index.pak"));
        assertTrue(OmpCefResourceCache.isSafeResourcePath("a.PAK"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath("../evil.pak"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath("a/../b.pak"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath("/abs.pak"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath("C:/x.pak"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath("con.pak"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath("dir/LPT1.pak"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath("file.txt"));
        assertFalse(OmpCefResourceCache.isSafeResourcePath(""));
        assertFalse(OmpCefResourceCache.isSafeResourcePath(null));
        StringBuilder longPath = new StringBuilder();
        for (int i = 0; i < 210; i++) longPath.append('a');
        longPath.append(".pak");
        assertFalse(OmpCefResourceCache.isSafeResourcePath(longPath.toString()));
    }

    @Test
    public void resolveUnderRejectsUnsafePaths() {
        File base = new File(System.getProperty("java.io.tmpdir"), "cef_cache_test");
        assertNull(OmpCefResourceCache.resolveUnder(base, "../x.pak"));
        assertNull(OmpCefResourceCache.resolveUnder(base, "/etc/x.pak"));
        File resolved = OmpCefResourceCache.resolveUnder(base, "sub/a.pak");
        assertNotNull(resolved);
    }

    @Test
    public void decodeUnencryptedMagicEntry() {
        byte[] payload = "hello-web".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out, "OCEF2".getBytes(StandardCharsets.US_ASCII));
        out.write(0);
        write(out, payload);
        assertArrayEquals(payload, OmpCefResourceCache.decodeResourceEntry(out.toByteArray(), null));
    }

    @Test
    public void decodeEncryptedMagicEntryUsesFirst16KeyBytes() throws Exception {
        byte[] key32 = new byte[32];
        for (int i = 0; i < 32; i++) key32[i] = (byte) (i + 1);
        byte[] key16 = Arrays.copyOf(key32, 16);
        byte[] iv = new byte[16];
        for (int i = 0; i < 16; i++) iv[i] = (byte) (0xA0 + i);
        byte[] payload = "<html>ok</html>".getBytes(StandardCharsets.UTF_8);
        byte[] ciphertext = encryptCbc(payload, key16, iv);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out, "OCEF2".getBytes(StandardCharsets.US_ASCII));
        out.write(1);
        write(out, iv);
        write(out, ciphertext);

        assertArrayEquals(payload, OmpCefResourceCache.decodeResourceEntry(out.toByteArray(), key32));
        assertNull(OmpCefResourceCache.decodeResourceEntry(out.toByteArray(), null));
    }

    @Test
    public void decodeLegacyEncryptedEntryWithoutMagic() throws Exception {
        byte[] key = new byte[16];
        for (int i = 0; i < 16; i++) key[i] = (byte) (0x30 + i);
        byte[] iv = new byte[16];
        for (int i = 0; i < 16; i++) iv[i] = (byte) (0x10 + i);
        byte[] payload = "legacy".getBytes(StandardCharsets.UTF_8);
        byte[] ciphertext = encryptCbc(payload, key, iv);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out, iv);
        write(out, ciphertext);

        assertArrayEquals(payload, OmpCefResourceCache.decodeResourceEntry(out.toByteArray(), key));
    }

    @Test
    public void decodeResourceEntryRejectsTruncatedAndShortKey() {
        assertNull(OmpCefResourceCache.decodeResourceEntry(new byte[] { 1, 2, 3 }, new byte[16]));
        byte[] bad = new byte[] { 'O', 'C', 'E', 'F', '2', 1, 0, 0 };
        assertNull(OmpCefResourceCache.decodeResourceEntry(bad, new byte[16]));
        byte[] shortKey = new byte[8];
        byte[] data = new byte[40];
        System.arraycopy("OCEF2".getBytes(StandardCharsets.US_ASCII), 0, data, 0, 5);
        data[5] = 1;
        assertNull(OmpCefResourceCache.decodeResourceEntry(data, shortKey));
    }

    @Test
    public void sha256HexMatchesKnownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                OmpCefResourceCache.sha256Hex("abc".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void mimeTypeOnlyAllowsKnownExtensions() {
        assertEquals("text/html", OmpCefResourceCache.mimeType("index.HTML"));
        assertEquals("application/javascript", OmpCefResourceCache.mimeType("a/b/c.js"));
        assertNull(OmpCefResourceCache.mimeType("file.exe"));
        assertNull(OmpCefResourceCache.mimeType("noext"));
    }
}
