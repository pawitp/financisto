package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.ActionSheetBinding;
import ru.orangesoftware.financisto.databinding.ActionSheetItemBinding;

/**
 * A modal bottom sheet with a grid of actions, each an icon over a label.
 */
public class ActionSheet {

    public interface OnActionClickListener {
        void onActionClicked(int position);
    }

    private final Context context;
    private final List<int[]> actions = new ArrayList<>();
    private CharSequence title;
    private int numColumns;
    private OnActionClickListener listener;
    private BottomSheetDialog dialog;

    public ActionSheet(Context context) {
        this.context = context;
    }

    public ActionSheet add(@DrawableRes int iconId, @StringRes int titleId) {
        actions.add(new int[]{iconId, titleId});
        return this;
    }

    public ActionSheet setTitle(CharSequence title) {
        this.title = title;
        return this;
    }

    public ActionSheet setNumColumns(int numColumns) {
        this.numColumns = numColumns;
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
        dialog = new BottomSheetDialog(context);
        LayoutInflater inflater = LayoutInflater.from(dialog.getContext());
        ActionSheetBinding content = ActionSheetBinding.inflate(inflater);
        TextView titleView = content.title;
        titleView.setText(title);
        titleView.setVisibility(title != null ? View.VISIBLE : View.GONE);
        GridLayout grid = content.actions;
        int columns = numColumns > 0 ? numColumns : defaultColumns(actions.size());
        grid.setColumnCount(columns);
        for (int i = 0; i < actions.size(); i++) {
            int[] action = actions.get(i);
            ActionSheetItemBinding itemBinding = ActionSheetItemBinding.inflate(inflater, grid, false);
            itemBinding.icon.setImageResource(action[0]);
            itemBinding.label.setText(action[1]);
            View item = itemBinding.getRoot();
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / columns), GridLayout.spec(i % columns, GridLayout.FILL, 1f));
            lp.width = 0;
            item.setLayoutParams(lp);
            final int position = i;
            item.setOnClickListener(v -> {
                dialog.dismiss();
                if (listener != null) {
                    listener.onActionClicked(position);
                }
            });
            grid.addView(item);
        }
        dialog.setContentView(content.getRoot());
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();
    }

    /** The sheet on screen, or null; for tests. */
    public BottomSheetDialog getDialog() {
        return dialog;
    }

    static int defaultColumns(int count) {
        return Math.max(1, Math.min(count, count == 4 ? 4 : 3));
    }

}
