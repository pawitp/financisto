package ru.orangesoftware.financisto.activity;

import android.database.MatrixCursor;
import android.os.Bundle;
import android.view.View;
import android.widget.AbsListView;
import android.widget.CheckedTextView;
import android.widget.ListAdapter;
import android.widget.ListView;

import androidx.appcompat.app.AppCompatActivity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

import java.util.Arrays;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.utils.EnumUtils;
import ru.orangesoftware.financisto.utils.TransactionUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Picker dialogs show a radio button on each row, so the current choice is visible. The rows used to borrow
 * the spinner dropdown row, which only drew a radio under the old platform theme.
 */
@RunWith(RobolectricTestRunner.class)
public class PickerRowTest {

    public static class ThemedActivity extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle savedInstanceState) {
            setTheme(R.style.AppTheme);
            super.onCreate(savedInstanceState);
        }
    }

    private AppCompatActivity activity;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(ThemedActivity.class).setup().get();
    }

    @Test
    public void account_picker_rows_have_a_radio() {
        MatrixCursor cursor = new MatrixCursor(new String[]{"_id", "e_title"});
        cursor.addRow(new Object[]{1, "Bank"});
        cursor.addRow(new Object[]{2, "Cash"});
        assertRadioRows(TransactionUtils.createAccountAdapter(activity, cursor), "Bank", "Cash");
    }

    @Test
    public void currency_picker_rows_have_a_radio() {
        Currency usd = new Currency();
        usd.id = 1;
        usd.name = "USD";
        usd.title = "US Dollar";
        Currency eur = new Currency();
        eur.id = 2;
        eur.name = "EUR";
        eur.title = "Euro";
        ListAdapter adapter = TransactionUtils.createCurrencyAdapter(activity, Arrays.asList(usd, eur));
        assertRadioRows(adapter, usd.toString(), eur.toString());
    }

    @Test
    public void status_picker_rows_have_a_radio() {
        ListAdapter adapter = EnumUtils.createDropDownAdapter(activity, TransactionStatus.values());
        assertEquals(TransactionStatus.values().length, adapter.getCount());
        assertRadioRows(adapter, activity.getString(TransactionStatus.values()[0].getTitleId()),
                activity.getString(TransactionStatus.values()[1].getTitleId()));
    }

    /** Lays the adapter out as the single-choice dialog does, with the second row chosen. */
    private void assertRadioRows(ListAdapter adapter, String first, String second) {
        ListView list = new ListView(activity);
        list.setChoiceMode(AbsListView.CHOICE_MODE_SINGLE);
        list.setAdapter(adapter);
        list.setItemChecked(1, true);
        list.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY));
        list.layout(0, 0, 1080, 2000);

        CheckedTextView row0 = (CheckedTextView) list.getChildAt(0);
        CheckedTextView row1 = (CheckedTextView) list.getChildAt(1);
        assertEquals(first, row0.getText().toString());
        assertEquals(second, row1.getText().toString());
        assertNotNull("radio drawn at the start of the row", row0.getCompoundDrawablesRelative()[0]);
        assertFalse(row0.isChecked());
        assertTrue("the current choice is checked", row1.isChecked());
    }

}
