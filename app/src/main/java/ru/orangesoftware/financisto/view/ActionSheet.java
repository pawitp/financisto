package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;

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
        View content = inflater.inflate(R.layout.action_sheet, null);
        TextView titleView = content.findViewById(R.id.title);
        titleView.setText(title);
        titleView.setVisibility(title != null ? View.VISIBLE : View.GONE);
        GridLayout grid = content.findViewById(R.id.actions);
        int columns = numColumns > 0 ? numColumns : defaultColumns(actions.size());
        grid.setColumnCount(columns);
        for (int i = 0; i < actions.size(); i++) {
            int[] action = actions.get(i);
            View item = inflater.inflate(R.layout.action_sheet_item, grid, false);
            ((ImageView) item.findViewById(R.id.icon)).setImageResource(action[0]);
            ((TextView) item.findViewById(R.id.label)).setText(action[1]);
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
        dialog.setContentView(content);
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
