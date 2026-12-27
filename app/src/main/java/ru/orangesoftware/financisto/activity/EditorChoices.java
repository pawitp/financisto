package ru.orangesoftware.financisto.activity;

import android.app.Dialog;
import android.content.Context;
import android.view.WindowInsets;
import android.widget.ScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import ru.orangesoftware.financisto.model.Category;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.MyEntity;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Ranked shortcuts and a full picker in the original list order. */
final class EditorChoices extends LinearLayout {
    private final TextView title;
    private final LinearLayout actions;
    private final LinearLayout rows;
    private final int columns;
    private final int limit;
    private final Consumer<MyEntity> choose;
    private final List<Item> items = new ArrayList<>();
    private final List<Item> all = new ArrayList<>();
    private final int listId;
    private long selectedId;
    private Dialog picker;
    private TextView createFirst;
    private boolean split;
    private record Item(MyEntity entity, EntityIcon icon, String parent) {}

    EditorChoices(LinearLayout parent, int label, int listId, int columns, int limit,
                  Consumer<MyEntity> choose) {
        super(parent.getContext());
        this.columns = columns;
        this.listId = listId;
        this.limit = limit;
        this.choose = choose;
        setOrientation(VERTICAL);
        parent.addView(this, new LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        actions = new LinearLayout(getContext());
        actions.setGravity(Gravity.CENTER_VERTICAL);
        addView(actions);
        title = text(16);
        title.setText(label);
        title.setAccessibilityHeading(true);
        actions.addView(title, new LayoutParams(0, WRAP_CONTENT, 1));
        action(listId, R.string.editor_list, this::showPicker).setContentDescription(
                getContext().getString(R.string.editor_list_description, getContext().getString(label)));
        rows = new LinearLayout(getContext());
        rows.setOrientation(VERTICAL);
        addView(rows);
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private TextView text(int size) {
        TextView v = new TextView(getContext());
        v.setTextSize(size);
        v.setTextColor(getContext().getColor(R.color.ui_text));
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    TextView action(int id, int label, Runnable run) {
        TextView v = text(14);
        v.setId(id);
        v.setText(label);
        v.setMinWidth(dp(48));
        v.setMinHeight(dp(48));
        v.setGravity(Gravity.CENTER);
        v.setTextColor(getContext().getColor(R.color.ui_accent));
        v.setOnClickListener(view -> run.run());
        actions.addView(v, 1);
        return v;
    }

    <T extends MyEntity> void populate(List<T> entities, Map<Long, Integer> counts, Function<T, EntityIcon> icon) {
        items.clear();
        all.clear();
        if (listId == R.id.project) { // a category is required
            MyEntity none = new MyEntity();
            none.id = 0;
            none.title = getContext().getString(R.string.no_project);
            all.add(new Item(none, null, null));
        }
        List<Category> parents = new ArrayList<>();
        for (T e : entities) {
            if (e.id <= 0) continue;
            String parent = null;
            if (e instanceof Category c) {
                while (!parents.isEmpty() && parents.get(parents.size() - 1).right < c.left) {
                    parents.remove(parents.size() - 1);
                }
                if (!parents.isEmpty()) {
                    parent = parents.stream().map(p -> p.title)
                            .collect(java.util.stream.Collectors.joining(" › "));
                }
                parents.add(c);
            }
            Item item = new Item(e, icon.apply(e), parent);
            all.add(item);
            items.add(item);
        }
        items.sort((a,b) -> Integer.compare(counts.getOrDefault(b.entity.id, 0), counts.getOrDefault(a.entity.id, 0)));
        select(0);
        updateActions();
    }

    /** With nothing to choose from yet, the full list gives way to making the first entry. */
    void offerCreate(int label, Runnable create) {
        createFirst = action(NO_ID, label, create);
        createFirst.setPadding(dp(8), 0, dp(8), 0); // the inset short labels get from their minimum width
        updateActions();
    }

    private void updateActions() {
        boolean create = createFirst != null && items.isEmpty();
        if (createFirst != null) createFirst.setVisibility(create && !split ? VISIBLE : GONE);
        actions.findViewById(listId).setVisibility(create || split ? GONE : VISIBLE);
    }

    void showSplit(boolean split) {
        this.split = split;
        title.setText(split ? R.string.editor_split_items : R.string.category);
        rows.setVisibility(split ? GONE : VISIBLE);
        updateActions();
    }

    void selectAccount(Account account) {
        // An existing entry may refer to an account outside the active picker.
        if (items.stream().noneMatch(i -> i.entity.id == account.id)) {
            Item extra = new Item(account, EntityIcon.account(account), null);
            items.add(extra);
            all.add(extra);
        }
        select(account.id);
    }

    void select(long id) {
        selectedId = id;
        rows.removeAllViews();
        List<Item> shown = new ArrayList<>(items.subList(0, Math.min(limit, items.size())));
        for (int i = limit; i < items.size(); i++) {
            if (items.get(i).entity.id == id) {
                shown.set(limit - 1, items.get(i));
                break;
            }
        }
        addRows(rows, shown, columns, false);
    }

    private void showPicker() {
        if (picker != null) return;
        Dialog dialog = new Dialog(getContext(), R.style.AppTheme_NoActionBar);
        picker = dialog;
        dialog.setOnDismissListener(ignored -> picker = null);
        dialog.setContentView(R.layout.editor_picker);
        dialog.getWindow().setLayout(MATCH_PARENT, MATCH_PARENT);
        dialog.findViewById(android.R.id.content).setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });
        MaterialToolbar toolbar = dialog.findViewById(R.id.picker_toolbar);
        if (listId == R.id.account_from) toolbar.setTitle(R.string.editor_from_account);
        else if (listId == R.id.account_to) toolbar.setTitle(R.string.editor_to_account);
        else toolbar.setTitle(title.getText());
        toolbar.setNavigationOnClickListener(v -> dialog.dismiss());
        LinearLayout content = dialog.findViewById(R.id.picker_items);
        ScrollView scroll = dialog.findViewById(R.id.picker_scroll);
        addRows(content, all, 2, true);
        dialog.show();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).entity.id == selectedId) {
                View row = content.getChildAt(i / 2);
                scroll.post(() -> {
                    if (row.getBottom() > scroll.getHeight()) {
                        scroll.scrollTo(0, row.getTop() - scroll.getHeight() / 3);
                    }
                });
                break;
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (picker != null) picker.dismiss();
        super.onDetachedFromWindow();
    }

    private void addRows(LinearLayout container, List<Item> shown, int columns, boolean full) {
        LinearLayout row = null;
        for (int i = 0; i < shown.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(getContext());
                row.setWeightSum(columns);
                row.setBaselineAligned(false);
                container.addView(row);
            }
            Item item = shown.get(i);
            boolean selected = item.entity.id == selectedId;
            TextView v = tile(item, selected);
            if (full) {
                v.setMaxLines(Integer.MAX_VALUE);
                if (item.parent != null) {
                    SpannableString name = new SpannableString(item.parent + "\n" + item.entity.title);
                    name.setSpan(new RelativeSizeSpan(.8f), 0, item.parent.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    v.setText(name);
                    v.setContentDescription(name);
                }
                v.setOnClickListener(view -> {
                    picker.dismiss();
                    if (!selected) choose.accept(item.entity);
                });
            }
            LayoutParams p = new LayoutParams(0, MATCH_PARENT, 1);
            if (i % columns != 0) p.setMarginStart(dp(8));
            p.bottomMargin = dp(6);
            row.addView(v, p);
        }
        // Fill a short last row so its tiles line up with the columns above. The filler must
        // match the row height too: one fixed-height child makes the row ignore the tiles' height.
        for (int i = shown.size(); row != null && i % columns != 0; i++) {
            LayoutParams p = new LayoutParams(0, MATCH_PARENT, 1);
            p.setMarginStart(dp(8));
            row.addView(new View(getContext()), p);
        }
    }

    private TextView tile(Item item, boolean selected) {
        Context context = getContext();
        MyEntity entity = item.entity;
        TextView v = text(15);
        v.setMinHeight(dp(54));
        v.setPaddingRelative(dp(9),dp(4),dp(8),dp(4));
        v.setMaxLines(2);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setSelected(selected);
        v.setContentDescription(entity.title);
        String title = entity.title;
        int separator = title.indexOf(" - ");
        if (entity instanceof Account && separator > 0) {
            SpannableString caption = new SpannableString(title.substring(0, separator + 2) + "\n" + title.substring(separator + 3));
            caption.setSpan(new RelativeSizeSpan(.78f), 0, separator + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setText(caption);
        } else {
            v.setText(title);
        }
        GradientDrawable shape = new GradientDrawable();
        int accent = context.getColor(R.color.ui_accent);
        shape.setColor(context.getColor(R.color.ui_button));
        shape.setCornerRadius(dp(12));
        if (selected) {
            shape.setColor(androidx.core.graphics.ColorUtils.blendARGB(context.getColor(R.color.ui_background), accent, .19f));
            shape.setStroke(dp(1), accent);
            v.setTextColor(accent);
            android.graphics.drawable.Drawable check = context.getDrawable(R.drawable.symbol_check).mutate();
            check.setTint(accent);
            check.setBounds(0,0,dp(18),dp(18));
            v.setCompoundDrawablesRelative(null, null, check, null);
        }
        v.setBackground(shape);
        if (item.icon != null) {
            android.graphics.drawable.Drawable drawable = item.icon.drawable(context);
            drawable.setBounds(0, 0, dp(24), dp(24));
            v.setCompoundDrawablesRelative(drawable, null, v.getCompoundDrawablesRelative()[2], null);
        }
        v.setCompoundDrawablePadding(dp(6));
        v.setOnClickListener(view -> choose.accept(entity));
        return v;
    }

    /** One bounded read for all shortcuts, with stable list order for tied counts. */
    static final class Usage {
        final Map<Long,Integer> from = new HashMap<>(), to = new HashMap<>(),
                categories = new HashMap<>(), projects = new HashMap<>();

        Usage(android.database.sqlite.SQLiteDatabase db, boolean transfer) {
            String sql = "SELECT from_account_id,to_account_id,category_id,project_id FROM transactions "
                    + "WHERE is_template=0 AND parent_id=0 AND to_account_id " + (transfer ? ">0" : "=0")
                    + " ORDER BY _id DESC LIMIT 500";
            try (Cursor c = db.rawQuery(sql, null)) {
                while (c.moveToNext()) {
                    from.merge(c.getLong(0), 1, Integer::sum);
                    to.merge(c.getLong(1), 1, Integer::sum);
                    categories.merge(c.getLong(2), 1, Integer::sum);
                    projects.merge(c.getLong(3), 1, Integer::sum);
                }
            }
        }
    }
}
