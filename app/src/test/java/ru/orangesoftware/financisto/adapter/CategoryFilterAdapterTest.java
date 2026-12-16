package ru.orangesoftware.financisto.adapter;

import android.content.Context;
import android.util.LongSparseArray;
import android.widget.Filter;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.model.Category;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class CategoryFilterAdapterTest {

    private static Category category(long id, String title) {
        Category c = new Category(id);
        c.title = title;
        return c;
    }

    private final List<Category> categories = List.of(
            category(1, "Food"), category(2, "Fast food"), category(3, "Fuel"), category(4, "Ägypten"));

    private static List<String> titles(List<Category> categories) {
        List<String> titles = new ArrayList<>();
        for (Category c : categories) titles.add(c.title);
        return titles;
    }

    @Test
    public void matches_any_part_of_the_title_in_any_case() {
        assertEquals(List.of("Food", "Fast food"), titles(CategoryFilterAdapter.matching(categories, "FOO")));
        assertEquals(List.of("Fuel"), titles(CategoryFilterAdapter.matching(categories, "ue")));
    }

    @Test
    public void matches_letters_outside_ascii_in_any_case() {
        assertEquals(List.of("Ägypten"), titles(CategoryFilterAdapter.matching(categories, "äg")));
    }

    @Test
    public void lists_everything_without_text() {
        assertEquals(4, CategoryFilterAdapter.matching(categories, null).size());
        assertEquals(4, CategoryFilterAdapter.matching(categories, "  ").size());
    }

    @Test
    public void the_filter_shows_the_matches_with_the_category_ids() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        CategoryFilterAdapter adapter = new CategoryFilterAdapter(context, categories, new LongSparseArray<EntityIcon>());
        Filter filter = adapter.getFilter();
        filter.filter("fo");
        for (int i = 0; i < 200 && adapter.getCount() != 2; i++) {
            Thread.sleep(10);
            ShadowLooper.idleMainLooper();
        }
        assertEquals(2, adapter.getCount());
        assertEquals(1, adapter.getItemId(0));
        assertEquals(2, adapter.getItemId(1));
        assertEquals("Fast food", filter.convertResultToString(adapter.getItem(1)).toString());

        filter.filter("");
        for (int i = 0; i < 200 && adapter.getCount() != 4; i++) {
            Thread.sleep(10);
            ShadowLooper.idleMainLooper();
        }
        assertEquals("all come back when the text is cleared", 4, adapter.getCount());
    }
}
