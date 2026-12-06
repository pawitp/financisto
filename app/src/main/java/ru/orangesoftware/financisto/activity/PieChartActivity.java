package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.PieChartBinding;
import ru.orangesoftware.financisto.databinding.PieChartLegendItemBinding;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.graph.PieChartView;

/**
 * Shows report units as a donut chart with a legend. Each slice is an income or expense amount,
 * as a share of all income and expense together.
 */
public class PieChartActivity extends BaseActivity {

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

        int[] colors = generateColors(amounts.length);
        float[] values = new float[amounts.length];
        double total = 0;
        for (int i = 0; i < amounts.length; i++) {
            values[i] = Math.abs(amounts[i]);
            total += values[i];
        }
        PieChartView chart = binding.chart;
        chart.setData(values, colors);

        LinearLayout legend = binding.legend;
        LayoutInflater inflater = getLayoutInflater();
        StringBuilder description = new StringBuilder();
        for (int i = 0; i < amounts.length; i++) {
            PieChartLegendItemBinding row = PieChartLegendItemBinding.inflate(inflater, legend, false);
            GradientDrawable swatch = new GradientDrawable();
            swatch.setShape(GradientDrawable.OVAL);
            swatch.setColor(colors[i]);
            row.swatch.setBackground(swatch);
            row.name.setText(names[i]);
            TextView share = row.share;
            String percent = formatShare(amounts[i], total);
            share.setText(percent);
            share.setTextColor(getColor(amounts[i] > 0 ? R.color.positive_amount : R.color.negative_amount));
            legend.addView(row.getRoot());
            description.append(names[i]).append(' ').append(percent).append(". ");
        }
        chart.setContentDescription(description);
        binding.empty.setVisibility(amounts.length == 0 ? View.VISIBLE : View.GONE);
        chart.setVisibility(amounts.length == 0 ? View.GONE : View.VISIBLE);
    }

    static String formatShare(long amount, double total) {
        double percent = total > 0 ? 100.0 * Math.abs(amount) / total : 0;
        String sign = amount > 0 ? "+" : "−";
        return percent < 1 && percent > 0
                ? sign + "<1%"
                : sign + String.format(Locale.getDefault(), "%.0f%%", percent);
    }

    static int[] generateColors(int n) {
        int[] colors = new int[n];
        for (int i = 0; i < n; i++) {
            colors[i] = Color.HSVToColor(new float[]{360f * i / n, .65f, .85f});
        }
        return colors;
    }

}
