package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;

import org.junit.Test;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;

import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowLooper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MainActivityTest extends AbstractDbTest {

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

}
