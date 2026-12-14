package com.luoluo.health;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

/**
 * 开屏动画，2.5 秒。
 * 一条竖轴从中心向两端长出来，外圈细圆画一整圈，三条彩色轨道依次浮现，
 * 轨道上的小点慢慢走，中心一颗金色光点像呼吸一样起伏；
 * 下面衬线标题逐字浮现，最后是日期和「欢迎回来，××」。
 */
public class SplashView extends View {

    public static final long TOTAL = 2500;

    private static final long T_AXIS = 500;      // 轴线长出来
    private static final long T_CIRCLE = 700;    // 外圈画满
    private static final long T_ORBIT = 400;     // 每条轨道浮现
    private static final long T_TITLE = 1200;    // 标题开始
    private static final long T_SUB = 1500;      // 副标题
    private static final long T_LINE = 1900;     // 日期和欢迎语

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private long elapsed;
    private String title = "";
    private String subtitle = "";
    private String footer = "";
    private String[] labels = new String[0];
    private ValueAnimator animator;

    public SplashView(Context context) {
        super(context);
    }

    public SplashView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public void setTexts(String title, String subtitle, String footer, String[] labels) {
        this.title = title == null ? "" : title;
        this.subtitle = subtitle == null ? "" : subtitle;
        this.footer = footer == null ? "" : footer;
        this.labels = labels == null ? new String[0] : labels;
    }

    public void play(Runnable onEnd) {
        animator = ValueAnimator.ofFloat(0f, TOTAL);
        animator.setDuration(TOTAL);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(v -> {
            elapsed = (long) (float) v.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                elapsed = TOTAL;
                invalidate();
                if (onEnd != null) post(onEnd);
            }
        });
        animator.start();
    }

    public void stop() {
        if (animator != null) animator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w / 2f;
        float cy = h * 0.38f;
        float t = elapsed;

        int ink = Appearance.color(getContext(), R.attr.colorOnSurface);
        int sub = Appearance.color(getContext(), R.attr.colorOnSurfaceVariant);
        int accent = Appearance.color(getContext(), R.attr.colorPrimary);
        int accentText = Appearance.color(getContext(), R.attr.colorPrimaryText);

        float outerR = dp(86);   // 不能叫 R，会把资源类 R 遮住

        // ---- 竖轴：从中心向两端长出来 ----
        float axisP = easeOut(clamp(t / (float) T_AXIS));
        if (axisP > 0) {
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(dp(1));
            line.setColor(sub);
            line.setAlpha((int) (150 * axisP));
            float half = dp(118) * axisP;
            canvas.drawLine(cx, cy - half, cx, cy + half, line);

            fill.setColor(sub);
            fill.setAlpha((int) (220 * axisP));
            canvas.drawCircle(cx, cy - dp(118), dp(2.5f), fill);
            canvas.drawCircle(cx, cy + dp(118), dp(2.5f), fill);
        }

        // ---- 外圈：画一整圈 ----
        float circleP = easeInOut(clamp(t / (float) T_CIRCLE));
        if (circleP > 0) {
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(dp(1));
            line.setColor(sub);
            line.setAlpha(70);
            oval.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR);
            canvas.drawArc(oval, -90, 360 * circleP, false, line);
        }

        // ---- 三条轨道 + 轨道上的小点：颜色跟着当前配色走 ----
        drawOrbit(canvas, cx, cy, outerR, dp(22), 62f, accentText, 0, 1.2f, t);
        drawOrbit(canvas, cx, cy, outerR, dp(26), -8f, accent, 1, 0.9f, t);
        drawOrbit(canvas, cx, cy, outerR, dp(34), 18f, sub, 2, 0.7f, t);

        // ---- 中心：光点，像呼吸 ----
        float appear = clamp((t - 300) / 400f);
        if (appear > 0) {
            float breath = (float) Math.sin(t / 1200f * Math.PI * 2);
            fill.setColor(accent);
            fill.setAlpha((int) (60 * appear));
            canvas.drawCircle(cx, cy, dp(12 + 3 * breath), fill);
            fill.setAlpha((int) (255 * appear));
            canvas.drawCircle(cx, cy, dp(4.5f), fill);
        }

        // ---- 轨道旁的小字 ----
        drawLabels(canvas, cx, cy, t, sub);

        // ---- 标题：衬线，逐字浮现 ----
        float titleY = cy + dp(168);
        if (t >= T_TITLE && !title.isEmpty()) {
            text.setTypeface(Typeface.SERIF);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(sp(30));
            text.setFakeBoldText(true);
            float p = (t - T_TITLE) / 500f * title.length();
            float charWidth = text.measureText(title) / title.length();
            float startX = cx - text.measureText(title) / 2f;
            for (int i = 0; i < title.length(); i++) {
                float a = clamp(p - i);
                text.setColor(ink);
                text.setAlpha((int) (255 * a));
                canvas.drawText(String.valueOf(title.charAt(i)),
                        startX + charWidth * i + charWidth / 2f,
                        titleY + dp(6) * (1 - a), text);
            }
        }

        // ---- 副标题 ----
        if (t >= T_SUB && !subtitle.isEmpty()) {
            float a = clamp((t - T_SUB) / 400f);
            text.setTypeface(Typeface.SANS_SERIF);
            text.setFakeBoldText(false);
            text.setTextSize(sp(11));
            text.setLetterSpacing(0.22f);
            text.setColor(sub);
            text.setAlpha((int) (255 * a));
            canvas.drawText(subtitle, cx, titleY + dp(26), text);
            text.setLetterSpacing(0f);
        }

        // ---- 日期 + 欢迎语 ----
        if (t >= T_LINE && !footer.isEmpty()) {
            float a = clamp((t - T_LINE) / 500f);
            text.setTypeface(Typeface.SANS_SERIF);
            text.setFakeBoldText(false);
            text.setTextSize(sp(17));
            text.setColor(ink);
            text.setAlpha((int) (255 * a));
            canvas.drawText(footer, cx, titleY + dp(74) + dp(6) * (1 - a), text);
        }
    }

    private void drawOrbit(Canvas canvas, float cx, float cy, float rx, float ry,
                           float rotate, int color, int index, float speed, float t) {
        float start = 200 + index * 120;
        float p = clamp((t - start) / (float) T_ORBIT);
        if (p <= 0) return;

        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotate + 4f * (t / TOTAL));   // 整段只慢慢转 4 度

        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(dp(index == 2 ? 1f : 1.5f));
        line.setColor(color);
        line.setAlpha((int) ((index == 2 ? 150 : 230) * p));
        oval.set(-rx, -ry, rx, ry);
        canvas.drawOval(oval, line);

        // 轨道上的小点
        double theta = index * 2.1 + (t / TOTAL) * Math.PI * 2 * speed;
        float dx = (float) (rx * Math.cos(theta));
        float dy = (float) (ry * Math.sin(theta));
        fill.setColor(color);
        fill.setAlpha((int) (255 * p));
        canvas.drawCircle(dx, dy, dp(3), fill);

        canvas.restore();
    }

    private void drawLabels(Canvas canvas, float cx, float cy, float t, int sub) {
        if (labels.length == 0) return;
        float[] xs = {-0.80f, 0.74f, -1.04f, 0.96f, 0.36f};
        float[] ys = {-0.54f, -0.44f, 0.18f, 0.24f, 0.90f};
        text.setTypeface(Typeface.SANS_SERIF);
        text.setFakeBoldText(false);
        text.setTextSize(sp(11));
        text.setTextAlign(Paint.Align.CENTER);

        for (int i = 0; i < labels.length && i < xs.length; i++) {
            float a = clamp((t - (700 + i * 90)) / 400f);
            if (a <= 0) continue;
            float x = cx + dp(96) * xs[i];
            float y = cy + dp(96) * ys[i];
            fill.setColor(sub);
            fill.setAlpha((int) (200 * a));
            canvas.drawCircle(x - dp(16), y - dp(4), dp(1.5f), fill);
            text.setColor(sub);
            text.setAlpha((int) (230 * a));
            canvas.drawText(labels[i], x, y, text);
        }
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static float easeOut(float t) {
        return 1 - (float) Math.pow(1 - t, 3);
    }

    private static float easeInOut(float t) {
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
