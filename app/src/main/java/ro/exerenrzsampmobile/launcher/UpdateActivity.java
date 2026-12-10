package ro.exerenrzsampmobile.launcher;
/* @exrn:id-exeren-core */

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.downloader.Error;
import com.downloader.OnDownloadListener;
import com.downloader.PRDownloader;
import com.downloader.PRDownloaderConfig;
import com.google.android.material.textview.MaterialTextView;
import com.joom.paranoid.Obfuscate;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import ro.exerenrzsampmobile.launcher.utils.Utils;
import ro.exerenrzsampmobile.launcher.utils.ZipExtractor;
import ro.exerenrzsampmobile.launcher.utils.GtaDataImporter;

@Obfuscate
public class UpdateActivity extends AppCompatActivity {
    private static final String TAG = "UpdateActivity";

    public enum UpdateMode {
        Undefined,
        GameUpdate,
        DataImport
    }

    public enum GameStatus {
        Undefined,
        GameUpdateRequired,
        GameFilesUpdateRequired,
        Updated
    }

    public enum UpdateStatus {
        Undefined,
        CheckUpdate,
        DownloadGame,
        DownloadGameFiles
    }

    private int currentDownloadId = -1;
    private String targetFilesType = "full";
    private ObjectAnimator pulseAnim;
    private long lastCalcTime = 0;
    private long lastCalcBytes = 0;
    private double smoothedSpeed = 0;
    private final List<Uri> selectedMainArchives = new ArrayList<>();
    private final List<Uri> selectedPatchArchives = new ArrayList<>();
    private GtaDataImporter dataImporter;
    private String importMode = GtaDataImporter.MODE_FULL;

    private void startLoopingAnimation() {
        ImageView logo = findViewById(R.id.icon);
        if (logo == null) return;
        PropertyValuesHolder scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.10f, 1.0f);
        PropertyValuesHolder scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.10f, 1.0f);
        PropertyValuesHolder alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 0.85f, 1.0f, 0.85f);
        pulseAnim = ObjectAnimator.ofPropertyValuesHolder(logo, scaleX, scaleY, alpha);
        pulseAnim.setDuration(1200);
        pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnim.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        pulseAnim.start();
    }

    private void stopLoopingAnimation() {
        if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
        }
    }

    private static final int PICK_MAIN_OBB = 7101;
    private static final int PICK_PATCH_OBB = 7102;
    private static final int PICK_GTA_APK = 7103;

    private void setupDataImport() {
        dataImporter = new GtaDataImporter(this);
        TextView status = findViewById(R.id.import_status);
        ProgressBar progress = findViewById(R.id.import_progress);
        TextView modeLabel = findViewById(R.id.import_mode);
        Button full = findViewById(R.id.btn_mode_full);
        Button lite = findViewById(R.id.btn_mode_lite);

        String warning = dataImporter.getGtaVersionWarning();
        if (warning != null) status.setText(warning);

        full.setOnClickListener(v -> {
            importMode = GtaDataImporter.MODE_FULL;
            modeLabel.setText("Mode: Penuh");
        });
        lite.setOnClickListener(v -> {
            importMode = GtaDataImporter.MODE_LITE;
            modeLabel.setText("Mode: Hemat (eksperimental)");
        });

        findViewById(R.id.btn_pick_main).setOnClickListener(v -> pickDocument(PICK_MAIN_OBB,
                new String[]{"application/octet-stream", "application/zip"}));
        findViewById(R.id.btn_pick_patch).setOnClickListener(v -> pickDocument(PICK_PATCH_OBB,
                new String[]{"application/octet-stream", "application/zip"}));
        findViewById(R.id.btn_import_from_gta).setOnClickListener(v -> importInstalledGta());
        findViewById(R.id.btn_import_cancel).setOnClickListener(v -> {
            if (dataImporter != null) dataImporter.cancel();
            finish();
        });
    }

    private void pickDocument(int requestCode, String[] mimeTypes) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        startActivityForResult(intent, requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        getContentResolver().takePersistableUriPermission(uri,
                data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
        if (requestCode == PICK_MAIN_OBB) {
            selectedMainArchives.clear();
            selectedMainArchives.add(uri);
            ((TextView)findViewById(R.id.import_status)).setText("Main dipilih. Pilih patch, lalu mulai import.");
        } else if (requestCode == PICK_PATCH_OBB) {
            selectedPatchArchives.clear();
            selectedPatchArchives.add(uri);
            ((TextView)findViewById(R.id.import_status)).setText("Patch dipilih. Memulai import…");
            startImport(selectedMainArchives, selectedPatchArchives);
        } else if (requestCode == PICK_GTA_APK) {
            startImport(java.util.Collections.singletonList(uri), java.util.Collections.emptyList());
        }
    }

    private void importInstalledGta() {
        List<Uri> sources = dataImporter.getGtaSourceUris();
        if (sources.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("GTA SA tidak ditemukan")
                    .setMessage("Instal GTA: SA resmi, atau pilih file OBB main dan patch dari Downloads.")
                    .setPositiveButton("Pilih OBB main", (d, w) -> pickDocument(PICK_MAIN_OBB,
                            new String[]{"application/octet-stream", "application/zip"}))
                    .setNegativeButton("Tutup", null).show();
            return;
        }
        String warning = dataImporter.getGtaVersionWarning();
        if (warning != null) {
            new AlertDialog.Builder(this).setTitle("Versi GTA SA berbeda")
                    .setMessage(warning + " Tetap lanjutkan import?")
                    .setPositiveButton("Lanjut", (d, w) -> startImport(sources, java.util.Collections.emptyList()))
                    .setNegativeButton("Batal", null).show();
        } else {
            startImport(sources, java.util.Collections.emptyList());
        }
    }

    private void startImport(List<Uri> main, List<Uri> patch) {
        ProgressBar progress = findViewById(R.id.import_progress);
        TextView status = findViewById(R.id.import_status);
        findViewById(R.id.btn_pick_main).setEnabled(false);
        findViewById(R.id.btn_pick_patch).setEnabled(false);
        findViewById(R.id.btn_import_from_gta).setEnabled(false);
        dataImporter.importArchives(main, patch, importMode, new GtaDataImporter.Progress() {
            @Override
            public boolean onProgress(String name, long done, long total) {
                runOnUiThread(() -> {
                    if (total > 0) progress.setProgress((int)Math.min(100, done * 100 / total));
                    status.setText(name);
                });
                return !isFinishing();
            }

            @Override
            public void onFinished(boolean ok, String message) {
                runOnUiThread(() -> {
                    status.setText(message);
                    if (ok) {
                        progress.setProgress(100);
                        new AlertDialog.Builder(UpdateActivity.this).setTitle("Import selesai")
                                .setMessage("Data siap. ExSAMP akan dibuka.")
                                .setPositiveButton("Lanjut", (d, w) -> {
                                    Intent intent = new Intent(UpdateActivity.this, MainActivity.class);
                                    intent.putExtra("extra_check", "exerenrzsampmobile1337");
                                    startActivity(intent);
                                    finish();
                                }).setCancelable(false).show();
                    } else {
                        findViewById(R.id.btn_pick_main).setEnabled(true);
                        findViewById(R.id.btn_pick_patch).setEnabled(true);
                        findViewById(R.id.btn_import_from_gta).setEnabled(true);
                    }
                });
            }
        });
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(1);
        Utils.setFullscreen(this);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        String modeExtra = getIntent().getStringExtra("mode");
        if (UpdateMode.DataImport.name().equals(modeExtra)) {
            setContentView(R.layout.layout_data_import);
            setupDataImport();
            return;
        }

        setContentView(R.layout.activity_update);

        ((MaterialTextView) findViewById(R.id.ahahaha)).setText(Utils.copyright);

        if (getIntent().hasExtra("files_type")) {
            targetFilesType = getIntent().getStringExtra("files_type");
        } else {
            targetFilesType = getSharedPreferences("samp_settings", Context.MODE_PRIVATE).getString("files_type", "full");
        }

        PRDownloader.initialize(getApplicationContext(), PRDownloaderConfig.newBuilder()
                .setDatabaseEnabled(true)
                .setReadTimeout(60000)
                .setConnectTimeout(60000)
                .build());

        startLoopingAnimation();
        startZipDownloadAndExtraction(targetFilesType);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            Utils.setFullscreen(this);
        }
    }

    @SuppressLint("SetTextI18n")
    private void startZipDownloadAndExtraction(final String filesType) {
        final String downloadUrl = Utils.getZipDownloadUrl(this, filesType);
        final String zipFileName = "exsamp_" + filesType + ".zip";
        File cacheDir = getExternalCacheDir() != null ? getExternalCacheDir() : getCacheDir();
        final File zipFile = new File(cacheDir, zipFileName);

        if (zipFile.exists()) {
            zipFile.delete();
        }

        final MaterialTextView updateState = findViewById(R.id.update_state);
        final MaterialTextView progressTxt = findViewById(R.id.progress);
        final MaterialTextView filenameTxt = findViewById(R.id.filename);
        final MaterialTextView sizeTxt = findViewById(R.id.size);
        final MaterialTextView speedTxt = findViewById(R.id.download_speed);
        final MaterialTextView etaTxt = findViewById(R.id.download_eta);
        final ProgressBar progressBar = findViewById(R.id.progressBar);

        final long downloadStartTime = System.currentTimeMillis();
        lastCalcTime = 0;
        lastCalcBytes = 0;
        smoothedSpeed = 0;

        updateState.setText("Mendownload Data Game (" + filesType.toUpperCase() + ")...");
        filenameTxt.setText(filesType + ".zip");
        sizeTxt.setText("Menghubungkan ke Server...");
        if (speedTxt != null) speedTxt.setText("Kecepatan: Menghitung...");
        if (etaTxt != null) etaTxt.setText("Sisa: Menghitung... (Estimasi: --)");
        progressBar.setIndeterminate(true);

        currentDownloadId = PRDownloader.download(downloadUrl, cacheDir.getAbsolutePath(), zipFileName)
                .build()
                .setOnStartOrResumeListener(() -> runOnUiThread(() -> {
                    updateState.setText("Mendownload Data Game (" + filesType.toUpperCase() + ")...");
                    progressBar.setIndeterminate(false);
                }))
                .setOnProgressListener(progress -> runOnUiThread(() -> {
                    long current = progress.currentBytes;
                    long total = progress.totalBytes;
                    if (total > 0) {
                        int percent = (int) ((current * 100) / total);
                        progressBar.setIndeterminate(false);
                        progressBar.setMax(100);
                        progressBar.setProgress(percent);
                        progressTxt.setText(percent + "%");
                        sizeTxt.setText(Utils.convertBytesToString(current) + " / " + Utils.convertBytesToString(total));

                        // Speed, Remaining Size, and ETA Calculation
                        long now = System.currentTimeMillis();
                        if (lastCalcTime == 0) {
                            lastCalcTime = now;
                            lastCalcBytes = current;
                        } else {
                            long timeDiff = now - lastCalcTime;
                            if (timeDiff >= 500) {
                                long bytesDiff = current - lastCalcBytes;
                                double instantSpeed = (bytesDiff * 1000.0) / timeDiff;
                                if (smoothedSpeed == 0) {
                                    smoothedSpeed = instantSpeed;
                                } else {
                                    smoothedSpeed = (smoothedSpeed * 0.65) + (instantSpeed * 0.35);
                                }
                                lastCalcTime = now;
                                lastCalcBytes = current;

                                if (speedTxt != null) {
                                    speedTxt.setText("Kecepatan: " + Utils.convertBytesToString((long) smoothedSpeed) + "/s");
                                }

                                long remainingBytes = Math.max(0, total - current);
                                String remainingStr = Utils.convertBytesToString(remainingBytes);
                                if (etaTxt != null) {
                                    if (smoothedSpeed > 2048) {
                                        long etaSeconds = (long) (remainingBytes / smoothedSpeed);
                                        String etaStr;
                                        if (etaSeconds < 60) {
                                            etaStr = etaSeconds + " dtk";
                                        } else if (etaSeconds < 3600) {
                                            etaStr = (etaSeconds / 60) + "m " + (etaSeconds % 60) + "s";
                                        } else {
                                            etaStr = (etaSeconds / 3600) + "j " + ((etaSeconds % 3600) / 60) + "m";
                                        }
                                        etaTxt.setText("Sisa: " + remainingStr + " (" + etaStr + ")");
                                    } else {
                                        etaTxt.setText("Sisa: " + remainingStr);
                                    }
                                }
                            }
                        }
                    } else {
                        progressBar.setIndeterminate(true);
                        sizeTxt.setText(Utils.convertBytesToString(current));
                    }
                    filenameTxt.setText(filesType + ".zip");
                }))
                .start(new OnDownloadListener() {
                    @Override
                    public void onDownloadComplete() {
                        runOnUiThread(() -> {
                            updateState.setText("Mengekstrak Data Game...");
                            progressBar.setIndeterminate(false);
                            progressBar.setMax(100);
                            progressBar.setProgress(0);
                            progressTxt.setText("0%");
                            filenameTxt.setText("Mempersiapkan ekstraksi...");
                            sizeTxt.setText("");
                            if (speedTxt != null) speedTxt.setText("Status: Mengekstrak");
                            if (etaTxt != null) etaTxt.setText("Mohon tunggu...");
                        });

                        File gameFilesDir = getExternalFilesDir(null);
                        ZipExtractor.extract(zipFile, gameFilesDir, new ZipExtractor.ExtractCallback() {
                            @Override
                            public void onProgress(String currentFileName, long extractedBytes, int percent) {
                                runOnUiThread(() -> {
                                    updateState.setText("Mengekstrak Data Game (Mohon Tunggu)...");
                                    filenameTxt.setText(currentFileName);
                                    progressBar.setProgress(percent);
                                    progressTxt.setText(percent + "%");
                                    sizeTxt.setText("Ukuran: " + Utils.convertBytesToString(extractedBytes));
                                });
                            }

                            @Override
                            public void onCompleted() {
                                if (zipFile.exists()) {
                                    zipFile.delete();
                                }

                                Utils.saveSettings(UpdateActivity.this);
                                getSharedPreferences("samp_settings", Context.MODE_PRIVATE).edit()
                                        .putString("files_type", filesType)
                                        .apply();

                                long elapsedMs = System.currentTimeMillis() - downloadStartTime;
                                long totalSecs = Math.max(1, elapsedMs / 1000);
                                long hours = totalSecs / 3600;
                                long minutes = (totalSecs % 3600) / 60;
                                long seconds = totalSecs % 60;

                                String durationText;
                                if (hours > 0) {
                                    durationText = hours + " jam " + minutes + " menit " + seconds + " detik";
                                } else if (minutes > 0) {
                                    durationText = minutes + " menit " + seconds + " detik";
                                } else {
                                    durationText = seconds + " detik";
                                }

                                runOnUiThread(() -> {
                                    updateState.setText("Instalasi Selesai!");
                                    progressBar.setProgress(100);
                                    progressTxt.setText("100%");
                                    filenameTxt.setText("Berhasil!");
                                    sizeTxt.setText("");

                                    stopLoopingAnimation();
                                    new AlertDialog.Builder(UpdateActivity.this)
                                            .setTitle("Selesai Mendownload")
                                            .setMessage("Selesai mendownload dan memasang data game (" + filesType.toUpperCase() + ").\n\nWaktu yang dihabiskan untuk mendownload: " + durationText + ".\n\nSilakan masuk ke dalam game.")
                                            .setPositiveButton("Masuk Game", (dialog, which) -> {
                                                Intent intent = new Intent(UpdateActivity.this, MainActivity.class);
                                                intent.putExtra("extra_check", "exerenrzsampmobile1337");
                                                startActivity(intent);
                                                finish();
                                            })
                                            .setCancelable(false)
                                            .show();
                                });
                            }

                            @Override
                            public void onError(Exception e) {
                                runOnUiThread(() -> {
                                    stopLoopingAnimation();
                                    new AlertDialog.Builder(UpdateActivity.this)
                                            .setTitle("Gagal Mengekstrak")
                                            .setMessage("Terjadi kesalahan saat mengekstrak data game:\n" + e.getMessage() + "\n\nPastikan ruang penyimpanan internal HP mencukupi.")
                                            .setPositiveButton("Coba Lagi", (dialog, which) -> startZipDownloadAndExtraction(filesType))
                                            .setNegativeButton("Keluar", (dialog, which) -> finish())
                                            .setCancelable(false)
                                            .show();
                                });
                            }
                        });
                    }

                    @Override
                    public void onError(Error error) {
                        runOnUiThread(() -> {
                            stopLoopingAnimation();
                            String errorDetail = "Server down atau koneksi terputus, tunggu informasi selanjutnya lewat discord";
                            if (error != null) {
                                if (error.isConnectionError()) {
                                    errorDetail = "Koneksi ke server download gagal atau terputus. Pastikan koneksi internet aktif.";
                                } else if (error.getResponseCode() > 0) {
                                    errorDetail = "Server download mengembalikan kode error: " + error.getResponseCode();
                                }
                            }
                            new AlertDialog.Builder(UpdateActivity.this)
                                    .setTitle("Gagal Download Data")
                                    .setMessage(errorDetail)
                                    .setPositiveButton("Buka Discord", (dialog, which) -> {
                                        try {
                                            Intent discordIntent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Utils.discord));
                                            startActivity(discordIntent);
                                        } catch (Exception ignored) {}
                                    })
                                    .setNegativeButton("Coba Lagi", (dialog, which) -> startZipDownloadAndExtraction(filesType))
                                    .setNeutralButton("Keluar", (dialog, which) -> finish())
                                    .setCancelable(false)
                                    .show();
                        });
                    }
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopLoopingAnimation();
        if (currentDownloadId != -1) {
            PRDownloader.cancel(currentDownloadId);
        }
    }


    @Override
    public void onBackPressed() {
        super.onBackPressed();
        quitApp();
    }

    private long quit_time = 0;

    public void quitApp() {
        if ((System.currentTimeMillis() - quit_time) > 2000) {
            Toast.makeText(this, "Tekan sekali lagi untuk keluar.", Toast.LENGTH_LONG).show();
            quit_time = System.currentTimeMillis();
        } else {
            finish();
        }
    }
}