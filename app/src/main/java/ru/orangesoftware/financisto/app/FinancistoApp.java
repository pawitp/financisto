package ru.orangesoftware.financisto.app;

import android.app.Application;

import ru.orangesoftware.financisto.utils.MyPreferences;

public class FinancistoApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        MyPreferences.migrateUiLanguage(this);
    }
}
