package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;

import ro.exerenrzsampmobile.launcher.utils.ServerProtocolResolver.Protocol;

public class ServerProtocolResolverTest {

    /* ===== parseRules ===== */

    private byte[] buildRulePacket(int ruleCount, String... kvPairs) {
        ByteBuffer buf = ByteBuffer.allocate(2048);
        buf.order(ByteOrder.LITTLE_ENDIAN);
        buf.put((byte) 'S');
        buf.put((byte) 'A');
        buf.put((byte) 'M');
        buf.put((byte) 'P');
        buf.put((byte) 127).put((byte) 0).put((byte) 0).put((byte) 1);
        buf.putShort((short) 7777);
        buf.put((byte) 'r');
        buf.putShort((short) ruleCount);
        for (int i = 0; i < kvPairs.length; i += 2) {
            byte[] k = kvPairs[i].getBytes();
            byte[] v = kvPairs[i + 1].getBytes();
            buf.put((byte) k.length);
            buf.put(k);
            buf.put((byte) v.length);
            buf.put(v);
        }
        byte[] result = new byte[buf.position()];
        buf.flip();
        buf.get(result);
        return result;
    }

    @Test
    public void parseRulesNormal() {
        byte[] pkt = buildRulePacket(2, "artwork", "Yes", "version", "0.3.DL");
        Map<String, String> rules = ServerProtocolResolver.parseRules(pkt);
        assertEquals("Yes", rules.get("artwork"));
        assertEquals("0.3.DL", rules.get("version"));
        assertEquals(2, rules.size());
    }

    @Test
    public void parseRulesTruncatedReturnsNull() {
        ByteBuffer buf = ByteBuffer.allocate(32);
        buf.order(ByteOrder.LITTLE_ENDIAN);
        buf.put((byte)'S').put((byte)'A').put((byte)'M').put((byte)'P');
        buf.put((byte)127).put((byte)0).put((byte)0).put((byte)1);
        buf.putShort((short)7777);
        buf.put((byte)'r');
        buf.putShort((short)3);
        buf.put((byte)4).put("test".getBytes());
        buf.put((byte)2).put("ok".getBytes());
        byte[] truncated = new byte[buf.position()];
        buf.flip();
        buf.get(truncated);
        assertNull(ServerProtocolResolver.parseRules(truncated));
    }

    @Test
    public void parseRulesFakeLengthReturnsNull() {
        ByteBuffer buf = ByteBuffer.allocate(32);
        buf.order(ByteOrder.LITTLE_ENDIAN);
        buf.put((byte)'S').put((byte)'A').put((byte)'M').put((byte)'P');
        buf.put((byte)127).put((byte)0).put((byte)0).put((byte)1);
        buf.putShort((short)7777);
        buf.put((byte)'r');
        buf.putShort((short)1);
        buf.put((byte) 255);
        byte[] pkt = new byte[buf.position()];
        buf.flip();
        buf.get(pkt);
        assertNull(ServerProtocolResolver.parseRules(pkt));
    }

    @Test
    public void parseRulesNullInput() {
        assertNull(ServerProtocolResolver.parseRules(null));
    }

    @Test
    public void parseRulesTooShort() {
        assertNull(ServerProtocolResolver.parseRules(new byte[5]));
    }

    /* ===== classify ===== */

    @Test
    public void classifyOpenMpDefaultIsDl() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("artwork", "Yes");
        rules.put("allowed_clients", "0.3.7, 0.3.DL");
        rules.put("version", "open.mp v1.1.0.1200");
        assertEquals(Protocol.DL, ServerProtocolResolver.classify(rules));
    }

    @Test
    public void classifyDlOnlyAllowedClients() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("artwork", "No");
        rules.put("allowed_clients", "0.3.DL");
        assertEquals(Protocol.DL, ServerProtocolResolver.classify(rules));
    }

    @Test
    public void classifyVersionRuleNeverSelectsDl() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("version", "0.3.DL");
        rules.put("artwork", "No");
        rules.put("allowed_clients", "0.3.7");
        assertEquals(Protocol.SAMP037, ServerProtocolResolver.classify(rules));
    }

    @Test
    public void classifyArtworkTrueIsDl() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("artwork", "true");
        assertEquals(Protocol.DL, ServerProtocolResolver.classify(rules));
    }

    @Test
    public void classifyArtwork1IsDl() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("artwork", "1");
        assertEquals(Protocol.DL, ServerProtocolResolver.classify(rules));
    }

    @Test
    public void classifyArtworkNoIsSamp037() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("artwork", "No");
        rules.put("allowed_clients", "0.3.7, 0.3.DL");
        assertEquals(Protocol.SAMP037, ServerProtocolResolver.classify(rules));
    }

    @Test
    public void classifyEmptyRulesIsUnknown() {
        assertEquals(Protocol.UNKNOWN, ServerProtocolResolver.classify(new LinkedHashMap<>()));
    }

    @Test
    public void classifyNullRulesIsUnknown() {
        assertEquals(Protocol.UNKNOWN, ServerProtocolResolver.classify(null));
    }

    @Test
    public void classifyCaseInsensitive() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("ARTWORK", "YES");
        assertEquals(Protocol.DL, ServerProtocolResolver.classify(rules));
    }

    @Test
    public void classifyNoRulesIsSamp037() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("weather", "1");
        rules.put("mapname", "San Andreas");
        assertEquals(Protocol.SAMP037, ServerProtocolResolver.classify(rules));
    }

    /* ===== helpers ===== */

    @Test
    public void versionStringDl() {
        assertEquals("0.3.DL-R1", ServerProtocolResolver.versionString(Protocol.DL));
    }

    @Test
    public void versionStringSamp037() {
        assertEquals("0.3.7", ServerProtocolResolver.versionString(Protocol.SAMP037));
    }

    @Test
    public void versionStringUnknown() {
        assertEquals("0.3.7", ServerProtocolResolver.versionString(Protocol.UNKNOWN));
    }

    @Test
    public void isDlTrue() {
        assertTrue(ServerProtocolResolver.isDl(Protocol.DL));
    }

    @Test
    public void isDlFalse() {
        assertFalse(ServerProtocolResolver.isDl(Protocol.SAMP037));
        assertFalse(ServerProtocolResolver.isDl(Protocol.UNKNOWN));
    }
}
