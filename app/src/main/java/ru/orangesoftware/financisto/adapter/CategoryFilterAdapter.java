package ru.orangesoftware.financisto.adapter;

import android.content.Context;
import android.util.LongSparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Filter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.model.Category;

/**
 * Suggestions for a category typed in: the categories whose title contains the text, in any case.
 * The item id is the category's id.
 */
public class CategoryFilterAdapter extends MyEntityAdapter<Category> {

    /** Replaced, never changed: the filter reads it on its own thread. */
    private volatile List<Category> all;
    private final LongSparseArray<EntityIcon> icons;
    private final Filter filter = new Filter() {
        @Override
        protected FilterResults performFiltering(CharSequence constraint) {
            List<Category> matches = matching(all, constraint);
            FilterResults results = new FilterResults();
            results.values = matches;
            results.count = matches.size();
            return results;
        }

        @Override
        @SuppressWarnings("unchecked")
        protected void publishResults(CharSequence constraint, FilterResults results) {
            setNotifyOnChange(false);
            clear();
            addAll((List<Category>) results.values);
            notifyDataSetChanged();
        }

        @Override
        public CharSequence convertResultToString(Object result) {
            return ((Category) result).title;
        }
    };

    public CategoryFilterAdapter(Context context, List<Category> categories, LongSparseArray<EntityIcon> icons) {
        super(context, android.R.layout.simple_dropdown_item_1line, android.R.id.text1, new ArrayList<>(categories));
        this.all = new ArrayList<>(categories);
        this.icons = icons;
    }

    /** Suggests these categories from now on, for one added while the editor is open. */
    public void setCategories(List<Category> categories) {
        all = new ArrayList<>(categories);
    }

    static List<Category> matching(List<Category> categories, CharSequence constraint) {
        String text = constraint == null ? "" : constraint.toString().trim().toLowerCase(Locale.getDefault());
        if (text.isEmpty()) {
            return new ArrayList<>(categories);
        }
        List<Category> matches = new ArrayList<>();
        for (Category c : categories) {
            if (c.title != null && c.title.toLowerCase(Locale.getDefault()).contains(text)) {
                matches.add(c);
            }
        }
        return matches;
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        View row = super.getView(position, convertView, parent);
        Category category = getItem(position);
        TextView title = row.findViewById(android.R.id.text1);
        title.setText(category.title);
        EntityIcon.bind(title, icons.get(category.id));
        return row;
    }

    @NonNull
    @Override
    public Filter getFilter() {
        return filter;
    }
}
