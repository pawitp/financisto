package ru.orangesoftware.financisto.view;

import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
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
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.PickerRowTest;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ActionPopupTest {

    private ActivityController<PickerRowTest.ThemedActivity> controller;
    private AppCompatActivity activity;
    private View anchor;

    @Before
    public void setUp() {
        // the window has focus, as on a device: a popup only opens in the window in use
        controller = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().windowFocusChanged(true);
        activity = controller.get();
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
    public void cuts_a_capped_grid_below_the_icons_of_a_row() {
        // rows 80px apart from y=20, their icons ending (with the gap) 40px into the row, the last
        // labels 12px above the bottom, and 32px below the grid for the arrow strip and the margin
        ActionPopup.Layout layout = new ActionPopup.Layout(292, 32,
                new int[]{100, 180, 260}, new int[]{60, 140, 220}, 248);
        // fits below
        assertArrayEquals(new int[]{1, 0, 292}, ActionPopup.chooseSide(layout, 300, 100, 1000));
        // more room above: above, capped there; the room ends just after row 2, so the cut moves
        // to below the icons of row 2
        assertArrayEquals(new int[]{0, 0, 140 + 32}, ActionPopup.chooseSide(layout, 100, 194, 1000));
        // the room ends in the label of row 3: cut below its icons
        assertArrayEquals(new int[]{1, 0, 220 + 32}, ActionPopup.chooseSide(layout, 255, 100, 1000));
        // the room ends in the icons of row 3: cut below the icons of row 2 instead
        assertArrayEquals(new int[]{1, 0, 140 + 32}, ActionPopup.chooseSide(layout, 230, 100, 1000));
        // only the space below the last labels is cut: every label shows, so the scrollbar can fade
        assertArrayEquals(new int[]{1, 0, 285}, ActionPopup.chooseSide(layout, 285, 100, 1000));
        assertTrue(layout.showsAll(285));
        assertFalse(layout.showsAll(252));
        // no room for row 1 and the icons of row 2 on either side: covers the row, at most the
        // window, which ends in the label of row 3
        assertArrayEquals(new int[]{1, 1, 220 + 32}, ActionPopup.chooseSide(layout, 160, 110, 270));
        // the window ends in the icons of row 2: row 1 keeps its labels rather than show bare icons
        assertArrayEquals(new int[]{1, 1, 100 + 32}, ActionPopup.chooseSide(layout, 120, 110, 160));
    }

    @Test
    public void shows_what_fits_of_a_first_row_taller_than_the_room() {
        ActionPopup.Layout layout = new ActionPopup.Layout(300, 32,
                new int[]{140, 268}, new int[]{60, 180}, 256);
        // the window ends in the icons of row 1: there is nothing better to cut at
        assertArrayEquals(new int[]{1, 1, 80}, ActionPopup.chooseSide(layout, 50, 40, 80));
    }

    @Test
    public void caps_a_single_row_without_looking_for_another() {
        ActionPopup.Layout layout = new ActionPopup.Layout(172, 32,
                new int[]{140}, new int[]{60}, 128);
        // a single row can't move off its anchor's row by leaving one out: it covers the anchor
        assertArrayEquals(new int[]{1, 1, 60 + 32}, ActionPopup.chooseSide(layout, 120, 100, 150));
        assertArrayEquals(new int[]{1, 0, 172}, ActionPopup.chooseSide(layout, 172, 100, 150));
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
        int heightWithKeyboard = window.getHeight();
        frame[0] = full;
        middle.getViewTreeObserver().dispatchOnGlobalLayout();
        ShadowLooper.idleMainLooper();
        assertTrue(window.isShowing());
        assertFalse(window.isAboveAnchor());
        assertTrue(background.isArrowOnTop());
        assertTrue(background.isArrowShown());
        assertTrue(window.getHeight() >= heightWithKeyboard);

        // rotation in an activity that handles it itself changes the width: the popup closes
        Rect rotated = new Rect(full);
        rotated.right += 200;
        frame[0] = rotated;
        middle.getViewTreeObserver().dispatchOnGlobalLayout();
        ShadowLooper.idleMainLooper();
        assertFalse(window.isShowing());
        assertNull(popup.getPopup());
        // a layout after the popup closed changes nothing
        middle.getViewTreeObserver().dispatchOnGlobalLayout();
        ShadowLooper.idleMainLooper();
        assertNull(popup.getPopup());
    }

    @Test
    public void follows_its_row_when_the_row_moves() {
        View row = rowAt(0.1f);
        ActionPopup popup = new ActionPopup(activity)
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit);
        popup.show(row);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        assertFalse(window.isAboveAnchor());

        // e.g. the list above the row grows: now there is room only above it
        Rect frame = new Rect();
        row.getWindowVisibleDisplayFrame(frame);
        ((FrameLayout.LayoutParams) row.getLayoutParams()).topMargin = frame.height() - row.getHeight() - 20;
        row.requestLayout();
        ShadowLooper.idleMainLooper();
        assertTrue(window.isShowing());
        assertTrue(window.isAboveAnchor());
    }

    @Test
    public void marks_its_row_until_it_closes() {
        ActionPopup popup = new ActionPopup(activity).add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        Drawable mark = popup.highlight;
        // the overlay is the drawable's callback while it is on the row
        assertNotNull(mark.getCallback());
        popup.getPopup().dismiss();
        ShadowLooper.idleMainLooper();
        assertNull(mark.getCallback());

        // the row goes away: the popup closes and the mark goes with it
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        mark = popup.highlight;
        assertNotNull(mark.getCallback());
        ((ViewGroup) anchor.getParent()).removeView(anchor);
        ShadowLooper.idleMainLooper();
        assertFalse(window.isShowing());
        assertNull(mark.getCallback());
        assertNull(popup.getPopup());
    }

    @Test
    public void opens_once_the_keyboard_has_closed() {
        View middle = rowAt(0.4f);
        Rect full = new Rect();
        middle.getWindowVisibleDisplayFrame(full);
        Rect withKeyboard = new Rect(full);
        withKeyboard.bottom = full.bottom - 300;
        Rect[] frame = {withKeyboard};
        boolean[] keyboard = {true};
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            Rect visibleFrame(View anchor) {
                return new Rect(frame[0]);
            }

            @Override
            boolean keyboardShown(View anchor) {
                return keyboard[0];
            }
        }.add(R.drawable.ic_action_info, R.string.info);
        popup.show(middle);
        ShadowLooper.idleMainLooper();
        assertNull(popup.getPopup());
        // the row is marked at once
        assertNotNull(popup.highlight.getCallback());
        // a layout while the keyboard is still open waits on
        middle.getViewTreeObserver().dispatchOnGlobalLayout();
        assertNull(popup.getPopup());

        keyboard[0] = false;
        frame[0] = full;
        // a second tap while waiting is ignored
        popup.show(middle);
        middle.getViewTreeObserver().dispatchOnGlobalLayout();
        ShadowLooper.idleMainLooper();
        PopupWindow window = popup.getPopup();
        assertTrue(window.isShowing());
        // the fallback doesn't open it a second time
        ShadowLooper.idleMainLooper(ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertSame(window, popup.getPopup());
    }

    @Test
    public void waits_once_more_for_a_keyboard_still_closing() {
        boolean[] keyboard = {true};
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            boolean keyboardShown(View anchor) {
                return keyboard[0];
            }
        }.add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        ShadowLooper.idleMainLooper(ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertNull(popup.getPopup());
        // it closes during the second wait, which no layout tells
        keyboard[0] = false;
        ShadowLooper.idleMainLooper(ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertTrue(popup.getPopup().isShowing());
    }

    @Test
    public void does_not_open_over_a_keyboard_still_open_after_the_waits() {
        // e.g. the field was tapped again before any layout saw the keyboard close
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            boolean keyboardShown(View anchor) {
                return true;
            }
        }.add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        Drawable mark = popup.highlight;
        ShadowLooper.idleMainLooper(ActionPopup.KEYBOARD_WAITS * ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertNull(popup.getPopup());
        assertNull(mark.getCallback());
    }

    @Test
    public void does_not_open_in_a_window_that_lost_focus_while_waiting() {
        boolean[] keyboard = {true};
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            boolean keyboardShown(View anchor) {
                return keyboard[0];
            }
        }.add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        Drawable mark = popup.highlight;
        // e.g. a dialog opened, or the user went home
        controller.windowFocusChanged(false);
        keyboard[0] = false;
        ShadowLooper.idleMainLooper(ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertNull(popup.getPopup());
        assertNull(mark.getCallback());
    }

    @Test
    public void does_not_open_if_the_keyboard_comes_back() {
        boolean[] keyboard = {true};
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            boolean keyboardShown(View anchor) {
                return keyboard[0];
            }
        }.add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        Drawable mark = popup.highlight;
        keyboard[0] = false;
        anchor.getViewTreeObserver().dispatchOnGlobalLayout();
        // the field is tapped again
        keyboard[0] = true;
        anchor.getViewTreeObserver().dispatchOnGlobalLayout();
        ShadowLooper.idleMainLooper(2 * ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertNull(popup.getPopup());
        assertNull(mark.getCallback());
        // and a later tap works
        keyboard[0] = false;
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        assertTrue(popup.getPopup().isShowing());
    }

    @Test
    public void does_not_open_for_a_row_gone_while_waiting() {
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            boolean keyboardShown(View anchor) {
                return true;
            }
        }.add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        Drawable mark = popup.highlight;
        ViewGroup parent = (ViewGroup) anchor.getParent();
        parent.removeView(anchor);
        ShadowLooper.idleMainLooper(2 * ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertNull(popup.getPopup());
        assertNull(mark.getCallback());
        // the window's layouts no longer reach the wait
        parent.getViewTreeObserver().dispatchOnGlobalLayout();
        assertNull(popup.getPopup());
    }

    @Test
    public void opens_after_a_wait_if_the_window_does_not_resize_for_the_keyboard() {
        boolean[] keyboard = {true};
        ActionPopup popup = new ActionPopup(activity) {
            @Override
            boolean keyboardShown(View anchor) {
                return keyboard[0];
            }
        }.add(R.drawable.ic_action_info, R.string.info);
        popup.show(anchor);
        ShadowLooper.idleMainLooper();
        assertNull(popup.getPopup());
        keyboard[0] = false;
        // a floating keyboard: the frame stays the same, so no layout tells it closed
        anchor.getViewTreeObserver().dispatchOnGlobalLayout();
        assertNull(popup.getPopup());
        ShadowLooper.idleMainLooper(ActionPopup.KEYBOARD_WAIT_MS, TimeUnit.MILLISECONDS);
        assertTrue(popup.getPopup().isShowing());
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
