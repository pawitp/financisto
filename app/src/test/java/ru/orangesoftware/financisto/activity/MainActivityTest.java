package ru.orangesoftware.financisto.activity;

import android.content.res.Configuration;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;

import org.junit.Test;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;

import org.robolectric.Robolectric;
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

}
