/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.launcher.discord;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Klien HTTP untuk auth akun Discord lewat bot ExSAMP.
 *
 * Alur: start() membuat kode + pollToken; pengguna menjalankan /link <kode> di
 * Discord; status() dipoll sampai linked dan mengembalikan sessionToken.
 * Semua panggilan blocking; controller menjalankannya di thread IO.
 */
public final class DiscordLinkClient {
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 8000;
    private static final String HEADER_KEY = "X-Launcher-Key";

    private DiscordLinkClient() {
    }

    public static final class LinkException extends Exception {
        public final int httpCode;

        public LinkException(int httpCode, String message) {
            super(message);
            this.httpCode = httpCode;
        }
    }

    public static final class StartResult {
        public final String code;
        public final String pollToken;
        public final int expiresInSeconds;
        public final String command;

        StartResult(String code, String pollToken, int expiresInSeconds, String command) {
            this.code = code;
            this.pollToken = pollToken;
            this.expiresInSeconds = expiresInSeconds;
            this.command = command;
        }
    }

    public static final class StatusResult {
        public final String status;
        public final String userId;
        public final String username;
        public final String sessionToken;
        public final int expiresInSeconds;

        StatusResult(String status, String userId, String username, String sessionToken, int expiresInSeconds) {
            this.status = status;
            this.userId = userId;
            this.username = username;
            this.sessionToken = sessionToken;
            this.expiresInSeconds = expiresInSeconds;
        }
    }

    public static StartResult start(String baseUrl, String launcherKey) throws IOException, LinkException {
        JSONObject body = requestJson("POST", baseUrl + "/link/start", launcherKey, "{}");
        String code = body.optString("code", "");
        String pollToken = body.optString("pollToken", "");
        if (code.isEmpty() || pollToken.isEmpty()) {
            throw new LinkException(0, "Respons server tidak lengkap");
        }
        String command = body.optString("command", "/link " + code);
        return new StartResult(code, pollToken, body.optInt("expiresIn", 300), command);
    }

    public static StatusResult status(String baseUrl, String launcherKey, String pollToken) throws IOException, LinkException {
        String encoded = URLEncoder.encode(pollToken == null ? "" : pollToken, StandardCharsets.UTF_8.name());
        JSONObject body = requestJson("GET", baseUrl + "/link/status?token=" + encoded, launcherKey, null);
        return new StatusResult(
                body.optString("status", "pending"),
                body.optString("userId", ""),
                body.optString("username", ""),
                body.optString("sessionToken", ""),
                body.optInt("expiresIn", 0));
    }

    public static void unlink(String baseUrl, String launcherKey, String sessionToken) throws IOException, LinkException {
        JSONObject payload = new JSONObject();
        try {
            payload.put("sessionToken", sessionToken == null ? "" : sessionToken);
        } catch (JSONException ignored) {
        }
        requestJson("POST", baseUrl + "/link/unlink", launcherKey, payload.toString());
    }

    private static JSONObject requestJson(String method, String urlText, String launcherKey, String body)
            throws IOException, LinkException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(urlText);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/json");
            if (launcherKey != null && !launcherKey.isEmpty()) {
                connection.setRequestProperty(HEADER_KEY, launcherKey);
            }
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            String text = readAll(stream);
            JSONObject json = text.isEmpty() ? new JSONObject() : new JSONObject(text);
            if (code < 200 || code >= 300) {
                throw new LinkException(code, json.optString("error", "HTTP " + code));
            }
            return json;
        } catch (JSONException e) {
            throw new LinkException(0, "Respons server tidak valid");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
