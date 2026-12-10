package ro.exerenrzsampmobile.launcher.ui.view;
/* @exrn:id-exeren-core */

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ro.exerenrzsampmobile.launcher.R;

/**
 * Grafik ping live. Digambar manual dengan Canvas.
 * - Garis tunggal 2dp, tanpa gradient/glow/bayangan.
 * - Sumbu Y auto-scale dengan 2-3 garis bantu berlabel ms.
 * - Sumbu X = 60 detik terakhir (bergeser halus saat sampel baru masuk).
 * - Titik null = packet loss / timeout -> celah (gap), bukan angka karangan.
 */
public class PingGraphView extends View {

    /** Satu sampel ping. ping == null berarti timeout / packet loss. */
    public static final class Sample {
        public final long timeMs;
        public final Integer ping;
        public Sample(long timeMs, @Nullable Integer ping) {
            this.timeMs = timeMs;
            this.ping = ping;
        }
    }

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_SAMPLES = 60;
    private static final float LINE_WIDTH_DP = 2f;
    private static final long SLIDE_ANIM_MS = 150L;

    private static final int THRESHOLD_GOOD = 60;
    private static final int THRESHOLD_MEDIUM = 120;

    private final List<Sample> samples = new ArrayList<>();

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int colorGood, colorMedium, colorBad;
    private int colorGrid, colorLabel, colorDot;

    private long windowStart = 0L;
    private ValueAnimator slideAnimator;

    private float touchX = -1f;
    private boolean touchActive = false;

    private float dp;

    public PingGraphView(Context context) {
        super(context);
        init();
    }

    public PingGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PingGraphView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        dp = getResources().getDisplayMetrics().density;

        colorGood = resolveColor(R.color.srv_status_online);
        colorMedium = resolveColor(R.color.srv_accent);
        colorBad = resolveColor(R.color.srv_status_warn);
        colorGrid = resolveColor(R.color.srv_outline);
        colorLabel = resolveColor(R.color.srv_text_tertiary);
        colorDot = resolveColor(R.color.srv_text_primary);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(LINE_WIDTH_DP * dp);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * dp);
        gridPaint.setColor(colorGrid);

        labelPaint.setColor(colorLabel);
        labelPaint.setTextSize(9f * dp);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(colorDot);

        tooltipPaint.setStyle(Paint.Style.FILL);
        tooltipPaint.setColor(resolveColor(R.color.srv_surface_variant));
        tooltipTextPaint.setColor(resolveColor(R.color.srv_text_primary));
        tooltipTextPaint.setTextSize(10f * dp);

        setWillNotDraw(false);
    }

    private int resolveColor(int resId) {
        return getResources().getColor(resId);
    }

    private boolean animationsEnabled() {
        try {
            float scale = Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return scale > 0f;
        } catch (Exception e) {
            return true;
        }
    }

    /** Tambah satu sampel. ping == null berarti timeout / packet loss. */
    public void addSample(@Nullable Integer ping) {
        long now = System.currentTimeMillis();
        samples.add(new Sample(now, ping));
        while (samples.size() > MAX_SAMPLES) {
            samples.remove(0);
        }
        pruneOld(now);
        animateWindowTo(now - WINDOW_MS);
        invalidate();
    }

    /** Bersihkan semua data (mis. saat memilih server lain). */
    public void clearSamples() {
        samples.clear();
        windowStart = 0L;
        touchActive = false;
        invalidate();
    }

    /** Ambang kualitas untuk warna garis. */
    private int colorForPing(int ping) {
        if (ping < THRESHOLD_GOOD) return colorGood;
        if (ping <= THRESHOLD_MEDIUM) return colorMedium;
        return colorBad;
    }

    private void pruneOld(long now) {
        long cutoff = now - WINDOW_MS - 2000L;
        while (!samples.isEmpty() && samples.get(0).timeMs < cutoff) {
            samples.remove(0);
        }
    }

    private void animateWindowTo(long target) {
        if (windowStart == 0L) {
            windowStart = target;
            return;
        }
        if (!animationsEnabled()) {
            windowStart = target;
            return;
        }
        if (slideAnimator != null && slideAnimator.isRunning()) {
            slideAnimator.cancel();
        }
        final long from = windowStart;
        slideAnimator = ValueAnimator.ofFloat(0f, 1f);
        slideAnimator.setDuration(SLIDE_ANIM_MS);
        slideAnimator.setInterpolator(new DecelerateInterpolator());
        slideAnimator.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            windowStart = from + (long) ((target - from) * t);
            invalidate();
        });
        slideAnimator.start();
    }

    /** Daftar sampel (tidak dapat dimodifikasi) untuk keperluan statistik. */
    public List<Sample> getSamples() {
        return Collections.unmodifiableList(samples);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float padLeft = 30f * dp;
        float padRight = 8f * dp;
        float padTop = 8f * dp;
        float padBottom = 8f * dp;
        float chartW = w - padLeft - padRight;
        float chartH = h - padTop - padBottom;
        if (chartW <= 0 || chartH <= 0) return;

        long windowEnd = windowStart + WINDOW_MS;

        // Auto-scale Y dari nilai valid saja
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (Sample s : samples) {
            if (s.ping != null) {
                if (s.ping < min) min = s.ping;
                if (s.ping > max) max = s.ping;
            }
        }
        boolean hasData = (min != Integer.MAX_VALUE);
        int yMin = 0, yMax = 100;
        if (hasData) {
            yMin = Math.max(0, min - 10);
            yMax = max + 15;
            if (yMax - yMin < 40) yMax = yMin + 40;
        }

        // 3 garis bantu horizontal + label ms
        int gridCount = 3;
        for (int i = 0; i < gridCount; i++) {
            float frac = i / (float) (gridCount - 1);
            float y = padTop + chartH - (frac * chartH);
            canvas.drawLine(padLeft, y, w - padRight, y, gridPaint);
            int msVal = Math.round(yMin + (frac * (yMax - yMin)));
            canvas.drawText(msVal + "", 2f * dp, y - 2f * dp, labelPaint);
        }

        if (samples.isEmpty()) return;

        // Gambar segmen garis; putus di gap (null) atau di luar jendela
        Float prevX = null, prevY = null;
        Integer prevVal = null;
        for (Sample s : samples) {
            if (s.timeMs < windowStart || s.timeMs > windowEnd || s.ping == null) {
                prevX = null; prevVal = null;
                continue;
            }
            float frac = (s.timeMs - windowStart) / (float) WINDOW_MS;
            float x = padLeft + (frac * chartW);
            float norm = (s.ping - yMin) / (float) (yMax - yMin);
            norm = Math.max(0f, Math.min(1f, norm));
            float y = padTop + chartH - (norm * chartH);

            if (prevX != null && prevVal != null) {
                int avg = (prevVal + s.ping) / 2;
                linePaint.setColor(colorForPing(avg));
                canvas.drawLine(prevX, prevY, x, y, linePaint);
            }
            prevX = x; prevY = y; prevVal = s.ping;
        }

        // Titik terbaru (satu titik kecil polos)
        Sample latest = null;
        for (int i = samples.size() - 1; i >= 0; i--) {
            Sample s = samples.get(i);
            if (s.ping != null && s.timeMs >= windowStart && s.timeMs <= windowEnd) {
                latest = s;
                break;
            }
        }
        if (latest != null) {
            float lfrac = (latest.timeMs - windowStart) / (float) WINDOW_MS;
            float lx = padLeft + (lfrac * chartW);
            float norm = (latest.ping - yMin) / (float) (yMax - yMin);
            norm = Math.max(0f, Math.min(1f, norm));
            float ly = padTop + chartH - (norm * chartH);
            dotPaint.setColor(colorForPing(latest.ping));
            canvas.drawCircle(lx, ly, 2.5f * dp, dotPaint);
        }

        // Tooltip nilai pada titik yang disentuh
        if (touchActive && touchX >= padLeft && touchX <= w - padRight) {
            Sample nearest = nearestSampleAt(touchX, padLeft, chartW);
            if (nearest != null) {
                float nfrac = (nearest.timeMs - windowStart) / (float) WINDOW_MS;
                float nx = padLeft + (nfrac * chartW);
                canvas.drawLine(nx, padTop, nx, padTop + chartH, gridPaint);
                String text = (nearest.ping == null) ? "Timeout" : nearest.ping + " ms";
                drawTooltip(canvas, nx, text, padTop, w - padRight);
            }
        }
    }

    private Sample nearestSampleAt(float touchX, float padLeft, float chartW) {
        Sample best = null;
        float bestDist = Float.MAX_VALUE;
        for (Sample s : samples) {
            if (s.timeMs < windowStart) continue;
            float frac = (s.timeMs - windowStart) / (float) WINDOW_MS;
            float x = padLeft + (frac * chartW);
            float d = Math.abs(x - touchX);
            if (d < bestDist) {
                bestDist = d;
                best = s;
            }
        }
        return best;
    }

    private void drawTooltip(Canvas canvas, float x, String text, float padTop, float maxRight) {
        float textW = tooltipTextPaint.measureText(text);
        float pad = 6f * dp;
        float boxW = textW + pad * 2;
        float boxH = 18f * dp;
        float left = x - boxW / 2f;
        if (left < 0) left = 0;
        if (left + boxW > maxRight) left = maxRight - boxW;
        RectF box = new RectF(left, padTop, left + boxW, padTop + boxH);
        canvas.drawRoundRect(box, 4f * dp, 4f * dp, tooltipPaint);
        canvas.drawText(text, left + pad, padTop + boxH - 5f * dp, tooltipTextPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                touchX = event.getX();
                touchActive = true;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchActive = false;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }
}
