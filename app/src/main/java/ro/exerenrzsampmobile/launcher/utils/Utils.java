package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.text.TextUtils;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.joom.paranoid.Obfuscate;
import ro.exerenrzsampmobile.launcher.BuildConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.text.CharacterIterator;
import java.text.StringCharacterIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import ro.exerenrzsampmobile.launcher.ui.adapter.PreviewAdapter;
import ro.exerenrzsampmobile.launcher.ui.fragment.SupportPageFragment;

@Obfuscate
public class Utils {
    private static volatile okhttp3.OkHttpClient sHttpClient;

    static okhttp3.OkHttpClient getHttpClient() {
        okhttp3.OkHttpClient c = sHttpClient;
        if (c == null) {
            synchronized (Utils.class) {
                c = sHttpClient;
                if (c == null) {
                    c = new okhttp3.OkHttpClient();
                    sHttpClient = c;
                }
            }
        }
        return c;
    }
    public static String copyright = "Create by Rensth";
    public static String web = "http://43.173.15.219/";
    public static String github = "https://github.com/rensth";
    public static String discord = "https://discord.gg/Tdt7XGGJn";

    // Public Server
    public static final String PUBLIC_SERVER_HOST = "43.173.15.219";
    public static final int PUBLIC_SERVER_PORT = 7777;

    // Tester Server (Exclusive for Whitelisted Tester)
    public static final String TEST_SERVER_HOST = "45.127.32.249";
    public static final int TEST_SERVER_PORT = 25551;

    // Server ExSAMP Configuration
    // TODO(keamanan): masih http:// karena server hosting belum tentu punya HTTPS.
    // Risiko: isi info.json / daftar file / zip bisa diubah di tengah jalan (MITM)
    // sehingga penyerang bisa menyuntik file berbahaya walau path sudah divalidasi.
    // Mitigasi saat ini: sha256 opsional per file + validasi path. Pindah ke https
    // begitu sertifikat tersedia.
    public static String vpsHost = "43.173.15.219";
    public static String vpsBaseUrl = "http://" + vpsHost;
    public static String liteZipUrl = vpsBaseUrl + "/lite.zip";
    public static String fullZipUrl = vpsBaseUrl + "/full.zip";

    public static String update = vpsBaseUrl + "/info.json";
    public static String changelog = vpsBaseUrl + "/changelog.txt";
    public static String hostedServersFileStr = vpsBaseUrl + "/hosted.json";
    public static String bannedServersFileStr = vpsBaseUrl + "/banned.json";
    public static String faqURL = vpsBaseUrl + "/faq.json";
    public static String previewsUrl = vpsBaseUrl + "/previews.json";

    public static void setFullscreen(Activity activity) {
        if (activity == null || activity.getWindow() == null) return;
        try {
            View decorView = activity.getWindow().getDecorView();
            int uiOptions = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN;
            decorView.setSystemUiVisibility(uiOptions);
            decorView.setOnSystemUiVisibilityChangeListener(visibility -> {
                if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                    decorView.setSystemUiVisibility(uiOptions);
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static boolean isGameDataInstalled(Context context) {
        if (context == null) return false;
        File filesDir = context.getExternalFilesDir(null);
        if (filesDir == null) return false;

        // Cek file esensial GTA SA & SAMP
        File gta3 = new File(filesDir, "texdb/gta3.img");
        File gtaDat = new File(filesDir, "data/gta.dat");
        File anim = new File(filesDir, "anim/anim.img");
        return gta3.exists() || gtaDat.exists() || anim.exists();
    }

    /* Folder data game yang mungkin dipakai (lokasi aset bisa berbeda-beda).
     * data_lite / data_full diletakkan di salah satunya oleh pengguna. */
    public static java.util.List<File> getGameDataRoots(Context context) {
        java.util.List<File> roots = new java.util.ArrayList<>();
        if (context == null) return roots;
        File ext = context.getExternalFilesDir(null);
        if (ext != null) roots.add(ext);
        roots.add(context.getFilesDir());
        File[] media = context.getExternalMediaDirs();
        if (media != null) {
            for (File m : media) {
                if (m != null) roots.add(m);
            }
        }
        return roots;
    }

    /* Tipe data yang terpasang: "lite", "full", atau null bila belum ada. */
    public static String getInstalledDataVersion(Context context) {
        for (File root : getGameDataRoots(context)) {
            File full = new File(root, "data_full");
            File lite = new File(root, "data_lite");
            if (full.isDirectory() && new File(full, "texdb").exists()) return "full";
            if (lite.isDirectory() && new File(lite, "texdb").exists()) return "lite";
        }
        return null;
    }

    public static String getZipDownloadUrl(Context context, String filesType) {
        if ("lite".equalsIgnoreCase(filesType)) {
            return liteZipUrl;
        }
        return fullZipUrl;
    }

    private static List<PreviewAdapter.PreviewItem> cachedPreviews = null;
    private static List<SupportPageFragment.FAQItem> cachedFaqs = null;

    public enum GPUType {
        NONE,
        DXT,
        PVR,
        ETC
    }

    public static GPUType GPU_TYPE = GPUType.NONE;

    public static boolean appStatus() {
        return true;
    }

    public static void showAppStatusWarning(Activity activity) {
    }

    private static String xor_key = "exerenrz_samp_mobile";

    public static String xorEncrypt(String input) {
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            output.append((char) (input.charAt(i) ^ xor_key.charAt(i % xor_key.length())));
        }
        return Base64.encodeToString(output.toString().getBytes(), Base64.NO_WRAP);
    }

    public static String xorDecrypt(String input) {
        byte[] data = Base64.decode(input, Base64.NO_WRAP);
        String decodedString = new String(data);
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < decodedString.length(); i++) {
            output.append((char) (decodedString.charAt(i) ^ xor_key.charAt(i % xor_key.length())));
        }
        return output.toString();
    }

    public static boolean isTester(Context context) {
        if (context == null) return false;
        try {
            SharedPreferences prefs = context.getSharedPreferences("exsamp_tester", Context.MODE_PRIVATE);
            if (prefs.getBoolean("is_tester", false)) {
                return true;
            }

            // Check Android ID (Tester device)
            String androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
            if (androidId != null && (androidId.equalsIgnoreCase("f3e8856c1020") || androidId.contains("f3e8856c1020"))) {
                return true;
            }

            // Check Build Model / Device / Product
            String model = Build.MODEL;
            String device = Build.DEVICE;
            String product = Build.PRODUCT;
            if ((model != null && (model.equalsIgnoreCase("M2010J19CG") || model.toLowerCase().contains("m2010j19cg"))) ||
                (device != null && device.equalsIgnoreCase("citrus")) ||
                (product != null && product.contains("citrus"))) {
                return true;
            }

            // Check saved nickname
            SharedPreferences sampPrefs = context.getSharedPreferences("samp_settings", Context.MODE_PRIVATE);
            String nick = sampPrefs.getString("nick_name", "");
            if ("exeren".equalsIgnoreCase(nick) || "Rensth".equalsIgnoreCase(nick) || "tester".equalsIgnoreCase(nick)) {
                return true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    public static void setTesterMode(Context context, boolean isTester) {
        if (context == null) return;
        context.getSharedPreferences("exsamp_tester", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("is_tester", isTester)
                .apply();
    }

    public static boolean isTesterUsingPublicServer(Context context) {
        if (context == null) return false;
        return context.getSharedPreferences("exsamp_tester", Context.MODE_PRIVATE)
                .getBoolean("use_public_server", false);
    }

    public static void setTesterUsingPublicServer(Context context, boolean usePublic) {
        if (context == null) return;
        context.getSharedPreferences("exsamp_tester", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("use_public_server", usePublic)
                .apply();
    }

    public static String getActiveServerHost(Context context) {
        if (context != null) {
            ServerManager.ServerEntry active = ServerManager.getActive(context);
            if (active != null && !TextUtils.isEmpty(active.host())) {
                return active.host();
            }
        }
        if (isTester(context)) {
            return isTesterUsingPublicServer(context) ? PUBLIC_SERVER_HOST : TEST_SERVER_HOST;
        }
        return PUBLIC_SERVER_HOST;
    }

    public static int getActiveServerPort(Context context) {
        if (context != null) {
            ServerManager.ServerEntry active = ServerManager.getActive(context);
            if (active != null && active.port() > 0) {
                return active.port();
            }
        }
        if (isTester(context)) {
            return isTesterUsingPublicServer(context) ? PUBLIC_SERVER_PORT : TEST_SERVER_PORT;
        }
        return PUBLIC_SERVER_PORT;
    }

    public static void showNoLogoToast(Activity activity, String message) {
        if (activity == null || activity.isFinishing()) return;
        activity.runOnUiThread(() -> {
            try {
                final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
                if (decor == null) return;

                final FrameLayout container = new FrameLayout(activity);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                );
                lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                lp.bottomMargin = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 64, activity.getResources().getDisplayMetrics());

                TextView tv = new TextView(activity);
                tv.setText(message);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setGravity(Gravity.CENTER);

                int padH = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 22, activity.getResources().getDisplayMetrics());
                int padV = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 11, activity.getResources().getDisplayMetrics());
                tv.setPadding(padH, padV, padH, padV);

                GradientDrawable gd = new GradientDrawable();
                gd.setColor(Color.parseColor("#E6222222"));
                gd.setCornerRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24, activity.getResources().getDisplayMetrics()));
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
                    }, 2200);
                }).start();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public static String getHWID(Context context) {
        String androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        String hwid = "exerenrz_samp_mobile_" + androidId;

        try {
            JSONObject json = new JSONObject();
            json.put("hwid", hwid);
            writeJSONToFile(new File(context.getExternalFilesDir(null), "hwid.json"), json);
        } catch (JSONException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }

        return hwid;
    }

    public static String getChangelog() {
        System.out.println("getChangelog");

        try {
            return getStringOutputByURL(changelog);
        } catch (IOException e) {
            e.printStackTrace();
        }

        return null;
    }

    public static void fetchPreviews(final PreviewCallback callback) {
        if (cachedPreviews != null && !cachedPreviews.isEmpty()) {
            if (callback != null) {
                new Handler(Looper.getMainLooper()).post(() -> callback.onSuccess(cachedPreviews));
            }
            return;
        }

        OkHttpClient client = getHttpClient();
        Request request = new Request.Builder()
                .url(previewsUrl)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (callback != null) {
                        callback.onSuccess(getDefaultCdnPreviews());
                    }
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (!response.isSuccessful()) {
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (callback != null) {
                            callback.onSuccess(getDefaultCdnPreviews());
                        }
                    });
                    return;
                }

                String jsonResponse = response.body().string();
                try {
                    JSONArray jsonArray = new JSONArray(jsonResponse);
                    List<PreviewAdapter.PreviewItem> previews = new ArrayList<>();

                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject jsonObject = jsonArray.getJSONObject(i);
                        String imageUrl = jsonObject.getString("imageUrl");
                        String title = jsonObject.getString("title");
                        String subtitle = jsonObject.getString("subtitle");

                        PreviewAdapter.PreviewItem item = new PreviewAdapter.PreviewItem(imageUrl, title, subtitle);
                        previews.add(item);
                    }

                    if (previews.isEmpty()) {
                        previews = getDefaultCdnPreviews();
                    }

                    cachedPreviews = previews;

                    List<PreviewAdapter.PreviewItem> finalPreviews = previews;
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (callback != null) {
                            callback.onSuccess(finalPreviews);
                        }
                    });

                } catch (JSONException e) {
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (callback != null) {
                            callback.onSuccess(getDefaultCdnPreviews());
                        }
                    });
                }
            }
        });
    }

    public static List<PreviewAdapter.PreviewItem> getDefaultCdnPreviews() {
        List<PreviewAdapter.PreviewItem> list = new ArrayList<>();
        list.add(new PreviewAdapter.PreviewItem(
                "https://images.unsplash.com/photo-1542282088-72c9c27ed0cd?auto=format&fit=crop&w=800&q=80",
                "Los Santos Downtown",
                "Nikmati roleplay kota metropolitan modern bersama ratusan warga aktif setiap harinya."
        ));
        list.add(new PreviewAdapter.PreviewItem(
                "https://images.unsplash.com/photo-1511919884226-fd3cad34687c?auto=format&fit=crop&w=800&q=80",
                "Custom Supercars & Tuning",
                "Koleksi puluhan kendaraan eksklusif dengan handling realistis dan audio memukau."
        ));
        list.add(new PreviewAdapter.PreviewItem(
                "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?auto=format&fit=crop&w=800&q=80",
                "Property & Luxury Mansions",
                "Beli hunian impian, kelola bisnis pribadi, dan kuasai perekonomian kota ExSAMP."
        ));
        list.add(new PreviewAdapter.PreviewItem(
                "https://images.unsplash.com/photo-1517457373958-b7bdd4587205?auto=format&fit=crop&w=800&q=80",
                "Komunitas & Event Spesial",
                "Event mingguan berhadiah menarik, turnamen balap, dan serunya komunitas roleplay Indonesia."
        ));
        return list;
    }

    public interface PreviewCallback {
        void onSuccess(List<PreviewAdapter.PreviewItem> previews);

        void onError(Exception e);
    }

    public static void fetchFaqs(FaqCallback callback) {
        if (cachedFaqs != null && !cachedFaqs.isEmpty()) {
            if (callback != null) {
                new Handler(Looper.getMainLooper()).post(() -> callback.onSuccess(cachedFaqs));
            }
            return;
        }

        OkHttpClient client = getHttpClient();
        Request request = new Request.Builder()
                .url(faqURL)
                .get()
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onError("Failed to load FAQs");
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (!response.isSuccessful()) {
                    callback.onError("Failed to load FAQs. Error code: " + response.code());
                    return;
                }

                String responseBody = response.body().string();
                try {
                    JSONArray jsonArray = new JSONArray(responseBody);
                    List<SupportPageFragment.FAQItem> faqList = new ArrayList<>();

                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject jsonObject = jsonArray.getJSONObject(i);
                        String question = jsonObject.getString("question");
                        String answer = jsonObject.getString("answer");

                        // Create a new FAQItem using the constructor
                        SupportPageFragment.FAQItem faqItem = new SupportPageFragment.FAQItem(question, answer);
                        faqList.add(faqItem);
                    }

                    // Cache the FAQs
                    cachedFaqs = faqList;

                    new Handler(Looper.getMainLooper()).post(() -> callback.onSuccess(faqList));
                } catch (JSONException e) {
                    callback.onError("Failed to parse FAQs");
                }
            }
        });
    }

    public interface FaqCallback {
        void onSuccess(List<SupportPageFragment.FAQItem> faqList);

        void onError(String errorMessage);
    }

    public static boolean isOnline(Activity activity) {
        System.out.println("isOnline");
        ConnectivityManager connectivityManager = (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo activeNetworkInfo = connectivityManager != null ? connectivityManager.getActiveNetworkInfo() : null;
        return activeNetworkInfo != null && activeNetworkInfo.isConnectedOrConnecting();
    }

    public static void saveSettings(Context ctx) {
        System.out.println("saveSettings");

        try {
            File file = new File(ctx.getExternalFilesDir(null), "SAMP/settings.json");
            if (file.getParentFile() != null && !file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }

            if (file.exists()) {
                file.delete();
            }

            SharedPreferences settings_prefs = ctx.getSharedPreferences("samp_settings", Context.MODE_PRIVATE);
            SharedPreferences server_prefs = ctx.getSharedPreferences("samp_server", Context.MODE_PRIVATE);

            JSONObject jSONObject = new JSONObject();
            jSONObject.put("client", new JSONObject());
            jSONObject.getJSONObject("client").put("server", new JSONObject());

            String defaultHost = Utils.getActiveServerHost(ctx);
            int defaultPort = Utils.getActiveServerPort(ctx);
            String chosenHost = server_prefs.getString("host", defaultHost);
            int chosenPort;
            try {
                chosenPort = Integer.parseInt(server_prefs.getString("port", String.valueOf(defaultPort)));
            } catch (Exception ignored) {
                chosenPort = defaultPort;
            }
            jSONObject.getJSONObject("client").getJSONObject("server").put("host", chosenHost);
            jSONObject.getJSONObject("client").getJSONObject("server").put("port", chosenPort);
            jSONObject.getJSONObject("client").getJSONObject("server").put("password", server_prefs.getString("password", ""));
            /* Mode protokol: dari auto-detect (ServerProtocolResolver) yang ditulis
             * oleh ServersPageFragment.launchGameWithPassword ke samp_server:protocol_dl.
             * Default false (0.3.7) bila belum ada. */
            boolean dlRequested = server_prefs.getBoolean("protocol_dl", false);
            if (dlRequested) {
                jSONObject.getJSONObject("client").getJSONObject("server").put("protocol_dl", true);
                if (BuildConfig.DEBUG && server_prefs.getBoolean("dl_debug_finish", false)) {
                    jSONObject.getJSONObject("client").getJSONObject("server").put("dl_debug_finish", true);
                }
                else {
                    jSONObject.getJSONObject("client").getJSONObject("server").remove("dl_debug_finish");
                }
            }
            else {
                jSONObject.getJSONObject("client").getJSONObject("server").remove("protocol_dl");
                jSONObject.getJSONObject("client").getJSONObject("server").remove("dl_debug_finish");
            }

            jSONObject.getJSONObject("client").put("settings", new JSONObject());
            jSONObject.getJSONObject("client").getJSONObject("settings").put("nick_name", settings_prefs.getString("nick_name", "samp_player"));
            /* samp_version: dari auto-detect (protocol_dl). Native membaca int:
             * 0 = 0.3.7, 2 = 0.3.DL -> Client.cpp memilih string 0.3.7 / 0.3.DL-R1. */
            int sampVersionIdx = dlRequested ? ClientVersion.DL : ClientVersion.R5;
            jSONObject.getJSONObject("client").getJSONObject("settings").put("samp_version", sampVersionIdx);
            jSONObject.getJSONObject("client").getJSONObject("settings").put("game_version", settings_prefs.getInt("game_version", 0));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("new_interface", settings_prefs.getBoolean("new_interface", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("system_keyboard", settings_prefs.getBoolean("system_keyboard", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("timestamp", settings_prefs.getBoolean("timestamp", false));
        jSONObject.getJSONObject("client").getJSONObject("settings").put("reduce_motion", settings_prefs.getBoolean("reduce_motion", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("fullscreen", settings_prefs.getBoolean("fullscreen", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("fast_connect", settings_prefs.getBoolean("fast_connect", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("voice_chat", settings_prefs.getBoolean("voice_chat", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("display_fps", settings_prefs.getBoolean("display_fps", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("cleo_scripts", settings_prefs.getBoolean("cleo_scripts", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("aml_scripts", settings_prefs.getBoolean("aml_scripts", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("monet_scripts", settings_prefs.getBoolean("monet_scripts", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("modloader", settings_prefs.getBoolean("modloader", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("modify_files", settings_prefs.getBoolean("modify_files", false));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("fps_limit", settings_prefs.getInt("fps_limit", 60));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("chat_strings", settings_prefs.getInt("chat_strings", 5));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("font_size", settings_prefs.getFloat("font_size", 28.0f));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("chat_posx", settings_prefs.getInt("chat_posx", 100));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("chat_posy", settings_prefs.getInt("chat_posy", 10));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("chat_sizex", settings_prefs.getInt("chat_sizex", 400));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("chat_sizey", settings_prefs.getInt("chat_sizey", 150));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("font_size", settings_prefs.getFloat("font_size", 26.0f));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("camera_sens_hip", settings_prefs.getFloat("camera_sens_hip", 1.0f));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("camera_sens_scope", settings_prefs.getFloat("camera_sens_scope", 1.0f));
            jSONObject.getJSONObject("client").getJSONObject("settings").put("gyro_aim", settings_prefs.getBoolean("gyro_aim", false));

            /* Bahasa UI: "auto" di-resolve dari locale device (JVM), "id"/"en" dipakai langsung.
             * Default bila pref belum ada: "auto". Native hanya membaca hasil akhir "id"/"en". */
            String languagePref = settings_prefs.getString("language", "auto");
            String resolvedLanguage = LanguageResolver.resolve(languagePref, java.util.Locale.getDefault());
            jSONObject.getJSONObject("client").getJSONObject("settings").put("language", resolvedLanguage);

            file.createNewFile();

            writeJSONToFile(file, jSONObject);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void restoreSettings(Context ctx) {
        System.out.println("restoreSettings");

        SharedPreferences.Editor edit = ctx.getSharedPreferences("samp_settings", Context.MODE_PRIVATE).edit();
        edit.putString("nick_name", "samp_player");
        edit.putInt("samp_version", 0);
        edit.putInt("game_version", 0);
        edit.putBoolean("new_interface", false);
        edit.putBoolean("system_keyboard", false);
        edit.putBoolean("timestamp", false);
        edit.putBoolean("gyro_aim", false);
        edit.putBoolean("fullscreen", false);
        edit.putBoolean("fast_connect", false);
        edit.putBoolean("voice_chat", false);
        edit.putBoolean("display_fps", false);
        edit.putBoolean("cleo_scripts", false);
        edit.putBoolean("aml_scripts", false);
        edit.putBoolean("monet_scripts", false);
        edit.putBoolean("modloader", false);
        edit.putBoolean("modify_files", false);
        edit.putBoolean("crash_report", false);
        edit.putBoolean("discord_rpc", false);
        edit.putInt("fps_limit", 60);
        edit.putInt("chat_strings", 5);
        edit.putFloat("font_size", 28.0f);
        edit.putInt("chat_posx", 100);
        edit.putInt("chat_posy", 10);
        edit.putInt("chat_sizex", 400);
        edit.putInt("chat_sizey", 150);
        edit.putFloat("font_size", 26.0f);
        edit.putFloat("camera_sens_hip", 1.0f);
        edit.putFloat("camera_sens_scope", 1.0f);
        edit.putString("language", "auto");
        edit.apply();

        saveSettings(ctx);
    }

    public static boolean addServerToFavorites(Context ctx, String address) {
        try {
            File serversFile = new File(ctx.getExternalFilesDir(null), "servers.json");

            if (!serversFile.exists()) {
                // initialize servers.json with an empty array
                JSONObject initialJson = new JSONObject();
                initialJson.put("servers", new JSONArray());
                writeJSONToFile(serversFile, initialJson);
            } else {
                if (serversFile.length() == 0) {
                    serversFile.delete();
                }
            }

            String jsonString = readJSONFromFile(serversFile);
            JSONObject json = new JSONObject(jsonString);
            JSONArray serversArray = json.getJSONArray("servers");

            // check if the server already exists in favorites
            for (int i = 0; i < serversArray.length(); i++) {
                JSONObject serverJson = serversArray.getJSONObject(i);
                String host = serverJson.getString("host");
                String port = serverJson.getString("port");

                if (address.equals(host + ":" + port)) {
                    return false; // Server already exists in favorites
                }
            }

            // add the new server to the JSON array
            String host = address.split(":")[0];
            String port = address.split(":")[1];

            JSONObject newServerJson = new JSONObject();
            newServerJson.put("host", host);
            newServerJson.put("port", port);
            serversArray.put(newServerJson);

            // update the JSON object and write it back to the file
            writeJSONToFile(serversFile, json);

            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public static void deleteServerFromFavorites(Context ctx, String address) throws Exception {
        File serversFile = new File(ctx.getExternalFilesDir(null), "servers.json");

        String jsonString = readJSONFromFile(serversFile);
        JSONObject json = new JSONObject(jsonString);
        JSONArray serversArray = json.getJSONArray("servers");

        JSONArray newServersArray = new JSONArray();
        String[] parts = address.split(":");
        String host = parts[0];
        String port = parts[1];

        for (int i = 0; i < serversArray.length(); i++) {
            JSONObject serverJson = serversArray.getJSONObject(i);
            String serverHost = serverJson.getString("host");
            String serverPort = serverJson.getString("port");

            if (!host.equals(serverHost) || !port.equals(serverPort)) {
                newServersArray.put(serverJson);
            }
        }

        json.put("servers", newServersArray);
        writeJSONToFile(serversFile, json);
    }

    public static boolean isHostIP(String host) {
        try {
            InetAddress ip = InetAddress.getByName(host);
            System.out.println("Host is IP: " + ip.getHostAddress());
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    public static String getHostIP(String host) {
        try {
            InetAddress ip = InetAddress.getByName(host);
            return ip.getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    public static boolean isServerBanned(String host, String port) {
        String address;
        if (isHostIP(host)) {
            address = getHostIP(host) + ":" + port;
        } else {
            address = host + ":" + port;
        }

        try {
            String jsonString = getStringOutputByURL(bannedServersFileStr);
            JSONObject json = new JSONObject(jsonString);
            JSONArray serversArray = json.getJSONArray("banned_servers");

            for (int i = 0; i < serversArray.length(); i++) {
                JSONObject serverJson = serversArray.getJSONObject(i);
                String bannedAddress = serverJson.getString("host") + ":" + serverJson.getString("port");
                if (address.equals(bannedAddress)) {
                    System.out.println("Server is banned: " + address);
                    return true;
                }
                if (address.split(":")[0].equals(bannedAddress.split(":")[0])) { // check for host only too
                    System.out.println("Server is banned: " + address);
                    return true;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        return false;
    }

    public static String readJSONFromFile(File file) throws IOException {
        BufferedReader br = new BufferedReader(new FileReader(file));
        StringBuilder sb = new StringBuilder();
        String line;

        while ((line = br.readLine()) != null) {
            sb.append(line);
        }

        br.close();
        return sb.toString();
    }

    public static void writeJSONToFile(File file, JSONObject json) throws IOException, JSONException {
        BufferedWriter bw = new BufferedWriter(new FileWriter(file));
        bw.write(json.toString(4));
        bw.write(System.lineSeparator());
        bw.close();
    }

    public static String getStringOutputByURL(final String url) throws IOException {
        Request request = new Request.Builder()
                .url(url)
                .build();

        try (Response response = getHttpClient().newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Unexpected response code: " + response.code());
            }

            okhttp3.ResponseBody body = response.body();
            if (body == null) {
                throw new IOException("Empty response body for: " + url);
            }
            return body.string();
        }
    }

    public static String convertBytesToString(long bytes) {
        if (-1000 < bytes && bytes < 1000) {
            return bytes + " B";
        }
        CharacterIterator ci = new StringCharacterIterator("kMGTPE");
        while (bytes <= -999_950 || bytes >= 999_950) {
            bytes /= 1000;
            ci.next();
        }
        return String.format("%.1f %cB", bytes / 1000.0, ci.current());
    }
}
