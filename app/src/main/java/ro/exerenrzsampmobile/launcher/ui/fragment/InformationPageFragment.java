package ro.exerenrzsampmobile.launcher.ui.fragment;
/* @exrn:id-exeren-core */

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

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
import ro.exerenrzsampmobile.launcher.utils.Utils;

@Obfuscate
public class InformationPageFragment extends Fragment {
    private RecyclerView recyclerView;
    private PreviewAdapter adapter;
    private List<PreviewAdapter.PreviewItem> itemList = new ArrayList<>();

    private final Handler carouselHandler = new Handler(Looper.getMainLooper());
    private int currentCarouselIndex = 0;
    private boolean isCarouselRunning = false;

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

    @Override
    public void onResume() {
        super.onResume();
        isCarouselRunning = true;
        carouselHandler.postDelayed(carouselRunnable, 3000);
    }

    @Override
    public void onPause() {
        super.onPause();
        isCarouselRunning = false;
        carouselHandler.removeCallbacks(carouselRunnable);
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