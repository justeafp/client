package ro.exerenrzsampmobile.launcher;
/* @exrn:id-exeren-core */

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.downloader.Error;
import com.downloader.OnDownloadListener;
import com.downloader.PRDownloader;
import com.downloader.PRDownloaderConfig;
import com.joom.paranoid.Obfuscate;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.security.MessageDigest;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import ro.exerenrzsampmobile.launcher.utils.FileData;
import ro.exerenrzsampmobile.launcher.utils.Utils;

@Obfuscate
public class UpdateService extends Service {
    private static final String TAG = "UpdateService";

    /* Satu client untuk seluruh proses (dibuat ulang tiap cek = boros socket/thread). */
    private static volatile OkHttpClient sHttpClient;

    private static OkHttpClient httpClient() {
        OkHttpClient c = sHttpClient;
        if (c == null) {
            synchronized (UpdateService.class) {
                c = sHttpClient;
                if (c == null) {
                    c = new OkHttpClient();
                    sHttpClient = c;
                }
            }
        }
        return c;
    }

    /* Canonical path wajib di bawah baseDir. Mengembalikan null bila di luar. */
    static File safeResolve(File baseDir, String relativePath) {
        if (baseDir == null || relativePath == null) return null;
        try {
            String base = baseDir.getCanonicalPath();
            File candidate = new File(baseDir, relativePath);
            String canonical = candidate.getCanonicalPath();
            if (!canonical.equals(base) && !canonical.startsWith(base + File.separator)) {
                Log.e(TAG, "Path di luar direktori aman, ditolak: " + relativePath + " -> " + canonical);
                return null;
            }
            return candidate;
        } catch (IOException e) {
            Log.e(TAG, "Gagal resolusi path: " + relativePath, e);
            return null;
        }
    }

    static String sha256OfFile(File file) {
        if (file == null || !file.isFile()) return null;
        java.io.InputStream in = null;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            in = new java.io.BufferedInputStream(new java.io.FileInputStream(file), 64 * 1024);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            Log.e(TAG, "sha256OfFile error", e);
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {}
            }
        }
    }

    public Messenger mMessenger;
    public IncomingHandler mInHandler;
    public Messenger mActivityMessenger;

    public UpdateActivity.UpdateStatus mUpdateStatus = UpdateActivity.UpdateStatus.Undefined;
    public UpdateActivity.GameStatus mGameStatus = UpdateActivity.GameStatus.Undefined;

    public boolean mDownloadingStatus = false;
    public ArrayList<FileData> mUpdateFiles = new ArrayList<>();
    public long mUpdateFilesSizeTotal = 0;
    public int mDownloadFailedOffset;

    public String mUpdateVersion;
    /* versionCode dari server (integer). -1 = server belum menyediakan. */
    public long mUpdateVersionCode = -1;

    /* versionCode dari server: utamakan "game_version_code" (integer).
     * Fallback: "game_version" (string angka murni). Tanpa ini -> -1 (tidak diketahui). */
    static long parseVersionCode(JSONObject data) {
        if (data == null) return -1;
        long code = data.optLong("game_version_code", -1L);
        if (code >= 0) return code;
        String v = data.optString("game_version", "");
        try {
            return Long.parseLong(v.trim());
        } catch (Exception ignored) {
            return -1;
        }
    }

    public void onCreate() {
        HandlerThread thread = new HandlerThread("ServiceStartArguments", 10);
        thread.start();
        PRDownloader.initialize(getApplicationContext(), PRDownloaderConfig.newBuilder().setDatabaseEnabled(true).setReadTimeout(30000).setConnectTimeout(30000).build());
        mInHandler = new IncomingHandler(thread.getLooper());
        mMessenger = new Messenger(mInHandler);
    }

    public int onStartCommand(Intent intent, int flags, int startId) {
        return Service.START_STICKY;
    }

    public IBinder onBind(Intent intent) {
        if (mMessenger != null) {
            return mMessenger.getBinder();
        }
        return null;
    }

    public boolean onUnbind(Intent intent) {
        return false;
    }

    public void onRebind(Intent intent) {
    }

    public void onDestroy() {
    }

    private final class IncomingHandler extends Handler {
        public IncomingHandler(Looper looper) {
            super(looper);
        }

        public void handleMessage(Message msg) {
            mActivityMessenger = msg.replyTo;
            // Log.i("UpdateService", "handleMessage -> " + msg.what);
            if (msg.what == 0) checkUpdate(); // check update
            else if (msg.what == 1) updateGameFiles(); // update files
            else if (msg.what == 2) updateGame(); // update game
            else if (msg.what == 4) { // get update status
                Message outMsg = Message.obtain(mInHandler, 4);
                outMsg.getData().putString(NotificationCompat.CATEGORY_STATUS, mUpdateStatus.name());
                outMsg.replyTo = mMessenger;
                if (mActivityMessenger != null) {
                    try {
                        mActivityMessenger.send(outMsg);
                    } catch (RemoteException e) {
                        e.printStackTrace();
                    }
                }
            } else if (msg.what == 5) { // get game status
                Message outMsg = Message.obtain(mInHandler, 5);
                outMsg.getData().putString(NotificationCompat.CATEGORY_STATUS, mGameStatus.name());
                outMsg.replyTo = mMessenger;
                if (mActivityMessenger != null) {
                    try {
                        mActivityMessenger.send(outMsg);
                    } catch (RemoteException e) {
                        e.printStackTrace();
                    }
                }
            } else if (msg.what == 7) { // check update
                Log.i("UpdateService", "UPDATE_STATUS_GAME");
                checkUpdate();
            } else if (msg.what == 8) { // check update
                checkUpdate();
            }
        }
    }

    public void checkUpdate() {
        Log.d("UpdateService", "checkUpdate()");
        setUpdateStatus(UpdateActivity.UpdateStatus.CheckUpdate);

        try {
            OkHttpClient client = httpClient();
            Request request = new Request.Builder()
                    .url(Utils.update)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) {
                    try {
                        okhttp3.ResponseBody body = response.body();
                        if (body == null) {
                            Log.e(TAG, "checkUpdate: response body kosong (HTTP " + response.code() + ")");
                            throw new IOException("Empty response body");
                        }
                        String responseBody = body.string();
                        JSONObject data = new JSONObject(responseBody);

                        mUpdateVersion = data.optString("game_version", null);
                        mUpdateVersionCode = parseVersionCode(data);
                        Log.i(TAG, "mUpdateVersion = " + mUpdateVersion + " (code=" + mUpdateVersionCode + ")");

                        mUpdateFiles = new ArrayList<>();

                        mGameStatus = UpdateActivity.GameStatus.Undefined;
                        Message outMsg = Message.obtain(mInHandler, 10);
                        outMsg.replyTo = mMessenger;
                        if (mActivityMessenger != null) {
                            try {
                                mActivityMessenger.send(outMsg);
                            } catch (RemoteException e) {
                                e.printStackTrace();
                            }
                        }

                        String data_url = getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getString("files_type", "none").equals("full") ?
                                data.getString("full_list_url") : data.getString("lite_list_url");
                        String samp_data_url = data.getString("samp_list_url");

                        checkGameFilesUpdate(data_url, samp_data_url);

                        if (!isGamePackageExists()) {
                            mGameStatus = UpdateActivity.GameStatus.GameUpdateRequired;
                        } else if (isGameUpdateExists() && !BuildConfig.DEBUG) {
                            mGameStatus = UpdateActivity.GameStatus.GameUpdateRequired;
                        } else if (isGameFilesUpdateExists()) {
                            mGameStatus = UpdateActivity.GameStatus.GameFilesUpdateRequired;
                        } else {
                            mGameStatus = UpdateActivity.GameStatus.Updated;
                        }

                        setUpdateStatus(UpdateActivity.UpdateStatus.Undefined);
                    } catch (Exception e) {
                        /* e.getMessage() bisa null; jangan di-requireNonNull (bisa NPE). */
                        Log.e(TAG, "checkUpdate gagal memproses respons", e);
                        mGameStatus = UpdateActivity.GameStatus.Undefined;
                        Message outMsg = Message.obtain(mInHandler, 5);
                        outMsg.getData().putString(NotificationCompat.CATEGORY_STATUS, mGameStatus.name());
                        outMsg.replyTo = mMessenger;
                        if (mActivityMessenger != null) {
                            try {
                                mActivityMessenger.send(outMsg);
                            } catch (RemoteException ee) {
                                ee.printStackTrace();
                            }
                        }
                    } finally {
                        response.close();
                    }
                }

                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    mGameStatus = UpdateActivity.GameStatus.Undefined;
                    Message outMsg = Message.obtain(mInHandler, 5);
                    outMsg.getData().putString(NotificationCompat.CATEGORY_STATUS, mGameStatus.name());
                    outMsg.replyTo = mMessenger;
                    if (mActivityMessenger != null) {
                        try {
                            mActivityMessenger.send(outMsg);
                        } catch (RemoteException ex) {
                            ex.printStackTrace();
                        }
                    }
                }
            });
        } catch (Exception exception) {
            exception.printStackTrace();
        }
    }

    public boolean isGameUpdateExists() {
        Log.i(TAG, "isGameUpdateExists");
        PackageInfo packageInfo;
        PackageManager packageManager = getPackageManager();
        long currentCode = -1;
        String currentVersion = null;
        if (packageManager != null) {
            try {
                packageInfo = packageManager.getPackageInfo(getPackageName(), PackageManager.GET_ACTIVITIES);
                if (packageInfo != null) {
                    currentVersion = packageInfo.versionName;
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        currentCode = packageInfo.getLongVersionCode();
                    } else {
                        currentCode = packageInfo.versionCode;
                    }
                }
            } catch (PackageManager.NameNotFoundException e) {
                return true;
            }
        } else {
            return true;
        }
        String sb = "isGameUpdateExists -> currentVersion " + currentVersion + " (code=" + currentCode + ") | mUpdateVersion " + mUpdateVersion + " (code=" + mUpdateVersionCode + ")";
        Log.d(TAG, sb);

        /* Bandingkan pakai versionCode (integer), bukan versionName.equals. */
        if (mUpdateVersionCode >= 0 && currentCode >= 0) {
            return mUpdateVersionCode > currentCode;
        }
        /* Fallback (server/client lama): bandingkan versionName. */
        return (currentVersion == null || !currentVersion.equals(mUpdateVersion));
    }

    public boolean isGamePackageExists() {
        try {
            getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_META_DATA);
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
        return true;
    }

    public void updateGame() {
        setUpdateStatus(UpdateActivity.UpdateStatus.Undefined);
        Message finishMsg = Message.obtain(mInHandler, 2);
        finishMsg.getData().putBoolean(NotificationCompat.CATEGORY_STATUS, true);
        finishMsg.replyTo = mMessenger;
        Messenger messenger = mActivityMessenger;
        if (messenger != null) {
            try {
                messenger.send(finishMsg);
            } catch (RemoteException e) {
                e.printStackTrace();
            }
        }
        setUpdateStatus(UpdateActivity.UpdateStatus.Undefined);
    }

    public void checkGameFilesUpdate(String list_url, String samp_list_url) throws Exception {
        Log.d("UpdateService", "checkGameFilesUpdate");

        mUpdateFilesSizeTotal = 0;

        String data_str = Utils.getStringOutputByURL(list_url);
        JSONObject data_json = new JSONObject(data_str);
        ArrayList<FileData> dataList = FileData.getListByJson(data_json);

        if (!samp_list_url.isEmpty()) {
            Log.d("UpdateService", "checkGameFilesUpdate -> samp_list_url");
            ArrayList<FileData> sampDataList = FileData.getListByJson(new JSONObject(Utils.getStringOutputByURL(samp_list_url)));
            dataList.addAll(sampDataList);
        } else {
            Log.d("UpdateService", "checkGameFilesUpdate -> samp_list_url is empty");
        }

        for (FileData fileData : dataList) {
            File forCheck = safeResolve(getExternalFilesDir(null), fileData.getPath());
            if (forCheck == null) {
                Log.e(TAG, "Lewati file dengan path tidak aman: " + fileData.getPath());
                continue;
            }

            boolean modifyFiles = getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getBoolean("modify_files", false);

            // skip checking file size if not using modify_files
            if (modifyFiles ? forCheck.exists() : (forCheck.exists() && forCheck.length() == fileData.getSize())) {
                continue; // The file exists and has the correct size; no need to update.
            }

            if (!fileData.getGpu().equals("all")) {
                if ((fileData.getGpu().equals("dxt") && Utils.GPU_TYPE != Utils.GPUType.DXT) ||
                        (fileData.getGpu().equals("pvr") && Utils.GPU_TYPE != Utils.GPUType.PVR) ||
                        (fileData.getGpu().equals("etc") && Utils.GPU_TYPE != Utils.GPUType.ETC)) {
                    continue; // GPU type doesn't match; skip this file.
                }
            }

            System.out.println("Missing/Corrupted file: " + fileData.getPath() + " | " + fileData.getSize() + " bytes");
            System.out.println("File: " + forCheck.getAbsolutePath() + " | " + (forCheck.exists() ? forCheck.length() + " bytes" : "missing"));

            mUpdateFiles.add(fileData);
            mUpdateFilesSizeTotal += fileData.getSize();
        }
    }

    public void setUpdateStatus(UpdateActivity.UpdateStatus status) {
        if (!(status.name().isEmpty()) && mUpdateStatus != status) {
            mUpdateStatus = status;
            Message outMsg = Message.obtain(mInHandler, 4);
            outMsg.getData().putString(NotificationCompat.CATEGORY_STATUS, mUpdateStatus.name());
            outMsg.replyTo = mMessenger;
            Messenger messenger = mActivityMessenger;
            if (messenger != null) {
                try {
                    messenger.send(outMsg);
                } catch (RemoteException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    public void updateGameFiles() {
        if (isGameFilesUpdateExists()) {
            setUpdateStatus(UpdateActivity.UpdateStatus.DownloadGameFiles);
            downloadGameFiles();
            return;
        }
        Log.d("UpdateService", "updateGameFiles");
        Message outMsg = Message.obtain(mInHandler, 1);
        outMsg.getData().putBoolean(NotificationCompat.CATEGORY_STATUS, true);
        outMsg.replyTo = mMessenger;
        if (mActivityMessenger != null) {
            try {
                mActivityMessenger.send(outMsg);
            } catch (RemoteException e) {
                e.printStackTrace();
            }
        }
    }

    private void downloadGameFiles() {
        Log.i(TAG, "Download Game Files");
        mDownloadFailedOffset = 0;
        final ArrayList<FileData> tempUpdateFiles = new ArrayList<>(mUpdateFiles);
        mUpdateFiles.clear();
        final AtomicLong i = new AtomicLong(0);
        final AtomicLong mUpdateFilesSizeCurrent = new AtomicLong(0);

        sendLoadingScreen(false, "", 0, 0);
        for (i.set(0); i.get() < tempUpdateFiles.size(); i.incrementAndGet()) {
            final FileData fileData = tempUpdateFiles.get((int) i.get());

            Log.i(TAG, i.get() + " | filePath = " + fileData.getPath());
            Log.i(TAG, "Request uri = " + fileData.getUrl());

            final File file = safeResolve(getExternalFilesDir(null), fileData.getPath());
            if (file == null) {
                Log.e(TAG, "Lewati download, path tidak aman: " + fileData.getPath());
                continue;
            }
            File dir = file.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();

            if (file.exists()) file.delete();

            final AtomicLong mLastDownloadedBytesTime = new AtomicLong(System.currentTimeMillis());
            /* Ganti busy-wait Thread.sleep dengan latch yang dikirim dari callback. */
            final CountDownLatch done = new CountDownLatch(1);
            final boolean[] failed = { false };

            PRDownloader.download(fileData.getUrl(), dir == null ? "" : dir.toString(), fileData.getName()).build().
                    setOnStartOrResumeListener(null).
                    setOnPauseListener(null).
                    setOnCancelListener(null).
                    setOnProgressListener(progress -> {
                        long now = System.currentTimeMillis();
                        if (now - mLastDownloadedBytesTime.get() > 100L) {
                            mLastDownloadedBytesTime.set(now);
                            Message outMsg = Message.obtain(mInHandler, 4);
                            outMsg.getData().putString(NotificationCompat.CATEGORY_STATUS, UpdateActivity.UpdateStatus.DownloadGameFiles.name());
                            outMsg.getData().putBoolean("withProgress", true);
                            outMsg.getData().putLong("current", (mUpdateFilesSizeCurrent.get() + progress.currentBytes));
                            outMsg.getData().putLong("total", mUpdateFilesSizeTotal);
                            outMsg.getData().putString("filename", fileData.getName());
                            outMsg.getData().putLong("totalfiles", ((long) tempUpdateFiles.size()) - ((long) mDownloadFailedOffset));
                            outMsg.getData().putLong("currentfile", i.get() - ((long) mDownloadFailedOffset));
                            outMsg.replyTo = mMessenger;
                            if (mActivityMessenger != null) {
                                try {
                                    mActivityMessenger.send(outMsg);
                                } catch (RemoteException e) {
                                    e.printStackTrace();
                                }
                            }
                        }
                    }).
                    start(new OnDownloadListener() {
                        @Override
                        public void onDownloadComplete() {
                            Log.d(TAG, "onDownloadComplete");
                            String expected = fileData.getSha256();
                            if (expected != null && !expected.isEmpty()) {
                                String actual = sha256OfFile(file);
                                if (actual == null || !actual.equalsIgnoreCase(expected)) {
                                    Log.e(TAG, "sha256 mismatch: " + fileData.getPath() + " expected=" + expected + " actual=" + actual);
                                    if (file.exists()) file.delete();
                                    failed[0] = true;
                                    done.countDown();
                                    return;
                                }
                                Log.d(TAG, "sha256 OK: " + fileData.getPath());
                            }
                            mUpdateFilesSizeCurrent.addAndGet(fileData.getSize());
                            done.countDown();
                        }

                        @Override
                        public void onError(Error error) {
                            failed[0] = true;
                            mUpdateFiles.add(fileData);
                            mDownloadFailedOffset += 1;
                            mUpdateFilesSizeTotal -= fileData.getSize();
                            Log.d(TAG, "onError. ServerError = " + (error != null ? error.isServerError() : null) + ". ConnectionError = " + (error != null ? error.isConnectionError() : null));
                            done.countDown();
                        }
                    });

            try {
                /* Timeout 10 menit per file sebagai jaring aman bila callback tak pernah datang. */
                if (!done.await(10, TimeUnit.MINUTES)) {
                    Log.e(TAG, "Download timeout: " + fileData.getPath());
                    mUpdateFiles.add(fileData);
                    mUpdateFilesSizeTotal -= fileData.getSize();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        sendLoadingScreen(false, "", 0, 0);

        updateGame();
    }

    private void sendLoadingScreen(final boolean unpacking, final String fileName, final long current, final long total) {
        new Thread(() -> {
            Message outMsg = Message.obtain(mInHandler, 4);
            outMsg.getData().putString(NotificationCompat.CATEGORY_STATUS, UpdateActivity.UpdateStatus.CheckUpdate.name());
            outMsg.getData().putBoolean("withProgress", true);
            outMsg.getData().putString("filename", fileName);
            outMsg.getData().putBoolean("unpacking", unpacking);
            outMsg.getData().putLong("current", current);
            outMsg.getData().putLong("total", total);
            outMsg.replyTo = mMessenger;
            if (mActivityMessenger != null) {
                try {
                    mActivityMessenger.send(outMsg);
                } catch (RemoteException e) {
                    e.printStackTrace();
                }
            }
        }).start();
    }

    public boolean isGameFilesUpdateExists() {
        Log.i("UpdateService", "isGameFilesUpdateExists");
        return !mUpdateFiles.isEmpty();
    }
}
