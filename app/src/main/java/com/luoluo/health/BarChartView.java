package com.luoluo.health;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;

/** 近 7 天的小柱状图：只画柱子、日期和一条平均值线，不堆东西。 */
public class BarChartView extends View {

    private float[] values = new float[0];
    private String[] labels = new String[0];
    private String average = "";

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public BarChartView(Context context) {
        super(context);
    }

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public void setData(float[] values, String[] labels, String average) {
        this.values = values == null ? new float[0] : values;
        this.labels = labels == null ? new String[0] : labels;
        this.average = average == null ? "" : average;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = values.length;
        if (n == 0) return;

        int barColor = Appearance.color(getContext(), R.attr.colorPrimary);
        int textColor = Appearance.color(getContext(), R.attr.colorOnSurfaceVariant);
        int trackColor = Appearance.color(getContext(), R.attr.colorSurfaceVariant);

        float w = getWidth();
        float h = getHeight();
        float textSize = sp(14);
        float labelHeight = textSize + dp(6);
        float chartTop = dp(8);
        float chartBottom = h - labelHeight;
        float chartHeight = chartBottom - chartTop;
        if (chartHeight <= 0) return;

        float slot = w / n;
        float barWidth = Math.min(dp(22), slot * 0.5f);

        float max = 0;
        float sum = 0;
        int count = 0;
        for (float v : values) {
            if (v > max) max = v;
            if (v > 0) {
                sum += v;
                count++;
            }
        }
        if (max <= 0) max = 1;

        textPaint.setColor(textColor);
        textPaint.setTextSize(textSize);
        textPaint.setTextAlign(Paint.Align.CENTER);

        for (int i = 0; i < n; i++) {
            float cx = slot * i + slot / 2f;
            float v = values[i];
            float barHeight = chartHeight * (v / max);

            // 没数据的那天留一条淡淡的底，让人看得出是「没传上来」而不是画漏了
            barPaint.setColor(v > 0 ? barColor : trackColor);
            float top = v > 0 ? chartBottom - barHeight : chartBottom - dp(4);
            float radius = barWidth / 2f;
            rect.set(cx - barWidth / 2f, top, cx + barWidth / 2f, chartBottom);
            canvas.drawRoundRect(rect, radius, radius, barPaint);

            if (i < labels.length) {
                canvas.drawText(labels[i], cx, h - dp(2), textPaint);
            }
        }

        // 平均线：只在有数据时画
        if (count > 0) {
            float avg = sum / count;
            float y = chartBottom - chartHeight * (avg / max);
            linePaint.setColor(barColor);
            linePaint.setAlpha(110);
            linePaint.setStrokeWidth(dp(1));
            linePaint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(0, y, w, y, linePaint);
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
