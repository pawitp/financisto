package ru.orangesoftware.financisto.view;

import android.widget.GridLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.PickerRowTest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ActionSheetTest {

    @Test
    public void shows_the_actions_in_a_grid_and_reports_the_tapped_one() {
        AppCompatActivity activity = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        List<Integer> clicked = new ArrayList<>();
        ActionSheet sheet = new ActionSheet(activity)
                .setTitle("Bank")
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_trash, R.string.delete)
                .add(R.drawable.ic_action_copy, R.string.duplicate)
                .add(R.drawable.ic_action_tick, R.string.unreconcile)
                .setOnActionClickListener(clicked::add);
        sheet.show();
        ShadowLooper.idleMainLooper();
        assertTrue(sheet.getDialog().isShowing());

        GridLayout grid = sheet.getDialog().findViewById(R.id.actions);
        assertEquals(3, grid.getColumnCount());
        assertEquals(5, grid.getChildCount());
        assertEquals("Bank", ((TextView) sheet.getDialog().findViewById(R.id.title)).getText().toString());
        assertEquals(activity.getString(R.string.delete),
                ((TextView) grid.getChildAt(2).findViewById(R.id.label)).getText().toString());

        grid.getChildAt(2).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(List.of(2), clicked);
        assertFalse(sheet.getDialog().isShowing());
    }

    @Test
    public void picks_columns_for_the_number_of_actions() {
        assertEquals(2, ActionSheet.defaultColumns(2));
        assertEquals(3, ActionSheet.defaultColumns(3));
        assertEquals(4, ActionSheet.defaultColumns(4));
        assertEquals(3, ActionSheet.defaultColumns(5));
        assertEquals(3, ActionSheet.defaultColumns(9));
    }

}
