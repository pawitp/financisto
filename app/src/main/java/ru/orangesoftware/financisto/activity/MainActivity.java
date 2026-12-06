/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * <p/>
 * Contributors:
 * Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.util.Log;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.tabs.TabLayout;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.bus.GreenRobotBus;
import ru.orangesoftware.financisto.bus.RefreshCurrentTab;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper;
import ru.orangesoftware.financisto.dialog.WebViewDialog;
import ru.orangesoftware.financisto.utils.CurrencyCache;
import ru.orangesoftware.financisto.utils.MyPreferences;

public class MainActivity extends BaseActivity {

    private static final String[] TAB_TAGS = {"accounts", "blotter", "budgets", "reports", "menu"};
    private static final int[] TAB_TITLES = {R.string.accounts, R.string.blotter, R.string.budgets, R.string.reports, R.string.menu};
    private static final int[] TAB_ICONS = {R.drawable.ic_tab_accounts, R.drawable.ic_tab_blotter, R.drawable.ic_tab_budgets, R.drawable.ic_tab_reports, R.drawable.ic_tab_menu};
    private static final String STATE_CURRENT_TAB = "currentTab";

    private GreenRobotBus greenRobotBus;
    private TabLayout tabLayout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        greenRobotBus = GreenRobotBus.getInstance();

        initialLoad();

        setContentView(R.layout.main_tabs);
        tabLayout = findViewById(R.id.tabs);
        for (int i = 0; i < TAB_TAGS.length; i++) {
            tabLayout.addTab(tabLayout.newTab()
                    .setTag(TAB_TAGS[i])
                    .setText(TAB_TITLES[i])
                    .setIcon(TAB_ICONS[i]), false);
        }

        String currentTag = savedInstanceState != null
                ? savedInstanceState.getString(STATE_CURRENT_TAB)
                : MyPreferences.getStartupScreen(this).tag;
        int currentIndex = Math.max(0, java.util.Arrays.asList(TAB_TAGS).indexOf(currentTag));
        TabLayout.Tab currentTab = tabLayout.getTabAt(currentIndex);
        if (currentTab != null) {
            currentTab.select();
        }
        showTab(TAB_TAGS[currentIndex]);

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                onTabChanged((String) tab.getTag());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        TabLayout.Tab tab = tabLayout.getTabAt(tabLayout.getSelectedTabPosition());
        if (tab != null) {
            outState.putString(STATE_CURRENT_TAB, (String) tab.getTag());
        }
    }

    /**
     * Shows the tab's fragment, creating it on first use. Fragments of other tabs are kept, hidden,
     * so each tab keeps its state, as it did when tabs were activities.
     *
     * @return true if the fragment already existed
     */
    private boolean showTab(String tag) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction ft = fm.beginTransaction();
        for (String t : TAB_TAGS) {
            Fragment f = fm.findFragmentByTag(t);
            if (f != null && !t.equals(tag) && !f.isHidden()) {
                ft.hide(f);
            }
        }
        Fragment fragment = fm.findFragmentByTag(tag);
        boolean existed = fragment != null;
        if (existed) {
            ft.show(fragment);
        } else {
            ft.add(R.id.tab_content, createTabFragment(tag), tag);
        }
        ft.commitNow();
        return existed;
    }

    private Fragment createTabFragment(String tag) {
        switch (tag) {
            case "blotter": {
                Fragment f = new BlotterFragment();
                Bundle args = new Bundle();
                args.putBoolean(BlotterFragment.SAVE_FILTER, true);
                args.putBoolean(BlotterFragment.EXTRA_FILTER_ACCOUNTS, true);
                f.setArguments(args);
                return f;
            }
            case "budgets":
                return new BudgetListFragment();
            case "reports":
                return new ReportsListFragment();
            case "menu":
                return new MenuListFragment();
            default:
                return new AccountListFragment();
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRefreshCurrentTab(RefreshCurrentTab e) {
        refreshCurrentTab();
    }

    @Override
    protected void onResume() {
        super.onResume();
        greenRobotBus.register(this);
        WebViewDialog.checkVersionAndShowWhatsNewIfNeeded(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        greenRobotBus.unregister(this);
    }

    private void initialLoad() {
        long t3, t2, t1, t0 = System.currentTimeMillis();
        DatabaseAdapter db = new DatabaseAdapter(this);
        db.open();
        try {
            SQLiteDatabase x = db.db();
            x.beginTransaction();
            t1 = System.currentTimeMillis();
            try {
                updateFieldInTable(x, DatabaseHelper.CATEGORY_TABLE, 0, "title", getString(R.string.no_category));
                updateFieldInTable(x, DatabaseHelper.CATEGORY_TABLE, -1, "title", getString(R.string.split));
                updateFieldInTable(x, DatabaseHelper.PROJECT_TABLE, 0, "title", getString(R.string.no_project));
                updateFieldInTable(x, DatabaseHelper.LOCATIONS_TABLE, 0, "name", getString(R.string.current_location));
                updateFieldInTable(x, DatabaseHelper.LOCATIONS_TABLE, 0, "title", getString(R.string.current_location));
                x.setTransactionSuccessful();
            } finally {
                x.endTransaction();
            }
            t2 = System.currentTimeMillis();
            if (MyPreferences.shouldUpdateHomeCurrency(this)) {
                db.setDefaultHomeCurrency();
            }
            CurrencyCache.initialize(db);
            t3 = System.currentTimeMillis();
            if (MyPreferences.shouldRebuildRunningBalance(this)) {
                db.rebuildRunningBalances();
            }
            if (MyPreferences.shouldUpdateAccountsLastTransactionDate(this)) {
                db.updateAccountsLastTransactionDate();
            }
        } finally {
            db.close();
        }
        long t4 = System.currentTimeMillis();
        Log.d("Financisto", "Load time = " + (t4 - t0) + "ms = " + (t2 - t1) + "ms+" + (t3 - t2) + "ms+" + (t4 - t3) + "ms");
    }

    private void updateFieldInTable(SQLiteDatabase db, String table, long id, String field, String value) {
        db.execSQL("update " + table + " set " + field + "=? where _id=?", new Object[]{value, id});
    }

    private void onTabChanged(String tabId) {
        Log.d("Financisto", "About to update tab " + tabId);
        long t0 = System.currentTimeMillis();
        if (showTab(tabId)) {
            refreshCurrentTab();
        }
        long t1 = System.currentTimeMillis();
        Log.d("Financisto", "Tab " + tabId + " updated in " + (t1 - t0) + "ms");
    }

    public void refreshCurrentTab() {
        TabLayout.Tab tab = tabLayout.getTabAt(tabLayout.getSelectedTabPosition());
        if (tab == null) {
            return;
        }
        Fragment current = getSupportFragmentManager().findFragmentByTag((String) tab.getTag());
        if (current instanceof RefreshSupportedActivity && current.getView() != null) {
            RefreshSupportedActivity screen = (RefreshSupportedActivity) current;
            screen.recreateCursor();
            screen.integrityCheck();
        }
    }

}
