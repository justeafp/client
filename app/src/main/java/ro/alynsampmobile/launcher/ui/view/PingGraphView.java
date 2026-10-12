package ro.alynsampmobile.launcher.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class PingGraphView extends View {
    private final List<Integer> pingData = new ArrayList<>();
    private final int maxDataPoints = 14;

    private Paint linePaint;
    private Paint fillPaint;
    private Paint gridPaint;
    private Paint pointPaint;
    private Paint textPaint;

    private int primaryColor = Color.parseColor("#E91E63"); // Vibrant Pink Accent
    private int gridColor = Color.parseColor("#262635");
    private int textColor = Color.parseColor("#8E8EA0");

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
        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(primaryColor);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dpToPx(2.5f));
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);

        gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setColor(gridColor);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dpToPx(1f));
        gridPaint.setPathEffect(new DashPathEffect(new float[]{dpToPx(4), dpToPx(4)}, 0));

        pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pointPaint.setColor(Color.WHITE);
        pointPaint.setStyle(Paint.Style.FILL);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(textColor);
        textPaint.setTextSize(dpToPx(8.5f));

        // Initial default ping points for visual preview
        int[] initial = {24, 25, 22, 28, 26, 23, 24, 22, 25, 27, 24, 23};
        for (int p : initial) {
            pingData.add(p);
        }
    }

    public void addPing(int pingMs) {
        if (pingMs <= 0) pingMs = 1;
        pingData.add(pingMs);
        while (pingData.size() > maxDataPoints) {
            pingData.remove(0);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();

        if (width <= 0 || height <= 0 || pingData.isEmpty()) return;

        float paddingLeft = dpToPx(10f);
        float paddingRight = dpToPx(10f);
        float paddingTop = dpToPx(10f);
        float paddingBottom = dpToPx(10f);

        float chartWidth = width - paddingLeft - paddingRight;
        float chartHeight = height - paddingTop - paddingBottom;

        // Find min and max
        int maxPing = 60;
        int minPing = 10;
        for (int p : pingData) {
            if (p > maxPing) maxPing = p;
            if (p < minPing && p > 0) minPing = p;
        }
        maxPing = (int) (maxPing * 1.2f);
        if (maxPing - minPing < 20) maxPing = minPing + 20;

        // Draw horizontal grid lines (3 lines)
        for (int i = 0; i <= 2; i++) {
            float y = paddingTop + (chartHeight * i / 2f);
            canvas.drawLine(paddingLeft, y, width - paddingRight, y, gridPaint);
        }

        // Build curve & fill paths
        Path linePath = new Path();
        Path fillPath = new Path();

        int n = pingData.size();
        float stepX = n > 1 ? chartWidth / (n - 1) : chartWidth;

        float lastX = paddingLeft;
        float lastY = paddingTop + chartHeight;

        for (int i = 0; i < n; i++) {
            int val = pingData.get(i);
            float normalized = (float) (val - minPing) / (float) (maxPing - minPing);
            if (normalized < 0) normalized = 0;
            if (normalized > 1) normalized = 1;

            float x = paddingLeft + (i * stepX);
            float y = paddingTop + chartHeight - (normalized * chartHeight);

            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, paddingTop + chartHeight);
                fillPath.lineTo(x, y);
            } else {
                float prevX = paddingLeft + ((i - 1) * stepX);
                int prevVal = pingData.get(i - 1);
                float prevNorm = (float) (prevVal - minPing) / (float) (maxPing - minPing);
                float prevY = paddingTop + chartHeight - (prevNorm * chartHeight);

                float midX = (prevX + x) / 2f;
                linePath.cubicTo(midX, prevY, midX, y, x, y);
                fillPath.cubicTo(midX, prevY, midX, y, x, y);
            }

            lastX = x;
            lastY = y;
        }

        fillPath.lineTo(lastX, paddingTop + chartHeight);
        fillPath.close();

        // Fill shader gradient
        fillPaint.setShader(new LinearGradient(
                0, paddingTop, 0, paddingTop + chartHeight,
                Color.parseColor("#45E91E63"), Color.TRANSPARENT,
                Shader.TileMode.CLAMP
        ));
        canvas.drawPath(fillPath, fillPaint);

        // Draw line
        canvas.drawPath(linePath, linePaint);

        // Draw end dot with glowing ring
        pointPaint.setColor(primaryColor);
        canvas.drawCircle(lastX, lastY, dpToPx(4f), pointPaint);
        pointPaint.setColor(Color.WHITE);
        canvas.drawCircle(lastX, lastY, dpToPx(2.2f), pointPaint);
    }

    private float dpToPx(float dp) {
        return dp * getContext().getResources().getDisplayMetrics().density;
    }
}
