package ru.orangesoftware.financisto.adapter;

import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.divider.MaterialDividerItemDecoration;

/** Common setup for the RecyclerViews that show the app's lists. */
public final class ItemLists {

    private ItemLists() {
    }

    /** A vertical list with a divider between rows, as ListView drew. */
    public static void setUp(RecyclerView list) {
        list.setLayoutManager(new LinearLayoutManager(list.getContext()));
        MaterialDividerItemDecoration divider = new MaterialDividerItemDecoration(list.getContext(), LinearLayoutManager.VERTICAL);
        divider.setLastItemDecorated(false);
        list.addItemDecoration(divider);
    }

    /** Shows the empty view instead of the list while the adapter has no rows. */
    public static void showEmptyView(RecyclerView list, @Nullable View emptyView) {
        if (emptyView == null) {
            return;
        }
        RecyclerView.Adapter<?> adapter = list.getAdapter();
        boolean empty = adapter == null || adapter.getItemCount() == 0;
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

}
