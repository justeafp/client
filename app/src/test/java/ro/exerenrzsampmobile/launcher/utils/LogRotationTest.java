package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public class LogRotationTest {
    private File tempDir;

    @Before
    public void setUp() throws Exception {
        tempDir = Files.createTempDirectory("logrot").toFile();
    }

    @After
    public void tearDown() {
        File[] files = tempDir.listFiles();
        if (files != null) {
            for (File f : files) f.delete();
        }
        tempDir.delete();
    }

    private File makeFile(String name, int bytes, long modified) throws Exception {
        File f = new File(tempDir, name);
        byte[] data = new byte[bytes];
        for (int i = 0; i < bytes; i++) data[i] = 'x';
        Files.write(f.toPath(), data);
        f.setLastModified(modified);
        return f;
    }

    @Test
    public void keepsAllWhenUnderLimits() throws Exception {
        List<File> files = new ArrayList<>();
        for (int i = 0; i < 3; i++) files.add(makeFile("log" + i + ".log", 100, 1000L + i));
        assertTrue(LogRotation.filesToDelete(files).isEmpty());
    }

    @Test
    public void deletesOldestWhenOverFileCount() throws Exception {
        List<File> files = new ArrayList<>();
        for (int i = 0; i < 15; i++) files.add(makeFile("log" + i + ".log", 100, 1000L + i));
        List<File> deleted = LogRotation.filesToDelete(files);
        assertEquals(5, deleted.size());
        assertEquals("log0.log", deleted.get(0).getName());
        assertEquals("log4.log", deleted.get(4).getName());
    }

    @Test
    public void deletesOldestWhenOverByteLimit() throws Exception {
        List<File> files = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            files.add(makeFile("big" + i + ".log", 9 * 1024 * 1024, 1000L + i));
        }
        List<File> deleted = LogRotation.filesToDelete(files);
        assertEquals(1, deleted.size());
        assertEquals("big0.log", deleted.get(0).getName());
    }

    @Test
    public void enforceDeletesFilesOnDisk() throws Exception {
        for (int i = 0; i < 12; i++) makeFile("app" + i + ".log", 10, 1000L + i);
        int deleted = LogRotation.enforce(tempDir, ".log");
        assertEquals(2, deleted);
        assertEquals(10, tempDir.listFiles((d, n) -> n.endsWith(".log")).length);
        assertFalse(new File(tempDir, "app0.log").exists());
        assertTrue(new File(tempDir, "app11.log").exists());
    }

    @Test
    public void handlesNullAndEmpty() {
        assertTrue(LogRotation.filesToDelete(null).isEmpty());
        assertTrue(LogRotation.filesToDelete(new ArrayList<>()).isEmpty());
    }
}
