package ru.orangesoftware.financisto.view;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.junit.Before;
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
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ActionPopupTest {

    private AppCompatActivity activity;
    private View anchor;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        FrameLayout root = new FrameLayout(activity);
        anchor = new View(activity);
        root.addView(anchor, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 150));
        activity.setContentView(root);
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void keeps_the_old_grid_positions_and_reports_the_tapped_action() {
        List<Integer> clicked = new ArrayList<>();
        ActionPopup popup = new ActionPopup(activity)
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_trash, R.string.delete)
                .add(R.drawable.ic_action_copy, R.string.duplicate)
                .add(R.drawable.ic_action_tick, R.string.unreconcile)
                .add(R.drawable.ic_action_double_tick, R.string.reconcile)
                .setOnActionClickListener(clicked::add);
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        assertTrue(window.isShowing());

        GridLayout grid = window.getContentView().findViewById(R.id.actions);
        assertEquals(3, grid.getColumnCount());
        assertEquals(6, grid.getChildCount());
        // Delete stays top right, as in the old popup, in the same colour as the other actions
        TextView delete = grid.getChildAt(2).findViewById(R.id.label);
        assertEquals(activity.getString(R.string.delete), delete.getText().toString());
        TextView edit = grid.getChildAt(1).findViewById(R.id.label);
        assertEquals(edit.getCurrentTextColor(), delete.getCurrentTextColor());
        assertEquals(activity.getString(R.string.duplicate),
                ((TextView) grid.getChildAt(3).findViewById(R.id.label)).getText().toString());

        grid.getChildAt(2).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(List.of(2), clicked);
        assertFalse(window.isShowing());
    }

    @Test
    public void uses_fewer_columns_for_fewer_actions() {
        ActionPopup popup = new ActionPopup(activity)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer);
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        GridLayout grid = popup.getPopup().getContentView().findViewById(R.id.actions);
        assertEquals(2, grid.getColumnCount());
    }

    @Test
    public void ignores_a_second_show_while_the_popup_is_open() {
        ActionPopup popup = new ActionPopup(activity).add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        PopupWindow first = popup.getPopup();
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        assertSame(first, popup.getPopup());

        first.dismiss();
        ShadowLooper.idleMainLooper();
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        assertNotSame(first, popup.getPopup());
        assertTrue(popup.getPopup().isShowing());
    }

    @Test
    public void points_the_arrow_at_the_anchor_on_the_side_it_opens() {
        ActionPopup popup = new ActionPopup(activity)
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit);
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        ArrowPopupBackground background = (ArrowPopupBackground) window.getBackground();
        // the anchor is at the top of the screen, so the popup opens below it with the arrow on top
        assertFalse(window.isAboveAnchor());
        assertTrue(background.isArrowOnTop());
    }

    @Test
    public void opens_above_an_anchor_at_the_bottom_with_the_arrow_pointing_down() {
        FrameLayout root = new FrameLayout(activity);
        View bottom = new View(activity);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 150);
        lp.gravity = android.view.Gravity.BOTTOM;
        root.addView(bottom, lp);
        activity.setContentView(root);
        ShadowLooper.idleMainLooper();

        ActionPopup popup = new ActionPopup(activity)
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_copy, R.string.duplicate);
        popup.show(bottom);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        ArrowPopupBackground background = (ArrowPopupBackground) window.getBackground();
        assertTrue(window.isAboveAnchor());
        assertFalse(background.isArrowOnTop());

        // the window moves below the anchor, e.g. when the keyboard closes: the arrow follows
        background.setState(new int[0]);
        assertTrue(background.isArrowOnTop());
        background.setState(new int[]{android.R.attr.state_above_anchor});
        assertFalse(background.isArrowOnTop());
    }

    @Test
    public void keeps_off_its_row_when_neither_side_has_room_for_the_whole_grid() {
        FrameLayout root = new FrameLayout(activity);
        View middle = new View(activity);
        android.graphics.Rect frame = new android.graphics.Rect();
        root.addView(middle, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 60));
        activity.setContentView(root);
        ShadowLooper.idleMainLooper();
        middle.getWindowVisibleDisplayFrame(frame);
        // a row near the middle
        ((FrameLayout.LayoutParams) middle.getLayoutParams()).topMargin = Math.round(frame.height() * 0.4f);
        middle.requestLayout();
        ShadowLooper.idleMainLooper();

        ActionPopup popup = new ActionPopup(activity);
        for (int i = 0; i < 9; i++) {
            popup.add(R.drawable.ic_action_info, R.string.info);
        }
        popup.show(middle);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        int[] location = new int[2];
        middle.getLocationOnScreen(location);
        int spaceBelow = frame.bottom - (location[1] + middle.getHeight());
        int spaceAbove = location[1] - frame.top;
        // the grid is taller than either side, so it goes where there is more room, capped to it
        assertEquals(spaceAbove > spaceBelow, window.isAboveAnchor());
        int space = window.isAboveAnchor() ? spaceAbove : spaceBelow;
        assertTrue("height " + window.getHeight() + " fits in " + space, window.getHeight() <= space);
        GridLayout grid = window.getContentView().findViewById(R.id.actions);
        assertTrue(window.getHeight() < grid.getMeasuredHeight());
    }

    @Test
    public void closes_when_the_window_changes_width_and_forgets_the_closed_popup() {
        ActionPopup popup = new ActionPopup(activity).add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        View root = anchor.getRootView();

        // the keyboard changes the height only: the popup stays
        root.layout(0, 0, root.getWidth(), root.getHeight() - 100);
        ShadowLooper.idleMainLooper();
        assertTrue(window.isShowing());

        // rotation in an activity that handles it itself changes the width
        root.layout(0, 0, root.getWidth() + 200, root.getHeight());
        ShadowLooper.idleMainLooper();
        assertFalse(window.isShowing());
        assertNull(popup.getPopup());
    }

}
