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
        assertEquals("Food", ((TextView) legend.getChildAt(1).findViewById(R.id.name)).getText().toString());
        assertEquals("−17%", ((TextView) legend.getChildAt(1).findViewById(R.id.share)).getText().toString());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.chart).getVisibility());
        assertEquals(View.GONE, activity.findViewById(android.R.id.empty).getVisibility());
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
