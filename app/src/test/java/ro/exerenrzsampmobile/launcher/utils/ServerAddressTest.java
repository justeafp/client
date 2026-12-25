package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ServerAddressTest {
    @Test
    public void hostnameUsesDefaultPort() {
        ServerAddress.Result result = ServerAddress.parse(" Example.COM ");

        assertTrue(result.isValid());
        assertEquals("example.com", result.host);
        assertEquals(ServerAddress.DEFAULT_PORT, result.port);
        assertEquals("example.com:7777", result.normalized());
    }

    @Test
    public void sampSchemeIsAccepted() {
        ServerAddress.Result result = ServerAddress.parse("SAMP://server.example:8888");

        assertTrue(result.isValid());
        assertEquals("server.example:8888", result.normalized());
    }

    @Test
    public void ipv4AndExplicitPortAreAccepted() {
        ServerAddress.Result result = ServerAddress.parse("192.168.1.10:1234");

        assertTrue(result.isValid());
        assertEquals("192.168.1.10", result.host);
        assertEquals(1234, result.port);
    }

    @Test
    public void bracketedIpv6IsAccepted() {
        ServerAddress.Result result = ServerAddress.parse("[::1]:7777");

        assertTrue(result.isValid());
        assertEquals("::1", result.host);
        assertEquals(7777, result.port);
    }

    @Test
    public void unbracketedIpv6IsRejected() {
        assertFalse(ServerAddress.parse("2001:db8::1:7777").isValid());
    }

    @Test
    public void invalidPortIsRejected() {
        assertFalse(ServerAddress.parse("server.example:0").isValid());
        assertFalse(ServerAddress.parse("server.example:65536").isValid());
        assertFalse(ServerAddress.parse("server.example:abc").isValid());
    }

    @Test
    public void invalidHostAndWhitespaceAreRejected() {
        assertFalse(ServerAddress.parse("bad host:7777").isValid());
        assertFalse(ServerAddress.parse("256.1.1.1").isValid());
        assertFalse(ServerAddress.parse("").isValid());
        assertFalse(ServerAddress.parse(null).isValid());
    }
}
