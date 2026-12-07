package ru.orangesoftware.financisto.graph;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * A donut chart: one slice per value, drawn clockwise from the top in the given colors.
 */
public class PieChartView extends View {

    /** Degrees; a slice below this would hide under the gap lines. */
    static final float MIN_SWEEP = 3f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gapPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float[] values = new float[0];
    private int[] colors = new int[0];
    private float total;
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String centerLabel, centerValue;

    public PieChartView(Context context) {
        this(context, null);
    }

    public PieChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        gapPaint.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 500, false));
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    /** Text in the hole of the donut: a small label over a larger value, e.g. "Expenses" over the total. */
    public void setCenterText(String label, String value) {
        centerLabel = label;
        centerValue = value;
        invalidate();
    }

    public void setCenterTextColors(int valueColor, int labelColor) {
        valuePaint.setColor(valueColor);
        labelPaint.setColor(labelColor);
        invalidate();
    }

    /** Slices are separated by a 2dp line in this color, normally the surface behind the chart. */
    public void setGapColor(int color) {
        gapPaint.setColor(color);
        invalidate();
    }

    public void setData(float[] values, int[] colors) {
        this.values = values;
        this.colors = colors;
        total = 0;
        for (float v : values) {
            total += Math.abs(v);
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int maxHeight = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE : MeasureSpec.getSize(heightMeasureSpec);
        // square, but no taller than 45% of the screen or 300dp, so the legend starts in view below
        // the period and the Expenses / Income toggle
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        int cap = Math.min((int) (metrics.heightPixels * 0.45f), Math.round(300 * metrics.density));
        int size = Math.min(width, Math.min(maxHeight, cap));
        setMeasuredDimension(width, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (total <= 0) {
            return;
        }
        float w = getWidth() - getPaddingLeft() - getPaddingRight();
        float h = getHeight() - getPaddingTop() - getPaddingBottom();
        float diameter = Math.min(w, h);
        float stroke = diameter * 0.18f;
        paint.setStrokeWidth(stroke);
        float cx = getPaddingLeft() + w / 2f;
        float cy = getPaddingTop() + h / 2f;
        float r = (diameter - stroke) / 2f;
        oval.set(cx - r, cy - r, cx + r, cy + r);
        int slices = 0;
        for (float v : values) {
            if (v != 0) slices++;
        }
        float[] sweeps = sweeps(values, total, MIN_SWEEP);
        float start = -90f;
        for (int i = 0; i < values.length; i++) {
            if (sweeps[i] <= 0) {
                continue;
            }
            paint.setColor(colors[i % colors.length]);
            canvas.drawArc(oval, start, sweeps[i], false, paint);
            start += sweeps[i];
        }
        drawCenterText(canvas, cx, cy, r - stroke / 2f);
        if (slices > 1) {
            // a constant-width gap at each boundary, from the inner to the outer edge
            float inner = r - stroke / 2f, outer = r + stroke / 2f;
            start = -90f;
            for (float sweep : sweeps) {
                if (sweep <= 0) {
                    continue;
                }
                double a = Math.toRadians(start);
                float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                canvas.drawLine(cx + inner * cos, cy + inner * sin, cx + outer * cos, cy + outer * sin, gapPaint);
                start += sweep;
            }
        }
    }

    private void drawCenterText(Canvas canvas, float cx, float cy, float hole) {
        if (centerValue == null) {
            return;
        }
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        float maxWidth = hole * 1.6f;
        // the value as large as fits the hole, at most 24sp
        valuePaint.setTextSize(Math.min(sp(24, metrics), hole * 0.28f));
        float width = valuePaint.measureText(centerValue);
        if (width > maxWidth) {
            valuePaint.setTextSize(valuePaint.getTextSize() * maxWidth / width);
        }
        labelPaint.setTextSize(Math.min(sp(14, metrics), valuePaint.getTextSize() * 0.7f));
        float gap = labelPaint.getTextSize() * 0.4f;
        float labelHeight = centerLabel != null ? labelPaint.getTextSize() + gap : 0;
        float valueHeight = valuePaint.getTextSize();
        float top = cy - (labelHeight + valueHeight) / 2f;
        if (centerLabel != null) {
            canvas.drawText(centerLabel, cx, top + labelPaint.getTextSize() * 0.8f, labelPaint);
        }
        canvas.drawText(centerValue, cx, top + labelHeight + valueHeight * 0.8f, valuePaint);
    }

    /** Follows the nonlinear font scaling of Android 14 and later. */
    private static float sp(float value, android.util.DisplayMetrics metrics) {
        return android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, value, metrics);
    }

    /**
     * The angle of each slice. Every non-zero slice gets at least {@code min} degrees, so a tiny share
     * stays visible beside the gap lines; the larger slices shrink in proportion to make room.
     */
    static float[] sweeps(float[] values, float total, float min) {
        float[] sweeps = new float[values.length];
        int small = 0;
        float large = 0;
        for (int i = 0; i < values.length; i++) {
            float sweep = 360f * Math.abs(values[i]) / total;
            sweeps[i] = sweep;
            if (sweep > 0 && sweep < min) {
                small++;
            } else {
                large += sweep;
            }
        }
        if (small == 0 || large <= 0) {
            return sweeps;
        }
        float scale = (360f - small * min) / large;
        for (int i = 0; i < sweeps.length; i++) {
            if (sweeps[i] > 0) {
                sweeps[i] = sweeps[i] < min ? min : sweeps[i] * scale;
            }
        }
        return sweeps;
    }

}
