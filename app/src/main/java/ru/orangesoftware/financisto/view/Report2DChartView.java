package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Parcelable;
import android.text.format.DateFormat;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import java.text.NumberFormat;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.graph.Report2DPoint;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.utils.Utils;

/**
 * Monthly totals of one account, category or project as columns from a zero baseline, with round
 * ticks on the y-axis and the monthly average as a dashed line.
 * <p>
 * An account keeps its signs: money in rises in the positive colour, money out hangs below zero in
 * the negative colour. A category or project is turned so that its main direction (the sign of its
 * sum) rises in the series colour, and the months that went the other way, such as a refund, hang
 * below in grey.
 * <p>
 * Tapping or dragging picks a month: a band behind its column with the month and its amount at the
 * top, and its axis label (if it has one) in bold. The latest month is picked to start with.
 */
public class Report2DChartView extends View {

    private static final int MAX_TICKS = 5;

    private final float dp;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint();
    private final Paint baselinePaint = new Paint();
    private final Paint meanPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monthPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint yearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint calloutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final int seriesColor;
    private final int otherColor;
    private final int positiveColor;
    private final int negativeColor;
    private final int textColor;
    private final int secondaryColor;

    private final DateTimeFormatter shortMonth;
    private final DateTimeFormatter longMonth;
    private final DateTimeFormatter shortMonthYear;

    private final Path barPath = new Path();
    private final RectF rect = new RectF();
    private final float[] upRadii = new float[8];
    private final float[] downRadii = new float[8];

    private List<Report2DPoint> points;
    private Currency currency;
    private double[] values = new double[0];
    private double mean;
    private double sign = 1;
    private boolean byMainDirection;
    private int selected = -1;

    // layout and scale, worked out when the data or the size changes
    private boolean laidOut;
    private float plotLeft;
    private float plotRight;
    private float plotTop;
    private float plotBottom;
    private double lo;
    private double hi;
    private double step;
    private double firstTick;
    private String[] tickLabels = new String[0];
    private String meanLabel = "";
    private String[] monthLabels = new String[0];
    private int labelEvery = 1;

    public Report2DChartView(Context context) {
        this(context, null);
    }

    public Report2DChartView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public Report2DChartView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        dp = getResources().getDisplayMetrics().density;
        float sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1, getResources().getDisplayMetrics());
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        shortMonth = DateTimeFormatter.ofPattern("LLL", locale);
        longMonth = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "LLLLyyyy"), locale);
        shortMonthYear = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "LLLyyyy"), locale);

        seriesColor = context.getColor(R.color.chart_series_1);
        otherColor = context.getColor(R.color.chart_other);
        positiveColor = context.getColor(R.color.positive_amount);
        negativeColor = context.getColor(R.color.negative_amount);
        textColor = context.getColor(R.color.ui_text);
        secondaryColor = context.getColor(R.color.ui_text_secondary);
        int tertiary = context.getColor(R.color.ui_text_tertiary);

        gridPaint.setColor(context.getColor(R.color.ui_button));
        gridPaint.setStrokeWidth(1);
        baselinePaint.setColor(context.getColor(R.color.ui_text_disabled));
        baselinePaint.setStrokeWidth(Math.max(1, dp));

        meanPaint.setColor(secondaryColor);
        meanPaint.setStyle(Paint.Style.STROKE);
        meanPaint.setStrokeWidth(1.5f * dp);
        meanPaint.setPathEffect(new DashPathEffect(new float[]{6 * dp, 4 * dp}, 0));

        bandPaint.setColor(context.getColor(R.color.chart_selection));

        tickPaint.setColor(tertiary);
        tickPaint.setTextSize(11 * sp);
        tickPaint.setTextAlign(Align.RIGHT);

        monthPaint.setTextSize(12 * sp);
        monthPaint.setTextAlign(Align.CENTER);

        yearPaint.setColor(tertiary);
        yearPaint.setTextSize(11 * sp);
        yearPaint.setTextAlign(Align.CENTER);

        valuePaint.setColor(textColor);
        valuePaint.setTextSize(13 * sp);
        valuePaint.setTypeface(Typeface.DEFAULT_BOLD);
        valuePaint.setTextAlign(Align.CENTER);

        calloutPaint.setColor(secondaryColor);
        calloutPaint.setTextSize(11 * sp);
        calloutPaint.setTextAlign(Align.CENTER);

        pillPaint.setColor(secondaryColor);
        pillTextPaint.setColor(context.getColor(R.color.ui_background));
        pillTextPaint.setTextSize(11 * sp);
        pillTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
        pillTextPaint.setTextAlign(Align.CENTER);
    }

    /**
     * @param points          one point per month, oldest first
     * @param currency        currency of the amounts
     * @param mean            the monthly average to mark, signed like the points
     * @param byMainDirection true for a category or project: turn the chart so that the sign of
     *                        the sum rises; false for an account, whose signs stay
     */
    public void setData(List<Report2DPoint> points, Currency currency, double mean, boolean byMainDirection) {
        this.points = points;
        this.currency = currency;
        this.byMainDirection = byMainDirection;
        int n = points == null ? 0 : points.size();
        double sum = 0;
        values = new double[n];
        for (int i = 0; i < n; i++) {
            values[i] = points.get(i).getPointData().getValue();
            sum += values[i];
        }
        sign = byMainDirection && sum < 0 ? -1 : 1;
        for (int i = 0; i < n; i++) values[i] *= sign;
        this.mean = mean * sign;
        monthLabels = new String[n];
        for (int i = 0; i < n; i++) monthLabels[i] = shortMonth.format(points.get(i).getPointData().getMonth());
        selected = n - 1;
        updateDescription();
        layoutChart();
        invalidate();
    }

    /**
     * The factor the chart applies to the amounts given to {@link #setData}: -1 when it shows them
     * turned over, so that totals beside the chart can match it.
     */
    public double getSign() {
        return sign;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutChart();
    }

    /** Plot area, scale (as many ticks as the height allows) and labels, so that onDraw only draws. */
    private void layoutChart() {
        int n = values.length;
        laidOut = false;
        if (n == 0 || getWidth() == 0 || getHeight() == 0) return;

        Paint.FontMetrics value = valuePaint.getFontMetrics();
        Paint.FontMetrics month = monthPaint.getFontMetrics();
        Paint.FontMetrics year = yearPaint.getFontMetrics();
        Paint.FontMetrics callout = calloutPaint.getFontMetrics();
        plotTop = getPaddingTop() + 6 * dp + (callout.descent - callout.ascent) + 2 * dp
                + (value.descent - value.ascent) + 12 * dp;
        plotBottom = getHeight() - getPaddingBottom()
                - (month.descent - month.ascent) - (year.descent - year.ascent) - 14 * dp;
        if (plotBottom - plotTop < 8 * dp) return;

        double min = 0, max = 0;
        for (double v : values) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        // the data's extent with zero and a little headroom; round ticks inside it, as many as fit
        if (max == min) max = min + 100; // nothing to show: one unit of the currency
        double pad = (max - min) * 0.05;
        lo = min < 0 ? min - pad : 0;
        hi = max > 0 ? max + pad : 0;
        Paint.FontMetrics tick = tickPaint.getFontMetrics();
        float minGap = 2.5f * (tick.descent - tick.ascent);
        int ticks = Math.max(1, Math.min(MAX_TICKS, (int) ((plotBottom - plotTop) / minGap)));
        step = niceStep((hi - lo) / ticks);
        firstTick = Math.ceil(lo / step) * step;

        // labels in whole units, thousands (K) or millions (M), with as many decimals as the step needs
        double top = Math.max(Math.abs(lo), Math.abs(hi)) / 100;
        double divisor = top >= 1_000_000 ? 1_000_000 : top >= 10_000 ? 1_000 : 1;
        String suffix = divisor == 1_000_000 ? "M" : divisor == 1_000 ? "K" : "";
        // the currency's own separators, as in the amounts beside the chart
        NumberFormat format = (NumberFormat) currency.getFormat().clone();
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(decimals(step / 100 / divisor));
        int count = (int) Math.floor((hi - firstTick) / step + 1e-9) + 1;
        tickLabels = new String[count];
        float gutter = 0;
        for (int i = 0; i < count; i++) {
            tickLabels[i] = format.format((firstTick + i * step) / 100 / divisor) + suffix;
            gutter = Math.max(gutter, tickPaint.measureText(tickLabels[i]));
        }
        format.setMaximumFractionDigits(Math.max(decimals(step / 100 / divisor), divisor == 1 ? 0 : 1));
        meanLabel = format.format(mean / 100 / divisor) + suffix;
        gutter = Math.max(gutter, pillTextPaint.measureText(meanLabel) + 10 * dp);

        plotLeft = getPaddingLeft() + 12 * dp + gutter + 8 * dp;
        plotRight = getWidth() - getPaddingRight() - 12 * dp;
        if (plotRight - plotLeft < n) return;

        // month labels: every k-th from the latest, as many as fit
        float slot = (plotRight - plotLeft) / n;
        float widest = 0;
        monthPaint.setTypeface(Typeface.DEFAULT_BOLD);
        for (String label : monthLabels) widest = Math.max(widest, monthPaint.measureText(label));
        labelEvery = Math.max(1, (int) Math.ceil((widest + 8 * dp) / slot));
        laidOut = true;
    }

    /** The nearest of 1, 2, 2.5 or 5 times a power of ten, in whole currency units at least. */
    private static double niceStep(double raw) {
        double units = Math.max(raw / 100, 1);
        double magnitude = Math.pow(10, Math.floor(Math.log10(units)));
        double f = units / magnitude;
        double nice = f < 1.5 ? 1 : f < 2.25 ? 2 : f < 3.5 ? 2.5 : f < 7.5 ? 5 : 10;
        if (nice == 2.5 && magnitude < 10) nice = 2; // no half units
        return nice * magnitude * 100;
    }

    /** Decimals needed to write multiples of the step exactly, at most two. */
    private static int decimals(double step) {
        for (int d = 0; d < 2; d++) {
            double scaled = step * Math.pow(10, d);
            if (Math.abs(scaled - Math.round(scaled)) < 1e-6) return d;
        }
        return 2;
    }

    private float yOf(double value) {
        return (float) (plotBottom - (value - lo) / (hi - lo) * (plotBottom - plotTop));
    }

    private int barColor(double v) {
        if (!byMainDirection) return v > 0 ? positiveColor : negativeColor;
        return v > 0 ? seriesColor : otherColor;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!laidOut) return;
        int n = values.length;
        float slot = (plotRight - plotLeft) / n;
        float barWidth = Math.min(24 * dp, slot * 0.6f);
        float bandTop = getPaddingTop();

        // the picked month: a band behind its column
        if (selected >= 0) {
            float cx = plotLeft + slot * (selected + 0.5f);
            float half = Math.max(barWidth / 2 + 4 * dp, Math.min(slot / 2 - dp, barWidth));
            rect.set(cx - half, bandTop, cx + half, plotBottom);
            canvas.drawRoundRect(rect, 6 * dp, 6 * dp, bandPaint);
        }

        // grid and ticks; zero is the baseline. Ticks give way to the average's pill.
        Paint.FontMetrics tick = tickPaint.getFontMetrics();
        float tickHalf = (tick.descent - tick.ascent) / 2;
        float pillHalf = tickHalf + 3 * dp;
        float meanY = yOf(mean);
        for (int i = 0; i < tickLabels.length; i++) {
            double v = firstTick + i * step;
            float y = yOf(v);
            if (Math.abs(v) >= step / 2) canvas.drawLine(plotLeft, y, plotRight, y, gridPaint);
            if (Math.abs(y - meanY) >= pillHalf + tickHalf) {
                canvas.drawText(tickLabels[i], plotLeft - 8 * dp, y - (tick.ascent + tick.descent) / 2, tickPaint);
            }
        }

        // columns, rounded at the data end and square on the baseline, at least 1dp tall
        float zeroY = yOf(0);
        float radius = Math.min(4 * dp, barWidth / 2);
        for (int i = 0; i < n; i++) {
            double v = values[i];
            if (v == 0) continue;
            float cx = plotLeft + slot * (i + 0.5f);
            float y = yOf(v);
            if (Math.abs(zeroY - y) < dp) y = v > 0 ? zeroY - dp : zeroY + dp;
            rect.set(cx - barWidth / 2, Math.min(y, zeroY), cx + barWidth / 2, Math.max(y, zeroY));
            float r = Math.min(radius, rect.height());
            float[] radii = v > 0 ? upRadii : downRadii;
            for (int c = 0; c < 8; c++) radii[c] = (v > 0) == (c < 4) ? r : 0;
            barPaint.setColor(barColor(v));
            barPath.reset();
            barPath.addRoundRect(rect, radii, Path.Direction.CW);
            canvas.drawPath(barPath, barPaint);
        }
        canvas.drawLine(plotLeft, zeroY, plotRight, zeroY, baselinePaint);

        // monthly average: dashed line, its value in a pill on the axis
        canvas.drawLine(plotLeft, meanY, plotRight, meanY, meanPaint);
        float pillWidth = pillTextPaint.measureText(meanLabel) + 10 * dp;
        rect.set(plotLeft - 4 * dp - pillWidth, meanY - pillHalf, plotLeft - 4 * dp, meanY + pillHalf);
        canvas.drawRoundRect(rect, pillHalf, pillHalf, pillPaint);
        Paint.FontMetrics pill = pillTextPaint.getFontMetrics();
        canvas.drawText(meanLabel, rect.centerX(), meanY - (pill.ascent + pill.descent) / 2, pillTextPaint);

        // month labels, fixed whatever is picked: every k-th from the latest, the picked one in bold;
        // the year under the first label and wherever it changes
        Paint.FontMetrics month = monthPaint.getFontMetrics();
        Paint.FontMetrics year = yearPaint.getFontMetrics();
        float monthY = plotBottom + 6 * dp - month.ascent;
        float yearY = monthY + month.descent - year.ascent;
        int lastYear = -1;
        for (int i = 0; i < n; i++) {
            if ((n - 1 - i) % labelEvery != 0) continue;
            float cx = plotLeft + slot * (i + 0.5f);
            monthPaint.setTypeface(i == selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            monthPaint.setColor(i == selected ? textColor : secondaryColor);
            canvas.drawText(monthLabels[i], cx, monthY, monthPaint);
            int y = points.get(i).getPointData().getMonth().getYear();
            if (y != lastYear) {
                canvas.drawText(Integer.toString(y), cx, yearY, yearPaint);
                lastYear = y;
            }
        }

        // the picked month and its amount at the top of its band, kept inside the view
        if (selected >= 0) {
            String name = shortMonthYear.format(points.get(selected).getPointData().getMonth());
            String text = Utils.amountToString(currency, Math.round(values[selected]));
            float cx = plotLeft + slot * (selected + 0.5f);
            float half = Math.max(valuePaint.measureText(text), calloutPaint.measureText(name)) / 2;
            cx = Math.max(half + 4 * dp, Math.min(getWidth() - half - 4 * dp, cx));
            Paint.FontMetrics callout = calloutPaint.getFontMetrics();
            float nameY = bandTop + 6 * dp - callout.ascent;
            canvas.drawText(name, cx, nameY, calloutPaint);
            canvas.drawText(text, cx, nameY + callout.descent + 2 * dp - valuePaint.getFontMetrics().ascent, valuePaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int n = values.length;
        if (n == 0 || !laidOut) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            getParent().requestDisallowInterceptTouchEvent(true);
            float slot = (plotRight - plotLeft) / n;
            int i = (int) Math.floor((event.getX() - plotLeft) / slot);
            i = Math.max(0, Math.min(n - 1, i));
            if (i != selected) {
                selected = i;
                updateDescription();
                invalidate();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) performClick();
        return action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
    }

    /** Keeps the picked month across a recreation; the activity sets the same data again first. */
    @Override
    protected Parcelable onSaveInstanceState() {
        Bundle state = new Bundle();
        state.putParcelable("super", super.onSaveInstanceState());
        state.putInt("selected", selected);
        state.putInt("count", values.length);
        return state;
    }

    @Override
    protected void onRestoreInstanceState(Parcelable state) {
        if (!(state instanceof Bundle bundle)) {
            super.onRestoreInstanceState(state);
            return;
        }
        super.onRestoreInstanceState(bundle.getParcelable("super", Parcelable.class));
        int picked = bundle.getInt("selected", -1);
        if (bundle.getInt("count") == values.length && picked >= 0 && picked < values.length && picked != selected) {
            selected = picked;
            updateDescription();
            invalidate();
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void updateDescription() {
        if (selected < 0 || points == null) {
            setContentDescription(null);
            return;
        }
        YearMonth m = points.get(selected).getPointData().getMonth();
        setContentDescription(longMonth.format(m) + ", " + Utils.amountToString(currency, Math.round(values[selected])));
    }

}
