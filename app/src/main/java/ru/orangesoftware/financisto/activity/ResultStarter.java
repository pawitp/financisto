package ru.orangesoftware.financisto.activity;

import android.content.Intent;

/**
 * Something that can launch an activity and receive its result through the Activity Result API,
 * keyed by a request code: implemented by {@link BaseActivity} and {@link BaseListFragment}.
 */
public interface ResultStarter {

    void startForResult(Intent intent, int requestCode);

}
