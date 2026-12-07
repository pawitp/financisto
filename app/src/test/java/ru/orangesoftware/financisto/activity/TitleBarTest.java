package ru.orangesoftware.financisto.activity;

import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.ActionBar;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowLooper;

import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.test.AccountBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class TitleBarTest extends AbstractDbTest {

    @Test
    public void edit_screens_have_a_compact_title_bar() {
        AccountBuilder.createDefault(db);
        TransactionActivity activity = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        ActionBar bar = activity.getSupportActionBar();
        assertNotNull(bar);
        float density = activity.getResources().getDisplayMetrics().density;
        assertEquals(Math.round(48 * density), bar.getHeight());
        TextView title = titleOf(activity.findViewById(androidx.appcompat.R.id.action_bar), bar.getTitle());
        assertNotNull(title);
        assertEquals(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 18, activity.getResources().getDisplayMetrics()),
                title.getTextSize(), 0.5f);
    }

    private static TextView titleOf(ViewGroup bar, CharSequence text) {
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (child instanceof TextView && text.equals(((TextView) child).getText())) {
                return (TextView) child;
            }
        }
        return null;
    }
}
