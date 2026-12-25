package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class IndonesiaServersTest {

    @Test
    public void parsesValidEntries() {
        String json = "{\"version\":1,\"servers\":[{\"name\":\"Nusantara\",\"address\":\"1.2.3.4:7777\",\"version\":\"R5\"}]}";
        List<IndonesiaServers.Entry> list = IndonesiaServers.parse(json);
        assertEquals(1, list.size());
        assertEquals("Nusantara", list.get(0).name);
        assertEquals("1.2.3.4:7777", list.get(0).address);
        assertEquals("R5", list.get(0).version);
    }

    @Test
    public void fallsBackNameToAddress() {
        String json = "{\"servers\":[{\"address\":\"5.6.7.8:7777\"}]}";
        List<IndonesiaServers.Entry> list = IndonesiaServers.parse(json);
        assertEquals(1, list.size());
        assertEquals("5.6.7.8:7777", list.get(0).name);
    }

    @Test
    public void skipsEntriesWithoutPort() {
        String json = "{\"servers\":[{\"name\":\"x\",\"address\":\"1.1.1.1\"},{\"name\":\"y\",\"address\":\"2.2.2.2:7777\"}]}";
        List<IndonesiaServers.Entry> list = IndonesiaServers.parse(json);
        assertEquals(1, list.size());
        assertEquals("2.2.2.2:7777", list.get(0).address);
    }

    @Test
    public void emptyListForEmptyServers() {
        List<IndonesiaServers.Entry> list = IndonesiaServers.parse("{\"servers\":[]}");
        assertTrue(list.isEmpty());
    }

    @Test
    public void malformedReturnsEmpty() {
        assertTrue(IndonesiaServers.parse("not json").isEmpty());
        assertTrue(IndonesiaServers.parse(null).isEmpty());
        assertTrue(IndonesiaServers.parse("").isEmpty());
    }
}
