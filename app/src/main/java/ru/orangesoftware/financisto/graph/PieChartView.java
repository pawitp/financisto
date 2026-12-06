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

    private static final float GAP_DEGREES = 1.5f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float[] values = new float[0];
    private int[] colors = new int[0];
    private float total;

    public PieChartView(Context context) {
        this(context, null);
    }

    public PieChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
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
        // square, but no taller than 60% of the screen so the legend stays in view
        int size = Math.min(width, Math.min(maxHeight, (int) (getResources().getDisplayMetrics().heightPixels * 0.6f)));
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
        float gap = slices > 1 ? GAP_DEGREES : 0;
        float start = -90f;
        for (int i = 0; i < values.length; i++) {
            float sweep = 360f * Math.abs(values[i]) / total;
            if (sweep <= 0) {
                continue;
            }
            paint.setColor(colors[i % colors.length]);
            // keep tiny slices visible instead of letting the gap swallow them
            float drawn = Math.max(sweep - gap, Math.min(sweep, 0.5f));
            canvas.drawArc(oval, start + (sweep - drawn) / 2f, drawn, false, paint);
            start += sweep;
        }
    }

}
