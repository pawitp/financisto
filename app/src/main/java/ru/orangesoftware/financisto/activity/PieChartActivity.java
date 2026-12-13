package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.icons.EntityIcon;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import androidx.core.view.ViewCompat;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.PieChartBinding;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.databinding.PieChartLegendItemBinding;
import ru.orangesoftware.financisto.graph.PieChartView;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.utils.CurrencyCache;
import ru.orangesoftware.financisto.utils.Utils;

/**
 * Shows report units as a donut chart with a legend, for expenses or for income: each is its own
 * whole, so a share reads as "of all expenses" or "of all income". The legend gives each slice's
 * amount and share, and the total is in the middle of the donut.
 */
public class PieChartActivity extends BaseActivity {

    /** Five validated slice colors; see colors.xml. */
    private static final int MAX_SLICES = 5;

    static final String EXTRA_ICONS = "icons";
    private static final String EXTRA_NAMES = "names";
    private static final String EXTRA_AMOUNTS = "amounts";
    private static final String EXTRA_CURRENCY_ID = "currency_id";
    private static final String EXTRA_TITLE = "title";
    private static final String EXTRA_PERIOD = "period";
    private static final String EXTRA_SHOW_INCOME = "show_income";
    private static final String STATE_SHOW_INCOME = "show_income";
    private static final String STATE_OTHER_EXPANDED = "other_expanded";

    private PieChartBinding binding;
    private String[] names;
    private String[] icons;
    private long[] amounts;
    private Currency currency;
    private boolean showIncome;
    private boolean otherExpanded;

    public static Intent intent(Context context, String[] names, long[] amounts) {
        return new Intent(context, PieChartActivity.class)
                .putExtra(EXTRA_NAMES, names)
                .putExtra(EXTRA_AMOUNTS, amounts);
    }

    /**
     * @param amounts    income is positive, expenses negative
     * @param showIncome open on income rather than expenses
     */
    public static Intent intent(Context context, String title, String period, long currencyId,
                                String[] names, long[] amounts, boolean showIncome) {
        return intent(context, names, amounts)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_PERIOD, period)
                .putExtra(EXTRA_CURRENCY_ID, currencyId)
                .putExtra(EXTRA_SHOW_INCOME, showIncome);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = PieChartBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());
        Intent intent = getIntent();
        names = intent.getStringArrayExtra(EXTRA_NAMES);
        icons = intent.getStringArrayExtra(EXTRA_ICONS);
        amounts = intent.getLongArrayExtra(EXTRA_AMOUNTS);
        if (names == null || amounts == null) {
            names = new String[0];
            amounts = new long[0];
        }
        currency = currency(intent.getLongExtra(EXTRA_CURRENCY_ID, 0));
        String title = intent.getStringExtra(EXTRA_TITLE);
        if (title != null) {
            setTitle(title);
        }
        String period = intent.getStringExtra(EXTRA_PERIOD);
        binding.period.setText(period);
        binding.period.setVisibility(period != null ? View.VISIBLE : View.GONE);

        boolean hasIncome = false, hasExpenses = false;
        for (long amount : amounts) {
            hasIncome |= amount > 0;
            hasExpenses |= amount < 0;
        }
        if (savedInstanceState != null) {
            showIncome = savedInstanceState.getBoolean(STATE_SHOW_INCOME);
            otherExpanded = savedInstanceState.getBoolean(STATE_OTHER_EXPANDED);
        } else {
            showIncome = hasIncome && (intent.getBooleanExtra(EXTRA_SHOW_INCOME, false) || !hasExpenses);
        }
        binding.income.setEnabled(hasIncome);
        binding.expenses.setEnabled(hasExpenses);
        binding.kind.setVisibility(hasIncome || hasExpenses ? View.VISIBLE : View.GONE);
        binding.kind.check(showIncome ? R.id.income : R.id.expenses);
        markChecked();
        binding.kind.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            markChecked();
            if (isChecked) {
                showIncome = checkedId == R.id.income;
                otherExpanded = false;
                render();
            }
        });
        binding.chart.setGapColor(getColor(R.color.ui_background));
        binding.chart.setCenterTextColors(getColor(R.color.ui_text), getColor(R.color.ui_text_secondary));
        render();
    }

    /** The cache is filled by MainActivity, which may not have run when this screen is restored. */
    private Currency currency(long id) {
        Currency c = CurrencyCache.getCurrencyOrEmpty(id);
        if (c == Currency.EMPTY && id > 0) {
            DatabaseAdapter db = new DatabaseAdapter(this);
            db.open();
            try {
                CurrencyCache.initialize(db);
            } finally {
                db.close();
            }
            c = CurrencyCache.getCurrencyOrEmpty(id);
        }
        return c;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_SHOW_INCOME, showIncome);
        outState.putBoolean(STATE_OTHER_EXPANDED, otherExpanded);
    }

    /** A check mark on the chosen side, so the choice doesn't rest on a faint fill alone. */
    private void markChecked() {
        binding.expenses.setIconResource(showIncomeChecked() ? 0 : R.drawable.ic_check);
        binding.income.setIconResource(showIncomeChecked() ? R.drawable.ic_check : 0);
    }

    private boolean showIncomeChecked() {
        return binding.kind.getCheckedButtonId() == R.id.income;
    }

    private void render() {
        // the chosen side only, largest first; past MAX_SLICES the smallest fold into one gray "Other"
        List<Integer> order = new ArrayList<>();
        long total = 0;
        for (int i = 0; i < amounts.length; i++) {
            if (showIncome ? amounts[i] > 0 : amounts[i] < 0) {
                order.add(i);
                total += Math.abs(amounts[i]);
            }
        }
        order.sort((x, y) -> Long.compare(Math.abs(amounts[y]), Math.abs(amounts[x])));
        int named = namedSlices(order.size());
        boolean hasOther = named < order.size();
        int[] palette = palette();
        int otherColor = getColor(R.color.chart_other);

        float[] values = new float[named + (hasOther ? 1 : 0)];
        int[] colors = new int[values.length];
        long other = 0;
        for (int k = 0; k < order.size(); k++) {
            long amount = Math.abs(amounts[order.get(k)]);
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
        chart.setData(values, colors);
        String label = getString(showIncome ? R.string.report_income_expense_income : R.string.report_income_expense_expense);
        String totalText = Utils.amountToString(currency, total);
        chart.setCenterText(label, totalText);
        // the legend reads out each slice; the chart itself only says what it adds up to
        chart.setContentDescription(label + ", " + totalText);

        LinearLayout legend = binding.legend;
        legend.removeAllViews();
        LayoutInflater inflater = getLayoutInflater();
        List<View> otherEntries = new ArrayList<>();
        PieChartLegendItemBinding otherRow = null;
        for (int k = 0; k < order.size(); k++) {
            int i = order.get(k);
            if (k == named) {
                otherRow = addLegendRow(inflater, legend, otherColor, getString(R.string.other), other, total, false);
            }
            PieChartLegendItemBinding row = addLegendRow(inflater, legend, k < named ? colors[k] : 0,
                    names[i], Math.abs(amounts[i]), total, k >= named);
            if (icons != null && i < icons.length) {
                EntityIcon.bind(row.name, EntityIcon.resolve(icons[i], null));
            }
            if (k >= named) {
                otherEntries.add(row.getRoot());
            }
        }
        if (otherRow != null) {
            setUpOtherRow(otherRow, otherEntries);
        }
        boolean empty = order.isEmpty();
        binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        chart.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    /** "Other" opens and closes to list the entries it holds; closed at first. */
    private void setUpOtherRow(PieChartLegendItemBinding row, List<View> entries) {
        row.expand.setVisibility(View.VISIBLE);
        row.expand.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.ui_icon)));
        View root = row.getRoot();
        root.setBackgroundResource(resolveSelectableBackground());
        Runnable apply = () -> {
            for (View entry : entries) {
                entry.setVisibility(otherExpanded ? View.VISIBLE : View.GONE);
            }
            row.expand.setRotation(otherExpanded ? 180 : 0);
            ViewCompat.setStateDescription(root, getString(otherExpanded ? R.string.expanded : R.string.collapsed));
        };
        root.setOnClickListener(v -> {
            otherExpanded = !otherExpanded;
            apply.run();
        });
        apply.run();
    }

    private int resolveSelectableBackground() {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return value.resourceId;
    }

    private PieChartLegendItemBinding addLegendRow(LayoutInflater inflater, LinearLayout legend, int color, String name,
                                                   long amount, long total, boolean inOther) {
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
            row.name.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            row.name.setTextColor(getColor(R.color.ui_text_secondary));
            row.amount.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            row.amount.setTextColor(getColor(R.color.ui_text_secondary));
        }
        row.name.setText(name);
        row.amount.setText(Utils.amountToString(currency, amount));
        row.share.setText(formatPercent(amount, total));
        // one focus stop per row for screen readers: name, amount, then share
        row.getRoot().setScreenReaderFocusable(true);
        legend.addView(row.getRoot());
        return row;
    }

    /** All slices get a color when there are at most five; otherwise the four largest do. */
    static int namedSlices(int count) {
        return count <= MAX_SLICES ? count : MAX_SLICES - 1;
    }

    private int[] palette() {
        return new int[]{getColor(R.color.chart_series_1), getColor(R.color.chart_series_2), getColor(R.color.chart_series_3),
                getColor(R.color.chart_series_4), getColor(R.color.chart_series_5)};
    }

    /**
     * A share in whole percents, with one decimal below 1% and "<0.1%" below that, and one decimal
     * above 99% so that a share that is not the whole never reads 100%.
     */
    static String formatPercent(long amount, double total) {
        NumberFormat format = NumberFormat.getPercentInstance();
        double share = total > 0 ? Math.abs(amount) / total : 0;
        if (share > 0 && share < 0.001) {
            format.setMinimumFractionDigits(1);
            return "<" + format.format(0.001);
        }
        // (0.95% and up rounds to a whole 1%)
        if (share > 0 && share < 0.0095 || share > 0.99 && share < 1) {
            format.setMinimumFractionDigits(1);
            format.setMaximumFractionDigits(1);
        } else {
            format.setMaximumFractionDigits(0);
        }
        if (share > 0.999 && share < 1) {
            return ">" + format.format(0.999);
        }
        return format.format(share);
    }

}
