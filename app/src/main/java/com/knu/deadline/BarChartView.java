package com.knu.deadline;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

/**
 * 요일별 공부 시간 등을 보여주는 간단한 막대 그래프.
 * 외부 라이브러리 없이 Canvas로 직접 그린다.
 */
public class BarChartView extends View {
    private float[] values = new float[0];   // 분 단위
    private String[] labels = new String[0];
    private int highlight = -1;              // 강조할 막대 (오늘 등)

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int colorBar, colorHighlight, colorEmpty;
    private final float density;

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        colorBar = ContextCompat.getColor(context, R.color.bar_gray);
        colorHighlight = ContextCompat.getColor(context, R.color.knu_blue);
        colorEmpty = ContextCompat.getColor(context, R.color.divider);
        labelPaint.setColor(ContextCompat.getColor(context, R.color.text_sub));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
        valuePaint.setColor(ContextCompat.getColor(context, R.color.text_sub));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTextSize(10 * getResources().getDisplayMetrics().scaledDensity);
    }

    /**
     * @param values    막대 값 (분)
     * @param labels    막대 아래 글자, null 이면 글자 없이 막대만 (홈 화면 미니 그래프)
     * @param highlight 파란색으로 강조할 막대 번호, 없으면 -1
     */
    public void setData(float[] values, @Nullable String[] labels, int highlight) {
        this.values = values;
        this.labels = labels == null ? new String[0] : labels;
        this.highlight = highlight;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = values.length;
        if (n == 0) return;

        boolean showText = labels.length == n;
        float labelArea = showText ? 22 * density : 0;
        float valueArea = showText ? 16 * density : 0;
        float w = getWidth() - getPaddingLeft() - getPaddingRight();
        float h = getHeight() - getPaddingTop() - getPaddingBottom() - labelArea - valueArea;
        float left = getPaddingLeft();
        float top = getPaddingTop() + valueArea;

        float max = 0;
        for (float v : values) max = Math.max(max, v);

        float slot = w / n;
        float barW = Math.min(slot * 0.5f, 22 * density);
        float radius = barW / 2;
        float minH = 4 * density; // 0분이어도 자리 표시

        for (int i = 0; i < n; i++) {
            float cx = left + slot * i + slot / 2;
            float barH = max <= 0 ? minH : Math.max(minH, h * values[i] / max);
            rect.set(cx - barW / 2, top + h - barH, cx + barW / 2, top + h);
            barPaint.setColor(values[i] <= 0 ? colorEmpty : (i == highlight ? colorHighlight : colorBar));
            canvas.drawRoundRect(rect, radius, radius, barPaint);

            if (showText) {
                canvas.drawText(labels[i], cx, top + h + labelArea - 5 * density, labelPaint);
                if (values[i] > 0) {
                    canvas.drawText(shortMinutes(values[i]), cx, rect.top - 4 * density, valuePaint);
                }
            }
        }
    }

    private static String shortMinutes(float minutes) {
        int m = Math.round(minutes);
        if (m < 60) return m + "분";
        float h = m / 60f;
        return (h == Math.floor(h) ? String.valueOf((int) h) : String.format(java.util.Locale.US, "%.1f", h)) + "h";
    }
}
