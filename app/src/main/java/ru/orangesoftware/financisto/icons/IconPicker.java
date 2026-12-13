package ru.orangesoftware.financisto.icons;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Gravity;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.Drawable;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.tabs.TabLayout;

import java.util.function.Supplier;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.EntityIconPickerBinding;

import static ru.orangesoftware.financisto.icons.EntityIcon.dp;

/** Editor-local choice. Only saving the enclosing editor writes to the database. */
public final class IconPicker {
    private static final String STATE = "entityIconChoice";
    private final TextView row;
    private final EditText title;
    private final Context context;
    private final Supplier<EntityIcon> defaults;
    private String choice;

    public IconPicker(LinearLayout layout, EditText title, String saved, Bundle state,
                      Supplier<EntityIcon> defaults) {
        this.context = layout.getContext();
        this.title = title;
        this.defaults = defaults;
        choice = state != null && state.containsKey(STATE) ? state.getString(STATE) : saved;
        row = new TextView(context);
        row.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        row.setTextColor(context.getColor(R.color.ui_text));
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        row.setPaddingRelative(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        row.setMinHeight(dp(context, 56));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOnClickListener(v -> new PickerSheet().show());
        layout.addView(row);
        refresh();
    }

    public void saveState(Bundle out) {
        out.putString(STATE, choice);
    }

    public String choice() {
        return choice;
    }

    public void refresh() {
        EntityIcon icon = EntityIcon.resolve(choice, defaults.get());
        String description = context.getString(R.string.entity_icon_summary,
                context.getString(icon.symbol().label), context.getString(icon.color().label));
        row.setText(context.getString(R.string.entity_icon_title) + "\n" + description);
        Drawable edit = context.getDrawable(R.drawable.symbol_edit);
        edit.setBounds(0, 0, edit.getIntrinsicWidth(), edit.getIntrinsicHeight());
        row.setCompoundDrawablesRelative(icon.largeDrawable(context), null, edit, null);
        row.setCompoundDrawablePadding(dp(context, 12));
    }

    private final class PickerSheet implements View.OnAttachStateChangeListener {
        @Override public void onViewAttachedToWindow(View v) {}
        @Override public void onViewDetachedFromWindow(View v) { dialog.dismiss(); }

        private final EntityIconPickerBinding binding = EntityIconPickerBinding.inflate(LayoutInflater.from(context));
        private final BottomSheetDialog dialog = new BottomSheetDialog(context);
        private EntityIcon selected = EntityIcon.resolve(choice, defaults.get());

        void show() {
            dialog.setContentView(binding.getRoot());
            int available = context.getResources().getConfiguration().screenWidthDp - 32;
            int columns = Math.max(1, available / 48);
            binding.colors.setColumnCount(Math.min(6, columns));
            binding.symbols.setColumnCount(Math.min(5, columns));
            EntityIcon initial = selected;
            binding.done.setOnClickListener(v -> finish(selected.equals(initial) ? choice : selected.key()));
            binding.reset.setOnClickListener(v -> finish(null));
            int group = 0;
            for (Symbol symbol : Symbol.values()) {
                if (group != symbol.group) {
                    group = symbol.group;
                    binding.groups.addTab(binding.groups.newTab().setText(group).setTag(group),
                            group == selected.symbol().group);
                }
            }
            binding.groups.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                @Override public void onTabSelected(TabLayout.Tab tab) {
                    showSymbols((int) tab.getTag());
                }
                @Override public void onTabUnselected(TabLayout.Tab tab) {}
                @Override public void onTabReselected(TabLayout.Tab tab) {}
            });
            for (IconColor color : IconColor.values()) {
                ImageView cell = cell(binding.colors, color.label, color);
                cell.setOnClickListener(v -> {
                    selected = new EntityIcon(selected.symbol(), color);
                    preview();
                });
            }
            showSymbols(selected.symbol().group);
            dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
            dialog.show();
            // The selected group can be beyond the visible tabs until the sheet has been measured.
            binding.groups.post(() -> binding.groups.setScrollPosition(binding.groups.getSelectedTabPosition(), 0f, true));
            row.addOnAttachStateChangeListener(this);
            dialog.setOnDismissListener(d -> row.removeOnAttachStateChangeListener(this));
        }

        private void finish(String key) {
            choice = key;
            refresh();
            dialog.dismiss();
        }

        private void showSymbols(int group) {
            binding.symbols.removeAllViews();
            for (Symbol symbol : Symbol.values()) {
                if (symbol.group != group) continue;
                ImageView cell = cell(binding.symbols, symbol.label, symbol);
                cell.setScaleType(ImageView.ScaleType.FIT_CENTER);
                cell.setImageDrawable(context.getDrawable(symbol.drawable).mutate());
                cell.setOnClickListener(v -> {
                    selected = new EntityIcon(symbol, selected.color());
                    preview();
                });
            }
            preview();
        }

        private ImageView cell(GridLayout grid, int label, Object value) {
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            params.width = 0;
            params.height = dp(context, 52);
            ImageView cell = new ImageView(context);
            cell.setTag(value);
            cell.setFocusable(true);
            cell.setContentDescription(context.getString(label));
            cell.setScaleType(ImageView.ScaleType.CENTER);
            grid.addView(cell, params);
            return cell;
        }

        private void preview() {
            binding.preview.setText(title.length() == 0 ? context.getString(selected.symbol().label) : title.getText());
            binding.preview.setCompoundDrawablesRelative(selected.largeDrawable(context), null, null, null);
            binding.colorName.setText(context.getString(R.string.entity_icon_summary,
                    context.getString(selected.symbol().label), context.getString(selected.color().label)));
            int accent = context.getColor(selected.color().color);
            for (int i = 0; i < binding.symbols.getChildCount(); i++) {
                ImageView cell = (ImageView) binding.symbols.getChildAt(i);
                Symbol symbol = (Symbol) cell.getTag();
                cell.setSelected(symbol == selected.symbol());
                symbol.tint(cell.getDrawable(), cell.isSelected() ? accent : context.getColor(R.color.ui_icon));
                GradientDrawable shape = new GradientDrawable();
                shape.setCornerRadius(dp(context, 10));
                shape.setColor(cell.isSelected() ? ColorUtils.setAlphaComponent(accent, 36) : Color.TRANSPARENT);
                if (cell.isSelected()) shape.setStroke(dp(context, 1), accent);
                cell.setBackground(new InsetDrawable(shape, dp(context, 3)));
                // InsetDrawable sets its own padding when assigned as the background.
                int inset = (cell.getLayoutParams().height
                        - context.getResources().getDimensionPixelSize(R.dimen.entity_icon_large)) / 2;
                cell.setPadding(0, inset, 0, inset);
            }
            for (int i = 0; i < binding.colors.getChildCount(); i++) {
                ImageView cell = (ImageView) binding.colors.getChildAt(i);
                IconColor color = (IconColor) cell.getTag();
                cell.setSelected(color == selected.color());
                int tint = context.getColor(color.color);
                GradientDrawable swatch = new GradientDrawable();
                swatch.setShape(GradientDrawable.OVAL);
                swatch.setSize(dp(context, 34), dp(context, 34));
                swatch.setColor(tint);
                cell.setImageDrawable(swatch);
                if (cell.isSelected()) {
                    Drawable check = context.getDrawable(R.drawable.symbol_check).mutate();
                    check.setTint(ColorUtils.calculateLuminance(tint) > 0.18 ? Color.BLACK : Color.WHITE);
                    cell.setForeground(check);
                    cell.setForegroundGravity(Gravity.CENTER);
                } else {
                    cell.setForeground(null);
                }
            }
        }
    }
}
