/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * 
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.ReportBinding;
import ru.orangesoftware.financisto.databinding.TotalTextBinding;

import android.app.ListActivity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.LayoutAnimationController;
import android.view.animation.TranslateAnimation;
import android.widget.ImageButton;
import android.widget.TextView;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import androidx.recyclerview.widget.RecyclerView;

import ru.orangesoftware.financisto.adapter.ItemLists;
import ru.orangesoftware.financisto.adapter.ReportAdapter;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper.ReportColumns;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.graph.GraphUnit;
import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.model.Total;
import ru.orangesoftware.financisto.report.IncomeExpense;
import ru.orangesoftware.financisto.report.PeriodReport;
import ru.orangesoftware.financisto.report.Report;
import ru.orangesoftware.financisto.report.ReportType;
import ru.orangesoftware.financisto.report.ReportData;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.Utils;

public class ReportActivity extends BaseActivity implements RefreshSupportedActivity {

    private ReportBinding binding;

    protected static final int FILTER_REQUEST = 1;

    public static final String FILTER_INCOME_EXPENSE = "FILTER_INCOME_EXPENSE";
    
	private DatabaseAdapter db;
	private RecyclerView listView;
	private ImageButton bFilter;
    private ImageButton bToggle;
    private Report currentReport;
	
	private WhereFilter filter = WhereFilter.empty();
    private boolean saveFilter = false;
    
    private IncomeExpense incomeExpenseState = IncomeExpense.BOTH;

    	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		binding = ReportBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
		setContentView(binding.getRoot());
		listView = binding.list;
		ItemLists.setUp(listView);
		ItemLists.showEmptyView(listView, binding.empty);

        db = new DatabaseAdapter(this);
		db.open();

		bFilter = binding.bFilter;

		bFilter.setOnClickListener(v -> {
            Intent intent = new Intent(ReportActivity.this, ReportFilterActivity.class);
            filter.toIntent(intent);
            startForResult(intent, FILTER_REQUEST);
        });

        bToggle = binding.bToggle;
        bToggle.setOnClickListener(v -> toggleIncomeExpense());

        ImageButton bPieChart = binding.bPieChart;
        bPieChart.setOnClickListener(v -> showPieChart());
        observeJobs();

		Intent intent = getIntent();
		if (intent != null) {
            currentReport = ReportsListFragment.createReport(this, db, intent.getExtras());
            filter = WhereFilter.fromIntent(intent);
            if (intent.hasExtra(FILTER_INCOME_EXPENSE)) {
                incomeExpenseState = IncomeExpense.valueOf(intent.getStringExtra(FILTER_INCOME_EXPENSE));
            }
            if (filter.isEmpty()) {
                loadPrefsFilter();
            }
			selectReport();
		}

        applyFilter();
        applyIncomeExpense();
        showOrRemoveTotals();
	}

    private SharedPreferences getPreferencesForReport() {
        return getSharedPreferences("ReportActivity_"+currentReport.reportType.name()+"_DEFAULT", 0);
    }

    private void toggleIncomeExpense() {
        IncomeExpense[] values = IncomeExpense.values();
        int nextIndex = incomeExpenseState.ordinal() + 1;
        incomeExpenseState = nextIndex < values.length ? values[nextIndex] : values[0];
        applyIncomeExpense();
        saveFilter();
        selectReport();
    }

    private void applyIncomeExpense() {
        String reportTitle = getString(currentReport.reportType.titleId);
        String incomeExpenseTitle = getString(incomeExpenseState.getTitleId());
        setTitle(reportTitle+" ("+incomeExpenseTitle+")");
        bToggle.setImageDrawable(getDrawable(incomeExpenseState.getIconId()));
        bToggle.setContentDescription(incomeExpenseTitle);
    }

    private static final String REPORT = "report";
    private static final String PIE_CHART = "pieChart";

    private void observeJobs() {
        Jobs jobs = Jobs.of(this);
        jobs.observe(REPORT, this, new JobListener<ReportData>() {
            @Override
            public void onRunning() {
                setBusy(true);
                binding.empty.setText(R.string.calculating);
            }

            @Override
            public void onSuccess(ReportData data) {
                showReport(data);
            }

            @Override
            public void onFinished() {
                setBusy(jobs.isRunning(PIE_CHART));
            }
        });
        jobs.observe(PIE_CHART, this, new JobListener<Intent>() {
            @Override
            public void onRunning() {
                setBusy(true);
            }

            @Override
            public void onSuccess(Intent intent) {
                startActivity(intent);
            }

            @Override
            public void onFinished() {
                setBusy(jobs.isRunning(REPORT));
            }
        });
    }

    private void showPieChart() {
        Report report = currentReport;
        WhereFilter filter = WhereFilter.copyOf(this.filter);
        String title = getString(report.reportType.titleId);
        // read on the UI thread, for the chart's header
        String period = binding.period.getVisibility() == View.VISIBLE ? binding.period.getText().toString() : null;
        boolean showIncome = incomeExpenseState == IncomeExpense.INCOME;
        Jobs.of(this).start(PIE_CHART, job -> {
            ReportData data = report.getReportForChart(job.db(), filter);
            assignReportIcons(job.db(), report, data);
            List<String> icons = new ArrayList<>();
            List<String> names = new ArrayList<>();
            List<Long> amounts = new ArrayList<>();
            for (GraphUnit unit : data.units) {
                addSlice(names, amounts, icons, unit, unit.getIncomeExpense().income);
                addSlice(names, amounts, icons, unit, unit.getIncomeExpense().expense);
            }
            long[] values = new long[amounts.size()];
            for (int i = 0; i < values.length; i++) {
                values[i] = amounts.get(i);
            }
            return PieChartActivity.intent(job.context(), title, period, report.getCurrency().id,
                    names.toArray(new String[0]), values, showIncome)
                    .putExtra(PieChartActivity.EXTRA_ICONS, icons.toArray(new String[0]));
        });
    }

    private static void addSlice(List<String> names, List<Long> amounts, List<String> icons, GraphUnit unit, BigDecimal amount) {
        long value = amount.longValue();
        if (value != 0) {
            names.add(unit.name);
            icons.add(unit.icon == null ? null : unit.icon.key());
            amounts.add(value);
        }
    }

    private void showOrRemoveTotals() {
        if (!currentReport.shouldDisplayTotal()) {
            TotalTextBinding.bind(binding.getRoot()).total.setVisibility(View.GONE);
        }
    }

    private void applyAnimationToListView() {
        AnimationSet set = new AnimationSet(true);

        Animation animation = new AlphaAnimation(0.0f, 1.0f);
        animation.setDuration(50);
        set.addAnimation(animation);

        animation = new TranslateAnimation(
            Animation.RELATIVE_TO_SELF, 0.0f,Animation.RELATIVE_TO_SELF, 0.0f,
            Animation.RELATIVE_TO_SELF, -1.0f, Animation.RELATIVE_TO_SELF, 0.0f
        );
        animation.setDuration(100);
        set.addAnimation(animation);

        LayoutAnimationController controller = new LayoutAnimationController(set, 0.5f);
        listView.setLayoutAnimation(controller);
    }

	private void onListItemClick(long id) {
		if (currentReport != null) {
			Intent intent = currentReport.createActivityIntent(this, db, WhereFilter.copyOf(filter), id);
			startActivity(intent);
		}
	}

	private void selectReport() {
        Report report = currentReport;
        // set here, not in the job: the pie chart job reads it too
        report.setIncomeExpense(incomeExpenseState);
        WhereFilter filter = WhereFilter.copyOf(this.filter);
        Jobs.of(this).start(REPORT, job -> {
            ReportData data = report.getReport(job.db(), filter);
            assignReportIcons(job.db(), report, data);
            return data;
        });
	}

    private void showReport(ReportData data) {
        displayTotal(data.total);
        binding.empty.setText(R.string.empty_report);
        ReportAdapter adapter = new ReportAdapter(this, data.units);
        adapter.setOnItemClickListener((view, position, id) -> onListItemClick(id));
        listView.setAdapter(adapter);
        ItemLists.showEmptyView(listView, binding.empty);
        applyAnimationToListView();
    }

    private void applyFilter() {
        TextView tv = binding.period;
        if (currentReport instanceof PeriodReport) {
            disableFilter();
            tv.setVisibility(View.GONE);
        } else {
            Criteria c = filter.get(ReportColumns.DATETIME);
            if (c != null) {
                tv.setText(DateUtils.formatDateRange(this, c.getLongValue1(), c.getLongValue2(),
                        DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH));
            } else {
                tv.setText(R.string.no_filter);
            }
            enableFilter();
            tv.setVisibility(View.VISIBLE);
        }
    }

    protected void disableFilter() {
        bFilter.setEnabled(false);
        //bFilter.setImageResource(R.drawable.ic_menu_filter_off);
    }

    protected void enableFilter() {
        bFilter.setEnabled(true);
        FilterState.updateFilterColor(this, filter, bFilter);
    }

    @Override
	protected void onDestroy() {
		db.close();
		super.onDestroy();
	}

	@Override
	public void recreateCursor() {
		selectReport();
	}

    @Override
    public void integrityCheck() {
    }

    @Override
	protected void onResult(int requestCode, int resultCode, Intent data) {
		if (requestCode == FILTER_REQUEST) {
			if (resultCode == RESULT_FIRST_USER) {
				filter.clear();
                saveFilter();
                selectReport();
			} else if (resultCode == RESULT_OK) {
                filter = WhereFilter.fromIntent(data);
                saveFilter();
                selectReport();
			}
		}
	}

    private void saveFilter() {
        if (saveFilter) {
            SharedPreferences preferences = getPreferencesForReport();
            filter.toSharedPreferences(preferences);
            SharedPreferences.Editor editor = preferences.edit();
            editor.putString(FILTER_INCOME_EXPENSE, incomeExpenseState.name());
            editor.apply();
        }
        applyFilter();
    }

    private void loadPrefsFilter() {
        SharedPreferences preferences = getPreferencesForReport();
        filter = WhereFilter.fromSharedPreferences(preferences);
        incomeExpenseState = IncomeExpense.valueOf(preferences.getString(FILTER_INCOME_EXPENSE, IncomeExpense.BOTH.name()));
        saveFilter = true;
    }

    private void displayTotal(Total total) {
        // a report without a total still says when a rate is missing
        boolean display = currentReport.shouldDisplayTotal() || total.isError();
        TextView totalText = TotalTextBinding.bind(binding.getRoot()).total;
        totalText.setVisibility(display ? View.VISIBLE : View.GONE);
        if (display) {
            Utils u = new Utils(this);
            u.setTotal(totalText, total);
        }
    }

    private static void assignReportIcons(DatabaseAdapter db, Report source, ReportData data) {
        android.util.LongSparseArray<EntityIcon> icons;
        if (source.reportType == ReportType.BY_CATEGORY || source.reportType == ReportType.BY_SUB_CATEGORY) {
            icons = EntityIcon.categories(db);
        } else if (source.reportType == ReportType.BY_PROJECT) {
            icons = new android.util.LongSparseArray<>();
            for (Project project : db.getAllProjectsList(false)) icons.put(project.id, EntityIcon.project(project));
        } else {
            return;
        }
        for (GraphUnit unit : data.units) unit.icon = icons.get(unit.id);
    }

}
