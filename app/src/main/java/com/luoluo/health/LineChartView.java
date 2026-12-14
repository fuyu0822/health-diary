package com.luoluo.health;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;

/** 体重趋势：一条折线加圆点，只标首尾和最高最低，不堆东西。 */
public class LineChartView extends View {

    private float[] values = new float[0];
    private String[] labels = new String[0];

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public LineChartView(Context context) {
        super(context);
    }

    public LineChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public void setData(float[] values, String[] labels) {
        this.values = values == null ? new float[0] : values;
        this.labels = labels == null ? new String[0] : labels;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = values.length;
        if (n == 0) return;

        int color = Appearance.color(getContext(), R.attr.colorPrimaryText);
        int sub = Appearance.color(getContext(), R.attr.colorOnSurfaceVariant);

        float w = getWidth();
        float h = getHeight();
        float pad = dp(16);
        float top = dp(18);
        float bottom = h - dp(22);
        if (bottom <= top) return;

        float min = values[0], max = values[0];
        for (float v : values) {
            if (v < min) min = v;
            if (v > max) max = v;
        }
        if (max - min < 1f) {
            max += 0.5f;
            min -= 0.5f;
        }

        // 三条淡淡的横线做参照
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(dp(1));
        line.setColor(sub);
        line.setAlpha(40);
        for (int i = 0; i <= 2; i++) {
            float y = top + (bottom - top) * i / 2f;
            canvas.drawLine(pad, y, w - pad, y, line);
        }

        float step = n == 1 ? 0 : (w - pad * 2) / (n - 1);
        path.reset();
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = n == 1 ? w / 2f : pad + step * i;
            ys[i] = bottom - (bottom - top) * (values[i] - min) / (max - min);
            if (i == 0) path.moveTo(xs[i], ys[i]);
            else path.lineTo(xs[i], ys[i]);
        }

        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(dp(2));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(color);
        line.setAlpha(255);
        canvas.drawPath(path, line);

        fill.setColor(color);
        for (int i = 0; i < n; i++) {
            canvas.drawCircle(xs[i], ys[i], dp(n > 20 ? 2 : 3), fill);
        }

        // 只标最后一个数和它的日期，够看就行
        text.setColor(sub);
        text.setTextSize(sp(12));
        text.setTextAlign(Paint.Align.CENTER);
        if (labels.length == n) {
            canvas.drawText(labels[0], xs[0], h - dp(4), text);
            if (n > 1) canvas.drawText(labels[n - 1], xs[n - 1], h - dp(4), text);
        }
        text.setColor(Appearance.color(getContext(), R.attr.colorOnSurface));
        text.setTextSize(sp(14));
        canvas.drawText(String.format(java.util.Locale.CHINA, "%.1f", values[n - 1]),
                Math.min(xs[n - 1], w - dp(28)), Math.max(ys[n - 1] - dp(10), dp(14)), text);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
