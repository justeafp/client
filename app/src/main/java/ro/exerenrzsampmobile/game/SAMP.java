package ro.exerenrzsampmobile.game;
/* @exrn:id-exeren-core */

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.joom.paranoid.Obfuscate;
import com.rockstargames.gtasa.GTASA;

import java.io.File;
import java.util.Objects;

import ro.exerenrzsampmobile.game.ui.UI;
import ro.exerenrzsampmobile.launcher.discord.DiscordRpcController;
import ro.exerenrzsampmobile.launcher.utils.CustomModelDownloader;
import ro.exerenrzsampmobile.launcher.utils.SignatureChecker;

@Obfuscate
public class SAMP extends GTASA implements SensorEventListener {
    private static final String TAG = "SAMP";

    public UI ui;

    private native void initializeSAMP(UI ui, String gameDir, boolean isOffline);

    private native boolean multiTouchEvent4Ex(int action, int count, int x0, int y0, int x1, int y1, int x2, int y2, int x3, int y3);

    public native void nativeOnMouseMove(float dx, float dy);
    public native void nativeOnMouseButton(int button, boolean isDown);
    public native void nativeOnMouseWheel(float distance);
    public native void nativeOnGyroMove(float yaw, float pitch);
    public native void nativeOnAppPause();

    private SensorManager mSensorManager;
    private Sensor mGyroSensor;
    private boolean mGyroListening = false;
    private long mLastGyroTimestamp = 0;

    private static native void nativeOnDlProgress(long jobId, String crcHex, String ext, long done, long total);
    private static native void nativeOnDlComplete(long jobId, String crcHex, String ext, String path);
    private static native void nativeOnDlFailed(long jobId, String crcHex, String ext, String reason);

    private CustomModelDownloader mModelDownloader;
    private long mModelDownloadJobId = -1;

    public void dlStartDownload(final long jobId, final String host, final int port,
                                final long crc, final String ext, final String url) {
        if (mModelDownloader == null || jobId != mModelDownloadJobId) {
            if (mModelDownloader != null) mModelDownloader.shutdown();
            mModelDownloader = new CustomModelDownloader(this);
            mModelDownloadJobId = jobId;
        }
        mModelDownloader.download(host, port, crc, ext, url, new CustomModelDownloader.Callback() {
            @Override
            public void onProgress(String crcHex, long done, long total) {
                nativeOnDlProgress(jobId, crcHex, ext, done, total);
            }

            @Override
            public void onComplete(String crcHex, File file) {
                nativeOnDlComplete(jobId, crcHex, ext, file != null ? file.getAbsolutePath() : "");
            }

            @Override
            public void onFailed(String crcHex, String reason) {
                nativeOnDlFailed(jobId, crcHex, ext, reason != null ? reason : "");
            }
        });
    }

    public void dlCancelDownloads() {
        if (mModelDownloader != null) {
            mModelDownloader.shutdown();
            mModelDownloader = null;
        }
        mModelDownloadJobId = -1;
    }

    /* Callback dari native (Java.cpp) untuk status Rich Presence Discord. */
    public void onNativeServerConnected(String serverName, int players, int maxPlayers) {
        DiscordRpcController.get(this).onServerConnected(serverName, players, maxPlayers);
    }

    public void onNativePlayersUpdated(int players, int maxPlayers) {
        DiscordRpcController.get(this).onPlayersUpdated(players, maxPlayers);
    }

    public void onNativeServerDisconnected() {
        DiscordRpcController.get(this).onServerDisconnected();
    }

    private void loadLibraries() {
        Log.i(TAG, "**** Loading libraries");

        // check if arch is arm32 and load ImmEmulatorJ
        String abi = Build.CPU_ABI;
        boolean is_64 = abi.equals("arm64-v8a");
        Log.i(TAG, "ABI: " + abi);

        if (!is_64) {
            System.loadLibrary("ImmEmulatorJ");
        }

        try {
            System.loadLibrary("bass");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to load bass: " + t.getMessage());
        }

        System.loadLibrary("GTASA");
        System.loadLibrary("exerenrz_SAMPMOBILE");

/*
        // new version
        if (getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getInt("game_version", 0) == 0) {
            System.loadLibrary("GTASA");
            System.loadLibrary("exerenrz_SAMPMOBILE");
        }
        // old version
        else if (getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getInt("game_version", 0) == 1 && !is_64) {
            System.loadLibrary("GTASA");
            System.loadLibrary("exerenrz_SAMPMOBILE");

            if (getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getBoolean("cleo_scripts", false)) {
                try {
                    System.loadLibrary("CLEO");
                } catch (ExceptionInInitializerError | UnsatisfiedLinkError e) {
                    Log.e(TAG, Objects.requireNonNull(e.getMessage()));
                }
            }

            if (getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getBoolean("aml_scripts", false)) {
                try {
                    System.loadLibrary("AML");
                } catch (ExceptionInInitializerError | UnsatisfiedLinkError e) {
                    Log.e(TAG, Objects.requireNonNull(e.getMessage()));
                }
            }

            if (getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getBoolean("monet_scripts", false)) {
                try {
                    System.loadLibrary("monetloader");
                } catch (ExceptionInInitializerError | UnsatisfiedLinkError e) {
                    Log.e(TAG, Objects.requireNonNull(e.getMessage()));
                }
            }
        }
        */
    }

    public void showNoLogoToast(final String message) {
        runOnUiThread(() -> {
            try {
                final ViewGroup decor = (ViewGroup) getWindow().getDecorView();
                if (decor == null) return;

                final FrameLayout container = new FrameLayout(this);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                );
                lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                lp.bottomMargin = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 64, getResources().getDisplayMetrics());

                TextView tv = new TextView(this);
                tv.setText(message);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setGravity(Gravity.CENTER);

                int padH = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 22, getResources().getDisplayMetrics());
                int padV = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 11, getResources().getDisplayMetrics());
                tv.setPadding(padH, padV, padH, padV);

                GradientDrawable gd = new GradientDrawable();
                gd.setColor(Color.parseColor("#E6222222"));
                gd.setCornerRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24, getResources().getDisplayMetrics()));
                tv.setBackground(gd);

                container.setLayoutParams(lp);
                container.addView(tv);
                container.setAlpha(0.0f);
                decor.addView(container);

                container.animate().alpha(1.0f).setDuration(250).withEndAction(() -> {
                    container.postDelayed(() -> {
                        container.animate().alpha(0.0f).setDuration(300).withEndAction(() -> {
                            decor.removeView(container);
                        }).start();
                    }, 2500);
                }).start();
            } catch (Exception e) {
                Log.e(TAG, "Error showing toast: " + e.getMessage());
            }
        });
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        Log.i(TAG, "**** onCreate");

        if (!Objects.equals(getIntent().getStringExtra("extra_check"), "exerenrzsampmobile1337")) {
            Log.e(TAG, "Not joined from launcher!");
            finish();
            return;
        }

        loadLibraries();

        super.onCreate(savedInstanceState);
        showNoLogoToast("Loading Verifikasi");

        // delete MINFO.BIN and CINFO.BIN if they exist
        File minfo = new File(getExternalFilesDir(null), "MINFO.BIN");
        File cinfo = new File(getExternalFilesDir(null), "CINFO.BIN");

        if (minfo.exists()) {
            Log.i(TAG, "Deleting MINFO.BIN");
            minfo.delete();
        }

        if (cinfo.exists()) {
            Log.i(TAG, "Deleting CINFO.BIN");
            cinfo.delete();
        }

        ui = new UI(this);
        ui.initializeUI();

        // check signature
        if (!SignatureChecker.isSignatureValid(this, getPackageName())) {
            Log.e("SplashActivity", "No remake idiot!");
            finish();
            return;
        } else {
            Log.i("SplashActivity", "Using original client!");
        }

        String gameDir = getExternalFilesDir(null).toString().concat("/");
        Log.i(TAG, "Game directory: " + gameDir);

        boolean isOffline = getIntent().getBooleanExtra("offline_mode", false);
        // Clear stored offline_mode so subsequent launches default to online
        getSharedPreferences("samp_settings", Context.MODE_PRIVATE).edit().putBoolean("offline_mode", false).apply();

        try {
            initializeSAMP(ui, gameDir, isOffline);
        } catch (UnsatisfiedLinkError e) {
            Log.e(TAG, Objects.requireNonNull(e.getMessage()));
        }

        try {
            if (isOffline) {
                DiscordRpcController.get(this).attachLauncher(this);
            } else {
                String serverName = getIntent().getStringExtra("discord_server_name");
                boolean protocolDl = getSharedPreferences("samp_server", Context.MODE_PRIVATE)
                        .getBoolean("protocol_dl", false);
                String sammpVersion = protocolDl ? "0.3.DL" : "0.3.7";
                DiscordRpcController.get(this).onGameStarted(this, serverName, sammpVersion);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Discord presence init dilewati: " + t.getClass().getSimpleName());
        }

        // fullscreen
        if (getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getBoolean("fullscreen", false)) {
            if (Build.VERSION.SDK_INT >= 30) {
                getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } else if (Build.VERSION.SDK_INT >= 28) {
                getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
        }

        initMobiladorPointerCapture();
        initGyro();
    }

    private void initGyro() {
        mSensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (mSensorManager != null) {
            mGyroSensor = mSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        }
    }

    private void updateGyroListener() {
        if (mSensorManager == null || mGyroSensor == null) return;
        boolean enabled = getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getBoolean("gyro_aim", false);
        if (enabled && !mGyroListening) {
            mLastGyroTimestamp = 0;
            mGyroListening = mSensorManager.registerListener(this, mGyroSensor, SensorManager.SENSOR_DELAY_GAME);
        } else if (!enabled && mGyroListening) {
            mSensorManager.unregisterListener(this, mGyroSensor);
            mGyroListening = false;
            mLastGyroTimestamp = 0;
        }
    }

    private void stopGyro() {
        if (mSensorManager != null && mGyroListening) {
            mSensorManager.unregisterListener(this, mGyroSensor);
        }
        mGyroListening = false;
        mLastGyroTimestamp = 0;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_GYROSCOPE) return;
        if (mLastGyroTimestamp == 0) {
            mLastGyroTimestamp = event.timestamp;
            return;
        }
        float dt = (event.timestamp - mLastGyroTimestamp) * 1e-9f;
        mLastGyroTimestamp = event.timestamp;
        if (dt <= 0.0f || dt > 0.1f) return;
        try {
            nativeOnGyroMove(-event.values[1] * dt, -event.values[0] * dt);
        } catch (UnsatisfiedLinkError ignored) {}
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    public void onBackPressed() {
        if (ui != null && ui.onBackPressed()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (ui != null) {
            ui.onTouchEvent(event);
        }

        int x1 = 0, y1 = 0, x2 = 0, y2 = 0, x3 = 0, y3 = 0, x4 = 0, y4 = 0;
        int numEvents = event.getPointerCount();

        for (int i = 0; i < numEvents; i++) {
            int pointerId = event.getPointerId(i);

            if (pointerId == 0) {
                x1 = (int) event.getX(i);
                y1 = (int) event.getY(i);
            } else if (pointerId == 1) {
                x2 = (int) event.getX(i);
                y2 = (int) event.getY(i);
            } else if (pointerId == 2) {
                x3 = (int) event.getX(i);
                y3 = (int) event.getY(i);
            } else if (pointerId == 3) {
                x4 = (int) event.getX(i);
                y4 = (int) event.getY(i);
            }
        }

        int pointerId = event.getPointerId(event.getActionIndex());
        int action = event.getActionMasked();

        try {
            multiTouchEvent4Ex(action, pointerId, x1, y1, x2, y2, x3, y3, x4, y4);
        } catch (UnsatisfiedLinkError e) {
            e.printStackTrace();
        }
        return super.onTouchEvent(event);
    }

/*
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getInt("game_version", 0) == 0) {
            if (ui != null) {
                ui.onTouchEvent(event);
            }

            int x1 = 0, y1 = 0, x2 = 0, y2 = 0, x3 = 0, y3 = 0, x4 = 0, y4 = 0;
            int numEvents = event.getPointerCount();

            for (int i = 0; i < numEvents; i++) {
                int pointerId = event.getPointerId(i);

                if (pointerId == 0) {
                    x1 = (int) event.getX(i);
                    y1 = (int) event.getY(i);
                } else if (pointerId == 1) {
                    x2 = (int) event.getX(i);
                    y2 = (int) event.getY(i);
                } else if (pointerId == 2) {
                    x3 = (int) event.getX(i);
                    y3 = (int) event.getY(i);
                } else if (pointerId == 3) {
                    x4 = (int) event.getX(i);
                    y4 = (int) event.getY(i);
                }
            }

            int pointerId = event.getPointerId(event.getActionIndex());
            int action = event.getActionMasked();

            try {
                multiTouchEvent4Ex(action, pointerId, x1, y1, x2, y2, x3, y3, x4, y4);
            } catch (UnsatisfiedLinkError e) {
                e.printStackTrace();
            }
            return super.onTouchEvent(event);
        }
        // arz version
        else {
            int pointerCount = event.getPointerCount();
            int i = 0;
            int i2 = 0;
            int i3 = 0;
            int i4 = 0;
            int i5 = 0;
            int i6 = 0;
            int i7 = 0;
            int i8 = 0;
            for (int i9 = 0; i9 < pointerCount; i9++) {
                int pointerId = event.getPointerId(i9);
                if (pointerId == 0) {
                    i = (int) event.getX(i9);
                    i2 = (int) event.getY(i9);
                } else if (pointerId == 1) {
                    i3 = (int) event.getX(i9);
                    i4 = (int) event.getY(i9);
                } else if (pointerId == 2) {
                    i5 = (int) event.getX(i9);
                    i6 = (int) event.getY(i9);
                } else if (pointerId == 3) {
                    i7 = (int) event.getX(i9);
                    i8 = (int) event.getY(i9);
                }
            }
            multiTouchEvent4(event.getActionMasked(), event.getPointerId(event.getActionIndex()), i, i2, i3, i4, i5, i6, i7, i8, event);
            return true;
        }
    }
*/

    @Override
    public void onStart() {
        Log.i(TAG, "**** onStart");
        super.onStart();
    }

    @Override
    public void onRestart() {
        Log.i(TAG, "**** onRestart");
        super.onRestart();
    }

    @Override
    public void onResume() {
        Log.i(TAG, "**** onResume");
        super.onResume();

        if (ui != null) {
            ui.onResumeEvent();
        }

        updatePointerCaptureState();
        updateGyroListener();
    }

    public void updatePointerCaptureState() {
        runOnUiThread(() -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                View mainView = GetMainView();
                if (mainView == null) return;

                boolean needCursor = false;
                if (ui != null) {
                    if (ui.isDialogShowing() || ui.isKeyboardShowing() || ui.isPauseActive() || ui.isTextDrawSelectMode()) {
                        needCursor = true;
                    }
                }

                if (needCursor) {
                    if (mainView.hasPointerCapture()) {
                        mainView.releasePointerCapture();
                    }
                } else {
                    if (!mainView.hasPointerCapture()) {
                        mainView.requestPointerCapture();
                    }
                }
            }
        });
    }

    private InputManager mInputManager;
    private InputManager.InputDeviceListener mInputDeviceListener;

    private void initMobiladorPointerCapture() {
        if (mInputManager == null) {
            mInputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
            if (mInputManager != null) {
                mInputDeviceListener = new InputManager.InputDeviceListener() {
                    @Override
                    public void onInputDeviceAdded(int deviceId) {
                        updatePointerCaptureState();
                    }

                    @Override
                    public void onInputDeviceRemoved(int deviceId) {
                        updatePointerCaptureState();
                    }

                    @Override
                    public void onInputDeviceChanged(int deviceId) {
                        updatePointerCaptureState();
                    }
                };
                mInputManager.registerInputDeviceListener(mInputDeviceListener, null);
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            View mainView = GetMainView();
            if (mainView != null) {
                mainView.setFocusable(true);
                mainView.setFocusableInTouchMode(true);
                mainView.setOnCapturedPointerListener((view, event) -> {
                    int action = event.getActionMasked();
                    if (action == MotionEvent.ACTION_MOVE) {
                        float dx = event.getX();
                        float dy = event.getY();
                        try {
                            nativeOnMouseMove(dx, dy);
                        } catch (UnsatisfiedLinkError ignored) {}
                        return true;
                    } else if (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_DOWN) {
                        int buttonState = event.getButtonState();
                        if ((buttonState & MotionEvent.BUTTON_PRIMARY) != 0) {
                            try {
                                nativeOnMouseButton(1, true);
                            } catch (UnsatisfiedLinkError ignored) {}
                        }
                        if ((buttonState & MotionEvent.BUTTON_SECONDARY) != 0) {
                            try {
                                nativeOnMouseButton(2, true);
                            } catch (UnsatisfiedLinkError ignored) {}
                        }
                        return true;
                    } else if (action == MotionEvent.ACTION_BUTTON_RELEASE || action == MotionEvent.ACTION_UP) {
                        int buttonState = event.getButtonState();
                        if ((buttonState & MotionEvent.BUTTON_PRIMARY) == 0) {
                            try {
                                nativeOnMouseButton(1, false);
                            } catch (UnsatisfiedLinkError ignored) {}
                        }
                        if ((buttonState & MotionEvent.BUTTON_SECONDARY) == 0) {
                            try {
                                nativeOnMouseButton(2, false);
                            } catch (UnsatisfiedLinkError ignored) {}
                        }
                        return true;
                    } else if (action == MotionEvent.ACTION_SCROLL) {
                        float scroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
                        try {
                            nativeOnMouseWheel(scroll);
                        } catch (UnsatisfiedLinkError ignored) {}
                        return true;
                    }
                    return false;
                });

                mainView.setOnTouchListener((v, event) -> {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        updatePointerCaptureState();
                    }
                    return false;
                });

                mainView.post(this::updatePointerCaptureState);
            }
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (ui != null) {
            if (ui.isDialogShowing() || ui.isKeyboardShowing()) {
                return super.onKeyDown(keyCode, event);
            }

            // In-game shortcuts for Mobilador / Keyboard players
            if (keyCode == KeyEvent.KEYCODE_T || keyCode == KeyEvent.KEYCODE_SLASH) {
                ui.showKeyboard(true);
                return true;
            }

            if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
                ui.onBackPressed();
                return true;
            }
        }

        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if ((event.getSource() & android.view.InputDevice.SOURCE_MOUSE) != 0 || (event.getSource() & 0x00020004) != 0) {
            if (event.getAction() == MotionEvent.ACTION_SCROLL) {
                float scroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
                try {
                    nativeOnMouseWheel(scroll);
                } catch (UnsatisfiedLinkError ignored) {}
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    public void onPause() {
        Log.i(TAG, "**** onPause");
        stopGyro();
        if (ui != null) {
            ui.onPauseEvent();
        }
        try {
            nativeOnAppPause();
        } catch (UnsatisfiedLinkError ignored) {}
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) {
            try {
                nativeOnAppPause();
            } catch (UnsatisfiedLinkError ignored) {}
        }
    }

    @Override
    public void onStop() {
        Log.i(TAG, "**** onStop");
        super.onStop();
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "**** onDestroy");
        try {
            DiscordRpcController.get(this).onGameStopped();
        } catch (Throwable ignored) {
        }
        if (ui != null) {
            ui.destroyCEF();
        }
        if (mInputManager != null && mInputDeviceListener != null) {
            mInputManager.unregisterInputDeviceListener(mInputDeviceListener);
        }
        super.onDestroy();
    }
}

