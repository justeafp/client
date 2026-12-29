/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.launcher.discord;

/**
 * Sumber data yang aman untuk presence: nama server (tampilan), mode, versi
 * SA-MP, jumlah pemain, dan waktu sesi mulai. Tidak memuat IP, port, nickname,
 * maupun password.
 */
public final class PresenceSnapshot {
    public enum Mode {
        LAUNCHER,
        CONNECTING,
        PLAYING
    }

    private final Mode mode;
    private final String serverName;
    private final String version;
    private final int players;
    private final int maxPlayers;
    private final long startedAtEpochSeconds;

    private PresenceSnapshot(Mode mode, String serverName, String version,
                             int players, int maxPlayers, long startedAtEpochSeconds) {
        this.mode = mode;
        this.serverName = serverName == null ? "" : serverName;
        this.version = version == null ? "" : version;
        this.players = players < 0 ? 0 : players;
        this.maxPlayers = maxPlayers < 0 ? 0 : maxPlayers;
        this.startedAtEpochSeconds = startedAtEpochSeconds < 0 ? 0 : startedAtEpochSeconds;
    }

    public static PresenceSnapshot launcher(String version, long startedAtEpochSeconds) {
        return new PresenceSnapshot(Mode.LAUNCHER, "", version, 0, 0, startedAtEpochSeconds);
    }

    public static PresenceSnapshot connecting(String serverName, String version, long startedAtEpochSeconds) {
        return new PresenceSnapshot(Mode.CONNECTING, serverName, version, 0, 0, startedAtEpochSeconds);
    }

    public static PresenceSnapshot playing(String serverName, String version,
                                           int players, int maxPlayers, long startedAtEpochSeconds) {
        return new PresenceSnapshot(Mode.PLAYING, serverName, version, players, maxPlayers, startedAtEpochSeconds);
    }

    public PresenceSnapshot withPlayers(int current, int max) {
        return new PresenceSnapshot(mode, serverName, version, current, max, startedAtEpochSeconds);
    }

    public Mode mode() {
        return mode;
    }

    public String serverName() {
        return serverName;
    }

    public String version() {
        return version;
    }

    public int players() {
        return players;
    }

    public int maxPlayers() {
        return maxPlayers;
    }

    public long startedAtEpochSeconds() {
        return startedAtEpochSeconds;
    }

    public boolean sameContent(PresenceSnapshot other) {
        if (other == null) {
            return false;
        }
        return mode == other.mode
                && serverName.equals(other.serverName)
                && version.equals(other.version)
                && players == other.players
                && maxPlayers == other.maxPlayers
                && startedAtEpochSeconds == other.startedAtEpochSeconds;
    }
}
