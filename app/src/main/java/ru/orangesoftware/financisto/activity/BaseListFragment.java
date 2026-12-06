package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.adapter.ItemLists;

/**
 * Fragment showing a layout that contains a RecyclerView with id {@code @android:id/list} and,
 * optionally, an empty view with id {@code @android:id/empty}: the fragment counterpart of the
 * deprecated {@code ListActivity}.
 * <p>
 * Arguments are exposed as {@link #getIntent()} so screens that used to be activities can read
 * their extras the same way, whether they are hosted by {@link SingleFragmentActivity} or by
 * {@link MainActivity}.
 */
public abstract class BaseListFragment extends Fragment implements ResultStarter {

    private final int layoutId;
    private final ResultLauncher resultLauncher = new ResultLauncher(this, this::onResult);

    private RecyclerView listView;
    private View emptyView;
    private ItemListAdapter<?> listAdapter;
    private final RecyclerView.AdapterDataObserver emptyViewObserver = new RecyclerView.AdapterDataObserver() {
        @Override
        public void onChanged() {
            updateEmptyView();
        }

        @Override
        public void onItemRangeInserted(int positionStart, int itemCount) {
            updateEmptyView();
        }

        @Override
        public void onItemRangeRemoved(int positionStart, int itemCount) {
            updateEmptyView();
        }
    };
    private Intent intent;

    protected BaseListFragment(int layoutId) {
        this.layoutId = layoutId;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        resultLauncher.restore(savedInstanceState);
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(layoutId, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        listView = view.findViewById(android.R.id.list);
        ItemLists.setUp(listView);
        emptyView = view.findViewById(android.R.id.empty);
        if (listAdapter != null) {
            listView.setAdapter(listAdapter);
        }
        updateEmptyView();
    }

    @Override
    public void onDestroyView() {
        listView = null;
        emptyView = null;
        super.onDestroyView();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        resultLauncher.save(outState);
    }

    public RecyclerView getListView() {
        return listView;
    }

    public void setListAdapter(ItemListAdapter<?> adapter) {
        if (listAdapter != null) {
            listAdapter.unregisterAdapterDataObserver(emptyViewObserver);
        }
        listAdapter = adapter;
        if (adapter != null) {
            adapter.setOnItemClickListener(this::onListItemClick);
            adapter.setOnItemLongClickListener(this::onListItemLongClick);
            adapter.registerAdapterDataObserver(emptyViewObserver);
        }
        if (listView != null) {
            listView.setAdapter(adapter);
            updateEmptyView();
        }
    }

    public ItemListAdapter<?> getListAdapter() {
        return listAdapter;
    }

    private void updateEmptyView() {
        if (listView != null) {
            ItemLists.showEmptyView(listView, emptyView);
        }
    }

    protected void onListItemClick(View v, int position, long id) {
    }

    /** Long press on a row; return true if handled. */
    protected boolean onListItemLongClick(View v, int position, long id) {
        return false;
    }

    protected <T extends View> T findViewById(int id) {
        return requireView().findViewById(id);
    }

    /**
     * The screen's extras, as an intent.
     */
    protected Intent getIntent() {
        if (intent == null) {
            intent = new Intent();
            Bundle args = getArguments();
            if (args != null) {
                intent.putExtras(args);
            }
        }
        return intent;
    }

    @Override
    public void startForResult(Intent intent, int requestCode) {
        resultLauncher.launch(intent, requestCode);
    }

    /**
     * Receives the result of an activity started with {@link #startForResult(Intent, int)}.
     */
    protected void onResult(int requestCode, int resultCode, Intent data) {
    }

    protected void setTitle(CharSequence title) {
        requireActivity().setTitle(title);
    }

    protected void setResult(int resultCode) {
        requireActivity().setResult(resultCode);
    }

    protected void setResult(int resultCode, Intent data) {
        requireActivity().setResult(resultCode, data);
    }

    protected void finish() {
        requireActivity().finish();
    }

    protected boolean isHostedInTabs() {
        return requireActivity() instanceof MainActivity;
    }

    protected static final int RESULT_OK = Activity.RESULT_OK;
    protected static final int RESULT_CANCELED = Activity.RESULT_CANCELED;
    protected static final int RESULT_FIRST_USER = Activity.RESULT_FIRST_USER;

}
