package ru.orangesoftware.financisto.view;

import android.graphics.Rect;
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

import static org.junit.Assert.assertArrayEquals;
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
        View middle = rowAt(0.4f);
        int margin = Math.round(8 * activity.getResources().getDisplayMetrics().density);
        ActionPopup popup = nineActions();
        popup.show(middle);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        Rect frame = new Rect();
        middle.getWindowVisibleDisplayFrame(frame);
        int[] location = new int[2];
        middle.getLocationOnScreen(location);
        int spaceBelow = frame.bottom - margin - (location[1] + middle.getHeight());
        int spaceAbove = location[1] - margin - frame.top;
        // the grid is taller than either side, so it goes where there is more room, capped to it
        assertEquals(spaceAbove > spaceBelow, window.isAboveAnchor());
        int space = window.isAboveAnchor() ? spaceAbove : spaceBelow;
        assertTrue("height " + window.getHeight() + " fits in " + space, window.getHeight() <= space);
        GridLayout grid = window.getContentView().findViewById(R.id.actions);
        assertTrue(window.getHeight() < grid.getMeasuredHeight());
        assertTrue(((ArrowPopupBackground) window.getBackground()).isArrowShown());
        assertEquals(activity.getString(R.string.actions), window.getContentView().getAccessibilityPaneTitle());
    }

    @Test
    public void cuts_a_capped_grid_in_the_middle_of_a_row() {
        // rows 80px apart from y=20, a 12px arrow strip on each side
        ActionPopup.Layout layout = new ActionPopup.Layout(292,
                new int[]{20, 100, 180}, new int[]{100, 180, 260});
        // fits below
        assertArrayEquals(new int[]{1, 0, 292}, ActionPopup.chooseSide(layout, 300, 100, 1000, 12));
        // more room above: above, capped there; the room would end the grid just after row 2, so
        // the cut moves to the middle of row 2
        assertArrayEquals(new int[]{0, 0, 140 + 12}, ActionPopup.chooseSide(layout, 100, 194, 1000, 12));
        // the room ends a little into row 3: the cut moves back to the middle of row 2
        assertArrayEquals(new int[]{1, 0, 140 + 12}, ActionPopup.chooseSide(layout, 200, 100, 1000, 12));
        // the room ends in the middle of row 3: kept
        assertArrayEquals(new int[]{1, 0, 222 + 12}, ActionPopup.chooseSide(layout, 234, 100, 1000, 12));
        // less than a row and a half on either side: covers the row, at most the window (which
        // ends 60% into row 3, so the cut stays)
        assertArrayEquals(new int[]{1, 1, 240}, ActionPopup.chooseSide(layout, 120, 110, 240, 12));
    }

    @Test
    public void covers_a_row_as_tall_as_the_window_without_an_arrow() {
        FrameLayout root = new FrameLayout(activity);
        View tall = new View(activity);
        root.addView(tall, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        activity.setContentView(root);
        ShadowLooper.idleMainLooper();
        ActionPopup popup = nineActions();
        popup.show(tall);
        ShadowLooper.idleMainLooper();
        assertFalse(((ArrowPopupBackground) popup.getPopup().getBackground()).isArrowShown());
    }

    @Test
    public void moves_to_the_side_with_room_when_the_keyboard_closes() {
        View middle = rowAt(0.4f);
        Rect full = new Rect();
        middle.getWindowVisibleDisplayFrame(full);
        int[] location = new int[2];
        middle.getLocationOnScreen(location);
        // the keyboard leaves no room below the row
        Rect withKeyboard = new Rect(full);
        withKeyboard.bottom = location[1] + middle.getHeight() + 10;
        Rect[] frame = {withKeyboard};
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            Rect visibleFrame(View anchor) {
                return new Rect(frame[0]);
            }
        }.add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_copy, R.string.duplicate);
        popup.show(middle);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        ArrowPopupBackground background = (ArrowPopupBackground) window.getBackground();
        assertTrue(window.isAboveAnchor());
        assertFalse(background.isArrowOnTop());

        // the keyboard closes: the window is as tall as before plus the keyboard
        frame[0] = full;
        middle.getViewTreeObserver().dispatchOnGlobalLayout();
        ShadowLooper.idleMainLooper();
        assertTrue(window.isShowing());
        assertFalse(window.isAboveAnchor());
        assertTrue(background.isArrowOnTop());

        // rotation in an activity that handles it itself changes the width: the popup closes
        Rect rotated = new Rect(full);
        rotated.right += 200;
        frame[0] = rotated;
        middle.getViewTreeObserver().dispatchOnGlobalLayout();
        ShadowLooper.idleMainLooper();
        assertFalse(window.isShowing());
        assertNull(popup.getPopup());
    }

    @Test
    public void the_arrow_reaches_an_anchor_near_the_edge() {
        ArrowPopupBackground background = new ArrowPopupBackground(0xFF202020, 0xFF404040, 1, 16, 24, 12);
        background.setBounds(0, 0, 360, 200);
        // a button whose middle is 26px from the popup's left edge, as the + button in the bottom bar
        background.setArrowX(26);
        assertEquals(26, background.getArrowTipX(), 0.01);
        // closer than the arrow's half width plus a small corner: kept off the corner
        background.setArrowX(2);
        assertEquals(0.5f + 4 + 12, background.getArrowTipX(), 0.01);
        background.setArrowShown(false);
        assertTrue(Float.isNaN(background.getArrowTipX()));
    }

    private View rowAt(float fraction) {
        FrameLayout root = new FrameLayout(activity);
        View row = new View(activity);
        root.addView(row, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 60));
        activity.setContentView(root);
        ShadowLooper.idleMainLooper();
        Rect frame = new Rect();
        row.getWindowVisibleDisplayFrame(frame);
        ((FrameLayout.LayoutParams) row.getLayoutParams()).topMargin = Math.round(frame.height() * fraction);
        row.requestLayout();
        ShadowLooper.idleMainLooper();
        return row;
    }

    private ActionPopup nineActions() {
        ActionPopup popup = new ActionPopup(activity);
        for (int i = 0; i < 9; i++) {
            popup.add(R.drawable.ic_action_info, R.string.info);
        }
        return popup;
    }

}
