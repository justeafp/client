/* @exrn:id-exeren-core */
package ro.exerenrzsampmobile.game.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Looper;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.MotionEvent;

import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.joom.paranoid.Obfuscate;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.util.Arrays;
import java.util.Objects;

import org.json.JSONArray;

import ro.exerenrzsampmobile.game.SAMP;
import ro.exerenrzsampmobile.game.ui.widgets.ButtonPanel;
import ro.exerenrzsampmobile.game.ui.widgets.Chat;
import ro.exerenrzsampmobile.game.ui.widgets.Copyright;
import ro.exerenrzsampmobile.game.ui.widgets.CEFBrowser;
import ro.exerenrzsampmobile.game.ui.widgets.CefOwner;
import ro.exerenrzsampmobile.game.ui.widgets.Dialog;
import ro.exerenrzsampmobile.game.ui.widgets.EditObject;
import ro.exerenrzsampmobile.game.ui.widgets.HeightProvider;
import ro.exerenrzsampmobile.game.ui.widgets.Keyboard;
import ro.exerenrzsampmobile.game.ui.widgets.LoadingScreen;
import ro.exerenrzsampmobile.game.ui.widgets.OmpCefResourceCache;
import ro.exerenrzsampmobile.game.ui.widgets.Scoreboard;
import ro.exerenrzsampmobile.game.ui.widgets.Voice;
import ro.exerenrzsampmobile.game.ui.widgets.WantedLevel;

@Obfuscate
public class UI implements ButtonPanel.Listener, Voice.Listener, Dialog.Listener, Scoreboard.Listener, Keyboard.Listener, Chat.Listener, HeightProvider.Listener {
    private static final String TAG = "UI";

    private final SAMP samp;

    private LoadingScreen loadingScreen;
    private ButtonPanel buttonPanel;
    private Voice voice;
    private Dialog dialog;
    private Keyboard keyboard;
    private Scoreboard scoreboard;
    private WantedLevel wantedLevel;
    private Chat chat = null;
    private EditObject editObject = null;
    private HeightProvider heightProvider = null;

    private native void sendButtonPanelKey(int id);

    private native void voicePressed();

    private native void keyboardSend(byte[] str);

    private native void sendDialogResponse(int dialog_id, int button_id, int list_item, byte[] input);

    private native void sendScoreboardClick(int player_id);

    private native void chatSend(String str);

    public UI(SAMP samp) {
        this.samp = samp;
    }

    public void initializeUI() {
        heightProvider = new HeightProvider(samp).init(samp.GetMainView()).setHeightListener(this);
        loadingScreen = new LoadingScreen(samp);
        buttonPanel = new ButtonPanel(samp, this);
        voice = new Voice(samp, this);
        chat = new Chat(samp, this);
        editObject = new EditObject(samp);
        dialog = new Dialog(samp, this);
        scoreboard = new Scoreboard(samp, this);
        keyboard = new Keyboard(samp, this);
        wantedLevel = new WantedLevel(samp);
        new Copyright(samp);

        if (samp.getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getInt("game_version", 0) == 0) {
            showLoadingScreen(true);
            showWantedLevel(true);
        }
    }

    public boolean onBackPressed() {
        if (keyboard != null && keyboard.isVisible()) {
            showKeyboard(false);
            return true;
        }
        if (cefBrowser != null && cefBrowser.handleBack()) {
            return true;
        }
        return false;
    }

    public void onTouchEvent(MotionEvent event) {
        if (keyboard != null) {
            keyboard.onTouchEvent(event);
        }
    }

    public void exitGame() {
        FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(false);
        samp.finishAndRemoveTask();
        System.exit(0);
    }

    /* Dipanggil native (/launcher atau /menu). Buka launcher lalu akhiri game
     * seperti exitGame(), supaya proses native tidak setengah hidup. */
    private volatile boolean launcherOpening = false;

    private CEFBrowser cefBrowser;
    private OmpCefResourceCache ompCefResources;

    private final CEFBrowser.Listener cefListener = new CEFBrowser.Listener() {
        @Override
        public void onCEFEvent(String eventName, String eventData) {
            cefSendEvent(eventName, eventData);
        }

        @Override
        public void onOmpCefEmit(String browserId, String eventName, String argsJson) {
            int id = parseOmpBrowserId(browserId);
            if (id < 0) return;
            ompCefSendClientEvent(id, eventName, (argsJson == null || argsJson.isEmpty()) ? "[]" : argsJson);
        }

        @Override
        public void onOmpCefBrowserCreateResult(String browserId, boolean success, int code, String reason) {
            int id = parseOmpBrowserId(browserId);
            if (id < 0) return;
            JSONArray args = new JSONArray();
            args.put(success);
            args.put(code);
            args.put(reason == null ? "" : reason);
            ompCefSendClientEvent(id, "BrowserCreateResult", args.toString());
        }
    };

    private static int parseOmpBrowserId(String browserId) {
        if (browserId == null) return -1;
        String raw = browserId.startsWith("omp.") ? browserId.substring(4) : browserId;
        try {
            return Integer.parseInt(raw);
        } catch (Exception e) {
            return -1;
        }
    }

    private OmpCefResourceCache ompCefCache() {
        if (ompCefResources == null) {
            File filesDir = samp.getFilesDir();
            ompCefResources = new OmpCefResourceCache(filesDir, new OmpCefResourceCache.Native() {
                @Override
                public void requestFiles(String[] resources, String[] paths) {
                    ompCefRequestFiles(resources, paths);
                }

                @Override
                public void sendDownloadComplete() {
                    ompCefSendDownloadComplete();
                }
            });
        }
        return ompCefResources;
    }

    public void ompCefOnSessionStarted(final String host, final int port, final String manifestJson) {
        samp.runOnUiThread(() -> {
            try {
                ompCefCache().resetForSession(host, port, manifestJson);
            } catch (Exception e) {
                Log.e(TAG, "ompCefOnSessionStarted: " + e.getMessage());
            }
        });
    }

    public void ompCefOnServerConfig(final byte[] masterKey) {
        samp.runOnUiThread(() -> {
            try {
                ompCefCache().onServerConfig(masterKey);
            } catch (Exception e) {
                Log.e(TAG, "ompCefOnServerConfig: " + e.getMessage());
            }
        });
    }

    public void ompCefOnFileData(final String resourceName, final String relativePath, final String fileHash,
                                 final int chunkIndex, final int totalChunks, final byte[] data) {
        samp.runOnUiThread(() -> {
            try {
                ompCefCache().onFileData(resourceName, relativePath, fileHash, chunkIndex, totalChunks, data);
            } catch (Exception e) {
                Log.e(TAG, "ompCefOnFileData: " + e.getMessage());
            }
        });
    }

    public void ompCefOnSessionEnded() {
        samp.runOnUiThread(() -> {
            try {
                if (ompCefResources != null) ompCefResources.onSessionEnded();
            } catch (Exception e) {
                Log.e(TAG, "ompCefOnSessionEnded: " + e.getMessage());
            }
        });
    }

    public void cefDispatchEvent(final String browserId, final String eventName, final String argsJson) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefDispatchEvent(browserId, eventName, argsJson)); return; }
        try { if (cefBrowser != null) cefBrowser.dispatchEvent(browserId, eventName, argsJson); }
        catch (Exception e) { Log.e(TAG, "cefDispatchEvent: " + e.getMessage()); }
    }

    public void openLauncher() {
        if (launcherOpening) {
            android.util.Log.w("UI", "openLauncher: sudah dipanggil; diabaikan");
            return;
        }
        if (samp == null || samp.isFinishing() || samp.isDestroyed()) {
            android.util.Log.w("UI", "openLauncher: activity sudah selesai; diabaikan");
            return;
        }
        launcherOpening = true;
        samp.runOnUiThread(() -> {
            try {
                Intent intent = new Intent(samp, ro.exerenrzsampmobile.launcher.MainActivity.class);
                intent.putExtra("extra_check", "exerenrzsampmobile1337");
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                samp.startActivity(intent);
            } catch (Exception e) {
                android.util.Log.e("UI", "openLauncher gagal: " + e.getMessage());
                launcherOpening = false;
            }
            exitGame();
        });
    }

    public void onResumeEvent() {
        if (heightProvider != null) {
            heightProvider.init(samp.GetMainView());
        }
        if (cefBrowser != null) {
            cefBrowser.onResume();
        }
    }

    public void onPauseEvent() {
        if (cefBrowser != null) {
            cefBrowser.onPause();
        }
    }

    private void showLoadingScreen(boolean z) {
        samp.runOnUiThread(() -> loadingScreen.show(z));
    }

    private boolean isPause = false;
    private boolean isTextDrawSelect = false;

    public boolean isDialogShowing() {
        return dialog != null && dialog.isShow;
    }

    public boolean isKeyboardShowing() {
        return keyboard != null && keyboard.isVisible();
    }

    public boolean isPauseActive() {
        return isPause;
    }

    public boolean isTextDrawSelectMode() {
        return isTextDrawSelect;
    }

    public void setTextDrawSelectState(boolean state) {
        this.isTextDrawSelect = state;
        samp.updatePointerCaptureState();
    }

    public void showEditObject(boolean z) {
        samp.runOnUiThread(() -> editObject.show(z));
    }

    public void setPauseState(boolean pause) {
        this.isPause = pause;
        samp.runOnUiThread(() -> {
            if (pause) {
                keyboard.show(false);
                wantedLevel.show(false);
                dialog.showWithoutReset(false);
                editObject.showWithoutReset(false);
            } else {
                wantedLevel.show(true);
                dialog.showWithoutReset(true);
                editObject.showWithoutReset(true);
            }
            samp.updatePointerCaptureState();
        });
    }

    private void showButtonPanel(boolean z) {
        // Log.i(TAG, "**** showButtonPanel " + z);
        samp.runOnUiThread(() -> buttonPanel.show(z));
    }

    private void showVoice(boolean z) {
        // Log.i(TAG, "**** showVoice " + z);
        samp.runOnUiThread(() -> voice.show(z));
    }

    private void showDialog(int dialog_id, int dialog_style, String title, String message, String button1, String button2) {
        Log.i(TAG, "**** showDialog " + dialog_id + " " + title + " " + message + " " + button1 + " " + button2);
        samp.runOnUiThread(() -> {
            dialog.show(dialog_id, dialog_style, title, message, button1, button2);
            samp.updatePointerCaptureState();
        });
    }

    private void showScoreboard(boolean z) {
        Log.i(TAG, "**** showScoreboard " + z);
        samp.runOnUiThread(() -> {
            scoreboard.show(z);
            samp.updatePointerCaptureState();
        });
    }

    private void setScoreboardStats(String server, int players) {
        Log.i(TAG, "**** setScoreboardStats " + server + " " + players);
        samp.runOnUiThread(() -> scoreboard.setStats(server, players));
    }

    private void addScoreboardPlayer(int id, String name, int score, int ping, String color) {
        Log.i(TAG, "**** addScoreboardPlayer " + id + " " + name + " " + score + " " + ping + " " + color);
        samp.runOnUiThread(() -> scoreboard.addPlayer(id, name, score, ping, color));
    }

    private void showWantedLevel(boolean z) {
        // Log.i(TAG, "**** showWantedLevel " + z);
        samp.runOnUiThread(() -> wantedLevel.show(z));
    }

    private void setWantedLevel(int level) {
        Log.i(TAG, "**** setWantedLevel " + level);
        samp.runOnUiThread(() -> wantedLevel.setLevel(level));
    }

    public void showKeyboard(boolean z) {
        Log.i(TAG, "**** showKeyboard " + z);
        samp.runOnUiThread(() -> {
            keyboard.show(z);
            samp.updatePointerCaptureState();
        });
    }

    private void showChat(boolean z) {
        Log.i(TAG, "**** showChat " + z);
        samp.runOnUiThread(() -> chat.show(z));
    }

    @Override
    public void _sendButtonPanelKey(int id) {
        Log.i(TAG, "**** sendButtonPanelKey " + id);
        sendButtonPanelKey(id);
    }

    @Override
    public void _voicePressed() {
        Log.i(TAG, "**** voicePressed");
        voicePressed();
    }

    @Override
    public void _sendDialogResponse(int dialog_id, int button_id, int list_item, byte[] input) {
        Log.i(TAG, "**** sendDialogResponse " + dialog_id + " " + button_id + " " + list_item + " " + Arrays.toString(input));
        sendDialogResponse(dialog_id, button_id, list_item, input);
        samp.updatePointerCaptureState();
    }

    @Override
    public void _sendScoreboardClick(int player_id) {
        Log.i(TAG, "**** _sendScoreboardClick " + player_id);
        sendScoreboardClick(player_id);
    }

    @Override
    public void _keyboardSend(String str) {
        // Log.i(TAG, "**** keyboardSend " + str);

        byte[] ret = new byte[0];

        try {
            ret = str.getBytes("windows-1251");
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }

        try {
            keyboardSend(ret);
        } catch (UnsatisfiedLinkError e) {
            Log.e(TAG, Objects.requireNonNull(e.getMessage()));
        }

        samp.updatePointerCaptureState();
    }

    public void addChatMessage(String message, String nick, String nickColor) {
        Log.i("SAMPChat", "ChatMessage [" + nick + "]: " + message);
        String formattedMessage = nick + ": " + message;
        SpannableString spannableString = new SpannableString(formattedMessage);
        spannableString.setSpan(new ForegroundColorSpan(Color.parseColor(nickColor)), 0, nick.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannableString.setSpan(new ForegroundColorSpan(Color.parseColor("#FFFFFF")), nick.length(), formattedMessage.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        samp.runOnUiThread(() -> chat.addMessage(spannableString));
    }

    public void addInfoMessage(String message) {
        Log.i("SAMPChat", "InfoMessage: " + message);
        SpannableString spannableString = new SpannableString(message);
        spannableString.setSpan(new ForegroundColorSpan(Color.parseColor("#00C8C8")), 0, message.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        samp.runOnUiThread(() -> chat.addMessage(spannableString));
    }

    public void addDebugMessage(String message) {
        Log.i("SAMPChat", "DebugMessage: " + message);
        SpannableString spannableString = new SpannableString(message);
        spannableString.setSpan(new ForegroundColorSpan(Color.parseColor("#F4A419")), 0, message.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        samp.runOnUiThread(() -> chat.addMessage(spannableString));
    }

    public void addClientMessage(String message, String color) {
        Log.i("SAMPChat", "ClientMessage (" + color + "): " + message);
        SpannableString spannableString = new SpannableString(message);
        spannableString.setSpan(new ForegroundColorSpan(Color.parseColor(color)), 0, message.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        samp.runOnUiThread(() -> chat.addMessage(spannableString));
    }

    @Override
    public void chatShowKeyboard(boolean z) {

    }

    @Override
    public void _chatSend(String str) {
        Log.i(TAG, "**** chatSend " + str);
        chatSend(str);
    }

    @Override
    public void onHeightChanged(int orientation, int height) {
        if (keyboard != null) {
            keyboard.onHeightChanged(height);
        }

        if (dialog != null) {
            dialog.onHeightChanged(height);
        }
    }

    public void destroyCEF() {
        if (cefBrowser != null) {
            try {
                cefBrowser.destroy();
            } catch (Exception e) {
                Log.e(TAG, "destroyCEF: " + e.getMessage());
            }
            cefBrowser = null;
        }
    }

    private native void cefSendEvent(String eventName, String eventData);
    private native void ompCefRequestFiles(String[] resources, String[] paths);
    private native void ompCefSendDownloadComplete();
    private native void ompCefSendClientEvent(int browserId, String name, String argsJson);

    private CEFBrowser cef() {
        if (cefBrowser == null) {
            cefBrowser = new CEFBrowser(samp, cefListener);
            cefBrowser.setOmpCefResources(ompCefCache());
        }
        return cefBrowser;
    }

    private static CefOwner parseOwner(String ownerName) {
        if (ownerName == null) return CefOwner.FA;
        try {
            return CefOwner.valueOf(ownerName.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (Exception e) {
            return CefOwner.FA;
        }
    }

    public void cefDestroyByOwner(final String ownerName) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefDestroyByOwner(ownerName)); return; }
        try { if (cefBrowser != null) cefBrowser.destroyByOwner(parseOwner(ownerName)); }
        catch (Exception e) { Log.e(TAG, "cefDestroyByOwner: " + e.getMessage()); }
    }

    public void cefShowBrowser(final String path, final String data) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefShowBrowser(path, data)); return; }
        try { cef().showBrowser(path, data); }
        catch (Exception e) { Log.e(TAG, "cefShowBrowser: " + e.getMessage()); }
    }

    public void cefShowBrowserOwner(final String path, final String data, final String ownerName) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefShowBrowserOwner(path, data, ownerName)); return; }
        try { cef().showBrowser(path, data, parseOwner(ownerName)); }
        catch (Exception e) { Log.e(TAG, "cefShowBrowserOwner: " + e.getMessage()); }
    }

    public void cefShowBrowserHTMLOwner(final String html, final String data, final String ownerName) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefShowBrowserHTMLOwner(html, data, ownerName)); return; }
        try { cef().showBrowserHTML(html, data, parseOwner(ownerName)); }
        catch (Exception e) { Log.e(TAG, "cefShowBrowserHTMLOwner: " + e.getMessage()); }
    }

    public void cefShowBrowserHTML(final String html, final String data) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefShowBrowserHTML(html, data)); return; }
        try { cef().showBrowserHTML(html, data); }
        catch (Exception e) { Log.e(TAG, "cefShowBrowserHTML: " + e.getMessage()); }
    }

    public void cefHideBrowser() {
        if (!isOnUiThread()) { samp.runOnUiThread(this::cefHideBrowser); return; }
        try { if (cefBrowser != null) cefBrowser.hideBrowser(); }
        catch (Exception e) { Log.e(TAG, "cefHideBrowser: " + e.getMessage()); }
    }

    public void cefHideBrowserId(final String browserId) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefHideBrowserId(browserId)); return; }
        try { if (cefBrowser != null) cefBrowser.hideBrowser(browserId); }
        catch (Exception e) { Log.e(TAG, "cefHideBrowserId: " + e.getMessage()); }
    }

    public void cefDestroyBrowser(final String browserId) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefDestroyBrowser(browserId)); return; }
        try { if (cefBrowser != null) cefBrowser.destroyBrowser(browserId); }
        catch (Exception e) { Log.e(TAG, "cefDestroyBrowser: " + e.getMessage()); }
    }

    public void cefSetInteractive(final boolean interactive) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefSetInteractive(interactive)); return; }
        try { if (cefBrowser != null) cefBrowser.setInteractive(interactive); }
        catch (Exception e) { Log.e(TAG, "cefSetInteractive: " + e.getMessage()); }
    }

    public void cefSetInteractiveId(final boolean interactive, final String browserId) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefSetInteractiveId(interactive, browserId)); return; }
        try { if (cefBrowser != null) cefBrowser.setInteractive(browserId, interactive); }
        catch (Exception e) { Log.e(TAG, "cefSetInteractiveId: " + e.getMessage()); }
    }

    public void cefExecuteJS(final String code) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefExecuteJS(code)); return; }
        try { if (cefBrowser != null) cefBrowser.executeJS(code); }
        catch (Exception e) { Log.e(TAG, "cefExecuteJS: " + e.getMessage()); }
    }

    public void cefUpdateData(final String data) {
        if (!isOnUiThread()) { samp.runOnUiThread(() -> cefUpdateData(data)); return; }
        try { if (cefBrowser != null) cefBrowser.updateData(data); }
        catch (Exception e) { Log.e(TAG, "cefUpdateData: " + e.getMessage()); }
    }

    private boolean isOnUiThread() {
        return Looper.myLooper() == Looper.getMainLooper();
    }



}
