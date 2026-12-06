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

import ru.orangesoftware.financisto.databinding.DateFilterBinding;
import ru.orangesoftware.financisto.databinding.FilterPeriodSelectBinding;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemSelectedListener;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.Spinner;
import android.widget.TimePicker;

import androidx.appcompat.app.AppCompatDialog;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.datetime.Period;
import ru.orangesoftware.financisto.datetime.PeriodType;
import ru.orangesoftware.financisto.filter.DateTimeCriteria;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.utils.MyPreferences;

import static ru.orangesoftware.financisto.datetime.DateUtils.is24HourFormat;
import static ru.orangesoftware.financisto.utils.EnumUtils.createSpinnerAdapter;

public class DateFilterActivity extends BaseActivity {

	private DateFilterBinding binding;
	
	public static final String EXTRA_FILTER_PERIOD_TYPE = "filter_period_type";
	public static final String EXTRA_FILTER_PERIOD_FROM = "filter_period_from";
	public static final String EXTRA_FILTER_PERIOD_TO = "filter_period_to";
	public static final String EXTRA_FILTER_DONT_SHOW_NO_FILTER = "filter_dont_show_no_filter";
    public static final String EXTRA_FILTER_SHOW_PLANNER = "filter_show_planner";

	private ZonedDateTime cFrom = ZonedDateTime.now(DateUtils.zone());
	private ZonedDateTime cTo = ZonedDateTime.now(DateUtils.zone());
	
	private Spinner spinnerPeriodType;
	private Button buttonPeriodFrom;
	private Button buttonPeriodTo;
	
	private DateTimeFormatter df;
    private PeriodType[] periods = PeriodType.allRegular();

		@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		binding = DateFilterBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
		setContentView(binding.getRoot());

		df = DateUtils.getShortDateFormat(this);

        Intent intent = getIntent();
        setCorrectPeriods(intent);
        createPeriodsSpinner();

		buttonPeriodFrom = binding.bPeriodFrom;
		buttonPeriodFrom.setOnClickListener(v -> showPeriodDialog(1));
		buttonPeriodTo = binding.bPeriodTo;
		buttonPeriodTo.setOnClickListener(v -> showPeriodDialog(2));
		
		Button bOk = binding.buttons.bOK;
		bOk.setOnClickListener(v -> {
            Intent data = new Intent();
            PeriodType period = periods[spinnerPeriodType.getSelectedItemPosition()];
            data.putExtra(EXTRA_FILTER_PERIOD_TYPE, period.name());
            data.putExtra(EXTRA_FILTER_PERIOD_FROM, cFrom.toInstant().toEpochMilli());
            data.putExtra(EXTRA_FILTER_PERIOD_TO, cTo.toInstant().toEpochMilli());
            setResult(RESULT_OK, data);
            finish();
        });
		
		Button bCancel = binding.buttons.bCancel;
		bCancel.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });
		
		Button bNoFilter = binding.bNoFilter;
		bNoFilter.setOnClickListener(v -> {
            setResult(RESULT_FIRST_USER);
            finish();
        });

		if (intent == null) {
			reset();
		} else {
			WhereFilter filter = WhereFilter.fromIntent(intent);
			DateTimeCriteria c = (DateTimeCriteria)filter.get(BlotterFilter.DATETIME);
			if (c != null) {
				if (c.getPeriod() == null || c.getPeriod().type == PeriodType.CUSTOM) {
					selectPeriod(c.getLongValue1(), c.getLongValue2());					
				} else {
					selectPeriod(c.getPeriod());
				}
				
			}
			if (intent.getBooleanExtra(EXTRA_FILTER_DONT_SHOW_NO_FILTER, false)) {
				bNoFilter.setVisibility(View.GONE);
			}
		}
	}

    private void setCorrectPeriods(Intent intent) {
        if (intent != null && intent.getBooleanExtra(EXTRA_FILTER_SHOW_PLANNER, false)) {
            periods = PeriodType.allPlanner();
        }
    }

    private void createPeriodsSpinner() {
        spinnerPeriodType = binding.period;
        spinnerPeriodType.setAdapter(createSpinnerAdapter(this, periods));
        spinnerPeriodType.setOnItemSelectedListener(new OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                PeriodType period = periods[position];
                if (period == PeriodType.CUSTOM) {
                    selectCustom();
                } else {
                    selectPeriod(period);
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> arg0) {
            }
        });
    }

    private void selectPeriod(Period p) {
		spinnerPeriodType.setSelection(indexOf(p.type));
	}

	private void selectPeriod(long from, long to) {
		cFrom = DateUtils.toZonedDateTime(from);
		cTo = DateUtils.toZonedDateTime(to);
		spinnerPeriodType.setSelection(indexOf(PeriodType.CUSTOM));
	}

    private int indexOf(PeriodType type) {
        for (int i = 0; i < periods.length; i++) {
            if (periods[i] == type) {
                return i;
            }
        }
        return 0;
    }

	private void showPeriodDialog(final int id) {
		final AppCompatDialog d = new AppCompatDialog(this, R.style.AppTheme_Dialog);
		d.setCancelable(true);
		d.setTitle(id == 1 ? R.string.period_from : R.string.period_to);
		FilterPeriodSelectBinding picker = FilterPeriodSelectBinding.inflate(d.getLayoutInflater(), d.findViewById(android.R.id.content), false);
		d.setContentView(picker.getRoot());
		Button bOk = picker.buttons.bOK;
		bOk.setOnClickListener(v -> {
            ZonedDateTime selected = getDialogResult(picker, id == 1 ? cFrom : cTo);
            if (id == 1) {
                cFrom = selected;
            } else {
                cTo = selected;
            }
            updateDate();
            d.dismiss();
        });
		Button bCancel = picker.buttons.bCancel;
		bCancel.setOnClickListener(v -> d.cancel());
		prepareDialog(picker, id == 1 ? cFrom : cTo);
		d.show();
	}

	private void prepareDialog(FilterPeriodSelectBinding picker, ZonedDateTime c) {
		DatePicker dp = picker.date;
		dp.init(c.getYear(), c.getMonthValue() - 1, c.getDayOfMonth(), null);
		TimePicker tp = picker.time;
        tp.setIs24HourView(is24HourFormat(this));
        tp.setHour(c.getHour());
		tp.setMinute(c.getMinute());
	}

	/** The picked date and time; seconds and milliseconds are kept from the current value. */
	private ZonedDateTime getDialogResult(FilterPeriodSelectBinding picker, ZonedDateTime current) {
		DatePicker dp = picker.date;
		TimePicker tp = picker.time;
		return current.with(LocalDate.of(dp.getYear(), dp.getMonth() + 1, dp.getDayOfMonth()))
				.withHour(tp.getHour())
				.withMinute(tp.getMinute());
	}

	private void enableButtons() {
		buttonPeriodFrom.setEnabled(true);
		buttonPeriodTo.setEnabled(true);
	}

	private void disableButtons() {
		buttonPeriodFrom.setEnabled(false);
		buttonPeriodTo.setEnabled(false);
	}

	private void updateDate(Period p) {
		cFrom = DateUtils.toZonedDateTime(p.start);
		cTo = DateUtils.toZonedDateTime(p.end);
		updateDate();
	}
	
	private void updateDate() {
		buttonPeriodFrom.setText(df.format(cFrom));
		buttonPeriodTo.setText(df.format(cTo));
	}

    private void selectPeriod(PeriodType periodType) {
        disableButtons();
        updateDate(periodType.calculatePeriod());
    }

	protected void selectCustom() {
		updateDate();
		enableButtons();				
	}

	private void reset() {
		spinnerPeriodType.setSelection(0);		
	}

}
