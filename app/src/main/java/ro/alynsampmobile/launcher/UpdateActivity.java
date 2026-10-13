package ro.alynsampmobile.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;
import android.widget.ProgressBar;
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

import ro.alynsampmobile.launcher.utils.Utils;
import ro.alynsampmobile.launcher.utils.ZipExtractor;

@Obfuscate
public class UpdateActivity extends AppCompatActivity {
    private static final String TAG = "UpdateActivity";

    public enum UpdateMode {
        Undefined,
        GameUpdate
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

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(1);
        Utils.setFullscreen(this);
        setContentView(R.layout.activity_update);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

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
        final String zipFileName = "canda_candu_" + filesType + ".zip";
        File cacheDir = getExternalCacheDir() != null ? getExternalCacheDir() : getCacheDir();
        final File zipFile = new File(cacheDir, zipFileName);

        if (zipFile.exists()) {
            zipFile.delete();
        }

        final MaterialTextView updateState = findViewById(R.id.update_state);
        final MaterialTextView progressTxt = findViewById(R.id.progress);
        final MaterialTextView filenameTxt = findViewById(R.id.filename);
        final MaterialTextView sizeTxt = findViewById(R.id.size);
        final ProgressBar progressBar = findViewById(R.id.progressBar);

        updateState.setText("Mendownload Data Game (" + filesType.toUpperCase() + ")...");
        filenameTxt.setText(filesType + ".zip");
        sizeTxt.setText("Menghubungkan ke Server...");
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

                                runOnUiThread(() -> {
                                    updateState.setText("Instalasi Selesai!");
                                    progressBar.setProgress(100);
                                    progressTxt.setText("100%");
                                    filenameTxt.setText("Berhasil!");
                                    sizeTxt.setText("");

                                    new AlertDialog.Builder(UpdateActivity.this)
                                            .setTitle("Canda Candu")
                                            .setMessage("Data game (" + filesType.toUpperCase() + ") berhasil dipasang dari Server tanpa ZArchiver!\nSelamat bermain di Canda Candu Roleplay.")
                                            .setPositiveButton("Masuk Game", (dialog, which) -> {
                                                Intent intent = new Intent(UpdateActivity.this, MainActivity.class);
                                                intent.putExtra("extra_check", "alynsampmobile1337");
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
                            new AlertDialog.Builder(UpdateActivity.this)
                                    .setTitle("Gagal Download Data")
                                    .setMessage("Server down, tunggu informasi selanjutnya lewat discord")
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