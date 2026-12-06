package ru.orangesoftware.financisto.activity;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;

import android.view.Gravity;
import android.widget.CursorAdapter;
import android.widget.ListAdapter;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.utils.MyPreferences;

/**
 * Base class for the app's activities: applies the user-selected locale and launches
 * activities for result through the Activity Result API.
 */
public abstract class BaseActivity extends AppCompatActivity implements ResultStarter {

    private final ResultLauncher resultLauncher = new ResultLauncher(this, this::onResult);
    private final List<Cursor> managedCursors = new ArrayList<>();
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
    protected void onDestroy() {
        for (Cursor c : managedCursors) {
            c.close();
        }
        managedCursors.clear();
        super.onDestroy();
    }

    /**
     * Closes the cursor when the activity is destroyed: replaces the deprecated
     * {@code startManagingCursor}.
     */
    public Cursor manageCursor(Cursor cursor) {
        if (cursor != null) {
            managedCursors.add(cursor);
        }
        return cursor;
    }

    /**
     * Shows a freshly queried cursor in a cursor adapter, closing the old one: replaces the
     * deprecated {@code Cursor.requery()}.
     */
    public Cursor replaceCursor(ListAdapter adapter, Cursor newCursor) {
        manageCursor(newCursor);
        ((CursorAdapter) adapter).changeCursor(newCursor);
        return newCursor;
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
