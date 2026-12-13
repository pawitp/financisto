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

import ru.orangesoftware.financisto.databinding.MainTabsBinding;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;


import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper;
import ru.orangesoftware.financisto.dialog.WebViewDialog;
import ru.orangesoftware.financisto.utils.CurrencyCache;
import ru.orangesoftware.financisto.utils.MyPreferences;

public class MainActivity extends BaseActivity {

    private MainTabsBinding binding;

    private static final String[] TAB_TAGS = {"accounts", "blotter", "budgets", "reports", "menu"};
    private static final int[] TAB_TITLES = {R.string.accounts, R.string.blotter, R.string.budgets, R.string.reports, R.string.menu};
    /** Room a tab title leaves around it, in dp. */
    private static final int TAB_TITLE_SLACK_DP = 8;
    private static final int[] TAB_ICONS = {R.drawable.ic_tab_accounts, R.drawable.ic_tab_blotter, R.drawable.ic_tab_budgets, R.drawable.ic_tab_reports, R.drawable.ic_tab_menu};
    private static final String STATE_CURRENT_TAB = "currentTab";
    /** The tag of the tab to open, from {@link #TAB_TAGS}. */
    static final String EXTRA_TAB = "tab";

    private TabLayout tabLayout;
    private ViewPager2 pager;
    private boolean compactTabs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        initialLoad();

        binding = MainTabsBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());
        tabLayout = binding.tabs;
        pager = binding.pager;
        pager.setAdapter(new TabsAdapter(this));
        compactTabs = !tabTitlesFit(getResources().getConfiguration());
        new TabLayoutMediator(tabLayout, pager, true, true, (tab, position) -> {
            tab.setTag(TAB_TAGS[position]).setIcon(TAB_ICONS[position]).setContentDescription(TAB_TITLES[position]);
            tab.setText(compactTabs ? null : getString(TAB_TITLES[position]));
        }).attach();
        // A tapped tab opens at once, without scrolling through (and loading) the tabs in between.
        // TabLayout calls the newest listener first, so this one, added after the mediator's, moves
        // the pager before the mediator's smooth move, which then finds it already there. The
        // mediator can't simply be told not to scroll smoothly: it also selects the tab as a swipe
        // settles, and a jump to that page would cut the slide short. A tab the pager selected is
        // already its current item; a tapped one isn't, even while a swipe is still settling.
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() != pager.getCurrentItem()) {
                    pager.setCurrentItem(tab.getPosition(), false);
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        // a tab asked for once, not again when Recents starts the task over from the same intent
        boolean fromHistory = (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0;
        String currentTag = savedInstanceState != null
                ? savedInstanceState.getString(STATE_CURRENT_TAB)
                : fromHistory ? null : getIntent().getStringExtra(EXTRA_TAB);
        if (currentTag == null) {
            currentTag = MyPreferences.getStartupScreen(this).tag;
        }
        int currentIndex = tabIndex(currentTag);
        pager.setCurrentItem(currentIndex, false);

        pager.registerOnPageChangeCallback(new PageRefresher(currentIndex, new PageRefresher.Pages() {
            @Override
            public boolean hasView(int position) {
                Fragment page = getSupportFragmentManager().findFragmentByTag(pageTag(position));
                return page != null && page.getView() != null;
            }

            @Override
            public int count() {
                return TAB_TAGS.length;
            }

            @Override
            public void refreshCurrent() {
                Log.d("Financisto", "About to update tab " + TAB_TAGS[pager.getCurrentItem()]);
                refreshCurrentTab();
            }
        }));
    }

    /**
     * Refreshes a tab when it is selected, as it may be out of date, unless the selection itself
     * created the page, which has then just loaded. Which pages existed is taken when the swipe or
     * tap starts: a swipe creates the next page before it is selected, while a page created by an
     * earlier, abandoned swipe still needs the refresh. The refresh waits until the page has
     * settled, so the queries don't stutter the swipe.
     */
    static final class PageRefresher extends ViewPager2.OnPageChangeCallback {

        interface Pages {
            boolean hasView(int position);

            int count();

            void refreshCurrent();
        }

        private final Pages pages;
        private final java.util.Set<Integer> existingAtStart = new java.util.HashSet<>();
        private int scrollState = ViewPager2.SCROLL_STATE_IDLE;
        private boolean refreshPending;
        /** The page the pager opens at, which has just loaded when the pager reports it, or -1. */
        private int initial;

        PageRefresher(int initial, Pages pages) {
            this.initial = initial;
            this.pages = pages;
        }

        @Override
        public void onPageScrollStateChanged(int state) {
            if (state != ViewPager2.SCROLL_STATE_IDLE) {
                // a swipe or a smooth jump: the pager has opened by now
                initial = -1;
            }
            if (scrollState == ViewPager2.SCROLL_STATE_IDLE && state != ViewPager2.SCROLL_STATE_IDLE) {
                existingAtStart.clear();
                for (int i = 0; i < pages.count(); i++) {
                    if (pages.hasView(i)) {
                        existingAtStart.add(i);
                    }
                }
            }
            scrollState = state;
            if (state == ViewPager2.SCROLL_STATE_IDLE && refreshPending) {
                refreshPending = false;
                pages.refreshCurrent();
            }
        }

        @Override
        public void onPageSelected(int position) {
            boolean opening = position == initial;
            initial = -1;
            if (opening) {
                // the pager's first layout selects the page it opens at
                return;
            }
            boolean idle = scrollState == ViewPager2.SCROLL_STATE_IDLE;
            refreshPending = idle ? pages.hasView(position) : existingAtStart.contains(position);
            if (refreshPending && idle) {
                refreshPending = false;
                pages.refreshCurrent();
            }
        }
    }

    /**
     * Whether every tab title fits on one line in its tab. When they don't, e.g. at a large font
     * size on a phone held upright, the tabs show only their icons, all at one height, rather than
     * titles cut short; the title stays as their tooltip and for screen readers.
     */
    private boolean tabTitlesFit(Configuration config) {
        TextView probe = new TextView(this);
        probe.setTextAppearance(R.style.MainTabText);
        float widest = 0;
        for (int title : TAB_TITLES) {
            widest = Math.max(widest, probe.getPaint().measureText(getString(title)));
        }
        float density = getResources().getDisplayMetrics().density;
        return widest <= (config.screenWidthDp / (float) TAB_TITLES.length - TAB_TITLE_SLACK_DP) * density;
    }

    private void updateTabTitles() {
        for (int i = 0; i < tabLayout.getTabCount(); i++) {
            TabLayout.Tab tab = tabLayout.getTabAt(i);
            tab.setText(compactTabs ? null : getString(TAB_TITLES[i]));
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // rotation doesn't recreate this activity, and gives the tabs a different width
        boolean compact = !tabTitlesFit(newConfig);
        if (compact != compactTabs) {
            compactTabs = compact;
            updateTabTitles();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CURRENT_TAB, TAB_TAGS[pager.getCurrentItem()]);
    }

    /** One page per tab. Pages keep their state when they are swiped away and back. */
    private static class TabsAdapter extends FragmentStateAdapter {

        TabsAdapter(FragmentActivity activity) {
            super(activity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            return createTabFragment(TAB_TAGS[position]);
        }

        @Override
        public int getItemCount() {
            return TAB_TAGS.length;
        }
    }

    private static Fragment createTabFragment(String tag) {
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

    private static int tabIndex(String tag) {
        return Math.max(0, java.util.Arrays.asList(TAB_TAGS).indexOf(tag));
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        String tag = intent.getStringExtra(EXTRA_TAB);
        if (tag != null) {
            pager.setCurrentItem(tabIndex(tag), false);
        }
    }

    /**
     * Shows the Blotter, e.g. after a transaction saved from a home screen shortcut, in the
     * app's main task. When another screen is open over the tabs, such as a form, it may hold
     * unsaved changes, so that task comes back as it was instead.
     *
     * @return whether the Blotter is shown; false when the other screen came back
     */
    static boolean showBlotter(Activity from) {
        ComponentName main = new ComponentName(from, MainActivity.class);
        for (ActivityManager.AppTask task : from.getSystemService(ActivityManager.class).getAppTasks()) {
            try {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                if (main.equals(info.baseActivity) && info.topActivity != null && !main.equals(info.topActivity)) {
                    task.moveToFront();
                    return false;
                }
            } catch (IllegalArgumentException e) {
                // the task went away meanwhile
            }
        }
        from.startActivity(new Intent(from, MainActivity.class)
                .putExtra(EXTRA_TAB, "blotter")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        WebViewDialog.checkVersionAndShowWhatsNewIfNeeded(this);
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

    /** FragmentStateAdapter tags each page's fragment "f" + its item id, which is its position. */
    private static String pageTag(int position) {
        return "f" + position;
    }

    /** Whether the page is the one the pager shows. */
    boolean isOnScreen(Fragment page) {
        return pager != null && getSupportFragmentManager().findFragmentByTag(pageTag(pager.getCurrentItem())) == page;
    }

    public void refreshCurrentTab() {
        Fragment current = getSupportFragmentManager().findFragmentByTag(pageTag(pager.getCurrentItem()));
        if (current instanceof RefreshSupportedActivity && current.getView() != null) {
            RefreshSupportedActivity screen = (RefreshSupportedActivity) current;
            screen.recreateCursor();
            screen.integrityCheck();
        }
    }

}
