package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.ActionPopupBinding;
import ru.orangesoftware.financisto.databinding.ActionPopupItemBinding;

/**
 * A popup of actions that opens at the view it is for (below it, or above it when there is no room
 * below), as a grid of icons over labels, three to a row, in the order they were added. These are the
 * positions of the old quick-action popup, so the actions stay where people expect them. Destructive
 * actions are shown in the error color where they stand. The listener gets the position in the
 * order the actions were added. An arrow on the popup's edge points at the view, as in the old popup.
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

    private static final class Action {
        final int iconId, titleId;
        final boolean destructive;

        Action(int iconId, int titleId, boolean destructive) {
            this.iconId = iconId;
            this.titleId = titleId;
            this.destructive = destructive;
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
        actions.add(new Action(iconId, titleId, false));
        return this;
    }

    /** An action that deletes or discards data, shown in the error color. */
    public ActionPopup addDestructive(@DrawableRes int iconId, @StringRes int titleId) {
        actions.add(new Action(iconId, titleId, true));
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
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        // at most the visible window, e.g. in landscape at a large font size; the grid then scrolls
        p.setHeight(Math.min(root.getMeasuredHeight(), frame.height() - 2 * margin));
        p.setBackgroundDrawable(background);
        p.setElevation(elevation);
        p.setOutsideTouchable(true);

        // centered on the anchor, but kept on screen
        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        int x = location[0] + (anchor.getWidth() - width) / 2;
        x = Math.max(frame.left + margin, Math.min(x, frame.right - margin - width));
        p.showAsDropDown(anchor, x - location[0], 0);
        // the window opens above the anchor when there is no room below; the arrow follows the side
        background.setArrowX(location[0] + anchor.getWidth() / 2f - x);
        // close with the screen it belongs to, e.g. on rotation, instead of leaking the window
        View.OnAttachStateChangeListener detach = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                p.dismiss();
            }
        };
        anchor.addOnAttachStateChangeListener(detach);
        p.setOnDismissListener(() -> anchor.removeOnAttachStateChangeListener(detach));
    }

    private void addGrid(PopupWindow p, LayoutInflater inflater, GridLayout grid, int columns) {
        int errorColor = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorError, 0xFFB3261E);
        grid.setColumnCount(columns);
        for (int i = 0; i < actions.size(); i++) {
            Action action = actions.get(i);
            ActionPopupItemBinding item = ActionPopupItemBinding.inflate(inflater, grid, false);
            item.icon.setImageResource(action.iconId);
            item.label.setText(action.titleId);
            if (action.destructive) {
                tint(item.icon, item.label, errorColor);
            }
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

    private static void tint(ImageView icon, TextView label, int color) {
        icon.setImageTintList(ColorStateList.valueOf(color));
        label.setTextColor(color);
    }

    /** The popup on screen, or null; for tests. */
    public PopupWindow getPopup() {
        return popup;
    }

}
