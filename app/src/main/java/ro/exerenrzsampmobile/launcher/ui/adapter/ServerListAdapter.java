package ro.exerenrzsampmobile.launcher.ui.adapter;
/* @exrn:id-exeren-core */

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ro.exerenrzsampmobile.launcher.R;
import ro.exerenrzsampmobile.launcher.utils.ServerManager;

/**
 * Adapter daftar server (panel kiri). Menampilkan nama, status, pemain, ping,
 * dan ikon gembok bila server memakai password.
 */
public class ServerListAdapter extends RecyclerView.Adapter<ServerListAdapter.VH> {

    public interface Listener {
        void onServerSelected(ServerManager.ServerEntry entry);
    }

    private final List<ServerManager.ServerEntry> items = new ArrayList<>();
    private final Listener listener;
    private String selectedId = null;
    private Map<String, ServerStatus> statuses = java.util.Collections.emptyMap();

    public static final class ServerStatus {
        public final String displayName;
        public final boolean responded;
        public final Integer pingMs;
        public final String players;
        public final boolean passworded;
        public final long firstResultAt;
        public final boolean hasResult;

        public ServerStatus(String displayName, boolean responded, Integer pingMs,
                            String players, boolean passworded, long firstResultAt, boolean hasResult) {
            this.displayName = displayName;
            this.responded = responded;
            this.pingMs = pingMs;
            this.players = players;
            this.passworded = passworded;
            this.firstResultAt = firstResultAt;
            this.hasResult = hasResult;
        }
    }

    public ServerListAdapter(Listener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    public void setItems(List<ServerManager.ServerEntry> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    public void setSelectedId(String id) {
        this.selectedId = id;
        notifyDataSetChanged();
    }

    public void setStatuses(Map<String, ServerStatus> statuses) {
        this.statuses = statuses == null ? java.util.Collections.emptyMap() : statuses;
    }

    public void notifyAddressChanged(String address) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).address.equals(address)) {
                notifyItemChanged(i, "status");
                return;
            }
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.layout_server_list_item, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        ServerManager.ServerEntry e = items.get(position);
        boolean selected = e.id.equals(selectedId);
        bindRow(h, e, selected);

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onServerSelected(e);
        });
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position, @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position);
            return;
        }
        ServerManager.ServerEntry e = items.get(position);
        bindRow(holder, e, e.id.equals(selectedId));
    }

    private void bindRow(VH h, ServerManager.ServerEntry e, boolean selected) {
        ServerStatus status = statuses.get(e.address);
        h.name.setText(status != null && status.displayName != null && !status.displayName.isEmpty()
                ? status.displayName : e.address);
        h.address.setText(e.address);
        h.itemView.setBackgroundResource(selected
                ? R.drawable.bg_ui_server_selected : R.drawable.bg_ui_server_item);
        h.selectedBar.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        h.lock.setVisibility(status != null && status.passworded ? View.VISIBLE : View.GONE);

        boolean measuring = status == null
                || (!status.hasResult && System.currentTimeMillis() - status.firstResultAt < 3000L);
        int dotColor;
        if (measuring) {
            h.status.setText("Mengukur...");
            h.status.setTextColor(h.defaultStatusColor);
            h.players.setText("-");
            h.ping.setText("-- ms");
            h.ping.setTextColor(h.defaultStatusColor);
            dotColor = h.idleColor;
        } else if (!status.responded) {
            h.status.setText("Tidak merespons");
            h.status.setTextColor(h.offlineColor);
            h.players.setText("-");
            h.ping.setText("-- ms");
            h.ping.setTextColor(h.offlineColor);
            dotColor = h.offlineColor;
        } else {
            h.status.setText("Online");
            h.status.setTextColor(h.onlineColor);
            h.players.setText(status.players == null ? "-" : status.players);
            h.ping.setText(status.pingMs == null ? "-- ms" : status.pingMs + " ms");
            h.ping.setTextColor(status.pingMs == null ? h.defaultStatusColor : h.pingColor(status.pingMs));
            dotColor = h.onlineColor;
        }
        if (h.statusDot != null) {
            h.statusDot.setBackgroundTintList(ColorStateList.valueOf(dotColor));
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public long getItemId(int position) {
        String address = items.get(position).address;
        long h = 1125899906842597L;
        for (int i = 0; i < address.length(); i++) h = 31L * h + address.charAt(i);
        return h;
    }

    static class VH extends RecyclerView.ViewHolder {
        View selectedBar;
        View statusDot;
        TextView name, address, status, players, ping;
        ImageView lock;
        int defaultStatusColor, onlineColor, offlineColor, accentColor, warnColor, idleColor;

        VH(View v) {
            super(v);
            selectedBar = v.findViewById(R.id.selected_bar);
            name = v.findViewById(R.id.server_name);
            address = v.findViewById(R.id.server_address);
            status = v.findViewById(R.id.server_status);
            players = v.findViewById(R.id.server_players);
            ping = v.findViewById(R.id.server_ping);
            lock = v.findViewById(R.id.server_password);
            statusDot = v.findViewById(R.id.status_dot);
            defaultStatusColor = status.getCurrentTextColor();
            onlineColor = v.getContext().getColor(R.color.srv_status_online);
            offlineColor = v.getContext().getColor(R.color.srv_status_offline);
            accentColor = v.getContext().getColor(R.color.srv_accent);
            warnColor = v.getContext().getColor(R.color.srv_status_warn);
            idleColor = v.getContext().getColor(R.color.ui_text_3);
        }

        int pingColor(int ping) {
            if (ping < 60) return onlineColor;
            if (ping <= 120) return accentColor;
            return warnColor;
        }
    }
}
