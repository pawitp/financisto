/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * <p/>
 * Contributors:
 * Denis Solonenko - initial API and implementation
 * Abdsandryk Souza - implementing 2D chart reports
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.SummaryEntityListAdapter;

import static ru.orangesoftware.financisto.activity.MenuListItem.ACTIVITY_CHANGE_PREFERENCES;
import static ru.orangesoftware.financisto.service.DailyAutoBackupScheduler.scheduleNextAutoBackup;


public class MenuListFragment extends BaseListFragment {

    public MenuListFragment() {
        super(R.layout.activity_menu_list);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setListAdapter(new SummaryEntityListAdapter(requireContext(), MenuListItem.values()));
    }

    
    @Override
    protected void onListItemClick(View v, int position, long id) {
        MenuListItem.values()[position].call(requireActivity(), this);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (requestCode == ACTIVITY_CHANGE_PREFERENCES) {
            onChangePreferences();
        }
    }

    public void onChangePreferences() {
        scheduleNextAutoBackup(requireContext());
    }

}
