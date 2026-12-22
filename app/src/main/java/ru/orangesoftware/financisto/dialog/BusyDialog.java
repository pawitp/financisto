package ru.orangesoftware.financisto.dialog;

import androidx.appcompat.app.AlertDialog;
import ru.orangesoftware.financisto.R;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Context;
import android.content.DialogInterface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * Indeterminate progress dialog: a replacement for the deprecated {@code android.app.ProgressDialog}.
 */
public class BusyDialog {

    private final AlertDialog dialog;
    private final TextView messageView;

    private BusyDialog(Context context, CharSequence title, CharSequence message,
                       boolean cancelable, DialogInterface.OnCancelListener cancelListener) {
        int padding = dp(context, 24);
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setPadding(padding, padding, padding, padding);

        ProgressBar progressBar = new ProgressBar(context);
        progressBar.setIndeterminate(true);
        layout.addView(progressBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        messageView = new TextView(context);
        messageView.setTextAppearance(android.R.style.TextAppearance_Medium);
        messageView.setText(message);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(padding);
        layout.addView(messageView, lp);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(layout)
                .setCancelable(cancelable)
                .setOnCancelListener(cancelListener);
        if (cancelable) {
            builder.setNegativeButton(R.string.cancel, (d, which) -> d.cancel());
        }
        dialog = builder.create();
        dialog.setCanceledOnTouchOutside(false);
    }

    public static BusyDialog show(Context context, CharSequence title, CharSequence message) {
        return show(context, title, message, false, null);
    }

    public static BusyDialog show(Context context, CharSequence title, CharSequence message,
                                  boolean cancelable, DialogInterface.OnCancelListener cancelListener) {
        BusyDialog d = new BusyDialog(context, title, message, cancelable, cancelListener);
        d.show();
        return d;
    }

    public void show() {
        dialog.show();
    }

    public void setMessage(CharSequence message) {
        messageView.setText(message);
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    public void dismiss() {
        if (dialog.isShowing()) {
            try {
                dialog.dismiss();
            } catch (IllegalArgumentException e) {
                // the window was already detached, e.g. the activity finished while work was running
            }
        }
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }
}
