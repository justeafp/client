package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

/**
 * Parser alamat server: satu fungsi bersama untuk editor, migrasi, dan pemakaian lain.
 * Format hasil selalu "host:port" dengan port eksplisit.
 */
public final class ServerAddress {

    public static final int DEFAULT_PORT = 7777;

    public static final class Result {
        public final String host;
        public final int port;
        public final String error;

        private Result(String host, int port, String error) {
            this.host = host;
            this.port = port;
            this.error = error;
        }

        public boolean isValid() {
            return error == null;
        }

        /* Normalisasi: host lowercase, port eksplisit. */
        public String normalized() {
            if (!isValid()) return null;
            return host + ":" + port;
        }
    }

    private ServerAddress() {
    }

    private static Result fail(String error) {
        return new Result(null, 0, error);
    }

    public static Result parse(String input) {
        if (input == null) return fail("Alamat tidak boleh kosong");
        String s = input.trim();
        if (s.isEmpty()) return fail("Alamat tidak boleh kosong");
        if (s.toLowerCase(java.util.Locale.ROOT).startsWith("samp://")) {
            s = s.substring("samp://".length());
        }
        if (s.isEmpty()) return fail("Alamat tidak boleh kosong");
        if (s.matches(".*\\s.*")) return fail("Alamat tidak boleh mengandung spasi");

        String host;
        String portStr = null;
        if (s.startsWith("[")) {
            /* IPv6: [::1]:7777 */
            int end = s.indexOf(']');
            if (end < 0) return fail("Format IPv6 harus [alamat]:port");
            host = s.substring(1, end);
            String rest = s.substring(end + 1);
            if (!rest.isEmpty()) {
                if (!rest.startsWith(":")) return fail("Format IPv6 harus [alamat]:port");
                portStr = rest.substring(1);
            }
            if (!isValidIpv6(host)) return fail("Alamat IPv6 tidak valid");
        } else {
            int colon = s.lastIndexOf(':');
            int first = s.indexOf(':');
            if (colon >= 0 && colon != first) {
                return fail("IPv6 harus ditulis dengan kurung: [::1]:7777");
            }
            if (colon >= 0) {
                host = s.substring(0, colon);
                portStr = s.substring(colon + 1);
            } else {
                host = s;
            }
            if (!isValidHost(host)) return fail("Host tidak valid");
        }

        int port = DEFAULT_PORT;
        if (portStr != null) {
            if (portStr.isEmpty() || !portStr.matches("\\d{1,5}")) return fail("Port tidak valid");
            try {
                port = Integer.parseInt(portStr);
            } catch (NumberFormatException e) {
                return fail("Port tidak valid");
            }
            if (port < 1 || port > 65535) return fail("Port harus 1-65535");
        }

        return new Result(host.toLowerCase(java.util.Locale.ROOT), port, null);
    }

    /* hostname atau IPv4 */
    private static boolean isValidHost(String host) {
        if (host == null || host.isEmpty() || host.length() > 253) return false;
        if (host.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            for (String part : host.split("\\.")) {
                int v = Integer.parseInt(part);
                if (v < 0 || v > 255) return false;
            }
            return true;
        }
        /* label huruf/angka/'-'/'_', tidak diawali/diakhiri '-' */
        return host.matches("[A-Za-z0-9]([A-Za-z0-9._-]*[A-Za-z0-9])?");
    }

    private static boolean isValidIpv6(String host) {
        if (host == null || host.isEmpty()) return false;
        try {
            return java.net.InetAddress.getByName(host) instanceof java.net.Inet6Address;
        } catch (Exception e) {
            return false;
        }
    }
}