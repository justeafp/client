package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class FaqLoaderTest {

    @Test
    public void parsesValidItems() {
        String json = "{\"faqs\":[{\"category\":\"Umum\",\"question\":\"Gratis?\",\"answer\":\"Ya\"}]}";
        List<FaqLoader.FaqItem> list = FaqLoader.parse(json);
        assertEquals(1, list.size());
        assertEquals("Umum", list.get(0).category);
        assertEquals("Gratis?", list.get(0).question);
        assertEquals("Ya", list.get(0).answer);
    }

    @Test
    public void skipsEmptyQA() {
        String json = "{\"faqs\":[{\"question\":\"\",\"answer\":\"x\"},{\"question\":\"y\",\"answer\":\"\"}]}";
        assertTrue(FaqLoader.parse(json).isEmpty());
    }

    @Test
    public void emptyArrayReturnsEmpty() {
        assertTrue(FaqLoader.parse("{\"faqs\":[]}").isEmpty());
    }

    @Test
    public void malformedReturnsEmpty() {
        assertTrue(FaqLoader.parse("not json").isEmpty());
        assertTrue(FaqLoader.parse(null).isEmpty());
        assertTrue(FaqLoader.parse("").isEmpty());
    }
}
