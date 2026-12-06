package ru.orangesoftware.financisto.activity;

import android.content.Context;
import android.content.res.Configuration;

import com.wdullaer.materialdatetimepicker.date.DatePickerDialog;
import com.wdullaer.materialdatetimepicker.time.TimePickerDialog;

import ru.orangesoftware.financisto.R;

public class UiUtils {

    public static void applyTheme(Context context, DatePickerDialog d) {
        d.setAccentColor(context.getColor(R.color.colorPrimary));
        d.setOkColor(context.getColor(R.color.ui_accent));
        d.setCancelColor(context.getColor(R.color.ui_accent));
        d.setThemeDark(isNight(context));
    }

    public static void applyTheme(Context context, TimePickerDialog d) {
        d.setAccentColor(context.getColor(R.color.colorPrimary));
        d.setOkColor(context.getColor(R.color.ui_accent));
        d.setCancelColor(context.getColor(R.color.ui_accent));
        d.setThemeDark(isNight(context));
    }

    public static boolean isNight(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

}
