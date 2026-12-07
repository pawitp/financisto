package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.PopupWindow;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;


import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.ActionPopupBinding;
import ru.orangesoftware.financisto.databinding.ActionPopupItemBinding;

/**
 * A popup of actions that opens at the view it is for (below it, or above it when there is no room
 * below), as a grid of icons over labels, three to a row, in the order they were added. These are the
 * positions of the old quick-action popup, so the actions stay where people expect them. The
 * listener gets the position in the order the actions were added. An arrow on the popup's edge points at the view, as in the old popup.
 */
public class ActionPopup {

    public interface OnActionClickListener {
        void onActionClicked(int position);
    }

    private static final int COLUMNS = 3;
    private static final int CELL_WIDTH_DP = 120;
    private static final int SCREEN_MARGIN_DP = 8;
    private static final int ARROW_WIDTH_DP = 24;
    private static final int ARROW_HEIGHT_DP = 12;
    /** Less room than this on both sides of the anchor, and the popup may cover it. */
    private static final int MIN_HEIGHT_DP = 120;

    private static final class Action {
        final int iconId, titleId;

        Action(int iconId, int titleId) {
            this.iconId = iconId;
            this.titleId = titleId;
        }
    }

    private final Context context;
    private final List<Action> actions = new ArrayList<>();
    private OnActionClickListener listener;
    private PopupWindow popup;

    public ActionPopup(Context context) {
        this.context = context;
    }

    public ActionPopup add(@DrawableRes int iconId, @StringRes int titleId) {
        actions.add(new Action(iconId, titleId));
        return this;
    }

    public ActionPopup setOnActionClickListener(OnActionClickListener listener) {
        this.listener = listener;
        return this;
    }

    public int size() {
        return actions.size();
    }

    /** Opens the popup at {@code anchor}, usually the list row or button that was pressed. */
    public void show(View anchor) {
        if (popup != null && popup.isShowing()) {
            // a second tap while the popup is open
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(context);
        ActionPopupBinding content = ActionPopupBinding.inflate(inflater);
        int columns = Math.max(1, Math.min(COLUMNS, actions.size()));
        float density = context.getResources().getDisplayMetrics().density;
        int margin = Math.round(SCREEN_MARGIN_DP * density);
        Rect frame = new Rect();
        anchor.getWindowVisibleDisplayFrame(frame);
        int width = Math.min(frame.width() - 2 * margin, Math.round(CELL_WIDTH_DP * density) * columns);

        float elevation = 8 * density;
        ArrowPopupBackground background = new ArrowPopupBackground(
                context.getColor(R.color.ui_popup),
                // the outline keeps the edge visible where the shadow is faint, e.g. light grey on white
                context.getColor(R.color.ui_popup_stroke), density,
                16 * density, ARROW_WIDTH_DP * density, ARROW_HEIGHT_DP * density);
        int arrowHeight = Math.round(background.getArrowHeight());
        View root = content.getRoot();
        // room for the arrow on either side: the window can move to the other side of the anchor
        root.setPadding(0, arrowHeight, 0, arrowHeight);

        PopupWindow p = new PopupWindow(root, width, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup = p;
        addGrid(p, inflater, content.actions, columns);
        root.setAccessibilityPaneTitle(context.getString(R.string.actions));
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int wanted = root.getMeasuredHeight();

        // below the anchor if it fits there, else on the side with more room, capped to that room so
        // the popup never covers its row (e.g. in landscape or at a large font size); the grid scrolls
        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        int spaceBelow = frame.bottom - margin - (location[1] + anchor.getHeight());
        int spaceAbove = location[1] - (frame.top + margin);
        boolean below = wanted <= spaceBelow || spaceBelow >= spaceAbove;
        int space = below ? spaceBelow : spaceAbove;
        // too little room on either side, e.g. a row as tall as the window: let it overlap the row
        boolean overlap = space < Math.min(wanted, Math.round(MIN_HEIGHT_DP * density));
        int height = overlap ? Math.min(wanted, frame.height() - 2 * margin) : Math.min(wanted, space);
        p.setHeight(height);
        p.setBackgroundDrawable(background);
        p.setElevation(elevation);
        p.setOutsideTouchable(true);

        // centered on the anchor, but kept on screen
        int x = location[0] + (anchor.getWidth() - width) / 2;
        x = Math.max(frame.left + margin, Math.min(x, frame.right - margin - width));
        p.showAsDropDown(anchor, x - location[0], below || overlap ? 0 : -(anchor.getHeight() + height));
        // the arrow takes its side from the window's state_above_anchor, which also follows later
        // moves, e.g. when the keyboard closes
        background.setArrowX(location[0] + anchor.getWidth() / 2f - x);

        // close with the screen it belongs to instead of leaking the window or pointing at the wrong
        // place: when the row goes away, or when the window changes width, e.g. on rotation in the
        // activities that handle orientation changes themselves (a height change is the keyboard)
        View.OnAttachStateChangeListener detach = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                p.dismiss();
            }
        };
        View window = anchor.getRootView();
        View.OnLayoutChangeListener resize = (v, l, t, r, bottom, oldL, oldT, oldR, oldBottom) -> {
            if (r - l != oldR - oldL) {
                p.dismiss();
            }
        };
        anchor.addOnAttachStateChangeListener(detach);
        window.addOnLayoutChangeListener(resize);
        p.setOnDismissListener(() -> {
            anchor.removeOnAttachStateChangeListener(detach);
            window.removeOnLayoutChangeListener(resize);
            // don't keep the closed window, and with it the screen's views, until the next show
            if (popup == p) {
                popup = null;
            }
        });
    }

    private void addGrid(PopupWindow p, LayoutInflater inflater, GridLayout grid, int columns) {
        grid.setColumnCount(columns);
        for (int i = 0; i < actions.size(); i++) {
            Action action = actions.get(i);
            ActionPopupItemBinding item = ActionPopupItemBinding.inflate(inflater, grid, false);
            item.icon.setImageResource(action.iconId);
            item.label.setText(action.titleId);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / columns), GridLayout.spec(i % columns, GridLayout.FILL, 1f));
            lp.width = 0;
            item.getRoot().setLayoutParams(lp);
            int position = i;
            item.getRoot().setOnClickListener(v -> {
                p.dismiss();
                if (listener != null) {
                    listener.onActionClicked(position);
                }
            });
            grid.addView(item.getRoot());
        }
    }

    /** The popup on screen, or null once it is closed; for tests. */
    public PopupWindow getPopup() {
        return popup;
    }

}
