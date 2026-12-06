package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.divider.MaterialDivider;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.ActionSheetBinding;
import ru.orangesoftware.financisto.databinding.ActionSheetGridItemBinding;
import ru.orangesoftware.financisto.databinding.ActionSheetListItemBinding;

/**
 * A modal bottom sheet of actions. Up to four actions show as a grid of icons over labels; more show
 * as a list. Destructive actions come last, after a divider, in the error color. The listener gets
 * the position in the order the actions were added.
 */
public class ActionSheet {

    public interface OnActionClickListener {
        void onActionClicked(int position);
    }

    private static final int MAX_GRID_ACTIONS = 4;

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
    private CharSequence title;
    private OnActionClickListener listener;
    private BottomSheetDialog dialog;

    public ActionSheet(Context context) {
        this.context = context;
    }

    public ActionSheet add(@DrawableRes int iconId, @StringRes int titleId) {
        actions.add(new Action(iconId, titleId, false));
        return this;
    }

    /** An action that deletes or discards data. Add these after the others. */
    public ActionSheet addDestructive(@DrawableRes int iconId, @StringRes int titleId) {
        actions.add(new Action(iconId, titleId, true));
        return this;
    }

    public ActionSheet setTitle(CharSequence title) {
        this.title = title;
        return this;
    }

    public ActionSheet setOnActionClickListener(OnActionClickListener listener) {
        this.listener = listener;
        return this;
    }

    public int size() {
        return actions.size();
    }

    public void show() {
        if (dialog != null && dialog.isShowing()) {
            // a second tap while the sheet opens
            return;
        }
        BottomSheetDialog d = new BottomSheetDialog(context);
        dialog = d;
        LayoutInflater inflater = LayoutInflater.from(d.getContext());
        ActionSheetBinding content = ActionSheetBinding.inflate(inflater);
        content.title.setText(title);
        content.title.setVisibility(title != null ? View.VISIBLE : View.GONE);
        int errorColor = resolveColor(d.getContext(), androidx.appcompat.R.attr.colorError);
        if (isGrid()) {
            addGrid(d, inflater, content.actions, errorColor);
        } else {
            addList(d, inflater, content.list, errorColor);
        }
        d.setContentView(content.getRoot());
        BottomSheetBehavior<?> behavior = d.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        d.show();
    }

    private boolean isGrid() {
        return actions.size() <= MAX_GRID_ACTIONS;
    }

    private void addGrid(BottomSheetDialog d, LayoutInflater inflater, GridLayout grid, int errorColor) {
        int columns = Math.max(1, actions.size());
        grid.setVisibility(View.VISIBLE);
        grid.setColumnCount(columns);
        for (int i = 0; i < actions.size(); i++) {
            Action action = actions.get(i);
            ActionSheetGridItemBinding item = ActionSheetGridItemBinding.inflate(inflater, grid, false);
            item.icon.setImageResource(action.iconId);
            item.label.setText(action.titleId);
            if (action.destructive) {
                tint(item.icon, item.label, errorColor);
            }
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / columns), GridLayout.spec(i % columns, GridLayout.FILL, 1f));
            lp.width = 0;
            item.getRoot().setLayoutParams(lp);
            item.getRoot().setOnClickListener(onClick(d, i));
            grid.addView(item.getRoot());
        }
    }

    private void addList(BottomSheetDialog d, LayoutInflater inflater, android.widget.LinearLayout list, int errorColor) {
        list.setVisibility(View.VISIBLE);
        for (int i = 0; i < actions.size(); i++) {
            Action action = actions.get(i);
            if (action.destructive && i > 0 && !actions.get(i - 1).destructive) {
                MaterialDivider divider = new MaterialDivider(d.getContext());
                int margin = Math.round(8 * context.getResources().getDisplayMetrics().density);
                android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, margin, 0, margin);
                list.addView(divider, lp);
            }
            ActionSheetListItemBinding item = ActionSheetListItemBinding.inflate(inflater, list, false);
            item.icon.setImageResource(action.iconId);
            item.label.setText(action.titleId);
            if (action.destructive) {
                tint(item.icon, item.label, errorColor);
            }
            item.getRoot().setOnClickListener(onClick(d, i));
            list.addView(item.getRoot());
        }
    }

    private View.OnClickListener onClick(BottomSheetDialog d, int position) {
        return v -> {
            d.dismiss();
            if (listener != null) {
                listener.onActionClicked(position);
            }
        };
    }

    private static void tint(android.widget.ImageView icon, TextView label, int color) {
        icon.setImageTintList(ColorStateList.valueOf(color));
        label.setTextColor(color);
    }

    private static int resolveColor(Context context, int attr) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attr, value, true);
        return value.resourceId != 0 ? context.getColor(value.resourceId) : value.data;
    }

    /** The sheet on screen, or null; for tests. */
    public BottomSheetDialog getDialog() {
        return dialog;
    }

}
