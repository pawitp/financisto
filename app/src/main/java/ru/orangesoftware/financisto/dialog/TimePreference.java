/*
 * Copyright (c) 2011 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.dialog;

import android.app.TimePickerDialog;
import android.content.Context;
import android.util.AttributeSet;

import androidx.preference.Preference;

import ru.orangesoftware.financisto.R;

import static ru.orangesoftware.financisto.datetime.DateUtils.is24HourFormat;

/**
 * Preference storing a time of day as an int (100 * hour + minute), edited with a time picker.
 */
public class TimePreference extends Preference {

    private static final int DEFAULT_VALUE = 600;

    public TimePreference(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        setPersistent(true);
    }

    public TimePreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setPersistent(true);
    }

    @Override
    protected void onClick() {
        Context context = getContext();
        new TimePickerDialog(context, (view, hour, minute) -> {
            int value = 100 * hour + minute;
            if (callChangeListener(value)) {
                persistInt(value);
                notifyChanged();
            }
        }, getHour(), getMinute(), is24HourFormat(context)).show();
    }

    private int getHour() {
        return getPersistedInt(DEFAULT_VALUE) / 100;
    }

    private int getMinute() {
        return getPersistedInt(DEFAULT_VALUE) % 100;
    }

    @Override
    public CharSequence getSummary() {
        return getContext().getString(R.string.auto_backup_time_summary, getHour(), getMinute());
    }
}
