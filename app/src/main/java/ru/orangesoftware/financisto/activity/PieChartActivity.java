package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.PieChartBinding;
import ru.orangesoftware.financisto.databinding.PieChartLegendItemBinding;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.Arrays;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.graph.PieChartView;

/**
 * Shows report units as a donut chart with a legend. Each slice is an income or expense amount,
 * as a share of all income and expense together.
 */
public class PieChartActivity extends BaseActivity {

    /** Five validated slice colors; see colors.xml. */
    private static final int MAX_SLICES = 5;

    private PieChartBinding binding;

    private static final String EXTRA_NAMES = "names";
    private static final String EXTRA_AMOUNTS = "amounts";

    public static Intent intent(Context context, String[] names, long[] amounts) {
        return new Intent(context, PieChartActivity.class)
                .putExtra(EXTRA_NAMES, names)
                .putExtra(EXTRA_AMOUNTS, amounts);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = PieChartBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());
        String[] names = getIntent().getStringArrayExtra(EXTRA_NAMES);
        long[] amounts = getIntent().getLongArrayExtra(EXTRA_AMOUNTS);
        if (names == null || amounts == null) {
            names = new String[0];
            amounts = new long[0];
        }

        double total = 0;
        for (long amount : amounts) {
            total += Math.abs(amount);
        }
        // largest first; past MAX_SLICES the smallest fold into one gray "Other" slice
        Integer[] order = new Integer[amounts.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        final long[] a = amounts;
        Arrays.sort(order, (x, y) -> Long.compare(Math.abs(a[y]), Math.abs(a[x])));
        int named = namedSlices(amounts.length);
        boolean hasOther = named < amounts.length;
        int[] palette = palette();
        int otherColor = getColor(R.color.chart_other);

        float[] values = new float[named + (hasOther ? 1 : 0)];
        int[] colors = new int[values.length];
        long other = 0;
        for (int k = 0; k < order.length; k++) {
            long amount = Math.abs(amounts[order[k]]);
            if (k < named) {
                values[k] = amount;
                colors[k] = palette[k];
            } else {
                other += amount;
            }
        }
        if (hasOther) {
            values[named] = other;
            colors[named] = otherColor;
        }
        PieChartView chart = binding.chart;
        chart.setGapColor(getColor(R.color.ui_background));
        chart.setData(values, colors);

        LinearLayout legend = binding.legend;
        LayoutInflater inflater = getLayoutInflater();
        for (int k = 0; k < order.length; k++) {
            int i = order[k];
            if (k == named) {
                String share = formatPercent(other, total);
                addLegendRow(inflater, legend, otherColor, getString(R.string.other), share, getColor(R.color.ui_text_secondary), false);
            }
            String share = formatShare(amounts[i], total);
            int shareColor = getColor(amounts[i] > 0 ? R.color.positive_amount : R.color.negative_amount);
            addLegendRow(inflater, legend, k < named ? colors[k] : 0, names[i], share, shareColor, k >= named);
        }
        // the legend below reads out every slice, so screen readers skip the drawing
        chart.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        binding.empty.setVisibility(amounts.length == 0 ? View.VISIBLE : View.GONE);
        chart.setVisibility(amounts.length == 0 ? View.GONE : View.VISIBLE);
    }

    private void addLegendRow(LayoutInflater inflater, LinearLayout legend, int color, String name, String share,
                              int shareColor, boolean inOther) {
        PieChartLegendItemBinding row = PieChartLegendItemBinding.inflate(inflater, legend, false);
        if (color != 0) {
            GradientDrawable swatch = new GradientDrawable();
            swatch.setShape(GradientDrawable.OVAL);
            swatch.setColor(color);
            row.swatch.setBackground(swatch);
        } else {
            // entries inside "Other" sit under its row, without a slice color of their own
            row.swatch.setVisibility(View.INVISIBLE);
        }
        if (inOther) {
            row.getRoot().setPaddingRelative(row.getRoot().getPaddingStart() * 2, 0, row.getRoot().getPaddingEnd(), 0);
            row.name.setTextColor(getColor(R.color.ui_text_secondary));
        }
        row.name.setText(name);
        row.share.setText(share);
        row.share.setTextColor(shareColor);
        // one focus stop per row for screen readers, reading the name then the share
        row.getRoot().setScreenReaderFocusable(true);
        legend.addView(row.getRoot());
    }

    /** All slices get a color when there are at most five; otherwise the four largest do. */
    static int namedSlices(int count) {
        return count <= MAX_SLICES ? count : MAX_SLICES - 1;
    }

    private int[] palette() {
        return new int[]{getColor(R.color.chart_series_1), getColor(R.color.chart_series_2), getColor(R.color.chart_series_3),
                getColor(R.color.chart_series_4), getColor(R.color.chart_series_5)};
    }

    static String formatPercent(long amount, double total) {
        NumberFormat format = NumberFormat.getPercentInstance();
        format.setMaximumFractionDigits(0);
        double share = total > 0 ? Math.abs(amount) / total : 0;
        return share > 0 && share < 0.01 ? "<" + format.format(0.01) : format.format(share);
    }

    static String formatShare(long amount, double total) {
        return (amount > 0 ? "+" : "\u2212") + formatPercent(amount, total);
    }

}
