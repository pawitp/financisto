package ru.orangesoftware.financisto.activity;

import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;

import org.junit.Test;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.adapter.BudgetListAdapter;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Budget;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.utils.BackgroundTask;

import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MainActivityTest extends AbstractDbTest {

    @Test
    public void backup_destination_is_visible_while_swiping_into_the_menu() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
                .putBoolean("dropbox_authorize", true)
                .putBoolean("dropbox_upload_backup", true)
                .apply();
        ViewPager2 pager = activity.findViewById(R.id.pager);
        pager.setCurrentItem(3, false);
        ShadowLooper.idleMainLooper();

        assertTrue(pager.beginFakeDrag());
        assertTrue(pager.fakeDragBy(-pager.getWidth() / 2f));
        ShadowLooper.idleMainLooper();
        Fragment menu = activity.getSupportFragmentManager().findFragmentByTag("f4");
        assertNotNull(menu);
        assertEquals(Lifecycle.State.STARTED, menu.getLifecycle().getCurrentState());
        ViewGroup items = menu.requireView().findViewById(R.id.menu_items);
        java.util.ArrayList<View> matches = new java.util.ArrayList<>();
        items.findViewsWithText(matches, activity.getString(R.string.backup_both), View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1, matches.size());
        assertTrue(matches.get(0).isShown());
        assertTrue(pager.endFakeDrag());
    }

    @Test
    public void menu_opens_management_screens_directly_and_has_two_backup_actions() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ViewPager2 pager = activity.findViewById(R.id.pager);
        pager.setCurrentItem(4, false);
        ShadowLooper.idleMainLooper();
        ViewGroup items = activity.findViewById(R.id.menu_items);
        java.util.List<View> actions = new java.util.ArrayList<>();
        for (int i = 0; i < items.getChildCount(); i++) {
            View row = items.getChildAt(i);
            if (row.isClickable()) actions.add(row);
        }
        assertEquals(9, actions.size());
        Class<?>[] screens = {CategoryListActivity2.class, ProjectListActivity.class,
                CurrencyListActivity.class, ExchangeRatesListActivity.class};
        for (int i = 0; i < screens.length; i++) {
            actions.get(i + 1).performClick();
            assertEquals(screens[i].getName(),
                    Shadows.shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
        }
        TextView backup = actions.get(5).findViewById(R.id.title);
        TextView restore = actions.get(6).findViewById(R.id.title);
        assertEquals(activity.getString(R.string.backup_database), backup.getText());
        assertEquals(activity.getString(R.string.restore_backup), restore.getText());
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void tabs_show_their_titles_when_they_fit() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        TabLayout tabs = activity.findViewById(R.id.tabs);
        for (int i = 0; i < tabs.getTabCount(); i++) {
            assertNotNull(tabs.getTabAt(i).getText());
        }
    }

    @Test
    @Config(qualifiers = "w393dp-h851dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void tabs_show_only_icons_when_the_titles_do_not_fit_and_titles_again_when_turned() {
        // the largest font size a Pixel 5 offers: "Accounts" no longer fits in a fifth of the width
        RuntimeEnvironment.setFontScale(1.3f);
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        TabLayout tabs = controller.get().findViewById(R.id.tabs);
        assertIconsOnly(tabs, true);

        // the activity handles rotation itself (Robolectric's configurationChange would recreate it)
        MainActivity activity = controller.get();
        activity.onConfigurationChanged(turned(activity, 851, 393, Configuration.ORIENTATION_LANDSCAPE));
        ShadowLooper.idleMainLooper();
        assertIconsOnly(tabs, false);
        activity.onConfigurationChanged(turned(activity, 393, 851, Configuration.ORIENTATION_PORTRAIT));
        ShadowLooper.idleMainLooper();
        assertIconsOnly(tabs, true);
    }

    private static Configuration turned(MainActivity activity, int widthDp, int heightDp, int orientation) {
        Configuration config = new Configuration(activity.getResources().getConfiguration());
        config.screenWidthDp = widthDp;
        config.screenHeightDp = heightDp;
        config.orientation = orientation;
        return config;
    }

    private static void assertIconsOnly(TabLayout tabs, boolean iconsOnly) {
        for (int i = 0; i < tabs.getTabCount(); i++) {
            assertEquals(iconsOnly, tabs.getTabAt(i).getText() == null);
            assertNotNull(tabs.getTabAt(i).getContentDescription());
        }
    }

    @Test
    public void swiping_pages_selects_the_matching_tab_and_resumes_only_that_page() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        TabLayout tabs = activity.findViewById(R.id.tabs);
        ViewPager2 pager = activity.findViewById(R.id.pager);
        assertEquals(5, tabs.getTabCount());
        assertEquals(5, pager.getAdapter().getItemCount());
        assertEquals(activity.getString(R.string.blotter), tabs.getTabAt(1).getText().toString());

        pager.setCurrentItem(1, false);
        ShadowLooper.idleMainLooper();
        assertEquals(1, tabs.getSelectedTabPosition());
        Fragment blotter = activity.getSupportFragmentManager().findFragmentByTag("f1");
        assertTrue(blotter instanceof BlotterFragment);
        assertTrue(blotter.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED));
        Fragment accounts = activity.getSupportFragmentManager().findFragmentByTag("f0");
        if (accounts != null) {
            assertEquals(Lifecycle.State.STARTED, accounts.getLifecycle().getCurrentState());
        }

        tabs.getTabAt(4).select();
        ShadowLooper.idleMainLooper();
        assertEquals(4, pager.getCurrentItem());
        assertTrue(activity.getSupportFragmentManager().findFragmentByTag("f4") instanceof MenuListFragment);
        // refreshing finds the page by its adapter tag
        activity.refreshCurrentTab();
    }

    @Test
    public void the_page_on_screen_shows_changes_made_behind_it_when_the_app_comes_back() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();
        ViewPager2 pager = activity.findViewById(R.id.pager);
        pager.setCurrentItem(1, false);
        ShadowLooper.idleMainLooper();
        BlotterFragment blotter = (BlotterFragment) activity.getSupportFragmentManager().findFragmentByTag("f1");
        int before = blotter.getListView().getAdapter().getItemCount();

        // another screen, e.g. editing a transaction, changes the data while the app is behind it
        controller.pause().stop();
        Account account = AccountBuilder.createDefault(db);
        TransactionBuilder.withDb(db).account(account).amount(-100).create();
        controller.restart().start().resume();
        ShadowLooper.idleMainLooper();

        assertEquals(before + 1, blotter.getListView().getAdapter().getItemCount());
    }

    @Test
    public void a_page_that_slides_in_is_not_cut_short_by_its_tab_while_a_tapped_tab_opens_at_once() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        TabLayout tabs = activity.findViewById(R.id.tabs);
        ViewPager2 pager = activity.findViewById(R.id.pager);
        ShadowLooper.idleMainLooper();
        float[] largestPartway = {0};
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
                largestPartway[0] = Math.max(largestPartway[0], positionOffset);
            }
        });

        // a swipe selects the next page as it settles, like this smooth move, and with it the tab
        pager.setCurrentItem(1, true);
        assertEquals(1, tabs.getSelectedTabPosition());
        assertEquals(ViewPager2.SCROLL_STATE_SETTLING, pager.getScrollState());
        for (int i = 0; i < 100 && pager.getScrollState() != ViewPager2.SCROLL_STATE_IDLE; i++) {
            ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
        assertEquals(1, pager.getCurrentItem());
        assertTrue("the page slid in rather than jumped", largestPartway[0] > 0.1f);

        // a tapped tab still opens at once, without sliding through the tabs in between
        largestPartway[0] = 0;
        tabs.getTabAt(4).select();
        ShadowLooper.idleMainLooper();
        assertEquals(4, pager.getCurrentItem());
        assertEquals(ViewPager2.SCROLL_STATE_IDLE, pager.getScrollState());
        assertEquals(0f, largestPartway[0], 0f);

        // so does one tapped while a swipe is still settling
        pager.setCurrentItem(3, true);
        assertEquals(ViewPager2.SCROLL_STATE_SETTLING, pager.getScrollState());
        tabs.getTabAt(0).select();
        largestPartway[0] = 0;
        ShadowLooper.idleMainLooper();
        assertEquals(0, pager.getCurrentItem());
        assertEquals(ViewPager2.SCROLL_STATE_IDLE, pager.getScrollState());
        assertEquals(0f, largestPartway[0], 0f);
    }

    @Test
    public void budgets_keep_their_amounts_on_screen_while_they_are_calculated_again() throws Exception {
        Account account = AccountBuilder.createDefault(db);
        Budget food = budget(account, "Food");
        Budget fuel = budget(account, "Fuel");
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ViewPager2 pager = activity.findViewById(R.id.pager);
        pager.setCurrentItem(2, false);
        ShadowLooper.idleMainLooper();
        BudgetListFragment budgets = (BudgetListFragment) activity.getSupportFragmentManager().findFragmentByTag("f2");
        BudgetListAdapter adapter = (BudgetListAdapter) budgets.getListView().getAdapter();
        awaitBackgroundTasks();
        assertEquals(2, adapter.getItemCount());
        assertTrue(adapter.getItem(0).updated && adapter.getItem(1).updated);

        db.deleteBudget(fuel.id);
        food.amount = 2000;
        db.saveOrUpdate(food);
        budgets.recreateCursor();
        // a budget that is gone leaves at once; one that stays shows its new amount and keeps
        // its last calculated figures rather than going back to "calculating"
        assertEquals(1, adapter.getItemCount());
        assertEquals(food.id, adapter.getItem(0).id);
        assertEquals(2000, adapter.getItem(0).amount);
        assertTrue(adapter.getItem(0).updated);
        awaitBackgroundTasks();
        assertTrue(adapter.getItem(0).updated);
    }

    private Budget budget(Account account, String title) {
        Budget budget = new Budget();
        budget.title = title;
        budget.currency = account.currency;
        budget.amount = 1000;
        budget.categories = "";
        budget.projects = "";
        long now = System.currentTimeMillis();
        budget.startDate = now - 60_000;
        budget.endDate = now + 60_000;
        db.saveOrUpdate(budget);
        return budget;
    }

    /**
     * Waits for the background tasks queued so far, which run one at a time, and delivers what
     * they posted to the main thread.
     */
    private static void awaitBackgroundTasks() throws InterruptedException {
        boolean[] done = {false};
        new BackgroundTask<Void, Void, Void>() {
            @Override
            protected Void doInBackground(Void... params) {
                return null;
            }

            @Override
            protected void onPostExecute(Void result) {
                done[0] = true;
            }
        }.execute();
        for (int i = 0; i < 500 && !done[0]; i++) {
            Thread.sleep(10);
            ShadowLooper.idleMainLooper();
        }
        assertTrue("the background tasks finished", done[0]);
    }

}
