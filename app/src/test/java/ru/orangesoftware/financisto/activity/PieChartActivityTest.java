package ru.orangesoftware.financisto.activity;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

import ru.orangesoftware.financisto.R;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class PieChartActivityTest {

    @Test
    public void shows_a_legend_row_per_slice() {
        PieChartActivity activity = Robolectric.buildActivity(PieChartActivity.class,
                PieChartActivity.intent(ApplicationProvider.getApplicationContext(),
                        new String[]{"Salary", "Food", "Rent"}, new long[]{3000, -1000, -2000})).setup().get();
        LinearLayout legend = activity.findViewById(R.id.legend);
        assertEquals(3, legend.getChildCount());
        // largest share first
        assertEquals("Rent", ((TextView) legend.getChildAt(1).findViewById(R.id.name)).getText().toString());
        assertEquals("−33%", ((TextView) legend.getChildAt(1).findViewById(R.id.share)).getText().toString());
        assertEquals("Food", ((TextView) legend.getChildAt(2).findViewById(R.id.name)).getText().toString());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.chart).getVisibility());
        assertEquals(View.GONE, activity.findViewById(android.R.id.empty).getVisibility());
    }

    @Test
    public void folds_the_smallest_shares_into_other_past_five_slices() {
        PieChartActivity activity = Robolectric.buildActivity(PieChartActivity.class,
                PieChartActivity.intent(ApplicationProvider.getApplicationContext(),
                        new String[]{"A", "B", "C", "D", "E", "F"}, new long[]{-600, -500, -400, -300, -150, -50})).setup().get();
        LinearLayout legend = activity.findViewById(R.id.legend);
        // four colored rows, the "Other" row, then the two entries inside it
        assertEquals(7, legend.getChildCount());
        assertEquals(activity.getString(R.string.other), ((TextView) legend.getChildAt(4).findViewById(R.id.name)).getText().toString());
        assertEquals("10%", ((TextView) legend.getChildAt(4).findViewById(R.id.share)).getText().toString());
        assertEquals("E", ((TextView) legend.getChildAt(5).findViewById(R.id.name)).getText().toString());
        assertEquals(View.INVISIBLE, legend.getChildAt(5).findViewById(R.id.swatch).getVisibility());
        assertEquals(4, PieChartActivity.namedSlices(6));
        assertEquals(5, PieChartActivity.namedSlices(5));
    }

    @Test
    public void shows_the_empty_text_without_slices() {
        PieChartActivity activity = Robolectric.buildActivity(PieChartActivity.class,
                PieChartActivity.intent(ApplicationProvider.getApplicationContext(), new String[0], new long[0])).setup().get();
        assertEquals(View.GONE, activity.findViewById(R.id.chart).getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(android.R.id.empty).getVisibility());
    }

    @Test
    public void formats_shares() {
        assertEquals("+50%", PieChartActivity.formatShare(50, 100));
        assertEquals("−<1%", PieChartActivity.formatShare(-1, 1000));
    }

}
