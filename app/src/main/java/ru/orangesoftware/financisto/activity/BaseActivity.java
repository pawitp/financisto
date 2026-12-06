package ru.orangesoftware.financisto.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import android.view.Gravity;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;

import ru.orangesoftware.financisto.utils.MyPreferences;

/**
 * Base class for the app's activities: applies the user-selected locale and launches
 * activities for result through the Activity Result API.
 */
public abstract class BaseActivity extends AppCompatActivity implements ResultStarter {

    private final ResultLauncher resultLauncher = new ResultLauncher(this, this::onResult);
    private ProgressBar busyIndicator;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(MyPreferences.switchLocale(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        resultLauncher.restore(savedInstanceState);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        resultLauncher.save(outState);
    }

    @Override
    public void startForResult(Intent intent, int requestCode) {
        resultLauncher.launch(intent, requestCode);
    }

    /**
     * Shows or hides a small progress spinner in the action bar, replacing the deprecated
     * {@code setProgressBarIndeterminateVisibility}.
     */
    protected void setBusy(boolean busy) {
        ActionBar actionBar = getSupportActionBar();
        if (actionBar == null) {
            return;
        }
        if (busyIndicator == null) {
            busyIndicator = new ProgressBar(actionBar.getThemedContext());
            busyIndicator.setIndeterminate(true);
            int size = (int) (24 * getResources().getDisplayMetrics().density);
            actionBar.setCustomView(busyIndicator, new ActionBar.LayoutParams(size, size, Gravity.END | Gravity.CENTER_VERTICAL));
        }
        actionBar.setDisplayShowCustomEnabled(busy);
    }

    /**
     * Receives the result of an activity started with {@link #startForResult(Intent, int)}.
     */
    protected void onResult(int requestCode, int resultCode, Intent data) {
    }

}
