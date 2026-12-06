package ru.orangesoftware.financisto.view;

import android.content.res.ColorStateList;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.divider.MaterialDivider;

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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ActionSheetTest {

    @Test
    public void shows_up_to_four_actions_in_a_grid_and_reports_the_tapped_one() {
        AppCompatActivity activity = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        List<Integer> clicked = new ArrayList<>();
        ActionSheet sheet = new ActionSheet(activity)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_template, R.string.template)
                .setOnActionClickListener(clicked::add);
        sheet.show();
        ShadowLooper.idleMainLooper();
        BottomSheetDialog dialog = sheet.getDialog();
        assertTrue(dialog.isShowing());

        GridLayout grid = dialog.findViewById(R.id.actions);
        assertEquals(View.VISIBLE, grid.getVisibility());
        assertEquals(View.GONE, dialog.findViewById(R.id.list).getVisibility());
        assertEquals(View.GONE, dialog.findViewById(R.id.title).getVisibility());
        assertEquals(3, grid.getColumnCount());
        assertEquals(3, grid.getChildCount());

        grid.getChildAt(2).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(List.of(2), clicked);
        assertFalse(dialog.isShowing());
    }

    @Test
    public void shows_more_actions_as_a_list_with_destructive_ones_last_in_the_error_color() {
        AppCompatActivity activity = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        List<Integer> clicked = new ArrayList<>();
        ActionSheet sheet = new ActionSheet(activity)
                .setTitle("Bank")
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_copy, R.string.duplicate)
                .add(R.drawable.ic_action_tick, R.string.unreconcile)
                .addDestructive(R.drawable.ic_action_trash, R.string.delete)
                .setOnActionClickListener(clicked::add);
        sheet.show();
        ShadowLooper.idleMainLooper();
        BottomSheetDialog dialog = sheet.getDialog();

        assertEquals(View.GONE, dialog.findViewById(R.id.actions).getVisibility());
        assertEquals("Bank", ((TextView) dialog.findViewById(R.id.title)).getText().toString());
        LinearLayout list = dialog.findViewById(R.id.list);
        // four actions, the divider, then the destructive one
        assertEquals(6, list.getChildCount());
        assertTrue(list.getChildAt(4) instanceof MaterialDivider);
        View delete = list.getChildAt(5);
        TextView label = delete.findViewById(R.id.label);
        assertEquals(activity.getString(R.string.delete), label.getText().toString());
        ColorStateList tint = ((ImageView) delete.findViewById(R.id.icon)).getImageTintList();
        assertNotNull(tint);
        assertEquals(label.getCurrentTextColor(), tint.getDefaultColor());
        TextView plain = list.getChildAt(0).findViewById(R.id.label);
        assertTrue(plain.getCurrentTextColor() != label.getCurrentTextColor());

        delete.performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(List.of(4), clicked);
    }

    @Test
    public void ignores_a_second_show_while_the_sheet_is_open() {
        AppCompatActivity activity = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        ActionSheet sheet = new ActionSheet(activity).add(R.drawable.ic_action_info, R.string.info);
        sheet.show();
        ShadowLooper.idleMainLooper();
        BottomSheetDialog first = sheet.getDialog();
        sheet.show();
        ShadowLooper.idleMainLooper();
        assertSame(first, sheet.getDialog());

        first.dismiss();
        ShadowLooper.idleMainLooper();
        sheet.show();
        ShadowLooper.idleMainLooper();
        assertTrue(sheet.getDialog() != first);
        assertTrue(sheet.getDialog().isShowing());
    }

}
