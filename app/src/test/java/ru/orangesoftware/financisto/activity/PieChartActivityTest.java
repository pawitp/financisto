package ru.orangesoftware.financisto.activity;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButtonToggleGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

import ru.orangesoftware.financisto.R;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class PieChartActivityTest {

    private static PieChartActivity open(String[] names, long[] amounts, boolean showIncome) {
        return Robolectric.buildActivity(PieChartActivity.class, PieChartActivity.intent(
                ApplicationProvider.getApplicationContext(), "By Category", "Dec 1 – 31", 0,
                names, amounts, showIncome)).setup().get();
    }

    private static String text(View row, int id) {
        return ((TextView) row.findViewById(id)).getText().toString();
    }

    @Test
    public void shows_expenses_by_default_as_shares_of_all_expenses() {
        PieChartActivity activity = open(new String[]{"Salary", "Food", "Rent"}, new long[]{3000, -1000, -2000}, false);
        LinearLayout legend = activity.findViewById(R.id.legend);
        assertEquals(2, legend.getChildCount());
        assertEquals("Rent", text(legend.getChildAt(0), R.id.name));
        assertEquals("67%", text(legend.getChildAt(0), R.id.share));
        assertEquals("Food", text(legend.getChildAt(1), R.id.name));
        assertEquals("33%", text(legend.getChildAt(1), R.id.share));
        assertFalse(text(legend.getChildAt(0), R.id.amount).isEmpty());
        assertEquals(R.id.expenses, ((MaterialButtonToggleGroup) activity.findViewById(R.id.kind)).getCheckedButtonId());
        assertEquals("By Category", activity.getTitle().toString());
        assertEquals("Dec 1 – 31", ((TextView) activity.findViewById(R.id.period)).getText().toString());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.chart).getVisibility());
        assertEquals(View.GONE, activity.findViewById(android.R.id.empty).getVisibility());
    }

    @Test
    public void switches_to_income() {
        PieChartActivity activity = open(new String[]{"Salary", "Food", "Rent"}, new long[]{3000, -1000, -2000}, false);
        ((MaterialButtonToggleGroup) activity.findViewById(R.id.kind)).check(R.id.income);
        LinearLayout legend = activity.findViewById(R.id.legend);
        assertEquals(1, legend.getChildCount());
        assertEquals("Salary", text(legend.getChildAt(0), R.id.name));
        assertEquals("100%", text(legend.getChildAt(0), R.id.share));
    }

    @Test
    public void opens_on_income_when_asked_or_when_there_are_no_expenses() {
        PieChartActivity asked = open(new String[]{"Salary", "Food"}, new long[]{3000, -1000}, true);
        assertEquals(R.id.income, ((MaterialButtonToggleGroup) asked.findViewById(R.id.kind)).getCheckedButtonId());
        PieChartActivity onlyIncome = open(new String[]{"Salary"}, new long[]{3000}, false);
        assertEquals(R.id.income, ((MaterialButtonToggleGroup) onlyIncome.findViewById(R.id.kind)).getCheckedButtonId());
        assertFalse(onlyIncome.findViewById(R.id.expenses).isEnabled());
    }

    @Test
    public void folds_the_smallest_shares_into_other_which_opens_on_tap() {
        PieChartActivity activity = open(new String[]{"A", "B", "C", "D", "E", "F"},
                new long[]{-600, -500, -400, -300, -150, -50}, false);
        LinearLayout legend = activity.findViewById(R.id.legend);
        // four colored rows, the "Other" row, then the two entries inside it, closed
        assertEquals(7, legend.getChildCount());
        View other = legend.getChildAt(4);
        assertEquals(activity.getString(R.string.other), text(other, R.id.name));
        assertEquals("10%", text(other, R.id.share));
        assertEquals(View.GONE, legend.getChildAt(5).getVisibility());
        other.performClick();
        assertEquals(View.VISIBLE, legend.getChildAt(5).getVisibility());
        assertEquals("E", text(legend.getChildAt(5), R.id.name));
        assertEquals(View.INVISIBLE, legend.getChildAt(5).findViewById(R.id.swatch).getVisibility());
        assertEquals(4, PieChartActivity.namedSlices(6));
        assertEquals(5, PieChartActivity.namedSlices(5));
    }

    @Test
    public void shows_the_empty_text_without_slices() {
        PieChartActivity activity = Robolectric.buildActivity(PieChartActivity.class,
                PieChartActivity.intent(ApplicationProvider.getApplicationContext(), new String[0], new long[0])).setup().get();
        assertEquals(View.GONE, activity.findViewById(R.id.chart).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.kind).getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(android.R.id.empty).getVisibility());
    }

    @Test
    public void formats_shares() {
        assertEquals("50%", PieChartActivity.formatPercent(50, 100));
        assertEquals("0.6%", PieChartActivity.formatPercent(6, 1000));
        assertEquals("1%", PieChartActivity.formatPercent(96, 10000));
        assertEquals("<0.1%", PieChartActivity.formatPercent(1, 100000));
        assertEquals("99.8%", PieChartActivity.formatPercent(5200, 5212));
        assertEquals(">99.9%", PieChartActivity.formatPercent(99999, 100000));
        assertEquals("100%", PieChartActivity.formatPercent(100, 100));
        assertTrue(PieChartActivity.formatPercent(0, 100).startsWith("0"));
    }

}
