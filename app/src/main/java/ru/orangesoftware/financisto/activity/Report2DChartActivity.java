package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.icons.EntityIcon;

import ru.orangesoftware.financisto.databinding.Report2dBinding;
import android.app.Activity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;

import androidx.annotation.NonNull;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.ImageButton;
import android.widget.TextView;

import java.time.YearMonth;
import java.util.Collection;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.graph.Report2DChart;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.TotalError;
import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.model.ReportDataByPeriod;
import ru.orangesoftware.financisto.report.AccountByPeriodReport;
import ru.orangesoftware.financisto.report.CategoryByPeriodReport;
import ru.orangesoftware.financisto.report.ProjectByPeriodReport;
import ru.orangesoftware.financisto.report.ReportType;
import ru.orangesoftware.financisto.utils.CurrencyCache;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.Utils;
import ru.orangesoftware.financisto.view.Report2DChartView;

/**
 * Activity to display 2D Reports.
 *
 * @author Abdsandryk
 */
public class Report2DChartActivity extends BaseActivity {

    private Report2dBinding binding;

    // activity result identifier to get results back
    public static final int REPORT_PREFERENCES = 1;

    private static final String STATE_PERIOD = "period";
    private static final String STATE_FILTER = "filter";
    private static final String STATE_INITIAL_PREFS = "initial_prefs";

    // Data to display
    private Report2DChart reportData;
    private DatabaseAdapter db;

    private int selectedPeriod;
    private Currency currency;
    private YearMonth startPeriod;
    private ReportType reportType;

    // array of string report preferences to identify changes
    String[] initialPrefs;

    // boolean to check if preferred currency is set
    private boolean prefCurNotSet = false;
    // boolean to check if preferred period is set
    private boolean prefPerNotSet = false;

        /**
     * Called when the activity is first created.
     */
    @Override
    public void onCreate(Bundle savedInstanceState) {
        // initialize activity
        super.onCreate(savedInstanceState);
        binding = Report2dBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());

        // get report type
        Intent intent = getIntent();
        if (intent != null) {
            reportType = ReportType.valueOf(intent.getStringExtra(Report2DChart.REPORT_TYPE));
        }
        init(savedInstanceState);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PERIOD, selectedPeriod);
        if (reportData != null) outState.putLong(STATE_FILTER, reportData.getFilterId());
        if (initialPrefs != null) outState.putStringArray(STATE_INITIAL_PREFS, initialPrefs);
    }

    /**
     * Initialize activity. After a recreation (a rotation, say) it shows the same account, category
     * or project and period as before, without the notices about the preferences again.
     */
    private void init(Bundle savedInstanceState) {
        boolean restoring = savedInstanceState != null;
        // database adapter to query data
        db = new DatabaseAdapter(this);
        db.open();

        // get report preferences to display chart
        // Reference Currency
        currency = getReferenceCurrency();
        // Period of Reference
        int periodLength = getPeriodOfReference();
        if (restoring) periodLength = savedInstanceState.getInt(STATE_PERIOD, periodLength - 3) + 3;
        selectedPeriod = periodLength - 3;
        if (restoring) initialPrefs = savedInstanceState.getStringArray(STATE_INITIAL_PREFS);

        // check report preferences for reference month different of current month
        setStartPeriod(periodLength);

        boolean built = false;
        switch (reportType) {
            case BY_ACCOUNT_BY_PERIOD:
                reportData = new AccountByPeriodReport(this, db, startPeriod, periodLength, currency);
                break;
            case BY_CATEGORY_BY_PERIOD:
                reportData = new CategoryByPeriodReport(this, db, startPeriod, periodLength, currency);
                break;
            case BY_PROJECT_BY_PERIOD:
                reportData = new ProjectByPeriodReport(this, db, startPeriod, periodLength, currency);
                break;
        }

        if (reportData.hasFilter()) {
            if (restoring) reportData.showFilter(savedInstanceState.getLong(STATE_FILTER, -1));
            refreshView();
            built = true;
        } else {
            //  There is no <location, project or category> available for filtering data.
            if (!restoring) alertNoFilter(reportData.getNoFilterMessage(this));
            adjustLabels();
        }

        // an account's chart is in the account's own currency, so the reference currency does not matter there
        boolean currencyNotSet = prefCurNotSet && reportType != ReportType.BY_ACCOUNT_BY_PERIOD;
        if (built && !restoring && (currencyNotSet || prefPerNotSet)) {
            alertPreferencesNotSet(currencyNotSet, prefPerNotSet);
        }

        // previous filter button
        ImageButton bPrevious = binding.btFilterPrevious;
        bPrevious.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View arg0) {
                if (reportData.previousFilter()) {
                    refreshView();
                }
            }
        });

        // next filter button
        ImageButton bNext = binding.btFilterNext;
        bNext.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View arg0) {
                if (reportData.nextFilter()) {
                    refreshView();
                }
            }
        });

        // prefs
        ImageButton bPrefs = binding.btPreferences;
        bPrefs.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View arg0) {
                showPreferences();
            }
        });

        // period length
        binding.reportPeriod.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View arg0) {
                // pop up options to choose the period
                changePeriodLength();
            }
        });
        binding.reportPeriod.setFocusable(true);

    }

    /**
     * Display a message when preferences not set to alert the use of default values.
     *
     * @param isCurrency Inform if currency is not set on report preferences.
     * @param isPeriod   Inform if period is not set on report preferences.
     */
    private void alertPreferencesNotSet(boolean isCurrency, boolean isPeriod) {
        // display message: preferences not set
        String message = "";
        if (isCurrency) {
            if (isPeriod) {
                // neither currency neither period is set
                message = getResources().getString(R.string.report_preferences_not_set);
            } else {
                // only currency not set
                message = getResources().getString(R.string.currency_not_set);
            }
        } else {
            if (isPeriod) {
                // only period not set
                message = getResources().getString(R.string.period_not_set);
            }
        }
        MaterialAlertDialogBuilder dlgAlert = new MaterialAlertDialogBuilder(this);
        dlgAlert.setMessage(message);
        dlgAlert.setTitle(R.string.reports);
        dlgAlert.setPositiveButton(R.string.ok, null);
        dlgAlert.setCancelable(true);
        dlgAlert.create().show();
    }

    /**
     * Alert message to warn that there is no filter available (no category, no project, no account or no location)
     *
     * @param message Message warning the lack of filters by report type.
     */
    private void alertNoFilter(String message) {
        MaterialAlertDialogBuilder dlgAlert = new MaterialAlertDialogBuilder(this);
        dlgAlert.setMessage(message);
        dlgAlert.setTitle(R.string.reports);
        dlgAlert.setPositiveButton(R.string.ok, null);
        dlgAlert.setCancelable(true);
        dlgAlert.create().show();
    }

    /**
     * Display a list of period length options to redefine period, rebuild data and refresh view.
     */
    private void changePeriodLength() {
        // the period changes only on OK; a tapped choice is forgotten on Back or a rotation
        final int[] chosen = {selectedPeriod};
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.period)
                .setPositiveButton(R.string.ok, (dialog, which) -> {
                    int previousPeriod = selectedPeriod;
                    selectedPeriod = chosen[0];
                    processPeriodLengthChange(previousPeriod, true);
                })
                .setSingleChoiceItems(reportData.getPeriodStrings(this), selectedPeriod, (dialog, which) -> chosen[0] = which)
                .show();
    }

    /**
     * Process the period length change
     *
     * @param previousPeriod The selected period length before changing
     * @param refresh        True if requires refresh, false if refresh will be processed later
     */
    private void processPeriodLengthChange(int previousPeriod, boolean refresh) {
        if (previousPeriod != selectedPeriod) {
            reportData.changePeriodLength(reportData.getPeriodOptions()[selectedPeriod]);
            setStartPeriod(reportData.getPeriodOptions()[selectedPeriod]);
            reportData.changeStartPeriod(startPeriod);
            if (refresh) refreshView();
        }
    }

    /**
     * Update the view reflecting data changes
     */
    private void refreshView() {
        boolean hasData = reportData.hasDataToPlot();
        binding.reportEmpty.setVisibility(hasData ? View.GONE : View.VISIBLE);
        binding.report2dChart.setVisibility(hasData ? View.VISIBLE : View.GONE);
        binding.reportSummary.setVisibility(hasData ? View.VISIBLE : View.GONE);
        showRateError(reportData.getDataBuilder() == null ? null : reportData.getDataBuilder().getRateError());
        if (hasData) {
            double mean = monthlyMean();
            binding.report2dChart.setData(reportData.getPoints(), reportData.getCurrency(), mean,
                    reportType != ReportType.BY_ACCOUNT_BY_PERIOD);
            fillStatistics(mean, binding.report2dChart.getSign());
        }
        adjustLabels();
    }

    /**
     * Adjust labels after changing report parameters
     */
    private void adjustLabels() {
        // Filter name
        binding.reportFilterName.setText(reportData.getFilterName());
        EntityIcon.bind(binding.reportFilterName, reportData.getFilterIcon());
        // Period
        binding.reportPeriod.setText(reportData.getPeriodLengthString(this));
    }

    /** Says which amount was left out for want of an exchange rate, if any was. */
    private void showRateError(TotalError error) {
        binding.reportRateError.setVisibility(error == null ? View.GONE : View.VISIBLE);
        if (error == null) return;
        binding.reportRateError.setText(getString(R.string.report_rate_missing, error.currency.name,
                reportData.getCurrency().name, DateUtils.format(DateUtils.getShortDateFormat(this), error.datetime)));
    }

    /** The monthly average, over every month or only those with entries as the report preferences say. */
    private double monthlyMean() {
        ReportDataByPeriod data = reportData.getDataBuilder();
        return MyPreferences.considerNullResultsInReport(this) ? data.getMean() : data.getMeanExcludingNulls();
    }

    /** Total and monthly average over the period, turned like the chart (see {@link Report2DChartView}). */
    private void fillStatistics(double mean, double sign) {
        Currency c = reportData.getCurrency();
        binding.reportSumResult.setText(figure(R.string.report_period_total,
                Utils.amountToString(c, Math.round(reportData.getDataBuilder().getSum() * sign))));
        binding.reportMeanResult.setText(figure(R.string.report_monthly_average,
                Utils.amountToString(c, Math.round(mean * sign))));
    }

    /** The amount large and bold, the words around it small and secondary. */
    private CharSequence figure(int format, String amount) {
        String text = getString(format, amount);
        SpannableString figure = new SpannableString(text);
        figure.setSpan(new ForegroundColorSpan(getColor(R.color.ui_text_secondary)), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int start = text.indexOf(amount);
        if (start >= 0) {
            int end = start + amount.length();
            figure.setSpan(new ForegroundColorSpan(getColor(R.color.ui_text)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            figure.setSpan(new AbsoluteSizeSpan(22, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            figure.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return figure;
    }

    /**
     * Gets the reference currency registered on preferences or, if not registered, gets the default currency.
     *
     * @return The currency registered as a reference to display chart reports or the default currency if not configured yet.
     */
    private Currency getReferenceCurrency() {
        Currency c = MyPreferences.getReferenceCurrency(this);
        if (c == null) {
            prefCurNotSet = true;
            Collection<Currency> currencies = CurrencyCache.getAllCurrencies();
            if (currencies != null && currencies.size() > 0) {
                for (Currency currency : currencies) {
                    if (currency.isDefault) {
                        c = currency;
                        break;
                    }
                }
                if (c == null) {
                    c = getNewDefaultCurrency();
                }
            } else {
                c = getNewDefaultCurrency();
            }
        }
        return c;
    }

    /**
     * Gets default currency when currency is not set in report preferences.
     *
     * @return Default currency
     */
    private Currency getNewDefaultCurrency() {
        return db.getHomeCurrency();
    }

    private void showPreferences() {
        // save preferences status before call report preferences activity
        initialPrefs = MyPreferences.getReportPreferences(this);
        // call report preferences activity asking for result when closed
        Intent intent = new Intent(this, ReportPreferencesActivity.class);
        startForResult(intent, REPORT_PREFERENCES);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        // See which child activity is calling us back.
        if (initialPrefs != null) {
            boolean changed = preferencesChanged(initialPrefs, MyPreferences.getReportPreferences(this));
            if (changed) {
                // rebuild data
                reportData.rebuild(this, db, startPeriod, reportData.getPeriodOptions()[selectedPeriod], currency);
                refreshView();
            }
        }
    }

    /**
     * Check if preferences changed
     *
     * @param initial Preferences status before call Report Preferences Activity.
     * @param actual  Current preferences status.
     * @return True if preferences changed, false otherwise.
     */
    private boolean preferencesChanged(String[] initial, String[] actual) {
        boolean changed = false;
        // general report preferences
        // 0 reference currency
        if (!initial[0].equals(actual[0])) {
            // set reference currency
            currency = getReferenceCurrency();
            changed = true;
        }
        // 1 period of reference
        if (!initial[1].equals(actual[1])) {
            // change period length to the one set in report preferences
            int refPeriodLength = getPeriodOfReference();
            int previousPeriod = selectedPeriod;
            selectedPeriod = refPeriodLength - 3;
            processPeriodLengthChange(previousPeriod, false);
            changed = true;
        }
        // 2 reference month
        if (!initial[2].equals(actual[2])) {
            setStartPeriod(reportData.getPeriodOptions()[selectedPeriod]);
            changed = true;
        }
        // 3 consider nulls in statistics (affects statistics only > recalculate)
        if (!initial[3].equals(actual[3])) {
            // affects statistics only - recalculate
            changed = true;
        }
        // 4 include <no filter> (rebuild will regenerate the filter Ids list)
        if (!initial[4].equals(actual[4])) {
            // the change will be processed in rebuild
            changed = true;
        }

        if (reportType == ReportType.BY_CATEGORY_BY_PERIOD) {
            // include sub categories in list (rebuild will regenerate the filter Ids list)
            if (!initial[5].equals(actual[5])) {
                // the change will be processed in rebuild
                changed = true;
            }
            // add sub categories result to root categories result (affects statistics only > recalculate)
            if (!initial[6].equals(actual[6])) changed = true;
        }
        return changed;
    }

    /**
     * Set the start period based on given period length and reference month registered in report preferences.
     * Start period = Reference Month - periodLength months
     *
     * @param periodLength The number of months to be represented in the 2D report.
     */
    private void setStartPeriod(int periodLength) {
        int refMonth = MyPreferences.getReferenceMonth(this);
        // move to start period (reference month - <periodLength> months)
        startPeriod = YearMonth.now().plusMonths(refMonth).minusMonths(periodLength - 1);
    }

    /**
     * Get the period of reference set in report preferences.
     *
     * @return The number of months to be represented in the 2D report.
     */
    private int getPeriodOfReference() {
        int periodLength = MyPreferences.getPeriodOfReference(this);
        if (periodLength == 0) {
            periodLength = ReportDataByPeriod.DEFAULT_PERIOD;
            prefPerNotSet = true;
        }
        return periodLength;
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

}
