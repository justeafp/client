/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.launcher.discord;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import ro.exerenrzsampmobile.launcher.BuildConfig;
import ro.exerenrzsampmobile.launcher.utils.Utils;

/**
 * Pengendali siklus hidup Discord Rich Presence untuk launcher dan game.

 * Semua panggilan native dijalankan di satu thread worker agar tidak
 * memblokir UI. Default MATI; bila nonaktif tidak ada koneksi ke Discord.
 */
public final class DiscordRpcController {
    private static final String TAG = "ExSampDiscord";
    private static final String PREFS = "samp_settings";
    private static final DiscordRpcController INSTANCE = new DiscordRpcController();

    public static DiscordRpcController get(Context context) {
        INSTANCE.ensure(context);
        return INSTANCE;
    }

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "exsamp-discord-rpc");
        t.setDaemon(true);
        return t;
    });
    private final Handler main = new Handler(Looper.getMainLooper());

    private volatile Context appContext;
    private volatile DiscordRpcConfig config = new DiscordRpcConfig(false, 0L, true, true, DiscordActivity.STATUS_DISPLAY_NAME);
    private volatile PresenceSnapshot snapshot;
    private volatile boolean gameActive;
    private ScheduledFuture<?> ticker;
    private volatile long sessionStartEpochSeconds;
    private volatile String lastPushedJson = "";
    private volatile long lastPushedAppId = 0L;

    private DiscordRpcController() {
    }

    private synchronized void ensure(Context context) {
        if (context == null) {
            return;
        }
        if (appContext == null) {
            appContext = context.getApplicationContext();
            SharedPreferences prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            config = DiscordRpcConfig.load(prefs, BuildConfig.DISCORD_APP_ID);
            snapshot = PresenceSnapshot.launcher("", 0L);
        }
    }

    public void attachLauncher(Activity activity) {
        if (activity == null) {
            return;
        }
        ensure(activity);
        DiscordSdkBridge.attach(activity);
        reloadConfig();
        if (!gameActive) {
            snapshot = PresenceSnapshot.launcher("", 0L);
        }
        pushIfChanged();
        updateTicker();
    }

    public void onGameStarted(Activity activity, String serverName, String version) {
        if (activity == null) {
            return;
        }
        ensure(activity);
        DiscordSdkBridge.attach(activity);
        gameActive = true;
        sessionStartEpochSeconds = System.currentTimeMillis() / 1000L;
        snapshot = PresenceSnapshot.connecting(serverName, version, sessionStartEpochSeconds);
        reloadConfig();
        pushIfChanged();
        updateTicker();
    }

    public void onServerConnected(String serverName, int players, int maxPlayers) {
        String version = snapshot == null ? "" : snapshot.version();
        long start = sessionStartEpochSeconds > 0L ? sessionStartEpochSeconds : System.currentTimeMillis() / 1000L;
        sessionStartEpochSeconds = start;
        gameActive = true;
        snapshot = PresenceSnapshot.playing(serverName, version, players, maxPlayers, start);
        pushIfChanged();
    }

    public void onPlayersUpdated(int players, int maxPlayers) {
        PresenceSnapshot current = snapshot;
        if (current == null || current.mode() != PresenceSnapshot.Mode.PLAYING) {
            return;
        }
        PresenceSnapshot next = current.withPlayers(players, maxPlayers);
        if (next.sameContent(current)) {
            return;
        }
        snapshot = next;
        pushIfChanged();
    }

    public void onServerDisconnected() {
        PresenceSnapshot current = snapshot;
        String version = current == null ? "" : current.version();
        long start = sessionStartEpochSeconds > 0L ? sessionStartEpochSeconds : System.currentTimeMillis() / 1000L;
        snapshot = PresenceSnapshot.launcher(version, start);
        pushIfChanged();
    }

    public void onGameStopped() {
        gameActive = false;
        snapshot = PresenceSnapshot.launcher("", 0L);
        clearPresence();
        lastPushedJson = "";
        lastPushedAppId = 0L;
        stopTicker();
    }

    public void onSettingsChanged(Context context) {
        ensure(context);
        reloadConfig();
        pushIfChanged();
        updateTicker();
        if (config == null || !config.enabled) {
            clearPresence();
        }
    }

    public void clearPresence() {
        worker.execute(() -> {
            try {
                DiscordSdkBridge.clear();
            } catch (Throwable t) {
                Log.w(TAG, "clear presence gagal: " + t.getClass().getSimpleName());
            }
        });
    }

    public DiscordRpcConfig config() {
        return config;
    }

    public PresenceSnapshot snapshot() {
        return snapshot;
    }

    private void reloadConfig() {
        Context ctx = appContext;
        if (ctx == null) {
            return;
        }
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        config = DiscordRpcConfig.load(prefs, BuildConfig.DISCORD_APP_ID);
    }

    private void pushIfChanged() {
        final DiscordRpcConfig cfg = config;
        final PresenceSnapshot snap = snapshot;
        if (cfg == null || !cfg.enabled || cfg.applicationId <= 0L || snap == null) {
            return;
        }
        Context ctx = appContext;
        String website = ctx == null ? "" : ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("discord_rpc_website_url", Utils.github);
        DiscordActivity activity = DiscordActivityBuilder.build(
                snap, cfg.showButtons, cfg.showParty, cfg.statusDisplay, Utils.discord, website);
        final String json = activity.toJson();
        final long appId = cfg.applicationId;
        if (json.equals(lastPushedJson) && appId == lastPushedAppId) {
            return;
        }
        lastPushedJson = json;
        lastPushedAppId = appId;
        worker.execute(() -> {
            try {
                if (!DiscordSdkBridge.setApplicationId(appId)) {
                    return;
                }
                DiscordSdkBridge.update(appId, json);
            } catch (Throwable t) {
                Log.w(TAG, "update presence gagal: " + t.getClass().getSimpleName());
            }
        });
    }

    private synchronized void updateTicker() {
        final DiscordRpcConfig cfg = config;
        if (cfg == null || !cfg.enabled) {
            stopTicker();
            return;
        }
        if (ticker != null && !ticker.isCancelled()) {
            return;
        }
        ticker = worker.scheduleAtFixedRate(() -> {
            DiscordRpcConfig current = config;
            if (current == null || !current.enabled) {
                return;
            }
            try {
                DiscordSdkBridge.tick();
            } catch (Throwable ignored) {
            }
        }, 1L, 1L, TimeUnit.SECONDS);
    }

    private synchronized void stopTicker() {
        if (ticker != null) {
            ticker.cancel(false);
            ticker = null;
        }
    }
}
