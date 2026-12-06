package ru.orangesoftware.financisto.activity;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.result.ActivityResultCaller;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

/**
 * Bridges request-code based result handling onto the Activity Result API.
 * One launch can be in flight at a time; its request code survives process death through
 * {@link #save(Bundle)} and {@link #restore(Bundle)}.
 */
class ResultLauncher {

    interface Callback {
        void onResult(int requestCode, int resultCode, Intent data);
    }

    private static final String KEY_PENDING_REQUEST = "financisto:pendingRequestCode";

    private final ActivityResultLauncher<Intent> launcher;
    private int pendingRequestCode = -1;

    ResultLauncher(ActivityResultCaller caller, Callback callback) {
        launcher = caller.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            int requestCode = pendingRequestCode;
            pendingRequestCode = -1;
            callback.onResult(requestCode, result.getResultCode(), result.getData());
        });
    }

    void launch(Intent intent, int requestCode) {
        pendingRequestCode = requestCode;
        launcher.launch(intent);
    }

    void save(Bundle outState) {
        outState.putInt(KEY_PENDING_REQUEST, pendingRequestCode);
    }

    void restore(Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            pendingRequestCode = savedInstanceState.getInt(KEY_PENDING_REQUEST, -1);
        }
    }
}
