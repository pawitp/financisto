package ru.orangesoftware.financisto.activity;

import androidx.viewpager2.widget.ViewPager2;

import org.junit.Before;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;

public class PageRefresherTest {

    private final Set<Integer> withView = new HashSet<>();
    private int refreshes;
    private MainActivity.PageRefresher refresher;

    @Before
    public void setUp() {
        withView.add(0);
        refresher = new MainActivity.PageRefresher(0, new MainActivity.PageRefresher.Pages() {
            @Override
            public boolean hasView(int position) {
                return withView.contains(position);
            }

            @Override
            public int count() {
                return 5;
            }

            @Override
            public void refreshCurrent() {
                refreshes++;
            }
        });
    }

    @Test
    public void the_page_the_pager_opens_at_has_just_loaded() {
        // the pager's first layout selects its page, which loaded with it
        refresher.onPageSelected(0);
        assertEquals(0, refreshes);
        // after that, selecting it again is a real change
        withView.add(2);
        refresher.onPageSelected(2);
        refresher.onPageSelected(0);
        assertEquals(2, refreshes);
    }

    @Test
    public void a_swipe_before_the_first_selection_ends_the_skip() {
        // the pager never reports the page it opens at; the user swipes away and back
        withView.add(1);
        swipeTo(1, false);
        swipeTo(0, false);
        assertEquals(2, refreshes);
    }

    @Test
    public void a_tab_tapped_while_a_swipe_settles_is_refreshed_once_it_settles_if_it_existed() {
        withView.add(3);
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_DRAGGING);
        withView.add(1);
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_SETTLING);
        refresher.onPageSelected(1);
        // the tap lands before the swipe settles
        refresher.onPageSelected(3);
        assertEquals(0, refreshes);
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_IDLE);
        assertEquals(1, refreshes);
    }

    private void swipeTo(int position, boolean createsPage) {
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_DRAGGING);
        if (createsPage) {
            withView.add(position);
        }
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_SETTLING);
        refresher.onPageSelected(position);
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_IDLE);
    }

    @Test
    public void a_page_the_swipe_creates_has_just_loaded() {
        swipeTo(1, true);
        assertEquals(0, refreshes);
    }

    @Test
    public void a_page_left_by_an_abandoned_swipe_is_refreshed_when_it_is_selected() {
        // drag towards page 1, which creates it, then let go
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_DRAGGING);
        withView.add(1);
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_SETTLING);
        refresher.onPageScrollStateChanged(ViewPager2.SCROLL_STATE_IDLE);
        assertEquals(0, refreshes);
        // the data changes, then page 1 is swiped to: it is out of date
        swipeTo(1, false);
        assertEquals(1, refreshes);
    }

    @Test
    public void a_page_shown_before_is_refreshed_once_the_swipe_settles() {
        swipeTo(1, true);
        swipeTo(0, false);
        assertEquals(1, refreshes);
    }

    @Test
    public void a_tapped_tab_is_refreshed_only_if_its_page_existed() {
        // a non-smooth jump selects while idle
        refresher.onPageSelected(3);
        assertEquals(0, refreshes);
        withView.add(3);
        refresher.onPageSelected(0);
        assertEquals(1, refreshes);
    }

}
