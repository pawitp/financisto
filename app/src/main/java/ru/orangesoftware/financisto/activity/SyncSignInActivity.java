package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.sync.Sync;

/**
 * Receives the browser's redirect at the end of the sync sign-in
 * ({@code <applicationId>:/oauth2redirect}), hands it to {@link Sync}, and returns to the
 * settings screen, closing the browser tab above it.
 */
public class SyncSignInActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri data = getIntent().getData();
        if (Sync.isRedirect(this, data)) {
            Context app = getApplicationContext();
            Sync.completeSignIn(app, data, (result, error) -> Toast.makeText(app,
                    error == null ? app.getString(R.string.sync_signed_in)
                            : app.getString(R.string.sync_sign_in_failed, error.getMessage()),
                    Toast.LENGTH_LONG).show());
        }
        Intent settings = new Intent(this, PreferencesActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(settings);
        finish();
    }
}
