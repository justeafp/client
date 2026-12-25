package ro.exerenrzsampmobile.launcher;
/* @exrn:id-exeren-core */

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Switch;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;

import ro.exerenrzsampmobile.launcher.utils.ServerManager;
import ro.exerenrzsampmobile.launcher.utils.CustomModelDownloader;
import ro.exerenrzsampmobile.launcher.utils.ServerAddress;
import ro.exerenrzsampmobile.launcher.utils.Utils;

/**
 * ServerManagerActivity
 * UI/UX daftar server multi-IP: tambah, edit, hapus, favorit, pilih server aktif.
 * Animasi: fade + slide pendek serentak pada item, FAB tanpa overshoot (menghormati reduce-motion).
 */
public class ServerManagerActivity extends AppCompatActivity {

    private RecyclerView rvServers;
    private View emptyState;
    private TextView tvCount;
    private FloatingActionButton fabAdd;
    private ServerAdapter adapter;
    private final List<ServerManager.ServerEntry> items = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Utils.setFullscreen(this);
        setContentView(R.layout.activity_server_manager);

        rvServers = findViewById(R.id.rv_servers);
        emptyState = findViewById(R.id.empty_state);
        tvCount = findViewById(R.id.tv_count);
        fabAdd = findViewById(R.id.fab_add);
        ImageView btnBack = findViewById(R.id.btn_back);

        adapter = new ServerAdapter();
        rvServers.setLayoutManager(new LinearLayoutManager(this));
        rvServers.setAdapter(adapter);

        // Seed server bawaan jika daftar masih kosong
        ServerManager.ensureSeeded(this);

        btnBack.setOnClickListener(v -> {
            overridePendingTransition(R.anim.fade_in_slide, R.anim.fade_out_slide);
            finish();
        });

        fabAdd.setOnClickListener(v -> showEditorDialog(null));

        // FAB entrance: fade + slide up <=12dp, 200ms decelerate, hormati reduce-motion
        if (isAnimationsEnabled()) {
            fabAdd.setAlpha(0f);
            fabAdd.setTranslationY(12f);
            fabAdd.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(200)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }

        reload();
    }

    /* Remove animations: Settings.Global.ANIMATOR_DURATION_SCALE == 0 -> tanpa animasi. */
    private boolean isAnimationsEnabled() {
        return Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
    }

    private void reload() {
        items.clear();
        items.addAll(ServerManager.getSorted(this));
        adapter.notifyDataSetChanged();
        updateEmptyState();
        // Semua item serentak: fade + slide up <=12dp, 180ms decelerate (tanpa stagger)
        if (isAnimationsEnabled()) {
            rvServers.post(() -> {
                int count = rvServers.getChildCount();
                for (int i = 0; i < count; i++) {
                    View child = rvServers.getChildAt(i);
                    child.setAlpha(0f);
                    child.setTranslationY(12f);
                    child.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setDuration(180)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();
                }
            });
        }
    }

    private void updateEmptyState() {
        boolean empty = items.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvServers.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvCount.setText(items.size() + " server");
    }

    // ===== Dialog tambah / edit server =====
    private void showEditorDialog(ServerManager.ServerEntry existing) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_server_editor, null);
        EditText etAddress = dialogView.findViewById(R.id.et_address);
        Switch swProtocolDl = dialogView.findViewById(R.id.sw_protocol_dl);
        android.widget.Spinner spClientVersion = dialogView.findViewById(R.id.sp_client_version);
        if (spClientVersion != null) {
            android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, ro.exerenrzsampmobile.launcher.utils.ClientVersion.LABELS);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spClientVersion.setAdapter(adapter);
        }
        dialogView.findViewById(R.id.btn_clear_server_cache).setOnClickListener(x -> {
            ServerAddress.Result addr = ServerAddress.parse(etAddress.getText().toString());
            if (!addr.isValid()) {
                etAddress.setError(addr.error);
                return;
            }
            CustomModelDownloader.clearCache(this, addr.host, addr.port);
            Toast.makeText(this, "Cache server dihapus", Toast.LENGTH_SHORT).show();
        });
        dialogView.findViewById(R.id.btn_clear_all_cache).setOnClickListener(x -> {
            CustomModelDownloader.clearAllCache(this);
            Toast.makeText(this, "Semua cache DL dihapus", Toast.LENGTH_SHORT).show();
        });
        /* Switch debug hanya relevan di build debug. */
        View rowDebugFinish = dialogView.findViewById(R.id.row_debug_finish);
        Switch swDebugFinish = dialogView.findViewById(R.id.sw_debug_finish);
        if (rowDebugFinish != null) {
            rowDebugFinish.setVisibility(BuildConfig.DEBUG ? View.VISIBLE : View.GONE);
        }

        String title;
        if (existing != null) {
            title = "Edit Server";
            etAddress.setText(existing.address);
            if (swProtocolDl != null) swProtocolDl.setChecked(existing.protocolDl);
            if (spClientVersion != null) spClientVersion.setSelection(
                    ro.exerenrzsampmobile.launcher.utils.ClientVersion.clamp(existing.clientVersion));
            if (swDebugFinish != null) swDebugFinish.setChecked(existing.dlDebugFinish);
        } else {
            title = "Tambah Server Baru";
            if (swProtocolDl != null) swProtocolDl.setChecked(false);
            if (spClientVersion != null) spClientVersion.setSelection(ro.exerenrzsampmobile.launcher.utils.ClientVersion.R5);
            if (swDebugFinish != null) swDebugFinish.setChecked(false);
        }

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(dialogView)
                .setPositiveButton("Simpan", (dialog, which) -> {
                    ServerAddress.Result parsed = ServerAddress.parse(etAddress.getText().toString());
                    boolean protocolDl = swProtocolDl != null && swProtocolDl.isChecked();
                    int clientVersion = spClientVersion != null
                            ? spClientVersion.getSelectedItemPosition()
                            : ro.exerenrzsampmobile.launcher.utils.ClientVersion.R5;
                    clientVersion = ro.exerenrzsampmobile.launcher.utils.ClientVersion.clamp(clientVersion);
                    boolean dlDebugFinish = swDebugFinish != null && swDebugFinish.isChecked();

                    if (!parsed.isValid()) {
                        etAddress.setError(parsed.error);
                        return;
                    }

                    String normalizedAddress = parsed.normalized();
                    for (ServerManager.ServerEntry candidate : ServerManager.getAll(this)) {
                        if (candidate.address.equalsIgnoreCase(normalizedAddress)
                                && (existing == null || !candidate.id.equals(existing.id))) {
                            etAddress.setError("Server ini sudah ada");
                            return;
                        }
                    }

                    if (existing != null) {
                        existing.address = normalizedAddress;
                        existing.hostname = "";
                        existing.protocolDl = protocolDl;
                        existing.clientVersion = clientVersion;
                        existing.dlDebugFinish = dlDebugFinish;
                        ServerManager.update(this, existing);
                        Toast.makeText(this, "Server diperbarui", Toast.LENGTH_SHORT).show();
                    } else {
                        ServerManager.ServerEntry entry = new ServerManager.ServerEntry(
                                String.valueOf(System.nanoTime()), normalizedAddress, false, protocolDl);
                        entry.clientVersion = clientVersion;
                        entry.dlDebugFinish = dlDebugFinish;
                        ServerManager.add(this, entry);
                        Toast.makeText(this, "Server ditambahkan", Toast.LENGTH_SHORT).show();
                    }
                    reload();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void selectServer(ServerManager.ServerEntry entry) {
        ServerManager.setActiveId(this, entry.id);
        Utils.saveSettings(this);
        Toast.makeText(this, "Server aktif: " + entry.name, Toast.LENGTH_SHORT).show();
        reload();
    }

    private void confirmDelete(ServerManager.ServerEntry entry) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus Server")
                .setMessage("Yakin ingin menghapus \"" + entry.name + "\"?")
                .setPositiveButton("Hapus", (dialog, which) -> {
                    ServerManager.remove(this, entry.id);
                    Utils.saveSettings(this);
                    reload();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void toggleFav(ServerManager.ServerEntry entry) {
        ServerManager.toggleFavorite(this, entry.id);
        reload();
    }

    // ===== Adapter =====
    private class ServerAdapter extends RecyclerView.Adapter<ServerAdapter.VH> {

        class VH extends RecyclerView.ViewHolder {
            MaterialCardView card;
            View dotActive, content;
            TextView tvName, tvAddress;
            ImageView btnFav, btnEdit, btnDelete;

            VH(View v) {
                super(v);
                card = v.findViewById(R.id.card_server);
                dotActive = v.findViewById(R.id.dot_active);
                content = v.findViewById(R.id.content);
                tvName = v.findViewById(R.id.tv_name);
                tvAddress = v.findViewById(R.id.tv_address);
                btnFav = v.findViewById(R.id.btn_favorite);
                btnEdit = v.findViewById(R.id.btn_edit);
                btnDelete = v.findViewById(R.id.btn_delete);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_server_entry, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ServerManager.ServerEntry entry = items.get(position);
            String activeId = ServerManager.getActiveId(ServerManagerActivity.this);
            boolean isActive = entry.id.equals(activeId);

            h.tvName.setText(entry.getHostnameOrAddress());
            h.tvAddress.setText(entry.hostPort());
            h.dotActive.setVisibility(isActive ? View.VISIBLE : View.GONE);
            h.card.setStrokeWidth(isActive ? 2 : 0);
            h.btnFav.setAlpha(entry.favorite ? 1f : 0.35f);

            h.content.setOnClickListener(v -> selectServer(entry));
            h.btnFav.setOnClickListener(v -> toggleFav(entry));
            h.btnEdit.setOnClickListener(v -> showEditorDialog(entry));
            h.btnDelete.setOnClickListener(v -> confirmDelete(entry));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
