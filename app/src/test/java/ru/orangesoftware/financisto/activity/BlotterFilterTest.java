package ru.orangesoftware.financisto.activity;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.viewpager2.widget.ViewPager2;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowLooper;

import java.util.Map;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.blotter.AccountTotalCalculation;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.db.DatabaseHelper.BlotterColumns;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.filter.SingleCategoryCriteria;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.test.TransferBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static ru.orangesoftware.financisto.test.DateTime.date;

/** The blotter's filter: what it saves, and that its total is that of the rows it lists. */
public class BlotterFilterTest extends AbstractDbTest {

    @Test
    public void a_search_with_a_comma_survives_a_restart() {
        View blotter = openMainBlotter();
        search(blotter, "milk, bread");
        blotter = openMainBlotter();
        blotter.findViewById(R.id.bSearch).performClick();
        assertEquals("milk, bread", ((EditText) blotter.findViewById(R.id.search_text)).getText().toString());
    }

    @Test
    public void a_search_in_an_account_leaves_the_main_blotters_filter_alone() {
        Account account = AccountBuilder.createDefault(db);
        Intent intent = new Intent(context, BlotterActivity.class);
        Criteria.eq(BlotterFilter.FROM_ACCOUNT_ID, String.valueOf(account.id)).toIntent(account.title, intent);
        intent.putExtra(BlotterFilterActivity.IS_ACCOUNT_FILTER, true);
        BlotterActivity activity = Robolectric.buildActivity(BlotterActivity.class, intent).setup().get();
        search(activity.findViewById(android.R.id.content), "milk");
        assertTrue(WhereFilter.fromSharedPreferences(
                context.getSharedPreferences("activity.BlotterActivity", Context.MODE_PRIVATE)).isEmpty());
    }

    @Test
    public void the_total_of_the_main_blotter_filtered_by_account_is_that_of_its_rows() {
        Account account = AccountBuilder.createDefault(db);
        Account other = AccountBuilder.createDefault(db);
        Map<String, Category> categories = CategoryBuilder.createDefaultHierarchy(db);
        TransactionBuilder.withDb(db).dateTime(date(2012, 5, 1)).account(account).amount(-15000)
                .withSplit(categories.get("A1"), -10000).withSplit(categories.get("B"), -5000).create();
        TransferBuilder.withDb(db).dateTime(date(2012, 5, 2)).fromAccount(other).fromAmount(-5000)
                .toAccount(account).toAmount(5000).create();

        WhereFilter filter = WhereFilter.empty().eq(BlotterFilter.FROM_ACCOUNT_ID, String.valueOf(account.id));
        assertListedAndTotal(-15000, filter);
        filter.toSharedPreferences(context.getSharedPreferences("activity.BlotterActivity", Context.MODE_PRIVATE));
        String shown = ((TextView) openMainBlotter().findViewById(R.id.total)).getText().toString();
        assertTrue(shown, shown.contains("150"));

        assertListedAndTotal(-10000, filter.eq(new SingleCategoryCriteria(categories.get("A1").id)));
    }

    private void assertListedAndTotal(long expected, WhereFilter filter) {
        long listed = 0;
        try (Cursor c = db.getBlotter(filter)) {
            while (c.moveToNext()) {
                listed += c.getLong(BlotterColumns.from_amount.ordinal());
            }
        }
        assertEquals(expected, listed);
        assertEquals(expected, AccountTotalCalculation.ofFilteredBlotter(filter).getTotalInHomeCurrency(db).balance);
    }

    private static View openMainBlotter() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ((ViewPager2) activity.findViewById(R.id.pager)).setCurrentItem(1, false);
        ShadowLooper.idleMainLooper();
        return activity.getSupportFragmentManager().findFragmentByTag("f1").requireView();
    }

    private static void search(View blotter, String text) {
        blotter.findViewById(R.id.bSearch).performClick();
        ((EditText) blotter.findViewById(R.id.search_text)).setText(text);
        ShadowLooper.idleMainLooper();
    }

}
