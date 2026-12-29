package ro.exerenrzsampmobile.launcher.ui.fragment;
/* @exrn:id-exeren-core */

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.joom.paranoid.Obfuscate;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import ro.exerenrzsampmobile.launcher.BuildConfig;
import ro.exerenrzsampmobile.launcher.R;
import ro.exerenrzsampmobile.launcher.SplashActivity;
import ro.exerenrzsampmobile.launcher.discord.DiscordLinkClient;
import ro.exerenrzsampmobile.launcher.discord.DiscordRpcConfig;
import ro.exerenrzsampmobile.launcher.discord.DiscordRpcController;
import ro.exerenrzsampmobile.launcher.discord.DiscordSdkBridge;
import ro.exerenrzsampmobile.launcher.utils.Utils;

@Obfuscate
public class SettingsPageFragment extends Fragment {
    private MaterialAutoCompleteTextView game_version, language_select, protocol_select;
    private Switch voice, timestamp, fullscreen, displayfps, systemkeyboard, cleo, aml, monet, modloader, modify_files;
    private Switch reduce_motion, crash_report, gyro_aim, discord_rpc;
    private MaterialButton data_full, data_lite, restore_button, discord_config_button;
    private MaterialButton chat_minus, chat_strings, chat_plus;
    private TextInputEditText chatposx, chatposy, chatsizex, chatsizey, fontsize;
    private TextInputEditText sens_hip, sens_scope;
    private SharedPreferences settings_prefs;

    private LinearLayout mods_layout;
    private RelativeLayout game_version_layout;


    public SettingsPageFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_settings_page, container, false);
        settings_prefs = requireActivity().getSharedPreferences("samp_settings", Context.MODE_PRIVATE);

        initViews(view);
        setupListeners();
        View deleteData = view.findViewById(R.id.delete_data_button);
        if (deleteData != null) {
            deleteData.setOnClickListener(v -> confirmDeleteMyData());
        }
        setWidgetsForSettings();

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        view.findViewById(R.id.gameIcon).setOnClickListener(v ->
                showOptionInfo("Game Version", "Choose whether to use the old version of the Game or thew Newest, old version supports x32 bit devices Only, and the newest supports x32 and x64 bit devices."));

        view.findViewById(R.id.systemkeyboardIcon).setOnClickListener(v ->
                showOptionInfo("System Keyboard", "Enable or disable the system keyboard for input."));

        view.findViewById(R.id.displayfpsIcon).setOnClickListener(v ->
                showOptionInfo("Display FPS", "Display in-game FPS and Memory information."));

        view.findViewById(R.id.fullscreenmodeIcon).setOnClickListener(v ->
                showOptionInfo("Fullscreen Mode", "Force the app to be in full screen."));

        view.findViewById(R.id.voicechatIcon).setOnClickListener(v ->
                showOptionInfo("Voice Chat", "Toggle voice chat support for in-game communication."));

        view.findViewById(R.id.chattimestampIcon).setOnClickListener(v ->
                showOptionInfo("Chat Timestamp", "Enable timestamps for chat messages."));

        view.findViewById(R.id.modifygamefilesIcon).setOnClickListener(v ->
                showOptionInfo("Modify Game Files", "Allow modifications to game files, make sure to backup the official data somewhere if you faced any issues."));

        view.findViewById(R.id.cleoIcon).setOnClickListener(v ->
                showOptionInfo("CLEO Scripts", "Enable CLEO scripts, allows you to inject CLEO scripts in-game."));

        view.findViewById(R.id.amlIcon).setOnClickListener(v ->
                showOptionInfo("AML Scripts", "Enable AML scripts, allows you to inject AML scripts in-game."));

        view.findViewById(R.id.monetloaderIcon).setOnClickListener(v ->
                showOptionInfo("Monetloader Scripts", "Enable Monetloader scripts, allows you to inject LUA scripts in-game."));

        view.findViewById(R.id.modloaderIcon).setOnClickListener(v ->
                showOptionInfo("Mod Loader", "Enable Modloader, allows you to load custom game textures without modifying the official data files."));

        view.findViewById(R.id.gamefilestypeIcon).setOnClickListener(v ->
                showOptionInfo("Game Files Type", "Choose between full or lite game files."));

        view.findViewById(R.id.fontsizeIcon).setOnClickListener(v ->
                showOptionInfo("Font Size", "Adjust the in-game font size for better readability."));

        view.findViewById(R.id.chatstringsIcon).setOnClickListener(v ->
                showOptionInfo("Chat Strings", "Set the number of chat lines displayed."));

        view.findViewById(R.id.chatposIcon).setOnClickListener(v ->
                showOptionInfo("Chat Position", "Modify the position of the chat window."));

        view.findViewById(R.id.chatsizeIcon).setOnClickListener(v ->
                showOptionInfo("Chat Size", "Change the size of the chat window."));

        view.findViewById(R.id.resetIcon).setOnClickListener(v ->
                showOptionInfo("Reset Settings", "Restore all settings to default values."));
    }


    private void initViews(View view) {
        game_version = view.findViewById(R.id.game_version);
        language_select = view.findViewById(R.id.language_select);
        protocol_select = view.findViewById(R.id.protocol_select);
        game_version_layout = view.findViewById(R.id.game_version_layout);
        voice = view.findViewById(R.id.voice_switch);
        timestamp = view.findViewById(R.id.timestamp_switch);
        fullscreen = view.findViewById(R.id.fullscreen_switch);
        displayfps = view.findViewById(R.id.displayfps_switch);
        setupGraphicsPreset(view);
        systemkeyboard = view.findViewById(R.id.systemkeyboard_switch);
        reduce_motion = view.findViewById(R.id.reduce_motion_switch);
        crash_report = view.findViewById(R.id.crash_report_switch);
        gyro_aim = view.findViewById(R.id.gyro_aim_switch);
        discord_rpc = view.findViewById(R.id.discord_rpc_switch);
        discord_config_button = view.findViewById(R.id.discord_rpc_config_button);
        mods_layout = view.findViewById(R.id.mods_layout);
        cleo = view.findViewById(R.id.cleo_switch);
        aml = view.findViewById(R.id.aml_switch);
        monet = view.findViewById(R.id.monet_switch);
        modloader = view.findViewById(R.id.modloader_switch);
        modify_files = view.findViewById(R.id.modify_switch);
        data_full = view.findViewById(R.id.data_full);
        data_lite = view.findViewById(R.id.data_lite);
        View dataReimport = view.findViewById(R.id.data_reimport);
        if (dataReimport != null) {
            dataReimport.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), ro.exerenrzsampmobile.launcher.UpdateActivity.class);
                intent.putExtra("mode", ro.exerenrzsampmobile.launcher.UpdateActivity.UpdateMode.DataImport.name());
                startActivity(intent);
            });
        }
        restore_button = view.findViewById(R.id.restore_button);
        chat_minus = view.findViewById(R.id.chat_minus);
        chat_strings = view.findViewById(R.id.chat_strings);
        chat_plus = view.findViewById(R.id.chat_plus);
        chatposx = view.findViewById(R.id.chatposx);
        chatposy = view.findViewById(R.id.chatposy);
        chatsizex = view.findViewById(R.id.chatsizex);
        chatsizey = view.findViewById(R.id.chatsizey);

        fontsize = view.findViewById(R.id.fontsize);
        sens_hip = view.findViewById(R.id.sens_hip);
        sens_scope = view.findViewById(R.id.sens_scope);
    }

    private void setupListeners() {
        /* Versi protokol kini auto-detect; simpan default 0 (0.3.7) untuk compat lama. */
        savePreference("samp_version", 0);

        /* Pilihan bahasa UI: Otomatis (ikut locale device) / Indonesia / English. */
        String[] languageKeys = {"auto", "id", "en"};
        String[] languageLabels = {"Otomatis", "Indonesia", "English"};
        ArrayAdapter<String> selectLanguageAdapter = new ArrayAdapter<>(requireContext(), R.layout.layout_setting_version, languageLabels);
        language_select.setAdapter(selectLanguageAdapter);
        String currentLanguage = settings_prefs.getString("language", "auto");
        int languageIdx = java.util.Arrays.asList(languageKeys).indexOf(currentLanguage);
        if (languageIdx < 0) languageIdx = 0;
        language_select.setText(languageLabels[languageIdx], false);
        language_select.setOnItemClickListener((adapterView, v, i, l) -> savePreference("language", languageKeys[i]));

        /* Override protokol global: Auto (ikut deteksi server) / 0.3.DL-R1 / 0.3.7. */
        String[] protocolKeys = {
                ro.exerenrzsampmobile.launcher.utils.ServerProtocolResolver.OVERRIDE_AUTO,
                ro.exerenrzsampmobile.launcher.utils.ServerProtocolResolver.OVERRIDE_DL,
                ro.exerenrzsampmobile.launcher.utils.ServerProtocolResolver.OVERRIDE_037};
        String[] protocolLabels = {"Auto", "0.3.DL-R1", "0.3.7"};
        ArrayAdapter<String> selectProtocolAdapter = new ArrayAdapter<>(requireContext(), R.layout.layout_setting_version, protocolLabels);
        protocol_select.setAdapter(selectProtocolAdapter);
        String currentProtocol = settings_prefs.getString("protocol_override",
                ro.exerenrzsampmobile.launcher.utils.ServerProtocolResolver.OVERRIDE_AUTO);
        int protocolIdx = java.util.Arrays.asList(protocolKeys).indexOf(currentProtocol);
        if (protocolIdx < 0) protocolIdx = 0;
        protocol_select.setText(protocolLabels[protocolIdx], false);
        protocol_select.setOnItemClickListener((adapterView, v, i, l) -> savePreference("protocol_override", protocolKeys[i]));

        /*String[] gameItems = {"New", "Old"};
        ArrayAdapter<String> selectGameAdapter = new ArrayAdapter<>(requireContext(), R.layout.layout_setting_version, gameItems);
        game_version.setAdapter(selectGameAdapter);
        game_version.setText(gameItems[settings_prefs.getInt("game_version", 0)], false);
        game_version.setOnItemClickListener((adapterView, v, i, l) -> {
            savePreference("game_version", i);
            setWidgetsForSettings();
        });*/
        savePreference("game_version", 0);
        game_version_layout.setVisibility(View.GONE);

        setupSwitchListeners();
        setupDataButtons();
        setupRestoreButton();
        setupChatButtons();
        setupTextWatchers();
    }

    private void setupGraphicsPreset(View view) {
        Spinner sp = view.findViewById(R.id.sp_graphics_preset);
        if (sp == null) return;
        SharedPreferences prefs = requireContext().getSharedPreferences("samp_settings", Context.MODE_PRIVATE);
        int current = ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.fromSettings(
                prefs.getInt("fps_limit", 60), prefs.getBoolean("display_fps", false));
        String[] items = {
                ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.label(ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.HEMAT),
                ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.label(ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.SEIMBANG),
                ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.label(ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.KUALITAS)
        };
        ArrayAdapter<String> ad = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, items);
        sp.setAdapter(ad);
        sp.setSelection(current, false);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                applyGraphicsPreset(pos);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void applyGraphicsPreset(int preset) {
        SharedPreferences prefs = requireContext().getSharedPreferences("samp_settings", Context.MODE_PRIVATE);
        prefs.edit()
                .putInt("fps_limit", ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.fpsLimitFor(preset))
                .putBoolean("display_fps", ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.displayFpsFor(preset))
                .apply();
        if (displayfps != null) displayfps.setChecked(ro.exerenrzsampmobile.launcher.utils.GraphicsPreset.displayFpsFor(preset));
    }

    private void setupSwitchListeners() {
        Map<CompoundButton, String> switchMap = new HashMap<>();
        switchMap.put(systemkeyboard, "system_keyboard");
        switchMap.put(reduce_motion, "reduce_motion");
        switchMap.put(crash_report, "crash_report");
        switchMap.put(gyro_aim, "gyro_aim");
        switchMap.put(timestamp, "timestamp");
        switchMap.put(fullscreen, "fullscreen");
        switchMap.put(displayfps, "display_fps");
        switchMap.put(voice, "voice_chat");
        switchMap.put(cleo, "cleo_scripts");
        switchMap.put(aml, "aml_scripts");
        switchMap.put(monet, "monet_scripts");
        switchMap.put(modloader, "modloader");

        for (Map.Entry<CompoundButton, String> entry : switchMap.entrySet()) {
            setupSwitch(entry.getKey(), entry.getValue());
        }

        setupSwitchWithWarning(modify_files);
        setupSwitchWithConsent(discord_rpc, "discord_rpc", "Discord Rich Presence",
                "Aktifkan hanya bila Anda setuju nama server dan status bermain ditampilkan di profil Discord Anda. Tidak ada data lain yang dikirim. Nonaktif secara default.");
        if (discord_config_button != null) {
            discord_config_button.setOnClickListener(v -> showDiscordConfigDialog());
        }
    }

    private void setupSwitchWithConsent(CompoundButton switchButton, String key, String title, String message) {
        switchButton.setOnCheckedChangeListener(null);
        switchButton.setChecked(settings_prefs.getBoolean(key, false));
        switchButton.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked && buttonView.isPressed()) {
                new AlertDialog.Builder(requireContext())
                        .setTitle(title)
                        .setMessage(message)
                        .setPositiveButton("Setuju", (dialog, which) -> savePreference(key, true))
                        .setNegativeButton("Batal", (dialog, which) -> {
                            buttonView.setChecked(false);
                            savePreference(key, false);
                            dialog.dismiss();
                        })
                        .setOnCancelListener(dialog -> {
                            buttonView.setChecked(false);
                            savePreference(key, false);
                        })
                        .show();
            } else {
                savePreference(key, isChecked);
            }
        });
    }

    private void setupSwitch(CompoundButton switchButton, String key) {
        switchButton.setOnCheckedChangeListener(null);
        switchButton.setChecked(settings_prefs.getBoolean(key, false));
        switchButton.setOnCheckedChangeListener((buttonView, isChecked) -> savePreference(key, isChecked));
    }

    private void setupSwitchWithWarning(CompoundButton switchButton) {
        switchButton.setOnCheckedChangeListener(null);
        switchButton.setChecked(settings_prefs.getBoolean("modify_files", false));

        switchButton.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked && buttonView.isPressed()) {
                showAlertDialog("If you enable this feature, the launcher will not ask you to update game files anymore. If you face crashes, disable this option and update game files!",
                        (dialog, which) -> dialog.dismiss(), (dialog, which) -> {
                            switchButton.setChecked(false);
                            dialog.dismiss();
                        });
            }
            savePreference("modify_files", isChecked);
        });
    }

    private void setupDataButtons() {
        if (data_full != null) {
            data_full.setOnClickListener(v -> handleDataChange("full", data_full));
        }
        if (data_lite != null) {
            data_lite.setVisibility(View.VISIBLE);
            data_lite.setOnClickListener(v -> handleDataChange("lite", data_lite));
        }
    }

    private void setupRestoreButton() {
        restore_button.setOnClickListener(v -> showAlertDialog("Are you sure you want to restore default settings?", (dialog, which) -> {
            Utils.restoreSettings(requireContext());
            setWidgetsForSettings();
            dialog.dismiss();
        }, (dialog, which) -> dialog.dismiss()));
    }

    private void handleDataChange(String type, MaterialButton button) {
        showAlertDialog("Apakah Anda ingin mengunduh data game (" + type.toUpperCase() + ") dari Server?", (dialog, which) -> {
                    savePreference("files_type", type);
                    Intent intent = new Intent(getContext(), ro.exerenrzsampmobile.launcher.UpdateActivity.class);
                    intent.putExtra("mode", ro.exerenrzsampmobile.launcher.UpdateActivity.UpdateMode.GameUpdate.name());
                    intent.putExtra("files_type", type);
                    startActivity(intent);
                    requireActivity().finish();
                },
                (dialog, which) -> {
                    button.setChecked(false);
                    dialog.dismiss();
                });
    }

    private void setupChatButtons() {
        chat_minus.setOnClickListener(v -> {
            adjustChatStrings(-1);
            chat_minus.setChecked(false);
        });
        chat_plus.setOnClickListener(v -> {
            adjustChatStrings(1);
            chat_plus.setChecked(false);
        });
    }

    private void adjustChatStrings(int delta) {
        int currentValue = settings_prefs.getInt("chat_strings", 5);
        int newValue = currentValue + delta;

        if (newValue < 5 || newValue > 20) return;

        chat_strings.setText(String.valueOf(newValue));
        savePreference("chat_strings", newValue);
    }

    private void setupTextWatchers() {
        setupTextWatcher(chatposx, "chat_posx", text -> text.isEmpty() ? 100 : Integer.parseInt(text));
        setupTextWatcher(chatposy, "chat_posy", text -> text.isEmpty() ? 10 : Integer.parseInt(text));
        setupTextWatcher(chatsizex, "chat_sizex", text -> text.isEmpty() ? 400 : Integer.parseInt(text));
        setupTextWatcher(chatsizey, "chat_sizey", text -> text.isEmpty() ? 150 : Integer.parseInt(text));
        setupTextWatcher(fontsize, "font_size", text -> text.isEmpty() ? 0.0f : Float.parseFloat(text));
        setupTextWatcher(sens_hip, "camera_sens_hip", text -> {
            try {
                float value = text.isEmpty() ? 1.0f : Float.parseFloat(text);
                return Math.max(0.1f, Math.min(3.0f, value));
            } catch (NumberFormatException e) {
                return 1.0f;
            }
        });
        setupTextWatcher(sens_scope, "camera_sens_scope", text -> {
            try {
                float value = text.isEmpty() ? 1.0f : Float.parseFloat(text);
                return Math.max(0.1f, Math.min(3.0f, value));
            } catch (NumberFormatException e) {
                return 1.0f;
            }
        });
    }

    private <T> void setupTextWatcher(TextInputEditText editText, String key, Function<String, T> parser) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s.toString();
                T value = parser.apply(text);
                if (value instanceof Integer) savePreference(key, value);
                if (value instanceof Float) savePreference(key, value);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void setWidgetsForSettings() {
        Map<CompoundButton, String> switchMap = new HashMap<>();
        switchMap.put(systemkeyboard, "system_keyboard");
        switchMap.put(timestamp, "timestamp");
        switchMap.put(gyro_aim, "gyro_aim");
        switchMap.put(fullscreen, "fullscreen");
        switchMap.put(displayfps, "display_fps");
        switchMap.put(voice, "voice_chat");
        switchMap.put(cleo, "cleo_scripts");
        switchMap.put(aml, "aml_scripts");
        switchMap.put(monet, "monet_scripts");
        switchMap.put(modloader, "modloader");
        switchMap.put(modify_files, "modify_files");
        switchMap.put(discord_rpc, "discord_rpc");

        if (settings_prefs.getInt("game_version", 0) == 0) {
            mods_layout.setVisibility(View.GONE);
        } else {
            mods_layout.setVisibility(View.VISIBLE);
        }

        for (Map.Entry<CompoundButton, String> entry : switchMap.entrySet()) {
            entry.getKey().setChecked(settings_prefs.getBoolean(entry.getValue(), false));
        }

        String currentFilesType = settings_prefs.getString("files_type", "full");
        if (data_lite != null) {
            data_lite.setVisibility(View.VISIBLE);
            data_lite.setChecked("lite".equalsIgnoreCase(currentFilesType));
        }
        if (data_full != null) {
            data_full.setChecked("full".equalsIgnoreCase(currentFilesType));
        }

        chat_strings.setText(String.valueOf(settings_prefs.getInt("chat_strings", 5)));
        chatposx.setText(String.valueOf(settings_prefs.getInt("chat_posx", 100)));
        chatposy.setText(String.valueOf(settings_prefs.getInt("chat_posy", 10)));
        chatsizex.setText(String.valueOf(settings_prefs.getInt("chat_sizex", 400)));
        chatsizey.setText(String.valueOf(settings_prefs.getInt("chat_sizey", 150)));

        fontsize.setText(String.valueOf(settings_prefs.getFloat("font_size", 26.0f)));
        float hipSens = settings_prefs.getFloat("camera_sens_hip", 1.0f);
        float scopeSens = settings_prefs.getFloat("camera_sens_scope", 1.0f);
        sens_hip.setText(String.valueOf(hipSens));
        sens_scope.setText(String.valueOf(scopeSens));
    }

    private void savePreference(String key, Object value) {
        SharedPreferences.Editor editor = settings_prefs.edit();

        if (value instanceof Integer) editor.putInt(key, (Integer) value);
        else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        else if (value instanceof Float) editor.putFloat(key, (Float) value);
        else if (value instanceof String) editor.putString(key, (String) value);

        editor.apply();
        Utils.saveSettings(getContext());
        if (key != null && key.startsWith("discord_")) {
            try {
                DiscordRpcController.get(requireContext()).onSettingsChanged(requireContext());
            } catch (Throwable ignored) {
            }
        }
    }

    private void showDiscordConfigDialog() {
        Context ctx = requireContext();
        SharedPreferences prefs = ctx.getSharedPreferences("samp_settings", Context.MODE_PRIVATE);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView appIdLabel = new TextView(ctx);
        appIdLabel.setText("Application ID (17-20 digit, kosong = default build)");
        root.addView(appIdLabel);
        EditText appIdInput = new EditText(ctx);
        appIdInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        String savedAppId = prefs.getString(DiscordRpcConfig.KEY_APP_ID, "");
        appIdInput.setText(savedAppId == null ? "" : savedAppId);
        appIdInput.setHint(BuildConfig.DISCORD_APP_ID.isEmpty() ? "Masukkan Application ID" : BuildConfig.DISCORD_APP_ID);
        root.addView(appIdInput);

        CheckBox buttons = new CheckBox(ctx);
        buttons.setText("Tampilkan tombol Discord & GitHub");
        buttons.setChecked(prefs.getBoolean(DiscordRpcConfig.KEY_SHOW_BUTTONS, true));
        root.addView(buttons);
        CheckBox party = new CheckBox(ctx);
        party.setText("Tampilkan jumlah pemain (party)");
        party.setChecked(prefs.getBoolean(DiscordRpcConfig.KEY_SHOW_PARTY, true));
        root.addView(party);

        TextView status = new TextView(ctx);
        StringBuilder info = new StringBuilder();
        info.append(DiscordSdkBridge.available()
                ? "Discord Social SDK: aktif (" + DiscordSdkBridge.sdkVersion() + ")"
                : "Discord Social SDK: belum terpasang / belum siap");
        String linked = DiscordRpcConfig.linkedUsername(prefs);
        info.append("\nAkun tertaut: ").append(linked.isEmpty() ? "belum" : linked);
        status.setText(info.toString());
        root.addView(status);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle("Pengaturan Discord RPC")
                .setView(root)
                .setPositiveButton("Simpan", null)
                .setNeutralButton(linked.isEmpty() ? "Hubungkan Discord" : "Putuskan Tautan", null)
                .setNegativeButton("Tutup", null)
                .create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String raw = appIdInput.getText().toString().trim();
                if (!raw.isEmpty() && !DiscordRpcConfig.isValidApplicationId(raw)) {
                    Toast.makeText(ctx, "Application ID harus 17-20 digit angka", Toast.LENGTH_LONG).show();
                    return;
                }
                SharedPreferences.Editor editor = settings_prefs.edit();
                if (raw.isEmpty()) {
                    editor.remove(DiscordRpcConfig.KEY_APP_ID);
                } else {
                    editor.putString(DiscordRpcConfig.KEY_APP_ID, raw);
                }
                editor.putBoolean(DiscordRpcConfig.KEY_SHOW_BUTTONS, buttons.isChecked());
                editor.putBoolean(DiscordRpcConfig.KEY_SHOW_PARTY, party.isChecked());
                editor.apply();
                Utils.saveSettings(ctx);
                DiscordRpcController.get(ctx).onSettingsChanged(ctx);
                dialog.dismiss();
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                if (DiscordRpcConfig.isLinked(prefs)) {
                    unlinkDiscordAccount(dialog, status, ctx);
                } else {
                    startDiscordLink(dialog, status, ctx);
                }
            });
        });
        dialog.show();
    }

    private void ui(Runnable action) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(action);
        }
    }

    private void startDiscordLink(AlertDialog configDialog, TextView status, Context ctx) {
        if (BuildConfig.DISCORD_LINK_KEY.isEmpty()) {
            status.setText("Link API belum dikonfigurasi (DISCORD_LINK_KEY)");
            return;
        }
        status.setText("Meminta kode tautan...");
        final String base = BuildConfig.DISCORD_LINK_BASE_URL;
        final String key = BuildConfig.DISCORD_LINK_KEY;
        new Thread(() -> {
            try {
                final DiscordLinkClient.StartResult start = DiscordLinkClient.start(base, key);
                ui(() -> {
                    if (!isAdded()) return;
                    status.setText("Kode: " + start.code + " (berlaku " + start.expiresInSeconds + " detik)");
                    new AlertDialog.Builder(ctx)
                            .setTitle("Tautkan Akun Discord")
                            .setMessage("Buka Discord lalu jalankan perintah:\n\n" + start.command
                                    + "\n\nAtau buka tautan: https://discord.com/channels/@me (kirim perintah di channel bot).")
                            .setPositiveButton("Salin Perintah", (d, w) -> {
                                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                        ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cm != null) {
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("discord-link", start.command));
                                }
                                Toast.makeText(ctx, "Perintah disalin", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Batal", null)
                            .show();
                    pollDiscordLink(base, key, start, status, ctx);
                });
            } catch (Exception e) {
                ui(() -> status.setText("Gagal meminta kode: " + e.getMessage()));
            }
        }, "exsamp-discord-link").start();
    }

    private void pollDiscordLink(String base, String key, DiscordLinkClient.StartResult start,
                                 TextView status, Context ctx) {
        new Thread(() -> {
            long deadline = System.currentTimeMillis() + start.expiresInSeconds * 1000L;
            while (System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(2000L);
                    DiscordLinkClient.StatusResult result = DiscordLinkClient.status(base, key, start.pollToken);
                    if ("linked".equalsIgnoreCase(result.status)) {
                        DiscordRpcConfig.saveLink(settings_prefs, result.userId, result.username, result.sessionToken);
                        ui(() -> {
                            status.setText("Akun tertaut: " + result.username);
                            Toast.makeText(ctx, "Akun Discord tertaut: " + result.username, Toast.LENGTH_LONG).show();
                        });
                        return;
                    }
                    if ("expired".equalsIgnoreCase(result.status)) {
                        ui(() -> status.setText("Kode tautan kedaluwarsa"));
                        return;
                    }
                } catch (InterruptedException e) {
                    return;
                } catch (Exception e) {
                    ui(() -> status.setText("Status tautan: " + e.getMessage()));
                }
            }
            ui(() -> status.setText("Waktu tautan habis"));
        }, "exsamp-discord-link-poll").start();
    }

    private void unlinkDiscordAccount(AlertDialog configDialog, TextView status, Context ctx) {
        final String base = BuildConfig.DISCORD_LINK_BASE_URL;
        final String key = BuildConfig.DISCORD_LINK_KEY;
        final String token = DiscordRpcConfig.linkedToken(settings_prefs);
        new Thread(() -> {
            try {
                if (!key.isEmpty() && !base.isEmpty() && !token.isEmpty()) {
                    DiscordLinkClient.unlink(base, key, token);
                }
            } catch (Exception ignored) {
            }
            DiscordRpcConfig.clearLink(settings_prefs);
            ui(() -> {
                status.setText("Akun tertaut: belum");
                if (configDialog.isShowing()) {
                    configDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText("Hubungkan Discord");
                }
                Toast.makeText(ctx, "Tautan akun Discord diputuskan", Toast.LENGTH_SHORT).show();
            });
        }, "exsamp-discord-unlink").start();
    }

    private void showAlertDialog(String message, DialogInterface.OnClickListener positiveListener, DialogInterface.OnClickListener negativeListener) {
        new AlertDialog.Builder(requireActivity())
                .setTitle("Warning:")
                .setMessage(message)
                .setPositiveButton("OK", positiveListener)
                .setNegativeButton("Cancel", negativeListener)
                .show();
    }

    private void confirmDeleteMyData() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Hapus data saya")
                .setMessage("Menghapus log, cache unduhan/CEF, daftar server, dan pengaturan. Data game tidak dihapus. Lanjutkan?")
                .setPositiveButton("Hapus", (dialog, which) -> {
                    ro.exerenrzsampmobile.launcher.utils.DeleteMyData.Result r =
                            ro.exerenrzsampmobile.launcher.utils.DeleteMyData.deleteAll(requireContext());
                    android.widget.Toast.makeText(requireContext(),
                            "Dihapus: " + r.filesDeleted + " file, " + r.prefsCleared + " preferensi",
                            android.widget.Toast.LENGTH_LONG).show();
                    setWidgetsForSettings();
                })
                .setNegativeButton("Batal", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void showOptionInfo(String title, String message) {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setTitle(title);
        builder.setMessage(message);
        builder.setPositiveButton("OK", (dialog, which) -> dialog.dismiss());
        builder.show();
    }
}