package ro.exerenrzsampmobile.launcher.ui.fragment;
/* @exrn:id-exeren-core */

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.joom.paranoid.Obfuscate;

import java.util.ArrayList;
import java.util.List;

import ro.exerenrzsampmobile.launcher.R;
import ro.exerenrzsampmobile.launcher.ui.adapter.PreviewAdapter;
import ro.exerenrzsampmobile.launcher.utils.ServerManager;
import ro.exerenrzsampmobile.launcher.utils.Utils;

@Obfuscate
public class InformationPageFragment extends Fragment {
    private RecyclerView recyclerView;
    private PreviewAdapter adapter;
    private List<PreviewAdapter.PreviewItem> itemList = new ArrayList<>();

    private final Handler carouselHandler = new Handler(Looper.getMainLooper());
    private int currentCarouselIndex = 0;
    private boolean isCarouselRunning = false;
    private final List<ObjectAnimator> pulseAnimators = new ArrayList<>();

    private final Runnable carouselRunnable = new Runnable() {
        @Override
        public void run() {
            if (adapter != null && adapter.getItemCount() > 1 && recyclerView != null) {
                currentCarouselIndex = (currentCarouselIndex + 1) % adapter.getItemCount();
                recyclerView.smoothScrollToPosition(currentCarouselIndex);
            }
            if (isCarouselRunning) {
                carouselHandler.postDelayed(this, 4000); // Smooth scroll every 4 seconds
            }
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_information_page, container, false);

        wireQuickActions(view);
        bindContinueCard(view);

        View btnDiscord = view.findViewById(R.id.btn_discord);
        View btnWebsite = view.findViewById(R.id.btn_website);

        if (btnDiscord != null) {
            btnDiscord.setOnClickListener(v -> openUrl(Utils.discord));
        }
        if (btnWebsite != null) {
            btnWebsite.setOnClickListener(v -> openUrl(Utils.web));
        }

        recyclerView = view.findViewById(R.id.recyclerView);
        LinearLayoutManager layoutManager = new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setHasFixedSize(true);

        // Add smooth snap helper for elegant card snapping
        PagerSnapHelper snapHelper = new PagerSnapHelper();
        try {
            snapHelper.attachToRecyclerView(recyclerView);
        } catch (Exception ignored) {
        }

        Utils.fetchPreviews(new Utils.PreviewCallback() {
            @Override
            public void onSuccess(List<PreviewAdapter.PreviewItem> previews) {
                itemList = previews;
                adapter = new PreviewAdapter(itemList);
                recyclerView.setAdapter(adapter);
            }

            @Override
            public void onError(Exception e) {
                e.printStackTrace();
            }
        });

        return view;
    }

    private void wireQuickActions(View view) {
        View heroPlay = view.findViewById(R.id.btn_hero_play);
        View heroBrowse = view.findViewById(R.id.btn_hero_browse);
        View cardContinue = view.findViewById(R.id.card_continue);
        View cardData = view.findViewById(R.id.card_data);
        View.OnClickListener openPlay = v -> clickSidebarTab(R.id.playLayout);
        if (heroPlay != null) heroPlay.setOnClickListener(openPlay);
        if (heroBrowse != null) heroBrowse.setOnClickListener(openPlay);
        if (cardContinue != null) cardContinue.setOnClickListener(openPlay);
        if (cardData != null) cardData.setOnClickListener(v -> clickSidebarTab(R.id.settingsLayout));
    }

    private void clickSidebarTab(int tabId) {
        if (getActivity() == null) return;
        View tab = getActivity().findViewById(tabId);
        if (tab != null) tab.performClick();
    }

    private void bindContinueCard(View view) {
        TextView name = view.findViewById(R.id.continue_name);
        TextView meta = view.findViewById(R.id.continue_meta);
        try {
            Context ctx = requireContext();
            ServerManager.ensureSeeded(ctx);
            ServerManager.ServerEntry active = ServerManager.getActive(ctx);
            if (active == null) {
                if (name != null) name.setText("Belum ada server");
                if (meta != null) meta.setText("Tambahkan server untuk mulai bermain");
                return;
            }
            String label = active.name != null && !active.name.trim().isEmpty()
                    ? active.name.trim() : active.address;
            if (name != null) name.setText(label);
            if (meta != null) meta.setText(active.address + "  •  ketuk untuk membuka Main");
        } catch (Exception ignored) {
        }
    }

    private void startPulse() {
        stopPulse();
        if (getView() == null) return;
        boolean reduce = requireContext().getSharedPreferences("samp_settings", Context.MODE_PRIVATE)
                .getBoolean("reduce_motion", false);
        int[] ringIds = {R.id.pulse_ring_1, R.id.pulse_ring_2};
        for (int i = 0; i < ringIds.length; i++) {
            View ring = getView().findViewById(ringIds[i]);
            if (ring == null) continue;
            if (reduce) {
                ring.setAlpha(0.35f);
                ring.setScaleX(0.86f);
                ring.setScaleY(0.86f);
                continue;
            }
            ring.setAlpha(0.8f);
            ring.setScaleX(0.72f);
            ring.setScaleY(0.72f);
            ObjectAnimator anim = ObjectAnimator.ofPropertyValuesHolder(ring,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 0.72f, 1.08f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.72f, 1.08f),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0.8f, 0f));
            anim.setDuration(3200);
            anim.setStartDelay(i * 1400L);
            anim.setRepeatCount(ObjectAnimator.INFINITE);
            anim.setRepeatMode(ObjectAnimator.RESTART);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.start();
            pulseAnimators.add(anim);
        }
    }

    private void stopPulse() {
        for (ObjectAnimator anim : pulseAnimators) anim.cancel();
        pulseAnimators.clear();
    }

    @Override
    public void onResume() {
        super.onResume();
        isCarouselRunning = true;
        carouselHandler.postDelayed(carouselRunnable, 3000);
        startPulse();
    }

    @Override
    public void onPause() {
        super.onPause();
        isCarouselRunning = false;
        carouselHandler.removeCallbacks(carouselRunnable);
        stopPulse();
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}