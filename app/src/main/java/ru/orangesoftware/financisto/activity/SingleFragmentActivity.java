package ru.orangesoftware.financisto.activity;

import android.os.Bundle;

import androidx.fragment.app.Fragment;

/**
 * Hosts a single fragment, passing the activity's intent extras as its arguments.
 */
public abstract class SingleFragmentActivity extends BaseActivity {

    private static final String FRAGMENT_TAG = "content";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            Fragment fragment = createFragment();
            Bundle extras = getIntent().getExtras();
            fragment.setArguments(extras != null ? new Bundle(extras) : new Bundle());
            getSupportFragmentManager().beginTransaction()
                    .replace(android.R.id.content, fragment, FRAGMENT_TAG)
                    .commit();
        }
    }

    protected abstract Fragment createFragment();

}
