/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 *
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.widget.ImageButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import android.widget.PopupMenu;

import java.util.LinkedList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.utils.MenuItemInfo;

public abstract class AbstractListFragment extends BaseListFragment implements RefreshSupportedActivity {

    protected static final int MENU_VIEW = Menu.FIRST + 1;
    protected static final int MENU_EDIT = Menu.FIRST + 2;
    protected static final int MENU_DELETE = Menu.FIRST + 3;
    protected static final int MENU_ADD = Menu.FIRST + 4;

    protected LayoutInflater inflater;
    protected Cursor cursor;
    protected ItemListAdapter<?> adapter;
    protected DatabaseAdapter db;
    protected ImageButton bAdd;

    protected AbstractListFragment(int contentId) {
        super(contentId);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = new DatabaseAdapter(requireContext());
        db.open();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        this.inflater = getLayoutInflater();
        internalOnCreate(savedInstanceState);

        cursor = createCursor();
        stale = false;

        recreateAdapter();
    }

    /**
     * Whether the list may be out of date because it was hidden behind another screen, which may
     * have changed the data. The old list activities' managed cursors were queried again whenever
     * they came back; this does the same when the list is resumed. A result handler that has
     * already queried the list again, before the resume, makes it current.
     */
    private boolean stale;

    @Override
    public void onStop() {
        super.onStop();
        // the main tabs refresh a page that is not on screen when it is selected
        stale = !(getActivity() instanceof MainActivity) || ((MainActivity) getActivity()).isOnScreen(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (stale) {
            recreateCursor();
        }
    }

    @Override
    protected boolean onListItemLongClick(View v, int position, long id) {
        List<MenuItemInfo> menus = createContextMenus(id);
        if (menus.isEmpty()) {
            return false;
        }
        PopupMenu popupMenu = new PopupMenu(requireContext(), v);
        Menu menu = popupMenu.getMenu();
        int i = 0;
        for (MenuItemInfo m : menus) {
            if (m.enabled) {
                menu.add(0, m.menuId, i++, m.titleId);
            }
        }
        popupMenu.setOnMenuItemClickListener(item -> onPopupItemSelected(item.getItemId(), v, position, id));
        popupMenu.show();
        return true;
    }

    protected void recreateAdapter() {
        adapter = createAdapter(cursor);
        setListAdapter(adapter);
    }

    protected abstract Cursor createCursor();

    protected abstract ItemListAdapter<?> createAdapter(Cursor cursor);

    protected void internalOnCreate(Bundle savedInstanceState) {
        bAdd = findViewById(R.id.bAdd);
        bAdd.setOnClickListener(arg0 -> addItem());
    }

    @Override
    public void onDestroyView() {
        closeCursor();
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        db.close();
        super.onDestroy();
    }

    private void closeCursor() {
        if (cursor != null) {
            cursor.close();
            cursor = null;
        }
    }

    protected List<MenuItemInfo> createContextMenus(long id) {
        List<MenuItemInfo> menus = new LinkedList<>();
        menus.add(new MenuItemInfo(MENU_VIEW, R.string.view));
        menus.add(new MenuItemInfo(MENU_EDIT, R.string.edit));
        menus.add(new MenuItemInfo(MENU_DELETE, R.string.delete));
        return menus;
    }

    public boolean onPopupItemSelected(int itemId, View view, int position, long id) {
        switch (itemId) {
            case MENU_VIEW: {
                viewItem(view, position, id);
                return true;
            }
            case MENU_EDIT: {
                editItem(view, position, id);
                return true;
            }
            case MENU_DELETE: {
                deleteItem(view, position, id);
                return true;
            }
        }
        return false;
    }

    @Override
    protected void onListItemClick(View v, int position, long id) {
        onItemClick(v, position, id);
    }

    protected void onItemClick(View v, int position, long id) {
        viewItem(v, position, id);
    }

    protected void addItem() {
    }

    protected abstract void deleteItem(View v, int position, long id);

    protected abstract void editItem(View v, int position, long id);

    protected abstract void viewItem(View v, int position, long id);

    /**
     * Queries the list again. Subclasses change how in {@link #requery()}, so the list is always
     * marked current.
     */
    @Override
    public final void recreateCursor() {
        stale = false;
        requery();
    }

    protected void requery() {
        if (getListView() == null) {
            return;
        }
        Log.i("AbstractListFragment", "Recreating cursor");
        RecyclerView.LayoutManager layoutManager = getListView().getLayoutManager();
        Parcelable state = layoutManager.onSaveInstanceState();
        try {
            closeCursor();
            cursor = createCursor();
            if (cursor != null) {
                recreateAdapter();
            }
        } finally {
            layoutManager.onRestoreInstanceState(state);
        }
    }

    @Override
    public void integrityCheck() {
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        if (resultCode == RESULT_OK) {
            recreateCursor();
        }
    }

}
