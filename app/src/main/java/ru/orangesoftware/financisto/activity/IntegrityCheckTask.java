/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.utils.BackgroundTask;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.TextView;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.utils.IntegrityCheck;

/**
 * Created by IntelliJ IDEA.
 * User: denis.solonenko
 * Date: 8/21/12 10:28 PM
 */
public class IntegrityCheckTask extends BackgroundTask<IntegrityCheck, Void, IntegrityCheck.Result> {

    private final Context context;
    private final TextView resultView;

    /**
     * @param root view containing the {@code integrity_error} banner that shows the result
     */
    public IntegrityCheckTask(Context context, View root) {
        this.context = context;
        this.resultView = root != null ? root.findViewById(R.id.integrity_error) : null;
    }

    @Override
    protected IntegrityCheck.Result doInBackground(IntegrityCheck... objects) {
        if (resultView != null) {
            for (IntegrityCheck check : objects) {
                IntegrityCheck.Result result = check.check();
                if (result.level != IntegrityCheck.Level.OK) {
                    return result;
                }
            }
        }
        return IntegrityCheck.Result.OK;
    }

    @Override
    protected void onPostExecute(IntegrityCheck.Result result) {
        TextView textView = resultView;
        if (textView != null) {
            if (result.level == IntegrityCheck.Level.OK) {
                textView.setVisibility(View.GONE);
            } else {
                textView.setVisibility(View.VISIBLE);
                textView.setBackgroundColor(context.getColor(colorForLevel(result.level)));
                textView.setTextColor(Color.WHITE);
                textView.setText(context.getString(R.string.integrity_error_message, result.message));
            }
        }
    }

    private int colorForLevel(IntegrityCheck.Level level) {
        switch (level) {
            case INFO:
                return R.color.integrity_info_background;
            case WARN:
                return R.color.integrity_warning_background;
            default:
                return R.color.integrity_error_background;
        }
    }

}
