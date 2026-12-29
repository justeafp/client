package ro.exerenrzsampmobile.launcher.ui.fragment;
/* @exrn:id-exeren-core */

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.joom.paranoid.Obfuscate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import ro.exerenrzsampmobile.launcher.R;
import ro.exerenrzsampmobile.launcher.ui.adapter.ServerListAdapter;
import ro.exerenrzsampmobile.launcher.ui.view.PingGraphView;
import ro.exerenrzsampmobile.launcher.utils.SampQuery;
import ro.exerenrzsampmobile.launcher.utils.ServerManager;
import ro.exerenrzsampmobile.launcher.utils.ServerProtocolResolver;
import ro.exerenrzsampmobile.launcher.utils.Utils;

/**
 * Halaman Servers (master-detail, landscape).
 * Kiri: daftar server. Kanan: detail + grafik ping live.
 * Semua angka berasal dari query UDP nyata; tidak ada data palsu.
 */
@Obfuscate
public class ServersPageFragment extends Fragment {

    private static final long POLL_INTERVAL_MS = 1500L;
    private static final long OTHER_POLL_INTERVAL_MS = 5000L;
    private static final long MEASURING_TIMEOUT_MS = 3000L;
    private static final int MAX_PARALLEL_QUERIES = 3;

    private boolean compactMode;
    private View listContainer, detailContainer, detailBackBar;
    private ImageView btnDetailBack;

    private ServerListAdapter listAdapter;
    private final List<ServerManager.ServerEntry> servers = new ArrayList<>();
    private ServerManager.ServerEntry selected;
    /* ID server terpilih; dipulihkan saat rotasi. */
    private String selectedId;

    /* Status kanonik per alamat; adapter dan detail hanya membaca snapshot ini. */
    private final Map<String, ServerListAdapter.ServerStatus> statusByAddress = new HashMap<>();
    private final Map<String, Long> measuringStartedAt = new HashMap<>();
    private final Map<String, Long> lastPollAt = new HashMap<>();
    private final Set<String> inFlight = new HashSet<>();
    private final Map<String, String> versionByAddress = new HashMap<>();
    private final Map<String, String[]> infoByAddress = new HashMap<>();
    private final Map<String, String[][]> playersByAddress = new HashMap<>();
    private final Map<String, java.util.Map<String, String>> rulesByAddress = new HashMap<>();
    private final Semaphore querySlots = new Semaphore(MAX_PARALLEL_QUERIES);
    private boolean fragmentResumed;
    private boolean pendingLaunchAfterPassword;
    private String pendingPassword = "";

    private PingGraphView pingGraph;
    private TextView statPing, statMin, statAvg, statMax, statLoss;
    private TextView detailName, detailAddress, detailPlayers, detailGamemode;
    private TextView detailLanguage, detailVersion, detailPassword, detailPlayerList;
    private TextView serverCount, emptyList;
    private ProgressBar playersProgress;
    private EditText inputNickname, inputPassword;
    private ImageView btnFavorite;
    private TextView tabAll, tabIndonesia, tabFavorite;
    private EditText serverSearch;
    private View serverSearchClear;
    private boolean indonesiaMode;
    private boolean favoriteMode;
    private String searchQuery = "";
    private final java.util.Set<String> indonesiaAddresses = new java.util.HashSet<>();

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable pollRunnable;
    private int nextPollIndex;

    // Statistik ping berjalan
    private final List<Integer> recentPings = new ArrayList<>();
    private int lossCount = 0;
    private int totalCount = 0;
    /* Maksimal 10 nama pemain dari server terpilih (dibuka lewat tombol). */
    private static final int MAX_PLAYER_NAMES = 10;
    private final List<String> playerNames = new ArrayList<>();

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("selected_id", selectedId);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            selectedId = savedInstanceState.getString("selected_id");
        }
        View view = inflater.inflate(R.layout.layout_servers_page, container, false);
        bindViews(view);
        setupCompactMode(view);
        setupList(view);
        setupActions(view);
        return view;
    }

    /* <600dp: satu panel. Detail dibuka lewat tap, kembali lewat tombol/back sistem.
     * State disimpan di savedInstanceState agar pilihan tetap saat rotasi. */
    private void setupCompactMode(View v) {
        listContainer = v.findViewById(R.id.list_container);
        detailContainer = v.findViewById(R.id.detail_container);
        detailBackBar = v.findViewById(R.id.detail_back_bar);
        btnDetailBack = v.findViewById(R.id.btn_detail_back);

        int widthDp = getResources().getConfiguration().screenWidthDp;
        compactMode = widthDp < 600;

        btnDetailBack.setOnClickListener(x -> showListPane());

        // Tombol back sistem: kembali ke daftar dulu bila detail sedang tampil
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        if (compactMode && detailVisible()) {
                            showListPane();
                        } else {
                            /* Teruskan ke handler berikutnya, lalu aktifkan lagi agar
                             * back tetap bekerja setelah kembali dari detail. */
                            setEnabled(false);
                            requireActivity().getOnBackPressedDispatcher().onBackPressed();
                            setEnabled(true);
                        }
                    }
                });

        if (compactMode) {
            // Satu panel: tidak perlu pemisah vertikal
            View divider = v.findViewById(R.id.pane_divider);
            if (divider != null) divider.setVisibility(View.GONE);

            // Pilihan dari savedInstanceState dipulihkan, lalu tentukan panel mana yang tampil
            boolean showDetail = selectedId != null;
            if (showDetail) {
                showDetailPane();
            } else {
                showListPane();
            }
        }
    }

    private boolean detailVisible() {
        return detailContainer != null && detailContainer.getVisibility() == View.VISIBLE;
    }

    private void showListPane() {
        if (detailContainer != null) detailContainer.setVisibility(View.GONE);
        if (listContainer != null) listContainer.setVisibility(View.VISIBLE);
        if (detailBackBar != null) detailBackBar.setVisibility(View.GONE);
        stopPolling(); // polling hanya untuk detail yang terlihat
    }

    private void showDetailPane() {
        if (listContainer != null) listContainer.setVisibility(View.GONE);
        if (detailContainer != null) detailContainer.setVisibility(View.VISIBLE);
        if (detailBackBar != null && compactMode) detailBackBar.setVisibility(View.VISIBLE);
        if (selected != null && isAdded()) startPolling();
    }

    private void bindViews(View v) {
        pingGraph = v.findViewById(R.id.ping_graph);
        statPing = v.findViewById(R.id.stat_ping);
        statMin = v.findViewById(R.id.stat_min);
        statAvg = v.findViewById(R.id.stat_avg);
        statMax = v.findViewById(R.id.stat_max);
        statLoss = v.findViewById(R.id.stat_loss);
        detailName = v.findViewById(R.id.detail_name);
        detailAddress = v.findViewById(R.id.detail_address);
        detailPlayers = v.findViewById(R.id.detail_players);
        detailGamemode = v.findViewById(R.id.detail_gamemode);
        detailLanguage = v.findViewById(R.id.detail_language);
        detailVersion = v.findViewById(R.id.detail_version);
        detailPassword = v.findViewById(R.id.detail_password);
        detailPlayerList = v.findViewById(R.id.detail_playerlist);
        serverCount = v.findViewById(R.id.server_count);
        emptyList = v.findViewById(R.id.empty_list);
        playersProgress = v.findViewById(R.id.players_progress);
        inputNickname = v.findViewById(R.id.input_nickname);
        inputPassword = v.findViewById(R.id.input_password);
        btnFavorite = v.findViewById(R.id.btn_favorite);
        setupIndonesiaTabs(v);
        setupSearch(v);
    }

    private void setupSearch(View v) {
        serverSearch = v.findViewById(R.id.server_search);
        serverSearchClear = v.findViewById(R.id.server_search_clear);
        if (serverSearch != null) {
            serverSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                @Override public void afterTextChanged(Editable s) {
                    searchQuery = s == null ? "" : s.toString().trim().toLowerCase();
                    if (serverSearchClear != null) {
                        serverSearchClear.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                    if (isAdded() && listAdapter != null) loadServers();
                }
            });
        }
        if (serverSearchClear != null) {
            serverSearchClear.setOnClickListener(x -> {
                if (serverSearch != null) serverSearch.setText("");
            });
        }
    }

    private void setupIndonesiaTabs(View v) {
        tabAll = v.findViewById(R.id.tab_all);
        tabIndonesia = v.findViewById(R.id.tab_indonesia);
        indonesiaAddresses.clear();
        try (java.io.InputStream is = requireContext().getAssets().open("servers-id.json")) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            for (ro.exerenrzsampmobile.launcher.utils.IndonesiaServers.Entry e
                    : ro.exerenrzsampmobile.launcher.utils.IndonesiaServers.parse(bos.toString("UTF-8"))) {
                indonesiaAddresses.add(e.address);
            }
        } catch (Exception ignored) {
        }
        if (tabAll != null) tabAll.setOnClickListener(x -> selectTab(false));
        if (tabIndonesia != null) tabIndonesia.setOnClickListener(x -> selectTab(true));
        tabFavorite = v.findViewById(R.id.tab_favorite);
        if (tabFavorite != null) tabFavorite.setOnClickListener(x -> selectFavoriteTab());
        selectTab(false);
    }

    private void selectTab(boolean indonesia) {
        indonesiaMode = indonesia;
        favoriteMode = false;
        applyTableChips();
        if (isAdded() && listAdapter != null) loadServers();
    }

    private void selectFavoriteTab() {
        indonesiaMode = false;
        favoriteMode = true;
        applyTableChips();
        if (isAdded() && listAdapter != null) loadServers();
    }

    private void applyTableChips() {
        TextView[] tabs = {tabAll, tabIndonesia, tabFavorite};
        boolean[] active = {!indonesiaMode && !favoriteMode, indonesiaMode, favoriteMode};
        for (int i = 0; i < tabs.length; i++) {
            TextView tab = tabs[i];
            if (tab == null) continue;
            tab.setBackgroundResource(active[i]
                    ? R.drawable.bg_ui_chip_active : R.drawable.bg_ui_chip_inactive);
            tab.setTextColor(getResources().getColor(active[i]
                    ? R.color.ui_accent : R.color.ui_text_2));
        }
    }

    private void setupList(View v) {
        RecyclerView recycler = v.findViewById(R.id.servers_recycler);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        listAdapter = new ServerListAdapter(this::onServerSelected);
        recycler.setAdapter(listAdapter);

        SwipeRefreshLayout swipe = v.findViewById(R.id.list_container);
        swipe.setOnRefreshListener(() -> {
            loadServers();
            swipe.setRefreshing(false);
        });

        ImageView btnBack = v.findViewById(R.id.btn_back);
        btnBack.setOnClickListener(x -> {
            if (getActivity() != null) getActivity().onBackPressed();
        });

        loadServers();
    }

    private void setupActions(View v) {
        v.findViewById(R.id.btn_play).setOnClickListener(x -> launchGame());
        v.findViewById(R.id.btn_favorite).setOnClickListener(x -> addFavorite());
        v.findViewById(R.id.btn_copy).setOnClickListener(x -> copyAddress());
        v.findViewById(R.id.btn_player_list).setOnClickListener(x -> showPlayerListDialog());
        v.findViewById(R.id.btn_add_server).setOnClickListener(x -> {
            startActivity(new Intent(requireContext(), ro.exerenrzsampmobile.launcher.ServerManagerActivity.class));
            requireActivity().overridePendingTransition(R.anim.fade_in_slide, R.anim.fade_out_slide);
        });

        SharedPreferences prefs = requireContext()
                .getSharedPreferences("samp_settings", Context.MODE_PRIVATE);
        inputNickname.setText(prefs.getString("nick_name", ""));
    }

    /** Muat daftar server dari ServerManager (multi-IP). */
    private void loadServers() {
        if (listAdapter == null) return;
        ServerManager.ensureSeeded(requireContext());
        ensureStatusEntries();
        servers.clear();
        for (ServerManager.ServerEntry e : ServerManager.getSorted(requireContext())) {
            if (indonesiaMode && !indonesiaAddresses.contains(e.address)) continue;
            if (favoriteMode && !e.favorite) continue;
            if (!searchQuery.isEmpty() && !matchesQuery(e)) continue;
            servers.add(e);
        }
        listAdapter.setItems(servers);
        if (serverCount != null) serverCount.setText(servers.size() + " server");
        if (emptyList != null) emptyList.setVisibility(servers.isEmpty() ? View.VISIBLE : View.GONE);

        // Pulihkan pilihan berdasarkan ID (bukan indeks) setelah rotasi
        if (selectedId != null && selected == null) {
            for (ServerManager.ServerEntry e : servers) {
                if (e.id.equals(selectedId)) {
                    selected = e;
                    break;
                }
            }
        }

        if (selected == null && !servers.isEmpty()) {
            onServerSelected(servers.get(0), false);
        } else if (selected != null) {
            listAdapter.setSelectedId(selected.id);
            if (compactMode && detailVisible() && isAdded()) startPolling();
        }
    }

    private boolean matchesQuery(ServerManager.ServerEntry e) {
        if (e.address != null && e.address.toLowerCase().contains(searchQuery)) return true;
        String label = displayName(e);
        return label != null && label.toLowerCase().contains(searchQuery);
    }

    private void ensureStatusEntries() {
        long now = System.currentTimeMillis();
        for (ServerManager.ServerEntry entry : servers) {
            if (!statusByAddress.containsKey(entry.address)) {
                statusByAddress.put(entry.address, new ServerListAdapter.ServerStatus(
                        null, false, null, null, false, now, false));
                measuringStartedAt.put(entry.address, now);
            }
        }
        if (listAdapter != null) listAdapter.setStatuses(statusByAddress);
    }

    private void publishStatus(String address, ServerListAdapter.ServerStatus status) {
        if (!isAdded() || getView() == null) return;
        statusByAddress.put(address, status);
        if (listAdapter != null) {
            listAdapter.setStatuses(statusByAddress);
            listAdapter.notifyAddressChanged(address);
        }
    }

    private ServerListAdapter.ServerStatus statusFor(ServerManager.ServerEntry entry) {
        ServerListAdapter.ServerStatus status = statusByAddress.get(entry.address);
        if (status != null) return status;
        return new ServerListAdapter.ServerStatus(null, false, null, null, false, 0L, false);
    }

    private String displayName(ServerManager.ServerEntry entry) {
        ServerListAdapter.ServerStatus status = statusFor(entry);
        return status.displayName == null || status.displayName.trim().isEmpty()
                ? entry.address : status.displayName;
    }

    private void onServerSelected(ServerManager.ServerEntry entry) {
        onServerSelected(entry, true);
    }

    private void onServerSelected(ServerManager.ServerEntry entry, boolean openDetail) {
        if (selected != null && !selected.address.equals(entry.address)) {
            /* Alamat berbeda = riwayat ping lama tidak valid lagi. */
            recentPings.clear();
            lossCount = 0;
            totalCount = 0;
            playerNames.clear();
            pingGraph.clearSamples();
            updateStats();
        }
        selected = entry;
        selectedId = entry.id;
        listAdapter.setSelectedId(entry.id);

        detailName.setText(displayName(entry));
        detailAddress.setText(entry.address);
        detailVersion.setText(versionByAddress.containsKey(entry.address)
                ? versionByAddress.get(entry.address) : "--");
        refreshDetailFromStatus();

        if (compactMode && openDetail) {
            showDetailPane();
        }
        if (!compactMode || detailVisible()) startPolling();
    }

    private void refreshDetailFromStatus() {
        if (selected == null) return;
        ServerListAdapter.ServerStatus status = statusFor(selected);
        String[] info = infoByAddress.get(selected.address);
        detailAddress.setText(selected.address);
        detailName.setText(status.displayName == null ? selected.address : status.displayName);
        detailPlayers.setText(status.players == null ? "-" : status.players);
        if (info != null) {
            detailGamemode.setText(info.length > 4 ? info[4] : "--");
            detailLanguage.setText(info.length > 5 ? info[5] : "--");
        }
        detailPassword.setText(status.hasResult ? (status.passworded ? "Ya" : "Tidak") : "--");
        inputPassword.setVisibility(status.passworded ? View.VISIBLE : View.GONE);
        detailPlayerList.setText(playersByAddress.containsKey(selected.address)
                ? joinPlayers(selected.address) : "--");
    }

    private String joinPlayers(String address) {
        String[][] players = playersByAddress.get(address);
        playerNames.clear();
        if (players == null || players.length == 0) return "--";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(players.length, MAX_PLAYER_NAMES); i++) {
            if (i > 0) sb.append(", ");
            sb.append(players[i][0]);
            playerNames.add(players[i][0]);
        }
        return sb.toString();
    }

    private void startPolling() {
        if (!isAdded()) return;
        fragmentResumed = true;
        if (pollRunnable != null) mainHandler.removeCallbacks(pollRunnable);
        pollRunnable = new Runnable() {
            @Override public void run() {
                if (!fragmentResumed || !isAdded() || getView() == null) return;
                scheduleVisibleQueries();
                mainHandler.postDelayed(this, 250L);
            }
        };
        mainHandler.post(pollRunnable);
    }

    private void stopPolling() {
        fragmentResumed = false;
        if (pollRunnable != null) {
            mainHandler.removeCallbacks(pollRunnable);
            pollRunnable = null;
        }
    }

    private void scheduleVisibleQueries() {
        if (!fragmentResumed || servers.isEmpty()) return;
        Set<String> visibleAddresses = new HashSet<>();
        RecyclerView recycler = getView().findViewById(R.id.servers_recycler);
        if (recycler != null) {
            for (int i = 0; i < recycler.getChildCount(); i++) {
                int position = recycler.getChildAdapterPosition(recycler.getChildAt(i));
                if (position >= 0 && position < servers.size()) visibleAddresses.add(servers.get(position).address);
            }
        }
        if (selected != null && (!compactMode || detailVisible())) visibleAddresses.add(selected.address);

        long now = System.currentTimeMillis();
        for (ServerManager.ServerEntry entry : servers) {
            if (!visibleAddresses.contains(entry.address) || inFlight.contains(entry.address)) continue;
            boolean isSelected = selected != null && entry.address.equals(selected.address)
                    && (!compactMode || detailVisible());
            long interval = isSelected ? POLL_INTERVAL_MS : OTHER_POLL_INTERVAL_MS;
            long last = lastPollAt.containsKey(entry.address) ? lastPollAt.get(entry.address) : 0L;
            if (now - last < interval) continue;
            if (!querySlots.tryAcquire()) return;
            lastPollAt.put(entry.address, now);
            inFlight.add(entry.address);
            executor.execute(() -> queryServer(entry.address, entry.host(), entry.port(), isSelected));
        }
    }

    private void queryServer(String address, String host, int port, boolean wasSelected) {
        String[] info = null;
        String version = null;
        String[][] playersData = null;
        Integer ping = null;
        String[][] rulesData = null;
        SampQuery q = new SampQuery(host, port);
        try {
            info = q.getInfo();
            version = q.getVersion();
            playersData = q.getPlayers();
            rulesData = q.getRules();
            long rtt = q.e();
            if (rtt >= 0) ping = (int) rtt;
        } catch (Exception e) {
            android.util.Log.w("ServersUI", "query gagal " + address + ": " + e.getClass().getSimpleName());
        } finally {
            q.close();
        }
        final String[] infoResult = info;
        final String versionResult = version;
        final String[][] playersResult = playersData;
        final Integer pingResult = ping;
        final String[][] rulesResult = rulesData;
        mainHandler.post(() -> {
            inFlight.remove(address);
            querySlots.release();
            if (!fragmentResumed || !isAdded() || getView() == null) return;

            long now = System.currentTimeMillis();
            ServerListAdapter.ServerStatus previous = statusByAddress.get(address);
            long first = previous != null && previous.firstResultAt != 0L
                    ? previous.firstResultAt : now;
            boolean responded = infoResult != null || pingResult != null;
            String displayName = infoResult != null && infoResult[3] != null && !infoResult[3].trim().isEmpty()
                    ? infoResult[3].trim() : (previous == null ? null : previous.displayName);
            String players = infoResult != null && infoResult.length > 2
                    ? infoResult[1] + "/" + infoResult[2]
                    : (previous == null ? null : previous.players);
            boolean passworded = infoResult != null && infoResult.length > 0 && "1".equals(infoResult[0]);
            ServerListAdapter.ServerStatus status = new ServerListAdapter.ServerStatus(
                    displayName, responded, pingResult, players, passworded, first, responded);
            if (infoResult != null) {
                infoByAddress.put(address, infoResult);
            }
            if (versionResult != null) versionByAddress.put(address, versionResult);
            if (playersResult != null) playersByAddress.put(address, playersResult);
            if (rulesResult != null) {
                java.util.Map<String, String> rules = rulesFromArray(rulesResult);
                if (rules != null) {
                    rulesByAddress.put(address, rules);
                    ServerProtocolResolver.Protocol proto = ServerProtocolResolver.classify(rules);
                    ServerManager.ServerEntry entry = findServerByAddress(address);
                    if (entry != null) entry.detectedProtocol = proto;
                }
            }
            publishStatus(address, status);

            if (selected != null && selected.address.equals(address)) {
                if (infoResult != null) infoByAddress.put(address, infoResult);
                updateDetailFromStatus(status, infoResult, pingResult);
                detailVersion.setText(versionByAddress.containsKey(address)
                        ? versionByAddress.get(address) : "--");
                detailPlayerList.setText(playersByAddress.containsKey(address)
                        ? joinPlayers(address) : "--");
            }
        });
    }

    private ServerManager.ServerEntry findServerByAddress(String address) {
        for (ServerManager.ServerEntry e : servers) {
            if (e.address.equals(address)) return e;
        }
        return null;
    }

    private static java.util.Map<String, String> rulesFromArray(String[][] arr) {
        if (arr == null) return null;
        java.util.Map<String, String> map = new java.util.LinkedHashMap<>();
        for (String[] pair : arr) {
            if (pair != null && pair.length >= 2 && pair[0] != null) {
                map.put(pair[0], pair[1] == null ? "" : pair[1]);
            }
        }
        return map;
    }

    private void updateDetailFromStatus(ServerListAdapter.ServerStatus status, String[] info, Integer ping) {
        if (info != null) {
            detailName.setText(status.displayName == null ? selected.address : status.displayName);
            detailAddress.setText(selected.address);
            detailPlayers.setText(status.players == null ? "-" : status.players);
            detailGamemode.setText(info.length > 4 ? info[4] : "--");
            detailLanguage.setText(info.length > 5 ? info[5] : "--");
            detailPassword.setText(status.passworded ? "Ya" : "Tidak");
            inputPassword.setVisibility(status.passworded ? View.VISIBLE : View.GONE);
            try {
                int max = Integer.parseInt(info[2]);
                int current = Integer.parseInt(info[1]);
                playersProgress.setMax(Math.max(1, max));
                playersProgress.setProgress(current);
            } catch (Exception ignored) { }
        }
        pingGraph.addSample(ping);
        totalCount++;
        if (ping == null) lossCount++;
        else {
            recentPings.add(ping);
            if (recentPings.size() > 60) recentPings.remove(0);
        }
        updateStats();
    }

    /** Hitung min/avg/max/loss dari data nyata; label kualitas dari nilai. */
    private void updateStats() {
        if (recentPings.isEmpty()) {
            statPing.setText("--");
            statMin.setText("--");
            statAvg.setText("--");
            statMax.setText("--");
        } else {
            int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, sum = 0;
            for (int p : recentPings) {
                if (p < min) min = p;
                if (p > max) max = p;
                sum += p;
            }
            int avg = sum / recentPings.size();
            int last = recentPings.get(recentPings.size() - 1);

            statPing.setText(last + " ms");
            statPing.setTextColor(pingColor(last));
            statMin.setText(min + " ms");
            statAvg.setText(avg + " ms");
            statMax.setText(max + " ms");
        }

        if (totalCount > 0) {
            int lossPct = Math.round(lossCount * 100f / totalCount);
            statLoss.setText(lossPct + "%");
            statLoss.setTextColor(lossPct > 0
                    ? requireContext().getColor(R.color.srv_status_warn)
                    : requireContext().getColor(R.color.srv_text_primary));
        } else {
            statLoss.setText("--");
        }
    }

    /** Warna kualitas ping berdasarkan nilai (bukan teks tetap). */
    private int pingColor(int ping) {
        if (ping < 60) return requireContext().getColor(R.color.srv_status_online);
        if (ping <= 120) return requireContext().getColor(R.color.srv_accent);
        return requireContext().getColor(R.color.srv_status_warn);
    }

    private void launchGame() {
        if (selected == null) {
            Toast.makeText(requireContext(), "Pilih server dulu", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Utils.isOnline(getActivity())) {
            Toast.makeText(requireContext(), "Tidak ada koneksi internet", Toast.LENGTH_SHORT).show();
            return;
        }
        String nick = inputNickname.getText().toString().trim();
        if (nick.isEmpty()) {
            Toast.makeText(requireContext(), "Masukkan nickname", Toast.LENGTH_SHORT).show();
            return;
        }
        if (nick.length() > 24) {
            Toast.makeText(requireContext(), "Nickname maksimal 24 karakter", Toast.LENGTH_SHORT).show();
            return;
        }

        requireContext().getSharedPreferences("samp_settings", Context.MODE_PRIVATE)
                .edit().putString("nick_name", nick).apply();

        ServerListAdapter.ServerStatus serverStatus = statusFor(selected);
        if (serverStatus.hasResult && serverStatus.passworded) {
            showSessionPasswordDialog(nick);
            return;
        }
        launchGameWithPassword(nick, "");
    }

    private void showSessionPasswordDialog(String nickname) {
        EditText passwordInput = new EditText(requireContext());
        passwordInput.setSingleLine(true);
        passwordInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordInput.setHint("Password server");
        new AlertDialog.Builder(requireContext())
                .setTitle("Password server")
                .setView(passwordInput)
                .setPositiveButton("Masuk", (dialog, which) ->
                        launchGameWithPassword(nickname, passwordInput.getText().toString()))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void launchGameWithPassword(String nick, String sessionPassword) {
        final String address = selected.address;
        final String host = selected.host();
        final int port = selected.port();
        final String overrideForLaunch = selected.protocolOverride;
        final String globalOverride = requireContext()
                .getSharedPreferences("samp_settings", Context.MODE_PRIVATE)
                .getString("protocol_override", ServerProtocolResolver.OVERRIDE_AUTO);
        final ServerProtocolResolver.Protocol cached = selected.detectedProtocol != null
                ? selected.detectedProtocol
                : (rulesByAddress.containsKey(address)
                        ? ServerProtocolResolver.classify(rulesByAddress.get(address))
                        : ServerProtocolResolver.Protocol.UNKNOWN);

        executor.execute(() -> {
            ServerProtocolResolver.Protocol proto = null;
            for (int attempt = 0; attempt < 2 && proto == null; attempt++) {
                SampQuery q = new SampQuery(host, port);
                try {
                    java.util.Map<String, String> rules = rulesFromArray(q.getRules());
                    if (rules != null && !rules.isEmpty()) {
                        proto = ServerProtocolResolver.classify(rules);
                    }
                } catch (Exception e) {
                    android.util.Log.w("ServersUI", "query r gagal " + address + ": " + e.getClass().getSimpleName());
                } finally {
                    q.close();
                }
            }
            final ServerProtocolResolver.Protocol result = ServerProtocolResolver.effective(
                    overrideForLaunch, globalOverride, proto != null ? proto : cached);
            mainHandler.post(() -> {
                if (!isAdded()) return;
                boolean autoProtocol = ServerProtocolResolver.OVERRIDE_AUTO.equals(overrideForLaunch)
                        && ServerProtocolResolver.OVERRIDE_AUTO.equals(globalOverride);
                writeLaunchSettingsAndStart(host, port, sessionPassword, result, autoProtocol);
            });
        });
    }

    private void writeLaunchSettingsAndStart(String host, int port, String sessionPassword,
                                             ServerProtocolResolver.Protocol proto, boolean autoProtocol) {
        SharedPreferences.Editor edit = requireContext()
                .getSharedPreferences("samp_server", Context.MODE_PRIVATE).edit();
        edit.putString("host", host);
        edit.putString("port", String.valueOf(port));
        edit.putString("password", sessionPassword);
        edit.putBoolean("protocol_dl", proto == ServerProtocolResolver.Protocol.DL);
        edit.putBoolean("protocol_auto", autoProtocol);
        edit.apply();
        Utils.saveSettings(requireContext());

        try {
            requireContext().getSharedPreferences("samp_settings", Context.MODE_PRIVATE)
                    .edit().putBoolean("offline_mode", false).apply();
            Intent intent = new Intent(requireContext(),
                    ro.exerenrzsampmobile.game.SAMP.class);
            intent.putExtra("extra_check", "exerenrzsampmobile1337");
            intent.putExtra("offline_mode", false);
            if (selected != null) {
                intent.putExtra("discord_server_name", displayName(selected));
            }
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void addFavorite() {
        if (selected == null) return;
        boolean ok = Utils.addServerToFavorites(requireContext(),
                selected.address);
        Toast.makeText(requireContext(),
                ok ? "Ditambahkan ke favorit" : "Sudah ada di favorit",
                Toast.LENGTH_SHORT).show();
        if (ok) btnFavorite.setImageResource(R.drawable.ic_star);
    }

    private void copyAddress() {
        if (selected == null) return;
        ClipboardManager cm = (ClipboardManager)
                requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("address", selected.address));
        Toast.makeText(requireContext(), "Alamat disalin", Toast.LENGTH_SHORT).show();
    }

    /* Dialog 10 nama pemain; isi dari query server nyata (tidak ada data palsu). */
    private void showPlayerListDialog() {
        if (selected == null) {
            Toast.makeText(requireContext(), "Pilih server dulu", Toast.LENGTH_SHORT).show();
            return;
        }
        String title = "Pemain di " + displayName(selected);

        /* Baca langsung dari sumber data, bukan dari playerNames yang bergantung
         * pada urutan render detail. */
        String[][] players = playersByAddress.get(selected.address);
        if (players == null || players.length == 0) {
            new AlertDialog.Builder(requireContext())
                    .setTitle(title)
                    .setMessage("Belum ada data pemain. Server mungkin offline, daftar pemain tidak tersedia, atau query masih berjalan.")
                    .setPositiveButton("Tutup", null)
                    .show();
            return;
        }

        java.util.List<String> names = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(players.length, MAX_PLAYER_NAMES); i++) {
            if (players[i] != null && players[i][0] != null && !players[i][0].isEmpty()) {
                names.add(players[i][0] + " (ID " + players[i][1] + ")");
            }
        }
        if (names.isEmpty()) {
            new AlertDialog.Builder(requireContext())
                    .setTitle(title)
                    .setMessage("Server melaporkan " + players.length + " pemain, tetapi namanya tidak bisa dibaca.")
                    .setPositiveButton("Tutup", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setItems(names.toArray(new String[0]), null)
                .setPositiveButton("Tutup", null)
                .show();
    }

    @Override
    public void onResume() {
        super.onResume();
        /* Kembali dari ServerManagerActivity: segarkan daftar server. */
        if (listAdapter != null) loadServers();
        if (selected != null) startPolling();
    }

    @Override
    public void onPause() {
        super.onPause();
        stopPolling();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        stopPolling();
        executor.shutdownNow();
    }
}
